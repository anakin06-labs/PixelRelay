package io.github.anakin06labs.pixelrelay.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect

class MainActivity : ComponentActivity() {
    companion object {
        /** A page asked for from outside the app: one emulator's games or one game, and nothing else. */
        val wanted = androidx.compose.runtime.mutableStateOf<String?>(null)
        private val PAGE = Regex("emu\\|[A-Za-z0-9~._-]{1,80}|game\\|(@[A-Za-z0-9~._-]{1,80}\\|)?[^\\n|]{1,300}")
    }

    private fun asked(intent: android.content.Intent?) {
        intent?.getStringExtra("open")?.takeIf { PAGE.matches(it) }?.let { wanted.value = it }
        // Debug builds only: `--ez disko true` shows the next of Disko's answers at the edge of the screen, for looking at them.
        if (intent?.getBooleanExtra("disko", false) == true && applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) OpenDisko.rehearse(this)
    }

    override fun onNewIntent(intent: android.content.Intent) { super.onNewIntent(intent); asked(intent) }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The app's own background runs under the status bar and the gesture bar, so no black bands.
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false
        val engine = Engine.get(this)
        SyncService.ensureRunning(this)
        // Debug builds only: `am start ... --ei setupPage N` opens the setup at page N, and
        // `--es screen games` opens a screen, for checking layouts.
        val debuggable = applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        val startPage = intent.getIntExtra("setupPage", -1).takeIf { debuggable && it >= 0 }
        val startScreen = intent.getStringExtra("screen").takeIf { debuggable }
        // Disko, pressed at the edge of the screen, opens the app at one emulator's games (PR-DISKO-1).
        asked(intent)
        if (startPage != null) engine.store.setupDone = false
        // Debug builds only: `--ez skipSetup true` shows the app's screens on a device that has not been set up, for checking layouts.
        val skipSetup = debuggable && intent.getBooleanExtra("skipSetup", false)
        // Debug builds only: `--ez locked true` shows the app as a device that was never unlocked shows it.
        if (debuggable) ProtectedAccess.pretendLocked = intent.getBooleanExtra("locked", false)
        // Debug builds only, for looking at screens: as if the device had been unlocked this moment, and Android's settings opened at a line.
        if (debuggable && intent.getBooleanExtra("unlocked", false)) ProtectedAccess.unlockedAt = System.currentTimeMillis()
        if (debuggable) intent.getStringExtra("settingsLine")?.let { line -> runCatching { startActivity(settingsAt(if (line == "build_number") android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS else android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, line)) } }
        // Debug builds only: `--ez firstSync true` shows the first-sync plan again without reconnecting.
        if (debuggable && intent.getBooleanExtra("firstSync", false)) engine.askAgain()
        // Test builds only: an hour of detailed notes, to time what a look does.
        if (debuggable && intent.getBooleanExtra("detail", false)) Diag.setDetailed(true)
        if (debuggable && intent.getIntExtra("detailHours", 0) > 0) Diag.setDetailedFor(intent.getIntExtra("detailHours", 0))
        setContent {
            // The clock and battery at the top are light on the dark theme and dark on the light one.
            val dark = Px.dark
            androidx.compose.runtime.LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(style, style)
            }
            MaterialTheme(colorScheme = pixelColors(), typography = PixelType) {
                Surface(Modifier.fillMaxSize(), color = Px.Bg) {
                    Backdrop()
                    // Clear of a camera hole and the keyboard. Android's bars are put away and take no room, so nothing moves as they go.
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout.union(WindowInsets.ime))) { App(engine, startPage, startScreen ?: "home", skipSetup) }
                }
            }
        }
    }

    // Android's own bars are put away, so the whole screen is the app's (PR-SCREEN-5): a swipe from the edge shows them for a
    // moment. Android brings them back with the keyboard or another app, so they are put away again on every return.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).run {
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }

    // A shoulder button that nothing on screen took still moves between the status page's tabs (PR-SCREEN-5).
    // Lint takes this for a call inside the library, whose own copy is marked so; it is Android's, open to every app.
    @android.annotation.SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (super.dispatchKeyEvent(event)) return true
        val side = when (event.keyCode) { android.view.KeyEvent.KEYCODE_BUTTON_L1 -> -1; android.view.KeyEvent.KEYCODE_BUTTON_R1 -> 1; else -> return false }
        if (event.action == android.view.KeyEvent.ACTION_DOWN) Shoulders.pressed.value = side to System.nanoTime()
        return true
    }

    override fun onStart() {
        super.onStart()
        Feedback.appOnScreen = true
    }

    override fun onStop() {
        Feedback.appOnScreen = false
        super.onStop()
    }
}

