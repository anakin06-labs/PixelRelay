package io.github.anakin06labs.pixelrelay.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anakin06labs.pixelrelay.core.PairingStart
import io.github.anakin06labs.pixelrelay.core.PairingStatus
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.SaveScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class Step(val title: String, val subtitle: String, val blocked: String, val icon: PxIcon?) {
    Welcome("Welcome to PixelRelay", "Your saves follow you between handhelds, through your own RomM server. Set it up once, then forget it is there.", "", null),
    Connect("Connect to RomM", "PixelRelay never sees your RomM password. You approve this device from RomM itself.", "Connect to your server to continue.", PxIcon.Server),
    Access("Allow access", "PixelRelay reads your saves, and writes one only when a newer save arrives from another device.", "Reaching your saves needs file access.", PxIcon.Key),
    Saves("Your emulators", "PixelRelay looked for emulators and their saves. Nothing is synced until you start.", "This version syncs RetroArch saves. Confirm where they are to continue.", PxIcon.Folder),
    Done("Ready to go", "Check the summary, then start. Sync runs by itself from here.", "", PxIcon.Check),
}

/** First-run setup: five pages with Back and Next always in the same place. */
@Composable
fun Onboarding(engine: Engine, refresh: Int, startPage: Int? = null, changed: () -> Unit) {
    val context = LocalContext.current
    val store = engine.store
    // Each step's state comes from the real system, not from a flag, so it is right after a trip to Settings.
    val ready = remember(refresh) {
        listOf(true, store.paired, Engine.hasAllFilesAccess(), store.savesFolder != null, true)
    }
    var index by rememberSaveable {
        mutableIntStateOf(
            when {
                startPage != null -> startPage.coerceIn(0, 4)
                !store.paired && !store.setupDone -> 0
                else -> (1..3).firstOrNull { !ready[it] } ?: 4
            },
        )
    }
    val step = Step.entries[index]
    val next: () -> Unit = {
        if (step == Step.Done) {
            store.setupDone = true
            engine.activity.add("Setup finished. Sync is on.")
            SyncService.ensureRunning(context)
            changed()
        } else {
            index++
        }
    }
    BackHandler(enabled = index > 0) { index-- }

    FitToScreen { wide -> Box(Modifier.fillMaxSize().padding(16.dp)) {
        val identity: @Composable (Modifier) -> Unit = { modifier ->
            val icon = step.icon
            if (wide) {
                Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (icon == null) PixelLogo(72.dp) else IconTile(icon, 72.dp)
                    Text(step.title.uppercase(), style = MaterialTheme.typography.headlineSmall, color = Px.Ink)
                    Text(step.subtitle, style = MaterialTheme.typography.bodyMedium, color = Px.Dim)
                }
            } else {
                // Portrait: the mark sits beside the title so the page's actions start higher up.
                Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (icon == null) PixelLogo(48.dp) else IconTile(icon, 48.dp)
                        Text(step.title.uppercase(), style = MaterialTheme.typography.titleLarge, color = Px.Ink)
                    }
                    Text(step.subtitle, style = MaterialTheme.typography.bodyMedium, color = Px.Dim)
                }
            }
        }
        val body: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PixelSteps(Step.entries.size, index)
                AnimatedContent(targetState = index, modifier = Modifier.weight(1f).fillMaxWidth(), label = "step") { shown ->
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when (Step.entries[shown]) {
                            Step.Welcome -> WelcomePage()
                            Step.Connect -> ConnectPage(engine, refresh, changed) { index = Step.Access.ordinal }
                            Step.Access -> AccessPage(refresh, changed)
                            Step.Saves -> EmulatorsPage(engine, refresh, changed)
                            Step.Done -> DonePage(engine, refresh)
                        }
                    }
                }
                if (!ready[index]) Text(step.blocked, color = Px.Accent, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (index > 0) PixelButton("Back", { index-- }, primary = false, icon = PxIcon.Left) else Spacer(Modifier.width(1.dp))
                    PixelButton(
                        when (step) {
                            Step.Welcome -> "Get started"
                            Step.Done -> "Start syncing"
                            else -> "Next"
                        },
                        next,
                        enabled = ready[index],
                        icon = if (step == Step.Done) PxIcon.Check else PxIcon.Right,
                        iconAfter = true,
                    )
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
private fun NumberedCard(number: String, icon: PxIcon, title: String, text: String) {
    PixelCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(icon, 30.dp, Px.Accent)
            Text(number, color = Px.Dim, fontFamily = ArcadeFont, fontSize = 12.sp)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title.uppercase(), style = MaterialTheme.typography.titleMedium, color = Px.Ink)
                Text(text, style = MaterialTheme.typography.bodyMedium, color = Px.Dim)
            }
        }
    }
}

