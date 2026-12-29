package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.Because
import io.github.anakin06labs.pixelrelay.core.Verdict
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import io.github.anakin06labs.pixelrelay.core.GameStatus
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.key.key
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.anakin06labs.pixelrelay.core.RowFacts
import io.github.anakin06labs.pixelrelay.core.SaveLink
import io.github.anakin06labs.pixelrelay.core.SaveRows
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.Systems
import io.github.anakin06labs.pixelrelay.core.waitsForEmulator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

/** A time in as few characters as possible: "4:30 PM" today, then "Yesterday", then "20 Dec". Empty when it is not known. */
fun savedShort(millis: Long, now: Long = System.currentTimeMillis(), zone: java.time.ZoneId = java.time.ZoneId.systemDefault(), locale: java.util.Locale = java.util.Locale.getDefault()): String = when {
    millis <= 0 -> ""
    dayOf(millis, zone) == dayOf(now, zone) -> clockOf(millis, zone, locale)
    dayOf(millis, zone) == dayOf(now, zone).minusDays(1) -> "Yesterday"
    else -> dateOf(millis, now, zone, locale)
}

/** The day a game was last saved, on its card (PR-SCREEN-3): "Today", "Yesterday", then "25 Dec". Empty when it is not known. */
fun savedDay(millis: Long, now: Long = System.currentTimeMillis(), zone: java.time.ZoneId = java.time.ZoneId.systemDefault(), locale: java.util.Locale = java.util.Locale.getDefault()): String = when {
    millis <= 0 -> ""
    dayOf(millis, zone) == dayOf(now, zone) -> "Today"
    dayOf(millis, zone) == dayOf(now, zone).minusDays(1) -> "Yesterday"
    else -> dateOf(millis, now, zone, locale)
}

/** The day with the time of day: "Today, 4:30 PM", "Yesterday, 9:15 PM", "13 Dec, 9:43 PM". */
fun savedLong(millis: Long, now: Long = System.currentTimeMillis(), zone: java.time.ZoneId = java.time.ZoneId.systemDefault(), locale: java.util.Locale = java.util.Locale.getDefault()): String =
    savedDay(millis, now, zone, locale).let { if (it.isEmpty()) it else it + ", " + clockOf(millis, zone, locale) }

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
        appStorage = appStorage(id) || needsUnlock(id),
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

