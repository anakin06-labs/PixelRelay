package io.github.anakin06labs.pixelrelay.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect

class MainActivity : ComponentActivity() {
    companion object {
        /**
         * Setup was opened again on a device that is set up: a page that is open, and nothing that is kept. Closed there, the app
         * opens on Home the next time, and sync goes on meanwhile (PR-SETUP-1.14, PR-SYNC-1).
         */
        val setupOpen = androidx.compose.runtime.mutableStateOf(false)
        /** A page asked for from outside the app: one emulator's games, one game, or the page where what an emulator needs is settled (its Unlock page, its save folder), and nothing else. */
        val wanted = androidx.compose.runtime.mutableStateOf<String?>(null)
        private val PAGE = Regex("emu\\|[A-Za-z0-9~._-]{1,80}|game\\|(@[A-Za-z0-9~._-]{1,80}\\|)?[^\\n|]{1,300}|(pairing|browse)\\|[A-Za-z0-9~._-]{1,80}")
    }

    /**
     * The switches a development build takes from what it was started with. In the app users get there are none, whatever another app hands
     * it: every switch is read from here and from nowhere else (PR-PROJECT-1). Only "open", a page of the app's own, is read in every build.
     */
    private fun switches(intent: android.content.Intent?): android.content.Intent =
        intent?.takeIf { applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0 } ?: android.content.Intent()

