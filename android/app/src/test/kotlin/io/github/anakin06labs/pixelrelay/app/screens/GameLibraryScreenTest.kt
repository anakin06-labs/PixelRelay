package io.github.anakin06labs.pixelrelay.app.screens

import io.github.anakin06labs.pixelrelay.app.Alone
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import io.github.anakin06labs.pixelrelay.app.FakeServer
import io.github.anakin06labs.pixelrelay.app.GameMover
import io.github.anakin06labs.pixelrelay.app.GamePackage
import io.github.anakin06labs.pixelrelay.app.LibraryStep
import io.github.anakin06labs.pixelrelay.app.MovePage
import io.github.anakin06labs.pixelrelay.app.MoveState
import io.github.anakin06labs.pixelrelay.app.Storage
import io.github.anakin06labs.pixelrelay.core.HttpResponse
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
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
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
    fun `beside the longest console name the line about the saves of its missing games is whole, in both shapes`() {
        stage.library(); java.io.File(stage.games, "nes/Long Name.nes").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64) { 9 }) }; stage.engine.library.refreshNow()
        for (size in Size.entries) {
            stage.open("library", size); stage.press(Key.RB); stage.settle()
            stage.tap(stage.begins("Nintendo Entertainment System 1 game")!!); stage.settle(); stage.picture("missing-long-name")
            val line = stage.words().singleOrNull { it.text == "Saves of these games are not synced" }
            assertTrue(line != null && !line.dots && !line.runs && line.lines == 1 && line.seen.width >= line.bounds.width, size.word + ": " + stage.describe())
            assertTrue(stage.words().any { it.text == "NINTENDO ENTERTAINMENT SYSTEM" && !it.dots }, size.word + ": " + stage.describe()); assertEquals(emptyList(), faults())
        }
    }

    @Test
    fun `on the page itself a console is ticked and downloaded, and the page says what is missing on the server`() {
        val mover = Mover(); LibraryStep.mover = mover
        stage.library(); stage.server.games += FakeServer.Game(300, "psx", "Far Disc", "Far Disc.chd"); stage.engine.library.refreshNow()
        stage.open("library")
        stage.picture("opened"); val found = faults(1).toMutableList()
        stage.tap(stage.begins("Game Boy Advance 6 games")!!); stage.settle()
        assertTrue(foot("Download") != null, stage.describe()); stage.picture("ticked"); found += faults()
        // Two tabs, and never both at once: what the server has, and what only this handheld has.
        assertTrue(stage.begins("Game Boy Advance 1 game") == null, "both tabs at once: " + stage.describe())
        stage.press(Key.RB); stage.settle(); stage.picture("only-here"); found += faults(1); assertTrue(stage.begins("Game Boy Advance 6 games") == null, "both tabs at once: " + stage.describe()); assertTrue(stage.words().any { it.text == "These aren't on your server." } && stage.words().any { it.text == "Saves of these games are not synced" } && stage.things().none { it.name.endsWith(" free") }, stage.describe()); assertEquals("Use helper", on())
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
        stage.press(Key.LB); stage.settle(); stage.tap(foot("Download")!!); stage.until("the games are here") { Stage.THERE.all { title -> File(stage.games, "gba/$title.gba").isFile } }
        stage.settle(); stage.picture("arrived"); found += faults()
        assertEquals(emptyList(), found.distinct())
    }

    @Test
    fun `the row of a console fills while its one game arrives, on both screens`() {
        for (size in Size.entries) {
            val title = "Far Disc for ${size.word}"
            stage.server.games.clear(); stage.library(); stage.server.games += FakeServer.Game(300L + size.ordinal, "psx", title, "$title.chd"); stage.server.gameData[title] = ByteArray(40_000) { (it * 7).toByte() }; stage.engine.library.refreshNow()
            val half = java.util.concurrent.CountDownLatch(1); stage.server.halfway = half
            try {
                stage.open("library", size); stage.settle(); stage.tap(stage.begins("PlayStation 1 game") ?: error(stage.describe())); stage.settle(); stage.tap(foot("Download")!!)
                stage.until("half of it is here") { stage.settle(200); stage.engine.library.flow.value.transfers.any { it.doneBytes == 20_000L } }; stage.settle()
                val row = stage.begins("PlayStation 0 of 1 games") ?: error(stage.describe()); val shot = stage.drawn(); stage.picture("arriving")
                // The row fills from the left. Along its lower edge, under the words: the accent, and then the card.
                val y = (row.bounds.bottom - row.bounds.height * 0.12f).toInt(); val from = (row.bounds.left + row.bounds.height / 2).toInt(); val to = (row.bounds.right - row.bounds.height / 2).toInt()
                val card = shot.getPixel(to - 2, y).let { android.graphics.Color.red(it) }; val lit = (from until to).count { x -> android.graphics.Color.red(shot.getPixel(x, y)) > card + 25 }
                assertTrue(lit.toFloat() / (to - from) in 0.45f..0.55f, "$size: $lit of ${to - from} are lit")
            } finally { stage.server.halfway = null; half.countDown() }
            stage.until("the game is here") { File(stage.games, "psx/$title.chd").isFile }; stage.until("the row is complete") { stage.settle(200); stage.begins("PlayStation 1 game") != null && stage.begins("PlayStation 0 of 1 games") == null }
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
        assertEquals("Use helper", on(), stage.describe()); stage.press(Key.LEFT, 2); var most = 8; while (most-- > 0 && !on().startsWith("Game Boy Advance")) stage.press(Key.UP); assertTrue(on().startsWith("Game Boy Advance"), on()); stage.press(Key.A); assertTrue(foot("Download") != null, stage.describe())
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
    fun `opened from Settings the storage at the foot is pressed by finger and by controller, and another folder takes the place of the first`() {
        LibraryStep.mover = Mover(); stage.library()
        val (alpha, gamma) = listOf("Alpha", "Gamma").map { File(stage.sdCard, "$it/gba").mkdirs(); File(stage.sdCard, it).path }
        Storage.rootsForTest = listOf(android.os.Environment.getExternalStorageDirectory().apply { mkdirs() }, stage.sdCard)
        val library = stage.engine.library
        fun storage() = stage.things().firstOrNull { it.pressable && it.name.endsWith(" free") }
        for (finger in listOf(false, true)) {
            library.useFolder(alpha); library.refreshNow(); assertEquals(listOf(alpha), roots())
            stage.open("library"); stage.until("the storage is there") { stage.settle(200); storage() != null }
            if (finger) stage.tap(storage()!!) else { var most = 6; while (most-- > 0 && storage()?.highlighted != true) stage.press(Key.LEFT); assertTrue(storage()?.highlighted == true, "the controller does not reach it: " + stage.describe()); stage.press(Key.A) }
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
    private fun foot(name: String) = stage.things().firstOrNull { it.name == name && it.selected == null }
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
            Shown("waiting", at, "One trip to your PC.", how, "Open PixelRelay Helper on your PC", "Get it: github.com/anakin06-labs/PixelRelay", "Select Transfer games", "Choose where your games are", "Games on the PC: Add to server\nGames on this handheld: Sync with handheld"),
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
        lit(); stage.tap(stage.begins("Game Boy Advance 6 games")!!); stage.settle(); assertTrue(foot("Use helper") == null && foot("Download") != null, stage.describe())
        // What is ticked on the first tab takes nothing away on the second.
        stage.press(Key.RB); lit(); stage.press(Key.LB)
        // Nothing on either side.
        stage.server.games.clear(); stage.games.walkTopDown().filter { it.isFile }.forEach { it.delete() }; stage.engine.library.refreshNow(); stage.open("home"); stage.open("library"); stage.settle(1_500); lit(); stage.picture("empty-server")
        val said = stage.words().map { it.text }; assertEquals("Use helper", on()); assertTrue("Games on your PC? My helper copies them." in said, "$said"); assertFalse(stage.has("Upload"), "a switch with nothing on either side")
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
        fun open() = stage.things().single { it.selected == true && it.name in setOf("Download", "Upload") }.name
        fun both(from: String) { stage.press(Key.RB); assertEquals("Upload", open(), "RB, with the highlight on $from"); stage.press(Key.LB); assertEquals("Download", open(), "LB, with the highlight on $from") }
        both(on()); var most = 6; while (on() != "B Back" && most-- > 0) stage.press(Key.LEFT); if (on() != "B Back") { stage.press(Key.DOWN, 4); most = 6; while (on() != "B Back" && most-- > 0) stage.press(Key.LEFT) }; assertEquals("B Back", on()); both("Back")
        most = 6; while (!on().startsWith("Game Boy Advance") && most-- > 0) stage.press(Key.UP); assertTrue(on().startsWith("Game Boy Advance"), on()); both("a console")
    }

    /** The buttons at the foot, from the left. */
    private fun atFoot() = stage.things().filter { it.pressable && it.bounds.top > stage.screen.height * 0.8f }.sortedBy { it.bounds.left }.map { it.name }
    /** Whether a button has the orange of what comes next. */
    private fun orange(name: String) = stage.colorIn(foot(name)!!.bounds, across = 0.12f, down = 0.25f).let { (red, green, blue) -> red > 200 && green in 80..170 && blue < 80 }

    @Test
    fun `in setup the foot has Skip and one orange button, Use helper or Download, and once games are on their way Next with Use helper beside it`() {
        LibraryStep.mover = Mover(); stage.library()
        for (size in Size.entries) {
            setup(size); stage.picture("skip"); val found = faults(1).toMutableList()
            assertEquals(listOf("B Back", "Skip", "Use helper"), atFoot()); assertEquals("Use helper", on()); assertTrue(orange("Use helper") && !orange("Skip"))
            // The header: the heading with the switch at the right end of its line, and one line that says what the page does. The storage stands at the foot, before "Skip".
            val said = stage.words().map { it.text }; assertTrue("Download games from your current server" in said && "Missing games? My helper copies them." in said, "$said")
            val heading = stage.words().single { it.text == "SET UP GAME LIBRARY" }.bounds; val up = stage.thing("Upload").bounds; val room = stage.words().single { it.text.endsWith(" free") }.bounds
            assertTrue(kotlin.math.abs(up.center.y - heading.center.y) <= 6 && up.left > stage.things().single { it.name == "Download" && it.selected == true }.bounds.right - 1 && heading.right < up.left, "heading $heading, switch $up")
            assertTrue(room.left > foot("B Back")!!.bounds.right && room.right < foot("Skip")!!.bounds.left && room.center.y > foot("Skip")!!.bounds.top, "storage $room")
            stage.press(Key.RB); stage.settle(); stage.picture("skip-only-here"); found += faults(1); assertTrue(stage.words().none { it.text.endsWith(" free") } && stage.words().any { it.text == "Upload games to your current server" }, stage.describe()); assertEquals(listOf("B Back", "Skip", "Use helper"), atFoot()); assertTrue(orange("Use helper")); stage.press(Key.LB)
            stage.tap(stage.begins("Game Boy Advance 6 games")!!); stage.settle(); stage.picture("skip-ticked"); found += faults(); assertEquals(listOf("B Back", "Skip", "Download"), atFoot()); assertTrue(orange("Download") && !orange("Skip")); assertTrue(stage.words().any { Regex("(Internal storage · )?17\\u00a0KB of \\d+(\\.\\d+)?\\u00a0[GT]B").matches(it.text) }, "what is ticked is not held against the room: " + stage.describe()); assertTrue(stage.words().any { it.text == "Good pick." })
            stage.press(Key.RB); assertEquals(listOf("B Back", "Skip", "Use helper"), atFoot(), "what is ticked on the other tab is downloaded from here"); stage.press(Key.LB)
            assertEquals(emptyList(), found.distinct())
        }
        stage.tap(foot("Download")!!); stage.until("the games are here") { Stage.THERE.all { title -> File(stage.games, "gba/$title.gba").isFile } }; stage.settle(); stage.picture("skip-next")
        assertEquals(listOf("B Back", "Use helper", "Next"), atFoot()); assertTrue(orange("Next") && !orange("Use helper")); assertEquals(emptyList(), faults())
        // Opened from Settings there is nothing to pass by.
        stage.engine.store.setupDone = true; stage.open("library"); stage.settle(1_500); assertEquals(listOf("B Back", "free", "Use helper"), atFoot().map { if (it.endsWith(" free")) "free" else it })
    }

    @Test
    fun `the consoles with games to get stand first and can be ticked, and the complete ones last, which the highlight passes by`() {
        LibraryStep.mover = Mover(); stage.library(); stage.server.games += FakeServer.Game(300, "psx", "Far Disc", "Far Disc.chd"); stage.server.games += FakeServer.Game(301, "nds", "Far Card", "Far Card.nds")
        File(stage.games, "nds/Mine alone.nds").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64) { 3 }) }; stage.engine.library.refreshNow()
        for (size in Size.entries) {
            setup(size); stage.picture("rows"); val found = faults(1).toMutableList()
            fun row(name: String) = stage.words().single { it.text == name }.bounds
            val order = listOf("Game Boy Advance", "Nintendo DS", "PlayStation", "Super Nintendo").map(::row); assertEquals(order.map { it.top }.sorted(), order.map { it.top })
            assertTrue(order[3].top - order[2].top > (order[1].top - order[0].top) * 1.05f, "no gap before the complete ones: $order"); assertTrue(stage.words().any { it.text == "1 game" })
            assertTrue(stage.begins("PlayStation 1 game · ")!!.pressable); assertTrue(stage.things().none { it.pressable && it.words.startsWith("Super Nintendo") }, stage.describe())
            // By the controller from the foot up through the rows: never on a complete one.
            val met = mutableListOf<String>(); repeat(5) { stage.press(Key.UP); met += on().substringBefore(" 1 ").substringBefore(" 6 ") }; assertEquals(listOf("PlayStation", "Nintendo DS", "Game Boy Advance"), met.distinct())
            // The switch by a tap, there and back.
            stage.tap("Upload"); stage.settle(); assertTrue(stage.words().any { it.text == "Upload games to your current server" }, stage.describe()); assertTrue(stage.begins("Nintendo DS 1 game") != null, stage.describe()); stage.picture("rows-upload"); found += faults()
            stage.tap(stage.things().single { it.name == "Download" && it.selected == false }); stage.settle(); assertTrue(stage.words().any { it.text == "Download games from your current server" })
            assertEquals(emptyList(), found.distinct())
            // The other states, for the eye.
            stage.engine.store.setupDone = true; stage.open("library", size); stage.settle(1_500); stage.picture("rows-settings"); assertEquals(emptyList(), faults(1))
        }
    }

    @Test
    fun `with more consoles than the page has room for the list scrolls with the highlight and goes on under the foot`() {
        LibraryStep.mover = Mover(); stage.library(); for ((at, one) in listOf("psx" to "chd", "ps2" to "iso", "nds" to "nds", "3ds" to "3ds", "n64" to "z64", "ngc" to "iso", "wii" to "iso", "dc" to "chd", "genesis" to "md", "psp" to "iso", "gb" to "gb", "gbc" to "gbc", "saturn" to "chd").withIndex()) stage.server.games += FakeServer.Game(400L + at, one.first, "Far ${one.first}", "Far ${one.first}.${one.second}")
        stage.engine.library.refreshNow()
        for (size in Size.entries) {
            setup(size); stage.picture("rows-many"); val found = faults(1).toMutableList(); val tops = mutableSetOf<String>(); repeat(18) { stage.press(Key.UP) }; assertTrue(on().startsWith("Dreamcast"), on()); var lower = false; repeat(18) { tops += on(); val it = stage.highlighted()!!; it.scroll?.takeIf { s -> s.at < s.most - 1 }?.let { s -> assertTrue(it.bounds.bottom + it.bounds.height * 0.9f <= s.seen.bottom, "$size: under the fade: ${it.name}"); if (!lower && s.at > 0f) { lower = true; stage.picture("rows-lower") } }; stage.press(Key.DOWN); stage.settle() }; assertTrue(lower); assertEquals(14, tops.count { " · " in it }, "$tops")
            stage.picture("rows-many-end"); found += faults(1); assertEquals(emptyList(), found.distinct())
        }
    }

    @Test
    fun `a console that becomes complete stays in its place with the highlight, and stands among the complete ones when the page is opened again`() {
        for (size in Size.entries) {
            LibraryStep.mover = Mover(); stage.server.games.clear(); stage.library(); stage.server.games += FakeServer.Game(300, "3ds", "Far Card", "Far Card.3ds"); stage.server.gameData["Far Card"] = ByteArray(40_000) { (it * 7).toByte() }; stage.server.games += FakeServer.Game(301, "psx", "Far Disc", "Far Disc.chd"); stage.engine.library.refreshNow()
            fun top(name: String) = stage.words().single { it.text == name }.bounds.top
            val half = java.util.concurrent.CountDownLatch(1); stage.server.halfway = half
            try {
                setup(size); val was = top("Nintendo 3DS"); assertTrue(was < top("PlayStation")); stage.tap(stage.begins("Nintendo 3DS 1 game")!!); stage.settle(); stage.tap(foot("Download")!!)
                stage.until("half of it is here") { stage.settle(200); stage.engine.library.flow.value.transfers.any { it.doneBytes == 20_000L } }; var most = 8; while (!on().startsWith("Nintendo 3DS") && most-- > 0) stage.press(Key.UP); if (!on().startsWith("Nintendo 3DS")) { most = 8; while (!on().startsWith("Nintendo 3DS") && most-- > 0) stage.press(Key.DOWN) }
                assertTrue(on().startsWith("Nintendo 3DS"), stage.describe()); stage.picture("rows-half"); half.countDown(); stage.until("it is complete") { stage.settle(200); stage.words().none { it.text.endsWith(" of 1 games") } }; stage.settle()
                assertEquals(was, top("Nintendo 3DS"), "$size: the row moved"); assertTrue(on().startsWith("Nintendo 3DS"), on()); stage.picture("rows-complete-in-place"); assertEquals(emptyList(), faults(1))
                // A does nothing on it, and once left it is not come back to.
                stage.press(Key.A); assertTrue(foot("Download") == null, stage.describe()); stage.press(Key.DOWN); assertTrue(on().startsWith("PlayStation"), on()); stage.press(Key.UP); assertFalse(on().startsWith("Nintendo 3DS"), on())
            } finally { stage.server.halfway = null; half.countDown() }
            setup(size); assertTrue(top("Nintendo 3DS") > top("PlayStation"), "$size: it is not among the complete ones"); stage.close()
        }
    }

    @Test
    fun `down on the last console that can be pressed shows the complete ones to the end of the list, and a highlighted row is clear of the fade`() {
        LibraryStep.mover = Mover(); stage.library()
        for ((at, one) in listOf("gb" to "gb", "gbc" to "gbc", "3ds" to "3ds", "n64" to "z64", "nds" to "nds", "psp" to "iso", "genesis" to "md", "gamegear" to "gg", "nes" to "nes", "lynx" to "lnx", "virtualboy" to "vb").withIndex()) {
            stage.server.games += FakeServer.Game(500L + at, one.first, "Own ${one.first}", "Own ${one.first}.${one.second}"); val data = ByteArray(64) { (at + 1).toByte() }; stage.server.gameData["Own ${one.first}"] = data; File(stage.games, "${one.first}/Own ${one.first}.${one.second}").apply { parentFile!!.mkdirs(); writeBytes(data) }
        }
        for ((at, one) in listOf("dc" to "chd", "ngc" to "iso", "psx" to "chd", "ps2" to "iso", "saturn" to "chd", "segacd" to "chd").withIndex()) stage.server.games += FakeServer.Game(600L + at, one.first, "Far ${one.first}", "Far ${one.first}.${one.second}"); stage.engine.library.refreshNow()
        for (size in Size.entries) {
            setup(size); repeat(18) { stage.press(Key.UP) }; val rows = stage.words().single { it.text == "Virtual Boy" }.scroll!!; assertTrue(rows.most > 0f, "the list fits: this check needs it not to")
            var most = 12; while (!on().startsWith("Saturn") && most-- > 0) stage.press(Key.DOWN); val last = stage.highlighted()!!; assertTrue(last.name.startsWith("Saturn"), on()); assertTrue(last.bounds.bottom + 40 <= last.scroll!!.seen.bottom || last.scroll.at >= last.scroll.most, "$size: under the fade: ${last.bounds} in ${last.scroll.seen}"); stage.picture("rows-last-open")
            // Down after down shows the rest, and the highlight is on one thing in sight at every step: the row, and once that has gone the button with the accent.
            fun end() = stage.words().single { it.text == "Virtual Boy" }.scroll!!.let { it.at >= it.most - 1 }
            fun whole() = stage.highlighted()?.let { it.bounds.top >= 0f && (it.scroll == null || it.bounds.top >= it.scroll.seen.top - 1f && it.bounds.bottom <= it.scroll.seen.bottom + 1f) } == true
            fun toEnd() { most = 6; while (!end() && most-- > 0) { stage.press(Key.DOWN); stage.settle(600); assertTrue(whole(), "$size: no highlight in sight:\n" + stage.describe()) }; assertTrue(end(), "$size: the end is not reached") }
            toEnd(); assertEquals("Use helper", on(), "$size"); stage.picture("rows-end-of-list"); assertEquals(emptyList(), faults(1)); val last0 = stage.words().single { it.text == "Virtual Boy" }; assertTrue(last0.seen.height >= last0.bounds.height - 1.5f, "the last one is not in sight")
            stage.press(Key.DOWN); assertEquals("Use helper", on())
            // Up goes the same way back to the last console that can be pressed, and A ticks it.
            most = 8; while (!on().startsWith("Saturn") && most-- > 0) { stage.press(Key.UP); stage.settle(600); assertTrue(whole(), "$size: no highlight in sight:\n" + stage.describe()) }; assertTrue(on().startsWith("Saturn"), on()); assertEquals(false, stage.highlighted()!!.selected); stage.press(Key.A); stage.settle(); assertEquals(true, stage.highlighted()!!.selected); toEnd(); assertEquals("Download", on(), "$size: with one ticked"); most = 8; while (!on().startsWith("Saturn") && most-- > 0) { stage.press(Key.UP); stage.settle(600) }; stage.press(Key.A); stage.settle(); assertEquals(false, stage.highlighted()!!.selected)
        }
    }

    @Test
    fun `with a few complete consoles below, the last one that can be pressed is still in sight after down, is ticked at once, and up leads to the one above`() {
        LibraryStep.mover = Mover(); stage.library()
        for ((at, one) in listOf("gb" to "gb", "gbc" to "gbc", "virtualboy" to "vb").withIndex()) {
            stage.server.games += FakeServer.Game(500L + at, one.first, "Own ${one.first}", "Own ${one.first}.${one.second}"); val data = ByteArray(64) { (at + 1).toByte() }; stage.server.gameData["Own ${one.first}"] = data; File(stage.games, "${one.first}/Own ${one.first}.${one.second}").apply { parentFile!!.mkdirs(); writeBytes(data) }
        }
        for ((at, one) in listOf("dc" to "chd", "ngc" to "iso", "psx" to "chd", "ps2" to "iso", "saturn" to "chd", "segacd" to "chd", "nds" to "nds", "psp" to "iso").withIndex()) stage.server.games += FakeServer.Game(600L + at, one.first, "Far ${one.first}", "Far ${one.first}.${one.second}"); stage.engine.library.refreshNow()
        for (size in Size.entries) {
            fun list() = stage.words().single { it.text == "Virtual Boy" }.scroll!!
            fun inSight() = stage.highlighted()!!.let { it.name.startsWith("Saturn") && it.bounds.top >= it.scroll!!.seen.top - 1f && it.bounds.bottom <= it.scroll.seen.bottom + 1f }
            fun toLast() { repeat(16) { stage.press(Key.UP) }; var most = 12; while (!on().startsWith("Saturn") && most-- > 0) stage.press(Key.DOWN); assertTrue(on().startsWith("Saturn"), on()); val was = list().at; stage.press(Key.DOWN); stage.settle(600); assertTrue(list().at > was, "$size: the list did not move: this check needs it to"); assertTrue(inSight(), "$size: " + stage.highlighted()) }
            setup(size); toLast(); stage.picture("rows-few-complete"); val at = list().at
            stage.press(Key.A); stage.settle(600); assertEquals(true, stage.highlighted()!!.selected, "$size: A ticks nothing"); assertEquals(at, list().at, "$size: the list jumped"); stage.press(Key.A); stage.settle(600); assertEquals(false, stage.highlighted()!!.selected)
            toLast(); stage.press(Key.UP); stage.settle(600); assertTrue(on().startsWith("PlayStation Portable"), "$size: up leads to ${on()}")
            toLast(); stage.tap(stage.begins("PlayStation 2 1 game")!!); stage.settle(600); assertEquals(true, stage.begins("PlayStation 2 1 game")!!.selected, "$size: a tap on another row ticks nothing"); stage.tap(stage.begins("PlayStation 2 1 game")!!); stage.settle()
        }
    }

    // UX-SLIB-36, UX-SLIB-38, UX-ALL-12
    @Test
    fun `with more ticked than there is room for, down goes on to the end of the list and the highlight is on Back meanwhile`() {
        LibraryStep.mover = Mover(); stage.library()
        for ((at, one) in listOf("gb" to "gb", "gbc" to "gbc", "3ds" to "3ds", "n64" to "z64", "nds" to "nds", "psp" to "iso", "genesis" to "md", "gamegear" to "gg", "nes" to "nes", "lynx" to "lnx", "virtualboy" to "vb").withIndex()) {
            stage.server.games += FakeServer.Game(500L + at, one.first, "Own ${one.first}", "Own ${one.first}.${one.second}"); val data = ByteArray(64) { (at + 1).toByte() }; stage.server.gameData["Own ${one.first}"] = data; File(stage.games, "${one.first}/Own ${one.first}.${one.second}").apply { parentFile!!.mkdirs(); writeBytes(data) }
        }
        for ((at, one) in listOf("dc" to "chd", "ngc" to "iso", "psx" to "chd", "ps2" to "iso", "saturn" to "chd", "segacd" to "chd").withIndex()) stage.server.games += FakeServer.Game(600L + at, one.first, "Far ${one.first}", "Far ${one.first}.${one.second}")
        stage.server.sizes["Far saturn"] = 9_000_000_000_000L; stage.engine.library.refreshNow()
        for (size in Size.entries) {
            setup(size); repeat(18) { stage.press(Key.UP) }; var most = 12; while (!on().startsWith("Saturn") && most-- > 0) stage.press(Key.DOWN); stage.press(Key.A); stage.settle(); assertTrue(stage.words().any { it.text == "Not enough storage" }, stage.describe())
            fun end() = stage.words().single { it.text == "Virtual Boy" }.scroll!!.let { it.at >= it.most - 1 }
            most = 6; while (!end() && most-- > 0) { stage.press(Key.DOWN); stage.settle(800); assertTrue(on() == "B Back" || on().startsWith("Saturn") && stage.highlighted()!!.let { it.bounds.top >= it.scroll!!.seen.top - 1f }, "$size: on ${on()}") }
            assertTrue(end(), "$size: the end is not reached"); assertEquals("B Back", on(), "$size"); stage.picture("rows-no-room-end"); assertEquals(emptyList(), faults(1)); stage.press(Key.RIGHT); assertEquals("Skip", on(), "$size: Skip is not reached")
            most = 8; while (!on().startsWith("Saturn") && most-- > 0) { stage.press(Key.UP); stage.settle(800) }; assertTrue(on().startsWith("Saturn"), "$size: ${on()}"); stage.press(Key.A); stage.settle(); assertEquals(false, stage.highlighted()!!.selected)
        }
    }

    // UX-SLIB-38
    @Test
    fun `a long list in which no console can be pressed scrolls to its end and back with the controller, with every game in place and without a games folder`() {
        LibraryStep.mover = Mover(); stage.library(); stage.server.games.clear()
        for ((at, one) in listOf("gb" to "gb", "gbc" to "gbc", "3ds" to "3ds", "n64" to "z64", "nds" to "nds", "psp" to "iso", "genesis" to "md", "gamegear" to "gg", "nes" to "nes", "lynx" to "lnx", "virtualboy" to "vb", "psx" to "chd", "ps2" to "iso", "ngc" to "iso").withIndex()) {
            stage.server.games += FakeServer.Game(500L + at, one.first, "Own ${one.first}", "Own ${one.first}.${one.second}"); val data = ByteArray(64) { (at + 1).toByte() }; stage.server.gameData["Own ${one.first}"] = data; File(stage.games, "${one.first}/Own ${one.first}.${one.second}").apply { parentFile!!.mkdirs(); writeBytes(data) }
        }
        stage.engine.library.refreshNow(); val root = stage.engine.store.romsFolder
        for (size in Size.entries) for (folder in listOf(true, false)) {
            stage.engine.library.useFolder(root.takeIf { folder }); stage.engine.library.refreshNow(); setup(size); val stands = on(); assertTrue(if (folder) stands in atFoot() else stands == "Create folder", stage.describe())
            fun list() = stage.words().single { it.text == "Virtual Boy" }.scroll!!
            fun shown(name: String) = stage.words().single { it.text == name }.let { it.seen.height >= it.bounds.height - 1.5f }
            assertTrue(list().most > 0f, "the list fits: this check needs it not to"); assertFalse(shown("Virtual Boy"))
            var most = 6; while (list().let { it.at < it.most - 1 } && most-- > 0) { stage.press(Key.DOWN); stage.settle(600); assertEquals(stands, on(), "$size: the highlight stays where it is") }; assertTrue(shown("Virtual Boy"), "$size, folder $folder: the last one is not in sight"); stage.picture(if (folder) "rows-all-here-end" else "rows-no-folder-end"); assertEquals(emptyList(), faults(1))
            most = 6; while (list().at > 0f && most-- > 0) { stage.press(Key.UP); stage.settle(600); assertEquals(stands, on()) }; assertTrue(shown("Game Boy"), "$size, folder $folder: it does not go back")
        }
    }

    // UX-SLIB-35, UX-SLIB-36, UX-SLIB-79, UX-SLIB-88
    @Test
    fun `in a list that fits, down from the last console leads to the button with the accent, and never to the one that passes the page`() {
        for (size in Size.entries) {
            LibraryStep.mover = Mover(); stage.server.games.clear(); stage.server.sizes.clear(); stage.library()
            for ((at, one) in listOf("gb" to "Lost Game", "psx" to "Far Disc", "ps2" to "Huge Disc").withIndex()) stage.server.games += FakeServer.Game(700L + at, one.first, one.second, one.second + (if (one.first == "gb") ".gb" else ".chd")); stage.server.sizes["Huge Disc"] = 9_000_000_000_000L; stage.engine.library.refreshNow()
            stage.server.trouble = { if (Regex("GET /api/roms/700/content/.*").matches(it)) HttpResponse(404, ByteArray(0)) else null }
            fun goTo(name: String) { var most = 12; while (!on().startsWith(name) && most-- > 0) stage.press(Key.UP); most = 12; while (!on().startsWith(name) && most-- > 0) stage.press(Key.DOWN); assertTrue(on().startsWith(name), "$size: not to $name but ${on()}") }
            fun down(): String { goTo("PlayStation 2"); assertTrue(stage.highlighted()!!.scroll?.most?.let { it <= 0f } != false, "the list does not fit: this check needs it to"); stage.press(Key.DOWN); stage.settle(); assertEquals(emptyList(), faults(1)); return on() }
            setup(size); assertEquals("Use helper", down(), "$size, nothing ticked")
            goTo("Game Boy 1 game"); stage.press(Key.A); stage.settle(); assertEquals("Download", down(), "$size, one ticked"); stage.picture("rows-down-to-download")
            // It fails, and with nothing ticked "Next" is what comes next. Ticked again, it is "Download" again.
            stage.press(Key.A); stage.until("it is over") { stage.settle(200); stage.engine.library.comingDown().isEmpty() && stage.engine.library.flow.value.active.isEmpty() && stage.words().any { it.text == "Not downloaded · Try again" } }; stage.settle(1_000); assertEquals("Next", down(), "$size, after a failure")
            goTo("Game Boy Not"); stage.press(Key.A); stage.settle(); assertEquals("Download", down(), "$size, ticked again after a failure"); stage.picture("rows-down-to-download-again")
            // Too much for the room: "Download" cannot be pressed.
            goTo("PlayStation 2"); stage.press(Key.A); stage.settle(); assertEquals("B Back", down(), "$size, no room"); goTo("PlayStation 2"); stage.press(Key.A); stage.settle()
            // The other side, and the way sideways and back up.
            stage.press(Key.RB); stage.settle(); var most = 6; while (!on().startsWith("Game Boy Advance") && most-- > 0) stage.press(Key.UP); stage.press(Key.DOWN); assertEquals("Next", on(), "$size, Upload"); stage.press(Key.LEFT); assertEquals("Use helper", on())
            stage.server.trouble = { null }; stage.close()
        }
    }

    // UX-SLIB-09
    @Test
    fun `Create folder is said whole beside every pair of buttons, and no word of it is broken`() {
        LibraryStep.mover = Mover(); stage.library(); stage.server.games += FakeServer.Game(700, "gb", "Lost Game", "Lost Game.gb"); stage.engine.library.refreshNow(); val root = stage.engine.store.romsFolder; val wrong = mutableListOf<String>()
        for (size in Size.entries) {
            stage.engine.library.useFolder(root); stage.engine.library.refreshNow(); setup(size); stage.tap(stage.begins("Game Boy 1 game")!!); stage.settle(); stage.server.trouble = { if ("/api/roms/700/content/" in it) HttpResponse(404, ByteArray(0)) else null }; stage.tap(foot("Download")!!); stage.until("it is over") { stage.settle(200); stage.words().any { it.text == "Not downloaded · Try again" } }; stage.server.trouble = { null }
            fun look(beside: String) {
                stage.engine.library.useFolder(null); stage.engine.library.refreshNow(); stage.until("there is no folder") { stage.settle(200); foot("Create folder") != null }; stage.settle(600); assertTrue(foot(beside) != null, stage.describe())
                val said = stage.words().single { it.text == "Create folder" }; val broken = brokenWords(); stage.picture("rows-create-folder-beside-$beside")
                if (broken.isNotEmpty() || said.seen.height < said.bounds.height - 1.5f || said.dots) wrong += "$size, beside $beside: $broken, ${said.lines} lines, seen ${said.seen.height} of ${said.bounds.height}"
            }
            look("Next"); stage.engine.library.useFolder(root); stage.engine.library.refreshNow(); setup(size); look("Skip")
        }
        assertEquals(emptyList(), wrong)
    }
    /** Lines that end inside a word, or inside a number. */
    private fun brokenWords(): List<String> = stage.words().mapNotNull { word -> word.layout?.let { lines -> (0 until lines.lineCount - 1).firstOrNull { n -> val end = lines.getLineEnd(n); val text = lines.layoutInput.text.text; end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit() } }?.let { "'${word.text}' is broken after line ${it + 1}" } }

    // UX-SLIB-25, UX-SLIB-30, UX-SLIB-35, UX-SLIB-77
    @Test
    fun `a download that fails is said on its console's row until that is ticked again, and is not said when the page is opened anew`() {
        val words = "Not downloaded · Try again"
        for (size in Size.entries) {
            LibraryStep.mover = Mover(); stage.server.games.clear(); stage.library()
            for ((at, one) in listOf("gb" to "Lost Game", "psx" to "Whole Disc", "psx" to "Lost Disc", "ps2" to "Far Disc").withIndex()) { stage.server.games += FakeServer.Game(700L + at, one.first, one.second, one.second + (if (one.first == "gb") ".gb" else ".chd")); stage.server.gameData[one.second] = ByteArray(40_000) { (it * 7 + at).toByte() } }; stage.engine.library.refreshNow()
            // The server lists them all, and the files of two are gone there.
            fun gone() { stage.server.trouble = { if (Regex("GET /api/roms/70[02]/content/.*").matches(it)) HttpResponse(404, ByteArray(0)) else null } }
            fun row(name: String) = stage.things().mapNotNull { one -> Regex(Regex.escape(name) + " (\\d+ games? .*|Not .*)").matchEntire(one.words).takeIf { one.selected != null } }.single().groupValues[1]
            fun ended() { stage.until("it is over") { stage.settle(200); stage.engine.library.comingDown().isEmpty() && stage.engine.library.flow.value.active.isEmpty() }; stage.settle(1_000) }
            gone(); setup(size); assertTrue(stage.words().none { it.text == words }, stage.describe())
            stage.tap(stage.begins("Game Boy 1 game")!!); stage.settle(); stage.tap(stage.begins("PlayStation 2 games")!!); stage.settle(); stage.tap(foot("Download")!!); ended()
            // One lost its only game, the other one of two. Both can be ticked again, and nothing else on the page is touched.
            assertEquals(words, row("Game Boy"), "$size"); assertEquals(words, row("PlayStation"), "$size"); assertTrue(row("PlayStation 2").startsWith("1 game · "), stage.describe()); assertTrue(stage.things().filter { it.words.endsWith(words) }.all { it.pressable && it.selected == false }); assertTrue(stage.engine.library.flow.value.games.single { it.title == "Whole Disc" }.here)
            stage.picture("rows-not-downloaded"); assertEquals(emptyList(), faults())
            // Ticked again the row says its games, also once the tick is taken away. The other keeps its words.
            stage.tap(stage.begins("Game Boy Not")!!); stage.settle(); assertTrue(row("Game Boy").startsWith("1 game · "), row("Game Boy")); assertEquals(words, row("PlayStation")); stage.picture("rows-not-downloaded-ticked"); assertEquals(emptyList(), faults()); stage.tap(stage.begins("Game Boy 1 game")!!); stage.settle(); assertTrue(row("Game Boy").startsWith("1 game · "), row("Game Boy"))
            // Tried again it fails again, and that is said again.
            stage.tap(stage.begins("Game Boy 1 game")!!); stage.settle(); stage.tap(foot("Download")!!); ended(); assertEquals(words, row("Game Boy"), "$size, the second time")
            // The file is there now.
            stage.server.trouble = { null }; stage.tap(stage.begins("Game Boy Not")!!); stage.settle(); stage.tap(foot("Download")!!); ended(); stage.until("it is complete") { stage.settle(200); stage.words().count { it.text == words } == 1 }
            // The page is left and opened again, in setup and from Settings.
            setup(size); assertTrue(row("PlayStation").startsWith("1 game · "), stage.describe()); assertTrue(stage.words().none { it.text == words })
            stage.engine.store.setupDone = true; stage.open("library", size); stage.settle(1_500); assertTrue(stage.words().none { it.text == words }); gone(); stage.tap(stage.begins("PlayStation 1 game")!!); stage.settle(); stage.tap(foot("Download")!!); ended(); assertEquals(words, row("PlayStation"), "$size, from Settings"); stage.picture("rows-not-downloaded-settings"); stage.server.trouble = { null }; stage.close()
        }
    }

    @Test
    fun `the server away, no games folder and every game in place are whole on both screens, and a second console waits for its turn`() {
        for (size in Size.entries) {
            LibraryStep.mover = Mover(); stage.server.games.clear(); stage.library(); val found = mutableListOf<String>()
            for ((at, disc) in listOf("psx" to "Far Disc", "ps2" to "Farther Disc").withIndex()) { stage.server.games += FakeServer.Game(300L + at, disc.first, disc.second, "${disc.second}.chd"); stage.server.gameData[disc.second] = ByteArray(40_000) { (it * 7 + at).toByte() } }; stage.engine.library.refreshNow()
            // Two consoles: the first arrives, the other waits. A on one of them stops it, and it can be ticked again.
            val half = java.util.concurrent.CountDownLatch(1); stage.server.halfway = half
            try {
                setup(size); stage.tap(stage.begins("PlayStation 1 game")!!); stage.tap(stage.begins("PlayStation 2 1 game")!!); stage.settle(); stage.tap(foot("Download")!!)
                stage.until("half of it is here") { stage.settle(200); stage.engine.library.flow.value.transfers.any { it.doneBytes == 20_000L } }; stage.settle(); stage.picture("rows-arriving"); found += faults()
                val moving = stage.things().filter { it.pressable && it.words.startsWith("PlayStation") }.map { it.words }; assertTrue(moving.size == 2 && moving.count { it.endsWith("0 of 1 games") } == 1 && moving.count { it.endsWith("Waiting") } == 1, "$moving"); assertEquals(listOf("B Back", "Use helper", "Next"), atFoot())
                val waits = stage.things().single { it.pressable && it.words.endsWith("Waiting") }; val name = waits.words.removeSuffix(" Waiting"); stage.tap(waits); stage.until("it can be ticked again") { stage.settle(200); stage.begins("$name 1 game · ") != null }
            } finally { stage.server.halfway = null; half.countDown() }
            stage.until("it is over") { stage.settle(200); stage.engine.library.comingDown().isEmpty() }
            // Every game of the server is here, and none is missing there.
            stage.server.games.removeAll { game -> stage.engine.library.flow.value.games.any { it.rom?.id == game.id && !it.here } }; File(stage.games, "gba/${Stage.MISSING}.gba").delete(); stage.engine.library.refreshNow(); setup(size); stage.picture("rows-all-here"); found += faults(1); assertEquals(listOf("B Back", "Next"), atFoot())
            stage.server.down = true; stage.engine.library.refreshNow(); stage.open("home", size); setup(size); stage.settle(2_000); stage.picture("rows-away"); found += faults(1); assertTrue(stage.words().any { it.text == "Server not reached" }, stage.describe()); stage.server.down = false
            stage.server.games += FakeServer.Game(310, "psx", "Another", "Another.chd"); stage.engine.library.romsRoots.map { it.path }.forEach(stage.engine.library::removeFolder); stage.engine.library.refreshNow(); setup(size); stage.picture("rows-no-folder"); found += faults(1); assertTrue("Create folder" in atFoot(), atFoot().toString())
            assertEquals(emptyList(), found.distinct(), "$size"); stage.close()
        }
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
