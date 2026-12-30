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
) {
    /** As it is asked whose it is: like a save of that emulator. */
    fun asSave() = LocalSave(folder, gameStem, relativePath, File(relativePath))
}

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
    /** How one file stands at this moment. Null when it is not there. */
    fun stamp(path: String): StateStamp? = files()[path]
    /** Puts a file in place whole, as old as [atMillis] where the folder allows it, and says how it then stands. */
    fun write(path: String, data: ByteArray, atMillis: Long): StateStamp
}

/** A folder the app opens as plain files. */
class PlainStateFolder(private val root: File, private val reading: (File) -> ByteArray = { it.readBytes() }) : StateFolder {
    override fun files(): Map<String, StateStamp> = if (!root.isDirectory) emptyMap()
    else root.walkTopDown().maxDepth(StateScanner.MAX_DEPTH + 1).filter { it.isFile }.associate { it.relativeTo(root).invariantSeparatorsPath to StateStamp(it.length(), it.lastModified()) }
    override fun read(path: String): ByteArray = reading(File(root, path))
    override fun stamp(path: String): StateStamp? = File(root, path).takeIf { it.isFile }?.let { StateStamp(it.length(), it.lastModified()) }
    override fun write(path: String, data: ByteArray, atMillis: Long): StateStamp = writeState(File(root, path), data, atMillis)
}

internal fun writeState(file: File, data: ByteArray, atMillis: Long): StateStamp {
    SyncRunner.writeSafely(file, data)
    if (atMillis > 0) file.setLastModified(atMillis)
    return StateStamp(file.length(), file.lastModified())
}

/** Finds save states by their names: `Game.state` is slot 0, `Game.state3` slot 3, `Game.state.auto` the automatic one. */
object StateScanner {
    private val NAME = Regex("^(.+)\\.state(\\d{0,2}|\\.auto)$", RegexOption.IGNORE_CASE)
    const val MAX_DEPTH = SaveScanner.MAX_DEPTH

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
 * How emulators other than RetroArch name their save states (PR-STATE-2): the game a file belongs to, by the same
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
    /** The device that sent it, by its number on the server. Null when the server does not say. */
    val fromDeviceId: String? = null,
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
    /** The emulator whose state it is, for one other than RetroArch (PR-STATE-2). Null for RetroArch's. */
    val source: String? = null,
    /** The game's file on this device, when it is here. */
    val game: String? = null,
    /** What it waits for, where the app goes by that. Null for any other reason, which [detail] has in words. */
    val waits: StateWait? = null,
    /** An older file of a slot of which a newer one is here: the newer one is the slot's, and this one says nothing. */
    val older: Boolean = false,
)

/** What a save state that is not in step waits for. */
enum class StateWait {
    /** A newer one is on the server and comes once the emulator is closed. */
    EMULATOR,
    /** It is still being written. */
    WRITING,
    /** It is larger than what is sent, and never goes. */
    TOO_LARGE,
}

/** A newer state is on the server and comes once the emulator is closed: until then the game is not in step. */
val StateStatus.waitsForEmulator: Boolean get() = outcome == StateOutcome.WAITING && waits == StateWait.EMULATOR
private const val ARRIVES_ON_CLOSE = "Close the emulator and it will arrive."

/** A save state found here, as it is known before anything is compared with the server. [game] is its game's file here. */
fun foundHere(state: LocalState, game: String?) =
    StateStatus(null, state.gameStem, null, state.slot, state.relativePath, StateOutcome.LOCAL_ONLY, "On this device.", state.sizeBytes, state.modifiedMillis, false, game = game)

