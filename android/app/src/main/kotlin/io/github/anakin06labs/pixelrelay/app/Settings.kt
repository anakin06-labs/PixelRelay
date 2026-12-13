package io.github.anakin06labs.pixelrelay.app

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** A page reached from another: a back button, a title, then the content. */
@Composable
fun Page(title: String, back: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelButton("Back", back, primary = false, icon = PxIcon.Left)
            Text(title.uppercase(), style = MaterialTheme.typography.titleLarge, color = Px.Ink)
        }
        content()
    }
}

/**
 * One line of settings: an icon, a name, a value when there is one, then either a white tick (done),
 * an orange button (wants the user), or a plain button (somewhere to go). Never a button on a line
 * that is already done.
 */
@Composable
private fun SettingLine(icon: PxIcon, name: String, value: String = "", done: Boolean? = null, action: String? = null, onClick: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel, border = if (done == false) Px.Need else Px.Rim, shadow = false, borderWidth = 2.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(icon, 20.dp, Px.Ink)
        Column(Modifier.weight(1f)) {
            Text(name.uppercase(), style = MaterialTheme.typography.titleMedium, color = Px.Ink)
            if (value.isNotEmpty()) Text(value, style = TechText, color = Px.Dim, maxLines = 2)
        }
        when {
            done == true -> Badge(PxIcon.Check, Tone.FINE, 26.dp)
            action != null -> PixelButton(action, onClick, primary = done == false)
        }
    }
}

@Composable
private fun Section(title: String) = Heading(title)

