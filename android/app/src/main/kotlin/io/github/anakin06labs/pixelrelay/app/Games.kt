package io.github.anakin06labs.pixelrelay.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.background
import androidx.compose.runtime.remember
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.Discs
import io.github.anakin06labs.pixelrelay.core.Systems

/** How a state is drawn: its icon, its colour, and one or two words. */
fun look(state: GameState): Triple<PxIcon, Color, String> = when (state) {
    GameState.IN_SYNC -> Triple(PxIcon.Check, Px.Ink, "Synced")
    GameState.SENT -> Triple(PxIcon.Check, Px.Ink, "Synced")
    GameState.RECEIVED -> Triple(PxIcon.Check, Px.Ink, "Synced")
    GameState.WRITING -> Triple(PxIcon.Clock, Px.Dim, "Saving")
    GameState.WAITING_FOR_EMULATOR -> Triple(PxIcon.Clock, Px.Dim, "Waiting")
    GameState.WAITING_FOR_SERVER -> Triple(PxIcon.Wifi, Px.Dim, "Waiting")
    GameState.HELD -> Triple(PxIcon.Alert, Px.Need, "Check")
    GameState.CONFLICT -> Triple(PxIcon.Alert, Px.Need, "Pick")
    GameState.GONE -> Triple(PxIcon.Alert, Px.Need, "Gone")
    GameState.LEFT_OFF -> Triple(PxIcon.Pause, Px.Dim, "Off")
    GameState.PAUSED -> Triple(PxIcon.Pause, Px.Dim, "Paused")
    GameState.EMPTY -> Triple(PxIcon.Folder, Px.Dim, "Empty")
    GameState.NO_GAME -> Triple(PxIcon.Warn, Px.AccentSoft, "Local")
    GameState.OTHER_COPY -> Triple(PxIcon.Folder, Px.Dim, "Extra")
    GameState.FAILED -> Triple(PxIcon.Alert, Px.Bad, "Retry")
}

/** Removes the region and revision notes from a file name: "Game (USA) (Rev 1)" reads as "Game". */
/**
 * A game's name as a person would say it: without the bracketed region and version, and with an article
 * a file name put at the back ("Legend of Zelda, The - The Minish Cap") moved to the front again.
 */
fun shortTitle(title: String): String = title.replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), "").trim().ifEmpty { title }
    .replace(Regex("^(.+?), (The|A|An)(?= - |$)")) { it.groupValues[2] + " " + it.groupValues[1] }

/**
 * One game: the unit of the app. The box art and name are the game; under them are its two parts,
 * each with its own heading. ROM is the game file: where it is on this device, and what it is tied
 * to on RomM. Saves is the progress in it: none, one or several, each with its own state. Everything
 * shown comes from this device; RomM only answers whether a thing here is also there.
 */
