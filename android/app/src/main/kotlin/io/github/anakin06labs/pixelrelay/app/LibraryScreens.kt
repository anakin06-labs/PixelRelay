package io.github.anakin06labs.pixelrelay.app

import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import io.github.anakin06labs.pixelrelay.core.GameStatus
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.zIndex
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import io.github.anakin06labs.pixelrelay.core.RowFacts
import io.github.anakin06labs.pixelrelay.core.SaveLink
import io.github.anakin06labs.pixelrelay.core.SaveRows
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

/** How an added emulator stands on this device. The word is what to do about it. */
enum class Link(val words: String) {
    READY("Linked"),
    /** The saves folder the user pointed at cannot be reached. */
    FIRST_RUN("Choose"),
    UNLOCK("Unlock"),
    NEEDS_ROMM("Connect"),
    NOT_YET("Soon"),
}

/** The same standing, as the part of the app with no screens knows it. */
val Link.core: SaveLink get() = when (this) {
    Link.READY -> SaveLink.READY
    Link.FIRST_RUN -> SaveLink.FIRST_RUN
    Link.UNLOCK -> SaveLink.UNLOCK
    Link.NEEDS_ROMM -> SaveLink.NEEDS_SERVER
    Link.NOT_YET -> SaveLink.NOT_YET
}

/**
 * The facts about one installed emulator that decide how it stands and what its line says. Gathering
 * them means looking at folders, so never on the screen's own thread. What they add up to is decided
 * in one place, [SaveRows], which is tried against every combination there is.
 *
 */
fun Engine.factsOf(context: Context, found: InstalledEmulator): RowFacts {
    val id = found.emulator.id
    // The emulator's own line of saves. A line kept inside it for one system is not how the emulator stands.
    val source = SaveSources.of(id)
    val card = id in Engine.CARD_EMULATORS
    val unlocked = ProtectedAccess.paired(context)
    val folder = given(id)
    return RowFacts(
        supported = id == Engine.RETROARCH || card || source != null,
        appStorage = appStorage(id),
        unlocked = unlocked,
        // Added by pointing at its saves folder: there is no other way in.
        added = chosen(id) && folder != null,
        located = folder != null && reachable(folder),
        // RetroArch's saves are also kept on the device with no server; every other emulator syncs through one.
        needsServer = id != Engine.RETROARCH, serverPaired = store.paired,
    )
}

fun Engine.linkOf(context: Context, found: InstalledEmulator): Link = when (SaveRows.link(factsOf(context, found))) {
    SaveLink.READY -> Link.READY
    SaveLink.FIRST_RUN -> Link.FIRST_RUN
    SaveLink.UNLOCK -> Link.UNLOCK
    SaveLink.NEEDS_SERVER -> Link.NEEDS_ROMM
    SaveLink.NOT_YET -> Link.NOT_YET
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
fun IconButton(icon: PxIcon, label: String, onClick: () -> Unit, dot: Boolean = false, word: String? = null) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        Modifier.place("icon:$label").padding(end = 4.dp, bottom = 4.dp).height(46.dp)
            .pixelPanel(Px.PanelHi, border = if (focused) Px.Focus else Px.Rim, borderWidth = if (focused) 5.dp else 3.dp)
            // Said aloud by a screen reader: the button shows only a picture.
            .semantics { contentDescription = label }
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
    return remember(snapshot.statuses, library.games) {
        val kept = keptEntries
        if (kept != null && kept.first === library.games && kept.second === snapshot.statuses) kept.third
        else engine.library.entries(library.games, snapshot.statuses).also { keptEntries = Triple(library.games, snapshot.statuses, it) }
    }
}

/** The last joined list of games and saves, with what it was made from: going from screen to screen does not make it again. */
private var keptEntries: Triple<List<LibraryGame>, List<io.github.anakin06labs.pixelrelay.core.GameStatus>, List<Entry>>? = null

/** The games last shown on the home screen and on each emulator's page, so coming back to one shows it at once while it is looked at afresh. */
private var keptHome: List<Game>? = null

/** How each emulator stood at the last look, by the name it is installed under, so the rail never has to guess while it looks again. */
private var keptLinks: Map<String, Link> = emptyMap()

/** The status page's tiles as last worked out, so the page opens with them at once. */
private var keptTiles: List<Engine.Tile> = emptyList()

/**
 * One of the three marks (R71), each its own shape so colour is never needed: a check in a square for all
 * synced, an exclamation in a diamond for something that needs the user, an arrow in a circle for games on
 * their way to the server.
 */
@Composable
fun MarkBadge(mark: Engine.Mark, size: androidx.compose.ui.unit.Dp = 30.dp) {
    when (mark) {
        Engine.Mark.SYNCED -> Box(Modifier.size(size).pixelPanel(Px.Ink, border = Px.Edge, shadow = false, borderWidth = 3.dp), contentAlignment = Alignment.Center) {
            PixelIcon(PxIcon.Check, size * 0.55f, Px.Edge)
        }
        Engine.Mark.NEEDS -> Box(Modifier.size(size * 1.15f), contentAlignment = Alignment.Center) {
            Box(Modifier.size(size * 0.8f).rotate(45f).pixelPanel(Px.NeedFill, border = Px.Edge, shadow = false, borderWidth = 3.dp))
            Text("!", color = Px.Edge, fontFamily = HeadFont, fontSize = (size.value * 0.5f).sp)
        }
        Engine.Mark.GOING -> Box(
            Modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape).background(Px.Accent)
                .border(3.dp, Px.Edge, androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center,
        ) { PixelIcon(PxIcon.Upload, size * 0.5f, Px.Edge) }
    }
}

/** The few words on an emulator's card: none when all is well, the fewest that say what is not. */
private fun cardWords(tile: Engine.Tile): String = when {
    tile.mark == Engine.Mark.SYNCED -> ""
    tile.mark == Engine.Mark.NEEDS -> tile.words.substringBefore(' ') + " needs you"
    tile.mark == Engine.Mark.GOING -> tile.words.replace(" games", "").replace(" game", "")
    tile.words == "Save once to start" || tile.words == "Save once to confirm" -> "Save once"
    else -> tile.words
}

/**
 * An emulator on the status page (R100), as a square card in the way frontends show what they hold: its own
 * logo large on top, its name and a few words below, and its mark (R71) on the corner. Greyed and dimmed
 * while it waits for its first save, is paused or is off.
 */
