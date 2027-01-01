package io.github.anakin06labs.pixelrelay.app.screens

import androidx.compose.ui.geometry.Offset
import android.content.Intent
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.text.TextLayoutResult
import io.github.anakin06labs.pixelrelay.app.BottomCardHeight
import io.github.anakin06labs.pixelrelay.app.Emulators
import io.github.anakin06labs.pixelrelay.app.Engine
import io.github.anakin06labs.pixelrelay.app.FakeServer
import io.github.anakin06labs.pixelrelay.app.Foreground
import io.github.anakin06labs.pixelrelay.app.InstalledEmulator
import io.github.anakin06labs.pixelrelay.app.MainActivity
import io.github.anakin06labs.pixelrelay.app.Pad
import io.github.anakin06labs.pixelrelay.app.ProtectedAccess
import io.github.anakin06labs.pixelrelay.app.Px
import io.github.anakin06labs.pixelrelay.app.Warnings
import io.github.anakin06labs.pixelrelay.app.choose
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import java.io.File

/*
 * The stage a page of the app is put on, on a PC: the real activity, at a handheld's size, in a scene that is known. A
 * test reads the page as the things on it, presses them as a finger or a controller does, and keeps a picture. Nothing
 * here knows of any one page: what a page has to show is said by its own test.
 */

/** A handheld's screen, by the room it gives the app. */
enum class Size(val word: String, val qualifiers: String, val widthDp: Int, val heightDp: Int) {
    /** Nearly square: 640 by 480. */
    NOVA("nova", "w640dp-h480dp-land-xhdpi", 640, 480),
    /** Wide: 832 by 468. */
    DUO("duo", "w832dp-h468dp-land-xhdpi", 832, 468),
}

/** A button of the controller, or a key of a keyboard, as Android names it; and what Android makes of it when the app leaves it alone. */
enum class Key(val code: Int, val unless: Int? = null) {
    UP(KeyEvent.KEYCODE_DPAD_UP), DOWN(KeyEvent.KEYCODE_DPAD_DOWN), LEFT(KeyEvent.KEYCODE_DPAD_LEFT), RIGHT(KeyEvent.KEYCODE_DPAD_RIGHT),
    /** A is Android's "press" unless the app takes it, and B is its Back: the same as on a handheld. */
    A(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER), B(KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK),
    X(KeyEvent.KEYCODE_BUTTON_X), Y(KeyEvent.KEYCODE_BUTTON_Y), LB(KeyEvent.KEYCODE_BUTTON_L1), RB(KeyEvent.KEYCODE_BUTTON_R1),
    START(KeyEvent.KEYCODE_BUTTON_START), SELECT(KeyEvent.KEYCODE_BUTTON_SELECT),
    /** A keyboard's own. */
    ENTER(KeyEvent.KEYCODE_ENTER), ESCAPE(KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BACK),
}

/** What scrolls up and down, and how far it still can. */
class Scroll(val at: Float, val most: Float, val seen: Rect, /** A list that knows only whether there is more, and not how much. */ val lazy: Boolean = false) {
    /** Whether it can still be scrolled down by [much], or up. */
    fun down(much: Float): Boolean = if (lazy) most > at else most - at >= much
    fun up(much: Float): Boolean = if (lazy) at > 0f else at >= much
}

/**
 * One thing on a page, as a player meets it: its words, where it lies, and whether it can be pressed, is highlighted or
 * is the chosen one. [bounds] is where it lies whole, [seen] the part of it that is not cut away, both in pixels.
 */
class Thing(
    val id: Int, val words: String, val described: String, val bounds: Rect, val seen: Rect,
    val pressable: Boolean, val dimmed: Boolean, val highlighted: Boolean, val selected: Boolean?, val role: String?,
    /** The things it lies in, the nearest last. */
    val within: List<Int>, val scroll: Scroll?,
    /** How many pixels one of the app's own dp is, where it stands. */
    val scale: Float,
) {
    /** What it is called in a fault: what it says, or what it is described as. */
    val name: String get() = (described.ifEmpty { words }).ifEmpty { "(nothing)" }
    fun says(what: String): Boolean = words == what || described == what
    override fun toString(): String = "'" + name + "'" + (if (words.isNotEmpty() && words != name) " \"$words\"" else "") + " " + bounds.box() +
        (if (pressable) " pressable" else "") + (if (dimmed) " dimmed" else "") + (if (highlighted) " HIGHLIGHTED" else "") + (selected?.let { if (it) " chosen" else " not chosen" } ?: "")
}

/** One run of words as it was laid out: whether any of it is cut, and how many lines it took. */
class Words(val text: String, val bounds: Rect, val seen: Rect, val lines: Int, val dots: Boolean, val scroll: Scroll?, val layout: TextLayoutResult?, /** Everything it lies in, by [Thing.id]. */ val within: List<Int>, /** One line that goes by where it is longer than its place. */ val runs: Boolean)

internal fun Rect.box(): String = "[" + left.toInt() + "," + top.toInt() + " " + width.toInt() + "x" + height.toInt() + "]"

class Stage(private val rule: ComposeTestRule) {
    val server = FakeServer()
    lateinit var engine: Engine
        private set
    lateinit var activity: MainActivity
        private set
    private var controller: ActivityController<MainActivity>? = null
    private val app get() = RuntimeEnvironment.getApplication()
    /** How calmly things are shown: at once, unless a test gives the real numbers and a clock of its own. */
    var calm: () -> io.github.anakin06labs.pixelrelay.core.Calm = { io.github.anakin06labs.pixelrelay.core.Calm(0, 0, 0) { System.nanoTime() / 1_000_000 } }
    private var page = "page"
    private var size = Size.NOVA
    private var light = false
    /** Whether the scene is a handheld that was set up. */
    private var ready = false
    /** Whether the screen was last touched by a finger: Android then shows no highlight. */
    private var touched = false

