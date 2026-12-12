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
import io.github.anakin06labs.pixelrelay.core.LocalSave
import io.github.anakin06labs.pixelrelay.core.MatchResult
import io.github.anakin06labs.pixelrelay.core.SaveScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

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

/** The everyday screen: one status bar, three counts, and anything that needs a decision. */
@Composable
fun HomeScreen(engine: Engine, refresh: Int, changed: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = engine.store
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<List<Pair<LocalSave, MatchResult>>?>(null) }
    val held = remember(refresh, busy) { engine.ledger.held() }
    val counts = remember(refresh, busy) { store.lastCounts }

    LaunchedEffect(Unit) { BackupWorker.schedule(context) }

    val backUp = {
        busy = true
        message = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { engine.backUp() }
            } catch (error: Exception) {
                message = "Backup failed: ${error.message}"
            }
            busy = false
            changed()
        }
        Unit
    }

    FitToScreen { wide -> Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val status: @Composable () -> Unit = {
            val last = store.lastRunMillis
            Text(
                when {
                    busy -> "Backing up…"
                    last == 0L -> "No backup has run yet"
                    else -> "Last backup " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(last))
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Px.Dim,
            )
        }
        val bar = Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel).padding(14.dp)
        if (wide) {
            Row(bar, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                PixelLogo(52.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("PIXELRELAY", fontFamily = ArcadeFont, fontSize = 18.sp, color = Px.Ink)
                    status()
                }
                PixelButton("Back up now", backUp, enabled = !busy, icon = PxIcon.Upload)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(PxIcon.Check, counts[0], "Safe on server", Px.Ink, Modifier.weight(1f))
                StatTile(PxIcon.Alert, held.size, "Need your decision", if (held.isEmpty()) Px.Dim else Px.Accent, Modifier.weight(1f))
                StatTile(PxIcon.Question, counts[2], "No game on server", Px.Dim, Modifier.weight(1f))
            }
        } else {
            // Portrait: the button drops under the title and the three counts stack.
            Column(bar, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    PixelLogo(44.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("PIXELRELAY", fontFamily = ArcadeFont, fontSize = 16.sp, color = Px.Ink)
                        status()
                    }
                }
                PixelButton("Back up now", backUp, Modifier.fillMaxWidth(), enabled = !busy, icon = PxIcon.Upload)
            }
            StatTile(PxIcon.Check, counts[0], "Safe on server", Px.Ink, Modifier.fillMaxWidth(), inline = true)
            StatTile(PxIcon.Alert, held.size, "Need your decision", if (held.isEmpty()) Px.Dim else Px.Accent, Modifier.fillMaxWidth(), inline = true)
            StatTile(PxIcon.Question, counts[2], "No game on server", Px.Dim, Modifier.fillMaxWidth(), inline = true)
        }
        if (counts[3] > 0) {
            Text("${counts[3]} saves could not be sent last time. They will be tried again.", color = Px.Bad, style = MaterialTheme.typography.bodyMedium)
        }
        message?.let { Text(it, color = Px.Bad, style = MaterialTheme.typography.bodyMedium) }

        if (held.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PixelIcon(PxIcon.Alert, 18.dp, Px.Accent)
                Text("NEEDS YOUR DECISION", style = MaterialTheme.typography.titleMedium, color = Px.Accent)
            }
            val saves = remember(refresh, busy) {
                SaveScanner.scan(File(requireNotNull(store.savesFolder))).saves.associateBy { it.relativePath }
            }
            for ((key, change) in held) {
                val save = saves[key] ?: continue
                val record = engine.ledger.record(key)
                val previousSize = record?.versions?.firstOrNull { it.hash == record.uploadedHash }?.sizeBytes
                val newSize = record?.versions?.firstOrNull { it.hash == change.hash }?.sizeBytes
                PixelCard(Modifier.fillMaxWidth(), fill = Px.PanelHi) {
                    Text(save.stem, style = MaterialTheme.typography.titleMedium, color = Px.Ink)
                    Text("Held because ${change.reasons.joinToString("; ")}.", color = Px.Ink, style = MaterialTheme.typography.bodyMedium)
                    Text("Backed-up save: ${previousSize ?: "none"} bytes. This save: ${newSize ?: "?"} bytes.", color = Px.Dim, style = MaterialTheme.typography.bodyMedium)
                    Text("Nothing on this device changes either way.", color = Px.Dim, style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PixelButton("Back it up anyway", {
                            busy = true
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) { engine.approve(save, change.hash) }
                                } catch (error: Exception) {
                                    message = "Could not back it up: ${error.message}"
                                }
                                busy = false
                                changed()
                            }
                        }, enabled = !busy)
                        PixelButton("Keep previous backup", { engine.decline(save, change.hash); changed() }, enabled = !busy, primary = false)
                    }
                }
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PixelButton("Check matches", icon = PxIcon.Search, primary = false, enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try {
                        preview = withContext(Dispatchers.IO) { engine.preview(engine.fetchRoms()) }
                    } catch (error: Exception) {
                        message = "Could not check: ${error.message}"
                    }
                    busy = false
                }
            })
            PixelButton("Setup", { store.setupDone = false; changed() }, primary = false, icon = PxIcon.Gear)
        }

        preview?.let { rows ->
            val matched = rows.count { it.second is MatchResult.Matched }
            PixelCard(Modifier.fillMaxWidth()) {
                Text("MATCHES", style = MaterialTheme.typography.titleMedium, color = Px.Ink)
                Text("$matched of ${rows.size} saves match a game on the server.", color = Px.Ink, style = MaterialTheme.typography.bodyMedium)
                for ((save, result) in rows.filter { it.second !is MatchResult.Matched }) {
                    val why = when (result) {
                        is MatchResult.Ambiguous -> result.reason
                        is MatchResult.Unmatched -> result.reason
                        is MatchResult.Matched -> ""
                    }
                    Text("${save.relativePath}: $why", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                }
            }
        }

        Text("${store.serverUrl}\n${store.savesFolder}", style = TechText, color = Px.Dim)
    } }
}
