package io.github.anakin06labs.pixelrelay.app.screens

import android.content.Intent
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.ui.geometry.Rect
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
import java.nio.file.Files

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
class Scroll(val at: Float, val most: Float, val seen: Rect)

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
class Words(val text: String, val bounds: Rect, val seen: Rect, val lines: Int, val dots: Boolean, val scroll: Scroll?, val layout: TextLayoutResult?, /** Everything it lies in, by [Thing.id]. */ val within: List<Int>)

internal fun Rect.box(): String = "[" + left.toInt() + "," + top.toInt() + " " + width.toInt() + "x" + height.toInt() + "]"

class Stage(private val rule: ComposeTestRule) {
    val server = FakeServer()
    lateinit var engine: Engine
        private set
    lateinit var activity: MainActivity
        private set
    private var controller: ActivityController<MainActivity>? = null
    private val app get() = RuntimeEnvironment.getApplication()
    private var page = "page"
    private var size = Size.NOVA
    private var light = false
    /** Whether the scene is a handheld that was set up. */
    private var ready = false
    /** Whether the screen was last touched by a finger: Android then shows no highlight. */
    private var touched = false

    /** The games folder of the scene, and the folders its emulators save in. */
    val games: File = Files.createTempDirectory("games").toFile()
    val saves: File = Files.createTempDirectory("saves").toFile()

    // ---- the scene ----

    private fun begin(filesAllowed: Boolean) {
        Engine.filesAllowed = filesAllowed
        Engine.transport = server
        io.github.anakin06labs.pixelrelay.core.Ties.settledMillis = 0
        ProtectedAccess.pretendLocked = false
        Warnings.cancel()
        MainActivity.wanted.value = null
        engine = Engine.forTest(app)
        // The list of emulators is not fetched from the network in a test.
        Emulators.listForTest = { null }
        Emulators.forgetForTest(app)
        Engine.installedForTest = { emptyList() }
        // The app's own keeper of background work, which Android starts with the app on a handheld.
        runCatching { androidx.work.WorkManager.initialize(app, androidx.work.Configuration.Builder().build()) }
    }

