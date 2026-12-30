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
    fun `where saves were passed over, the last step does not say that all is set`() {
        fun strip(needs: Int, passed: Int?, locked: Int = 0) = SavesStep.strip(SavesStep.Phase.ENDED, 5, null, null, null, synced = 84, locked = locked, needs = needs, passed = passed)
        fun disko(needs: Int, passed: Int?, locked: Int = 0) = SavesStep.disko(SavesStep.Phase.ENDED, 5, locked, needs, passed).second
        assertEquals(Strip("84 saves synced · 2 saves not synced", sign = Sign.AWAY), strip(0, 2)); assertEquals("Saves sync by themselves now.", disko(0, 2))
        assertEquals(Strip("84 saves synced", sign = Sign.AWAY), strip(0, null)); assertEquals("Saves sync by themselves now.", disko(0, null))
        // A decision goes before, and both are counted. Emulators that are locked go before both.
        assertEquals(Strip("84 saves synced · 3 saves not synced", sign = Sign.NEEDS), strip(1, 2)); assertEquals("One save needs you. I'll show you on Home.", disko(1, 2))
        assertEquals(Strip("84 saves synced · 4 emulators locked by Android", button = "Unlock"), strip(0, 2, locked = 4)); assertEquals("Android locks some saves. Unlock them?", disko(0, 2, locked = 4))
        assertEquals(Strip("84 saves synced", sign = Sign.SYNCED), strip(0, 0)); assertEquals("All set. Saves sync by themselves now.", disko(0, 0))
    }

    @Test
    fun `where the server lacks games of this handheld, the last step names them and offers the helper, and never says that all is set`() {
        fun strip(synced: Int, missing: Int, locked: Int = 0, needs: Int = 0) = SavesStep.strip(SavesStep.Phase.ENDED, 5, null, null, null, synced, locked, needs, 0, missing)
        fun disko(missing: Int, locked: Int = 0, needs: Int = 0) = SavesStep.disko(SavesStep.Phase.ENDED, 5, locked, needs, 0, missing).second
        assertEquals(Strip("23 games · Missing on server", sign = Sign.AWAY, button = "Use helper"), strip(0, 23)); assertEquals(Strip("84 saves synced · 23 games missing on server", sign = Sign.AWAY, button = "Use helper"), strip(84, 23))
        assertEquals("1 game · Missing on server", strip(0, 1).text); assertEquals("1 save synced · 1 game missing on server", strip(1, 1).text); assertEquals("Your server needs these games.", disko(23))
        // Unlock comes first; a decision is asked about on Home, after setup.
        assertEquals("Unlock", strip(84, 23, locked = 2).button); assertEquals("Android locks some saves. Unlock them?", disko(23, locked = 2)); assertEquals("Use helper", strip(84, 23, needs = 1).button); assertEquals("Your server needs these games.", disko(23, needs = 1))
        for (missing in 1..3) for (synced in 0..2) for (locked in 0..2) for (needs in 0..2) for (passed in listOf(null, 0, 2)) {
            assertTrue(SavesStep.strip(SavesStep.Phase.ENDED, 5, null, null, null, synced, locked, needs, passed, missing).sign != Sign.SYNCED); assertFalse("All set" in SavesStep.disko(SavesStep.Phase.ENDED, 5, locked, needs, passed, missing).second)
        }
        // Saves that were passed over go by themselves: the games need the player.
        assertEquals("84 saves synced · 23 games missing on server", SavesStep.strip(SavesStep.Phase.ENDED, 5, null, null, null, 84, 0, 0, 2, 23).text)
        // A card does not say that there is no save yet, where it is the game that is missing.
        val home = listOf(HomePage.Card("retroarch", "RetroArch", Sign.WAITING), HomePage.Card("ppsspp", "PPSSPP", Sign.SYNCED), HomePage.Card("dolphin", "Dolphin", Sign.WAITING))
        assertEquals(listOf(null, Sign.SYNCED, Sign.WAITING), SavesStep.cards(home, SavesStep.Phase.ENDED, null, emptySet(), lacking = setOf("retroarch", "ppsspp")).map { it.sign })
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
    fun `where emulators are locked, Unlock is offered on the last step once, for all of them together`() {
        for (locked in 1..6) {
            val strip = SavesStep.strip(SavesStep.Phase.ENDED, emulators = 8, inHand = null, step = null, of = null, synced = 12, locked = locked, needs = 2)
            assertEquals("Unlock", strip.button)
            assertEquals("12 saves synced · " + (if (locked == 1) "1 emulator locked by Android" else "$locked emulators locked by Android"), strip.text)
            assertEquals("Android locks some saves. Unlock them?", SavesStep.disko(SavesStep.Phase.ENDED, 8, locked, needs = 2).second)
        }
        // With none locked it is not offered, and it is not offered before the sync has been through.
        assertNull(SavesStep.strip(SavesStep.Phase.ENDED, 8, null, null, null, synced = 12, locked = 0, needs = 0).button)
        for (phase in savesPhases - SavesStep.Phase.ENDED) assertNull(SavesStep.strip(phase, 8, "RetroArch", 1, 8, synced = 0, locked = 3, needs = 0, missing = 2).button)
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
        val during = SavesStep.cards(home, SavesStep.Phase.SYNCING, inHand = "dolphin", done = setOf("retroarch"))
        assertEquals(listOf(Sign.SYNCED, Sign.CHECKING, null), during.map { it.sign }); assertEquals(listOf(false, false, true), during.map { it.dim })
        // Two emulators installed under one name are two: only the one that was looked at has its mark.
        val alike = listOf(HomePage.Card("dolphin", "Emulator", Sign.SYNCED), HomePage.Card("ppsspp", "Emulator", Sign.NEEDS), HomePage.Card("azahar", "Emulator", Sign.SYNCED))
        assertEquals(listOf(Sign.SYNCED, Sign.CHECKING, null), SavesStep.cards(alike, SavesStep.Phase.SYNCING, inHand = "ppsspp", done = setOf("dolphin")).map { it.sign })
        // In every state they are the same emulators in the same order: none is added and none left out.
        for (phase in savesPhases) assertEquals(home.map { it.id to it.name }, SavesStep.cards(home, phase, "dolphin", setOf("retroarch")).map { it.id to it.name })
    }

    // ---- PR-SETUP-4 ----

    @Test
    fun `with no internet and no whole file the helper's card says so and has Retry, and nothing is said that is not true yet`() {
        assertEquals(HelperPage.Card("No internet connection", button = "Retry"), HelperPage.card(HelperFetch.State.NoInternet))
        assertEquals(HelperPage.Card("No room on this handheld", button = "Retry"), HelperPage.card(HelperFetch.State.Failed("No room on this handheld")))
        for (state in listOf(HelperFetch.State.NoInternet, HelperFetch.State.Failed("Download failed"))) {
            // No steps to follow with a file that is not there, and nothing is waited for.
            assertTrue(HelperPage.steps(state).isEmpty()); assertNull(HelperPage.strip(state, HelperPage.Server.NONE))
            // The reason stands on the card; Disko says what goes on.
            assertEquals("I'll try again.", HelperPage.disko(state, HelperPage.Server.NONE).second)
            assertEquals(Main("Continue", false), HelperPage.main(HelperPage.Server.NONE))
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
            val tiles = LibraryTiles.tiles(games, emptyMap(), MoveState())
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
        // Opened from Settings there is nothing to skip and nowhere to go on to: the game library page has neither, in no state.
        for (phase in libraryPhases) for (side in 0..1) for (begun in either) for (page in pages) LibraryStep.foot(phase, page, side, begun, helper = true, inSetup = false).let { foot ->
            assertNull(foot.second, "$phase"); assertTrue(foot.main?.text in setOf(null, "Use helper", "Download"), "$phase: ${foot.main}")
        }
        // The strip of a page has a button only where pressing it does something: retry a server not reached, Unlock.
        assertEquals("Retry", LibraryStep.strip(LibraryStep.Phase.NOT_REACHED, 0, null)!!.button)
        for (phase in libraryPhases - LibraryStep.Phase.NOT_REACHED) assertNull(LibraryStep.strip(phase, 12, 12)?.button)
    }

    @Test
    fun `while a page works its strip shows the bar, and at rest it does not`() {
        for (phase in libraryPhases) assertEquals(phase == LibraryStep.Phase.READING || phase == LibraryStep.Phase.COMPARING, LibraryStep.strip(phase, 12, 12)?.bar == true, "$phase")
        for (phase in savesPhases) for (inHand in listOf(null, "RetroArch")) assertEquals(phase == SavesStep.Phase.SYNCING, SavesStep.strip(phase, 4, inHand, 1, 4, synced = 3, locked = 0, needs = 0).bar, "$phase")
        // With no server found the search goes on, also in the pause between two of them.
        for (found in 0..3) { assertTrue(ServerStep.strip(searching = true, found = found).bar); assertEquals(found == 0, ServerStep.strip(searching = false, found = found).bar) }
        assertEquals(listOf(false, true, false, false, false), fetches.map { HelperPage.card(it).bar })
        // The helper's page waits with the bar until the server is found.
        for (server in HelperPage.Server.entries) assertEquals(server != HelperPage.Server.THERE, HelperPage.strip(HelperFetch.State.Fetched, server)!!.bar)
        // And the main button is not lit while the work it waits for goes on.
        assertFalse(SavesStep.main(SavesStep.Phase.SYNCING, 4).lit); assertFalse(SavesStep.backLit(SavesStep.Phase.SYNCING))
    }

    /** A page of consoles in every way it can stand: to download, all in place, missing on the server, empty, with one ticked, too large, or on their way. */
    private val pages: List<LibraryTiles.Page> = run {
        fun page(games: List<LibraryGame>, picked: Set<String> = emptySet(), free: Long? = null, going: Map<String, LibraryTiles.Going> = emptyMap(), folder: Boolean = true) = LibraryTiles.Page(LibraryTiles.tiles(games, going, MoveState()), LibraryTiles.missing(games), folder, picked, free, 0, MoveState())
        val some = listOf(both("gba", "One"), there("gba", "Two"), there("psx", "Three"), here("nds", "Four"))
        listOf(page(some), page(some, setOf("gba")), page(some, setOf("gba"), free = 10), page(some, going = mapOf("gba" to LibraryTiles.Going(1, 0, false, 9))), page(some, setOf("psx"), going = mapOf("gba" to LibraryTiles.Going(1, 0, false, 9))),
            page(listOf(both("gba", "One"))), page(listOf(both("gba", "One"), here("nds", "Four"))), page(emptyList()), page(some, folder = false))
    }

    @Test
    fun `Set up game library is skipped or done, one button at most is what comes next, and Next stands there only once nothing is left to skip`() {
        fun foot(page: LibraryTiles.Page, side: Int = 0, begun: Boolean = false) = LibraryStep.foot(LibraryStep.Phase.TILES, page, side, begun, helper = true, inSetup = true).let { listOfNotNull(it.second?.text, it.main?.let { main -> if (main.lit) main.text else "(${main.text})" }) }
        val (open, ticked, large, going, more) = pages; val (whole, partly, empty) = pages.drop(5)
        assertEquals(listOf("Skip", "Use helper"), foot(open)); assertEquals(listOf("Skip", "Download"), foot(ticked)); assertEquals(listOf("Skip", "(Download)"), foot(large)); assertEquals(listOf("Skip", "Use helper"), foot(empty)); assertEquals(listOf("Skip", "Use helper"), foot(partly))
        assertEquals(listOf("Next"), foot(going)); assertEquals(listOf("Next"), foot(whole)); assertEquals(listOf("Next"), foot(open, begun = true)); assertEquals(listOf("Next", "Download"), foot(more))
        // The other tab has the helper, whatever is ticked on the first.
        for (page in listOf(open, ticked, large)) assertEquals(listOf("Skip", "Use helper"), foot(page, side = 1))
        // One at the most has the accent. Nothing holds the player there but the reading and the comparing, while "Next" is dim.
        for (phase in libraryPhases) for (page in pages) for (side in 0..1) for (begun in either) LibraryStep.foot(phase, page, side, begun, helper = true, inSetup = true).let { foot ->
            assertFalse(foot.second?.next == true); assertEquals(phase != LibraryStep.Phase.READING && phase != LibraryStep.Phase.COMPARING, listOfNotNull(foot.main, foot.second).any { it.lit && it.text in setOf("Skip", "Next") }, "$phase")
        }
        // As it opens the highlight is on what comes next, and on "Create folder" where there is no games folder.
        assertEquals(LibraryStep.At.MAIN, LibraryStep.highlight(LibraryStep.Phase.TILES, open)); assertEquals(LibraryStep.At.CREATE, LibraryStep.highlight(LibraryStep.Phase.TILES, pages.last()))
        assertFalse(LibraryStep.foot(LibraryStep.Phase.TILES, pages.last(), 0, false, helper = true, inSetup = true).main!!.next)
        assertEquals("Missing games? My helper copies them.", LibraryStep.disko(LibraryStep.Phase.TILES, open).second); assertEquals("Pick what you want here.", LibraryStep.disko(LibraryStep.Phase.TILES, open, onTile = true).second); assertEquals("Your server has more games.", LibraryStep.disko(LibraryStep.Phase.TILES, open, inSetup = false).second)
        assertEquals("Games on your PC? My helper copies them.", LibraryStep.disko(LibraryStep.Phase.TILES, empty).second); assertEquals("Your server needs these.", LibraryStep.disko(LibraryStep.Phase.TILES, partly).second); assertEquals("Good pick.", LibraryStep.disko(LibraryStep.Phase.TILES, ticked).second); assertEquals("They come while we go on.", LibraryStep.disko(LibraryStep.Phase.TILES, going).second); assertEquals("These aren't on your server.", LibraryStep.disko(LibraryStep.Phase.TILES, ticked, side = 1).second)
    }
}
