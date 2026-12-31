package io.github.anakin06labs.pixelrelay.app.screens

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import io.github.anakin06labs.pixelrelay.app.FakeServer
import io.github.anakin06labs.pixelrelay.app.GameMover
import io.github.anakin06labs.pixelrelay.app.GamePackage
import io.github.anakin06labs.pixelrelay.app.LibraryStep
import io.github.anakin06labs.pixelrelay.app.MovePage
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
        override val name = "Made-up Handheld"
        var run: GamePackage.Run? = null
        override fun prepare(): GamePackage.Run? = run
        override fun open(run: GamePackage.Run) { if (!state.value.moving) state.value = MoveState(MoveState.Stage.WAITING, run) }
        override fun front(on: Boolean) = Unit
        override fun again() { state.value = MoveState(MoveState.Stage.WAITING, state.value.run) }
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
        // Two tabs, and never both at once: what the server has, and what only this handheld has.
        assertTrue(stage.begins("Game Boy Advance 1 game") == null, "both tabs at once: " + stage.describe())
        stage.press(Key.RB); stage.settle(); stage.picture("only-here"); found += faults(1); assertTrue(stage.begins("Game Boy Advance 6 games") == null, "both tabs at once: " + stage.describe()); assertTrue(stage.words().any { it.text == "These aren't on your server." } && stage.words().any { it.text == "Saves not synced" } && stage.things().none { it.name.endsWith(" free") }, stage.describe()); assertEquals("Use helper", on())
        // The missing games, by name.
        stage.tap(stage.begins("Game Boy Advance 1 game")!!); stage.settle(); assertTrue(stage.words().any { it.text == Stage.MISSING }, stage.describe()); stage.picture("missing"); found += faults()
        stage.tap("B Back")
        // The helper's page opens over it, and what is ticked is ticked still when it is left.
        val games = stage.engine.library.flow.value.games
        mover.run = GamePackage.run(GamePackage.build(games, { it }, { emptyList() }), emptyList())
        stage.tap("Use helper"); stage.until("the helper's page is there") { mover.state.value.stage != MoveState.Stage.NONE }; stage.settle()
        stage.picture("helper"); found += faults()
        mover.state.value = mover.state.value.copy(stage = MoveState.Stage.MOVING, arrived = 3, total = 7); stage.settle(); stage.picture("helper-moving"); found += faults()
        mover.state.value = mover.state.value.copy(stage = MoveState.Stage.STOPPED); stage.settle(); stage.tap("Continue"); stage.settle(1_500)
        stage.press(Key.LB); stage.settle(); stage.tap("Download"); stage.until("the games are here") { Stage.THERE.all { title -> File(stage.games, "gba/$title.gba").isFile } }
        stage.settle(); stage.picture("arrived"); found += faults()
        assertEquals(emptyList(), found.distinct())
    }

    @Test
    fun `the bar of a console fills while its one game arrives, on both screens`() {
        for (size in Size.entries) {
            val title = "Far Disc for ${size.word}"
            stage.server.games.clear(); stage.library(); stage.server.games += FakeServer.Game(300L + size.ordinal, "psx", title, "$title.chd"); stage.server.gameData[title] = ByteArray(40_000) { (it * 7).toByte() }; stage.engine.library.refreshNow()
            val half = java.util.concurrent.CountDownLatch(1); stage.server.halfway = half
            try {
                stage.open("library", size); stage.settle(); stage.tap(stage.begins("PlayStation 1 game") ?: error(stage.describe())); stage.settle(); stage.tap("Download")
                stage.until("half of it is here") { stage.settle(200); stage.engine.library.flow.value.transfers.any { it.doneBytes == 20_000L } }; stage.settle()
                val tile = stage.begins("PlayStation 0 of 1") ?: error(stage.describe()); val shot = stage.drawn(); stage.picture("arriving")
                // The bar lies at the foot of the tile. Its middle line, from left to right: the accent, and then the empty track.
                val dp = tile.bounds.height / 50f; val y = (tile.bounds.bottom - 4.5f * dp).toInt(); val from = (tile.bounds.left + 9 * dp).toInt(); val to = (tile.bounds.right - 9 * dp).toInt()
                val lit = (from until to).count { x -> shot.getPixel(x, y).let { android.graphics.Color.red(it) > 200 && android.graphics.Color.blue(it) < 60 } }
                assertTrue(lit.toFloat() / (to - from) in 0.45f..0.55f, "$size: $lit of ${to - from} are lit")
            } finally { stage.server.halfway = null; half.countDown() }
            stage.until("the game is here") { File(stage.games, "psx/$title.chd").isFile }; stage.until("the tile is green") { stage.settle(200); stage.begins("PlayStation 1 game") != null && stage.begins("PlayStation 0 of 1") == null }
            stage.close()
        }
    }

    @Test
    fun `with no games folder Create makes one on the card and the consoles can be ticked`() {
        LibraryStep.mover = Mover()
        stage.library(); stage.engine.library.romsRoots.map { it.path }.forEach(stage.engine.library::removeFolder); val card = File(stage.sdCard, "Other card").apply { mkdirs() }; Storage.rootsForTest = Storage.rootsForTest!!.take(1) + card; stage.engine.store.setupDone = false; stage.engine.library.refreshNow()
        stage.open("home") { putExtra("setupPage", 3) }
        stage.picture("no-folder"); val found = faults(1).toMutableList()
        assertEquals("Create folder", stage.highlighted()?.name, stage.describe())
        stage.press(Key.A); stage.until("the folder is made") { File(card, "ROMs").isDirectory }; stage.settle(2_000)
        assertEquals("Use helper", on(), stage.describe()); stage.press(Key.LEFT, 2); var most = 8; while (most-- > 0 && !on().startsWith("Game Boy Advance")) stage.press(Key.UP); assertTrue(on().startsWith("Game Boy Advance"), on()); stage.press(Key.A); assertTrue(stage.has("Download"), stage.describe())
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

    @Test
    fun `the storage beside the tabs is pressed by finger and by controller, and another folder takes the place of the first`() {
        LibraryStep.mover = Mover(); stage.library()
        val (alpha, gamma) = listOf("Alpha", "Gamma").map { File(stage.sdCard, "$it/gba").mkdirs(); File(stage.sdCard, it).path }
        Storage.rootsForTest = listOf(android.os.Environment.getExternalStorageDirectory().apply { mkdirs() }, stage.sdCard)
        val library = stage.engine.library
        fun storage() = stage.things().firstOrNull { it.pressable && it.name.endsWith(" free") }
        for (finger in listOf(false, true)) {
            library.useFolder(alpha); library.refreshNow(); assertEquals(listOf(alpha), roots())
            stage.open("library"); stage.until("the storage is there") { stage.settle(200); storage() != null }
            if (finger) stage.tap(storage()!!) else { var most = 14; while (most-- > 0 && storage()?.highlighted != true) stage.press(Key.UP); assertTrue(storage()?.highlighted == true, "the controller does not reach it: " + stage.describe()); stage.press(Key.A) }
            stage.settle(1_500); assertTrue(stage.words().any { it.text == "Select" }, "no folder browser: " + stage.describe())
            stage.press(Key.B); stage.settle(800); downTo("Gamma"); stage.press(Key.A); stage.press(Key.X); stage.settle(2_000)
            assertEquals(listOf(gamma), roots(), "finger $finger"); assertTrue(stage.words().any { it.text == "SET UP GAME LIBRARY" }, "it does not come back to the page: " + stage.describe())
        }
    }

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
        // It opens in that folder, under its name, with its card: Remove and Select. B goes up one folder; onto which, is asked by itself, below.
        val inBeta = stage.words().map { it.text }; assertTrue(listOf("Remove", "Select", "SD card").all { it in inBeta } && inBeta.count { it == "Beta" } >= 3, "Change did not open in the folder: $inBeta")
        assertTrue(stage.words().filter { it.text in setOf("in the folders below", "SD card/Beta") }.let { found -> found.size == 2 && found.all { it.layout!!.getLineRight(0) <= it.bounds.width + 1.5f } }, "words on the folder's card are cut")
        stage.press(Key.B); stage.settle(800); downTo("Gamma"); stage.press(Key.A); stage.press(Key.X); stage.settle(2_000)
        assertEquals(listOf(alpha, gamma), roots(), "Change on the second folder did not put the chosen one in its place")
        row("Alpha"); row("Gamma")
        assertEquals(before, files(), "a file was moved or deleted")
    }

    @Test
    fun `Change on the main games folder makes the picked one the main one, in its place, and leaves the others as they are`() {
        val (alpha, beta, gamma) = folders(); val library = stage.engine.library
        // By name another folder stands before the picked one: it is not made the main one.
        library.addFolder(beta); library.addFolder(alpha); library.refreshNow(); assertEquals(File(beta), library.romsRoot)
        stage.open("settings"); downTo("Games"); stage.press(Key.A); downTo("Beta"); stage.press(Key.A); stage.settle(1_500)
        stage.press(Key.B); stage.settle(800); downTo("Gamma"); stage.press(Key.A); stage.press(Key.X); stage.settle(2_000)
        assertEquals(File(gamma), library.romsRoot); assertEquals(listOf(alpha, gamma), roots())
    }

    @Test
    fun `B in a games folder that Change opened goes up onto that folder`() {
        val (alpha, beta, _) = folders(); stage.engine.library.addFolder(alpha); stage.engine.library.addFolder(beta); stage.engine.library.refreshNow()
        stage.open("settings"); downTo("Games"); stage.press(Key.A); val to = stage.things().single { it.pressable && it.name.startsWith("Beta") }.name
        var most = 8; while (on() != to && most-- > 0) stage.press(Key.DOWN); assertEquals(to, on(), stage.describe()); stage.press(Key.A); stage.settle(1_500)
        stage.send(Key.B, between = { stage.live(50) }); stage.live(1_500); assertTrue(on().startsWith("Beta"), on())
    }

    /** A button at the foot. */
    private fun foot(name: String) = stage.things().firstOrNull { it.name == name }
    /** Goes to "Use helper" with the controller and presses it. */
    private fun useHelper() {
        stage.until("Use helper is there") { stage.settle(200); foot("Use helper") != null }
        var most = 20; while (most-- > 0 && on() != "Use helper") { val was = on(); stage.press(Key.DOWN); if (on() == was) stage.press(if (was == "Next" || was == "Download") Key.LEFT else Key.RIGHT) }
        assertEquals("Use helper", on(), stage.describe()); stage.press(Key.A)
    }

    /** Everything the helper's page can show: a state, Disko's line, the line under the heading, and what stands in the middle, from the top. */
    private class Shown(val name: String, val state: MoveState, val disko: String, val line: String, vararg val said: String)
    private val states = MoveState(MoveState.Stage.WAITING).let { at ->
        val over = at.copy(total = 308, allBytes = 1_000); val how = "Copies your games between PC, server and handheld"; val helper = "In PixelRelay Helper on your PC:"; val get = "Download: github.com/anakin06-labs/PixelRelay"
        listOf(
            Shown("waiting", at, "One trip to your PC.", how, "Open PixelRelay Helper on your PC", "Get it: github.com/anakin06-labs/PixelRelay", "Select Transfer games", "Choose where your games are", "On the PC: Add to server\nOn this handheld: Sync with handheld"),
            Shown("connected", at.copy(stage = MoveState.Stage.CONNECTED), "It sees me!", how, helper, "Made-up Handheld › Select", "Helper connected"),
            Shown("copying", over.copy(stage = MoveState.Stage.MOVING, arrived = 88, bytes = 290), "Bringing them over.", how, "88 of 308 games", "Copying"),
            Shown("reading", over.copy(stage = MoveState.Stage.READING, arrived = 308), "Almost there.", how, "308 games copied", "Updating server library"),
            Shown("complete", over.copy(stage = MoveState.Stage.DONE, arrived = 308), "All copied.", how, "308 games copied", "Complete"),
            Shown("one-game", at.copy(stage = MoveState.Stage.DONE, arrived = 1, total = 1), "All copied.", how, "1 game copied", "Complete"),
            Shown("some", over.copy(stage = MoveState.Stage.SOME, arrived = 305), "3 to check.", how, "305 of 308 games copied", "3 failed · Details on PC"),
            Shown("stopped", over.copy(stage = MoveState.Stage.STOPPED, arrived = 88), "It stopped early.", how, "88 of 308 games copied", "Stopped"),
            Shown("stopped-at-once", over.copy(stage = MoveState.Stage.STOPPED), "It stopped early.", how, "0 of 308 games copied", "Stopped"),
            Shown("server", at.copy(newGames = 23), "New games!", how, "23 new games", "Server library updated"),
            Shown("busy", at.copy(stage = MoveState.Stage.BUSY), "I'll wait my turn.", how, "Another handheld connected", "Helper in use"),
            Shown("version", at.copy(stage = MoveState.Stage.OTHER), "It needs an update.", how, "Helper update required", "Download the latest version", get),
        )
    }

    @Test
    fun `the helper's page shows every state as it is drawn, on both screens, in setup and from Settings, and with larger text nothing is lost`() {
        val mover = Mover(); LibraryStep.mover = mover; stage.library(); val wrong = mutableListOf<String>(); mover.run = GamePackage.run(GamePackage.build(stage.engine.library.flow.value.games, { it }, { emptyList() }), emptyList())
        try {
            for (text in listOf(1f, 1.3f, 1.6f)) for (size in Size.entries) for (setup in listOf(false, true)) {
                if (setup && text > 1f) continue
                org.robolectric.RuntimeEnvironment.setFontScale(text); stage.engine.store.setupDone = !setup; mover.state.value = MoveState()
                if (setup) stage.open("home", size) { putExtra("setupPage", 3) } else stage.open("library", size); stage.settle(1_500)
                useHelper(); stage.until("the helper's page is there") { mover.state.value.stage != MoveState.Stage.NONE }; stage.settle(600)
                if (on() != "B Back") wrong += "$size: the page opens on '${on()}', and nothing on it is to be pressed yet"
                for (one in states) {
                    if ((setup || text > 1f) && one.name !in setOf("waiting", "copying")) continue
                    val how = "$size, x$text${if (setup) ", setup" else ""}, ${one.name}"
                    mover.state.value = one.state; stage.settle(400); val said = stage.words().filter { it.seen.height >= it.bounds.height - 1 }.map { it.text }; stage.picture("helper-${one.name}" + (if (setup) "-setup" else "") + if (text > 1f) "-x$text" else "")
                    for (want in listOf("PIXELRELAY HELPER", one.line, one.disko) + one.said) if (want !in said) wrong += "$how: '$want' is not to be seen"
                    if (setup != ("4 of 6" in said)) wrong += "$how: the counter"
                    // Back alone while the player is at the PC or games are on their way; Continue, with the highlight, once there is something to go on to.
                    val over = one.name in setOf("complete", "one-game", "some", "stopped", "server"); if (on() != (if (over) "Continue" else "B Back") || (foot("Continue") != null) != over) wrong += "$how: the highlight is on '${on()}', and Continue is " + if (foot("Continue") == null) "not there" else "there"
                    if (text == 1f) wrong += faults(1).map { "$how: $it" }
                }
                mover.state.value = states.first { it.name == "complete" }.state; stage.settle(600); if (on() != "Continue") wrong += "$size: once it is over the highlight is on '${on()}'"
                // Back leads to the three steps, for more, and from there to the library.
                stage.press(Key.B); if (!stage.has("Copies your games between PC, server and handheld") || stage.words().none { it.text == "Select Transfer games" }) wrong += "$size: Back does not lead to the steps"
                mover.state.value = states.first { it.name == "server" }.state; stage.settle(600)
                stage.press(Key.A); stage.settle(1_500); if (stage.words().none { it.text == "SET UP GAME LIBRARY" }) wrong += "$size: Continue does not lead back to the library"
            }
        } finally { org.robolectric.RuntimeEnvironment.setFontScale(1f) }
        assertTrue(wrong.isEmpty(), wrong.distinct().joinToString("\n"))
    }

    @Test
    fun `no word on the page of the helper is a sentence or speaks to the player, but for Disko's`() {
        val said = states.flatMap { it.said.toList() + it.line } + listOf(MovePage.LINE, LibraryStep.PREPARING)
        // "your PC" says at which of the two devices the player goes on (PR-SCREEN-4.5).
        for (words in said) { assertFalse(Regex("\\b(you|your|it|I|my|me)\\b", RegexOption.IGNORE_CASE).containsMatchIn(words.replace("your PC", "PC").replace("your games", "games").removePrefix("Get it: ")), words); assertFalse(words.endsWith(".") || words.endsWith("!") || words.endsWith("?"), words) }
        for (one in states) MovePage.said(one.state, "Made-up Handheld").let { assertEquals(one.said.toList().filter { word -> !word.startsWith("Download: ") }, if (it == null) MovePage.STEPS.flatMap { step -> listOf(step.title, step.line) }.filter(String::isNotEmpty) else if (it.onPc) listOf(it.where, it.path + it.press, it.state) else listOf(it.text, it.state), one.name); assertEquals(one.line, MovePage.LINE); assertEquals(one.disko, MovePage.disko(one.state).second, one.name) }
    }

    @Test
    fun `Use helper is there until a console is ticked, on the second tab always, and with an empty server it has the highlight and Disko says what it is for`() {
        val mover = Mover(); LibraryStep.mover = mover; stage.library(); stage.open("library")
        fun lit() { stage.until("the library is read") { stage.settle(200); foot("Use helper") != null }; assertTrue(foot("Use helper")!!.let { it.pressable && !it.dimmed }, stage.describe()) }
        lit(); stage.tap(stage.begins("Game Boy Advance 6 games")!!); stage.settle(); assertTrue(foot("Use helper") == null && stage.has("Download"), stage.describe())
        // What is ticked on the first tab takes nothing away on the second.
        stage.press(Key.RB); lit(); stage.press(Key.LB)
        // Nothing on either side.
        stage.server.games.clear(); stage.games.walkTopDown().filter { it.isFile }.forEach { it.delete() }; stage.engine.library.refreshNow(); stage.open("home"); stage.open("library"); stage.settle(1_500); lit(); stage.picture("empty-server")
        val said = stage.words().map { it.text }; assertEquals("Use helper", on()); assertTrue("Games on your PC? My helper copies them." in said, "$said"); assertFalse(stage.has("Only on device"), "tabs with nothing in them")
        assertEquals(emptyList(), faults(1))
    }

    @Test
    fun `the handheld stays awake while the helper's page is open, and the library is read again after it, whichever way the games came`() {
        val mover = Mover(); LibraryStep.mover = mover; stage.library(); stage.open("library"); stage.settle(1_000)
        fun awake(view: android.view.View = stage.activity.window.decorView): Boolean = view.keepScreenOn || (view as? android.view.ViewGroup)?.let { all -> (0 until all.childCount).any { awake(all.getChildAt(it)) } } == true
        fun use() { mover.run = GamePackage.run(GamePackage.build(stage.engine.library.flow.value.games, { it }, { emptyList() }), emptyList()); stage.tap("Use helper"); stage.until("the helper's page is there") { mover.state.value.stage != MoveState.Stage.NONE }; stage.settle() }
        assertFalse(awake()); use(); assertTrue(awake(), "the handheld falls asleep while the player is at the PC")
        // Games came by cable, and one went from the PC to the server: the app is told of neither.
        File(stage.games, "nds/By Cable.nds").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64) { 9 }) }; stage.server.games += FakeServer.Game(900, "psx", "New Disc", "New Disc.chd")
        fun known() = stage.engine.library.flow.value.games.map { it.title }
        stage.press(Key.B); stage.until("both are known") { "By Cable" in known() && "New Disc" in known() }; stage.settle(1_000); assertFalse(awake(), "the handheld is kept awake without the page"); assertTrue(stage.begins("PlayStation") != null, stage.describe())
        // Copied on after the page was left: known when the page is opened the next time.
        File(stage.games, "nds/Later.nds").writeBytes(ByteArray(64) { 8 }); stage.open("home"); stage.open("library"); stage.until("the later one is known") { "Later" in known() }
        assertEquals(emptyList(), faults(1))
    }

    // ---- in setup: the header, the foot, LB and RB, and games that come to the server meanwhile ----

    private fun setup(size: Size = Size.NOVA) { stage.engine.store.setupDone = false; stage.open("home", size) { putExtra("setupPage", 3) }; stage.settle(2_000) }

    @Test
    fun `in setup LB and RB go from tab to tab wherever the highlight is`() {
        LibraryStep.mover = Mover(); stage.library(); setup()
        fun open() = stage.things().single { it.selected == true && it.name.startsWith("On") }.name.substringBefore(" ·")
        fun both(from: String) { stage.press(Key.RB); assertEquals("Only on device", open(), "RB, with the highlight on $from"); stage.press(Key.LB); assertEquals("On server", open(), "LB, with the highlight on $from") }
        both(on()); var most = 6; while (on() != "B Back" && most-- > 0) stage.press(Key.LEFT); if (on() != "B Back") { stage.press(Key.DOWN, 4); most = 6; while (on() != "B Back" && most-- > 0) stage.press(Key.LEFT) }; assertEquals("B Back", on()); both("Back")
        most = 6; while (!on().startsWith("Game Boy Advance") && most-- > 0) stage.press(Key.UP); assertTrue(on().startsWith("Game Boy Advance"), on()); both("a console")
    }

    /** The buttons at the foot, from the left. */
    private fun atFoot() = stage.things().filter { it.pressable && it.bounds.top > stage.screen.height * 0.8f }.sortedBy { it.bounds.left }.map { it.name }
    /** Whether a button has the orange of what comes next. */
    private fun orange(name: String) = stage.colorIn(stage.thing(name).bounds, across = 0.12f, down = 0.25f).let { (red, green, blue) -> red > 200 && green in 80..170 && blue < 80 }

    @Test
    fun `in setup the foot has Skip and one orange button, Use helper or Download, and once games are on their way Next with Use helper beside it`() {
        LibraryStep.mover = Mover(); stage.library()
        for (size in Size.entries) {
            setup(size); stage.picture("skip"); val found = faults(1).toMutableList()
            assertEquals(listOf("B Back", "Skip", "Use helper"), atFoot()); assertEquals("Use helper", on()); assertTrue(orange("Use helper") && !orange("Skip"))
            // The header: the heading alone, and under it one row with the two tabs and the storage. No line explains, and no tab counts.
            val said = stage.words().map { it.text }; assertTrue(said.none { "later" in it.lowercase() || "optional" in it.lowercase() || " · 1" in it && it.startsWith("O") } && "Missing games? My helper copies them." in said, "$said")
            val heading = stage.words().single { it.text == "SET UP GAME LIBRARY" }.bounds; val tab = stage.thing("On server").bounds; val room = stage.words().single { it.text.endsWith(" free") }.bounds
            assertTrue(tab.top >= heading.bottom - 24 && kotlin.math.abs(tab.center.y - room.center.y) <= 3 && room.left > stage.thing("Only on device").bounds.right, "heading $heading, tab $tab, storage $room")
            stage.press(Key.RB); stage.settle(); stage.picture("skip-only-here"); found += faults(1); assertEquals(listOf("B Back", "Skip", "Use helper"), atFoot()); assertTrue(orange("Use helper")); stage.press(Key.LB)
            stage.tap(stage.begins("Game Boy Advance 6 games")!!); stage.settle(); stage.picture("skip-ticked"); found += faults(); assertEquals(listOf("B Back", "Skip", "Download"), atFoot()); assertTrue(orange("Download") && !orange("Skip")); assertTrue(stage.words().any { Regex("(Internal storage · )?17\\u00a0KB of \\d+\\u00a0[GT]B").matches(it.text) }, "what is ticked is not held against the room: " + stage.describe()); assertTrue(stage.words().any { it.text == "Good pick." })
            stage.press(Key.RB); assertEquals(listOf("B Back", "Skip", "Use helper"), atFoot(), "what is ticked on the other tab is downloaded from here"); stage.press(Key.LB)
            assertEquals(emptyList(), found.distinct())
        }
        stage.tap("Download"); stage.until("the games are here") { Stage.THERE.all { title -> File(stage.games, "gba/$title.gba").isFile } }; stage.settle(); stage.picture("skip-next")
        assertEquals(listOf("B Back", "Use helper", "Next"), atFoot()); assertTrue(orange("Next") && !orange("Use helper")); assertEquals(emptyList(), faults())
        // Opened from Settings there is nothing to pass by.
        stage.engine.store.setupDone = true; stage.open("library"); stage.settle(1_500); assertEquals(listOf("B Back", "Use helper"), atFoot())
    }

    @Test
    fun `games copied to the server on the PC come onto the page by themselves, before and while it is open`() {
        LibraryStep.mover = Mover(); stage.library(); stage.engine.library.refreshNow()
        // Copied before the page is opened, and not listed yet: the server lists it once it is asked to look.
        stage.server.copiedOnPc("psx", "Far Disc.chd"); setup(); var most = 20; while (stage.begins("PlayStation") == null && most-- > 0) { stage.step(500); stage.settle(200) }
        assertTrue(stage.begins("PlayStation 1 game") != null, "nobody asked the server to look: " + stage.describe()); assertFalse(stage.words().any { it.text == "Reading" })
        stage.server.copiedOnPc("psx", "Second Disc.chd"); most = 60; while (stage.begins("PlayStation 2 games") == null && most-- > 0) { stage.step(5_000); stage.settle(200) }
        assertTrue(stage.begins("PlayStation 2 games") != null, "the server is asked only once: " + stage.describe())
        // Behind another app it is not asked, and at once when the page is come back to.
        fun asked() = stage.server.asked.count { it == "POST /api/tasks/scan" }
        stage.away(); Thread.sleep(300); val then = asked(); repeat(60) { stage.step(5_000) }; Thread.sleep(300); assertEquals(then, asked(), "the server is asked behind another app")
        stage.back(); most = 20; while (asked() == then && most-- > 0) stage.settle(200); assertTrue(asked() > then, "it does not go on")
    }
}