@Composable
private fun App(engine: Engine, startPage: Int?, startScreen: String, skipSetup: Boolean = false) {
    // Bumped to re-read stored settings and permissions after each step and each return from Settings.
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    // The games are read as the app opens, whatever page it opens on: a page opened straight from outside
    // (a game's, an emulator's) has them at once, and does not wait for a look at the server to end (PR-SYNC-4).
    androidx.compose.runtime.LaunchedEffect(Unit) { engine.library.refreshSoon() }
    val store = engine.store
    // The server is part of setup: without one nothing can sync, so a device that has none is taken back to that step.
    val needsSetup = remember(refresh) { !skipSetup && (!store.setupDone || !Engine.hasAllFilesAccess() || !store.paired) }
    if (needsSetup) {
        Onboarding(engine, refresh, startPage) { refresh++ }
        return
    }
    val snapshot by engine.snapshot.collectAsState()
    // Where the user is, as the pages they came through: Back goes one step up.
    var stack by rememberSaveable { mutableStateOf(listOf(startScreen)) }
    val screen = stack.last()

    // What a page was showing (its search, how far it was scrolled) is kept while a page opened from it is on top.
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    fun go(to: String) {
        if (to == "home") stack.forEachIndexed { index, page -> if (index > 0) pages.removeState((index + 1).toString() + ":" + page) }
        stack = if (to == "home") listOf(to) else stack + to
    }
    fun up() { pages.removeState(stack.size.toString() + ":" + stack.last()); stack = if (stack.size > 1) stack.dropLast(1) else listOf("home") }
    BackHandler(enabled = screen != "home") { up() }
    // A page asked for from outside the app, while it was open or as it opens: gone to once.
    val wanted = MainActivity.wanted.value
    androidx.compose.runtime.LaunchedEffect(wanted) { if (wanted != null) { MainActivity.wanted.value = null; if (screen != wanted) go(wanted) } }

    // The five sections (PR-SCREEN-5): the first two are the status page's own, the others a page on top of it, one at a time.
    val tab = rememberSaveable { mutableIntStateOf(0) }
    fun section(to: Section) {
        if (to.page == "home") { tab.intValue = to.ordinal; if (screen != "home") go("home") }
        else if (screen != to.page) { if (screen != "home") pages.removeState(stack.size.toString() + ":" + stack.last()); stack = listOf("home", to.page) }
    }
    // LB and RB move between them, from any of them.
    val shoulder = Shoulders.pressed.value
    androidx.compose.runtime.LaunchedEffect(shoulder) {
        if (shoulder == null) return@LaunchedEffect
        Shoulders.pressed.value = null
        val here = if (screen == "home") Section.entries[tab.intValue] else Section.entries.firstOrNull { it.page == screen }
        // On any other page they move between its tabs, if it has any (PR-SCREEN-5).
        if (here == null) { Shoulders.tabs?.invoke(shoulder.first); return@LaunchedEffect }
        Section.entries.getOrNull(here.ordinal + shoulder.first)?.let { section(it) }
    }

    // Disko, as he is on a page that says nothing of its own (PR-DISKO-3): what the app is doing, and the way to Activity.
    val games by engine.library.flow.collectAsState()
    val carrying = games.current != null
    val mood = when { carrying -> Mood.CARRY; snapshot.syncing -> Mood.WORKING; snapshot.needUser.isNotEmpty() -> Mood.ALERT; else -> Mood.HAPPY }
    // Wanting something, he leads to it: the page of the first game with a decision to make.
    val asking = snapshot.needUser.firstOrNull()
    // What his press does is read at the press: he is the same Disko from page to page, and a page that shows him is not
    // drawn again because the user moved (PR-SCREEN-5).
    val diskoPress = androidx.compose.runtime.rememberUpdatedState {
        val game = asking?.takeIf { mood == Mood.ALERT }?.let { one -> engine.library.entries(games.games, snapshot.statuses).firstOrNull { it.status?.key == one.key && it.status.source == one.source } }
        val page = game?.let { gamePage(it.key, engine.library.pageOwner(it)) }
        if (page != null && screen != page) go(page) else section(Section.ACTIVITY)
    }
    val disko = remember(mood) { Disko(mood) { diskoPress.value() } }
    // The same for the ways from a section to another page and back: handed to the sections once, and read when used.
    val goNow = androidx.compose.runtime.rememberUpdatedState<(String) -> Unit> { go(it) }
    val upNow = androidx.compose.runtime.rememberUpdatedState { up() }
    val setupNow = androidx.compose.runtime.rememberUpdatedState { stack = listOf("home"); refresh++ }
    val sectionNow = androidx.compose.runtime.rememberUpdatedState<(Section) -> Unit> { section(it) }
    val goSection = remember { { to: Section -> sectionNow.value(to) } }
    val sectionPage: @Composable (String) -> Unit = remember(engine) {
        { page ->
            when (page) {
                "romm" -> RommScreen(engine, { goNow.value(it) }) { upNow.value() }
                "settings" -> SettingsScreen(engine, { goNow.value(it) }) { setupNow.value() }
                "history" -> HistoryScreen(engine) { goNow.value(it) }
                else -> HomeScreen(engine, tab) { goNow.value(it) }
            }
        }
    }

    // No side rail: every section carries the same bar, and every other page has Back.
    FitToScreen { _ ->
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(PagePadding)) {
            val room = maxWidth to wholeHeight(maxWidth, maxHeight)
            val card = remember(room) { cardsBeside(room.first, room.second) }
            // Each page fades in, so a change of page is not a jolt. The one place on screen is shared by every page:
            // a page drawn in another place on its return (as a crossfade does) would have forgotten where it was.
            val shown = screen
            val around: List<androidx.compose.runtime.ProvidedValue<*>> = listOf(LocalFramed provides true, LocalCard provides card, LocalGo provides goSection, LocalDisko provides disko, LocalMoving provides (snapshot.syncing || carrying))
            // The five sections stay ready once opened, as the first two always did: going from one to another shows a page
            // that is already there, and builds nothing (PR-SCREEN-5). Any other page is one page on top, as before.
            if (Sections.among(stack)) Sections.Kept(shown, pages, around, sectionPage) else {
            val fade = remember(stack) { androidx.compose.animation.core.Animatable(0f) }
            androidx.compose.runtime.LaunchedEffect(fade) { fade.animateTo(1f, androidx.compose.animation.core.tween(160)) }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }) {
                val parts = shown.split('|', limit = 3)
                pages.SaveableStateProvider(stack.size.toString() + ":" + shown) {
                val stood = rememberSaveable { mutableStateOf<String?>(null) }
                val place = remember { Place(stood) }
                androidx.compose.runtime.CompositionLocalProvider(LocalPlace provides place, *around.toTypedArray()) {
                when (parts[0]) {
                    "emu" -> EmulatorScreen(engine, parts[1], { go(it) }) { up() }
                    "link" -> EmulatorLinkPage(engine, parts[1], { go(it.replace("unlock:", "pairing|").replace("browse:", "browse|").replace("server:", "server")) }) { up() }
                    "browse" -> BrowsePage(engine, parts[1]) { up() }
                    "game" -> gameRoute(shown).let { (emulator, key) -> GameScreen(engine, key, emulator, { go(it) }) { up() } }
                    "romm" -> RommScreen(engine, { go(it) }) { up() }
                    "folders" -> FoldersScreen(engine, { up() })
                    "queue" -> QueueScreen(engine) { up() }
                    "settings" -> SettingsScreen(engine, { go(it) }) { stack = listOf("home"); refresh++ }
                    "history" -> HistoryScreen(engine) { go(it) }
                    "pairing" -> PairingScreen(engine, parts.getOrNull(1)) { up() }
                    // Left with no server connected, the app goes to the step that connects one at once, not at its next opening.
                    "server" -> ServerScreen(engine) { up(); refresh++ }
                    "about" -> AboutScreen(engine, { go(it) }, { up() }) { stack = listOf("home"); refresh++ }
                    "crash" -> CrashScreen { up() }
                    "mascots" -> MascotsScreen(engine) { up() }
                    else -> HomeScreen(engine, tab) { go(it) }
                }
                }
                }
            }
            }
        }
    }
}