@Composable
fun GameScreen(engine: Engine, key: String, open: (String) -> Unit, back: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snapshot by engine.snapshot.collectAsState()
    val library by engine.library.flow.collectAsState()
    val all = remember(snapshot.statuses, library.games) { engine.library.entries(library.games, snapshot.statuses) }
    val entry = all.firstOrNull { it.key == key }
    fun plain(name: String) = name.lowercase().filter { it.isLetterOrDigit() }
    // A game can have more than one save: the same game saved in two cores, for one. They are all listed here.
    val saves = remember(all, key) {
        if (entry == null) emptyList()
        else all.filter { it.status != null && it.status.state != GameState.EMPTY && it.system == entry.system && plain(Discs.gameTitle(it.title)) == plain(Discs.gameTitle(entry.title)) }
    }
    // The files of the game: one, or one per disc for a game on several discs.
    val discs = remember(all, key) {
        if (entry == null) emptyList()
        else all.filter { it.system == entry.system && plain(Discs.gameTitle(it.title)) == plain(Discs.gameTitle(entry.title)) }.mapNotNull { it.game }.distinctBy { it.key }.sortedBy { it.title.lowercase() }
    }
    var which by remember(key) { mutableStateOf(0) }
    val status: GameStatus? = saves.getOrNull(which)?.status
    val record = remember(snapshot, status?.key) { status?.let { engine.ledger.record(it.key) } }
    // The game's save states, newest first: checkpoints the emulator made, apart from its save.
    val allStates by engine.states.collectAsState()
    val gameStates = remember(allStates, discs) {
        val ids = discs.mapNotNull { it.rom?.id }.toSet()
        allStates.filter { it.romId != null && it.romId in ids }.sortedByDescending { it.atMillis }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelButton("Back", back, primary = false, icon = PxIcon.Left)
            Text(shortTitle((entry?.title ?: "").let { if (discs.size > 1) Discs.gameTitle(it) else it }).uppercase(), style = MaterialTheme.typography.titleLarge, color = Px.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (entry == null) return@Column
        val game = entry.game ?: saves.firstNotNullOfOrNull { it.game }
        val onCard = Engine.onCard(status?.platform)
        val versions = runCatching { record?.versions.orEmpty().toList().asReversed() }.getOrDefault(emptyList())
        val at = versions.firstOrNull { it.hash == record?.uploadedHash }?.seenAtMillis ?: versions.firstOrNull()?.seenAtMillis ?: 0
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 560.dp
            val art: @Composable (Modifier) -> Unit = { modifier ->
                Box(modifier, contentAlignment = Alignment.Center) { Cover(engine, entry, 96.dp, fit = true) }
            }
            val body: @Composable (Modifier) -> Unit = { modifier ->
                var serverRead by remember(status?.key) { mutableStateOf(true) }
                // The row whose Restore was pressed, while that restore is being carried out.
                var restoring by remember(status?.key) { mutableStateOf<String?>(null) }
                // Why the last restore was not carried out, when it was not.
                var refused by remember(status?.key) { mutableStateOf<String?>(null) }
                // The row being restored, while that is being carried out: the same working mark for every kind of save.
                var building by remember(status?.key) { mutableStateOf<String?>(null) }
                // True for a few seconds after a restore, so the version that became current can be seen to have changed.
                var landed by remember(status?.key) { mutableStateOf(false) }
                LaunchedEffect(landed) { if (landed) { delay(5_000); landed = false } }
                val timeline by produceState<List<VersionRow>?>(null, status?.key, record?.uploadedHash, versions.size, versions.firstOrNull()?.hash, status?.state) {
                    val current = status
                    if (current == null) { value = emptyList(); return@produceState }
                    val asks = current.state != GameState.NO_GAME
                    // First, without waiting on the network: what is on this device, and RomM's list as last read.
                    val remembered = engine.versionsSeen[current.key]
                    value = withContext(Dispatchers.IO) { versionRows(engine, current, record, remembered.orEmpty(), onCard) }
                    if (asks) {
                        val server = withContext(Dispatchers.IO) { engine.serverVersions(current) }
                        serverRead = server != null
                        if (server != null && server != remembered) {
                            engine.versionsSeen[current.key] = server
                            value = withContext(Dispatchers.IO) { versionRows(engine, current, record, server, onCard) }
                        }
                    }
                    restoring = null
                }
                LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // ---- the game, as one block: its art with a line about it, and beside that the two things it is made of ----
                    item {
                        val shown = status?.let { look(it.state) }
                        val off = status?.state == GameState.LEFT_OFF
                        // The last two parts of a path: the folder and the file. Enough to say where, without filling the page.
                        fun brief(path: String) = path.trimEnd('/').split('/').takeLast(2).joinToString("/")
                        Row(
                            Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel).padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (wide) Column(Modifier.width(170.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.fillMaxWidth().height(170.dp)) { Cover(engine, entry, 96.dp, fit = true) }
                                // Under the art: what system it is for, how big, and what plays it.
                                Text(
                                    listOfNotNull(Systems.name(entry.system).takeIf { entry.system != Library.OTHER_SAVES }, game?.let { size(it.sizeBytes) }?.ifEmpty { null }).joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium, color = Px.Ink,
                                )
                                Text(
                                    (saves.getOrNull(which)?.let { engine.library.saveOwner(it) } ?: engine.library.owner(entry.system)).let { id -> if (Emulators.known.any { it.id == id }) Emulators.nameOf(id) else "" },
                                    style = MaterialTheme.typography.bodySmall, color = Px.Dim,
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (discs.size > 1) DiscRows(engine, discs, library, open)
                                else {
                                    Heading("ROM")
                                    RomRow(engine, game, library, open)
                                }
                                Heading("Saves", saves.size.toString())
                                if (saves.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    // One button per save. A save is a game and the folder it sits in, so each is told apart
                                    // by where it is, as a short path, and by when it was last played. When the saves are kept
                                    // by different emulators, the emulator's name says where instead.
                                    val owners = saves.map { engine.library.saveOwner(it) }
                                    val playedAt = saves.map { save -> runCatching { engine.ledger.record(save.status!!.key)?.versions?.maxOfOrNull { it.seenAtMillis } }.getOrNull() ?: 0L }
                                    // The folder a save is in, said from the saves folder down: "saves/mGBA", or "saves" for its top.
                                    fun where(index: Int): String? = saves[index].status?.path?.takeIf { owners[index] == Engine.RETROARCH && !onCard }?.let { path ->
                                        listOfNotNull(engine.store.savesFolder?.trimEnd('/')?.substringAfterLast('/'), path.substringBeforeLast('/', "").takeIf { it.isNotEmpty() }).joinToString("/")
                                    }
                                    // The most recently played first, and no more than five until More is pressed.
                                    var every by remember(key) { mutableStateOf(false) }
                                    val order = saves.indices.sortedByDescending { playedAt[it] }
                                    val listed = if (every || order.size <= 5) order else (order.take(5) + which).distinct()
                                    for (index in listed) {
                                        val played = playedAt[index].takeIf { it > 0 }?.let { short(it) }?.takeIf { it.isNotEmpty() }
                                        val emulator = Emulators.nameOf(owners[index])
                                        val name = where(index)?.let { listOfNotNull(it, played).joinToString(" · ") }
                                            ?: if (owners.distinct().size == saves.size && emulator != null) emulator else listOfNotNull(emulator ?: "Save", played ?: "${index + 1}").joinToString(" · ")
                                        PixelButton(name, { which = index }, primary = false, icon = if (index == which) PxIcon.Check else null)
                                    }
                                    if (listed.size < order.size) PixelButton("More", { every = true }, primary = false)
                                }
                                if (status == null || shown == null) PartLine(PxIcon.Save, Tone.QUIET, "None", null) {}
                                else {
                                    // The switch moves the moment it is pressed; the work it starts carries on behind it.
                                    var syncing by remember(status.key, off) { mutableStateOf(!off) }
                                    PartLine(
                                        if (syncing == !off) shown.first else PxIcon.Clock,
                                        if (status.needsUser) Tone.NEEDS else if (syncing != !off) Tone.QUIET else if (shown.second == Px.Ink) Tone.FINE else if (shown.second == Px.AccentSoft) Tone.SOFT else Tone.QUIET,
                                        if (syncing != !off) "Working" else shown.third + if (!off && at > 0 && !status.needsUser) " · " + short(at) else "",
                                        status.path?.let { path ->
                                            if (!onCard) brief(path)
                                            else path.substringAfterLast('/') + snapshot.statuses.count { it.path == path }.let { if (it > 1) " · $it games" else "" }
                                        },
                                        tag = if (onCard) "Card" else null,
                                    ) {
                                        when {
                                            status.needsUser -> Unit
                                            // A local save waits on its ROM. With no ROM here to send, it can be hidden: it is left exactly as it is.
                                            status.state == GameState.NO_GAME -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                if (game?.here != true) {
                                                    var hidden by remember(status.key) { mutableStateOf(status.key in engine.store.hidden) }
                                                    PixelButton(if (hidden) "Show" else "Hide", {
                                                        engine.store.hidden = if (hidden) engine.store.hidden - status.key else engine.store.hidden + status.key
                                                        hidden = !hidden
                                                    }, primary = false)
                                                }
                                            }
                                            else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                              PixelSwitch(syncing, { on ->
                                                // One press at a time: a second press while the first is still being carried out is ignored.
                                                if (syncing == !off) { syncing = on; scope.background { engine.choose(status, if (on) Choice.RESUME else Choice.OFF) } }
                                            }, onLabel = "ON", offLabel = "OFF")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (gameStates.isNotEmpty()) {
                        item { Heading("States", gameStates.size.toString()) }
                        item { Text("Newest wins on every device. Nothing is asked.", style = MaterialTheme.typography.bodyMedium, color = Px.Dim) }
                        items(gameStates, key = { "state:" + it.romId + ":" + it.slot }) { state ->
                            Row(
                                Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 2.dp).pixelPanel(Px.Panel, shadow = false, borderWidth = 2.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Badge(if (state.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.WAITING) PxIcon.Clock else PxIcon.Save, Tone.QUIET, 26.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(if (state.slot == "auto") "AUTO" else "SLOT ${state.slot}", color = Px.Ink, fontFamily = HeadFont, fontSize = 13.sp)
                                    Text(short(state.atMillis) + " · " + size(state.sizeBytes), style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                                }
                                KeptTag("Local", state.path != null, tick = true)
                                KeptTag("Server", state.onServer || state.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.IN_SYNC || state.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.SENT || state.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.RECEIVED, tick = true)
                            }
                        }
                    }
                    if (status != null) {
                        val off = status.state == GameState.LEFT_OFF
                        // A save that wants a decision gets its choices directly under the game.
                        if (status.needsUser) item { AttentionCard(engine, status, snapshot.running) }
                        // A second save file for a game that already has one synced: said plainly, since it is not backed up.
                        if (status.state == GameState.OTHER_COPY) item { Text("One save per game is synced. This extra one stays on this device, untouched.", style = MaterialTheme.typography.bodyMedium, color = Px.Dim) }
                        if (status.state == GameState.GONE && !onCard) item {
                            var confirm by remember(status.key) { mutableStateOf(false) }
                            LaunchedEffect(confirm) { if (confirm) { delay(5_000); confirm = false } }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (confirm) {
                                    PixelButton("Cancel", { confirm = false }, primary = false)
                                    PixelButton("Everywhere", { confirm = false; scope.background { engine.choose(status, Choice.DELETE) } })
                                } else PixelButton("Delete", { confirm = true }, primary = false)
                            }
                        }
                        // (the game's save states are listed after its versions, below)
                        // ---- every version of this save, on this device and on RomM, as one timeline ----
                        val rows = timeline
                        item { Heading(if (onCard) "Earlier saves · Server" else "Earlier saves", rows?.size?.toString() ?: "") }
                        item {
                            Text(
                                when {
                                    off -> "Sync is off for this save"
                                    onCard -> "To restore one, your server builds your memory card again"
                                    status.state == GameState.NO_GAME -> "Keeps the last 5 versions on this device"
                                    else -> "Keeps the last 5 versions on this device and on your server"
                                } + if (rows != null && !serverRead) ". Your server could not be read just now" else "",
                                style = MaterialTheme.typography.bodySmall, color = Px.Dim,
                            )
                        }
                        refused?.let { why -> item { Text(why, style = MaterialTheme.typography.bodyMedium, color = Px.Need) } }
                        if (rows == null) item { Text("Reading…", style = MaterialTheme.typography.bodyMedium, color = Px.Dim) }
                        items(rows.orEmpty(), key = { it.id }) { row ->
            // The current version is always the outlined one. One a restore just made current is also named so, for a few seconds.
                            val fresh = landed && row.current
                            Row(
                                // A row that changes place slides there, so the eye can follow it.
                                Modifier.animateItem().fillMaxWidth().padding(end = 4.dp, bottom = 4.dp)
                                    .pixelPanel(if (row.current) Px.PanelHi else Px.Panel, border = if (row.current) Px.Ink else Px.Rim, shadow = false, borderWidth = 2.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Badge(if (row.current) PxIcon.Check else PxIcon.Clock, if (row.current) Tone.FINE else Tone.QUIET, 24.dp)
                                // When: how long ago, and the date under it.
                                Column(Modifier.width(112.dp)) {
                                    Text(short(row.at).ifEmpty { "?" }, style = MaterialTheme.typography.bodyMedium, color = Px.Ink)
                                    if (row.at > 0) Text(java.text.SimpleDateFormat("d MMM HH:mm", androidx.compose.ui.text.intl.Locale.current.platformLocale).format(java.util.Date(row.at)), style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                                }
                                // Whether it is the save in use, and the one exception worth marking: it was made on another device.
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (row.current) Text(if (fresh) "RESTORED" else "CURRENT", color = Px.Ink, fontFamily = HeadFont, fontSize = 13.sp)
                                    if (!row.own) Text("OTHER DEVICE", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
                                }
                                // Where it is kept.
                                if (!onCard) {
                                    KeptTag("Local", row.here, tick = true)
                                    KeptTag("Server", row.server != null, tick = true)
                                }
                                Text(size(row.sizeBytes), style = MaterialTheme.typography.bodySmall, color = Px.Dim, modifier = Modifier.width(58.dp))
                                // One slot of one width for every row, so the columns before it line up whatever it holds.
                                // And one height, the button's, so a row keeps its size while its button gives way to the working mark.
                                Box(Modifier.width(146.dp).height(60.dp), contentAlignment = Alignment.CenterEnd) {
                                    when {
                                        // Nothing to restore to itself; nothing is restored while sync is off for this save;
                                        // and a card save is only replaced once it is safely on RomM.
                                        row.current || off || (onCard && status.state !in SYNCED) -> Unit
                                        // The work shows where the button was, so nothing on the page moves.
                                        building == row.id -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Mascot(Mood.WORKING, 22.dp)
                                                Text(if (onCard) "BUILDING" else "RESTORING", color = Px.Ink, fontFamily = HeadFont, fontSize = 13.sp)
                                            }
                                            WorkingBar()
                                        }
                                        building != null -> Unit
                                        // A card is rebuilt on RomM, so without RomM there is nothing to press.
                                        onCard && !serverRead -> Text("OFFLINE", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
                                        else -> PixelButton("Restore", {
                                            // A press while another restore is still being carried out does nothing.
                                            if (building == null) {
                                                building = row.id
                                                refused = null
                                                scope.background {
                                                    val began = System.currentTimeMillis()
                                                    val local = row.localHash
                                                    // A game still open would write its own save back over the restored one.
                                                    var why: String? = engine.restoreBlocked(status)
                                                    if (why == null) when {
                                                        // A copy on this device is used when there is one: it needs no server.
                                                        local != null && !onCard -> engine.decide(status.source, status.key) { runner, root -> runner.restoreVersion(status.key, local, root) }
                                                        row.server != null -> why = engine.restoreServerVersion(status, row.server)
                                                    }
                                                    // Long enough to be seen: the work itself often takes under a second.
                                                    val least = if (onCard) 1_800L else 1_200L
                                                    Thread.sleep((least - (System.currentTimeMillis() - began)).coerceIn(0, least))
                                                    refused = why
                                                    landed = why == null
                                                    building = null
                                                }
                                            }
                                        }, primary = false, icon = PxIcon.Left)
                                    }
                                }
                            }
                        }
                    } else {
                        item { Heading("Earlier saves", "0") }
                        item { Text("None yet", style = MaterialTheme.typography.bodyMedium, color = Px.Dim) }
                    }
                }
            }
            // One page, full width. On a narrow screen the art goes above; on a wide one it sits beside the ROM section.
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!wide) art(Modifier.fillMaxWidth().height(150.dp))
                body(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

/** One line of a game's header that is not about a place: a mark, what it says, a path under it, and one control. */
@Composable
private fun PartLine(icon: PxIcon, tone: Tone, what: String, path: String?, tag: String? = null, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Badge(icon, tone, 26.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(what.uppercase(), color = if (tone == Tone.NEEDS) Px.Need else Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                // The kind of save, when it is not a plain file: it is looked after differently, and says so.
                if (tag != null) KeptTag(tag, true)
            }
            if (path != null) Text(path, style = TechText, color = Px.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

/** One place a ROM can be, as a line: the place's name in words, a mark for whether it is there, and what is there. */
@Composable
private fun PlaceLine(place: String, present: Boolean, what: String, note: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Badge(if (present) PxIcon.Check else PxIcon.Warn, if (present) Tone.FINE else Tone.SOFT, 26.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // The place is said in words, above what is there, so no icon has to be decoded.
            Text(place.uppercase(), color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
            Text(what, style = if (present) TechText else MaterialTheme.typography.bodyMedium, color = if (present) Px.Ink else Px.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = Px.Dim)
        }
        trailing()
    }
}

/**
 * The game file, as two lines that read the same way: where it is on this device, and where it is on
 * RomM. Each line names its place in a word and carries its own mark. The button that sends or
 * fetches the file sits on the line of the place it is missing from.
 */
@Composable
private fun RomRow(engine: Engine, game: io.github.anakin06labs.pixelrelay.core.LibraryGame?, library: LibraryState, open: (String) -> Unit) {
    val here = game?.here == true
    val there = game?.onServer == true
    val moving = game?.let { library.transfer(it.key) }?.takeIf { !it.done && it.error == null }
    // The last try did not work: said here, on the game's own page, until it is tried again.
    val failed = game?.let { library.transfer(it.key) }?.takeIf { it.error != null && it.why != null }
    Column {
        if (failed != null) Text(
            (if (failed.upload) "Could not be added to your server: " else "Could not be fetched: ") + failed.why + ". " + (if (failed.upload) "Add" else "Get") + " tries again.",
            style = MaterialTheme.typography.bodyMedium, color = Px.Need, modifier = Modifier.padding(bottom = 6.dp),
        )
        PlaceLine("This device", here, game?.local?.path?.let { it.trimEnd('/').split('/').takeLast(2).joinToString("/") } ?: "Missing", null) {
            when {
                game == null || here -> Unit
                moving != null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // The same worker as everywhere else something is being moved.
                    MovingMark(moving)
                }
                there && engine.library.romsRoots.isNotEmpty() && game.rom!!.singleFile -> PixelButton("Get", { engine.library.download(listOf(game)) }, primary = false, icon = PxIcon.Download)
            }
        }
        PlaceLine(
            "Server", there, game?.rom?.let { it.platform + "/" + it.fileName.ifEmpty { it.nameNoExtension } } ?: "Missing",
            // How this file and that entry were tied together.
            if (here && there) when (game?.how) { "contents" -> "Matched by contents"; "hand" -> "Matched by hand"; "loose" -> "Matched by similar name"; else -> "Matched by name" } else null,
        ) {
            when {
                // Tied to a game on RomM: the user can say it is a different one.
                game != null && there && here -> PixelButton("Change", { open("match|" + game.key) }, primary = false)
                game == null || there || !here -> Unit
                moving != null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // The same worker as everywhere else something is being moved.
                    MovingMark(moving)
                }
                !engine.store.paired -> PixelButton("Connect", { open("server") }, primary = false, icon = PxIcon.Server)
                !engine.canUpload -> PixelButton("Allow", { open("server") }, icon = PxIcon.Key)
                else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Not found on RomM by the app; the user can point at the game it is, or send it as a new one.
                    PixelButton("Pick", { open("match|" + game.key) }, primary = false)
                    if (game.local!!.singleFile) PixelButton("Add", { engine.library.upload(listOf(game)) }, icon = PxIcon.Upload)
                }
            }
        }
    }
}

/** A game on its way: the mascot carrying it and a bar that fills, then a bar that keeps moving while RomM takes it in. */
@Composable
private fun MovingMark(moving: Transfer) {
    if (moving.checking) {
        Mascot(Mood.WORKING, 24.dp)
        WorkingBar(Modifier.width(120.dp))
        Text("CHECKING", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
    } else {
        Mascot(Mood.CARRY, 24.dp)
        PixelBar(moving.percent / 100f, Modifier.width(120.dp))
        Text("${moving.percent}%", style = MaterialTheme.typography.titleMedium, color = Px.Ink)
    }
}

/**
 * A game on several discs: one line per disc, saying where that disc is, and one button for the lot.
 * Add sends every disc RomM is missing; Get fetches every disc this device is missing.
 */
@Composable
private fun DiscRows(engine: Engine, discs: List<io.github.anakin06labs.pixelrelay.core.LibraryGame>, library: LibraryState, open: (String) -> Unit) {
    val toSend = discs.filter { it.here && !it.onServer && it.local!!.singleFile }
    val toGet = discs.filter { !it.here && it.onServer && it.rom!!.singleFile && it.rom!!.fileName.isNotEmpty() }
    val moving = discs.firstNotNullOfOrNull { disc -> library.transfer(disc.key)?.takeIf { !it.done && it.error == null } }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Heading("ROM", "${discs.size} discs", Modifier.weight(1f))
        when {
            moving != null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                MovingMark(moving)
            }
            toSend.isNotEmpty() && !engine.store.paired -> PixelButton("Connect", { open("server") }, primary = false, icon = PxIcon.Server)
            toSend.isNotEmpty() && !engine.canUpload -> PixelButton("Allow", { open("server") }, icon = PxIcon.Key)
            toSend.isNotEmpty() -> PixelButton("Add", { engine.library.upload(toSend) }, icon = PxIcon.Upload)
            toGet.isNotEmpty() && engine.library.romsRoots.isNotEmpty() -> PixelButton("Get", { engine.library.download(toGet) }, primary = false, icon = PxIcon.Download)
        }
    }
    for (disc in discs) {
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Badge(if (disc.here && disc.onServer) PxIcon.Check else PxIcon.Warn, if (disc.here && disc.onServer) Tone.FINE else Tone.SOFT, 22.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text((Discs.label(disc.title) ?: "File").uppercase(), color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
                Text(disc.local?.fileName ?: disc.rom?.fileName?.ifEmpty { null } ?: disc.title, style = TechText, color = Px.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            KeptTag("Local", disc.here, tick = true)
            KeptTag("Server", disc.onServer, tick = true)
        }
    }
}

/** One version of a save on the timeline: when, made where, and where it is kept. */
class VersionRow(
    val id: String,
    val at: Long,
    val device: String,
    /** True when this device made it. */
    val own: Boolean,
    val sizeBytes: Long,
    /** The version's hash in this device's history, when a copy is kept here. */
    val localHash: String?,
    val server: io.github.anakin06labs.pixelrelay.core.ServerVersion?,
    val current: Boolean,
    /** True when this device holds it: in its history, or as the save in use. */
    val here: Boolean,
)

/** A time as the server writes it, in milliseconds. Zero when it cannot be read. */
private fun serverTime(text: String): Long = runCatching { java.time.Instant.parse(text).toEpochMilli() }
    .recoverCatching { java.time.OffsetDateTime.parse(text).toInstant().toEpochMilli() }
    .recoverCatching { java.time.LocalDateTime.parse(text.take(26)).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }
    .getOrDefault(0)

/**
 * This device's versions and the server's, put on one timeline, newest first.
 *
 * A row is one piece of content, however many times it has been sent: restoring an old version sends
 * it again, and that must not make it look new. So a row is dated by when its content was first seen
 * anywhere, and named for the device that first made it. Copies are known to be the same by their
 * contents, never by their times.
 */
private fun versionRows(
    engine: Engine, status: GameStatus, record: io.github.anakin06labs.pixelrelay.core.SaveRecord?,
    server: List<io.github.anakin06labs.pixelrelay.core.ServerVersion>, onCard: Boolean,
): List<VersionRow> {
    // A memory-card game's history on this device is not in a form that can be compared or put back; RomM's is.
    // The save in use here: one waiting on a decision or waiting to be sent, else the last one synced.
    val inUse = record?.held?.hash ?: record?.conflict?.localHash ?: record?.pending ?: record?.uploadedHash
        // A save that is only kept here, never sent: the newest version seen is the one in use.
        ?: record?.versions?.lastOrNull()?.hash.takeIf { status.state == GameState.NO_GAME }
    // Copied first: a sync pass may be changing the list at this moment.
    val kept = runCatching { record?.versions.orEmpty().toList() }.getOrDefault(emptyList())
    val locals = if (onCard) emptyList() else kept.map { version ->
        version to runCatching { io.github.anakin06labs.pixelrelay.core.RommClient.md5(engine.ledger.readVersion(status.key, version.hash)) }.getOrNull()
    }
    val used = mutableSetOf<String>()
    val rows = mutableListOf<VersionRow>()
    val mine = engine.thisDeviceName()
    // Where a version was made is fixed when it is made. It is noted the first time the version is seen,
    // because the server's oldest record of it can be dropped later, and a restore sends it again from here.
    // Only the server's record of who sent a version settles it; this device's own list cannot tell a save
    // it made from one it fetched.
    fun madeHere(content: String, server: Boolean?): Boolean {
        engine.store.text("from:${status.key}:$content")?.let { return it == "1" }
        if (server != null) engine.store.setText("from:${status.key}:$content", if (server) "1" else "0")
        return server ?: true
    }
    val synced = status.state in SYNCED
    val newestOnServer = server.maxByOrNull { it.storedAt }
    // The server's copies, gathered by content. One with no hash stands alone.
    for ((content, copies) in server.groupBy { it.md5 ?: ("id:" + it.saveId) }) {
        val first = copies.minBy { it.storedAt }
        val latest = copies.maxBy { it.storedAt }
        val local = locals.firstOrNull { it.second != null && it.second == content && it.first.hash !in used }?.first
        if (local != null) used += local.hash
        val current = when {
            // On a card, the save in use is the server's newest when this game is in sync.
            onCard -> synced && newestOnServer != null && copies.any { it.saveId == newestOnServer.saveId }
            local != null -> local.hash == inUse
            else -> synced && content == record?.syncedMd5
        }
        // RomM drops its oldest copy as new ones arrive, and a restore adds a copy. So the first time this
        // content was seen is remembered here; otherwise a restored version's date would creep forward.
        val remembered = engine.store.text("made:$content")?.toLongOrNull() ?: 0
        val made = listOf(serverTime(first.storedAt), local?.seenAtMillis ?: 0, remembered).filter { it > 0 }.minOrNull() ?: 0
        if (made > 0 && made != remembered) engine.store.setText("made:$content", made.toString())
        rows += VersionRow(
            // Named as the device is named; whether it is this one is a mark beside the name, not the name itself.
            "s" + content, made, first.device ?: if (first.own) mine else "Unknown device", madeHere(content, first.own),
            latest.sizeBytes, local?.hash, latest, current, here = local != null || current,
        )
    }
    for ((local, md5) in locals) if (local.hash !in used) {
        rows += VersionRow("l" + local.hash, local.seenAtMillis, mine, md5?.let { madeHere(it, null) } ?: true, local.sizeBytes, local.hash, null, local.hash == inUse, here = true)
    }
    return rows.sortedWith(compareBy({ !it.current }, { -it.at }))
}

/** Where a version is kept, as a word in a box: bright when it is there, faint when it is not. */
@Composable
private fun KeptTag(word: String, there: Boolean, tick: Boolean = false) {
    val color = if (there) Px.Ink else androidx.compose.ui.graphics.Color(0xFF5E5E5E)
    Row(
        Modifier.pixelPanel(androidx.compose.ui.graphics.Color.Transparent, border = color, shadow = false, borderWidth = 2.dp).padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        // A tick says a copy is there. With no copy the tick's space is kept empty, so the boxes stay one width and line up.
        if (tick) PixelIcon(PxIcon.Check, 12.dp, if (there) Px.Ink else androidx.compose.ui.graphics.Color.Transparent)
        Text(word.uppercase(), color = color, fontFamily = HeadFont, fontSize = 13.sp)
    }
}

/** Work going on somewhere else, with no known end: a block that keeps crossing a track, one cell at a time. */
@Composable
fun WorkingBar(modifier: Modifier = Modifier.fillMaxWidth()) {
    val cells = 10
    var at by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(90); at = (at + 1) % (cells + 4) } }
    Row(modifier.height(10.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (cell in 0 until cells) {
            Box(Modifier.weight(1f).fillMaxHeight().background(if (cell in (at - 4) until at) Px.Accent else Px.PanelHi))
        }
    }
}
