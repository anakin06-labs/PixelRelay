package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.sp
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Runs engine work off the screen's thread. */
fun CoroutineScope.background(work: () -> Unit) = launch(Dispatchers.IO) { work() }

fun timeText(millis: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

@Composable
private fun StatTile(icon: PxIcon, value: Int, label: String, color: Color, modifier: Modifier, inline: Boolean = false) {
    PixelCard(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(icon, if (inline) 22.dp else 26.dp, color)
            Text(value.toString(), fontFamily = ArcadeFont, fontSize = if (inline) 20.sp else 26.sp, color = color)
            if (inline) Text(label.uppercase(), style = MaterialTheme.typography.bodySmall, color = Px.Dim)
        }
        if (!inline) Text(label.uppercase(), style = MaterialTheme.typography.bodySmall, color = Px.Dim)
    }
}

/** A save that is waiting for the user, with the choices that fit what happened to it. */
@Composable
fun AttentionCard(engine: Engine, status: GameStatus, busy: Boolean) {
    val scope = rememberCoroutineScope()
    var confirmDelete by remember(status.key) { mutableStateOf(false) }
    val key = status.key
    PixelCard(Modifier.fillMaxWidth(), fill = Px.PanelHi) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(PxIcon.Alert, 20.dp, Px.Accent)
            Text(status.title, style = MaterialTheme.typography.titleMedium, color = Px.Ink, modifier = Modifier.weight(1f))
            PixelTag(
                when (status.state) {
                    GameState.HELD -> "Held"
                    GameState.CONFLICT -> "Two versions"
                    else -> "Missing"
                },
                Px.Accent,
            )
        }
        Text(status.detail, color = Px.Ink, style = MaterialTheme.typography.bodyMedium)
        Text(
            when (status.state) {
                GameState.HELD -> "Nothing has been sent. Other games keep syncing."
                GameState.CONFLICT -> "Both versions are kept whichever you choose. Other games keep syncing."
                else -> "Nothing has been deleted or restored. Other games keep syncing."
            },
            color = Px.Dim, style = MaterialTheme.typography.bodySmall,
        )
        val onCard = status.platform == "ps2"
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onCard) {
                // Games on a shared memory card: the server's copy is put back by the server, into the card.
                when (status.state) {
                    GameState.HELD -> {
                        PixelButton("Put the server's save back", { scope.background { engine.decideCard { runner, card -> runner.takeServers(key, card) } } }, enabled = !busy, icon = PxIcon.Left)
                        PixelButton("Send this one", { scope.background { engine.decideCard { runner, card -> runner.sendMine(key, card) } } }, enabled = !busy, primary = false, icon = PxIcon.Upload)
                        PixelButton("Leave both as they are", { scope.background { engine.decideCard { runner, _ -> runner.keepEarlier(key); null }; engine.sync() } }, enabled = !busy, primary = false)
                    }
                    GameState.CONFLICT -> {
                        PixelButton("Keep this device's", { scope.background { engine.decideCard { runner, card -> runner.sendMine(key, card) } } }, enabled = !busy, icon = PxIcon.Upload)
                        PixelButton("Use the server's", { scope.background { engine.decideCard { runner, card -> runner.takeServers(key, card) } } }, enabled = !busy, primary = false, icon = PxIcon.Server)
                    }
                    else -> {
                        PixelButton("Bring it back", { scope.background { engine.decideCard { runner, card -> runner.takeServers(key, card) } } }, enabled = !busy, icon = PxIcon.Server)
                        PixelButton("Leave it off this device", { scope.background { engine.decideCard { runner, _ -> runner.leaveOff(key); null }; engine.sync() } }, enabled = !busy, primary = false)
                    }
                }
            } else when (status.state) {
                GameState.HELD -> {
                    PixelButton("Put the earlier save back", { scope.background { engine.decide { runner, root -> runner.restoreEarlier(key, root) } } }, enabled = !busy, icon = PxIcon.Left)
                    PixelButton("Send this one", { scope.background { engine.decide { runner, root -> runner.sendHeld(key, root) } } }, enabled = !busy, primary = false, icon = PxIcon.Upload)
                    PixelButton("Leave both as they are", { scope.background { engine.decide { runner, _ -> runner.keepEarlier(key); null }; engine.sync() } }, enabled = !busy, primary = false)
                }
                GameState.CONFLICT -> {
                    PixelButton("Keep this device's", { scope.background { engine.decide { runner, root -> runner.keepMine(key, root) } } }, enabled = !busy, icon = PxIcon.Upload)
                    PixelButton("Use the server's", { scope.background { engine.decide { runner, root -> runner.takeTheirs(key, root) } } }, enabled = !busy, primary = false, icon = PxIcon.Server)
                }
                else -> {
                    PixelButton("Bring it back", { scope.background { engine.decide { runner, root -> runner.bringBack(key, root) } } }, enabled = !busy, icon = PxIcon.Server)
                    PixelButton("Leave it off this device", { scope.background { engine.decide { runner, _ -> runner.leaveOff(key); null }; engine.sync() } }, enabled = !busy, primary = false)
                    PixelButton(
                        if (confirmDelete) "Tap again: delete for good" else "Delete everywhere",
                        {
                            if (!confirmDelete) confirmDelete = true
                            else scope.background { engine.decide { runner, _ -> runner.deleteEverywhere(key) } }
                        },
                        enabled = !busy, primary = false,
                    )
                }
            }
        }
    }
}