@Composable
fun SettingsScreen(engine: Engine, open: (String) -> Unit, runSetupBack: () -> Unit = {}, runSetup: () -> Unit) {
    val context = LocalContext.current
    val store = engine.store
    val snapshot by engine.snapshot.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1_500); tick++ } }
    val app = Uri.parse("package:${context.packageName}")
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val notifications = remember(tick) { context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED }
    val battery = remember(tick) { context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName) }
    val usage = remember(tick) { Foreground.allowed(context) }
    val pill = remember(tick) { Feedback.canShowPill(context) }
    val paired = remember(tick) { ProtectedAccess.paired(context) }
    val hasCardEmulator = remember { Emulators.installed(context).any { it.emulator.id in Engine.CARD_EMULATORS } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelButton("Back", runSetupBack, primary = false, icon = PxIcon.Left)
            Text("SETTINGS", style = MaterialTheme.typography.titleLarge, color = Px.Ink)
        }

        Section("RomM")
        if (snapshot.localOnly) SettingLine(PxIcon.Server, "RomM", "", false, "Connect") { open("server") }
        else SettingLine(PxIcon.Server, "RomM", store.serverUrl.orEmpty(), if (engine.canUpload) null else false, if (engine.canUpload) "Change" else "Allow") { open("server") }

        Section("Emulators")
        SettingLine(PxIcon.Pad, "Emulators", Emulators.installed(context).filter { engine.chosen(it.emulator.id) }.joinToString(", ") { it.label }, null, "Change") { open("emulators") }
        SettingLine(PxIcon.Folder, "Games", engine.library.romsRoots.joinToString("\n") { it.path }, if (engine.library.romsRoots.isEmpty()) false else null, if (engine.library.romsRoots.isEmpty()) "Add" else "Change") { open("folders") }
        if (hasCardEmulator) {
            if (paired) SettingLine(PxIcon.Key, "Unlock", "", null, "Manage") { open("pairing") }
            else SettingLine(PxIcon.Key, "Unlock", "", false, "Unlock") { open("pairing") }
        }

        var statesOn by remember { mutableStateOf(engine.statesOn) }
        SettingLine(PxIcon.Save, "Save states", "RetroArch's save states sync too, on Wi-Fi. They are large.", null, if (statesOn) "On" else "Off") { statesOn = !statesOn; engine.statesOn = statesOn }

        var listOn by remember { mutableStateOf(!store.flag("listOff")) }
        SettingLine(PxIcon.Pad, "Emulator list", "Checks once a day for newly recognised emulators. Nothing about this device is sent.", null, if (listOn) "On" else "Off") { listOn = !listOn; store.setFlag("listOff", !listOn) }

        Section("Look")
        SettingLine(PxIcon.Pad, "Theme", "Dark is true black, for OLED screens.", null, if (Px.dark) "Dark" else "Light") { Px.choose(store, light = Px.dark) }
        Row(
            Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel, shadow = false, borderWidth = 2.dp).padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("COLOUR", color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp, modifier = Modifier.weight(1f))
            for (colour in Px.Accents) {
                val source = remember { MutableInteractionSource() }
                val focused by source.collectIsFocusedAsState()
                val on = colour == Px.Accent
                Box(
                    Modifier.size(36.dp).pixelPanel(colour, border = if (focused) Px.Ink else if (on) Px.Ink else Px.Rim, shadow = false, borderWidth = if (on || focused) 4.dp else 2.dp)
                        .clickable(interactionSource = source, indication = null, role = Role.RadioButton) { Px.choose(store, colour = colour) },
                    contentAlignment = Alignment.Center,
                ) { if (on) PixelIcon(PxIcon.Check, 14.dp, Px.OnAccent) }
            }
        }

        Section("Permissions")
        SettingLine(PxIcon.Folder, "Files", "", Engine.hasAllFilesAccess(), "Allow") {
            context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, app))
        }
        SettingLine(PxIcon.Bell, "Notifications", "", notifications, "Allow") { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }
        SettingLine(PxIcon.Battery, "Background", "", battery, "Allow") {
            runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app)) }
        }
        SettingLine(PxIcon.Pad, "Usage", "", usage, "Allow") { runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }
        SettingLine(PxIcon.Check, "Overlay", "", pill, "Allow") { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app)) } }

        Section("More")
        SettingLine(PxIcon.Gear, "Setup", "", null, "Open") { store.setupDone = false; runSetup() }
        var sure by remember { mutableStateOf("") }
        LaunchedEffect(sure) { if (sure.isNotEmpty()) { delay(5_000); sure = "" } }
        SettingLine(
            PxIcon.Left, "Start over", "Signs out of RomM and runs setup again from the first step. Saves, games and kept versions stay.",
            if (sure == "over") false else null, if (sure == "over") "Sure?" else "Reset",
        ) {
            if (sure != "over") sure = "over"
            else { sure = ""; context.stopService(Intent(context, SyncService::class.java)); kotlin.concurrent.thread { engine.startOver(); context.mainExecutor.execute(runSetup) } }
        }
        SettingLine(
            PxIcon.Alert, "Start over and clear data", "Also erases kept versions, links, activity and the unlock, then restarts. Save files and games stay.",
            if (sure == "erase") false else null, if (sure == "erase") "Sure?" else "Erase",
        ) {
            if (sure != "erase") sure = "erase" else { sure = ""; kotlin.concurrent.thread { engine.eraseEverything() } }
        }
        Text(
            "PixelRelay ${Engine.appVersion(context)}. Free software under the GNU GPL, version 3. Fonts under the SIL Open Font License. An unofficial companion: not affiliated with RomM or any emulator.",
            style = MaterialTheme.typography.bodySmall, color = Px.Dim, modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** What the app has done, newest first, in plain words. */
@Composable
fun HistoryScreen(engine: Engine, back: () -> Unit) {
    val snapshot by engine.snapshot.collectAsState()
    val entries = remember(snapshot) { engine.activity.entries() }
    Page("Activity", back) {
        if (entries.isEmpty()) Text("Nothing has happened yet.", color = Px.Dim, style = MaterialTheme.typography.bodyMedium)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(entries) { (at, message) ->
                // Each line takes focus, so a gamepad can scroll the list.
                val source = remember { MutableInteractionSource() }
                val focused by source.collectIsFocusedAsState()
                Row(
                    Modifier.fillMaxWidth().focusable(interactionSource = source).background(if (focused) Px.PanelHi else Color.Transparent).padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(ago(at), style = MaterialTheme.typography.bodySmall, color = Px.Dim, modifier = Modifier.padding(top = 2.dp))
                    Text(message, style = MaterialTheme.typography.bodyMedium, color = Px.Ink, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** Connecting a server after setup, or changing to a different one. */
@Composable
fun ServerScreen(engine: Engine, back: () -> Unit) {
    val snapshot by engine.snapshot.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    Page("RomM", back) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val moved = engine.store.movedTo
            if (!snapshot.localOnly && moved != null) {
                PixelCard(Modifier.fillMaxWidth(), fill = Px.PanelHi) {
                    Text("SERVER MOVED?", style = MaterialTheme.typography.titleMedium, color = Px.Need)
                    Text("RomM answers at a new address:", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                    Text(moved, style = TechText, color = Px.Ink)
                    PixelButton("Use", { kotlin.concurrent.thread { engine.followServer(); engine.sync() }; back() }, icon = PxIcon.Check)
                }
            }
            if (!snapshot.localOnly && !engine.canUpload) {
                var approving by remember { mutableStateOf(false) }
                var approved by remember { mutableStateOf(false) }
                if (!approved) PixelCard(Modifier.fillMaxWidth(), fill = Px.PanelHi) {
                    Text("ALLOW UPLOADS", style = MaterialTheme.typography.titleMedium, color = Px.Ink)
                    Text("Sending games needs one more approval in RomM, from an account allowed to add games.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                    if (approving) ConnectPanel(engine, fixedUrl = engine.store.serverUrl) { approving = false; approved = engine.canUpload; if (!approved) engine.activity.add("RomM approved this device but did not allow uploads. The account needs permission to add games.") }
                    else PixelButton("Approve", { approving = true }, icon = PxIcon.Key)
                }
            }
            if (!snapshot.localOnly) {
                PixelCard(Modifier.fillMaxWidth()) {
                    PixelTag("Connected", Px.Ink, PxIcon.Check)
                    Text(engine.store.serverUrl.orEmpty(), style = TechText, color = Px.Ink)
                    PixelButton(if (confirm) "Sure?" else "Disconnect", {
                        if (confirm) { kotlin.concurrent.thread { engine.disconnect() }; confirm = false } else confirm = true
                    }, primary = false)
                    Text("Nothing on RomM or in your saves changes.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                }
            } else {
                ConnectPanel(engine, connected = back)
                RomMGuide()
            }
        }
    }
}

@Composable
private fun StepLine(number: String, title: String, done: Boolean, hint: String, action: String? = null, onClick: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel, shadow = false, borderWidth = 2.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (done) PixelIcon(PxIcon.Check, 20.dp, Px.Ink) else Text(number, color = Px.Accent, style = TechText)
        Column(Modifier.weight(1f)) {
            Text(title.uppercase(), style = MaterialTheme.typography.titleMedium, color = if (done) Px.Dim else Px.Ink)
            if (!done) Text(hint, style = MaterialTheme.typography.bodySmall, color = Px.Dim)
        }
        if (!done && action != null) PixelButton(action, onClick, primary = false)
    }
}

/**
 * The one-time unlock for emulators that keep saves where other apps cannot reach. Three steps, each
 * ticked as Android reports it, and what the unlock allows said once, briefly.
 */
@Composable
fun PairingScreen(engine: Engine, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stage by PairingService.stage.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    var confirmForget by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { delay(1_000); tick++ } }
    val paired = remember(tick, stage) { ProtectedAccess.paired(context) }
    val developer = remember(tick) { ProtectedAccess.developerOptionsOn(context) }
    val wireless = remember(tick) { ProtectedAccess.wirelessDebuggingOn(context) }
    val usb = remember(tick) { ProtectedAccess.usbDebuggingOn(context) }
    val openDeveloper = { runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }; Unit }
    // The code is typed into a notification, because Android's code dialog closes when another app is opened.
    val notify = remember(tick) { context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        tick++
        // Refused before: Android no longer asks, so the app's own notification settings are opened.
        if (!granted) runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
    }

    Page("Unlock", back) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PixelCard(Modifier.fillMaxWidth(), fill = Px.PanelHi) {
                Text("PS2 saves sit in a folder Android hides. One unlock, done on this device, opens it.", style = MaterialTheme.typography.bodyMedium, color = Px.Ink)
                PixelButton(if (details) "Hide" else "Details", { details = !details }, primary = false)
                if (details) {
                    for (line in listOf(
                        "PixelRelay gets the reach a computer has over USB debugging, and uses it only for emulator save folders.",
                        "USB debugging stays on, and a debugging port stays open until this device restarts.",
                        "Android's one-week limit on debugging approvals is off while unlocked.",
                        "After a restart it needs Wi-Fi once, for a few seconds.",
                        "If Android asks \"Allow USB debugging?\" when you did not expect it, tap Cancel.",
                        "Lock undoes all of it.",
                    )) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("-", color = Px.Need, style = MaterialTheme.typography.bodySmall)
                            Text(line, style = MaterialTheme.typography.bodySmall, color = Px.Dim, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            if (paired) {
                PixelCard(Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        PixelIcon(PxIcon.Check, 22.dp, Px.Ink)
                        Text("UNLOCKED", style = MaterialTheme.typography.titleMedium, color = Px.Ink)
                    }
                    if (!usb) Text("USB debugging is off: cards sync only on Wi-Fi.", style = MaterialTheme.typography.bodySmall, color = Px.Need)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PixelButton("Sync", { scope.background { engine.sync() } }, primary = false, icon = PxIcon.Sync)
                        PixelButton(if (confirmForget) "Sure?" else "Lock", {
                            if (confirmForget) { confirmForget = false; kotlin.concurrent.thread { engine.activity.add(if (ProtectedAccess.forget(context)) "PS2 saves locked again." else "Could not lock PS2 saves: connect to Wi-Fi and try again."); tick++ } } else confirmForget = true
                        }, primary = false)
                    }
                }
            } else {
                val waiting = stage == PairingService.Stage.WaitingForDialog || stage == PairingService.Stage.CodeNeeded || stage == PairingService.Stage.Working
                StepLine("1", "Developer options", developer, "Settings > About > tap \"Build number\" 7 times", "Open") {
                    runCatching { context.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) }
                }
                StepLine("2", "Wireless debugging", wireless, "In Developer options. Needs Wi-Fi", "Open", openDeveloper)
                StepLine("3", "Notifications", notify, "The code is typed into one", "Allow") { askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }
                StepLine(
                    "4", "Pair", false,
                    when (val now = stage) {
                        PairingService.Stage.WaitingForDialog -> "In Wireless debugging, tap \"Pair device with pairing code\""
                        PairingService.Stage.CodeNeeded -> "Pull down notifications and type the 6 digits into PixelRelay's"
                        PairingService.Stage.Working -> "Pairing…"
                        is PairingService.Stage.Failed -> now.reason
                        else -> if (developer && wireless && notify) "Tap Start, then open the pairing code" else "Finish steps 1 to 3 first"
                    },
                    if (waiting) "Cancel" else if (developer && wireless && notify) "Start" else null,
                ) { if (waiting) PairingService.cancel(context) else if (developer && wireless && notify) PairingService.start(context) }
                if (waiting) PixelButton("Open", openDeveloper, icon = PxIcon.Right, iconAfter = true)
            }
        }
    }
}
