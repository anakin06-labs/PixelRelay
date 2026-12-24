package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Environment
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.LibraryBuilder
import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.Linked
import io.github.anakin06labs.pixelrelay.core.LocalGame
import io.github.anakin06labs.pixelrelay.core.Matcher
import io.github.anakin06labs.pixelrelay.core.RemotePlatform
import io.github.anakin06labs.pixelrelay.core.RomFolders
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.RommException
import io.github.anakin06labs.pixelrelay.core.Systems
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** A game on its way to the server or to this device. */
data class Transfer(
    val key: String,
    val title: String,
    val upload: Boolean,
    val doneBytes: Long = 0,
    val totalBytes: Long = 0,
    /** Null while waiting or moving; a few words once it has failed. */
    val error: String? = null,
    /** Why it failed, in a sentence a person can act on. */
    val why: String? = null,
    val done: Boolean = false,
    /** Every byte has been sent and RomM is taking the game in: it is not listed there yet. */
    val checking: Boolean = false,
) {
    val percent: Int get() = if (totalBytes <= 0) 0 else (doneBytes * 100 / totalBytes).toInt().coerceIn(0, 100)
}

/** The game library as every screen shows it. */
data class LibraryState(
    val games: List<LibraryGame> = emptyList(),
    val romsFolder: String? = null,
    val loading: Boolean = false,
    /** The games on the device have been read since the app opened: until then an empty list says nothing (R117). */
    val read: Boolean = false,
    val transfers: List<Transfer> = emptyList(),
    /** A few words when the last transfer batch could not start or finish. */
    val message: String? = null,
) {
    val active: List<Transfer> get() = transfers.filter { !it.done && it.error == null }
    fun transfer(key: String): Transfer? = transfers.lastOrNull { it.key == key }
    /** The batch on its way, without what failed in it or before it. */
    val batch: List<Transfer> get() = transfers.filter { it.error == null }
    /** What did not work and wants the user. One that only waits for the server or Wi-Fi goes on by itself. */
    val failed: List<Transfer> get() = transfers.filter { it.error != null && it.error != WAITING }
    /** The one to show: bytes on their way before one the server is taking in. */
    val current: Transfer? get() = active.firstOrNull { it.doneBytes > 0 && !it.checking } ?: active.firstOrNull { it.checking } ?: active.firstOrNull()
    /** Its place in the batch, from 1. */
    val place: Int get() = (transfers.count { it.done || (it.checking && it !== current && current?.checking == false) } + 1).coerceAtMost(batch.size)
}

/** What a game cut off on its way is called: it goes on by itself (R96). */
const val WAITING = "Waiting"

/** Where a game in the queue stands (R110). */
enum class Going { FAILED, MOVING, CHECKING, WAITING, LATER }

/** One game in the queue: which, which way it goes, and how it stands. */
class QueueItem(val key: String, val title: String, val upload: Boolean, val how: Going, val percent: Int, val sizeBytes: Long, val why: String?)

/** One line of a system's list: a game file, a save, or both. */
class Entry(val system: String, val title: String, val game: LibraryGame?, val status: GameStatus?) {
    val key: String get() = game?.key ?: ("save:" + status!!.key)
    /** The game file is on this device and not on the server: it can be uploaded. */
    val onlyHere: Boolean get() = game?.canSend ?: false

    /** The game this line belongs to: its playlist's, for a disc a playlist names (R94), else its own. Never worked out from a name. */
    val gameName: String get() = game?.local?.playlist ?: title

    /** A save whose game is nowhere to be found, on the device or the server. */
    val looseSave: Boolean get() = game == null && status?.state == GameState.NO_GAME
    // A save here does not make the game here: a game whose file is gone from this device can be fetched again.
    val onlyServer: Boolean get() = game != null && !game.here && game.onServer
}

/**
 * The entry called [key], else the one that is the game [last] was: a file here may be called otherwise than the server's,
 * and a game goes by the one it has. The same game on the server, then the same save, then the same name.
 */
fun List<Entry>.sameAs(key: String, last: Entry?): Entry? = firstOrNull { it.key == key } ?: last?.let { was ->
    was.game?.rom?.id?.let { id -> firstOrNull { it.game?.rom?.id == id } }
        ?: was.status?.key?.let { save -> firstOrNull { it.status?.key == save } }
        ?: firstOrNull { it.system == was.system && it.title.equals(was.title, ignoreCase = true) }
}

/**
 * Finds the games on this device, compares them with the server's, and moves games between the two
 * when the user asks. Saves are synced by themselves; games only ever move on request.
 */
class Library(private val context: Context, private val engine: Engine) {
    private val store get() = engine.store
    private val state = MutableStateFlow(LibraryState(romsFolder = store.romsFolder))
    val flow: StateFlow<LibraryState> get() = state

    /** The games the user has ticked to send or fetch, by key. Kept while they move between systems. */
    val picked = MutableStateFlow<Set<String>>(emptySet())

    fun toggle(keys: Collection<String>, on: Boolean) { picked.value = if (on) picked.value + keys else picked.value - keys.toSet() }

    /** What this device's files have been tied to, kept from one look to the next. */
    val links = io.github.anakin06labs.pixelrelay.core.LinkLedger(File(context.filesDir, "links.json"))

    private val worker = Executors.newSingleThreadExecutor()
    private val mover = Executors.newSingleThreadExecutor()
    /** What the server does with a game after its bytes: put it together, then list it. Each beside the sending (R96). */
    private val joiner = Executors.newSingleThreadExecutor()
    private val lister = Executors.newSingleThreadExecutor()
    private val hashes = ConcurrentHashMap<String, String>()
    @Volatile private var lastRefresh = 0L

    /** How often each game was put on its way or taken off it. A transfer goes on only while its game's number is the one it began with. */
    private val turns = ConcurrentHashMap<String, Int>()
    private fun newTurn(key: String): Int = turns.merge(key, 1, Int::plus)!!
    @Volatile private var platforms: List<RemotePlatform> = emptyList()

    @Volatile private var installedIds: Set<String>? = null

    val romsRoot: File? get() = store.romsFolder?.let(::File)?.takeIf { it.isDirectory }

    /** Every game folder the user has linked. */
    val romsRoots: List<File> get() = linkedRoots.filter { it.isDirectory }

    /** The same, with one that cannot be reached now, such as on a card that is out. */
    val linkedRoots: List<File> get() = (listOfNotNull(store.romsFolder) + store.moreRoms.sorted()).distinct().map(::File)

    /** Held while the linked folders are read and changed: the look for them and the user may both do so at one moment (R91). */
    private val folders = Any()

    fun addFolder(path: String) {
        synchronized(folders) {
            if (store.romsFolder == null) store.romsFolder = path else if (path != store.romsFolder) store.moreRoms = store.moreRoms + path
            store.romsAsked = true
        }
        refresh()
    }

