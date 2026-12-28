package io.github.anakin06labs.pixelrelay.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** What to do with a save file found on the device. */
sealed interface Decision {
    /** The file is still being written to; look again later. */
    data object Wait : Decision

    /** The same content was already backed up, or is already waiting for a decision. */
    data object Nothing : Decision

    /** Back this content up. Call [BackupLedger.markUploaded] once the server has it. */
    data class Upload(val hash: String) : Decision

    /** The change looks like a restart or a damaged save. It is kept on the device and not uploaded. */
    data class Hold(val hash: String, val reasons: List<String>) : Decision
}

@Serializable
data class SaveVersion(
    val hash: String,
    val sizeBytes: Long,
    /** When this app first saw the version, by the device clock. For display only. */
    val seenAtMillis: Long,
    /** The server's hash of it, where that is of another form than the one kept here: a save on a memory card. */
    var serverMd5: String? = null,
)

@Serializable
data class HeldChange(val hash: String, val reasons: List<String>, val heldAtMillis: Long)

/** The versions of a save that are always kept. */
/** How long after a change was read in seconds the next one is again. */
const val RESTED_MILLIS = 10 * 60_000L
const val FEWEST_VERSIONS = 5

@Serializable
data class SaveRecord(
    val versions: MutableList<SaveVersion> = mutableListOf(),
    /** Hash of the last version the server confirmed. */
    var uploadedHash: String? = null,
    var held: HeldChange? = null,
    /** Hashes the user chose not to back up. They stay in history and are not asked about again. */
    val declined: MutableList<String> = mutableListOf(),
    /** Every hash the server has confirmed, oldest first. A save that returns to one of these went backwards. */
    val uploadedHashes: MutableList<String> = mutableListOf(),
    /** What this device and the same server had agreed on while the saves were in another folder, oldest first. */
    var agreedBefore: List<String> = emptyList(),
    /** The same for each save without the empty space at its end, which may be there one time and not the next. */
    val uploadedData: MutableList<String> = mutableListOf(),
    /** A version chosen for upload that the server has not confirmed yet, so a failed upload is retried. */
    var pending: String? = null,
    /** Where the save was last found below the saves folder. A game's save can move when settings change. */
    var sourcePath: String? = null,
    /** The server's hash (MD5) of the save when this device and the server last agreed. */
    var syncedMd5: String? = null,
    /** When this device and the server came to hold the same save, sent or fetched. Null for one last synced by an earlier version. */
    var syncedAtMillis: Long? = null,
    /** Both this device and the server changed the save; waiting for the user to pick one. */
    var conflict: Conflict? = null,
    /** The save went together with its game: nothing is asked, and with the game it comes back (PR-SCREEN-2). */
    var leftWithGame: Boolean = false,
    /** The game's name, for showing a save that is no longer on the device. */
    var title: String? = null,
    /** True for a game on a shared memory card. Those records belong to the card sync, not the file sync. */
    var onCard: Boolean = false,
    /**
     * The hash of the device's version that a fetch last replaced, until this device next sends. A change
     * that turns up afterward and is closer to this than to the fetched save came from a game that was
     * still open, when its emulator was running as the save was put in place.
     */
    var replacedHash: String? = null,
    /** That run of the emulator, and when the save was put in place: started again since, it opened the new save (PR-SYNC-2). */
    var replacedRun: String? = null,
    var replacedAtMillis: Long? = null,
    /** What the two had agreed on before the last fetch, for when what was fetched turns out not to be in its place. */
    var beforeFetch: Agreed? = null,
    /** A version older than the last one, which the save went back to and has not left since (PR-SAFE-3). */
    var backTo: String? = null,
    /** The signature of the game this save was made for, as it was on this device then. Null for one recorded before that was kept. */
    var game: String? = null,
    /** What the server's file of that game was when the two last agreed, see [RemoteRom.content]. */
    var there: String? = null,
) {
    /** True for a game on a shared memory card, including records made before [onCard] existed. */
    val isCard: Boolean get() = onCard || sourcePath?.let { it.endsWith(".ps2", ignoreCase = true) || it.endsWith("memory card") } == true
}

