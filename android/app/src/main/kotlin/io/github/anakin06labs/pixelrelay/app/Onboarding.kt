package io.github.anakin06labs.pixelrelay.app

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.semantics.Role
import io.github.anakin06labs.pixelrelay.core.Systems
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.anakin06labs.pixelrelay.core.SaveScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private enum class Step(val title: String, val subtitle: String, val icon: PxIcon?) {
    Welcome("PixelRelay", "Saves, on every handheld.", null),
    Access("Files", "", PxIcon.Key),
    Emulators("Emulators", "", PxIcon.Pad),
    Games("Link", "", PxIcon.Folder),
    Server("RomM", "", PxIcon.Server),
}

/** True when at least one emulator is picked. One that has not saved a game yet is found later, by looking again. */
fun anyEmulatorReady(engine: Engine): Boolean =
    engine.chosen(Engine.RETROARCH) || Engine.CARD_EMULATORS.any { engine.store.chosen(it) == true }

/**
 * First-run setup in five short pages: file access, the emulators to look after, where the games are,
 * and RomM. Only file access and one emulator are required; RomM can be connected now or later.
 */
@Composable
fun Onboarding(engine: Engine, refresh: Int, startPage: Int? = null, changed: () -> Unit) {
    val context = LocalContext.current
    val store = engine.store
    val last = Step.entries.size - 1
    val picked = remember(refresh) { Emulators.installed(context).filter { engine.chosen(it.emulator.id) } }
    val ready = remember(refresh) { listOf(true, Engine.hasAllFilesAccess(), picked.isNotEmpty(), anyEmulatorReady(engine), true) }
    var index by rememberSaveable {
        mutableIntStateOf(startPage?.coerceIn(0, last) ?: if (store.flag("fromStart") || (!Engine.hasAllFilesAccess() && store.savesFolder == null)) 0 else (1..3).firstOrNull { !ready[it] } ?: 3)
    }
    var unlocking by rememberSaveable { mutableStateOf(false) }
    var folders by rememberSaveable { mutableStateOf(false) }
    val step = Step.entries[index]
    val finish = {
        store.setupDone = true
        store.setFlag("fromStart", false)
        engine.activity.add(if (store.paired || store.savesFolder == null) "Setup finished." else "Setup finished. Saves are protected on this device.")
        SyncService.ensureRunning(context)
        engine.library.refresh()
        changed()
    }
    if (unlocking) {
        BackHandler { unlocking = false; changed() }
        FitToScreen { Box(Modifier.fillMaxSize().padding(16.dp)) { PairingScreen(engine) { unlocking = false; changed() } } }
        return
    }
    if (folders) {
        BackHandler { folders = false; changed() }
        FitToScreen { Box(Modifier.fillMaxSize().padding(16.dp)) { FoldersScreen(engine) { folders = false; changed() } } }
        return
    }
    BackHandler(enabled = index > 0) { index-- }

    FitToScreen { wide -> Box(Modifier.fillMaxSize().padding(16.dp)) {
        val identity: @Composable (Modifier) -> Unit = { modifier ->
            val icon = step.icon
            // The mascot leads each step: alert while the step still wants something, pleased once it has it.
            val mood = when {
                step == Step.Server && store.paired -> Mood.DONE
                step == Step.Welcome || step == Step.Server || ready[index] -> Mood.HAPPY
                else -> Mood.ALERT
            }
            if (wide) {
                Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                        Mascot(mood, 88.dp)
                        if (icon != null) IconTile(icon, 40.dp)
                    }
                    Text(step.title.uppercase(), style = MaterialTheme.typography.headlineSmall, color = Px.Ink)
                    if (step.subtitle.isNotEmpty()) Text(step.subtitle, style = MaterialTheme.typography.bodyMedium, color = Px.Dim)
                }
            } else {
                Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Mascot(mood, 44.dp)
                    Column {
                        Text(step.title.uppercase(), style = MaterialTheme.typography.titleLarge, color = Px.Ink)
                        if (step.subtitle.isNotEmpty()) Text(step.subtitle, style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                    }
                }
            }
        }
        val body: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PixelSteps(Step.entries.size, index)
                AnimatedContent(targetState = index, modifier = Modifier.weight(1f).fillMaxWidth(), label = "step") { shown ->
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (Step.entries[shown]) {
                            Step.Welcome -> WelcomePage()
                            Step.Access -> AccessPage(refresh)
                            Step.Emulators -> EmulatorPicker(engine, refresh, changed)
                            Step.Games -> {
                                // Each picked emulator, with what the app found for it. The page re-reads as links change.
                                LaunchedEffect(Unit) { engine.library.refresh(); while (true) { kotlinx.coroutines.delay(1_500); changed() } }
                                for (found in picked) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        found.icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(26.dp)) }
                                        Text(found.emulator.name.uppercase(), style = MaterialTheme.typography.titleMedium, color = Px.Ink)
                                    }
                                    LinkCard(engine, found) { to -> if (to == "pairing") unlocking = true else if (to == "folders") folders = true else if (to == "server") index = last }
                                }
                            }
                            Step.Server -> ServerPage(engine, refresh, finish)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (index > 0) PixelButton("Back", { index-- }, primary = false, icon = PxIcon.Left) else Spacer(Modifier.width(1.dp))
                    when (step) {
                        Step.Welcome -> PixelButton("Start", { index++ }, icon = PxIcon.Right, iconAfter = true, autoFocus = index)
                        Step.Server -> PixelButton(if (store.paired) "Done" else "Skip", finish, primary = store.paired, icon = PxIcon.Check, iconAfter = true)
                        else -> PixelButton("Next", { index++ }, enabled = ready[index], icon = PxIcon.Right, iconAfter = true, autoFocus = index)
                    }
                }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                identity(Modifier.weight(0.6f).fillMaxHeight())
                body(Modifier.weight(1.4f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                identity(Modifier.fillMaxWidth())
                body(Modifier.weight(1f).fillMaxWidth())
            }
        }
    } }
}