    fun removeFolder(path: String) {
        synchronized(folders) {
            if (store.romsFolder == path) { store.romsFolder = store.moreRoms.sorted().firstOrNull(); store.moreRoms = store.moreRoms - store.romsFolder.orEmpty() }
            else store.moreRoms = store.moreRoms - path
        }
        refresh()
    }

    /** Storage roots: shared storage, then each SD card. */
    private fun roots(): List<File> = Storage.roots()

    /** The games folder on each storage that has one, the fullest first. */
    fun detectFolders(): List<File> = lookForTest?.invoke() ?: RomFolders.detectAll(roots())
    /** Tests only: what a look for games folders finds, and how long it takes. */
    internal var lookForTest: (() -> List<File>)? = null

    fun useFolder(path: String?) {
        synchronized(folders) { store.romsFolder = path; store.romsAsked = true }
        refresh()
    }

    /** Looks again, unless it did within the last few minutes. Called after every sync pass. */
    fun refreshSoon() {
        if (System.currentTimeMillis() - lastRefresh > 5 * 60_000 || state.value.games.isEmpty()) refresh()
    }

    /**
     * Reads the games again unless that was done a moment ago, for a page that is opened (R124). When a game was added or
     * removed outside the app, a look follows, so its saves are told as they are too. Not for the main thread.
     */
    fun upToDate() {
        if (System.currentTimeMillis() - lastRefresh < 5_000 && !state.value.loading) return
        fun here() = state.value.games.mapNotNull { it.local?.path }.toSet()
        val before = here(); refreshNow()
        if (here() != before) SyncService.look(context)
    }

    /** A game that has just arrived is here from that moment, without waiting for the rest of the batch (R124). */
    private fun nowHere(key: String, folder: File, at: File) {
        val found = runCatching { RomFolders.scan(folder.parentFile ?: folder, only = folder) }.getOrDefault(emptyList()).firstOrNull { it.path == at.path || File(it.path).parentFile == at } ?: return
        state.update { now -> now.copy(games = now.games.map { if (it.key == key && it.local == null) it.copy(local = found, how = Linked.NAME) else it }) }
    }

    /** Where a games folder can be made (R119): on each storage, a card before the device's own. */
    fun newFolders(): List<File> = roots().let { it.drop(1) + it.take(1) }.map { File(it, "ROMs") }

    /** Makes a games folder and links it. False when the storage would not take one. */
    fun createFolder(folder: File): Boolean = (folder.isDirectory || folder.mkdirs()).also { if (it) addFolder(folder.path) }

    /** Scan (R91): adds every games folder not known yet, and reads the ones there are again. True when anything changed. Not for the main thread. */
    fun scanFolders(): Boolean {
        val before = state.value.games.mapNotNull { it.local?.path }.toSet()
        val known = romsRoots.map { it.path }.toSet()
        runCatching { detectFolders() }.getOrDefault(emptyList()).filter { it.path !in known }.forEach { addFolder(it.path) }
        refreshNow()
        return state.value.games.mapNotNull { it.local?.path }.toSet() != before
    }

    /** What the server holds against this device (R106): how many games it has, and this device's games it lacks, by console folder. */
    data class ServerGap(val serverGames: Long, val lacking: Map<String, Int>)

    /** Null when the server cannot be asked. Read from the last look at this device's games. */
    fun serverGap(): ServerGap? = runCatching {
        val count = engine.client().platforms().sumOf { it.romCount }
        ServerGap(count, state.value.games.filter { it.here && !it.onServer }.groupingBy { it.system }.eachCount().toSortedMap())
    }.getOrNull()

    /** Has the server look in its games folder again, for games copied there on the PC, then looks at the games again. False when it could not be asked. */
    fun scanServer(): Boolean = runCatching {
        val client = engine.client()
        val task = client.startScan(emptyList())
        val until = System.currentTimeMillis() + SCAN_WAIT_MILLIS
        while (!runCatching { client.taskEnded(task) }.getOrDefault(false) && System.currentTimeMillis() < until) Thread.sleep(2_000)
        refreshNow()
        true
    }.getOrDefault(false)

    /** Reads the library again and waits until that is done. Not for the main thread. */
    fun refreshNow() {
        refresh()
        runCatching { worker.submit {}.get(90, java.util.concurrent.TimeUnit.SECONDS) }
    }

    fun refresh() {
        lastRefresh = System.currentTimeMillis()
        worker.execute {
            // The first time, the games folder is found by looking; the user can change it or say there is none.
            if (store.romsFolder == null && !store.romsAsked && Engine.hasAllFilesAccess()) {
                // Games kept on internal storage and on a card are both linked: the fullest folder first.
                val found = runCatching { detectFolders() }.getOrDefault(emptyList())
                // A folder the user added while the app was looking is the one that counts.
                synchronized(folders) { if (store.romsFolder == null && !store.romsAsked) {
                    store.romsFolder = found.firstOrNull()?.path
                    if (found.size > 1) store.moreRoms = store.moreRoms + found.drop(1).map { it.path }
                    store.romsAsked = true
                } }
            }
            state.update { it.copy(loading = true, romsFolder = store.romsFolder) }
            val local = romsRoots.flatMap { runCatching { RomFolders.scanAny(it) }.getOrDefault(emptyList()) }.distinctBy { it.path }
            // A link made on an earlier look is read back; only files never seen before are matched by name or contents.
            links.useServer(store.serverUrl)
            fun made(remote: List<io.github.anakin06labs.pixelrelay.core.RemoteRom>, reached: Boolean = false): List<LibraryGame> {
                val games = LibraryBuilder.build(local, remote, kept = { links.rom(it.path, it.sizeBytes)?.romId }, md5Of = ::md5Of)
                    // A link kept from an earlier look still says how it was first made: by name, by contents or by hand.
                    .map { game -> if (game.how == "kept") game.copy(how = game.local?.let { links.rom(it.path, it.sizeBytes)?.how } ?: Linked.NAME) else game }
                    // A game of several files that was only partly sent: said, so the rest can be (R94).
                    .map { game -> if (reached && game.rom != null && game.local?.members?.isNotEmpty() == true && lacks(game)) game.copy(partThere = true) else game }
                for (game in games) {
                    val file = game.local ?: continue
                    val rom = game.rom
                    if (rom != null && game.how != null && game.how != "kept") links.linkRom(file.path, file.sizeBytes, rom.id, game.how!!)
                }
                return games
            }
            // On opening, the games are shown from what was known last time, at once; the server is asked after.
            // Without this the home page stood empty until the server answered, or was found to be away.
            if (state.value.games.isEmpty() && store.paired) engine.rememberedRoms()?.let { known -> runCatching { val games = made(known); state.update { it.copy(games = games, read = true) } } }
            // Away from the server, its list is the copy kept from last time: the server did not answer, and is not
            // asked about each game's files one by one, each waiting out its time (R44, R94).
            val (remote, reached) = if (store.paired) runCatching { engine.roms() }.getOrDefault(emptyList<io.github.anakin06labs.pixelrelay.core.RemoteRom>() to false) else emptyList<io.github.anakin06labs.pixelrelay.core.RemoteRom>() to false
            val games = made(remote, reached = reached && remote.isNotEmpty())
            // Links are dropped only while the server can be asked what it has; an offline look forgets nothing.
            if (reached && remote.isNotEmpty()) links.prune(local.map { it.path }.toSet(), remote.map { it.id }.toSet())
            runCatching { links.persist() }
            state.update { it.copy(games = games, loading = false, read = true, romsFolder = store.romsFolder) }
        }
    }