/** What this device and the server had agreed on: the version here, and the server's hash of it. */
@Serializable
data class Agreed(val hash: String?, val serverMd5: String?)

@Serializable
data class Conflict(
    /** Hash of this device's version, as kept in history. */
    val localHash: String,
    val serverSaveId: Long,
    val serverMd5: String,
    val reason: String,
    val sinceMillis: Long,
)

/** A settled copy of a save file, already stored in history. */
class Captured(val hash: String, val data: ByteArray, val isNew: Boolean)

/** One look at a file whose time cannot be trusted, kept so a second identical look can confirm it is quiet. */
@Serializable
data class Look(val sizeBytes: Long, val modifiedMillis: Long, val firstSeenAtMillis: Long)

@Serializable
private data class LedgerState(
    val saves: MutableMap<String, SaveRecord> = mutableMapOf(),
    val looks: MutableMap<String, Look> = mutableMapOf(),
    /** The save files here as they were at the last look, by where they are. */
    val files: MutableMap<String, SaveNote> = mutableMapOf(),
)

/**
 * What a save file was at the last look, and the game it was then the save of (PR-MATCH-2). An emulator goes by a name or a code,
 * and another game can come to have either: a file that has not been written since is still the save of the game before.
 */
@Serializable
data class SaveNote(val hash: String?, /** The signature of the game. */ val game: String, /** What the save was recorded under. */ val key: String)

/**
 * The device's own record of every save version it has seen, and of what the
 * server has.
 *
 * Rules:
 * - A version is copied into [directory] before anything else happens to it.
 *   Only the newest few are kept; one the server holds or one waiting for a
 *   decision is never dropped.
 * - A save is never changed on the device.
 * - File time is used only to tell whether a file is still being written. It
 *   never decides whether a save is newer or better. A file time ahead of the
 *   device clock is not trusted at all: the file is quiet once two looks, a
 *   quiet period apart, find it unchanged.
 * - A save is followed by its game, not by where the file sits, so moving it
 *   does not make it look new.
 * - A save that goes back to a version already backed up is a step backwards
 *   and is held, never uploaded as progress.
 * - A change that looks like a restart is held until the user decides.
 */