    private fun asked(intent: android.content.Intent?) {
        intent?.getStringExtra("open")?.takeIf { PAGE.matches(it) }?.let { wanted.value = it }
        // `--ez disko true` shows the next of Disko's answers at the edge of the screen, for looking at them.
        if (switches(intent).getBooleanExtra("disko", false)) OpenDisko.rehearse(this)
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
        // What fetches PixelRelay Helper, and what copies games with it (PR-SETUP-3.8, PR-SETUP-4.4).
        val given = switches(intent)
        // `--es helperFrom http://127.0.0.1:PORT/PixelRelay-Helper.exe` fetches it from there, `--es helperFrom ""` from the project's page again.
        given.getStringExtra("helperFrom")?.let { engine.store.setText(CableLink.TRIAL, it) }
        // `--es updateFrom http://127.0.0.1:PORT/latest.json` asks there for a newer version of the app, `--es updateFrom ""` the project's page again.
        given.getStringExtra("updateFrom")?.let { engine.store.setText(Updates.TRIAL, it) }
        CableLink.install(this, engine)
        // `am start ... --ei setupPage N` opens the setup at page N, and
        // `--es screen games` opens a screen, for checking layouts.
        val startPage = given.getIntExtra("setupPage", -1).takeIf { it >= 0 }
        val startScreen = given.getStringExtra("screen")
        // Disko, pressed at the edge of the screen, opens the app at one emulator's games (PR-DISKO-1).
        asked(intent)
        // Turned or resized, the activity is made anew and setup stays open; opened anew, the app begins on Home.
        if (savedInstanceState == null) setupOpen.value = startPage != null
        // `--ez skipSetup true` shows the app's screens on a device that has not been set up, for checking layouts.
        val skipSetup = given.getBooleanExtra("skipSetup", false)
        // `--ez locked true` shows the app as a device that was never unlocked shows it.
        ProtectedAccess.pretendLocked = given.getBooleanExtra("locked", false)
        // For looking at screens: as if the device had been unlocked this moment, and Android's settings opened at a line.
        if (given.getBooleanExtra("unlocked", false)) ProtectedAccess.unlockedAt = System.currentTimeMillis()
        given.getStringExtra("settingsLine")?.let { line -> runCatching { startActivity(settingsAt(if (line == "build_number") android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS else android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, line)) } }
        // `--ez firstSync true` shows the first-sync plan again without reconnecting.
        if (given.getBooleanExtra("firstSync", false)) engine.askAgain()
        // An hour of detailed notes, to time what a look does.
        if (given.getBooleanExtra("detail", false)) Diag.setDetailed(true)
        if (given.getIntExtra("detailHours", 0) > 0) Diag.setDetailedFor(given.getIntExtra("detailHours", 0))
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
        kotlin.concurrent.thread(isDaemon = true) { runCatching { Engine.get(this).appOpened() }.onFailure { Diag.error("the app was opened", it) } }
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
    val inSetup = needsSetup || !skipSetup && MainActivity.setupOpen.value
    // Setup has no frame: there a button of the controller means what Android takes it for.
    androidx.compose.runtime.DisposableEffect(inSetup) { val me = Any(); Pad.frame(me, !inSetup); onDispose { Pad.unframe(me) } }
    if (inSetup) {
        Onboarding(engine, refresh, MainActivity.setupOpen.value, startPage) { refresh++ }
        return
    }
    val snapshot by engine.snapshot.collectAsState()
    // Where the user is, as the pages they came through: Back goes one step up.
    var stack by rememberSaveable { mutableStateOf(listOf(startScreen)) }
    val screen = stack.last()

    // What a page was showing (its search, how far it was scrolled) is kept while a page opened from it is on top.
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    fun up() { pages.removeState(stack.size.toString() + ":" + stack.last()); stack = if (stack.size > 1) stack.dropLast(1) else listOf("home") }
    fun go(to: String) {
        if (to == ONE_UP) return up()
        // No way leads to a page of an emulator that is not installed: it is said, and the player stays where they are.
        routeEmulator(to)?.takeIf(engine::gone)?.let { id -> AlsoIn.taken(); return Warnings.ask(Warning.notInstalled(engine.nameHere(id), engine.left(id))) { } }
        if (to == "home") stack.forEachIndexed { index, page -> if (index > 0) pages.removeState((index + 1).toString() + ":" + page) }
        // "Also in" goes back to an emulator's page that is open already: pages do not pile up.
        val next = if (to == "home") listOf(to) else if (AlsoIn.wanted != null) AlsoIn.stack(stack, to) else stack + to
        if (to != "home") for (at in next.size until stack.size) pages.removeState((at + 1).toString() + ":" + stack[at])
        stack = next
    }
    // On Home there is nothing to go back to: B does nothing there, and the app is not left by one press too many (PR-SCREEN-7).
    BackHandler { if (screen != "home") up() }
    // A page asked for from outside the app, while it was open or as it opens: gone to once.
    val wanted = MainActivity.wanted.value
    androidx.compose.runtime.LaunchedEffect(wanted) { if (wanted != null) { MainActivity.wanted.value = null; if (screen != wanted) go(wanted) } }

    // A page of an emulator that was open as it was taken off the device leads home.
    val without = remember(snapshot, stack) { stack.any { page -> routeEmulator(page)?.let(engine::gone) == true } }
    androidx.compose.runtime.LaunchedEffect(without) { if (without) go("home") }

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
    // A newer version of the app (PR-PROJECT-4): asked about as the app is looked at, and offered on Home once a day, until the player goes on.
    val app = androidx.compose.ui.platform.LocalContext.current
    val updater = remember { Updates.of(engine, app) }
    val update by updater.state.collectAsState()
    var offered by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(refresh) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { updater.look() } } }
    val newer = (update as? UpdateState.Ready)?.release?.version
    androidx.compose.runtime.LaunchedEffect(screen == "home", newer) { if (screen != "home") offered = false else if (newer != null && !offered) offered = Updates.due(store, newer) }
    val cameTo = remember { arrayOf(screen) }
    androidx.compose.runtime.LaunchedEffect(screen) { if (cameTo[0] != screen) { cameTo[0] = screen; updater.passed() } }
    val facts = FolderCards.without(screen, known.copy(ticked = PageCards.ticked.takeIf { onEmulator != null }, notDeleted = PageCards.notDeleted, notRestored = PageCards.notRestored, gameOpen = PageCards.gameOpen, update = update.takeIf { it !is UpdateState.Ready || offered } ?: UpdateState.None))
    val up = BottomCards.first(facts, onEmulator, onGame, if (screen == "settings") SettingsParts.carries(SettingsParts.shown, known = store.paired) else emptySet())
    // A save that the server confirmed, or that was put in place, is called synced for a moment. That a move is over says nothing (PR-SYNC-5).
    val ended by engine.ended.collectAsState()
    var over by remember { mutableStateOf<Engine.Ended?>(null) }
    androidx.compose.runtime.LaunchedEffect(ended) {
        val left = BottomCards.SYNCED_MILLIS - (System.currentTimeMillis() - (ended ?: return@LaunchedEffect).atMillis)
        if (left > 0) { over = ended; kotlinx.coroutines.delay(left); over = null }
    }
    val justMoved = over?.let { BottomCards.synced(it, onEmulator, onGame) }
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
            BottomCards.Act.Update -> updater.update()
            BottomCards.Act.CancelUpdate -> updater.cancel()
            BottomCards.Act.Resume -> { engine.store.pausedAll = false; engine.again(); SyncService.send(context, SyncService.ACTION_RESUME); refresh++ }
            is BottomCards.Act.TurnOn -> { engine.turnOn(act.emulator, act.name); refresh++ }
            null -> Unit
        }
        Unit
    }
    OnPad(PadKey.X, enabled = card?.pressable == true || PageCards.shown != null) { if (card?.pressable == true) pressCard.value() else PageCards.shown?.invoke() }
    // It was seen: it is not offered again before tomorrow.
    androidx.compose.runtime.LaunchedEffect(card?.kind == BottomCards.Kind.UPDATE, newer) { if (card?.kind == BottomCards.Kind.UPDATE && newer != null) Updates.shown(store, newer) }

    // Disko on the app's pages (PR-DISKO-3): his mood is how things stand, as the bottom card has it. He says nothing there.
    val mood = BottomCards.mood(card, snapshot.syncing, carrying)
    val disko = remember(mood) { Disko(mood) }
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
        Box(Modifier.fillMaxSize()) {
            // While the card is up, a page keeps as much room at its foot, so that nothing of it is covered.
            val foot = if (card != null) BottomCardFoot else 0.dp
            val around: List<androidx.compose.runtime.ProvidedValue<*>> = listOf(LocalFramed provides true, LocalGo provides goSection, LocalDisko provides disko, LocalMoving provides (snapshot.syncing || carrying), LocalFoot provides foot, LocalCardFacts provides facts)
            // The three tabs stay ready once opened: going from one to another shows a page that is already there, and builds
            // nothing (PR-SCREEN-5). Any other page is on top of them, and the page it was opened from stays ready beneath it:
            // Back shows that one at once, as it was left.
            val tabs = Sections.under(stack)
            val over = remember(stack) { stack.withIndex().drop(tabs).map { (at, page) -> (at + 1).toString() + ":" + page } }
            Sections.Kept(if (tabs == 0) "home" else stack[tabs - 1], over.isNotEmpty(), pages, around, foot, sectionPage)
            PagesOver.Kept(over, stack.getOrNull(tabs - 1), pages, around, foot) { shown ->
                val parts = shown.split('|', limit = 3)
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
                    "server" -> ServerRoute(engine, refresh, { up(); refresh++ }) { refresh++ }
                    // Set up game library, by itself (PR-SETUP-3.12).
                    "library" -> SetupLibraryPage(engine, { go(FolderBrowser.gamesRoute(it)) }) { up() }
                    "about" -> AboutScreen(engine, { go(it) }, { up() }) { stack = listOf("home"); refresh++ }
                    // The app users get has no such pages, whoever asks for one (PR-PROJECT-1.4).
                    "developer", "mascots" -> if (!developmentBuild(androidx.compose.ui.platform.LocalContext.current)) androidx.compose.runtime.LaunchedEffect(Unit) { up() }
                    else if (parts[0] == "mascots") MascotsScreen(engine) { up() } else DeveloperScreen(engine, { go(it) }, { up() }) { stack = listOf("home"); refresh++ }
                    else -> HomeScreen(engine) { go(it) }
                }
            }
            // Nothing is fixed at the bottom but this, and only while it has something to show (PR-SCREEN-5).
            BottomCardHost(engine, card, saveTiles, Modifier.align(androidx.compose.ui.Alignment.BottomCenter), press = { pressCard.value() }, other = { FolderCards.remove?.invoke() }) { choice ->
                card?.status?.let { status -> PageCards.picks++; scope.background { engine.choose(status, choice) } }
            }
        }
        // The one pop-up there is (PR-SCREEN-4): a warning before something that cannot be undone, over the whole page.
        WarningHost()
    }
}

