package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Where one game's save stands after a sync pass. */
enum class GameState {
    /** This device and the server hold the same save. */
    IN_SYNC,
    /** This device's newer save was sent to the server on this pass. */
    SENT,
    /** The server's newer save was written to this device on this pass. */
    RECEIVED,
    /** The file is still being written; it will be looked at again. */
    WRITING,
    /** A newer save is on the server, but the emulator is open, so it cannot be written yet. */
    WAITING_FOR_EMULATOR,
    /** A change recorded on the device that has not reached the server yet. */
    WAITING_FOR_SERVER,
    /** The change looks like a restart or a damaged save. Nothing is sent until the user decides. */
    HELD,
    /** This device and the server both changed the save. The user picks one; both are kept. */
    CONFLICT,
    /** The save is no longer on the device although its folder is. The user says what that means. */
    GONE,
    /** The user chose to keep this game's save off this device. */
    LEFT_OFF,
    /** Sync is paused for this emulator on this device. Changes are still recorded. */
    PAUSED,
    /** No save yet: the game has been opened but never saved in. */
    EMPTY,
    /** The server has no game with this name, so there is nowhere to send the save. */
    NO_GAME,
    /** A second save file for a game that is already being followed. */
    OTHER_COPY,
    /** Something went wrong; the detail says what. It is tried again on the next pass. */
    FAILED,
}

/** One game's save as the user should see it. */
@kotlinx.serialization.Serializable
data class GameStatus(
    /** The ledger's key for the save, or the file's path when it belongs to no game on the server. */
    val key: String,
    val title: String,
    /** The server's folder name for the system, when the game is known. */
    val platform: String?,
    /** Where the save is, below the saves folder. Null when it is not on the device. */
    val path: String?,
    val state: GameState,
    /** One plain sentence saying what happened or what is needed. */
    val detail: String,
    /** The emulator the save is kept by, when that is one outside RetroArch and the memory-card emulators. */
    val source: String? = null,
) {
    val needsUser: Boolean get() = state == GameState.HELD || state == GameState.CONFLICT || state == GameState.GONE
}

/** The part of the server a sync pass needs. */
interface SaveServer {
    /** The server's current save for each game, by ROM id. */
    fun currentSaves(): Map<Long, RemoteSave>

    fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult

    fun download(save: RemoteSave): ByteArray

    /** Removes every version of a game's save from the server. */
    fun deleteAll(romId: Long)

    /**
     * Asks the server to keep this copy outside its limited history. A save sent again (a restore) is a
     * second copy of something the server already has; left to count, it would push a real earlier
     * version out. The server offers no way to remove a copy, only to set one aside like this.
     */
    fun pin(romId: Long, saveId: Long) {}

    /**
     * Tells the server this device already holds [save], byte for byte, without having fetched it. The
     * server only lets a device replace a save it knows the device has seen; a device that arrived with
     * the same save would otherwise be refused every change it makes afterwards.
     */
    fun holds(save: RemoteSave) {}

    /**
     * The folder [save] sat in, below the saves folder, on the device that sent it. Null when it sat at
     * the top, or when the server cannot say. Asked only for a save that has no place on this device yet.
     */
    fun folderOf(save: RemoteSave): String? = null
}

/**
 * One sync pass over a saves folder, in both directions.
 *
 * For each game three things are compared: the save on this device, the save on
 * the server, and what the two last agreed on. From that:
 * - only the device changed: the save is sent;
 * - only the server changed: the save is fetched and written here, with the
 *   device's version kept in history first;
 * - both changed: a conflict, and nothing is touched until the user picks;
 * - the device's change looks like a restart, a wipe or a step backwards: held.
 *
 * Nothing here asks before a clean send or fetch. Which save is newer is never
 * decided by file times.
 */
