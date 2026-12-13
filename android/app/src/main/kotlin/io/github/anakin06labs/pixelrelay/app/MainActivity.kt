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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect

class MainActivity : ComponentActivity() {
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
        if (startPage != null) engine.store.setupDone = false
        // Debug builds only: `--ez firstSync true` shows the first-sync plan again without reconnecting.
        if (debuggable && intent.getBooleanExtra("firstSync", false)) engine.store.firstSyncDone = false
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
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) { App(engine, startPage, startScreen ?: "home") }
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
        // Leaving with something still undecided: the mascot stays in view at the edge of the screen.
        Feedback.peekAgain(this, overGame = false)
        super.onStop()
    }
}

@Composable
private fun App(engine: Engine, startPage: Int?, startScreen: String) {
    // Bumped to re-read stored settings and permissions after each step and each return from Settings.
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val store = engine.store
    val needsSetup = remember(refresh) { !store.setupDone || !Engine.hasAllFilesAccess() }
    if (needsSetup) {
        Onboarding(engine, refresh, startPage) { refresh++ }
        return
    }
    val snapshot by engine.snapshot.collectAsState()
    // Where the user is, as the pages they came through: Back goes one step up.
    var stack by rememberSaveable { mutableStateOf(listOf(startScreen)) }
    val screen = stack.last()
    fun go(to: String) { stack = if (to == "home") listOf(to) else stack + to }
    fun up() { stack = if (stack.size > 1) stack.dropLast(1) else listOf("home") }
    BackHandler(enabled = screen != "home") { up() }

    // No side rail: the home screen's own bar leads to Activity and Settings, and every other page has Back.
    FitToScreen { _ ->
        Box(Modifier.fillMaxSize().padding(16.dp)) {
            val parts = screen.split('|', limit = 3)
            when (parts[0]) {
                "emu" -> EmulatorScreen(engine, parts[1], { go(it) }) { up() }
                "link" -> LinkScreen(engine, parts[1], { go(it) }) { up() }
                "game" -> GameScreen(engine, screen.substringAfter('|'), { go(it) }) { up() }
                "romm", "pick", "sys", "system" -> RommScreen(engine, parts.getOrNull(1) == "needed", { go(it) }) { up() }
                "folders", "gamesfolder" -> FoldersScreen(engine) { up() }
                "emulators" -> EmulatorsScreen(engine) { up() }
                "settings" -> SettingsScreen(engine, { go(it) }, { up() }) { stack = listOf("home"); refresh++ }
                "history" -> HistoryScreen(engine) { up() }
                "match" -> MatchScreen(engine, screen.substringAfter('|')) { up() }
                "pairing" -> PairingScreen(engine) { up() }
                "server" -> ServerScreen(engine) { up() }
                "about" -> AboutScreen(engine, { go(it) }, { up() }) { stack = listOf("home"); refresh++ }
                "crash" -> CrashScreen { up() }
                "mascots" -> MascotsScreen(engine) { up() }
                else -> HomeScreen(engine) { go(it) }
            }
        }
    }
}