/** The emulator a route's page is about: its own, its settings, its folder, its Unlock, or a game's page of it. Null for any other. */
internal fun routeEmulator(route: String): String? = when (route.substringBefore('|')) {
    "emu", "link", "pairing" -> route.substringAfter('|', "").ifEmpty { null }
    "browse" -> route.substringAfter('|', "").substringBefore('|').substringBefore('/').ifEmpty { null }
    "game" -> gameRoute(route).first
    else -> null
}

/**
 * The three tabs of the app (PR-SCREEN-5): Home, Activity and Settings, a page each. A tab that was opened is kept ready
 * beside the others and only stops being shown, so moving between them with the shoulder buttons builds nothing.
 */
object Sections {
    val PAGES = listOf("home", "history", "settings")

    /** The pages that keep room for the bottom card themselves, and let what scrolls pass under it. */
    val UNDER_CARD = setOf("home", "emu", "game", "link", "browse", "history", "settings", "about", "developer")

    /** How many of the pages the user came through are tabs: Home, and Activity or Settings after it. What follows are pages on top of them. */
    fun under(stack: List<String>): Int = when {
        stack.firstOrNull() !in PAGES -> 0
        stack[0] == "home" && stack.getOrNull(1) in PAGES -> 2
        else -> 1
    }

    /**
     * How a page that is not shown lies in its layer: nothing of it is seen or pressed. What it holds may reach far beyond its own
     * edges, as the carousel at its last card does, so it is cut at them, and drawn not at all; that it lies aside is not enough.
     */
    fun androidx.compose.ui.graphics.GraphicsLayerScope.unseen() { alpha = 0f; clip = true }

