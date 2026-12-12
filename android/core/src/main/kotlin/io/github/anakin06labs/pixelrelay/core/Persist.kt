package io.github.anakin06labs.pixelrelay.core

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** The server's list of memory-card games, kept on the device like [RomCache]. */
object CardGameCache {
    private val serializer = ListSerializer(CardGame.serializer())

    fun write(file: File, games: List<CardGame>) {
        file.parentFile?.mkdirs()
        val part = File(file.parentFile, file.name + ".part")
        part.writeText(Json.encodeToString(serializer, games))
        Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    fun read(file: File): List<CardGame>? = runCatching { Json.decodeFromString(serializer, file.readText()) }.getOrNull()
}

/** The result of the last sync pass, kept so the app can show it without running another. */
object StatusCache {
    private val serializer = ListSerializer(GameStatus.serializer())
    private val json = Json { ignoreUnknownKeys = true }

    fun write(file: File, statuses: List<GameStatus>) {
        file.parentFile?.mkdirs()
        val part = File(file.parentFile, file.name + ".part")
        part.writeText(json.encodeToString(serializer, statuses))
        Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    fun read(file: File): List<GameStatus> = runCatching { json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyList())
}

/**
 * A plain record of what the app did, newest last, for the user to read. One
 * line per event, each starting with the time in milliseconds and a tab.
 */
class ActivityLog(private val file: File, private val maxLines: Int = 400, private val clock: () -> Long = System::currentTimeMillis) {
    @Synchronized
    fun add(message: String) {
        file.parentFile?.mkdirs()
        val lines = (if (file.isFile) file.readLines() else emptyList()) + "${clock()}\t${message.replace('\n', ' ')}"
        file.writeText(lines.takeLast(maxLines).joinToString("\n", postfix = "\n"))
    }

    /** Events, newest first, as time and message. */
    @Synchronized
    fun entries(): List<Pair<Long, String>> = (if (file.isFile) file.readLines() else emptyList())
        .mapNotNull { line -> line.split('\t', limit = 2).takeIf { it.size == 2 }?.let { (it[0].toLongOrNull() ?: return@mapNotNull null) to it[1] } }
        .asReversed()
}
