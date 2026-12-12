package io.github.anakin06labs.pixelrelay.app

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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

@Composable
private fun StepCard(number: String, title: String, done: Boolean, text: String, action: (@Composable () -> Unit)? = null) {
    PixelCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(number, color = Px.Dim, fontFamily = ArcadeFont, style = TechText)
            Text(title.uppercase(), style = MaterialTheme.typography.titleMedium, color = Px.Ink, modifier = Modifier.weight(1f))
            if (done) PixelTag("Done", Px.Ink, PxIcon.Check) else PixelTag("To do", Px.Accent)
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = Px.Dim)
        if (!done) action?.invoke()
    }
}

/**
 * The one-time pairing for emulators that keep saves where other apps cannot reach. It says plainly
 * what the pairing allows before anything is switched on, then follows the user through Android's own
 * screens, ticking each step as Android reports it.
 */
@Composable
fun PairingScreen(engine: Engine, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stage by PairingService.stage.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    var confirmForget by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { delay(1_000); tick++ } }

    val paired = remember(tick, stage) { ProtectedAccess.paired(context) }
    val developer = remember(tick) { ProtectedAccess.developerOptionsOn(context) }
    val wireless = remember(tick) { ProtectedAccess.wirelessDebuggingOn(context) }
    val usb = remember(tick) { ProtectedAccess.usbDebuggingOn(context) }
    val emulators = remember { Emulators.installed(context).filter { it.emulator.id in Engine.CARD_EMULATORS } }
    val notYet = remember { Emulators.installed(context).filter { it.emulator.support == Support.PROTECTED && it.emulator.id !in Engine.CARD_EMULATORS } }

    SubScreen("Protected saves", back) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                PixelCard(Modifier.fillMaxWidth(), fill = Px.PanelHi) {
                    Text("WHAT THIS IS", style = MaterialTheme.typography.titleMedium, color = Px.Ink)
                    Text(
                        (if (emulators.isEmpty()) "A PlayStation 2 emulator keeps" else emulators.joinToString(" and ") { it.label } + (if (emulators.size == 1) " keeps" else " keep")) +
                            " its memory card in a folder Android hides from other apps. To sync it, PixelRelay pairs once with this device's own Wireless debugging, using a six-digit code. No cable or computer is involved.",
                        style = MaterialTheme.typography.bodyMedium, color = Px.Ink,
                    )
                    if (notYet.isNotEmpty()) {
                        Text(
                            "This version syncs PlayStation 2 memory cards. " + notYet.joinToString(" and ") { it.label } +
                                (if (notYet.size == 1) " also keeps" else " also keep") + " saves in a hidden folder, but " +
                                (if (notYet.size == 1) "is" else "are") + " not synced yet.",
                            style = MaterialTheme.typography.bodySmall, color = Px.Dim,
                        )
                    }
                    Text("WHAT IT ALLOWS", style = MaterialTheme.typography.titleMedium, color = Px.Accent)
                    Text(
                        "Pairing gives PixelRelay the reach a computer has over USB debugging. It uses that only to read and write emulator save folders. " +
                            "After each restart it needs Wi-Fi for a few seconds, then keeps a debugging port open on this device so saves can be reached without Wi-Fi. " +
                            "That port needs Android's \"USB debugging\" setting to stay on. A device that was never approved gets Android's \"Allow USB debugging?\" prompt, not access: tap Cancel on any prompt you did not expect, above all on public Wi-Fi.",
                        style = MaterialTheme.typography.bodySmall, color = Px.Dim,
                    )
                }
            }
            if (paired) {
                item {
                    PixelCard(Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            PixelIcon(PxIcon.Check, 22.dp, Px.Ink)
                            Text("PAIRED", style = MaterialTheme.typography.titleMedium, color = Px.Ink)
                        }
                        Text(
                            if (usb) "Protected saves sync like any others, with or without Wi-Fi once this device has been on Wi-Fi after a restart."
                            else "USB debugging is off, so protected saves are reached over Wireless debugging only, which needs Wi-Fi each time. Turn USB debugging on in Developer options to sync them without Wi-Fi.",
                            style = MaterialTheme.typography.bodyMedium, color = if (usb) Px.Ink else Px.Accent,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PixelButton("Sync now", { scope.background { engine.sync() } }, icon = PxIcon.Upload)
                            PixelButton(
                                if (confirmForget) "Tap again to unpair" else "Unpair",
                                {
                                    if (confirmForget) { ProtectedAccess.forget(context); engine.activity.add("Unpaired from protected emulator saves."); confirmForget = false; tick++ }
                                    else confirmForget = true
                                },
                                primary = false,
                            )
                        }
                        Text("To remove the pairing on Android's side too, delete \"PixelRelay\" under Paired devices in Wireless debugging.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                    }
                }
            } else {
                item {
                    StepCard("01", "Developer options", developer, "In Settings, open About and tap \"Build number\" seven times. Android then shows Developer options.") {
                        PixelButton("Open device info", { runCatching { context.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) } }, primary = false)
                    }
                }
                item {
                    StepCard("02", "Wireless debugging", wireless, "In Developer options, switch on Wireless debugging and allow it on this Wi-Fi network. This device must be on Wi-Fi.") {
                        PixelButton("Open Developer options", { runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) } }, primary = false)
                    }
                }
                item {
                    val waiting = stage == PairingService.Stage.WaitingForDialog || stage == PairingService.Stage.CodeNeeded || stage == PairingService.Stage.Working
                    StepCard(
                        "03", "Pair with the code", false,
                        when (val now = stage) {
                            PairingService.Stage.WaitingForDialog -> "Now open Wireless debugging and tap \"Pair device with pairing code\". Leave that dialog open. PixelRelay is watching for it."
                            PairingService.Stage.CodeNeeded -> "Android is showing the code. Pull down the notifications, find PixelRelay pairing, tap \"Enter code\" and type the six digits."
                            PairingService.Stage.Working -> "Pairing…"
                            is PairingService.Stage.Failed -> now.reason
                            else -> "Tap Start, then in Wireless debugging tap \"Pair device with pairing code\". Android's code only works while its dialog is open, so you type it into a PixelRelay notification, not here."
                        },
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!waiting) PixelButton("Start", { PairingService.start(context) }, enabled = developer && wireless, icon = PxIcon.Key)
                            else PixelButton("Cancel", { PairingService.cancel(context) }, primary = false)
                            PixelButton("Open Developer options", { runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) } }, primary = false)
                        }
                    }
                }
            }
        }
    }
}
