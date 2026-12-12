package io.github.anakin06labs.pixelrelay.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus

/** A screen below the home screen: a back button, a title, then the content. */
@Composable
fun SubScreen(title: String, back: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    FitToScreen { _ ->
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                PixelButton("Back", back, primary = false, icon = PxIcon.Left)
                Text(title.uppercase(), style = MaterialTheme.typography.titleLarge, color = Px.Ink)
            }
            content()
        }
    }
}

private fun look(state: GameState): Triple<PxIcon, Color, String> = when (state) {
    GameState.IN_SYNC -> Triple(PxIcon.Check, Px.Ink, "In sync")
    GameState.SENT -> Triple(PxIcon.Upload, Px.Ink, "Sent")
    GameState.RECEIVED -> Triple(PxIcon.Server, Px.Ink, "Updated")
    GameState.WRITING -> Triple(PxIcon.Battery, Px.Dim, "Saving")
    GameState.WAITING_FOR_EMULATOR -> Triple(PxIcon.Alert, Px.AccentSoft, "Waiting")
    GameState.WAITING_FOR_SERVER -> Triple(PxIcon.Server, Px.AccentSoft, "Waiting")
    GameState.HELD -> Triple(PxIcon.Alert, Px.Accent, "Held")
    GameState.CONFLICT -> Triple(PxIcon.Alert, Px.Accent, "Two versions")
    GameState.GONE -> Triple(PxIcon.Alert, Px.Accent, "Missing")
    GameState.LEFT_OFF -> Triple(PxIcon.Key, Px.Dim, "Off here")
    GameState.PAUSED -> Triple(PxIcon.Battery, Px.AccentSoft, "Paused")
    GameState.EMPTY -> Triple(PxIcon.Folder, Px.Dim, "No save yet")
    GameState.NO_GAME -> Triple(PxIcon.Question, Px.Dim, "Not on server")
    GameState.OTHER_COPY -> Triple(PxIcon.Folder, Px.Dim, "Second copy")
    GameState.FAILED -> Triple(PxIcon.Alert, Px.Bad, "Problem")
}

/** Every save the app knows about, with a filter, each opening its own page. */
@Composable
fun GamesScreen(engine: Engine, back: () -> Unit, open: (String) -> Unit) {
    val snapshot by engine.snapshot.collectAsState()
    var filter by remember { mutableStateOf("all") }
    val shown = snapshot.statuses.filter {
        when (filter) {
            "need" -> it.needsUser
            "synced" -> it.state in setOf(GameState.IN_SYNC, GameState.SENT, GameState.RECEIVED)
            "nogame" -> it.state == GameState.NO_GAME
            else -> true
        }
    }.sortedWith(compareBy({ !it.needsUser }, { it.title.lowercase() }))

    SubScreen("Games", back) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((id, label) in listOf("all" to "All ${snapshot.statuses.size}", "synced" to "In sync", "need" to "Need you", "nogame" to "Not on server")) {
                PixelButton(label, { filter = id }, primary = filter == id)
            }
        }
        if (shown.isEmpty()) {
            Text(
                if (snapshot.statuses.isEmpty()) "Nothing yet. Saves appear here after the first sync." else "Nothing in this group.",
                color = Px.Dim, style = MaterialTheme.typography.bodyMedium,
            )
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.key }) { status ->
                val (icon, color, label) = look(status.state)
                val opens = status.state != GameState.NO_GAME && status.state != GameState.OTHER_COPY
                Row(
                    Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel)
                        .clickable(enabled = opens) { open("game:" + status.key) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    PixelIcon(icon, 20.dp, color)
                    Column(Modifier.weight(1f)) {
                        Text(status.title, style = MaterialTheme.typography.bodyMedium, color = Px.Ink)
                        Text(status.detail, style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                    }
                    status.platform?.let { PixelTag(it, Px.Dim) }
                    PixelTag(label, if (status.needsUser) Px.Accent else Px.Ink)
                }
            }
        }
    }
}

