package io.github.anakin06labs.pixelrelay.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val engine = Engine.get(this)
        // Debug builds only: `am start ... --ei setupPage N` opens the setup at page N, and
        // `--es screen games` opens a screen, for checking layouts.
        val debuggable = applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        val startPage = intent.getIntExtra("setupPage", -1).takeIf { debuggable && it >= 0 }
        val startScreen = intent.getStringExtra("screen").takeIf { debuggable }
        if (startPage != null) engine.store.setupDone = false
        setContent {
            MaterialTheme(colorScheme = PixelColors, typography = PixelType) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) { App(engine, startPage, startScreen ?: "home") }
                }
            }
        }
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
private fun App(engine: Engine, startPage: Int?, startScreen: String) {
    // Bumped to re-read stored settings and permissions after each step and each return from Settings.
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val store = engine.store
    val needsSetup = remember(refresh) {
        !store.setupDone || !store.paired || !Engine.hasAllFilesAccess() || store.savesFolder == null
    }
    if (needsSetup) {
        Onboarding(engine, refresh, startPage) { refresh++ }
        return
    }
    var screen by rememberSaveable { mutableStateOf(startScreen) }
    BackHandler(enabled = screen != "home") { screen = if (screen.startsWith("game:")) "games" else "home" }
    when {
        screen == "games" -> GamesScreen(engine, { screen = "home" }) { screen = it }
        screen.startsWith("game:") -> GameScreen(engine, screen.removePrefix("game:")) { screen = "games" }
        screen == "activity" -> ActivityScreen(engine) { screen = "home" }
        screen == "pairing" -> PairingScreen(engine) { screen = "home" }
        screen == "settings" -> SettingsScreen(engine, { screen = "home" }) { screen = "home"; refresh++ }
        else -> HomeScreen(engine) { screen = it }
    }
}