    /** The files the server holds of a game it keeps as a folder, by the game's number and size there: asked once, and again when that changes. */
    private val filesThere = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()

    /** Whether the server lacks any of the files this game's entry names. One it could not be asked about lacks nothing, as far as anyone knows. */
    private fun lacks(game: LibraryGame): Boolean {
        val rom = game.rom ?: return false
        // Held as one file, it is the entry alone.
        val there = if (rom.singleFile) emptySet() else filesThere["${rom.id}|${rom.sizeBytes}"]
            ?: runCatching { engine.client().romFiles(rom.id).map { it.path }.toSet() }.getOrNull()?.also { filesThere["${rom.id}|${rom.sizeBytes}"] = it } ?: return false
        return game.local!!.members.any { it !in there }
    }

    private fun md5Of(game: LocalGame): String? {
        val file = File(game.path)
        val id = "${game.path}|${file.length()}|${file.lastModified()}"
        return hashes[id] ?: runCatching { RommClient.md5(file.readBytes()) }.getOrNull()?.also { hashes[id] = it }
    }

    // ---- what the screens list ----

    private fun relax(name: String) = name.lowercase().filter { it.isLetterOrDigit() }

    /** Every game and every save, joined where they are the same game, by system. */
    fun entries(games: List<LibraryGame>, statuses: List<GameStatus>): List<Entry> {
        // A second save file for a game that already has one synced is kept in the list: it shows under the same game.
        val left = statuses.sortedBy { it.state == GameState.OTHER_COPY }.toMutableList()
        val result = mutableListOf<Entry>()
        // A save tied to a ROM on an earlier look goes back to that ROM before any name is compared.
        val keptFor = games.associate { game -> game.key to left.firstOrNull { links.saveRom(it.key) == game.key } }
        left -= keptFor.values.filterNotNull().toSet()
        for (game in games) {
            // A game that is a playlist of discs also answers to each disc's name: a save is named after the disc it was started from.
            val names = setOf(relax(game.title)) + game.local?.discs.orEmpty().map { relax(it.stem) }
            val kept = keptFor[game.key]
            val status = kept ?: left.firstOrNull { it.platform != null && Systems.canon(it.platform!!) == game.system && relax(it.title) in names }
                ?: left.firstOrNull { it.platform == null && relax(it.title) in names && game.system in guess(it) }
            if (status != null) {
                left -= status
                // Remembered when the game's file is on this device: that is the ROM the save belongs to.
                if (kept == null && game.here) links.linkSave(status.key, game.key)
            }
            result += Entry(game.system, game.title, game, status)
        }
        worker.execute { runCatching { links.persist() } }
        for (status in left) {
            val system = status.platform?.let(Systems::canon) ?: guess(status).singleOrNull() ?: OTHER_SAVES
            result += Entry(system, status.title, null, status)
        }
        return result
    }

    /** The systems a save with no game on the server could belong to, from the core folder it sits in. */
    private fun guess(status: GameStatus): Set<String> {
        val folders = status.path?.split('/')?.dropLast(1).orEmpty()
        val core = folders.lastOrNull { Matcher.platformsOf(it) != null } ?: return ALL
        return Matcher.platformsOf(core).orEmpty().map(Systems::canon).toSet()
    }

    /**
     * The emulator a system's games are listed under when no save says: a chosen one that plays it, else
     * RetroArch, else [OTHER]. Only for listing games. Nothing about syncing a save goes by it.
     */
    fun owner(system: String): String {
        val installed = installedIds ?: engine.installedHere().map { it.emulator.id }.toSet().also { installedIds = it }
        Emulators.known.firstOrNull { system in it.plays && engine.chosen(it.id) }?.let { return it.id }
        Emulators.known.firstOrNull { system in it.plays && it.id in installed }?.let { return it.id }
        // RetroArch only for a system one of its cores runs; anything else waits under "other" for its own emulator.
        return if (Engine.RETROARCH in installed && system in retroArchSystems) Engine.RETROARCH else OTHER
    }

    /**
     * Every emulator a system's games are listed under: each one the user added that plays it. A system can
     * have several, and a game that has not been played belongs to none of them more than another.
     */
    fun owners(system: String): Set<String> =
        Emulators.known.filter { system in it.plays && engine.chosen(it.id) }.map { it.id }.toSet().ifEmpty { setOf(owner(system)) }

    private val retroArchSystems: Set<String> = Matcher.DEFAULT_CORE_PLATFORMS.values.flatten().map(Systems::canon).toSet() + OTHER_SAVES

    /** The emulator a save belongs to. This is known, not guessed: it is where the save was found, and its record says so. */
    fun saveOwner(entry: Entry): String =
        if (Engine.onCard(entry.status?.platform)) entry.status?.key?.substringAfter('@', "").orEmpty()
        else SaveSources.emulatorOf(entry.status?.source) ?: Engine.RETROARCH

    // ---- moving games ----

    private fun update(key: String, change: (Transfer) -> Transfer) {
        state.update { now -> now.copy(transfers = now.transfers.map { if (it.key == key && !it.done && it.error == null) change(it) else it }) }
    }

    /** Why a game could not be moved, said so the user knows what to do about it. */
    private fun reason(error: Throwable): String {
        val said = error.message.orEmpty()
        return when {
            error is java.net.SocketTimeoutException || "timeout" in said.lowercase() -> "The server took too long to respond"
            error is java.net.ConnectException || error is java.net.UnknownHostException || error is java.net.NoRouteToHostException -> "The server could not be reached"
            error is RommException && (error.code == 401 || error.code == 403) -> "The server did not allow it"
            error is RommException && error.code == 507 || "space" in said.lowercase() -> "Not enough storage space"
            error is RommException -> "The server refused the request (${error.code})"
            error is java.io.FileNotFoundException -> "The games folder could not be opened"
            error is java.net.SocketException -> "The connection was lost"
            else -> said.ifEmpty { error.javaClass.simpleName }
        }
    }

