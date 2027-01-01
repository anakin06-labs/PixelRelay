package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.LocalGame
import io.github.anakin06labs.pixelrelay.core.RemoteRom
import io.github.anakin06labs.pixelrelay.core.StateOutcome
import io.github.anakin06labs.pixelrelay.core.StateStatus
import org.junit.Rule
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.nio.file.Files
import java.util.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * What the screens list, checked on libraries of many shapes (PR-SCREEN-1). No library here is anybody's own: each is
 * made up from a number, with any mix of emulators and of games in every state, so a rule that only holds for
 * one person's devices fails on another. What is checked is never a figure, only that two places agree.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShapesTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    private lateinit var engine: Engine

    /** An emulator as a library is made up with it: its id, the id its saves' records carry (null for RetroArch), and a system it plays. */
    private class Kind(val id: String, val source: String?, val system: String, val folder: String = source.orEmpty())
    private val kinds = listOf(
        Kind(Engine.RETROARCH, null, "gba", "mGBA"), Kind(Engine.RETROARCH, null, "snes", "Snes9x"), Kind("melonds", "melonds", "nds"),
        Kind("pokedaisy", "pokedaisy", "gba"), Kind("azahar", "azahar", "3ds"), Kind("ppsspp", "ppsspp", "psp"), Kind("gopher64", "gopher64", "n64"),
    )

    /** A made-up library, and what it was made of: for each emulator the games played in it, and the games that are only on the device. */
    private class Shape(val games: List<LibraryGame>, val statuses: List<GameStatus>, val states: List<StateStatus>, val added: Set<String>, val playedIn: Map<String, Set<String>>, val local: Set<String>)

    /** A library made up from [seed]: which emulators are added, and for each a handful of games, each in a state picked by chance. */
    private fun shape(seed: Long): Shape {
        val random = Random(seed)
        val added = kinds.map { it.id }.distinct().filter { random.nextInt(3) > 0 }.ifEmpty { listOf(kinds[random.nextInt(kinds.size)].id) }.toSet()
        val games = mutableListOf<LibraryGame>(); val statuses = mutableListOf<GameStatus>(); val states = mutableListOf<StateStatus>()
        var number = 0L
        val playedIn = mutableMapOf<String, MutableSet<String>>(); val onlyHere = mutableSetOf<String>()
        fun played(kind: Kind, title: String) { playedIn.getOrPut(kind.id) { mutableSetOf() } += title }
        for (kind in kinds.filter { it.id in added }) repeat(random.nextInt(7)) {
            val id = ++number
            val title = "Game $id"
            val local = LocalGame(kind.system, "$title.rom", "/games/${kind.system}/$title.rom", 100 + id)
            val rom = RemoteRom(id, kind.system, title, "$title.rom")
            val key = (kind.source ?: "rom") + ":$id"
            fun save(state: GameState, onServer: Boolean, game: Boolean = true) =
                GameStatus(if (onServer) key else "${kind.folder}/$title.srm", title, kind.system.takeIf { onServer || kind.source != null }, "${kind.folder}/$title.srm", state, "", kind.source, game = local.path.takeIf { game })
            when (random.nextInt(8)) {
                0 -> { games += LibraryGame(kind.system, title, local, rom); statuses += save(GameState.IN_SYNC, true); played(kind, title) }
                // Only on this device, with its file here: missing on the server, and not looked after, whatever an earlier look left of its save.
                1 -> { games += LibraryGame(kind.system, title, local, null); statuses += save(GameState.NO_GAME, false); onlyHere += title }
                // A save whose game is nowhere.
                2 -> statuses += save(GameState.NO_GAME, false, game = false)
                3 -> { games += LibraryGame(kind.system, title, local, rom); statuses += save(GameState.HELD, true); played(kind, title) }
                // Never played.
                4 -> games += LibraryGame(kind.system, title, local, rom)
                // On the server and not here.
                5 -> games += LibraryGame(kind.system, title, null, rom)
                // Played on save states alone.
                6 -> { games += LibraryGame(kind.system, title, local, rom); states += StateStatus(id, title, kind.system, "1", "$title.state", StateOutcome.IN_SYNC, "", 10, 1_000 + id, true, kind.id.takeIf { it != Engine.RETROARCH }); played(kind, title) }
                // Waiting for something.
                else -> { games += LibraryGame(kind.system, title, local, rom); statuses += save(GameState.WAITING_FOR_SERVER, true); played(kind, title) }
            }
        }
        return Shape(games, statuses, states, added, playedIn, onlyHere)
    }

    private fun use(shape: Shape): List<Entry> {
        for (id in kinds.map { it.id }.distinct()) if (id in shape.added) engine.give(id, Files.createTempDirectory(id).toFile().path, id) else engine.remove(id, id)
        engine.statesForTest(shape.states)
        return engine.library.entries(shape.games, shape.statuses)
    }

    @Before
    fun setUp() {
        Engine.filesAllowed = true; io.github.anakin06labs.pixelrelay.core.Ties.settledMillis = 0
        engine = Engine.forTest(RuntimeEnvironment.getApplication())
        Emulators.listForTest = { null }
        Emulators.forgetForTest(RuntimeEnvironment.getApplication())
    }

    @After
    fun tearDown() { Engine.filesAllowed = null }

    /**
     * The one thing checked (PR-SCREEN-1): the page an emulator on the home screen opens holds exactly the games played in it, and
     * the home screen's own list exactly the games played in any. What each ought to hold is said from what the library was
     * made of, never from what the app worked out, so the app cannot agree with itself and still be wrong.
     */
    @Test
    fun `every emulator's page holds exactly the games played in it, and home every one of them, for libraries of every shape`() {
        var localInSeveral = 0; var onStatesAlone = 0; var missingSeen = 0
        for (seed in 1L..200L) {
            val shape = shape(seed); val entries = use(shape)
            val home = engine.homeGames(entries); val missing = mutableSetOf<String>()
            for (id in shape.added) {
                val items = engine.emulatorModel(entries, id, off = false).items
                val page = EmulatorPage.listed(EmulatorPage.Tab.PLAYED, items).map { it.title }
                assertEquals(shape.playedIn[id].orEmpty().sorted(), page.sorted(), "library $seed: what the page of $id holds")
                // A game that is missing on the server is under "On device" only, with no mark, and nothing of it can be pressed.
                for (item in items.filter { it.title in shape.local }) assertTrue(item.missing && item.sign == null && !item.played && item in EmulatorPage.listed(EmulatorPage.Tab.DEVICE, items), "library $seed: ${item.title}")
                missing += items.filter { it.missing }.map { it.title }
            }
            assertEquals(shape.added.flatMap { shape.playedIn[it].orEmpty() }.toSet(), home.map { it.title }.toSet().filter { it in shape.playedIn.values.flatten() }.toSet(), "library $seed: what home lists")
            assertTrue(shape.local.containsAll(missing), "library $seed: a game is called missing on the server that is not: ${missing - shape.local}")
            missingSeen += missing.size
            assertTrue(home.none { it.title in shape.local }, "library $seed: a game missing on the server is among the games played")
            if (shape.statuses.filter { it.state == GameState.NO_GAME && it.title in shape.local }.map { it.source }.distinct().size > 1) localInSeveral++
            onStatesAlone += shape.states.size
        }
        // The libraries made up are of many shapes, the awkward ones included: or the check above proves little.
        assertTrue(localInSeveral > 25, "local-only games in more than one emulator: $localInSeveral libraries")
        assertTrue(onStatesAlone > 25, "games played on save states alone: $onStatesAlone")
        assertTrue(missingSeen > 25, "games missing on the server that an emulator's page lists: $missingSeen")
    }
}
