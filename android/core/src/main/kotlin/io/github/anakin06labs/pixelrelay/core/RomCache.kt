package io.github.anakin06labs.pixelrelay.core

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * The server's game list, kept on the device so saves can still be matched to
 * their games, and recorded, while the server is out of reach.
 */
object RomCache {
    private val serializer = ListSerializer(RemoteRom.serializer())

    fun write(file: File, roms: List<RemoteRom>) {
        file.parentFile?.mkdirs()
        val part = File(file.parentFile, file.name + ".part")
        part.writeText(Json.encodeToString(serializer, roms))
        // In one step: whoever reads it meanwhile has the old list or the new one, and never none.
        Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    /** The saved list, or null when there is none or it cannot be read. */
    fun read(file: File): List<RemoteRom>? = runCatching { Json.decodeFromString(serializer, file.readText()) }.getOrNull()
}