    /** Puts games on their way, each with a turn of its own. One that is moving already is left to it. */
    @Synchronized private fun queue(games: List<LibraryGame>, upload: Boolean): Map<LibraryGame, Int> {
        val waiting = state.value.active.map { it.key }.toSet()
        val added = games.filter { it.key !in waiting }.distinctBy { it.key }
        if (added.isEmpty()) return emptyMap()
        state.update { now ->
            // What ended well in an earlier batch is cleared when a new one starts. What failed stays until it is tried again or cancelled (R110).
            val kept = if (now.active.isEmpty()) now.transfers.filter { it.error != null } else now.transfers
            now.copy(transfers = kept.filter { old -> added.none { it.key == old.key } } + added.map { Transfer(it.key, it.title, upload, 0, it.sizeBytes) }, message = null)
        }
        return added.associateWith { newTurn(it.key) }
    }

    // ---- the queue as the user sees it (R110) ----

    /** Every game on its way, waiting, put off or failed: what wants the user first, then in the order they go. */
    fun going(now: LibraryState = state.value): List<QueueItem> {
        val games = now.games.associateBy { it.key }
        val shown = now.transfers.filter { !it.done }.map {
            val how = when { it.error == WAITING -> Going.WAITING; it.error != null -> Going.FAILED; it.checking -> Going.CHECKING; it.doneBytes > 0 || it === now.current -> Going.MOVING; else -> Going.WAITING }
            QueueItem(it.key, it.title, it.upload, how, it.percent, it.totalBytes, it.why)
        }
        val known = shown.map { it.key }.toMutableSet()
        fun kept(keys: List<String>, how: Going) = keys.filter { known.add(it) }.mapNotNull { games[it] }.filter { it.canSend }.sortedBy { it.sizeBytes }
            .map { QueueItem(it.key, it.title, true, how, 0, it.sizeBytes, null) }
        // Those that go up by themselves are on their way only while that is on (R92).
        val later = later()
        val picked = kept(pickedToGo().filter { it !in later } + if (engine.uploadsByItself()) queued() else emptyList(), Going.WAITING)
        val down = comingDown().keys.filter { known.add(it) }.mapNotNull { games[it] }.filter { it.canFetch }.map { QueueItem(it.key, it.title, false, Going.WAITING, 0, it.sizeBytes, null) }
        return (shown + down + picked + kept(later, Going.LATER)).sortedBy { it.how }
    }

    /**
     * Takes one game off the queue, wherever it is in it. What was sent of it is let go of on the server. One the
     * server has whole and is taking in can no longer be called back. False then.
     */
    @Synchronized fun cancel(key: String): Boolean {
        val transfer = state.value.transfer(key)
        if (transfer != null && !transfer.done && transfer.error == null && transfer.checking) return false
        newTurn(key)
        // One that goes up by itself would be back at the next look: it is remembered that the user took it off.
        if (key in queued()) writeDeclined(declined() + key)
        leaveQueues(key)
        // What came down of it goes too. One that is moving this moment stops, and clears up after itself.
        comingDown()[key]?.let { File(it).deleteRecursively() }
        forgetDown(key)
        state.value.games.firstOrNull { it.key == key }?.local?.let { local -> (listOf(local.path) + local.members.map { File(File(local.path).parentFile, it).path }).forEach { File(context.filesDir, "uploads/" + memoryName(File(it))).delete() } }
        state.update { now -> now.copy(transfers = now.transfers.filter { it.key != key || it.done }) }
        return true
    }

    /** Tries one that failed again, or sends one that was put off now. */
    fun goNow(key: String) {
        val game = state.value.games.firstOrNull { it.key == key } ?: return
        if (game.canSend) upload(listOf(game)) else if (game.canFetch) download(listOf(game))
    }

    private val declinedFile get() = File(context.filesDir, "upload-declined.txt")
    private fun declined(): List<String> = runCatching { declinedFile.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())
    /** The games the user took off the queue: they do not go up by themselves, by key (R92, R110). */
    fun takenOff(): Set<String> = declined().toSet()
    private fun writeDeclined(keys: List<String>) { runCatching { declinedFile.writeText(keys.distinct().joinToString("\n")) } }

    // ---- making room on this device (R111) ----

    /** The room left where games are downloaded to. Null without a games folder. */
    fun freeBytes(): Long? = romsRoot?.usableSpace?.takeIf { it > 0 }

    /** Every file of a game on this device, its entry file first. */
    private fun filesOf(game: io.github.anakin06labs.pixelrelay.core.LocalGame): List<File> =
        (listOf(File(game.path)) + game.members.map { File(File(game.path).parentFile, it) }).distinctBy { it.path }

    /** Why this game cannot be removed from this device, or null when the server, asked now, holds every byte of it. */
    private fun keepsBecause(client: RommClient, game: LibraryGame): String? {
        val local = game.local ?: return "It is not on this device"
        val rom = game.rom ?: return "It is not on the server"
        val there = client.romFiles(rom.id)
        val files = filesOf(local)
        if (files.any { !it.isFile }) return "Some of the game's files could not be read"
        val home = files.first().parentFile!!
        val lacking = files.filter { file ->
            if (files.size == 1) there.none { it.sizeBytes == file.length() }
            else {
                val path = file.relativeTo(home).invariantSeparatorsPath
                // A playlist only names the discs, and one the app wrote itself is not on the server.
                !file.extension.equals("m3u", ignoreCase = true) && there.none { it.path == path && it.sizeBytes == file.length() }
            }
        }
        return if (lacking.isEmpty()) null else "The server does not have the same file"
    }

    /**
     * Removes games from this device, and from nowhere else: only the game's own files, and only once the server has
     * just said it holds the same ones. Saves are never touched. [done] is told how many went, and why the rest stayed.
     */
    fun removeHere(games: List<LibraryGame>, done: (Int, List<Pair<String, String>>) -> Unit = { _, _ -> }) {
        worker.execute {
            var gone = 0
            val stayed = mutableListOf<Pair<String, String>>()
            // A disc a playlist names is part of that game; a file any other game here names as well is left where it is.
            val all = state.value.games.mapNotNull { it.local }
            for (game in games) {
                val why = try {
                    if (state.value.active.any { it.key == game.key }) "It is being transferred" else keepsBecause(engine.client(), game)
                } catch (error: Exception) { reason(error) }
                if (why != null) { stayed += game.title to why; continue }
                val files = filesOf(game.local!!)
                val paths = files.map { it.path }.toSet()
                val shared = all.filter { it.path !in paths }.flatMap { filesOf(it) }.map { it.path }.toSet()
                val mine = files.filter { it.path !in shared }
                mine.forEach { it.delete() }
                if (mine.any { it.exists() }) { stayed += game.title to "Android did not allow the files to be deleted"; continue }
                // The folder a game had to itself goes with it, only when nothing is left in it.
                files.map { it.parentFile!! }.distinct().sortedByDescending { it.path.length }.filter { folder -> romsRoots.none { it == folder || it == folder.parentFile } }.forEach { if (it.list()?.isEmpty() == true) it.delete() }
                gone++
                engine.activity.add("${game.title}: game removed from this device.")
            }
            for ((title, why) in stayed) engine.activity.add("Could not remove $title: $why")
            refresh()
            done(gone, stayed)
        }
    }

