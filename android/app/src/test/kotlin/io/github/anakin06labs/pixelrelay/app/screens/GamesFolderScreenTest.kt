package io.github.anakin06labs.pixelrelay.app.screens

import io.github.anakin06labs.pixelrelay.app.Alone
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import io.github.anakin06labs.pixelrelay.app.SetupSteps
import io.github.anakin06labs.pixelrelay.app.Storage
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Games folder on the screen, read and pressed as a player does (docs/ux/uxr/15b_games_folder.py). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GamesFolderScreenTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)
    private val library get() = stage.engine.library
    /** Three games in a console's folder, and 94 of a library that lies deeper. */
    private fun deep(): File = File(stage.sdCard, "Everything").also { top ->
        for (n in 1..3) File(top, "gba/Top $n.gba").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(8) { 1 }) }
        for (n in 1..94) File(top, "lib/old/ROMs/snes/Deep $n.sfc").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(8) { 1 }) }
    }
    private fun into(name: String) { var most = 20; while (!on().startsWith(name) && most-- > 0) stage.press(Key.DOWN); stage.press(Key.A); stage.settle(1_200) }

    @Test
    fun `in setup the browser counts what the app reads after Select, and no more, on both screens`() {
        for (size in Size.entries) {
            step(); val top = deep(); File(stage.sdCard, "Outer/Library/nes/One.nes").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(8) { 1 }) }
            // A folder with a console's folder in it is the games folder itself; of one without, the games folder inside is meant.
            for ((name, said, meant) in listOf(Triple("Everything", "3 games", top), Triple("Outer", "1 game", File(stage.sdCard, "Outer/Library")))) {
                open(size); var most = 9; while (on() != "Browse" && most-- > 0) stage.press(Key.UP); stage.press(Key.A); stage.settle(800); into("SD card"); into(name)
                assertTrue(stage.card()?.words.orEmpty().contains(said) && stage.words().none { it.text == "97 games" }, stage.describe()); stage.picture("reads-$name")
                stage.press(Key.X); stage.until("it is picked") { library.romsRoot == meant }; library.refreshNow(); assertEquals(said.substringBefore(' ').toInt(), library.flow.value.games.count { it.here }, name)
            }
            stage.close()
        }
    }

    @Test
    fun `Add folder counts what the app reads in the folder, and no more`() {
        for (size in Size.entries) {
            stage.library(); library.romsRoots.map { it.path }.forEach(library::removeFolder); val top = deep(); stage.open("browse|@games", size); stage.settle(600); into("SD card"); into("Everything")
            assertTrue(stage.words().count { it.text == "3 games" } == 2 && stage.words().any { it.text == "in the folders below" } && stage.words().none { it.text == "97 games" }, stage.describe()); stage.picture("add-folder")
            stage.press(Key.X); stage.until("it is added") { library.romsRoots == listOf(top) }; library.refreshNow(); assertEquals(3, library.flow.value.games.count { it.here })
            stage.close()
        }
    }

    @After fun close() { stage.close() }

    private fun on() = stage.highlighted()?.name ?: "(nothing)"
    private fun row(folder: File) = stage.things().single { it.pressable && (" " + it.words.replace('\\', '/') + " ").contains(" " + folder.invariantSeparatorsPath + " ") }

    /** In the fourth step of setup, on a card with these folders of games on it beside the scene's own, and none picked. */
    private fun step(vararg more: String, own: Boolean = true) {
        stage.setUp(); library.useFolder(null); library.refreshNow(); stage.engine.store.setupDone = false
        Storage.rootsForTest = listOf(android.os.Environment.getExternalStorageDirectory().apply { mkdirs() }, stage.sdCard)
        if (!own) File(stage.sdCard, "ROMs").renameTo(File(stage.sdCard, "media"))
        for (folder in more) File(stage.sdCard, "$folder/gba/Of ${folder.replace('/', ' ')}.gba").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64) { folder.length.toByte() }) }
        open()
    }
    private fun open(size: Size = Size.NOVA) { stage.open("home", size) { putExtra("setupPage", SetupSteps.FOLDER) }; stage.until("the search has ended") { stage.settle(200); !stage.has("Searching this handheld") }; stage.settle() }
    private fun faults() = LayoutChecks.all(stage)

    // UX-GFOL-12 to UX-GFOL-19, UX-GFOL-32, UX-GFOL-46, UX-SLIB-129
    @Test
    fun `of several folders the one the player picks is the games folder, and back from the next page it is ticked still`() {
        step("Emulation/ROMs"); val picked = File(stage.sdCard, "Emulation/ROMs")
        assertTrue(stage.has("Which is your games folder?"), stage.describe())
        // The rows stand in the order in which the storage names its folders, which is not the same on every computer: the first row is the one that lies highest.
        assertEquals(true, listOf(picked, stage.games).map(::row).minBy { it.bounds.top }.highlighted, stage.describe())
        stage.press(Key.DOWN); stage.press(Key.UP); stage.press(Key.UP); assertEquals("Browse", on()); stage.press(Key.RIGHT); assertEquals("Rescan", on()); stage.press(Key.DOWN)
        // Down from "Rescan" is the first row: the one that is picked is that one, or the one under it.
        if (!row(picked).highlighted) stage.press(Key.DOWN); assertEquals(true, row(picked).highlighted, stage.describe()); stage.press(Key.A); stage.until("it is picked") { library.romsRoot == picked }; stage.settle()
        assertEquals("Next", on(), stage.describe()); assertTrue(stage.has("Got it.")); assertEquals(1, stage.words().count { it.text == "Select" })
        stage.press(Key.A); stage.until("the next page is there") { stage.settle(200); stage.has("SET UP GAME LIBRARY") }; stage.until("its games are read") { library.flow.value.games.any { it.title == "Of Emulation ROMs" && it.here } }
        stage.press(Key.B); stage.settle(); assertTrue(stage.has("GAMES FOLDER"), stage.describe()); assertEquals("Next", on()); assertEquals(1, stage.words().count { it.text == "Select" })
        stage.press(Key.B); stage.settle(); assertTrue(stage.has("ROMM SERVER"), "Back does not lead to Server:\n" + stage.describe())
    }

    // UX-GFOL-20 to UX-GFOL-22
    @Test
    fun `the only folder found is confirmed with Next`() {
        step(); assertTrue(stage.has("Is this the right folder?"), stage.describe()); assertEquals("Next", on()); stage.press(Key.A)
        stage.until("the next page is there") { stage.settle(200); stage.has("SET UP GAME LIBRARY") }; assertEquals(stage.games, library.romsRoot)
    }

    // UX-GFOL-28 to UX-GFOL-35, UX-GFOL-41, UX-GFOL-42, UX-BROW-50 to UX-BROW-53
    @Test
    fun `with none found Browse picks one, and a folder above the games folder leads to the one inside`() {
        step(own = false); assertTrue(stage.has("No games folder found") && stage.has("Skip") && stage.has("Where is your games folder?"), stage.describe()); assertEquals("Browse", on()); assertEquals(emptyList(), faults()); stage.picture("none")
        File(stage.sdCard, "Deep/down/Emulation/ROMs/gba/Deep.gba").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64) { 5 }) }
        fun into(name: String) { var most = 12; while (!on().startsWith(name) && most-- > 0) stage.press(Key.DOWN); assertTrue(on().startsWith(name), "$name: " + stage.describe()); stage.press(Key.A); stage.settle(800) }
        stage.press(Key.A); stage.settle(800); into("SD card"); into("Deep"); into("down"); into("Emulation"); stage.picture("browser"); assertTrue(stage.words().any { it.text == "in the folders below" }, stage.describe()); assertTrue(stage.words().any { it.text.replace('\\', '/') == File(stage.sdCard, "Deep/down/Emulation").invariantSeparatorsPath }, stage.describe())
        stage.press(Key.X); stage.until("the games folder inside is picked") { library.romsRoot == File(stage.sdCard, "Deep/down/Emulation/ROMs") }; stage.settle()
        assertTrue(stage.has("GAMES FOLDER"), stage.describe()); row(File(stage.sdCard, "Deep/down/Emulation/ROMs")); assertEquals("Next", on())
    }

    // UX-GFOL-43
    @Test
    fun `with several games folders in the picked one all are listed, and the player says which`() {
        step(own = false); val (one, two) = listOf("Far/down/Emulation/Mine", "Far/down/Emulation/Other").map { path -> File(stage.sdCard, path).also { File(it, "gba/Game.gba").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64) { 6 }) } } }
        fun into(name: String) { var most = 12; while (!on().startsWith(name) && most-- > 0) stage.press(Key.DOWN); assertTrue(on().startsWith(name), "$name: " + stage.describe()); stage.press(Key.A); stage.settle(800) }
        stage.press(Key.A); stage.settle(800); into("SD card"); into("Far"); into("down"); into("Emulation"); stage.press(Key.X); stage.settle(1_000); assertTrue(stage.has("Which is your games folder?"), stage.describe())
        row(one); var most = 6; while (!row(two).highlighted && most-- > 0) stage.press(Key.DOWN); stage.press(Key.A); stage.until("it is picked") { library.romsRoot == two }; stage.settle()
        // They were one pick: the next one with Browse takes the place of both.
        empty("One"); browse("Deep", "down", "One"); assertEquals(listOf("One"), folders())
    }

    // UX-GFOL-01 to UX-GFOL-11, UX-GFOL-24 to UX-GFOL-27, UX-GFOL-52
    @Test
    fun `every state of the page is whole on both screens, also with a path on two lines`() {
        step(); val found = mutableListOf<String>(); val card = "/storage/1A2B-3C4D"
        for (size in Size.entries) {
            fun look(name: String) { stage.settle(); stage.picture(name); found += faults().map { "$size, $name: $it" } }
            val several = listOf("$card/ROMs", "$card/Emulation/ROMs", "/storage/emulated/0/Roms").map(::File)
            for ((name, folders) in listOf("several" to several, "one" to several.take(1), "none" to emptyList(), "long" to several + File("$card/Handheld games and everything else/All consoles, sorted/ROMs"))) {
                library.useFolder(null); library.lookForTest = { folders }; open(size); look(name)
                if (name == "several") { while (!row(several[1]).highlighted) stage.press(Key.DOWN); stage.press(Key.A); stage.until("picked") { stage.engine.store.romsFolder?.let(::File) == several[1] }; look("picked") }
            }
            library.useFolder(null); val go = java.util.concurrent.CountDownLatch(1); library.lookForTest = { go.await(60, java.util.concurrent.TimeUnit.SECONDS); several.take(1) }
            stage.open("home", size) { putExtra("setupPage", SetupSteps.FOLDER) }; stage.step(1_000); look("first-search"); go.countDown(); stage.until("found") { stage.settle(200); stage.has("Is this the right folder?") }
            val again = java.util.concurrent.CountDownLatch(1); library.lookForTest = { again.await(60, java.util.concurrent.TimeUnit.SECONDS); several.take(1) }; while (on() != "Browse") stage.press(Key.UP); stage.press(Key.RIGHT); stage.press(Key.A); look("rescan"); assertEquals("Next", on()); again.countDown(); stage.until("over") { stage.settle(200); !stage.has("Searching this handheld") }
        }
        assertEquals(emptyList(), found.distinct())
    }

    // PR-SETUP-1.4, PR-GAME-1.1
    @Test
    fun `in the first setup the folder picked is the only one, and the others are found once setup is done`() {
        step("Emulation/ROMs"); val (first, second) = listOf("Emulation/ROMs", "ROMs").map { File(stage.sdCard, it) }
        for (folder in listOf(first, second)) { while (!row(folder).highlighted) stage.press(Key.UP).also { if (on() == "Browse") stage.press(Key.DOWN, 2) }; stage.press(Key.A); stage.until("it is picked") { library.romsRoot == folder }; stage.settle() }
        stage.engine.store.firstSyncDone = true; stage.engine.lookedForFoldersAt = 0; stage.engine.findGamesFolders(); library.refreshNow(); assertEquals(listOf(second), library.linkedRoots)
        stage.engine.store.setupDone = true; stage.engine.lookedForFoldersAt = 0; stage.engine.findGamesFolders(); assertEquals(setOf(first, second), library.linkedRoots.toSet()); assertEquals(second, library.romsRoot)
    }

    @Test
    fun `setup run again on a device with several folders keeps them all, whichever is picked`() {
        step("Emulation/ROMs", "Third"); stage.engine.store.setupDone = true; val all = listOf("ROMs", "Third", "Emulation/ROMs").map { File(stage.sdCard, it) }; all.forEach { library.addFolder(it.path) }; library.refreshNow(); open()
        assertEquals("Next", on()); while (!row(all[2]).highlighted) stage.press(Key.UP); stage.press(Key.A); stage.until("it is picked") { library.romsRoot == all[2] }; stage.settle(); stage.press(Key.A); stage.settle(1_500)
        assertTrue(stage.has("SET UP GAME LIBRARY"), stage.describe()); assertEquals(all.toSet(), library.linkedRoots.toSet()); assertEquals(all[2], library.romsRoot)
    }

    // PR-SETUP-1.4, PR-SETUP-5
    @Test
    fun `another server connected in setup and another folder picked keep the folders the device had, by whichever build it was set up`() {
        step("Emulation/ROMs"); val (old, new) = listOf("ROMs", "Emulation/ROMs").map { File(stage.sdCard, it) }; val store = stage.engine.store
        // As an earlier build left it: set up, and nothing noted of a first sync that went through.
        store.setupDone = true; assertEquals(null, store.text(io.github.anakin06labs.pixelrelay.app.SetupSession.SYNCED_WITH)); library.mainFolder(old.path)
        stage.engine.connect("http://other.test", "token", "this-device", inSetup = true); assertEquals(false, store.setupDone)
        library.mainFolder(new.path); assertEquals(setOf(old, new), library.linkedRoots.toSet()); assertEquals(new, library.romsRoot)
    }

    // PR-GAME-1.11
    @Test
    fun `another folder picked in setup while games come down takes them all, and nothing of them stays in the one before`() {
        step("Emulation/ROMs"); val (first, second) = listOf("Emulation/ROMs", "ROMs").map { File(stage.sdCard, it) }; library.mainFolder(first.path)
        for (n in 1..3) stage.server.games += io.github.anakin06labs.pixelrelay.app.FakeServer.Game(40L + n, "gba", "Far $n"); library.refreshNow(); val had = first.walkTopDown().filter { it.isFile }.toSet()
        val held = java.util.concurrent.CountDownLatch(1); val reached = java.util.concurrent.CountDownLatch(1); stage.server.trouble = { if ("/content/" in it) { reached.countDown(); held.await(10, java.util.concurrent.TimeUnit.SECONDS) }; null }
        library.download(library.flow.value.games.filter { it.title.startsWith("Far") }); assertTrue(reached.await(20, java.util.concurrent.TimeUnit.SECONDS)); library.mainFolder(second.path); held.countDown()
        stage.until("all are in the new folder") { File(second, "gba").list().orEmpty().count { it.startsWith("Far") } == 3 && library.comingDown().isEmpty() }; assertEquals(had, first.walkTopDown().filter { it.isFile }.toSet())
    }

    /** The folders of the rows, by their names, from the top. */
    private fun folders() = stage.things().filter { it.pressable && (it.words.startsWith("SD card ") || it.words.startsWith("Internal ")) }.map { it.words.replace('\\', '/').removeSuffix(" Select").substringAfterLast('/') }
    /** "Browse", from the storages into this folder of the card, and "Select". */
    private fun browse(vararg way: String) {
        var most = 9; while (on() != "Browse" && most-- > 0) stage.press(Key.UP); stage.press(Key.A); stage.settle(800)
        for (name in listOf("SD card") + way) { most = 12; while (!on().startsWith(name) && most-- > 0) stage.press(Key.DOWN); assertTrue(on().startsWith(name), "$name: " + stage.describe()); stage.press(Key.A); stage.settle(800) }
        stage.press(Key.X); stage.until("it is picked") { stage.settle(200); stage.has("GAMES FOLDER") && library.romsRoot == File(stage.sdCard, way.joinToString("/")) }; stage.settle()
    }
    private fun empty(vararg names: String) = names.forEach { File(stage.sdCard, "Deep/down/$it").mkdirs() }

    // UX-SLIB-38, UX-SLIB-81
    @Test
    fun `the first time the library page is opened its consoles are listed once the games in the picked folder were compared, the complete ones last`() {
        step(); stage.server.games += io.github.anakin06labs.pixelrelay.app.FakeServer.Game(300, "psx", "Far Disc", "Far Disc.chd"); library.refreshNow()
        fun top(name: String) = stage.words().single { it.text == name }.bounds.top
        fun order() = listOf("Game Boy Advance", "PlayStation", "Super Nintendo").sortedBy(::top)
        // The folder is picked, and the card is slow: nothing of it was read yet.
        val read = java.util.concurrent.CountDownLatch(1); library.readForTest = { read.await(20, java.util.concurrent.TimeUnit.SECONDS) }
        try {
            assertEquals("Next", on()); stage.press(Key.A); stage.until("the next page is there") { stage.settle(200); stage.has("SET UP GAME LIBRARY") }; stage.settle(1_000)
            assertFalse(stage.words().any { it.text == "PlayStation" }, "consoles are listed before the folder was read:\n" + stage.describe()); assertTrue(stage.has("Reading"), stage.describe())
        } finally { read.countDown(); library.readForTest = null }
        stage.until("the consoles are listed") { stage.settle(200); stage.words().any { it.text == "PlayStation" } }; stage.settle(); stage.picture("rows-first-time")
        assertEquals(listOf("PlayStation", "Game Boy Advance", "Super Nintendo"), order(), stage.describe())
        stage.press(Key.B); stage.settle(); assertTrue(stage.has("GAMES FOLDER")); stage.press(Key.A); stage.until("the consoles are listed again") { stage.settle(200); stage.words().any { it.text == "PlayStation" } }; stage.settle(); assertEquals(listOf("PlayStation", "Game Boy Advance", "Super Nintendo"), order())
    }

    // PR-SETUP-1.4
    @Test
    fun `games copied into the picked folder while setup is open are found with Rescan, and when the same folder is picked again`() {
        step()
        fun toLibrary() { stage.tap(stage.things().single { it.name == "Next" }); stage.until("the consoles are listed") { stage.settle(200); stage.has("SET UP GAME LIBRARY") && stage.things().any { it.name == "Upload" } }; stage.settle(); stage.press(Key.RB); stage.settle() }
        fun back() { stage.press(Key.LB); stage.settle(); stage.press(Key.B); stage.settle(); assertTrue(stage.has("GAMES FOLDER"), stage.describe()) }
        fun copied(n: Int) = File(stage.games, "gba/Copied $n.gba").apply { writeBytes(ByteArray(900 + n) { (it * n).toByte() }); setLastModified(System.currentTimeMillis() - 600_000) }
        toLibrary(); assertTrue(stage.has("None"), stage.describe()); back()
        copied(1); stage.tap(stage.things().single { it.name == "Rescan" }); stage.until("the search has ended") { stage.settle(300); !stage.has("Searching this handheld") }
        toLibrary(); assertTrue(stage.begins("Game Boy Advance 1 game") != null, "Rescan does not read the folder anew:\n" + stage.describe()); back()
        copied(2); stage.tap(row(stage.games)); stage.settle(500); toLibrary(); assertTrue(stage.begins("Game Boy Advance 2 games") != null, "the folder picked again is not read anew:\n" + stage.describe()); back()
        copied(3); browse("ROMs"); toLibrary(); assertTrue(stage.begins("Game Boy Advance 3 games") != null, "the folder picked again with Browse is not read anew:\n" + stage.describe())
    }

    // UX-GFOL-03, UX-GFOL-41
    @Test
    fun `a folder picked with Browse takes the row of the one picked with Browse before, and Rescan keeps the row of the one that is ticked`() {
        step("Emulation/ROMs"); empty("One", "Two", "Three"); val found = folders(); assertEquals(2, found.size)
        for (name in listOf("One", "Two", "Three")) { browse("Deep", "down", name); assertEquals(found + name, folders()); assertEquals("Next", on()) }; stage.picture("browsed-row")
        // One the search found keeps its row, and gets no second one.
        browse("ROMs"); assertEquals(found, folders()); browse("Deep", "down", "Two"); assertEquals(found + "Two", folders())
        fun rescan() { while (on() != "Browse") stage.press(Key.UP); stage.press(Key.RIGHT); stage.press(Key.A); stage.until("the search has ended") { stage.settle(300); !stage.has("Searching this handheld") } }
        rescan(); assertEquals(found + "Two", folders()); assertEquals("Next", on())
        // Not ticked any more, it is gone with the next search.
        while (!row(File(stage.sdCard, "ROMs")).highlighted) stage.press(Key.UP); stage.press(Key.A); stage.until("it is picked") { library.romsRoot == stage.games }; stage.settle(); assertEquals(found + "Two", folders()); rescan(); assertEquals(found, folders())
        assertTrue(stage.has("Pick your games folder"), stage.describe())
    }

    // PR-SETUP-1.4
    @Test
    fun `on a device that was set up a folder that was only passed on the page does not stay in the list, and the main one of before does`() {
        step("Emulation/ROMs"); empty("One", "Two", "Three"); stage.engine.store.setupDone = true; library.addFolder(stage.games.path); library.refreshNow(); open()
        for (name in listOf("One", "Two", "Three")) browse("Deep", "down", name); val last = File(stage.sdCard, "Deep/down/Three")
        assertEquals(setOf(stage.games, last), library.linkedRoots.toSet()); assertEquals(last, library.romsRoot)
        // Gone on with, it was the pick: come back to, another one does not take it out.
        stage.press(Key.A); stage.until("the next page is there") { stage.settle(200); stage.has("SET UP GAME LIBRARY") }; stage.press(Key.B); stage.settle(); browse("Deep", "down", "One")
        assertEquals(setOf(stage.games, last, File(stage.sdCard, "Deep/down/One")), library.linkedRoots.toSet())
    }

    @Test
    fun `the button B leaves the page as Back does - the folder picked before it stays in the list of a device that was set up`() {
        for (button in listOf(true, false)) {
            step("Emulation/ROMs"); empty("One", "Two"); stage.engine.store.setupDone = true; library.linkedRoots.forEach { library.removeFolder(it.path) }; library.addFolder(stage.games.path); library.refreshNow(); open()
            browse("Deep", "down", "One"); if (button) stage.press(Key.B) else { stage.press(Key.LEFT); assertEquals("B Back", on()); stage.press(Key.A) }; stage.settle(); assertTrue(stage.has("ROMM SERVER"), stage.describe())
            stage.until("Next is lit") { stage.settle(200); stage.things().any { it.name == "Next" && !it.dimmed } }; stage.tap("Next"); stage.settle(); stage.press(Key.UP); browse("Deep", "down", "Two")
            assertEquals(listOf("ROMs", "One", "Two").toSet(), library.linkedRoots.map { it.name }.toSet(), "by the button: $button")
        }
    }

    @Test
    fun `a folder picked while games come down or the helper moves some stays in the list, whatever is picked after it`() {
        val go = java.util.concurrent.CountDownLatch(1)
        try {
            step("Emulation/ROMs"); empty("One", "Two", "Three", "Four"); stage.engine.store.setupDone = true; library.addFolder(stage.games.path); stage.server.games += io.github.anakin06labs.pixelrelay.app.FakeServer.Game(41, "gba", "Far"); library.refreshNow(); open()
            val mover = object : io.github.anakin06labs.pixelrelay.app.GameMover {
                override val state = kotlinx.coroutines.flow.MutableStateFlow(io.github.anakin06labs.pixelrelay.app.MoveState()); override val name = "Made-up Handheld"
                override fun prepare() = null; override fun open(run: io.github.anakin06labs.pixelrelay.app.GamePackage.Run) = Unit; override fun front(on: Boolean) = Unit; override fun again() = Unit; override fun leave() = Unit
            }
            io.github.anakin06labs.pixelrelay.app.LibraryStep.mover = mover; mover.state.value = mover.state.value.copy(stage = io.github.anakin06labs.pixelrelay.app.MoveState.Stage.MOVING)
            browse("Deep", "down", "One"); mover.state.value = io.github.anakin06labs.pixelrelay.app.MoveState(); browse("Deep", "down", "Two"); assertTrue(library.linkedRoots.any { it.name == "One" }, "the helper's: ${library.linkedRoots}")
            // "Two" was picked with nothing on its way. A game comes down as it is replaced.
            stage.server.trouble = { if ("/content/" in it) go.await(60, java.util.concurrent.TimeUnit.SECONDS); null }; library.download(library.flow.value.games.filter { it.title == "Far" }); stage.until("it is on its way") { library.comingDown().isNotEmpty() }
            browse("Deep", "down", "Three"); assertTrue(library.linkedRoots.any { it.name == "Two" }, "a download's: ${library.linkedRoots}")
        } finally { go.countDown(); io.github.anakin06labs.pixelrelay.app.LibraryStep.mover = null }
    }
}
