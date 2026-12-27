package io.github.anakin06labs.pixelrelay.core

/** One line of saves on a RomM server, as a device sees it. The same for the app and for anything that stands in for a device. */
class RommSaves(private val romm: RommClient, private val deviceId: String?, private val onPin: (Pin) -> Unit = {}) : SaveServer {
    override fun currentSaves(): Map<Long, RemoteSave> = romm.currentSaves()
    override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult =
        romm.uploadSave(rom.id, fileName, data, core, deviceId, overwrite)
    override fun download(save: RemoteSave): ByteArray = romm.downloadSave(save.id, deviceId)
    // A server that keeps no separate entry for the copy has nothing to set aside: that is not a failure.
    override fun pin(romId: Long, saveId: Long) { romm.pinSave(romId, saveId)?.let(onPin) }
    override fun holds(save: RemoteSave) { deviceId?.let { romm.confirmHolds(save.id, it, save.md5) } }
}

/**
 * RetroArch's saves on a RomM server. A game has one save there, whichever core plays it. It is filed in a
 * slot named after the folder it was first sent from, "pixelrelay@mGBA", and every later version goes in
 * that same slot, so the server keeps one history of it and sees when two devices clash. The folder is in
 * the slot's name because that is in the server's plain list of saves, which is all a new device has to
 * go by: its separate list of versions has been seen empty.
 *
 * Earlier versions of this app filed a game's save once for each folder. The newest is the save.
 */
class RetroArchSaves(private val romm: RommClient, private val deviceId: String?, private val onPin: (Pin) -> Unit = {}) : SaveServer {
    /** Which slot each save came from, as of the last look. */
    private val slots = mutableMapOf<Long, String>()

    /** The games that had a save at the last look. */
    private var had: Set<Long> = emptySet()

    private fun bySlot(): Map<String, Map<Long, RemoteSave>> = romm.currentSavesBySlot { it.startsWith(SLOT) }

    override fun currentSaves(): Map<Long, RemoteSave> {
        val newest = mutableMapOf<Long, RemoteSave>()
        for ((slot, saves) in bySlot()) for ((romId, save) in saves) {
            slots[save.id] = slot
            val other = newest[romId]
            if (other == null || compareValuesBy(save, other, { it.updatedAt }, { it.id }) > 0) newest[romId] = save
        }
        had = newest.keys
        return newest
    }

    private fun slot(folder: String?) = RommSaves(romm.inSlot(SLOT + folder.orEmpty()), deviceId, onPin)

    override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
        // The first save of a game. Another device may have sent its own since this look began, in the line of another folder,
        // where the server sees no clash between the two: so it is asked now (PR-SAFE-2).
        if (!overwrite && rom.id !in had) romm.newestOf(rom.id) { it.startsWith(SLOT) }?.let { theirs ->
            if (theirs.md5 != RommClient.md5(data)) return UploadResult.Conflict("another device has sent a save of this game")
            return UploadResult.Stored(theirs.id).also { runCatching { holds(theirs) } }
        }
        return slot(core).upload(rom, fileName, data, core, overwrite)
    }
    override fun download(save: RemoteSave): ByteArray = romm.downloadSave(save.id, deviceId)
    override fun pin(romId: Long, saveId: Long) = slot(null).pin(romId, saveId)
    override fun holds(save: RemoteSave) = slot(null).holds(save)
    override fun folderOf(save: RemoteSave): String? =
        (slots[save.id] ?: throw RommException(0, "the server does not say which folder the save came from")).removePrefix(SLOT).ifEmpty { null }

    /** The slot one game's save is in, for reading its versions. Null when the server has none. */
    fun slotOf(romId: Long): String? = currentSaves()[romId]?.let { slots[it.id] }

    companion object { const val SLOT = "pixelrelay@" }
}