@Composable
private fun WelcomePage() {
    NumberedCard("01", PxIcon.Server, "Connect", "Point PixelRelay at your RomM server and approve this device.")
    NumberedCard("02", PxIcon.Key, "Allow access", "Let it reach the folders where your emulators keep saves.")
    NumberedCard("03", PxIcon.Folder, "Your emulators", "It finds your emulators and their saves. You only confirm.")
}

@Composable
private fun ConnectPage(engine: Engine, refresh: Int, changed: () -> Unit, advance: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = engine.store
    val paired = remember(refresh) { store.paired }
    var address by remember { mutableStateOf(store.serverUrl ?: "http://") }
    var pairing by remember { mutableStateOf<PairingStart?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    val current = pairing
    when {
        paired -> PixelCard(Modifier.fillMaxWidth()) {
            PixelTag("Connected", Px.Ink, PxIcon.Check)
            Text(store.serverUrl.orEmpty(), style = TechText, color = Px.Ink)
            Text("This device is approved on your server.", color = Px.Dim, style = MaterialTheme.typography.bodyMedium)
            PixelButton("Use a different server", { store.token = null; changed() }, primary = false)
        }
        current == null -> {
            Text("Your server's address, as you would type it in a browser.", color = Px.Dim, style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                address,
                { address = it },
                placeholder = { Text("http://192.168.1.20:8080") },
                singleLine = true,
                shape = RectangleShape,
                textStyle = TechText,
                modifier = Modifier.fillMaxWidth(),
            )
            PixelButton("Connect", icon = PxIcon.Server, onClick = {
                message = "Contacting the server…"
                scope.launch {
                    try {
                        val start = withContext(Dispatchers.IO) {
                            RommClient(address).startPairing(Engine.deviceIdentifier(context), android.os.Build.MODEL, Engine.appVersion(context))
                        }
                        store.serverUrl = address.trim().trimEnd('/')
                        pairing = start
                        message = null
                    } catch (error: Exception) {
                        message = "Could not reach that address: ${error.message}"
                    }
                }
            })
        }
        else -> {
            PixelCard(Modifier.fillMaxWidth()) {
                Text("Check that RomM shows this code, then approve it there.", color = Px.Dim, style = MaterialTheme.typography.bodyMedium)
                Text(current.userCode, color = Px.Accent, fontFamily = ArcadeFont, fontSize = 28.sp, letterSpacing = 2.sp)
                Text("Open this in a browser where you are signed in to RomM, for example on your PC:", color = Px.Dim, style = MaterialTheme.typography.bodyMedium)
                Text(current.approvalUrl, color = Px.Ink, style = TechText)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PixelButton("Open on this device", {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(current.approvalUrl)))
                }, primary = false)
                Text("Waiting for approval…", color = Px.Dim, style = MaterialTheme.typography.bodyMedium)
            }
            LaunchedEffect(current.deviceCode) {
                var wait = current.pollEverySeconds
                while (true) {
                    delay(wait * 1000)
                    val status = try {
                        withContext(Dispatchers.IO) { RommClient(requireNotNull(store.serverUrl)).pollPairing(current.deviceCode) }
                    } catch (error: Exception) {
                        message = "Lost contact with the server: ${error.message}"
                        continue
                    }
                    when (status) {
                        PairingStatus.Pending -> Unit
                        PairingStatus.SlowDown -> wait += 5
                        PairingStatus.Denied -> { message = "The request was refused in RomM."; pairing = null; break }
                        PairingStatus.Expired -> { message = "The code ran out. Connect again."; pairing = null; break }
                        is PairingStatus.Approved -> {
                            store.token = status.token
                            store.deviceId = status.deviceId
                            pairing = null
                            changed()
                            advance()
                            break
                        }
                    }
                }
            }
        }
    }
    message?.let { Text(it, color = Px.Bad, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
private fun AccessCard(icon: PxIcon, title: String, text: String, granted: Boolean, required: Boolean, action: String, onClick: () -> Unit) {
    PixelCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(icon, 22.dp, Px.Accent)
            Text(title.uppercase(), style = MaterialTheme.typography.titleMedium, color = Px.Ink, modifier = Modifier.weight(1f))
            when {
                granted -> PixelTag("Allowed", Px.Ink, PxIcon.Check)
                required -> PixelTag("Needed", Px.Accent, PxIcon.Alert)
                else -> PixelTag("Optional", Px.Dim)
            }
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Px.Dim)
        if (!granted) PixelButton(action, onClick, primary = required)
    }
}

