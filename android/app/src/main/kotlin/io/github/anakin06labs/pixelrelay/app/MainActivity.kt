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
        /** A page asked for from outside the app: one emulator's games, one game, or the page where what an emulator needs is settled (its Unlock page, its save folder), and nothing else. */
        val wanted = androidx.compose.runtime.mutableStateOf<String?>(null)
        private val PAGE = Regex("emu\\|[A-Za-z0-9~._-]{1,80}|game\\|(@[A-Za-z0-9~._-]{1,80}\\|)?[^\\n|]{1,300}|(pairing|browse)\\|[A-Za-z0-9~._-]{1,80}")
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
        if (savedInstanceState == null && engine.store.flag(Engine.OPEN_MORE)) wanted.value = "settings"
        // What fetches the server setup, and what moves games with PixelRelay Helper (PR-SETUP-3.8, PR-SETUP-4.4).
        // Debug builds only: `--es helperFrom http://127.0.0.1:PORT/PixelRelay-Server-Setup.cmd` fetches it from there, `--es helperFrom ""` from the project's page again.
        intent.getStringExtra("helperFrom")?.let { engine.store.setText(CableLink.TRIAL, it) }
        CableLink.install(this, engine)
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
                    // The one highlight (PR-SCREEN-7): drawn once, over every page, and gliding from thing to thing.
                    val highlight = remember { Highlight() }
                    androidx.compose.runtime.CompositionLocalProvider(LocalHighlight provides highlight) {
                        // Clear of a camera hole and the keyboard. Android's bars are put away and take no room, so nothing moves as they go.
                        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout.union(WindowInsets.ime))) { App(engine, startPage, startScreen ?: "home", skipSetup) }
                    }
                    HighlightLayer(highlight)
                }
            }
        }
    }

    /** The display's highest rate, where Android did not choose it by itself: a glide is as smooth as the display can show it. */
    override fun onResume() {
        super.onResume()
        val display = androidx.core.content.ContextCompat.getDisplayOrDefault(this); val now = display.mode
        val best = display.supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }.maxByOrNull { it.refreshRate } ?: return
        if (best.refreshRate > now.refreshRate + 1 && window.attributes.preferredDisplayModeId != best.modeId) window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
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

    // The controller's buttons that have a control of their own (PR-SCREEN-7): each does on every page what its control does,
    // and nothing else. Taken here, whatever the page, so that none of them is ever read as A or B.
    // Lint takes this for a call inside the library, whose own copy is marked so; it is Android's, open to every app.
    @android.annotation.SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        // A card that goes with the next press goes with any button.
        if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) PageCards.pressed()
        if (super.dispatchKeyEvent(event)) return true
        val key = Pad.of(event.keyCode) ?: return false
        // In setup these buttons do nothing (PR-SCREEN-7): none of them is read as A or B there either.
        if (!Pad.framed) return true
        if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            // Pressed after a finger: the player holds the controller again, and the highlight comes back with this press.
            if (window.decorView.isInTouchMode) window.decorView.requestFocusFromTouch()
            Pad.press(key)
        }
        return true
    }

    // And with any tap.
    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) PageCards.pressed()
        return super.dispatchTouchEvent(event)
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
    // Setup does not finish without a server. One that was signed out of afterward leaves the app where it is: it says that no
    // server is connected, and its one button connects one (PR-SETUP-5).
    val needsSetup = remember(refresh) { !skipSetup && (!store.setupDone || !Engine.hasAllFilesAccess()) }
    // Setup has no frame: there a button of the controller means what Android takes it for.
    androidx.compose.runtime.DisposableEffect(needsSetup) { val me = Any(); Pad.frame(me, !needsSetup); onDispose { Pad.unframe(me) } }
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
    // On Home there is nothing to go back to: B does nothing there, and the app is not left by one press too many (PR-SCREEN-7).
    BackHandler { if (screen != "home") up() }
    // A page asked for from outside the app, while it was open or as it opens: gone to once.
    val wanted = MainActivity.wanted.value
    androidx.compose.runtime.LaunchedEffect(wanted) { if (wanted != null) { MainActivity.wanted.value = null; if (screen != wanted) go(wanted) } }

    // The three tabs (PR-SCREEN-5): Home, and Activity or Settings as one page on top of it, one at a time.
    fun section(to: Section) {
        if (to.page == "home") { if (screen != "home") go("home") }
        else if (screen != to.page) { if (screen != "home") pages.removeState(stack.size.toString() + ":" + stack.last()); stack = listOf("home", to.page) }
    }

    // The bottom card (PR-SCREEN-5): what the last check of the saves left to show, the most pressing first. It is worked out
    // here, once, for every page, so all pages say the same (PR-SCREEN-2).
    val games by engine.library.flow.collectAsState()
    val carrying = games.current != null
    val known = cardFacts(engine, refresh)
    // On an emulator's page the cards are that emulator's and its games', and the page adds its own: the games ticked there.
    val onEmulator = BottomCards.emulatorOf(screen)
    // On a game's page they are that game's and its emulator's.
    val onGame = PageCards.game.takeIf { screen.startsWith("game|") }
    val facts = FolderCards.without(screen, known.copy(ticked = PageCards.ticked.takeIf { onEmulator != null }, notDeleted = PageCards.notDeleted, notRestored = PageCards.notRestored, gameOpen = PageCards.gameOpen))
    val up = BottomCards.first(facts, onEmulator, onGame)
    // At the end of a move the card says "Synced" for a moment, and goes.
    var moved by remember { mutableStateOf<BottomCards.Card?>(null) }
    var justMoved by remember { mutableStateOf<BottomCards.Card?>(null) }
    androidx.compose.runtime.LaunchedEffect(up?.takeIf { it.kind == BottomCards.Kind.MOVING }) {
        if (up?.kind == BottomCards.Kind.MOVING) moved = up
        else moved?.let { last -> moved = null; justMoved = BottomCards.synced(last); kotlinx.coroutines.delay(BottomCards.SYNCED_MILLIS); justMoved = null }
    }
    // While the keyboard is open the card stands aside: what is typed for stays in view.
    val typing = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    val card = FolderCards.over(screen, BottomCards.up(BottomCards.shown(up, justMoved), screen, typing))
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val saveTiles = remember { androidx.compose.ui.focus.FocusRequester() }
    // The card's button: one press leads to the page where it is settled.
    val pressCard = androidx.compose.runtime.rememberUpdatedState {
        when (val act = card?.let(BottomCards::act)) {
            is BottomCards.Act.Go -> if (screen != act.route) go(act.route)
            BottomCards.Act.Allow -> runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:${context.packageName}"))) }
            // With two saves to pick from, X moves the highlight onto them.
            BottomCards.Act.Saves -> runCatching { saveTiles.requestFocus() }
            BottomCards.Act.Download -> PageCards.download?.invoke()
            BottomCards.Act.Select -> FolderCards.select?.invoke()
            // The game that is downloading is canceled, and the next one waiting begins by itself (PR-GAME-4).
            is BottomCards.Act.Cancel -> scope.background { engine.library.cancel(act.game) }
            is BottomCards.Act.Retry -> scope.background { engine.library.goNow(act.game) }
            is BottomCards.Act.Restart -> scope.background { engine.installedHere().firstOrNull { it.emulator.id == act.emulator }?.let { runCatching { engine.restartToLoad(it) } } }
            is BottomCards.Act.TurnOn -> { engine.turnOn(act.emulator, act.name); refresh++ }
            null -> Unit
        }
        Unit
    }
    OnPad(PadKey.X, enabled = card?.pressable == true) { pressCard.value() }

    // Disko on the app's pages (PR-DISKO-3): his mood is how things stand, as the bottom card has it. By himself he speaks
    // only of what he asks the player for; tapped, he says the last save that moved.
    val mood = BottomCards.mood(card, snapshot.syncing, carrying)
    val asks = BottomCards.asks(card)
    val lastMoved = remember(snapshot.lastRunMillis) { engine.store.lastMoved?.let { it.line() + ", " + savedLong(it.atMillis) } }
    val disko = remember(mood, asks, lastMoved) { Disko(mood, asks, lastMoved) }
    // The ways from a tab to another page and back: handed to the tabs' pages once, and read when used, so that a page
    // that is shown is not drawn again because the user moved (PR-SCREEN-5).
    val goNow = androidx.compose.runtime.rememberUpdatedState<(String) -> Unit> { go(it) }
    val setupNow = androidx.compose.runtime.rememberUpdatedState { stack = listOf("home"); refresh++ }
    val sectionNow = androidx.compose.runtime.rememberUpdatedState<(Section) -> Unit> { section(it) }
    val goSection = remember { { to: Section -> sectionNow.value(to) } }
    val sectionPage: @Composable (String) -> Unit = remember(engine) {
        { page ->
            when (page) {
                "settings" -> SettingsScreen(engine, { goNow.value(it) }) { setupNow.value() }
                "history" -> HistoryScreen(engine) { goNow.value(it) }
                else -> HomeScreen(engine) { goNow.value(it) }
            }
        }
    }

    // No side rail: every section carries the same bar, and every other page has Back.
    FitToScreen { _ ->
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(PagePadding)) {
            val room = maxWidth to wholeHeight(maxWidth, maxHeight)
            val cardSize = remember(room) { cardsBeside(room.first, room.second) }
            // Each page fades in, so a change of page is not a jolt. The one place on screen is shared by every page:
            // a page drawn in another place on its return (as a crossfade does) would have forgotten where it was.
            val shown = screen
            // While the card is up, a page keeps as much room at its foot, so that nothing of it is covered.
            val foot = if (card != null) BottomCardHeight + CardGap else 0.dp
            val around: List<androidx.compose.runtime.ProvidedValue<*>> = listOf(LocalFramed provides true, LocalCard provides cardSize, LocalGo provides goSection, LocalDisko provides disko, LocalMoving provides (snapshot.syncing || carrying), LocalFoot provides foot, LocalCardFacts provides facts)
            // The three tabs stay ready once opened: going from one to another shows a page that is already there, and builds
            // nothing (PR-SCREEN-5). Any other page is one page on top.
            if (Sections.among(stack)) Sections.Kept(shown, pages, around, foot, sectionPage) else {
            val fade = remember(stack) { androidx.compose.animation.core.Animatable(0f) }
            androidx.compose.runtime.LaunchedEffect(fade) { fade.animateTo(1f, androidx.compose.animation.core.tween(160)) }
            val parts = shown.split('|', limit = 3)
            // An emulator's page keeps room for the bottom card itself, and lets its games pass under it.
            Box(Modifier.fillMaxSize().padding(bottom = if (parts[0] in Sections.UNDER_CARD) 0.dp else foot).graphicsLayer { alpha = fade.value }) {
                pages.SaveableStateProvider(stack.size.toString() + ":" + shown) {
                val stood = rememberSaveable { mutableStateOf<String?>(null) }
                val place = remember { Place(stood) }
                androidx.compose.runtime.CompositionLocalProvider(LocalPlace provides place, *around.toTypedArray()) {
                KeepHighlight(place)
                when (parts[0]) {
                    "emu" -> EmulatorScreen(engine, parts[1], { go(it) }) { up() }
                    "link" -> EmulatorLinkPage(engine, parts[1], { go(it.replace("unlock:", "pairing|").replace("browse:", "browse|").replace("server:", "server")) }) { up() }
                    "browse" -> BrowsePage(engine, shown.substringAfter('|')) { up() }
                    "game" -> gameRoute(shown).let { (emulator, key) -> GameScreen(engine, key, emulator, { go(it) }) { up() } }
                    "settings" -> SettingsScreen(engine, { go(it) }) { stack = listOf("home"); refresh++ }
                    "history" -> HistoryScreen(engine) { go(it) }
                    "pairing" -> UnlockPage(engine) { up() }
                    // Left with no server connected, the app goes to the step that connects one at once, not at its next opening.
                    // The server step of setup, by itself: it shows the server that is connected, or connects one.
                    "server" -> SetupServerPage(engine, refresh, { up(); refresh++ }) { refresh++ }
                    // Set up game library, by itself (PR-SETUP-3.12).
                    "library" -> SetupLibraryPage(engine, { go(FolderBrowser.gamesRoute(it)) }) { up() }
                    "about" -> AboutScreen(engine, { go(it) }, { up() }) { stack = listOf("home"); refresh++ }
                    "developer" -> DeveloperScreen(engine, { go(it) }, { up() }) { stack = listOf("home"); refresh++ }
                    "mascots" -> MascotsScreen(engine) { up() }
                    else -> HomeScreen(engine) { go(it) }
                }
                }
                }
            }
            }
            // Nothing is fixed at the bottom but this, and only while it has something to show (PR-SCREEN-5).
            BottomCardHost(engine, card, saveTiles, Modifier.align(androidx.compose.ui.Alignment.BottomCenter), press = { pressCard.value() }, other = { FolderCards.remove?.invoke() }) { choice ->
                card?.status?.let { status -> scope.background { engine.choose(status, choice) } }
            }
        }
        // The one pop-up there is (PR-SCREEN-4): a warning before something that cannot be undone, over the whole page.
        WarningHost()
    }
}