    /** The games folder of the scene, and the folders its emulators save in. Named from where the tests run: as short as a folder is on a handheld, which a page has to find room for. */
    private val top: File = File("build/sd").apply { deleteRecursively(); mkdirs() }
    val games: File = File(top, "ROMs").apply { mkdirs() }
    val saves: File = File(top, "saves").apply { mkdirs() }

    // ---- the scene ----

    private fun begin(filesAllowed: Boolean) {
        Engine.filesAllowed = filesAllowed
        Engine.transport = server
        server.began = System.currentTimeMillis() / 1000 - 3_600
        io.github.anakin06labs.pixelrelay.core.Ties.settledMillis = 0
        ProtectedAccess.pretendLocked = false
        Warnings.cancel()
        MainActivity.wanted.value = null
        forgetPages()
        engine = Engine.forTest(app, calm()).apply { presentForTest = { null } }
        // The list of emulators is not fetched from the network in a test.
        Emulators.listForTest = { null }
        io.github.anakin06labs.pixelrelay.app.Updates.quietForTest = true
        Emulators.forgetForTest(app)
        Engine.installedForTest = { emptyList() }
        // The app's own keeper of background work, which Android starts with the app on a handheld.
        runCatching { androidx.work.WorkManager.initialize(app, androidx.work.Configuration.Builder().build()) }
    }

    /** What the pages keep for as long as the app runs is gone, as when Android has ended the app: one scene never shows the games or the tab of another. */
    private fun forgetPages() {
        fun kept(file: String, name: String) = Class.forName("io.github.anakin06labs.pixelrelay.app.$file").getDeclaredField(name).apply { isAccessible = true }
        (kept("PixelKt", "stickyValues").get(null) as MutableMap<*, *>).clear()
        (kept("EmulatorPageKt", "keptPage").get(null) as MutableMap<*, *>).clear()
        for ((file, name) in listOf("HomePageKt" to "keptHome", "HomePageKt" to "keptTiles", "HomePageKt" to "lastGame", "HomePageKt" to "keptSearch", "HomePageKt" to "keptLast", "LibraryScreensKt" to "keptEntries")) kept(file, name).set(null, null)
        kept("HomePageKt", "keptCounts").set(null, emptyMap<String, Int>())
    }

    /** A handheld on which nothing was set up: no server, no games folder, no emulator, nothing allowed. */
    fun fresh() { begin(filesAllowed = false); allow(false, false, false, false, false) }

    /** Android has ended the app, and it is started anew: what it kept on the handheld is all it knows. Nothing has been read yet. */
    fun coldStart(/** The games are not read before this is let go: on a handheld that takes seconds. */ held: java.util.concurrent.CountDownLatch? = null) {
        runCatching { controller?.pause()?.stop()?.destroy() }; controller = null
        val unlocked = engine.unlockedForTest; val present = engine.presentForTest; forgetPages(); engine = Engine.forTest(app, calm()); engine.unlockedForTest = unlocked; engine.presentForTest = present
        val library = engine.library
        if (held != null) (library.javaClass.getDeclaredField("worker").apply { isAccessible = true }.get(library) as java.util.concurrent.ExecutorService).submit { held.await(30, java.util.concurrent.TimeUnit.SECONDS) }
    }