@Composable
private fun Promise(icon: PxIcon, title: String, text: String) {
    PixelCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(icon, 30.dp, Px.Accent)
            Column {
                Text(title.uppercase(), style = MaterialTheme.typography.titleMedium, color = Px.Ink)
                if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodySmall, color = Px.Dim)
            }
        }
    }
}

@Composable
private fun WelcomePage() {
    Promise(PxIcon.Check, "Protected", "")
    Promise(PxIcon.Server, "Everywhere", "")
    Promise(PxIcon.Pad, "Automatic", "")
}

@Composable
private fun AccessPage(refresh: Int) {
    val context = LocalContext.current
    val files = remember(refresh) { Engine.hasAllFilesAccess() }
    PixelCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(PxIcon.Folder, 22.dp, Px.Accent)
            Text("FILES", style = MaterialTheme.typography.titleMedium, color = Px.Ink, modifier = Modifier.weight(1f))
            if (files) PixelTag("Allowed", Px.Ink, PxIcon.Check) else PixelTag("Needed", Px.Accent, PxIcon.Alert)
        }
        if (!files) {
            PixelButton("Allow", {
                context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")))
            }, icon = PxIcon.Key)
        }
    }
}

/** A box that is white with a tick when its emulator is picked. */
@Composable
fun Pick(on: Boolean, some: Boolean = false) {
    Box(Modifier.size(30.dp).pixelPanel(if (on) Px.Ink else Px.Panel, shadow = false), contentAlignment = Alignment.Center) {
        if (on) PixelIcon(PxIcon.Check, 16.dp, Px.Edge)
        else if (some) Box(Modifier.size(12.dp).pixelPanel(Px.Ink, shadow = false, borderWidth = 0.dp))
    }
}

/** Every emulator found on the device as a tile. Tapping one picks it. */
@Composable
fun EmulatorPicker(engine: Engine, refresh: Int, changed: () -> Unit) {
    val context = LocalContext.current
    val installed = remember(refresh) { Emulators.installed(context) }
    if (installed.isEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Mascot(Mood.ASLEEP, 56.dp)
            Column {
                Text("NO EMULATOR FOUND", style = MaterialTheme.typography.titleMedium, color = Px.Ink)
                Text("Install RetroArch or ARMSX2, then come back.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
            }
        }
        return
    }
    for (found in installed) {
        val id = found.emulator.id
        val supported = id == Engine.RETROARCH || id in Engine.CARD_EMULATORS
        val on = remember(refresh) { engine.store.chosen(id) ?: engine.chosen(id) }
        val source = remember { MutableInteractionSource() }
        val focused by source.collectIsFocusedAsState()
        Row(
            Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp)
                .pixelPanel(Px.Panel, border = if (focused) Px.Focus else Px.Edge, borderWidth = if (focused) 5.dp else 3.dp)
                .clickable(interactionSource = source, indication = null, enabled = supported, role = Role.Checkbox) {
                    engine.store.setChosen(id, !on)
                    engine.activity.add(if (on) "${found.label} is no longer looked after." else "${found.label} picked.")
                    changed()
                }
                .padding(horizontal = 14.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            found.icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(38.dp)) }
            Column(Modifier.weight(1f)) {
                Text(found.emulator.name.uppercase(), style = MaterialTheme.typography.titleMedium, color = if (supported) Px.Ink else Px.Dim)
                Text(found.emulator.systems, style = MaterialTheme.typography.bodySmall, color = Px.Dim)
            }
            if (supported) Pick(on) else PixelTag("Soon", Px.Dim)
        }
    }
}

@Composable
private fun ServerPage(engine: Engine, refresh: Int, finish: () -> Unit) {
    val store = engine.store
    if (remember(refresh) { store.paired }) {
        PixelCard(Modifier.fillMaxWidth()) {
            PixelTag("Connected", Px.Ink, PxIcon.Check)
            Text(store.serverUrl.orEmpty(), style = TechText, color = Px.Ink)
        }
        return
    }
    ConnectPanel(engine, connected = finish)
    RomMGuide()

}
