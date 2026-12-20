package io.github.anakin06labs.pixelrelay.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** One save state on this device: a snapshot the emulator made of a game at one moment, in one slot. */
data class LocalState(
    /** The folder it sits in below the states folder, when states are sorted into folders. */
    val folder: String?,
    /** The game's name: the file name without the part that says it is a state and which slot. */
    val gameStem: String,
    /** Which slot: "0" to "9", or "auto" for the one the emulator makes by itself when a game is closed. */
    val slot: String,
    val relativePath: String,
    val file: File,
)

/** Finds save states by their names: `Game.state` is slot 0, `Game.state3` slot 3, `Game.state.auto` the automatic one. */
object StateScanner {
    private val NAME = Regex("^(.+)\\.state(\\d{0,2}|\\.auto)$", RegexOption.IGNORE_CASE)
    private const val MAX_DEPTH = 3

    /** The game and the slot a file name stands for, or null when the file is not a save state. */
    fun parse(fileName: String): Pair<String, String>? {
        val match = NAME.matchEntire(fileName) ?: return null
        val tail = match.groupValues[2].lowercase()
        return match.groupValues[1] to when (tail) { "" -> "0"; ".auto" -> "auto"; else -> tail.trimStart('0').ifEmpty { "0" } }
    }

    /** The file name a slot of a game has. */
    fun fileName(gameStem: String, slot: String): String = gameStem + when (slot) { "0" -> ".state"; "auto" -> ".state.auto"; else -> ".state$slot" }

    fun scan(root: File, parse: (String) -> Pair<String, String>? = ::parse): List<LocalState> {
        val found = mutableListOf<LocalState>()
        fun walk(folder: File, folders: List<String>) {
            for (entry in folder.listFiles().orEmpty().sortedBy { it.name }) {
                if (entry.isDirectory) { if (folders.size < MAX_DEPTH) walk(entry, folders + entry.name); continue }
                val (stem, slot) = parse(entry.name) ?: continue
                if (entry.length() > 0) found += LocalState(folders.lastOrNull(), stem, slot, (folders + entry.name).joinToString("/"), entry)
            }
        }
        if (root.isDirectory) walk(root, emptyList())
        return found
    }
}

/**
 * How emulators other than RetroArch name their save states (R61): the game a file belongs to, by the same
 * code that emulator's saves go by, and the slot. Each was read off real files an emulator made.
 */
object StateRules {
    private val PPSSPP = Regex("^([A-Za-z]{4}\\d{5})_\\d+\\.\\d+_(\\d+)\\.ppst$")
    private val AZAHAR = Regex("^[0-9A-Fa-f]{8}([0-9A-Fa-f]{8})\\.(\\d{2})\\.cst$")
    private val MELONDS = Regex("^(.+)\\.ml(\\d)$", RegexOption.IGNORE_CASE)

    /** PPSSPP: `ULUS10025_1.00_0.ppst`, the disc's code, the game's version and the slot. */
    fun ppsspp(fileName: String): Pair<String, String>? = PPSSPP.matchEntire(fileName)?.let { it.groupValues[1].uppercase() to it.groupValues[2] }

    /** Azahar: `00040000000EC300.01.cst`, the title's sixteen-digit number and the slot. Its saves go by the last eight digits. */
    fun azahar(fileName: String): Pair<String, String>? = AZAHAR.matchEntire(fileName)?.let { it.groupValues[1].lowercase() to it.groupValues[2].trimStart('0').ifEmpty { "0" } }

    /** melonDS: `Game.ml1`, the game file's own name and the slot. */
    fun melonDs(fileName: String): Pair<String, String>? = MELONDS.matchEntire(fileName)?.let { it.groupValues[1] to it.groupValues[2] }
}

/** A save state as the server holds it. The server keeps one per game and file name, and no earlier copies. */
data class RemoteState(
    val id: Long, val romId: Long, val fileName: String, val md5: String?, val updatedAtMillis: Long, val sizeBytes: Long,
    /** The folder it sat in, below the states folder, on the device that sent it. Null when it sat at the top. */
    val folder: String? = null,
)

