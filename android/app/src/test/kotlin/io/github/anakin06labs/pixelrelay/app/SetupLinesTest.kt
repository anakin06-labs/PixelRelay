package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.LocalGame
import io.github.anakin06labs.pixelrelay.core.RemoteRom
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Lines of the requirements for setup and for every page that what the pages work out can prove by itself: each test goes
 * through every state a page can be in, or through made-up libraries of many shapes, and names the one line it proves.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SetupLinesTest {
    private val either = listOf(false, true)
    private val libraryPhases = LibraryStep.Phase.values().toList()
    private val savesPhases = SavesStep.Phase.values().toList()
    private val fetches = listOf(null, HelperFetch.State.Fetching, HelperFetch.State.NoInternet, HelperFetch.State.Failed("No room on this handheld"), HelperFetch.State.Fetched)

    private fun here(system: String, name: String, bytes: Long = 1L shl 20) = LibraryGame(system, name, LocalGame(system, "$name.bin", "/storage/emulated/0/ROMs/$system/$name.bin", bytes), null)
    private fun both(system: String, name: String) = LibraryGame(system, name, LocalGame(system, "$name.bin", "/storage/emulated/0/ROMs/$system/$name.bin", 1L shl 20), RemoteRom(name.hashCode().toLong(), system, name, "$name.bin", 1L shl 20))
    private fun there(system: String, name: String, bytes: Long = 1L shl 20) = LibraryGame(system, name, null, RemoteRom(name.hashCode().toLong(), system, name, "$name.bin", bytes))

    /** A made-up library: some games on both, some only here, some only on the server, over a few systems. */
    private fun library(random: java.util.Random): List<LibraryGame> = (0 until random.nextInt(60)).map { at ->
        val system = listOf("gba", "snes", "psx", "n64", "nds")[random.nextInt(5)]
        when (random.nextInt(3)) { 0 -> both(system, "Game $at"); 1 -> here(system, "Game $at", 1L + random.nextInt(1 shl 24)); else -> there(system, "Game $at", 1L + random.nextInt(1 shl 24)) }
    }

    // ---- PR-SETUP-1 ----

    @Test
    fun `the last step shows nothing to settle there but Unlock, and a save that needs a decision is left for the home page`() {
        for (phase in savesPhases) for (emulators in listOf(0, 1, 5)) for (locked in listOf(0, 2)) for (needs in listOf(0, 1, 3)) {
            val strip = SavesStep.strip(phase, emulators, inHand = "RetroArch", step = 1, of = emulators, synced = 7, locked = locked, needs = needs)
            assertTrue(strip.button == null || strip.button == "Unlock", "$phase: ${strip.button}")
            assertTrue(SavesStep.main(phase, emulators).text in setOf("Sync", "Syncing", "Done"))
        }
        // The saves that wait for the player are counted and marked, with nothing to press; Disko says where they are asked about.
        assertEquals(Strip("7 saves synced · 3 saves not synced", sign = Sign.NEEDS), SavesStep.strip(SavesStep.Phase.ENDED, 5, null, null, null, synced = 7, locked = 0, needs = 3))
        assertEquals("3 saves need you. I'll show you on Home.", SavesStep.disko(SavesStep.Phase.ENDED, 5, locked = 0, needs = 3).second)
        assertEquals("One save needs you. I'll show you on Home.", SavesStep.disko(SavesStep.Phase.ENDED, 5, locked = 0, needs = 1).second)
        assertEquals(Main("Done", true), SavesStep.main(SavesStep.Phase.ENDED, 5))
    }

    @Test
    fun `setup is finished whether or not Unlock was done`() {
        for (locked in 0..6) for (emulators in 1..6) {
            assertEquals(Main("Done", true), SavesStep.main(SavesStep.Phase.ENDED, emulators))
            // "Back" stays lit as well: nothing holds the player on the page.
            assertTrue(SavesStep.backLit(SavesStep.Phase.ENDED))
        }
        // The Unlock page itself is left by "Done" at any point, with no row ticked or with all of them.
        assertTrue(UnlockRows.MAIN.lit); assertEquals("Done", UnlockRows.MAIN.text)
        assertFalse(UnlockRows.done(UnlockRows.rows(unlocked = false, developer = false, wireless = false, wifi = true, notifications = false)))
        assertTrue(UnlockRows.done(UnlockRows.rows(unlocked = true, developer = false, wireless = false, wifi = false, notifications = false)))
    }

    // ---- PR-SETUP-3 ----

    @Test
    fun `nothing the game library step or the helper's page says names a time`() {
        val said = mutableListOf<String>()
        fun strip(strip: Strip?) { if (strip != null) said += listOfNotNull(strip.text, strip.count, strip.button) }
        for (phase in libraryPhases) for (here in listOf(0, 1, 396)) for (read in listOf(null, 0, 12, 4_000)) { strip(LibraryStep.strip(phase, here, read)); said += LibraryStep.disko(phase).second }
        for (n in listOf(0, 1, 2, 4_000)) { said += LibraryStep.unknownLine(n); strip(LibraryStep.found(n, 2)); said += LibraryStep.folderLine("/storage/emulated/0/ROMs", n, 3) }
        for (stage in MoveState.Stage.entries) MoveState(stage, arrived = 88, total = 396).let { strip(MovePage.strip(it)); said += MovePage.disko(it).second }
        for (state in fetches) for (found in either) {
            HelperPage.card(state).let { said += listOfNotNull(it.line, it.button, it.address) }
            strip(HelperPage.strip(state, found)); said += HelperPage.steps(state); said += HelperPage.disko(state, found).second; said += HelperPage.main(found).text
        }
        assertTrue(said.size > 80)
        // No count of seconds, minutes or hours, and no word that promises when.
        val time = Regex("(?i)\\b(\\d+ ?(s|sec|secs|seconds?|m|min|mins|minutes?|h|hrs?|hours?)|seconds?|minutes?|hours?|remaining|eta|soon|shortly|left|until|by \\d)\\b")
        assertEquals(emptyList(), said.filter { time.containsMatchIn(it) }.distinct())
        // The check itself tells a time when it sees one.
        for (timed in listOf("About 5 min left", "2 minutes remaining", "Ready in 30 s", "Done soon")) assertTrue(time.containsMatchIn(timed), timed)
    }

    @Test
    fun `where emulators are locked, Unlock is offered on the last step once, for all of them together`() {
        for (locked in 1..6) {
            val strip = SavesStep.strip(SavesStep.Phase.ENDED, emulators = 8, inHand = null, step = null, of = null, synced = 12, locked = locked, needs = 2)
            assertEquals("Unlock", strip.button)
            assertEquals("12 saves synced · " + (if (locked == 1) "1 emulator locked by Android" else "$locked emulators locked by Android"), strip.text)
            assertTrue(SavesStep.onUnlock(SavesStep.Phase.ENDED, 8, locked))
            assertEquals("Android locks some saves. Unlock them?", SavesStep.disko(SavesStep.Phase.ENDED, 8, locked, needs = 2).second)
        }
        // With none locked it is not offered, and it is not offered before the sync has been through.
        assertNull(SavesStep.strip(SavesStep.Phase.ENDED, 8, null, null, null, synced = 12, locked = 0, needs = 0).button); assertFalse(SavesStep.onUnlock(SavesStep.Phase.ENDED, 8, 0))
        for (phase in savesPhases - SavesStep.Phase.ENDED) { assertNull(SavesStep.strip(phase, 8, "RetroArch", 1, 8, synced = 0, locked = 3, needs = 0).button); assertFalse(SavesStep.onUnlock(phase, 8, 3)) }
        assertEquals("Done once, for every emulator", UnlockRows.LINE)
    }

    @Test
    fun `the cards of the last step are Home's own cards, each with the mark Home gives it`() {
        val home = listOf(HomePage.Card("retroarch", "RetroArch", Sign.SYNCED, 5), HomePage.Card("dolphin", "Dolphin", Sign.NEEDS, 3), HomePage.Card("ppsspp", "PPSSPP", Sign.CHECKING))
        val ended = SavesStep.cards(home, SavesStep.Phase.ENDED, inHand = null, done = emptySet())
        assertEquals(home.map { Triple(it.id, it.name, it.sign) }, ended.map { Triple(it.id, it.name, it.sign) })
        assertTrue(ended.none { it.dim })
        // Before the sync no card claims anything; during it only an emulator that was looked at carries its mark.
        assertTrue(SavesStep.cards(home, SavesStep.Phase.OPEN, null, emptySet()).all { it.sign == null && !it.dim })
        val during = SavesStep.cards(home, SavesStep.Phase.SYNCING, inHand = "Dolphin", done = setOf("RetroArch"))
        assertEquals(listOf(Sign.SYNCED, Sign.CHECKING, null), during.map { it.sign }); assertEquals(listOf(false, false, true), during.map { it.dim })
        // In every state they are the same emulators in the same order: none is added and none left out.
        for (phase in savesPhases) assertEquals(home.map { it.id to it.name }, SavesStep.cards(home, phase, "Dolphin", setOf("RetroArch")).map { it.id to it.name })
    }

    // ---- PR-SETUP-4 ----

    @Test
    fun `with no internet the server setup's card says so and has Retry, and nothing is said that is not true yet`() {
        assertEquals(HelperPage.Card("No internet", button = "Retry"), HelperPage.card(HelperFetch.State.NoInternet))
        assertEquals(HelperPage.Card("No room on this handheld", button = "Retry"), HelperPage.card(HelperFetch.State.Failed("No room on this handheld")))
        for (state in listOf(HelperFetch.State.NoInternet, HelperFetch.State.Failed("Download failed"))) {
            // No steps to follow with a file that is not there, and nothing is waited for.
            assertTrue(HelperPage.steps(state).isEmpty()); assertNull(HelperPage.strip(state, found = false))
            // With no internet he says so; for any other failure he says only that he could not fetch it.
            assertEquals(Mood.ALERT to (if (state == HelperFetch.State.NoInternet) "I can't reach the internet." else "I couldn't fetch the setup."), HelperPage.disko(state, found = false))
            assertEquals(Main("Continue", false), HelperPage.main(found = false))
        }
        // Retry is on the card only then.
        assertEquals(listOf(HelperFetch.State.NoInternet, HelperFetch.State.Failed("No room on this handheld")), fetches.filter { HelperPage.card(it).button != null })
        assertTrue(fetches.all { HelperPage.card(it).button in setOf(null, "Retry") })
    }

    // ---- PR-SCREEN-1, PR-SCREEN-2 ----

    @Test
    fun `a number beside a word is the number of games behind it, in any library`() {
        val random = java.util.Random(23)
        repeat(300) {
            val games = library(random)
            // A tile counts what a tick downloads, a missing console every game of it that the server lacks.
            val tiles = LibraryTiles.tiles(games, { true }, emptyMap(), MoveState())
            assertEquals(games.filter { it.onServer }.map { it.system }.toSet(), tiles.map { it.system }.toSet())
            for (tile in tiles) {
                val lacks = games.filter { it.system == tile.system && !it.here }
                if (lacks.isEmpty()) assertEquals(LibraryTiles.Kind.HERE to games.count { it.system == tile.system && it.here && it.onServer }, tile.kind to tile.games)
                else assertEquals(Triple(LibraryTiles.Kind.OPEN, lacks.size, lacks.sumOf { it.sizeBytes }), Triple(tile.kind, tile.games, tile.bytes))
            }
            for (line in LibraryTiles.missing(games)) assertEquals(games.count { it.system == line.system && it.here && !it.onServer }, line.games)
        }
    }

    @Test
    fun `a button that would do nothing is not on the page`() {
        // A permission already given, a server with no account to connect to.
        assertNull(AccessStep.button(given = true)); assertEquals("Allow", AccessStep.button(given = false))
        assertNull(ServerStep.button(FoundServer("http://192.0.2.5:8080", "5.5.2", fresh = true))); assertEquals("Connect", ServerStep.button(FoundServer("http://192.0.2.5:8080", "5.5.2")))
        // A step of Unlock that is done has its tick and no button, in every state of the five.
        for (unlocked in either) for (developer in either) for (wireless in either) for (wifi in either) for (notifications in either)
            for (row in UnlockRows.rows(unlocked, developer, wireless, wifi, notifications)) if (row.ticked) { assertNull(row.button, "row ${row.number}"); assertEquals("", row.line) }
        // Opened from Settings with nothing chosen, the game library page has no main button at all.
        for (phase in libraryPhases) assertNull(LibraryStep.main(phase, ticked = false, fits = true, inSetup = false))
        // The strip of a page has a button only where pressing it does something: retry a server not reached, Unlock.
        assertEquals("Retry", LibraryStep.strip(LibraryStep.Phase.NOT_REACHED, 0, null)!!.button)
        for (phase in libraryPhases - LibraryStep.Phase.NOT_REACHED) assertNull(LibraryStep.strip(phase, 12, 12)?.button)
    }

    @Test
    fun `while a page works its strip shows the bar, and at rest it does not`() {
        for (phase in libraryPhases) assertEquals(phase == LibraryStep.Phase.READING || phase == LibraryStep.Phase.COMPARING, LibraryStep.strip(phase, 12, 12)?.bar == true, "$phase")
        for (phase in savesPhases) for (inHand in listOf(null, "RetroArch")) assertEquals(phase == SavesStep.Phase.SYNCING, SavesStep.strip(phase, 4, inHand, 1, 4, synced = 3, locked = 0, needs = 0).bar, "$phase")
        for (found in 0..3) { assertTrue(ServerStep.strip(searching = true, found = found).bar); assertFalse(ServerStep.strip(searching = false, found = found).bar) }
        assertEquals(listOf(false, true, false, false, false), fetches.map { HelperPage.card(it).bar })
        // The helper's page waits with the bar until the server is found.
        assertTrue(HelperPage.strip(HelperFetch.State.Fetched, found = false)!!.bar); assertFalse(HelperPage.strip(HelperFetch.State.Fetched, found = true)!!.bar)
        // And the main button is not lit while the work it waits for goes on.
        assertFalse(SavesStep.main(SavesStep.Phase.SYNCING, 4).lit); assertFalse(SavesStep.backLit(SavesStep.Phase.SYNCING))
        for (phase in listOf(LibraryStep.Phase.READING, LibraryStep.Phase.COMPARING)) assertFalse(LibraryStep.main(phase, ticked = false, fits = true, inSetup = true)!!.lit)
    }
}