@Composable
private fun EmulatorTile(tile: Engine.Tile, icon: androidx.compose.ui.graphics.ImageBitmap?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val grey = remember { androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) }) }
    Box(Modifier.fillMaxWidth().padding(top = 10.dp, end = 10.dp)) {
        Column(
            Modifier.fillMaxWidth().aspectRatio(0.86f).padding(end = 4.dp, bottom = 4.dp)
                .pixelPanel(if (focused) Px.PanelHi else Px.Panel, border = if (focused) Px.Focus else if (tile.mark == Engine.Mark.NEEDS) Px.Need else Px.Rim, shadow = !tile.dimmed, borderWidth = if (focused) 5.dp else 3.dp)
                .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = tile.name + ": " + tile.words }
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The logo, as large as the card allows, on a well of its own so every logo stands the same.
            Box(
                Modifier.fillMaxWidth().weight(1f).pixelPanel(if (Px.dark) Color(0x55000000) else Px.PanelHi, shadow = false, borderWidth = 0.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (icon != null) Image(
                    icon, contentDescription = null, colorFilter = if (tile.dimmed) grey else null,
                    modifier = Modifier.fillMaxSize(0.72f).aspectRatio(1f).graphicsLayer { alpha = if (tile.dimmed) 0.55f else 1f },
                )
                else PixelIcon(PxIcon.Pad, 44.dp, Px.Dim)
            }
            Text(tile.name.uppercase(), color = if (tile.dimmed) Px.Dim else Px.Ink, fontFamily = HeadFont, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            // Quiet when all is well, loud only for what is out of the ordinary: a card that is all synced has its
            // check and no words, so the one that needs the user stands out (R71). The full words are read aloud.
            Text(cardWords(tile), color = if (tile.mark == Engine.Mark.NEEDS) Px.Need else Px.Dim, fontFamily = BodyFont, fontSize = 18.sp, lineHeight = 17.sp, maxLines = 1, minLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        if (tile.mark != null) Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-8).dp)) { MarkBadge(tile.mark) }
    }
}
private val keptEmulator = java.util.concurrent.ConcurrentHashMap<String, List<Game>>()

private fun uploadable(entries: List<Entry>): List<LibraryGame> =
    entries.mapNotNull { it.game }.filter { it.canSend }

private fun downloadable(entries: List<Entry>): List<LibraryGame> =
    entries.mapNotNull { it.game }.filter { it.canFetch }

