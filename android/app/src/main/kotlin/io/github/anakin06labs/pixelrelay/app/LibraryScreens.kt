package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.SaveScanner
import io.github.anakin06labs.pixelrelay.core.Discs
import io.github.anakin06labs.pixelrelay.core.Systems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/*
 * Every label on these screens is one word, a name, a number or a path. A screen that needs a
 * sentence to be understood is laid out wrongly; the fix is the layout, not the sentence.
 */

/** "12 MB", "4.3 GB": a file size in as few characters as possible. */
fun size(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "${bytes shr 20} MB"
    bytes > 0 -> "${maxOf(1, bytes shr 10)} KB"
    else -> ""
}

/** "2m", "3h", "5d", "2w": how long ago, in two or three characters. */
fun short(millis: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = (now - millis) / 60_000
    return when {
        millis <= 0 -> ""
        minutes < 1 -> "now"
        minutes < 60 -> "${minutes}m"
        minutes < 1_440 -> "${minutes / 60}h"
        minutes < 20_160 -> "${minutes / 1_440}d"
        minutes < 86_400 -> "${minutes / 10_080}w"
        else -> "${minutes / 43_200}mo"
    }
}

/** How an emulator stands on this device, worked out by looking, never by asking. The word is what to do about it. */
enum class Link(val words: String) {
    READY("Linked"),
    /** Installed, but it has not made its saves yet: it needs opening once. */
    FIRST_RUN("Open"),
    UNLOCK("Unlock"),
    NEEDS_ROMM("RomM"),
    NOT_YET("Soon"),
    /** The emulator was updated and keeps its saves differently now: this app needs updating before it touches them. */
    STOPPED("Update"),
}

fun Engine.linkOf(context: Context, found: InstalledEmulator): Link {
    val id = found.emulator.id
    return when {
        id == Engine.RETROARCH -> if (store.savesFolder != null) Link.READY else Link.FIRST_RUN
        id in Engine.CARD_EMULATORS -> when {
            !ProtectedAccess.paired(context) -> Link.UNLOCK
            !store.paired -> Link.NEEDS_ROMM
            !store.flag("cardSeen:$id") -> Link.FIRST_RUN
            else -> Link.READY
        }
        // Any other described emulator: linked once its saves are found. One whose saves sit in a hidden folder
        // needs the unlock first. They sync through RomM only.
        SaveSources.under(id).isNotEmpty() -> SaveSources.under(id).first().let { source ->
            if (stopped(source)) Link.STOPPED
            else if (source.protected && !ProtectedAccess.paired(context)) Link.UNLOCK
            else if (treeOf(source) == null) Link.FIRST_RUN else if (!store.paired) Link.NEEDS_ROMM else Link.READY
        }
        else -> Link.NOT_YET
    }
}

/** A game's picture when one exists, else a small cartridge or disc. Never a "missing" mark. */
@Composable
fun Cover(engine: Engine, entry: Entry, size: Dp, fill: Boolean = false, fit: Boolean = false, top: Boolean = false) {
    val picture by produceState<ImageBitmap?>(null, entry.key) { value = withContext(Dispatchers.IO) { engine.library.cover(entry) } }
    Box(if (fill || fit) Modifier.fillMaxSize() else Modifier.size(size), contentAlignment = if (top) Alignment.TopCenter else Alignment.Center) {
        val shown = picture
        // Standing by itself, a picture is pinned to the top so it lines up with what is beside it, whatever its shape.
        if (shown != null) Image(shown, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = if (fit) ContentScale.Fit else ContentScale.Crop, alignment = if (top) Alignment.TopCenter else Alignment.Center)
        else PixelIcon(if (Systems.of(entry.system)?.disc == true) PxIcon.Disc else PxIcon.Cart, size * 0.6f, Px.Dim)
    }
}

/** A game's cover filling its tile. With no cover, the game's name on a plain tile: nothing looks missing. */
@Composable
private fun CoverOrName(engine: Engine, entry: Entry) {
    val picture by produceState<ImageBitmap?>(null, entry.key) { value = withContext(Dispatchers.IO) { engine.library.cover(entry) } }
    val shown = picture
    if (shown != null) Image(shown, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    else Box(Modifier.fillMaxSize().pixelPanel(Px.PanelHi, shadow = false, borderWidth = 2.dp).padding(6.dp), contentAlignment = Alignment.Center) {
        Text(shortTitle(entry.title).uppercase(), color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp, maxLines = 4, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** A square button holding one icon, with an optional word beside it. */
@Composable
fun IconButton(icon: PxIcon, onClick: () -> Unit, dot: Boolean = false, word: String? = null) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        Modifier.padding(end = 4.dp, bottom = 4.dp).height(46.dp)
            .pixelPanel(Px.PanelHi, border = if (focused) Px.Focus else Px.Rim, borderWidth = if (focused) 5.dp else 3.dp)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.padding(horizontal = 13.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(icon, 20.dp, Px.Ink)
            if (word != null) Text(word.uppercase(), color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
        }
        if (dot) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(9.dp).pixelPanel(Px.Need, shadow = false, borderWidth = 1.dp))
    }
}

/** A small word in an outline, for where something is or how it was found. */
@Composable
private fun Word(text: String, color: Color = Px.Dim) {
    Text(text.uppercase(), color = color, fontFamily = HeadFont, fontSize = 13.sp, modifier = Modifier.pixelPanel(Color.Transparent, border = color, shadow = false, borderWidth = 2.dp).padding(horizontal = 6.dp, vertical = 3.dp))
}

/** One line of a section list: a name and a count. It looks pressable because it is; the chosen one is white. */
@Composable
private fun SideLine(name: String, count: String, on: Boolean, alert: Boolean = false, dim: Boolean = false, done: Boolean = false, onClick: (() -> Unit)?) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)
            .pixelPanel(if (on) Px.Ink else Px.PanelHi, border = if (focused) Px.Focus else if (on) Px.Rim else Px.Panel, shadow = false, borderWidth = if (focused) 5.dp else 3.dp)
            .then(if (onClick != null) Modifier.clickable(interactionSource = source, indication = null, role = Role.Tab, onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = MaterialTheme.typography.bodyMedium, color = if (on) Px.Edge else if (dim) Px.Dim else Px.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        when {
            alert -> Badge(PxIcon.Alert, Tone.NEEDS, 18.dp)
            done -> PixelIcon(PxIcon.Check, 12.dp, if (on) Px.Edge else Px.Dim)
        }
        if (count.isNotEmpty()) Text(count, style = MaterialTheme.typography.bodyMedium, color = if (on) Px.Edge else Px.Dim, maxLines = 1)
    }
}

/** A heading inside a section list: an emulator's icon and name on the panel's own dark band. Not pressable, and it does not look it. */
@Composable
private fun SideHead(found: InstalledEmulator?, name: String) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        found?.icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(16.dp)) }
        Text(name.uppercase(), color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
        Box(Modifier.weight(1f).height(2.dp).pixelPanel(Px.PanelHi, border = Px.PanelHi, shadow = false, borderWidth = 0.dp))
    }
}

@Composable
fun rememberEntries(engine: Engine): List<Entry> {
    val snapshot by engine.snapshot.collectAsState()
    val library by engine.library.flow.collectAsState()
    return remember(snapshot.statuses, library.games) { engine.library.entries(library.games, snapshot.statuses) }
}

private fun uploadable(entries: List<Entry>): List<LibraryGame> =
    entries.mapNotNull { it.game }.filter { it.here && !it.onServer && it.local!!.singleFile }

private fun downloadable(entries: List<Entry>): List<LibraryGame> =
    entries.mapNotNull { it.game }.filter { !it.here && it.onServer && it.rom!!.singleFile && it.rom!!.fileName.isNotEmpty() }

/** When this game was last played here, as far as the app saw: the newest save it has ever seen for it. Zero when not known. */
private fun Engine.savedAt(entry: Entry): Long = entry.status?.let { status ->
    runCatching {
        val record = ledger.record(status.key)
        // Not the time of the save in use: putting an older version back must not make the game look long unplayed.
        val seen = record?.versions?.toList()?.maxOfOrNull { it.seenAtMillis }
        // The first time a save is seen says when the app found it, not when it was played: the file's own time does.
        val file = if (record?.versions?.size == 1 && !Engine.onCard(status.platform)) fileOf(status) else null
        val written = file?.lastModified()?.takeIf { it > 0 }
        if (seen != null && written != null) minOf(seen, written) else seen
    }.getOrNull()
} ?: 0

/** How a game's progress stands, taken over all of its saves. */
enum class Standing(val icon: PxIcon, val tone: Tone, val word: String) {
    /** A save was held, or two devices disagree. The only one that is coloured. */
    NEEDS(PxIcon.Alert, Tone.NEEDS, "Pick"),
    /** The game is not on RomM, so none of its saves can go there. Fixed by adding the game. */
    LOCAL(PxIcon.Warn, Tone.SOFT, "Local"),
    /** The game is on RomM but a save has not gone yet. It clears by itself when sync next runs. */
    WAITING(PxIcon.Clock, Tone.QUIET, "Waiting"),
    /** Its saves are on RomM and kept off this device. */
    SERVER(PxIcon.Pause, Tone.QUIET, "Off"),
    /** Every save is on this device and on RomM. */
    SYNCED(PxIcon.Check, Tone.FINE, ""),
}

