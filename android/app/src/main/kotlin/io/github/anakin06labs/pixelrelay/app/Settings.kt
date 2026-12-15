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
    val hasCardEmulator = remember(tick) { paired || Emulators.installed(context).any { Emulators.synced(it.emulator.id) && engine.appStorage(it.emulator.id) } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelButton("Back", runSetupBack, primary = false, icon = PxIcon.Left)
            Text("SETTINGS", style = MaterialTheme.typography.titleLarge, color = Px.Ink)
        }

        Section("Server")
        SettingLine(PxIcon.Server, "Server", store.serverUrl.orEmpty(), if (engine.canUpload) null else false, if (engine.canUpload) "Change" else "Allow") { open("server") }

        Section("Apps")
        SettingLine(PxIcon.Pad, "Apps", Emulators.installed(context).filter { engine.chosen(it.emulator.id) }.joinToString(", ") { it.label }, null, "Change") { open("emulators") }
        SettingLine(PxIcon.Folder, "Games", engine.library.romsRoots.joinToString("\n") { it.path }, if (engine.library.romsRoots.isEmpty()) false else null, if (engine.library.romsRoots.isEmpty()) "Add" else "Change") { open("folders") }
        if (hasCardEmulator) {
            if (paired) SettingLine(PxIcon.Key, "Unlock", "", null, "Manage") { open("pairing") }
            else SettingLine(PxIcon.Key, "Unlock", "", false, "Unlock") { open("pairing") }
        }

        var statesOn by remember { mutableStateOf(engine.statesOn) }
        SettingLine(PxIcon.Save, "Save states", "RetroArch's save states sync too.", null, if (statesOn) "On" else "Off") { statesOn = !statesOn; engine.statesOn = statesOn }

        var listOn by remember { mutableStateOf(!store.flag("listOff")) }
        SettingLine(PxIcon.Pad, "App list", "Checks once a day for newly recognised emulators and apps. Nothing about this device is sent.", null, if (listOn) "On" else "Off") { listOn = !listOn; store.setFlag("listOff", !listOn) }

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
        SettingLine(PxIcon.Check, "On top", "", pill, "Allow") { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app)) } }

        Section("More")
        SettingLine(PxIcon.Gear, "Setup", "", null, "Open") { store.setupDone = false; runSetup() }
        var sure by remember { mutableStateOf("") }
        LaunchedEffect(sure) { if (sure.isNotEmpty()) { delay(5_000); sure = "" } }
        SettingLine(
            PxIcon.Left, "Start over", "Signs out of your server and runs setup again. Your save files, your games and the earlier saves kept for restoring all stay.",
            if (sure == "over") false else null, if (sure == "over") "Sure?" else "Reset",
        ) {
            if (sure != "over") sure = "over"
            else { sure = ""; context.stopService(Intent(context, SyncService::class.java)); kotlin.concurrent.thread { engine.startOver(); context.mainExecutor.execute(runSetup) } }
        }
        SettingLine(
            PxIcon.Alert, "Clear data, stay signed in", "Erases the same things as the line below and runs setup again, but stays signed in to your server and keeps the unlock. Your save files and games stay.",
            if (sure == "clear") false else null, if (sure == "clear") "Sure?" else "Clear",
        ) {
            if (sure != "clear") sure = "clear" else { sure = ""; kotlin.concurrent.thread { engine.eraseEverything(keepServer = true) } }
        }
        SettingLine(
            PxIcon.Alert, "Start over and clear data", "Also erases the earlier saves kept for restoring, which save was matched to which game, the activity log, and the unlock for protected saves. Your save files and games stay.",
            if (sure == "erase") false else null, if (sure == "erase") "Sure?" else "Erase",
        ) {
            if (sure != "erase") sure = "erase" else { sure = ""; kotlin.concurrent.thread { engine.eraseEverything() } }
        }
        // What the app is, its logs and its developer tools are one page, behind the last line.
        SettingLine(PxIcon.Question, "About", "PixelRelay ${Engine.appVersion(context)}", null, "Open") { open("about") }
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
    Page("Server", back) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!engine.canUpload) {
                var approving by remember { mutableStateOf(false) }
                var approved by remember { mutableStateOf(false) }
                if (!approved) PixelCard(Modifier.fillMaxWidth(), fill = Px.PanelHi) {
                    Text("ALLOW UPLOADS", style = MaterialTheme.typography.titleMedium, color = Px.Ink)
                    Text("Sending games needs one more approval on your server, from an account allowed to add games.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                    if (approving) ConnectPanel(engine, fixedUrl = engine.store.serverUrl) { approving = false; approved = engine.canUpload; if (!approved) engine.activity.add("Your server approved this device but did not allow uploads. The account needs permission to add games.") }
                    else PixelButton("Approve", { approving = true }, icon = PxIcon.Key)
                }
            }
            // Disconnecting leaves this page on the way to another server: it then shows how to connect.
            val paired = remember(snapshot) { engine.store.paired }
            if (paired) {
                PixelCard(Modifier.fillMaxWidth()) {
                    PixelTag("Connected", Px.Ink, PxIcon.Check)
                    Text(engine.store.serverUrl.orEmpty(), style = TechText, color = Px.Ink)
                    PixelButton(if (confirm) "Sure?" else "Disconnect", {
                        if (confirm) { kotlin.concurrent.thread { engine.disconnect() }; confirm = false } else confirm = true
                    }, primary = false)
                    Text("Nothing on your server or in your saves changes.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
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
fun PairingScreen(engine: Engine, emulatorId: String? = null, back: () -> Unit) {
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

    // Which emulators this is for: the one the user came from, or every picked one that keeps its saves out of reach.
    val names = remember(emulatorId) {
        val installed = Emulators.installed(context)
        (emulatorId?.let { id -> installed.filter { it.emulator.id == id } }
            ?: installed.filter { engine.chosen(it.emulator.id) && engine.appStorage(it.emulator.id) })
            .map { it.label }
    }
    val icon = remember(emulatorId) { emulatorId?.let { id -> Emulators.installed(context).firstOrNull { it.emulator.id == id }?.icon } }
    val whose = when (names.size) { 0 -> "Some emulators keep their saves"; 1 -> names[0] + " keeps its saves"; else -> names.dropLast(1).joinToString(", ") + " and " + names.last() + " keep their saves" }
    val waiting = stage == PairingService.Stage.WaitingForDialog || stage == PairingService.Stage.CodeNeeded || stage == PairingService.Stage.Working
    val ready = developer && wireless && notify
    val (mood, say, prop) = when {
        paired -> Triple(Mood.DONE, "Unlocked.", Prop.PADLOCK_OPEN)
        stage == PairingService.Stage.CodeNeeded -> Triple(Mood.ALERT, "Type the code into my notification.", Prop.PADLOCK)
        waiting -> Triple(Mood.WORKING, "Open the pairing code.", Prop.PADLOCK)
        else -> Triple(Mood.ALERT, "Four steps. Once.", Prop.PADLOCK)
    }
    StagePage(
        mood, say, prop, "Unlock", "$whose where Android lets no other app look. One unlock on this handheld opens it.", icon = icon,
        footer = { PixelButton("Back", back, primary = false, icon = PxIcon.Left) },
    ) {
        if (paired) PixelCard(Modifier.fillMaxWidth()) {
            StageRow("Unlocked", if (!usb) "USB debugging is off: these saves sync only on Wi-Fi." else "Protected saves are in reach.", lead = { Badge(PxIcon.Check, Tone.FINE, 26.dp) }, lineColour = if (!usb) Px.Need else Px.Dim)
            StageRule()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PixelButton("Sync", { scope.background { engine.sync() } }, primary = false, icon = PxIcon.Sync)
                PixelButton(if (confirmForget) "Sure?" else "Lock", {
                    if (confirmForget) { confirmForget = false; kotlin.concurrent.thread { engine.activity.add(if (ProtectedAccess.forget(context)) "Protected saves locked again." else "Could not lock protected saves: connect to Wi-Fi and try again."); tick++ } } else confirmForget = true
                }, primary = false)
            }
        } else PixelCard(Modifier.fillMaxWidth()) {
            // Each step is ticked as Android reports it; the one to do next has the button.
            @Composable fun mark(done: Boolean, number: String) { if (done) Badge(PxIcon.Check, Tone.FINE, 30.dp) else NumberMark(number) }
            StageRow("Developer options", if (developer) "" else "Settings > About > tap \"Build number\" 7 times.", lead = { mark(developer, "1") }) {
                if (!developer) PixelButton("Open", { runCatching { context.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) } })
            }
            StageRule()
            StageRow("Wireless debugging", if (wireless) "" else "In Developer options. Needs Wi-Fi.", lead = { mark(wireless, "2") }) {
                if (!wireless) PixelButton("Open", openDeveloper, primary = developer)
            }
            StageRule()
            StageRow("Notifications", if (notify) "" else "You type the pairing code into one.", lead = { mark(notify, "3") }) {
                if (!notify) PixelButton("Allow", { askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }, primary = developer && wireless)
            }
            StageRule()
            StageRow(
                "Pair",
                when (val now = stage) {
                    PairingService.Stage.WaitingForDialog -> "In Wireless debugging, tap \"Pair device with pairing code\"."
                    PairingService.Stage.CodeNeeded -> "Pull down notifications and type the 6 digits into PixelRelay's."
                    PairingService.Stage.Working -> "Pairing…"
                    is PairingService.Stage.Failed -> now.reason
                    else -> if (ready) "Tap Start, then open the pairing code." else "Finish steps 1 to 3 first."
                },
                lead = { mark(false, "4") },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (waiting) PixelButton("Open", openDeveloper)
                    if (waiting) PixelButton("Cancel", { PairingService.cancel(context) }, primary = false)
                    else if (ready) PixelButton("Start", { PairingService.start(context) })
                }
            }
        }
        // What the unlock changes on this device: the main thing always in view, the rest one press away.
        PixelCard(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("PixelRelay gets the reach a computer has over USB debugging, and uses it only for emulator save folders. Lock undoes all of it.", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
                PixelButton(if (details) "Less" else "More", { details = !details }, primary = false)
            }
            if (details) for (line in listOf(
                "USB debugging stays on, and a debugging port stays open until this device restarts.",
                "Android's one-week limit on debugging approvals is off while unlocked.",
                "After a restart it needs Wi-Fi once, for a few seconds.",
                "If Android asks \"Allow USB debugging?\" when you did not expect it, tap Cancel.",
            )) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("-", color = Px.Need, fontFamily = BodyFont, fontSize = 19.sp)
                Text(line, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
            }
        }
    }
}
