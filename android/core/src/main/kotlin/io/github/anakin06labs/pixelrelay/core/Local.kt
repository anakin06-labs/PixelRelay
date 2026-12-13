package io.github.anakin06labs.pixelrelay.core

import java.io.File

/**
 * Protection for saves when no server is connected. Each save is watched, a few earlier versions are
 * kept on the device, and a change that looks like a wipe or a restart is held so the earlier save
 * can be put back. Nothing leaves the device.
 *
 * Saves are recorded under their file path. When a server is connected later those records are
 * carried over to the games they belong to, see [BackupLedger.adopt] and [BackupLedger.forgetServer].
 */
class LocalRunner(
    private val ledger: BackupLedger,
    private val settings: SuspicionSettings = SuspicionSettings(),
    private val mayWrite: (File) -> Boolean = { true },
    private val log: (String) -> Unit = {},
) {
    /** @throws SavesFolderUnavailable when the folder is missing, or holds no saves although it did before. */
    fun run(savesRoot: File): List<GameStatus> {
        val scan = SaveScanner.scan(savesRoot)
        if (scan.rootMissing) throw SavesFolderUnavailable("the saves folder cannot be found: ${savesRoot.path}")
        if (scan.saves.isEmpty() && ledger.hasRecords()) {
            throw SavesFolderUnavailable("the saves folder has no saves in it any more: ${savesRoot.path}")
        }
        val present = scan.saves.map { save ->
            try {
                one(save)
            } catch (error: Exception) {
                GameStatus(save.relativePath, save.stem, null, save.relativePath, GameState.FAILED, error.message ?: error.javaClass.simpleName)
            }
        }
        // Saves this device was keeping versions of, in a folder that is still there, whose file has gone.
        val here = scan.saves.map { it.relativePath }.toSet()
        val gone = if (here.isEmpty()) emptyList() else ledger.records().filter { (key, record) ->
            !key.startsWith("rom:") && !record.isCard && key !in here && record.uploadedHash != null && !record.leftOff
        }.map { (key, record) ->
            if (record.goneSinceMillis == null) {
                ledger.edit(key) { it.goneSinceMillis = System.currentTimeMillis() }
                log("${record.title ?: key}: the save is no longer on this device")
            }
            GameStatus(key, record.title ?: key.substringAfterLast('/').substringBeforeLast('.'), null, null, GameState.GONE,
                "This save is no longer on this device. PixelRelay still has ${record.versions.size} earlier " + (if (record.versions.size == 1) "version." else "versions."))
        }
        // Most saves vanishing at once is a folder being re-sorted or moved, not saves being deleted.
        if (gone.size > 3 && gone.size * 2 >= here.size) return present
        return present + gone
    }

    /** A save that went missing is not wanted back: stop listing it. Its versions stay until the app's data is cleared. */
    fun forget(key: String) = ledger.edit(key) { it.leftOff = true; it.goneSinceMillis = null }

    private fun one(save: LocalSave): GameStatus {
        val key = save.relativePath
        fun status(state: GameState, detail: String) = GameStatus(key, save.stem, null, save.relativePath, state, detail)
        val captured = ledger.capture(key, save.file, save.relativePath, save.stem)
            ?: return status(GameState.WRITING, "The save is still being written.")
        val record = ledger.record(key)!!
        if (record.held?.hash == captured.hash) return status(GameState.HELD, "Held because ${record.held!!.reasons.joinToString("; ")}.")
        val accepted = record.uploadedHash
        if (accepted == null && Suspicion.hasNoData(captured.data)) return status(GameState.EMPTY, "No save yet.")
        if (accepted != null && accepted != captured.hash && captured.hash !in record.declined) {
            val reasons = Suspicion.reasons(ledger.readVersion(key, accepted), captured.data, settings)
            if (reasons.isNotEmpty()) {
                ledger.edit(key) { it.held = HeldChange(captured.hash, reasons, System.currentTimeMillis()) }
                log("${save.stem}: held, ${reasons.joinToString("; ")}")
                return status(GameState.HELD, "Held because ${reasons.joinToString("; ")}.")
            }
        }
        // In this mode "uploaded" means "the version this device last accepted as the save".
        if (accepted != captured.hash) ledger.markUploaded(key, captured.hash)
        val kept = ledger.record(key)!!.versions.size
        return status(GameState.LOCAL, if (kept > 1) "$kept versions kept on this device." else "Kept on this device.")
    }

    /** A held change is a mistake: put the last accepted save back. The held version stays in history. */
    fun restoreEarlier(key: String, savesRoot: File): GameStatus {
        val record = ledger.record(key)
        val file = File(savesRoot, key)
        val title = record?.title ?: file.nameWithoutExtension
        fun status(state: GameState, detail: String) = GameStatus(key, title, null, key, state, detail)
        val earlier = record?.uploadedHash ?: return status(GameState.FAILED, "There is no earlier save to put back.")
        if (!mayWrite(file)) return status(GameState.WAITING_FOR_EMULATOR, "Close the emulator first, then try again.")
        if (file.isFile) ledger.addVersion(key, file.readBytes())
        SyncRunner.writeSafely(file, ledger.readVersion(key, earlier))
        ledger.edit(key) { it.held = null; it.goneSinceMillis = null }
        log("$title: earlier save put back on this device")
        return status(GameState.LOCAL, "The earlier save is back.")
    }

    /** A held change is fine: accept it as the save. */
    fun accept(key: String): Boolean {
        val held = ledger.record(key)?.held ?: return false
        ledger.markUploaded(key, held.hash)
        return true
    }

    /** Puts any kept version back as the save. The one it replaces is kept first. */
    fun restoreVersion(key: String, hash: String, savesRoot: File): GameStatus {
        val record = ledger.record(key)
        val file = File(savesRoot, key)
        val title = record?.title ?: file.nameWithoutExtension
        fun status(state: GameState, detail: String) = GameStatus(key, title, null, key, state, detail)
        if (!mayWrite(file)) return status(GameState.WAITING_FOR_EMULATOR, "Close the emulator first, then try again.")
        val data = ledger.readVersion(key, hash)
        if (file.isFile) ledger.addVersion(key, file.readBytes())
        SyncRunner.writeSafely(file, data)
        ledger.markUploaded(key, hash)
        log("$title: an earlier version was put back at your request")
        return status(GameState.LOCAL, "That version is back.")
    }
}
