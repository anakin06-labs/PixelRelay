package io.github.anakin06labs.pixelrelay.core

import java.io.File

/**
 * The server, for an emulator whose saves are kept as lines: one line for each folder of saves.
 */
interface LineServer {
    /** The folders the server holds saves for, as paths below a saves folder ("" for its top). */
    fun lines(): Set<String>

    /** The server's saves of one line. */
    fun server(line: String): SaveServer
}

/**
 * A saves folder looked after as it is. A save is a game and the folder it sits in: the same game
 * saved in two folders is two saves, each with its own history, and each is sent from and put back into
 * its own folder on every device. Which of them an emulator loads is the emulator's business and the
 * player's; nothing here works that out, moves a save between folders, or picks one over another.
 *
 * So one pass is one [SyncRunner] for each folder: every folder holding saves here, every folder the
 * server has saves for, and every folder this device has held saves in before.
 */
class LineSync(
    private val ledger: BackupLedger,
    private val lines: LineServer,
    private val log: (String) -> Unit = {},
    /** Makes the runner for one line. The line is all that differs between them. */
    private val runner: (line: String, server: SaveServer) -> SyncRunner,
) {
    /** Saves that changed on the last pass and were kept on this device only, because their game is not on the server. */
    val keptOnly = mutableListOf<String>()

    /** True when a save was written too recently to be read on the last pass. */
    @Volatile var stillWriting = false
        private set

    fun plan(savesRoot: File): List<GameStatus> = each(savesRoot, paused = false) { run, root, _ -> run.plan(root) }

    /**
     * @param paused record changes on the device but send and fetch nothing.
     * @throws SavesFolderUnavailable when the folder is missing, or holds no saves although it did before.
     */
    fun run(savesRoot: File, paused: Boolean = false): List<GameStatus> = each(savesRoot, paused) { run, root, stopped -> run.run(root, stopped) }

    private fun each(savesRoot: File, paused: Boolean, pass: (SyncRunner, File, Boolean) -> List<GameStatus>): List<GameStatus> {
        val scan = SaveScanner.scan(savesRoot)
        if (scan.rootMissing) throw SavesFolderUnavailable("the saves folder cannot be found: ${savesRoot.path}")
        val before = ledger.records().filter { (key, record) -> key.startsWith(KEY) && !record.isCard && record.sourcePath != null }
        if (scan.saves.isEmpty() && before.isNotEmpty()) throw SavesFolderUnavailable("the saves folder has no saves in it any more: ${savesRoot.path}")
        val here = scan.saves.map { it.folders.joinToString("/") }
        val held = before.keys.map(::lineOf)
        // With the server out of reach the lines here are still looked at, so a change is recorded and sent later.
        val there = if (paused) emptySet() else runCatching { lines.lines() }.onFailure { log("The server could not be reached: ${it.message}") }.getOrDefault(emptySet())
        keptOnly.clear()
        stillWriting = false
        return (here + held + there).distinct().filter(::safe).sorted().flatMap { line ->
            val one = runner(line, lines.server(line))
            pass(one, savesRoot, paused).also { keptOnly += one.keptOnly; if (one.stillWriting) stillWriting = true }
        }
    }

    /** The runner for the line a save's key belongs to: what a decision about that save is carried out by. */
    fun runnerFor(key: String): SyncRunner = lineOf(key).let { runner(it, lines.server(it)) }

    companion object {
        private const val KEY = "rom:"

        /** The line a save's key belongs to: "rom:12@mGBA" is in "mGBA", "rom:12" at the top. */
        fun lineOf(key: String): String = key.substringAfter('@', "")

        /** The key of a game's save in a line. */
        fun keyOf(romId: Long, line: String): String = KEY + romId + if (line.isEmpty()) "" else "@$line"

        /** The game a key is for, whatever line it is in. */
        fun romIdOf(key: String): Long? = key.takeIf { it.startsWith(KEY) }?.removePrefix(KEY)?.substringBefore('@')?.toLongOrNull()

        /**
         * True for a line that is a plain path below the saves folder. A line's name comes from the
         * server as well as from this device, so one that could point anywhere else is never used.
         */
        fun safe(line: String): Boolean = line.isEmpty() || line.split('/').let { parts -> parts.size <= 3 && parts.all(::safeFolderName) }
    }
}

/** One line of saves on a RomM server, as a device sees it. The same for the app and for anything that stands in for a device. */
class RommSaves(private val romm: RommClient, private val deviceId: String?, private val onPin: (Pin) -> Unit = {}) : SaveServer {
    override fun currentSaves(): Map<Long, RemoteSave> = romm.currentSaves()
    override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult =
        romm.uploadSave(rom.id, fileName, data, core, deviceId, overwrite)
    override fun download(save: RemoteSave): ByteArray = romm.downloadSave(save.id, deviceId)
    override fun deleteAll(romId: Long) = romm.deleteSavesOf(romId)
    // A server that keeps no separate entry for the copy has nothing to set aside: that is not a failure.
    override fun pin(romId: Long, saveId: Long) { romm.pinSave(romId, saveId)?.let(onPin) }
    override fun holds(save: RemoteSave) { deviceId?.let { romm.confirmHolds(save.id, it, save.md5) } }
    override fun folderOf(save: RemoteSave): String? = romm.folderOf(save)
}

/**
 * RetroArch's lines of saves on a RomM server: one for each folder below a saves folder, named after the
 * folder. The server is asked once for every line; a line that has to look again asks for itself.
 */
class RommLines(private val romm: RommClient, private val deviceId: String?, private val onPin: (Pin) -> Unit = {}) : LineServer {
    private var all: Map<String, Map<Long, RemoteSave>>? = null
    private var failed: Exception? = null

    // Asked once a pass. A server that did not answer is not asked again for every folder in turn.
    private fun everything(): Map<String, Map<Long, RemoteSave>> {
        all?.let { return it }
        failed?.let { throw it }
        return try { romm.currentSavesBySlot { it.startsWith(SLOT) }.also { all = it } } catch (error: Exception) { failed = error; throw error }
    }

    override fun lines(): Set<String> = everything().keys.map { it.removePrefix(SLOT) }.toSet()

    override fun server(line: String): SaveServer {
        val own = RommSaves(romm.inSlot(slotOf(line)), deviceId, onPin)
        var first = true
        return object : SaveServer by own {
            override fun currentSaves(): Map<Long, RemoteSave> = if (first) { first = false; everything()[slotOf(line)].orEmpty() } else own.currentSaves()
        }
    }

    companion object {
        /** What the server's name for a line of RetroArch saves starts with; the folder's path follows. */
        const val SLOT = "pixelrelay@"

        fun slotOf(line: String) = SLOT + line
    }
}
