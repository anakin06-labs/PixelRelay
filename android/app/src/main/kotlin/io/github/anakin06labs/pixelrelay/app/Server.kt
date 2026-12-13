package io.github.anakin06labs.pixelrelay.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anakin06labs.pixelrelay.core.PairingStart
import io.github.anakin06labs.pixelrelay.core.PairingStatus
import io.github.anakin06labs.pixelrelay.core.RommClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Connecting to a RomM server: it looks for one on the network, falls back to a typed address, then
 * shows the code to approve on the server. The app never sees the server password.
 */
@Composable
fun ConnectPanel(engine: Engine, fixedUrl: String? = null, connected: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var searching by remember { mutableStateOf(true) }
    var found by remember { mutableStateOf<List<FoundServer>>(emptyList()) }
    var typing by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("http://") }
    var pairing by remember { mutableStateOf<PairingStart?>(null) }
    var chosen by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun search() {
        searching = true
        message = null
        scope.launch {
            found = withContext(Dispatchers.IO) { Discovery.find() }
            searching = false
            if (found.isEmpty()) typing = true
        }
    }
    fun connect(url: String) {
        val clean = url.trim().trimEnd('/')
        busy = true
        message = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val version = Discovery.probe(clean) ?: return@withContext "No RomM server answered at that address."
                if (Discovery.tooOld(version)) return@withContext "That server runs RomM $version. PixelRelay needs RomM 5.5 or newer."
                runCatching { RommClient(clean).startPairing(Engine.deviceIdentifier(context), android.os.Build.MODEL, Engine.appVersion(context)) }
                    .fold({ it }, { "The server did not start pairing: ${it.message}" })
            }
            busy = false
            if (result is PairingStart) { chosen = clean; pairing = result } else message = result as String
        }
    }

    LaunchedEffect(Unit) { if (fixedUrl == null) search() else { searching = false; connect(fixedUrl) } }

    val current = pairing
    if (current != null) {
        PixelCard(Modifier.fillMaxWidth()) {
            Text("APPROVE IN ROMM", style = MaterialTheme.typography.titleMedium, color = Px.Ink)
            Text(current.userCode, color = Px.Accent, fontFamily = ArcadeFont, fontSize = 28.sp, letterSpacing = 2.sp)
            Text("Open this where you are signed in to RomM, check the code, approve:", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
            Text(current.approvalUrl, style = TechText, color = Px.Ink)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PixelButton("Open here", { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(current.approvalUrl))) } }, primary = false)
                PixelButton("Cancel", { pairing = null }, primary = false)
                Text("Waiting…", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
            }
        }
        LaunchedEffect(current.deviceCode) {
            var wait = current.pollEverySeconds
            while (true) {
                delay(wait * 1000)
                val status = try {
                    withContext(Dispatchers.IO) { RommClient(chosen).pollPairing(current.deviceCode) }
                } catch (error: Exception) {
                    message = "Lost contact with the server."
                    continue
                }
                when (status) {
                    PairingStatus.Pending -> Unit
                    PairingStatus.SlowDown -> wait += 5
                    PairingStatus.Denied -> { message = "The request was refused on the server."; pairing = null; break }
                    PairingStatus.Expired -> { message = "The code ran out. Try again."; pairing = null; break }
                    is PairingStatus.Approved -> {
                        withContext(Dispatchers.IO) { engine.connect(chosen, status.token, status.deviceId, status.scopes) }
                        pairing = null
                        connected()
                        break
                    }
                }
            }
        }
    } else if (fixedUrl != null) {
        if (!busy && message != null) PixelButton("Try again", { connect(fixedUrl) }, primary = false)
    } else {
        PixelCard(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PixelIcon(PxIcon.Wifi, 20.dp, Px.Accent)
                Text(
                    when {
                        searching -> "LOOKING FOR ROMM… (ABOUT 10 S)"
                        found.isEmpty() -> "NO ROMM FOUND NEARBY"
                        else -> "FOUND ON YOUR NETWORK"
                    },
                    style = MaterialTheme.typography.titleMedium, color = Px.Ink, modifier = Modifier.weight(1f),
                )
                if (!searching) PixelButton("Look again", { search() }, primary = false)
            }
            for (server in found) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(server.url, style = TechText, color = Px.Ink)
                        Text("RomM ${server.version}", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                    }
                    PixelButton("Connect", { connect(server.url) }, enabled = !busy, icon = PxIcon.Server)
                }
            }
            if (!searching && found.isEmpty()) {
                Text("It may be on another part of your network. Type its address.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
            }
        }
        if (typing) {
            PixelField(address, { address = it }, "http://192.168.1.20:8080", Modifier.fillMaxWidth(), address = true) { if (address.length > 8) connect(address) }
            PixelButton("Connect", { connect(address) }, enabled = !busy && address.length > 8, icon = PxIcon.Server)
        } else {
            PixelButton("Type an address", { typing = true }, primary = false)
        }
    }
    if (busy) Text("Contacting the server…", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
    message?.let { Text(it, color = Px.Bad, style = MaterialTheme.typography.bodyMedium) }
}

/** How to get a RomM server, for someone who has none: what it is, then four steps done on a computer. */
@Composable
fun RomMGuide() {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    PixelCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("NO ROMM YET?", style = MaterialTheme.typography.titleMedium, color = Px.Ink)
                Text("Free software for a PC or NAS at home. About 15 minutes.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
            }
            PixelButton(if (open) "Hide" else "Set up RomM", { open = !open }, primary = false)
        }
        if (open) {
            for ((number, line) in listOf(
                "1" to "On a computer that stays on, install Docker Desktop.",
                "2" to "Open docs.romm.app and copy its quick start file. Set a password in it.",
                "3" to "Start it, open http://<that computer>:8080 in a browser, make your account.",
                "4" to "Back here, press Look again. Games on this device can then be sent to it.",
            )) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(number, color = Px.Accent, style = TechText)
                    Text(line, style = MaterialTheme.typography.bodySmall, color = Px.Ink, modifier = Modifier.weight(1f))
                }
            }
            Text("docs.romm.app", style = TechText, color = Px.Ink)
            PixelButton("Open the guide here", { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://docs.romm.app"))) } }, primary = false)
        }
    }
}
