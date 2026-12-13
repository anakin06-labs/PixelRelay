package io.github.anakin06labs.pixelrelay.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Runs engine work off the screen's thread. */
fun CoroutineScope.background(work: () -> Unit) = launch(Dispatchers.IO) { work() }

val SYNCED = setOf(GameState.IN_SYNC, GameState.SENT, GameState.RECEIVED)

/** What the user can decide about a save that is waiting for them. */
enum class Choice { PUT_BACK, SEND, LEAVE, MINE, THEIRS, BRING_BACK, OFF, RESUME, DELETE }

/** Carries out a decision, whichever kind of save it is about: a file, a game on a memory card, or one with no server. */
fun Engine.choose(status: GameStatus, choice: Choice) {
    val key = status.key
    val local = snapshot.value.localOnly
    val card = Engine.onCard(status.platform)
    when {
        local -> when (choice) {
            Choice.PUT_BACK -> decideAlone { runner, root -> runner.restoreEarlier(key, root) }
            Choice.BRING_BACK -> decideAlone { runner, root -> runner.restoreEarlier(key, root) }
            Choice.LEAVE, Choice.SEND -> { decideAlone { runner, _ -> runner.accept(key); null }; sync() }
            Choice.OFF -> { decideAlone { runner, _ -> runner.forget(key); null }; sync() }
            else -> Unit
        }
        card -> when (choice) {
            Choice.PUT_BACK, Choice.THEIRS, Choice.BRING_BACK -> decideCard(key) { runner, file -> runner.takeServers(key, file) }
            Choice.SEND, Choice.MINE -> decideCard(key) { runner, file -> runner.sendMine(key, file) }
            Choice.LEAVE -> { decideCard { runner, _ -> runner.keepEarlier(key); null }; sync() }
            Choice.OFF -> { decideCard { runner, _ -> runner.leaveOff(key); null }; sync() }
            Choice.RESUME -> { decideCard { runner, _ -> runner.resume(key); null }; sync() }
            Choice.DELETE -> Unit
        }
        else -> when (choice) {
            Choice.PUT_BACK -> decide(status.source) { runner, root -> runner.restoreEarlier(key, root) }
            Choice.SEND -> decide(status.source) { runner, root -> runner.sendHeld(key, root) }
            Choice.LEAVE -> { decide(status.source) { runner, _ -> runner.keepEarlier(key); null }; sync() }
            Choice.MINE -> decide(status.source) { runner, root -> runner.keepMine(key, root) }
            Choice.THEIRS -> decide(status.source) { runner, root -> runner.takeTheirs(key, root) }
            Choice.BRING_BACK -> decide(status.source) { runner, root -> runner.bringBack(key, root) }
            Choice.OFF -> { decide(status.source) { runner, _ -> runner.leaveOff(key); null }; sync() }
            Choice.RESUME -> { decide(status.source) { runner, _ -> runner.resume(key); null }; sync() }
            Choice.DELETE -> decide(status.source) { runner, _ -> runner.deleteEverywhere(key) }
        }
    }
}

/** What happened to a save, in a few plain words. The exact figures are in History. */
fun plain(status: GameStatus): String = when (status.state) {
    GameState.HELD -> when {
        "blank" in status.detail -> "This save looks wiped."
        "shrank" in status.detail -> "This save got much smaller."
        "changed in one step" in status.detail -> "This looks like a new game over your save."
        else -> "This save changed in an odd way."
    }
    GameState.CONFLICT -> when {
        "still open" in status.detail -> "A newer save arrived while this game was open here."
        "is empty" in status.detail -> "The other device's save is empty. Yours is not."
        else -> "Changed on two devices. Pick the one to keep."
    }
    GameState.GONE -> "No longer on this device."
    else -> status.detail
}

private val THEIR_SIDE = Regex("from (.+?)(?:, sent (\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}) UTC)?\\.\\s*$")
private val SIZES = Regex("Here: (\\d+) bytes\\. On the server: (\\d+) bytes")

/** The other device's name and when its save was sent, read from a conflict's detail. */
private fun theirSide(detail: String): Pair<String, Long?> {
    val match = THEIR_SIDE.find(detail) ?: return "Another device" to null
    val sent = match.groupValues[2].takeIf { it.isNotBlank() }?.let {
        runCatching { java.time.LocalDateTime.parse(it.replace(' ', 'T')).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }.getOrNull()
    }
    // A copy this very device sent earlier is the server's copy now: calling both sides "this device" would say nothing.
    return match.groupValues[1].let { if (it == "another device") "Another device" else if (it == "this device") "RomM" else it } to sent
}

