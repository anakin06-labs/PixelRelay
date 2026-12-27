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

    /** Every state the game library page can come to rest in once it has looked: by what was found and compared. */
    private fun rested(): List<LibraryStep.Phase> = (0..2).flatMap { folders -> either.flatMap { compared -> either.flatMap { tried -> either.map { unknown -> Triple(folders, compared to tried, unknown) } } } }
        .filter { it.second.first || it.second.second }.map { (folders, done, unknown) -> LibraryStep.phase(asked = false, read = null, folders = folders, compared = done.first, tried = done.second, unknown = unknown) }

    // ---- PR-SETUP-1 ----

    @Test
    fun `the games folder is asked for only when none was found, and a folder that was found is stated with its count`() {
        for (asked in either) for (read in listOf(null, 0, 40)) for (folders in 0..2) for (compared in either) for (tried in either) for (unknown in either) {
            val phase = LibraryStep.phase(asked, read, folders, compared, tried, unknown)
            val none = !asked && folders == 0 && (tried || compared)
            assertEquals(none, phase == LibraryStep.Phase.NO_FOLDER, "asked $asked, read $read, folders $folders, compared $compared, tried $tried, unknown $unknown")
            // Only there is the highlight on the row that picks a folder, and only there does Disko ask.
            for (mover in either) for (inSetup in either) assertEquals(none, LibraryStep.highlight(phase, null, chosen = false, mover = mover, inSetup = inSetup) == LibraryStep.At.FOLDER)
            assertEquals(none, LibraryStep.disko(phase).second == "Where are your games?")
        }
        assertEquals(Strip("No games folder found"), LibraryStep.strip(LibraryStep.Phase.NO_FOLDER, here = 0, read = null))
        // Found: where it is, and how many games of how many consoles are in it.
        assertEquals("Internal storage/ROMs · 396 games, 12 consoles", LibraryStep.folderLine("/storage/emulated/0/ROMs", 396, 12))
        assertEquals("SD card/Games · 1 game, 1 console", LibraryStep.folderLine("/storage/1A2B-3C4D/Games", 1, 1))
        assertEquals(Strip("1,204 games on this handheld"), LibraryStep.strip(LibraryStep.Phase.ROWS, here = 1_204, read = null))
    }

    @Test
    fun `the game library step moves games only when the player chose some, and with nothing chosen it never offers to`() {
        for (phase in libraryPhases) for (mover in either) for (inSetup in either) {
            assertTrue(LibraryStep.main(phase, chosen = false, mover = mover, inSetup = inSetup)?.text != "Move games", "$phase, nothing chosen")
            val chosen = LibraryStep.main(phase, chosen = true, mover = mover, inSetup = inSetup)
            assertEquals(phase == LibraryStep.Phase.ROWS && mover, chosen == Main("Move games", true), "$phase, mover $mover")
        }
        // Nothing is chosen to start with: a row with games to move has "Choose", and "Change" only once something is.
        assertEquals("Choose", LibraryStep.button(12, chosen = false, mover = true)); assertEquals("Change", LibraryStep.button(12, chosen = true, mover = true))
    }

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
    fun `games that are on both sides are counted and have nothing to press`() {
        val all = (1..9).map { both(if (it % 2 == 0) "gba" else "snes", "Game $it") }
        val numbers = LibraryStep.numbers(all)
        assertEquals(listOf(9, 9, 0, 0), listOf(numbers.here, numbers.both, numbers.upload, numbers.download))
        assertTrue(MoveChoice.lines(all, upload = true).isEmpty()); assertTrue(MoveChoice.lines(all, upload = false).isEmpty())
        assertEquals("9 games", LibraryStep.both(9)); assertEquals("Nothing to upload", LibraryStep.upload(0)); assertEquals("Nothing to download", LibraryStep.download(0))
        for (chosen in either) for (mover in either) assertNull(LibraryStep.button(0, chosen, mover))
        // With nothing to move, the highlight is on "Next" in setup: there is no other thing to do.
        assertEquals(LibraryStep.At.MAIN, LibraryStep.highlight(LibraryStep.Phase.ROWS, numbers, chosen = false, mover = true, inSetup = true))
        // In any library, a game on both sides is on neither list of what can move.
        val random = java.util.Random(11)
        repeat(200) {
            val games = library(random)
            for (game in games.filter { it.here && it.onServer }) { assertFalse(GamePackage.offered(game, upload = true)); assertFalse(GamePackage.offered(game, upload = false)) }
        }
    }

    @Test
    fun `nothing the game library step or the helper's page says names a time`() {
        val lines = listOf(MoveChoice.Line("gba", "Game Boy Advance", 120, 900L shl 20), MoveChoice.Line("psx", "PlayStation", 14, 9L shl 30))
        val said = mutableListOf<String>()
        fun strip(strip: Strip?) { if (strip != null) said += listOfNotNull(strip.text, strip.count, strip.button) }
        for (phase in libraryPhases) for (here in listOf(0, 1, 396)) for (read in listOf(null, 0, 12, 4_000)) { strip(LibraryStep.strip(phase, here, read)); for (chosen in either) said += LibraryStep.disko(phase, chosen).second }
        for (n in listOf(0, 1, 2, 4_000)) {
            said += listOf(LibraryStep.both(n), LibraryStep.upload(n), LibraryStep.download(n), LibraryStep.chosen(n, 4_000, 3), LibraryStep.unknownLine(n), LibraryStep.moved(n).second, MoveChoice.head(true, n), MoveChoice.head(false, n))
            strip(LibraryStep.found(n, 2)); said += LibraryStep.folderLine("/storage/emulated/0/ROMs", n, 3)
        }
        for (ticked in listOf(emptySet(), setOf("gba"), setOf("gba", "psx"))) for (free in listOf(null, 1L shl 30, 64L shl 30)) { strip(MoveChoice.footStrip(lines, ticked, free)); said += MoveChoice.main(lines, ticked, free).text }
        for (state in fetches) for (found in either) {
            HelperPage.card(state).let { said += listOfNotNull(it.line, it.button, it.address) }
            strip(HelperPage.strip(state, found)); said += HelperPage.steps(state); said += HelperPage.disko(state, found).second; said += HelperPage.main(found).text
        }
        assertTrue(said.size > 150)
        // No count of seconds, minutes or hours, and no word that promises when.
        val time = Regex("(?i)\\b(\\d+ ?(s|sec|secs|seconds?|m|min|mins|minutes?|h|hrs?|hours?)|seconds?|minutes?|hours?|remaining|eta|soon|shortly|left|until|by \\d)\\b")
        assertEquals(emptyList(), said.filter { time.containsMatchIn(it) }.distinct())
        // The check itself tells a time when it sees one.
        for (timed in listOf("About 5 min left", "2 minutes remaining", "Ready in 30 s", "Done soon")) assertTrue(time.containsMatchIn(timed), timed)
    }

    @Test
    fun `the game library step is passed with nothing moved, whatever it found`() {
        // While it reads and compares, "Next" waits; once it rests, in any state, it is lit with nothing chosen.
        for (phase in libraryPhases) for (mover in either)
            assertEquals(Main("Next", phase != LibraryStep.Phase.READING && phase != LibraryStep.Phase.COMPARING), LibraryStep.main(phase, chosen = false, mover = mover, inSetup = true), "$phase")
        val rested = rested()
        assertEquals(setOf(LibraryStep.Phase.NO_FOLDER, LibraryStep.Phase.UNKNOWN, LibraryStep.Phase.ROWS, LibraryStep.Phase.NOT_REACHED), rested.toSet())
        for (phase in rested) assertEquals(Main("Next", true), LibraryStep.main(phase, chosen = false, mover = true, inSetup = true), "$phase")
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
    fun `with no internet the helper's card says so and has Retry, and nothing is said that is not true yet`() {
        assertEquals(HelperPage.Card("No internet", button = "Retry"), HelperPage.card(HelperFetch.State.NoInternet))
        assertEquals(HelperPage.Card("No room on this handheld", button = "Retry"), HelperPage.card(HelperFetch.State.Failed("No room on this handheld")))
        for (state in listOf(HelperFetch.State.NoInternet, HelperFetch.State.Failed("Download failed"))) {
            // No steps to follow with a helper that is not there, and nothing is waited for.
            assertTrue(HelperPage.steps(state).isEmpty()); assertNull(HelperPage.strip(state, found = false))
            // With no internet he says so; for any other failure he says only that he could not fetch it.
            assertEquals(Mood.ALERT to (if (state == HelperFetch.State.NoInternet) "I can't reach the internet." else "I couldn't fetch my helper."), HelperPage.disko(state, found = false))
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
            val numbers = LibraryStep.numbers(games)
            assertEquals(games.count { it.here }, numbers.here); assertEquals(numbers.here, numbers.both + numbers.upload)
            assertEquals(games.size, numbers.both + numbers.upload + numbers.download)
            // The lists opened from the two rows hold exactly the games their numbers counted, by system and by size.
            for (upload in either) {
                val lines = MoveChoice.lines(games, upload)
                assertEquals(if (upload) numbers.upload else numbers.download, lines.sumOf { it.games })
                val all = lines.map { it.system }.toSet()
                assertEquals(lines.sumOf { it.games }, MoveChoice.games(lines, all)); assertEquals(0, MoveChoice.games(lines, emptySet()))
                val bytes = games.filter { if (upload) it.here && !it.onServer else !it.here && it.onServer }.sumOf { (if (upload) it.local?.sizeBytes else it.rom?.sizeBytes) ?: 0L }
                assertEquals(bytes, MoveChoice.bytes(lines, all))
                for (line in lines) assertEquals(games.count { it.system == line.system && GamePackage.offered(it, upload) }, line.games)
            }
        }
    }

    @Test
    fun `a button that would do nothing is not on the page`() {
        // A permission already given, a server with no account to connect to, a row with no games, a row nothing can move.
        assertNull(AccessStep.button(given = true)); assertEquals("Allow", AccessStep.button(given = false))
        assertNull(ServerStep.button(FoundServer("http://192.0.2.5:8080", "5.5.2", fresh = true))); assertEquals("Connect", ServerStep.button(FoundServer("http://192.0.2.5:8080", "5.5.2")))
        for (chosen in either) { assertNull(LibraryStep.button(0, chosen, mover = true)); assertNull(LibraryStep.button(40, chosen, mover = false)) }
        // A step of Unlock that is done has its tick and no button, in every state of the five.
        for (unlocked in either) for (developer in either) for (wireless in either) for (wifi in either) for (notifications in either)
            for (row in UnlockRows.rows(unlocked, developer, wireless, wifi, notifications)) if (row.ticked) { assertNull(row.button, "row ${row.number}"); assertEquals("", row.line) }
        // Opened from Settings with nothing chosen, the game library page has no main button at all.
        for (phase in libraryPhases) for (mover in either) assertNull(LibraryStep.main(phase, chosen = false, mover = mover, inSetup = false))
        // The strip of a page has a button only where pressing it does something: retry a server not reached, Unlock.
        assertEquals("Retry", LibraryStep.strip(LibraryStep.Phase.NOT_REACHED, 0, null).button)
        for (phase in libraryPhases - LibraryStep.Phase.NOT_REACHED) assertNull(LibraryStep.strip(phase, 12, 12).button)
    }

    @Test
    fun `while a page works its strip shows the bar, and at rest it does not`() {
        for (phase in libraryPhases) assertEquals(phase == LibraryStep.Phase.READING || phase == LibraryStep.Phase.COMPARING, LibraryStep.strip(phase, 12, 12).bar, "$phase")
        for (phase in savesPhases) for (inHand in listOf(null, "RetroArch")) assertEquals(phase == SavesStep.Phase.SYNCING, SavesStep.strip(phase, 4, inHand, 1, 4, synced = 3, locked = 0, needs = 0).bar, "$phase")
        for (found in 0..3) { assertTrue(ServerStep.strip(searching = true, found = found).bar); assertFalse(ServerStep.strip(searching = false, found = found).bar) }
        assertEquals(listOf(false, true, false, false, false), fetches.map { HelperPage.card(it).bar })
        // The helper's page waits with the bar until the server is found.
        assertTrue(HelperPage.strip(HelperFetch.State.Fetched, found = false)!!.bar); assertFalse(HelperPage.strip(HelperFetch.State.Fetched, found = true)!!.bar)
        // And the main button is not lit while the work it waits for goes on.
        assertFalse(SavesStep.main(SavesStep.Phase.SYNCING, 4).lit); assertFalse(SavesStep.backLit(SavesStep.Phase.SYNCING))
        for (phase in listOf(LibraryStep.Phase.READING, LibraryStep.Phase.COMPARING)) assertFalse(LibraryStep.main(phase, chosen = false, mover = true, inSetup = true)!!.lit)
    }
}