/** One game's save: where it stands, where the file is, and the versions kept on this device. */
@Composable
fun GameScreen(engine: Engine, key: String, back: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snapshot by engine.snapshot.collectAsState()
    val status: GameStatus? = snapshot.statuses.firstOrNull { it.key == key }
    val record = remember(snapshot) { engine.ledger.record(key) }
    SubScreen(status?.title ?: "Game", back) {
        if (status == null) {
            Text("This save is no longer listed.", color = Px.Dim)
            return@SubScreen
        }
        val versions = record?.versions.orEmpty().asReversed()
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                if (status.needsUser) {
                    AttentionCard(engine, status, snapshot.running)
                } else {
                    PixelCard(Modifier.fillMaxWidth()) {
                        val (icon, color, label) = look(status.state)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            PixelIcon(icon, 20.dp, color)
                            Text(label.uppercase(), style = MaterialTheme.typography.titleMedium, color = color)
                        }
                        Text(status.detail, style = MaterialTheme.typography.bodyMedium, color = Px.Ink)
                    }
                }
            }
            item {
                PixelCard(Modifier.fillMaxWidth()) {
                    Text("ON THIS DEVICE", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                    Text(status.path?.let { if (status.platform == "ps2") it else engine.store.savesFolder + "/" + it } ?: "Not on this device", style = TechText, color = Px.Ink)
                    val onCard = status.platform == "ps2"
                    if (status.state == GameState.LEFT_OFF) {
                        PixelButton(
                            "Sync this game here again",
                            {
                                scope.background {
                                    if (onCard) engine.decideCard { runner, _ -> runner.resume(key); null } else engine.decide { runner, _ -> runner.resume(key); null }
                                    engine.sync()
                                }
                            },
                            icon = PxIcon.Check,
                        )
                    } else if (!status.needsUser) {
                        PixelButton(
                            "Keep this game off this device",
                            {
                                scope.background {
                                    if (onCard) engine.decideCard { runner, _ -> runner.leaveOff(key); null } else engine.decide { runner, _ -> runner.leaveOff(key); null }
                                    engine.sync()
                                }
                            },
                            primary = false,
                        )
                    }
                }
            }
            if (status.platform == "ps2") {
                item {
                    Text(
                        "This game's saves are on a memory card shared with other games. Earlier versions are kept on the server, and one copy of the card as it was before PixelRelay last changed it is kept on this device.",
                        style = MaterialTheme.typography.bodySmall, color = Px.Dim,
                    )
                }
                return@LazyColumn
            }
            item { Text("VERSIONS KEPT ON THIS DEVICE", style = MaterialTheme.typography.titleMedium, color = Px.Ink) }
            if (versions.isEmpty()) item { Text("None yet.", color = Px.Dim, style = MaterialTheme.typography.bodyMedium) }
            items(versions, key = { it.hash }) { version ->
                PixelCard(Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("First seen " + timeText(version.seenAtMillis), style = MaterialTheme.typography.bodyMedium, color = Px.Ink)
                            Text("${version.sizeBytes} bytes", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                        }
                        if (version.hash == record?.uploadedHash) {
                            PixelTag("Current", Px.Ink, PxIcon.Check)
                        } else {
                            PixelButton(
                                "Put back",
                                { scope.background { engine.decide { runner, root -> runner.restoreVersion(key, version.hash, root) } } },
                                enabled = !snapshot.running, primary = false, icon = PxIcon.Left,
                            )
                        }
                    }
                }
            }
            item {
                Text(
                    "Putting a version back makes it this game's save on every device. The one it replaces is kept here first.",
                    style = MaterialTheme.typography.bodySmall, color = Px.Dim,
                )
            }
        }
    }
}

/** What the app has done, newest first, in plain words. */
@Composable
fun ActivityScreen(engine: Engine, back: () -> Unit) {
    val snapshot by engine.snapshot.collectAsState()
    val entries = remember(snapshot) { engine.activity.entries() }
    SubScreen("Activity", back) {
        if (entries.isEmpty()) Text("Nothing has happened yet.", color = Px.Dim, style = MaterialTheme.typography.bodyMedium)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(entries) { (at, message) ->
                Column(
                    Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp)
                        .pixelPanel(Px.Panel, shadow = false, borderWidth = 2.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(timeText(at), style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                    Text(message, style = MaterialTheme.typography.bodyMedium, color = Px.Ink)
                }
            }
        }
    }
}

@Composable
private fun SettingRow(label: String, value: String, tech: Boolean = false, action: (@Composable () -> Unit)? = null) {
    PixelCard(Modifier.fillMaxWidth()) {
        Text(label.uppercase(), style = MaterialTheme.typography.bodySmall, color = Px.Dim)
        Text(value, style = if (tech) TechText else MaterialTheme.typography.bodyMedium, color = Px.Ink)
        action?.invoke()
    }
}

@Composable
fun SettingsScreen(engine: Engine, back: () -> Unit, runSetup: () -> Unit) {
    val context = LocalContext.current
    val store = engine.store
    var confirmDisconnect by remember { mutableStateOf(false) }
    val app = Uri.parse("package:${context.packageName}")
    val notifications = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    SubScreen("Settings", back) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                SettingRow("Server", store.serverUrl.orEmpty(), tech = true) {
                    PixelButton(
                        if (confirmDisconnect) "Tap again to disconnect" else "Disconnect",
                        { if (confirmDisconnect) { engine.disconnect(); runSetup() } else confirmDisconnect = true },
                        primary = false,
                    )
                    Text(
                        "Disconnecting changes nothing on the server or in your saves. You pair again to reconnect.",
                        style = MaterialTheme.typography.bodySmall, color = Px.Dim,
                    )
                }
            }
            item {
                SettingRow("RetroArch saves", store.savesFolder.orEmpty(), tech = true) {
                    PixelButton("Run setup again", { store.setupDone = false; runSetup() }, primary = false, icon = PxIcon.Gear)
                }
            }
            item {
                SettingRow(
                    "Permissions",
                    listOf(
                        "Files: " + if (Engine.hasAllFilesAccess()) "allowed" else "NOT allowed, so nothing can sync",
                        "Notifications: " + if (notifications) "allowed" else "off, so a save that needs you is only seen in the app",
                        "Background: " + if (battery) "allowed" else "limited, so Android may pause sync",
                        "Game in progress: " + if (Foreground.allowed(context)) "allowed" else "off, so the app cannot tell when an emulator is on screen",
                    ).joinToString("\n"),
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PixelButton("App settings", { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)) }, primary = false)
                        PixelButton("Usage access", { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }, primary = false)
                    }
                }
            }
            item {
                SettingRow(
                    "How sync behaves",
                    "Saves are sent and fetched automatically. A save that looks wiped, restarted, changed on two devices, or gone is held for you. Up to 5 earlier versions of each save are kept on this device.",
                )
            }
            item {
                SettingRow(
                    "About",
                    "PixelRelay ${Engine.appVersion(context)}. MIT licence.\nTypefaces: Silkscreen, VT323 and Press Start 2P, under the SIL Open Font License.\nPixelRelay is independent and not affiliated with RomM or RetroArch.",
                )
            }
        }
    }
}