/** A picture filling a card's square, kept from its top; without one, the system's kind of cartridge. */
@Composable
private fun CardArt(picture: ImageBitmap?, system: String) {
    if (picture != null) Image(picture, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
    else Box(Modifier.fillMaxSize().background(Px.Panel), contentAlignment = Alignment.Center) { PixelIcon(if (Systems.of(system)?.disc == true) PxIcon.Disc else PxIcon.Cart, 42.dp, Px.Dim) }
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

/**
 * How a game stands (PR-SCREEN-3): the one of its saves that matters most, by the same decision that marks its emulator. Null for a game never
 * played, and for a game that is missing on the server, which has no state at all (PR-GAME-3).
 */
internal fun Engine.standOf(game: Game): Verdict? {
    if (game.missing) return null
    val all = game.saves.mapNotNull { (entry, _) -> entry.status?.let { standOf(it) } }
    // A save that says nothing yet says so: that its save states are in step is not said of it.
    if (all.isEmpty() && game.saves.any { (entry, _) -> entry.status?.state.let { it != null && it != GameState.EMPTY } }) return null
    // Its save states count like its saves, as they do for its emulator.
    return io.github.anakin06labs.pixelrelay.core.Standing.together(all + game.states.ifEmpty { listOfNotNull(game.state) }.mapNotNull(::standOf))
}
internal fun Engine.markOf(game: Game): Engine.Mark? = standOf(game)?.let(::markOf)

/** The same for a save state. */
internal fun Engine.markOf(state: io.github.anakin06labs.pixelrelay.core.StateStatus): Engine.Mark? = standOf(state)?.let(::markOf)

/** The sign of a game: a newer save that waits for its emulator to be closed says so, as Disko and the bottom card do (PR-FIND-7.2). */
internal fun Engine.signOf(game: Game): Sign? = standOf(game)?.let { so ->
    when (so.because) {
        Because.PROVEN -> Sign.SYNCED
        Because.WRITTEN, Because.UPLOADING, Because.DOWNLOADING -> Sign.CHECKING
        Because.NEWER -> Sign.NEWER
        Because.TWO, Because.HELD -> Sign.NEEDS
        Because.UNPLACED -> Sign.WAITING
        // Not synced, and nothing the player could do about it here: gray (PR-SCREEN-3.4).
        Because.NO_ANSWER, Because.FAILED, Because.UNTOLD, Because.TOO_LARGE, Because.HERE_ONLY, Because.UNREAD, Because.UNSEEN -> Sign.AWAY
        Because.PAUSED -> null
    }
}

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
    /** A save was held, or two devices disagree. The only one that is colored. */
    NEEDS(PxIcon.Alert, Tone.NEEDS, "Review"),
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
    /** All of them. */
    val states: List<io.github.anakin06labs.pixelrelay.core.StateStatus> = emptyList(),
    /** Its saves in the emulator asked about cannot be synced, and it has none that is (PR-FIND-8). */
    val unsupported: Boolean = false,
) {
    /** The entry that stands for the game: for its cover, its page, and for sending its ROM. */
    val face: Entry = saves.firstOrNull { it.first.game != null }?.first ?: saves.firstOrNull()?.first ?: Entry(system, title, rom, null)
    val key: String get() = face.key
    /**
     * The game is on this device and the server lacks it (PR-GAME-3). It is not looked after at all: no save and no save state of
     * it is listed or counted, it has no mark and no page, and nothing of it is ever deleted. It is listed where its file is, grayed.
     */
    val missing: Boolean get() = rom != null && rom.here && !rom.onServer
    /** It has been played here: at least one save exists for it. */
    val played: Boolean get() = saves.isNotEmpty() || stateCount > 0
    /** Saves with no game anywhere, on this device or on RomM. Not a game, and not listed as one. */
    val orphan: Boolean get() = rom == null
    val at: Long = maxOf(saves.maxOfOrNull { it.second } ?: 0, stateAt)
    val keys: List<String> = saves.mapNotNull { it.first.status?.key }

    /** The emulator it was last played in: whose save, or save state, is the newest (PR-SCREEN-2). Null for a game never played. */
    fun lastIn(library: Library): String? {
        val save = saves.firstOrNull()
        return if (save != null && (state == null || save.second >= stateAt)) library.saveOwner(save.first) else state?.let(::stateOwner)
    }
    /** How the game's progress stands, over all of its saves; for one with save states only, whether they can go anywhere. Null for a game never played. */
    val standing: Standing? = if (saves.isEmpty()) null else run {
        val states = saves.mapNotNull { it.first.status?.state }
        when {
            saves.any { it.first.status?.needsUser == true } -> Standing.NEEDS
            states.any { it == GameState.WAITING_FOR_SERVER || it == GameState.WAITING_FOR_EMULATOR || it == GameState.WRITING || it == GameState.FAILED || it == GameState.PAUSED } -> Standing.WAITING
            else -> Standing.SYNCED
        }
    }
}

/**
 * The games on this device, each with its ROM and all of its saves gathered under it. A game is here
 * when its file is. With [playedOnly], only games that have a save.
 * [owner] keeps one emulator's games: a played game belongs to the emulator its saves are in, an
 * unplayed one to the emulator that runs its system.
 */
internal fun Engine.games(entries: List<Entry>, owner: String?, playedOnly: Boolean = false, /** Also which of them are not supported. It reads files: not on the screen's own thread. */ limits: Boolean = false): List<Game> {
    val limited by lazy { limitsOf(owner!!) }
    fun saved(entry: Entry) = entry.status != null && entry.status.state != GameState.EMPTY
    // A game played only on save states has been played all the same: its states count, by the game they belong to.
    val statesOf = states.value.filter { it.romId != null && it.path != null }.groupBy { it.romId!! }
    fun stated(entry: Entry) = entry.game?.rom?.id in statesOf
    return entries.filter { saved(it) || stated(it) || (!playedOnly && it.game?.here == true) }
        // The discs one playlist names are one game: they are gathered under the playlist's name.
        .groupBy { it.belongs }.values
        // The same file in two folders is one game (PR-GAME-1): both are the server's same game, and of one size.
        .groupBy { list -> list.mapNotNull { one -> one.game?.takeIf { it.here }?.let { game -> game.rom?.let { it.id to game.sizeBytes } } }.toSet().ifEmpty { list.first().belongs } }
        .map { (_, copies) ->
            val list = copies.flatten().let { all -> if (copies.size > 1) all.sortedByDescending(::saved) else all }
            // A game that is missing on the server is not looked after: none of its saves and save states is listed or counted (PR-GAME-3).
            val missing = list.firstNotNullOfOrNull { it.game }.let { it != null && it.here && !it.onServer }
            // On one emulator's page a game has that emulator's saves: a save is a game and the place it sits in.
            val saves = if (missing) emptyList() else list.filter(::saved).filter { owner == null || library.saveOwner(it) == owner }.map { it to savedAt(it) }.sortedByDescending { it.second }
            val several = list.mapNotNull { it.game?.key }.distinct().size > 1
            // A state is the emulator's that made it: known from where it was found, like a save.
            val theirStates = if (missing) emptyList() else list.mapNotNull { it.game?.rom?.id }.distinct().flatMap { statesOf[it].orEmpty() }.filter { owner == null || stateOwner(it) == owner }
            Game(
                list.first().system, if (several) list.first().gameName else list.first().title, list.firstNotNullOfOrNull { it.game }, saves, list,
                stateAt = theirStates.maxOfOrNull { it.atMillis } ?: 0, stateCount = theirStates.size, stateOwners = theirStates.map(::stateOwner).toSet(),
                state = theirStates.maxByOrNull { it.atMillis }, states = theirStates,
                // What is there comes first: a game with a save of its own, or a save state, is a game like any other.
                unsupported = limits && owner != null && !missing && saves.isEmpty() && theirStates.isEmpty() && list.firstNotNullOfOrNull { it.game }?.let { it.here && limited(it) } == true,
            )
        }
        .filter { game ->
            // The game is what is on this device, and its saves go with it: one whose file is gone is on the server alone, whatever it left here
            // (PR-MATCH-4). Before the games were read nothing is known of any.
            (!library.flow.value.read || game.entries.any { it.here }) && (!playedOnly || game.played) && (owner == null || game.saves.isNotEmpty() || game.stateCount > 0 || owner in library.owners(game.system))
        }
}

/** The emulator a save state was made by: the one whose states folder it was found in. One with none named is RetroArch's. */
internal fun stateOwner(state: io.github.anakin06labs.pixelrelay.core.StateStatus): String = state.source ?: Engine.RETROARCH

/** Every game that has been played here, whichever emulator played it: what the home page lists. */
internal fun Engine.homeGames(entries: List<Entry>): List<Game> = games(entries, null, playedOnly = true).playedFirst()

/** The games an emulator's page lists, A to Z. Orphan saves are not games. */
internal fun Engine.pageGames(entries: List<Entry>, id: String): List<Game> =
    games(entries, id, limits = true).filter { !it.orphan }.sortedBy { it.title.lowercase() }

/** The games that have been played, newest first, with any that need the user before the rest. Orphan saves are not games and are left out. */
private fun List<Game>.playedFirst(): List<Game> = filter { it.played && !it.orphan }
    .sortedWith(compareBy({ it.standing != Standing.NEEDS }, { -it.at }, { it.title.lowercase() }))

/** The icon for the storage a folder is on (PR-SCREEN-3). */
internal object TilePlace {
    /** A card that can be taken out, or the device's own storage. */
    fun icon(place: String): PxIcon = if (place.startsWith("/storage/") && !place.startsWith("/storage/emulated/")) PxIcon.Card else PxIcon.Handheld
    /** The same in words. */
    fun words(place: String): String = if (icon(place) == PxIcon.Card) "SD card" else "This device"
}

/** What a list of games is in the order of (PR-SCREEN-5). */
enum class Order { NAME, PLAYED }
