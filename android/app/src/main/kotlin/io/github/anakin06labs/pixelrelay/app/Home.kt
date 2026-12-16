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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.style.TextOverflow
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
enum class Choice { PUT_BACK, SEND, LEAVE, MINE, THEIRS, BRING_BACK, DELETE }

/** Carries out a decision, whichever kind of save it is about: a file, a game on a memory card, or one with no server. */
fun Engine.choose(status: GameStatus, choice: Choice) {
    val key = status.key
    val card = Engine.onCard(status.platform)
    when {
        card -> when (choice) {
            Choice.PUT_BACK, Choice.THEIRS, Choice.BRING_BACK -> decideCard(key) { runner, file -> runner.takeServers(key, file) }
            Choice.SEND, Choice.MINE -> decideCard(key) { runner, file -> runner.sendMine(key, file) }
            Choice.LEAVE -> { decideCard(key) { runner, _ -> runner.keepEarlier(key); null }; sync() }
            Choice.DELETE -> decideCard(key) { runner, _ -> runner.deleteEverywhere(key) }
        }
        else -> when (choice) {
            Choice.PUT_BACK -> decide(status.source, key) { runner, root -> runner.restoreEarlier(key, root) }
            Choice.SEND -> decide(status.source, key) { runner, root -> runner.sendHeld(key, root) }
            Choice.LEAVE -> { decide(status.source, key) { runner, _ -> runner.keepEarlier(key); null }; sync() }
            Choice.MINE -> decide(status.source, key) { runner, root -> runner.keepMine(key, root) }
            Choice.THEIRS -> decide(status.source, key) { runner, root -> runner.takeTheirs(key, root) }
            Choice.BRING_BACK -> decide(status.source, key) { runner, root -> runner.bringBack(key, root) }
            Choice.DELETE -> decide(status.source, key) { runner, _ -> runner.deleteEverywhere(key) }
        }
    }
}

/** What happened to a save, in a few plain words. The exact figures are in History. */
fun plain(status: GameStatus): String = when (status.state) {
    GameState.HELD -> when {
        "blank" in status.detail -> "This save appears to be blank."
        "shrank" in status.detail -> "This save is much smaller than before."
        "changed in one step" in status.detail -> "This appears to be a new game over your save."
        else -> "This save changed in an unexpected way."
    }
    GameState.CONFLICT -> when {
        "still open" in status.detail -> "A newer save arrived while this game was open here."
        "is empty" in status.detail -> "The save on your server is empty. The one here is not."
        else -> "Changed here and on your server. Pick the one to keep."
    }
    GameState.GONE -> "On your server, but not on this device."
    else -> status.detail
}

private val SENT_AT = Regex("sent (\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}) UTC")
private val SIZES = Regex("Here: (\\d+) bytes\\. On the server: (\\d+) bytes")