/**
 * The five sections of the app (PR-SCREEN-5). The first two are tabs of one page; the others are a page each. A section that was
 * opened is kept ready beside the others and only stops being shown, so moving between them with the shoulder buttons builds
 * nothing: before, each switch threw the page away and built the next from nothing, which took several frames.
 */
object Sections {
    val PAGES = listOf("home", "romm", "history", "settings")

    /** Whether the user is on one of the sections, and not on a page opened from one. */
    fun among(stack: List<String>): Boolean = stack.size <= 2 && stack.last() in PAGES && stack.dropLast(1).all { it == "home" }

    @Composable
    fun Kept(shown: String, pages: androidx.compose.runtime.saveable.SaveableStateHolder, around: List<androidx.compose.runtime.ProvidedValue<*>>, page: @Composable (String) -> Unit) {
        // Those opened so far, in the order of the bar: a section is built the first time it is gone to.
        var opened by remember { mutableStateOf(setOf(shown)) }
        if (shown !in opened) opened = opened + shown
        // The others are made ready one after another a moment after the first is on the screen, so that the first move to
        // each is as smooth as every later one.
        androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(1_500); for (one in PAGES) { if (one !in opened) { opened = opened + one; kotlinx.coroutines.delay(500) } } }
        val visits = remember { androidx.compose.runtime.mutableStateMapOf<String, Int>() }
        val slide = remember { Slide(shown) }
        var from by remember { mutableStateOf(shown) }
        var side by remember { mutableIntStateOf(1) }
        androidx.compose.runtime.LaunchedEffect(shown) {
            if (from != shown) { side = if (PAGES.indexOf(shown) < PAGES.indexOf(from)) -1 else 1; from = shown }
            visits[shown] = (visits[shown] ?: 0) + 1
            if (visits.values.sum() > 1) slide.to(shown)
        }
        // Back belongs to the page that is shown: the others answer to a dispatcher nothing ever presses.
        val real = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current
        val idle = remember(real) {
            object : androidx.activity.OnBackPressedDispatcherOwner {
                override val lifecycle get() = real!!.lifecycle
                override val onBackPressedDispatcher = androidx.activity.OnBackPressedDispatcher()
            }
        }
        Box(Modifier.fillMaxSize()) {
            for (one in PAGES) if (one in opened) androidx.compose.runtime.key(one) {
                val here = one == shown
                // A page that waits is parked beside the screen, whole and in a layer of its own: taken off altogether it would let
                // go of its cards and what it drew, and build and draw them again at every return. The controller cannot wander
                // onto it there: nothing enters a page that is not shown.
                Box(Modifier.fillMaxSize().layout { what, room ->
                    val placed = what.measure(room)
                    layout(placed.width, placed.height) {
                        placed.placeWithLayer(if (here) 0 else placed.width * 3, 0) { }
                    }
                }.drawWithContent {
                    // The bar stands still, as it does between Emulators and Recent: only what is under it slides in.
                    val t = if (here) slide.at(one) else 1f
                    if (t >= 1f) drawContent() else {
                        val bar = BarHeight.toPx()
                        clipRect(bottom = bar) { this@drawWithContent.drawContent() }
                        val paint = androidx.compose.ui.graphics.Paint().apply { alpha = Slide.alpha(t) }
                        clipRect(top = bar) {
                            drawIntoCanvas { canvas ->
                                canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, bar, size.width, size.height), paint)
                                canvas.translate(Slide.aside(t, 40.dp.toPx()) * side, 0f)
                                this@drawWithContent.drawContent()
                                canvas.restore()
                            }
                        }
                    }
                }.focusProperties { if (!here) onEnter = { cancelFocusChange() } }.focusGroup()) {
                    pages.SaveableStateProvider("section:$one") {
                        val stood = rememberSaveable { mutableStateOf<String?>(null) }
                        val place = remember { Place(stood) }
                        val visit = visits[one] ?: 0
                        // Shown again: the controller leaves the page that went and stands where it stood on this one, or on this
                        // section's own mark in the bar. It is never left on a page that is not on the screen.
                        androidx.compose.runtime.LaunchedEffect(visit) { if (visit > 1) place.owed = stood.value ?: ("section:" + Section.entries.first { it.page == one }.name) }
                        val back = if (here && real != null) real else idle
                        androidx.compose.runtime.CompositionLocalProvider(
                            LocalPlace provides place, LocalShown provides here, LocalVisit provides visit,
                            androidx.activity.compose.LocalOnBackPressedDispatcherOwner provides back, *around.toTypedArray(),
                        ) { page(one) }
                    }
                }
            }
        }
    }
}
