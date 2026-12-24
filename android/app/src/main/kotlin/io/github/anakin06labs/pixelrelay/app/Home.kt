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

private val SENT_AT = Regex("sent (\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}) UTC")
private val SIZES = Regex("Here: (\\d+) bytes\\. On the server: (\\d+) bytes")

/** When the save on the server was sent, read from a conflict's detail. */
private fun sentAt(detail: String): Long? = SENT_AT.find(detail)?.groupValues?.get(1)?.let {
    runCatching { java.time.LocalDateTime.parse(it.replace(' ', 'T')).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }.getOrNull()
}

/**
 * One of the two saves a game can go on from (R74): whose it is, when it was saved, and the
 * button that goes on from it. The two are drawn alike, so neither is made to look like the right answer.
 */
@Composable
private fun ContinueSide(name: String, line: String, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Card).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(name.uppercase(), color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (line.isNotEmpty()) Text(line, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
        }
        PixelButton("Continue", onClick, enabled = enabled, primary = false)
    }
}

/** What is asked about a save, under the name of what is wrong with it. Empty when the buttons say it all. */
private fun question(status: GameStatus): String = when (status.state) {
    GameState.CONFLICT, GameState.HELD -> CONTINUE_FROM
    else -> ""
}

/** What is wrong with a save, by name: the heading of its card. */
fun headline(status: GameStatus): String = when (status.state) {
    GameState.CONFLICT -> "Save conflict"
    GameState.HELD -> "Unexpected save change"
    else -> "Save not on this device"
}

/**
 * A save that needs a decision, with nothing to read through (R74): the heading asks, the two saves are side by
 * side with what tells them apart, and each button names what it does. Under that heading the card starts with
 * the game; on the game's own page, where the game is plain to see, it starts with the question.
 */
@Composable
fun AttentionCard(engine: Engine, status: GameStatus, busy: Boolean, onPage: Boolean = true, rows: List<HistoryRow> = emptyList()) {
    val scope = rememberCoroutineScope()
    val snapshot by engine.snapshot.collectAsState()
    // What was chosen, from the press until it has been carried out: the card says what it is doing
    // instead of only greying its buttons, which looked as if the press had been thrown away.
    var doing by remember(status.key, status.state, status.detail) { mutableStateOf<String?>(null) }
    fun pick(choice: Choice) {
        doing = when (choice) {
            Choice.MINE, Choice.SEND -> "Uploading the save on this device"
            Choice.THEIRS, Choice.BRING_BACK -> "Downloading the save"
            Choice.PUT_BACK -> "Restoring the earlier save"
            Choice.DELETE -> "Deleting the save"
            else -> "Applying your choice"
        }
        // The buttons come back when it is over, whether or not it could be done.
        scope.background { try { engine.choose(status, choice) } finally { doing = null } }
    }
    // Whose save it is. A game can have one in several emulators, and only one of them is being decided about.
    val context = LocalContext.current
    val owner = remember(status.key) { engine.library.saveOwner(Entry(status.platform.orEmpty(), status.title, null, status)) }
    val icon = remember(owner) { Emulators.installed(context).firstOrNull { it.emulator.id == owner }?.icon }
    val busyNow = busy || doing != null
    // One card for every decision: what is wrong by name, what is asked, the save's own name, the saves to choose between.
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(PxIcon.Alert, 24.dp, Px.Need)
            Text(if (onPage) headline(status) else shortTitle(status.title), color = Px.Ink, fontFamily = BodyFont, fontSize = 22.sp, lineHeight = 23.sp, modifier = Modifier.weight(1f))
            // On the game's own page the bar already has it.
            if (onPage) Unit
            else if (icon != null) androidx.compose.foundation.Image(icon, contentDescription = Emulators.nameOf(owner), modifier = Modifier.size(28.dp))
            else Text(Emulators.nameOf(owner), color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, maxLines = 1)
        }
        question(status).ifEmpty { null }?.let { Text(it, color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp) }
        // The file's own name is how a player knows a save for theirs. A package's name is this app's, and says nothing.
        if (status.source == null && !Engine.onCard(status.platform)) status.path?.let { Text(it.substringAfterLast('/'), color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        when (status.state) {
            GameState.CONFLICT -> ConflictSides(engine, status, rows, !busyNow, ::pick)
            GameState.HELD -> HeldSides(engine, status, rows, !busyNow, ::pick)
            else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // It is downloaded again, or it goes from the server too. Deleting takes a second press.
                var sure by remember(status.key) { mutableStateOf(false) }
                LaunchedEffect(sure) { if (sure) { kotlinx.coroutines.delay(5_000); sure = false } }
                PixelButton("Download", { pick(Choice.BRING_BACK) }, enabled = !busyNow, icon = PxIcon.Download)
                PixelButton(if (sure) "Confirm" else "Delete", { if (sure) { sure = false; pick(Choice.DELETE) } else sure = true }, enabled = !busyNow, primary = false)
                // What cannot be undone is said when it is about to be done, and only then.
                if (sure) Text("Also deleted from the server", color = Px.Need, fontFamily = BodyFont, fontSize = 19.sp, modifier = Modifier.padding(top = 12.dp))
            }
        }
        if (doing != null) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(doing!!, color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp)
            WorkingBar(Modifier.width(160.dp))
        }
        else if (question(status).isNotEmpty()) Text("Both saves remain in Save history", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
    }
}

