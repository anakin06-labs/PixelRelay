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
    val sizeBytes: Long,
    val modifiedMillis: Long,
)

/** How a file stands: enough to tell that it has not been touched, without reading it. */
data class StateStamp(val sizeBytes: Long, val modifiedMillis: Long)

/**
 * A folder of save states, wherever it is. States are large, so a file is read only when it has to be: the
 * folder says how each file stands, and one that stands as it did is left alone.
 */
interface StateFolder {
    /** Every file below the folder, by its path in it. */
    fun files(): Map<String, StateStamp>
    fun read(path: String): ByteArray
    /** Puts a file in place whole, as old as [atMillis] where the folder allows it, and says how it then stands. */
    fun write(path: String, data: ByteArray, atMillis: Long): StateStamp
}

/** A folder the app opens as plain files. */
class PlainStateFolder(private val root: File, private val reading: (File) -> ByteArray = { it.readBytes() }) : StateFolder {
    override fun files(): Map<String, StateStamp> = if (!root.isDirectory) emptyMap()
    else root.walkTopDown().maxDepth(StateScanner.MAX_DEPTH + 1).filter { it.isFile }.associate { it.relativeTo(root).invariantSeparatorsPath to StateStamp(it.length(), it.lastModified()) }
    override fun read(path: String): ByteArray = reading(File(root, path))
    override fun write(path: String, data: ByteArray, atMillis: Long): StateStamp {
        val file = File(root, path)
        SyncRunner.writeSafely(file, data)
        if (atMillis > 0) file.setLastModified(atMillis)
        return StateStamp(file.length(), file.lastModified())
    }
}

/** Finds save states by their names: `Game.state` is slot 0, `Game.state3` slot 3, `Game.state.auto` the automatic one. */
object StateScanner {
    private val NAME = Regex("^(.+)\\.state(\\d{0,2}|\\.auto)$", RegexOption.IGNORE_CASE)
    const val MAX_DEPTH = 3

    /** The game and the slot a file name stands for, or null when the file is not a save state. */
    fun parse(fileName: String): Pair<String, String>? {
        val match = NAME.matchEntire(fileName) ?: return null
        val tail = match.groupValues[2].lowercase()
        return match.groupValues[1] to when (tail) { "" -> "0"; ".auto" -> "auto"; else -> tail.trimStart('0').ifEmpty { "0" } }
    }

    /** The file name a slot of a game has. */
    fun fileName(gameStem: String, slot: String): String = gameStem + when (slot) { "0" -> ".state"; "auto" -> ".state.auto"; else -> ".state$slot" }

    /**
     * The save states among a folder's files. [parse] is given the name a state goes by, which [sentAs] makes of
     * its path: its file name, unless the emulator tells its games apart by folder.
     */
    fun scan(files: Map<String, StateStamp>, parse: (String) -> Pair<String, String>? = ::parse, sentAs: (String) -> String = ::lastPart): List<LocalState> =
        files.entries.sortedBy { it.key }.mapNotNull { (path, stamp) ->
            val folders = path.split('/').dropLast(1)
            if (folders.size > MAX_DEPTH || stamp.sizeBytes <= 0) return@mapNotNull null
            val (stem, slot) = parse(sentAs(path)) ?: return@mapNotNull null
            LocalState(folders.lastOrNull(), stem, slot, path, stamp.sizeBytes, stamp.modifiedMillis)
        }

    fun lastPart(path: String): String = path.substringAfterLast('/')
}

/**
 * How emulators other than RetroArch name their save states (R61): the game a file belongs to, by the same
 * code that emulator's saves go by, and the slot. Each was read off real files an emulator made.
 */
object StateRules {
    private val PPSSPP = Regex("^([A-Za-z]{4}\\d{5})_\\d+\\.\\d+_(\\d+)\\.ppst$")
    private val AZAHAR = Regex("^[0-9A-Fa-f]{8}([0-9A-Fa-f]{8})\\.(\\d{2})\\.cst$")
    private val PCSX2 = Regex("^([A-Za-z]{4}-\\d{5}) \\([0-9A-Fa-f]{8}\\)\\.(\\d{2}|resume)(?:\\.[a-z0-9~_.]+)?\\.p2s$")
    private val DOLPHIN = Regex("^([A-Za-z0-9]{4})[A-Za-z0-9]{2}\\.s(\\d{2})$")
    private val GOPHER64 = Regex("^.*-([0-9A-Fa-f]{64})\\.state(\\d)$")
    private val POKEDAISY = Regex("^([0-9a-f]{8})\\.ss(\\d)$")
    private val MELONDS = Regex("^(.+)\\.ml(\\d)$", RegexOption.IGNORE_CASE)