    // ---- the queue of games going up by themselves (R92, R96) ----

    private val queueFile get() = File(context.filesDir, "upload-queue.txt")

    /** The games waiting to go up by themselves, by key, kept on the device across a restart. */
    fun queued(): List<String> = runCatching { queueFile.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())

    private fun writeQueue(keys: List<String>) { runCatching { queueFile.writeText(keys.distinct().joinToString("\n")) } }

    /** Puts games with a save that the server lacks in the queue, and starts it (R92). */
    @Synchronized fun sendByItself(games: List<LibraryGame>) {
        val known = queued()
        val off = declined()
        // One that is moving, or sent and not yet listed by the server, has been said and needs nothing more.
        val moving = state.value.active.map { it.key }.toSet()
        val more = games.map { it.key }.filter { it !in known && it !in off && it !in moving }
        if (more.isNotEmpty()) {
            writeQueue(known + more)
            // One line for the batch: nothing is said thirty times (R74).
            val named = games.filter { it.key in more }
            engine.activity.add(if (named.size == 1) "${named.single().title}: game queued for upload." else "${named.size} games queued for upload.")
        }
        kickQueue()
    }

    /** Sends what waits in the queue and is not moving now: smallest first (R96). */
    @Synchronized fun kickQueue() {
        val waiting = queued()
        if (waiting.isEmpty()) return
        val moving = state.value.active.map { it.key }.toSet()
        val games = state.value.games.filter { it.key in waiting && it.key !in moving && it.canSend }.sortedBy { it.sizeBytes }
        // What is in the queue and no longer needs sending leaves it.
        val gone = waiting.filter { key -> state.value.games.none { it.key == key && it.canSend } && key !in moving }
        if (gone.isNotEmpty() && state.value.games.isNotEmpty()) writeQueue(waiting - gone.toSet())
        if (games.isNotEmpty()) upload(games)
    }

    // ---- games picked to go up now (R96) ----

    private val pickedFile get() = File(context.filesDir, "upload-picked.txt")

    /** The games the user picked that are not with the server yet, by key, kept on the device across a restart. */
    fun pickedToGo(): List<String> = runCatching { pickedFile.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())

    private fun writePicked(keys: List<String>) { runCatching { pickedFile.writeText(keys.distinct().joinToString("\n")) } }

    /** Goes on with what was picked and cut off, and is not moving now. */
    @Synchronized fun kickPicked() {
        val waiting = pickedToGo()
        if (waiting.isEmpty() || state.value.active.isNotEmpty()) return
        val games = state.value.games.filter { it.key in waiting && it.canSend }.sortedBy { it.sizeBytes }
        if (state.value.games.isNotEmpty()) writePicked(games.map { it.key })
        if (games.isNotEmpty()) upload(games)
    }

    // ---- games on their way down (R122) ----

    private val downFile get() = File(context.filesDir, "download-queue.txt")

