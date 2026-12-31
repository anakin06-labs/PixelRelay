package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.NO_SPACE
import io.github.anakin06labs.pixelrelay.core.plainly
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.LibraryBuilder
import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.Linked
import io.github.anakin06labs.pixelrelay.core.LocalGame
import io.github.anakin06labs.pixelrelay.core.Matcher
import io.github.anakin06labs.pixelrelay.core.RemoteRom
import io.github.anakin06labs.pixelrelay.core.RomFolders
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.RommException
import io.github.anakin06labs.pixelrelay.core.Systems
import io.github.anakin06labs.pixelrelay.core.Tie
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** A game on its way from the server to this device. */
data class Transfer(
    val key: String,
    val title: String,
    val doneBytes: Long = 0,
    val totalBytes: Long = 0,
    /** Null while waiting or moving; a few words once it has failed. */
    val error: String? = null,
    /** Why it failed, in a sentence a person can act on. */
    val why: String? = null,
    val done: Boolean = false,
) {
    val percent: Int get() = if (totalBytes <= 0) 0 else (doneBytes * 100 / totalBytes).toInt().coerceIn(0, 100)
}

/** The game library as every screen shows it. */
data class LibraryState(
    val games: List<LibraryGame> = emptyList(),
    val romsFolder: String? = null,
    val loading: Boolean = false,
    /** The games on the device have been read since the app opened: until then an empty list says nothing (PR-SCREEN-2). */
    val read: Boolean = false,
    /** A games folder was added, or is to be read anew, and that has not been done yet: what is counted in it so far says nothing. */
    val folderNew: Boolean = false,
    val transfers: List<Transfer> = emptyList(),
    /** A few words when the last transfer batch could not start or finish. */
    val message: String? = null,
    /** While the games are read again: how many were read on this device, once that part is over. Null before (PR-SETUP-3.2). */
    val hereRead: Int? = null,
    /** The server the games were last compared with, when it answered. Null when it did not, or when there is none (PR-SETUP-3.2). */
    val comparedWith: String? = null,
    /** While the games on this device are being read: how many were found so far. Null at any other time (PR-SETUP-3.2). */
    val readSoFar: Int? = null,
    /** The folders in the games folders whose console the app cannot tell, each with how many games it holds (PR-PROJECT-2.2). */
    val unknown: List<Pair<String, Int>> = emptyList(),
) {
    /** What there is in the folders linked now is known: only then may a page say that there is nothing. */
    val known: Boolean get() = read && !folderNew

    val active: List<Transfer> get() = transfers.filter { !it.done && it.error == null }
    fun transfer(key: String): Transfer? = transfers.lastOrNull { it.key == key }
    /** The batch on its way, without what failed in it or before it. */
    val batch: List<Transfer> get() = transfers.filter { it.error == null }
    /** What did not work and wants the user. One that only waits for the server or Wi-Fi goes on by itself. */
    val failed: List<Transfer> get() = transfers.filter { it.error != null && it.error != WAITING }
    /** The one to show: one with bytes on their way first. */
    val current: Transfer? get() = active.firstOrNull { it.doneBytes > 0 } ?: active.firstOrNull()
    /** Its place in the batch, from 1. */
    val place: Int get() = (transfers.count { it.done } + 1).coerceAtMost(batch.size)
}

/** What a game cut off on its way is called: it goes on by itself (PR-GAME-4). */
const val WAITING = "Waiting"

/** What a download that has no room ended with, as it is kept across a restart. */
const val NO_ROOM = "No space"

/** Where a download in the queue stands (PR-GAME-4). */
enum class Going { FAILED, MOVING, WAITING }

/** One download in the queue: which game, and how it stands. */
class QueueItem(val key: String, val title: String, val how: Going, val percent: Int, val sizeBytes: Long, val why: String?)

/** One line of a system's list: a game file, a save, or both. */
class Entry(
    val system: String, val title: String, val game: LibraryGame?, val status: GameStatus?,
    /** The game this is a further save of, where another line stands for the game itself: its save in a second emulator. */
    private val of: LibraryGame? = null,
) {
    val key: String get() = game?.key ?: ("save:" + status!!.key)
    /** The game file is on this device and not on the server (PR-GAME-3). */
    val onlyHere: Boolean get() = game?.onlyHere ?: false

    /** The game this line belongs to: its playlist's, for a disc a playlist names (PR-GAME-2), else its own. Never worked out from a name. */
    val gameName: String get() = (game ?: of)?.local?.playlist ?: title

    /** What all lines of one game share (PR-GAME-2): the files a playlist names, and every save of them. Never worked out from a name. */
    val belongs: String get() = (game ?: of)?.let { one -> system + "/" + (one.local?.takeIf { it.playlist != null }?.let { File(it.path).parent + "/" + it.playlist } ?: one.key) } ?: key

    /** The file of the game this line belongs to is on this device. */
    val here: Boolean get() = (game ?: of)?.here == true

    /** A save whose game is nowhere to be found, on the device or the server. */
    val looseSave: Boolean get() = game == null && status?.state == GameState.NO_GAME
    // A save here does not make the game here: a game whose file is gone from this device can be fetched again.
    val onlyServer: Boolean get() = game != null && !game.here && game.onServer
}

/** Whether a save state is this game's: by its game on the server, else by its file here (PR-MATCH-2). */
fun io.github.anakin06labs.pixelrelay.core.StateStatus.of(one: LibraryGame): Boolean = if (romId != null) romId == one.rom?.id else game != null && one.local.let { local -> local != null && (game == local.path || local.discs.any { it.path == game }) }

/**
 * The entry called [key], else the one that is the game [last] was: a file here may be called otherwise than the server's,
 * and a game goes by the one it has. The same game on the server, then the same file here, then the same save. A name says nothing (PR-MATCH-2).
 */
fun List<Entry>.sameAs(key: String, last: Entry?): Entry? = firstOrNull { it.key == key } ?: last?.let { was ->
    was.game?.rom?.id?.let { id -> firstOrNull { it.game?.rom?.id == id } }
        ?: was.game?.local?.path?.let { file -> firstOrNull { it.game?.local?.path == file } }
        ?: was.status?.key?.let { save -> firstOrNull { it.status?.key == save } }
}

/**
 * Finds the games on this device, compares them with the server's, and downloads or removes games
 * when the user asks. Saves are synced by themselves. No game is ever uploaded: the server is filled on the PC (PR-GAME-3).
 */