@Serializable
private data class StateRecord(
    var localMd5: String? = null, var serverMd5: String? = null,
    /** The size and time of the file [localMd5] was worked out from: a file still like that is not read again. */
    var size: Long = -1, var modified: Long = 0,
    /** The signature of the game it was made in, as it was on this device then. */
    var game: String? = null,
    /** Where the file is below the states folder. */
    var path: String? = null,
    /** What the server's file of the game was then, see [RemoteRom.content]. */
    var there: String? = null,
    /** What the slot held before, here or on the server, newest last: one of these found again is an older state, not a new one (PR-STATE-1). */
    var earlier: List<String> = emptyList(),
    /** The states are kept in another folder since: that the file is not in that one says nothing of its having been deleted. */
    var elsewhere: Boolean = false,
    /** RetroArch's: the core that made it. Null when that is not known. */
    var core: String? = null,
    /** Whether it was made here. Null for one of before that was kept. */
    var ours: Boolean? = null,
    /** The name it has on the server. */
    var name: String? = null,
)

/** Whose a state is: the core that made it, whether that was here, and its name on the server. */
internal data class StateLine(val core: String?, val ours: Boolean?, val name: String?)

@Serializable
private data class StateBook(val states: MutableMap<String, StateRecord> = mutableMapOf())

