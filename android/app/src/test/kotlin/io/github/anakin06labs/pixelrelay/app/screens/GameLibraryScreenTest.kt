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
        override fun open(run: GamePackage.Run) { state.value = MoveState(MoveState.Stage.WAITING, run) }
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
}
