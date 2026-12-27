package io.github.anakin06labs.pixelrelay.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** How a game file here was found to be a game of the server's. By its contents each time (PR-MATCH-1). */
object Linked {
    /** The whole contents are the same. */
    const val CONTENTS = "same"

    /** Size and pieces are the same. The whole of it is still to be read, in the background. */
    const val PIECES = "pieces"

    /** This app sent it there, or fetched it from there. */
    const val MOVED = "moved"

    /** The server holds only some of the game's files: an upload that was cut off. */
    const val PART = "part"

    /** Not known: name and size say it is likely. Good enough to put it in a list, and for nothing else. */
    const val LIKELY = "likely"
}

/** A game file on this device, tied to the game it is on the server. */
@Serializable
data class RomLink(
    /** The server's id for the game. */
    val romId: Long,
    /** The size and time of the game's files when this was found. Files that differ are another game. */
    val stamp: String = "",
    val how: String,
    /** What the server's file was when this was found, see [RemoteRom.content]. */
    val there: String? = null,
)

@Serializable
private data class LinkState(
    /** The server these links are with. Links to one server say nothing about another. */
    var server: String? = null,
    /** By the file's full path on this device. */
    val roms: MutableMap<String, RomLink> = mutableMapOf(),
    /** The server's games a file was found not to be, by its path and stamp: each with what the server's file was then. */
    val others: MutableMap<String, MutableMap<Long, String>> = mutableMapOf(),
)

/**
 * Which of the server's games this device's files were found to be, kept on the device so that nothing is compared twice. A link
 * goes when its file is gone or has changed, or when the server no longer has the game.
 */
class LinkLedger(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private var state: LinkState = runCatching { json.decodeFromString(LinkState.serializer(), file.readText()) }.getOrDefault(LinkState())
    private var dirty = false

    /** Links are with one server: pointing at another forgets them. */
    @Synchronized
    fun useServer(server: String?) {
        if (state.server == server) return
        state.server = server
        state.roms.clear(); state.others.clear()
        dirty = true
    }

    /** What a file was found to be, when it is still the file it was then. */
    @Synchronized
    fun rom(path: String, stamp: String): RomLink? = state.roms[path]?.takeIf { it.stamp == stamp }

    @Synchronized
    fun linkRom(path: String, stamp: String, romId: Long, how: String, there: String? = null) {
        val link = RomLink(romId, stamp, how, there)
        if (state.roms[path] != link) { state.roms[path] = link; dirty = true }
    }

    @Synchronized
    fun unlinkRom(path: String) { if (state.roms.remove(path) != null) dirty = true }

    @Synchronized
    fun apart(path: String, stamp: String, rom: RemoteRom): Boolean = state.others["$path|$stamp"]?.get(rom.id)?.let(rom::isStill) == true

    @Synchronized
    fun setApart(path: String, stamp: String, rom: RemoteRom) { if (state.others.getOrPut("$path|$stamp") { mutableMapOf() }.put(rom.id, rom.content) != rom.content) dirty = true }

    /** Lets go of everything known of one file: it is another one than was thought. */
    @Synchronized
    fun forget(path: String) { state.roms.remove(path); state.others.keys.removeAll { it.substringBeforeLast('|').substringBeforeLast('|') == path }; dirty = true }

    /** Drops what is known of files no longer among [present], and of games the server no longer has. */
    @Synchronized
    fun prune(present: Set<String>, serverIds: Set<Long>) {
        if (state.roms.entries.removeAll { (path, link) -> path !in present || link.romId !in serverIds }) dirty = true
        for (ids in state.others.values) if (ids.keys.retainAll(serverIds)) dirty = true
        if (state.others.entries.removeAll { (at, ids) -> ids.isEmpty() || at.substringBeforeLast('|').substringBeforeLast('|') !in present }) dirty = true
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
