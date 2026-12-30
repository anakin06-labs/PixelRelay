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
    /** Sync is paused for this emulator on this device. Changes are still recorded. */
    PAUSED,
    /** No save yet: the game has been opened but never saved in. */
    EMPTY,
    /** Its game is not on the server, or could not be told, so there is nowhere to send the save. */
    NO_GAME,
    /** A second save file for a game that is already being followed. */
    OTHER_COPY,
    /** Something went wrong; the detail says what. It is tried again on the next pass. */
    FAILED,
}

/** The run of an emulator that may be going on, where the device does not say which one it is, or whether it still is. */
const val RUN_NOT_TOLD = "?"

/** What a sync, a choice or a restore was stopped by. A screen goes by this, and never by the words of the detail. */
enum class Stop {
    /** The server did not answer, answered with an error, or does not know this device. */
    NO_ANSWER, SERVER_ERROR, REFUSED,
    /** The emulator is open and would write its own save over it. */
    OPEN,
    /** The memory card is not there, or is none this app can read. */
    CARD;

    companion object {
        fun of(error: Throwable): Stop? = when (answerOf(error)) { Answer.NONE -> NO_ANSWER; Answer.ERROR -> SERVER_ERROR; Answer.REFUSED -> REFUSED; null -> null }
    }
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
    /**
     * Whether its emulator was seen to write this file (PR-FIND-2). False when that is in doubt, or when the user kept another
     * version on the server: it is then not called synced, whatever agrees. Null where only its folder is known.
     */
    val seen: Boolean? = null,
    /** The game's file on this device, when the save is of one that is here. */
    val game: String? = null,
    /** The other files here that carry the same code, whose save this is as well (PR-MATCH-2.6). */
    val also: List<String> = emptyList(),
    /**
     * False when this look could not hold the save against the server's: it is as it was when the two last agreed, and that is all that is
     * known. It is shown as it was until the break is said, and is not called synced from then on (PR-SYNC-4.1, PR-SYNC-5).
     */
    val compared: Boolean = true,
    /** Of a second save file: the game has several, none of them is known to be the one in use, and it does not sync. */
    val untold: Boolean = false,
    /** Its game has not been compared with the server's, or cannot be: nothing of it goes anywhere before that. */
    val uncompared: Boolean = false,
    /** Of one that failed: the kind of what stood in the way, where it is one of these. */
    val stop: Stop? = null,
) {
    val needsUser: Boolean get() = state == GameState.HELD || state == GameState.CONFLICT
}

/** The saves folder could not be read, or has lost every save it had. This is never treated as deletion. */
open class SavesFolderUnavailable(message: String) : Exception(message)

/** The memory card is there and holds something that cannot be read: another folder does not help. */
class CardUnreadable(message: String) : SavesFolderUnavailable(message)

/** A look made way for something that cannot wait, between two saves: what was seen to stands, and the look is made again. */
class GaveWay : Exception("the look made way")

/** The part of the server a sync pass needs. */
interface SaveServer {
    /** The server's current save for each game, by ROM id. */
    fun currentSaves(): Map<Long, RemoteSave>

    fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult

    fun download(save: RemoteSave): ByteArray

    /**
     * Asks the server to keep this copy outside its limited history. A save sent again (a restore) is a
     * second copy of something the server already has; left to count, it would push a real earlier
     * version out. The server offers no way to remove a copy, only to set one aside like this.
     */
    fun pin(romId: Long, saveId: Long) {}

    /**
     * Tells the server this device already holds [save], byte for byte, without having fetched it. The
     * server only lets a device replace a save it knows the device has seen; a device that arrived with
     * the same save would otherwise be refused every change it makes afterward.
     */
    fun holds(save: RemoteSave) {}