/** The everyday screen: how things stand, anything that needs the user, and the emulators with their pause switches. */
@Composable
fun HomeScreen(engine: Engine, open: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by engine.snapshot.collectAsState()
    val store = engine.store
    var pausedAll by remember { mutableStateOf(store.pausedAll) }
    var pausedRetroArch by remember { mutableStateOf(store.paused(Engine.RETROARCH)) }
    val installed = remember { Emulators.installed(context) }

    LaunchedEffect(Unit) { SyncService.ensureRunning(context) }

    val inSync = snapshot.count(GameState.IN_SYNC, GameState.SENT, GameState.RECEIVED)
    val synced = setOf(GameState.IN_SYNC, GameState.SENT, GameState.RECEIVED)
    val cardStatuses = snapshot.statuses.filter { it.platform == "ps2" }
    val fileSynced = snapshot.statuses.count { it.platform != "ps2" && it.state in synced }
    val paired = remember(snapshot) { ProtectedAccess.paired(context) }
    val noGame = snapshot.count(GameState.NO_GAME)
    val waiting = snapshot.needUser

    FitToScreen { wide -> Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val status: @Composable () -> Unit = {
            Text(
                when {
                    snapshot.running -> "Syncing…"
                    pausedAll -> "Paused on this device"
                    snapshot.lastRunMillis == 0L -> "Not synced yet"
                    else -> "Last synced " + timeText(snapshot.lastRunMillis)
                },
                style = MaterialTheme.typography.bodyMedium, color = if (pausedAll) Px.Accent else Px.Dim,
            )
        }
        val syncNow = { scope.background { engine.sync() }; Unit }
        val pauseSwitch: @Composable () -> Unit = {
            PixelSwitch(!pausedAll, { on ->
                pausedAll = !on
                store.pausedAll = !on
                engine.activity.add(if (on) "Sync resumed on this device." else "Sync paused on this device.")
                scope.background { engine.sync() }
            }, onLabel = "SYNC ON", offLabel = "PAUSED")
        }
        val bar = Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel).padding(14.dp)
        if (wide) {
            Row(bar, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                PixelLogo(52.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("PIXELRELAY", fontFamily = ArcadeFont, fontSize = 18.sp, color = Px.Ink)
                    status()
                }
                pauseSwitch()
                PixelButton("Sync now", syncNow, enabled = !snapshot.running, icon = PxIcon.Upload)
            }
        } else {
            Column(bar, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    PixelLogo(44.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("PIXELRELAY", fontFamily = ArcadeFont, fontSize = 16.sp, color = Px.Ink)
                        status()
                    }
                    pauseSwitch()
                }
                PixelButton("Sync now", syncNow, Modifier.fillMaxWidth(), enabled = !snapshot.running, icon = PxIcon.Upload)
            }
        }

        snapshot.problem?.let {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PixelIcon(PxIcon.Alert, 18.dp, Px.Accent)
                Text(it, color = Px.Accent, style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (waiting.isNotEmpty()) {
            Text("NEEDS YOU", style = MaterialTheme.typography.titleMedium, color = Px.Accent)
            for (item in waiting) AttentionCard(engine, item, snapshot.running)
        }

        if (wide) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(PxIcon.Check, inSync, "In sync", Px.Ink, Modifier.weight(1f))
                StatTile(PxIcon.Alert, waiting.size, "Need you", if (waiting.isEmpty()) Px.Dim else Px.Accent, Modifier.weight(1f))
                StatTile(PxIcon.Question, noGame, "No game on server", Px.Dim, Modifier.weight(1f))
            }
        } else {
            StatTile(PxIcon.Check, inSync, "In sync", Px.Ink, Modifier.fillMaxWidth(), inline = true)
            StatTile(PxIcon.Alert, waiting.size, "Need you", if (waiting.isEmpty()) Px.Dim else Px.Accent, Modifier.fillMaxWidth(), inline = true)
            StatTile(PxIcon.Question, noGame, "No game on server", Px.Dim, Modifier.fillMaxWidth(), inline = true)
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PixelButton("Games", { open("games") }, primary = false, icon = PxIcon.Search)
            PixelButton("Activity", { open("activity") }, primary = false, icon = PxIcon.Bell)
            PixelButton("Settings", { open("settings") }, primary = false, icon = PxIcon.Gear)
        }

        Text("EMULATORS", style = MaterialTheme.typography.titleMedium, color = Px.Ink)
        val retroArch = installed.firstOrNull { it.emulator.id == Engine.RETROARCH }
        EmulatorTile(
            retroArch, retroArch?.label ?: "RetroArch", "Many systems",
            {
                PixelSwitch(!pausedRetroArch, { on ->
                    pausedRetroArch = !on
                    store.setPaused(Engine.RETROARCH, !on)
                    engine.activity.add(if (on) "RetroArch sync resumed." else "RetroArch sync paused.")
                    scope.background { engine.sync() }
                }, onLabel = "SYNC ON", offLabel = "PAUSED")
            },
            Modifier.fillMaxWidth(),
        ) {
            Text(store.savesFolder.orEmpty(), style = TechText, color = Px.Ink)
            Text(
                if (pausedRetroArch || pausedAll) "Paused. Changes are still recorded on this device, and nothing is sent or fetched."
                else "$fileSynced saves in sync" + (if (noGame > 0) ", $noGame with no game on the server" else "") + ".",
                style = MaterialTheme.typography.bodySmall, color = if (pausedRetroArch || pausedAll) Px.Accent else Px.Dim,
            )
        }
        for (found in installed.filter { it.emulator.id != Engine.RETROARCH }) {
            val id = found.emulator.id
            if (id in Engine.CARD_EMULATORS) {
                var pausedHere by remember(id) { mutableStateOf(store.paused(id)) }
                EmulatorTile(
                    found, found.label, found.emulator.systems,
                    {
                        if (paired) PixelSwitch(!pausedHere, { on ->
                            pausedHere = !on
                            store.setPaused(id, !on)
                            engine.activity.add(if (on) "${found.label} sync resumed." else "${found.label} sync paused.")
                            scope.background { engine.sync() }
                        }, onLabel = "SYNC ON", offLabel = "PAUSED")
                        else PixelTag("Pair to sync", Px.Accent, PxIcon.Key)
                    },
                    Modifier.fillMaxWidth(),
                ) {
                    if (!paired) {
                        Text("Its memory card is in a folder Android hides from other apps. A one-time pairing lets PixelRelay sync it.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                        PixelButton("Set up protected saves", { open("pairing") }, icon = PxIcon.Key)
                    } else {
                        cardStatuses.firstOrNull()?.path?.let { Text(it, style = TechText, color = Px.Ink) }
                        Text(
                            when {
                                pausedHere || pausedAll -> "Paused. Nothing is sent or fetched."
                                cardStatuses.isEmpty() -> "Memory card saves sync for games that are in your RomM library. None found yet."
                                else -> "${cardStatuses.count { it.state in synced }} of ${cardStatuses.size} games on the memory card in sync. Save states are not synced."
                            },
                            style = MaterialTheme.typography.bodySmall, color = if (pausedHere || pausedAll) Px.Accent else Px.Dim,
                        )
                        PixelButton("Protected saves", { open("pairing") }, primary = false, icon = PxIcon.Key)
                    }
                }
            } else {
                val protected = found.emulator.support == Support.PROTECTED
                EmulatorTile(found, found.label, found.emulator.systems, { PixelTag(if (protected) "Protected" else "Not yet", Px.Dim) }, Modifier.fillMaxWidth()) {
                    Text(
                        if (protected) "Its saves are in a folder Android hides from other apps. Not synced in this version."
                        else "Not synced in this version.",
                        style = MaterialTheme.typography.bodySmall, color = Px.Dim,
                    )
                }
            }
        }
    } }
}