/**
 * A game: the container everything else hangs from. It holds its ROM (the file on this device, the
 * game on RomM, or both) and the saves made for it. Every screen lists games; a save is only ever
 * shown inside its game. "Is this game safe?" is the question people ask, so it is the unit.
 */
class Game(
    val system: String, val title: String, val rom: LibraryGame?, val saves: List<Pair<Entry, Long>>,
    /** Everything gathered under the game: each of its files (one per disc, for a game on several) and each of its saves. */
    val entries: List<Entry> = emptyList(),
    /** When the newest save state for the game was made, and how many it has. Zero when it has none. */
    val stateAt: Long = 0, val stateCount: Int = 0,
) {
    /** The entry that stands for the game: for its cover, its page, and for sending its ROM. */
    val face: Entry = saves.firstOrNull { it.first.game != null }?.first ?: saves.firstOrNull()?.first ?: Entry(system, title, rom, null)
    val key: String get() = face.key
    /** It has been played here: at least one save exists for it. */
    val played: Boolean get() = saves.isNotEmpty() || stateCount > 0
    /** Saves with no game anywhere, on this device or on RomM. Not a game, and not listed as one. */
    val orphan: Boolean get() = rom == null
    val at: Long = maxOf(saves.maxOfOrNull { it.second } ?: 0, stateAt)
    val keys: List<String> = saves.mapNotNull { it.first.status?.key }
    /** How the game's progress stands, over all of its saves. Null for a game with no save: there is nothing to stand. */
    val standing: Standing? = if (saves.isEmpty()) null else run {
        val states = saves.mapNotNull { it.first.status?.state }
        when {
            saves.any { it.first.status?.needsUser == true } -> Standing.NEEDS
            GameState.NO_GAME in states -> Standing.LOCAL
            states.any { it == GameState.WAITING_FOR_SERVER || it == GameState.WAITING_FOR_EMULATOR || it == GameState.WRITING || it == GameState.FAILED || it == GameState.PAUSED } -> Standing.WAITING
            states.all { it == GameState.LEFT_OFF } -> Standing.SERVER
            else -> Standing.SYNCED
        }
    }
}

private fun relaxed(name: String) = name.lowercase().filter { it.isLetterOrDigit() }

/**
 * The games on this device, each with its ROM and all of its saves gathered under it. A game is here
 * when its file is here or a save for it is. With [playedOnly], only games that have a save.
 * [owner] keeps one emulator's games: a played game belongs to the emulator its saves are in, an
 * unplayed one to the emulator that runs its system.
 */
private fun Engine.games(entries: List<Entry>, owner: String?, playedOnly: Boolean = false): List<Game> {
    fun saved(entry: Entry) = entry.status != null && entry.status.state != GameState.EMPTY
    // A game played only on save states has been played all the same: its states count, by the game they belong to.
    val statesOf = states.value.filter { it.romId != null && it.path != null }.groupBy { it.romId!! }
    fun stated(entry: Entry) = entry.game?.rom?.id in statesOf
    return entries.filter { saved(it) || stated(it) || (!playedOnly && it.game?.here == true) }
        // The discs of one game are one game: they are gathered under the game's name, without the disc.
        .groupBy { it.system + "/" + relaxed(Discs.gameTitle(it.title)) }
        .map { (_, list) ->
            val saves = list.filter(::saved).map { it to savedAt(it) }.sortedByDescending { it.second }
            val several = list.mapNotNull { it.game?.key }.distinct().size > 1
            val theirStates = list.mapNotNull { it.game?.rom?.id }.distinct().flatMap { statesOf[it].orEmpty() }
            Game(
                list.first().system, if (several) Discs.gameTitle(list.first().title) else list.first().title, list.firstNotNullOfOrNull { it.game }, saves, list,
                stateAt = theirStates.maxOfOrNull { it.atMillis } ?: 0, stateCount = theirStates.size,
            )
        }
        .filter { game ->
            // Save states are RetroArch's so far: a game with states and no save belongs to RetroArch.
            owner == null || if (game.saves.isNotEmpty()) game.saves.any { library.saveOwner(it.first) == owner }
            else if (game.stateCount > 0) owner == Engine.RETROARCH else library.owner(game.system) == owner
        }
}

/** The games that have been played, newest first, with any that need the user before the rest. Orphan saves are not games and are left out. */
private fun List<Game>.playedFirst(): List<Game> = filter { it.played && !it.orphan }
    .sortedWith(compareBy({ it.standing != Standing.NEEDS }, { -it.at }, { it.title.lowercase() }))

/** A box to type a name into, with the search mark in front and a way to clear it. */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    var box by remember { mutableStateOf<android.widget.EditText?>(null) }
    Row(
        modifier.padding(end = 4.dp, bottom = 4.dp).height(40.dp)
            .pixelPanel(Px.Panel, border = if (focused) Px.Focus else Px.Rim, shadow = false, borderWidth = if (focused) 5.dp else 3.dp).padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(PxIcon.Search, 16.dp, if (value.isEmpty()) Px.Dim else Px.Ink)
        // The results are already on screen as the name is typed, so the Search key only puts the keyboard away.
        NativeTextBox(value, onChange, "Search", Modifier.weight(1f), search = true, onFocus = { focused = it }, holder = { box = it })
        if (value.isNotEmpty()) Text("X", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp, modifier = Modifier.clickable(role = Role.Button) {
            onChange("")
            box?.let { it.clearFocus(); it.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0) }
        }.padding(6.dp))
    }
}

/** A filter made of a badge, a word and a count. The row of them is also the key to what the badges mean. */
@Composable
private fun PlaceToggle(icon: PxIcon, word: String, count: Int, on: Boolean, alert: Boolean = false, soft: Boolean = false, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        Modifier.padding(end = 4.dp, bottom = 4.dp).height(40.dp)
            .pixelPanel(if (on) Px.Ink else Px.PanelHi, border = if (focused) Px.Focus else if (alert && !on) Px.Need else Px.Rim, shadow = !on, borderWidth = if (focused) 5.dp else 3.dp)
            .clickable(interactionSource = source, indication = null, role = Role.Tab, onClick = onClick).padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (on) Px.Edge else if (alert) Px.Need else Px.Ink
        PixelIcon(icon, 16.dp, if (soft && !on) Px.AccentSoft else ink)
        Text(word.uppercase(), color = ink, fontFamily = HeadFont, fontSize = 13.sp)
        Text(count.toString(), color = if (on) Px.Edge else Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
    }
}