/**
 * The three tabs of the app (PR-SCREEN-5): Home, Activity and Settings, a page each. A tab that was opened is kept ready
 * beside the others and only stops being shown, so moving between them with the shoulder buttons builds nothing.
 */
object Sections {
    val PAGES = listOf("home", "history", "settings")

    /** The pages that keep room for the bottom card themselves, and let what scrolls pass under it. */
    val UNDER_CARD = setOf("home", "emu", "game", "link", "browse", "history", "settings", "about", "developer")

    /** Whether the user is on one of the sections, and not on a page opened from one. */
    fun among(stack: List<String>): Boolean = stack.size <= 2 && stack.last() in PAGES && stack.dropLast(1).all { it == "home" }

    @Composable
    fun Kept(shown: String, pages: androidx.compose.runtime.saveable.SaveableStateHolder, around: List<androidx.compose.runtime.ProvidedValue<*>>, foot: androidx.compose.ui.unit.Dp, page: @Composable (String) -> Unit) {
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
                    // The bar stands still: only what is under it slides in.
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
                }.focusProperties { if (!here) onEnter = { cancelFocusChange() } }.focusGroup().padding(bottom = if (one in UNDER_CARD) 0.dp else foot)) {
                    pages.SaveableStateProvider("section:$one") {
                        val stood = rememberSaveable { mutableStateOf<String?>(null) }
                        val place = remember { Place(stood) }
                        val visit = visits[one] ?: 0
                        // Shown again: the controller leaves the page that went and stands where it stood on this one, or on
                        // its first thing. It is never left on a page that is not on the screen.
                        androidx.compose.runtime.LaunchedEffect(visit) { if (visit > 1) place.owed = stood.value }
                        val back = if (here && real != null) real else idle
                        androidx.compose.runtime.CompositionLocalProvider(
                            LocalPlace provides place, LocalShown provides here, LocalVisit provides visit,
                            androidx.activity.compose.LocalOnBackPressedDispatcherOwner provides back, *around.toTypedArray(),
                        ) { KeepHighlight(place); page(one) }
                    }
                }
            }
        }
    }
}