    /** Unlock is done: what the app looks at to know it is its key, and Android's leave to manage the connection. */
    fun unlockNow() {
        engine.unlockedForTest = true
        File(app.noBackupFilesDir, "bridge-key.pem").apply { parentFile?.mkdirs(); writeText("key") }
        shadowOf(app).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS)
    }

    /** What Android has allowed the app: reading files, running in the background, notifications, drawing over other apps, usage access. */
    fun allow(files: Boolean = true, background: Boolean = true, notifications: Boolean = true, overApps: Boolean = true, usage: Boolean = true) {
        Engine.filesAllowed = files
        shadowOf(app.getSystemService(android.os.PowerManager::class.java)).setIgnoringBatteryOptimizations(app.packageName, background)
        if (notifications) shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS) else shadowOf(app).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(overApps)
        shadowOf(app.getSystemService(android.app.AppOpsManager::class.java)).setMode(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), app.packageName, if (usage) android.app.AppOpsManager.MODE_ALLOWED else android.app.AppOpsManager.MODE_IGNORED)
    }

    /** One emulator the handheld counts as installed. */
    fun emulator(id: String, name: String) = InstalledEmulator(Emulators.known.first { it.id == id }, Emulators.known.first { it.id == id }.packages.first(), name, null)

    /**
     * A handheld that was set up: connected to the server, setup done, a games folder with three games the server has too,
     * and three emulators, two of them with a save and one that keeps its saves in app storage. [unlocked] says whether
     * Unlock was done. Everything the app asks Android for is allowed, until [allow] says otherwise.
     */
    fun setUp(unlocked: Boolean = true, emulators: List<Pair<String, String>> = listOf("retroarch" to "RetroArch", "ppsspp" to "PPSSPP", "nethersx2" to "NetherSX2"), more: () -> Unit = {}) {
        begin(filesAllowed = true)
        ready = true
        engine.connect("http://server.test", "token", "this-device")
        engine.store.setupDone = true
        engine.unlockedForTest = unlocked
        if (unlocked) unlockNow()
        allow()
        val endings = mapOf("gba" to "gba", "snes" to "sfc")
        for ((at, game) in listOf("gba" to "Game", "gba" to "Other", "snes" to "Third").withIndex()) {
            server.games += FakeServer.Game(5L + at, game.first, game.second)
            File(games, game.first + "/" + game.second + "." + endings.getValue(game.first)).apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64) { (game.second.hashCode() shr (it % 4 * 8)).toByte() }) }
        }
        server.sameHere = { system, name -> games.walkTopDown().filter(File::isFile).sorted().firstOrNull { it.nameWithoutExtension == name && it.parentFile!!.name == system }?.readBytes() }
        more()
        engine.library.useFolder(games.path); engine.library.refreshNow()
        val here = emulators.map { emulator(it.first, it.second) }
        Engine.installedForTest = { here }
        // What the pages read as installed is kept by the app from its last look: it is this scene's, and stays so.
        Emulators.javaClass.getDeclaredField("lastLook").apply { isAccessible = true }.set(null, Long.MAX_VALUE / 2 to here)
        // A save for each emulator that keeps them in a folder the app may read.
        if (emulators.any { it.first == Engine.RETROARCH }) {
            File(saves, "retroarch/mGBA/Game.srm").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(400) { (it % 250 + 1).toByte() }); setLastModified(System.currentTimeMillis() - 600_000) }
            engine.give(Engine.RETROARCH, File(saves, "retroarch").path, "RetroArch")
        }
        if (emulators.any { it.first == "ppsspp" }) {
            File(saves, "ppsspp/ULUS10025SAVE000/DATA.BIN").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(400) { 7 }); setLastModified(System.currentTimeMillis() - 600_000) }
            engine.give("ppsspp", File(saves, "ppsspp").path, "PPSSPP")
        }
        engine.sync()
        until("the first look at the saves ends") { !engine.snapshot.value.running }
    }

    /** One game's file on the handheld, of [bytes] that are its own. */
    private fun gameFile(system: String, file: String): File = File(games, "$system/$file").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64) { (file.hashCode() shr (it % 4 * 8)).toByte() }) }

    /** The save RetroArch keeps of a game of the scene, one of its core's own folder. */
    fun saveFile(game: String, core: String = "mGBA"): File = File(saves, "retroarch/$core/$game.srm")

    /** The game is played and saved in RetroArch: its save holds [byte] from now on, and the app looks. Waits until the server has it. */
    fun play(game: String, romId: Long, byte: Int, core: String = "mGBA", ago: Long = 600_000) {
        saveFile(game, core).apply { parentFile!!.mkdirs(); writeBytes(ByteArray(400) { byte.toByte() }); setLastModified(System.currentTimeMillis() - ago) }
        until("the save of $game is on the server") { engine.sync(); server.saves.any { it.romId == romId && it.data.all { one -> one == byte.toByte() } } && !engine.snapshot.value.running }
    }

    /**
     * A handheld in use, as a player's is: four emulators, thirty-five games on it, one of them missing on the server, six
     * that are only on the server, one game saved in two emulators, and "Game" played four times, so that three
     * earlier saves of it are kept.
     */
    fun library(unlocked: Boolean = true) {
        withCard()
        setUp(unlocked, listOf(Engine.RETROARCH to "RetroArch", "ppsspp" to "PPSSPP", "nethersx2" to "NetherSX2", "pokedaisy" to "PokeDaisy")) {
            for ((at, title) in HERE.withIndex()) { server.games += FakeServer.Game(20L + at, "gba", title); gameFile("gba", "$title.gba") }
            gameFile("gba", "$MISSING.gba")
            for ((at, title) in THERE.withIndex()) { server.games += FakeServer.Game(80L + at, "gba", title, "$title.gba"); server.gameData[title] = ByteArray(3_000) { (title.hashCode() + it).toByte() } }
        }
        File(saves, "poke/saves/Game.sav").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(400) { 77 }); setLastModified(System.currentTimeMillis() - 6_000_000) }
        engine.give("pokedaisy", File(saves, "poke/saves").invariantSeparatorsPath, "PokeDaisy", byHand = false)
        // It was seen to save there.
        engine.store.setFlag("live:pokedaisy", true)
        play("Other", 6, 21, ago = 5_000_000); play("Third", 7, 31, "Snes9x", ago = 4_000_000)
        play("Game", 5, 41, ago = 400_000); play("Game", 5, 42, ago = 300_000); play("Game", 5, 43, ago = 200_000)
        until("the save in the second emulator is on the server") { engine.sync(); server.saves.any { it.romId == 5L && "pokedaisy" in it.slot } && !engine.snapshot.value.running }
    }

    /** The handheld's memory card, with the games folder and the saves on it, for a scene that has one. */
    val sdCard: File get() = top

    private fun withCard() {
        val own = android.os.Environment.getExternalStorageDirectory().apply { mkdirs() }
        File(own, "Download").mkdirs()
        io.github.anakin06labs.pixelrelay.app.Storage.rootsForTest = listOf(own, top)
    }

    /**
     * A handheld with a memory card, on which melonDS's saves lie in two folders, so that the player has to say which: a few
     * folders down in "Emulation", and in "Old", with other progress. Beside them are folders that hold no saves.
     */
    fun twoFolders() {
        withCard()
        for ((path, byte) in listOf("Emulation/nds/saves/Fourth.sav" to 9, "Old/Fourth.sav" to 5, "Emulation/nds/cheats/notes.txt" to 1, "Music/song.mp3" to 1)) File(top, path).apply { parentFile!!.mkdirs(); writeBytes(ByteArray(400) { byte.toByte() }); setLastModified(System.currentTimeMillis() - 600_000) }
        setUp(emulators = listOf(Engine.RETROARCH to "RetroArch", "ppsspp" to "PPSSPP", "melonds" to "melonDS")) { server.games += FakeServer.Game(8, "nds", "Fourth"); gameFile("nds", "Fourth.nds") }
        engine.give("melonds", top.path, "melonDS")
        until("melonDS's saves are found in two folders") { engine.sync(); engine.severalPlaces("melonds").size == 2 && !engine.snapshot.value.running }
    }

    /** Waits for something that is done on another thread. */
    fun until(what: String, seconds: Int = 20, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (!done()) { check(System.currentTimeMillis() < end) { "never happened: $what\nsaves here: " + engine.snapshot.value.statuses.map { it.source + "/" + it.title + " " + it.state } + "\nsaves there: " + server.saves.map { it.fileName + " " + it.slot } }; Thread.sleep(20); runCatching { shadowOf(android.os.Looper.getMainLooper()).idle() } }
    }

    // ---- the page ----

    /**
     * Opens the app on [page], as `am start --es screen` does in a test build, on a screen of [size], in the dark or the
     * [light] look. [more] gives the other extras a test build understands.
     */
    fun open(page: String, size: Size = Size.NOVA, light: Boolean = false, touch: Boolean = false, /** False to see it from its first frame on: it is then not waited for. */ settled: Boolean = true, more: Intent.() -> Unit = {}) {
        this.page = page; this.size = size; this.light = light
        RuntimeEnvironment.setQualifiers(size.qualifiers)
        // A handheld is held by its controller: Android shows the highlight from the first moment. Opened by a finger, it shows none until a button is pressed.
        touchMode(touch); touched = touch
        Px.choose(engine.store, light = light)
        rule.mainClock.autoAdvance = false
        val intent = Intent(app, MainActivity::class.java).putExtra("screen", page).apply(more)
        // A handheld that was not set up shows setup, whatever page is asked for: a test build can be told to show the page all the same.
        if (!ready) intent.putExtra("skipSetup", true)
        // Opened again, as after the player closed it: only one is ever on the screen.
        runCatching { controller?.pause()?.stop()?.destroy() }
        controller = Robolectric.buildActivity(MainActivity::class.java, intent).setup().also { runCatching { it.windowFocusChanged(true) } }
        activity = controller!!.get()
        if (settled) settle()
        // A save that went up as the scene was made is called synced on the bottom card for a moment, counted from when it went by the computer's clock.
        // How much of that moment is left when the page opens is up to the computer's speed: it is let pass, and every test finds the page as it stays.
        if (settled) until("the word that a save was synced just now is over") { (card()?.name?.endsWith("Synced. Just now") != true).also { over -> if (!over) settle(300) } }
    }

    /** The handheld was started again since a connection to it last opened, or was not, and is on Wi-Fi, or is not. */
    fun since(restarted: Boolean, wifi: Boolean) = io.github.anakin06labs.pixelrelay.app.sinceLast(app, restarted, wifi)

    /** Tells the stand-in for Android whether the screen was last touched by a finger. */
    private fun touchMode(touch: Boolean) {
        org.robolectric.shadows.ShadowWindowManagerGlobal::class.java.getDeclaredMethod("setInTouchMode", Boolean::class.javaPrimitiveType).apply { isAccessible = true }.invoke(null, touch)
    }

    /** What Android does at a press: a finger puts the highlight away, and a key that moves brings it back. True when that gave the highlight a place. */
    private fun byTouch(touch: Boolean): Boolean {
        touchMode(touch)
        val root = activity.window.decorView.let { it.javaClass.getMethod("getViewRootImpl").invoke(it) } ?: return false
        return runCatching { root.javaClass.getDeclaredMethod("ensureTouchMode", Boolean::class.javaPrimitiveType).apply { isAccessible = true }.invoke(root, touch) == true }.onFailure { println("touch mode could not be changed: $it") }.getOrDefault(false)
    }

    /** Another app is in front, as a game is; and the app is come back to. */
    fun away() { controller!!.pause().stop(); step(100) }
    fun back() { controller!!.restart().start().resume(); settle() }

    /** Says which page the player has gone to since the app was opened: pictures are named for it. */
    fun nowOn(page: String) { this.page = page }

    /** Leaves the stage as it was found: the next scene begins from nothing. */
    fun close() {
        runCatching { controller?.pause()?.stop()?.destroy() }
        controller = null
        Warnings.cancel(); Pad.clear(); MainActivity.wanted.value = null; ProtectedAccess.pretendLocked = false
        Engine.installedForTest = null; Foreground.frontForTest = null; Foreground.openingsForTest = null; Engine.transport = null; Engine.filesAllowed = null
        Px.dark = true; Px.picked = Px.Accents.first()
        io.github.anakin06labs.pixelrelay.app.Storage.rootsForTest = null
        top.deleteRecursively()
    }

    /**
     * Waits until the page stands still: what moves has ended (a page fading in, the highlight gliding, the card coming
     * up), what is read on another thread has been read, and two looks at the page a moment apart find the same.
     */
    fun settle(atLeastMillis: Long = 700) {
        var before = ""
        var same = 0
        var gone = 0L
        // What is read for the page is waited for, and no longer than a player would: something that goes on is no reading.
        val patience = System.currentTimeMillis() + 6_000
        val end = System.currentTimeMillis() + 15_000
        while (same < 3 || gone < atLeastMillis) {
            step(100); gone += 100
            Thread.sleep(8)
            val now = signature()
            if (System.currentTimeMillis() < patience && busy()) same = 0
            else if (now == before) same++ else { same = 0; before = now }
            check(System.currentTimeMillis() < end) { "the page never stood still:\n" + describe() }
        }
    }

    /** Lets [millis] of the app's own time pass, frame by frame. */
    fun step(millis: Long) {
        runCatching { shadowOf(android.os.Looper.getMainLooper()).idle() }
        rule.mainClock.advanceTimeBy(millis)
        rule.waitForIdle()
        runCatching { shadowOf(android.os.Looper.getMainLooper()).idle() }
    }

    /**
     * So long the page's clock goes as the computer's does, as on a handheld. Elsewhere it runs ahead, to save time: what the app reads from the storage
     * meanwhile then comes later than it ever would for a player.
     */
    fun live(millis: Long) { var at = System.currentTimeMillis(); val end = at + millis; while (at < end) { Thread.sleep(16); val now = System.currentTimeMillis(); step(now - at); at = now } }

    /** Whether the app is reading something for the page on another thread: what it finds is not on the page yet. */
    /** Whether something is being read for the page on another thread. */
    fun busy(): Boolean = Thread.getAllStackTraces().any { (thread, stack) -> thread.name.startsWith("DefaultDispatcher-worker") && stack.isNotEmpty() && stack.none { it.className.endsWith("CoroutineScheduler\$Worker") && it.methodName in setOf("park", "tryPark") } }

    private fun signature(): String = things().joinToString("\n") { it.toString() + (it.scroll?.at ?: "") } + "\n" + words().joinToString("|") { it.text + it.bounds.box() }

    // ---- reading it ----

    /** The whole screen, in pixels. */
    val screen: Rect get() = rule.onAllNodes(isRoot()).fetchSemanticsNodes().first().let { Rect(0f, 0f, it.size.width.toFloat(), it.size.height.toFloat()) }

    /** How many pixels a dp of the handheld is: what a finger is measured in. The app draws its own dp smaller or larger. */
    val density: Float get() = app.resources.displayMetrics.density

    /**
     * Everything on the page that says something, can be pressed, is highlighted or is a choice, in the order it is laid
     * down. A tab that is kept ready beside the screen is left out: it is not on the page. Not [merged], every piece is
     * given by itself: a mark inside a row, a word inside a button.
     */
    fun things(merged: Boolean = true): List<Thing> {
        val out = mutableListOf<Thing>()
        val wide = screen.width
        fun walk(node: SemanticsNode, within: List<Int>, scroll: Scroll?) {
            val config = node.config
            val whole = whole(node)
            if (whole.left >= wide * 2) return
            val range = config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
            val under = if (range != null) Scroll(range.value(), range.maxValue(), node.boundsInRoot, config.getOrNull(SemanticsActions.ScrollToIndex) != null) else scroll
            val words = config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
            val described = config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(", ").orEmpty()
            val press = config.getOrNull(SemanticsActions.OnClick) != null
            val focused = config.getOrNull(SemanticsProperties.Focused) == true
            val selected = config.getOrNull(SemanticsProperties.Selected)
            val inside = if (words.isNotEmpty() || described.isNotEmpty() || press || focused || selected != null) {
                out += Thing(
                    node.id, words, described, whole, node.boundsInRoot, press, config.getOrNull(SemanticsProperties.Disabled) != null, focused, selected,
                    config.getOrNull(SemanticsProperties.Role)?.toString(), within, under, node.layoutInfo.density.density,
                )
                within + node.id
            } else within
            for (child in node.children) walk(child, inside, under)
        }
        for (root in rule.onAllNodes(isRoot(), useUnmergedTree = !merged).fetchSemanticsNodes()) walk(root, emptyList(), null)
        return out
    }

    /** Where a thing lies whole, whatever cuts it: as it is drawn, so a piece that is drawn smaller has its smaller size. */
    private fun whole(node: SemanticsNode): Rect {
        val at = node.layoutInfo.coordinates
        var drawn = 1f
        if (at.isAttached && at.size.width > 0) { var root = at; while (true) root = root.parentLayoutCoordinates ?: break; drawn = root.localBoundingBoxOf(at, clipBounds = false).width / at.size.width }
        return Rect(node.positionInRoot, androidx.compose.ui.geometry.Size(node.size.width * drawn, node.size.height * drawn))
    }

    /** Every run of words on the page, each as it was laid out. */
    fun words(): List<Words> {
        val out = mutableListOf<Words>()
        val wide = screen.width
        fun walk(node: SemanticsNode, scroll: Scroll?, within: List<Int>) {
            val config = node.config
            val whole = whole(node)
            if (whole.left >= wide * 2) return
            val range = config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
            val under = if (range != null) Scroll(range.value(), range.maxValue(), node.boundsInRoot, config.getOrNull(SemanticsActions.ScrollToIndex) != null) else scroll
            val text = config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
            if (text != null) {
                val laid = mutableListOf<TextLayoutResult>()
                config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid)
                val layout = laid.firstOrNull()
                val runs = node.layoutInfo.getModifierInfo().any { "Marquee" in it.modifier.javaClass.name }
                // A line that goes by reports its whole length: what is seen of it is what lies in its place.
                val place = if (runs) node.layoutInfo.parentInfo?.coordinates?.takeIf { it.isAttached }?.boundsInRoot() else null
                val seen = if (place != null) node.boundsInRoot.intersect(place).let { if (it.width < 0f || it.height < 0f) Rect.Zero else it } else node.boundsInRoot
                out += Words(text, whole, seen, layout?.lineCount ?: 1, layout != null && (0 until layout.lineCount).any { layout.isLineEllipsized(it) }, under, layout, within, runs)
            }
            for (child in node.children) walk(child, under, within + node.id)
        }
        for (root in rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()) walk(root, null, emptyList())
        return out
    }

    /** The words that lie in [thing], or are its own, in the order they are laid down. */
    fun wordsIn(thing: Thing): List<Words> = words().filter { thing.id in it.within && it.text.isNotBlank() }

    /** The one thing that says [what], in its words or in what it is described as. */
    fun thing(what: String): Thing = things().filter { it.says(what) }.let { found ->
        check(found.size == 1) { "'$what' is on the page ${found.size} times:\n" + describe() }
        found.single()
    }

    fun has(what: String): Boolean = things().any { it.says(what) }

    /** The thing the highlight is on, or null when it is on nothing. */
    fun highlighted(): Thing? = things().filter { it.highlighted }.let { on ->
        check(on.size <= 1) { "the highlight is on ${on.size} things: " + on.joinToString { it.name } }
        on.singleOrNull()
    }

    /**
     * The bottom card, when it is up: the one piece as wide as the page and of the card's own height, or taller for a further line, that is not pressed
     * itself. Null when there is none.
     */
    fun card(): Thing? = things().firstOrNull { !it.pressable && it.within.isEmpty() && it.bounds.width > screen.width * 0.75f && it.bounds.height in BottomCardHeight.value * it.scale - 2f..BottomCardHeight.value * it.scale * 2 && it.bounds.center.y > screen.height / 2 }

    /** The thing whose name begins with [what]: a card that goes on with its mark and its day. Null when there is none; the first when there are several. */
    fun begins(what: String): Thing? = things().firstOrNull { it.name.startsWith(what) }

    /**
     * What is wrong with where the highlight is, or null when it is where a player can see and use it: on one thing of the
     * page, whole on the screen and clear of the bottom card, and neither on Disko nor on the tab of another section.
     */
    fun lost(): String? {
        val all = things()
        val at = all.filter { it.highlighted }.let { on -> if (on.size > 1) return "the highlight is on ${on.size} things: " + on.joinToString { it.name }; on.singleOrNull() } ?: return "nothing is highlighted"
        if (at.name.startsWith("Disko")) return "the highlight is on Disko"
        if (at.name in SECTIONS && at.selected == false) return "the highlight is on the tab '${at.name}' of another section"
        if (at.bounds.top < -2f || at.bounds.left < -2f || at.bounds.right > screen.right + 2f || at.bounds.bottom > screen.bottom + 2f) return "the highlight is on '${at.name.take(50)}', which is not whole on the screen: " + at.bounds.box()
        val card = card() ?: return null
        if (at.id != card.id && card.id !in at.within && at.bounds.bottom > card.bounds.top + 2f) return "the highlight is on '${at.name.take(50)}', which lies under the bottom card"
        return null
    }

    /** Where a walk over a page with the d-pad came: everything it stood on, by name, and what was wrong on the way. */
    class Walked(val stood: Set<String>, val faults: List<String>)

    /**
     * Presses every way of the d-pad on everything the highlight can be brought to, from where it stands, and says what it
     * stood on. Wherever it goes it has to be in its place ([lost]), and from everything it stood on there is a way back to
     * where it began. For a page of a handful of things: [most] presses at the most.
     */
    fun walk(most: Int = 220): Walked {
        val ways = linkedMapOf<String, MutableMap<Key, String>>()
        val faults = linkedSetOf<String>()
        val keys = listOf(Key.DOWN, Key.RIGHT, Key.UP, Key.LEFT)
        lost()?.let { faults += "at first: $it" }
        val began = highlighted()?.name ?: return Walked(emptySet(), faults.toList())
        ways[began] = mutableMapOf()
        var at = began
        fun next(to: Key): String? {
            press(to)
            // The tabs of the other sections stand in the bar, and the d-pad may go there: only a page that opens there is at fault.
            val fault = lost()?.takeIf { "of another section" !in it }
            if (fault != null) faults += to.name + " on '" + at.take(50) + "': " + fault
            val now = highlighted()?.name
            if (now != null) { ways.getValue(at)[to] = now; ways.getOrPut(now) { mutableMapOf() }; at = now }
            return now
        }
        /** The keys that lead from one thing to the nearest that [wanted] is true of, by the ways known. */
        fun road(from: String, wanted: (String) -> Boolean): List<Key>? {
            val seen = mutableMapOf(from to emptyList<Key>()); val queue = ArrayDeque(listOf(from))
            while (queue.isNotEmpty()) { val one = queue.removeFirst(); if (wanted(one)) return seen.getValue(one); for ((key, to) in ways[one].orEmpty()) if (to !in seen) { seen[to] = seen.getValue(one) + key; queue += to } }
            return null
        }
        var presses = 0
        while (presses < most) {
            val untried = keys.firstOrNull { it !in ways.getValue(at) }
            if (untried != null) { presses++; if (next(untried) == null) break; continue }
            val road = road(at) { one -> keys.any { it !in ways.getValue(one) } } ?: break
            if (road.isEmpty()) break
            // One step at a time: where a page remembers its place, the same key may lead elsewhere the second time.
            presses++; if (next(road.first()) == null) break
        }
        check(presses < most) { "the page was not walked to its end in $most presses: " + ways.keys }
        for (one in ways.keys) if (road(one) { it == began } == null) faults += "from '" + one.take(50) + "' the d-pad never leads back to '" + began.take(50) + "'"
        return Walked(ways.keys.toSet(), faults.toList())
    }

    /**
     * From the text box to what was found, with the controller: down, and after the keyboard's Search key down and the other
     * ways of the d-pad. Null when the first down does it, else where each press led. The highlight is on a result then,
     * unless no press led there.
     */
    fun toResults(result: (String) -> Boolean): String? {
        fun on() = highlighted()?.name ?: "nothing"
        press(Key.DOWN); if (result(on())) return null
        val trail = mutableListOf("down: " + on())
        searchKey()
        for (key in listOf(Key.DOWN, Key.DOWN, Key.DOWN, Key.LEFT, Key.DOWN, Key.RIGHT, Key.DOWN)) { press(key); trail += key.name.lowercase() + ": " + on().take(30); if (result(on())) break }
        return "from the text box the results are not the next thing down. Pressed, with the keyboard put away after the first: " + trail.joinToString(", ")
    }

    /** The Search key of the keyboard on the screen, which puts the keyboard away. */
    fun searchKey() { box().onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH); settle() }

    /** Types into the page's text box, as the keyboard on the screen does. */
    fun type(text: String) { val box = box(); box.setText(text); box.setSelection(text.length); settle() }

    private fun box(): android.widget.EditText {
        fun boxes(view: android.view.View): List<android.widget.EditText> = if (view is android.widget.EditText) listOf(view) else if (view is android.view.ViewGroup) (0 until view.childCount).flatMap { boxes(view.getChildAt(it)) } else emptyList()
        return boxes(activity.window.decorView).also { check(it.size == 1) { "there are ${it.size} text boxes on the page" } }.single()
    }

    /** The things that lie in [outer]. */
    fun inside(outer: Thing): List<Thing> = things().filter { outer.id in it.within }

    /** The page as text, for a fault that has to show what was there. */
    fun describe(): String = things().joinToString("\n") { "  ".repeat(it.within.size) + it }

    // ---- pressing ----

    /** A finger taps the thing that says [what]. */
    fun tap(what: String) = tap(thing(what))

    /** A finger taps the middle of what is seen of [thing]: down and up, through the activity as Android hands them on. */
    fun tap(thing: Thing) {
        val at = thing.seen.center
        byTouch(true); touched = true
        val down = android.os.SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(down, down + if (action == MotionEvent.ACTION_UP) 40 else 0, action, at.x, at.y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            activity.dispatchTouchEvent(event); event.recycle()
            step(48)
        }
        settle()
    }

    /** A finger goes down at [from], moves to [to] in small steps, [every] milliseconds each, and is lifted there: a tap where the two are one. */
    fun finger(from: Offset, to: Offset = from, every: Long = 16) {
        byTouch(true); touched = true; val down = android.os.SystemClock.uptimeMillis(); val steps = if (from == to) 0 else 12
        fun send(action: Int, at: Offset, after: Long) { val event = MotionEvent.obtain(down, down + after, action, at.x, at.y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }; activity.dispatchTouchEvent(event); event.recycle(); step(16) }
        send(MotionEvent.ACTION_DOWN, from, 0); for (n in 1..steps) send(MotionEvent.ACTION_MOVE, from + (to - from) * (n / steps.toFloat()), n * every)
        send(MotionEvent.ACTION_UP, to, steps * every + if (every < 10) 1 else 40); settle()
    }

    /**
     * A button of the controller, or a key, pressed and let go [times], through the activity as on a handheld. One the
     * app does not take is handed on as Android hands it on: A as "press", B and Escape as Back.
     */
    fun press(key: Key, times: Int = 1) {
        repeat(times) {
            send(key, between = { step(48) })
            step(48)
            settle(300)
        }
    }

    /** The same button pressed [times] without waiting for the page, one press every [every] ms, as with a quick thumb; then the page comes to rest. */
    fun rapid(key: Key, times: Int, every: Long) { repeat(times) { send(key, between = { step(every / 2) }); step(every - every / 2) }; settle(600) }

    /** The keys that move or press, by which Android knows the player holds a controller: at one of them it leaves the mode a finger put it in. */
    private val moving = setOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_TAB)

    /**
     * One key as Android delivers it. After a finger, the first key that moves or presses only brings the highlight back,
     * to where Android puts it, and is used up by that; any other button (LB, RB, X, B) leaves the screen as a finger
     * left it, with no highlight.
     */
    private fun deliver(event: KeyEvent): Boolean {
        if (touched && event.action == KeyEvent.ACTION_DOWN && event.keyCode in moving) {
            touched = false
            if (byTouch(false)) return true
        }
        return activity.dispatchKeyEvent(event) || event.action == KeyEvent.ACTION_DOWN && moved(event.keyCode)
    }

    /** What Android does with a key of the d-pad nothing took: the highlight goes to the nearest thing that way, out of a text box as well. */
    private fun moved(code: Int): Boolean {
        val way = when (code) { KeyEvent.KEYCODE_DPAD_UP -> android.view.View.FOCUS_UP; KeyEvent.KEYCODE_DPAD_DOWN -> android.view.View.FOCUS_DOWN; KeyEvent.KEYCODE_DPAD_LEFT -> android.view.View.FOCUS_LEFT; KeyEvent.KEYCODE_DPAD_RIGHT -> android.view.View.FOCUS_RIGHT; else -> return false }
        val root = activity.window.decorView as android.view.ViewGroup
        val from = root.findFocus() ?: return root.restoreDefaultFocus()
        val to = from.focusSearch(way)
        if (to != null && to !== from) {
            val seen = android.graphics.Rect(); from.getFocusedRect(seen)
            root.offsetDescendantRectToMyCoords(from, seen); root.offsetRectIntoDescendantCoords(to, seen)
            if (to.requestFocus(way, seen)) return true
        }
        return root.dispatchUnhandledMove(from, way)
    }

    /** Down and up of [key], with nothing waited for after it: what [strip] looks at frame by frame. */
    fun send(key: Key, between: () -> Unit = {}) {
        val down = android.os.SystemClock.uptimeMillis()
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            fun event(code: Int, flags: Int) = KeyEvent(down, down + if (action == KeyEvent.ACTION_UP) 40 else 0, action, code, 0, 0, 1, 0, flags or KeyEvent.FLAG_FROM_SYSTEM, if (key == Key.ENTER || key == Key.ESCAPE) InputDevice.SOURCE_KEYBOARD else InputDevice.SOURCE_GAMEPAD)
            val taken = deliver(event(key.code, 0))
            if (!taken && key.unless != null) deliver(event(key.unless, KeyEvent.FLAG_FALLBACK))
            if (action == KeyEvent.ACTION_DOWN) between()
        }
    }

    /**
     * A move, frame by frame, for somebody to look at: a picture before [act], then one every 16 ms of the app's own clock
     * until the page stands still, saved as `moves/<name>-NN.png`. The last frame is the page as it settles.
     */
    fun strip(name: String, act: () -> Unit): List<File> {
        val folder = File(PICTURES, "moves").apply { mkdirs() }
        val plain = listOf(name, size.word, if (light) "light" else "dark").joinToString("-").replace(Regex("[^A-Za-z0-9.-]+"), "_")
        folder.listFiles().orEmpty().filter { it.name.startsWith("$plain-") }.forEach { it.delete() }
        val frames = mutableListOf(drawn())
        act()
        var still = 0
        while (frames.size < 140 && still < 20) {
            step(16)
            val now = drawn()
            still = if (quiet(now).sameAs(quiet(frames.last()))) still + 1 else 0
            frames += now
        }
        // The frames after the last change are all the same: one of them is kept.
        val kept = frames.dropLast((still - 1).coerceAtLeast(0))
        settle(300)
        check(quiet(drawn()).sameAs(quiet(kept.last()))) { "the last frame of '$name' is not the page as it settled: they differ " + differing(quiet(drawn()), quiet(kept.last())) }
        return kept.mapIndexed { at, frame ->
            File(folder, plain + "-" + at.toString().padStart(2, '0') + ".png").also { file -> file.outputStream().use { frame.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        }
    }

    /** A picture without Disko, who blinks by himself on a page that stands still. */
    private fun quiet(shot: android.graphics.Bitmap): android.graphics.Bitmap {
        val his = things().firstOrNull { it.name.startsWith("Disko") }?.bounds ?: return shot
        return shot.copy(android.graphics.Bitmap.Config.ARGB_8888, true).also { android.graphics.Canvas(it).drawRect(his.left, his.top, his.right, his.bottom, android.graphics.Paint()) }
    }

    /** Where two pictures of the page differ, for a fault that has to say it. */
    private fun differing(one: android.graphics.Bitmap, other: android.graphics.Bitmap): String {
        val at = (0 until one.height).flatMap { y -> (0 until one.width).filter { one.getPixel(it, y) != other.getPixel(it, y) }.map { it to y } }
        return if (at.isEmpty()) "nowhere" else "from " + at.minOf { it.first } + "," + at.minOf { it.second } + " to " + at.maxOf { it.first } + "," + at.maxOf { it.second }
    }

    // ---- the picture ----

    /** The page as it is drawn now. */
    fun drawn(): android.graphics.Bitmap {
        val view = activity.window.decorView
        return android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888).also { view.draw(android.graphics.Canvas(it)) }
    }

    /** The color drawn at one point of [where]: [across] and [down] of the way through it, as red, green and blue. */
    fun colorIn(where: Rect, across: Float = 0.5f, down: Float = 0.5f): Triple<Int, Int, Int> {
        val pixel = drawn().getPixel((where.left + where.width * across).toInt(), (where.top + where.height * down).toInt())
        return Triple(android.graphics.Color.red(pixel), android.graphics.Color.green(pixel), android.graphics.Color.blue(pixel))
    }

    /**
     * How many pixels of [where] in a picture [shot] are in another color than most of it: whether anything is drawn there
     * at all. With [like], only the pixels of such a color are counted.
     */
    fun ink(shot: android.graphics.Bitmap, where: Rect, like: ((red: Int, green: Int, blue: Int) -> Boolean)? = null): Int {
        val left = where.left.toInt().coerceIn(0, shot.width - 1); val top = where.top.toInt().coerceIn(0, shot.height - 1)
        val wide = (where.right.toInt().coerceAtMost(shot.width) - left).coerceAtLeast(0); val high = (where.bottom.toInt().coerceAtMost(shot.height) - top).coerceAtLeast(0)
        if (wide == 0 || high == 0) return 0
        val pixels = IntArray(wide * high).also { shot.getPixels(it, 0, wide, left, top, wide, high) }
        if (like != null) return pixels.count { like(android.graphics.Color.red(it), android.graphics.Color.green(it), android.graphics.Color.blue(it)) }
        val most = pixels.groupBy { it }.maxByOrNull { it.value.size }!!.key
        fun far(a: Int, b: Int) = kotlin.math.abs(android.graphics.Color.red(a) - android.graphics.Color.red(b)) + kotlin.math.abs(android.graphics.Color.green(a) - android.graphics.Color.green(b)) + kotlin.math.abs(android.graphics.Color.blue(a) - android.graphics.Color.blue(b))
        return pixels.count { far(it, most) > 60 }
    }

    /** Saves the page as it is drawn, under what it [shows], and returns the file. Pictures are kept out of what is tracked. */
    fun picture(shows: String): File {
        val bitmap = drawn()
        val file = File(PICTURES, listOf(page, shows, size.word, if (light) "light" else "dark").joinToString("-").replace(Regex("[^A-Za-z0-9.-]+"), "_") + ".png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    companion object {
        private val SECTIONS = setOf("Home", "Activity", "Settings")

        /** The games of [library], beside those of [setUp]: on the handheld and on the server; on the handheld alone; on the server alone. */
        val HERE = listOf(
            "Amber Road", "Bridge Builders", "Castle of Tides", "Copper Valley", "Dune Racer", "Echo Island", "Falcon Peak", "Garden Quest", "Harbor Lights", "Iron Orchard",
            "Juniper Trail", "Kite Battle", "Lantern Keep", "Marble Run", "Northern Express", "Oak and Ember", "Paper Kingdom", "Quarry Town", "River Knights", "Silver Compass",
            "The Extraordinary Adventures of Captain Bartholomew", "Umbra", "Velvet Storm", "Winter Harvest", "Xenon Drift", "Yellow Lighthouse", "Zephyr", "Moonlit Harbor", "Rocket Garden", "Stone Circle", "Tiny Tactics",
        )
        const val MISSING = "Lost Prototype"
        val THERE = listOf("Alpine Dash", "Desert Bloom", "Glass Tower", "Midnight Ferry", "Sunken City", "Wild Orchard")

        /** Where pictures go: beside the project's other private output, never in a tracked folder. Tests run in `android/app`. */
        val PICTURES = File("../../private/qa/out/screens")
    }
}