    /** A handheld on which nothing was set up: no server, no games folder, no emulator, nothing allowed. */
    fun fresh() { begin(filesAllowed = false); allow(false, false, false, false, false) }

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
    fun setUp(unlocked: Boolean = true, emulators: List<Pair<String, String>> = listOf("retroarch" to "RetroArch", "ppsspp" to "PPSSPP", "nethersx2" to "NetherSX2")) {
        begin(filesAllowed = true)
        ready = true
        engine.connect("http://server.test", "token", "this-device")
        engine.store.setupDone = true
        engine.unlockedForTest = unlocked
        if (unlocked) {
            // What the app looks at to know that Unlock was done: its key, and Android's leave to manage the connection.
            File(app.noBackupFilesDir, "bridge-key.pem").apply { parentFile?.mkdirs(); writeText("key") }
            shadowOf(app).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS)
        }
        allow()
        val endings = mapOf("gba" to "gba", "snes" to "sfc")
        for ((at, game) in listOf("gba" to "Game", "gba" to "Other", "snes" to "Third").withIndex()) {
            server.games += FakeServer.Game(5L + at, game.first, game.second)
            File(games, game.first + "/" + game.second + "." + endings.getValue(game.first)).apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64) { (game.second.hashCode() shr (it % 4 * 8)).toByte() }) }
        }
        server.sameHere = { system, name -> games.walkTopDown().filter(File::isFile).firstOrNull { it.nameWithoutExtension == name && it.parentFile!!.name == system }?.readBytes() }
        engine.library.useFolder(games.path); engine.library.refreshNow()
        val here = emulators.map { emulator(it.first, it.second) }
        Engine.installedForTest = { here }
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

    /** Waits for something that is done on another thread. */
    fun until(what: String, seconds: Int = 20, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (!done()) { check(System.currentTimeMillis() < end) { "never happened: $what" }; Thread.sleep(20); runCatching { shadowOf(android.os.Looper.getMainLooper()).idle() } }
    }

    // ---- the page ----

    /**
     * Opens the app on [page], as `am start --es screen` does in a test build, on a screen of [size], in the dark or the
     * [light] look. [more] gives the other extras a test build understands.
     */
    fun open(page: String, size: Size = Size.NOVA, light: Boolean = false, touch: Boolean = false, more: Intent.() -> Unit = {}) {
        this.page = page; this.size = size; this.light = light
        RuntimeEnvironment.setQualifiers(size.qualifiers)
        // A handheld is held by its controller: Android shows the highlight from the first moment. Opened by a finger, it shows none until a button is pressed.
        touchMode(touch); touched = touch
        Px.choose(engine.store, light = light)
        rule.mainClock.autoAdvance = false
        val intent = Intent(app, MainActivity::class.java).putExtra("screen", page).apply(more)
        // A handheld that was not set up shows setup, whatever page is asked for: a test build can be told to show the page all the same.
        if (!ready) intent.putExtra("skipSetup", true)
        controller = Robolectric.buildActivity(MainActivity::class.java, intent).setup().also { runCatching { it.windowFocusChanged(true) } }
        activity = controller!!.get()
        settle()
    }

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

    /** Says which page the player has gone to since the app was opened: pictures are named for it. */
    fun nowOn(page: String) { this.page = page }

    /** Leaves the stage as it was found: the next scene begins from nothing. */
    fun close() {
        runCatching { controller?.pause()?.stop()?.destroy() }
        controller = null
        Warnings.cancel(); Pad.clear(); MainActivity.wanted.value = null; ProtectedAccess.pretendLocked = false
        Engine.installedForTest = null; Foreground.frontForTest = null; Foreground.openingsForTest = null; Engine.transport = null; Engine.filesAllowed = null
        Px.dark = true; Px.picked = Px.Accents.first()
        games.deleteRecursively(); saves.deleteRecursively()
    }

    /**
     * Waits until the page stands still: what moves has ended (a page fading in, the highlight gliding, the card coming
     * up), what is read on another thread has been read, and two looks at the page a moment apart find the same.
     */
    fun settle(atLeastMillis: Long = 700) {
        var before = ""
        var same = 0
        var gone = 0L
        val end = System.currentTimeMillis() + 15_000
        while (same < 3 || gone < atLeastMillis) {
            step(100); gone += 100
            Thread.sleep(8)
            val now = signature()
            if (now == before) same++ else { same = 0; before = now }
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
            val whole = Rect(node.positionInRoot, androidx.compose.ui.geometry.Size(node.size.width.toFloat(), node.size.height.toFloat()))
            if (whole.left >= wide * 2) return
            val range = config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
            val under = if (range != null) Scroll(range.value(), range.maxValue(), node.boundsInRoot) else scroll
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

    /** Every run of words on the page, each as it was laid out. */
    fun words(): List<Words> {
        val out = mutableListOf<Words>()
        val wide = screen.width
        fun walk(node: SemanticsNode, scroll: Scroll?, within: List<Int>) {
            val config = node.config
            val whole = Rect(node.positionInRoot, androidx.compose.ui.geometry.Size(node.size.width.toFloat(), node.size.height.toFloat()))
            if (whole.left >= wide * 2) return
            val range = config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
            val under = if (range != null) Scroll(range.value(), range.maxValue(), node.boundsInRoot) else scroll
            val text = config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
            if (text != null) {
                val laid = mutableListOf<TextLayoutResult>()
                config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid)
                val layout = laid.firstOrNull()
                out += Words(text, whole, node.boundsInRoot, layout?.lineCount ?: 1, layout != null && (0 until layout.lineCount).any { layout.isLineEllipsized(it) }, under, layout, within)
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
     * The bottom card, when it is up: the one piece as wide as the page and of the card's own height that is not pressed
     * itself. Null when there is none.
     */
    fun card(): Thing? = things().firstOrNull { !it.pressable && it.within.isEmpty() && it.bounds.width > screen.width * 0.85f && kotlin.math.abs(it.bounds.height - BottomCardHeight.value * it.scale) <= 2f && it.bounds.center.y > screen.height / 2 }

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
        return activity.dispatchKeyEvent(event)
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
            still = if (now.sameAs(frames.last())) still + 1 else 0
            frames += now
        }
        // The frames after the last change are all the same: one of them is kept.
        val kept = frames.dropLast((still - 1).coerceAtLeast(0))
        settle(300)
        check(drawn().sameAs(kept.last())) { "the last frame of '$name' is not the page as it settled" }
        return kept.mapIndexed { at, frame ->
            File(folder, plain + "-" + at.toString().padStart(2, '0') + ".png").also { file -> file.outputStream().use { frame.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        }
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
        /** Where pictures go: beside the project's other private output, never in a tracked folder. Tests run in `android/app`. */
        val PICTURES = File("../../private/qa/out/screens")
    }
}
