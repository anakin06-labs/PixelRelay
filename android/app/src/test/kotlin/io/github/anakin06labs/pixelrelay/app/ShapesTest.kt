package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.LocalGame
import io.github.anakin06labs.pixelrelay.core.RemoteRom
import io.github.anakin06labs.pixelrelay.core.StateOutcome
import io.github.anakin06labs.pixelrelay.core.StateStatus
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
 * What the screens list, checked on libraries of many shapes (R95). No library here is anybody's own: each is
 * made up from a number, with any mix of emulators and of games in every state, so a rule that only holds for
 * one person's devices fails on another. What is checked is never a figure, only that two places agree.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShapesTest {
    private lateinit var engine: Engine

    /** An emulator as a library is made up with it: its id, the id its saves' records carry (null for RetroArch), and a system it plays. */
    private class Kind(val id: String, val source: String?, val system: String, val folder: String = source.orEmpty())
    private val kinds = listOf(
        Kind(Engine.RETROARCH, null, "gba", "mGBA"), Kind(Engine.RETROARCH, null, "snes", "Snes9x"), Kind("melonds", "melonds", "nds"),
        Kind("pokedaisy", "pokedaisy", "gba"), Kind("azahar", "azahar", "3ds"), Kind("ppsspp", "ppsspp", "psp"), Kind("gopher64", "gopher64", "n64"),
    )

    private class Shape(val games: List<LibraryGame>, val statuses: List<GameStatus>, val states: List<StateStatus>, val added: Set<String>)

    /** A library made up from [seed]: which emulators are added, and for each a handful of games, each in a state picked by chance. */
    private fun shape(seed: Long): Shape {
        val random = Random(seed)
        val added = kinds.map { it.id }.distinct().filter { random.nextInt(3) > 0 }.ifEmpty { listOf(kinds[random.nextInt(kinds.size)].id) }.toSet()
        val games = mutableListOf<LibraryGame>(); val statuses = mutableListOf<GameStatus>(); val states = mutableListOf<StateStatus>()
        var number = 0L
        for (kind in kinds.filter { it.id in added }) repeat(random.nextInt(7)) {
            val id = ++number
            val title = "Game $id"
            val local = LocalGame(kind.system, "$title.rom", "/games/${kind.system}/$title.rom", 100 + id)
            val rom = RemoteRom(id, kind.system, title, "$title.rom")
            val key = (kind.source ?: "rom") + ":$id"
            fun save(state: GameState, onServer: Boolean) =
                GameStatus(if (onServer) key else "${kind.folder}/$title.srm", title, kind.system.takeIf { onServer || kind.source != null }, "${kind.folder}/$title.srm", state, "", kind.source)
            when (random.nextInt(8)) {
                0 -> { games += LibraryGame(kind.system, title, local, rom); statuses += save(GameState.IN_SYNC, true) }
                // Only on this device, with its file here: it can be sent.
                1 -> { games += LibraryGame(kind.system, title, local, null); statuses += save(GameState.NO_GAME, false) }
                // A save whose game is nowhere.
                2 -> statuses += save(GameState.NO_GAME, false)
                3 -> { games += LibraryGame(kind.system, title, local, rom); statuses += save(GameState.HELD, true) }
                // Never played.
                4 -> games += LibraryGame(kind.system, title, local, rom)
                // On the server and not here.
                5 -> games += LibraryGame(kind.system, title, null, rom)
                // Played on save states alone.
                6 -> { games += LibraryGame(kind.system, title, local, rom); states += StateStatus(id, title, kind.system, "1", "$title.state", StateOutcome.IN_SYNC, "", 10, 1_000 + id, true, kind.id.takeIf { it != Engine.RETROARCH }) }
                // Waiting for something.
                else -> { games += LibraryGame(kind.system, title, local, rom); statuses += save(GameState.WAITING_FOR_SERVER, true) }
            }
        }
        return Shape(games, statuses, states, added)
    }

    private fun use(shape: Shape): List<Entry> {
        for (id in kinds.map { it.id }.distinct()) if (id in shape.added) engine.give(id, Files.createTempDirectory(id).toFile().path, id) else engine.remove(id, id)
        engine.statesForTest(shape.states)
        return engine.library.entries(shape.games, shape.statuses)
    }

    @Before
    fun setUp() {
        Engine.filesAllowed = true
        engine = Engine.forTest(RuntimeEnvironment.getApplication())
        engine.store.setFlag("listOff", true)
        Emulators.forgetForTest(RuntimeEnvironment.getApplication())
    }

    @After
    fun tearDown() { Engine.filesAllowed = null }

    @Test
    fun `every number on the home rail is the number of games on the page it opens, for libraries of every shape`() {
        for (seed in 1L..150L) {
            val shape = shape(seed); val entries = use(shape)
            val home = engine.homeGames(entries)
            val rail = engine.ownedBy(home)
            for (id in shape.added) assertEquals(engine.pageGames(entries, id).count { it.played }, rail[id].orEmpty().size, "library $seed, $id: its rail number against its page")
            assertEquals(engine.pageGames(entries, LOCAL_PAGE).size, localOnly(home).size, "library $seed: Local only")
            // Nothing is counted under an emulator that was not added, and no played game is under none.
            assertTrue(rail.keys.all { it in shape.added }, "library $seed: counted under ${rail.keys - shape.added}")
            assertEquals(home.map { it.key }.toSet(), rail.values.flatten().map { it.key }.toSet(), "library $seed: every played game is under an emulator")
        }
    }

    @Test
    fun `a local-only game is on the Local only page whichever emulator its save is in`() {
        var several = 0
        for (seed in 1L..150L) {
            val shape = shape(seed); val entries = use(shape)
            // Said from what the library was made of, not from what the app worked out: a game file here whose save has no game on the server.
            val wanted = shape.games.filter { it.rom == null }.map { it.title }.toSet()
            assertEquals(wanted, engine.pageGames(entries, LOCAL_PAGE).map { it.title }.toSet(), "library $seed")
            if (shape.statuses.filter { it.state == GameState.NO_GAME && it.title in wanted }.map { it.source }.distinct().size > 1) several++
        }
        assertTrue(several > 20, "the libraries made up must often have local-only games in more than one emulator: $several did")
    }

    @Test
    fun `a game played only on save states is counted under the emulator that made them`() {
        var seen = 0
        for (seed in 1L..150L) {
            val shape = shape(seed); val entries = use(shape)
            val rail = engine.ownedBy(engine.homeGames(entries))
            for (state in shape.states) {
                val owner = state.source ?: Engine.RETROARCH
                assertTrue(rail[owner].orEmpty().any { it.title == state.title }, "library $seed: ${state.title}, whose states are $owner's")
                assertTrue(rail.filterKeys { it != owner }.values.flatten().none { it.title == state.title }, "library $seed: ${state.title} is under another emulator too")
                seen++
            }
        }
        assertTrue(seen > 20)
    }
}
