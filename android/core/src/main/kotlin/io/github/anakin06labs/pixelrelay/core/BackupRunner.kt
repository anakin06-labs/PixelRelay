package io.github.anakin06labs.pixelrelay.core

import java.io.File

/** What happened to one save during a backup run. */
sealed interface SaveOutcome {
    val save: LocalSave

    data class Uploaded(override val save: LocalSave, val rom: RemoteRom) : SaveOutcome
    data class AlreadyBackedUp(override val save: LocalSave) : SaveOutcome
    data class StillChanging(override val save: LocalSave) : SaveOutcome
    data class Held(override val save: LocalSave, val reasons: List<String>) : SaveOutcome

    /** The server's copy was changed by another device. Nothing was overwritten. */
    data class ServerChanged(override val save: LocalSave, val detail: String) : SaveOutcome
    data class NoRom(override val save: LocalSave, val reason: String) : SaveOutcome

    /** Another save on this device is for the same game, and this one is not the one being followed. */
    data class OtherCopy(override val save: LocalSave, val reason: String) : SaveOutcome
    data class Failed(override val save: LocalSave, val message: String) : SaveOutcome
}

/** The saves folder could not be read, or has lost every save it had. This is never treated as deletion. */
class SavesFolderUnavailable(message: String) : Exception(message)

/** The part of the server a backup run needs. */
fun interface SaveUploader {
    fun upload(rom: RemoteRom, save: LocalSave, data: ByteArray): UploadResult
}

/**
 * One backup pass over the saves folder: find saves, match each to a ROM,
 * decide, upload. It only ever reads the saves folder.
 *
 * A save is followed by the game it belongs to, so it keeps its history when
 * the file moves, for example after a RetroArch setting or core change.
 */
class BackupRunner(
    private val ledger: BackupLedger,
    private val matcher: Matcher,
    private val uploader: SaveUploader,
) {
    /**
     * @throws SavesFolderUnavailable when the folder is missing or unreadable (an SD card taken out, a
     *   folder moved), or holds no saves although some were backed up from it before.
     */
    fun run(savesRoot: File): List<SaveOutcome> {
        val scan = SaveScanner.scan(savesRoot)
        if (scan.rootMissing) throw SavesFolderUnavailable("the saves folder cannot be found: ${savesRoot.path}")
        if (scan.saves.isEmpty() && ledger.hasRecords()) {
            throw SavesFolderUnavailable("the saves folder has no saves in it any more: ${savesRoot.path}")
        }
        val matches = scan.saves.associateWith(matcher::match)
        val copies = matches.entries
            .mapNotNull { (save, match) -> (match as? MatchResult.Matched)?.let { it.rom.id to save } }
            .groupBy({ it.first }, { it.second })

        return scan.saves.map { save ->
            when (val match = matches.getValue(save)) {
                is MatchResult.Ambiguous -> SaveOutcome.NoRom(save, match.reason)
                is MatchResult.Unmatched -> SaveOutcome.NoRom(save, match.reason)
                is MatchResult.Matched -> {
                    val others = copies.getValue(match.rom.id)
                    val followed = followedCopy(match.rom, others)
                    when {
                        followed == null -> SaveOutcome.OtherCopy(
                            save,
                            "${others.size} saves on this device are for this game, and none has been backed up before",
                        )
                        followed != save -> SaveOutcome.OtherCopy(
                            save,
                            "the save being backed up for this game is ${followed.relativePath}",
                        )
                        else -> handle(save, match.rom)
                    }
                }
            }
        }
    }

    /** Uploads a held change the user approved. [seenHash] is the version they were shown. */
    fun uploadApproved(save: LocalSave, seenHash: String): SaveOutcome {
        val rom = when (val match = matcher.match(save)) {
            is MatchResult.Matched -> match.rom
            is MatchResult.Ambiguous -> return SaveOutcome.NoRom(save, match.reason)
            is MatchResult.Unmatched -> return SaveOutcome.NoRom(save, match.reason)
        }
        val hash = ledger.approveHeld(keyFor(rom), seenHash)
            ?: return SaveOutcome.Failed(save, "the save changed while this was waiting; look again")
        return upload(save, rom, hash)
    }

    /** When several files are for one game: the one already being followed, or the only one. */
    private fun followedCopy(rom: RemoteRom, copies: List<LocalSave>): LocalSave? {
        if (copies.size == 1) return copies.single()
        val known = ledger.sourcePath(keyFor(rom)) ?: copies.firstOrNull { ledger.record(it.relativePath) != null }?.relativePath
        return copies.firstOrNull { it.relativePath == known }
    }

    private fun handle(save: LocalSave, rom: RemoteRom): SaveOutcome {
        val key = keyFor(rom)
        // Records made before saves were followed by game were kept under the file's path.
        ledger.adopt(save.relativePath, key)
        return when (val decision = ledger.consider(key, save.file, save.relativePath)) {
            Decision.Wait -> SaveOutcome.StillChanging(save)
            Decision.Nothing ->
                ledger.held()[key]?.let { SaveOutcome.Held(save, it.reasons) }
                    ?: SaveOutcome.AlreadyBackedUp(save)
            is Decision.Hold -> SaveOutcome.Held(save, decision.reasons)
            is Decision.Upload -> upload(save, rom, decision.hash)
        }
    }

    private fun upload(save: LocalSave, rom: RemoteRom, hash: String): SaveOutcome = try {
        val key = keyFor(rom)
        // Upload the exact bytes that were judged, from the ledger's copy, not the live file.
        when (val result = uploader.upload(rom, save, ledger.readVersion(key, hash))) {
            is UploadResult.Stored -> {
                ledger.markUploaded(key, hash)
                SaveOutcome.Uploaded(save, rom)
            }
            is UploadResult.Conflict -> SaveOutcome.ServerChanged(save, result.detail)
        }
    } catch (error: Exception) {
        SaveOutcome.Failed(save, error.message ?: error.javaClass.simpleName)
    }

    companion object {
        /** The ledger's name for a game's save on this device. */
        fun keyFor(rom: RemoteRom): String = "rom:${rom.id}"
    }
}