/** The part of the server save-state sync needs. */
interface StateServer {
    fun states(): List<RemoteState>
    fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?): RemoteState
    fun download(state: RemoteState): ByteArray
}

@Serializable
enum class StateOutcome { IN_SYNC, SENT, RECEIVED, WAITING, LOCAL_ONLY, FAILED }

/** How one slot of one game stands after a pass. */
@Serializable
data class StateStatus(
    val romId: Long?, val title: String, val platform: String?, val slot: String,
    /** Path below the states folder, when the state is on this device. */
    val path: String?,
    val outcome: StateOutcome, val detail: String, val sizeBytes: Long, val atMillis: Long,
    val onServer: Boolean,
    /** The emulator whose state it is, for one other than RetroArch (R61). Null for RetroArch's. */
    val source: String? = null,
)

@Serializable
private data class StateRecord(
    var localMd5: String? = null, var serverMd5: String? = null, var gone: Boolean = false,
    /** The size and time of the file [localMd5] was worked out from: a file still like that is not read again. */
    var size: Long = -1, var modified: Long = 0,
)

@Serializable
private data class StateBook(val states: MutableMap<String, StateRecord> = mutableMapOf())

/** What each slot looked like on both sides the last time they were brought into step. */
class StateLedger(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private var book: StateBook = runCatching { json.decodeFromString(StateBook.serializer(), file.readText()) }.getOrDefault(StateBook())

    internal fun record(key: String): Pair<String?, String?>? = book.states[key]?.let { it.localMd5 to it.serverMd5 }
    internal fun gone(key: String): Boolean = book.states[key]?.gone == true
    internal fun settle(key: String, md5: String, file: File) { book.states[key] = StateRecord(md5, md5, size = file.length(), modified = file.lastModified()); save() }
    /** The file's contents as worked out before, when the file has not been touched since. */
    internal fun known(key: String, file: File): String? = book.states[key]?.takeIf { it.size == file.length() && it.modified == file.lastModified() }?.localMd5
    /** Notes what the file looks like now that [md5] has been worked out from it. */
    internal fun seen(key: String, md5: String, file: File) {
        val record = book.states[key]?.takeIf { it.localMd5 == md5 } ?: return
        if (record.size == file.length() && record.modified == file.lastModified()) return
        record.size = file.length(); record.modified = file.lastModified(); save()
    }
    internal fun markGone(key: String) { book.states[key]?.let { it.gone = true; save() } }
    fun forgetServer() { book.states.clear(); save() }

    private fun save() {
        file.parentFile?.mkdirs()
        SyncRunner.writeSafely(file, json.encodeToString(StateBook.serializer(), book).toByteArray())
    }
}

/**
 * Two-way sync for save states.
 *
 * A save state is a checkpoint, not the record of a player's progress, and it is large. So the rules are
 * simpler than for saves, and nothing is ever asked: each slot of each game is its own item; a change on
 * one side goes to the other; when both sides changed, the newer one wins. Whatever is replaced on this
 * device is kept once, beside the ledger, so the last overwrite can be undone by hand.
 *
 * A state deleted on this device is left alone on the server and is not fetched back.
 */
