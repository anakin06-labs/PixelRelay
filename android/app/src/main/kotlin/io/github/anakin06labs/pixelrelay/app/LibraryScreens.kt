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

private fun dayOf(millis: Long, zone: java.time.ZoneId) = java.time.Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

/** "4:30 PM", the way the device writes a time of day. */
private fun clockOf(millis: Long, zone: java.time.ZoneId, locale: java.util.Locale): String = java.time.Instant.ofEpochMilli(millis).atZone(zone)
    // Some versions of Android part the time from AM and PM with a narrow space the app's font does not have.
    .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT).withLocale(locale)).replace('\u202f', ' ').replace('\u00a0', ' ')

private fun dateOf(millis: Long, now: Long, zone: java.time.ZoneId, locale: java.util.Locale): String = dayOf(millis, zone).let {
    it.format(java.time.format.DateTimeFormatter.ofPattern(if (it.year == dayOf(now, zone).year) "d MMM" else "d MMM yyyy", locale))
}

/** When a game was last saved, on its card: "4:30 PM" today, then "Yesterday", then "20 Dec". Empty when it is not known. */
fun savedShort(millis: Long, now: Long = System.currentTimeMillis(), zone: java.time.ZoneId = java.time.ZoneId.systemDefault(), locale: java.util.Locale = java.util.Locale.getDefault()): String = when {
    millis <= 0 -> ""
    dayOf(millis, zone) == dayOf(now, zone) -> clockOf(millis, zone, locale)
    dayOf(millis, zone) == dayOf(now, zone).minusDays(1) -> "Yesterday"
    else -> dateOf(millis, now, zone, locale)
}

/** The same with the time of day always there: "Today, 4:30 PM", "Yesterday, 9:15 PM", "13 Dec, 9:43 PM". */
fun savedLong(millis: Long, now: Long = System.currentTimeMillis(), zone: java.time.ZoneId = java.time.ZoneId.systemDefault(), locale: java.util.Locale = java.util.Locale.getDefault()): String = when {
    millis <= 0 -> ""
    dayOf(millis, zone) == dayOf(now, zone) -> "Today"
    dayOf(millis, zone) == dayOf(now, zone).minusDays(1) -> "Yesterday"
    else -> dateOf(millis, now, zone, locale)
}.let { if (it.isEmpty()) it else it + ", " + clockOf(millis, zone, locale) }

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
        else Box(if (top) Modifier.fillMaxSize().background(Px.Panel) else Modifier, contentAlignment = Alignment.Center) { PixelIcon(if (Systems.of(entry.system)?.disc == true) PxIcon.Disc else PxIcon.Cart, size * if (top) 0.4f else 0.6f, Px.Dim) }
    }
}