@Composable
private fun AccessPage(refresh: Int, changed: () -> Unit) {
    val context = LocalContext.current
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { changed() }
    val files = remember(refresh) { Engine.hasAllFilesAccess() }
    val notifications = remember(refresh) {
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val battery = remember(refresh) {
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    }
    val app = Uri.parse("package:${context.packageName}")

    AccessCard(
        PxIcon.Folder, "Files", "Lets PixelRelay reach the folders where your emulators keep saves.",
        files, required = true, action = "Allow file access",
    ) { context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, app)) }
    AccessCard(
        PxIcon.Bell, "Notifications", "A quiet note when a save needs your decision.",
        notifications, required = false, action = "Allow notifications",
    ) { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }
    AccessCard(
        PxIcon.Battery, "Background", "Keeps sync running while the screen is off.",
        battery, required = false, action = "Allow background running",
    ) { context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app)) }
    AccessCard(
        PxIcon.Search, "Game in progress", "Lets PixelRelay see when an emulator is on screen, so it never changes a save under a running game.",
        remember(refresh) { Foreground.allowed(context) }, required = false, action = "Allow usage access",
    ) { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
    AccessCard(
        PxIcon.Check, "Sync pill", "A small note at the top of the screen for two seconds when a save has synced. Without it you get a plain Android message.",
        remember(refresh) { Feedback.canShowPill(context) }, required = false, action = "Allow display over apps",
    ) { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app)) }
}