    /** The games that were asked for and are not here yet, by key, each with where what has come of it is. Kept across a restart. */
    fun comingDown(): Map<String, String> = runCatching { downFile.readLines().mapNotNull { row -> row.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap() }.getOrDefault(emptyMap())

    private fun writeDown(all: Map<String, String>) { runCatching { downFile.writeText(all.entries.joinToString("\n") { it.key + "\t" + it.value }) } }
    @Synchronized private fun noteDown(key: String, part: String) = writeDown(comingDown() + (key to part))
    @Synchronized private fun forgetDown(key: String) { val all = comingDown(); if (key in all) writeDown(all - key) }

    /** Goes on with what was cut off on its way down. */
    @Synchronized fun kickDownloads() {
        val waiting = comingDown()
        val games = state.value.games
        if (waiting.isEmpty() || state.value.active.isNotEmpty() || games.none { it.onServer }) return
        val wanted = games.filter { it.key in waiting && it.canFetch }
        for ((key, part) in waiting) if (wanted.none { it.key == key }) {
            // It is here by now, or the server has it no more.
            if (part.isNotEmpty()) File(part).deleteRecursively()
            forgetDown(key)
        }
        if (wanted.isNotEmpty()) download(wanted)
    }

    // ---- games picked to go up later, while the device charges on Wi-Fi (R98) ----

    private val laterFile get() = File(context.filesDir, "upload-later.txt")

    /** The games picked to go up later, by key, kept on the device across a restart. */
    fun later(): List<String> = runCatching { laterFile.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())

    private fun writeLater(keys: List<String>) { runCatching { laterFile.writeText(keys.distinct().joinToString("\n")) } }

    /** Notes games that have arrived, each by its name, or as a number when there are many: nothing is said thirty times (R74). */
    private fun moved(titles: List<String>, how: String) {
        if (titles.size > 3) engine.activity.add("${titles.size} games $how.") else titles.forEach { engine.activity.add("$it: game $how.") }
    }

    /** Keeps games to go up later: while the device charges on Wi-Fi, smallest first (R98). */
    @Synchronized fun uploadLater(games: List<LibraryGame>) {
        val sendable = games.filter { it.canSend && state.value.active.none { moving -> moving.key == it.key } }
        if (sendable.isEmpty()) return
        writeLater(later() + sendable.map { it.key })
        engine.activity.add((if (sendable.size == 1) "${sendable.single().title}: game" else "${sendable.size} games") + " scheduled to upload while charging on Wi-Fi.")
    }

    /** Sends what was picked for later and is not moving now. Only called while the device charges on Wi-Fi. */
    @Synchronized fun kickLater() {
        val waiting = later()
        if (waiting.isEmpty()) return
        val moving = state.value.active.map { it.key }.toSet()
        val gone = waiting.filter { key -> state.value.games.none { it.key == key && it.canSend } && key !in moving }
        if (gone.isNotEmpty() && state.value.games.isNotEmpty()) writeLater(waiting - gone.toSet())
        val games = state.value.games.filter { it.key in waiting && it.key !in moving && it.canSend }.sortedBy { it.sizeBytes }
        if (games.isNotEmpty()) upload(games)
    }

    /** One upload's progress, kept in a file of its own so it can be carried on after a restart (R96). */
    private fun memoryName(file: File) = RommClient.md5((file.path + "|" + file.length()).toByteArray())

    private fun memoryFor(file: File): io.github.anakin06labs.pixelrelay.core.UploadMemory {
        val kept = File(context.filesDir, "uploads/" + memoryName(file))
        return object : io.github.anakin06labs.pixelrelay.core.UploadMemory {
            override fun recall(): Pair<String, Set<Int>>? = runCatching {
                val (id, pieces) = kept.readText().split('\t', limit = 2)
                // A day after it was begun the server no longer holds it; asking would find that out too.
                if (System.currentTimeMillis() - kept.lastModified() > 23 * 3_600_000L) null
                else id to pieces.split(',').filter { it.isNotEmpty() }.map { it.toInt() }.toSet()
            }.getOrNull()
            override fun note(id: String, taken: Set<Int>) { runCatching { kept.parentFile?.mkdirs(); kept.writeText(id + "\t" + taken.sorted().joinToString(",")) } }
            override fun forget() { kept.delete() }
        }
    }

    /** A game the server holds whole, waiting to show in its list. No file name: it is listed already. */
    private class Arrival(val game: LibraryGame, val client: RommClient, val platform: RemotePlatform, val fileName: String?, val at: Long = System.currentTimeMillis())
    private val arrived = java.util.concurrent.ConcurrentLinkedQueue<Arrival>()

    /** The server puts one game together at a time, and at most this many wait for it: their pieces take room there. */
    private val toJoin = java.util.concurrent.Semaphore(2)

    /** A game is with the server, or cannot go: it leaves the queues kept on the device. */
    @Synchronized private fun leaveQueues(key: String) { writeQueue(queued() - key); writeLater(later() - key); writePicked(pickedToGo() - key) }

    private fun landed(arrival: Arrival) {
        // Sent, but not done: RomM lists a new file only after it has looked at its folder again.
        update(arrival.game.key) { it.copy(doneBytes = it.totalBytes, checking = true) }
        arrived += arrival
        lister.execute { listArrived() }
    }

    /** A game did not go up. True when the server refused this device, so the rest would fail the same way. */
    private fun notSent(game: LibraryGame, client: RommClient, platform: RemotePlatform?, error: Exception): Boolean {
        if (platform != null && error is RommException && (error.code == 400 || error.code == 409) && "already" in (error.message ?: "")) {
            // RomM already has the file but does not list it: an earlier try got that far. It only
            // needs RomM to look at its folder again, the same as a file just sent.
            leaveQueues(game.key)
            landed(Arrival(game, client, platform, game.local!!.fileName))
            return false
        }
        val refused = error is RommException && (error.code == 401 || error.code == 403)
        // Cut off on the way, it stays in the queue and carries on from where it was (R96); anything else leaves it.
        if (error !is java.io.IOException) synchronized(this) { writeQueue(queued() - game.key); writePicked(pickedToGo() - game.key) }
        update(game.key) { it.copy(error = if (refused) "Not allowed" else if (error is java.io.IOException) WAITING else "Failed", why = reason(error), checking = false) }
        engine.activity.add("Could not upload ${game.title}: ${error.message ?: error.javaClass.simpleName}")
        if (refused) {
            store.scopes = store.scopes - RommClient.LIBRARY_SCOPES.toSet()
            state.update { it.copy(message = "The server did not allow it. Approve this device again in Settings.") }
        }
        return refused
    }

    /**
     * Sends games on this device to the server, one after another. What the server then does by itself, putting a
     * game together and listing it, goes on beside the next game's sending (R96).
     */
    fun upload(games: List<LibraryGame>) {
        val turn = queue(games.filter { it.canSend }, upload = true)
        val sendable = turn.keys.toList()
        if (sendable.isEmpty()) return
        // Taken off the queue before, and asked for again.
        synchronized(this) { declined().let { off -> if (sendable.any { it.key in off }) writeDeclined(off - sendable.map { it.key }.toSet()) } }
        // What waits in neither of the other queues was picked by the user just now, and is gone on with if it is cut off.
        synchronized(this) { val others = queued() + later(); writePicked(pickedToGo() + sendable.map { it.key }.filter { it !in others }) }
        mover.execute {
            // Disconnected while this waited its turn: there is no server to move anything to or from.
            val client = runCatching { engine.client() }.getOrNull()
                ?: run { state.update { it.copy(transfers = it.transfers.filter { one -> one.error != null }, message = "Connect a server first.") }; return@execute }
            for (game in sendable) {
                /** Taken off the queue since (R110): nothing more is sent, and nothing is said of it. */
                val off = { turns[game.key] != turn[game] }
                if (off()) continue
                var system: RemotePlatform? = null
                try {
                    val platform = platformFor(client, game.system).also { system = it }
                    val local = game.local!!
                    val entry = File(local.path)
                    // Every byte gone is not the end: RomM still has to put the file together, so the bar turns to "Checking".
                    var before = 0L
                    val moved = { done: Long -> if (!off()) update(game.key) { it.copy(doneBytes = before + done, checking = before + done >= it.totalBytes) } }
                    if (local.members.isEmpty()) {
                        while (!toJoin.tryAcquire(500, java.util.concurrent.TimeUnit.MILLISECONDS)) if (off()) throw RommException(0, "stopped")
                        val join = try { client.sendRom(platform.id, entry, moved, off, memory = memoryFor(entry), lanes = RommClient.LANES) }
                            catch (error: Exception) { toJoin.release(); throw error }
                        joiner.execute {
                            try { join(); leaveQueues(game.key); landed(Arrival(game, client, platform, local.fileName)) }
                            catch (error: Exception) { if (!off()) notSent(game, client, platform, error) }
                            finally { toJoin.release() }
                        }
                    } else {
                        // A game of several files (R94): its entry file is sent as a game, and once the server lists it
                        // every other file is sent into that game's own folder there. What it already holds is not sent again.
                        var id = game.rom?.id
                        if (id == null) {
                            try { client.uploadRom(platform.id, entry, moved, off, lanes = RommClient.LANES) }
                            catch (error: RommException) { if (!((error.code == 400 || error.code == 409) && "already" in (error.message ?: ""))) throw error }
                            id = listedAs(client, platform, entry.name, off) ?: throw RommException(0, "the server did not list the game after its first file")
                        }
                        before = entry.length()
                        // A game the server has only just listed has no files written down yet, for a moment. Sent a second
                        // file then, it takes the game's one file for a folder and fails (seen: it answers 500). So the rest
                        // waits until the server says which file the game is.
                        val until = System.currentTimeMillis() + LISTING_WAIT_MILLIS
                        var there = client.romFiles(id).map { it.path }.toSet()
                        while (there.isEmpty() && System.currentTimeMillis() < until && !off()) { Thread.sleep(2_000); there = client.romFiles(id).map { it.path }.toSet() }
                        if (there.isEmpty()) throw RommException(0, "the server has not finished taking in the game's first file")
                        for (member in local.members) {
                            if (off()) throw RommException(0, "stopped")
                            val file = File(entry.parentFile, member)
                            if (member !in there) client.uploadRom(platform.id, file, moved, off, into = id, folder = member.substringBeforeLast('/', ""), memory = memoryFor(file), lanes = RommClient.LANES)
                            before += file.length()
                        }
                        filesThere.keys.removeIf { it.startsWith("$id|") }
                        leaveQueues(game.key)
                        // A set is listed already, and each file sent into it is written down as it lands.
                        landed(Arrival(game, client, platform, null))
                    }
                } catch (error: Exception) {
                    if (!off() && notSent(game, client, system, error)) break
                }
            }
            runCatching { refreshNow() }
        }
    }

    /** Asks the server to look at these folders. Null while it is busy with another look, which it refuses a second one beside. */
    private fun scan(client: RommClient, platforms: List<Long>): String? =
        try { client.startScan(platforms) } catch (error: RommException) { if (error.code == 409) null else throw error }

    /**
     * Waits for the games that arrived to show in the server's list, which takes seconds, and ends each as it does. The
     * server's whole job is not waited for: it goes on to look every game up online, and can run for minutes after the
     * list is right. Games that arrive meanwhile join in, so many small ones share one look.
     */
    private fun listArrived() {
        val listed = mutableListOf<String>()
        var task: String? = null
        var covered = emptySet<Arrival>()
        while (arrived.isNotEmpty()) {
            val waiting = arrived.toList()
            val client = waiting.first().client
            val unlisted = waiting.filter { it.fileName != null }
            var gaveUp = false
            if (task == null && unlisted.isNotEmpty()) {
                try { task = scan(client, unlisted.map { it.platform.id }.distinct()); if (task != null) covered = unlisted.toSet() }
                catch (error: Exception) { gaveUp = true; engine.activity.add("The server has the files but did not rescan: ${error.message}. Run a scan on the server.") }
            }
            val ended = task?.let { runCatching { client.taskEnded(it) }.getOrDefault(false) } == true
            val there = unlisted.groupBy { it.platform.id }.values.flatMap { of ->
                val names = runCatching { client.roms(of.first().platform).map { it.fileName }.toSet() }.getOrDefault(emptySet())
                of.filter { it.fileName in names }
            }.toSet()
            // A folder of a thousand games takes a server minutes to look through: seen to take over 90 seconds.
            val ready = waiting.filter { it.fileName == null || gaveUp || it in there || (ended && it in covered) || System.currentTimeMillis() - it.at > LISTING_WAIT_MILLIS }
            if (ended) { task = null; covered = emptySet() }
            if (ready.isEmpty()) { Thread.sleep(1_500); continue }
            // The library is read again first, so a game shows as on RomM in the same moment its transfer ends.
            runCatching { refreshNow() }
            ready.forEach { one -> update(one.game.key) { it.copy(checking = false, done = true) } }
            arrived.removeAll(ready.toSet())
            listed += ready.map { it.game.title }
        }
        if (listed.isEmpty()) return
        moved(listed, "uploaded")
        // New games on the server mean their saves have somewhere to go.
        engine.sync()
    }

    /** Has the server look at a system's folder, and waits for a file just sent to be listed as a game. Its number there, or null. */
    private fun listedAs(client: RommClient, platform: RemotePlatform, fileName: String, off: () -> Boolean): Long? {
        var task: String? = null
        val until = System.currentTimeMillis() + LISTING_WAIT_MILLIS
        while (System.currentTimeMillis() < until && !off()) {
            if (task == null) task = scan(client, listOf(platform.id))
            val ended = task?.let { runCatching { client.taskEnded(it) }.getOrDefault(false) } == true
            runCatching { client.roms(platform).firstOrNull { it.fileName == fileName }?.id }.getOrNull()?.let { return it }
            if (ended) return null
            Thread.sleep(500)
        }
        return null
    }

    private fun platformFor(client: RommClient, system: String): RemotePlatform {
        if (platforms.none { Systems.canon(it.folder) == system }) platforms = client.platforms()
        return platforms.firstOrNull { Systems.canon(it.folder) == system }
            ?: client.createPlatform(system).also { platforms = platforms + it }
    }

    /** Fetches games from the server into the games folder, in the system's own folder. */
    fun download(games: List<LibraryGame>) {
        if (romsRoots.isEmpty()) run { state.value = state.value.copy(message = "Choose a games folder first."); return }
        val turn = queue(games.filter { it.canFetch }, upload = false)
        val wanted = turn.keys.toList()
        if (wanted.isEmpty()) return
        // Remembered from here on: closing the app, a restart or a lost connection does not lose it (R122).
        synchronized(this) { val before = comingDown(); writeDown(before + wanted.associate { it.key to before[it.key].orEmpty() }) }
        mover.execute {
            // Disconnected while this waited its turn: there is no server to move anything to or from.
            val client = runCatching { engine.client() }.getOrNull()
                ?: run { state.value = state.value.copy(transfers = emptyList(), message = "Connect a server first."); return@execute }
            val got = mutableListOf<String>()
            for (game in wanted) {
                val off = { turns[game.key] != turn[game] }
                if (off()) continue
                val rom = game.rom!!
                // The folder this device already uses for the system, whatever it is called and whichever linked folder it is in.
                // What came down of it before is gone on with where it is.
                val begun = comingDown()[game.key]?.takeIf { it.isNotEmpty() }?.let(::File)?.takeIf { it.exists() }
                val folder = begun?.parentFile ?: RomFolders.folderFor(romsRoots.ifEmpty { return@execute finish() }, game.system)
                val target = File(folder, rom.fileName)
                // A game of several files is put together out of sight, in a folder of its own.
                val part = File(folder, (if (rom.singleFile) "" else ".") + rom.fileName + ".part")
                try {
                    check(io.github.anakin06labs.pixelrelay.core.safeFileName(rom.fileName)) { "the game's file name on the server cannot be used here" }
                    folder.mkdirs()
                    noteDown(game.key, part.path)
                    val had = if (part.isDirectory) part.walkTopDown().filter { it.isFile }.sumOf { it.length() } else part.length()
                    check(folder.usableSpace > rom.sizeBytes - had + 64L * 1024 * 1024) { "not enough space" }
                    if (!rom.singleFile) {
                        fetchWhole(client, game, folder, part, off)
                        forgetDown(game.key)
                        nowHere(game.key, folder, File(folder, rom.fileName))
                        got += game.title
                        update(game.key) { it.copy(done = true, doneBytes = it.totalBytes) }
                        continue
                    }
                    client.downloadRom(rom, part) { done -> if (off()) throw RommException(0, "stopped"); update(game.key) { it.copy(doneBytes = done) } }
                    check(rom.sizeBytes == 0L || part.length() == rom.sizeBytes) { "the file arrived incomplete" }
                    check(!target.exists()) { "a file of this name is already here" }
                    check(part.renameTo(target)) { "the file could not be put in place" }
                    forgetDown(game.key)
                    nowHere(game.key, folder, target)
                    got += game.title
                    update(game.key) { it.copy(done = true, doneBytes = it.totalBytes) }
                } catch (error: Exception) {
                    if (off()) { part.deleteRecursively(); continue }
                    // Cut off on the way, it stays in the queue and what has come is kept; anything else leaves it.
                    if (error is java.io.IOException && error !is java.io.FileNotFoundException) {
                        update(game.key) { it.copy(error = WAITING, why = reason(error)) }
                        Diag.error("download of ${game.title} cut off", error)
                        continue
                    }
                    part.deleteRecursively()
                    forgetDown(game.key)
                    update(game.key) { it.copy(error = if ("space" in (error.message ?: "")) "No space" else "Failed", why = reason(error)) }
                    engine.activity.add("Could not download ${game.title}: ${error.message ?: error.javaClass.simpleName}")
                }
            }
            if (got.isNotEmpty()) moved(got, "downloaded")
            // A game now on this device may have a save waiting for it on RomM: the library is read, then a pass fetches it.
            if (got.isNotEmpty()) { runCatching { refreshNow() }; engine.sync() }
            finish()
        }
    }

    /**
     * A game the server keeps as a folder (R94): every file of it is fetched into a folder of the game's own
     * name. It is put together out of sight and becomes a game here only once every file has arrived.
     */
    private fun fetchWhole(client: RommClient, game: LibraryGame, folder: File, part: File, off: () -> Boolean) {
        val rom = game.rom!!
        val files = client.romFiles(rom.id)
        check(files.isNotEmpty()) { "the server lists no files for this game" }
        check(files.all { file -> file.path.split('/').all { io.github.anakin06labs.pixelrelay.core.safeFileName(it) } }) { "one of the game's file names on the server cannot be used here" }
        val home = File(folder, rom.fileName)
        check(!home.exists()) { "a folder of this name is already here" }
        // What came before is gone on with, as far as the server still has it.
        val wanted = files.map { File(part, it.path).path }.toSet()
        part.walkTopDown().filter { it.isFile && it.path !in wanted }.toList().forEach { it.delete() }
        var before = 0L
        for (file in files) {
            val to = File(part, file.path).apply { parentFile.mkdirs() }
            client.downloadRomFile(rom, file, to) { done -> if (off()) throw RommException(0, "stopped"); update(game.key) { it.copy(doneBytes = before + done) } }
            check(to.length() == file.sizeBytes) { "a file arrived incomplete" }
            before += file.sizeBytes
        }
        // What starts a game of several discs: its playlist. A server that keeps the discs without one is given one here,
        // naming each disc at the top of the folder and nothing else that is there (R123).
        val top = part.listFiles().orEmpty().filter { it.isFile }
        if (Systems.of(game.system)?.disc == true && top.none { it.extension.equals("m3u", ignoreCase = true) }) {
            val tracks = top.filter { it.extension.lowercase() in io.github.anakin06labs.pixelrelay.core.GameFiles.SHEETS }.flatMap { io.github.anakin06labs.pixelrelay.core.GameFiles.named(it) }.map { it.path }.toSet()
            val starts = top.filter { it.path !in tracks && RomFolders.playable(game.system, it.name) }.sortedBy { it.name.lowercase() }
            if (starts.size > 1) File(part, rom.nameNoExtension + ".m3u").writeText(starts.joinToString("\n", postfix = "\n") { it.name })
        }
        check(part.renameTo(home)) { "the game could not be put in place" }
        // The game here is tied to the game there, whatever its entry file is called.
        runCatching {
            RomFolders.scan(folder.parentFile ?: folder, only = folder).firstOrNull { File(it.path).parentFile == home }?.let { links.linkRom(it.path, it.sizeBytes, rom.id, Linked.NAME) }
        }
    }

    private fun finish() {
        refresh()
    }

    /** Lets go of a batch that has ended, so its "done" is not left standing on screen. What failed stays (R110). */
    fun clearFinished() { state.update { now -> if (now.active.isEmpty()) now.copy(transfers = now.transfers.filter { !it.done }) else now } }

    // ---- pictures ----

    private val covers = ConcurrentHashMap<String, ImageBitmap>()
    private val noCover = ConcurrentHashMap.newKeySet<String>()

    /**
     * A game's cover, when one exists: the server's for a game it has, or the picture a front end
     * already downloaded next to the games. Null when there is none; nothing is shown in its place.
     */
    fun cover(entry: Entry): ImageBitmap? {
        val key = entry.key
        covers[key]?.let { return it }
        if (key in noCover) return null
        // A server out of reach is not a game without a picture: it is asked for again the next time it is shown.
        val bytes = runCatching { frontEndCover(entry) ?: serverCover(entry) }.getOrElse { return null }
        val picture = bytes?.let {
            runCatching {
                // Decoded no larger than a tile needs: a library of full-size scans would not fit in memory.
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(it, 0, it.size, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 400) sample *= 2
                BitmapFactory.decodeByteArray(it, 0, it.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()
        }
        // Pictures are kept for the screens in view, not for a whole library.
        if (covers.size > 160) covers.clear()
        if (picture == null) noCover += key else covers[key] = picture
        return picture
    }

    /**
     * The game an entry is about. A game with saves in two emulators is listed with one of them; the other save is an
     * entry of its own, and its game is the one its record names.
     */
    fun gameOf(entry: Entry): LibraryGame? = entry.game
        ?: entry.status?.let(engine::romIdOf)?.let { id -> state.value.games.firstOrNull { it.rom?.id == id } }

    private fun serverCover(entry: Entry): ByteArray? {
        val rom = gameOf(entry)?.rom?.takeIf { it.cover != null } ?: return null
        val file = File(context.cacheDir, "covers/${rom.id}")
        if (file.isFile) return file.readBytes()
        if (!store.paired) return null
        return engine.client().cover(rom)?.also { file.parentFile?.mkdirs(); file.writeBytes(it) }
    }

    private fun frontEndCover(entry: Entry): ByteArray? {
        val local = gameOf(entry)?.local ?: return null
        val folder = File(local.path).parentFile?.name ?: return null
        for (root in roots()) for (media in listOf("ES-DE/downloaded_media", ".emulationstation/downloaded_media")) for (kind in listOf("covers", "miximages", "screenshots")) {
            for (ext in listOf("png", "jpg")) {
                val file = File(root, "$media/$folder/$kind/${local.stem}.$ext")
                if (file.isFile) return file.readBytes()
            }
        }
        return null
    }

    companion object {
        /** How long a game that was sent is waited for to show in the server's list, before the wait is given up. */
        const val LISTING_WAIT_MILLIS = 300_000L
        /** How long Scan waits for the server to finish looking at its games folder. */
        const val SCAN_WAIT_MILLIS = 600_000L
        /** Shown as an emulator on the home screen: games no chosen emulator plays. */
        const val OTHER = "other"

        /** Shown as an emulator on the home screen: games on the server that are not on this device. */
        const val ROMM = "romm"

        /** The "system" of a save whose game could not be placed. */
        const val OTHER_SAVES = "saves"

        private val ALL = Systems.all.map { it.id }.toSet()
    }
}
