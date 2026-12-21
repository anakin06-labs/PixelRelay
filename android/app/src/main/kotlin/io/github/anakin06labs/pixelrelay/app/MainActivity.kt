package io.github.anakin06labs.pixelrelay.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect

class MainActivity : ComponentActivity() {
    companion object {
        /** A page asked for from outside the app: one emulator's games, and nothing else. */
        val wanted = androidx.compose.runtime.mutableStateOf<String?>(null)
        private val EMULATOR_PAGE = Regex("emu\\|[A-Za-z0-9~._-]{1,80}")
    }

    private fun asked(intent: android.content.Intent?) {
        intent?.getStringExtra("open")?.takeIf { EMULATOR_PAGE.matches(it) }?.let { wanted.value = it }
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
        // Disko, pressed at the edge of the screen, opens the app at one emulator's games (R45).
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
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) { App(engine, startPage, startScreen ?: "home", skipSetup) }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Feedback.appOnScreen = true
        Feedback.hidePeek(this)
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
    // (a game's, an emulator's) has them at once, and does not wait for a look at the server to end (R44).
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

    // No side rail: the home screen's own bar leads to Activity and Settings, and every other page has Back.
    FitToScreen { _ ->
        Box(Modifier.fillMaxSize().padding(16.dp)) {
            // Each page fades in, so a change of page is not a jolt. The one place on screen is shared by every page:
            // a page drawn in another place on its return (as a crossfade does) would have forgotten where it was.
            val shown = screen
            val fade = remember(stack) { androidx.compose.animation.core.Animatable(0f) }
            androidx.compose.runtime.LaunchedEffect(fade) { fade.animateTo(1f, androidx.compose.animation.core.tween(160)) }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }) {
                val parts = shown.split('|', limit = 3)
                pages.SaveableStateProvider(stack.size.toString() + ":" + shown) {
                val stood = rememberSaveable { mutableStateOf<String?>(null) }
                val place = remember { Place(stood) }
                androidx.compose.runtime.CompositionLocalProvider(LocalPlace provides place) {
                when (parts[0]) {
                    "emu" -> EmulatorScreen(engine, parts[1], { go(it) }) { up() }
                    "link" -> EmulatorLinkPage(engine, parts[1], { go(it.replace("unlock:", "pairing|").replace("browse:", "browse|").replace("server:", "server")) }) { up() }
                    "browse" -> BrowsePage(engine, parts[1]) { up() }
                    "game" -> GameScreen(engine, shown.substringAfter('|'), { go(it) }) { up() }
                    "romm" -> RommScreen(engine, parts.getOrNull(1) == "needed", { go(it) }) { up() }
                    "folders" -> FoldersScreen(engine, { up() })
                    "emulators" -> EmulatorsScreen(engine, { go(it.replace("unlock:", "pairing|").replace("browse:", "browse|").replace("server:", "server")) }) { up() }
                    "settings" -> SettingsScreen(engine, { go(it) }, { up() }) { stack = listOf("home"); refresh++ }
                    "history" -> HistoryScreen(engine) { up() }
                    "pairing" -> PairingScreen(engine, parts.getOrNull(1)) { up() }
                    // Left with no server connected, the app goes to the step that connects one at once, not at its next opening.
                    "server" -> ServerScreen(engine) { up(); refresh++ }
                    "about" -> AboutScreen(engine, { go(it) }, { up() }) { stack = listOf("home"); refresh++ }
                    "crash" -> CrashScreen { up() }
                    "mascots" -> MascotsScreen(engine) { up() }
                    else -> HomeScreen(engine) { go(it) }
                }
                }
                }
            }
        }
    }
}