/** "Today 11:47 PM" or "12 Dec 11:47 PM": a moment said the way a person would look for it. */
private fun moment(millis: Long): String {
    val today = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
    val day = if (today.format(java.util.Date(millis)) == today.format(java.util.Date())) "Today" else java.text.SimpleDateFormat("d MMM", java.util.Locale.US).format(java.util.Date(millis))
    return day + " " + java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date(millis))
}

private fun agoWords(millis: Long): String {
    val minutes = (System.currentTimeMillis() - millis) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 1_440 -> "${minutes / 60} h ago"
        else -> "${minutes / 1_440} d ago"
    }
}

/**
 * One side of a choice between two saves, with what there is to choose by: whose save it is, when it
 * was made, which of the two is newer, and its size when the two differ. Then the button that keeps it.
 */
@Composable
private fun Side(icon: PxIcon, name: String, verb: String, at: Long?, newer: Boolean, size: String?, enabled: Boolean, modifier: Modifier, button: String = "Keep", onClick: () -> Unit) {
    Column(
        modifier.pixelPanel(Px.Panel, border = if (newer) Px.Ink else Px.Edge, shadow = false, borderWidth = 2.dp).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // The same height with the "Newer" tag or without it, so the lines below sit level on both sides.
        Row(Modifier.heightIn(min = 34.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(icon, 18.dp, Px.Ink)
            Text(name.uppercase(), style = MaterialTheme.typography.titleMedium, color = Px.Ink, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (newer) PixelTag("Newer", Px.Ink)
        }
        // When, in full and large enough to read: this is what the choice is made by.
        Text(if (at != null) "$verb ${moment(at)}" else "$verb time not known", style = MaterialTheme.typography.bodyLarge, color = Px.Ink)
        Text(listOfNotNull(at?.let(::agoWords), size).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = Px.Dim)
        PixelButton(button, onClick, Modifier.fillMaxWidth(), enabled = enabled)
    }
}

/** What went wrong with a save, in one word. The figures are in the activity log. */
private fun kind(status: GameStatus): String = when (status.state) {
    GameState.HELD -> when {
        "blank" in status.detail -> "Wiped"
        "shrank" in status.detail -> "Shrunk"
        "changed in one step" in status.detail -> "Replaced"
        else -> "Changed"
    }
    GameState.CONFLICT -> "Clash"
    else -> "Gone"
}

/** A save that is waiting for the user: its game, one word for what happened, and the choices that fit. */
@Composable
fun AttentionCard(engine: Engine, status: GameStatus, busy: Boolean, mascot: Boolean = true) {
    val scope = rememberCoroutineScope()
    val snapshot by engine.snapshot.collectAsState()
    // What was chosen, from the press until it has been carried out: the card says what it is doing
    // instead of only greying its buttons, which looked as if the press had been thrown away.
    var doing by remember(status.key, status.state, status.detail) { mutableStateOf<String?>(null) }
    fun pick(choice: Choice) {
        doing = when (choice) {
            Choice.MINE, Choice.SEND -> "Keeping this device's save"
            Choice.THEIRS -> "Fetching the other save"
            Choice.PUT_BACK, Choice.BRING_BACK -> "Putting the earlier save back"
            else -> "Working"
        }
        scope.background { engine.choose(status, choice) }
    }
    PixelCard(Modifier.fillMaxWidth(), fill = Px.PanelHi) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            // One mascot to a screen. Where the header already has it, a plain mark stands here.
            if (mascot) Mascot(Mood.ALERT, 30.dp) else PixelIcon(PxIcon.Alert, 20.dp, Px.Accent)
            Text(shortTitle(status.title), style = MaterialTheme.typography.titleMedium, color = Px.Ink, modifier = Modifier.weight(1f), maxLines = 1)
            Text(kind(status).uppercase(), style = MaterialTheme.typography.titleMedium, color = Px.Accent)
        }
        if (doing != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(doing!!, style = MaterialTheme.typography.bodyLarge, color = Px.Ink)
                WorkingBar(Modifier.width(160.dp))
            }
            return@PixelCard
        }
        when (status.state) {
            GameState.HELD -> {
                // What changed, in the app's own words for why it stopped: this is the whole reason the card is here.
                val why = status.detail.removePrefix("Held because ").trimEnd('.')
                Text("The save on this device changed in a way that looks wrong: $why. It has not been sent.", style = MaterialTheme.typography.bodyMedium, color = Px.Ink)
                val keep = if (snapshot.localOnly) Choice.LEAVE else Choice.SEND
                if (Engine.onCard(status.platform)) FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PixelButton("Restore", { pick(Choice.PUT_BACK) }, enabled = !busy, icon = PxIcon.Left)
                    PixelButton("Keep", { pick(keep) }, enabled = !busy, primary = false, icon = PxIcon.Check)
                } else {
                    // The two saves the choice is between: the one here now, and the one last accepted as good.
                    val nowAt = remember(status) { engine.fileOf(status)?.lastModified()?.takeIf { it > 0 } }
                    val nowSize = remember(status) { engine.fileOf(status)?.length()?.takeIf { it > 0 } }
                    val good = remember(status) { runCatching { engine.ledger.record(status.key)?.let { record -> record.versions.firstOrNull { it.hash == record.uploadedHash } } }.getOrNull() }
                    val differ = nowSize != null && good != null && good.sizeBytes != nowSize
                    Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Side(PxIcon.Left, "Earlier save", if (snapshot.localOnly) "Kept" else "Synced", good?.seenAtMillis, false, good?.sizeBytes?.takeIf { differ }?.let(::size), !busy, Modifier.weight(1f).fillMaxHeight(), button = "Restore") { pick(Choice.PUT_BACK) }
                        Side(PxIcon.Pad, "Changed save", "Saved", nowAt, false, nowSize?.takeIf { differ }?.let(::size), !busy, Modifier.weight(1f).fillMaxHeight(), button = "Keep") { pick(keep) }
                    }
                    Text("Restore puts the earlier save back. Keep accepts the changed one" + (if (snapshot.localOnly) "." else " and sends it.") + " The other stays under Versions.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                }
            }
            GameState.CONFLICT -> {
                val (theirName, theirAt) = remember(status.detail) { theirSide(status.detail) }
                val mineAt = remember(status) {
                    val folder = engine.store.savesFolder
                    val path = status.path
                    if (Engine.onCard(status.platform) || path == null || (folder == null && status.source == null)) null
                    else engine.fileOf(status)?.lastModified()?.takeIf { it > 0 }
                }
                // Sizes are only worth showing when they differ: a much smaller save is often a new game started over an old one.
                val sizes = remember(status.detail) { SIZES.find(status.detail)?.let { it.groupValues[1].toLong() to it.groupValues[2].toLong() }?.takeIf { it.first != it.second } }
                Text("Both were changed since they last matched. Which one do you want to carry on with?", style = MaterialTheme.typography.bodyMedium, color = Px.Ink)
                // The two sides are the same size whatever each holds: neither is made to look like the bigger choice.
                Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Side(PxIcon.Pad, "This device", "Saved", mineAt, mineAt != null && theirAt != null && mineAt > theirAt, sizes?.let { size(it.first) }, !busy, Modifier.weight(1f).fillMaxHeight()) { pick(Choice.MINE) }
                    Side(PxIcon.Server, theirName, "Sent", theirAt, mineAt != null && theirAt != null && theirAt > mineAt, sizes?.let { size(it.second) }, !busy, Modifier.weight(1f).fillMaxHeight()) { pick(Choice.THEIRS) }
                }
                Text("The other one is not lost. It stays under Versions and can be put back.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
            }
            else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PixelButton("Restore", { pick(Choice.BRING_BACK) }, enabled = !busy, icon = PxIcon.Left)
                PixelButton("Forget", { pick(Choice.OFF) }, enabled = !busy, primary = false)
            }
        }
    }
}