    /** PPSSPP: `ULUS10025_1.00_0.ppst`, the disc's code, the game's version and the slot. */
    fun ppsspp(fileName: String): Pair<String, String>? = PPSSPP.matchEntire(fileName)?.let { it.groupValues[1].uppercase() to it.groupValues[2] }

    /** Azahar: `00040000000EC300.01.cst`, the title's sixteen-digit number and the slot. Its saves go by the last eight digits. */
    fun azahar(fileName: String): Pair<String, String>? = AZAHAR.matchEntire(fileName)?.let { it.groupValues[1].lowercase() to it.groupValues[2].trimStart('0').ifEmpty { "0" } }

    /**
     * ARMSX2, NetherSX2 and AetherSX2: `SLUS-21242 (D224D348).00.p2s`, the disc's code, the program's checksum and the
     * slot; `resume` is the one made when a game is closed. The copy it keeps of the one before, `.backup`, is not a slot.
     */
    fun pcsx2(fileName: String): Pair<String, String>? = PCSX2.matchEntire(fileName)?.let { it.groupValues[1].uppercase() to if (it.groupValues[2] == "resume") "auto" else slot(it.groupValues[2]) }

    /**
     * Emulators that name their states alike cannot open each other's, and the server keeps one file of a name for a
     * game: there, each one's carry its [line] before the ending. [plain] takes it off again.
     */
    fun marked(fileName: String, line: String): String = fileName.substringBeforeLast('.') + ".$line." + fileName.substringAfterLast('.')
    fun plain(fileName: String, line: String): String = fileName.replace(".$line.", ".")

    private fun slot(digits: String) = digits.trimStart('0').ifEmpty { "0" }

    /** Dolphin: `GAFE01.s00`, the disc's six characters and the slot. Its saves go by the first four. `lastState.sav` is its own way back, not a slot. */
    fun dolphin(fileName: String): Pair<String, String>? = DOLPHIN.matchEntire(fileName)?.let { it.groupValues[1].uppercase() to slot(it.groupValues[2]) }

    /** Gopher64: `NAME-<the game's fingerprint>.state0`: the same fingerprint its saves end with. */
    fun gopher64(fileName: String): Pair<String, String>? = GOPHER64.matchEntire(fileName)?.let { it.groupValues[1].uppercase() to it.groupValues[2] }

    /** PokeDaisy: `4b3d4957/ss0`, a folder for each game, called by its checksum, and the slot. Sent as `4b3d4957.ss0`. What it keeps for its own use beside them stays. */
    fun pokeDaisy(sentName: String): Pair<String, String>? = POKEDAISY.matchEntire(sentName)?.let { it.groupValues[1] to it.groupValues[2] }

    /** melonDS: `Game.ml1`, the game file's own name and the slot. */
    fun melonDs(fileName: String): Pair<String, String>? = MELONDS.matchEntire(fileName)?.let { it.groupValues[1] to it.groupValues[2] }

    private val ALL = listOf(StateScanner::parse, ::ppsspp, ::azahar, ::pcsx2, ::dolphin, ::gopher64, ::pokeDaisy, ::melonDs)

    /** Whether a file is a save state by its name, whichever emulator made it. */
    fun isState(fileName: String): Boolean = ALL.any { it(fileName) != null }
}