private fun sideLine(word: String, at: Long?, bytes: Long?, first: String? = null) =
    listOfNotNull(first, at?.let { word + " " + savedLong(it).replaceFirstChar { c -> c.lowercase() } }, bytes?.let(::size)).joinToString(" · ")

/** When the save here was made: the date its row in the history has, when it is there, so that a save has one date on a page. */
@Composable
private fun hereAt(engine: Engine, status: GameStatus, rows: List<HistoryRow>): Long? = remember(status, rows) {
    // A memory card has one time for all of its games, so none is shown for one of them.
    if (Engine.onCard(status.platform)) null
    else rows.firstOrNull { it.current && it.status?.key == status.key && it.status.source == status.source }?.at ?: engine.fileOf(status)?.lastModified()?.takeIf { it > 0 }
}

/** A game played on two devices (R74): the two saves by whose they are. */
@Composable
private fun ConflictSides(engine: Engine, status: GameStatus, rows: List<HistoryRow>, enabled: Boolean, pick: (Choice) -> Unit) {
    // Sizes are only worth showing when they differ: a much smaller save is often a new game started over an old one.
    val sizes = remember(status.detail) { SIZES.find(status.detail)?.let { it.groupValues[1].toLong() to it.groupValues[2].toLong() }?.takeIf { it.first != it.second } }
    // The other device, by its own name. Until the server has said, and for one it cannot name, it is the server's save.
    val sent by androidx.compose.runtime.produceState<io.github.anakin06labs.pixelrelay.core.ServerVersion?>(null, status.key, status.detail) { value = withContext(Dispatchers.IO) { runCatching { engine.senderOf(status) }.getOrNull() } }
    val other = sent?.takeIf { !it.own }?.device
    val theirAt = sent?.let { one -> rows.firstOrNull { it.server?.saveId == one.saveId }?.at } ?: sentAt(status.detail)
    ContinueSide(THIS_DEVICE, sideLine("Saved", hereAt(engine, status, rows), sizes?.first), enabled) { pick(Choice.MINE) }
    ContinueSide(other ?: "Server", sideLine("Synced", theirAt, sizes?.second), enabled) { pick(Choice.THEIRS) }
}

/** A save that changed in a way play does not explain: the one here now, with what is unusual about it, and the one last synced. */
@Composable
private fun HeldSides(engine: Engine, status: GameStatus, rows: List<HistoryRow>, enabled: Boolean, pick: (Choice) -> Unit) {
    // Why it was stopped, in a word or two, on the save it is about. The figures are in the activity log.
    val why = when {
        "blank" in status.detail -> "Blank save"
        "shrank" in status.detail -> "Reduced size"
        "no longer there" in status.detail -> "Missing files"
        "changed in one step" in status.detail -> "Major change"
        "different format" in status.detail -> "Different format"
        else -> "Older version"
    }
    val card = Engine.onCard(status.platform)
    val here = remember(status) { if (card) null else engine.fileOf(status)?.length()?.takeIf { it > 0 } }
    val good = remember(status) { if (card) null else runCatching { engine.ledger.look(status.key)?.let { record -> record.versions.firstOrNull { it.hash == record.uploadedHash } } }.getOrNull() }
    val differ = here != null && good != null && good.sizeBytes != here
    ContinueSide(THIS_DEVICE, sideLine("Saved", hereAt(engine, status, rows), here?.takeIf { differ }, why), enabled) { pick(Choice.SEND) }
    ContinueSide("Last synced", sideLine("Saved", good?.seenAtMillis, good?.sizeBytes?.takeIf { differ }), enabled) { pick(Choice.PUT_BACK) }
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
