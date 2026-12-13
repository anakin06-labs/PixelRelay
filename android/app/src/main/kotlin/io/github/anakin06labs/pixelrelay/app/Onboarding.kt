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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import io.github.anakin06labs.pixelrelay.core.SaveScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** One page of setup: its name, and what the mascot says about it, so no page is a bare list of boxes. */
private enum class Step(val title: String, val say: String, val icon: PxIcon?) {
    Welcome("Welcome", "I keep your saves safe, and carry them between your handhelds.", null),
    Access("Files", "First I need to see your files, so I can find your saves.", PxIcon.Key),
    Emulators("Emulators", "Which emulators should I look after? Tap the ones you play.", PxIcon.Pad),
    Games("Link", "Here is what I found for each one. Change anything that looks wrong.", PxIcon.Folder),
    Server("RomM", "Last step. Connect RomM so your saves can travel. You can skip this and add it later.", PxIcon.Server),
}

/** True when at least one emulator is picked. One that has not saved a game yet is found later, by looking again. */
fun anyEmulatorReady(engine: Engine): Boolean =
    engine.chosen(Engine.RETROARCH) || SaveSources.all.any { engine.chosen(it.emulator) } || Engine.CARD_EMULATORS.any { engine.store.chosen(it) == true }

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
            // The mascot leads each step: alert while the step still wants something, pleased once it has it.
            val mood = when {
                step == Step.Server && store.paired -> Mood.DONE
                step == Step.Welcome || step == Step.Server || ready[index] -> Mood.HAPPY
                else -> Mood.ALERT
            }
            if (wide) {
                // The left side is the guide: who is talking, what they say about this step, and where this step
                // sits among the five. It is never empty, and it is where the eye goes back to when unsure.
                Column(modifier.pixelPanel(Px.Panel, borderWidth = 3.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("PIXELRELAY", color = Px.Ink, fontFamily = ArcadeFont, fontSize = 18.sp, maxLines = 1)
                        Box(Modifier.size(width = 9.dp, height = 18.dp).pixelPanel(Px.Accent, shadow = false, borderWidth = 0.dp))
                    }
                    // The mascot and what it says fill the middle of the guide, so the panel is never half empty.
                    Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                        Mascot(mood, 72.dp)
                        Box(Modifier.fillMaxWidth().pixelPanel(Px.PanelHi, shadow = false, borderWidth = 2.dp).padding(12.dp)) {
                            Text(step.say, style = MaterialTheme.typography.bodyMedium, color = Px.Ink)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { for ((at, one) in Step.entries.withIndex()) {
                        val done = at < index
                        val here = at == index
                        Row(
                            Modifier.fillMaxWidth().pixelPanel(if (here) Px.PanelHi else Color.Transparent, border = if (here) Px.Ink else Color.Transparent, shadow = false, borderWidth = 2.dp).padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (done) Badge(PxIcon.Check, Tone.FINE, 22.dp)
                            else Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { Text("${at + 1}", color = if (here) Px.Ink else Px.Dim, fontFamily = HeadFont, fontSize = 13.sp) }
                            Text(one.title.uppercase(), color = if (here) Px.Ink else Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
                        } }
                    }
                }
            } else {
                Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Mascot(mood, 44.dp)
                        Column {
                            Text("${index + 1} OF ${Step.entries.size}", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
                            Text(step.title.uppercase(), style = MaterialTheme.typography.titleLarge, color = Px.Ink)
                        }
                    }
                    Text(step.say, style = MaterialTheme.typography.bodyMedium, color = Px.Ink)
                }
            }
        }
        val body: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // The page's own name, large: the guide beside it says what the page is for.
                Text(step.title.uppercase(), style = MaterialTheme.typography.headlineSmall, color = Px.Ink)
                AnimatedContent(targetState = index, modifier = Modifier.weight(1f).fillMaxWidth(), label = "step") { shown ->
                    // The welcome page's three promises share the page's whole height between them.
                    if (Step.entries[shown] == Step.Welcome) Column(Modifier.fillMaxSize().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Promise(PxIcon.Check, "Protected", "Earlier versions of every save are kept, so a wiped or overwritten one can be put back.", Modifier.weight(1f))
                        Promise(PxIcon.Server, "Everywhere", "Save on one handheld, carry on from another. Your saves pass through your own RomM.", Modifier.weight(1f))
                        Promise(PxIcon.Pad, "Automatic", "It syncs by itself after you play. It only asks when two saves disagree.", Modifier.weight(1f))
                    }
                    // A short page sits in the middle of its space; a long one starts at the top and scrolls.
                    else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                        when (Step.entries[shown]) {
                            Step.Welcome -> Unit
                            Step.Access -> AccessPage(refresh)
                            Step.Emulators -> EmulatorPicker(engine, refresh, changed)
                            Step.Games -> {
                                // Each picked emulator, with what the app found for it. The page re-reads as links change.
                                LaunchedEffect(Unit) { engine.library.refresh(); while (true) { kotlinx.coroutines.delay(1_500); changed() } }
                                for (found in picked) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        found.icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(26.dp)) }
                                        Text(found.label.uppercase(), style = MaterialTheme.typography.titleMedium, color = Px.Ink)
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
                // The guide is wide enough for the app's name on the narrowest handheld.
                identity(Modifier.width(250.dp).fillMaxHeight())
                body(Modifier.weight(1f).fillMaxHeight())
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
private fun Promise(icon: PxIcon, title: String, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(end = 6.dp, bottom = 6.dp).pixelPanel(Px.Panel).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(icon, 44.dp, Px.Accent)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title.uppercase(), style = MaterialTheme.typography.titleLarge, color = Px.Ink)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = Px.Dim)
        }
    }
}

@Composable
private fun AccessPage(refresh: Int) {
    val context = LocalContext.current
    val files = remember(refresh) { Engine.hasAllFilesAccess() }
    PixelCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(PxIcon.Folder, 22.dp, Px.Accent)
            Text("FILES", style = MaterialTheme.typography.titleMedium, color = Px.Ink, modifier = Modifier.weight(1f))
            if (files) PixelTag("Allowed", Px.Ink, PxIcon.Check) else PixelTag("Needed", Px.Need, PxIcon.Alert)
        }
        Text("Saves and games sit in folders other apps normally cannot read. Android asks you to allow it once, on its own screen.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
        Text("PixelRelay only reads emulator saves and the games folder you link. Nothing leaves this device except to your own RomM.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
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
        val supported = Emulators.synced(id)
        val on = remember(refresh) { engine.store.chosen(id) ?: engine.chosen(id) }
        val source = remember { MutableInteractionSource() }
        val focused by source.collectIsFocusedAsState()
        Row(
            Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp)
                .pixelPanel(Px.Panel, border = if (focused) Px.Focus else Px.Rim, borderWidth = if (focused) 5.dp else 3.dp)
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
                Text(found.label.uppercase(), style = MaterialTheme.typography.titleMedium, color = if (supported) Px.Ink else Px.Dim)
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