    /**
     * The folder [save] sat in, below the saves folder, on the device that sent it. Null when it sat at
     * the top, or when the server cannot say. Asked only for a save that has no place on this device yet.
     */
    fun folderOf(save: RemoteSave): String? = throw RommException(0, "the server does not say which folder the save came from")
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
    /** Which game here a save is of, and which of the server's games are here (PR-MATCH-2, PR-MATCH-4). */
    private val games: GamesHere,
    private val settings: SuspicionSettings = SuspicionSettings(),
    private val corePlatforms: Map<String, Set<String>> = Matcher.DEFAULT_CORE_PLATFORMS,
    /** False while the emulator that owns [File] may still have the save open; writing then would be undone. */
    private val mayWrite: (File) -> Boolean = { true },
    /** The run of the emulator going on now, whether or not it is on screen; null when it is not running. */
    private val running: () -> String? = { null },
    /** Whether a game was started here between two moments. */
    private val startedIn: (RemoteRom, LongRange) -> Boolean = { _, _ -> false },
    /** When the run of the emulator going on now began. Null when that is not told. */
    private val began: () -> Long? = { null },
    private val log: (String) -> Unit = {},
    /** Told when the server did not say what saves it has, with the error. */
    private val unanswered: (Throwable) -> Unit = { log("The server could not be reached: ${it.message}") },
    /** The same for a save that moved, with the server's number of its game: a name says nothing certain of which game it is. */
    private val moved: (String, Long) -> Unit = { said, _ -> log(said) },
    /**
     * How the emulator lays out its saves folder, as its own settings say, for when the folder is still
     * empty and the layout cannot be seen. Null when its settings could not be read.
     */
    private val emptyLayout: SaveLayout? = null,
    /**
     * What every record of this runner's saves is filed under, before the game's number. One emulator's
     * saves are never mixed with another's: the same game played in two emulators has two saves, in two
     * formats, and each emulator's pass sees and touches only its own records.
     */
    private val keyPrefix: String = "rom:",
    /** Where this emulator plays games from here, for one that keeps its saves in more than one folder. */
    private val playsFrom: PlaysFrom? = null,
    /** Whether sync is paused at this moment: Pause counts in the middle of a look too, before each save. */
    private val pausedNow: () -> Boolean = { false },
    /** A folder below the saves folder that is known to be another emulator's (PR-FIND-1): it is not looked in, and nothing is put in it. */
    private val anothers: (File) -> Boolean = { false },
    /** Told what each part of a look took, for the detailed notes. */
    private val timed: (String) -> Unit = {},
    /** Asked before each save: true when this look should stop here and be made again later (PR-SYNC-2). */
    private val giveWay: () -> Boolean = { false },
    /**
     * The one game this look is for, by its number on the server (PR-DISKO-1.3): nothing of any other game is compared, sent,
     * fetched or said, and what was last found of it stands. Null for a look at every save in the folder.
     */
    private val only: Long? = null,
) {
    private val romsById = roms.associateBy { it.id }
    private val places = mutableMapOf<Long, Where>()

    /** Where a game is on this device. Told once a pass. */
    private fun where(rom: RemoteRom): Where = places.getOrPut(rom.id) { games.here(rom) }
    private fun stemHere(rom: RemoteRom): String? = (where(rom) as? Where.Here)?.game?.stem
    private fun fileHere(rom: RemoteRom): String? = (where(rom) as? Where.Here)?.game?.path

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
     * @throws SavesFolderUnavailable when the folder is missing.
     */
    fun run(savesRoot: File, paused: Boolean = false): List<GameStatus> {
        var lap = System.nanoTime()
        fun lap(what: String) { val now = System.nanoTime(); timed("$what in ${(now - lap) / 1_000_000}ms"); lap = now }
        val scan = if (playsFrom?.withGames == true) SaveScanner.scan(savesRoot, BesideTree.DEPTH, anothers) else SaveScanner.scan(savesRoot, anothers = anothers)
        root = savesRoot
        playedFolders.clear()
        places.clear()
        if (scan.rootMissing) throw SavesFolderUnavailable("the saves folder cannot be found: ${savesRoot.path}")
        // Null means the server could not be reached; changes are then recorded and sent later.
        val remote: Map<Long, RemoteSave>? = if (paused) null else runCatching { server.currentSaves() }
            .onFailure(unanswered).getOrNull()
        onServer = remote
        lap("${scan.saves.size} saves listed and the server asked")
        if (!planning) { carryFolderRecords(savesRoot); letGoOfNumbers() }
        lap("records carried")

        // A save that is new or was written since the last look: its game's file is read once more before anything is recorded under it (PR-MATCH-2).
        // To read them all takes a moment, and nothing is recorded yet: a save that somebody waits for goes first (PR-SYNC-2).
        fun aside() { if (!planning && giveWay()) throw GaveWay() }
        for (save in scan.saves) { aside(); runCatching { if (ledger.note(placeOf(save))?.hash != BackupLedger.sha256(save.file.readBytes())) games.fileOf(save)?.let(games::still) } }
        lap("saves read")
        val owners = scan.saves.associateWith { aside(); whose(it) }
        lap("their games told")
        if (!planning) owners.forEach(::note)
        called = owners.entries.mapNotNull { (save, whose) -> (whose as? Whose.Game)?.let { it.rom.id to save.stem } }.groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }
        // A file left from another game of the same name is nobody's to play on, as long as the game has one of its own.
        val copies = owners.entries
            .mapNotNull { (save, whose) -> (whose as? Whose.Game)?.let { it.rom.id to save } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, all) -> all.filter { (owners.getValue(it) as Whose.Game).game != null }.ifEmpty { all } }
        val statuses = mutableListOf<GameStatus>()
        val seenRoms = mutableSetOf<Long>()

        // What changed last, here or on the server, is seen to first: somebody is waiting for it (PR-SYNC-2). What is said keeps the order found.
        fun changedAt(save: LocalSave): Long = maxOf(runCatching { save.file.lastModified() }.getOrDefault(0L),
            (owners.getValue(save) as? Whose.Game)?.rom?.id?.let { remote?.get(it)?.madeAt } ?: 0L)
        for (save in scan.saves.sortedByDescending(::changedAt)) {
            aside()
            // A look at one game alone passes every other save by.
            if (only != null && (owners.getValue(save) as? Whose.Game)?.rom?.id != only) continue
            when (val whose = owners.getValue(save)) {
                is Whose.Nobody -> {
                    // Its game is here and the server lacks it: the save is not looked after at all. It is not kept in versions and
                    // nothing is said of it, until the server is found to have the game (PR-GAME-3).
                    if (whose.missing) continue
                    if (whose.leftOver && !writtenSince(save)) continue
                    // A game that was only opened may have a file all the same. It holds nothing, and is no save (PR-GAME-3).
                    if (ledger.record(looseKey(save)) == null && runCatching { Suspicion.hasNoData(save.file.readBytes()) }.getOrDefault(false)) {
                        statuses += GameStatus(looseKey(save), save.stem, whose.game?.system, save.relativePath, GameState.EMPTY, "No save yet.", game = whose.game?.path)
                        continue
                    }
                    keepHere(save, whose.game, whose.unsure)
                    statuses += GameStatus(looseKey(save), save.stem, whose.game?.system, save.relativePath, GameState.NO_GAME, whose.reason, game = whose.game?.path)
                }
                is Whose.Later -> {
                    // Its game's save is another file here: this one was left as the game's file was renamed. It is not in use, and nothing is recorded by it (PR-MATCH-1).
                    if (whose.rom != null && whose.rom.id in copies) continue
                    val key = whose.rom?.let(::keyOf)
                    if (key == null) keepHere(save, whose.game, whose.unsure) else if (!planning) runCatching { ledger.capture(key, save.file, save.relativePath) }
                    if (whose.rom != null) seenRoms += whose.rom.id
                    statuses += GameStatus(key ?: looseKey(save), whose.rom?.nameNoExtension ?: save.stem, whose.rom?.platform ?: whose.game?.system, save.relativePath, GameState.WAITING_FOR_SERVER,
                        "Recorded on this device. It will be uploaded when its game has been compared with the server's.", game = whose.game?.path, uncompared = true)
                }
                is Whose.Game -> {
                    val rom = whose.rom
                    // A game has one save here. Its other files, such as a copy the user made, are left alone.
                    if (!seenRoms.add(rom.id)) continue
                    val followed = followedCopy(rom, copies.getValue(rom.id), remote)
                    val lost = lostOf(rom, copies.getValue(rom.id), followed)
                    val status = if (lost != null) safely(rom, null) { missing(rom, keyOf(rom), lost, savesRoot, scan, remote, paused || pausedNow()) ?: status(rom, GameState.EMPTY, "No save yet.") }
                    else if (followed == null) GameStatus(looseKey(save), rom.nameNoExtension, rom.platform, save.relativePath, GameState.OTHER_COPY,
                        "Several saves on this device are for this game. Open the game once so the one in use can be told apart.", untold = true)
                    else safely(rom, followed.relativePath) {
                        val game = (owners.getValue(followed) as? Whose.Game)?.game
                        noteName(rom, followed)
                        takeUp(rom, followed, savesRoot) ?: bringAlong(rom, followed, present(rom, followed, remote, paused || pausedNow(), game?.signature), savesRoot, paused || pausedNow(), copies.getValue(rom.id))
                    }
                    // Its game is not here: what was played before it went is seen to, and nothing is said of it (PR-MATCH-4).
                    // The same where it is not seen and one folder cannot be read: only that it is in step is said, and nothing is asked (PR-MATCH-4.5).
                    val unseen = where(rom) == Where.Unknown && followed != null && (owners.getValue(followed) as? Whose.Game)?.game == null
                    if (where(rom) != Where.NotHere && !(unseen && status.state !in setOf(GameState.IN_SYNC, GameState.SENT))) statuses += status.copy(game = (where(rom) as? Where.Here)?.game?.path)
                    // The same game is here once more under another name, and has been played there: that save is kept and said (PR-SYNC-5).
                    if (followed != null) for (other in copies.getValue(rom.id)) if (!other.stem.equals(followed.stem, ignoreCase = true)) {
                        val game = (owners.getValue(other) as? Whose.Game)?.game ?: continue
                        val data = runCatching { other.file.readBytes() }.getOrNull() ?: continue
                        if (game.path == status.game || Suspicion.hasNoData(data) || ledger.knows(keyOf(rom), data)) continue
                        keepHere(other, game)
                        statuses += GameStatus(looseKey(other), other.stem, rom.platform, other.relativePath, GameState.OTHER_COPY,
                            "This game is on this device under two names. This save is kept here; the one of ${followed.stem} is synced.", game = game.path)
                    }
                }
            }
        }

        scan.saves.withIndex().associate { it.value.relativePath to it.index }.let { found -> statuses.sortBy { found[it.path] ?: Int.MAX_VALUE } }
        lap("each save seen to")
        // Saves this device used to have, in a folder that is still there.
        for ((key, record) in ledger.records()) {
            val rom = romOf(key) ?: continue
            if (only != null && rom.id != only) continue
            if (rom.id in seenRoms || record.sourcePath == null || record.isCard) continue
            // Nothing is agreed with this server for the game yet (a new server, or a new folder): a save
            // on the server is handled as one arriving, below.
            if (record.uploadedHash == null && record.syncedMd5 == null && remote?.containsKey(rom.id) == true) continue
            seenRoms += rom.id
            var status: GameStatus? = null
            val failed = safely(rom, null) { missing(rom, key, record, savesRoot, scan, remote, paused || pausedNow()).also { status = it } ?: status(rom, GameState.EMPTY, "") }
            if (failed.state == GameState.FAILED) status = failed
            status?.let { statuses += it.copy(game = (where(rom) as? Where.Here)?.game?.path) }
        }

        // Saves the server has for games this device has never saved in.
        if (remote != null) {
            for ((romId, save) in remote) {
                val rom = romsById[romId] ?: continue
                if (only != null && romId != only) continue
                if (romId in seenRoms) continue
                val arrived = try {
                    arriving(rom, save, savesRoot, scan)
                } catch (error: Exception) {
                    log("${rom.nameNoExtension}: ${plainly(error)}")
                    GameStatus(keyOf(rom), rom.nameNoExtension, rom.platform, null, GameState.FAILED, plainly(error) + ".").copy(stop = Stop.of(error))
                }
                if (arrived != null) statuses += arrived.copy(game = (where(rom) as? Where.Here)?.game?.path)
            }
        }
        return statuses
    }

    /**
     * A save with no game on the server has nowhere to be sent, but it is still looked after: each
     * version of it is kept on this device, under its path. When its game turns up on the server the
     * history is carried over to the game, see [BackupLedger.adopt].
     */
    private fun keepHere(save: LocalSave, game: HereGame?, unsure: Boolean = false) {
        if (planning) return
        // Which of two games it was made in is not known: it is kept apart from the saves of either.
        val loose = looseKey(save) + if (unsure) "#unsure" else ""
        if (game?.signature != null && ledger.record(loose) == null) ledger.kept(keyPrefix, game.signature)?.let { ledger.adopt(it, loose) }
        // Another game's file took this one's name, and its save has changed since: the history kept so far is the other game's, and is put aside.
        val before = ledger.record(loose)?.game
        if (before != null && game?.signature != null && before != game.signature) {
            if (runCatching { ledger.knows(loose, save.file.readBytes()) }.getOrDefault(true)) return
            ledger.adopt(loose, "$loose#${before.takeLast(12)}")
        }
        // A record an earlier build filed under the bare name is taken over by the first emulator to meet it.
        if (loose != save.relativePath && ledger.record(loose) == null && ledger.record(save.relativePath) != null) ledger.adopt(save.relativePath, loose)
        val known = ledger.record(loose) != null
        runCatching { ledger.capture(loose, save.file, save.relativePath, save.stem) }
            .onSuccess { captured ->
                // Too fresh to read safely: it is looked at again on the next pass.
                if (captured == null) stillWriting = true
                else if (game?.signature != null && ledger.record(loose)?.game != game.signature) ledger.edit(loose) { it.game = game.signature }
                if (captured == null) Unit
                // A save that was being followed has changed. One met for the first time is only being taken stock of.
                else if (captured.isNew && known) {
                    keptOnly += save.stem
                    log("${save.stem}: kept on this device. Its game is not on the server, so it cannot sync.")
                }
            }
            .onFailure { log("${save.stem}: could not be kept on this device (${it.message ?: it.javaClass.simpleName})") }
    }

    /** Saves that changed on this pass and were kept on this device only, because their game is not on the server. */
    val keptOnly = mutableListOf<String>()

    /** True when a save was written too recently to be read on this pass. */
    @Volatile var stillWriting = false
        private set

    // ---- which file is a game's save, for an emulator that keeps saves in more than one folder ----

    /**
     * The folder this emulator will open a game's save from here, or null when nothing says: where it played this very game last; else where the game's
     * save lies, or last lay, when any game of its console was played from there; else where its console's games were played last: the save came here
     * from another device, or there is none yet (PR-FIND-3).
     */
    private fun opensFrom(rom: RemoteRom): String? = playedIn(rom) ?: lay(rom).let { lay -> lay?.takeIf { playsFrom!!.uses(rom, it) > 0 } ?: playsFrom?.system(rom) ?: lay }
    private fun lay(rom: RemoteRom): String? = playsFrom?.let { places -> ledger.record(keyOf(rom))?.sourcePath?.let { places.again(rom, it.substringBeforeLast('/', "")) } }

    /** The names a game's saves have here, as this look found them: one of before its file was renamed among them. */
    private var called: Map<Long, Set<String>> = emptyMap()

    /** Where it was played under a name its file had before (PR-MATCH-1.9). */
    private fun playedBefore(rom: RemoteRom): List<String> {
        val now = stemHere(rom); val names = called[rom.id].orEmpty() + listOfNotNull(ledger.sourcePath(keyOf(rom))?.substringAfterLast('/')?.substringBeforeLast('.'), rom.nameNoExtension)
        return names.filterNot { it.equals(now, ignoreCase = true) }.firstNotNullOfOrNull { name -> playsFrom?.before(rom, name, fileHere(rom))?.ifEmpty { null } }.orEmpty()
    }

    /**
     * The folder a game's save is played from although it is followed in another: where an older file of the same save lies, for a game its emulator was
     * not seen to play. This app alone copies a save from one folder to the next, and what it copied is the later file (PR-FIND-3.3). Not back into a
     * folder that fewer games of its console are played from than from this one.
     */
    private fun first(rom: RemoteRom, save: LocalSave, copies: List<LocalSave>): String? {
        if (playsFrom == null || playedIn(rom) != null) return null
        val uses = playsFrom.uses(rom, save.folders.joinToString("/"))
        val here = save.file.readBytes(); val record = ledger.record(keyOf(rom)); val hash = BackupLedger.sha256(here)
        return copies.filter { it.relativePath != save.relativePath && it.stem.equals(save.stem, ignoreCase = true) && it.file.lastModified() < save.file.lastModified() && playsFrom.uses(rom, it.folders.joinToString("/")) > uses }.filter { other ->
            val there = other.file.readBytes()
            // The same, or what this one was until a newer save was fetched into it.
            there.contentEquals(here) || record?.uploadedHash == hash && record.replacedHash == BackupLedger.sha256(there)
        }.minByOrNull { it.file.lastModified() }?.folders?.joinToString("/")
    }

    /** The folder this game was played from here. Told once a pass: what the pass itself puts in place is no news about it. */
    private val playedFolders = mutableMapOf<Long, String?>()

    private fun playedIn(rom: RemoteRom): String? = playedFolders.getOrPut(rom.id) {
        val found = playsFrom?.game(rom, stemHere(rom), fileHere(rom)).orEmpty().ifEmpty { playedBefore(rom) }
        if (found.size <= 1 || root == null) return@getOrPut found.firstOrNull()
        // A file this app has never seen is one the emulator wrote; one it knows, it may have put there itself.
        val key = keyOf(rom)
        fun fileIn(folder: String) = (if (folder.isEmpty()) root!! else File(root!!, folder)).listFiles().orEmpty()
            .firstOrNull { it.isFile && SaveScanner.SAVE_EXTENSIONS.any { end -> it.name.endsWith(end, ignoreCase = true) } && it.name.substringBeforeLast('.').equals(stemHere(rom), ignoreCase = true) }
        val before = ledger.sourcePath(key)?.substringBeforeLast('/', "")
        found.firstOrNull { folder -> fileIn(folder)?.readBytes()?.let { !Suspicion.hasNoData(it) && !ledger.knows(key, it) } == true }
            ?: found.firstOrNull { it.equals(before, ignoreCase = true) } ?: found.first()
    }

    private var root: File? = null

    /**
     * The game is played from another folder than its save was in, and that folder has a file already.
     * A file this device knows as an earlier version is one left from before: it is brought up to date. One
     * never seen is another save altogether: what was agreed with the server is not held to be about it, so
     * the two are compared afresh and the user is asked.
     *
     * Returns how the save stands when nothing more can be done with it now, else null.
     */
    private fun takeUp(rom: RemoteRom, save: LocalSave, savesRoot: File): GameStatus? {
        if (planning) return null
        val key = keyOf(rom)
        val record = ledger.record(key) ?: return null
        val before = record.sourcePath?.takeIf { !it.equals(save.relativePath, ignoreCase = true) }?.let { File(savesRoot, it) } ?: return null
        // With one folder there is one place, but for a game whose file was renamed: its save is opened under the new name.
        if (playsFrom == null && localAt(before, savesRoot).let { games.opens(rom, it) && !(record.byFile == true && games.byInside(it)) }) return null
        if (record.uploadedHash == null || !before.isFile) return null
        val there = save.file.readBytes()
        val current = before.readBytes()
        if (Suspicion.sameSave(there, current)) return null
        // The one in use now is the newer of the two: that it is known does not make it an earlier one. The file from before is not copied over it (PR-SAFE-1).
        if (!Suspicion.hasNoData(there) && ledger.wasSince(key, BackupLedger.sha256(there), BackupLedger.sha256(current))) { ledger.edit(key) { it.sourcePath = save.relativePath }; return null }
        if (Suspicion.hasNoData(there) || ledger.knows(key, there)) {
            if (!mayWrite(save.file)) return GameStatus(key, rom.nameNoExtension, rom.platform, save.relativePath, GameState.WAITING_FOR_EMULATOR, "A newer save is on this device. Close the emulator and it will be put in place.")
            ledger.addVersion(key, there); ledger.addVersion(key, current)
            writeSafely(save.file, current)
            ledger.edit(key) { it.sourcePath = save.relativePath }
        } else {
            ledger.addVersion(key, current)
            ledger.edit(key) { it.sourcePath = save.relativePath; it.uploadedHash = null; it.syncedMd5 = null; it.held = null; it.conflict = null; it.pending = null }
        }
        return null
    }

    /**
     * Copies the save in use to where the game will be opened from, when that is another folder or, its game's file renamed, another
     * name: also one that waits to be sent or for a decision, as the player goes on from it all the same. The file it came from stays. A file already there that this device has never seen is
     * somebody's own, and is never written over.
     */
    private fun bringAlong(rom: RemoteRom, save: LocalSave, status: GameStatus, savesRoot: File, paused: Boolean, copies: List<LocalSave>): GameStatus {
        if (planning || paused || status.state !in setOf(GameState.IN_SYNC, GameState.SENT, GameState.RECEIVED, GameState.WAITING_FOR_SERVER, GameState.CONFLICT, GameState.HELD)) return status
        val own = save.folders.joinToString("/")
        val folder = first(rom, save, copies) ?: opensFrom(rom) ?: own
        // Its game's file was renamed here: the emulator looks for a save of the new name (PR-MATCH-1).
        val name = stemHere(rom)?.takeIf { !it.equals(save.stem, ignoreCase = true) && (!games.opens(rom, save) || games.byInside(save) && ledger.record(keyOf(rom))?.byFile == true) }?.let { it + "." + save.file.name.substringAfterLast('.') } ?: save.file.name
        if (folder.equals(own, ignoreCase = true) && name == save.file.name) return status
        val target = File(if (folder.isEmpty()) savesRoot else File(savesRoot, folder), name)
        if (!safeFileName(name) || (name != save.file.name && !games.opens(rom, localAt(target, savesRoot)))) return status
        if (!mayWrite(target)) return status
        val key = keyOf(rom)
        // What is copied is the save as it was agreed on with the server, whatever empty space this file has.
        val here = save.file.readBytes()
        // One not agreed on yet goes along as it is, once it is kept.
        val current = ledger.record(key)?.uploadedHash?.let { runCatching { ledger.readVersion(key, it) }.getOrNull() }?.takeIf { Suspicion.sameSave(it, here) }
            ?: here.takeIf { !Suspicion.hasNoData(it) && ledger.knows(key, it) } ?: return status
        if (target.isFile) {
            val there = target.readBytes()
            if (!Suspicion.sameSave(there, current) && !Suspicion.hasNoData(there)) {
                if (!ledger.knows(key, there) || ledger.wasSince(key, BackupLedger.sha256(there), BackupLedger.sha256(current))) return status
                ledger.addVersion(key, there); ledger.addVersion(key, current)
            }
        }
        // The same is there already: it is followed from there, and no file gets a new date for it.
        if (!target.isFile || !target.readBytes().contentEquals(current)) writeSafely(target, current)
        val path = target.relativeTo(savesRoot).invariantSeparatorsPath
        ledger.edit(key) { it.sourcePath = path }
        return status.copy(path = path)
    }

    /**
     * Earlier versions kept a game's save once for each folder it was in. The record of the folder the game
     * is played from, else of the one that changed last, becomes the game's, with its history. The others
     * stay as they are, unused: nothing kept is thrown away.
     */
    private fun carryFolderRecords(savesRoot: File) {
        if (keyPrefix != "rom:") return
        val old = ledger.records().filter { (key, record) -> key.startsWith(keyPrefix) && '@' in key && !record.isCard }
        for ((id, keys) in old.keys.groupBy { it.removePrefix(keyPrefix).substringBefore('@').toLongOrNull() }) {
            val rom = romsById[id ?: continue] ?: continue
            if (ledger.record(keyOf(rom)) != null) continue
            val played = playsFrom?.game(rom, stemHere(rom), fileHere(rom))?.firstOrNull()
            val chosen = keys.firstOrNull { played != null && it.substringAfter('@').equals(played, ignoreCase = true) }
                ?: keys.filter { old.getValue(it).sourcePath?.let { path -> File(savesRoot, path).isFile } == true }.maxByOrNull { old.getValue(it).versions.maxOfOrNull(SaveVersion::seenAtMillis) ?: 0 }
                ?: keys.first()
            ledger.adopt(chosen, keyOf(rom))
        }
    }

    /** The server's saves as this pass found them, or null when it has not asked. */
    private var onServer: Map<Long, RemoteSave>? = null

    /**
     * The name a save is filed under on the server: the one the game's newest save there has, so that a game
     * keeps one history whichever core plays it. The first one sent is filed under the folder it is in.
     */
    private fun filedUnder(rom: RemoteRom, save: LocalSave): String? {
        val own = save.folders.joinToString("/").let { playsFrom?.plain(rom, it) ?: it }
        val head = if (keyPrefix == "rom:") (onServer ?: server.currentSaves())[rom.id] else null
        return (if (head == null) own else runCatching { server.folderOf(head).orEmpty() }.getOrDefault(own)).ifEmpty { null }
    }

    // ---- one game, save present on the device ----

    private fun present(rom: RemoteRom, save: LocalSave, remote: Map<Long, RemoteSave>?, paused: Boolean, signature: String?): GameStatus {
        val key = keyOf(rom)
        // What was kept of it while its game was not on the server goes on as this game's, when it was this game's.
        if (!planning && signature != null) ledger.takeBack(key, signature)
        if (!planning) for (loose in listOf(looseKey(save), save.relativePath).distinct()) {
            if (loose == save.relativePath && keyPrefix == "rom:" && loose != looseKey(save)) continue
            if (ledger.record(loose)?.game.let { it == null || it == signature }) ledger.adopt(loose, key)
        }
        fun status(state: GameState, detail: String) = GameStatus(key, rom.nameNoExtension, rom.platform, save.relativePath, state, detail)

        // A plan only shows what is here, so a save changed a moment ago is shown as it is now.
        val captured = ledger.capture(key, save.file, save.relativePath, rom.nameNoExtension, asItIs = planning)
            ?: return status(GameState.WRITING, "The save is still being written.")
        val record = ledger.record(key)!!
        if ((record.leftWithGame || (signature != null && record.game != signature)) && !planning) ledger.edit(key) { it.leftWithGame = false; if (signature != null) it.game = signature }

        val localMd5 = RommClient.md5(captured.data)
        val baseline = baselineMd5(key, record)
        val server = remote?.get(rom.id)
        // Still the save last agreed on, when only the empty space at its end differs.
        fun sameAs(hash: String?) = hash != null && runCatching { Suspicion.sameSave(ledger.readVersion(key, hash), captured.data) }.getOrDefault(false)
        val unchanged = localMd5 == baseline || (baseline != null && sameAs(record.uploadedHash))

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
            if (captured.hash in record.declined) return status(GameState.IN_SYNC, KEPT_HERE).copy(seen = false)
        }

        val blank = Suspicion.hasNoData(captured.data)
        if (paused) return status(GameState.PAUSED, if (unchanged) "Paused. Nothing has changed." else "Paused. A change is recorded and waiting.")
        if (remote == null) {
            return if (unchanged) status(GameState.IN_SYNC, NOT_ASKED).copy(compared = false)
            else if (blank && baseline == null) status(GameState.EMPTY, "No save yet.")
            else status(GameState.WAITING_FOR_SERVER, "Recorded on this device. It will be uploaded when the server can be reached.")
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
        if (blank && baseline == null) return fetch(rom, save.file, key, server, was = captured.data, status = ::status) // an empty file is not progress
        // The player has picked the server's save over this very one, and it could not be put in place then (PR-SAFE-2).
        if (server.md5 != baseline && record.picked == Picked(captured.hash, server.md5)) return fetch(rom, save.file, key, server, byUser = true, was = captured.data, status = ::status)
        // Or this one over the server's, and it could not be sent then.
        if (server.md5 != baseline && record.picked == Picked(captured.hash, server.md5, mine = true)) return send(rom, save, key, captured, overwrite = true, ::status)
        // Both sides are new to each other, or both moved. They may still be one save, with and without its empty
        // space: then the server's is taken, and nobody is asked to choose between a save and itself.
        if (!unchanged && server.md5 != baseline && server.sizeBytes != captured.data.size.toLong()) {
            val theirs = runCatching { this.server.download(server) }.getOrNull()
            if (theirs != null && RommClient.md5(theirs) == server.md5 && Suspicion.sameSave(theirs, captured.data)) {
                return if (planning) status(GameState.IN_SYNC, "Up to date.") else fetch(rom, save.file, key, server, was = captured.data, status = ::status)
            }
        }
        if (baseline == null) {
            // The folder is another one now, and the file in it is one the server has had from here: nothing new was played, and the server has moved on.
            if (captured.hash in record.agreedBefore) return fetch(rom, save.file, key, server, was = captured.data, status = ::status)
            // One that holds nothing is not a save to choose: the one that does goes over it, and the server keeps the other as an earlier version.
            val theirs = runCatching { this.server.download(server) }.getOrNull()
            if (theirs != null && RommClient.md5(theirs) == server.md5 && Suspicion.hasNoData(theirs)) return if (planning) status(GameState.SENT, "To be uploaded.") else send(rom, save, key, captured, overwrite = true, ::status)
            return conflict(key, captured.hash, server, "This device and the server each have a save for this game, and they differ. " + sides(captured.data, server), ::status)
        }
        if (unchanged) return if (server.md5 == baseline) status(GameState.IN_SYNC, "Up to date.") else fetch(rom, save.file, key, server, was = captured.data, status = ::status)
        if (server.md5 == baseline) {
            // Only this device changed. Is it progress?
            // A version waiting to be sent was already judged, or was put back by the user: not judged again.
            val chosen = captured.hash == record.pending
            val reasons = when {
                chosen -> emptyList()
                captured.hash in record.uploadedHashes || ledger.wentBack(key, captured.data) || record.uploadedHashes.any { it != record.uploadedHash && sameAs(it) } -> listOf(Suspect(Doubt.OLDER, "the save went back to an earlier version that was already backed up"))
                record.uploadedHash == null -> emptyList()
                else -> Suspicion.suspects(ledger.readVersion(key, record.uploadedHash!!), captured.data, settings)
            }.ifEmpty { if (!chosen && record.backTo == captured.hash && record.replacedHash != captured.hash) listOf(Suspect(Doubt.OLDER, "the save went back to an earlier version")) else emptyList() }
            // A save was put in place while its emulator was running behind another app, and that same run has now written one that is
            // closer to what was replaced: the game was still open and has saved its old progress over the new (PR-SAFE-2.7).
            val replaced = record.replacedHash?.takeIf { wroteFromBefore(rom, record.replacedRun, (record.replacedAtMillis ?: 0)..save.file.lastModified()) }
            if (!chosen && reasons.isEmpty() && replaced != null && record.uploadedHash != null) {
                val old = runCatching { ledger.readVersion(key, replaced) }.getOrNull()
                val fetched = runCatching { ledger.readVersion(key, record.uploadedHash!!) }.getOrNull()
                // Only when it is plainly closer to the old one. A save that is as far from both says nothing
                // either way (a game that rewrites its whole save every time is always as far from both), and
                // is ordinary progress made after the fetch.
                if (old != null && fetched != null && Suspicion.rewritten(old, captured.data).first < Suspicion.rewritten(fetched, captured.data).first) {
                    return conflict(key, captured.hash, server, (if (record.replacedBy != null) "The save here and the one on your server both changed since they last matched. " else "A newer save arrived while this game was still open here, and the game has now saved over it. ") + sides(captured.data, server), ::status)
                }
            }
            if (reasons.isNotEmpty()) {
                if (planning) return status(GameState.HELD, "Held because ${reasons.joinToString("; ") { it.said }}.")
                ledger.edit(key) { it.held = HeldChange(captured.hash, reasons.map { it.said }, System.currentTimeMillis(), reasons.map { it.doubt }) }
                log("${rom.nameNoExtension}: not uploaded, ${reasons.joinToString("; ") { it.said }}")
                return status(GameState.HELD, "Held because ${reasons.joinToString("; ") { it.said }}.")
            }
            return send(rom, save, key, captured, overwrite = false, ::status)
        }
        return conflict(key, captured.hash, server, "The save here and the one on your server both changed since they last matched. " + sides(captured.data, server), ::status)
    }

    /** Both sides of a conflict in a line, so the user has something to choose by. */
    private fun sides(mine: ByteArray, server: RemoteSave): String {
        val at = server.updatedAt.take(16).replace('T', ' ')
        return "Here: ${mine.size} bytes. On the server: ${server.sizeBytes} bytes" + (if (at.isNotBlank()) ", sent $at UTC." else ".")
    }

    // ---- a save whose emulator was taken off this device, with the save ----

    /**
     * Sends the version kept here of a save that was read whole and never reached the server, when its file is gone with its emulator
     * (PR-MATCH-5). By the rules of every other upload: for the game it was made in, over nothing the server got since, and not one that is
     * held, holds nothing, or looks wrong. Nothing is written on this device. True once the server has it. Throws when the server says nothing.
     */
    fun sendOwed(key: String, savesRoot: File): Boolean {
        val rom = romOf(key) ?: return false
        val record = ledger.record(key) ?: return false
        if (pausedNow() || record.sourcePath == null || !owes(ledger, key, rom, where(rom))) return false
        val hash = ledger.unsent(key) ?: return false
        val data = ledger.readVersion(key, hash)
        val theirs = server.currentSaves().also { onServer = it }[rom.id]
        // The server took it, and its answer did not arrive.
        if (theirs != null && theirs.md5 == RommClient.md5(data)) { settle(key, hash, theirs.md5); return true }
        if (theirs != null && theirs.md5 != record.syncedMd5) return false
        val base = record.uploadedHash?.let { ledger.readVersion(key, it) }
        if (base != null && Suspicion.reasons(base, data, settings).isNotEmpty()) return false
        // Closer to what a fetch had replaced than to what was fetched: old progress, which a player has to be asked about (PR-SYNC-2).
        val replaced = record.replacedHash?.let { runCatching { ledger.readVersion(key, it) }.getOrNull() }
        if (base != null && replaced != null && Suspicion.rewritten(replaced, data).first < Suspicion.rewritten(base, data).first) return false
        val file = File(savesRoot, record.sourcePath!!)
        return send(rom, local(savesRoot, record, file), key, Captured(hash, data, false), overwrite = false) { state, detail -> statusOf(rom, key, record, state, detail) }.state == GameState.SENT
    }

    /**
     * Whether a save may have been written by the emulator's run [then], which had the save before in memory as another was put in its place.
     * [between] is from that moment to the writing. Not when the emulator was closed as the save came, nor when it or the game was started in
     * between: that opened the new save. That it is closed now says nothing: many write only as they quit.
     */
    private fun wroteFromBefore(rom: RemoteRom, then: String?, between: LongRange): Boolean {
        if (then == null || startedIn(rom, between)) return false
        val now = running() ?: return true
        val another = then != RUN_NOT_TOLD && now != RUN_NOT_TOLD && then != now
        return !(another && began()?.let { it in between } == true)
    }

    // ---- one game, save no longer on the device ----

    private fun status(rom: RemoteRom, state: GameState, detail: String, path: String? = null) = GameStatus(keyOf(rom), rom.nameNoExtension, rom.platform, path, state, detail)

    /**
     * The save of a game that lies in its place with something in it, though the look did not list it: its folder fell out of the look for
     * some reason. Null when there is none, and for a file that is not known to be this game's.
     */
    private fun unlisted(rom: RemoteRom, file: File, savesRoot: File): LocalSave? {
        if (!file.isFile || runCatching { Suspicion.hasNoData(file.readBytes()) }.getOrDefault(false)) return null
        return localAt(file, savesRoot).takeIf { (whose(it) as? Whose.Game)?.rom?.id == rom.id }
    }

    /** Such a save is judged as any other: against what was last agreed, so that a newer one is sent, and two that changed are asked about. */
    private fun there(rom: RemoteRom, save: LocalSave, remote: Map<Long, RemoteSave>?, paused: Boolean): GameStatus {
        if (!planning) log("${rom.nameNoExtension}: the save is here, though the look at its folder did not find it")
        return present(rom, save, remote, paused, (where(rom) as? Where.Here)?.game?.signature)
    }

    /**
     * A save that was here and is not any more is put back (PR-SAFE-4): the server's, or the last one kept here when the server
     * has none. Null when nothing can be said of it now.
     */
    private fun missing(rom: RemoteRom, key: String, record: SaveRecord, savesRoot: File, scan: ScanResult, remote: Map<Long, RemoteSave>?, paused: Boolean): GameStatus? {
        when (where(rom)) {
            // Whether its game is here cannot be told now: nothing is concluded, and nothing is put in place.
            Where.Unknown -> return null
            // Its game has gone from this device too: with the game the save comes back (PR-MATCH-4).
            Where.NotHere -> {
                if (!planning && !record.leftWithGame) ledger.edit(key) { it.leftWithGame = true }
                return null
            }
            is Where.Here -> {}
        }
        // Only a file that is not there is missing (PR-SAFE-1).
        record.sourcePath?.let { unlisted(rom, File(savesRoot, it), savesRoot) }?.let { return there(rom, it, remote, paused) }
        if (record.uploadedHash == null && record.syncedMd5 == null && record.versions.isEmpty()) return status(rom, GameState.EMPTY, "No save yet.")
        if (paused) return status(rom, GameState.PAUSED, "Paused. The save is not on this device; it will be put back.")
        if (remote == null) return status(rom, GameState.WAITING_FOR_SERVER, "The save is not on this device. It will be put back when the server can be reached.")
        fun holdsNothing(hash: String) = runCatching { Suspicion.hasNoData(ledger.readVersion(key, hash)) }.getOrDefault(false)
        // Played here and never sent: that one comes back, and is then held against the server's like any other (PR-SYNC-4).
        val unsent = if (record.sourcePath == null) null else ledger.unsent(key)?.takeUnless(::holdsNothing)
        // An emulator makes an empty save when a game is only opened. One with nothing in it is no save: deleted, it stays deleted.
        val agreed = record.uploadedHash?.takeIf { hash -> record.versions.any { it.hash == hash } }
        val theirs = remote[rom.id]
        if (unsent == null && agreed != null && (theirs == null || theirs.md5 != null && theirs.md5 == record.syncedMd5 || theirs.sizeBytes == 0L) && holdsNothing(agreed)) return status(rom, GameState.EMPTY, "No save yet.")
        if (!planning) log("${rom.nameNoExtension}: the save is no longer on this device, and is put back")
        if (unsent == null) remote[rom.id]?.let { return arriving(rom, it, savesRoot, scan) }
        val last = unsent ?: record.uploadedHash?.takeIf { hash -> record.versions.any { it.hash == hash } } ?: record.versions.lastOrNull()?.hash ?: return status(rom, GameState.EMPTY, "No save yet.")
        val target = placeKept(rom, record, savesRoot)
        unlisted(rom, target, savesRoot)?.let { return there(rom, it, remote, paused) }
        if (target.exists() && !freeFor(rom, target, savesRoot)) return null
        val relative = target.relativeTo(savesRoot).invariantSeparatorsPath
        if (planning) return status(rom, GameState.RECEIVED, "The last save kept on this device will be put back.", relative)
        if (!mayWrite(target)) return status(rom, GameState.WAITING_FOR_EMULATOR, "Close the emulator and the save will be put back.", relative)
        val back = ledger.readVersion(key, last)
        // What sits there is kept first: nothing is written over unseen (PR-SAFE-1).
        if (target.isFile) target.readBytes().let { there -> if (!Suspicion.hasNoData(there)) { ledger.addVersion(key, there); ledger.addVersion(key, back) } }
        writeSafely(target, back)
        // The server holds none: what was agreed with it is over, and the save is sent on the next look as one it has never had.
        if (rom.id in remote) ledger.edit(key) { it.sourcePath = relative; it.leftWithGame = false }
        else ledger.edit(key) { it.sourcePath = relative; it.uploadedHash = null; it.syncedMd5 = null; it.leftWithGame = false; it.pending = last }
        return status(rom, GameState.WAITING_FOR_SERVER, "The last save kept on this device was put back.", relative)
    }

    /** Where a save kept here goes back to: the folder its game is played from, else where it was, under the name its game has now. */
    private fun placeKept(rom: RemoteRom, record: SaveRecord, savesRoot: File): File {
        val old = record.sourcePath!!
        val folder = opensFrom(rom) ?: old.substringBeforeLast('/', "")
        return File(if (folder.isEmpty()) savesRoot else File(savesRoot, folder), (stemHere(rom) ?: old.substringAfterLast('/').substringBeforeLast('.')) + "." + old.substringAfterLast('.'))
    }

    private fun localAt(file: File, savesRoot: File): LocalSave {
        val relative = file.relativeTo(savesRoot).invariantSeparatorsPath
        val folders = relative.split('/').dropLast(1)
        return LocalSave(folders.lastOrNull(), file.name.substringBeforeLast('.'), relative, file, folders)
    }

    /** Whose a save on this device is, with what is recorded of it taken into account. */
    private sealed interface Whose {
        /** A game of the server's. [game] is its file here; null when the save is kept for a game that has gone from here. */
        class Game(val rom: RemoteRom, val game: HereGame?) : Whose
        /** No game of the server's: nothing is sent, and nothing is put over it. */
        class Nobody(val reason: String, val game: HereGame?, /** Whether it was made in this game or in the one before it cannot be told. */ val unsure: Boolean = false, /** No game here goes by it. */ val leftOver: Boolean = false, /** Its game is here, and the server lacks it (PR-GAME-3). */ val missing: Boolean = false) : Whose
        /** Not to be told now. */
        class Later(val rom: RemoteRom?, val game: HereGame?, val unsure: Boolean = false) : Whose
    }

    /** Where a save's note is kept: two emulators may each have a file of this name. */
    private fun placeOf(save: LocalSave) = keyPrefix + save.relativePath

    /**
     * Whether a save that is no known game's was written since it was first seen. One that never is, is left from a game that is not
     * here, and is passed over. One that is, is played here from a place this app does not know (PR-MATCH-4).
     */
    private fun writtenSince(save: LocalSave): Boolean {
        val now = runCatching { BackupLedger.sha256(save.file.readBytes()) }.getOrNull() ?: return false
        val first = ledger.note(LEFT + placeOf(save))
        if (first == null && !planning) ledger.setNote(LEFT + placeOf(save), SaveNote(now, "", looseKey(save)))
        return first != null && first.hash != now
    }

    /** Notes what this file is the save of, for the look after another game has taken the name of its own (PR-MATCH-2). */
    private fun note(save: LocalSave, whose: Whose) {
        val (game, key) = when (whose) {
            is Whose.Game -> whose.game to keyOf(whose.rom)
            is Whose.Nobody -> (if (whose.unsure) null else whose.game) to looseKey(save)
            is Whose.Later -> (if (whose.unsure) null else whose.game) to (whose.rom?.let(::keyOf) ?: looseKey(save))
        }
        val hash = runCatching { BackupLedger.sha256(save.file.readBytes()) }.getOrNull() ?: return
        ledger.setNote(placeOf(save), SaveNote(hash, game?.signature ?: return, key))
    }

    /**
     * A number on the server that stands for another file than it did: the server was set up anew, or its file was replaced.
     * What is recorded under it is another game's, and is kept under that game's own signature (PR-MATCH-1).
     */
    private fun letGoOfNumbers() {
        for ((key, record) in ledger.records()) if (!record.isCard && romOf(key)?.isStill(record.there) == false) ledger.setAside(key)
    }

    /** The games whose save this file was so far, by the records of this runner. */
    private fun recordedAt(path: String): List<Pair<RemoteRom, SaveRecord>> =
        ledger.records().mapNotNull { (key, record) -> if (record.isCard || !record.sourcePath.equals(path, ignoreCase = true)) null else romOf(key)?.let { it to record } }

    /**
     * The game a save is of (PR-MATCH-2): the game file here its emulator made it for. A save that was another game's, and has not
     * been written since that game's file made way for one of the same name, is still the other's: it was not made in this one.
     */
    private fun whose(save: LocalSave): Whose {
        val before = recordedAt(save.relativePath)
        val data by lazy { runCatching { save.file.readBytes() }.getOrNull() }
        fun knows(rom: RemoteRom) = data?.let { ledger.knows(keyOf(rom), it) } == true
        // What this file was at the last look; from before that was kept, what was recorded of it.
        val was = ledger.note(placeOf(save)) ?: before.filter { it.second.game != null }.maxByOrNull { it.second.syncedAtMillis ?: 0 }?.let { (rom, record) -> SaveNote(null, record.game!!, keyOf(rom)) }
        /** The game before it, whose save it still is. */
        fun ofBefore(): Whose = romOf(was!!.key)?.takeIf { ledger.record(was.key)?.game == was.game }?.let { Whose.Game(it, null) } ?: Whose.Nobody("Its game is not on this device.", null)
        /** Whose it is when another game had this name at the last look. Null when none had: then it is the save of the one that has it now. */
        fun other(game: HereGame): Whose? {
            if (was == null || game.signature == null || was.game == game.signature) return null
            // Of two files here with one code the save is each one's (PR-MATCH-2.6).
            if (was.game in games.sharing(save)) return null
            val bytes = data ?: return Whose.Nobody("It could not be read.", game, unsure = true)
            if (BackupLedger.sha256(bytes) == was.hash || ledger.madeIn(was.game, bytes)) return ofBefore()
            // Written since, but before the file of the game now here was: the game before it may have done that last.
            val file = File(game.path).takeIf { it.isFile } ?: return null
            return if (save.file.lastModified() < file.lastModified()) Whose.Nobody("It is not known which game this save was made in. It will be uploaded once this game has saved again.", game, unsure = true) else null
        }
        // Its game is not seen here under another name either.
        fun renamed(rom: RemoteRom) = where(rom) is Where.Here
        fun asSent(rom: RemoteRom) = data?.let { ledger.record(keyOf(rom))?.uploadedHash == BackupLedger.sha256(it) } == true
        // Its game is not seen, and a folder cannot be read now: that the game is gone is not concluded. As the server has it, the save is in step with the game
        // it was made in. Changed since, it waits until the games can be read (PR-MATCH-4.4). One that was no game's is left where it is, and nothing is said of it (PR-MATCH-4.5).
        fun judge(owner: Owner): Whose = if (owner is Owner.Unsure && owner.unseen) judge(Owner.Nobody).let { if (it is Whose.Game && !asSent(it.rom) && !renamed(it.rom)) Whose.Later(it.rom, null) else it } else when (owner) {
            is Owner.Of -> other(owner.game) ?: Whose.Game(owner.rom, owner.game)
            is Owner.Local -> other(owner.game) ?: Whose.Nobody("This game is not on the server.", owner.game, missing = true)
            // Not compared yet, but known not to be the game this file was the save of: it is kept as this one's own.
            is Owner.Unsure -> if (owner.arriving) { stillWriting = true; Whose.Later(null, owner.game, unsure = true) } else if (owner.game?.signature != null && was != null && was.game != owner.game.signature) other(owner.game) ?: Whose.Later(null, owner.game)
            else Whose.Later(was?.let { romOf(it.key) } ?: before.maxByOrNull { it.second.syncedAtMillis ?: 0 }?.first, owner.game)
            // The one this file has been the save of so far. With nothing recorded it is not known, and nobody's save is sent as somebody's.
            is Owner.Several -> owner.each.firstOrNull { one -> one is Owner.Of && before.any { it.first.id == one.rom.id } }?.let(::judge) ?: Whose.Nobody("Several games on this device have this name.", null)
            Owner.Nobody -> was?.let { note -> romOf(note.key)?.takeIf { ledger.record(note.key)?.game == note.game } }?.let { Whose.Game(it, null) } ?: before.let { all -> all.firstOrNull { knows(it.first) } ?: all.maxByOrNull { it.second.syncedAtMillis ?: 0 } }?.let { Whose.Game(it.first, null) } ?: Whose.Nobody("Its game was not found on this device.", null, leftOver = true)
        }
        return judge(games.owner(save))
    }

    /**
     * Whether a file in the place of this game's save may make way for it: it is the save of a game whose file is gone from
     * here, and the server has it just as it is.
     */
    private fun freeFor(rom: RemoteRom, target: File, savesRoot: File): Boolean {
        val whose = whose(localAt(target, savesRoot)) as? Whose.Game ?: return false
        if (whose.rom.id == rom.id) return true
        val record = ledger.record(keyOf(whose.rom)) ?: return false
        // Its game is gone from here, or is here under another name and has its save there.
        val left = when (where(whose.rom)) { Where.NotHere -> true; Where.Unknown -> false; is Where.Here -> record.sourcePath?.let { it != target.relativeTo(savesRoot).invariantSeparatorsPath && File(savesRoot, it).isFile } == true }
        return whose.game == null && left && record.uploadedHash != null && record.uploadedHash == runCatching { BackupLedger.sha256(target.readBytes()) }.getOrNull()
    }

    // ---- one game, save on the server but never on this device ----

    private fun arriving(rom: RemoteRom, server: RemoteSave, savesRoot: File, scan: ScanResult): GameStatus? {
        val key = keyOf(rom)
        fun status(state: GameState, detail: String, path: String? = null) =
            GameStatus(key, rom.nameNoExtension, rom.platform, path, state, detail)
        // The game is not on this device: its save waits on the server until it is.
        if (where(rom) !is Where.Here) return null
        if (!planning) (where(rom) as? Where.Here)?.game?.signature?.let { ledger.takeBack(key, it) }
        val target = placeFor(rom, server, savesRoot, scan, SaveScanner.extensionOf(server.fileName))
            ?: return status(GameState.WAITING_FOR_EMULATOR, "A save is on the server. It will arrive after this game is opened once here, which shows where its saves go.")
        if (!safeFileName(target.name)) return status(GameState.FAILED, "It cannot be put in place: the game's name on the server cannot be used as a file name here.")
        // Only where the emulator would open it for this game and for no other.
        if (!games.opens(rom, localAt(target, savesRoot))) return null
        // A save of this game is there already, whatever kept the look from it: it is compared, and never written over as one that is missing (PR-SAFE-1).
        unlisted(rom, target, savesRoot)?.let { return there(rom, it, onServer ?: mapOf(rom.id to server), pausedNow()) }
        // A file already sits where this save would go and is not this game's. It is written over only when nothing is lost by it.
        if (target.exists() && !freeFor(rom, target, savesRoot)) return null
        val relative = target.relativeTo(savesRoot).invariantSeparatorsPath
        if (planning) return status(GameState.RECEIVED, "The save on your server will be put here.", relative)
        val result = fetch(rom, target, key, server) { state, detail -> status(state, detail, relative) }
        // Where it went is recorded only once it is there, so a fetch that could not happen is tried again.
        if (result.state == GameState.RECEIVED) ledger.edit(key) { it.sourcePath = relative; it.title = rom.nameNoExtension }
        return result
    }

    /**
     * Where a game's save goes on this device: the folder the emulator will open it from, when that is
     * known. Otherwise this device's own layout answers: a saves folder kept flat takes the save at its
     * top, and a single folder already here for the game's system is the one used. One that was here before goes
     * back to where it was. With nothing here to go by, a save comes down where it went up: in the folder it sat in on the device that sent it, made here
     * if it is not there yet. Null when the server could not say which folder that was.
     */
    private fun placeFor(rom: RemoteRom, server: RemoteSave, savesRoot: File, scan: ScanResult, ending: String): File? {
        // Named as this device's game file is: that is the name the emulator looks for.
        val name = (stemHere(rom) ?: return null) + ending
        fun at(folder: String) = File(if (folder.isEmpty()) savesRoot else File(savesRoot, folder), name)
        opensFrom(rom)?.let { return at(it) }
        // Kept with its game: which core plays it is all that is not known, and nowhere else is tried.
        playsFrom?.takeIf { it.withGames }?.let { places ->
            val sent = runCatching { this.server.folderOf(server).orEmpty() }.getOrNull() ?: return null
            return places.unplayed(rom, sent)?.let(::at)
        }
        val layout = scan.layout.takeIf { it != SaveLayout.EMPTY } ?: emptyLayout
        if (layout == SaveLayout.FLAT) return File(savesRoot, name)
        // The folders RetroArch has made here, whether or not a save is in them yet: it makes a core's folder
        // the first time that core runs a game, and many games never write a save of their own.
        val here = (scan.saves.mapNotNull { it.folders.singleOrNull() } + savesRoot.listFiles().orEmpty().filter { it.isDirectory }.map { it.name }).distinct()
            .filter { Systems.canon(rom.platform) in Matcher.platformsOf(it, corePlatforms).orEmpty().map(Systems::canon) }
        if (layout == SaveLayout.BY_CORE && here.size == 1) return File(File(savesRoot, here.single()), name)
        // It was here before: it goes back to where it was.
        ledger.record(keyOf(rom))?.sourcePath?.let { return at(it.substringBeforeLast('/', "")) }
        // This device has not shown where, or shows more than one place: the save says where it was.
        val sent = runCatching { this.server.folderOf(server).orEmpty() }.getOrNull() ?: return null
        val parts = sent.split('/').filter { it.isNotEmpty() }
        if (parts.size > 3 || parts.any { !safeFolder(it) }) return null
        // One of this device's own folders under another spelling of the same name is that folder.
        val folder = parts.fold(savesRoot) { at, part -> at.listFiles().orEmpty().firstOrNull { it.isDirectory && it.name.equals(part, ignoreCase = true) } ?: File(at, part) }
        return File(folder, name)
    }

    private fun safeFolder(name: String): Boolean = safeFolderName(name)

    // ---- actions ----

    private fun send(
        rom: RemoteRom, save: LocalSave, key: String, captured: Captured, overwrite: Boolean,
        status: (GameState, String) -> GameStatus,
    ): GameStatus = sendOnce(rom, save, key, captured, overwrite, again = false, status)

    private fun sendOnce(
        rom: RemoteRom, save: LocalSave, key: String, captured: Captured, overwrite: Boolean, again: Boolean,
        status: (GameState, String) -> GameStatus,
    ): GameStatus {
        if (planning) return status(GameState.SENT, "Will be uploaded.")
        if (!stillHere(rom)) return status(GameState.WAITING_FOR_SERVER, CHANGED_GAME)
        // Content the server was sent before, sent again: this upload is a second copy of it.
        val sentBefore = captured.hash in ledger.record(key)?.uploadedHashes.orEmpty() && onServer?.containsKey(rom.id) != false
        ledger.edit(key) { it.pending = captured.hash }
        return when (val result = server.upload(rom, save.file.name, captured.data, filedUnder(rom, save), overwrite)) {
            is UploadResult.Stored -> {
                settle(key, captured.hash, RommClient.md5(captured.data))
                if (sentBefore) runCatching { server.pin(rom.id, result.saveId) }
                    .onFailure { log("${rom.nameNoExtension}: the copy sent again could not be set aside on the server, so it takes a place in the history there (${it.message ?: it.javaClass.simpleName})") }
                ledger.edit(key) { it.beforeFetch = null; if (it.replacedBy != captured.hash) { it.replacedHash = null; it.replacedBy = null } }
                moved("${rom.nameNoExtension}: uploaded", rom.id)
                status(GameState.SENT, "Uploaded.")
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

    private fun fetch(rom: RemoteRom, target: File, key: String, server: RemoteSave, byUser: Boolean = false, /** The save here as this look judged it, when there is one. */ was: ByteArray? = null, status: (GameState, String) -> GameStatus): GameStatus {
        // One that changed on another device, for a game that is not here now: it comes with the game (PR-MATCH-4).
        if (where(rom) !is Where.Here && !byUser) return status(GameState.EMPTY, "The game is not on this device. Its newer save is on the server.")
        if (planning) return status(GameState.RECEIVED, "A newer save on the server will replace the one here. The one here is kept first.")
        if (!mayWrite(target)) {
            return status(GameState.WAITING_FOR_EMULATOR, "A newer save is on the server. Close the emulator and it will be put in place.")
        }
        if (!stillHere(rom)) return status(GameState.WAITING_FOR_SERVER, CHANGED_GAME)
        val seen = target.takeIf { it.isFile }?.readBytes()
        if (was != null && seen?.contentEquals(was) != true) return written(status)
        val data = this.server.download(server)
        if (RommClient.md5(data) != server.md5) return status(GameState.FAILED, "The save downloaded from the server did not match what the server said it holds. Nothing was changed.")
        // The game was saved in while this was fetched: that save is looked at first, and never written over unseen (PR-SAFE-1, PR-SAFE-2).
        val now = target.takeIf { it.isFile }?.readBytes()
        if (now != null && !Suspicion.hasNoData(now) && seen?.contentEquals(now) != true) return written(status)
        // A file that was another game's save is in that game's history, not in this one's.
        val current = now?.takeIf { there -> others(rom, target).none { ledger.knows(it, there) } || ledger.knows(key, there) }
        if (current != null && !Suspicion.hasNoData(current) && Suspicion.hasNoData(data) && !byUser) {
            // Another device's copy is empty where this one has data: never put that in place by itself.
            val localHash = ledger.addVersion(key, current)
            return conflict(key, localHash, server, "The server's save for this game is empty, and this device's is not.", status)
        }
        // The way back, before anything is written.
        val replaced = current?.let { ledger.addVersion(key, it) }
        val run = running()
        ledger.edit(key) { it.beforeFetch = Agreed(it.uploadedHash, it.syncedMd5); it.replacedHash = replaced; it.replacedBy = null; it.replacedRun = run; it.replacedAtMillis = System.currentTimeMillis() }
        writeSafely(target, data)
        val hash = ledger.addVersion(key, data, server.madeAt)
        // The game whose save made way for this one has none here any more. It comes back with that game.
        for (other in others(rom, target)) ledger.edit(other) { it.leftWithGame = true; it.sourcePath = null }
        settle(key, hash, server.md5)
        moved("${rom.nameNoExtension}: newer save downloaded", rom.id)
        return status(GameState.RECEIVED, "Downloaded.")
    }

    private fun written(status: (GameState, String) -> GameStatus) = status(GameState.WRITING, "The save is still being written.").also { stillWriting = true }

    /** Whether the game's file here is the one it was compared as, read again now. A game that is not here is not asked about. */
    private fun stillHere(rom: RemoteRom): Boolean = ((where(rom) as? Where.Here)?.let { games.still(it.game.path) } != false).also { if (!it) stillWriting = true }

    /** The records of other games whose save this same file was. */
    private fun others(rom: RemoteRom, target: File): List<String> =
        root?.let { recordedAt(target.relativeTo(it).invariantSeparatorsPath) }.orEmpty().filter { it.first.id != rom.id }.map { keyOf(it.first) }

    private fun conflict(key: String, localHash: String, server: RemoteSave, reason: String, status: (GameState, String) -> GameStatus): GameStatus {
        if (planning) return status(GameState.CONFLICT, reason)
        if (ledger.record(key)?.conflict?.let { it.localHash == localHash && it.serverMd5 == server.md5 } != true) {
            ledger.edit(key) { it.conflict = Conflict(localHash, server.id, server.md5, reason, System.currentTimeMillis(), server.sizeBytes, server.madeAt) }
            log("${romOf(key)?.nameNoExtension ?: key}: $reason")
        }
        return status(GameState.CONFLICT, reason)
    }

    /** Records that this device and the server now hold the same save. */
    private fun settle(key: String, hash: String, serverMd5: String) {
        ledger.markUploaded(key, hash)
        val there = romOf(key)?.content
        ledger.edit(key) { it.syncedMd5 = serverMd5; it.conflict = null; it.picked = null; it.held = null; it.leftWithGame = false; it.there = there }
    }

    // ---- the user's decisions ----

    /**
     * The file this game's emulator reads now, which every decision and every restore is about: what is recorded may still be the one
     * from before the game's file was renamed, or from another folder (PR-MATCH-1, PR-SAFE-2). It need not be there yet. Null when nothing says where.
     */
    private fun readNow(rom: RemoteRom, record: SaveRecord, savesRoot: File): LocalSave? {
        root = savesRoot
        val scan = if (playsFrom?.withGames == true) SaveScanner.scan(savesRoot, BesideTree.DEPTH, anothers) else SaveScanner.scan(savesRoot, anothers = anothers)
        val copies = scan.saves.filter { (whose(it) as? Whose.Game)?.rom?.id == rom.id }
        val one = (if (copies.isEmpty()) null else followedCopy(rom, copies, null)) ?: record.sourcePath?.let { localAt(File(savesRoot, it), savesRoot) } ?: return null
        val stem = stemHere(rom) ?: return one
        val own = one.folders.joinToString("/"); val folder = opensFrom(rom) ?: own
        val named = games.opens(rom, one) && !(games.byInside(one) && ledger.record(keyOf(rom))?.byFile == true)
        if (named && folder.equals(own, ignoreCase = true)) return one
        val name = (if (named) one.stem else stem) + "." + one.file.name.substringAfterLast('.')
        return localAt(File(if (folder.isEmpty()) savesRoot else File(savesRoot, folder), name), savesRoot).takeIf { safeFileName(name) && games.opens(rom, it) } ?: one
    }

    /** Puts [data] where the emulator reads it. What is there is kept first. The record goes by this file from then on. */
    private fun putNow(key: String, save: LocalSave, data: ByteArray) {
        if (save.file.isFile) save.file.readBytes().let { there -> if (!Suspicion.hasNoData(there)) ledger.addVersion(key, there) }
        ledger.addVersion(key, data)
        writeSafely(save.file, data)
        check(save.file.readBytes().contentEquals(data)) { "the save could not be put in place" }
        ledger.edit(key) { it.sourcePath = save.relativePath }
    }

    /**
     * Carries out a decision for this device's save. It is about the very save the player was shown, [shown], by its contents and never by
     * the name of a file (PR-SAFE-2): that one is sent, and the emulator's file holds it, in the place of one from before it alone. A save made
     * since is not sent in its place and not written over, whether it is kept already or not: [since] says what becomes of it.
     */
    private fun withShown(rom: RemoteRom, key: String, record: SaveRecord, shown: String?, savesRoot: File, since: (LocalSave, Captured) -> GameStatus, act: (LocalSave, Captured) -> GameStatus): GameStatus {
        val save = readNow(rom, record, savesRoot) ?: return gone(rom, key)
        val here = save.file.takeIf { it.isFile }?.readBytes()
        if (here == null && shown == null) return gone(rom, key)
        val other = here != null && shown != null && BackupLedger.sha256(here) != shown
        if (here != null && !other || other && !Suspicion.hasNoData(here!!) && !ledger.wasBefore(key, BackupLedger.sha256(here), shown!!)) {
            val captured = ledger.capture(key, save.file, save.relativePath) ?: return writing(rom, key, record)
            return if (shown == null || captured.hash == shown) act(save, captured) else since(save, captured)
        }
        val data = runCatching { ledger.readVersion(key, shown!!) }.getOrNull() ?: return if (here == null) gone(rom, key) else changed(rom, key, record)
        if (!mayWrite(save.file)) return statusOf(rom, key, record, GameState.WAITING_FOR_EMULATOR, "Close the emulator first, then try again.")
        putNow(key, save, data)
        return act(save, Captured(shown!!, data, isNew = false))
    }

    /** A held change is real progress after all: send it. */
    fun sendHeld(key: String, savesRoot: File): GameStatus = decide(key) { rom, record ->
        val held = record.held?.hash ?: return@decide changed(rom, key, record)
        withShown(rom, key, record, held, savesRoot, since = { _, _ -> changed(rom, key, record) }) { save, captured ->
            // It is progress from here on, also while the server does not answer.
            ledger.edit(key) { it.held = null; it.pending = captured.hash }
            try { send(rom, save, key, captured, overwrite = false) { state, detail -> statusOf(rom, key, record, state, detail).copy(path = save.relativePath) } }
            catch (error: Exception) { if (silent(error)) statusOf(rom, key, record, GameState.WAITING_FOR_SERVER, PICK_KEPT).copy(stop = Stop.NO_ANSWER) else throw error }
        }
    }

    /** A held change is a mistake: put the last synced save back on the device. The held version stays in history. */
    fun restoreEarlier(key: String, savesRoot: File): GameStatus = decide(key) { rom, record ->
        val earlier = record.uploadedHash ?: return@decide statusOf(rom, key, record, GameState.FAILED, "There is no earlier save to restore.")
        val save = readNow(rom, record, savesRoot) ?: return@decide gone(rom, key)
        if (!mayWrite(save.file)) return@decide statusOf(rom, key, record, GameState.WAITING_FOR_EMULATOR, "Close the emulator first, then try again.")
        putNow(key, save, ledger.readVersion(key, earlier))
        ledger.edit(key) { it.held = null }
        moved("${rom.nameNoExtension}: earlier save restored", rom.id)
        statusOf(rom, key, record, GameState.IN_SYNC, "The earlier save was restored.")
    }

    /** In a conflict, this device's save wins. The server keeps its own as an earlier version. */
    fun keepMine(key: String, savesRoot: File): GameStatus = decide(key) { rom, record ->
        val open = record.conflict
        fun changedBoth(captured: Captured, theirs: RemoteSave) = conflict(key, captured.hash, theirs, "The save here and the one on your server both changed since they last matched. " + sides(captured.data, theirs)) { state, detail -> statusOf(rom, key, record, state, detail) }
        withShown(rom, key, record, open?.localHash ?: record.held?.hash, savesRoot, since = { _, captured -> now()?.get(rom.id)?.let { changedBoth(captured, it) } ?: changed(rom, key, record) }) { save, captured ->
            // The user chose between the saves they were shown. Another device has sent one since: it is shown first (PR-SAFE-2).
            val shown = open?.serverMd5
            val theirs = (now() ?: return@withShown kept(rom, key, record, shown?.let { Picked(captured.hash, it, mine = true) }))[rom.id]
            if (shown != null && theirs != null && theirs.md5 != shown && theirs.md5 != RommClient.md5(captured.data)) return@withShown changedBoth(captured, theirs)
            val pick = theirs?.let { Picked(captured.hash, it.md5, mine = true) }
            ledger.edit(key) { it.conflict = null; it.picked = pick }
            try { send(rom, save, key, captured, overwrite = true) { state, detail -> statusOf(rom, key, record, state, detail).copy(path = save.relativePath) } }
            catch (error: Exception) { if (silent(error)) kept(rom, key, record, pick) else throw error }
        }
    }

    /** In a conflict, the server's save wins. This device's version is kept in history first. */
    fun takeTheirs(key: String, savesRoot: File): GameStatus = decide(key) { rom, record ->
        val save = readNow(rom, record, savesRoot) ?: return@decide gone(rom, key)
        val here = save.file.takeIf { it.isFile }?.let { BackupLedger.sha256(it.readBytes()) }
        val server = (now() ?: return@decide kept(rom, key, record, record.conflict?.let { open -> here?.let { Picked(it, open.serverMd5) } }))[rom.id] ?: return@decide statusOf(rom, key, record, GameState.FAILED, "The server no longer has a save for this game.")
        val pick = here?.let { hash -> Picked(hash, server.md5) }
        ledger.edit(key) { it.conflict = null; it.picked = pick }
        try {
            fetch(rom, save.file, key, server, byUser = true) { state, detail -> statusOf(rom, key, record, state, detail).copy(path = save.relativePath) }
                .also { if (it.state == GameState.RECEIVED) ledger.edit(key) { one -> one.sourcePath = save.relativePath } }
        } catch (error: Exception) { if (silent(error)) kept(rom, key, record, pick) else throw error }
    }

    private fun silent(error: Exception): Boolean = answerOf(error).let { it == Answer.NONE || it == Answer.ERROR }
    /** The saves the server has now; null while it does not answer. */
    private fun now(): Map<Long, RemoteSave>? = try { server.currentSaves() } catch (error: Exception) { if (silent(error)) null else throw error }

    /** The server does not answer: the [pick] is kept, and carried out by the look that has its answer, if neither save has changed by then (PR-SAFE-2). */
    private fun kept(rom: RemoteRom, key: String, record: SaveRecord, pick: Picked?): GameStatus {
        if (pick != null) ledger.edit(key) { it.conflict = null; it.picked = pick }
        return statusOf(rom, key, record, if (pick == null) GameState.FAILED else GameState.WAITING_FOR_SERVER, PICK_KEPT).copy(stop = Stop.NO_ANSWER)
    }

    /**
     * Puts an earlier version from this device's history back, and makes it the save everywhere. The
     * version it replaces is kept in history first.
     */
    fun restoreVersion(key: String, hash: String, savesRoot: File): GameStatus = decide(key) { rom, record ->
        val save = readNow(rom, record, savesRoot) ?: return@decide statusOf(rom, key, record, GameState.FAILED, "It is not known where this game's save goes on this device.")
        if (!mayWrite(save.file)) return@decide statusOf(rom, key, record, GameState.WAITING_FOR_EMULATOR, "Close the emulator first, then try again.")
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
                    log("${rom.nameNoExtension}: the save on your server was kept in history before the restore")
                }
            }
        }
        val before = save.file.takeIf { it.isFile }?.readBytes()?.takeIf { !Suspicion.hasNoData(it) }?.let(BackupLedger::sha256)?.takeIf { it != hash }
        val run = running()
        putNow(key, save, data)
        ledger.edit(key) { it.held = null; it.conflict = null; it.declined.remove(hash) }
        // The game may still be open behind this app, with the progress of before in memory: what that run writes is held against it, as after a save that arrived (PR-SYNC-2).
        ledger.edit(key) { it.replacedHash = before; it.replacedBy = hash; it.replacedRun = run; it.replacedAtMillis = System.currentTimeMillis() }
        moved("${rom.nameNoExtension}: an earlier save was restored at your request", rom.id)
        // The user chose this version, so it is sent as the current save without being judged.
        val captured = Captured(hash, data, isNew = false)
        val result = runCatching { send(rom, save, key, captured, overwrite = true) { state, detail -> statusOf(rom, key, record, state, detail).copy(path = save.relativePath) } }
            .getOrElse { statusOf(rom, key, record, GameState.WAITING_FOR_SERVER, "Restored on this device. It will be uploaded when the server can be reached.") }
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

    // ---- helpers ----

    private inline fun decide(key: String, action: (RemoteRom, SaveRecord) -> GameStatus): GameStatus {
        val rom = romOf(key) ?: return GameStatus(key, key, null, null, GameState.FAILED, "This game is no longer on the server.")
        val record = ledger.record(key) ?: return GameStatus(key, rom.nameNoExtension, rom.platform, null, GameState.FAILED, "Nothing is recorded for this game.")
        return try {
            action(rom, record)
        } catch (error: Exception) {
            statusOf(rom, key, record, GameState.FAILED, plainly(error) + ".").copy(stop = Stop.of(error))
        }
    }

    private inline fun safely(rom: RemoteRom, path: String?, action: () -> GameStatus): GameStatus = try {
        action()
    } catch (error: Exception) {
        log("${rom.nameNoExtension}: ${plainly(error)}")
        GameStatus(keyOf(rom), rom.nameNoExtension, rom.platform, path, GameState.FAILED, plainly(error) + ".").copy(stop = Stop.of(error))
    }

    private fun statusOf(rom: RemoteRom, key: String, record: SaveRecord, state: GameState, detail: String) =
        GameStatus(key, rom.nameNoExtension, rom.platform, record.sourcePath, state, detail)

    private fun gone(rom: RemoteRom, key: String) =
        GameStatus(key, rom.nameNoExtension, rom.platform, null, GameState.WAITING_FOR_SERVER, "The save is no longer on this device. It will be put back.")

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

    private fun keyOf(rom: RemoteRom): String = keyPrefix + rom.id

    /**
     * What a save with no game yet is recorded under: its path, and for any emulator but RetroArch its
     * emulator's own mark before that. Two emulators may each hold a save of the same name for a game
     * that is not on the server; their histories must not run together.
     */
    private fun looseKey(save: LocalSave): String = if (keyPrefix == "rom:") save.relativePath else keyPrefix + save.relativePath

    private fun romOf(key: String): RemoteRom? = key.takeIf { it.startsWith(keyPrefix) }?.removePrefix(keyPrefix)?.toLongOrNull()?.let(romsById::get)

    /** The server hash the two sides last agreed on; worked out from history for records made before it was kept. */
    private fun baselineMd5(key: String, record: SaveRecord): String? = record.syncedMd5
        ?: record.uploadedHash?.let { hash -> runCatching { RommClient.md5(ledger.readVersion(key, hash)) }.getOrNull() }

    /**
     * Which of a game's files here is its save: the one in the folder the emulator played it from, else the
     * one followed so far, else the one in the folder its system is played from. Null when several differ and
     * nothing tells them apart.
     */
    private fun followedCopy(rom: RemoteRom, copies: List<LocalSave>, remote: Map<Long, RemoteSave>?): LocalSave? {
        // The emulator opens the one named as the game's file is now. One left from before that file was renamed is not played on.
        val stem = stemHere(rom)
        val all = copies
        writtenBeside(rom, all)?.let { return it }
        val record = ledger.record(keyOf(rom))
        val own = if (record?.byFile == false) all.filter { it.relativePath.equals(record.sourcePath, ignoreCase = true) } else emptyList()
        @Suppress("NAME_SHADOWING") val copies = own.ifEmpty { all.filter { it.stem.equals(stem, ignoreCase = true) } }.ifEmpty { all }
        fun at(folder: String?) = folder?.let { copies.firstOrNull { copy -> copy.folders.joinToString("/").equals(it, ignoreCase = true) } }
        at(playedIn(rom))?.let { return it }
        if (copies.size == 1) return copies.single()
        val known = ledger.sourcePath(keyOf(rom)) ?: copies.firstOrNull { ledger.record(looseKey(it)) != null }?.relativePath
        copies.firstOrNull { it.relativePath == known }?.let { return it }
        at(playsFrom?.system(rom))?.let { return it }
        // Files that are the same save, or one that is the server's, leave nothing to tell apart.
        val sums = copies.associateWith { runCatching { RommClient.md5(it.file.readBytes()) }.getOrNull() }
        return copies.firstOrNull { sums[it] != null && sums[it] == remote?.get(rom.id)?.md5 } ?: copies.first().takeIf { sums.values.distinct().size == 1 }
    }

    /**
     * A game in an archive is saved under the archive's name or under the name of what is in it, as it was opened. The one that
     * was followed is as the app left it, and the other was written since and holds something new: that one is played on.
     */
    private fun writtenBeside(rom: RemoteRom, copies: List<LocalSave>): LocalSave? {
        if (copies.size < 2 || copies.none(games::byInside)) return null
        val key = keyOf(rom)
        val before = ledger.sourcePath(key)?.let { path -> copies.firstOrNull { it.relativePath.equals(path, ignoreCase = true) } } ?: return null
        if (!ledger.knows(key, before.file.readBytes())) return null
        return copies.filter { !it.stem.equals(before.stem, ignoreCase = true) && games.byInside(it) != games.byInside(before) && it.file.lastModified() > before.file.lastModified() }
            .filter { val data = it.file.readBytes(); !Suspicion.hasNoData(data) && !ledger.knows(key, data) }.singleOrNull()
    }

    /** Notes which of the two names a game in an archive is saved under: see [SaveRecord.byFile]. */
    private fun noteName(rom: RemoteRom, save: LocalSave) {
        if (planning) return
        val key = keyOf(rom); val record = ledger.record(key)
        val byFile = when {
            save.stem.equals(stemHere(rom), ignoreCase = true) -> true
            // Written beside the one that was followed until now.
            games.byInside(save) && record?.sourcePath?.let { !it.equals(save.relativePath, ignoreCase = true) && it.substringAfterLast('/').substringBeforeLast('.').equals(stemHere(rom), ignoreCase = true) } == true -> false
            else -> return
        }
        if (record != null && record.byFile != byFile) ledger.edit(key) { it.byFile = byFile }
    }

    /**
     * The game's record, when the file it was in step with is gone and what is left are other files of it: old copies in
     * the folders of cores used before. The save is missing then, whatever they are. It is not when one of them is that
     * same save (it was moved), when the game is played from there now, or when a single one holds something new.
     */
    private fun lostOf(rom: RemoteRom, copies: List<LocalSave>, followed: LocalSave?): SaveRecord? {
        val key = keyOf(rom)
        val record = ledger.record(key)?.takeIf { it.uploadedHash != null } ?: return null
        val source = record.sourcePath ?: return null
        if (copies.any { it.relativePath.equals(source, ignoreCase = true) }) return null
        if (followed != null && playedIn(rom)?.equals(followed.folders.joinToString("/"), ignoreCase = true) == true) return null
        val agreed = runCatching { ledger.readVersion(key, record.uploadedHash!!) }.getOrNull() ?: return null
        // Its game was given another name, and the save is still there under the one before: it is taken along, not fetched (PR-MATCH-1).
        if (root?.let { runCatching { File(it, source).takeIf(File::isFile)?.readBytes() }.getOrNull() }?.let { Suspicion.sameSave(it, agreed) || ledger.wasSince(key, BackupLedger.sha256(it), record.uploadedHash!!) } == true) return null
        val left = copies.map { runCatching { it.file.readBytes() }.getOrNull() ?: return null }
        if (left.any { Suspicion.sameSave(it, agreed) }) return null
        // One of them was made after what was agreed on, and is kept but not sent yet: that is the save, and nothing is missing.
        if (left.any { ledger.wasSince(key, BackupLedger.sha256(it), record.uploadedHash!!) }) return null
        return record.takeIf { followed == null || left.all { ledger.knows(key, it) } }
    }

    companion object {
        /** What a save of no known game was when it was first seen is noted under this. */
        const val LEFT = "left:"
        /** Unchanged since the two last agreed, and the server did not say what it has now. */
        const val NOT_ASKED = "Up to date when the server was last reached."
        /**
         * Whether a save kept here may go to the server without its file: nothing waits for the player about it, and [rom] is the very game
         * it was made in, by the signature of the game's file here, or, with that gone, by what the server's file was when the two last agreed.
         */
        internal fun owes(ledger: BackupLedger, key: String, rom: RemoteRom, where: Where): Boolean {
            val record = ledger.record(key) ?: return false
            if (record.conflict != null || record.held != null) return false
            return when (where) { is Where.Here -> record.game != null && where.game.signature == record.game; Where.NotHere -> record.there != null && rom.isStill(record.there); Where.Unknown -> false }
        }

        /** For the record: what was picked waits for the server. */
        const val PICK_KEPT = "The server could not be reached. The choice is kept, and carried out once it answers."

        fun keyFor(rom: RemoteRom): String = "rom:${rom.id}"

        /**
         * Puts [data] at [target] so that a crash or a kill leaves either the old file or the new one,
         * never a part of each: written beside the target, checked, then moved over it.
         */
        /** What is said of a version the user decided against sending. */
        private const val CHANGED_GAME = "The game's file on this device has changed. It is compared with the server's first."
        const val KEPT_HERE = "You kept the earlier save on the server; this version stays on this device only."

        fun writeSafely(target: File, data: ByteArray) {
            target.parentFile?.mkdirs()
            // Said before as well as after: whoever watches the folder hears of the write while it is made.
            OwnWrites.wrote(target.path, data)
            val staged = File(target.parentFile, target.name + OwnWrites.STAGED)
            // Forced to storage before the swap, so a power cut cannot leave a short file under the real name.
            java.io.FileOutputStream(staged).use { out -> out.write(data); out.fd.sync() }
            check(staged.length() == data.size.toLong() && staged.readBytes().contentEquals(data)) { "the staged copy did not match" }
            Files.move(staged.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            OwnWrites.wrote(target.path, data)
        }
    }
}

/** A file name that can only ever mean one file in the folder it is made in. Names come from the server; none is trusted to be one. */
fun safeFileName(name: String): Boolean =
    name.isNotBlank() && name.length <= 255 && name != "." && name != ".." && name.none { it == '/' || it == '\\' || it.code < 32 }

/** A folder name that can only ever mean one folder directly below the folder it is made in. */
internal fun safeFolderName(name: String): Boolean =
    name.isNotBlank() && name.length <= 100 && name != "." && name != ".." && name.trim() == name && name.none { it in "/\\:*?\"<>|" || it.code < 32 }