class Library(private val context: Context, private val engine: Engine) {
    private val store get() = engine.store
    private val state = MutableStateFlow(LibraryState(romsFolder = store.romsFolder, transfers = rememberedFailures(File(context.filesDir, FAILED_FILE))))
    val flow: StateFlow<LibraryState> get() = state

    // An earlier version uploaded games and kept lists of them. They are cleared once: no game is uploaded (PR-GAME-3).
    init { SameName.learn(emptyList()); runCatching { OLD_UPLOAD_FILES.forEach { File(context.filesDir, it).deleteRecursively() } } }

    /** Which of the server's games each file here is, told by its contents (PR-MATCH-1), kept from one look to the next. */
    private val links = io.github.anakin06labs.pixelrelay.core.LinkLedger(File(context.filesDir, "links.json"))
    val ties = io.github.anakin06labs.pixelrelay.core.Ties(links, io.github.anakin06labs.pixelrelay.core.SignatureBook(File(context.filesDir, "signatures.txt")), object : io.github.anakin06labs.pixelrelay.core.ServerFiles {
        private fun there() = engine.client().pieces()
        override fun files(romId: Long) = there().files(romId)
        override fun piece(rom: RemoteRom, file: io.github.anakin06labs.pixelrelay.core.RemoteFile?, from: Long, length: Int) = there().piece(rom, file, from, length)
    })

    /** The games on this device, as the last read of the linked folders found them. Null when none of the folders could be read. */
    @Volatile var onDevice: List<LocalGame>? = null
        private set

    /** False when a linked folder could not be read, such as one on a card that is out: a game that is not seen is then not known to be gone. */
    @Volatile var readWhole = false
        private set

    /** Makes ready for a look at saves: the games here are read if they have not been, and are set beside what the server has now. Not for the main thread. */
    fun readyFor(remote: List<RemoteRom>) {
        // Being read already, that is waited for and not done twice.
        if (onDevice == null && linkedRoots.isNotEmpty() && lastRefresh > 0) runCatching { worker.submit {}.get(90, java.util.concurrent.TimeUnit.SECONDS) }
        if (onDevice == null && linkedRoots.isNotEmpty()) refreshNow()
        links.useServer(store.serverUrl)
        ties.list(onDevice, remote)
    }

    /** After a look: what was learned of the games is kept, and shown. */
    fun lookedThrough() {
        ties.persist()
        if (ties.learnedSomething()) refresh()
        checker.execute { finishChecks() }
    }

    /** Large games were told by pieces of them. The whole of each is read here, one at a time and out of everyone's way (PR-MATCH-1). */
    private fun finishChecks() {
        val before = ties.unfinished()
        for (game in before) {
            val same = runCatching { ties.finish(game) }.getOrElse { Diag.error("whole signature of ${game.fileName}", it); true }
            ties.persist()
            if (!same) { Diag.detail("${game.fileName} is another game than its pieces said"); refresh() }
        }
        // Their saves have waited for this (PR-MATCH-1). One that could not be read is not a reason to look again.
        if (before.isNotEmpty() && ties.unfinished().size < before.size) engine.sync()
    }
    private val checker = Executors.newSingleThreadExecutor { work -> Thread(work, "signatures").apply { priority = Thread.MIN_PRIORITY } }

    private val worker = Executors.newSingleThreadExecutor()
    private val mover = Executors.newSingleThreadExecutor()
    @Volatile private var lastRefresh = 0L

    /** How often each game was put on its way or taken off it. A transfer goes on only while its game's number is the one it began with. */
    private val turns = ConcurrentHashMap<String, Int>()
    private fun newTurn(key: String): Int = turns.merge(key, 1, Int::plus)!!

    @Volatile private var installedIds: Set<String>? = null

    val romsRoot: File? get() = store.romsFolder?.let(::File)?.takeIf { it.isDirectory }

    /** Every game folder the user has linked. */
    val romsRoots: List<File> get() = linkedRoots.filter { it.isDirectory }
    /** The same as Settings lists them: a folder that lies in another one of them is part of that one. */
    val shownRoots: List<File> get() = romsRoots.let { all -> all.filter { one -> all.none { other -> other != one && one.invariantSeparatorsPath.startsWith(other.invariantSeparatorsPath.trimEnd('/') + "/", ignoreCase = true) } } }

    /** The same, with one that cannot be reached now, such as on a card that is out. */
    val linkedRoots: List<File> get() = (listOfNotNull(store.romsFolder) + store.moreRoms.sorted()).distinct().map(::File)

    /** Held while the linked folders are read and changed: the look for them and the user may both do so at one moment (PR-GAME-1). */
    private val folders = Any()

    fun addFolder(path: String) {
        synchronized(folders) {
            if (store.romsFolder == null) store.romsFolder = path else if (path != store.romsFolder) store.moreRoms = store.moreRoms + path
            store.romsAsked = true
        }
        state.update { it.copy(folderNew = true) }
        refresh()
    }

    /** "Change" on the main games folder: [path] is the main one in its place. The others stay as they are. */
    fun changeMain(path: String) {
        synchronized(folders) { store.romsFolder = path; store.moreRoms = store.moreRoms - path; store.romsAsked = true }
        state.update { it.copy(folderNew = true) }
        refresh()
    }

    fun removeFolder(path: String) {
        synchronized(folders) {
            if (store.romsFolder == path) { store.romsFolder = store.moreRoms.sorted().firstOrNull(); store.moreRoms = store.moreRoms - store.romsFolder.orEmpty() }
            else store.moreRoms = store.moreRoms - path
        }
        refresh()
    }

    /** The console the player chose for a folder whose games the app could not tell the console of, by the folder's path (PR-PROJECT-2.2). */
    fun consoles(): Map<String, String> = store.textsStarting(CONSOLE)

    /** One press answers it: the folder's games are that system's from the next time the games are read. */
    fun chooseConsole(folder: String, system: String) = store.setText(CONSOLE + folder, system)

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

