package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.LocalGame
import io.github.anakin06labs.pixelrelay.core.RemoteFile
import io.github.anakin06labs.pixelrelay.core.RemoteRom
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Set up game library (PR-SETUP-3, PR-SETUP-4.4, PR-PROJECT-2.2): what goes with the helper, how the server's set-up helper
 * is fetched, and a folder whose console is not known. The talk with the helper is HelperTalkTest. Every name in here is made up.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GameLibraryTest {
    private fun source(name: String) = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/$name").readText().replace("\r\n", "\n")
    private fun part(file: String, signature: String) = source(file).substringAfter(signature).substringBefore("\n}\n")

    private val card = "/storage/1A2B-3C4D/ROMs"
    private fun here(system: String, file: String, bytes: Long = 1L shl 20) = LibraryGame(system, file.substringBeforeLast('.'), LocalGame(system, file, "$card/$system/$file", bytes), null)
    private fun both(system: String, file: String) = LibraryGame(system, file.substringBeforeLast('.'), LocalGame(system, file, "$card/$system/$file", 1L shl 20), RemoteRom(file.hashCode().toLong(), system, file.substringBeforeLast('.'), file, 1L shl 20))
    private fun there(platform: String, file: String, bytes: Long = 1L shl 20, single: Boolean = true) =
        LibraryGame(io.github.anakin06labs.pixelrelay.core.Systems.canon(platform), file.substringBeforeLast('.'), null, RemoteRom(file.hashCode().toLong(), platform, file.substringBeforeLast('.'), file, bytes, singleFile = single))

    // ---- PR-SETUP-3.8: what goes with the helper ----

    @Test
    fun `every game the server lacks goes to the server, only the ticked consoles' games come here, and a game that is several files here stays`() {
        val disc = LibraryGame("psx", "Disc Game (USA)", LocalGame("psx", "Disc Game (USA).cue", "$card/psx/Disc Game (USA).cue", 700, singleFile = false, members = listOf("Disc Game (USA).bin")), null)
        val games = listOf(here("gba", "Mine (USA) [!].gba", 40), here("nds", "Über Spiel.nds", 77), both("gba", "On Both.gba"), disc, there("snes", "Só Lá.sfc", 8), there("gc", "Cube.rvz", 9), there("psx", "Two Discs", 900, single = false))
        val content = GamePackage.build(games, setOf("snes", "psx"), console = { if (it == "nds") "nintendo-ds" else it }, parts = { listOf(RemoteFile(1, "a.chd", "", 500), RemoteFile(2, "b.chd", "", 400)) })
        assertEquals(listOf("$card/gba/Mine (USA) [!].gba" to "gba", "$card/nds/Über Spiel.nds" to "nintendo-ds"), content.upload.map { it.path to it.console })
        assertEquals(listOf("Two Discs" to 2, "Só Lá.sfc" to 0), content.download.map { it.rom.fileName to it.parts.size })
        assertEquals(117L, content.upBytes); assertEquals(908L, content.downBytes)
    }

    // ---- PR-SETUP-3.9: counting what arrives ----

    // ---- PR-SETUP-3.8, PR-SETUP-3.9: the helper's page while games move ----

    // ---- PR-SETUP-4.4 to 4.6: fetching the server setup ----

    @Test
    fun `the server setup is fetched from the project's page into the handheld's storage, kept when it is the newest, and without it the page goes no further than Retry`() {
        assertEquals("https://github.com/anakin06-labs/PixelRelay/releases/latest/download/PixelRelay-Server-Setup.cmd", HelperFetcher.address(ServerGuideWords.ADDRESS))
        var body = "@echo off\r\nrem a made-up server setup, first\r\n".toByteArray(); var tag = "\"one\""; var gets = 0
        // A made-up page on this machine alone: the newest file under one address, which leads on to where the file is.
        val web = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), 0), 0)
        web.createContext("/latest/PixelRelay-Server-Setup.cmd") { ask -> ask.responseHeaders.add("Location", "/files/helper"); ask.sendResponseHeaders(302, -1); ask.close() }
        web.createContext("/files/helper") { ask -> gets++; ask.responseHeaders.add("ETag", tag); ask.sendResponseHeaders(200, body.size.toLong()); ask.responseBody.use { it.write(body) } }
        web.createContext("/gone") { ask -> ask.sendResponseHeaders(404, -1); ask.close() }
        web.createContext("/broken") { ask -> ask.sendResponseHeaders(500, -1); ask.close() }
        web.start()
        val at = "http://127.0.0.1:${web.address.port}"
        try {
            val storage = Files.createTempDirectory("shared").toFile(); val folder = File(storage, "PixelRelay"); val scratch = File(Files.createTempDirectory("cache").toFile(), "helper")
            var mark: String? = null; val shown = mutableListOf<File>()
            fun fetcher(address: String) = HelperFetcher(address, folder, scratch, { mark }, { mark = it }, { shown += it }, start = { it() })
            val file = File(folder, "PixelRelay-Server-Setup.cmd")
            // No such file on the page: the internet is there and the file is not, and that is what is said, with "Retry". Nothing is put into the storage. The app carries no copy.
            val gone = fetcher("$at/gone").fetchNow()
            assertEquals(HelperFetch.State.Failed("File not found"), gone); assertFalse(file.exists())
            assertEquals(HelperPage.Card("File not found", button = "Retry"), HelperPage.card(gone)); assertEquals(emptyList(), HelperPage.steps(gone))
            assertEquals("I couldn't fetch the setup.", HelperPage.disko(gone, false).second)
            // The page answers with something else than the file or "not found": the download failed.
            assertEquals(HelperFetch.State.Failed("Download failed"), fetcher("$at/broken").fetchNow())
            assertEquals(listOf("File not found", "File not found", "Download failed", "Download failed"), listOf(404, 410, 500, 403).map(HelperFetcher::refused))
            assertEquals(HelperPage.Card("No internet", button = "Retry"), HelperPage.card(HelperFetch.State.NoInternet)); assertEquals(emptyList(), HelperPage.steps(HelperFetch.State.NoInternet))
            // Fetched: the file is in the folder a PC shows, whole, and handed to Android's index.
            val fetch = fetcher("$at/latest/PixelRelay-Server-Setup.cmd")
            fetch.fetch()
            assertEquals(HelperFetch.State.Fetched, fetch.state.value)
            assertTrue(file.readBytes().contentEquals(body)); assertEquals(listOf(file), shown); assertNotNull(mark)
            assertEquals(listOf("PixelRelay-Server-Setup.cmd"), folder.list()!!.toList()); assertFalse(scratch.exists())
            // Opened again with the newest already here: it is kept, and not written again.
            file.setLastModified(1_000_000_000_000)
            assertEquals(HelperFetch.State.Fetched, fetch.fetchNow()); assertEquals(1_000_000_000_000, file.lastModified()); assertEquals(2, shown.size)
            // A newer one on the page: fetched again, in the place of the old one.
            body = "@echo off\r\nrem a made-up server setup, second and longer\r\n".toByteArray(); tag = "\"two\""
            assertEquals(HelperFetch.State.Fetched, fetch.fetchNow()); assertTrue(file.readBytes().contentEquals(body))
            // The file was taken away on the handheld: fetched again, though the page says the same.
            file.delete()
            assertEquals(HelperFetch.State.Fetched, fetch.fetchNow()); assertTrue(file.readBytes().contentEquals(body))
            // No internet: nothing answers. The page goes no further than "Retry"; the file from before is not what the page shows.
            web.stop(0)
            assertEquals(HelperFetch.State.NoInternet, fetch.fetchNow())
            fetch.fetch(); assertEquals(HelperFetch.State.NoInternet, fetch.state.value)
        } finally { runCatching { web.stop(0) } }
        // Any other reason is said as the one reason, with "Retry".
        assertEquals(listOf("No room on this handheld", "Download failed"), listOf(HelperFetcher.NO_ROOM, HelperFetcher.FAILED))
        // Nothing of it is packed into the app.
        assertFalse("PixelRelay-Server-Setup" in File("build.gradle.kts").readText(), "the app carries the server setup")
        assertFalse(File("src/main/assets").walkTopDown().any { it.name.startsWith("PixelRelay-Server-Setup") }, "the app carries the server setup")
    }

    // ---- PR-PROJECT-2.2: a folder whose console is not known ----

    @Test
    fun `a folder whose console the app cannot tell has a row of its own with Choose, and one press on the list of consoles answers it`() {
        // In setup it is asked about before the tiles, once the games were read and compared, and can be left as it is: "Next" is lit.
        assertEquals(LibraryStep.Phase.UNKNOWN, LibraryStep.phase(asked = false, read = 2214, compared = true, tried = true, unknown = true))
        assertEquals(LibraryStep.Phase.TILES, LibraryStep.phase(asked = false, read = 2214, compared = true, tried = true, unknown = false))
        assertEquals(LibraryStep.Phase.READING, LibraryStep.phase(asked = true, read = null, compared = true, tried = false, unknown = true))
        assertEquals(Main("Next", true), LibraryStep.main(LibraryStep.Phase.UNKNOWN, ticked = false, fits = true, inSetup = true))
        assertEquals(LibraryStep.At.UNKNOWN, LibraryStep.highlight(LibraryStep.Phase.UNKNOWN, null, true))
        assertEquals("Which console are these for?", LibraryStep.disko(LibraryStep.Phase.UNKNOWN).second)
        // The strip, the games folder's row with its count, and the folder's own row.
        assertEquals(Strip("2,214 games found · 1 folder needs its console"), LibraryStep.found(2214, 1)); assertEquals(Strip("40 games found · 2 folders need their console"), LibraryStep.found(40, 2))
        assertEquals("SD card/ROMs · 2,200 games, 14 consoles", LibraryStep.folderLine("/storage/1A2B-3C4D/ROMs", 2200, 14)); assertEquals("Internal storage/Games · 1 game, 1 console", LibraryStep.folderLine("/storage/emulated/0/Games", 1, 1))
        assertEquals("ROMs/misc", LibraryStep.unknownName("/storage/1A2B-3C4D/ROMs/misc")); assertEquals("14 games · console not known", LibraryStep.unknownLine(14))
        // The list: every system the app knows, by its name written out, in order.
        val consoles = LibraryStep.consoles()
        assertEquals(io.github.anakin06labs.pixelrelay.core.Systems.ids.toSet(), consoles.map { it.first }.toSet()); assertEquals(consoles.map { it.second.lowercase() }.sorted(), consoles.map { it.second.lowercase() })
        assertTrue("gba" to "Game Boy Advance" in consoles && "psx" to "PlayStation" in consoles)
        // One press: the console is kept for that folder, and the games are read and compared again.
        val page = part("GameLibrary.kt", "internal fun ConsolePage(")
        assertTrue("engine.library.chooseConsole(folder, console.first)" in page && "session.compare()" in page)
        val library = source("Library.kt")
        assertTrue("RomFolders.scanAny(folder, chosen)" in library && "RomFolders.unknown(root, chosen)" in library && "val chosen = consoles()" in library)
        // Opened from Settings, where there is no "Next", the folder's row stands under the tiles.
        val rows = part("Setup.kt", "private fun LibraryPage(")
        assertTrue("unknown = inSetup && unknown.isNotEmpty() && !session.passedUnknown" in rows && Regex("unknownRows\\(\\)").findAll(rows).count() == 2)
        assertTrue("phase == LibraryStep.Phase.UNKNOWN -> session.passedUnknown = true" in rows)
    }

    // ---- PR-SETUP-3.12, PR-SCREEN-5: from Settings ----

    @Test
    fun `Set up game library and the server step open from Settings by themselves, and a games folder is chosen in the folder browser`() {
        // The row is there, and opens the page of setup, with no step counter and no "Next".
        assertEquals("library", SettingsParts.libraryPage())
        val main = source("MainActivity.kt")
        assertTrue("\"library\" -> SetupLibraryPage(engine, { go(FolderBrowser.gamesRoute(it)) }) { up() }" in main)
        assertTrue("LibraryPage(engine, session, null, back, null, folders)" in part("Setup.kt", "fun SetupLibraryPage("))
        assertNull(LibraryStep.main(LibraryStep.Phase.TILES, ticked = false, fits = true, inSetup = false)); assertEquals(Main("Download", true), LibraryStep.main(LibraryStep.Phase.TILES, ticked = true, fits = true, inSetup = false))
        // "Change" and "Connect" on Address open the server step of setup, by itself.
        assertTrue("\"server\" -> SetupServerPage(engine, refresh, { up(); refresh++ }) { refresh++ }" in main)
        assertFalse("fun ServerScreen(" in source("Settings.kt"))
        // The bottom card does not come up over either.
        assertFalse(BottomCards.onPage("library")); assertFalse(BottomCards.onPage("server"))
        // A games folder's "Change" opens the folder browser at that folder's place in the list; "Choose" and "Add folder" open it to add one.
        val folders = listOf("/storage/1A2B-3C4D/ROMs", "/storage/emulated/0/Games")
        assertEquals("browse|@games|/storage/emulated/0/Games", SettingsParts.folderPage("folder:1", folders)); assertEquals("browse|@games|/storage/1A2B-3C4D/ROMs", SettingsParts.folderPage("folder:0", folders))
        assertEquals("browse|@games", SettingsParts.folderPage("Add folder", folders)); assertEquals("browse|@games", SettingsParts.folderPage("folder:0", emptyList()))
        assertTrue("open(SettingsParts.folderPage(row.id, engine.library.romsRoots.map { it.path }))" in source("Settings.kt"))
        // In setup the same browser opens from the step's own rows, with the folder's card at its foot.
        val setup = part("Setup.kt", "fun Onboarding(")
        assertTrue("LibraryPage(engine, session, SetupSteps.LIBRARY, backward, forward) { sub = FolderBrowser.gamesRoute(it) }" in setup && "else -> SetupBrowser(engine, page.substringAfter('|'), leave)" in setup)
        val browser = part("BottomCard.kt", "internal fun SetupBrowser(")
        assertTrue("BrowsePage(engine, which, \"Setup\", back)" in browser && "BottomCardHost(" in browser)
    }

    @Test
    fun `the server setup is fetched from somewhere else only by a debug build, and only from this handheld itself`() {
        val own = "http://127.0.0.1:8793/PixelRelay-Server-Setup.cmd"
        assertEquals(own, HelperFetcher.trial(own, debuggable = true))
        assertNull(HelperFetcher.trial(own, debuggable = false), "a build that is published takes no other address")
        for (other in listOf("http://192.0.2.10:8793/PixelRelay-Server-Setup.cmd", "https://example.com/PixelRelay-Server-Setup.cmd", "http://127.0.0.1.example.com:80/x", "http://127.0.0.1:8793/a/../b", "", null))
            assertNull(HelperFetcher.trial(other, debuggable = true), "$other")
    }
}
