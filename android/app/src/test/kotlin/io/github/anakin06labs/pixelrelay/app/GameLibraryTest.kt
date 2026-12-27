package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.LocalGame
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
 * The game library over the cable (PR-SETUP-3, PR-SETUP-4.4, PR-PROJECT-2.2, PR-PROJECT-2.7): the one package the app
 * writes for the helper on the PC, what the helper's page says while games move, how what arrives is counted, how the
 * helper is fetched, and a folder whose console is not known. Every name in here is made up.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GameLibraryTest {
    private fun source(name: String) = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/$name").readText().replace("\r\n", "\n")
    private fun part(file: String, signature: String) = source(file).substringAfter(signature).substringBefore("\n}\n")
    private fun quoted(file: String): List<String> = source(file).lines().filter { it.trim().let { line -> !line.startsWith("//") && !line.startsWith("*") && !line.startsWith("/*") } }
        .flatMap { line -> Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(line).map { it.groupValues[1] }.toList() }

    private val card = "/storage/1A2B-3C4D/ROMs"
    private fun here(system: String, file: String, bytes: Long = 1L shl 20) = LibraryGame(system, file.substringBeforeLast('.'), LocalGame(system, file, "$card/$system/$file", bytes), null)
    private fun both(system: String, file: String) = LibraryGame(system, file.substringBeforeLast('.'), LocalGame(system, file, "$card/$system/$file", 1L shl 20), RemoteRom(file.hashCode().toLong(), system, file.substringBeforeLast('.'), file, 1L shl 20))
    private fun there(platform: String, file: String, bytes: Long = 1L shl 20, single: Boolean = true) =
        LibraryGame(io.github.anakin06labs.pixelrelay.core.Systems.canon(platform), file.substringBeforeLast('.'), null, RemoteRom(file.hashCode().toLong(), platform, file.substringBeforeLast('.'), file, bytes, singleFile = single))

    private val names = listOf("Plain Game (USA).gba", "Brackets [T+Fr] [!] (Europe).gba", "Rock & Roll & More (Japan).gba", "Pokémon Édition Ünïcode – 日本語 (France).gba", "Quote \" and \\ slash.gba")

    private fun content(up: Set<String> = setOf("gba"), down: Set<String> = setOf("snes")): GamePackage.Content {
        val games = names.map { here("gba", it, 4_194_304) } + here("nds", "Other (USA).nds", 77) + both("gba", "On Both.gba") + both("nds", "Both Too.nds") +
            there("snes", "Só Lá (Europe).sfc", 8_388_608) + there("gc", "Cube Game (USA).rvz", 123) + there("psx", "Two Discs (USA)", 900, single = false)
        return GamePackage.build(
            games, up, down, listOf(card, "/storage/emulated/0/Games"), made = 1_798_350_000_000, handheld = "Made-up Handheld \"X\"",
            console = { mapOf("gba" to "gba", "nds" to "nintendo-ds")[it] ?: it }, to = { "$card/" + io.github.anakin06labs.pixelrelay.core.Systems.folderName(it) },
            parts = { listOf("Two Discs (USA) (Disc 1).chd", "Two Discs (USA) (Disc 2).chd", "sub/Two Discs (USA).m3u") },
        )
    }

    // ---- PR-SETUP-3.8, PR-PROJECT-2.7: the package ----

    @Test
    fun `the package names every game missing on the server and every game the server alone has, each with whether it was chosen, field by field`() {
        val content = content()
        val read = org.json.JSONObject(GamePackage.json(content))
        // The head: the form's number, the run, when it was made, the handheld, its games folders and where each is, the games on both.
        assertEquals(setOf("package", "run", "made", "handheld", "folders", "onBoth", "upload", "download"), read.keys().asSequence().toSet())
        assertEquals(1, read.getInt("package")); assertEquals("games", read.getString("run")); assertEquals(1_798_350_000_000, read.getLong("made"))
        assertEquals("Made-up Handheld \"X\"", read.getString("handheld")); assertEquals(2, read.getInt("onBoth"))
        val folders = read.getJSONArray("folders")
        assertEquals(listOf(card to "sd", "/storage/emulated/0/Games" to "internal"), (0 until folders.length()).map { folders.getJSONObject(it).let { one -> one.getString("path") to one.getString("storage") } })
        // Upload: EVERY game on the handheld that the server lacks, with its place, its size, the server's folder name, and whether its system was ticked.
        val upload = read.getJSONArray("upload").let { all -> (0 until all.length()).map(all::getJSONObject) }
        assertEquals(names.size + 1, upload.size)
        for (one in upload) assertEquals(setOf("path", "bytes", "console", "chosen"), one.keys().asSequence().toSet())
        // Names with spaces, brackets, ampersands, letters of other alphabets, a quote and a backslash come out as they went in.
        assertEquals(names.map { "$card/gba/$it" }.toSet(), upload.filter { it.getBoolean("chosen") }.map { it.getString("path") }.toSet())
        for (one in upload.filter { it.getString("path").endsWith(".gba") }) { assertEquals(4_194_304L, one.getLong("bytes")); assertEquals("gba", one.getString("console")) }
        val notChosen = upload.single { !it.getBoolean("chosen") }
        assertEquals(listOf<Any>("$card/nds/Other (USA).nds", 77L, "nintendo-ds"), listOf(notChosen.getString("path"), notChosen.getLong("bytes"), notChosen.getString("console")))
        // Download: EVERY game the server alone has, by its file's name in the server's own folder, with the handheld folder it goes to.
        val download = read.getJSONArray("download").let { all -> (0 until all.length()).map(all::getJSONObject) }
        for (one in download) assertEquals(setOf("file", "bytes", "console", "to", "chosen", "parts"), one.keys().asSequence().toSet())
        assertEquals(listOf("Cube Game (USA).rvz", "Two Discs (USA)", "Só Lá (Europe).sfc"), download.map { it.getString("file") })
        val snes = download.single { it.getBoolean("chosen") }
        assertEquals(listOf<Any>("Só Lá (Europe).sfc", 8_388_608L, "snes", "$card/snes", 0), listOf(snes.getString("file"), snes.getLong("bytes"), snes.getString("console"), snes.getString("to"), snes.getJSONArray("parts").length()))
        // The console is the server's folder name ("gc"), and the place is the handheld's folder for that system.
        val cube = download.single { it.getString("file").startsWith("Cube") }
        assertEquals(listOf<Any>("gc", "$card/gc", false), listOf(cube.getString("console"), cube.getString("to"), cube.getBoolean("chosen")))
        // The numbers are numbers and the ticks are true or false, not words.
        val text = GamePackage.json(content)
        assertTrue("\"bytes\": 4194304," in text && "\"chosen\": true" in text && "\"chosen\": false" in text && "\"made\": 1798350000000," in text)
        // The letters of other alphabets are written as themselves, in UTF-8.
        assertTrue("Pokémon Édition Ünïcode – 日本語 (France).gba" in text)
        // With nothing ticked the package still names every game, none of them chosen.
        val none = content(emptySet(), emptySet())
        assertEquals(0, none.up); assertEquals(0, none.down); assertEquals(content.upload.size, none.upload.size); assertEquals(content.download.size, none.download.size)
        assertEquals(names.size, content.up); assertEquals(1, content.down)
    }

    @Test
    fun `a game that is several files on the handheld is not offered for upload, and a chosen game the server keeps as a folder lists its files`() {
        val disc = LibraryGame("psx", "Disc Game (USA)", LocalGame("psx", "Disc Game (USA).cue", "$card/psx/Disc Game (USA).cue", 700, singleFile = false, members = listOf("Disc Game (USA).bin")), null)
        val one = here("psx", "One File (USA).chd")
        assertFalse(GamePackage.offered(disc, upload = true)); assertTrue(GamePackage.offered(one, upload = true))
        // A game on both, or on the server only, is not for upload; a game here is not for download.
        assertFalse(GamePackage.offered(both("psx", "Both.chd"), true)); assertFalse(GamePackage.offered(there("psx", "There.chd"), true)); assertFalse(GamePackage.offered(one, false))
        assertTrue(GamePackage.offered(there("psx", "There.chd"), false))
        // It is not on the list of systems to tick, and in the package it is named and never chosen.
        assertEquals(listOf(MoveChoice.Line("psx", "PlayStation", 1, 1L shl 20)), MoveChoice.lines(listOf(disc, one), upload = true))
        val built = GamePackage.build(listOf(disc, one), setOf("psx"), emptySet(), listOf(card), 1, "Handheld", { it }, { "$card/$it" }, { error("not asked") })
        assertEquals(listOf("$card/psx/Disc Game (USA).cue" to false, "$card/psx/One File (USA).chd" to true), built.upload.map { it.path to it.chosen })
        // A game the server keeps as a folder: its files are listed when it is chosen, and asked for only then.
        val chosen = content(down = setOf("psx")).download.single { it.chosen }
        assertEquals(listOf("Two Discs (USA) (Disc 1).chd", "Two Discs (USA) (Disc 2).chd", "sub/Two Discs (USA).m3u"), chosen.parts)
        assertEquals(emptyList(), content(down = setOf("snes")).download.single { it.file == "Two Discs (USA)" }.parts)
        val parts = org.json.JSONObject(GamePackage.json(content(down = setOf("psx")))).getJSONArray("download").let { all -> (0 until all.length()).map(all::getJSONObject) }.single { it.getBoolean("chosen") }.getJSONArray("parts")
        assertEquals("sub/Two Discs (USA).m3u", parts.getString(2))
    }

    @Test
    fun `writing the package replaces the old one, takes the app's old result file away, and hands both to Android's index`() {
        val folder = File(Files.createTempDirectory("shared").toFile(), "PixelRelay")
        assertEquals(listOf("PixelRelay", "package.json", "helper-result.json", "PixelRelay-Helper.cmd", ".pixelrelay-partial"), listOf(GamePackage.FOLDER, GamePackage.FILE, GamePackage.RESULT, GamePackage.HELPER, GamePackage.PARTIAL))
        val first = GamePackage.write(folder, content())
        assertEquals(listOf(File(folder, "package.json"), File(folder, "helper-result.json")), first)
        assertEquals(GamePackage.json(content()), File(folder, "package.json").readText(Charsets.UTF_8))
        // The helper's result for that package.
        File(folder, "helper-result.json").writeText("{ \"package\": 1, \"made\": 1798350000000, \"toServer\": 3, \"toHandheld\": 1, \"passedOver\": 2, \"left\": [ { \"name\": \"A.gba\", \"why\": \"x\" } ] }")
        assertEquals(GamePackage.Result(1_798_350_000_000, 3, 1, 2, 1), GamePackage.result(folder))
        // A new package: the old one is replaced, and the old result is gone.
        val next = content(up = emptySet()).copy(made = 1_798_350_999_000)
        GamePackage.write(folder, next)
        assertEquals(1_798_350_999_000, org.json.JSONObject(File(folder, "package.json").readText()).getLong("made"))
        assertFalse(File(folder, "helper-result.json").exists()); assertNull(GamePackage.result(folder))
        assertEquals(listOf("package.json"), folder.list()!!.toList())
        // A result of another form, or one that cannot be read, says nothing.
        File(folder, "helper-result.json").writeText("{ \"package\": 2, \"made\": 1 }"); assertNull(GamePackage.result(folder))
        File(folder, "helper-result.json").writeText("not json"); assertNull(GamePackage.result(folder))
        // The page hands what was written to Android's index, and the helper's file too.
        assertTrue("visible(GamePackage.write(folder(), content))" in source("GameLibrary.kt") && "MediaScannerConnection.scanFile(" in source("GameLibrary.kt"))
        assertTrue("remember(mark); visible(file)" in source("GameMove.kt"))
    }

    // ---- PR-SETUP-3.9: counting what arrives ----

    @Test
    fun `games arriving are counted in the handheld's own games folders, and a name ending in pixelrelay-partial is not a game`() {
        val roms = Files.createTempDirectory("roms").toFile()
        fun down(file: String, parts: List<String> = emptyList(), chosen: Boolean = true) = GamePackage.Down(file, 10, "snes", File(roms, "snes").path, chosen, parts)
        val had = File(roms, "snes/Had Before (USA).sfc").apply { parentFile.mkdirs(); writeText("x") }
        val content = GamePackage.Content(1, "Handheld", emptyList(), 0, emptyList(), listOf(down("One (USA).sfc"), down("Two & Three (Europe).sfc"), down("Folder Game", listOf("a.chd", "sub/b.m3u")), down("Not Chosen.sfc", chosen = false), down("Had Before (USA).sfc")))
        val run = GamePackage.run(content, emptyList())
        assertEquals(setOf(had.path), run.hadFiles); assertEquals(5 - 1, content.down)
        assertEquals(0, GamePackage.arrived(run))
        // Still arriving: under the partial name it is no game.
        File(roms, "snes/One (USA).sfc.pixelrelay-partial").writeText("half")
        assertEquals(0, GamePackage.arrived(run))
        File(roms, "snes/One (USA).sfc.pixelrelay-partial").renameTo(File(roms, "snes/One (USA).sfc"))
        assertEquals(1, GamePackage.arrived(run))
        // A game of several files has arrived when every file of it has.
        File(roms, "snes/Folder Game/a.chd").apply { parentFile.mkdirs(); writeText("a") }; File(roms, "snes/Folder Game/sub/b.m3u.pixelrelay-partial").apply { parentFile.mkdirs(); writeText("b") }
        assertEquals(1, GamePackage.arrived(run))
        File(roms, "snes/Folder Game/sub/b.m3u").writeText("b")
        assertEquals(2, GamePackage.arrived(run))
        // One that was not chosen, and a file that was there before the helper ran, are not counted.
        File(roms, "snes/Not Chosen.sfc").writeText("n")
        assertEquals(2, GamePackage.arrived(run))
        // The count is made by looking in the folders, on the helper's page, and nothing passes from the helper while it works.
        val page = part("GameLibrary.kt", "internal fun MoveHelperPage(")
        assertTrue("GamePackage.arrived(run)" in page)
    }

    @Test
    fun `the uploaded games are counted as the server reports them, after the app asks it to look through its games`() {
        val content = GamePackage.Content(5, "Handheld", emptyList(), 0, listOf(
            GamePackage.Up("$card/gba/Sent One (USA).gba", 1, "gba", true), GamePackage.Up("$card/gba/Sent Two [!].gba", 1, "gba", true),
            GamePackage.Up("$card/gba/Same Name.gba", 1, "gba", true), GamePackage.Up("$card/nds/Not Chosen.nds", 1, "nds", false),
        ), emptyList())
        fun rom(platform: String, file: String) = RemoteRom(file.hashCode().toLong(), platform, file.substringBeforeLast('.'), file)
        // A game of that name the server listed before the helper ran says nothing of the helper's work.
        val before = listOf(rom("gba", "Same Name.gba"), rom("gba", "Elsewhere.gba"))
        val run = GamePackage.run(content, before)
        assertEquals(0, GamePackage.reported(run, before))
        // Counted by the folder and the name it was sent to. The same name under another console is another game.
        assertEquals(1, GamePackage.reported(run, before + rom("gba", "Sent One (USA).gba") + rom("snes", "Sent Two [!].gba") + rom("nds", "Not Chosen.nds")))
        // The server lists a game only once it has looked through its games: it is asked to, and its list is read when that is over.
        val listed = before.toMutableList(); val copied = mutableListOf(rom("gba", "Sent One (USA).gba")); var scans = 0; var over = false
        val report = UploadReport(run, scan = { scans++; over = false; "job$scans" }, ended = { over.also { if (it) { listed += copied; copied.clear() } } }, roms = { listed.toList() }, apart = 20_000)
        assertEquals(0, report.step(100_000)); assertEquals(1, scans)
        // While the server still looks, it is not asked again.
        assertEquals(0, report.step(101_000)); assertEquals(0, report.step(130_000)); assertEquals(1, scans)
        over = true
        assertEquals(1, report.step(131_000)); assertEquals(2, scans)
        // Not sooner than twenty seconds after the last time it was asked.
        over = true; copied += rom("gba", "Sent Two [!].gba")
        assertEquals(2, report.step(132_000)); assertEquals(2, scans)
        assertEquals(2, report.step(140_000)); assertEquals(2, scans)
        assertEquals(2, report.step(152_000)); assertEquals(3, scans)
        // At the helper's end it is asked once more and waited for.
        val late = UploadReport(run, scan = { scans++; "late" }, ended = { true.also { listed += rom("gba", "Same Name.gba") } }, roms = { listed.toList() })
        assertEquals(2, late.settle(tries = 3, pause = {}))
        // A server that does not answer leaves the count as it was, and stops nothing.
        val away = UploadReport(run, scan = { error("away") }, ended = { error("away") }, roms = { error("away") })
        assertEquals(0, away.step(1_000_000)); assertEquals(0, away.settle(tries = 1, pause = {}))
        // The page asks through the server's own call for it.
        assertTrue("client.startScan(" in part("GameLibrary.kt", "fun scan(") && "engine.client().taskEnded(it)" in part("GameLibrary.kt", "internal fun MoveHelperPage("))
    }

    // ---- PR-SETUP-3.8, PR-SETUP-3.9: the helper's page while games move ----

    @Test
    fun `the helper's page for games says what moves, asks for USB debugging while it is off, and counts the games arriving`() {
        assertEquals("Moving games over the cable", MovePage.LINE)
        assertEquals("184 to upload · 212 to download", MovePage.head(184, 212)); assertEquals("1,184 to upload", MovePage.head(1184, 0)); assertEquals("212 to download", MovePage.head(0, 212))
        // Step 1 carries the line and "Open" while USB debugging is off, and neither when it is on.
        assertEquals("USB debugging is off" to "Open", MovePage.usb(on = false)); assertNull(MovePage.usb(on = true))
        val fetched = HelperFetch.State.Fetched
        val waiting = MovePage.Progress(down = 212, arrived = 0, up = 184, reported = 0)
        // Waiting: the strip with its bar, "Continue" dim, Back lit.
        assertEquals(Strip("Waiting for the helper", bar = true), MovePage.strip(fetched, waiting, MovePage.End.NONE))
        assertEquals(Main("Continue", false), MovePage.main(MovePage.End.NONE)); assertTrue(MovePage.backLit(waiting, MovePage.End.NONE)); assertNull(MovePage.fraction(waiting))
        assertEquals("One trip to your PC.", MovePage.disko(fetched, waiting, MovePage.End.NONE).second)
        // Until the helper is in the handheld's storage there is nothing to wait for, and the card says how the fetch stands.
        assertNull(MovePage.strip(HelperFetch.State.Fetching, waiting, MovePage.End.NONE)); assertNull(MovePage.strip(HelperFetch.State.NoInternet, waiting, MovePage.End.NONE))
        assertEquals("One moment. Fetching my helper.", MovePage.disko(HelperFetch.State.Fetching, waiting, MovePage.End.NONE).second)
        assertEquals("I can't reach the internet.", MovePage.disko(HelperFetch.State.NoInternet, waiting, MovePage.End.NONE).second)
        // While the helper works: the games arriving, counted, with the bar. Back is dim and B does nothing.
        val arriving = waiting.copy(arrived = 88)
        assertEquals(Strip("Arriving", count = "88 of 212", bar = true), MovePage.strip(fetched, arriving, MovePage.End.NONE))
        assertEquals(88f / 212, MovePage.fraction(arriving)); assertFalse(MovePage.backLit(arriving, MovePage.End.NONE))
        assertEquals("Bringing them over.", MovePage.disko(fetched, arriving, MovePage.End.NONE).second)
        assertEquals(MovePage.End.NONE, MovePage.end(arriving, 7, null, cable = true))
        // The games that were uploaded are counted in the same strip, once those arriving are all here; with only Upload chosen, those alone.
        assertEquals(Strip("Arriving", count = "150 of 184", bar = true), MovePage.strip(fetched, waiting.copy(arrived = 212, reported = 150), MovePage.End.NONE))
        assertEquals(Strip("Arriving", count = "1,020 of 1,184", bar = true), MovePage.strip(fetched, MovePage.Progress(0, 0, 1184, 1020), MovePage.End.NONE))
        assertEquals(88 to 212, MovePage.Progress(212, 88, 0, 0).count)
        // Done: when every chosen game has arrived and the server reports every uploaded one.
        val whole = waiting.copy(arrived = 212, reported = 184)
        assertEquals(MovePage.End.DONE, MovePage.end(whole, 7, null, cable = true)); assertEquals(MovePage.End.NONE, MovePage.end(whole.copy(reported = 183), 7, null, cable = true))
        assertEquals(Strip("Done", sign = Sign.SYNCED), MovePage.strip(fetched, whole, MovePage.End.DONE)); assertEquals(Main("Continue", true), MovePage.main(MovePage.End.DONE))
        assertEquals("All moved. You can unplug me.", MovePage.disko(fetched, whole, MovePage.End.DONE).second); assertTrue(MovePage.backLit(whole, MovePage.End.DONE))
        // Or when the helper's own result names this package: with nothing left it is done, with games left it has stopped.
        assertEquals(MovePage.End.DONE, MovePage.end(arriving, 7, GamePackage.Result(7, 184, 88, 124, 0), cable = true))
        assertEquals(MovePage.End.STOPPED, MovePage.end(arriving, 7, GamePackage.Result(7, 184, 88, 0, 124), cable = true))
        // A result for another package says nothing.
        assertEquals(MovePage.End.NONE, MovePage.end(arriving, 7, GamePackage.Result(6, 1, 1, 0, 5), cable = true))
        // The cable pulled after games had begun to move: stopped. Pulled before anything moved, or when Android does not say: still waiting.
        assertEquals(MovePage.End.STOPPED, MovePage.end(arriving, 7, null, cable = false))
        assertEquals(MovePage.End.NONE, MovePage.end(waiting, 7, null, cable = false)); assertEquals(MovePage.End.NONE, MovePage.end(arriving, 7, null, cable = null))
        // Stopped: how many arrived, no bar, "Continue" lit, Back lit again.
        assertEquals(Strip("Stopped · 88 of 212"), MovePage.strip(fetched, arriving, MovePage.End.STOPPED)); assertEquals(Main("Continue", true), MovePage.main(MovePage.End.STOPPED))
        assertTrue(MovePage.backLit(arriving, MovePage.End.STOPPED)); assertEquals("It stopped early.", MovePage.disko(fetched, arriving, MovePage.End.STOPPED).second)
        // It is the Server step's own card and steps, and the page never leaves by itself.
        val page = part("GameLibrary.kt", "internal fun MoveHelperPage(")
        assertTrue("HelperPage.card(fetched)" in page && "HelperSteps(steps, usb?.first, usb?.second" in page && "HelperSteps(HelperPage.steps(fetched))" in source("Setup.kt"))
        val effects = Regex("LaunchedEffect\\(").findAll(page).count()
        assertEquals(2, effects)
        val runs = page.substringAfter("LaunchedEffect(run) {").substringBefore("\n    }\n")
        for (move in listOf("session.run = null", "onward()", "leave()", "session.moved =")) assertFalse(move in runs, "the helper's page leaves by itself: $move")
        // No time anywhere, and nothing about room on the PC.
        for (words in quoted("GameMove.kt") + quoted("GameLibrary.kt")) assertFalse(Regex("(?i)\\b(minutes?|seconds?|hours?|remaining|room on the PC|free on the PC)\\b").containsMatchIn(words), words)
    }

    // ---- PR-SETUP-4.4 to 4.6: fetching the helper ----

    @Test
    fun `the helper is fetched from the project's page into the handheld's storage, kept when it is the newest, and without it the page goes no further than Retry`() {
        assertEquals("https://github.com/anakin06-labs/PixelRelay/releases/latest/download/PixelRelay-Helper.cmd", HelperFetcher.address(ServerGuideWords.ADDRESS))
        var body = "@echo off\r\nrem a made-up helper, first\r\n".toByteArray(); var tag = "\"one\""; var gets = 0
        // A made-up page on this machine alone: the newest file under one address, which leads on to where the file is.
        val web = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), 0), 0)
        web.createContext("/latest/PixelRelay-Helper.cmd") { ask -> ask.responseHeaders.add("Location", "/files/helper"); ask.sendResponseHeaders(302, -1); ask.close() }
        web.createContext("/files/helper") { ask -> gets++; ask.responseHeaders.add("ETag", tag); ask.sendResponseHeaders(200, body.size.toLong()); ask.responseBody.use { it.write(body) } }
        web.createContext("/gone") { ask -> ask.sendResponseHeaders(404, -1); ask.close() }
        web.createContext("/broken") { ask -> ask.sendResponseHeaders(500, -1); ask.close() }
        web.start()
        val at = "http://127.0.0.1:${web.address.port}"
        try {
            val storage = Files.createTempDirectory("shared").toFile(); val folder = File(storage, "PixelRelay"); val scratch = File(Files.createTempDirectory("cache").toFile(), "helper")
            var mark: String? = null; val shown = mutableListOf<File>()
            fun fetcher(address: String) = HelperFetcher(address, folder, scratch, { mark }, { mark = it }, { shown += it }, start = { it() })
            val file = File(folder, "PixelRelay-Helper.cmd")
            // No such file on the page: the internet is there and the helper is not, and that is what is said, with "Retry". Nothing is put into the storage. The app carries no copy.
            val gone = fetcher("$at/gone").fetchNow()
            assertEquals(HelperFetch.State.Failed("Helper not found"), gone); assertFalse(file.exists())
            assertEquals(HelperPage.Card("Helper not found", button = "Retry"), HelperPage.card(gone)); assertEquals(emptyList(), HelperPage.steps(gone))
            assertEquals("I couldn't fetch my helper.", HelperPage.disko(gone, false).second); assertEquals("I couldn't fetch my helper.", MovePage.disko(gone, MovePage.Progress(0, 0, 0, 0), MovePage.End.NONE).second)
            // The page answers with something else than the file or "not found": the download failed.
            assertEquals(HelperFetch.State.Failed("Download failed"), fetcher("$at/broken").fetchNow())
            assertEquals(listOf("Helper not found", "Helper not found", "Download failed", "Download failed"), listOf(404, 410, 500, 403).map(HelperFetcher::refused))
            assertEquals(HelperPage.Card("No internet", button = "Retry"), HelperPage.card(HelperFetch.State.NoInternet)); assertEquals(emptyList(), HelperPage.steps(HelperFetch.State.NoInternet))
            // Fetched: the file is in the folder a PC shows, whole, and handed to Android's index.
            val fetch = fetcher("$at/latest/PixelRelay-Helper.cmd")
            fetch.fetch()
            assertEquals(HelperFetch.State.Fetched, fetch.state.value)
            assertTrue(file.readBytes().contentEquals(body)); assertEquals(listOf(file), shown); assertNotNull(mark)
            assertEquals(listOf("PixelRelay-Helper.cmd"), folder.list()!!.toList()); assertFalse(scratch.exists())
            // Opened again with the newest already here: it is kept, and not written again.
            file.setLastModified(1_000_000_000_000)
            assertEquals(HelperFetch.State.Fetched, fetch.fetchNow()); assertEquals(1_000_000_000_000, file.lastModified()); assertEquals(2, shown.size)
            // A newer helper on the page: fetched again, in the place of the old one.
            body = "@echo off\r\nrem a made-up helper, second and longer\r\n".toByteArray(); tag = "\"two\""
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
        // Nothing of the helper is packed into the app.
        assertFalse("PixelRelay-Helper" in File("build.gradle.kts").readText(), "the app carries the helper")
        assertFalse(File("src/main/assets").walkTopDown().any { it.name.startsWith("PixelRelay-Helper") }, "the app carries the helper")
    }

    // ---- PR-PROJECT-2.2: a folder whose console is not known ----

    @Test
    fun `a folder whose console the app cannot tell has a row of its own with Choose, and one press on the list of consoles answers it`() {
        // In setup it is asked about before the rows, once the games were read and compared, and can be left as it is: "Next" is lit.
        assertEquals(LibraryStep.Phase.UNKNOWN, LibraryStep.phase(asked = false, read = 2214, folders = 1, compared = true, tried = true, unknown = true))
        assertEquals(LibraryStep.Phase.ROWS, LibraryStep.phase(asked = false, read = 2214, folders = 1, compared = true, tried = true, unknown = false))
        assertEquals(LibraryStep.Phase.READING, LibraryStep.phase(asked = true, read = null, folders = 1, compared = true, tried = false, unknown = true))
        assertEquals(Main("Next", true), LibraryStep.main(LibraryStep.Phase.UNKNOWN, chosen = false, mover = true, inSetup = true))
        assertEquals(LibraryStep.At.UNKNOWN, LibraryStep.highlight(LibraryStep.Phase.UNKNOWN, null, false, true, true))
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
        // Opened from Settings, where there is no "Next", the folder's row stands with the rows.
        val rows = part("Setup.kt", "private fun LibraryPage(")
        assertTrue("unknown = inSetup && unknown.isNotEmpty() && !session.passedUnknown" in rows && Regex("unknownRows\\(\\)").findAll(rows).count() == 2)
        assertTrue("phase == LibraryStep.Phase.UNKNOWN -> session.passedUnknown = true" in rows)
    }

    // ---- PR-SETUP-3.2: the count while reading ----

    @Test
    fun `while the games are read the strip says how many were found so far`() {
        assertEquals(Strip("Reading", count = "1,218 games", bar = true), LibraryStep.strip(LibraryStep.Phase.READING, 0, 1218))
        // The library says the count after each system's folder, and no more often.
        val library = source("Library.kt")
        assertTrue("state.update { it.copy(readSoFar = before + so) }" in library && "readSoFar = null" in library)
        assertTrue("if (session.reading) library.readSoFar?.takeIf { it > 0 } else read" in part("Setup.kt", "private fun LibraryPage("))
        assertNull(LibraryState().readSoFar)
    }

    // ---- PR-SETUP-3.5, 3.6, 3.9: what was chosen, and after the move ----

    @Test
    fun `what was chosen stays on its row, a finished move shows Moved with its numbers, and after a stop what did not move is still chosen`() {
        val gb = 1L shl 30
        val games = listOf(here("gba", "A.gba", gb), here("gba", "B.gba", gb), here("nds", "C.nds", gb), there("snes", "D.sfc", 3 * gb), there("ps2", "E.iso", 61 * gb))
        val up = MoveChoice.lines(games, true); val down = MoveChoice.lines(games, false)
        assertEquals("Which systems?", MoveChoice.DISKO.second)
        // The strip at the foot: what is ticked; for a Download that does not fit, "Not enough room" before it, with the red mark.
        assertEquals(Strip("2 games · 2.0 GB"), MoveChoice.footStrip(up, setOf("gba"), null))
        assertEquals(Strip("1 game · 3.0 GB · 60 GB free"), MoveChoice.footStrip(down, setOf("snes"), 60 * gb))
        assertEquals(Strip("Not enough room", count = "2 games · 64 GB · 60 GB free", sign = Sign.NEEDS), MoveChoice.footStrip(down, setOf("snes", "ps2"), 60 * gb))
        // A system whose games have all moved is no longer chosen: after a stop the rest still is, and nothing has to be chosen again.
        assertEquals(setOf("gba"), MoveChoice.still(up, setOf("gba", "psx"))); assertEquals(emptySet(), MoveChoice.still(up.filter { it.system != "gba" }, setOf("gba")))
        assertEquals("124 of 1,045 · 1 system", LibraryStep.chosen(124, 1045, 1))
        // "Done" keeps the ticks, B drops them; nothing is ticked to start with.
        val choose = part("GameLibrary.kt", "internal fun ChoosePage(")
        assertTrue("onMain = { if (upload) session.upload = ticked else session.download = ticked; leave() }" in choose && "BackHandler { leave() }" in choose)
        assertTrue("var upload by mutableStateOf(setOf<String>())" in source("Setup.kt") && "var download by mutableStateOf(setOf<String>())" in source("Setup.kt"))
        // Another games folder: what was chosen is dropped.
        assertTrue("if (comparedFolders != null && comparedFolders != folders) { upload = emptySet(); download = emptySet(); moved = null; passedUnknown = false }" in source("Setup.kt"))
        // After a finished move: the group is "Moved", its rows "Uploaded" and "Downloaded" with their numbers, and Disko says how many.
        assertEquals(listOf("Moved", "Uploaded", "Downloaded"), listOf(LibraryStep.MOVED, LibraryStep.UPLOADED, LibraryStep.DOWNLOADED))
        assertEquals("396 games moved. Nice.", LibraryStep.moved(396).second); assertEquals("1 game moved. Nice.", LibraryStep.moved(1).second)
        val helper = part("GameLibrary.kt", "internal fun MoveHelperPage(")
        assertTrue("if (end == MovePage.End.DONE) { session.moved = run.content.up to run.content.down; session.upload = emptySet(); session.download = emptySet() }" in helper)
        // The games are read and compared again before the page says it has ended, so the rows it leads back to have the new numbers.
        assertTrue(helper.indexOf("engine.library.refreshNow()") in 0 until helper.indexOf("session.ended = end\n            }"))
        // "Move games" writes the package first; when the server does not say what it holds, that is said, with "Retry".
        val session = source("Setup.kt").substringAfter("fun move() {").substringBefore("\n    }\n")
        assertTrue("mover.move(upload, download)" in session && "if (written == null) notWritten = true" in session)
    }

    // ---- PR-SETUP-3.11, PR-GAME-3: the app itself moves nothing ----

    @Test
    fun `for the game library the app sends no game over the network, moves and deletes no game or save, and draws no PC, cable or server`() {
        val code = source("GameMove.kt") + source("GameLibrary.kt")
        // No call that sends, fetches, moves or removes a game, and none that touches a save.
        for (never in listOf("downloadRom", "library.download(", "uploadRom", "removeHere(", "deleteRecursively", "renameTo(", "library.cancel(", "engine.sync(", "writeSave", "SaveScanner")) assertFalse(never in code, "$never in the game library's code")
        // What it writes and takes away is its own: the package, the helper's result, the helper, and its scratch file.
        val deletes = Regex("[A-Za-z]+\\.delete\\(\\)").findAll(code).map { it.value }.toSet()
        assertEquals(setOf("result.delete()", "scratch.delete()"), deletes)
        val moves = Regex("Files\\.move\\(([a-z]+)\\.toPath\\(\\)").findAll(code).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("fresh", "part"), moves)
        // The only thing asked of the server beyond its lists is to look through its games.
        assertEquals(1, Regex("startScan\\(").findAll(code).count()); assertFalse("postJson" in code || "putFile" in code)
        // The pages draw no PC, cable or server.
        for (prop in listOf("Prop.PC", "Prop.SERVER_ON", "Prop.SERVER_OFF", "Prop.FILE")) assertFalse(prop in source("GameLibrary.kt"), "$prop on a game library page")
    }

    // ---- PR-SETUP-3.12, PR-SCREEN-5: from Settings ----

    @Test
    fun `Set up game library and the server step open from Settings by themselves, and a games folder is chosen in the folder browser`() {
        // The row is there, and opens the page of setup that moves games, with no step counter and no "Next".
        assertEquals("library", SettingsParts.libraryPage())
        val main = source("MainActivity.kt")
        assertTrue("\"library\" -> SetupLibraryPage(engine, { go(FolderBrowser.gamesRoute(it)) }) { up() }" in main)
        assertTrue("LibraryPage(engine, session, null, back, null, folders)" in part("Setup.kt", "fun SetupLibraryPage("))
        assertNull(LibraryStep.main(LibraryStep.Phase.ROWS, chosen = false, mover = true, inSetup = false)); assertEquals(Main("Move games", true), LibraryStep.main(LibraryStep.Phase.ROWS, chosen = true, mover = true, inSetup = false))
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
        val rows = part("Setup.kt", "private fun LibraryPage(")
        assertTrue("onClick = { folders(null) }" in rows && "onClick = { folders(root) }" in rows)
    }

    @Test
    fun `the helper is fetched from somewhere else only by a debug build, and only from this handheld itself`() {
        val own = "http://127.0.0.1:8793/PixelRelay-Helper.cmd"
        assertEquals(own, HelperFetcher.trial(own, debuggable = true))
        assertNull(HelperFetcher.trial(own, debuggable = false), "a build that is published takes no other address")
        for (other in listOf("http://192.0.2.10:8793/PixelRelay-Helper.cmd", "https://example.com/PixelRelay-Helper.cmd", "http://127.0.0.1.example.com:80/x", "http://127.0.0.1:8793/a/../b", "", null))
            assertNull(HelperFetcher.trial(other, debuggable = true), "$other")
    }
}