class StateSyncRunner(
    private val ledger: StateLedger,
    roms: List<RemoteRom>,
    private val server: StateServer,
    /** Where the copy a fetch replaces is kept: one per slot. */
    private val keepDir: File,
    private val corePlatforms: Map<String, Set<String>> = Matcher.DEFAULT_CORE_PLATFORMS,
    private val mayWrite: () -> Boolean = { true },
    private val wanted: (RemoteRom) -> Boolean = { true },
    private val quietMillis: Long = 60_000,
    private val maxBytes: Long = 128L * 1024 * 1024,
    private val clock: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
    private val read: (File) -> ByteArray = { it.readBytes() },
    /** The game and the slot a file name stands for, by this emulator's way of naming states. RetroArch's, unless said. */
    private val parse: (String) -> Pair<String, String>? = StateScanner::parse,
    /** The game a state found here belongs to. Null for RetroArch, whose states are named after their games. */
    private val romFor: ((LocalState) -> RemoteRom?)? = null,
    /**
     * The file name a slot of a game has on this device, given the name it was sent under. Null when it
     * cannot be told here; the state then stays on the server.
     */
    private val nameHere: (RemoteRom, String, String) -> String? = { rom, slot, _ -> StateScanner.fileName(rom.nameNoExtension, slot) },
) {
    private val matcher = Matcher(roms, corePlatforms)
    private val romsById = roms.associateBy { it.id }

    private fun key(romId: Long, slot: String) = "rom:$romId|$slot"

    fun run(root: File): List<StateStatus> {
        val local = StateScanner.scan(root, parse)
        val remote = server.states()
        val statuses = mutableListOf<StateStatus>()
        val seen = mutableSetOf<String>()
        // Where each game's states are kept here, and which folders hold states at all: an arriving state goes beside its own.
        val folderOf = mutableMapOf<Long, String?>()

        for (state in local) {
            val asSave = LocalSave(state.folder, state.gameStem, state.relativePath, state.file)
            val rom = if (romFor != null) romFor.invoke(state) else (matcher.match(asSave) as? MatchResult.Matched)?.rom
            fun status(outcome: StateOutcome, detail: String, onServer: Boolean) =
                StateStatus(rom?.id, rom?.nameNoExtension ?: state.gameStem, rom?.platform, state.slot, state.relativePath, outcome, detail, state.file.length(), state.file.lastModified(), onServer)
            if (rom == null) { statuses += status(StateOutcome.LOCAL_ONLY, "Its game is not on the server.", false); continue }
            folderOf.getOrPut(rom.id) { state.folder }
            val key = key(rom.id, state.slot)
            seen += key
            val theirs = remote.filter { it.romId == rom.id && parse(it.fileName)?.second == state.slot }.maxByOrNull { it.updatedAtMillis }
            statuses += try {
                one(rom, state, key, theirs, ::status)
            } catch (error: Exception) {
                log("${rom.nameNoExtension} state ${state.slot}: ${error.message ?: error.javaClass.simpleName}")
                status(StateOutcome.FAILED, error.message ?: error.javaClass.simpleName, theirs != null)
            }
        }

        // States the server has for slots that are not on this device.
        for (theirs in remote.groupBy { it.romId to parse(it.fileName)?.second }.mapNotNull { (id, list) -> if (id.second == null) null else list.maxBy { it.updatedAtMillis } }) {
            val rom = romsById[theirs.romId] ?: continue
            val slot = parse(theirs.fileName)!!.second
            val key = key(rom.id, slot)
            if (key in seen) continue
            fun status(outcome: StateOutcome, detail: String, path: String? = null) =
                StateStatus(rom.id, rom.nameNoExtension, rom.platform, slot, path, outcome, detail, theirs.sizeBytes, theirs.updatedAtMillis, true)
            // It was here and was deleted here: it is not brought back.
            if (ledger.record(key) != null) { ledger.markGone(key); continue }
            if (ledger.gone(key) || !wanted(rom)) continue
            // A state is put in the folder it sat in on the device that sent it, as a save is: at the top of
            // the states folder when it sat there. Nothing is worked out about which folder the emulator
            // here will read. A folder already here under other capitals is that folder.
            // A folder name that could point anywhere but below the states folder is never used.
            if (theirs.folder != null && !safeFolderName(theirs.folder)) { statuses += status(StateOutcome.WAITING, "It cannot be put in place: the folder it came from has a name that cannot be used here."); continue }
            val sent = theirs.folder
            val folder: String? = sent?.let { name -> root.listFiles().orEmpty().firstOrNull { it.isDirectory && it.name.equals(name, ignoreCase = true) }?.name ?: name }
            val name = nameHere(rom, slot, theirs.fileName) ?: continue
            if (!safeFileName(name)) { statuses += status(StateOutcome.WAITING, "It cannot be put in place: the game's name on the server cannot be used as a file name here."); continue }
            val target = if (folder == null) File(root, name) else File(File(root, folder), name)
            val relative = target.relativeTo(root).invariantSeparatorsPath
            statuses += try {
                if (target.exists()) continue
                if (theirs.sizeBytes > maxBytes) status(StateOutcome.WAITING, "Too large to download.")
                else if (!mayWrite()) status(StateOutcome.WAITING, "Close the emulator and it will arrive.")
                else {
                    val data = fetch(theirs)
                    putInPlace(target, data, theirs)
                    ledger.settle(key, RommClient.md5(data), target)
                    log("${rom.nameNoExtension}: state $slot downloaded")
                    status(StateOutcome.RECEIVED, "Downloaded.", relative)
                }
            } catch (error: Exception) {
                log("${rom.nameNoExtension} state $slot: ${error.message ?: error.javaClass.simpleName}")
                status(StateOutcome.FAILED, error.message ?: error.javaClass.simpleName)
            }
        }
        return statuses
    }

    private fun one(rom: RemoteRom, state: LocalState, key: String, theirs: RemoteState?, status: (StateOutcome, String, Boolean) -> StateStatus): StateStatus {
        val file = state.file
        if (file.length() > maxBytes) return status(StateOutcome.WAITING, "Too large to upload.", theirs != null)
        if (clock() - file.lastModified() in 0 until quietMillis) return status(StateOutcome.WAITING, "Still being written.", theirs != null)
        val base = ledger.record(key)
        // A large file, and most passes find it as it was: it is read only when it has been touched, or has to be sent.
        val data by lazy { read(file) }
        val mine = ledger.known(key, file) ?: RommClient.md5(data).also { ledger.seen(key, it, file) }
        fun send(): StateStatus {
            val stored = server.upload(rom, file.name, data, state.folder)
            ledger.settle(key, mine, file)
            log("${rom.nameNoExtension}: state ${state.slot} uploaded")
            return status(StateOutcome.SENT, "Uploaded.", stored.id > 0)
        }
        fun take(their: RemoteState): StateStatus {
            if (!mayWrite()) return status(StateOutcome.WAITING, "A newer state is on the server. Close the emulator and it will arrive.", true)
            val fetched = fetch(their)
            // The one being replaced is kept, once.
            runCatching { SyncRunner.writeSafely(File(keepDir, key.replace(':', '-').replace('|', '-') + ".previous"), data) }
            putInPlace(file, fetched, their)
            ledger.settle(key, RommClient.md5(fetched), file)
            log("${rom.nameNoExtension}: state ${state.slot} downloaded")
            return status(StateOutcome.RECEIVED, "Downloaded.", true)
        }
        if (theirs == null) return if (base?.first == mine && base.second != null) status(StateOutcome.IN_SYNC, "Removed from the server; kept here.", false) else send()
        val theirMd5 = theirs.md5
        if (theirMd5 == mine) { if (base?.first != mine || base.second != mine) ledger.settle(key, mine, file); return status(StateOutcome.IN_SYNC, "Up to date.", true) }
        val localSame = base?.first == mine
        val serverSame = base?.second != null && base.second == theirMd5
        return when {
            localSame && !serverSame -> take(theirs)
            serverSame && !localSame -> send()
            // Both changed, or the two have never met: the newer one wins.
            file.lastModified() >= theirs.updatedAtMillis -> send()
            else -> take(theirs)
        }
    }

    /** A state is as old as the server says, not as new as its arrival here. */
    private fun putInPlace(file: File, data: ByteArray, from: RemoteState) {
        SyncRunner.writeSafely(file, data)
        if (from.updatedAtMillis > 0) file.setLastModified(minOf(from.updatedAtMillis, clock()))
    }

    private fun fetch(state: RemoteState): ByteArray {
        val data = server.download(state)
        check(data.isNotEmpty()) { "the server sent nothing" }
        check(state.md5 == null || RommClient.md5(data) == state.md5) { "the state fetched did not match the server's record" }
        return data
    }
}