/** One game: its cover, its name, one badge for how its progress stands, and a count when it has more than one save. */
@Composable
private fun GameTile(engine: Engine, game: Game, modifier: Modifier = Modifier, ticked: Boolean? = null, onTick: () -> Unit = {}, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val standing = game.standing
    Column(
        modifier.padding(end = 4.dp, bottom = 4.dp)
            .pixelPanel(Px.Panel, border = if (focused) Px.Focus else if (standing == Standing.NEEDS) Px.Need else Px.Rim, borderWidth = if (focused) 5.dp else 3.dp)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .padding(5.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.25f), contentAlignment = Alignment.Center) {
            CoverOrName(engine, game.face)
            // A tick box of its own in the corner: ticking chooses the game, tapping the tile still opens it.
            if (ticked != null) {
                val tickSource = remember { MutableInteractionSource() }
                val tickFocused by tickSource.collectIsFocusedAsState()
                Box(
                    Modifier.align(Alignment.TopEnd).size(34.dp)
                        .pixelPanel(if (ticked) Px.Ink else Px.PanelHi, border = if (tickFocused) Px.Accent else Px.Dim, shadow = false, borderWidth = 3.dp)
                        .clickable(interactionSource = tickSource, indication = null, role = Role.Checkbox, onClick = onTick),
                    contentAlignment = Alignment.Center,
                ) { if (ticked) PixelIcon(PxIcon.Check, 16.dp, Px.Edge) }
            }
            // More than one save for this game: say how many.
            if (game.saves.size > 1) Row(
                Modifier.align(Alignment.TopStart).pixelPanel(Px.Edge, shadow = false, borderWidth = 0.dp).padding(horizontal = 5.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelIcon(PxIcon.Save, 12.dp, Px.Ink)
                Text(game.saves.size.toString(), color = Px.Ink, fontFamily = BodyFont, fontSize = 16.sp)
            }
        }
        Text(shortTitle(game.title), style = MaterialTheme.typography.bodySmall, color = Px.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // A game never played has no mark and no word: there is no save whose standing could be told.
        if (standing == null) Box(Modifier.height(20.dp))
        else Row(verticalAlignment = Alignment.CenterVertically) {
            Badge(standing.icon, standing.tone, 18.dp)
            Box(Modifier.weight(1f))
            Text(if (standing == Standing.SYNCED) short(game.at) else standing.word, style = MaterialTheme.typography.bodySmall, color = when (standing) { Standing.NEEDS -> Px.Need; Standing.LOCAL -> Px.AccentSoft; else -> Px.Dim }, maxLines = 1)
        }
    }
}

/** What is moving right now, or how the last batch ended. */
@Composable
fun TransferCard(engine: Engine, library: LibraryState, mascot: Boolean = true) {
    val all = library.transfers
    if (all.isEmpty() && library.message == null) return
    val now = library.active.firstOrNull { it.doneBytes > 0 } ?: library.active.firstOrNull()
    val failed = all.count { it.error != null }
    // A batch that ended well says so for a few seconds and then goes. One that failed stays until it has been seen to.
    LaunchedEffect(now == null, failed, library.message, all.size) {
        if (now == null && failed == 0 && library.message == null && all.isNotEmpty()) { delay(6_000); engine.library.clearFinished() }
    }
    Column(
        Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.PanelHi).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val upload = (now ?: all.firstOrNull())?.upload != false
            // Carrying while games move; a cheer when the batch ended well; the plain arrow when it did not.
            // One mascot to a screen: on the home screen the header's own does this.
            if (!mascot) Unit
            else if (now != null) Mascot(Mood.CARRY, 26.dp)
            else if (failed == 0 && library.message == null) Mascot(Mood.DONE, 26.dp)
            PixelIcon(if (upload) PxIcon.Upload else PxIcon.Download, 18.dp, Px.Ink)
            if (now != null) {
                Text("${all.count { it.done } + 1}/${all.size}", color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                Text(shortTitle(now.title), style = MaterialTheme.typography.bodyMedium, color = Px.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (now.checking) Text("CHECKING", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
                else {
                    Text("${now.percent}%", color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                    PixelButton("Stop", { engine.library.stopTransfers() }, primary = false)
                }
            } else {
                Text("${all.count { it.done }}/${all.size}", color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                Text(library.message ?: if (failed > 0) "$failed failed" else "Done", style = MaterialTheme.typography.bodyMedium, color = if (failed > 0 || library.message != null) Px.Need else Px.Dim, modifier = Modifier.weight(1f))
            }
        }
        // How far the whole batch has come: the games finished, plus how much of the one moving now.
        // Sent and waiting on RomM to take it in has no known end, so the bar keeps moving instead.
        if (now != null && now.checking) WorkingBar()
        else if (now != null && all.isNotEmpty()) PixelBar((all.count { it.done } + now.percent / 100f) / all.size, Modifier.fillMaxWidth())
    }
}

// ---------------------------------------------------------------------------------------- home

/** One emulator on the home screen: its own icon and name, how many games have been played in it, and a mark only when it wants the user. */
@Composable
private fun EmulatorChip(found: InstalledEmulator, mine: List<Game>, loading: Boolean, link: Link, paused: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val needs = mine.count { it.standing == Standing.NEEDS }
    val wants = needs > 0 || link != Link.READY
    Row(
        Modifier.padding(end = 6.dp, bottom = 6.dp).height(50.dp)
            .pixelPanel(Px.Panel, border = if (focused) Px.Focus else if (wants) Px.Need else Px.Rim, borderWidth = if (focused) 5.dp else 3.dp)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        found.icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(24.dp)) }
        Text(found.label.uppercase(), color = Px.Ink, fontFamily = HeadFont, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        when {
            link != Link.READY -> Text(link.words.uppercase(), color = Px.Need, fontFamily = HeadFont, fontSize = 13.sp)
            needs > 0 -> Badge(PxIcon.Alert, Tone.NEEDS)
            paused -> Badge(PxIcon.Pause, Tone.NEEDS)
            // No count until the games have been read: a nought here would be a wrong answer, not an empty one.
            loading -> Unit
            else -> Text(mine.size.toString(), color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
        }
    }
}

/**
 * One game in the row of those played lately: its cover at its own shape, its name, and under that its
 * system and when it was last played. A mark sits on the cover only when something is not as it should be.
 */
@Composable
private fun RecentCover(engine: Engine, game: Game, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val picture by produceState<ImageBitmap?>(null, game.key) { value = withContext(Dispatchers.IO) { engine.library.cover(game.face) } }
    val shown = picture
    val shape = shown?.let { (it.width.toFloat() / it.height).coerceIn(0.55f, 1.5f) } ?: 1f
    Column(
        // As wide as its cover, but never too narrow for a name to be read under it.
        Modifier.width((124 * shape).coerceIn(140f, 186f).dp).clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // Every cover stands on the same line, whatever its shape, in the middle of its place, with its name centred under it.
        Box(Modifier.fillMaxWidth().height(124.dp), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.height(124.dp).aspectRatio(shape, matchHeightConstraintsFirst = true)) {
                if (shown != null) Image(shown, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Box(Modifier.fillMaxSize().pixelPanel(Px.Panel, shadow = false, borderWidth = 0.dp), contentAlignment = Alignment.Center) {
                    PixelIcon(if (Systems.of(game.system)?.disc == true) PxIcon.Disc else PxIcon.Cart, 40.dp, Px.Dim)
                }
                Box(Modifier.fillMaxSize().pixelPanel(Color.Transparent, border = if (focused) Px.Focus else Px.Rim, borderWidth = if (focused) 5.dp else 3.dp))
                when (game.standing) {
                    Standing.NEEDS -> Box(Modifier.align(Alignment.TopEnd)) { Badge(PxIcon.Alert, Tone.NEEDS, 24.dp) }
                    Standing.LOCAL -> Box(Modifier.align(Alignment.TopEnd)) { Badge(PxIcon.Warn, Tone.SOFT, 24.dp) }
                    else -> Unit
                }
            }
        }
        Text(shortTitle(game.title), style = MaterialTheme.typography.bodyMedium, color = Px.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 9.dp))
        val system = Systems.of(game.system)?.name ?: game.system.uppercase()
        val (word, colour) = when (game.standing) {
            Standing.NEEDS -> "needs you" to Px.Need
            Standing.LOCAL -> "not on RomM" to Px.AccentSoft
            Standing.WAITING -> "waiting" to Px.Dim
            else -> short(game.at) to Px.Dim
        }
        Text("$system · $word", style = MaterialTheme.typography.bodySmall, color = colour, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * The top of the home screen: the game last played, how it stands, and the mascot at home beside it
 * saying how sync stands. Where there is room its words are in a speech box; where there is not, they
 * are a line under the game's.
 */
@Composable
private fun HomeHero(engine: Engine, game: Game?, loading: Boolean, alone: Boolean, mood: Mood, say: String, needs: Boolean, fraction: Float?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val picture by produceState<ImageBitmap?>(null, game?.key) { value = game?.let { withContext(Dispatchers.IO) { engine.library.cover(it.face) } } }
    // The glow behind the glass takes its colour from this cover.
    LaunchedEffect(picture) { Px.glow = picture?.let { withContext(Dispatchers.Default) { tintOf(it) } } }
    val kept by produceState(0, game?.key, game?.at) { value = withContext(Dispatchers.IO) { game?.keys.orEmpty().sumOf { key -> runCatching { engine.ledger.record(key)?.versions?.size ?: 0 }.getOrDefault(0) } } }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(end = 6.dp, bottom = 10.dp)) {
        val roomy = maxWidth >= 760.dp
        Row(
            Modifier.fillMaxWidth().pixelPanel(Px.Panel, border = if (focused) Px.Focus else Px.Rim, borderWidth = if (focused) 5.dp else 3.dp)
                .then(if (game != null) Modifier.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick) else Modifier)
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            // The card is as tall with nothing in it as with a game, so the page does not jump when the games arrive.
            Box(Modifier.size(if (game != null) 116.dp else 0.dp, 116.dp), contentAlignment = Alignment.Center) { if (game != null) Cover(engine, game.face, 116.dp, fit = true) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (game != null) {
                    Text("LAST PLAYED", color = Px.Accent, fontFamily = HeadFont, fontSize = 13.sp)
                    Text(shortTitle(game.title), color = Px.Ink, fontFamily = ArcadeFont, fontSize = 18.sp, lineHeight = 24.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text((Systems.of(game.system)?.name ?: game.system.uppercase()) + " · " + Emulators.nameOf(engine.library.saveOwner(game.face)), style = MaterialTheme.typography.bodyMedium, color = Px.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val versions = if (kept > 1) " · $kept versions kept" else ""
                    val (line, colour) = when (game.standing) {
                        Standing.NEEDS -> "Needs you: a save was held back" to Px.Need
                        Standing.LOCAL -> "Only on this device: the game is not on RomM" to Px.AccentSoft
                        Standing.WAITING -> "Waiting to sync$versions" to Px.Ink
                        Standing.SERVER -> "Kept on RomM, off this device" to Px.Ink
                        // With no server nothing has been synced: the save is kept, with its versions, on this device.
                        Standing.SYNCED -> (if (alone) "Kept on this device" else "Synced") + " · saved ${ago(game.at)}$versions" to Px.Ink
                        null -> "" to Px.Ink
                    }
                    if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium, color = colour, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else if (!loading) Text("NOTHING PLAYED YET", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
                if (!roomy) Text(say, style = MaterialTheme.typography.bodyMedium, color = if (needs) Px.Need else Px.Dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (roomy) Speech(say, Modifier.width(230.dp))
            MascotAtHome(mood, picture, fraction, Modifier.align(Alignment.Bottom))
        }
    }
}

/** The everyday screen: how sync stands, the games played most recently, and the emulators being looked after. */
@Composable
fun HomeScreen(engine: Engine, open: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by engine.snapshot.collectAsState()
    val library by engine.library.flow.collectAsState()
    val entries = rememberEntries(engine)
    val store = engine.store
    var pausedAll by remember { mutableStateOf(store.pausedAll) }
    var tick by remember { mutableIntStateOf(0) }
    val installed = remember(tick) { Emulators.installed(context) }
    LaunchedEffect(Unit) { SyncService.ensureRunning(context); engine.library.refreshSoon(); while (true) { delay(30_000); tick++ } }
    val missing = remember(snapshot, tick) { optionalMissing(context) }
    val stateStatuses by engine.states.collectAsState()
    // Null until the games have been read once: an app that has only just opened has not found "nothing".
    val loaded by produceState<List<Game>?>(null, entries, tick, stateStatuses) { value = withContext(Dispatchers.IO) { engine.games(entries, null, playedOnly = true).playedFirst() } }
    val games = loaded.orEmpty()
    val loading = loaded == null
    val recent = games.filter { it.at > 0 }.take(12)
    val picked = installed.filter { engine.chosen(it.emulator.id) }
    val others = installed.filter { !engine.chosen(it.emulator.id) }
    val waiting = snapshot.needUser.size
    // How sync stands, and only that: every word here is something the Sync button beside it governs.
    // A game whose saves are only on this device because RomM does not have the game is not a sync failure, and is not counted here.
    val (icon, tone, word) = when {
        snapshot.running -> Triple(PxIcon.Sync, Tone.QUIET, "Syncing")
        // A game was only just closed: its save is left alone for a minute before it is read.
        snapshot.settling && !pausedAll -> Triple(PxIcon.Clock, Tone.QUIET, "Waiting")
        snapshot.awaitingFirstSync -> Triple(PxIcon.Server, Tone.NEEDS, "Start")
        waiting > 0 -> Triple(PxIcon.Alert, Tone.NEEDS, "$waiting")
        pausedAll -> Triple(PxIcon.Pause, Tone.NEEDS, "Paused")
        snapshot.localOnly -> Triple(PxIcon.Check, Tone.FINE, "Local")
        snapshot.problem != null -> Triple(PxIcon.Wifi, Tone.QUIET, "Offline")
        else -> Triple(PxIcon.Check, Tone.FINE, "Synced")
    }

    // One short cheer when a pass has just sent or fetched something, then back to how things stand.
    var cheer by remember { mutableStateOf(false) }
    var wasRunning by remember { mutableStateOf(false) }
    LaunchedEffect(snapshot.running) {
        val moved = snapshot.statuses.any { it.state == GameState.SENT || it.state == GameState.RECEIVED }
        if (wasRunning && !snapshot.running && moved && waiting == 0) { cheer = true; delay(2_600); cheer = false }
        wasRunning = snapshot.running
    }
    val moving = library.active.firstOrNull()
    val mood = when {
        moving != null -> Mood.CARRY
        snapshot.running -> Mood.WORKING
        cheer -> Mood.DONE
        tone == Tone.NEEDS && !pausedAll -> Mood.ALERT
        pausedAll || snapshot.problem != null -> Mood.ASLEEP
        // Nothing to do: it plays.
        else -> Mood.PLAY
    }
    // What the mascot says: the same thing its mood shows, in words, for anyone who does not read faces.
    val saves = games.sumOf { it.saves.size }
    val localOnly = games.count { it.standing == Standing.LOCAL }
    val say = when {
        moving != null -> "Moving games: ${library.transfers.count { it.done } + 1} of ${library.transfers.size}."
        snapshot.running -> if (snapshot.localOnly) "Checking your saves." else "Syncing your saves."
        snapshot.settling && !pausedAll -> "A game just closed. Giving it a minute."
        snapshot.awaitingFirstSync -> "Ready for the first sync."
        waiting > 0 -> if (waiting == 1) "1 save needs you." else "$waiting saves need you."
        pausedAll -> "Sync is paused."
        snapshot.localOnly -> "$saves saves are safe on this device."
        snapshot.problem != null -> "RomM is out of reach. I'll keep trying."
        localOnly > 0 -> "$saves saves are safe. $localOnly only on this device."
        loading -> "Looking at your saves."
        saves == 0 -> "Play something. I'll look after the save."
        else -> "All $saves saves are safe. My turn."
    }
    // How far along, when the work has a known end: games being moved do, a sync pass does not.
    val fraction = if (moving != null && !moving.checking) (library.transfers.count { it.done } + moving.percent / 100f) / library.transfers.size.coerceAtLeast(1) else null

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // The top line: the app's name, one search over every emulator's games, and the four things that can be pressed.
        var query by remember { mutableStateOf("") }
        val words = query.trim().lowercase()
        val searching = words.length >= 2
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("PIXELRELAY", color = Px.Ink, fontFamily = ArcadeFont, fontSize = 18.sp, maxLines = 1)
            Box(Modifier.size(width = 10.dp, height = 20.dp).pixelPanel(Px.Accent, shadow = false, borderWidth = 0.dp))
            SearchField(query, { query = it }, Modifier.weight(1f).padding(start = 8.dp))
            if (pausedAll) PixelButton("Resume", {
                pausedAll = false; store.pausedAll = false
                engine.activity.add("Sync resumed on this device.")
                scope.background { engine.sync() }
            }, icon = PxIcon.Check)
            else PixelButton("Sync", { scope.background { engine.sync() } }, icon = PxIcon.Sync)
            IconButton(PxIcon.Server, { open(if (snapshot.localOnly) "server" else "romm") }, word = "RomM", dot = snapshot.localOnly)
            IconButton(PxIcon.Clock, { open("history") })
            IconButton(PxIcon.Gear, { open("settings") }, dot = missing > 0 && store.dismissed("optional") != missing)
        }

        // Typing replaces the page with what was found.
        if (searching) {
            val everything by produceState<List<Game>?>(null, entries) { value = withContext(Dispatchers.IO) { engine.games(entries, null).filter { !it.orphan } } }
            val matches = remember(words, everything) { everything.orEmpty().filter { words in it.title.lowercase() }.sortedWith(compareBy({ !it.played }, { it.title.lowercase() })).take(300) }
            Heading("Found", if (everything == null) "" else matches.size.toString())
            if (matches.isEmpty()) Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                Mascot(if (everything == null) Mood.WORKING else Mood.ASLEEP, 64.dp)
                Text(if (everything == null) "LOOKING" else "NO MATCH", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
            }
            else LazyVerticalGrid(GridCells.Adaptive(132.dp), Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(matches, key = { it.key }) { game -> GameTile(engine, game) { open("game|" + game.key) } }
            }
            return@Column
        }
        val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
        // The page starts at its top once the games have loaded in above the emulators.
        val grid = rememberLazyGridState()
        LaunchedEffect(recent.isNotEmpty()) { grid.scrollToItem(0) }
        LazyVerticalGrid(GridCells.Adaptive(190.dp), Modifier.weight(1f).fillMaxWidth(), state = grid, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(span = full) { HomeHero(engine, recent.firstOrNull(), loading, snapshot.localOnly, mood, say, tone == Tone.NEEDS, fraction) { recent.firstOrNull()?.let { open("game|" + it.key) } } }
            if (snapshot.awaitingFirstSync) item(span = full) { FirstSyncCard(engine) }
            // Saves held back because the app cannot yet see where this RetroArch keeps its saves: said once,
            // with what to do, so a new device never looks as if sync were broken.
            val held = snapshot.statuses.count { it.state == GameState.WAITING_FOR_EMULATOR && it.path == null && !Engine.onCard(it.platform) }
            if (held > 0) item(span = full) {
                PixelCard(Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Badge(PxIcon.Clock, Tone.QUIET, 26.dp)
                        Text(
                            (if (held == 1) "1 save is waiting on RomM. " else "$held saves are waiting on RomM. ") + "Open any game once in RetroArch and " + (if (held == 1) "it arrives." else "they arrive."),
                            style = MaterialTheme.typography.bodyMedium, color = Px.Ink, modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            items(snapshot.needUser, key = { "need:" + it.key }, span = { GridItemSpan(maxLineSpan) }) { AttentionCard(engine, it, snapshot.running, mascot = false) }
            if (library.transfers.isNotEmpty() || library.message != null) item(span = full) { TransferCard(engine, library, mascot = false) }
            if (recent.size > 1) {
                item(span = full) { Heading("Recently played") }
                item(span = full) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(recent.drop(1), key = { it.key }) { game -> RecentCover(engine, game) { open("game|" + game.key) } }
                    }
                }
            }
            item(span = full) { Heading("Emulators") }
            items(picked, key = { it.emulator.id }) { found ->
                val id = found.emulator.id
                EmulatorChip(found, games.filter { engine.library.saveOwner(it.face) == id }, loading, engine.linkOf(context, found), pausedAll || store.paused(id)) { open("emu|$id") }
            }
            if (others.isNotEmpty() || picked.isEmpty()) item {
                val source = remember { MutableInteractionSource() }
                val focused by source.collectIsFocusedAsState()
                Row(
                    Modifier.padding(end = 4.dp, bottom = 4.dp).height(50.dp).pixelPanel(Color.Transparent, border = if (focused) Px.Focus else Px.Rim, shadow = false, borderWidth = if (focused) 4.dp else 2.dp)
                        .clickable(interactionSource = source, indication = null, role = Role.Button) { open("emulators") }.padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    PixelIcon(PxIcon.Plus, 16.dp, Px.Dim)
                    Text("ADD", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(others.size.toString(), color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------- one emulator

/**
 * One emulator, as its own place: the games played in it. Its sections run down the left and differ
 * by emulator: RetroArch's are its systems; a PS2 emulator's are its memory cards and save states.
 * Across the top, how those games stand: synced, waiting, local, kept on RomM. Those cut across
 * every section, so they are filters, not folders.
 */
@Composable
fun EmulatorScreen(engine: Engine, id: String, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by engine.snapshot.collectAsState()
    val entries = rememberEntries(engine)
    val store = engine.store
    val found = remember { Emulators.installed(context).firstOrNull { it.emulator.id == id } }
    val link = remember(snapshot) { found?.let { engine.linkOf(context, it) } ?: Link.NOT_YET }
    var paused by remember { mutableStateOf(store.paused(id)) }
    // Every game on this device for this emulator, A to Z. Orphan saves are not games: they are on the folder page.
    val stateStatuses by engine.states.collectAsState()
    val all by produceState(emptyList<Game>(), entries, stateStatuses) {
        value = withContext(Dispatchers.IO) { engine.games(entries, id).filter { !it.orphan }.sortedBy { it.title.lowercase() } }
    }
    val played = remember(all) { all.playedFirst() }
    val local = remember(played) { played.filter { it.standing == Standing.LOCAL } }
    val needs = remember(played) { played.filter { it.standing == Standing.NEEDS } }
    // Which games are being looked at: the played ones, all of them, or the ones a filter picks out.
    val placeKept = remember(id) { sticky("emu:$id:games", "played") }
    var place by remember { mutableStateOf(placeKept.value) }
    var query by remember { mutableStateOf("") }
    val searching = query.trim().length >= 2
    val picked by engine.library.picked.collectAsState()
    val mine = when (place) {
        "all" -> all
        Standing.LOCAL.name -> local
        Standing.NEEDS.name -> needs
        else -> played
    }
    // A local game can be fixed from here when its file is on this device: that file is what goes to RomM.
    val fixable = remember(local) { uploadable(local.flatMap { it.entries }).distinctBy { it.key } }
    val canFix = remember(fixable) { fixable.map { it.key }.toSet() }
    val chosenGames = fixable.filter { it.key in picked }
    val card = id in Engine.CARD_EMULATORS
    fun systems(list: List<Game>) = list.groupBy { it.system }.toList().sortedByDescending { it.second.size }
        .map { (system, games) -> Triple(system, if (system == Library.OTHER_SAVES) "Other" else Systems.name(system), games as List<Game>?) }
        .sortedBy { it.first == Library.OTHER_SAVES }
    // Each section: its key, its name, its games (null for one that is seen but not synced yet).
    val sections: List<Triple<String, String, List<Game>?>> = when {
        place == "all" -> systems(mine)
        card -> engine.cardPaths(id).let { paths ->
            // One section per card in a slot; a game is on the card its save is on, and unplayed games are on the first.
            if (paths.size < 2) listOf(Triple("card1", "Card 1", mine as List<Game>?))
            else paths.mapIndexed { index, path ->
                Triple("card${index + 1}", "Card ${index + 1}", mine.filter { game -> game.saves.any { it.first.status?.path == path } || (index == 0 && game.saves.none { it.first.status?.path in paths }) } as List<Game>?)
            }
        } + Triple("states", "States", null)
        // RetroArch's save states are synced: the section lists the games that have any.
        place == "played" -> listOf(Triple("recent", "Recent", mine.filter { it.at > 0 }.sortedByDescending { it.at }.take(12) as List<Game>?)) + systems(mine) +
            Triple("states", "States", mine.filter { it.stateCount > 0 }.sortedByDescending { it.stateAt } as List<Game>?)
        else -> listOf(Triple("all", "All", mine as List<Game>?)) + systems(mine)
    }
    val chosenKept = remember(id) { sticky("emu:$id:section", if (card) "card1" else "recent") }
    var chosen by remember { mutableStateOf(chosenKept.value) }
    val current = sections.firstOrNull { it.first == chosen && it.third != null } ?: sections.firstOrNull() ?: Triple("none", "Games", emptyList<Game>())
    LaunchedEffect(place, chosen) { placeKept.value = place; chosenKept.value = chosen }
    // The first time Local is opened, every game that can be fixed starts ticked; after that the ticks are the user's.
    LaunchedEffect(place, fixable.size) {
        val once = sticky("emu:$id:ticked", "")
        if (place == Standing.LOCAL.name && fixable.isNotEmpty() && once.value.isEmpty()) { engine.library.toggle(fixable.map { it.key }, true); once.value = "yes" }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelButton("Back", back, primary = false, icon = PxIcon.Left)
            found?.icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(30.dp)) }
            Text((found?.label ?: Emulators.nameOf(id)).uppercase(), style = MaterialTheme.typography.titleLarge, color = Px.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (snapshot.running && !paused) Mascot(Mood.WORKING, 26.dp)
            IconButton(PxIcon.Folder, { open("link|$id") }, dot = link != Link.READY)
            if (link == Link.READY && !snapshot.localOnly) PixelSwitch(!paused, { on ->
                paused = !on
                store.setPaused(id, !on)
                engine.activity.add(if (on) "${found?.label} sync resumed." else "${found?.label} sync paused.")
                scope.background { engine.sync() }
            }, onLabel = "ON", offLabel = "PAUSED")
        }
        if (found != null && link != Link.READY) {
            LinkCard(engine, found, open)
            return@Column
        }
        // Which games are shown. These choose among games; how a game's saves stand is the mark on its tile.
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            PlaceToggle(PxIcon.Save, "Played", played.size, place == "played" && !searching) { place = "played"; query = "" }
            PlaceToggle(PxIcon.Pad, "All", all.size, place == "all" && !searching) { place = "all"; query = "" }
            if (needs.isNotEmpty()) PlaceToggle(PxIcon.Alert, "Pick", needs.size, place == Standing.NEEDS.name && !searching, alert = true) { place = Standing.NEEDS.name; query = "" }
            if (local.isNotEmpty()) PlaceToggle(PxIcon.Warn, "Local", local.size, place == Standing.LOCAL.name && !searching, soft = true) { place = Standing.LOCAL.name; query = "" }
            // Finds a game by name among all of this emulator's games, whichever of them are being shown.
            SearchField(query, { query = it }, Modifier.weight(1f).padding(start = 6.dp))
        }
        // Why a game is local, and the fix: tick the games, and they go to RomM; their saves follow by themselves.
        if (place == Standing.LOCAL.name && !searching && !snapshot.localOnly) Row(
            Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel).padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Badge(PxIcon.Warn, Tone.SOFT, 26.dp)
            Column(Modifier.weight(1f)) {
                Text("These games are not on RomM, so their saves stay here", style = MaterialTheme.typography.bodyMedium, color = Px.Ink)
                Text("${chosenGames.size} of ${fixable.size} ticked · ${size(chosenGames.sumOf { it.sizeBytes })}", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
            }
            if (fixable.isNotEmpty()) {
                PixelButton(if (chosenGames.size == fixable.size) "None" else "All", { engine.library.toggle(fixable.map { it.key }, chosenGames.size != fixable.size) }, primary = false)
                PixelButton(if (chosenGames.size == 1) "Add 1 game" else "Add ${chosenGames.size} games", { open("romm|needed") }, enabled = chosenGames.isNotEmpty(), icon = PxIcon.Upload)
            }
        }
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LazyColumn(Modifier.width(210.dp).fillMaxHeight().pixelPanel(Px.Bg, shadow = false).padding(vertical = 4.dp)) {
                items(sections, key = { it.first }) { (key, name, list) ->
                    val need = list?.count { it.standing == Standing.NEEDS } ?: 0
                    SideLine(
                        name, if (list == null) "Soon" else list.size.toString(),
                        // While searching, no section is the chosen one: the results come from all of them.
                        on = key == current.first && !searching, alert = need > 0, dim = list == null,
                        onClick = if (list == null) null else { { chosen = key; query = "" } },
                    )
                }
            }
            val words = query.trim().lowercase()
            // Search looks through every game of this emulator, played ones first.
            val matches = remember(words, all) { if (words.length < 2) emptyList() else all.filter { words in it.title.lowercase() }.sortedBy { !it.played }.take(300) }
            val shown = if (searching) matches else current.third.orEmpty()
            val grid = rememberLazyGridState()
            LaunchedEffect(place, current.first, searching, words) { grid.scrollToItem(0) }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Heading(if (searching) "Found" else current.second, shown.size.toString())
                val ticking = place == Standing.LOCAL.name && !searching
                // Nothing to show: the mascot says so, asleep, so an empty list never looks like a broken one.
                if (shown.isEmpty()) Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                    Mascot(Mood.ASLEEP, 64.dp)
                    Text(if (searching) "NO MATCH" else "NOTHING YET", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
                }
                else LazyVerticalGrid(GridCells.Adaptive(132.dp), Modifier.weight(1f).fillMaxWidth(), state = grid, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(shown, key = { it.key }) { game ->
                        // Every file of the game that can be sent: one, or one per disc.
                        val sendable = game.entries.mapNotNull { it.game?.key }.distinct().filter { it in canFix }
                        // Under Local, a game whose file can be sent has a tick box; tapping the tile still opens it.
                        if (ticking && sendable.isNotEmpty()) GameTile(engine, game, ticked = sendable.all { it in picked }, onTick = { engine.library.toggle(sendable, !sendable.all { it in picked }) }) { open("game|" + game.key) }
                        else GameTile(engine, game) { open("game|" + game.key) }
                    }
                }
            }
            // A long A-to-Z list gets letters down its edge: pressing one jumps there.
            if (place == "all" && !searching && shown.size > 60) {
                fun letter(game: Game) = game.title.trim().firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' } ?: '#'
                val firsts = remember(shown) { shown.withIndex().groupBy({ letter(it.value) }, { it.index }).mapValues { it.value.first() } }
                Column(Modifier.width(34.dp).fillMaxHeight().padding(top = 28.dp).pixelPanel(Px.Bg, shadow = false, borderWidth = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    for (mark in listOf('#') + ('A'..'Z')) {
                        val at = firsts[mark]
                        Box(
                            Modifier.weight(1f).fillMaxWidth().then(if (at != null) Modifier.clickable(role = Role.Button) { scope.launch { grid.scrollToItem(at) } } else Modifier),
                            contentAlignment = Alignment.Center,
                        ) { Text(mark.toString(), color = if (at != null) Px.Ink else Px.PanelHi, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 11.sp, maxLines = 1) }
                    }
                }
            }
        }
    }
}

/** One line of what an emulator is linked to: a name, a count, the path, how it was found, and one button. */
@Composable
private fun LinkLine(done: Boolean, name: String, count: String, path: String, how: String?, action: String?, primary: Boolean = false, onClick: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { if (done) Badge(PxIcon.Check, Tone.FINE, 22.dp) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name.uppercase(), style = MaterialTheme.typography.titleMedium, color = if (done) Px.Ink else Px.Dim)
                Text(count, style = MaterialTheme.typography.bodySmall, color = Px.Dim)
            }
            if (path.isNotEmpty()) Text(path, style = TechText, color = if (done) Px.Ink else Px.Dim)
        }
        if (how != null) Word(how)
        if (action != null) PixelButton(action, onClick, primary = primary)
    }
}

/**
 * What one emulator is linked to: its saves, its games, its save states. Each line shows the path in
 * full and how the app came by it: read from the emulator's own settings, found by looking, or picked.
 */
@Composable
fun LinkCard(engine: Engine, found: InstalledEmulator, open: (String) -> Unit) {
    val context = LocalContext.current
    val store = engine.store
    val id = found.emulator.id
    val library by engine.library.flow.collectAsState()
    val snapshot by engine.snapshot.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    var looked by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { delay(1_500); tick++ } }
    val unlocked = remember(tick) { ProtectedAccess.paired(context) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val path = uri?.let(Emulators::pathOf)
        if (path != null && File(path).isDirectory) { engine.useSavesFolder(path); store.setText("src:saves", "picked"); tick++ }
    }
    if (id == Engine.RETROARCH) LaunchedEffect(Unit) {
        // A folder found by looking is used straight away; it is shown, with Change beside it.
        if (store.savesFolder == null) withContext(Dispatchers.IO) { Folders.detect() }?.let { engine.useSavesFolder(it.path) }
        looked = true
        tick++
    }
    val games = remember(library.games) { library.games.count { it.here && engine.library.owner(it.system) == id } }
    val folders = engine.library.romsRoots.joinToString("\n") { it.path }
    PixelCard(Modifier.fillMaxWidth()) {
        if (id == Engine.RETROARCH) {
            val saves = remember(tick) { store.savesFolder }
            val count = remember(saves) { saves?.let { SaveScanner.scan(File(it)).saves.size } ?: 0 }
            val told = engine.library.retroArchSaves
            when {
                saves != null -> LinkLine(true, "Saves", count.toString(), saves, engine.library.savesSource(), "Change") { picker.launch(null) }
                !looked -> LinkLine(false, "Saves", "", "", null, null)
                else -> LinkLine(false, "Saves", "0", "", null, "Pick", primary = true) { picker.launch(null) }
            }
            // RetroArch says it saves somewhere else than the folder in use.
            if (told != null && saves != null && told != saves && File(told).isDirectory) {
                LinkLine(false, "Moved", "", told, "Read", "Use") { engine.useSavesFolder(told); store.setText("src:saves", "read"); tick++ }
            }
            LinkLine(games > 0, "Games", games.toString(), folders, if (games > 0) "Found" else null, if (games > 0) "Change" else "Add") { open("folders") }
            // Save states: where they are, and how many, once any have been made.
            val stateStatuses by engine.states.collectAsState()
            val statesAt = remember(tick) { engine.statesRoot()?.path }
            // A core that is a whole emulator in itself keeps that emulator's own folders: each is shown where it is.
            for (core in SaveSources.under(Engine.RETROARCH)) {
                val at = remember(tick / 4, saves) { (engine.treeOf(core) as? io.github.anakin06labs.pixelrelay.core.FileTree)?.path?.takeIf { File(it).isDirectory } } ?: continue
                LinkLine(true, core.label ?: core.id, snapshot.statuses.count { it.source == core.id && it.path != null }.toString(), at, "Found", null)
            }
            if (statesAt != null) LinkLine(true, "States", stateStatuses.count { it.path != null }.toString(), statesAt, if (statesAt == engine.library.retroArchStates) "Read" else "Found", null)
            else LinkLine(false, "States", "0", engine.library.retroArchStates.orEmpty(), null, null)
            if (saves == null && looked) PixelButton("Open", { Emulators.open(context, found.packageName) }, primary = false, icon = PxIcon.Right, iconAfter = true)
            if (!unlocked && told == null) LinkLine(false, "Settings", "", "", null, "Unlock") { open("pairing") }
        } else if (id in Engine.CARD_EMULATORS) {
            val seen = store.flag("cardSeen:$id")
            when {
                !unlocked -> LinkLine(false, "Card 1", "", "", null, "Unlock", primary = true) { open("pairing") }
                snapshot.localOnly -> LinkLine(false, "Card 1", "", "", null, "RomM", primary = true) { open("server") }
                !seen -> LinkLine(false, "Card 1", "0", "", null, "Open", primary = true) { Emulators.open(context, found.packageName) }
                // Every card the emulator has in a slot, with the games whose saves are on it.
                else -> engine.cardPaths(id).ifEmpty { listOf("") }.forEachIndexed { index, path ->
                    val count = if (path.isEmpty()) snapshot.statuses.count { Engine.onCard(it.platform) } else snapshot.statuses.count { it.path == path }
                    LinkLine(true, "Card ${index + 1}", count.toString(), path, "Read", null)
                }
            }
            LinkLine(games > 0, "Games", games.toString(), folders, if (games > 0) "Found" else null, if (games > 0) "Change" else "Add") { open("folders") }
            LinkLine(false, "States", "Soon", "", null, null)
            if (unlocked) LinkLine(true, "Unlock", "", "", null, "Manage") { open("pairing") }
        } else if (SaveSources.under(id).isNotEmpty()) {
            // Any described emulator: where its saves are, and how many games have one.
            val source = SaveSources.under(id).first()
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                uri?.let(Emulators::pathOf)?.takeIf { File(it).isDirectory }?.let { store.setText("src:$id", it); tick++ }
            }
            val tree by produceState<io.github.anakin06labs.pixelrelay.core.SaveTree?>(null, tick / 4, unlocked) { value = withContext(Dispatchers.IO) { engine.treeOf(source) } }
            val count = snapshot.statuses.count { it.source == source.id && it.path != null }
            when {
                engine.stopped(source) -> LinkLine(false, "Saves", "", "${found.label} keeps its saves differently since its last update. They are left alone until PixelRelay is updated.", null, null)
                source.protected && !unlocked -> LinkLine(false, "Saves", "", "", null, "Unlock", primary = true) { open("pairing") }
                tree != null -> LinkLine(true, "Saves", count.toString(), tree!!.path, if (source.protected) "Read" else if (store.text("src:$id") != null) "Picked" else "Found", if (source.protected) null else "Change") { picker.launch(null) }
                source.protected -> LinkLine(false, "Saves", "0", "", null, "Open", primary = true) { Emulators.open(context, found.packageName) }
                else -> LinkLine(false, "Saves", "0", "", null, "Pick", primary = true) { picker.launch(null) }
            }
            LinkLine(games > 0, "Games", games.toString(), folders, if (games > 0) "Found" else null, if (games > 0) "Change" else "Add") { open("folders") }
            if (snapshot.localOnly) LinkLine(false, "RomM", "", "", null, "RomM", primary = true) { open("server") }
            LinkLine(false, "States", "Soon", "", null, null)
            if (source.protected && unlocked) LinkLine(true, "Unlock", "", "", null, "Manage") { open("pairing") }
        } else {
            LinkLine(false, "Saves", "Soon", "", null, null)
            LinkLine(games > 0, "Games", games.toString(), folders, if (games > 0) "Found" else null, if (games > 0) "Change" else "Add") { open("folders") }
        }
    }
}

/** An emulator's links, after setup: the same card, reached from the folder button on its page. */
@Composable
fun LinkScreen(engine: Engine, id: String, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val found = remember { Emulators.installed(context).firstOrNull { it.emulator.id == id } }
    Page(found?.label ?: Emulators.nameOf(id), back) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (found != null) LinkCard(engine, found, open)
            // Saves whose game is nowhere, on this device or on RomM. They are not games, so they are listed
            // here, with the folders, and nowhere else. They are left exactly as they are.
            val entries = rememberEntries(engine)
            val orphans by produceState(emptyList<Game>(), entries) { value = withContext(Dispatchers.IO) { engine.games(entries, id, playedOnly = true).filter { it.orphan }.sortedBy { it.title.lowercase() } } }
            if (orphans.isNotEmpty()) {
                Heading("Saves with no game", orphans.size.toString())
                Text("Their games are not on this device or on RomM. They are left as they are.", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                for (orphan in orphans) for ((save, _) in orphan.saves) Text(save.status?.path ?: orphan.title, style = TechText, color = Px.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The folders games are read from. More than one can be linked: another card, or one emulator's own folder. */
@Composable
fun FoldersScreen(engine: Engine, back: () -> Unit) {
    val library by engine.library.flow.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let(Emulators::pathOf)?.let { engine.library.addFolder(it); tick++ } }
    val roots = remember(tick, library.games) { engine.library.romsRoots }
    Page("Games", back) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (root in roots) {
                val count = library.games.count { it.local?.path?.startsWith(root.path + "/") == true }
                PixelCard(Modifier.fillMaxWidth()) { LinkLine(count > 0, "Folder", count.toString(), root.path, null, "Remove") { engine.library.removeFolder(root.path); tick++ } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PixelButton("Add", { picker.launch(null) }, primary = roots.isEmpty(), icon = PxIcon.Folder)
                if (roots.isEmpty()) PixelButton("Make", {
                    val made = File(android.os.Environment.getExternalStorageDirectory(), "ROMs")
                    if (made.isDirectory || made.mkdirs()) { engine.library.addFolder(made.path); tick++ }
                }, primary = false)
            }
        }
    }
}

/** Picking emulators after setup: the same tiles. */
@Composable
fun EmulatorsScreen(engine: Engine, back: () -> Unit) {
    var refresh by remember { mutableIntStateOf(0) }
    Page("Emulators", back) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EmulatorPicker(engine, refresh) { refresh++; engine.library.refresh() }
        }
    }
}

// ------------------------------------------------------------------------------- RomM manager

/** One of the two lists of the RomM screen, as a tall tab. The chosen one is white with an orange foot, so it cannot be missed. */
@Composable
private fun BigTab(icon: PxIcon, word: String, count: Int, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column(
        modifier.padding(end = 4.dp, bottom = 4.dp)
            .pixelPanel(if (on) Px.Ink else Px.Panel, border = if (focused) Px.Focus else Px.Rim, shadow = !on, borderWidth = if (focused) 5.dp else 3.dp)
            .clickable(interactionSource = source, indication = null, role = Role.Tab, onClick = onClick),
    ) {
        Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val ink = if (on) Px.Edge else Px.Dim
            PixelIcon(icon, 24.dp, ink)
            Text(word.uppercase(), color = ink, fontFamily = HeadFont, fontSize = 22.sp, modifier = Modifier.weight(1f))
            Text(count.toString(), color = ink, fontFamily = BodyFont, fontSize = 24.sp)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).pixelPanel(if (on) Px.Accent else Px.Panel, border = if (on) Px.Accent else Px.Panel, shadow = false, borderWidth = 0.dp))
    }
}

/**
 * The game files, apart from the saves. Two lists that never mix: Send is what this device has and
 * RomM does not; Get is what RomM has and this device does not. A game that is in both places is
 * not listed, because there is nothing to do with it. Down the left, the systems of the chosen
 * list under the emulator that plays them; on the right, that system's games to tick.
 */
@Composable
fun RommScreen(engine: Engine, needed: Boolean, open: (String) -> Unit, back: () -> Unit) {
    val library by engine.library.flow.collectAsState()
    val entries = rememberEntries(engine)
    val picked by engine.library.picked.collectAsState()
    LaunchedEffect(Unit) { engine.library.refreshSoon() }
    // Reached from "unsent" on the home screen, the list is only the games that saves are waiting on.
    val toSend = remember(entries, needed) { entries.filter { it.onlyHere && (!needed || it.status?.state == GameState.NO_GAME) } }
    val toGet = remember(entries) { entries.filter { it.onlyServer } }
    val sendingKept = remember { sticky("romm:tab", "send") }
    var sending by remember { mutableStateOf(sendingKept.value == "send") }
    if (needed) sending = true
    val side = if (sending) toSend else toGet
    val context = LocalContext.current
    val installed = remember { Emulators.installed(context) }
    val bySystem = remember(side) { side.groupBy { it.system } }
    val names = remember { Emulators.known.associate { it.id to Emulators.nameOf(it.id) } }
    // Every system there is on the side being looked at, so nothing seems to have gone missing:
    // Send lists every system with games on this device; Get, every system RomM has.
    val everySystem = remember(entries, sending, needed) {
        if (needed) toSend.map { it.system }.distinct()
        else entries.filter { it.game != null && if (sending) it.game.here else it.game.onServer }.map { it.system }.distinct()
    }
    val groups = remember(everySystem) {
        everySystem.groupBy { engine.library.owner(it) }.toList().sortedBy { names[it.first] ?: "~" }
            .map { (owner, systems) -> owner to systems.sortedBy { Systems.name(it) } }
    }
    val chosenKept = remember(needed) { sticky("romm:system:$needed", "") }
    var chosen by remember { mutableStateOf(chosenKept.value.ifEmpty { null }) }
    LaunchedEffect(sending, chosen) { if (!needed) sendingKept.value = if (sending) "send" else "get"; chosenKept.value = chosen.orEmpty() }
    val ordered = groups.flatMap { it.second }
    val system = chosen?.takeIf { it in everySystem }
        ?: ordered.firstOrNull { id -> bySystem[id].orEmpty().any { it.key in picked } }
        ?: ordered.firstOrNull { it in bySystem } ?: ordered.firstOrNull()
    val list = remember(system, bySystem) { bySystem[system].orEmpty().sortedBy { it.title.lowercase() } }
    val movable = if (sending) uploadable(list) else downloadable(list)
    val ticked = (if (sending) uploadable(side) else downloadable(side)).filter { it.key in picked }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelButton("Back", back, primary = false, icon = PxIcon.Left)
            Text("ROMM", style = MaterialTheme.typography.titleLarge, color = Px.Ink, modifier = Modifier.weight(1f))
            IconButton(PxIcon.Folder, { open("folders") }, dot = engine.library.romsRoots.isEmpty())
            IconButton(PxIcon.Server, { open("server") }, dot = !engine.canUpload)
        }
        if (needed) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // What this short list is, in plain words. The way to everything else is beside it.
            Row(
                Modifier.weight(1f).padding(end = 4.dp, bottom = 4.dp).height(60.dp).pixelPanel(Px.Panel, shadow = false).padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Badge(PxIcon.Cart, Tone.QUIET, 30.dp)
                Column(Modifier.weight(1f)) {
                    Text("ADD GAMES", color = Px.Ink, fontFamily = HeadFont, fontSize = 22.sp)
                    Text("${toSend.size} saves sync once these are on RomM", style = MaterialTheme.typography.bodySmall, color = Px.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            PixelButton("All", { open("romm") }, primary = false, icon = PxIcon.Right, iconAfter = true)
        } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigTab(PxIcon.Upload, "Send", toSend.size, sending, Modifier.weight(1f)) { sending = true }
            BigTab(PxIcon.Download, "Get", toGet.size, !sending, Modifier.weight(1f)) { sending = false }
        }
        if (library.transfers.isNotEmpty() || library.message != null) TransferCard(engine, library)
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LazyColumn(Modifier.width(220.dp).fillMaxHeight().pixelPanel(Px.Bg, shadow = false).padding(bottom = 6.dp)) {
                for ((group, systems) in groups) {
                    item(key = "g:$group") { SideHead(installed.firstOrNull { it.emulator.id == group }, names[group] ?: "Other") }
                    items(systems, key = { "$group:$it" }) { id ->
                        val all = bySystem[id].orEmpty()
                        val count = all.size
                        val ticks = all.count { it.key in picked }
                        // How many of a system's games are ticked, so a selection made elsewhere is never a surprise.
                        SideLine(Systems.name(id), if (count == 0) "" else if (ticks > 0) "$ticks/$count" else count.toString(), on = id == system, done = count == 0, onClick = { chosen = id })
                    }
                }
                if (groups.isEmpty()) item { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { PixelIcon(if (library.loading) PxIcon.Clock else PxIcon.Check, 22.dp, Px.Dim) } }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (system != null) {
                    Heading(Systems.name(system), list.size.toString())
                    // Where this list comes from, and where it would go.
                    val folder = remember(system, library.games) {
                        list.firstNotNullOfOrNull { it.game?.local?.path }?.let { File(it).parent }
                            ?: engine.library.romsRoots.flatMap { root -> if (Systems.of(root.name) != null) listOf(root) else root.listFiles().orEmpty().toList() }.firstOrNull { it.isDirectory && Systems.canon(it.name) == system }?.path
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PixelIcon(if (sending) PxIcon.Handheld else PxIcon.Server, 14.dp, Px.Dim)
                        Text(if (sending) folder ?: "" else list.firstNotNullOfOrNull { it.game?.rom?.platform }.orEmpty(), style = TechText, color = Px.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        PixelIcon(PxIcon.Right, 12.dp, Px.Dim)
                        PixelIcon(if (sending) PxIcon.Server else PxIcon.Handheld, 14.dp, Px.Dim)
                        if (!sending) Text(folder ?: "", style = TechText, color = Px.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (list.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth().pixelPanel(Px.Panel, shadow = false), contentAlignment = Alignment.Center) {
                    if (!library.loading) Badge(PxIcon.Check, Tone.FINE, 44.dp)
                } else LazyColumn(Modifier.weight(1f).fillMaxWidth().pixelPanel(Px.Panel, shadow = false)) {
                    items(list, key = { it.key }) { entry ->
                        val game = entry.game!!
                        val can = movable.any { it.key == game.key }
                        val moving = library.transfer(game.key)?.takeIf { !it.done && it.error == null }
                        val source = remember { MutableInteractionSource() }
                        val focused by source.collectIsFocusedAsState()
                        Row(
                            Modifier.fillMaxWidth().pixelPanel(Color.Transparent, border = if (focused) Px.Focus else Color.Transparent, shadow = false, borderWidth = 3.dp)
                                .clickable(interactionSource = source, indication = null, enabled = can, role = Role.Checkbox) { engine.library.toggle(listOf(game.key), game.key !in picked) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(24.dp).pixelPanel(if (game.key in picked) Px.Ink else Px.PanelHi, border = if (can) Px.Dim else Px.Panel, shadow = false, borderWidth = 3.dp), contentAlignment = Alignment.Center) {
                                if (game.key in picked) PixelIcon(PxIcon.Check, 12.dp, Px.Edge)
                            }
                            Text(shortTitle(entry.title), style = MaterialTheme.typography.bodyMedium, color = if (can) Px.Ink else Px.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(if (moving != null) "${moving.percent}%" else size(game.sizeBytes), style = MaterialTheme.typography.bodySmall, color = if (moving != null) Px.Ink else Px.Dim)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val idle = library.active.isEmpty()
                    when {
                        !idle || ticked.isEmpty() -> Unit
                        sending && !engine.canUpload -> PixelButton("Allow", { open("server") }, icon = PxIcon.Key)
                        !sending && engine.library.romsRoots.isEmpty() -> PixelButton("Folder", { open("folders") }, icon = PxIcon.Folder)
                        sending -> PixelButton("Send ${ticked.size}", { engine.library.upload(ticked); engine.library.toggle(ticked.map { it.key }, false) }, icon = PxIcon.Upload)
                        else -> PixelButton("Get ${ticked.size}", { engine.library.download(ticked); engine.library.toggle(ticked.map { it.key }, false) }, icon = PxIcon.Download)
                    }
                    if (ticked.isNotEmpty()) Text(size(ticked.sumOf { it.sizeBytes }), style = MaterialTheme.typography.bodyMedium, color = Px.Dim)
                    Box(Modifier.weight(1f))
                    if (idle && movable.isNotEmpty()) {
                        PixelButton("All", { engine.library.toggle(movable.map { it.key }, true) }, primary = false)
                        if (ticked.isNotEmpty()) PixelButton("None", { engine.library.toggle(ticked.map { it.key }, false) }, primary = false)
                    }
                }
            }
        }
    }
}


// ----------------------------------------------------------------------------- which game is this?

/**
 * Where the user corrects the app: which of RomM's games a game file on this device is. The likeliest
 * are listed first; a search finds any other of its system. "None" says it is none of them, and "Auto"
 * hands the question back to the app. Only what this device shows changes: nothing is sent or removed.
 */
@Composable
fun MatchScreen(engine: Engine, key: String, back: () -> Unit) {
    val library by engine.library.flow.collectAsState()
    val file = library.games.firstOrNull { it.key == key }
    val name = file?.local?.stem ?: key
    val now: Long? = file?.rom?.id
    val byHand = file?.how == io.github.anakin06labs.pixelrelay.core.Linked.HAND
    // A game file can only be a game of its own system.
    val candidates = remember(library.games, file?.system) { library.games.filter { it.rom != null && it.system == file?.system }.distinctBy { it.rom!!.id } }
    fun parts(text: String) = shortTitle(text).lowercase().split(Regex("[^a-z0-9]+")).filter { it.length > 1 }.toSet()
    var query by remember { mutableStateOf("") }
    val words = query.trim().lowercase()
    val shown = remember(words, candidates, name) {
        val mine = parts(name)
        candidates.filter { words.length < 2 || words in it.rom!!.nameNoExtension.lowercase() }
            .sortedWith(compareBy({ -parts(it.rom!!.nameNoExtension).intersect(mine).size }, { it.rom!!.nameNoExtension.lowercase() })).take(200)
    }
    fun choose(id: Long?) { file?.let { engine.library.matchRom(it, id) }; back() }
    Page("Which game?", back) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Badge(PxIcon.Pad, Tone.QUIET, 26.dp)
            Text(file?.local?.fileName ?: key, style = TechText, color = Px.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            PixelButton("None", { choose(io.github.anakin06labs.pixelrelay.core.LinkLedger.NONE) }, primary = false)
            if (byHand) PixelButton("Auto", { choose(null) }, primary = false)
        }
        SearchField(query, { query = it }, Modifier.fillMaxWidth())
        if (shown.isEmpty()) Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            Mascot(Mood.ASLEEP, 64.dp)
            Text("NO MATCH", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
        }
        else LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(shown, key = { it.rom!!.id }) { game ->
                val source = remember { MutableInteractionSource() }
                val focused by source.collectIsFocusedAsState()
                val current = game.rom!!.id == now
                Row(
                    Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 2.dp)
                        .pixelPanel(if (current) Px.PanelHi else Px.Panel, border = if (focused) Px.Focus else if (current) Px.Ink else Px.Rim, shadow = false, borderWidth = if (focused) 4.dp else 2.dp)
                        .clickable(interactionSource = source, indication = null, role = Role.Button) { choose(game.rom!!.id) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The name RomM has for it: a file here may be called something else.
                    Text(game.rom!!.nameNoExtension, style = MaterialTheme.typography.bodyMedium, color = Px.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(Systems.name(game.system), style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                    if (current) Badge(PxIcon.Check, Tone.FINE, 22.dp)
                }
            }
        }
    }
}