class BackupLedger(
    private val directory: File,
    private val settings: SuspicionSettings = SuspicionSettings(),
    private val quietMillis: Long = 60_000,
    private val clock: () -> Long = System::currentTimeMillis,
    /** The wait for a save that has not been read for [RESTED_MILLIS]: seconds, in the app. See [waitFor]. */
    private val soonMillis: Long = quietMillis,
    /** How many versions of each save are kept. Never fewer than [FEWEST_VERSIONS], whatever is asked for. */
    private val maxVersions: () -> Int = { FEWEST_VERSIONS },
) {
    private val stateFile = File(directory, "ledger.json")
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    /** True when the record on disk could not be read and a fresh one was started. The caller should re-check everything. */
    var recovered: Boolean = false
        private set

    /** The caller has dealt with a rebuilt record. */
    fun recoveryHandled() { recovered = false }

    private val state: LedgerState = load()

    private fun load(): LedgerState {
        if (!stateFile.isFile) return LedgerState()
        return try {
            json.decodeFromString(LedgerState.serializer(), stateFile.readText())
        } catch (error: Exception) {
            // A cut-off write must not lock the app out for good: set the damaged file aside and start again.
            runCatching { stateFile.renameTo(File(directory, "ledger.damaged-${clock()}.json")) }
            recovered = true
            LedgerState()
        }
    }

    /**
     * Looks at a save file and decides what to do with it. [key] identifies the game's save on this
     * device; [sourcePath] is where the file was found, remembered for showing to the user.
     */
    @Synchronized
    fun consider(key: String, file: File, sourcePath: String? = null): Decision {
        val size = file.length()
        val modified = file.lastModified()
        if (!quiet(key, size, modified)) return Decision.Wait
        val data = file.readBytes()
        // The file changed while it was being read: this copy may be half old and half new.
        if (file.length() != size || file.lastModified() != modified) return Decision.Wait
        val hash = sha256(data)
        // A file with no data in it, for a game never backed up, is not a save yet. Nothing is recorded.
        if (state.saves[key]?.uploadedHash == null && Suspicion.hasNoData(data)) {
            if (state.saves[key]?.held != null) { state.saves[key]?.held = null; persist() }
            return Decision.Nothing
        }
        // The save as it was agreed, in the place it was in: nothing is new, and the records are not written out again for it (PR-SYNC-6).
        state.saves[key]?.let { known ->
            if ((sourcePath == null || known.sourcePath == sourcePath) && known.versions.any { it.hash == hash } && (hash == known.uploadedHash || hash in known.declined)) return Decision.Nothing
        }
        val record = state.saves.getOrPut(key) { SaveRecord() }
        if (sourcePath != null) record.sourcePath = sourcePath

        // A save found here was made when its file was last written, not when this app first read it (PR-SCREEN-2).
        if (record.versions.none { it.hash == hash }) { storeVersion(record, key, hash, data, modified.takeIf { it > 0 }); changeRead(key, modified) }

        val decision = when {
            hash == record.uploadedHash || hash in record.declined -> Decision.Nothing
            record.held?.hash == hash && record.uploadedHash != null -> Decision.Nothing
            // Chosen for upload on an earlier run that did not reach the server: try again.
            hash == record.pending -> Decision.Upload(hash)
            hash in record.uploadedHashes -> {
                val reasons = listOf("the save went back to an earlier version that was already backed up")
                record.held = HeldChange(hash, reasons, clock())
                Decision.Hold(hash, reasons)
            }
            else -> {
                // With no earlier backup there is nothing the upload could replace, so nothing to hold.
                val previous = record.uploadedHash
                val reasons = if (previous == null) emptyList()
                else Suspicion.reasons(readVersion(key, previous), data, settings)
                if (reasons.isEmpty()) {
                    record.held = null
                    record.pending = hash
                    Decision.Upload(hash)
                } else {
                    record.held = HeldChange(hash, reasons, clock())
                    Decision.Hold(hash, reasons)
                }
            }
        }
        persist()
        return decision
    }

    /**
     * Reads a save once it has stopped changing and stores it in history, without deciding anything.
     * Returns null while the file is still being written, unless it is wanted [asItIs], for showing and nothing else.
     */
    @Synchronized
    fun capture(key: String, file: File, sourcePath: String? = null, title: String? = null, asItIs: Boolean = false): Captured? {
        val size = file.length()
        val modified = file.lastModified()
        if (!asItIs && !quiet(key, size, modified)) {
            // Changed a moment ago. When it is exactly the save this device and the server last agreed on, it is
            // one this app has just put in place, not one still being written: nothing is owed a wait. A file
            // caught half written cannot be that save, so anything else still waits.
            val agreed = state.saves[key]?.uploadedHash ?: return null
            val fresh = runCatching { file.readBytes() }.getOrNull() ?: return null
            if (file.length() != size || file.lastModified() != modified || sha256(fresh) != agreed) return null
            return Captured(agreed, fresh, false)
        }
        val data = file.readBytes()
        if (file.length() != size || file.lastModified() != modified) return null
        val record = state.saves.getOrPut(key) { SaveRecord() }
        if (sourcePath != null) record.sourcePath = sourcePath
        if (title != null) record.title = title
        val hash = sha256(data)
        val isNew = record.versions.none { it.hash == hash }
        // The same save with other empty space at its end is the version already kept, not one more.
        val twin = if (isNew) record.versions.lastOrNull { version -> version.sizeBytes != data.size.toLong() && runCatching { Suspicion.sameSave(readVersion(key, version.hash), data) }.getOrDefault(false) } else null
        // Not the last one of them, and no newer: the save went back. That stands until another is made.
        if (!asItIs) record.backTo = if (twin != null || isNew) null else if (hash != record.versions.last().hash) hash else record.backTo
        if (twin != null) { touch(record, twin.hash); persist(); return Captured(twin.hash, data, false) }
        if (isNew) { storeVersion(record, key, hash, data, modified.takeIf { it > 0 }); changeRead(key, modified) } else touch(record, hash)
        persist()
        return Captured(hash, data, isNew)
    }

    /** Adds bytes that did not come from this device's file, such as a save fetched from the server. */
    @Synchronized
    fun addVersion(key: String, data: ByteArray, madeAt: Long? = null): String {
        val record = state.saves.getOrPut(key) { SaveRecord() }
        val hash = sha256(data)
        // When it was made is the server's own time for a save that was downloaded: arriving is not playing.
        if (record.versions.none { it.hash == hash }) storeVersion(record, key, hash, data, madeAt) else touch(record, hash)
        persist()
        return hash
    }

    /** A version seen again counts as recent, so it is not the next one dropped. */
    private fun touch(record: SaveRecord, hash: String) {
        val index = record.versions.indexOfFirst { it.hash == hash }
        if (index >= 0 && index != record.versions.lastIndex) record.versions += record.versions.removeAt(index)
    }

    /** Changes a save's record and writes the ledger. Creates the record when there is none. */
    @Synchronized
    /** Drops everything recorded about one save, and the versions kept of it. For a record that was filed wrongly. */
    fun remove(key: String) {
        if (state.saves.remove(key) == null) return
        runCatching { historyFolder(key).deleteRecursively() }
        persist()
    }

    @Synchronized
    fun edit(key: String, change: (SaveRecord) -> Unit) {
        change(state.saves.getOrPut(key) { SaveRecord() })
        persist()
    }

    /**
     * What was fetched for this save is not in its place: the emulator wrote a save of its own there first. What was agreed
     * before the fetch holds again, so that the two are held against each other as they are (PR-SAFE-2).
     */
    @Synchronized
    fun notPlaced(key: String) {
        val record = state.saves[key] ?: return
        record.uploadedHash = record.beforeFetch?.hash
        record.syncedMd5 = record.beforeFetch?.serverMd5
        record.beforeFetch = null; record.replacedHash = null; record.pending = null
        persist()
    }

    /**
     * The version made here that the server never had, when that is the last one there is: what a save that is missing comes back
     * as (PR-SYNC-4). Not one the user decided about, one that is held, or one that holds nothing.
     */
    @Synchronized
    fun unsent(key: String): String? {
        val record = state.saves[key] ?: return null
        val last = record.versions.lastOrNull()?.hash ?: return null
        if (last == record.uploadedHash || last in record.uploadedHashes || last in record.agreedBefore || last in record.declined || last == record.held?.hash) return null
        return last.takeIf { runCatching { !Suspicion.hasNoData(readVersion(key, it)) }.getOrDefault(false) }
    }

    /** Keeps the memory card a version was on beside it, [card] being asked for only when it is not kept yet. */
    @Synchronized
    fun keepCard(key: String, hash: String, card: () -> ByteArray) {
        if (state.saves[key]?.versions?.any { it.hash == hash } != true || cardFile(key, hash).isFile) return
        val packed = java.io.ByteArrayOutputStream().also { out -> java.util.zip.GZIPOutputStream(out).use { it.write(card()) } }.toByteArray()
        replaceFile(cardFile(key, hash), packed)
    }

    /** The memory card a version was on, holding that game's save. Null when none was kept. */
    fun cardWith(key: String, hash: String): ByteArray? = cardFile(key, hash).takeIf { it.isFile }?.let { file -> runCatching { java.util.zip.GZIPInputStream(file.inputStream()).use { it.readBytes() } }.getOrNull() }
    fun hasCard(key: String, hash: String): Boolean = cardFile(key, hash).isFile

    /** What the save file at a place was at the last look. */
    @Synchronized
    fun note(place: String): SaveNote? = state.files[place]

    @Synchronized
    fun setNote(place: String, note: SaveNote) { if (state.files[place] != note) { state.files[place] = note; persist() } }

    /** True when exactly these bytes are a version of a save made in the game of this signature. */
    @Synchronized
    fun madeIn(game: String, data: ByteArray): Boolean = sha256(data).let { hash -> state.saves.values.any { record -> record.game == game && (hash in record.uploadedHashes || record.versions.any { it.hash == hash }) } }

    /**
     * The server's number of a game no longer stands for the game this save is of: its record is kept under the game's own
     * signature, with every version, and nothing of what the server held is believed any more (PR-MATCH-1, PR-SETUP-5).
     */
    @Synchronized
    fun setAside(key: String) {
        val record = state.saves[key] ?: return
        val under = aside(key, record.game ?: "unknown-${key.filter(Char::isDigit)}") ?: return
        forget(record)
        if (under in state.saves) merge(key, under) else adopt(key, under)
        persist()
    }

    /** What was set aside of this game's save is recorded under [key] again. */
    @Synchronized
    fun takeBack(key: String, game: String) {
        val from = aside(key, game)?.takeIf { it in state.saves } ?: return
        if (key in state.saves) merge(from, key) else adopt(from, key)
    }

    /** What was set aside of this game's save by an emulator, when there is any. */
    @Synchronized
    fun kept(prefix: String, game: String): String? = (prefix + "kept-" + game).takeIf { it in state.saves }

    /** `rom:12@armsx2` is `rom:kept-<signature>@armsx2` while it is set aside. Null for a record that is under no number. */
    private fun aside(key: String, game: String): String? = NUMBERED.matchEntire(key)?.let { it.groupValues[1] + "kept-" + game + it.groupValues[3] }

    private fun merge(from: String, into: String) {
        val old = state.saves[from] ?: return
        val new = state.saves.getValue(into)
        for (version in old.versions) if (new.versions.none { it.hash == version.hash }) runCatching {
            replaceFile(versionFile(into, version.hash).apply { parentFile.mkdirs() }, readVersion(from, version.hash))
            cardFile(from, version.hash).takeIf { it.isFile }?.let { replaceFile(cardFile(into, version.hash), it.readBytes()) }
            new.versions += version
        }
        new.versions.sortBy { it.seenAtMillis }
        if (new.game == null) new.game = old.game
        remove(from)
    }

    /** Every recorded save, by key. */
    @Synchronized
    fun records(): Map<String, SaveRecord> = state.saves.toMap()

    private fun storeVersion(record: SaveRecord, key: String, hash: String, data: ByteArray, madeAt: Long? = null) {
        versionFile(key, hash).apply { parentFile.mkdirs() }.let { replaceFile(it, data) }
        record.versions += SaveVersion(hash, data.size.toLong(), madeAt?.let { minOf(it, clock()) } ?: clock())
        // History is bounded: the oldest versions go first, but never one the server holds, one waiting
        // for a decision, or the newest few.
        val keep = setOfNotNull(record.uploadedHash, record.pending, record.held?.hash, record.conflict?.localHash, record.replacedHash)
        val most = maxVersions().coerceAtLeast(FEWEST_VERSIONS)
        while (record.versions.size > most) {
            val drop = record.versions.firstOrNull { it.hash !in keep && it.hash != hash } ?: break
            record.versions.remove(drop)
            versionFile(key, drop.hash).delete(); cardFile(key, drop.hash).delete()
        }
    }

    private fun dataHash(data: ByteArray): String? = Suspicion.withoutEnd(data).takeIf { it.isNotEmpty() }?.let(::sha256)

    /** True when the server once had this save, with or without its empty space, and has had another since. */
    @Synchronized
    fun wentBack(key: String, data: ByteArray): Boolean {
        val sent = state.saves[key]?.uploadedData ?: return false
        return dataHash(data)?.let { it in sent && it != sent.last() } == true
    }

    /** Records that the server now has this version. */
    @Synchronized
    fun markUploaded(key: String, hash: String) {
        val record = requireRecord(key)
        require(record.versions.any { it.hash == hash }) { "that version is not in this save's history" }
        if (record.uploadedHash != hash || record.syncedAtMillis == null) record.syncedAtMillis = clock()
        record.uploadedHash = hash
        record.uploadedHashes.remove(hash)
        record.uploadedHashes += hash
        runCatching { dataHash(readVersion(key, hash)) }.getOrNull()?.let { record.uploadedData.remove(it); record.uploadedData += it }
        record.pending = null
        record.backTo = null
        if (record.held?.hash == hash) record.held = null
        persist()
    }

    /**
     * Moves a save's record and history from [oldKey] to [newKey], when nothing is recorded under the
     * new key yet. Used once for records made when saves were still identified by their path.
     */
    @Synchronized
    fun adopt(oldKey: String, newKey: String) {
        if (oldKey == newKey || newKey in state.saves) return
        val record = state.saves.remove(oldKey) ?: return
        state.saves[newKey] = record
        val from = historyFolder(oldKey)
        if (from.isDirectory) {
            historyFolder(newKey).parentFile.mkdirs()
            Files.move(from.toPath(), historyFolder(newKey).toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        persist()
    }

    /**
     * Forgets what any server was believed to hold, keeping every version on the device. Called when a
     * server is connected for the first time, or a different one: each save then meets the server as a
     * first contact, so nothing is sent over or fetched over a save on the strength of an old record.
     */
    @Synchronized
    /**
     * @param places also forget where each save was: for saves whose folder the user has changed, so that
     * nothing about the old folder is held against the new one.
     */
    fun forgetServer(places: Boolean = false, which: (String) -> Boolean = { true }) {
        for ((key, record) in state.saves.filterKeys(which)) {
            if (places) record.sourcePath = null
            // Another folder is still the same server: what was agreed with it stays known. Another server never agreed to any of it.
            val agreed = if (places) (record.agreedBefore + record.uploadedHashes).distinct() else emptyList()
            forget(record)
            record.agreedBefore = agreed
            // Its number is another game's on another server.
            if (!places) setAside(key)
        }
        persist()
    }

    private fun forget(record: SaveRecord) {
        record.agreedBefore = emptyList()
        record.uploadedHash = null
        record.uploadedHashes.clear()
        record.uploadedData.clear()
        record.syncedMd5 = null
        record.pending = null
        record.conflict = null
        record.held = null
        record.replacedHash = null
        record.beforeFetch = null
        record.backTo = null
        record.declined.clear()
        record.there = null
    }

    /** True when exactly these bytes are a version of this save this device has seen, or the server has confirmed. */
    @Synchronized
    fun knows(key: String, data: ByteArray): Boolean = state.saves[key]?.let { record -> sha256(data).let { hash -> record.versions.any { it.hash == hash } || hash in record.uploadedHashes } } == true

    /** Where the save recorded under [key] was last found. */
    @Synchronized
    fun sourcePath(key: String): String? = state.saves[key]?.sourcePath

    /**
     * True once any save file of RetroArch's has been recorded, so an empty saves folder can be told from a first
     * run. Another emulator's records ("eden:12") and a memory card's ("rom:12@armsx2") say nothing about it.
     */
    @Synchronized
    fun hasRecords(): Boolean = state.saves.any { (key, it) -> !it.isCard && it.sourcePath != null && (if (key.startsWith("rom:")) '@' !in key else ':' !in key) }

    /**
     * True when the file has stopped changing. A file time in the past is believed; one ahead of the
     * device clock (a clock that was wrong, or a game with its own clock) is not, and the file then
     * counts as quiet only when a second look, a quiet period after the first, finds it unchanged.
     */
    private fun quiet(key: String, size: Long, modified: Long): Boolean {
        val now = clock()
        if (modified <= now) {
            state.looks.remove(key)
            return now - modified >= waitFor(key)
        }
        // Seen first at a time that has not come yet: this device's clock has been put right since.
        val earlier = state.looks[key]?.takeIf { it.firstSeenAtMillis <= now }
        if (earlier == null || earlier.sizeBytes != size || earlier.modifiedMillis != modified) {
            state.looks[key] = Look(size, modified, now)
            persist()
            return false
        }
        return now - earlier.firstSeenAtMillis >= waitFor(key)
    }

    /** When each save was last read after the short wait. In memory only: after a restart the first change is quick again. */
    private val readSoon = HashMap<String, Long>()

    /**
     * How long a save must have been left alone before it is read (PR-SYNC-2). A player who saves should not wait a
     * minute, so the first change after a rest is read in seconds. A game that writes its save all the time would
     * then fill the history and the server with it, so after such a read the long wait stands for [RESTED_MILLIS].
     * A save that was fetched, or read again and found the same, does not count: only a change does.
     */
    private fun waitFor(key: String): Long = quietOverride ?: if (clock() - (readSoon[key] ?: Long.MIN_VALUE / 2) >= RESTED_MILLIS) soonMillis else quietMillis

    /** The same for a save on a memory card, which is read by its card and not here: whether it was read after the short wait within [RESTED_MILLIS]. */
    @Synchronized
    fun wasReadSoon(key: String): Boolean = clock() - (readSoon[key] ?: Long.MIN_VALUE / 2) < RESTED_MILLIS

    /** A change of a save on a memory card was read after the short wait. */
    @Synchronized
    fun readSoon(key: String) { readSoon[key] = clock() }

    /** A change was read. Within the long wait, it was the short one that let it through. */
    private fun changeRead(key: String, modified: Long) { if (quietOverride == null && clock() - modified < quietMillis) readSoon[key] = clock() }

    /**
     * A shorter quiet period, for as long as it is set. The usual minute guards against reading a save a game
     * is still writing; when the emulator is known to have just left the screen, a few seconds are enough.
     */
    @Volatile var quietOverride: Long? = null

    /** The user looked at a held change and wants it backed up. Returns the hash to upload. */
    @Synchronized
    fun approveHeld(key: String, seenHash: String): String? {
        val record = requireRecord(key)
        if (record.held?.hash != seenHash) return null // the save changed while the user was deciding
        return seenHash
    }

    /** The user looked at a held change and wants the previous backup kept. The version stays in history. */
    @Synchronized
    fun declineHeld(key: String, seenHash: String): Boolean {
        val record = requireRecord(key)
        if (record.held?.hash != seenHash) return false
        record.declined += seenHash
        record.held = null
        persist()
        return true
    }

    @Synchronized
    fun held(): Map<String, HeldChange> =
        state.saves.mapNotNull { (key, record) -> record.held?.let { key to it } }.toMap()

    @Synchronized
    fun record(key: String): SaveRecord? = state.saves[key]

    /**
     * A save's record as it stands now, for reading away from the sync: a copy of its own. [record] is the live one,
     * whose lists a sync may be adding to at that moment.
     */
    @Synchronized
    fun look(key: String): SaveRecord? = state.saves[key]?.let {
        it.copy(versions = it.versions.toMutableList(), declined = it.declined.toMutableList(), uploadedHashes = it.uploadedHashes.toMutableList(), uploadedData = it.uploadedData.toMutableList())
    }

    fun readVersion(key: String, hash: String): ByteArray = versionFile(key, hash).readBytes()

    /** Total size of the stored history, so the app can warn when it grows large. */
    @Synchronized
    fun historyBytes(): Long = state.saves.values.sumOf { record -> record.versions.sumOf { it.sizeBytes } }

    private fun requireRecord(key: String) =
        requireNotNull(state.saves[key]) { "no save is tracked for $key" }

    private fun historyFolder(key: String) = File(directory, "history/${sha256(key.toByteArray()).take(16)}")

    private fun versionFile(key: String, hash: String) = File(historyFolder(key), hash)
    private fun cardFile(key: String, hash: String) = File(historyFolder(key), "$hash.card")

    /** What the ledger's file was last written as. Most looks at a save change nothing, and then nothing is written. */
    private var written: ByteArray? = null

    private fun persist() {
        val now = json.encodeToString(LedgerState.serializer(), state).toByteArray()
        if (written?.contentEquals(now) == true && stateFile.isFile) return
        directory.mkdirs()
        replaceFile(stateFile, now)
        written = now
    }

    companion object {
        /** A record under a game's number on the server: `rom:12`, `eden:12`, `rom:12@armsx2`. */
        private val NUMBERED = Regex("^([^:]+:)(\\d{1,7})(@.*)?$")
        fun sha256(data: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

        /** Writes a file so a crash leaves either the old content or the new, never half. */
        private fun replaceFile(target: File, data: ByteArray) {
            val temporary = File(target.parentFile, target.name + ".part")
            // Forced to storage before the swap, so a power cut cannot leave a short file under the real name.
            java.io.FileOutputStream(temporary).use { out -> out.write(data); out.fd.sync() }
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
