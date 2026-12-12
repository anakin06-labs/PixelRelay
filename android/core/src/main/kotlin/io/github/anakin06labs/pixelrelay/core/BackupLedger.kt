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
)

@Serializable
data class HeldChange(val hash: String, val reasons: List<String>, val heldAtMillis: Long)

@Serializable
data class SaveRecord(
    val versions: MutableList<SaveVersion> = mutableListOf(),
    /** Hash of the last version the server confirmed. */
    var uploadedHash: String? = null,
    var held: HeldChange? = null,
    /** Hashes the user chose not to back up. They stay in history and are not asked about again. */
    val declined: MutableList<String> = mutableListOf(),
)

@Serializable
private data class LedgerState(val saves: MutableMap<String, SaveRecord> = mutableMapOf())

/**
 * The device's own record of every save version it has seen, and of what the
 * server has.
 *
 * Rules:
 * - Every version is copied into [directory] before anything else happens, and
 *   nothing here ever deletes one.
 * - A save is never changed on the device.
 * - File time is used only to tell whether a file is still being written. It
 *   never decides whether a save is newer or better.
 * - A change that looks like a restart is held until the user decides.
 */
class BackupLedger(
    private val directory: File,
    private val settings: SuspicionSettings = SuspicionSettings(),
    private val quietMillis: Long = 60_000,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val stateFile = File(directory, "ledger.json")
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private val state: LedgerState =
        if (stateFile.isFile) json.decodeFromString(LedgerState.serializer(), stateFile.readText()) else LedgerState()

    /** Looks at a save file and decides what to do with it. [key] identifies the save on this device. */
    @Synchronized
    fun consider(key: String, file: File): Decision {
        if (clock() - file.lastModified() < quietMillis) return Decision.Wait
        val data = file.readBytes()
        val hash = sha256(data)
        // A file with no data in it, for a game never backed up, is not a save yet. Nothing is recorded.
        if (state.saves[key]?.uploadedHash == null && Suspicion.hasNoData(data)) {
            if (state.saves[key]?.held != null) { state.saves[key]?.held = null; persist() }
            return Decision.Nothing
        }
        val record = state.saves.getOrPut(key) { SaveRecord() }

        if (record.versions.none { it.hash == hash }) {
            versionFile(key, hash).apply { parentFile.mkdirs() }.let { replaceFile(it, data) }
            record.versions += SaveVersion(hash, data.size.toLong(), clock())
        }

        val decision = when {
            hash == record.uploadedHash || hash in record.declined -> Decision.Nothing
            record.held?.hash == hash && record.uploadedHash != null -> Decision.Nothing
            else -> {
                // With no earlier backup there is nothing the upload could replace, so nothing to hold.
                val previous = record.uploadedHash
                val reasons = if (previous == null) emptyList()
                else Suspicion.reasons(readVersion(key, previous), data, settings)
                if (reasons.isEmpty()) {
                    record.held = null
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

    /** Records that the server now has this version. */
    @Synchronized
    fun markUploaded(key: String, hash: String) {
        val record = requireRecord(key)
        require(record.versions.any { it.hash == hash }) { "that version is not in this save's history" }
        record.uploadedHash = hash
        if (record.held?.hash == hash) record.held = null
        persist()
    }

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

    fun readVersion(key: String, hash: String): ByteArray = versionFile(key, hash).readBytes()

    /** Total size of the stored history, so the app can warn when it grows large. */
    @Synchronized
    fun historyBytes(): Long = state.saves.values.sumOf { record -> record.versions.sumOf { it.sizeBytes } }

    private fun requireRecord(key: String) =
        requireNotNull(state.saves[key]) { "no save is tracked for $key" }

    private fun versionFile(key: String, hash: String) = File(File(directory, "history/${sha256(key.toByteArray()).take(16)}"), hash)

    private fun persist() {
        directory.mkdirs()
        replaceFile(stateFile, json.encodeToString(LedgerState.serializer(), state).toByteArray())
    }

    companion object {
        fun sha256(data: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

        /** Writes a file so a crash leaves either the old content or the new, never half. */
        private fun replaceFile(target: File, data: ByteArray) {
            val temporary = File(target.parentFile, target.name + ".part")
            temporary.writeBytes(data)
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