    /** A page that waits: laid out and kept, but neither drawn, nor pressed, nor read out. */
    fun Modifier.waits(waiting: Boolean): Modifier = if (!waiting) this else then(Modifier.clearAndSetSemantics { }.layout { what, room ->
        val placed = what.measure(room)
        layout(placed.width, placed.height) { placed.placeWithLayer(placed.width * 3, 0) { unseen() } }
    })

    @Composable
    fun Kept(shown: String, /** A page opened from the tab is on top of it. */ covered: Boolean, pages: androidx.compose.runtime.saveable.SaveableStateHolder, around: List<androidx.compose.runtime.ProvidedValue<*>>, foot: androidx.compose.ui.unit.Dp, page: @Composable (String) -> Unit) {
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
        androidx.compose.runtime.LaunchedEffect(shown, covered) {
            if (covered) return@LaunchedEffect
            val moved = from != shown
            if (moved) { side = if (PAGES.indexOf(shown) < PAGES.indexOf(from)) -1 else 1; from = shown }
            visits[shown] = (visits[shown] ?: 0) + 1
            if (moved) slide.to(shown)
        }
        val real = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current
        val idle = idleBack(real)
        // It comes back as the page over it goes.
        val veil = androidx.compose.animation.core.animateFloatAsState(if (covered) 0f else 1f, androidx.compose.animation.core.tween(PagesOver.MILLIS), label = "tabs")
        Box(Modifier.fillMaxSize().waits(covered && veil.value == 0f).graphicsLayer { alpha = veil.value }) {
            for (one in PAGES) if (one in opened) androidx.compose.runtime.key(one) {
                val here = one == shown && !covered
                val drawn = one == shown
                // A page that waits is parked beside the screen, whole and in a layer of its own: taken off altogether it would let
                // go of its cards and what it drew, and build and draw them again at every return. The controller cannot wander
                // onto it there: nothing enters a page that is not shown.
                Box(Modifier.fillMaxSize().layout { what, room ->
                    val placed = what.measure(room)
                    layout(placed.width, placed.height) {
                        placed.placeWithLayer(if (drawn) 0 else placed.width * 3, 0) { if (!drawn) unseen() }
                    }
                }.drawWithContent {
                    // The bar stands still: only what is under it slides in.
                    val t = if (drawn) slide.at(one) else 1f
                    if (t >= 1f) drawContent() else {
                        val bar = (4.dp + BarHeight).toPx()
                        clipRect(bottom = bar) { this@drawWithContent.drawContent() }
                        val paint = androidx.compose.ui.graphics.Paint().apply { alpha = Slide.alpha(t) }
                        clipRect(top = bar) {
                            drawIntoCanvas { canvas ->
                                canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, bar, size.width, size.height), paint)
                                canvas.translate(Slide.aside(t, 30.dp.toPx()) * side, 0f)
                                this@drawWithContent.drawContent()
                                canvas.restore()
                            }
                        }
                    }
                }.focusProperties { if (!here) onEnter = { cancelFocusChange() } }.focusGroup().padding(PagePadding).padding(bottom = if (one in UNDER_CARD) 0.dp else foot)) {
                    pages.SaveableStateProvider("section:$one") {
                        val stood = rememberSaveable { mutableStateOf<String?>(null) }
                        val place = remember { Place(stood) }
                        val visit = visits[one] ?: 0
                        // Shown again: the controller leaves the page that went and stands where it stood on this one, or on
                        // its first thing. It is never left on a page that is not on the screen.
                        androidx.compose.runtime.LaunchedEffect(visit) { if (visit > 1) place.owed = stood.value }
                        val back = if (here && real != null) real else idle
                        androidx.compose.runtime.CompositionLocalProvider(
                            LocalPlace provides place, LocalShown provides here, LocalVisit provides visit, LocalHighlightPage provides one,
                            androidx.activity.compose.LocalOnBackPressedDispatcherOwner provides back, *around.toTypedArray(),
                        ) { KeepHighlight(place); page(one) }
                    }
                }
            }
        }
    }
}