    /**
     * The player picks the main games folder in setup (PR-SETUP-1.4): what is counted next is in it, and a console that is new goes into it. In the
     * first setup it takes the place of the one picked before, and what is on its way goes anew into it (PR-GAME-1.11). On a device that was set up the
     * one before stays among the folders, but for one that was only [passing]: picked on the page, and replaced before the player went on.
     */
    fun mainFolder(path: String, passing: String? = null) {
        // Another server connected in setup takes "done" back: the device was set up all the same.
        val setUp = store.setupDone || store.flag(SET_UP_BEFORE) || store.text(SetupSession.SYNCED_WITH) != null
        fun same(one: String) = File(one).invariantSeparatorsPath.equals(File(path).invariantSeparatorsPath, ignoreCase = true)
        val before = synchronized(folders) {
            val was = store.romsFolder
            store.romsAsked = true; if (was != null && same(was)) { readAnew(); return }
            store.moreRoms = (if (setUp) store.moreRoms + listOfNotNull(was?.takeUnless { passing != null && File(it) == File(passing) }) else store.moreRoms).filterNot(::same).toSet()
            store.romsFolder = path; was
        }
        state.update { it.copy(folderNew = true, romsFolder = path) }
        if (before != null && !setUp) beginAnew()
        refresh()
    }

    /** The games folders stay as they are, and what is in them may not: games were copied in meanwhile. What is counted next is what is there now. */
    fun readAnew() { state.update { it.copy(folderNew = true) }; refresh() }

    private fun beginAnew() {
        val again = synchronized(this) {
            val parts = comingDown(); parts.keys.forEach(::newTurn)
            parts.values.filter { it.isNotEmpty() }.forEach { File(it).deleteRecursively() }
            writeDown(parts.mapValues { "" })
            state.update { now -> now.copy(transfers = now.transfers.filter { it.key !in parts || it.done }) }
            state.value.games.filter { it.key in parts && it.canFetch }
        }
        if (again.isNotEmpty()) download(again)
    }

    /** Looks again, unless it did within the last few minutes. Called after every sync pass. */
    fun refreshSoon() {
        if (System.currentTimeMillis() - lastRefresh > 5 * 60_000 || state.value.games.isEmpty()) refresh()
    }

    /**
     * Reads the games again unless that was done a moment ago, for a page that is opened (PR-SCREEN-2). When a game was added or
     * removed outside the app, a look follows, so its saves are told as they are too. Not for the main thread.
     */
    fun upToDate() {
        if (System.currentTimeMillis() - lastRefresh < 5_000 && !state.value.loading) return
        fun here() = state.value.games.mapNotNull { it.local?.path }.toSet()
        val before = here(); refreshNow()
        if (here() != before) SyncService.look(context)
    }

    /** A game that has just arrived is here from that moment, without waiting for the rest of the batch (PR-SCREEN-2). */
    private fun nowHere(key: String, folder: File, at: File, rom: RemoteRom) {
        val found = runCatching { RomFolders.scan(folder.parentFile ?: folder, only = folder) }.getOrDefault(emptyList()).firstOrNull { it.path == at.path || File(it.path).parentFile == at } ?: return
        // It came from there byte for byte: nothing is left to compare.
        ties.moved(found, rom.id)
        onDevice = onDevice.orEmpty().filter { it.path != found.path } + found
        state.update { now -> now.copy(games = now.games.map { if (it.key == key && it.local == null) it.copy(local = found, how = Linked.MOVED) else it }) }
    }

    /** Where a games folder can be made (PR-GAME-1): on each storage, a card before the device's own. */
    fun newFolders(): List<File> = roots().let { it.drop(1) + it.take(1) }.map { File(it, "ROMs") }

    /** Makes a games folder, which is the main one from then on, also while the card of the one before is out. False when the storage would not take one. */
    fun createFolder(folder: File): Boolean = (folder.isDirectory || folder.mkdirs()).also { if (it) { if (store.romsFolder == null) addFolder(folder.path) else mainFolder(folder.path) } }

    /** How many games the server holds (PR-SETUP-3), or null when it cannot be asked. Not for the main thread. */
    fun serverGames(): Long? = runCatching { engine.client().platforms().sumOf { it.romCount } }.getOrNull()

    /** Reads the library again and waits until that is done. Not for the main thread. */
    fun refreshNow() {
        refresh()
        runCatching { worker.submit {}.get(90, java.util.concurrent.TimeUnit.SECONDS) }
    }

    /**
     * Another server, or none: its games are not shown any more, and nothing goes on that was on its way to it or from it
     * (PR-SETUP-5). What the new one lacks is found out anew.
     */
    fun anotherServer() {
        synchronized(this) {
            state.value.transfers.forEach { newTurn(it.key) }
            for (part in comingDown().values) if (part.isNotEmpty()) File(part).deleteRecursively()
            writeDown(emptyMap())
            state.update { it.copy(transfers = emptyList(), message = null) }
            keepFailed()
        }
        // A cover is kept under its game's number, and another server gives that number to another game.
        File(context.cacheDir, "covers").deleteRecursively(); covers.clear(); noCover.clear()
        if (state.value.read) refresh()
    }

    /** What could not be moved stays said after a restart too, until it is tried again, canceled or no longer so (PR-GAME-4). */
    private fun keepFailed() {
        runCatching { File(context.filesDir, FAILED_FILE).writeText(state.value.failed.joinToString("\n") { one -> listOf(one.key, "down", one.title, one.totalBytes, one.error, one.why.orEmpty()).joinToString("\t") { it.toString().replace(Regex("[\t\n\r]"), " ") } }) }
    }

    /** Tests only: what happens before the games are read, such as a slow card. */
    @Volatile internal var readForTest: (() -> Unit)? = null