/** When the save on the server was sent, read from a conflict's detail. */
private fun sentAt(detail: String): Long? = SENT_AT.find(detail)?.groupValues?.get(1)?.let {
    runCatching { java.time.LocalDateTime.parse(it.replace(' ', 'T')).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }.getOrNull()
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
private fun Side(icon: PxIcon, name: String, at: Long?, tag: String?, tagged: Boolean, size: String?, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.pixelPanel(Px.Panel, border = if (tag != null) Px.Ink else Px.Rim, shadow = false, borderWidth = 2.dp).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(icon, 18.dp, Px.Ink)
            Text(name.uppercase(), style = MaterialTheme.typography.titleMedium, color = Px.Ink, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        // On a line of its own, so that neither it nor the name is ever cut short; kept free on the side without one,
        // so that the lines below sit level.
        if (tagged) Row(Modifier.heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) { if (tag != null) PixelTag(tag, Px.Ink) }
        // When, in full and large enough to read: this is what the choice is made by.
        if (at != null) Text(moment(at), style = MaterialTheme.typography.bodyLarge, color = Px.Ink)
        if (at != null || size != null) Text(listOfNotNull(at?.let(::agoWords), size).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = Px.Dim)
        PixelButton("Keep", onClick, Modifier.fillMaxWidth(), enabled = enabled)
    }
}

/** What is asked about a save, or what happened to it: the heading its card is under, and the only sentence there is. */
fun headline(status: GameStatus): String = when (status.state) {
    GameState.HELD, GameState.CONFLICT -> "Which save to keep?"
    else -> "Save not on this device"
}

/**
 * A save that needs a decision, with nothing to read through (R74): the heading asks, the two saves are side by
 * side with what tells them apart, and each button names what it does. Under that heading the card starts with
 * the game; on the game's own page, where the game is plain to see, it starts with the question.
 */
@Composable
fun AttentionCard(engine: Engine, status: GameStatus, busy: Boolean, mascot: Boolean = true) {
    val scope = rememberCoroutineScope()
    val snapshot by engine.snapshot.collectAsState()
    // What was chosen, from the press until it has been carried out: the card says what it is doing
    // instead of only greying its buttons, which looked as if the press had been thrown away.
    var doing by remember(status.key, status.state, status.detail) { mutableStateOf<String?>(null) }
    fun pick(choice: Choice) {
        doing = when (choice) {
            Choice.MINE, Choice.SEND -> "Uploading the save on this device"
            Choice.THEIRS, Choice.BRING_BACK -> "Downloading the save from your server"
            Choice.PUT_BACK -> "Restoring the earlier save"
            Choice.DELETE -> "Deleting the save"
            else -> "Working"
        }
        // The buttons come back when it is over, whether or not it could be done.
        scope.background { try { engine.choose(status, choice) } finally { doing = null } }
    }
    PixelCard(Modifier.fillMaxWidth(), fill = Px.PanelHi) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            // One mascot to a screen. Where the header already has it, a plain mark stands here.
            if (mascot) Mascot(Mood.ALERT, 30.dp) else PixelIcon(PxIcon.Alert, 20.dp, Px.Need)
            Text(if (mascot) headline(status) else shortTitle(status.title), style = MaterialTheme.typography.titleMedium, color = Px.Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Whose save it is. A game can have one in several emulators, and only one of them is being decided about.
            val context = LocalContext.current
            val owner = remember(status.key) { engine.library.saveOwner(Entry(status.platform.orEmpty(), status.title, null, status)) }
            val icon = remember(owner) { Emulators.installed(context).firstOrNull { it.emulator.id == owner }?.icon }
            if (icon != null) androidx.compose.foundation.Image(icon, contentDescription = Emulators.nameOf(owner), modifier = Modifier.size(28.dp))
            else Text(Emulators.nameOf(owner), style = MaterialTheme.typography.bodyMedium, color = Px.Dim, maxLines = 1)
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
                // Why it was stopped, in one word, on the save it is about. The figures are in the activity log.
                val why = when {
                    "blank" in status.detail -> "Blank"
                    "shrank" in status.detail -> "Smaller"
                    "changed in one step" in status.detail -> "Very different"
                    "different format" in status.detail -> "Other format"
                    else -> "Rolled back"
                }
                val keep = Choice.SEND
                // A memory card has one time for all of its games, so none is shown for one of them.
                if (Engine.onCard(status.platform)) Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Side(PxIcon.Check, "Last synced", null, null, true, null, !busy, Modifier.weight(1f).fillMaxHeight()) { pick(Choice.PUT_BACK) }
                    Side(PxIcon.Pad, "This device", null, why, true, null, !busy, Modifier.weight(1f).fillMaxHeight()) { pick(keep) }
                } else {
                    // The two saves the choice is between: the one here now, and the one last accepted as good.
                    val nowAt = remember(status) { engine.fileOf(status)?.lastModified()?.takeIf { it > 0 } }
                    val nowSize = remember(status) { engine.fileOf(status)?.length()?.takeIf { it > 0 } }
                    val good = remember(status) { runCatching { engine.ledger.record(status.key)?.let { record -> record.versions.firstOrNull { it.hash == record.uploadedHash } } }.getOrNull() }
                    val differ = nowSize != null && good != null && good.sizeBytes != nowSize
                    Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Side(PxIcon.Check, "Last synced", good?.seenAtMillis, null, true, good?.sizeBytes?.takeIf { differ }?.let(::size), !busy, Modifier.weight(1f).fillMaxHeight()) { pick(Choice.PUT_BACK) }
                        Side(PxIcon.Pad, "This device", nowAt, why, true, nowSize?.takeIf { differ }?.let(::size), !busy, Modifier.weight(1f).fillMaxHeight()) { pick(keep) }
                    }
                }
            }
            GameState.CONFLICT -> {
                val theirAt = remember(status.detail) { sentAt(status.detail) }
                val mineAt = remember(status) {
                    val folder = engine.store.savesFolder
                    val path = status.path
                    if (Engine.onCard(status.platform) || path == null || (folder == null && status.source == null)) null
                    else engine.fileOf(status)?.lastModified()?.takeIf { it > 0 }
                }
                // Sizes are only worth showing when they differ: a much smaller save is often a new game started over an old one.
                val sizes = remember(status.detail) { SIZES.find(status.detail)?.let { it.groupValues[1].toLong() to it.groupValues[2].toLong() }?.takeIf { it.first != it.second } }
                val newer = mineAt != null && theirAt != null && mineAt != theirAt
                // The two sides are the same size whatever each holds: neither is made to look like the bigger choice.
                Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Side(PxIcon.Pad, "This device", mineAt, "Newer".takeIf { mineAt != null && theirAt != null && mineAt > theirAt }, newer, sizes?.let { size(it.first) }, !busy, Modifier.weight(1f).fillMaxHeight()) { pick(Choice.MINE) }
                    Side(PxIcon.Server, "Server", theirAt, "Newer".takeIf { mineAt != null && theirAt != null && theirAt > mineAt }, newer, sizes?.let { size(it.second) }, !busy, Modifier.weight(1f).fillMaxHeight()) { pick(Choice.THEIRS) }
                }
            }
            else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // It is downloaded again, or it goes from the server too. Deleting takes a second press.
                var sure by remember(status.key) { mutableStateOf(false) }
                LaunchedEffect(sure) { if (sure) { kotlinx.coroutines.delay(5_000); sure = false } }
                PixelButton("Download", { pick(Choice.BRING_BACK) }, enabled = !busy, icon = PxIcon.Download)
                PixelButton(if (sure) "Confirm" else "Delete", { if (sure) { sure = false; pick(Choice.DELETE) } else sure = true }, enabled = !busy, primary = false)
                // What cannot be undone is said when it is about to be done, and only then.
                if (sure) Text("Deletes it from your server too", style = MaterialTheme.typography.bodyMedium, color = Px.Need, modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}