/** A save state as the server holds it. The server keeps one per game and file name, and no earlier copies. */
data class RemoteState(
    val id: Long, val romId: Long, val fileName: String, val md5: String?, val updatedAtMillis: Long, val sizeBytes: Long,
    /** The folder it sat in, below the states folder, on the device that sent it. Null when it sat at the top. */
    val folder: String? = null,
    /** The emulator it was filed under. */
    val emulator: String? = null,
) {
    /**
     * What tells this copy from the next one. Mostly the file's own fingerprint; for a state that is an archive the
     * server works out another, and for one it could not read none at all. So it is compared only with what the
     * server said before, and equal to a file here only when the two happen to be the same.
     */
    val mark: String get() = md5 ?: "$updatedAtMillis/$sizeBytes"
}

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
    var localMd5: String? = null, var serverMd5: String? = null,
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
    internal fun settle(key: String, md5: String, server: String, file: StateStamp) { book.states[key] = StateRecord(md5, server, size = file.sizeBytes, modified = file.modifiedMillis); save() }
    /** The file's contents as worked out before, when the file has not been touched since. */
    internal fun known(key: String, file: StateStamp): String? = book.states[key]?.takeIf { it.size == file.sizeBytes && it.modified == file.modifiedMillis }?.localMd5
    /** Notes what the file looks like now that [md5] has been worked out from it. */
    internal fun seen(key: String, md5: String, file: StateStamp) {
        val record = book.states[key]?.takeIf { it.localMd5 == md5 } ?: return
        if (record.size == file.sizeBytes && record.modified == file.modifiedMillis) return
        record.size = file.sizeBytes; record.modified = file.modifiedMillis; save()
    }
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
    /** The name a state goes by on the server, from its path here. */
    private val sentAs: (String) -> String = StateScanner::lastPart,
    /** Whether a state on the server is this emulator's. No emulator opens another's. */
    private val theirsToo: (RemoteState) -> Boolean = { true },
) {
    private val matcher = Matcher(roms, corePlatforms)
    private val romsById = roms.associateBy { it.id }

    private fun key(romId: Long, slot: String) = "rom:$romId|$slot"

    fun run(root: File): List<StateStatus> = run(PlainStateFolder(root, read))

    fun run(folder: StateFolder): List<StateStatus> {
        val files = folder.files()
        val local = StateScanner.scan(files, parse, sentAs)
        val paths = files.keys
        val remote = server.states().filter(theirsToo)
        val statuses = mutableListOf<StateStatus>()
        val seen = mutableSetOf<String>()
        val games = local.associateWith { state ->
            if (romFor != null) romFor.invoke(state)
            else (matcher.match(LocalSave(state.folder, state.gameStem, state.relativePath, File(state.relativePath))) as? MatchResult.Matched)?.rom
        }
        // Two files can stand for one slot of one game: two cores' states of it, or one left under an older name. The
        // server keeps one, so the one made last is the slot's. The other is left as it is.
        val newest = local.filter { games[it] != null }.groupBy { key(games.getValue(it)!!.id, it.slot) }.mapValues { (_, list) -> list.maxBy { it.modifiedMillis } }
        for (state in local) {
            val rom = games[state]
            fun status(outcome: StateOutcome, detail: String, onServer: Boolean) =
                StateStatus(rom?.id, rom?.nameNoExtension ?: state.gameStem, rom?.platform, state.slot, state.relativePath, outcome, detail, state.sizeBytes, state.modifiedMillis, onServer)
            if (rom == null) { statuses += status(StateOutcome.LOCAL_ONLY, "Its game is not on the server.", false); continue }
            val key = key(rom.id, state.slot)
            seen += key
            if (newest.getValue(key) !== state) { statuses += status(StateOutcome.LOCAL_ONLY, "An older state of this slot. Left as it is.", false); continue }
            val theirs = remote.filter { it.romId == rom.id && parse(it.fileName)?.second == state.slot }.maxByOrNull { it.updatedAtMillis }
            statuses += try {
                one(folder, rom, state, key, theirs, ::status).let { said ->
                    // One that arrived was made when it was sent at the latest: the file's time here may be that of its arriving (R124).
                    if (said.outcome == StateOutcome.IN_SYNC && theirs != null && theirs.updatedAtMillis in 1 until said.atMillis) said.copy(atMillis = theirs.updatedAtMillis) else said
                }
            } catch (error: Exception) {
                log("${rom.nameNoExtension}: state ${state.slot} not synced, ${error.message ?: error.javaClass.simpleName}")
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
            // It was here and was deleted here: that one is not brought back. One made since is another state, and is (R60).
            if (ledger.record(key)?.second == theirs.mark || !wanted(rom)) continue
            // A state is put in the folder it sat in on the device that sent it, as a save is: at the top of
            // the states folder when it sat there. Nothing is worked out about which folder the emulator
            // here will read. A folder already here under other capitals is that folder.
            // A folder name that could point anywhere but below the states folder is never used.
            if (theirs.folder != null && !safeFolderName(theirs.folder)) { statuses += status(StateOutcome.WAITING, "It cannot be put in place: the folder it came from has a name that cannot be used here."); continue }
            val sent = theirs.folder
            val into: String? = sent?.let { name -> paths.firstOrNull { '/' in it && it.substringBefore('/').equals(name, ignoreCase = true) }?.substringBefore('/') ?: name }
            val name = nameHere(rom, slot, theirs.fileName) ?: continue
            if (!safeFileName(name)) { statuses += status(StateOutcome.WAITING, "It cannot be put in place: the game's name on the server cannot be used as a file name here."); continue }
            val relative = if (into == null) name else "$into/$name"
            statuses += try {
                if (relative in paths) continue
                if (theirs.sizeBytes > maxBytes) status(StateOutcome.WAITING, "Too large to download.")
                else if (!mayWrite()) status(StateOutcome.WAITING, "Close the emulator and it will arrive.")
                else {
                    val data = fetch(theirs)
                    ledger.settle(key, RommClient.md5(data), theirs.mark, putInPlace(folder, relative, data, theirs))
                    log("${rom.nameNoExtension}: state $slot downloaded")
                    status(StateOutcome.RECEIVED, "Downloaded.", relative)
                }
            } catch (error: Exception) {
                log("${rom.nameNoExtension}: state $slot not synced, ${error.message ?: error.javaClass.simpleName}")
                status(StateOutcome.FAILED, error.message ?: error.javaClass.simpleName)
            }
        }
        return statuses
    }

    private fun one(folder: StateFolder, rom: RemoteRom, state: LocalState, key: String, theirs: RemoteState?, status: (StateOutcome, String, Boolean) -> StateStatus): StateStatus {
        val file = StateStamp(state.sizeBytes, state.modifiedMillis)
        if (file.sizeBytes > maxBytes) return status(StateOutcome.WAITING, "Too large to upload.", theirs != null)
        // One that stands as it was last left has not been touched, however new it is: it may have arrived a moment ago.
        if (clock() - file.modifiedMillis in 0 until quietMillis && ledger.known(key, file) == null) return status(StateOutcome.WAITING, "Still being written.", theirs != null)
        val base = ledger.record(key)
        // A large file, and most passes find it as it was: it is read only when it has been touched, or has to be sent.
        val data by lazy { folder.read(state.relativePath) }
        val mine = ledger.known(key, file) ?: RommClient.md5(data).also { ledger.seen(key, it, file) }
        fun send(): StateStatus {
            val stored = server.upload(rom, sentAs(state.relativePath), data, state.folder)
            ledger.settle(key, mine, stored.mark, file)
            log("${rom.nameNoExtension}: state ${state.slot} uploaded")
            return status(StateOutcome.SENT, "Uploaded.", stored.id > 0)
        }
        fun take(their: RemoteState): StateStatus {
            // Only the core that made a state can open it. Another core's is never put over this one's.
            if (their.folder != null && state.folder != null && !their.folder.equals(state.folder, ignoreCase = true)) return status(StateOutcome.LOCAL_ONLY, "The server's state was made by another core (${their.folder}).", false)
            if (!mayWrite()) return status(StateOutcome.WAITING, "A newer state is on the server. Close the emulator and it will arrive.", true)
            val fetched = fetch(their)
            // The one being replaced is kept, once. When it cannot be, it is not replaced.
            SyncRunner.writeSafely(File(keepDir, key.replace(':', '-').replace('|', '-') + ".previous"), data)
            ledger.settle(key, RommClient.md5(fetched), their.mark, putInPlace(folder, state.relativePath, fetched, their))
            log("${rom.nameNoExtension}: state ${state.slot} downloaded")
            return status(StateOutcome.RECEIVED, "Downloaded.", true)
        }
        if (theirs == null) return if (base?.first == mine && base.second != null) status(StateOutcome.LOCAL_ONLY, "Removed from the server; kept here.", false) else send()
        val theirMd5 = theirs.mark
        if (theirMd5 == mine) { if (base?.first != mine || base.second != mine) ledger.settle(key, mine, mine, file); return status(StateOutcome.IN_SYNC, "Up to date.", true) }
        val localSame = base?.first == mine
        val serverSame = base?.second != null && base.second == theirMd5
        return when {
            localSame && serverSame -> status(StateOutcome.IN_SYNC, "Up to date.", true)
            localSame -> take(theirs)
            serverSame -> send()
            // Both changed, or the two have never met: the newer one wins.
            file.modifiedMillis >= theirs.updatedAtMillis -> send()
            else -> take(theirs)
        }
    }

    /** A state is as old as the server says, not as new as its arrival here. */
    private fun putInPlace(folder: StateFolder, path: String, data: ByteArray, from: RemoteState): StateStamp =
        folder.write(path, data, if (from.updatedAtMillis > 0) minOf(from.updatedAtMillis, clock()) else 0)

    private fun fetch(state: RemoteState): ByteArray {
        val data = server.download(state)
        check(data.isNotEmpty()) { "the server sent nothing" }
        // An archive's fingerprint on the server is not the file's own: it is held to its size instead.
        val archive = data.size > 3 && data[0] == 'P'.code.toByte() && data[1] == 'K'.code.toByte() && data[2] == 3.toByte() && data[3] == 4.toByte()
        check(if (state.md5 == null || archive) state.sizeBytes <= 0 || data.size.toLong() == state.sizeBytes else RommClient.md5(data) == state.md5) { "the state fetched did not match the server's record" }
        return data
    }
}