    fun refresh() {
        lastRefresh = System.currentTimeMillis()
        worker.execute {
            // The first time, the games folder is found by looking; the user can change it or say there is none. Not in setup: it asks the player (PR-SETUP-1.4).
            if (store.setupDone && store.romsFolder == null && !store.romsAsked && Engine.hasAllFilesAccess()) {
                // Games kept on internal storage and on a card are both linked: the fullest folder first.
                val found = runCatching { detectFolders() }.getOrDefault(emptyList())
                // A folder the user added while the app was looking is the one that counts.
                synchronized(folders) { if (store.romsFolder == null && !store.romsAsked) {
                    store.romsFolder = found.firstOrNull()?.path
                    if (found.size > 1) store.moreRoms = store.moreRoms + found.drop(1).map { it.path }
                    store.romsAsked = true
                } }
            }
            readForTest?.invoke()
            state.update { it.copy(loading = true, romsFolder = store.romsFolder, hereRead = null, readSoFar = 0) }
            // A folder that cannot be read is not an empty one. The count so far is told after each system's folder.
            val chosen = consoles()
            var before = 0
            val read = linkedRoots.map { folder ->
                if (folder.isDirectory) runCatching { RomFolders.scanAny(folder, chosen) { so -> state.update { it.copy(readSoFar = before + so) } } }.getOrNull()?.also { before += it.size } else null
            }
            val local = read.filterNotNull().flatten().distinctBy { it.path }
            onDevice = if (read.all { it == null }) null else local
            val unknown = linkedRoots.filter { it.isDirectory }.flatMap { root -> runCatching { RomFolders.unknown(root, chosen) }.getOrDefault(emptyList()) }.map { it.first.path to it.second }
            state.update { it.copy(hereRead = local.size, readSoFar = null, unknown = unknown) }
            readWhole = read.isNotEmpty() && read.none { it == null }
            links.useServer(store.serverUrl)
            fun made(remote: List<RemoteRom>): List<LibraryGame> {
                ties.list(onDevice, remote)
                return LibraryBuilder.build(local, remote, ties::known, ties::apart)
            }
            // On opening, the games are shown from what was known last time, at once; the server is asked after.
            // Without this the home page stood empty until the server answered, or was found to be away.
            if (state.value.games.isEmpty() && store.paired) engine.rememberedRoms()?.let { known -> runCatching { val games = made(known); namesOf(games); state.update { it.copy(games = games, read = true) } } }
            // Away from the server, its list is the copy kept from last time: the server did not answer, and is not
            // asked about each game's files one by one, each waiting out its time (PR-SYNC-4, PR-GAME-2).
            val (remote, reached) = if (store.paired) runCatching { engine.roms() }.getOrElse { engine.rememberedRoms().orEmpty() to false } else emptyList<RemoteRom>() to false
            // The same games as before are handed on as the same list: a page that is told of a new list goes through all of it
            // to see what changed, on the screen's own thread, and thousands of games take several frames (PR-SCREEN-5).
            val games = made(remote).let { made -> state.value.games.takeIf { it == made } ?: made }
            namesOf(games)
            if (reached) carryRenamed(games)
            // What was found is dropped only while the server can be asked what it has and every folder here can be read.
            if (reached && remote.isNotEmpty() && readWhole) ties.prune()
            ties.persist()
            state.update { now ->
                // What failed before and is done by now, or is not there to be done any more, is not said again.
                fun open(one: Transfer) = one.error == null || one.error == WAITING || games.any { it.key == one.key && it.canFetch }
                now.copy(games = games, loading = false, read = true, folderNew = false, romsFolder = store.romsFolder, comparedWith = store.serverUrl.takeIf { reached }, transfers = if (reached && readWhole) now.transfers.filter(::open) else now.transfers)
            }
            keepFailed()
        }
    }

    /**
     * Whether a game here is known to be missing on the server (PR-DISKO-1.4): the server's games are known, and none of them is this
     * one by its contents. A game that could not be compared, or a server that never told its games, is not one that is missing.
     * It may read the game and ask the server, once for each game: not for the main thread.
     */
    fun missing(game: LibraryGame): Boolean {
        val local = game.local ?: return false
        if (game.onServer || !state.value.read || !store.paired) return false
        if (state.value.comparedWith != store.serverUrl && !engine.knowsRoms()) return false
        val none = runCatching { (listOf(local) + local.discs).all { ties.of(it) == Tie.NotThere } }.getOrDefault(false)
        // Found to be there after all, under another name: the lists are told.
        if (!none && ties.learnedSomething()) refresh()
        return none
    }

    // ---- what the screens list ----