/** A folder of RetroArch's the app moved to by itself: why, then from where to where (R17). Once it has been looked at and left, it is done with. */
@Composable
fun MovedFolderCard(moved: List<MovedFolder>, seen: () -> Unit) {
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose(seen) }
    PixelCard(Modifier.fillMaxWidth()) {
        Text(
            when (moved.first().why) {
                MovedWhy.CHANGED -> "The folder was changed in RetroArch's settings."
                MovedWhy.REINSTALLED -> "RetroArch was reinstalled, which reset its folder."
                MovedWhy.CHOSEN -> "RetroArch saves in another folder than the one chosen."
            },
            style = MaterialTheme.typography.bodyLarge, color = Px.Ink,
        )
        for (one in moved) {
            if (moved.size > 1) StageLabel(if (one.states) "Save states" else "Saves")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(shortPlace(one.from), style = MaterialTheme.typography.bodyMedium, color = Px.Dim, modifier = Modifier.weight(1f).pixelPanel(Px.Panel, shadow = false, borderWidth = 2.dp).padding(10.dp))
                PixelIcon(PxIcon.Right, 18.dp, Px.Ink)
                Text(shortPlace(one.to), style = MaterialTheme.typography.bodyMedium, color = Px.Ink, modifier = Modifier.weight(1f).pixelPanel(Px.PanelHi, border = Px.Accent, shadow = false, borderWidth = 2.dp).padding(10.dp))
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

/** What the first sync would do, shown before anything moves: every game, under what would happen to its save. */
@Composable
fun FirstSyncCard(engine: Engine, made: List<GameStatus>?, error: String?, retry: () -> Unit) {
    val scope = rememberCoroutineScope()
    // The plan is worked out once, by the home screen, and only shown here: what the page says and what
    // this card shows are the same plan at the same moment.
    var starting by remember { mutableStateOf(false) }
    PixelCard(Modifier.fillMaxWidth(), fill = Px.PanelHi) {
        val items = made
        when {
            error != null -> {
                Text(error, style = MaterialTheme.typography.bodyMedium, color = Px.Bad)
                PixelButton("Retry", retry, primary = false)
            }
            items == null || starting -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (starting) "Starting…" else "Comparing with your server…", style = MaterialTheme.typography.bodyMedium, color = Px.Dim)
                    // No known end, so a bar that keeps moving in place of one that fills.
                    WorkingBar(Modifier.width(220.dp))
                }
            }
            else -> {
                // Each count is a tab: pressing it lists the games behind it. It opens on what most wants a look.
                val send = items.filter { it.state == GameState.SENT }
                val fetch = items.filter { it.state == GameState.RECEIVED }
                val same = items.filter { it.state == GameState.IN_SYNC }
                val clash = items.filter { it.state == GameState.CONFLICT }
                val groups = listOf("conflict" to clash, "to download" to fetch, "to upload" to send, "already synced" to same)
                var showing by remember { mutableStateOf(groups.firstOrNull { it.second.isNotEmpty() }?.first ?: "already synced") }
                val shown = groups.firstOrNull { it.first == showing && it.second.isNotEmpty() } ?: groups.firstOrNull { it.second.isNotEmpty() }
                // Start sits with the counts, where it is seen without scrolling past every game.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlanCount(PxIcon.Upload, send.size, "to upload", shown?.first == "to upload") { showing = "to upload" }
                    PlanCount(PxIcon.Download, fetch.size, "to download", shown?.first == "to download") { showing = "to download" }
                    PlanCount(PxIcon.Check, same.size, "already synced", shown?.first == "already synced") { showing = "already synced" }
                    if (clash.isNotEmpty()) PlanCount(PxIcon.Alert, clash.size, "conflict", shown?.first == "conflict") { showing = "conflict" }
                    Spacer(Modifier.weight(1f))
                    PixelButton("Start", { starting = true; scope.background { engine.startFirstSync() } }, enabled = !starting, icon = PxIcon.Check)
                }
                // The games of the chosen count, however many: a list of its own height that scrolls by itself.
                if (shown != null) androidx.compose.foundation.lazy.LazyColumn(
                    Modifier.fillMaxWidth().heightIn(max = 220.dp).pixelPanel(Px.Panel, shadow = false, borderWidth = 2.dp).padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    items(shown.second.size, key = { shown.second[it].key + "|" + shown.second[it].source }) { at ->
                        val item = shown.second[at]
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(shortTitle(item.title), style = MaterialTheme.typography.bodyMedium, color = Px.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            item.platform?.let { Text(io.github.anakin06labs.pixelrelay.core.Systems.name(it), style = MaterialTheme.typography.bodySmall, color = Px.Dim, maxLines = 1) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanCount(icon: PxIcon, count: Int, label: String, on: Boolean, onClick: () -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val ink = if (on) Px.Edge else if (count > 0) Px.Ink else Px.Dim
    Column(
        Modifier.padding(end = 4.dp, bottom = 4.dp)
            .pixelPanel(if (on) Px.Ink else Px.Panel, border = if (focused) Px.Focus else Px.Rim, shadow = !on, borderWidth = if (focused) 5.dp else 3.dp)
            .clickable(interactionSource = source, indication = null, enabled = count > 0, role = androidx.compose.ui.semantics.Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(icon, 18.dp, ink)
            Text(count.toString(), fontFamily = ArcadeFont, fontSize = 18.sp, color = ink)
        }
        Text(label.uppercase(), style = MaterialTheme.typography.bodySmall, color = if (on) Px.Edge else Px.Dim)
    }
}