/** Back belongs to the page that is shown: the others answer to a dispatcher nothing ever presses. */
@Composable
private fun idleBack(real: androidx.activity.OnBackPressedDispatcherOwner?): androidx.activity.OnBackPressedDispatcherOwner = remember(real) {
    object : androidx.activity.OnBackPressedDispatcherOwner {
        override val lifecycle get() = real!!.lifecycle
        override val onBackPressedDispatcher = androidx.activity.OnBackPressedDispatcher()
    }
}

/**
 * The pages opened from a tab, one on top of the other. The page on top is shown; those beneath it stay as they were left,
 * so that Back shows them at once. A page comes and goes by fading over the one beneath it (PR-SCREEN-5).
 */
object PagesOver {
    const val MILLIS = 160

    /** How many pages stay ready beneath the one that is shown. One further down is made again as it is come back to. */
    private const val READY = 2

    /** How far the page on top has come. Nothing of a page is shown before its own movement began. */
    private class Coming(first: String?) {
        private val by = androidx.compose.animation.core.Animatable(if (first == null) 1f else 0f)
        private var of by mutableStateOf<String?>(null)
        fun at(what: String?): Float = if (of == what) by.value else 0f
        suspend fun to(what: String?) { by.snapTo(0f); of = what; by.animateTo(1f, androidx.compose.animation.core.tween(MILLIS)) }
    }

    @Composable
    fun Kept(over: List<String>, /** The tab they were opened from. */ tab: String?, pages: androidx.compose.runtime.saveable.SaveableStateHolder, around: List<androidx.compose.runtime.ProvidedValue<*>>, foot: androidx.compose.ui.unit.Dp, page: @Composable (String) -> Unit) {
        val top = over.lastOrNull()
        val coming = remember { Coming(top) }
        // The page that was on top: it goes as the new one comes, also when it was left with Back.
        var before by remember { mutableStateOf<String?>(null) }
        val seen = remember { arrayOf(top) }
        if (seen[0] != top) { before = seen[0]; seen[0] = top }
        LaunchedEffect(top) { coming.to(top); before = null }
        val visits = remember { androidx.compose.runtime.mutableStateMapOf<String, Int>() }
        LaunchedEffect(top) { visits.keys.filter { it !in over }.forEach(visits::remove); if (top != null) visits[top] = (visits[top] ?: 0) + 1 }
        val real = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current
        val idle = idleBack(real)
        val ready = over.takeLast(READY + 1).let { list -> before?.takeIf { it !in list }?.let { list + it } ?: list }
        for (one in ready) key(one) {
            val here = one == top
            // The page Back leads to from this one: the same for as long as it is open, and while it goes.
            val beneath = remember { arrayOfNulls<String>(1) }
            over.indexOf(one).let { at -> if (at >= 0) beneath[0] = if (at == 0) tab else over[at - 1].substringAfter(':') }
            Box(
                Modifier.fillMaxSize().then(with(Sections) { Modifier.waits(!here && one != before) })
                    // One that has gone is not drawn again: it is taken off a picture later than its movement ends.
                    .graphicsLayer { alpha = if (here) coming.at(one) else if (one == before) coming.at(top).let { 1f - it * it } else 0f }
                    // Nothing of the page beneath is pressed through this one.
                    .then(if (here) Modifier.pointerInput(Unit) { } else Modifier)
                    .focusProperties { if (!here) onEnter = { cancelFocusChange() } }.focusGroup()
                    // An emulator's page keeps room for the bottom card itself, and lets its games pass under it.
                    .padding(PagePadding).padding(bottom = if (one.substringAfter(':').substringBefore('|') in Sections.UNDER_CARD) 0.dp else foot),
            ) {
                pages.SaveableStateProvider(one) {
                    val stood = rememberSaveable { mutableStateOf<String?>(null) }
                    val place = remember { Place(stood) }
                    val visit = visits[one] ?: 0
                    LaunchedEffect(visit) { if (visit > 1) place.owed = stood.value }
                    androidx.compose.runtime.CompositionLocalProvider(
                        LocalPlace provides place, LocalShown provides here, LocalVisit provides visit, LocalHighlightPage provides one, LocalBeneath provides beneath[0],
                        androidx.activity.compose.LocalOnBackPressedDispatcherOwner provides (if (here && real != null) real else idle), *around.toTypedArray(),
                    ) { KeepHighlight(place); page(one.substringAfter(':')) }
                }
            }
        }
    }
}
