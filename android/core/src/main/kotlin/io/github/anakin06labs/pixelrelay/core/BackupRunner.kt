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
    data class Failed(override val save: LocalSave, val message: String) : SaveOutcome
}

/** The part of the server a backup run needs. */
fun interface SaveUploader {
    fun upload(rom: RemoteRom, save: LocalSave, data: ByteArray): UploadResult
}

/**
 * One backup pass over the saves folder: find saves, match each to a ROM,
 * decide, upload. It only ever reads the saves folder.
 */
class BackupRunner(
    private val ledger: BackupLedger,
    private val matcher: Matcher,
    private val uploader: SaveUploader,
) {
    fun run(savesRoot: File): List<SaveOutcome> = SaveScanner.scan(savesRoot).saves.map(::handle)

    /** Uploads a held change the user approved. [seenHash] is the version they were shown. */
    fun uploadApproved(save: LocalSave, seenHash: String): SaveOutcome {
        val rom = when (val match = matcher.match(save)) {
            is MatchResult.Matched -> match.rom
            is MatchResult.Ambiguous -> return SaveOutcome.NoRom(save, match.reason)
            is MatchResult.Unmatched -> return SaveOutcome.NoRom(save, match.reason)
        }
        val hash = ledger.approveHeld(save.relativePath, seenHash)
            ?: return SaveOutcome.Failed(save, "the save changed while this was waiting; look again")
        return upload(save, rom, hash)
    }

    private fun handle(save: LocalSave): SaveOutcome {
        // Match first: a save with no ROM on the server is not recorded as held or uploaded.
        val rom = when (val match = matcher.match(save)) {
            is MatchResult.Matched -> match.rom
            is MatchResult.Ambiguous -> return SaveOutcome.NoRom(save, match.reason)
            is MatchResult.Unmatched -> return SaveOutcome.NoRom(save, match.reason)
        }
        return when (val decision = ledger.consider(save.relativePath, save.file)) {
            Decision.Wait -> SaveOutcome.StillChanging(save)
            Decision.Nothing ->
                ledger.held()[save.relativePath]?.let { SaveOutcome.Held(save, it.reasons) }
                    ?: SaveOutcome.AlreadyBackedUp(save)
            is Decision.Hold -> SaveOutcome.Held(save, decision.reasons)
            is Decision.Upload -> upload(save, rom, decision.hash)
        }
    }

    private fun upload(save: LocalSave, rom: RemoteRom, hash: String): SaveOutcome = try {
        // Upload the exact bytes that were judged, from the ledger's copy, not the live file.
        when (val result = uploader.upload(rom, save, ledger.readVersion(save.relativePath, hash))) {
            is UploadResult.Stored -> {
                ledger.markUploaded(save.relativePath, hash)
                SaveOutcome.Uploaded(save, rom)
            }
            is UploadResult.Conflict -> SaveOutcome.ServerChanged(save, result.detail)
        }
    } catch (error: Exception) {
        SaveOutcome.Failed(save, error.message ?: error.javaClass.simpleName)
    }
}