/** One tile per emulator found on the device, each saying plainly whether its saves can be synced. */
@Composable
private fun EmulatorsPage(engine: Engine, refresh: Int, changed: () -> Unit) {
    val context = LocalContext.current
    val store = engine.store
    val installed = remember(refresh) { Emulators.installed(context) }
    val canRead = remember(refresh) { Engine.hasAllFilesAccess() }
    if (!canRead) {
        Text("Allow file access on the previous page first.", color = Px.Accent, style = MaterialTheme.typography.bodyMedium)
        return
    }
    RetroArchTile(engine, installed.firstOrNull { it.emulator.id == Engine.RETROARCH }, refresh, changed)
    for (found in installed.filter { it.emulator.id != Engine.RETROARCH }) {
        val protected = found.emulator.support == Support.PROTECTED
        EmulatorTile(found, found.label, found.emulator.systems, { PixelTag(if (found.emulator.id in Engine.CARD_EMULATORS) "Needs pairing" else if (protected) "Protected" else "Not yet", Px.Dim) }, Modifier.fillMaxWidth()) {
            Text(
                if (found.emulator.id in Engine.CARD_EMULATORS) "Found. Its memory card is in a folder Android hides from other apps. After setup, a one-time pairing from the home screen lets PixelRelay sync it."
                else if (protected) "Found. It keeps its saves in a folder Android hides from other apps. This version does not sync them yet."
                else "Found. This version does not sync its saves yet.",
                style = MaterialTheme.typography.bodySmall, color = Px.Dim,
            )
        }
    }
    if (installed.none { it.emulator.id != Engine.RETROARCH }) {
        Text("No other emulators this app knows were found.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
    }
}

@Composable
private fun RetroArchTile(engine: Engine, found: InstalledEmulator?, refresh: Int, changed: () -> Unit) {
    val store = engine.store
    val chosen = remember(refresh) { store.savesFolder }
    var detected by remember { mutableStateOf<File?>(null) }
    var detectedCount by remember { mutableIntStateOf(0) }
    var looked by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    fun choose(path: String) {
        if (SaveScanner.scan(File(path)).saves.isEmpty()) {
            message = "No RetroArch saves were found in $path."
        } else {
            store.savesFolder = path
            message = null
            changed()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) Emulators.pathOf(uri)?.let(::choose) ?: run { message = "That folder cannot be reached as an ordinary folder." }
    }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            detected = Folders.detect()
            detectedCount = detected?.let { SaveScanner.scan(it).saves.size } ?: 0
        }
        looked = true
    }

    val name = found?.label ?: "RetroArch"
    val tag: @Composable () -> Unit = {
        when {
            chosen != null -> PixelTag("Ready", Px.Ink, PxIcon.Check)
            !looked -> PixelTag("Looking", Px.Dim)
            else -> PixelTag("Confirm", Px.Accent, PxIcon.Alert)
        }
    }
    EmulatorTile(found, name, if (found == null) "Not installed, but saves may still be here" else "Many systems", tag, Modifier.fillMaxWidth()) {
        val folder = detected
        when {
            chosen != null -> {
                val count = remember(chosen) { SaveScanner.scan(File(chosen)).saves.size }
                Text(chosen, style = TechText, color = Px.Ink)
                Text("$count saves found here.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                PixelButton("Change folder", { store.savesFolder = null; changed() }, primary = false, icon = PxIcon.Folder)
            }
            !looked -> Text("Looking for saves…", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
            else -> {
                if (folder != null) {
                    Text(folder.path, style = TechText, color = Px.Ink)
                    Text("$detectedCount saves found here.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                } else {
                    Text("No RetroArch saves were found in the usual places. Pick the folder where it keeps them.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (folder != null) PixelButton("Use this folder", { choose(folder.path) }, icon = PxIcon.Check)
                    PixelButton("Pick folder", { picker.launch(null) }, primary = folder == null, icon = PxIcon.Folder)
                    PixelButton(if (typing) "Hide" else "Type path", { typing = !typing }, primary = false)
                }
                if (typing) {
                    OutlinedTextField(
                        typed, { typed = it },
                        placeholder = { Text("/storage/…/saves") },
                        singleLine = true, shape = RectangleShape, textStyle = TechText,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    PixelButton("Use typed folder", { choose(typed.trim()) }, primary = false)
                }
            }
        }
        message?.let { Text(it, color = Px.Bad, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, tech: Boolean = false) {
    PixelCard(Modifier.fillMaxWidth()) {
        Text(label.uppercase(), style = MaterialTheme.typography.bodySmall, color = Px.Dim)
        Text(value, style = if (tech) TechText else MaterialTheme.typography.bodyMedium, color = Px.Ink)
    }
}

@Composable
private fun DonePage(engine: Engine, refresh: Int) {
    val context = LocalContext.current
    val store = engine.store
    val folder = remember(refresh) { store.savesFolder }
    val count = remember(folder) { folder?.let { SaveScanner.scan(File(it)).saves.size } ?: 0 }
    val notifications = remember(refresh) {
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    SummaryRow("Server", store.serverUrl.orEmpty(), tech = true)
    SummaryRow("RetroArch saves ($count)", folder.orEmpty(), tech = true)
    SummaryRow(
        "Sync",
        if (notifications) "Automatic, in the background. A quiet note appears only when a save needs you."
        else "Automatic, in the background. Notifications are off, so open the app to see a save that needs you.",
    )
    Spacer(Modifier.height(4.dp))
}
