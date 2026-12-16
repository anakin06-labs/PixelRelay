package io.github.anakin06labs.pixelrelay.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File

/**
 * Where an emulator plays games from on this device, for one that keeps its saves in more than one place.
 * A folder is a path below the saves folder, "" for its top. Null means nothing is known, and then nothing
 * is made up: the save stays, or goes, where it came from.
 */
interface PlaysFrom {
    /**
     * The folder this game was last played from here. [nameHere] is the name of its file on this device.
     * More than one when how saves are sorted is not known and the game has a file in each: which of them the
     * emulator wrote is then told by what is in them. Empty when nothing is known.
     */
    fun game(rom: RemoteRom, nameHere: String?): List<String>

    /** The folder the games of this game's system were last played from here. */
    fun system(rom: RemoteRom): String?
}

/** One line of RetroArch's own list of what was played: the game's name, the folder it is in, and the core. */
data class Played(val stem: String, val parent: String, val core: String)

/** How RetroArch sorts saves into folders, as its own settings say. */
data class SaveSorting(val byCore: Boolean, val byGamesFolder: Boolean, val besideGames: Boolean)

/** The folders RetroArch's own settings say it keeps saves and save states in. Null for one they do not name. */
data class SaveFolders(val saves: String?, val states: String?)

/** Reads the two files of RetroArch's that say where it keeps a game's save. Neither is ever written. */
object RetroArchFiles {
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    /** RetroArch's list of what was played, newest first. A list that cannot be read says nothing. */
    fun played(text: String): List<Played> {
        val items = (runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject)?.get("items") as? JsonArray ?: return emptyList()
        return items.mapNotNull { item ->
            fun said(name: String) = ((item as? JsonObject)?.get(name) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull.orEmpty()
            // A game inside an archive is written "archive.zip#game.gba"; the save is named after the archive.
            val path = said("path").substringBefore('#').replace('\\', '/')
            // "Nintendo - Game Boy Advance (mGBA)": the core's own name, which is also its folder's, is in the brackets.
            val core = Regex("\\(([^()]+)\\)\\s*$").find(said("core_name"))?.groupValues?.get(1)?.trim().orEmpty()
            val stem = path.substringAfterLast('/').let { if ('.' in it) it.substringBeforeLast('.') else it }
            if (stem.isBlank() || !safeFolderName(core)) null else Played(stem, path.substringBeforeLast('/', "").substringAfterLast('/'), core)
        }
    }

    private fun on(text: String, name: String): Boolean? = Regex("(?m)^\\s*$name\\s*=\\s*\"?(true|false)\"?").find(text)?.groupValues?.get(1)?.toBooleanStrictOrNull()

    /**
     * The folders RetroArch saves to. One left at "default", or not used because files are kept beside the
     * games, is not named: what RetroArch does then is not made up here.
     */
    fun folders(text: String): SaveFolders {
        fun named(name: String): String? = Regex("(?m)^[ \\t]*$name[ \\t]*=[ \\t]*\"([^\"\\r\\n]*)\"").find(text)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotEmpty() && it != "default" && !it.startsWith(":") && !it.startsWith("~") }?.let { it.trimEnd('/').ifEmpty { null } }
        return SaveFolders(
            named("savefile_directory").takeIf { on(text, "savefiles_in_content_dir") != true },
            named("savestate_directory").takeIf { on(text, "savestates_in_content_dir") != true },
        )
    }

    /** How RetroArch sorts saves. Null when the settings do not say. */
    fun sorting(text: String): SaveSorting? {
        fun on(name: String): Boolean? = on(text, name)
        return SaveSorting(on("sort_savefiles_enable") ?: return null, on("sort_savefiles_by_content_enable") ?: false, on("savefiles_in_content_dir") ?: false)
    }
}

