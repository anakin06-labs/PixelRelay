package io.github.anakin06labs.pixelrelay.app.screens

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import io.github.anakin06labs.pixelrelay.app.FakeServer
import io.github.anakin06labs.pixelrelay.app.GameMover
import io.github.anakin06labs.pixelrelay.app.GamePackage
import io.github.anakin06labs.pixelrelay.app.LibraryStep
import io.github.anakin06labs.pixelrelay.app.MoveState
import io.github.anakin06labs.pixelrelay.app.Storage
import kotlinx.coroutines.flow.MutableStateFlow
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

/** Set up game library on the screen, read and pressed as a player does (docs/ux/uxr/16_setup_library.py). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GameLibraryScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)

    /** A stand-in for the talk with the helper: the page is what is looked at here. */
    private class Mover : GameMover {
        override val state = MutableStateFlow(MoveState())
        var asked: Set<String>? = null
        var run: GamePackage.Run? = null
        override fun prepare(down: Set<String>): GamePackage.Run? { asked = down; return run }
        override fun open(run: GamePackage.Run) { if (!state.value.moving) state.value = MoveState(MoveState.Stage.WAITING, run) }
        override fun leave() { if (!state.value.moving) state.value = MoveState() }
    }

    @After fun close() { LibraryStep.mover = null; stage.close() }

    /** After a finger's tap Android shows no highlight. */
    private fun faults(highlights: Int = 0) = LayoutChecks.all(stage, highlights = highlights)

    @Test
    fun `on the page itself a console is ticked and downloaded, and the page says what is missing on the server`() {
        val mover = Mover(); LibraryStep.mover = mover
        stage.library(); stage.server.games += FakeServer.Game(300, "psx", "Far Disc", "Far Disc.chd"); stage.engine.library.refreshNow()
        stage.open("library")
        stage.picture("opened"); val found = faults(1).toMutableList()
        stage.tap(stage.begins("Game Boy Advance 6 games")!!); stage.settle()
        assertTrue(stage.has("Download"), stage.describe()); stage.picture("ticked"); found += faults()
        // The missing games, by name.
        stage.tap(stage.begins("Game Boy Advance 1 game")!!); stage.settle(); assertTrue(stage.words().any { it.text == Stage.MISSING }, stage.describe()); stage.picture("missing"); found += faults()
        stage.tap("B Back")
        // The helper is asked for the console that is ticked, and its page says what goes each way.
        val games = stage.engine.library.flow.value.games
        mover.run = GamePackage.run(GamePackage.build(games, setOf("gba"), { it }, { emptyList() }), emptyList())
        stage.tap("Use helper"); stage.until("the helper's page is there") { mover.state.value.stage == MoveState.Stage.WAITING }; stage.settle()
        assertEquals(setOf("gba"), mover.asked); stage.picture("helper"); found += faults()
        mover.state.value = mover.state.value.copy(stage = MoveState.Stage.MOVING, arrived = 3, total = 7); stage.settle(); stage.picture("helper-moving"); found += faults()
        mover.state.value = mover.state.value.copy(stage = MoveState.Stage.STOPPED); stage.settle(); stage.tap("Continue")
        stage.tap("Download"); stage.until("the games are here") { Stage.THERE.all { title -> File(stage.games, "gba/$title.gba").isFile } }
        stage.settle(); stage.picture("arrived"); found += faults()
        assertEquals(emptyList(), found.distinct())
    }

    @Test
    fun `with no games folder Create makes one on the card and the consoles can be ticked`() {
        LibraryStep.mover = Mover()
        stage.library(); stage.engine.library.romsRoots.map { it.path }.forEach(stage.engine.library::removeFolder); val card = File(stage.sdCard, "Other card").apply { mkdirs() }; Storage.rootsForTest = Storage.rootsForTest!!.take(1) + card; stage.engine.store.setupDone = false; stage.engine.library.refreshNow()
        stage.open("home") { putExtra("setupPage", 3) }
        stage.picture("no-folder"); val found = faults(1).toMutableList()
        assertEquals("Create", stage.highlighted()?.name, stage.describe())
        stage.press(Key.A); stage.until("the folder is made") { File(card, "ROMs").isDirectory }; stage.settle(2_000)
        val tile = stage.begins("Game Boy Advance")!!
        assertTrue(tile.highlighted, stage.describe()); stage.press(Key.A); assertTrue(stage.has("Download"), stage.describe())
        stage.picture("folder-made"); found += faults(1)
        assertEquals(emptyList(), found.distinct())
    }

    /** A card with three folders of games on it, each with one game of its own. Returns their paths, as the app hands them on. */
    private fun folders(): List<String> {
        stage.setUp()
        val own = android.os.Environment.getExternalStorageDirectory().apply { mkdirs() }
        Storage.rootsForTest = listOf(own, stage.sdCard)
        stage.engine.library.removeFolder(stage.games.path)
        return listOf("Alpha", "Beta", "Gamma").map { name ->
            File(stage.sdCard, "$name/gba/$name Quest.gba").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64) { (name.hashCode() shr (it % 4 * 8)).toByte() }) }
            File(stage.sdCard, name).path
        }
    }
    private fun roots() = stage.engine.library.romsRoots.map { it.path }.sorted()
    private fun files() = stage.sdCard.walkTopDown().filter { it.isFile }.map { it.path }.toSet()
    private fun on() = stage.highlighted()?.name ?: "(nothing)"
    private fun downTo(name: String) { var most = 14; while (!on().startsWith(name) && most-- > 0) stage.press(Key.DOWN); assertTrue(on().startsWith(name), "down never led to '$name', but to '${on()}':\n" + stage.describe()) }

    // UX-SET-51
    @Test
    fun `Change on the second of two games folders puts another in its place and leaves the first`() {
        val (alpha, beta, gamma) = folders()
        stage.engine.library.addFolder(alpha); stage.engine.library.addFolder(beta); stage.engine.library.refreshNow()
        assertEquals(listOf(alpha, beta), roots()); val before = files()
        stage.open("settings"); downTo("Games"); stage.press(Key.A)
        fun row(name: String) = stage.things().single { it.pressable && it.name.startsWith(name) }
        fun toRow(name: String) { var most = 8; val to = row(name).name; while (on() != to && most-- > 0) stage.press(Key.DOWN); assertEquals(to, on(), stage.describe()) }
        toRow("Beta"); stage.press(Key.A); stage.settle(1_500); stage.picture("second-folder")
        // It opens in that folder, under its name, with its card: Remove and Select. B goes up one folder, onto it.
        val inBeta = stage.words().map { it.text }; assertTrue(listOf("Remove", "Select", "SD card").all { it in inBeta } && inBeta.count { it == "Beta" } >= 3, "Change did not open in the folder: $inBeta")
        assertTrue(stage.words().filter { it.text in setOf("in the folders below", "SD card/Beta") }.let { found -> found.size == 2 && found.all { it.layout!!.getLineRight(0) <= it.bounds.width + 1.5f } }, "words on the folder's card are cut")
        stage.press(Key.B); stage.settle(800); assertTrue(on().startsWith("Beta"), on()); downTo("Gamma"); stage.press(Key.A); stage.press(Key.X); stage.settle(2_000)
        assertEquals(listOf(alpha, gamma), roots(), "Change on the second folder did not put the chosen one in its place")
        row("Alpha"); row("Gamma")
        assertEquals(before, files(), "a file was moved or deleted")
    }

    @Test
    fun `the handheld stays awake while the helper's page is open, and the library is read again after it, whichever way the games came`() {
        val mover = Mover(); LibraryStep.mover = mover; stage.library(); stage.open("library"); stage.settle(1_000)
        fun awake(view: android.view.View = stage.activity.window.decorView): Boolean = view.keepScreenOn || (view as? android.view.ViewGroup)?.let { all -> (0 until all.childCount).any { awake(all.getChildAt(it)) } } == true
        fun use() { mover.run = GamePackage.run(GamePackage.build(stage.engine.library.flow.value.games, emptySet(), { it }, { emptyList() }), emptyList()); stage.tap("Use helper"); stage.until("the helper's page is there") { mover.state.value.stage == MoveState.Stage.WAITING }; stage.settle() }
        assertFalse(awake()); use(); assertTrue(awake(), "the handheld falls asleep while the player is at the PC")
        // Games came by cable, and one went from the PC to the server: the app is told of neither.
        File(stage.games, "nds/By Cable.nds").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64) { 9 }) }; stage.server.games += FakeServer.Game(900, "psx", "New Disc", "New Disc.chd")
        fun known() = stage.engine.library.flow.value.games.map { it.title }
        stage.press(Key.B); stage.until("both are known") { "By Cable" in known() && "New Disc" in known() }; stage.settle(1_000); assertFalse(awake(), "the handheld is kept awake without the page"); assertTrue(stage.begins("PlayStation") != null, stage.describe())
        // Copied on after the page was left: known when the page is opened the next time.
        File(stage.games, "nds/Later.nds").writeBytes(ByteArray(64) { 8 }); stage.open("home"); stage.open("library"); stage.until("the later one is known") { "Later" in known() }
        assertEquals(emptyList(), faults(1))
    }

    // PR-SETUP-1.4
    @Test
    fun `in setup Change opens the folder browser, the folder selected there is the one in use, and Select and B both lead back to the step`() {
        LibraryStep.mover = Mover()
        val (alpha, beta, _) = folders()
        stage.engine.library.addFolder(alpha); stage.engine.library.refreshNow(); stage.engine.store.setupDone = false
        val before = files()
        stage.open("home") { putExtra("setupPage", 3) }; stage.settle(2_000)
        fun step() = assertTrue(stage.has("SET UP GAME LIBRARY"), "this is not the step Set up game library:\n" + stage.describe())
        step(); stage.tap("Change")
        stage.settle(1_000); assertTrue(stage.words().any { it.text == "SD card" }, "Change did not open the folder browser:\n" + stage.describe())
        stage.press(Key.B); stage.settle(800); downTo("Beta"); stage.press(Key.A); stage.picture("setup-browser")
        stage.press(Key.X); stage.settle(2_000)
        step(); assertEquals(listOf(beta), roots(), "the folder selected is not the one in use")
        // B on the places to start from changes nothing.
        stage.tap("Change"); repeat(6) { if (!stage.has("SET UP GAME LIBRARY")) { stage.press(Key.B); stage.settle(600) } }; step(); assertEquals(listOf(beta), roots())
        assertEquals(before, files(), "a file was moved or deleted")
    }
}
