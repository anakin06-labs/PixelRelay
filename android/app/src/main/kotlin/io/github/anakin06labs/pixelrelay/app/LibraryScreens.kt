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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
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

/** A game file's picture on its card: as [GameArt], for a game that is only a file so far. */
@Composable
private fun FileArt(engine: Engine, entry: Entry) {
    val picture by produceState<ImageBitmap?>(null, entry.key) { value = withContext(Dispatchers.IO) { engine.library.cover(entry) } }
    CardArt(picture, entry.system)
}

/** A picture filling a card's square, kept from its top; without one, the system's kind of cartridge. */
@Composable
private fun CardArt(picture: ImageBitmap?, system: String) {
    if (picture != null) Image(picture, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
    else Box(Modifier.fillMaxSize().background(Px.Panel), contentAlignment = Alignment.Center) { PixelIcon(if (Systems.of(system)?.disc == true) PxIcon.Disc else PxIcon.Cart, 56.dp, Px.Dim) }
}

/** A small word in an outline, for where something is or how it was found. */
@Composable
private fun Word(text: String, color: Color = Px.Dim) {
    Text(text, color = color, fontFamily = HeadFont, fontSize = 13.sp, modifier = Modifier.pixelPanel(Color.Transparent, border = color, shadow = false, borderWidth = 2.dp).padding(horizontal = 6.dp, vertical = 3.dp))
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

/** The mark in a picture's corner (R71): the check or the cloud on a dark square, so it is as plain on a pale picture as on a dark one. */
@Composable
fun MarkBadge(mark: Engine.Mark, size: androidx.compose.ui.unit.Dp = 28.dp) {
    Box(Modifier.size(size).background(Color(0xE6120E0B)), contentAlignment = Alignment.Center) {
        val ink = Color(0xFF1C0D00)
        when (mark) {
            Engine.Mark.SYNCED -> CloudMark(Cloud.CHECK, size * 0.7f, Color(0xFFF2EBE4), ink)
            Engine.Mark.NEEDS -> CloudMark(Cloud.NEEDS, size * 0.7f, Px.NeedFill, ink)
            Engine.Mark.GOING -> CloudMark(Cloud.ARROW, size * 0.7f, Px.Accent, ink)
            Engine.Mark.OFF -> CloudMark(Cloud.OFF, size * 0.7f, Color(0xFFA89C90), ink)
        }
    }
}

/** A game's mark (R71): the worst of its saves, by the same test that marks its emulator. None for a game never played. */
internal fun Engine.markOf(game: Game): Engine.Mark? {
    val marks = game.saves.mapNotNull { (entry, _) -> entry.status?.let { markOf(it, if (entry.game?.canSend == true) setOf(it.key) else emptySet()) } }
    if (marks.isEmpty() && game.standing == Standing.LOCAL) return Engine.Mark.OFF
    return listOf(Engine.Mark.NEEDS, Engine.Mark.GOING, Engine.Mark.OFF, Engine.Mark.SYNCED).firstOrNull { it in marks }
}

/** An emulator's games as its page lists them (R101): what needs the user, then what is not on the server, then the rest, each as it came. */
internal fun Engine.byNeed(games: List<Game>): List<Game> =
    games.sortedBy { when (markOf(it)) { Engine.Mark.NEEDS -> 0; Engine.Mark.OFF -> 1; else -> 2 } }

/** The few words on an emulator's card: none when all is well, the fewest that say what is not. */
private fun cardWords(tile: Engine.Tile): String = when {
    tile.mark == Engine.Mark.SYNCED -> ""
    tile.mark == Engine.Mark.NEEDS || tile.mark == Engine.Mark.OFF -> tile.words.replace(Regex(" games?"), "")
    tile.mark == Engine.Mark.GOING -> tile.words
    tile.words == "Save once to start" || tile.words == "Save once to confirm" -> "Save once"
    else -> tile.words
}

/**
 * An emulator on the status page (R100): the one card, with its own icon as the picture. Greyed and dimmed
 * while it waits for its first save, is paused or is off.
 */
@Composable
private fun EmulatorTile(tile: Engine.Tile, icon: ImageBitmap?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    ArtCard(
        tile.name, cardWords(tile), tile.mark, modifier, dimmed = tile.dimmed, onClick = onClick,
        lineColour = if (tile.mark == Engine.Mark.NEEDS) Px.Need else Px.Dim, spoken = tile.name + ": " + tile.words,
    ) {
        val grey = remember { androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) }) }
        if (icon != null) Image(icon, contentDescription = null, colorFilter = if (tile.dimmed) grey else null, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (tile.dimmed) 0.4f else 1f })
        else PixelIcon(PxIcon.Pad, 56.dp, Px.Dim)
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
    LOCAL(PxIcon.Upload, Tone.SOFT, "Not on server"),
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
    /** How the game's progress stands, over all of its saves; for one with save states only, whether they can go anywhere. Null for a game never played. */
    val standing: Standing? = if (saves.isEmpty()) Standing.LOCAL.takeIf { stateCount > 0 && rom != null && rom.here && !rom.onServer } else run {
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
    // One whose game is not on the server goes by the game's name, as the look that found it gave it.
    val loose = states.value.filter { it.romId == null && it.path != null }.groupBy { it.title.lowercase() }
    fun looseOf(entry: Entry) = entry.game?.takeIf { it.here && !it.onServer }?.let { game -> loose[game.title.lowercase()]?.filter { it.platform == null || it.platform == game.system } }.orEmpty()
    fun stated(entry: Entry) = entry.game?.rom?.id in statesOf || looseOf(entry).isNotEmpty()
    return entries.filter { saved(it) || stated(it) || (!playedOnly && it.game?.here == true) }
        // The discs one playlist names are one game: they are gathered under the playlist's name.
        .groupBy { it.system + "/" + relaxed(it.gameName) }
        .map { (_, list) ->
            // On one emulator's page a game has that emulator's saves: a save is a game and the place it sits in.
            val saves = list.filter(::saved).filter { owner == null || library.saveOwner(it) == owner }.map { it to savedAt(it) }.sortedByDescending { it.second }
            val several = list.mapNotNull { it.game?.key }.distinct().size > 1
            // A state is the emulator's that made it: known from where it was found, like a save.
            val theirStates = list.mapNotNull { it.game?.rom?.id }.distinct().flatMap { statesOf[it].orEmpty() }.plus(list.flatMap(::looseOf).distinct()).filter { owner == null || stateOwner(it) == owner }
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
fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, ready: Boolean = false) {
    var focused by remember { mutableStateOf(false) }
    var box by remember { mutableStateOf<android.widget.EditText?>(null) }
    // Opened by a button for typing: it takes the keyboard at once.
    if (ready) LaunchedEffect(box) { box?.let { it.requestFocus(); it.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(it, 0) } }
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

/** A game's picture on its card (R107): filling the square whatever shape it came in, kept from its top; without one, its system's kind of cartridge. */
@Composable
private fun GameArt(engine: Engine, game: Game) {
    val picture by produceState<ImageBitmap?>(null, game.key) { value = withContext(Dispatchers.IO) { engine.library.cover(game.face) } }
    CardArt(picture, game.system)
}

/** How a game stands, in the fewest words, and their colour: when it was last played if all is well. */
@Composable
private fun wordOf(game: Game): Pair<String, Color> = when (game.standing) {
    Standing.NEEDS -> "Decision needed" to Px.Need
    Standing.LOCAL -> "Not on server" to Px.Dim
    Standing.WAITING -> "Waiting" to Px.Dim
    Standing.SYNCED -> short(game.at) to Px.Dim
    null -> "" to Px.Dim
}

/** One game in a list of an emulator's or of what was searched for: the one card, a count when it has more than one save, and a tick box while games are being chosen. */
@Composable
private fun GameTile(engine: Engine, game: Game, modifier: Modifier = Modifier, ticked: Boolean? = null, onTick: () -> Unit = {}, onClick: () -> Unit) {
    val mark = remember(game) { engine.markOf(game) }
    val (word, colour) = wordOf(game)
    ArtCard(
        shortTitle(game.title), word, if (ticked == null) mark else null, modifier.place("game:" + game.key), lineColour = colour, onClick = onClick,
        corners = {
            // A tick box of its own in the corner: ticking chooses the game, tapping the card still opens it.
            if (ticked != null) TickBox(ticked, onTick)
            // More than one save for this game: say how many.
            if (game.saves.size > 1) Row(
                Modifier.align(Alignment.TopStart).background(Color(0xE6120E0B)).padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelIcon(PxIcon.Save, 13.dp, Color.White)
                Text(game.saves.size.toString(), color = Color.White, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 16.sp)
            }
        },
    ) { GameArt(engine, game) }
}

/** What is moving right now, or how the last batch ended. */
@Composable
fun TransferCard(engine: Engine, library: LibraryState, mascot: Boolean = true) {
    val all = library.transfers
    if (all.isEmpty() && library.message == null) return
    val now = library.current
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
                Text("${library.place}/${all.size}", color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                Text(shortTitle(now.title), style = MaterialTheme.typography.bodyMedium, color = Px.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (now.checking) Text("CHECKING", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
                else Text("${now.percent}%", color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                // Whatever still has bytes to send can be stopped, also while the server takes an earlier one in.
                if (library.active.any { !it.checking }) PixelButton("Stop", { engine.library.stopTransfers() }, primary = false)
            } else {
                Text("${all.count { it.done }}/${all.size}", color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                Text(library.message ?: if (failed > 0) "$failed failed" else "Done", style = MaterialTheme.typography.bodyMedium, color = if (failed > 0 || library.message != null) Px.Need else Px.Dim, modifier = Modifier.weight(1f))
            }
        }
        // How far the whole batch has come: the games finished, plus how much of the one moving now.
        // Sent and waiting on RomM to take it in has no known end, so the bar keeps moving instead.
        if (now != null && now.checking) WorkingBar()
        else if (now != null && all.isNotEmpty()) PixelBar((library.place - 1 + now.percent / 100f) / all.size, Modifier.fillMaxWidth())
    }
}

// ---------------------------------------------------------------------------------------- home

/** One of the games played lately: the one card, its system with when it was last played, or what is not as it should be. */
@Composable
private fun RecentCover(engine: Engine, game: Game, onClick: () -> Unit) {
    val system = Systems.of(game.system)?.name ?: game.system.uppercase()
    val mark = remember(game) { engine.markOf(game) }
    val (word, colour) = wordOf(game)
    val well = game.standing == Standing.SYNCED || game.standing == null
    ArtCard(shortTitle(game.title), if (well) "$system · ${short(game.at)}" else word, mark, Modifier.place("game:" + game.key), lineColour = colour, onClick = onClick) { GameArt(engine, game) }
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
                    Text((one?.title ?: "Nothing to review"), color = if (one?.needs == true) Px.Need else Px.Ink, fontFamily = HeadFont, fontSize = 22.sp, lineHeight = 26.sp)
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

/** The last shoulder button pressed that nothing on screen took: -1 for LB, 1 for RB, and when. Filled by the activity, and read where the pages are changed. */
object Shoulders { val pressed = mutableStateOf<Pair<Int, Long>?>(null) }

/**
 * The status page (R100): the bar, and under it the emulators or the games played lately, as pages of
 * cards. How things stand is on the cards, on the bar's cloud, and with Disko, who has one line of words
 * when there is something to say. Anything that needs more than that, or a decision, is in his tray.
 */
@Composable
fun HomeScreen(engine: Engine, tab: androidx.compose.runtime.IntState, open: (String) -> Unit) {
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
    val moving = library.current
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
        if (waiting > 0) add(Pending(if (waiting == 1) "1 save needs a decision." else "$waiting saves need a decision.", "Review", true) { trayAt = 0; trayOpen = true })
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
    // An emulator with a decision or a failure wants the user. A game that is only not on the server does not (R92).
    val stuck = tiles.firstOrNull { it.mark == Engine.Mark.NEEDS }
    val mood = when {
        moving != null -> Mood.CARRY
        snapshot.syncing -> Mood.WORKING
        cheer -> Mood.DONE
        (required > 0 || stuck != null) && !pausedAll -> Mood.ALERT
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
        moving != null -> "Transferring games: ${library.place} of ${library.transfers.size}."
        snapshot.syncing -> "Syncing your saves."
        comparing -> "Comparing with your server."
        cheer -> cheerSay
        else -> null
    }
    // Nothing when all is well: the app's name stands there then.
    val say: String? = busy ?: now?.say ?: when {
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
        stuck != null -> "${stuck.name}: ${stuck.words.lowercase()}."
        tiles.any { it.mark == Engine.Mark.GOING && it.words.startsWith("Uploading") } -> "Uploading games, so their saves can follow."
        tiles.any { it.mark == Engine.Mark.GOING } -> "Some games wait for Wi-Fi to upload."
        tiles.none { it.mark == Engine.Mark.SYNCED } && tiles.any { it.words == "Save once to start" } -> "Play and save once. I'll pick it up."
        loading -> null
        played == 0 -> "Play something. I'll look after the save."
        // Not on the server is said on the cards, and is no news for him (R92).
        safe + localOnly < played -> "$safe of $played games are synced. The rest are waiting."
        else -> null
    }
    // Pressing him or his words: what is moving while games move, the page of something that is only worth a look, else his tray.
    val press: () -> Unit = {
        val at = now
        if (moving != null) { trayAt = snapshot.needUser.size + (if (planReady) 1 else 0); trayOpen = true }
        else if (at != null && !at.required) at.act()
        else if (tray.isEmpty() && stuck != null) open("emu|" + stuck.id)
        else { trayAt = 0; trayOpen = true }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(CardGap)) {
            var query by rememberSaveable { mutableStateOf("") }
            var searchOpen by rememberSaveable { mutableStateOf(false) }
            val words = query.trim().lowercase()
            val searching = searchOpen && words.length >= 2
            TopBar({ Section.entries[tab.intValue] }, mood, say, press) {
                Chip("Search", { searchOpen = !searchOpen; query = "" }) { PixelIcon(PxIcon.Search, 20.dp, Px.Ink) }
                // The cloud (R71): how everything stands, and pressed, a look at once. Paused, pressing it resumes.
                Chip(if (pausedAll) "Resume" else "Sync", {
                    if (pausedAll) { pausedAll = false; store.pausedAll = false; engine.activity.add("Sync resumed on this device.") }
                    engine.pressed = true
                    scope.background { engine.sync() }
                }) {
                    val working = moving != null || snapshot.syncing
                    when {
                        working -> CloudMark(Cloud.ARROW, 26.dp, Px.Accent, Px.OnAccent, moving = true)
                        pausedAll || snapshot.problem != null -> CloudMark(Cloud.AWAY, 26.dp, Px.Dim, Px.Edge)
                        required > 0 || stuck != null -> CloudMark(Cloud.NEEDS, 26.dp, Px.NeedFill, Color.Black)
                        tiles.none { it.mark == Engine.Mark.GOING } && tiles.any { it.mark == Engine.Mark.OFF } -> CloudMark(Cloud.OFF, 26.dp, Px.Dim, Px.Edge)
                        else -> CloudMark(Cloud.CHECK, 26.dp, Px.Ink, Px.Edge)
                    }
                }
            }
            if (searchOpen) SearchField(query, { query = it }, Modifier.fillMaxWidth(), ready = true)

            // Typing replaces the page with what was found.
            if (searching) {
                val everything by produceState<List<Game>?>(null, entries) { value = withContext(Dispatchers.IO) { engine.games(entries, null).filter { !it.orphan } } }
                val matches = remember(words, everything) { everything.orEmpty().filter { words in it.title.lowercase() }.sortedWith(compareBy({ !it.played }, { it.title.lowercase() })).take(300) }
                Heading("Found", if (everything == null) "" else matches.size.toString())
                if (matches.isEmpty()) Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                    Mascot(if (everything == null) Mood.WORKING else Mood.ASLEEP, 64.dp)
                    Text(if (everything == null) "LOOKING" else "NO MATCH", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
                }
                else LazyVerticalGrid(GridCells.FixedSize(LocalCard.current.width), Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CardGap), verticalArrangement = Arrangement.spacedBy(CardGap)) {
                    items(matches, key = { it.key }) { game -> GameTile(engine, game) { open("game|" + game.key) } }
                }
                return@Column
            }

            val shown = recent.take(12)
            Switched({ tab.intValue }, Modifier.weight(1f).fillMaxWidth()) { which ->
                if (which == 0) {
                    if (tiles.isEmpty()) Text("No emulator found yet", style = MaterialTheme.typography.bodyMedium, color = Px.Dim, modifier = Modifier.align(Alignment.Center))
                    else CardPages(tiles.size) { at ->
                        val tile = tiles[at]
                        val found = installed.firstOrNull { it.emulator.id == tile.id }
                        EmulatorTile(tile, found?.icon, Modifier.place("tile:" + tile.id)) {
                            open(if (engine.chosen(tile.id) && !tile.dimmed) "emu|${tile.id}" else "link|${tile.id}")
                        }
                    }
                }
                else if (!loading && shown.isEmpty()) Text("No games played yet", style = MaterialTheme.typography.bodyMedium, color = Px.Dim, modifier = Modifier.align(Alignment.Center))
                else CardPages(shown.size) { at -> RecentCover(engine, shown[at]) { open("game|" + shown[at].key) } }
            }
        }
        if (trayOpen) DiskoTray(mood, tray, remember(snapshot) { engine.activity.entries().take(6) }, trayAt, { trayOpen = false; open("history") }) { trayOpen = false }
    }
}

// ----------------------------------------------------------------------------- one emulator

/**
 * One emulator, as its own place (R101): its games with a save, and all its games, as the two tabs of the
 * page's bar. All games of an emulator with several systems are a card for each system, and then that
 * system's games.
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
    // Which games are being looked at: the played ones, all of them, or the ones a filter picks out.
    val placeKept = remember(id) { sticky("emu:$id:games", "played") }
    // The Local only page shows what its name says, and nothing else is offered on it.
    val every = id == LOCAL_PAGE
    var place by remember { mutableStateOf(if (every) Standing.LOCAL.name else placeKept.value) }
    var query by rememberSaveable { mutableStateOf("") }
    val searching = query.trim().length >= 2
    val picked by engine.library.picked.collectAsState()
    // A local game can be fixed from here when its file is on this device: that file is what goes to RomM.
    val fixable = remember(local) { uploadable(local.flatMap { it.entries }).distinctBy { it.key } }
    val canFix = remember(fixable) { fixable.map { it.key }.toSet() }
    val chosenGames = fixable.filter { it.key in picked }
    // Any of its games not on the server, and not going there by itself (R92).
    val off = remember(played) { played.count { engine.markOf(it) == Engine.Mark.OFF } }
    // The system being looked at among all games, where the emulator has more than one (R101).
    var system by rememberSaveable { mutableStateOf<String?>(null) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    val systems = remember(all) { systemsOf(all) }
    val within = system.takeIf { place == "all" && !searching && systems.any { one -> one.first == it } }
    androidx.activity.compose.BackHandler(enabled = searchOpen || within != null) { if (searchOpen) { searchOpen = false; query = "" } else system = null }
    LaunchedEffect(place) { if (!every) placeKept.value = place }
    // The first time Local is opened, every game that can be fixed starts ticked; after that the ticks are the user's.
    LaunchedEffect(place, fixable.size) {
        val once = sticky("emu:$id:ticked", "")
        if (place == Standing.LOCAL.name && fixable.isNotEmpty() && once.value.isEmpty()) { engine.library.toggle(fixable.map { it.key }, true); once.value = "yes" }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(CardGap)) {
        val ready = found == null || link == Link.READY
        PageBar(
            if (within != null) Systems.name(within) else shortTitle(pageTitle("emu|$id") { found?.label ?: Emulators.nameOf(it) }),
            { if (within != null) system = null else back() }, found?.icon, if (paused && link == Link.READY) "Paused" else "", below = every,
            right = {
                // How many games the page lists as it opens, said for a screen reader, and for the check that every number
                // on the home page is the number of games behind it (R95). Nothing is drawn.
                Box(Modifier.size(1.dp).semantics { contentDescription = "Games listed: " + (if (every) all.size else played.size) })
                if (every) {
                    if (fixable.isNotEmpty()) {
                        PixelButton(if (chosenGames.size == fixable.size) "None" else "All", { engine.library.toggle(fixable.map { it.key }, chosenGames.size != fixable.size) }, primary = false)
                        PixelButton("Upload", { open("romm|needed") }, enabled = chosenGames.isNotEmpty(), icon = PxIcon.Upload)
                    }
                } else {
                    if (ready) Chip("Search", { searchOpen = !searchOpen; query = "" }, on = searchOpen) { PixelIcon(PxIcon.Search, 20.dp, if (searchOpen) Px.Edge else Px.Ink) }
                    if (link == Link.READY) Chip(if (paused) "Resume" else "Pause", {
                        paused = !paused
                        store.setPaused(id, paused)
                        engine.activity.add(if (!paused) "${found?.label} sync resumed." else "${found?.label} sync paused.")
                        scope.background { engine.sync() }
                    }, on = paused) { PixelIcon(PxIcon.Pause, 20.dp, if (paused) Px.Edge else Px.Ink) }
                    // Its settings, behind one button (R101): where its saves are, Off, and save states.
                    Chip("Settings", { open("link|$id") }, dot = link != Link.READY) { PixelIcon(PxIcon.Gear, 20.dp, Px.Ink) }
                }
            },
            middle = if (!ready) null else ({
                if (searchOpen) SearchField(query, { query = it }, Modifier.widthIn(max = 340.dp), ready = true)
                else if (every) Text("${chosenGames.size} of ${fixable.size} · ${size(chosenGames.sumOf { it.sizeBytes })}", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
                // Which games are shown. How a game's saves stand is the mark on its card.
                else Tabs(listOf(Tab("Saves", PxIcon.Save, played.size), Tab("All games", PxIcon.Pad, all.size)), if (place == "all") 1 else 0) { place = if (it == 1) "all" else "played"; system = null }
            }),
        )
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
        val words = query.trim().lowercase()
        // Search looks through every game of this emulator, played ones first.
        val matches = remember(words, all) { if (words.length < 2) emptyList() else all.filter { words in it.title.lowercase() }.sortedBy { !it.played }.take(300) }
        // What needs the user comes first, then what is not on the server, then the rest; the last played first in each.
        val saves = remember(played) { engine.byNeed(played) }

        val choosing = place == "all" && !searching && systems.isNotEmpty() && within == null
        val shown = when {
            searching -> matches
            within != null -> systems.first { it.first == within }.second
            place == "all" -> all
            every -> local
            else -> saves
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (choosing) CardPages(systems.size) { at ->
                val (one, games) = systems[at]
                SystemCard(engine, one, games.firstOrNull { it.played }?.face ?: games.first().face, games.map { it.face }, games.size.toString() + if (games.size == 1) " game" else " games") { system = one }
            }
            else if (shown.isEmpty()) Empty(if (searching) "NO MATCH" else "NOTHING YET")
            // A list of its own for each thing shown, so each keeps the page it was on.
            else androidx.compose.runtime.key(if (searching) words else within ?: place) {
                // What to do about the games that are not on the server is a card of its own, in front of them: all of them
                // at once, on a page with their size (R92, R101).
                val uploadAt = if (shown === saves && off > 0) remember(saves) { saves.count { engine.markOf(it) == Engine.Mark.NEEDS } } else -1
                CardPages(shown.size + (if (uploadAt >= 0) 1 else 0), if (place == "all" && !searching) remember(shown) { shown.map { letterOf(it.title) } } else null) { at ->
                    if (at == uploadAt) return@CardPages ArtCard("Upload", "$off not on server", null, Modifier.place("upload"), spoken = "Upload: " + (if (off == 1) "1 game" else "$off games") + " not on server", onClick = { open("romm|needed|$id") }) {
                        Box(Modifier.fillMaxSize().background(Px.Accent), contentAlignment = Alignment.Center) { PixelIcon(PxIcon.Upload, 56.dp, Px.OnAccent) }
                    }
                    val game = shown[if (uploadAt in 0 until at) at - 1 else at]
                    // Every file of the game that can be sent: one, or one per disc.
                    val sendable = if (every && !searching) game.entries.mapNotNull { it.game?.key }.distinct().filter { it in canFix } else emptyList()
                    // Under Local, a game whose file can be sent has a tick box; tapping the tile still opens it.
                    if (sendable.isNotEmpty()) GameTile(engine, game, ticked = sendable.all { it in picked }, onTick = { engine.library.toggle(sendable, !sendable.all { it in picked }) }) { open("game|" + game.key) }
                    else GameTile(engine, game) { open("game|" + game.key) }
                }
            }
        }
    }
}

/** The systems of these games, the one with the most first. Empty when they are all of one: there is nothing to choose then (R101). */
internal fun systemsOf(games: List<Game>): List<Pair<String, List<Game>>> =
    games.groupBy { it.system }.toList().sortedWith(compareBy({ it.first == Library.OTHER_SAVES }, { -it.second.size })).takeIf { it.size > 1 }.orEmpty()

/** A system as the one card: the picture of one of its games, its name, and a line. */
@Composable
private fun SystemCard(engine: Engine, system: String, face: Entry, faces: List<Entry>, line: String, lineColour: Color = Px.Dim, done: Boolean = false, onClick: () -> Unit) {
    // The first of its games that has a picture, looking no further than a few.
    val picture by produceState<ImageBitmap?>(null, system, face.key) {
        value = withContext(Dispatchers.IO) { (sequenceOf(face) + faces.asSequence()).take(12).firstNotNullOfOrNull { engine.library.cover(it) } }
    }
    ArtCard(if (system == Library.OTHER_SAVES) "Other" else Systems.name(system), line, if (done) Engine.Mark.SYNCED else null, Modifier.place("system:$system"), lineColour = lineColour, dimmed = done, onClick = onClick) {
        CardArt(picture, system)
    }
}

/** Adding and removing emulators after setup: the same page as setup's last step. */
@Composable
fun EmulatorsScreen(engine: Engine, open: (String) -> Unit, back: () -> Unit) {
    var refresh by remember { mutableIntStateOf(0) }
    SavesPage(engine, refresh, null, {}, open, { refresh++; engine.library.refresh() }, null, up = back)
}

// ------------------------------------------------------------------------------- RomM manager

/**
 * The game files, apart from the saves. Two lists that never mix: Send is what this device has and
 * RomM does not; Get is what RomM has and this device does not. A game that is in both places is
 * not listed, because there is nothing to do with it. A system is a card (R97); opened, it is that
 * system's games to tick.
 */
@Composable
fun RommScreen(engine: Engine, needed: Boolean, open: (String) -> Unit, of: String? = null, back: () -> Unit) {
    val library by engine.library.flow.collectAsState()
    val entries = rememberEntries(engine)
    val picked by engine.library.picked.collectAsState()
    LaunchedEffect(Unit) { engine.library.refreshSoon() }
    // Reached from "unsent" on the home screen, the list is only the games that saves are waiting on.
    // From an emulator's page, they are that emulator's: the same games its cards say are not on the server.
    val theirs by produceState<Set<String>?>(null, entries, of) { value = of?.let { id -> withContext(Dispatchers.IO) { engine.pageGames(entries, id).filter { engine.markOf(it) == Engine.Mark.OFF }.flatMap { it.entries }.mapNotNull { it.game?.key }.toSet() } } }
    val toSend = remember(entries, needed, theirs) { entries.filter { it.onlyHere && if (of != null && needed) it.game?.key in theirs.orEmpty() else !needed || it.status?.state == GameState.NO_GAME }.distinctBy { if (needed) it.game?.key else it } }
    val toGet = remember(entries) { entries.filter { it.onlyServer } }
    val sendingKept = remember { sticky("romm:tab", "send") }
    var sending by remember { mutableStateOf(sendingKept.value == "send") }
    if (needed) sending = true
    val side = if (sending) toSend else toGet
    val bySystem = remember(side) { side.groupBy { it.system } }
    // Every system there is on the side being looked at, so nothing seems to have gone missing: Upload has every
    // system with games on this device; Download, every system RomM has. Those with nothing to do come last.
    val everySystem = remember(entries, sending, needed, bySystem) {
        (if (needed) toSend.map { it.system }.distinct() else entries.filter { it.game != null && if (sending) it.game.here else it.game.onServer }.map { it.system }.distinct())
            .sortedWith(compareBy({ it !in bySystem }, { Systems.name(it).lowercase() }))
    }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(sending) { if (!needed) sendingKept.value = if (sending) "send" else "get" }
    val system = chosen?.takeIf { it in everySystem && !needed }
    androidx.activity.compose.BackHandler(enabled = system != null) { chosen = null }
    // The short list of games that saves wait on is one list; anything else is one system at a time.
    val list = remember(system, bySystem, needed) { (if (needed) side else bySystem[system].orEmpty()).sortedBy { it.title.lowercase() } }
    val movable = if (sending) uploadable(list) else downloadable(list)
    val can = remember(movable) { movable.map { it.key }.toSet() }
    val ticked = (if (sending) uploadable(side) else downloadable(side)).filter { it.key in picked }
    val idle = library.active.isEmpty()

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(CardGap)) {
            if (system == null && !needed) {
                val tabs: @Composable (Boolean) -> Unit = { named -> Tabs(listOf(Tab("Upload", PxIcon.Upload, toSend.size), Tab("Download", PxIcon.Download, toGet.size)), if (sending) 0 else 1, named) { sending = it == 0 } }
                androidx.compose.foundation.layout.BoxWithConstraints {
                    val roomy = maxWidth >= 720.dp
                    Column {
                        TopBar({ Section.GAMES }) {
                            if (roomy) tabs(false)
                            Chip("Games folders", { open("folders") }, dot = engine.library.romsRoots.isEmpty()) { PixelIcon(PxIcon.Folder, 20.dp, Px.Ink) }
                            Chip("Server connection", { open("server") }, dot = !engine.canUpload) { PixelIcon(PxIcon.Server, 20.dp, Px.Ink) }
                        }
                        if (!roomy) tabs(true)
                    }
                }
            } else PageBar(
                if (needed) "Not on server" else Systems.name(system!!), { if (system != null) chosen = null else back() }, note = list.size.toString(), below = true,
                right = {
                    val all = movable.isNotEmpty() && movable.all { it.key in picked }
                    PixelButton(if (all) "None" else "All", { engine.library.toggle(movable.map { it.key }, !all) }, primary = false, enabled = idle && movable.isNotEmpty())
                    when {
                        sending && !engine.canUpload -> PixelButton("Allow", { open("server") }, icon = PxIcon.Key)
                        !sending && engine.library.romsRoots.isEmpty() -> PixelButton("Choose", { open("folders") }, icon = PxIcon.Folder)
                        sending -> {
                            // Later: they wait for the device to charge on Wi-Fi, so a large batch goes overnight (R98).
                            PixelButton("Later", { engine.library.uploadLater(ticked); engine.library.toggle(ticked.map { it.key }, false) }, enabled = ticked.isNotEmpty(), primary = false, icon = PxIcon.Clock)
                            PixelButton("Upload", { engine.library.upload(ticked); engine.library.toggle(ticked.map { it.key }, false) }, enabled = idle && ticked.isNotEmpty(), icon = PxIcon.Upload)
                        }
                        else -> PixelButton("Download", { engine.library.download(ticked); engine.library.toggle(ticked.map { it.key }, false) }, enabled = idle && ticked.isNotEmpty(), icon = PxIcon.Download)
                    }
                },
                // Everything ticked, whichever system it is of: that is what goes.
                middle = { Text(if (ticked.isEmpty()) "" else "${ticked.size} · ${size(ticked.sumOf { it.sizeBytes })}", color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, maxLines = 1) },
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (system == null && !needed) {
                    if (everySystem.isEmpty()) Empty(if (library.loading) "LOOKING" else "NOTHING YET", if (library.loading) Mood.WORKING else Mood.ASLEEP)
                    else androidx.compose.runtime.key(sending) {
                        CardPages(everySystem.size) { at ->
                            val one = everySystem[at]
                            val here = bySystem[one].orEmpty()
                            val ticks = here.count { it.key in picked }
                            val faces = remember(entries, one) { entries.filter { it.system == one && it.game != null }.take(12) }
                            // How many of a system's games are ticked, so a selection made elsewhere is never a surprise.
                            SystemCard(
                                engine, one, faces.first(), faces,
                                if (here.isEmpty()) (if (sending) "All uploaded" else "All downloaded") else if (ticks > 0) "$ticks of ${here.size}" else "${here.size}" + if (here.size == 1) " game" else " games",
                                if (ticks > 0) Px.Accent else Px.Dim, done = here.isEmpty(),
                            ) { chosen = one }
                        }
                    }
                }
                else if (list.isEmpty()) Empty(if (library.loading) "LOOKING" else if (sending) "ALL UPLOADED" else "ALL DOWNLOADED", if (library.loading) Mood.WORKING else Mood.DONE)
                else androidx.compose.runtime.key(system, sending) {
                    CardPages(list.size, remember(list) { list.map { letterOf(it.title) } }) { at ->
                        val entry = list[at]
                        val game = entry.game!!
                        val moving = library.transfer(game.key)?.takeIf { !it.done && it.error == null }
                        ArtCard(
                            shortTitle(entry.title),
                            // One that cannot be chosen says why, where its size would be.
                            if (moving != null) (if (moving.checking) "Checking" else "${moving.percent}%") else if (game.key !in can) "Not supported yet" else size(game.sizeBytes),
                            null, Modifier.place("file:" + game.key), lineColour = if (moving != null) Px.Accent else Px.Dim, dimmed = game.key !in can,
                            onClick = { if (game.key in can) engine.library.toggle(listOf(game.key), game.key !in picked) },
                            corners = { if (game.key in can) TickBox(game.key in picked) },
                        ) { FileArt(engine, entry) }
                    }
                }
            }
        }
        // What is moving, over the foot of the page: nothing on it changes place.
        if (library.transfers.isNotEmpty() || library.message != null) Box(Modifier.align(Alignment.BottomCenter).widthIn(max = 620.dp)) { TransferCard(engine, library) }
    }
}