    /** Every game and every save, joined where the save is that game's, by system. */
    fun entries(games: List<LibraryGame>, statuses: List<GameStatus>): List<Entry> {
        // A second save file for a game that already has one synced is kept in the list: it shows under the same game.
        val sorted = statuses.sortedBy { it.state == GameState.OTHER_COPY }
        // Whose a save is was told when it was looked at: by the game's file here, else by the server's number for the game. Never by a name.
        // Two files with one code have one save between them, and it is listed with each (PR-MATCH-2.6). A game missing on the server has none (PR-GAME-3).
        val missing = games.filter { it.here && !it.onServer }.flatMap { game -> listOfNotNull(game.local?.path) + game.local?.discs.orEmpty().map { it.path } }.toSet()
        val byFile = sorted.flatMap { one -> (listOfNotNull(one.game) + one.also.filter { it !in missing }).map { it to one } }.groupBy({ it.first }, { it.second })
        val byNumber = sorted.mapNotNull { one -> engine.romIdOf(one)?.let { it to one } }.groupBy({ it.first }, { it.second })
        // Each save with the games it stands with already: a second one only for a save that is several files'.
        val taken = java.util.IdentityHashMap<GameStatus, MutableSet<LibraryGame>>()
        val result = mutableListOf<Entry>()
        for (game in games) {
            val files = listOfNotNull(game.local?.path) + game.local?.discs.orEmpty().map { it.path }
            val saves = files.flatMap { byFile[it].orEmpty() } + game.rom?.id?.let { byNumber[it] }.orEmpty()
            val status = (saves.firstOrNull { it !in taken } ?: saves.firstOrNull { it.also.isNotEmpty() })?.also { taken.getOrPut(it) { mutableSetOf() } += game }
            result += Entry(game.system, game.title, game, status)
        }
        val fileOf = games.flatMap { game -> game.local?.let { listOf(it) + it.discs }.orEmpty().map { it.path to game } }.toMap()
        val numberOf = games.mapNotNull { game -> game.rom?.id?.let { it to game } }.toMap()
        for (status in sorted) if (status !in taken) {
            val system = status.platform?.let(Systems::canon) ?: guess(status).singleOrNull() ?: OTHER_SAVES
            val of = status.game?.let(fileOf::get) ?: engine.romIdOf(status)?.let(numberOf::get)
            result += Entry(of?.system ?: system, of?.title ?: status.title, null, status, of)
        } else for (path in listOfNotNull(status.game).takeIf { status.also.isNotEmpty() }.orEmpty() + status.also.filter { it !in missing }) {
            // A further save of theirs, in a second emulator: with each file as well.
            val of = fileOf[path] ?: continue
            if (taken.getValue(status).add(of)) result += Entry(of.system, of.title, null, status, of)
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
        Emulators.known.firstOrNull { system in it.plays && engine.chosen(it.id) && !engine.gone(it.id) }?.let { return it.id }
        // One that is only planned has no page: its console's games would be nowhere (PR-FIND-4.2).
        Emulators.known.firstOrNull { system in it.plays && it.id in installed && Emulators.synced(it.id) }?.let { return it.id }
        // RetroArch only for a system one of its cores runs; anything else waits under "other" for its own emulator.
        return if (Engine.RETROARCH in installed && system in retroArchSystems) Engine.RETROARCH else OTHER
    }

    /**
     * Every emulator a system's games are listed under: each one the user added that plays it. A system can
     * have several, and a game that has not been played belongs to none of them more than another.
     */
    fun owners(system: String): Set<String> =
        Emulators.known.filter { system in it.plays && engine.chosen(it.id) && !engine.gone(it.id) }.map { it.id }.toSet().ifEmpty { setOf(owner(system)) }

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
    /** What trying again does not change: such a download ends, and says why (PR-GAME-4). */
    private fun neverFits(error: Throwable) = io.github.anakin06labs.pixelrelay.core.noRoom(error) || io.github.anakin06labs.pixelrelay.core.tooLarge(error)
    private fun why(error: Throwable): String = if (error is java.io.FileNotFoundException) "The games folder could not be opened" else plainly(error)

    /** Puts games on their way, each with a turn of its own. One that is moving already is left to it. */
    @Synchronized private fun queue(games: List<LibraryGame>): Map<LibraryGame, Int> {
        val waiting = state.value.active.map { it.key }.toSet()
        val added = games.filter { it.key !in waiting }.distinctBy { it.key }
        if (added.isEmpty()) return emptyMap()
        state.update { now ->
            // What ended well in an earlier batch is cleared when a new one starts. What failed stays until it is tried again or canceled (PR-GAME-4).
            val kept = if (now.active.isEmpty()) now.transfers.filter { it.error != null } else now.transfers
            now.copy(transfers = kept.filter { old -> added.none { it.key == old.key } } + added.map { Transfer(it.key, it.title, 0, it.sizeBytes) }, message = null)
        }
        keepFailed()
        return added.associateWith { newTurn(it.key) }
    }

    // ---- the queue as the user sees it (PR-GAME-4) ----

    /** Every game on its way down, waiting or failed: what wants the user first, then in the order they go. */
    fun going(now: LibraryState = state.value): List<QueueItem> {
        val games = now.games.associateBy { it.key }
        val shown = now.transfers.filter { !it.done }.map {
            val how = when { it.error == WAITING -> Going.WAITING; it.error != null -> Going.FAILED; it.doneBytes > 0 || it === now.current -> Going.MOVING; else -> Going.WAITING }
            QueueItem(it.key, it.title, how, it.percent, it.totalBytes, it.why)
        }
        val known = shown.map { it.key }.toMutableSet()
        val down = comingDown().keys.filter { known.add(it) }.mapNotNull { games[it] }.filter { it.canFetch }.map { QueueItem(it.key, it.title, Going.WAITING, 0, it.sizeBytes, null) }
        return (shown + down).sortedBy { it.how }
    }

    /** Takes one game off the queue, wherever it is in it. What came down of it goes too. */
    @Synchronized fun cancel(key: String) {
        newTurn(key)
        // One that is moving this moment stops, and clears up after itself.
        comingDown()[key]?.let { File(it).deleteRecursively() }
        forgetDown(key)
        state.update { now -> now.copy(transfers = now.transfers.filter { it.key != key || it.done }) }
        keepFailed()
    }

    /** Tests only: one in the queue fails with this. */
    internal fun failForTest(key: String, error: String) { state.update { now -> now.copy(transfers = now.transfers.filter { it.key != key } + Transfer(key, key, error = error, why = error)) }; keepFailed() }

    /** Tries one that failed again. */
    fun goNow(key: String) {
        val game = state.value.games.firstOrNull { it.key == key } ?: return
        if (game.canFetch) download(listOf(game))
    }

    // ---- making room on this device (PR-GAME-6) ----

    /** The room left where games are downloaded to. Null without a games folder. */
    fun freeBytes(): Long? = romsRoot?.usableSpace?.takeIf { it > 0 }

    /** Every file of a game on this device, its entry file first. */
    private fun filesOf(game: io.github.anakin06labs.pixelrelay.core.LocalGame): List<File> =
        (listOf(File(game.path)) + game.members.map { File(File(game.path).parentFile, it) }).distinctBy { it.path }

    /** Why this game cannot be removed from this device, or null when the server, asked now, holds every byte of it. */
    private fun keepsBecause(game: LibraryGame): Kept? {
        val local = game.local ?: return Kept.NotHere
        val files = filesOf(local)
        if (files.any { !it.isFile }) return Kept.Unreadable
        // The list is asked for now, and every piece of the game after it: what was known of it before says nothing here.
        val remote = engine.client().let { client -> client.platforms().filter { Systems.canon(it.folder) == local.system }.flatMap(client::roms) }
        // The other systems' games stay in the list as they were: they are compared with nothing here, and must not count as gone.
        ties.list(onDevice, engine.rememberedRoms().orEmpty().filter { Systems.canon(it.platform) != local.system } + remote)
        try {
            val rom = (ties.of(local) as? Tie.Same)?.rom ?: return if (remote.none { it.fileName == local.fileName }) Kept.NotThere else Kept.Different
            if (!ties.holds(local)) return Kept.Different
            // A disc's sheet says how its files are read. One the server lacks would be lost with this copy.
            val sheets = files.filter { files.size > 1 && it.extension.lowercase() in io.github.anakin06labs.pixelrelay.core.GameFiles.SHEETS }
            if (sheets.isEmpty()) return null
            val there = engine.client().romFiles(rom.id)
            return if (sheets.all { sheet -> there.any { it.name.substringAfterLast('.').equals(sheet.extension, ignoreCase = true) && it.sizeBytes == sheet.length() } }) null else Kept.Different
        } finally { engine.rememberedRoms()?.let { ties.list(onDevice, it) } }
    }

    /**
     * Removes games from this device, and from nowhere else: only the game's own files, and only once the server has
     * just said it holds the same ones. Saves are never touched. [done] is told how many went, and why the rest stayed.
     */
    fun removeHere(games: List<LibraryGame>, done: (Int, List<Pair<String, Kept>>) -> Unit = { _, _ -> }) {
        worker.execute {
            var gone = 0
            val stayed = mutableListOf<Pair<String, Kept>>()
            // A disc a playlist names is part of that game; a file any other game here names as well is left where it is.
            val all = state.value.games.mapNotNull { it.local }
            for (game in games) {
                val why = try {
                    if (state.value.active.any { it.key == game.key }) Kept.Moving else keepsBecause(game)
                } catch (error: Exception) { Kept.of(error) }
                if (why != null) { stayed += game.title to why; continue }
                val files = filesOf(game.local!!)
                val paths = files.map { it.path }.toSet()
                val shared = all.filter { it.path !in paths }.flatMap { filesOf(it) }.map { it.path }.toSet()
                val mine = files.filter { it.path !in shared }; val bytes = mine.sumOf { it.length() }
                mine.forEach { it.delete() }
                if (mine.any { it.exists() }) { stayed += game.title to Kept.NotAllowed; continue }
                // The folder a game had to itself goes with it, only when nothing is left in it.
                files.map { it.parentFile!! }.distinct().sortedByDescending { it.path.length }.filter { folder -> romsRoots.none { it == folder || it == folder.parentFile } }.forEach { if (it.list()?.isEmpty() == true) it.delete() }
                gone++
                engine.activity.add(ActivityRows.gameMoved(game.title, deleted = true, bytes = bytes, folder = game.local!!.path.substringBeforeLast('/')), engine.about(game.rom?.id))
            }
            for ((title, why) in stayed) engine.activity.add("Could not remove $title: ${why.words}")
            refresh()
            done(gone, stayed)
        }
    }

    // ---- games on their way down (PR-GAME-4) ----

    private val downFile get() = File(context.filesDir, "download-queue.txt")

    /** The games that were asked for and are not here yet, by key, each with where what has come of it is. Kept across a restart. */
    fun comingDown(): Map<String, String> = runCatching { downFile.readLines().mapNotNull { row -> row.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap() }.getOrDefault(emptyMap())

    private fun writeDown(all: Map<String, String>) { runCatching { downFile.writeText(all.entries.joinToString("\n") { it.key + "\t" + it.value }) } }
    @Synchronized private fun noteDown(key: String, part: String) = writeDown(comingDown() + (key to part))
    @Synchronized private fun forgetDown(key: String) { val all = comingDown(); if (key in all) writeDown(all - key) }

    /** Which game of the server's each one in the queue is: by the key it was asked for under, its number there and what is in it. */
    private val downGames get() = File(context.filesDir, "download-games.txt")
    private class Asked(val rom: Long, val content: String)
    private fun askedFor(): Map<String, Asked> = runCatching { downGames.readLines().mapNotNull { row -> row.split('\t').takeIf { it.size == 3 }?.let { it[0] to Asked(it[1].toLong(), it[2]) } }.toMap() }.getOrDefault(emptyMap())
    private fun keepAsked(all: Map<String, Asked>) { runCatching { downGames.writeText(all.entries.joinToString("\n") { it.key + "\t" + it.value.rom + "\t" + it.value.content }) } }

    /**
     * A game in the queue whose file was renamed on the server is the same game (PR-MATCH-1): it keeps its place, what failed of it, and
     * what has come down of it. Only while nothing moves: a download under way goes on as it was begun.
     */
    @Synchronized private fun carryRenamed(games: List<LibraryGame>) {
        if (state.value.active.isNotEmpty()) return
        val asked = askedFor(); if (asked.isEmpty()) return
        val down = comingDown(); val failed = state.value.failed.map { it.key }.toSet()
        val now = games.filter { it.rom != null }; val keys = now.map { it.key }.toSet()
        val moved = mutableMapOf<String, LibraryGame>()
        for ((key, one) in asked) if (key !in keys && (key in down || key in failed)) {
            val same = now.firstOrNull { it.rom!!.id == one.rom && it.rom!!.isStill(one.content) } ?: now.filter { it.rom!!.md5 != null && it.rom!!.content == one.content }.singleOrNull()
            if (same != null && same.canFetch) moved[key] = same
        }
        if (moved.isNotEmpty()) {
            writeDown(down.entries.associate { (key, part) ->
                val game = moved[key] ?: return@associate key to part
                val was = part.takeIf { it.isNotEmpty() }?.let(::File)?.takeIf { it.exists() }
                val to = was?.let { File(it.parentFile, (if (game.rom!!.singleFile) "" else ".") + game.rom!!.fileName + ".part") }
                game.key to if (was == null || to == null) "" else if (!to.exists() && was.renameTo(to)) to.path else was.path
            })
            state.update { it.copy(transfers = it.transfers.map { one -> moved[one.key]?.let { game -> one.copy(key = game.key, title = game.title) } ?: one }) }
            keepFailed()
        }
        keepAsked(asked.entries.mapNotNull { (key, one) -> (moved[key]?.key ?: key).takeIf { moved.containsKey(key) || key in down || key in failed }?.let { it to (moved[key]?.rom?.let { rom -> Asked(rom.id, rom.content) } ?: one) } }.toMap())
    }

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

    /** Notes games that have arrived, each by its name, or as a number when there are many: nothing is said thirty times (PR-SCREEN-4). */
    private fun moved(games: List<Pair<String, Long>>) {
        // Each game that arrived is a row of Activity, with its size and its folder (PR-SCREEN-2): its whole sentence is made where it arrives.
        games.forEach { (said, rom) -> engine.activity.add(said, engine.about(rom)) }
    }

    /** What a game on its way is stopped with when it may not go on for now: it is kept, with what has gone of it (PR-GAME-4). */
    private class Held : java.io.IOException("held")

    /** Two versions of one game in one folder have what tells them apart beside their name, wherever it stands (PR-SCREEN-3). */
    private fun namesOf(games: List<LibraryGame>) = SameName.learn(games.map { one -> SameName.One(listOfNotNull(one.title, one.rom?.nameNoExtension).distinct(), one.system, one.local?.path?.let { File(it).parentFile?.invariantSeparatorsPath }) })

    /** A game that may not go on for now is off the way and still in its queue, which goes on with it. */
    private fun setAside(key: String) { state.update { now -> now.copy(transfers = now.transfers.filter { it.key != key || it.done }) } }

    /** `Zelda.gba`, `Zelda (2).gba`, `Zelda (3).gba`. */
    private fun numbered(name: String, at: Int): String = if (at == 1) name else if ('.' in name) name.substringBeforeLast('.') + " ($at)." + name.substringAfterLast('.') else "$name ($at)"

    /** A name of this folder that nothing in it has: a file that is there is never written over. */
    private fun freeHere(folder: File, name: String): File = (1..99).map { File(folder, numbered(name, it)) }.first { !it.exists() }

    /** Fetches games from the server into the games folder, in the system's own folder. */
    fun download(games: List<LibraryGame>) {
        // With its card out the main folder is chosen all the same: the games wait for it (PR-GAME-4.4).
        if (store.romsFolder == null) run { state.value = state.value.copy(message = "Choose a games folder first."); return }
        val turn = queue(games.filter { it.canFetch })
        val wanted = turn.keys.toList()
        if (wanted.isEmpty()) return
        // Remembered from here on: closing the app, a restart or a lost connection does not lose it (PR-GAME-4).
        synchronized(this) { val before = comingDown(); writeDown(before + wanted.associate { it.key to before[it.key].orEmpty() }); keepAsked(askedFor() + wanted.associate { it.key to Asked(it.rom!!.id, it.rom!!.content) }) }
        // In setup nothing else keeps the app running yet (PR-SETUP-3.18).
        if (!store.setupDone) GamesService.start(context)
        mover.execute {
            // Disconnected while this waited its turn: there is no server to move anything to or from.
            val client = runCatching { engine.client() }.getOrNull()
                ?: run { state.value = state.value.copy(transfers = emptyList(), message = "Connect a server first."); return@execute }
            val got = mutableListOf<Pair<String, Long>>()
            for (game in wanted) {
                val off = { turns[game.key] != turn[game] }
                if (off()) continue
                if (store.pausedAll) { setAside(game.key); continue }
                val rom = game.rom!!
                // Its console's folder in the main games folder. What came down of it before is gone on with where it is there.
                val main = romsRoot; val place = placeOf(game.system)
                // The card with the games is out: none of them can go on now, and each keeps its place (PR-GAME-4).
                if (main == null || place == null) { wanted.filter { turns[it.key] == turn[it] }.forEach { setAside(it.key) }; break }
                val begun = comingDown()[game.key]?.takeIf { it.isNotEmpty() }?.let(::File)?.takeIf { it.exists() }
                val goesOn = begun?.parentFile?.takeIf { it == place || it.startsWith(main) }
                // Begun in another folder, before this one was the main one: it begins anew, and no part of it stays there.
                if (begun != null && goesOn == null) begun.deleteRecursively()
                val folder = goesOn ?: place
                // A game of several files is put together out of sight, in a folder of its own.
                val part = File(folder, (if (rom.singleFile) "" else ".") + rom.fileName + ".part")
                try {
                    // It may be here already, under another name (PR-MATCH-1).
                    if (ties.here(rom) is io.github.anakin06labs.pixelrelay.core.Presence.Here) {
                        part.deleteRecursively(); forgetDown(game.key)
                        update(game.key) { it.copy(done = true, doneBytes = it.totalBytes) }
                        got.add(ActivityRows.gameMoved(game.title, deleted = false, bytes = rom.sizeBytes, folder = folder.path) to rom.id)
                        continue
                    }
                    check(io.github.anakin06labs.pixelrelay.core.safeFileName(rom.fileName)) { "the game's file name on the server cannot be used here" }
                    folder.mkdirs()
                    noteDown(game.key, part.path)
                    val had = if (part.isDirectory) part.walkTopDown().filter { it.isFile }.sumOf { it.length() } else part.length()
                    check(folder.usableSpace > rom.sizeBytes - had + 64L * 1024 * 1024) { NO_SPACE }
                    if (!rom.singleFile) {
                        val home = fetchWhole(client, game, folder, part, off)
                        forgetDown(game.key)
                        nowHere(game.key, folder, home, rom)
                        got.add(ActivityRows.gameMoved(game.title, deleted = false, bytes = rom.sizeBytes, folder = folder.path) to rom.id)
                        update(game.key) { it.copy(done = true, doneBytes = it.totalBytes) }
                        continue
                    }
                    client.downloadRom(rom, part) { done -> if (off()) throw RommException(0, "stopped"); if (store.pausedAll) throw Held(); update(game.key) { it.copy(doneBytes = done) } }
                    check(rom.sizeBytes == 0L || part.length() == rom.sizeBytes) { "the file arrived incomplete" }
                    check(ties.arrivedWhole(part, rom)) { "the file that arrived is not the one the server lists" }
                    val target = freeHere(folder, rom.fileName)
                    check(part.renameTo(target)) { "the file could not be put in place" }
                    forgetDown(game.key)
                    nowHere(game.key, folder, target, rom)
                    got.add(ActivityRows.gameMoved(game.title, deleted = false, bytes = rom.sizeBytes, folder = folder.path) to rom.id)
                    update(game.key) { it.copy(done = true, doneBytes = it.totalBytes) }
                } catch (error: Exception) {
                    if (off()) { part.deleteRecursively(); continue }
                    if (error is Held) { setAside(game.key); continue }
                    // Cut off on the way, it stays in the queue and what has come is kept; anything else leaves it.
                    if (error is java.io.IOException && error !is java.io.FileNotFoundException && !neverFits(error)) {
                        update(game.key) { it.copy(error = WAITING, why = why(error)) }
                        Diag.error("download of ${game.title} cut off", error)
                        continue
                    }
                    part.deleteRecursively()
                    forgetDown(game.key)
                    update(game.key) { it.copy(error = if (io.github.anakin06labs.pixelrelay.core.noRoom(error)) NO_ROOM else "Failed", why = why(error)) }
                    keepFailed()
                    engine.activity.add("Could not download ${game.title}: ${why(error)}", engine.about(rom.id)); Diag.error("download of ${game.title}", error)
                }
            }
            if (got.isNotEmpty()) moved(got)
            // A game now on this device may have a save waiting for it on RomM: the library is read, then a pass fetches it.
            // In setup nothing syncs before the player presses Sync (PR-SETUP-3.14).
            if (got.isNotEmpty()) { runCatching { refreshNow() }; if (store.setupDone) engine.sync() }
            finish()
        }
    }

    /**
     * A game the server keeps as a folder (PR-GAME-2): every file of it is fetched into a folder of the game's own
     * name. It is put together out of sight and becomes a game here only once every file has arrived.
     */
    private fun fetchWhole(client: RommClient, game: LibraryGame, folder: File, part: File, off: () -> Boolean): File {
        val rom = game.rom!!
        val files = client.romFiles(rom.id)
        check(files.isNotEmpty()) { "the server lists no files for this game" }
        check(files.all { file -> file.path.split('/').all { io.github.anakin06labs.pixelrelay.core.safeFileName(it) } }) { "one of the game's file names on the server cannot be used here" }
        val home = freeHere(folder, rom.fileName)
        // What came before is gone on with, as far as the server still has it.
        val wanted = files.map { File(part, it.path).path }.toSet()
        part.walkTopDown().filter { it.isFile && it.path !in wanted }.toList().forEach { it.delete() }
        var before = 0L
        for (file in files) {
            val to = File(part, file.path).apply { parentFile.mkdirs() }
            client.downloadRomFile(rom, file, to) { done -> if (off()) throw RommException(0, "stopped"); if (store.pausedAll) throw Held(); update(game.key) { it.copy(doneBytes = before + done) } }
            check(to.length() == file.sizeBytes) { "a file arrived incomplete" }
            check(ties.arrivedWhole(to, rom, file)) { "a file that arrived is not the one the server lists" }
            before += file.sizeBytes
        }
        addPlaylist(game.system, rom, part)
        check(part.renameTo(home)) { "the game could not be put in place" }
        return home
    }

    private fun addPlaylist(system: String, rom: RemoteRom, part: File) {
        // What starts a game of several discs: its playlist. A server that keeps the discs without one is given one here,
        // naming each disc at the top of the folder and nothing else that is there (PR-GAME-1).
        val top = part.listFiles().orEmpty().filter { it.isFile }
        if (Systems.of(system)?.disc == true && top.none { it.extension.equals("m3u", ignoreCase = true) }) {
            val tracks = top.filter { it.extension.lowercase() in io.github.anakin06labs.pixelrelay.core.GameFiles.SHEETS }.flatMap { io.github.anakin06labs.pixelrelay.core.GameFiles.named(it) }.map { it.path }.toSet()
            val starts = top.filter { it.path !in tracks && RomFolders.playable(system, it.name) }.sortedBy { it.name.lowercase() }
            if (starts.size > 1) File(part, rom.nameNoExtension + ".m3u").writeText(starts.joinToString("\n", postfix = "\n") { it.name })
        }
    }

    // ---- games PixelRelay Helper brings (PR-SETUP-3.8) ----

    /** Where a new game of this system goes, from wherever it comes: in the main games folder (PR-GAME-1.4). Null without one, or while its card is out. */
    fun placeOf(system: String): File? = romsRoot?.let { RomFolders.folderFor(it, system) }

    /** It may be here already, under another name (PR-MATCH-1). */
    fun hasAlready(rom: RemoteRom): Boolean = ties.here(rom) is io.github.anakin06labs.pixelrelay.core.Presence.Here

    /** Takes away what a move that was cut off left half written. */
    fun dropPartials() {
        for (root in romsRoots) for (folder in listOf(root) + root.listFiles().orEmpty().filter { it.isDirectory })
            folder.listFiles().orEmpty().filter { it.name.endsWith(GamePackage.PARTIAL) }.forEach { it.deleteRecursively() }
    }

    /**
     * A game that has come whole from the helper: held against the server's list as a download is, put in its place under a
     * name nothing there has, and here from that moment. [md5]: of each file as it came, by its path. False when it is not that game.
     */
    fun takeIn(game: GamePackage.Down, folder: File, part: File, md5: Map<String, String>): Boolean {
        val rom = game.rom
        val whole = runCatching { if (game.parts.isEmpty()) ties.arrivedWhole(part, rom, md5 = md5[""]) else game.parts.all { ties.arrivedWhole(File(part, it.path), rom, it, md5 = md5[it.path]) } }.getOrDefault(false)
        if (!whole) return false
        if (game.parts.isNotEmpty()) addPlaylist(game.system, rom, part)
        val home = freeHere(folder, rom.fileName)
        if (!part.renameTo(home)) return false
        nowHere(game.key, folder, home, rom)
        moved(listOf(ActivityRows.gameMoved(rom.nameNoExtension, deleted = false, bytes = game.bytes, folder = folder.path) to rom.id))
        return true
    }

    private fun finish() {
        refresh()
    }

    /** Lets go of a batch that has ended, so its "done" is not left standing on screen. What failed stays (PR-GAME-4). */
    fun clearFinished() { state.update { now -> if (now.active.isEmpty()) now.copy(transfers = now.transfers.filter { !it.done }) else now } }

    // ---- pictures ----

    private val covers = ConcurrentHashMap<String, ImageBitmap>()
    private val noCover = ConcurrentHashMap.newKeySet<String>()

    /** The cover when it is in memory already: a card that comes up again has it from its first moment. */
    fun coverHere(entry: Entry): ImageBitmap? = covers[entry.key]

    /** Whether the server has a cover for the game that has not been read yet. */
    fun coverToCome(entry: Entry): Boolean = !covers.containsKey(entry.key) && entry.key !in noCover && gameOf(entry)?.rom?.cover != null

    /**
     * A game's cover, the server's. Null when it has none; nothing is shown in its place. No front end's
     * pictures are looked for: none is treated apart from another (PR-GAME-1).
     */
    fun cover(entry: Entry, /** Only what is on this device already: nothing is asked of the server. */ hereOnly: Boolean = false): ImageBitmap? {
        val key = entry.key
        covers[key]?.let { return it }
        if (key in noCover) return null
        // The server's list names no cover for it as yet: nothing was asked, and nothing is kept against one it gets later.
        if (gameOf(entry)?.rom?.cover == null) return null
        if (hereOnly && gameOf(entry)?.rom?.let { File(context.cacheDir, "covers/${it.id}").isFile } != true) return null
        // A server out of reach is not a game without a picture: it is asked for again the next time it is shown.
        val bytes = runCatching { serverCover(entry) }.getOrElse { return null }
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

    companion object {
        /** The device was set up before, and is in setup again since another server was connected there. */
        const val SET_UP_BEFORE = "setUpBefore"
        private const val FAILED_FILE = "transfers-failed.txt"
        /** What a chosen console is kept under, before the folder's path. */
        private const val CONSOLE = "console:"
        /** What an earlier version kept of games on their way up. */
        private val OLD_UPLOAD_FILES = listOf("upload-queue.txt", "upload-picked.txt", "upload-later.txt", "upload-declined.txt", "uploads")

        private fun rememberedFailures(file: File): List<Transfer> = runCatching {
            // A game that did not go up, left by an earlier version, is not said any more: games are not uploaded (PR-GAME-3).
            file.readLines().mapNotNull { row -> row.split('\t').takeIf { it.size == 6 && it[1] == "down" }?.let { (key, _, title, size, error) -> Transfer(key, title, totalBytes = size.toLong(), error = error, why = row.substringAfterLast('\t').ifEmpty { null }) } }
        }.getOrDefault(emptyList())

        /** Shown as an emulator on the home screen: games no chosen emulator plays. */
        const val OTHER = "other"

        /** The "system" of a save whose game could not be placed. */
        const val OTHER_SAVES = "saves"

        private val ALL = Systems.all.map { it.id }.toSet()
    }
}