/** A game file's picture on its card: as [GameArt], for a game that is only a file so far. */
@Composable
internal fun FileArt(engine: Engine, entry: Entry) {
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
private var keptTiles: List<Engine.Tile>? = null

/** A game's mark (R71): the worst of its saves, by the same test that marks its emulator. None for a game never played. */
internal fun Engine.markOf(game: Game): Engine.Mark? {
    val marks = game.saves.mapNotNull { (entry, _) -> entry.status?.let { markOf(it, if (entry.game?.canSend == true) setOf(it.key) else emptySet()) } }
    // A save that says nothing yet says so: that its save states are in step is not said of it.
    if (marks.isEmpty() && game.saves.any { (entry, _) -> entry.status?.state.let { it != null && it != GameState.EMPTY } }) return null
    // Only save states: its game goes up by itself like one with a save (R92).
    if (marks.isEmpty() && game.standing == Standing.LOCAL) return if (game.entries.mapNotNull { it.game }.firstOrNull { it.canSend }?.let(::goesUp) == true) Engine.Mark.GOING else Engine.Mark.OFF
    // Played on save states alone, and its game is on the server: it stands as the newest of them does.
    if (marks.isEmpty()) return game.state?.let { if (it.onServer) Engine.Mark.SYNCED else if (it.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.WAITING) Engine.Mark.GOING else null }
    return listOf(Engine.Mark.NEEDS, Engine.Mark.GOING, Engine.Mark.OFF, Engine.Mark.SYNCED).firstOrNull { it in marks }
}

/** An emulator's games with a save or a save state, as Played lists them (R101): what needs the user, then the last played first. */
internal fun Engine.playedGames(games: List<Game>): List<Game> = games.filter { it.played && !it.orphan }.map { it to (markOf(it) == Engine.Mark.NEEDS) }
    .sortedWith(compareBy({ !it.second }, { -it.first.at }, { it.first.title.lowercase() })).map { it.first }

/** The line under a game's name (R71), after its mark: [where] it belongs, and when it was last saved. A game never played has only the first. */
internal fun cardLine(where: String, game: Game): String = listOf(where, if (game.played) savedShort(game.at) else "").filter { it.isNotEmpty() }.joinToString(" · ")

/** Whether a game's page offers Sync (R92): its file is here, the server lacks it, and it will not go there by itself. */
internal fun Engine.offersSync(files: List<LibraryGame>, played: Boolean): Boolean = files.filter { it.canSend }.let { left -> left.isNotEmpty() && !(played && left.all(::goesUp)) }

/** The few words on an emulator's card: when it last had a save if all is well, else the fewest that say what is not. */
private fun cardWords(tile: Engine.Tile, savedAt: Long): String = when {
    tile.mark == Engine.Mark.SYNCED -> savedShort(savedAt)
    tile.mark == Engine.Mark.NEEDS || tile.mark == Engine.Mark.OFF -> tile.words.replace(Regex(" games?"), "")
    tile.mark == Engine.Mark.GOING -> tile.words
    // There are saves, and when the last one was is a fact; that they are synced is not said (R08).
    tile.words == Engine.LAST_SAVE -> savedShort(savedAt).ifEmpty { "No saves" }
    tile.words == "Save once to start" -> "No saves"
    else -> tile.words
}

/**
 * An emulator on the status page (R100): the one card, with its own icon as the picture. Greyed and dimmed
 * while it waits for its first save, is paused or is off.
 */
@Composable
private fun EmulatorTile(tile: Engine.Tile, icon: ImageBitmap?, savedAt: Long, modifier: Modifier = Modifier, onClick: () -> Unit) {
    ArtCard(
        tile.name, cardWords(tile, savedAt), tile.mark, modifier, dimmed = tile.dimmed, onClick = onClick,
        lineColour = if (tile.mark == Engine.Mark.NEEDS) Px.Need else Px.Dim, spoken = listOf(tile.name, tile.words).filter { it.isNotEmpty() }.joinToString(": "),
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
internal fun Engine.savedAt(entry: Entry): Long = entry.status?.let { status ->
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
    SYNCED(PxIcon.Synced, Tone.FINE, ""),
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
    /** The newest of its save states. */
    val state: io.github.anakin06labs.pixelrelay.core.StateStatus? = null,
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

    /** The emulator it was last played in: whose save, or save state, is the newest (R124). Null for a game never played. */
    fun lastIn(library: Library): String? {
        val save = saves.firstOrNull()
        return if (save != null && (state == null || save.second >= stateAt)) library.saveOwner(save.first) else state?.let(::stateOwner)
    }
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
                state = theirStates.maxByOrNull { it.atMillis },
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

/** The emulator a game is played in, for a list that has several: whose save is the newest. Its system, for one never played. */
private fun Engine.playedIn(game: Game): String = game.lastIn(library)?.let(Emulators::nameOf) ?: Systems.name(game.system)

/**
 * One game in a list: the one card, its mark with where it belongs and when it was last saved (R71). [mixed] is a list of
 * several emulators' games, which names the emulator; inside one emulator it is the system. A tick box while games are being chosen.
 */
@Composable
private fun GameTile(engine: Engine, game: Game, mixed: Boolean, modifier: Modifier = Modifier, ticked: Boolean? = null, onTick: () -> Unit = {}, onClick: () -> Unit) {
    val mark = remember(game) { engine.markOf(game) }.takeIf { game.played }
    val name = shortTitle(game.title)
    ArtCard(
        name, cardLine(if (mixed) remember(game) { engine.playedIn(game) } else Systems.name(game.system), game), mark, modifier.place("game:" + game.key),
        spoken = if (mark == null) name else name + ": " + MarkLook.of(mark).spoken, onClick = onClick,
        corners = { if (ticked != null) TickBox(ticked, onTick) },
    ) { Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (mark == Engine.Mark.OFF) 0.4f else 1f }) { GameArt(engine, game) } }
}

/** What is moving right now, or how the last batch ended. Pressed, it opens the queue (R110). */
@Composable
fun TransferCard(engine: Engine, library: LibraryState, open: () -> Unit) {
    val batch = library.batch
    val failed = library.failed.size
    if (batch.isEmpty() && failed == 0 && library.message == null) return
    val now = library.current
    // A batch that ended says so for a few seconds and then goes. What failed stays in the queue.
    LaunchedEffect(now == null, library.message, batch.size) {
        if (now == null && library.message == null && batch.isNotEmpty()) { delay(6_000); engine.library.clearFinished() }
    }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column(
        Modifier.place("queue").fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.PanelHi, border = if (focused) Px.Focus else Px.Rim)
            .semantics { contentDescription = "Queue" }.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = open).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (now != null) {
                PixelIcon(if (now.upload) PxIcon.Upload else PxIcon.Download, 18.dp, Px.Ink)
                Text("${library.place}/${batch.size}", color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                Text(shortTitle(now.title), style = MaterialTheme.typography.bodyMedium, color = Px.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (now.checking) Text("CHECKING", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
                else Text("${now.percent}%", color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
            } else {
                val trouble = failed > 0 || library.message != null
                PixelIcon(if (trouble) PxIcon.Alert else PxIcon.Synced, 18.dp, if (trouble) Px.Need else MarkLook.SYNCED.colour())
                Text(library.message ?: if (failed > 0) "$failed failed" else "Done", style = MaterialTheme.typography.bodyMedium, color = if (trouble) Px.Need else Px.Dim, modifier = Modifier.weight(1f))
            }
            PixelIcon(PxIcon.Right, 14.dp, Px.Dim)
        }
        // How far the whole batch has come: the games finished, plus how much of the one moving now.
        // Sent and waiting on RomM to take it in has no known end, so the bar keeps moving instead.
        if (now != null && now.checking) WorkingBar()
        else if (now != null && batch.isNotEmpty()) PixelBar((library.place - 1 + now.percent / 100f) / batch.size, Modifier.fillMaxWidth())
    }
}

/** What a list of games can be sorted by (R108). */
enum class Order(val word: String) { NAME("Name"), SIZE("Size"), PLAYED("Last played") }

/** Games in the order asked for, by name where that says nothing. [playedAt] is when each was last played here. */
internal fun inOrder(list: List<Entry>, order: Order, playedAt: Map<String, Long>): List<Entry> = when (order) {
    Order.NAME -> list.sortedBy { it.title.lowercase() }
    Order.SIZE -> list.sortedWith(compareBy({ -(it.game?.sizeBytes ?: 0) }, { it.title.lowercase() }))
    Order.PLAYED -> list.sortedWith(compareBy({ -(playedAt[it.key] ?: 0) }, { it.title.lowercase() }))
}

/** What a search on Games finds: of the games the open tab lists, wherever they are, those whose title has these words (R97). */
internal fun searched(side: List<Entry>, query: String): List<Entry> = side.filter { query.trim().lowercase() in it.title.lowercase() }

/** What was found by typing, instead of the page on home: the games that have been played first. */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.FoundGames(engine: Engine, entries: List<Entry>, words: String, open: (String) -> Unit) {
    val everything by produceState<List<Game>?>(null, entries) { value = withContext(Dispatchers.IO) { engine.games(entries, null).filter { !it.orphan } } }
    val matches = remember(words, everything) { everything.orEmpty().filter { words in it.title.lowercase() }.sortedWith(compareBy({ !it.played }, { it.title.lowercase() })).take(300) }
    Heading("Found", if (everything == null) "" else matches.size.toString())
    if (matches.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth()) { Empty(if (everything == null) "LOADING" else "NO RESULTS") }
    else Box(Modifier.weight(1f).fillMaxWidth()) { AtCardScale { LazyVerticalGrid(GridCells.FixedSize(LocalCard.current.width), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(CardGap), verticalArrangement = Arrangement.spacedBy(CardGap)) {
        items(matches, key = { it.key }) { game -> GameTile(engine, game, mixed = true) { open("game|" + game.key) } }
    } } }
}

// ---------------------------------------------------------------------------------------- home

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
private fun DiskoTray(items: List<TrayItem>, lately: List<Pair<Long, String>>, start: Int, log: () -> Unit, close: () -> Unit) {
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
                Column(Modifier.weight(1f)) {
                    if (items.size > 1) Text("${at.coerceIn(0, items.size - 1) + 1} OF ${items.size}", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
                    Text((one?.title ?: "Nothing to review"), color = if (one?.needs == true) Px.Need else Px.Ink, fontFamily = HeadFont, fontSize = 22.sp, lineHeight = 26.sp)
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (one != null) one.content()
                // Nothing waiting: the last few things it did, so pressing it always shows something.
                else if (lately.isEmpty()) Text("No activity", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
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
object Shoulders {
    val pressed = mutableStateOf<Pair<Int, Long>?>(null)
    /** What moves between the tabs of the page on show (R108), or null on a page without any. */
    var tabs: ((Int) -> Unit)? = null
}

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
    val loading = loaded == null || !library.read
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
    // A newer save that cannot be put in place while its emulator is open: the emulator's name, so the user knows what to close.
    val blockedBy = snapshot.statuses.firstOrNull { it.state == GameState.WAITING_FOR_EMULATOR && it.path != null }
        ?.let { Emulators.nameOf(engine.library.saveOwner(Entry(it.platform.orEmpty(), it.title, null, it))) }
    // The status page's tiles, worked out off the screen's own thread (R100).
    // Null until they are: that there is no emulator is said once it is known (R117).
    val tiles by produceState(keptTiles, snapshot, tick, installed.size, stateStatuses, library.games) { value = withContext(Dispatchers.IO) { engine.tiles(installed) }.also { keptTiles = it } }
    // An emulator that started syncing while the app was closed: Disko says it once more here (R104).
    var started by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(Unit) { started = withContext(Dispatchers.IO) { engine.takeLiveNewsForApp() } }
    val moving = library.current
    val failed = library.failed.isNotEmpty() && moving == null

    var trayOpen by rememberSaveable { mutableStateOf(false) }
    var trayAt by remember { mutableIntStateOf(0) }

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
        for (found in offered) add(Pending("${found.label} is not synced.", "Set up", true) { open("link|${found.emulator.id}") })
    }
    // A folder the app moved to by itself is said until it has been seen.
    val movedFolders = remember(snapshot, tick) { engine.movedFolders() }
    // An emulator opened without a new save is said once for each time (R18).
    val unsaidUses = remember(snapshot, tick) { engine.unsaidUses() }
    // The tray: every decision and every detail, one after another.
    val tray = buildList {
        for (status in snapshot.needUser) add(TrayItem(headline(status), true) { AttentionCard(engine, status, busy = false, onPage = false) })
        for (ask in asks) add(TrayItem(if (ask.required) "Setup to finish" else "Found", ask.required) {
            PixelCard(Modifier.fillMaxWidth(), fill = if (!ask.required) Px.Panel else if (Px.dark) Color(0x33FFD23F) else Color(0x55FFD23F)) {
                Text(ask.say, color = Px.Ink, fontFamily = BodyFont, fontSize = 22.sp, lineHeight = 23.sp)
                PixelButton(ask.button, { trayOpen = false; ask.act() })
            }
        })
        if (movedFolders.isNotEmpty()) add(TrayItem("RetroArch folder changed", false) { MovedFolderCard(movedFolders) { engine.movedFoldersSeen(); tick++ } })
    }
    val required = snapshot.needUser.size + (if (failed) 1 else 0) + asks.count { it.required }

    // What the mascot brings up on the page, one at a time, round and round: nothing is said once and forgotten.
    val pending = buildList {
        if (waiting > 0) {
            // It is decided on the game's own page, beside its history. Said by the game's name, not as a number.
            val first = snapshot.needUser.first()
            add(Pending(if (waiting == 1) shortTitle(first.title) + ": " + headline(first).replaceFirstChar { it.lowercase() } + "." else "$waiting games need a decision.", "Review", true) {
                val page = engine.library.entries(engine.library.flow.value.games, snapshot.statuses).firstOrNull { it.status?.key == first.key && it.status.source == first.source }
                if (page != null) open("game|" + page.key) else { trayAt = 0; trayOpen = true } })
        }
        if (failed) add(Pending("Some games did not make it across.", "View", true) { open("queue") })
        addAll(asks)
        // One at a time: looking at one says it is seen, and the next is said.
        unsaidUses.firstOrNull()?.let { id -> add(Pending("You opened ${Emulators.nameOf(id)}, but I saw no new save.", "View", false) { open("link|$id") }) }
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
    val stands = tiles.orEmpty()
    val stuck = stands.firstOrNull { it.mark == Engine.Mark.NEEDS }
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
        moving != null -> "Transferring games: ${library.place} of ${library.batch.size}."
        snapshot.syncing -> "Syncing your saves."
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
        snapshot.problem != null -> "A saves folder is out of reach. Check the SD card."
        blockedBy != null -> "A newer save is ready. Close $blockedBy and I'll download it."
        started.isNotEmpty() -> "I'm looking after ${started.joinToString(" and ") { Emulators.nameOf(it) }} now."
        stuck != null -> "${stuck.name}: ${stuck.words.lowercase()}."
        stands.any { it.mark == Engine.Mark.GOING && it.words.startsWith("Uploading") } -> "Uploading games, so their saves can follow."
        stands.any { it.mark == Engine.Mark.GOING } -> "Some games wait for Wi-Fi to upload."
        stands.none { it.mark == Engine.Mark.SYNCED } && stands.any { it.words == "Save once to start" } -> "Play and save once. I'll pick it up."
        loading -> null
        played == 0 -> "Play something. I'll look after the save."
        // Not on the server is said on the cards, and is no news for him (R92).
        safe + localOnly < played -> "$safe of $played games are synced. The rest are waiting."
        else -> null
    }
    // Pressing him or his words: what is moving while games move, the page of something that is only worth a look, else his tray.
    val press: () -> Unit = {
        val at = now
        if (moving != null) open("queue")
        else if (at != null && waiting == 0 && failed) open("queue")
        else if (at != null && !at.required) at.act()
        else if (tray.isEmpty() && stuck != null) open("emu|" + stuck.id)
        else if (tray.isEmpty()) open("history")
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
                // A look at once. How things stand is on the cards and with Disko. Paused from the notification, pressing it resumes.
                Chip(if (pausedAll) "Resume" else "Sync", {
                    if (pausedAll) { pausedAll = false; store.pausedAll = false; engine.activity.add("Sync resumed on this device.") }
                    engine.pressed = true
                    scope.background { engine.sync() }
                }) { PixelIcon(if (pausedAll) PxIcon.Pause else PxIcon.Sync, 20.dp, if (moving != null || snapshot.syncing) Px.Accent else if (pausedAll) Px.Dim else Px.Ink) }
            }
            if (searchOpen) SearchField(query, { query = it }, Modifier.fillMaxWidth(), ready = true)

            // Typing replaces the page with what was found.
            if (searching) {
                FoundGames(engine, entries, words, open)
                return@Column
            }

            val shown = recent.take(12)
            Switched({ tab.intValue }, Modifier.weight(1f).fillMaxWidth()) { which ->
                if (which == 0) {
                    val tiles = tiles
                    if (tiles == null) Unit
                    else if (tiles.isEmpty()) Text("No emulator found", style = MaterialTheme.typography.bodyMedium, color = Px.Dim, modifier = Modifier.align(Alignment.Center))
                    else CardPages(tiles.size) { at ->
                        val tile = tiles[at]
                        val found = installed.firstOrNull { it.emulator.id == tile.id }
                        EmulatorTile(tile, found?.icon, tile.at, Modifier.place("tile:" + tile.id)) {
                            open(if (engine.chosen(tile.id) && !tile.dimmed) "emu|${tile.id}" else "link|${tile.id}")
                        }
                    }
                }
                else if (shown.isEmpty()) { if (library.read && !loading) Text("No games played", style = MaterialTheme.typography.bodyMedium, color = Px.Dim, modifier = Modifier.align(Alignment.Center)) }
                else CardPages(shown.size) { at -> GameTile(engine, shown[at], mixed = true) { open("game|" + shown[at].key) } }
            }
        }
        if (trayOpen) DiskoTray(tray, remember(snapshot) { engine.activity.entries().take(6) }, trayAt, { trayOpen = false; open("history") }) { trayOpen = false }
    }
}

// ----------------------------------------------------------------------------- one emulator

/**
 * One emulator, as its own place (R101): the games played in it, and every game it can open, as the two tabs of
 * the page's bar.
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
    // Turned off on its settings page: there is nothing of it here any more (R14).
    LaunchedEffect(snapshot) { if (engine.skipped(id)) back() }
    // Every game on this device for this emulator, A to Z. Orphan saves are not games: they are on the folder page.
    val stateStatuses by engine.states.collectAsState()
    // Null until the games on the device have been read: then nothing is said of them (R117).
    val known = engine.library.flow.collectAsState().value.read
    val listed by produceState(keptEmulator[id], entries, stateStatuses, known) {
        if (known) value = withContext(Dispatchers.IO) { engine.pageGames(entries, id) }.also { keptEmulator[id] = it }
    }
    val read = listed != null
    val all = listed.orEmpty()
    val played = remember(all) { engine.playedGames(all) }
    val asking = remember(played) { played.filter { engine.markOf(it) == Engine.Mark.NEEDS } }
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
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = searchOpen) { searchOpen = false; query = "" }
    LaunchedEffect(place) { if (!every) placeKept.value = place }
    // The first time Local is opened, every game that can be fixed starts ticked; after that the ticks are the user's.
    LaunchedEffect(place, fixable.size) {
        val once = sticky("emu:$id:ticked", "")
        if (place == Standing.LOCAL.name && fixable.isNotEmpty() && once.value.isEmpty()) { engine.library.toggle(fixable.map { it.key }, true); once.value = "yes" }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(CardGap)) {
        val ready = found == null || link == Link.READY
        PageBar(
            shortTitle(pageTitle("emu|$id") { found?.label ?: Emulators.nameOf(it) }), back, found?.icon, "", below = every,
            // Something here waits for the user: it is the first card, with its mark, and pressing him goes to it.
            mood = if (asking.isEmpty()) LocalDisko.current.mood else Mood.ALERT, press = asking.firstOrNull()?.let { first -> { open("game|" + first.key) } } ?: LocalDisko.current.press,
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
                    if (ready) Chip("Search", { searchOpen = !searchOpen; query = "" }, on = searchOpen) { PixelIcon(PxIcon.Search, 20.dp, if (searchOpen) Px.OnAccent else Px.Ink) }
                    // Its settings, behind one button (R101): where its saves are, Off, and save states.
                    Chip("Settings", { open("link|$id") }, dot = link != Link.READY) { PixelIcon(PxIcon.Gear, 20.dp, Px.Ink) }
                }
            },
            middle = if (!ready) null else ({
                if (searchOpen) SearchField(query, { query = it }, Modifier.widthIn(max = 340.dp), ready = true)
                else if (every) Text("${chosenGames.size} of ${fixable.size} · ${size(chosenGames.sumOf { it.sizeBytes })}", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
                // Which games are shown. How a game's saves stand is the mark on its card.
                else Tabs(listOf(Tab("Played", PxIcon.Pad, played.size.takeIf { read }), Tab("All games", PxIcon.Grid, all.size.takeIf { read })), if (place == "all") 1 else 0, keys = true) { place = if (it == 1) "all" else "played" }
            }),
        )
        if (found != null && link != Link.READY) {
            // Not ready: one card saying what it wants, with the one button that deals with it.
            val want = wantOf(link, found)
            PixelCard(Modifier.fillMaxWidth(), fill = if (want != null) (if (Px.dark) Color(0x33FFD23F) else Color(0x55FFD23F)) else Px.Panel) {
                StageRow(
                    found.label, want?.first ?: "This emulator is not supported.",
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
        val shown = when {
            searching -> matches
            place == "all" -> all
            every -> local
            else -> played
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (shown.isEmpty()) { if (read) Empty(if (searching) "NO RESULTS" else if (place == "all") "NO GAMES FOUND" else "NO GAMES PLAYED") }
            // A list of its own for each thing shown, so each keeps the page it was on.
            else androidx.compose.runtime.key(if (searching) words else place) {
                CardPages(shown.size, if (place == "all" && !searching) remember(shown) { shown.map { letterOf(it.title) } } else null) { at ->
                    val game = shown[at]
                    // Every file of the game that can be sent: one, or one per disc.
                    val sendable = if (every && !searching) game.entries.mapNotNull { it.game?.key }.distinct().filter { it in canFix } else emptyList()
                    // Under Local, a game whose file can be sent has a tick box; tapping the tile still opens it.
                    if (sendable.isNotEmpty()) GameTile(engine, game, mixed = true, ticked = sendable.all { it in picked }, onTick = { engine.library.toggle(sendable, !sendable.all { it in picked }) }) { open("game|" + game.key) }
                    else GameTile(engine, game, mixed = every) { open("game|" + game.key) }
                }
            }
        }
    }
}

/** A system as the one card: the picture of one of its games, its name, and a line. */
@Composable
private fun SystemCard(engine: Engine, system: String, face: Entry, faces: List<Entry>, line: String, lineColour: Color = Px.Dim, done: Boolean = false, onClick: () -> Unit) {
    // The first of its games that has a picture, looking no further than a few.
    val picture by produceState<ImageBitmap?>(null, system, face.key) {
        value = withContext(Dispatchers.IO) { (sequenceOf(face) + faces.asSequence()).take(12).firstNotNullOfOrNull { engine.library.cover(it) } }
    }
    ArtCard(if (system == Library.OTHER_SAVES) "Other" else Systems.name(system), line, null, Modifier.place("system:$system"), lineColour = lineColour, dimmed = done, onClick = onClick) {
        CardArt(picture, system)
    }
}

// ------------------------------------------------------------------------------- RomM manager

/** The three things there are to do with game files, each a tab of Games (R97, R111). */
private enum class Side(val word: String, val icon: PxIcon, val done: String) {
    UPLOAD("Upload", PxIcon.Upload, "All uploaded"), DOWNLOAD("Download", PxIcon.Download, "All downloaded"), REMOVE("Remove", PxIcon.Trash, "No games to remove")
}

/**
 * The game files, apart from the saves. Three lists that never mix: Upload is what this device has and the server
 * does not; Download is what the server has and this device does not; Remove is what both have, to make room here.
 * A system is a card (R97); opened, it is that system's games to tick.
 */
@Composable
fun RommScreen(engine: Engine, needed: Boolean, open: (String) -> Unit, back: () -> Unit) {
    val library by engine.library.flow.collectAsState()
    val entries = rememberEntries(engine)
    val picked by engine.library.picked.collectAsState()
    LaunchedEffect(Unit) { engine.library.refreshSoon() }
    // Reached from "unsent" on the home screen, the list is only the games that saves are waiting on.
    val toSend = remember(entries, needed) { entries.filter { it.onlyHere && (!needed || it.status?.state == GameState.NO_GAME) }.distinctBy { if (needed) it.game?.key else it } }
    val toGet = remember(entries) { entries.filter { it.onlyServer } }
    val both = remember(entries) { entries.filter { it.game?.canRemove == true }.distinctBy { it.game?.key } }
    val sideKept = remember { sticky("romm:tab", Side.UPLOAD.name) }
    var chosenSide by remember { mutableStateOf(Side.entries.firstOrNull { it.name == sideKept.value } ?: Side.UPLOAD) }
    val way = if (needed) Side.UPLOAD else chosenSide
    val side = when (way) { Side.UPLOAD -> toSend; Side.DOWNLOAD -> toGet; Side.REMOVE -> both }
    val orderKept = remember { sticky("romm:sort", Order.NAME.name) }
    var order by remember { mutableStateOf(Order.entries.firstOrNull { it.name == orderKept.value } ?: Order.NAME) }
    val playedAt by produceState<Map<String, Long>>(emptyMap(), entries, order) { if (order == Order.PLAYED) value = withContext(Dispatchers.IO) { entries.associate { it.key to engine.savedAt(it) } } }
    val bySystem = remember(side) { side.groupBy { it.system } }
    // Every system there is on the side being looked at, so nothing seems to have gone missing: Upload has every
    // system with games on this device; Download, every system RomM has. Those with nothing to do come last.
    val everySystem = remember(entries, way, needed, bySystem, order, playedAt) {
        (if (needed) toSend.map { it.system }.distinct() else entries.filter { it.game != null && when (way) { Side.UPLOAD -> it.game.here; Side.DOWNLOAD -> it.game.onServer; Side.REMOVE -> it.game.canRemove } }.map { it.system }.distinct())
            .sortedWith(compareBy({ it !in bySystem }, {
                when (order) { Order.NAME -> 0L; Order.SIZE -> -bySystem[it].orEmpty().sumOf { one -> one.game?.sizeBytes ?: 0 }; Order.PLAYED -> -(bySystem[it].orEmpty().maxOfOrNull { one -> playedAt[one.key] ?: 0 } ?: 0) }
            }, { Systems.name(it).lowercase() }))
    }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var sortOpen by rememberSaveable { mutableStateOf(false) }
    val words = query.trim().lowercase()
    val system = chosen?.takeIf { it in everySystem && !needed }
    androidx.activity.compose.BackHandler(enabled = system != null || searchOpen) { if (searchOpen) { searchOpen = false; query = "" } else chosen = null }
    // The short list of games that saves wait on is one list; anything else is one system at a time.
    val searching = searchOpen && words.length >= 2 && system == null && !needed
    val list = remember(system, bySystem, needed, order, playedAt, searching, words) { inOrder(if (searching) searched(side, words) else if (needed) side else bySystem[system].orEmpty(), order, playedAt) }
    fun able(from: List<Entry>): List<LibraryGame> = when (way) { Side.UPLOAD -> uploadable(from); Side.DOWNLOAD -> downloadable(from); Side.REMOVE -> from.mapNotNull { it.game }.filter { it.canRemove } }
    val movable = able(list)
    val can = remember(movable) { movable.map { it.key }.toSet() }
    val ticked = able(side).distinctBy { it.key }.filter { it.key in picked }
    val noFolder = engine.library.romsRoots.isEmpty()
    // Read again whenever the games are: that is when it changes.
    val free by produceState<Long?>(null, library.games) { value = withContext(Dispatchers.IO) { engine.library.freeBytes() } }
    var said by remember(way, system) { mutableStateOf("") }
    fun untick() = engine.library.toggle(ticked.map { it.key }, false)
    val actions: @Composable () -> Unit = {
        val all = movable.isNotEmpty() && movable.all { it.key in picked }
        PixelButton(if (all) "None" else "All", { engine.library.toggle(movable.map { it.key }, !all) }, primary = false, enabled = movable.isNotEmpty())
        // What to do with them is offered once there is something ticked.
        if (ticked.isNotEmpty()) when (way) {
            Side.UPLOAD -> if (engine.canUpload) {
                // Later: they wait for the device to charge on Wi-Fi, so a large batch goes overnight (R98).
                PixelButton("Later", { engine.library.uploadLater(ticked); untick() }, primary = false, icon = PxIcon.Clock)
                PixelButton("Upload", { engine.library.upload(ticked); untick() }, icon = PxIcon.Upload)
            }
            Side.DOWNLOAD -> if (!noFolder) PixelButton("Download", { engine.library.download(ticked); untick() }, icon = PxIcon.Download)
            Side.REMOVE -> RemoveButton(engine, ticked, compact = false, removed = { untick() }) { said = it }
        }
    }
    // Everything ticked, whichever system it is of: that is what goes.
    val chosenLine: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (ticked.isNotEmpty()) Text("${ticked.size} · ${size(ticked.sumOf { it.sizeBytes })}", color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 19.sp, maxLines = 1)
            val line = said.ifEmpty { if (way == Side.UPLOAD && ticked.isNotEmpty() && engine.canUpload) "Later: while charging on Wi-Fi" else "" }
            if (line.isNotEmpty()) Text(line, color = if (said.isNotEmpty()) Px.Need else Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 16.sp, maxLines = 2)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(CardGap)) {
            if (system == null && !needed) {
                TopBar({ Section.GAMES }) {
                    Chip("Search", { searchOpen = !searchOpen; query = ""; sortOpen = false }, on = searchOpen) { PixelIcon(PxIcon.Search, 20.dp, if (searchOpen) Px.OnAccent else Px.Ink) }
                    Chip("Sort", { sortOpen = !sortOpen; searchOpen = false; query = "" }, on = sortOpen) { PixelIcon(PxIcon.Sort, 20.dp, if (sortOpen) Px.OnAccent else Px.Ink) }
                    val moving = library.active.size
                    Chip("Queue", { open("queue") }, dot = library.failed.isNotEmpty()) {
                        if (moving == 0) PixelIcon(PxIcon.Queue, 20.dp, Px.Ink)
                        else Text(moving.toString(), color = Px.Accent, fontFamily = HeadFont, fontSize = 16.sp)
                    }
                }
                // What is found is ticked and moved from the search's own line: there is no second one.
                if (searchOpen) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SearchField(query, { query = it }, Modifier.weight(1f), ready = true)
                    if (searching) {
                        if (ticked.isEmpty()) Text(list.size.toString(), color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, maxLines = 1)
                        chosenLine(); actions()
                    }
                }
                if (sortOpen) Choices(Order.entries.map { it.word }, order.ordinal) { order = Order.entries[it]; orderKept.value = order.name }
                else if (!searchOpen) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Tabs(listOf(Tab(Side.UPLOAD.word, Side.UPLOAD.icon, toSend.size), Tab(Side.DOWNLOAD.word, Side.DOWNLOAD.icon, toGet.size), Tab(Side.REMOVE.word, Side.REMOVE.icon, both.size)), way.ordinal, named = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }) { chosenSide = Side.entries[it]; sideKept.value = chosenSide.name }
                    Text(free?.let { size(it) + " free" }.orEmpty(), color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
                }
            } else PageBar(
                if (needed) "Not on server" else Systems.name(system!!), { if (system != null) chosen = null else back() }, note = list.size.toString(), below = true,
                right = { actions() },
                middle = { chosenLine() },
            )
            // What stands in the way is asked for here, with the button that settles it, and only while it does.
            if (noFolder) FixCard("Games folder", "No games folder selected", "Add") { open("folders") }
            else if (way == Side.UPLOAD && !engine.canUpload) FixCard("Server", if (engine.store.paired) "Uploads not allowed" else "No server connected", if (engine.store.paired) "Allow" else "Connect") { open("server") }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (system == null && !needed && !searching) {
                    if (everySystem.isEmpty()) Empty(if (library.loading || !library.read) "LOADING" else "NO GAMES FOUND")
                    else androidx.compose.runtime.key(way) {
                        CardPages(everySystem.size) { at ->
                            val one = everySystem[at]
                            val here = bySystem[one].orEmpty()
                            val ticks = here.count { it.key in picked }
                            val faces = remember(entries, one) { entries.filter { it.system == one && it.game != null }.take(12) }
                            // How many of a system's games are ticked, so a selection made elsewhere is never a surprise.
                            SystemCard(
                                engine, one, faces.first(), faces,
                                if (here.isEmpty()) way.done else if (ticks > 0) "$ticks of ${here.size}" else if (order == Order.SIZE) size(here.sumOf { it.game?.sizeBytes ?: 0 }) else "${here.size}" + if (here.size == 1) " game" else " games",
                                if (ticks > 0) Px.Accent else Px.Dim, done = here.isEmpty(),
                            ) { chosen = one }
                        }
                    }
                }
                else if (list.isEmpty()) Empty(if (library.loading) "LOADING" else if (searching) "NO RESULTS" else way.done.uppercase())
                else androidx.compose.runtime.key(system, way, if (searching) words else "") {
                    CardPages(list.size, if (order == Order.NAME) remember(list) { list.map { letterOf(it.title) } } else null) { at ->
                        val entry = list[at]
                        val game = entry.game!!
                        val moving = library.transfer(game.key)?.takeIf { !it.done && it.error == null }
                        ArtCard(
                            shortTitle(entry.title),
                            // One that cannot be chosen says why, where its size would be.
                            if (moving != null) (if (moving.checking) "Checking" else "${moving.percent}%") else if (game.key !in can) "Not supported" else size(game.sizeBytes),
                            null, Modifier.place("file:" + game.key), lineColour = if (moving != null) Px.Accent else Px.Dim, dimmed = game.key !in can,
                            onClick = { if (game.key in can && moving == null) engine.library.toggle(listOf(game.key), game.key !in picked) },
                            corners = { if (game.key in can && moving == null) TickBox(game.key in picked) },
                        ) { FileArt(engine, entry) }
                    }
                }
            }
        }
        // What is moving, over the foot of the page: nothing on it changes place.
        if (library.batch.isNotEmpty() || library.message != null) Box(Modifier.align(Alignment.BottomCenter).widthIn(max = 620.dp)) { TransferCard(engine, library) { open("queue") } }
    }
}

/** The one thing in the way of a page, and the button that settles it. */
@Composable
private fun FixCard(name: String, line: String, button: String, act: () -> Unit) {
    PixelCard(Modifier.fillMaxWidth(), fill = if (Px.dark) Color(0x33FFD23F) else Color(0x55FFD23F)) {
        StageRow(name, line, lead = { NeedMark() }, lineColour = Px.Ink) { PixelButton(button, act) }
    }
}