class SyncRunner(
    private val ledger: BackupLedger,
    private val roms: List<RemoteRom>,
    private val server: SaveServer,
    private val settings: SuspicionSettings = SuspicionSettings(),
    private val corePlatforms: Map<String, Set<String>> = Matcher.DEFAULT_CORE_PLATFORMS,
    /** False while the emulator that owns [File] may still have the save open; writing then would be undone. */
    private val mayWrite: (File) -> Boolean = { true },
    private val log: (String) -> Unit = {},
    /** The name a device gave itself, by its id on the server, for saying where a save came from. */
    private val deviceName: (String) -> String? = { null },
    /**
     * Whether a save should be brought to this device for a game that has never been saved in here.
     * A save for a game whose file is not on this device cannot be used here, so it is left on the server
     * until the game is. With nothing to go by, every save is wanted.
     */
    private val wanted: (RemoteRom) -> Boolean = { true },
    /**
     * How the emulator lays out its saves folder, as its own settings say, for when the folder is still
     * empty and the layout cannot be seen. Null when its settings could not be read.
     */
    private val emptyLayout: SaveLayout? = null,
    /**
     * The name of the game's own file on this device, without its ending. An emulator looks for a save
     * under that name, which may differ from the server's name for the game in capitals or spacing.
     * Null when the game's file is not known here; the server's name is used then.
     */
    private val nameHere: (RemoteRom) -> String? = { null },
    /**
     * What every record of this runner's saves is filed under, before the game's number. One emulator's
     * saves are never mixed with another's: the same game played in two emulators has two saves, in two
     * formats, and each emulator's pass sees and touches only its own records.
     */
    private val keyPrefix: String = "rom:",
    /**
     * The one folder of saves this runner looks after, below the saves folder: "" for the files at its
     * top, "mGBA" or "gba/mGBA" for a folder in it. A save is a game and the folder it sits in, so each
     * folder is a line of saves of its own: it has its own records here and its own history on the
     * server, and a save in it is only ever sent from, and put back into, that same folder. Nothing is
     * worked out about which folder an emulator will use; where a save is, is where it is.
     *
     * Null for an emulator that keeps a tree of its own, looked at whole.
     */
    private val line: String? = null,
) {
    private val keySuffix = if (line.isNullOrEmpty()) "" else "@$line"
    private val lineFolders = line.orEmpty().split('/').filter { it.isNotEmpty() }
    private fun lineRoot(savesRoot: File) = if (line.isNullOrEmpty()) savesRoot else File(savesRoot, line)

    private val matcher = Matcher(roms, corePlatforms)
    private val romsById = roms.associateBy { it.id }
    private fun relaxed(name: String) = name.lowercase().filter { it.isLetterOrDigit() }
    private val nameCount = roms.groupingBy { relaxed(it.nameNoExtension) }.eachCount()

    @Volatile private var planning = false

    /**
     * What a pass would do, without sending, fetching or writing anything: SENT and RECEIVED in the
     * result mean "would be sent" and "would be fetched". Shown to the user before the first sync.
     */
    fun plan(savesRoot: File): List<GameStatus> {
        planning = true
        try {
            return run(savesRoot)
        } finally {
            planning = false
        }
    }

    /**
     * @param paused record changes on the device but send and fetch nothing.
     * @throws SavesFolderUnavailable when the folder is missing, or holds no saves although it did before.
     */
    fun run(savesRoot: File, paused: Boolean = false): List<GameStatus> {
        val scan = if (line == null) SaveScanner.scan(savesRoot) else {
            // Only the files in this one folder, each known by its path below the saves folder. A folder that
            // is not there holds none: whoever runs the lines has already seen that the saves folder itself is.
            val found = SaveScanner.scan(lineRoot(savesRoot), depth = 0)
            ScanResult(
                if (found.saves.isEmpty()) SaveLayout.EMPTY else SaveLayout.FLAT,
                found.saves.map { it.copy(folder = lineFolders.lastOrNull(), relativePath = (lineFolders + it.file.name).joinToString("/"), folders = lineFolders) },
                found.skipped,
            )
        }
        if (scan.rootMissing) throw SavesFolderUnavailable("the saves folder cannot be found: ${savesRoot.path}")
        // "It held saves before" is judged by this runner's own records: another emulator's saves say nothing about this folder.
        val heldBefore = if (line != null) false else if (keyPrefix == "rom:") ledger.hasRecords() else ledger.records().any { (key, record) -> key.startsWith(keyPrefix) && record.sourcePath != null && !record.leftOff }
        if (scan.saves.isEmpty() && heldBefore) {
            throw SavesFolderUnavailable("the saves folder has no saves in it any more: ${savesRoot.path}")
        }
        // Null means the server could not be reached; changes are then recorded and sent later.
        val remote: Map<Long, RemoteSave>? = if (paused) null else runCatching { server.currentSaves() }
            .onFailure { log("The server could not be reached: ${it.message}") }.getOrNull()

        val matches = scan.saves.associateWith(matcher::match)
        val copies = matches.entries
            .mapNotNull { (save, match) -> (match as? MatchResult.Matched)?.let { it.rom.id to save } }
            .groupBy({ it.first }, { it.second })
        val statuses = mutableListOf<GameStatus>()
        val seenRoms = mutableSetOf<Long>()

        for (save in scan.saves) {
            when (val match = matches.getValue(save)) {
                is MatchResult.Ambiguous -> {
                    keepHere(save)
                    statuses += GameStatus(looseKey(save), save.stem, null, save.relativePath, GameState.NO_GAME, match.reason)
                }
                is MatchResult.Unmatched -> {
                    keepHere(save)
                    statuses += GameStatus(looseKey(save), save.stem, null, save.relativePath, GameState.NO_GAME, match.reason)
                }
                is MatchResult.Matched -> {
                    val rom = match.rom
                    val followed = followedCopy(rom, copies.getValue(rom.id))
                    if (followed != save) {
                        val why = if (followed == null) "Several saves on this device are for this game. Open the game once so the one in use can be told apart."
                        else "The save being synced for this game is ${followed.relativePath}."
                        statuses += GameStatus(looseKey(save), rom.nameNoExtension, rom.platform, save.relativePath, GameState.OTHER_COPY, why)
                    } else {
                        seenRoms += rom.id
                        statuses += safely(rom, save.relativePath) { present(rom, save, remote, paused) }
                    }
                }
            }
        }

        // Saves this device used to have, in a folder that is still there.
        for ((key, record) in ledger.records()) {
            val rom = romOf(key) ?: continue
            if (rom.id in seenRoms || record.sourcePath == null || record.isCard) continue
            // Nothing is agreed with this server for the game yet (a new server, or a new folder): a save
            // on the server is handled as one arriving, below.
            if (record.uploadedHash == null && record.syncedMd5 == null && !record.leftOff && remote?.containsKey(rom.id) == true) continue
            seenRoms += rom.id
            statuses += safely(rom, null) { missing(rom, key, record) }
        }

        // Saves the server has for games this device has never saved in.
        if (remote != null) {
            for ((romId, save) in remote) {
                val rom = romsById[romId] ?: continue
                if (romId in seenRoms) continue
                val arrived = try {
                    arriving(rom, save, savesRoot, scan)
                } catch (error: Exception) {
                    log("${rom.nameNoExtension}: ${error.message ?: error.javaClass.simpleName}")
                    GameStatus(keyOf(rom), rom.nameNoExtension, rom.platform, null, GameState.FAILED, error.message ?: error.javaClass.simpleName)
                }
                if (arrived != null) statuses += arrived
            }
        }
        return statuses
    }

    /**
     * A save with no game on the server has nowhere to be sent, but it is still looked after: each
     * version of it is kept on this device, under its path. When its game turns up on the server the
     * history is carried over to the game, see [BackupLedger.adopt].
     */
    private fun keepHere(save: LocalSave) {
        if (planning) return
        val loose = looseKey(save)
        // A record an earlier build filed under the bare name is taken over by the first emulator to meet it.
        if (loose != save.relativePath && ledger.record(loose) == null && ledger.record(save.relativePath) != null) ledger.adopt(save.relativePath, loose)
        val known = ledger.record(loose) != null
        runCatching { ledger.capture(loose, save.file, save.relativePath, save.stem) }
            .onSuccess { captured ->
                // Too fresh to read safely: it is looked at again on the next pass.
                if (captured == null) stillWriting = true
                // A save that was being followed has changed. One met for the first time is only being taken stock of.
                else if (captured.isNew && known) {
                    keptOnly += save.stem
                    log("${save.stem}: kept on this device. Its game is not on the server, so it is not sent.")
                }
            }
            .onFailure { log("${save.stem}: could not be kept on this device (${it.message ?: it.javaClass.simpleName})") }
    }

    /** Saves that changed on this pass and were kept on this device only, because their game is not on the server. */
    val keptOnly = mutableListOf<String>()

    /** True when a save was written too recently to be read on this pass. */
    @Volatile var stillWriting = false
        private set

    // ---- one game, save present on the device ----

    private fun present(rom: RemoteRom, save: LocalSave, remote: Map<Long, RemoteSave>?, paused: Boolean): GameStatus {
        val key = keyOf(rom)
        if (!planning) { ledger.adopt(looseKey(save), key); if (keyPrefix != "rom:") ledger.adopt(save.relativePath, key) }
        fun status(state: GameState, detail: String) = GameStatus(key, rom.nameNoExtension, rom.platform, save.relativePath, state, detail)

        val captured = ledger.capture(key, save.file, save.relativePath, rom.nameNoExtension)
            ?: return status(GameState.WRITING, "The save is still being written.")
        val record = ledger.record(key)!!
        if (record.goneSinceMillis != null && !planning) ledger.edit(key) { it.goneSinceMillis = null }
        if (record.leftOff) return status(GameState.LEFT_OFF, "You chose to keep this game's save off this device.")

        val localMd5 = RommClient.md5(captured.data)
        val baseline = baselineMd5(key, record)
        val server = remote?.get(rom.id)

        record.conflict?.let { open ->
            if (open.localHash == captured.hash && (remote == null || server?.md5 == open.serverMd5)) {
                return status(GameState.CONFLICT, open.reason)
            }
            if (!planning) ledger.edit(key) { it.conflict = null } // one side moved again; judge afresh
        }
        // A held or set-aside version only stands while the server has not moved on. Once it has, the
        // two sides are compared again below, so a newer save from another device is never missed.
        val serverMoved = server != null && baseline != null && server.md5 != baseline
        if (!serverMoved) {
            if (record.held?.hash == captured.hash) return status(GameState.HELD, "Held because ${record.held!!.reasons.joinToString("; ")}.")
            if (captured.hash in record.declined) return status(GameState.IN_SYNC, "You kept the earlier backup; this version stays on this device only.")
        }

        val blank = Suspicion.hasNoData(captured.data)
        if (paused) return status(GameState.PAUSED, if (localMd5 == baseline) "Paused. Nothing has changed." else "Paused. A change is recorded and waiting.")
        if (remote == null) {
            return if (localMd5 == baseline) status(GameState.IN_SYNC, "Up to date when the server was last reached.")
            else if (blank && baseline == null) status(GameState.EMPTY, "No save yet.")
            else status(GameState.WAITING_FOR_SERVER, "Recorded on this device. It will be sent when the server is reachable.")
        }

        if (server == null) {
            if (blank) return status(GameState.EMPTY, "No save yet.")
            // With nothing on the server there is nothing a send could replace, so nothing to hold.
            return send(rom, save, key, captured, overwrite = false, ::status)
        }
        if (localMd5 == server.md5) {
            if (!planning && (record.syncedMd5 != server.md5 || record.uploadedHash != captured.hash)) {
                settle(key, captured.hash, server.md5)
                // Matched without fetching: the server is told, so it knows this device is up to date.
                runCatching { this.server.holds(server) }.onFailure { log("${rom.nameNoExtension}: the server could not be told this device already has its save (${it.message ?: it.javaClass.simpleName})") }
            }
            return status(GameState.IN_SYNC, "Up to date.")
        }
        if (blank && baseline == null) return fetch(rom, save.file, key, server, ::status) // an empty file is not progress
        if (baseline == null) {
            return conflict(key, captured.hash, server, "This device and the server each have a save for this game, and they differ. " + sides(captured.data, server), ::status)
        }
        if (localMd5 == baseline) return fetch(rom, save.file, key, server, ::status)
        if (server.md5 == baseline) {
            // Only this device changed. Is it progress?
            // A version waiting to be sent was already judged, or was put back by the user: not judged again.
            val chosen = captured.hash == record.pending
            val reasons = when {
                chosen -> emptyList()
                captured.hash in record.uploadedHashes -> listOf("the save went back to an earlier version that was already backed up")
                record.uploadedHash == null -> emptyList()
                else -> Suspicion.reasons(ledger.readVersion(key, record.uploadedHash!!), captured.data, settings)
            }
            // A save fetched moments ago, then a change that is closer to what the fetch replaced than to
            // what it put in place: the game was still open and has saved its old progress over the new.
            val replaced = record.replacedHash
            if (!chosen && reasons.isEmpty() && replaced != null && record.uploadedHash != null) {
                val old = runCatching { ledger.readVersion(key, replaced) }.getOrNull()
                val fetched = runCatching { ledger.readVersion(key, record.uploadedHash!!) }.getOrNull()
                // Only when it is plainly closer to the old one. A save that is as far from both says nothing
                // either way (a game that rewrites its whole save every time is always as far from both), and
                // is ordinary progress made after the fetch.
                if (old != null && fetched != null && Suspicion.rewritten(old, captured.data).first < Suspicion.rewritten(fetched, captured.data).first) {
                    return conflict(key, captured.hash, server, "A newer save arrived while this game was still open here, and the game has now saved over it. " + sides(captured.data, server), ::status)
                }
            }
            if (reasons.isNotEmpty()) {
                if (planning) return status(GameState.HELD, "Held because ${reasons.joinToString("; ")}.")
                ledger.edit(key) { it.held = HeldChange(captured.hash, reasons, System.currentTimeMillis()) }
                log("${rom.nameNoExtension}: held, ${reasons.joinToString("; ")}")
                return status(GameState.HELD, "Held because ${reasons.joinToString("; ")}.")
            }
            return send(rom, save, key, captured, overwrite = false, ::status)
        }
        return conflict(key, captured.hash, server, "This device and another device both changed this save since they last matched. " + sides(captured.data, server), ::status)
    }

    /** Both sides of a conflict in a line, so the user has something to choose by. */
    private fun sides(mine: ByteArray, server: RemoteSave): String {
        val from = server.fromDeviceId?.let(deviceName) ?: "another device"
        val at = server.updatedAt.take(16).replace('T', ' ')
        return "Here: ${mine.size} bytes. On the server: ${server.sizeBytes} bytes, from $from" + (if (at.isNotBlank()) ", sent $at UTC." else ".")
    }

    // ---- one game, save no longer on the device ----

    private fun missing(rom: RemoteRom, key: String, record: SaveRecord): GameStatus {
        fun status(state: GameState, detail: String) = GameStatus(key, rom.nameNoExtension, rom.platform, null, state, detail)
        if (record.leftOff) return status(GameState.LEFT_OFF, "You chose to keep this game's save off this device.")
        if (record.uploadedHash == null && record.syncedMd5 == null) return status(GameState.EMPTY, "No save yet.")
        if (record.goneSinceMillis == null && !planning) {
            ledger.edit(key) { it.goneSinceMillis = System.currentTimeMillis() }
            log("${rom.nameNoExtension}: the save is no longer on this device")
        }
        return status(GameState.GONE, "This game's save is no longer on this device. The copy on the server has not been touched.")
    }

    // ---- one game, save on the server but never on this device ----

    private fun arriving(rom: RemoteRom, server: RemoteSave, savesRoot: File, scan: ScanResult): GameStatus? {
        val key = keyOf(rom)
        fun status(state: GameState, detail: String, path: String? = null) =
            GameStatus(key, rom.nameNoExtension, rom.platform, path, state, detail)
        // Only when there is exactly one game of this name: with two, a file's owner cannot be told.
        if (ledger.record(key)?.leftOff == true) return status(GameState.LEFT_OFF, "You chose to keep this game's save off this device.")
        if (nameCount[relaxed(rom.nameNoExtension)] != 1) return null
        // The game is not on this device: its save waits on the server until it is.
        if (!wanted(rom)) return null
        val target = (if (line != null) File(lineRoot(savesRoot), nameFor(rom, SaveScanner.extensionOf(server.fileName))) else placeFor(rom, server, savesRoot, scan, SaveScanner.extensionOf(server.fileName)))
            ?: return status(GameState.WAITING_FOR_EMULATOR, "A save is on the server. It will arrive after this game is opened once here, which shows where its saves go.")
        // A file already sits where this save would go and was not recognised as this game's. Never write over it.
        if (target.exists()) return null
        val relative = target.relativeTo(savesRoot).invariantSeparatorsPath
        if (planning) return status(GameState.RECEIVED, "A save from another device will be put here.", relative)
        val result = fetch(rom, target, key, server) { state, detail -> status(state, detail, relative) }
        // Where it went is recorded only once it is there, so a fetch that could not happen is tried again.
        if (result.state == GameState.RECEIVED) ledger.edit(key) { it.sourcePath = relative; it.title = rom.nameNoExtension }
        return result
    }

    /**
     * Where a game's save goes on this device. A save comes down where it went up: in the folder it sat
     * in on the device that sent it, below this device's own saves folder, made here if it is not there
     * yet. The one thing that outranks that is this device's own answer: a saves folder kept flat takes
     * the save at its top, and a single folder already here for the game's system is the one used.
     * Null only when neither this device nor the server says where: nothing is put somewhere by guessing.
     */
    private fun placeFor(rom: RemoteRom, server: RemoteSave, savesRoot: File, scan: ScanResult, ending: String): File? {
        // Named as this device's game file is, when that is the server's name under other capitals or spacing:
        // a save is told to be a game's by its name, so one named anything else would not be known again.
        val name = nameFor(rom, ending)
        val layout = scan.layout.takeIf { it != SaveLayout.EMPTY } ?: emptyLayout
        if (layout == SaveLayout.FLAT) return File(savesRoot, name)
        // The folders RetroArch has made here, whether or not a save is in them yet: it makes a core's folder
        // the first time that core runs a game, and many games never write a save of their own.
        val here = (scan.saves.mapNotNull { it.folders.singleOrNull() } + savesRoot.listFiles().orEmpty().filter { it.isDirectory }.map { it.name }).distinct()
            .filter { Systems.canon(rom.platform) in Matcher.platformsOf(it, corePlatforms).orEmpty().map(Systems::canon) }
        if (layout == SaveLayout.BY_CORE && here.size == 1) return File(File(savesRoot, here.single()), name)
        // This device has not shown where, or shows more than one place: the save says where it was.
        val sent = runCatching { this.server.folderOf(server) }.getOrNull()?.takeIf(::safeFolder) ?: return null
        // One of this device's own folders under another spelling of the same name is that folder.
        val folder = savesRoot.listFiles().orEmpty().firstOrNull { it.isDirectory && it.name.equals(sent, ignoreCase = true) }?.name ?: sent
        return File(File(savesRoot, folder), name)
    }

    private fun safeFolder(name: String): Boolean = safeFolderName(name)

    /** The file name a game's save has on this device. */
    private fun nameFor(rom: RemoteRom, ending: String): String =
        (nameHere(rom)?.takeIf { relaxed(it) == relaxed(rom.nameNoExtension) } ?: rom.nameNoExtension) + ending

    // ---- actions ----

    private fun send(
        rom: RemoteRom, save: LocalSave, key: String, captured: Captured, overwrite: Boolean,
        status: (GameState, String) -> GameStatus,
    ): GameStatus = sendOnce(rom, save, key, captured, overwrite, again = false, status)

    private fun sendOnce(
        rom: RemoteRom, save: LocalSave, key: String, captured: Captured, overwrite: Boolean, again: Boolean,
        status: (GameState, String) -> GameStatus,
    ): GameStatus {
        if (planning) return status(GameState.SENT, "Will be sent to the server.")
        // Content the server was sent before, sent again: this upload is a second copy of it.
        val sentBefore = captured.hash in ledger.record(key)?.uploadedHashes.orEmpty()
        ledger.edit(key) { it.pending = captured.hash }
        return when (val result = server.upload(rom, save.file.name, captured.data, save.folders.lastOrNull(), overwrite)) {
            is UploadResult.Stored -> {
                settle(key, captured.hash, RommClient.md5(captured.data))
                if (sentBefore) runCatching { server.pin(rom.id, result.saveId) }
                    .onFailure { log("${rom.nameNoExtension}: the copy sent again could not be set aside on the server, so it takes a place in the history there (${it.message ?: it.javaClass.simpleName})") }
                ledger.edit(key) { it.replacedHash = null }
                log("${rom.nameNoExtension}: sent to the server")
                status(GameState.SENT, "Sent to the server.")
            }
            is UploadResult.Conflict -> {
                // Refused although the server's save is the one this device last agreed on: the server has no
                // note that this device holds it. It is told, and the send is tried once more.
                val current = if (again) null else runCatching { server.currentSaves()[rom.id] }.getOrNull()
                val agreed = ledger.record(key)?.syncedMd5
                if (current != null && agreed != null && current.md5 == agreed && runCatching { server.holds(current) }.isSuccess) {
                    return sendOnce(rom, save, key, captured, overwrite, again = true, status)
                }
                status(GameState.WAITING_FOR_SERVER, "The server's save changed while this one was being sent. It will be looked at again on the next pass.")
            }
        }
    }

    private fun fetch(rom: RemoteRom, target: File, key: String, server: RemoteSave, status: (GameState, String) -> GameStatus): GameStatus {
        if (planning) return status(GameState.RECEIVED, "A newer save on the server will replace the one here. The one here is kept first.")
        if (!mayWrite(target)) {
            return status(GameState.WAITING_FOR_EMULATOR, "A newer save is on the server. Close the emulator and it will be put in place.")
        }
        val data = this.server.download(server)
        if (RommClient.md5(data) != server.md5) return status(GameState.FAILED, "The save fetched from the server did not match what the server said it holds. Nothing was changed.")
        val current = target.takeIf { it.isFile }?.readBytes()
        if (current != null && !Suspicion.hasNoData(current) && Suspicion.hasNoData(data)) {
            // Another device's copy is empty where this one has data: never put that in place by itself.
            val localHash = ledger.addVersion(key, current)
            return conflict(key, localHash, server, "The server's save for this game is empty, and this device's is not.", status)
        }
        // The way back, before anything is written.
        val replaced = current?.let { ledger.addVersion(key, it) }
        ledger.edit(key) { it.replacedHash = replaced }
        writeSafely(target, data)
        val hash = ledger.addVersion(key, data)
        settle(key, hash, server.md5)
        log("${rom.nameNoExtension}: newer save fetched from the server")
        return status(GameState.RECEIVED, "Updated from the server.")
    }

    private fun conflict(key: String, localHash: String, server: RemoteSave, reason: String, status: (GameState, String) -> GameStatus): GameStatus {
        if (planning) return status(GameState.CONFLICT, reason)
        if (ledger.record(key)?.conflict?.let { it.localHash == localHash && it.serverMd5 == server.md5 } != true) {
            ledger.edit(key) { it.conflict = Conflict(localHash, server.id, server.md5, reason, System.currentTimeMillis()) }
            log("${romOf(key)?.nameNoExtension ?: key}: $reason")
        }
        return status(GameState.CONFLICT, reason)
    }

    /** Records that this device and the server now hold the same save. */
    private fun settle(key: String, hash: String, serverMd5: String) {
        ledger.markUploaded(key, hash)
        ledger.edit(key) { it.syncedMd5 = serverMd5; it.conflict = null; it.held = null; it.goneSinceMillis = null }
    }

    // ---- the user's decisions ----

    /** A held change is real progress after all: send it. */
    fun sendHeld(key: String, savesRoot: File): GameStatus = decide(key) { rom, record ->
        val file = fileOf(savesRoot, record) ?: return@decide gone(rom, key)
        val captured = ledger.capture(key, file, record.sourcePath) ?: return@decide writing(rom, key, record)
        if (record.held?.hash != captured.hash) return@decide changed(rom, key, record)
        ledger.edit(key) { it.held = null }
        send(rom, local(savesRoot, record, file), key, captured, overwrite = false) { state, detail -> statusOf(rom, key, record, state, detail) }
    }

    /** A held change is not wanted: keep it on this device, do not send it, and stop asking. */
    fun keepEarlier(key: String): Boolean {
        val held = ledger.record(key)?.held ?: return false
        return ledger.declineHeld(key, held.hash)
    }

    /** A held change is a mistake: put the last synced save back on the device. The held version stays in history. */
    fun restoreEarlier(key: String, savesRoot: File): GameStatus = decide(key) { rom, record ->
        val earlier = record.uploadedHash ?: return@decide statusOf(rom, key, record, GameState.FAILED, "There is no earlier save to put back.")
        val file = fileOf(savesRoot, record) ?: File(savesRoot, record.sourcePath!!)
        if (!mayWrite(file)) return@decide statusOf(rom, key, record, GameState.WAITING_FOR_EMULATOR, "Close the emulator first, then try again.")
        if (file.isFile) ledger.addVersion(key, file.readBytes())
        writeSafely(file, ledger.readVersion(key, earlier))
        ledger.edit(key) { it.held = null; it.goneSinceMillis = null }
        log("${rom.nameNoExtension}: earlier save put back on this device")
        statusOf(rom, key, record, GameState.IN_SYNC, "The earlier save is back on this device.")
    }

    /** In a conflict, this device's save wins. The server keeps its own as an earlier version. */
    fun keepMine(key: String, savesRoot: File): GameStatus = decide(key) { rom, record ->
        val file = fileOf(savesRoot, record) ?: return@decide gone(rom, key)
        val captured = ledger.capture(key, file, record.sourcePath) ?: return@decide writing(rom, key, record)
        ledger.edit(key) { it.conflict = null }
        send(rom, local(savesRoot, record, file), key, captured, overwrite = true) { state, detail -> statusOf(rom, key, record, state, detail) }
    }

    /** In a conflict, the server's save wins. This device's version is kept in history first. */
    fun takeTheirs(key: String, savesRoot: File): GameStatus = decide(key) { rom, record ->
        val server = server.currentSaves()[rom.id] ?: return@decide statusOf(rom, key, record, GameState.FAILED, "The server no longer has a save for this game.")
        val file = fileOf(savesRoot, record) ?: File(savesRoot, record.sourcePath!!)
        ledger.edit(key) { it.conflict = null }
        fetch(rom, file, key, server) { state, detail -> statusOf(rom, key, record, state, detail) }
    }

    /** A save that went missing is wanted back: fetch the server's copy into its old place. */
    fun bringBack(key: String, savesRoot: File): GameStatus = decide(key) { rom, record ->
        val server = server.currentSaves()[rom.id] ?: return@decide statusOf(rom, key, record, GameState.FAILED, "The server has no save for this game to bring back.")
        ledger.edit(key) { it.goneSinceMillis = null; it.leftOff = false }
        fetch(rom, File(savesRoot, record.sourcePath!!), key, server) { state, detail -> statusOf(rom, key, record, state, detail) }
    }

    /**
     * Puts an earlier version from this device's history back, and makes it the save everywhere. The
     * version it replaces is kept in history first.
     */
    fun restoreVersion(key: String, hash: String, savesRoot: File): GameStatus = decide(key) { rom, record ->
        val file = File(savesRoot, record.sourcePath ?: return@decide statusOf(rom, key, record, GameState.FAILED, "It is not known where this game's save goes on this device."))
        if (!mayWrite(file)) return@decide statusOf(rom, key, record, GameState.WAITING_FOR_EMULATOR, "Close the emulator first, then try again.")
        val data = ledger.readVersion(key, hash)
        // Marked as waiting to be sent before anything else is kept, so that keeping the current save
        // cannot push this version out of a full history.
        ledger.edit(key) { it.pending = hash }
        // A save another device sent that this device has not fetched yet is about to stop being the
        // server's current one. A copy is kept here first, so it shows in the history on both sides.
        runCatching {
            val theirs = server.currentSaves()[rom.id]
            if (theirs != null && theirs.md5 != record.syncedMd5 && theirs.md5 != RommClient.md5(data)) {
                val unseen = server.download(theirs)
                if (RommClient.md5(unseen) == theirs.md5) {
                    ledger.addVersion(key, unseen)
                    log("${rom.nameNoExtension}: a save from another device was kept in history before the restore")
                }
            }
        }
        if (file.isFile) ledger.addVersion(key, file.readBytes())
        writeSafely(file, data)
        ledger.edit(key) { it.held = null; it.conflict = null; it.goneSinceMillis = null; it.leftOff = false; it.declined.remove(hash) }
        log("${rom.nameNoExtension}: an earlier version was put back at your request")
        // The user chose this version, so it is sent as the current save without being judged.
        val captured = Captured(hash, data, isNew = false)
        val result = runCatching { send(rom, local(savesRoot, record, file), key, captured, overwrite = true) { state, detail -> statusOf(rom, key, record, state, detail) } }
            .getOrElse { statusOf(rom, key, record, GameState.WAITING_FOR_SERVER, "Put back on this device. It will be sent when the server is reachable.") }
        result
    }

    /**
     * Puts a version fetched from the server's history back, and makes it the save everywhere. It is
     * first kept on this device like any other version, so it can be seen and returned to again.
     */
    fun restoreData(key: String, data: ByteArray, savesRoot: File): GameStatus {
        val hash = ledger.addVersion(key, data)
        return restoreVersion(key, hash, savesRoot)
    }

    /** Keep this game's save off this device, whatever other devices do, until [resume]. */
    fun leaveOff(key: String) = ledger.edit(key) { it.leftOff = true; it.goneSinceMillis = null; it.conflict = null; it.held = null }

    fun resume(key: String) = ledger.edit(key) { it.leftOff = false }

    /** Remove the save from the server as well. Only after the user has confirmed twice. */
    fun deleteEverywhere(key: String): GameStatus = decide(key) { rom, record ->
        server.deleteAll(rom.id)
        ledger.edit(key) { it.leftOff = false; it.goneSinceMillis = null; it.syncedMd5 = null; it.uploadedHash = null; it.sourcePath = null }
        log("${rom.nameNoExtension}: save deleted from the server at your request")
        statusOf(rom, key, record, GameState.EMPTY, "Deleted from the server too.")
    }

    // ---- helpers ----

    private inline fun decide(key: String, action: (RemoteRom, SaveRecord) -> GameStatus): GameStatus {
        val rom = romOf(key) ?: return GameStatus(key, key, null, null, GameState.FAILED, "This game is no longer on the server.")
        val record = ledger.record(key) ?: return GameStatus(key, rom.nameNoExtension, rom.platform, null, GameState.FAILED, "Nothing is recorded for this game.")
        return try {
            action(rom, record)
        } catch (error: Exception) {
            statusOf(rom, key, record, GameState.FAILED, error.message ?: error.javaClass.simpleName)
        }
    }

    private inline fun safely(rom: RemoteRom, path: String?, action: () -> GameStatus): GameStatus = try {
        action()
    } catch (error: Exception) {
        log("${rom.nameNoExtension}: ${error.message ?: error.javaClass.simpleName}")
        GameStatus(keyOf(rom), rom.nameNoExtension, rom.platform, path, GameState.FAILED, error.message ?: error.javaClass.simpleName)
    }

    private fun statusOf(rom: RemoteRom, key: String, record: SaveRecord, state: GameState, detail: String) =
        GameStatus(key, rom.nameNoExtension, rom.platform, record.sourcePath, state, detail)

    private fun gone(rom: RemoteRom, key: String) =
        GameStatus(key, rom.nameNoExtension, rom.platform, null, GameState.GONE, "The save is no longer on this device.")

    private fun writing(rom: RemoteRom, key: String, record: SaveRecord) =
        statusOf(rom, key, record, GameState.WRITING, "The save is still being written. Try again in a minute.")

    private fun changed(rom: RemoteRom, key: String, record: SaveRecord) =
        statusOf(rom, key, record, GameState.FAILED, "The save changed while this was waiting. Look again.")

    private fun fileOf(savesRoot: File, record: SaveRecord): File? =
        record.sourcePath?.let { File(savesRoot, it) }?.takeIf { it.isFile }

    private fun local(savesRoot: File, record: SaveRecord, file: File): LocalSave {
        val folders = record.sourcePath!!.split('/').dropLast(1)
        return LocalSave(folders.lastOrNull(), file.name.substringBeforeLast('.'), record.sourcePath!!, file, folders)
    }

    private fun keyOf(rom: RemoteRom): String = keyPrefix + rom.id + keySuffix

    /**
     * What a save with no game yet is recorded under: its path, and for any emulator but RetroArch its
     * emulator's own mark before that. Two emulators may each hold a save of the same name for a game
     * that is not on the server; their histories must not run together.
     */
    private fun looseKey(save: LocalSave): String = if (keyPrefix == "rom:") save.relativePath else keyPrefix + save.relativePath

    private fun romOf(key: String): RemoteRom? = key.takeIf { it.startsWith(keyPrefix) && it.endsWith(keySuffix) }?.removePrefix(keyPrefix)?.removeSuffix(keySuffix)?.toLongOrNull()?.let(romsById::get)

    /** The server hash the two sides last agreed on; worked out from history for records made before it was kept. */
    private fun baselineMd5(key: String, record: SaveRecord): String? = record.syncedMd5
        ?: record.uploadedHash?.let { hash -> runCatching { RommClient.md5(ledger.readVersion(key, hash)) }.getOrNull() }

    private fun followedCopy(rom: RemoteRom, copies: List<LocalSave>): LocalSave? {
        if (copies.size == 1) return copies.single()
        val known = ledger.sourcePath(keyOf(rom)) ?: copies.firstOrNull { ledger.record(looseKey(it)) != null }?.relativePath
        return copies.firstOrNull { it.relativePath == known }
    }

    companion object {
        fun keyFor(rom: RemoteRom): String = BackupRunner.keyFor(rom)

        /**
         * Puts [data] at [target] so that a crash or a kill leaves either the old file or the new one,
         * never a part of each: written beside the target, checked, then moved over it.
         */
        fun writeSafely(target: File, data: ByteArray) {
            target.parentFile?.mkdirs()
            val staged = File(target.parentFile, target.name + ".pixelrelay-new")
            // Forced to storage before the swap, so a power cut cannot leave a short file under the real name.
            java.io.FileOutputStream(staged).use { out -> out.write(data); out.fd.sync() }
            check(staged.length() == data.size.toLong() && staged.readBytes().contentEquals(data)) { "the staged copy did not match" }
            Files.move(staged.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

/** A folder name that can only ever mean one folder directly below the folder it is made in. */
internal fun safeFolderName(name: String): Boolean =
    name.isNotBlank() && name.length <= 100 && name != "." && name != ".." && name.trim() == name && name.none { it in "/\\:*?\"<>|" || it.code < 32 }
