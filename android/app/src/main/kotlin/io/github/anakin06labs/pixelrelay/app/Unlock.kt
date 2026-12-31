package io.github.anakin06labs.pixelrelay.app

import androidx.compose.ui.text.font.FontWeight
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Whether the handheld is on no network: its Wi-Fi is off, and nothing else, as a cable, is there in its place. */
fun offline(context: Context): Boolean = !wifiOn(context) && runCatching { context.applicationContext.getSystemService(android.net.ConnectivityManager::class.java).activeNetwork == null }.getOrDefault(false)

/** Whether the handheld's Wi-Fi is on: Wireless debugging cannot be switched on without it. */
/** Whether the handheld is on a Wi-Fi network at this moment, whatever else it is connected by. */
@Suppress("DEPRECATION")
internal fun onWifi(context: Context): Boolean = runCatching { context.getSystemService(android.net.ConnectivityManager::class.java).run { allNetworks.any { getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true } } }.getOrDefault(true)

fun wifiOn(context: Context): Boolean = runCatching { context.applicationContext.getSystemService(WifiManager::class.java).isWifiEnabled }.getOrDefault(true)

/**
 * The Unlock page (PR-SETUP-2): done once, for every emulator that keeps its saves in its own app storage. Four numbered
 * rows, each ticked as Android reports it, with the highlight on the step to do next. The last is the pairing,
 * whole: it opens Android's page, and the code shown there is typed in the app's notification. Under the rows the page
 * says everything the app uses Unlock for. It lists no emulator, and it does not leave by itself: when every row is
 * ticked, "Done" stands in the place of Back, and B does the same.
 */
@Composable
fun UnlockPage(engine: Engine, back: () -> Unit) {
    val context = LocalContext.current
    val stage by PairingService.stage.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1_000); tick++ } }
    // The code is typed into a notification, because Android's code dialog closes when another app is opened.
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        tick++
        // Refused before: Android no longer asks, so the app's own notification settings are opened.
        if (!granted) runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
    }
    val rows = remember(tick, stage) {
        UnlockRows.rows(
            unlocked = ProtectedAccess.paired(context),
            developer = ProtectedAccess.developerOptionsOn(context),
            wireless = ProtectedAccess.wirelessDebuggingOn(context),
            wifi = wifiOn(context),
            notifications = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
            said = (stage as? PairingService.Stage.CodeNeeded)?.said,
        )
    }
    // Android's own page is opened at the line to press, lit up, so nothing has to be looked for.
    val wireless = { runCatching { context.startActivity(settingsAt(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "toggle_adb_wireless")) }; Unit }
    val press: (Int) -> Unit = { number ->
        when (number) {
            1 -> { runCatching { context.startActivity(settingsAt(Settings.ACTION_DEVICE_INFO_SETTINGS, "build_number")) } }
            2 -> askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
            // The wait for the pairing code begins with this press, and Android's page opens: the code is typed in the notification.
            // Who goes on from there to the code finds the notification waiting for it already.
            3 -> { if (rows[1].ticked) PairingService.start(context); wireless() }
            4 -> { PairingService.start(context); wireless() }
        }
    }
    val done = UnlockRows.done(rows)
    val next = UnlockRows.highlight(rows)
    SetupPage(UnlockRows.disko(rows), Prop.PADLOCK, UnlockRows.HEADING, UnlockRows.LINE, null, back.takeIf { !done }, UnlockRows.MAIN.takeIf { done }, if (done) Unit else null, back) {
        // The rows are low, so that what Unlock is used for stands under them in full. A step's words stand under its name: beside it a sentence has no room.
        for (row in rows) SetupRow(
            null, row.name, row.line, low = true, under = true, lineInk = if (row.wrong) Px.Need else Px.Dim,
            lead = { if (row.ticked) SignMark(Sign.SYNCED, 22.5.dp) else NumberMark(row.number.toString()) },
            button = row.button, focus = if (next == row.number) row.number else null,
            onClick = if (row.button != null) ({ press(row.number) }) else null,
        )
        // Everything the app uses Unlock for. Nothing in it can be pressed, and the highlight never stands on it.
        Column(Modifier.fillMaxWidth().pixelPanel(Px.PanelLow, shadow = false, corner = Look.RowCorner).padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Text(UnlockRows.USES, color = Px.Dim, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            for (use in UnlockRows.USED_FOR) Text(use, color = Px.Ink, fontFamily = AppFont, fontSize = 12.5.sp, lineHeight = 16.sp)
        }
    }
}