/** How many optional permissions are still off, so the home screen can offer to finish them. */
fun optionalMissing(context: Context): Int = listOf(
    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
    context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
    Foreground.allowed(context),
).count { !it }

class Hero(val icon: PxIcon, val color: Color, val title: String, val line: String)

fun heroOf(snapshot: Snapshot, pausedAll: Boolean): Hero {
    val waiting = snapshot.needUser.size
    val synced = snapshot.statuses.count { it.state in SYNCED }
    val pending = snapshot.count(GameState.WAITING_FOR_SERVER)
    val noGame = snapshot.count(GameState.NO_GAME)
    val checked = if (snapshot.lastRunMillis > 0) "Checked ${ago(snapshot.lastRunMillis)}" else "Not checked yet"
    return when {
        snapshot.running -> Hero(PxIcon.Upload, Px.Ink, "Syncing…", "Looking at your saves")
        snapshot.awaitingFirstSync -> Hero(PxIcon.Server, Px.Ink, "First sync", "Nothing moves until it starts")
        waiting > 0 -> Hero(PxIcon.Alert, Px.Accent, if (waiting == 1) "1 save needs you" else "$waiting saves need you", "Nothing else needs you")
        snapshot.problem != null && snapshot.localOnly -> Hero(PxIcon.Alert, Px.Accent, "Saves out of reach", snapshot.problem)
        pausedAll -> Hero(PxIcon.Pause, Px.Accent, "Paused", "Changes wait on this device")
        snapshot.localOnly -> Hero(PxIcon.Check, Px.Ink, "Protected here", "${snapshot.count(GameState.LOCAL)} saves watched. $checked")
        snapshot.problem != null -> Hero(PxIcon.Wifi, Px.Ink, if (pending > 0) "$pending waiting to send" else if (snapshot.problem.startsWith("Offline")) "Offline" else "Check sync", if (snapshot.problem.startsWith("Offline")) "Changes are kept here and sent later" else snapshot.problem)
        snapshot.count(GameState.PAUSED) > 0 -> Hero(PxIcon.Pause, Px.Accent, "Partly paused", "${snapshot.count(GameState.PAUSED)} saves are not syncing")
        noGame > 0 -> Hero(PxIcon.Check, Px.Ink, "$synced saves synced", "$noGame more need their game on RomM")
        else -> Hero(PxIcon.Check, Px.Ink, "All synced", "$synced saves. $checked")
    }
}