/**
 * Where RetroArch plays games from, by its own list, newest first.
 *
 * With RetroArch's settings at hand the folder is known. Without them it is told by the folders that are
 * there: RetroArch makes a core's folder the first time that core runs a game. A folder the list points to
 * that is not there says the saves folder is another one now, or that saves were sorted differently then,
 * and nothing is taken from it.
 */
class RetroArchPlaces(
    private val savesRoot: File,
    private val played: List<Played>,
    private val sorting: SaveSorting?,
    roms: List<RemoteRom>,
    private val corePlatforms: Map<String, Set<String>> = Matcher.DEFAULT_CORE_PLATFORMS,
) : PlaysFrom {
    private val byName = roms.groupBy { relaxed(it.nameNoExtension) }
    private val folders = mutableMapOf<Played, List<String>>()

    private fun runs(core: String): Set<String>? = Matcher.platformsOf(core, corePlatforms)?.map(Systems::canon)?.toSet()

    override fun game(rom: RemoteRom, nameHere: String?): List<String> {
        val names = setOfNotNull(relaxed(rom.nameNoExtension), nameHere?.let(::relaxed)) - ""
        val system = Systems.canon(rom.platform)
        return played.filter { relaxed(it.stem) in names && runs(it.core)?.contains(system) != false }.map(::foldersOf).firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    /** The folder last used for each system, worked out once. */
    private val systems: Map<String, String> by lazy {
        val found = mutableMapOf<String, String>()
        for (entry in played) {
            val able = runs(entry.core)
            val system = byName[relaxed(entry.stem)].orEmpty().map { Systems.canon(it.platform) }.filter { able?.contains(it) != false }.distinct().singleOrNull()
                ?: able?.singleOrNull() ?: continue
            // A game with a file in several folders does not say which of them is the one in use.
            if (system !in found) foldersOf(entry).singleOrNull()?.let { found[system] = it }
        }
        found
    }

    override fun system(rom: RemoteRom): String? = systems[Systems.canon(rom.platform)]

    private fun foldersOf(entry: Played): List<String> = folders.getOrPut(entry) {
        val set = sorting
        if (set != null) {
            if (set.besideGames) return@getOrPut emptyList()
            val parts = listOfNotNull(entry.parent.takeIf { set.byGamesFolder }, entry.core.takeIf { set.byCore })
            if (parts.any { !safeFolderName(it) }) return@getOrPut emptyList()
            // A core this app knows by its folder's name is taken at its word, made or not. Another's folder may be
            // called something else than the core is, and is used only when it is there.
            val sure = !set.byCore || runs(entry.core) != null
            return@getOrPut listOfNotNull(present(parts) ?: parts.joinToString("/").takeIf { sure })
        }
        val sorted = listOf(listOf(entry.parent, entry.core), listOf(entry.core), listOf(entry.parent)).mapNotNull(::present).distinct()
        val holding = (sorted + "").filter { holds(it, entry.stem) }
        holding.ifEmpty { listOfNotNull(sorted.firstOrNull()) }
    }

    private fun isSave(name: String) = SaveScanner.SAVE_EXTENSIONS.any { name.endsWith(it, ignoreCase = true) }

    private fun holds(folder: String, stem: String): Boolean =
        (if (folder.isEmpty()) savesRoot else File(savesRoot, folder)).listFiles().orEmpty().any { it.isFile && isSave(it.name) && relaxed(it.name.substringBeforeLast('.')) == relaxed(stem) }

    /** A folder below the saves folder as it is spelt here, or null when it is not here. */
    private fun present(parts: List<String>): String? {
        if (parts.any { !safeFolderName(it) }) return null
        var at = savesRoot
        for (part in parts) {
            at = at.listFiles().orEmpty().filter { it.isDirectory }.let { here -> here.firstOrNull { it.name == part } ?: here.firstOrNull { it.name.equals(part, ignoreCase = true) } } ?: return null
        }
        return at.relativeTo(savesRoot).invariantSeparatorsPath
    }

    private fun relaxed(name: String) = name.lowercase().filter { it.isLetterOrDigit() }
}
