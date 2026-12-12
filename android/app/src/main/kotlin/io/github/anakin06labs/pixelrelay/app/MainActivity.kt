package io.github.anakin06labs.pixelrelay.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val engine = Engine(applicationContext)
        // Debug builds only: `am start ... --ei setupPage N` opens the setup at page N, for checking layouts.
        val debuggable = applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        val startPage = intent.getIntExtra("setupPage", -1).takeIf { debuggable && it >= 0 }
        if (startPage != null) engine.store.setupDone = false
        setContent {
            MaterialTheme(colorScheme = PixelColors, typography = PixelType) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) { App(engine, startPage) }
                }
            }
        }
    }
}

@Composable
private fun App(engine: Engine, startPage: Int?) {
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
    if (needsSetup) Onboarding(engine, refresh, startPage) { refresh++ } else HomeScreen(engine, refresh) { refresh++ }
}