/** What the first sync would do, shown before anything moves. The user can keep any arriving save off this device. */
@Composable
fun FirstSyncCard(engine: Engine) {
    val scope = rememberCoroutineScope()
    var plan by remember { mutableStateOf<List<GameStatus>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var starting by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        plan = null
        error = null
        try {
            val made = withContext(Dispatchers.IO) { engine.plan() }
            // Nothing would arrive on this device and nothing differs: there is nothing to look over.
            if (made.none { it.state == GameState.RECEIVED || it.state == GameState.CONFLICT }) {
                starting = true
                withContext(Dispatchers.IO) { engine.startFirstSync() }
            }
            plan = made
        } catch (failure: Exception) {
            error = failure.message ?: "The plan could not be worked out."
        }
    }
    PixelCard(Modifier.fillMaxWidth(), fill = Px.PanelHi) {
        val items = plan
        when {
            error != null -> {
                Text(error!!, style = MaterialTheme.typography.bodyMedium, color = Px.Bad)
                PixelButton("Retry", { attempt++ }, primary = false)
            }
            items == null || starting -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (starting) "Starting…" else "Comparing with RomM…", style = MaterialTheme.typography.bodyMedium, color = Px.Dim)
                    // No known end, so a bar that keeps moving in place of one that fills.
                    WorkingBar(Modifier.width(220.dp))
                }
            }
            else -> {
                val send = items.filter { it.state == GameState.SENT }
                val fetch = items.filter { it.state == GameState.RECEIVED }
                val same = items.count { it.state == GameState.IN_SYNC }
                val clash = items.filter { it.state == GameState.CONFLICT }
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    PlanCount(PxIcon.Upload, send.size, "to send")
                    PlanCount(PxIcon.Server, fetch.size, "to fetch")
                    PlanCount(PxIcon.Check, same, "match")
                    if (clash.isNotEmpty()) PlanCount(PxIcon.Alert, clash.size, "differ")
                }
                if (fetch.isNotEmpty()) {
                    Text("ARRIVING HERE", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                    for (item in fetch.take(8)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(item.title, style = MaterialTheme.typography.bodyMedium, color = Px.Ink, modifier = Modifier.weight(1f))
                            PixelButton("Skip", {
                                scope.background { engine.choose(item, Choice.OFF) }
                                plan = items.filterNot { it.key == item.key }
                            }, primary = false)
                        }
                    }
                    if (fetch.size > 8) Text("and ${fetch.size - 8} more", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                }
                if (clash.isNotEmpty()) {
                    Text("${clash.size} differ. They wait for you.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                }
                PixelButton("Start", { starting = true; scope.background { engine.startFirstSync() } }, enabled = !starting, icon = PxIcon.Check)
            }
        }
    }
}

@Composable
private fun PlanCount(icon: PxIcon, count: Int, label: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(icon, 18.dp, if (count > 0) Px.Ink else Px.Dim)
            Text(count.toString(), fontFamily = ArcadeFont, fontSize = 18.sp, color = if (count > 0) Px.Ink else Px.Dim)
        }
        Text(label.uppercase(), style = MaterialTheme.typography.bodySmall, color = Px.Dim)
    }
}
