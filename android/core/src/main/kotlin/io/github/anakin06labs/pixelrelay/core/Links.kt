package io.github.anakin06labs.pixelrelay.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** How a link between a file on this device and something else was arrived at. */
object Linked {
    /** The names matched exactly. */
    const val NAME = "name"

    /** The names matched apart from capitals and punctuation. */
    const val LOOSE = "loose"

    /** The contents matched: the same bytes under a different name. */
    const val CONTENTS = "contents"

    /** The user said so. Never replaced by a guess. */
    const val HAND = "hand"
}

/** A ROM file on this device, tied to the game it is on the server. */
@Serializable
data class RomLink(
    /** The server's id for the game. */
    val romId: Long,
    /** The file's size when the link was made. A file of another size at the same path is another file. */
    val sizeBytes: Long,
    val how: String,
)

@Serializable
private data class LinkState(
    /** The server these links are with. Links to one server say nothing about another. */
    var server: String? = null,
    /** ROM links, by the file's full path on this device. */
    val roms: MutableMap<String, RomLink> = mutableMapOf(),
    /** Which ROM on this device a save belongs to: the save's key to the ROM's library key. */
    val saves: MutableMap<String, String> = mutableMapOf(),
)

/**
 * What this device's files have been tied to, kept on the device.
 *
 * A link is worked out once, by name or by contents, and then kept: the next look at the library
 * reads the link and does not guess again. That is what keeps a game the same game from one day to
 * the next, whatever else is added beside it. A link is dropped only when its file is gone or has
 * become a different file, or when the server no longer has the game. A link made by hand is never
 * replaced by a guess.
 */
class LinkLedger(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private var state: LinkState = runCatching { json.decodeFromString(LinkState.serializer(), file.readText()) }.getOrDefault(LinkState())
    private var dirty = false

    /** Links are with one server. Pointing at another forgets the ROM links; which save belongs to which ROM is kept. */
    @Synchronized
    fun useServer(server: String?) {
        if (state.server == server) return
        state.server = server
        state.roms.clear()
        dirty = true
    }

    /** The game a ROM file was tied to, when the file at that path is still the same size. */
    @Synchronized
    fun rom(path: String, sizeBytes: Long): RomLink? = state.roms[path]?.takeIf { it.sizeBytes == sizeBytes }

    @Synchronized
    fun linkRom(path: String, sizeBytes: Long, romId: Long, how: String) {
        val kept = state.roms[path]
        // A link made by hand stands until the user changes it or the file changes.
        if (kept != null && kept.how == Linked.HAND && kept.sizeBytes == sizeBytes && how != Linked.HAND) return
        val link = RomLink(romId, sizeBytes, how)
        if (kept != link) { state.roms[path] = link; dirty = true }
    }

    @Synchronized
    fun unlinkRom(path: String) {
        if (state.roms.remove(path) != null) dirty = true
    }

    /** Drops links whose file is no longer among [present], or whose game the server no longer has. */
    @Synchronized
    fun prune(present: Set<String>, serverIds: Set<Long>?) {
        // "None of them", said by hand, is not a link to a game that could have gone.
        val gone = state.roms.filter { (path, link) -> path !in present || (serverIds != null && link.romId != NONE && link.romId !in serverIds) }.keys
        if (gone.isNotEmpty()) { gone.forEach(state.roms::remove); dirty = true }
    }

    /** The ROM a save was tied to, by the ROM's library key. */
    @Synchronized
    fun saveRom(saveKey: String): String? = state.saves[saveKey]

    @Synchronized
    fun linkSave(saveKey: String, romKey: String) {
        if (state.saves[saveKey] != romKey) { state.saves[saveKey] = romKey; dirty = true }
    }

    @Synchronized
    fun unlinkSave(saveKey: String) {
        if (state.saves.remove(saveKey) != null) dirty = true
    }

    companion object {
        /** In place of a game's id: the user said this file is none of the server's games. */
        const val NONE = 0L
    }

    /** Writes the links to disk if anything changed, so that a crash leaves the old file or the new, never half. */
    @Synchronized
    fun persist() {
        if (!dirty) return
        file.parentFile?.mkdirs()
        val part = File(file.parentFile, file.name + ".part")
        part.writeText(json.encodeToString(LinkState.serializer(), state))
        Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        dirty = false
    }
}
