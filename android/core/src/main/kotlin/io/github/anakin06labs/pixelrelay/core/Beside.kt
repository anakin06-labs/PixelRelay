package io.github.anakin06labs.pixelrelay.core

import java.io.File

/**
 * Files an emulator keeps beside a save and reads together with it: a Game Boy cartridge's clock, which
 * says what time the save was made at. Such a file is not a save. It has no history and is never asked
 * about; it goes wherever its save goes, and only then. Two devices whose clocks differ while their saves
 * agree are left as they are: sending either would only be answered by the other sending its own.
 *
 * It is kept in a line of its own on the server, one file for each game, so the save's own history holds
 * nothing but saves. One [Beside] lives as long as the app does: what it has seen of the server is kept, so
 * the server is asked once, and again only when a save arrives.
 */
class Beside(
    private val server: SaveServer,
    /** The game a number on the server stands for, as the server last listed its games. */
    private val romOf: (Long) -> RemoteRom?,
    private val mayWrite: (File) -> Boolean = { true },
    private val log: (String) -> Unit = {},
    /** Files whose save went up and that did not follow it yet, by the save's path: kept by the app, so that a restart does not lose them. */
    private val owed: Owed = object : Owed { override var paths = emptySet<String>(); override var coming = emptySet<String>() },
) {
    interface Owed {
        var paths: Set<String>
        /** Saves that arrived and whose file beside them has not yet, by the save's path: for the same reason, and while the emulator is on screen. */
        var coming: Set<String>
    }

    /** What the server holds, as last asked. Null until it has been asked. */
    private var held: MutableMap<Long, RemoteSave>? = null

    private fun onServer(): MutableMap<Long, RemoteSave> = held ?: server.currentSaves().toMutableMap().also { held = it }

    /** After a look at a saves folder: [statuses] is what the look did with each save, [root] the folder. */
    fun follow(statuses: List<GameStatus>, root: File) {
        class One(val path: String, val state: GameState, val rom: RemoteRom, val file: File)
        val all = statuses.flatMap { status ->
            val path = status.path ?: return@flatMap emptyList()
            val rom = status.key.substringAfter(':').substringBefore('@').toLongOrNull()?.let(romOf) ?: return@flatMap emptyList()
            val save = File(root, path)
            ENDINGS.map { One(path, status.state, rom, File(save.parentFile, save.name.substringBeforeLast('.') + it)) }
        }
        // What has to move is written down for all of them before any of it moves: cut off after the first, the others are not forgotten.
        val up = all.filter { it.state == GameState.SENT && it.file.isFile }.map { it.path }.toSet()
        // Another device has saved since: what was owed goes with a save that is no longer the one in use.
        val down = all.filter { it.state == GameState.RECEIVED }.map { it.path }.toSet()
        if (up.isNotEmpty() || down.isNotEmpty()) { owed.paths = owed.paths + up - down; owed.coming = owed.coming + down - up }
        if (down.isNotEmpty()) held = null
        for (one in all) runCatching {
            val file = one.file
            val settled = one.state == GameState.SENT || one.state == GameState.RECEIVED || one.state == GameState.IN_SYNC
            fun there() = onServer()[one.rom.id]?.takeIf { it.fileName.endsWith("." + file.extension, ignoreCase = true) }
            when {
                !settled -> {}
                // Sent or fetched again at every look until it has arrived.
                one.path in owed.paths && file.isFile -> { send(one.rom, file); owed.paths = owed.paths - one.path }
                one.path in owed.coming -> {
                    val remote = there()
                    if (remote == null) owed.coming = owed.coming - one.path
                    else if (mayWrite(file)) { file.writeBytes(server.download(remote)); owed.coming = owed.coming - one.path }
                }
                // In step since before its clock was looked after: sent once, by the first device that looks.
                one.state == GameState.IN_SYNC && file.isFile && one.rom.id !in onServer() -> send(one.rom, file)
                // The save is here and what goes with it is not: it came before this was looked after, or the app was closed in between.
                one.state == GameState.IN_SYNC && !file.exists() && mayWrite(file) -> there()?.let { file.writeBytes(server.download(it)) }
            }
        }.onFailure {
            // The server is out of reach: that is the whole look's news, said by the look. Nothing more is tried now.
            if (it is java.io.IOException) return
            log("${one.rom.nameNoExtension}: the file kept beside its save could not be synced (${it.message ?: it.javaClass.simpleName})")
        }
    }

    private fun send(rom: RemoteRom, file: File) {
        val data = file.readBytes()
        val stored = server.upload(rom, rom.nameNoExtension + "." + file.extension, data, null, overwrite = true) as? UploadResult.Stored ?: throw RommException(0, "the server did not take it")
        onServer()[rom.id] = RemoteSave(stored.saveId, rom.id, RommClient.md5(data), "", rom.nameNoExtension + "." + file.extension, data.size.toLong(), null)
    }

    companion object {
        /** The endings of files kept beside a save: `.rtc`, the clock RetroArch's Game Boy cores write. */
        val ENDINGS = listOf(".rtc")
        /** The line these files are kept in on the server. */
        const val SLOT = "pixelrelay-beside"
    }
}
