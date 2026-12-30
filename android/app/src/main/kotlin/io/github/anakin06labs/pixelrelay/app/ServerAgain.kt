package io.github.anakin06labs.pixelrelay.app

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * The server page as the app opens it by itself. A server that is known and no longer takes this device is not connected: the page
 * goes straight to the code that connects it again (PR-SETUP-5.5). Else it is the server step (PR-SETUP-5.4).
 */
@Composable
fun ServerRoute(engine: Engine, refresh: Int, back: () -> Unit, changed: () -> Unit) {
    val snapshot by engine.snapshot.collectAsState()
    // A code for the server that is known is still being approved, also when Android closed the app meanwhile.
    var again by remember { mutableStateOf(engine.standing == LookEnd.REFUSED || engine.store.paired && PendingCode.kept(engine.store)?.first == engine.store.serverUrl) }
    // Asked of the engine itself: what is drawn may be a moment behind an approval.
    LaunchedEffect(snapshot.standing) { if (engine.standing == LookEnd.REFUSED) again = true }
    if (again) ServerAgainPage(engine, back) { again = false; changed() } else SetupServerPage(engine, refresh, back, changed)
}

/** The code for the server that is known, asked for as the page opens, in the rows and the words of the server step. [connected] once it is approved. */
@Composable
private fun ServerAgainPage(engine: Engine, back: () -> Unit, connected: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val link = remember { ServerLink(engine, context, scope) }
    val known = remember { engine.store.serverUrl.orEmpty() }
    val code = link.pairing.takeIf { link.chosen == known }
    LaunchedEffect(Unit) { if (code == null) { link.pairing = null; link.connect(known) } }
    LaunchedEffect(code?.deviceCode) { if (code != null && link.awaitApproval(code)) { SyncService.look(context); connected() } }
    val leave = { link.pairing = null; back() }
    BackHandler { leave() }
    val ended = link.lapsed.takeIf { code == null }
    SetupPage(
        ServerStep.disko(if (code != null || ended != null) ServerStep.Page.CODE else ServerStep.Page.FIRST, lapsed = ended), Prop.SERVER_ON, ServerStep.ALONE, ServerStep.LINE, null,
        leave, null, null, onMain = {},
    ) {
        SetupRow(PxIcon.Server, ServerStep.SERVER, ServerStep.address(known), bar = link.busy && ended == null)
        if (code != null) SetupRow(PxIcon.Key, ServerStep.APPROVE, "", code = code.userCode, button = ServerStep.OPEN, focus = code.deviceCode, under = LocalTight.current) {
            // The server's own page opens in the browser, never inside the app (PR-SETUP-3.13).
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(code.approvalUrl))) }
        }
        else if (ended != null) SetupRow(PxIcon.Key, ended, "", sign = Sign.NEEDS, bar = link.busy, button = ServerStep.AGAIN, focus = ended, onClick = if (link.busy) null else ({ link.connect(known) }))
        // Why there is no code, and the one button that asks again; while a code is up, that the server is not heard for the moment.
        link.message?.let { SetupStrip(if (code != null || ended != null) Strip(it, sign = Sign.NEEDS) else Strip(it, sign = Sign.NEEDS, button = ServerStep.AGAIN), focus = it.takeIf { _ -> code == null && ended == null }) { link.connect(known) } }
    }
}
