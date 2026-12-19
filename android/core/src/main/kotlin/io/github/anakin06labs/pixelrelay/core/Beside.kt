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
) {
    /** What the server holds, as last asked. Null until it has been asked. */
    private var held: MutableMap<Long, RemoteSave>? = null
    /** Files that arrived while their emulator was on screen, by the save they belong beside. */
    private val waiting = mutableSetOf<String>()

    private fun onServer(): MutableMap<Long, RemoteSave> = held ?: server.currentSaves().toMutableMap().also { held = it }

    /** After a look at a saves folder: [statuses] is what the look did with each save, [root] the folder. */
    fun follow(statuses: List<GameStatus>, root: File) {
        for (status in statuses) {
            val path = status.path ?: continue
            val rom = romOf(status.key.substringAfter(':').substringBefore('@').toLongOrNull() ?: continue) ?: continue
            val save = File(root, path)
            for (ending in ENDINGS) runCatching {
                val file = File(save.parentFile, save.name.substringBeforeLast('.') + ending)
                val arrived = status.state == GameState.RECEIVED || path in waiting
                when {
                    status.state == GameState.SENT && file.isFile -> send(rom, file)
                    arrived -> {
                        if (status.state == GameState.RECEIVED) held = null
                        val remote = onServer()[rom.id]?.takeIf { it.fileName.endsWith(ending, ignoreCase = true) }
                        if (remote == null) waiting -= path
                        else if (!mayWrite(file)) waiting += path
                        else { file.writeBytes(server.download(remote)); waiting -= path }
                    }
                    // In step since before its clock was looked after: sent once, by the first device that looks.
                    status.state == GameState.IN_SYNC && file.isFile && rom.id !in onServer() -> send(rom, file)
                    // The save is here and what goes with it is not: it came before this was looked after, or the app was closed in between.
                    status.state == GameState.IN_SYNC && !file.exists() && mayWrite(file) ->
                        onServer()[rom.id]?.takeIf { it.fileName.endsWith(ending, ignoreCase = true) }?.let { file.writeBytes(server.download(it)) }
                }
            }.onFailure {
                // The server is out of reach: that is the whole look's news, said by the look. Nothing more is tried now.
                if (it is java.io.IOException) return
                log("${rom.nameNoExtension}: the file kept beside its save could not be synced (${it.message ?: it.javaClass.simpleName})")
            }
        }
    }

    private fun send(rom: RemoteRom, file: File) {
        val data = file.readBytes()
        val stored = server.upload(rom, rom.nameNoExtension + "." + file.extension, data, null, overwrite = true) as? UploadResult.Stored ?: return
        onServer()[rom.id] = RemoteSave(stored.saveId, rom.id, RommClient.md5(data), "", rom.nameNoExtension + "." + file.extension, data.size.toLong(), null)
    }

    companion object {
        /** The endings of files kept beside a save: `.rtc`, the clock RetroArch's Game Boy cores write. */
        val ENDINGS = listOf(".rtc")
        /** The line these files are kept in on the server. */
        const val SLOT = "pixelrelay-beside"
    }
}