/** When this game was last played here, as far as the app saw: the newest save it has ever seen for it. Zero when not known. */
private fun Engine.savedAt(entry: Entry): Long = entry.status?.let { status ->
    runCatching {
        val record = ledger.look(status.key)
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
    NEEDS(PxIcon.Alert, Tone.NEEDS, "Review"),
    /** The game is not on RomM, so none of its saves can go there yet: the game goes there, its saves after it (R92). */
    LOCAL(PxIcon.Upload, Tone.SOFT, "To send"),
    /** The game is on RomM but a save has not gone yet. It clears by itself when sync next runs. */
    WAITING(PxIcon.Clock, Tone.QUIET, "Waiting"),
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
    /** The emulators its save states were made by. */
    val stateOwners: Set<String> = emptySet(),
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
internal fun Engine.games(entries: List<Entry>, owner: String?, playedOnly: Boolean = false): List<Game> {
    fun saved(entry: Entry) = entry.status != null && entry.status.state != GameState.EMPTY
    // A game played only on save states has been played all the same: its states count, by the game they belong to.
    val statesOf = states.value.filter { it.romId != null && it.path != null }.groupBy { it.romId!! }
    fun stated(entry: Entry) = entry.game?.rom?.id in statesOf
    return entries.filter { saved(it) || stated(it) || (!playedOnly && it.game?.here == true) }
        // The discs one playlist names are one game: they are gathered under the playlist's name.
        .groupBy { it.system + "/" + relaxed(it.gameName) }
        .map { (_, list) ->
            // On one emulator's page a game has that emulator's saves: a save is a game and the place it sits in.
            val saves = list.filter(::saved).filter { owner == null || library.saveOwner(it) == owner }.map { it to savedAt(it) }.sortedByDescending { it.second }
            val several = list.mapNotNull { it.game?.key }.distinct().size > 1
            // A state is the emulator's that made it: known from where it was found, like a save.
            val theirStates = list.mapNotNull { it.game?.rom?.id }.distinct().flatMap { statesOf[it].orEmpty() }.filter { owner == null || stateOwner(it) == owner }
            Game(
                list.first().system, if (several) list.first().gameName else list.first().title, list.firstNotNullOfOrNull { it.game }, saves, list,
                stateAt = theirStates.maxOfOrNull { it.atMillis } ?: 0, stateCount = theirStates.size, stateOwners = theirStates.map(::stateOwner).toSet(),
            )
        }
        .filter { game ->
            owner == null || game.saves.isNotEmpty() || game.stateCount > 0 || owner in library.owners(game.system)
        }
}

/** The emulator a save state was made by: the one whose states folder it was found in. One with none named is RetroArch's. */
internal fun stateOwner(state: io.github.anakin06labs.pixelrelay.core.StateStatus): String = state.source ?: Engine.RETROARCH

/** The page behind "Local only" (R95): every emulator's local-only games at once. It is no emulator, and has no folder and no pause. */
const val LOCAL_PAGE = "local"

/** Every game that has been played here, whichever emulator played it: what the home page lists, and what its rail counts. */
internal fun Engine.homeGames(entries: List<Entry>): List<Game> = games(entries, null, playedOnly = true).playedFirst()

/** The games whose saves cannot sync, their game not being on the server. The rail's number and the page behind it are this list (R95). */
internal fun localOnly(home: List<Game>): List<Game> = home.filter { it.standing == Standing.LOCAL }

/** Whose each played game is, for the rail: a game is under every emulator it has a save or a save state in, and only those that were added. */
internal fun Engine.ownedBy(home: List<Game>): Map<String, List<Game>> =
    home.flatMap { game -> (game.saves.map { library.saveOwner(it.first) } + game.stateOwners).distinct().filter(::chosen).map { it to game } }.groupBy({ it.first }, { it.second })

/** One line of the home page's rail that opens a page: its words, the games it stands for, and the page it opens (R95). */
class RailEntry(val words: String, val games: List<Game>, val opens: String)

/**
 * The lines of the home rail that open a page, for the emulators added ([picked]: each one's id and the name it goes
 * by here): "Local only" when there is any, then each emulator. What a line counts is the list its page shows.
 */
internal fun Engine.rail(home: List<Game>, picked: List<Pair<String, String>>): List<RailEntry> {
    val owned = ownedBy(home)
    return listOfNotNull(localOnly(home).takeIf { it.isNotEmpty() }?.let { RailEntry(LOCAL_WORDS, it, "emu|$LOCAL_PAGE") }) +
        picked.map { (id, name) -> RailEntry(name, owned[id].orEmpty(), "emu|$id") }
}

/** What the "Local only" line and the page behind it are both called. */
const val LOCAL_WORDS = "Local only"

/** The words at the top of the page a rail line opens: the same words the line carries (R95). */
internal fun pageTitle(opens: String, nameOf: (String) -> String): String =
    opens.substringAfter('|').let { id -> if (id == LOCAL_PAGE) LOCAL_WORDS else nameOf(id) }

/** The games a page lists: an emulator's own, A to Z, or every emulator's local-only ones for [LOCAL_PAGE]. Orphan saves are not games. */
internal fun Engine.pageGames(entries: List<Entry>, id: String): List<Game> =
    (if (id == LOCAL_PAGE) localOnly(homeGames(entries)) else games(entries, id).filter { !it.orphan }).sortedBy { it.title.lowercase() }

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
        if (value.isNotEmpty()) Text("X", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp, modifier = Modifier.semantics { contentDescription = "Clear search" }.clickable(role = Role.Button) {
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
        modifier.place("game:" + game.key).padding(end = 4.dp, bottom = 4.dp)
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
        Modifier.place("game:" + game.key).width((124 * shape).coerceIn(140f, 186f).dp).clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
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
            Standing.NEEDS -> "decision needed" to Px.Need
            Standing.LOCAL -> "not on your server" to Px.AccentSoft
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
private fun HomeHero(
    engine: Engine, game: Game?, loading: Boolean, mood: Mood, say: String, fraction: Float?,
    /** The one button for what the mascot is saying, when there is one. */
    action: Pair<String, () -> Unit>? = null,
    /** Less room across: the big cover and the second line go, and the mascot's words sit over its head. */
    narrow: Boolean = false,
    /** How many things in the mascot's tray want the user: shown as the yellow mark at its corner, the same mark the rail uses. */
    waiting: Int = 0,
    /** Opens the mascot's tray. Pressing the mascot or its words always does this, never what is behind them. */
    tray: () -> Unit = {},
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val picture by produceState<ImageBitmap?>(null, game?.key) { value = game?.let { withContext(Dispatchers.IO) { engine.library.cover(it.face) } } }
    // The glow behind the glass takes its colour from this cover.
    LaunchedEffect(picture) { Px.glow = picture?.let { withContext(Dispatchers.Default) { tintOf(it) } } }
    val kept by produceState(0, game?.key, game?.at) { value = withContext(Dispatchers.IO) { game?.keys.orEmpty().sumOf { key -> runCatching { engine.ledger.look(key)?.versions?.size ?: 0 }.getOrDefault(0) } } }
    // The mascot's corner: its home, outlined and pressable whenever its tray has something in it.
    val corner: @Composable () -> Unit = {
        val cornerSource = remember { MutableInteractionSource() }
        val cornerFocused by cornerSource.collectIsFocusedAsState()
        Box(
            Modifier.pixelPanel(Color.Transparent, border = if (cornerFocused) Px.Focus else Color.Transparent, shadow = false, borderWidth = 3.dp)
                .semantics { contentDescription = "Disko. Opens what there is to review" }
                .clickable(interactionSource = cornerSource, indication = null, role = Role.Button, onClick = tray).padding(horizontal = 4.dp, vertical = 5.dp),
        ) {
            // The mark says there is something for the user, and how many: no outline, nothing else.
            if (waiting > 0) Row(
                Modifier.align(Alignment.TopEnd).zIndex(1f).pixelPanel(Px.NeedFill, shadow = false, borderWidth = 2.dp).padding(horizontal = 6.dp, vertical = 1.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("!", color = Color.Black, fontFamily = ArcadeFont, fontSize = 11.sp)
                Text(waiting.toString(), color = Color.Black, fontFamily = BodyFont, fontSize = 19.sp)
            }
            if (!narrow) MascotAtHome(mood, picture, fraction)
            else {
                // The same home, four fifths the size, where the screen has less room across.
                val density = androidx.compose.ui.platform.LocalDensity.current
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density * 0.8f, density.fontScale)) { MascotAtHome(mood, picture, fraction) }
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(end = 6.dp, bottom = 10.dp).pixelPanel(Px.Panel, border = if (focused) Px.Focus else Px.Rim, borderWidth = if (focused) 5.dp else 3.dp)
            .then(if (game != null) Modifier.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = if (narrow) 10.dp else 14.dp),
        horizontalArrangement = Arrangement.spacedBy(if (narrow) 10.dp else 16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        // The card is as tall with nothing in it as with a game, so the page does not jump when the games arrive.
        if (!narrow) Box(Modifier.size(if (game != null) 96.dp else 0.dp, 116.dp), contentAlignment = Alignment.Center) { if (game != null) Cover(engine, game.face, 96.dp, fit = true) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (game != null) {
                Text("LAST PLAYED", color = Px.Accent, fontFamily = HeadFont, fontSize = 13.sp)
                if (narrow) Text(shortTitle(game.title), color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp, lineHeight = 20.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                else {
                    Text(shortTitle(game.title), color = Px.Ink, fontFamily = ArcadeFont, fontSize = 18.sp, lineHeight = 24.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text((Systems.of(game.system)?.name ?: game.system.uppercase()) + " · " + Emulators.nameOf(engine.library.saveOwner(game.face)), style = MaterialTheme.typography.bodyMedium, color = Px.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val versions = if (kept > 1 && !narrow) " · $kept earlier saves kept" else ""
                val (line, colour) = when (game.standing) {
                    Standing.NEEDS -> "Decision needed" to Px.Need
                    Standing.LOCAL -> (if (narrow) "Only on this device" else "Only on this device") to Px.AccentSoft
                    Standing.WAITING -> "Waiting to sync$versions" to Px.Ink
                    Standing.SYNCED -> "Synced" + " · played ${ago(game.at)}$versions" to Px.Ink
                    null -> "" to Px.Ink
                }
                if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium, color = colour, maxLines = 2, overflow = TextOverflow.Ellipsis)
            } else if (!loading) Text("NOTHING PLAYED YET", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
        }
        // What the mascot says, the one button for it, and the mascot itself.
        // Its words sit just over its head, the tail pointing at it: the box overlaps the empty top of its corner.
        if (narrow) Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy((-22).dp)) {
            // Room for three lines is always kept, and the words sit at the bottom of it: what the mascot says
            // getting longer or shorter grows upwards into that room and never moves the page under the card.
            Box(contentAlignment = Alignment.BottomStart) {
                StageSpeech("I\nI\nI", Modifier.widthIn(max = 230.dp).alpha(0f))
                StageSpeech(say, Modifier.widthIn(max = 230.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = tray))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                corner()
                action?.let { PixelButton(it.first, it.second, compact = true) }
            }
        } else {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // As wide as its words, up to a limit: a short line leaves the room to the game's name beside it.
                Speech(say, Modifier.widthIn(max = 210.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = tray))
                action?.let { PixelButton(it.first, it.second, Modifier.padding(end = 10.dp), compact = true) }
            }
            Box(Modifier.align(Alignment.Bottom)) { corner() }
        }
    }
}

/** One line of the home screen's rail: a group of games, an emulator, or something that can be added. */
@Composable
private fun RailLine(name: String, count: String, on: Boolean, need: Boolean = false, icon: ImageBitmap? = null, add: Boolean = false, small: Boolean = false, paused: Boolean = false, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val fill = when { need -> if (Px.dark) Color(0x40FFD23F) else Color(0x66FFD23F); on -> Px.Ink; add -> Color.Transparent; else -> Px.PanelHi }
    val ink = when { need -> Px.Need; on -> Px.Edge; add -> Px.Dim; else -> Px.Ink }
    Row(
        Modifier.place("rail:$name").fillMaxWidth().height(if (small) 36.dp else 40.dp)
            .pixelPanel(fill, border = if (focused) Px.Focus else if (add) Px.Dim.copy(alpha = 0.5f) else Px.Rim, shadow = false, borderWidth = if (focused) 4.dp else 2.dp)
            .clickable(interactionSource = source, indication = null, role = Role.Tab, onClick = onClick)
            .padding(horizontal = if (small) 8.dp else 10.dp),
        horizontalArrangement = Arrangement.spacedBy(if (small) 6.dp else 8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (need) NeedMark(18.dp)
        if (add) PixelIcon(PxIcon.Plus, 12.dp, ink)
        icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(if (small) 18.dp else 20.dp)) }
        Text(name.uppercase(), color = ink, fontFamily = HeadFont, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        // An emulator whose sync is paused says so here, where it is listed.
        if (paused) PixelIcon(PxIcon.Pause, 12.dp, Px.Dim)
        if (count == "!") NeedMark(18.dp) else if (count.isNotEmpty()) Text(count, color = if (need) Px.Need else if (on) Px.Edge else Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, maxLines = 1)
    }
}

/** Something the mascot brings up on the home screen: what it says, and the one button that deals with it. */
private class Pending(val say: String, val button: String, val required: Boolean, val act: () -> Unit)

/** One thing in the mascot's tray: its heading, whether it wants the user, and what is shown for it. */
private class TrayItem(val title: String, val needs: Boolean, val content: @Composable () -> Unit)

/**
 * The mascot's tray: the one place for anything that takes more than a line to say, or a decision.
 * It opens over the home screen and shows one thing at a time: a save to decide on, the first sync,
 * games on the move, something to allow or unlock. When that thing is dealt with it shows the next,
 * and when nothing is left it closes by itself.
 */
@Composable
private fun DiskoTray(mood: Mood, items: List<TrayItem>, lately: List<Pair<Long, String>>, start: Int, log: () -> Unit, close: () -> Unit) {
    // It opens at what was asked for: Start at the first sync, View at the games, not always at the first thing in it.
    var at by remember { mutableIntStateOf(start) }
    // Opened with things in it, it closes when the last is dealt with. Opened empty, it stays to show what was done lately.
    val had = remember { items.isNotEmpty() }
    LaunchedEffect(items.isEmpty()) { if (items.isEmpty() && had) close() }
    if (items.isEmpty() && had) return
    androidx.activity.compose.BackHandler { close() }
    val one = items.getOrNull(at.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    val shade = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxSize().drawBehind { drawRect(Color(0xB8000000), Offset(-200.dp.toPx(), -200.dp.toPx()), Size(size.width + 400.dp.toPx(), size.height + 400.dp.toPx())) }.pointerInput(Unit) { detectTapGestures { close() } }, contentAlignment = Alignment.Center) {
        val panel = remember { MutableInteractionSource() }
        Column(
            Modifier.fillMaxWidth(0.86f).heightIn(max = 470.dp).padding(end = 6.dp, bottom = 6.dp)
                .pixelPanel(if (Px.dark) Color(0xFF2C2A27) else Px.Bg, borderWidth = 4.dp)
                // Touches on the panel stop here. A controller lands only on its buttons, and does not wander off to the page behind.
                .pointerInput(Unit) { detectTapGestures { } }
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Bottom) {
                Mascot(if (one?.needs == true) Mood.ALERT else if (one == null) Mood.HAPPY else mood, 52.dp)
                Column(Modifier.weight(1f)) {
                    if (items.size > 1) Text("${at.coerceIn(0, items.size - 1) + 1} OF ${items.size}", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
                    Text((one?.title ?: "Nothing to review").uppercase(), color = if (one?.needs == true) Px.Need else Px.Ink, fontFamily = HeadFont, fontSize = 22.sp, lineHeight = 26.sp)
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (one != null) one.content()
                // Nothing waiting: the last few things it did, so pressing it always shows something.
                else if (lately.isEmpty()) Text("No activity yet.", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
                else for ((time, message) in lately) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(ago(time), color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, modifier = Modifier.width(92.dp))
                    Text(message, color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                PixelButton("Close", close, primary = false, autoFocus = if (one?.needs == true) null else Unit)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PixelButton("Log", log, primary = false, icon = PxIcon.Clock)
                    if (items.size > 1) PixelButton("Next", { at = (at.coerceIn(0, items.size - 1) + 1) % items.size }, primary = false, icon = PxIcon.Right, iconAfter = true)
                }
            }
        }
    }
}

/**
 * The everyday screen, and the mascot's home. A rail runs down the left: "Needs you", in yellow,
 * whenever there is anything; the games played lately; each emulator being looked after; and whatever
 * could be added. To its right the game last played, with the mascot beside it, and under that the
 * games. The page itself only ever shows games. How things stand is always on the mascot: its pose,
 * the bar over its head, one line of words. Anything that needs more than that, or a decision, is in
 * its tray, which the button under its words and its own corner both open.
 */
@Composable
fun HomeScreen(engine: Engine, open: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by engine.snapshot.collectAsState()
    val library by engine.library.flow.collectAsState()
    val entries = rememberEntries(engine)
    val store = engine.store
    var tick by remember { mutableIntStateOf(0) }
    // Read again whenever a pass reports: Pause can be pressed in the notification too.
    var pausedAll by remember(snapshot.lastRunMillis, tick) { mutableStateOf(store.pausedAll) }
    val installed = remember(tick) { Emulators.installed(context) }
    LaunchedEffect(Unit) { SyncService.ensureRunning(context); engine.library.refreshSoon(); while (true) { delay(6_000); tick++ } }
    val stateStatuses by engine.states.collectAsState()
    // Null until the games have been read once: an app that has only just opened has not found "nothing".
    val loaded by produceState(keptHome, entries, tick / 5, stateStatuses) { value = withContext(Dispatchers.IO) { engine.homeGames(entries) }.also { keptHome = it } }
    val games = loaded.orEmpty()
    val loading = loaded == null
    val recent = games.filter { it.at > 0 }.take(18)
    val picked = installed.filter { engine.chosen(it.emulator.id) }
    // Found on the device, could be looked after, and is not: offered, never pressed on the user.
    val offered = engine.notSetUp(installed)
    // How each emulator stands is worked out off the screen's own thread: it means looking at folders.
    // Kept by the name each is installed under: the list of what is installed is read afresh every few seconds.
    val links by produceState(keptLinks, tick, snapshot, picked.size) { value = withContext(Dispatchers.IO) { picked.associate { it.packageName to engine.linkOf(context, it) } }.also { keptLinks = it } }
    val waiting = snapshot.needUser.size
    val background = remember(tick) { backgroundAllowed(context) }
    val noGamesFolder by produceState(false, tick) { value = withContext(Dispatchers.IO) { engine.library.romsRoots.isEmpty() } }
    // Whose each game is, counted once for the whole rail.
    // A game with saves in two emulators is counted under each.
    // The rail's lines that open a page: each one's words, its games and its page are worked out together (R95).
    val lines = remember(games, picked.size) { engine.rail(games, picked.map { it.emulator.id to it.label }) }
    val owned = remember(lines) { lines.associate { it.opens.substringAfter('|') to it.games } }
    // A newer save that cannot be put in place while its emulator is open: the emulator's name, so the user knows what to close.
    val blockedBy = snapshot.statuses.firstOrNull { it.state == GameState.WAITING_FOR_EMULATOR && it.path != null }
        ?.let { Emulators.nameOf(engine.library.saveOwner(Entry(it.platform.orEmpty(), it.title, null, it))) }
    // The status page's tiles, worked out off the screen's own thread (R100).
    val tiles by produceState(keptTiles, snapshot, tick, installed.size) { value = withContext(Dispatchers.IO) { engine.tiles(installed) }.also { keptTiles = it } }
    // An emulator that started syncing while the app was closed: Disko says it once more here (R104).
    var started by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(Unit) { started = withContext(Dispatchers.IO) { engine.takeLiveNewsForApp() } }
    val moving = library.active.firstOrNull()
    val transfers = library.transfers.isNotEmpty() || library.message != null
    val failed = library.transfers.count { it.error != null } > 0 || library.message != null

    var trayOpen by rememberSaveable { mutableStateOf(false) }
    var trayAt by remember { mutableIntStateOf(0) }

    // The first sync: when nothing would arrive on this device and nothing differs, there is nothing to look over
    // and it starts by itself. Otherwise it waits, the mascot says so, and the plan is in its tray with Start.
    // The plan is worked out once and kept by the engine, and everything that speaks of the first sync goes by
    // it: until it is made the page says it is comparing and offers nothing to press.
    val kept by engine.firstPlan.collectAsState()
    // There is no plan to ask for (R34): opening the page starts nothing of its own; the service looks when it should.
    val firstPlan = kept?.getOrNull()
    val planError = kept?.exceptionOrNull()?.let { it.message ?: "The plan could not be worked out." }
    val comparing = snapshot.awaitingFirstSync && firstPlan == null && planError == null
    val planReady = snapshot.awaitingFirstSync && !comparing

    // Everything wanted of the user that one button settles, most pressing first.
    val asks = buildList {
        if (!background) add(Pending("I fall asleep when your game starts.", "Allow", true) {
            runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:${context.packageName}"))) }
        })
        if (noGamesFolder) add(Pending("Where are your games?", "Add", true) { open("folders") })
        for (found in picked) {
            val link = links[found.packageName] ?: continue
            val want = wantOf(link, found) ?: continue
            val id = found.emulator.id
            add(Pending(
                when (want.second) { "Unlock" -> "${found.label}'s saves are locked."; "Choose" -> "I can't find ${found.label}'s saves."; "Open" -> "Open ${found.label} once for me."; else -> "${found.label} needs a server." },
                want.second, true,
            ) {
                when (want.second) { "Unlock" -> open("pairing|$id"); "Choose" -> open("link|$id"); "Connect" -> open("server"); else -> Emulators.open(context, found.packageName) }
            })
        }
        // An emulator found here that could be synced and is not (R46): left alone it looks like a fault, so it is asked for like any other.
        for (found in offered) add(Pending("${found.label} is not synced yet.", "Set up", true) { open("link|${found.emulator.id}") })
    }
    // A folder the app moved to by itself is said until it has been seen.
    val movedFolders = remember(snapshot, tick) { engine.movedFolders() }
    // An emulator opened without a new save is said once for each time (R18).
    val unsaidUses = remember(snapshot, tick) { engine.unsaidUses() }
    // The tray: every decision and every detail, one after another.
    val tray = buildList {
        for (status in snapshot.needUser) add(TrayItem(headline(status), true) { AttentionCard(engine, status, busy = false, mascot = false) })
        if (planReady) add(TrayItem("First sync", true) { FirstSyncCard(engine, firstPlan, planError) { engine.compare(again = true) } })
        if (transfers) add(TrayItem(if (moving != null) "Transferring games" else if (failed) "Transfer failed" else "Transfer complete", failed && moving == null) { TransferCard(engine, library, mascot = false) })
        for (ask in asks) add(TrayItem(if (ask.required) "Setup to finish" else "Found", ask.required) {
            PixelCard(Modifier.fillMaxWidth(), fill = if (!ask.required) Px.Panel else if (Px.dark) Color(0x33FFD23F) else Color(0x55FFD23F)) {
                Text(ask.say, color = Px.Ink, fontFamily = BodyFont, fontSize = 22.sp, lineHeight = 23.sp)
                PixelButton(ask.button, { trayOpen = false; ask.act() })
            }
        })
        if (movedFolders.isNotEmpty()) add(TrayItem("RetroArch folder changed", false) { MovedFolderCard(movedFolders) { engine.movedFoldersSeen(); tick++ } })
    }
    val required = snapshot.needUser.size + (if (planReady) 1 else 0) + (if (failed && moving == null) 1 else 0) + asks.count { it.required }

    // What the mascot brings up on the page, one at a time, round and round: nothing is said once and forgotten.
    val pending = buildList {
        if (waiting > 0) add(Pending(if (waiting == 1) "1 save needs you." else "$waiting saves need you.", "Review", true) { trayAt = 0; trayOpen = true })
        if (planReady) add(if (planError != null) Pending("I couldn't compare with your server.", "Retry", true) { engine.compare(again = true) } else Pending("Ready for the first sync.", "Review", true) { trayAt = snapshot.needUser.size; trayOpen = true })
        if (failed && moving == null) add(Pending("Some games did not make it across.", "View", true) { trayAt = snapshot.needUser.size + (if (planReady) 1 else 0); trayOpen = true })
        addAll(asks)
        // Several are one line, and the page that has them all.
        unsaidUses.singleOrNull()?.let { id -> add(Pending("You opened ${Emulators.nameOf(id)}, but I saw no new save.", "View", false) { open("link|$id") }) }
        if (unsaidUses.size > 1) add(Pending("You opened ${unsaidUses.size} emulators, but I saw no new save.", "View", false) { open("emulators") })
        if (movedFolders.isNotEmpty()) add(Pending(if (movedFolders.all { it.states }) "RetroArch has a new save states folder. I'm using it too." else "RetroArch has a new saves folder. I'm using it too.", "View", false) { trayAt = tray.size - 1; trayOpen = true })
    }
    var turn by remember { mutableIntStateOf(0) }
    LaunchedEffect(pending.size) { turn = 0; while (pending.size > 1) { delay(6_000); turn++ } }
    val now = if (pending.isEmpty()) null else pending[turn % pending.size]

    // One short cheer when a pass has just sent or fetched something, then back to how things stand.
    var cheer by remember { mutableStateOf(false) }
    var cheerSay by remember { mutableStateOf("") }
    var wasRunning by remember { mutableStateOf(false) }
    LaunchedEffect(snapshot.running) {
        val sent = snapshot.statuses.any { it.state == GameState.SENT }
        val got = snapshot.statuses.any { it.state == GameState.RECEIVED }
        val moved = sent || got
        // It says what happened: a save that only arrived was not sent.
        cheerSay = if (sent && got) "Synced. Your saves are safe." else if (got) "Got it. Your save is here." else "Sent. Your save is safe."
        if (wasRunning && !snapshot.running && moved && waiting == 0) { cheer = true; delay(2_600); cheer = false }
        wasRunning = snapshot.running
    }
    val mood = when {
        moving != null -> Mood.CARRY
        snapshot.running -> Mood.WORKING
        cheer -> Mood.DONE
        required > 0 && !pausedAll -> Mood.ALERT
        pausedAll || snapshot.problem != null -> Mood.ASLEEP
        // Something to offer: it stands and says so, but nothing is wrong.
        now != null -> Mood.HAPPY
        // Nothing to do: it plays.
        else -> Mood.PLAY
    }
    // What the mascot says: what it is doing, else what it wants of the user, else how things stand.
    // Counted in games, as the rail and every list count: a game is safe when all of its saves are on the server.
    val played = games.size
    val safe = games.count { it.standing == Standing.SYNCED || it.standing == null }
    val localOnly = localOnly(games).size
    val busy = when {
        moving != null -> "Transferring games: ${library.transfers.count { it.done } + 1} of ${library.transfers.size}."
        snapshot.running -> "Syncing your saves."
        comparing -> "Comparing with your server."
        cheer -> cheerSay
        else -> null
    }
    val say = busy ?: now?.say ?: when {
        snapshot.settling && !pausedAll -> "A game just closed. Giving it a moment."
        pausedAll -> "Sync is paused."
        // It says which thing is wrong: a folder that cannot be read is not the server being away.
        snapshot.problem?.startsWith("Offline") == true -> "Your server is out of reach. I'll keep trying."
        snapshot.problem?.contains("no longer accepts") == true -> "Your server wants this device connected again."
        snapshot.problem?.contains("settings cannot be read") == true -> "I can't read RetroArch's settings. Open it once for me."
        snapshot.problem == Engine.RETROARCH_TROUBLE -> "RetroArch's saves gave me trouble. I'll try again."
        snapshot.problem != null -> "A saves folder is out of reach. Is the SD card in?"
        blockedBy != null -> "A newer save is ready. Close $blockedBy and I'll download it."
        started.isNotEmpty() -> "I'm looking after ${started.joinToString(" and ") { Emulators.nameOf(it) }} now."
        tiles.any { it.mark == Engine.Mark.NEEDS } -> tiles.first { it.mark == Engine.Mark.NEEDS }.let { "${it.name}: ${it.words.lowercase()}." }
        tiles.any { it.mark == Engine.Mark.GOING && it.words.startsWith("Sending") } -> "Sending games to your server, so their saves can follow."
        tiles.any { it.mark == Engine.Mark.GOING } -> "Some games wait to go to your server."
        tiles.none { it.mark == Engine.Mark.SYNCED } && tiles.any { it.words == "Save once to start" } -> "Play and save once. I'll pick it up."
        loading -> "Looking at your saves."
        played == 0 -> "Play something. I'll look after the save."
        safe < played -> "$safe of $played games are synced. The rest are waiting."
        played == 1 -> "Your game is safe. My turn."
        else -> "All $played games are safe. My turn."
    }
    // The one button under its words: "View" while games move, else the word for what it is asking.
    val action: Pair<String, () -> Unit>? = when {
        moving != null -> "View" to { trayAt = snapshot.needUser.size + (if (planReady) 1 else 0); trayOpen = true }
        // While a look runs, a decision that is waiting can still be opened: the button stays.
        busy != null && required == 0 -> null
        else -> now?.let { it.button to it.act }
    }
    // How far along, when the work has a known end: games being moved do, a sync pass does not.
    val fraction = if (moving != null && !moving.checking) (library.transfers.count { it.done } + moving.percent / 100f) / library.transfers.size.coerceAtLeast(1) else null

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        // A squarer screen has less room across: the page shows less there, not the same things smaller.
        val narrow = maxWidth < 800.dp
        val railed = maxWidth >= 600.dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // The top line: the app's name, one search over every emulator's games, and the things that can be pressed.
            var query by rememberSaveable { mutableStateOf("") }
            var searchOpen by remember { mutableStateOf(false) }
            val words = query.trim().lowercase()
            val searching = words.length >= 2
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("PIXELRELAY", color = Px.Ink, fontFamily = ArcadeFont, fontSize = 18.sp, maxLines = 1)
                Box(Modifier.size(width = 10.dp, height = 20.dp).pixelPanel(Px.Accent, shadow = false, borderWidth = 0.dp))
                if (!narrow) SearchField(query, { query = it }, Modifier.weight(1f).padding(start = 8.dp)) else Box(Modifier.weight(1f))
                if (narrow) IconButton(PxIcon.Search, "Search", { searchOpen = !searchOpen; if (!searchOpen) query = "" })
                if (pausedAll) PixelButton("Resume", {
                    pausedAll = false; store.pausedAll = false
                    engine.activity.add("Sync resumed on this device.")
                    scope.background { engine.sync() }
                }, icon = PxIcon.Check)
                else PixelButton("Sync", { scope.background { engine.sync() } }, icon = PxIcon.Sync)
                // Games is named on the page it opens from: moving games is half of what the app is for (R97, R100).
                PixelButton("Games", { open("romm") }, primary = false, icon = PxIcon.Server)
                IconButton(PxIcon.Clock, "Activity", { open("history") }, word = if (narrow) null else "Activity")
                // No mark for permissions that are only nice to have: those are offered in setup and kept in Settings.
                IconButton(PxIcon.Gear, "Settings", { open("settings") }, word = if (narrow) null else "Settings")
            }
            if (narrow && searchOpen) SearchField(query, { query = it }, Modifier.fillMaxWidth())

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

            // The status page (R100): Disko's line, a tile for each emulator with its mark, and the last games played.
            val grid = rememberLazyGridState()
            val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
            val wide: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(minOf(2, maxLineSpan)) }
            LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.weight(1f).fillMaxWidth(), state = grid, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item(span = full) {
                    HomeHero(engine, recent.firstOrNull(), loading, mood, say, fraction, action, narrow, required, { trayAt = 0; trayOpen = true }) { recent.firstOrNull()?.let { open("game|" + it.key) } }
                }
                item(span = full) { Heading("Your emulators", tiles.size.toString()) }
                if (tiles.isEmpty()) item(span = full) { Text("No emulator found yet", style = MaterialTheme.typography.bodyMedium, color = Px.Dim) }
                items(tiles, key = { "tile:" + it.id }) { tile ->
                    val found = installed.firstOrNull { it.emulator.id == tile.id }
                    EmulatorTile(tile, found?.icon) { open(if (engine.chosen(tile.id) && !tile.dimmed) "emu|${tile.id}" else "link|${tile.id}") }
                }
                item(span = full) { Heading("Last played", if (loading) "" else recent.take(10).size.toString()) }
                if (!loading && recent.isEmpty()) item(span = full) { Text("No games played yet", style = MaterialTheme.typography.bodyMedium, color = Px.Dim) }
                items(recent.take(10), key = { it.key }) { game -> Box(contentAlignment = Alignment.TopCenter) { RecentCover(engine, game) { open("game|" + game.key) } } }
            }
        }
        if (trayOpen) DiskoTray(mood, tray, remember(snapshot) { engine.activity.entries().take(6) }, trayAt, { trayOpen = false; open("history") }) { trayOpen = false }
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
    val all by produceState(keptEmulator[id].orEmpty(), entries, stateStatuses) {
        value = withContext(Dispatchers.IO) { engine.pageGames(entries, id) }.also { keptEmulator[id] = it }
    }
    val played = remember(all) { all.playedFirst() }
    val local = remember(played) { played.filter { it.standing == Standing.LOCAL } }
    val needs = remember(played) { played.filter { it.standing == Standing.NEEDS } }
    // Which games are being looked at: the played ones, all of them, or the ones a filter picks out.
    val placeKept = remember(id) { sticky("emu:$id:games", "played") }
    // The Local only page shows what its name says, and nothing else is offered on it.
    val every = id == LOCAL_PAGE
    var place by remember { mutableStateOf(if (every) Standing.LOCAL.name else placeKept.value) }
    var query by rememberSaveable { mutableStateOf("") }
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
    LaunchedEffect(place, chosen) { if (!every) placeKept.value = place; chosenKept.value = chosen }
    // The first time Local is opened, every game that can be fixed starts ticked; after that the ticks are the user's.
    LaunchedEffect(place, fixable.size) {
        val once = sticky("emu:$id:ticked", "")
        if (place == Standing.LOCAL.name && fixable.isNotEmpty() && once.value.isEmpty()) { engine.library.toggle(fixable.map { it.key }, true); once.value = "yes" }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelButton("Back", back, primary = false, icon = PxIcon.Left)
            found?.icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(30.dp)) }
            Text(pageTitle("emu|$id") { found?.label ?: Emulators.nameOf(it) }.uppercase(), style = MaterialTheme.typography.titleLarge, color = Px.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (snapshot.running && !paused) Mascot(Mood.WORKING, 26.dp)
            // How many games the page lists as it opens, said for a screen reader, and for the check that every number
            // on the home page is the number of games behind it (R95). Nothing is drawn.
            Box(Modifier.size(1.dp).semantics { contentDescription = "Games listed: " + (if (every) all.size else played.size) })
            // Its settings, behind one button (R101): where its saves are, Off, and save states.
            if (!every) IconButton(PxIcon.Gear, "Settings", { open("link|$id") }, dot = link != Link.READY, word = "Settings")
            if (link == Link.READY) PixelSwitch(!paused, { on ->
                paused = !on
                store.setPaused(id, !on)
                engine.activity.add(if (on) "${found?.label} sync resumed." else "${found?.label} sync paused.")
                scope.background { engine.sync() }
            }, onLabel = "ON", offLabel = "PAUSED")
        }
        if (found != null && link != Link.READY) {
            // Not ready: one card saying what it wants, with the one button that deals with it.
            val want = wantOf(link, found)
            PixelCard(Modifier.fillMaxWidth(), fill = if (want != null) (if (Px.dark) Color(0x33FFD23F) else Color(0x55FFD23F)) else Px.Panel) {
                StageRow(
                    found.label, want?.first ?: "This emulator is not supported yet.",
                    lead = if (want != null) ({ NeedMark() }) else null, lineColour = Px.Ink,
                ) {
                    if (want != null) PixelButton(want.second, {
                        when (want.second) {
                            "Unlock" -> open("pairing|$id")
                            "Choose" -> open("link|$id")
                            "Connect" -> open("server")
                            else -> Emulators.open(context, found.packageName)
                        }
                    })
                }
            }
            return@Column
        }
        // Which games are shown. These choose among games; how a game's saves stand is the mark on its tile.
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!every) PlaceToggle(PxIcon.Save, "Saves", played.size, place != "all" && !searching) { place = "played"; query = "" }
            if (!every) PlaceToggle(PxIcon.Pad, "All games", all.size, place == "all" && !searching) { place = "all"; query = "" }
            if (every && local.isNotEmpty()) PlaceToggle(PxIcon.Warn, "Local only", local.size, place == Standing.LOCAL.name && !searching, soft = true) { place = Standing.LOCAL.name; query = "" }
            // Finds a game by name among all of this emulator's games, whichever of them are being shown.
            SearchField(query, { query = it }, Modifier.weight(1f).padding(start = 6.dp))
        }
        // Why a game is local, and the fix: tick the games, and they go to RomM; their saves follow by themselves.
        if (place == Standing.LOCAL.name && !searching) Row(
            Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel).padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Badge(PxIcon.Warn, Tone.SOFT, 26.dp)
            Column(Modifier.weight(1f)) {
                Text("Upload these games to sync their saves", style = MaterialTheme.typography.bodyMedium, color = Px.Ink)
                Text("${chosenGames.size} of ${fixable.size} chosen · ${size(chosenGames.sumOf { it.sizeBytes })}", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
            }
            if (fixable.isNotEmpty()) {
                PixelButton(if (chosenGames.size == fixable.size) "None" else "All", { engine.library.toggle(fixable.map { it.key }, chosenGames.size != fixable.size) }, primary = false)
                PixelButton("Upload", { open("romm|needed") }, enabled = chosenGames.isNotEmpty(), icon = PxIcon.Upload)
            }
        }
        // Its saves in three parts, always in this order (R101): what needs the user, what is on its way to the server, the rest.
        if (!every && place != "all" && !searching) {
            val parts = remember(snapshot) { engine.partsOf(id) }
            fun gamesOf(statuses: List<GameStatus>) = statuses.mapNotNull { status -> played.firstOrNull { game -> game.keys.contains(status.key) } }.distinct()
            val needGames = remember(parts, played) { gamesOf(parts.needs) }
            val goingGames = remember(parts, played) { gamesOf(parts.going).filter { it !in needGames } }
            val restGames = remember(parts, played) { played.filter { it !in needGames && it !in goingGames } }
            val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
            LazyVerticalGrid(GridCells.Adaptive(132.dp), Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (needGames.isNotEmpty()) {
                    item(span = full) { Heading("Needs you", needGames.size.toString()) }
                    items(needGames, key = { "need:" + it.key }) { game -> GameTile(engine, game) { open("game|" + game.key) } }
                }
                item(span = full) { Heading("Going to your server", goingGames.size.toString()) }
                if (goingGames.isEmpty()) item(span = full) { Text("Nothing on its way", style = MaterialTheme.typography.bodySmall, color = Px.Dim) }
                items(goingGames, key = { "going:" + it.key }) { game -> GameTile(engine, game) { open("game|" + game.key) } }
                item(span = full) { Heading("Your saves", restGames.size.toString()) }
                if (restGames.isEmpty()) item(span = full) { Text("No saves yet", style = MaterialTheme.typography.bodySmall, color = Px.Dim) }
                items(restGames, key = { "save:" + it.key }) { game -> GameTile(engine, game) { open("game|" + game.key) } }
            }
            return@Column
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

/** Adding and removing emulators after setup: the same page as setup's last step. */
@Composable
fun EmulatorsScreen(engine: Engine, open: (String) -> Unit, back: () -> Unit) {
    var refresh by remember { mutableIntStateOf(0) }
    SavesPage(engine, refresh, null, { PixelButton("Back", back, primary = false, icon = PxIcon.Left) }, open, { refresh++; engine.library.refresh() }, null)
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
            Text("GAMES", style = MaterialTheme.typography.titleLarge, color = Px.Ink, modifier = Modifier.weight(1f))
            IconButton(PxIcon.Folder, "Games folders", { open("folders") }, dot = engine.library.romsRoots.isEmpty())
            IconButton(PxIcon.Server, "Server connection", { open("server") }, dot = !engine.canUpload)
        }
        if (needed) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // What this short list is, in plain words. The way to everything else is beside it.
            Row(
                Modifier.weight(1f).padding(end = 4.dp, bottom = 4.dp).height(60.dp).pixelPanel(Px.Panel, shadow = false).padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Badge(PxIcon.Cart, Tone.QUIET, 30.dp)
                Column(Modifier.weight(1f)) {
                    Text("UPLOAD GAMES", color = Px.Ink, fontFamily = HeadFont, fontSize = 22.sp)
                }
            }
            PixelButton("All", { open("romm") }, primary = false, icon = PxIcon.Right, iconAfter = true)
        } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigTab(PxIcon.Upload, "Upload", toSend.size, sending, Modifier.weight(1f)) { sending = true }
            BigTab(PxIcon.Download, "Download", toGet.size, !sending, Modifier.weight(1f)) { sending = false }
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
                        if (!sending) Text(folder ?: "", style = TechText, color = Px.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Box(Modifier.weight(1f))
                        // What is done with the list sits above it, always in the same place, so the list has the page to its foot.
                        val idle = library.active.isEmpty()
                        if (ticked.isNotEmpty()) Text(size(ticked.sumOf { it.sizeBytes }), style = MaterialTheme.typography.bodyMedium, color = Px.Dim)
                        val every = movable.isNotEmpty() && movable.all { it.key in picked }
                        PixelButton(if (every) "None" else "All", { engine.library.toggle(movable.map { it.key }, !every) }, primary = false, enabled = idle && movable.isNotEmpty(), compact = true)
                        when {
                            sending && !engine.canUpload -> PixelButton("Allow", { open("server") }, icon = PxIcon.Key, compact = true)
                            !sending && engine.library.romsRoots.isEmpty() -> PixelButton("Choose", { open("folders") }, icon = PxIcon.Folder, compact = true)
                            sending -> {
                                // Later: they wait for the device to charge on Wi-Fi, so a large batch goes overnight (R98).
                                PixelButton("Later", { engine.library.uploadLater(ticked); engine.library.toggle(ticked.map { it.key }, false) }, enabled = ticked.isNotEmpty(), primary = false, icon = PxIcon.Clock, compact = true)
                                PixelButton("Upload", { engine.library.upload(ticked); engine.library.toggle(ticked.map { it.key }, false) }, enabled = idle && ticked.isNotEmpty(), icon = PxIcon.Upload, compact = true)
                            }
                            else -> PixelButton("Download", { engine.library.download(ticked); engine.library.toggle(ticked.map { it.key }, false) }, enabled = idle && ticked.isNotEmpty(), icon = PxIcon.Download, compact = true)
                        }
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
                            // A row that cannot be chosen says why, where its size would be.
                            Text(if (moving != null) "${moving.percent}%" else if (!can) "Not supported yet" else size(game.sizeBytes), style = MaterialTheme.typography.bodySmall, color = if (moving != null) Px.Ink else Px.Dim)
                        }
                    }
                }
            }
        }
    }
}