/** What each slot looked like on both sides the last time they were brought into step. */
class StateLedger(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private var book: StateBook = runCatching { json.decodeFromString(StateBook.serializer(), file.readText()) }.getOrDefault(StateBook())

    internal fun record(key: String): Pair<String?, String?>? = book.states[key]?.let { it.localMd5 to it.serverMd5 }
    internal fun settle(key: String, md5: String, server: String, file: StateStamp, path: String, game: String?, there: String, line: StateLine? = null) {
        // Another game's state was in this place. It was written over, not deleted by anyone: with its game it comes back.
        book.states.entries.removeAll { (other, it) -> other != key && it.path == path }
        val was = book.states[key]
        val earlier = ((was?.earlier ?: emptyList()) + listOfNotNull(was?.localMd5, was?.serverMd5)).distinct().filter { it != md5 && it != server }.takeLast(EARLIER_KEPT)
        book.states[key] = StateRecord(md5, server, size = file.sizeBytes, modified = file.modifiedMillis, game = game ?: was?.game, path = path, there = there, earlier = earlier, core = line?.core, ours = line?.ours, name = line?.name); save()
    }
    /**
     * Whether a file that differs from what was last in step is an older state of the slot and not one made since (PR-STATE-1):
     * it is one the slot held before, or it was made before the one that is in step. Where it lies says nothing.
     */
    internal fun olderThanInStep(key: String, md5: String, file: StateStamp): Boolean =
        book.states[key]?.let { md5 in it.earlier || (it.modified > 0 && file.modifiedMillis < it.modified) } == true
    /** The slot this very file was last seen in, untouched since, with the game it was made in. */
    internal fun madeIn(slot: String, path: String, file: StateStamp): List<Pair<String, String?>> = book.states.filter { (key, it) -> key.endsWith("|$slot") && it.path == path && it.size == file.sizeBytes && it.modified == file.modifiedMillis }.map { it.key to it.value.game }
    internal fun line(key: String): StateLine? = book.states[key]?.let { StateLine(it.core, it.ours, it.name) }
    /** Whether the file of a slot is the very one that was last in step. */
    internal fun untouched(key: String, path: String, file: StateStamp): Boolean = book.states[key]?.let { it.path == path && it.size == file.sizeBytes && it.modified == file.modifiedMillis } == true
    /** Notes once which core made the state in step: a second core tried later makes it no unknown one. */
    internal fun madeBy(key: String, core: String) { val record = book.states[key] ?: return; if (record.core == null) { record.core = core; save() } }
    /** Notes the name a state in step has on the server, where a record of before does not say it. */
    internal fun goesBy(key: String, name: String) { val record = book.states[key] ?: return; if (record.name == null) { record.name = name; save() } }
    /** Lets go of what is recorded under numbers of the server that stand for another file now. */
    internal fun letGo(still: (String, String?) -> Boolean) { if (book.states.entries.removeAll { (key, it) -> !still(key, it.there) }) save() }
    internal fun of(key: String, game: String) { val record = book.states[key] ?: return; if (record.game != game) { record.game = game; save() } }
    /** The file's contents as worked out before, when the file has not been touched since. */
    internal fun known(key: String, file: StateStamp): String? = book.states[key]?.takeIf { it.size == file.sizeBytes && it.modified == file.modifiedMillis }?.localMd5
    /** Notes what the file looks like now that [md5] has been worked out from it. */
    internal fun seen(key: String, md5: String, file: StateStamp) {
        val record = book.states[key]?.takeIf { it.localMd5 == md5 } ?: return
        if (record.size == file.sizeBytes && record.modified == file.modifiedMillis) return
        record.size = file.sizeBytes; record.modified = file.modifiedMillis; save()
    }
    /**
     * Notes where the file of a slot in step lies. A record made before that was kept, or for a file that has moved, would leave the
     * state a new one at every look, and its game's file would be read each time.
     */
    internal fun placed(key: String, path: String, file: StateStamp) {
        val record = book.states[key] ?: return
        if (record.path == path && record.size == file.sizeBytes && record.modified == file.modifiedMillis) return
        book.states[key] = record.copy(path = path, size = file.sizeBytes, modified = file.modifiedMillis); save()
    }
    fun forgetServer() { book.states.clear(); save() }
    /** The emulator keeps its states in another folder now. What each slot held stays known, so that an older state found there is told from a new one. */
    fun moved() { if (book.states.isEmpty()) return; book.states.values.forEach { it.elsewhere = true }; save() }
    /** Whether the state the server has in this slot was here and was deleted here. */
    internal fun deletedHere(key: String, mark: String): Boolean = book.states[key]?.let { it.serverMd5 == mark && !it.elsewhere } == true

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
    /** Which game here a state is of, and which of the server's games are here (PR-MATCH-2, PR-MATCH-4): as for that emulator's saves. */
    private val games: GamesHere,
    private val mayWrite: () -> Boolean = { true },
    private val quietMillis: Long = 60_000,
    private val maxBytes: Long = 128L * 1024 * 1024,
    private val clock: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
    /** The same for a save that moved, with the server's number of its game: a name says nothing certain of which game it is. */
    private val moved: (String, Long) -> Unit = { said, _ -> log(said) },
    private val read: (File) -> ByteArray = { it.readBytes() },
    /** The game and the slot a file name stands for, by this emulator's way of naming states. RetroArch's, unless said. */
    private val parse: (String) -> Pair<String, String>? = StateScanner::parse,
    /**
     * The file name a slot has on this device, from the name of the game's file here, the slot, and the name it was sent
     * under. Null when it cannot be told here; the state then stays on the server.
     */
    private val named: (String, String, String) -> String? = { stem, slot, _ -> StateScanner.fileName(stem, slot) },
    /** The name a state goes by on the server, from its path here. */
    private val sentAs: (String) -> String = StateScanner::lastPart,
    /** Whether a state on the server is this emulator's. No emulator opens another's. */
    private val theirsToo: (RemoteState) -> Boolean = { true },
    /** Whether sync is paused at this moment: Pause counts in the middle of a look too, before each state. */
    private val pausedNow: () -> Boolean = { false },
    /** The one game this look is for, by its number on the server (PR-DISKO-1.3): no other game's state is compared, sent or fetched. Null for every game. */
    private val only: Long? = null,
    /** For states kept with the games: where each one's place is. Null for states in a folder of their own. */
    private val places: StatePlaces? = null,
    /** RetroArch's: which core made each state. Null for an emulator without cores. */
    private val cores: StateCores? = null,
) {
    private val romsById = roms.associateBy { it.id }

    private fun key(romId: Long, slot: String) = "rom:$romId|$slot"
    private fun romOf(key: String): Long? = key.removePrefix("rom:").substringBefore('|').toLongOrNull()

    fun run(root: File): List<StateStatus> = run(PlainStateFolder(root, read))

    fun run(folder: StateFolder): List<StateStatus> {
        val files = folder.files()
        val local = StateScanner.scan(files, parse, sentAs)
        val paths = files.keys
        val remote = server.states().filter(theirsToo)
        val statuses = mutableListOf<StateStatus>()
        val seen = mutableSetOf<String>()
        ledger.letGo { key, there -> romOf(key)?.let(romsById::get)?.isStill(there) != false }
        val madeFor = local.associateWith { this.games.fileOf(it.asSave()) }
        // A state that is new or was written since the last look: its game's file is read once more before anything is recorded under it (PR-MATCH-2).
        // Of a game the server lacks nothing is recorded: its file is left alone, or it would be read at every look.
        for ((state, path) in madeFor) if (path != null && ledger.madeIn(state.slot, state.relativePath, StateStamp(state.sizeBytes, state.modifiedMillis)).isEmpty() && this.games.owner(state.asSave()) is Owner.Of) this.games.still(path)
        val owners = local.associateWith { state -> games.owner(state.asSave()).let { if (it is Owner.Of && places?.holds(it.game.path, state.relativePath) == false) Owner.Nobody else it } }
        val signatures = mutableMapOf<Long, String?>()
        val games = local.associateWith { state ->
            val here = (owners.getValue(state) as? Owner.Of)?.also { signatures[it.rom.id] = it.game.signature }
            val signature = here?.game?.signature ?: (owners.getValue(state) as? Owner.Local)?.game?.signature
            // Made in a game whose file has made way for another of the same name, and untouched since: it is still that one's.
            val before = ledger.madeIn(state.slot, state.relativePath, StateStamp(state.sizeBytes, state.modifiedMillis))
            val old = before.firstOrNull { (key, game) -> game != null && signature != null && game != signature && (here == null || key != key(here.rom.id, state.slot)) }
            if (old != null) romsById[romOf(old.first)] else here?.rom ?: if (owners.getValue(state) == Owner.Nobody) before.firstNotNullOfOrNull { romsById[romOf(it.first)] } else null
        }
        // Two files can stand for one slot of one game: two cores' states of it, or one left under an older name. The
        // server keeps one, so the one made last is the slot's. The other is left as it is.
        val newest = local.filter { games[it] != null }.groupBy { key(games.getValue(it)!!.id, it.slot) }.mapValues { (_, list) -> list.maxBy { it.modifiedMillis } }
        for (found in local) {
            val rom = games[found]
            // Kept with its game, only the core's folder says something to another device.
            val state = if (places == null || rom == null) found else found.copy(folder = places.core((owners.getValue(found) as? Owner.Of)?.game?.path, found.relativePath))
            if (only != null && rom?.id != only) continue
            fun status(outcome: StateOutcome, detail: String, onServer: Boolean) =
                StateStatus(rom?.id, rom?.nameNoExtension ?: state.gameStem, rom?.platform, state.slot, state.relativePath, outcome, detail, state.sizeBytes, state.modifiedMillis, onServer, game = madeFor[found])
            // A state whose game is not here is left where it is, and nothing is said of it (PR-MATCH-4).
            if (rom == null && owners.getValue(found) == Owner.Nobody) continue
            // A state of a game that is here and that the server lacks is not looked after, and nothing is said of it (PR-GAME-3).
            if (rom == null && owners.getValue(found) is Owner.Local) continue
            if (rom == null) { statuses += if (owners.getValue(found) is Owner.Unsure) status(StateOutcome.WAITING, "Its game is still to be compared with the server's.", false) else status(StateOutcome.LOCAL_ONLY, if (owners.getValue(found) is Owner.Several) "Several games here have its name." else "Its game is not on the server.", false); continue }
            val key = key(rom.id, state.slot)
            seen += key
            signatures[rom.id]?.let { ledger.of(key, it) }
            if (newest.getValue(key) !== found) { statuses += status(StateOutcome.LOCAL_ONLY, "An older state of this slot. Left as it is.", false).copy(older = true); continue }
            if (pausedNow()) { statuses += status(StateOutcome.WAITING, "Paused.", remote.any { it.romId == rom.id && parse(it.fileName)?.second == state.slot }); continue }
            // Only the core that made a state can open it: each core's is a state of its own, on the server too (PR-STATE-1).
            val core = if (cores == null) state.folder else coreOf(cores, key, state, (owners.getValue(found) as? Owner.Of)?.game?.path ?: madeFor[found])
            val (own, others) = remote.filter { it.romId == rom.id && parse(it.fileName)?.second == state.slot }.partition { if (cores == null) it.folder == null || core == null || it.folder.equals(core, ignoreCase = true) else sameCores(cores, folder, key, state, core, it) }
            // Nothing says which core made it, and the server has one that may be another's: the two stand side by side.
            if (cores != null && core == null && own.isEmpty() && others.isNotEmpty()) { statuses += status(StateOutcome.LOCAL_ONLY, "On this device.", false); continue }
            val theirs = own.maxWithOrNull(newer)
            // The server has one state of a name. Where that is another core's, this one goes beside it with its core in the name.
            val plain = sentAs(state.relativePath)
            val name = if (others.none { it.fileName.equals(plain, ignoreCase = true) }) plain
                else parse(plain)!!.first.let { stem -> "$stem ($core)" + plain.drop(stem.length) }
            statuses += try {
                one(folder, rom, state, key, theirs, name, core, signatures[rom.id], ::status).let { said ->
                    // One that arrived was made when it was sent at the latest: the file's time here may be that of its arriving (PR-SCREEN-2).
                    if (said.outcome == StateOutcome.IN_SYNC && theirs != null && theirs.updatedAtMillis in 1 until said.atMillis) said.copy(atMillis = theirs.updatedAtMillis) else said
                }
            } catch (error: Exception) {
                log("${rom.nameNoExtension}: state ${state.slot} not synced, ${plainly(error)}")
                status(StateOutcome.FAILED, plainly(error) + ".", theirs != null)
            }
        }

        // States the server has for slots that are not on this device.
        for (theirs in remote.groupBy { it.romId to parse(it.fileName)?.second }.mapNotNull { (id, list) -> if (id.second == null) null else list.maxWith(newer) }) {
            val rom = romsById[theirs.romId] ?: continue
            if (only != null && rom.id != only) continue
            val slot = parse(theirs.fileName)!!.second
            val key = key(rom.id, slot)
            if (key in seen || pausedNow()) continue
            fun status(outcome: StateOutcome, detail: String, path: String? = null) =
                StateStatus(rom.id, rom.nameNoExtension, rom.platform, slot, path, outcome, detail, theirs.sizeBytes, theirs.updatedAtMillis, true)
            // It was here and was deleted here: that one is not brought back. One made since is another state, and is (PR-STATE-1).
            if (ledger.deletedHere(key, theirs.mark)) continue
            val here = (this.games.here(rom) as? Where.Here)?.game ?: continue
            // A state is put in the folder it sat in on the device that sent it, as a save is: at the top of
            // the states folder when it sat there. Nothing is worked out about which folder the emulator
            // here will read. A folder already here under other capitals is that folder.
            // A folder name that could point anywhere but below the states folder is never used.
            val sent = if (cores == null) theirs.folder else cores.folderOf(theirs)
            val core = cores?.of(theirs)
            if (listOfNotNull(sent, core).any { !safeFolderName(it) }) { statuses += status(StateOutcome.WAITING, "It cannot be put in place: the folder it came from has a name that cannot be used here."); continue }
            val into: String? = cores?.takeIf { places == null }?.place(here.path, core, paths) ?: if (places != null) places.folder(rom, here, core ?: sent) ?: run {
                statuses += status(StateOutcome.WAITING, "It will arrive after this game is opened once here, which shows where its states go."); continue
            } else sent?.let { name -> paths.firstOrNull { '/' in it && it.substringBefore('/').equals(name, ignoreCase = true) }?.substringBefore('/') ?: name }
            val name = named(here.stem, slot, theirs.fileName) ?: continue
            if (!safeFileName(name)) { statuses += status(StateOutcome.WAITING, "It cannot be put in place: the game's name on the server cannot be used as a file name here."); continue }
            val relative = if (into.isNullOrEmpty()) name else "$into/$name"
            statuses += try {
                if (relative in paths) continue
                if (theirs.sizeBytes > maxBytes) status(StateOutcome.WAITING, "Too large to download.").copy(waits = StateWait.TOO_LARGE)
                else if (!mayWrite()) status(StateOutcome.WAITING, ARRIVES_ON_CLOSE).copy(waits = StateWait.EMULATOR)
                else if (!this.games.still(here.path)) status(StateOutcome.WAITING, CHANGED_GAME)
                else {
                    val data = fetch(theirs)
                    // Made here in the meantime: it is looked at first.
                    if (folder.stamp(relative) != null) status(StateOutcome.WAITING, WRITTEN_SINCE)
                    else {
                    ledger.settle(key, RommClient.md5(data), theirs.mark, putInPlace(folder, relative, data, theirs), relative, here.signature, rom.content, cores?.let { StateLine(core, false, theirs.fileName) })
                    moved("${rom.nameNoExtension}: state $slot downloaded", rom.id)
                    status(StateOutcome.RECEIVED, "Downloaded.", relative)
                    }
                }
            } catch (error: Exception) {
                log("${rom.nameNoExtension}: state $slot not synced, ${plainly(error)}")
                status(StateOutcome.FAILED, plainly(error) + ".")
            }
        }
        // Of a game that is not here nothing is said: what was made before it went has been seen to (PR-MATCH-4).
        val gone = statuses.mapNotNull { it.romId }.distinct().filter { id -> romsById[id]?.let(this.games::here) == Where.NotHere }.toSet()
        return statuses.filter { it.romId !in gone }
    }

    /** The core that made a state here. One that arrived without its core is not taken for one of the core its game is played with here. */
    private fun coreOf(cores: StateCores, key: String, state: LocalState, game: String?): String? {
        val noted = ledger.line(key)?.takeIf { ledger.untouched(key, state.relativePath, StateStamp(state.sizeBytes, state.modifiedMillis)) }
        cores.ofFolder(state.folder, places != null)?.let { if (noted != null) ledger.madeBy(key, it); return it }
        if (noted?.core != null || noted?.ours == false) return noted.core
        return game?.let { cores.madeWith(it, state.gameStem, state.modifiedMillis) }?.also { if (noted != null) ledger.madeBy(key, it) }
    }

    /** Whether a state on the server is of the core that made this one: where that is not known of both, only when it is this very one, or the one it came as. */
    private fun sameCores(cores: StateCores, folder: StateFolder, key: String, state: LocalState, core: String?, theirs: RemoteState): Boolean {
        val line = ledger.line(key)
        val inStep = line != null && ledger.record(key)?.second == theirs.mark
        if (inStep && line?.name == null) ledger.goesBy(key, theirs.fileName)
        val other = line?.core?.takeIf { inStep } ?: cores.of(theirs)
        if (core != null && other != null) return core.equals(other, ignoreCase = true)
        val file = StateStamp(state.sizeBytes, state.modifiedMillis)
        val untouched = ledger.untouched(key, state.relativePath, file)
        return inStep && (untouched || core == null && other == null && line?.ours == true) ||
            // Under one name the server has the states of one core alone: a newer one there goes on from this.
            untouched && line?.name.equals(theirs.fileName, ignoreCase = true) ||
            theirs.sizeBytes == state.sizeBytes && theirs.mark == (ledger.known(key, file) ?: RommClient.md5(folder.read(state.relativePath)))
    }

    private fun one(folder: StateFolder, rom: RemoteRom, state: LocalState, key: String, theirs: RemoteState?, name: String, core: String?, game: String?, status: (StateOutcome, String, Boolean) -> StateStatus): StateStatus {
        val file = StateStamp(state.sizeBytes, state.modifiedMillis)
        if (file.sizeBytes > maxBytes) return status(StateOutcome.WAITING, "Too large to upload.", theirs != null).copy(waits = StateWait.TOO_LARGE)
        // One that stands as it was last left has not been touched, however new it is: it may have arrived a moment ago.
        if (clock() - file.modifiedMillis in 0 until quietMillis && ledger.known(key, file) == null) return status(StateOutcome.WAITING, "Still being written.", theirs != null).copy(waits = StateWait.WRITING)
        val base = ledger.record(key)
        val was = ledger.line(key)
        // A large file, and most passes find it as it was: it is read only when it has been touched, or has to be sent.
        val data by lazy { folder.read(state.relativePath) }
        val mine = ledger.known(key, file) ?: RommClient.md5(data).also { ledger.seen(key, it, file) }
        fun still() = (games.here(rom) as? Where.Here)?.let { games.still(it.game.path) } != false
        fun send(): StateStatus {
            if (!still()) return status(StateOutcome.WAITING, CHANGED_GAME, theirs != null)
            val stored = server.upload(rom, name, data, if (cores == null) state.folder else cores.sent(state.folder, core))
            ledger.settle(key, mine, stored.mark, file, state.relativePath, game, rom.content, cores?.let { StateLine(core, true, name) })
            moved("${rom.nameNoExtension}: state ${state.slot} uploaded", rom.id)
            return status(StateOutcome.SENT, "Uploaded.", stored.id > 0)
        }
        fun take(their: RemoteState): StateStatus {
            if (!mayWrite()) return status(StateOutcome.WAITING, "A newer state is on the server. $ARRIVES_ON_CLOSE", true).copy(waits = StateWait.EMULATOR)
            if (!still()) return status(StateOutcome.WAITING, CHANGED_GAME, true)
            val fetched = fetch(their)
            // The one being replaced is kept, once. When it cannot be, it is not replaced.
            SyncRunner.writeSafely(File(keepDir, key.replace(':', '-').replace('|', '-') + ".previous"), data)
            // Another was made in the slot while this one was fetched: it is looked at first.
            if (folder.stamp(state.relativePath) != file) return status(StateOutcome.WAITING, WRITTEN_SINCE, true)
            ledger.settle(key, RommClient.md5(fetched), their.mark, putInPlace(folder, state.relativePath, fetched, their), state.relativePath, game, rom.content, cores?.let { StateLine(it.of(their) ?: core, false, their.fileName) })
            moved("${rom.nameNoExtension}: state ${state.slot} downloaded", rom.id)
            return status(StateOutcome.RECEIVED, "Downloaded.", true)
        }
        if (theirs == null) return if (base?.first == mine && base.second != null) status(StateOutcome.LOCAL_ONLY, "Removed from the server; kept here.", false) else send()
        val theirMd5 = theirs.mark
        if (theirMd5 == mine) { if (base?.first != mine || base.second != mine) ledger.settle(key, mine, mine, file, state.relativePath, game, rom.content, cores?.let { StateLine(core ?: it.of(theirs), was?.ours, theirs.fileName) }) else ledger.placed(key, state.relativePath, file); return status(StateOutcome.IN_SYNC, "Up to date.", true) }
        val localSame = base?.first == mine
        val serverSame = base?.second != null && base.second == theirMd5
        return when {
            localSame && serverSame -> { ledger.placed(key, state.relativePath, file); status(StateOutcome.IN_SYNC, "Up to date.", true) }
            localSame -> take(theirs)
            // What is here is not what was last in step, and the server still has that. An older state of the slot, found
            // where the emulator was pointed back to or put back by hand, is no change made now: it never goes up over the
            // newer one. The newer one comes here instead, and the older is kept once (PR-STATE-1).
            serverSame -> if (ledger.olderThanInStep(key, mine, file)) take(theirs) else send()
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

private const val WRITTEN_SINCE = "Still being written."
/** How many earlier contents of a slot are remembered, by their fingerprints. */
private const val EARLIER_KEPT = 12
private const val CHANGED_GAME = "The game's file on this device has changed. It is compared with the server's first."

/** Which of two states on the server is the newer one: of two in the same second, the one it took last. */
private val newer = compareBy<RemoteState> { it.updatedAtMillis }.thenBy { it.id }
