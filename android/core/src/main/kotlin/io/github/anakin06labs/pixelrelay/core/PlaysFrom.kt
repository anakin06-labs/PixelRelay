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
     * The folder this game was last played from here. [nameHere] is the name of its file on this device, and [fileHere] the file itself.
     * More than one when how saves are sorted is not known and the game has a file in each: which of them the
     * emulator wrote is then told by what is in them. Empty when nothing is known.
     */
    fun game(rom: RemoteRom, nameHere: String?, fileHere: String? = null): List<String>

    /**
     * The folder this game was last played from here under the name [called], which its file had before it was renamed (PR-MATCH-1.9): a line whose
     * file is not here any more, from the folder [fileHere] is in.
     */
    fun before(rom: RemoteRom, called: String, fileHere: String?): List<String> = emptyList()

    /** The folder the games of this game's system were last played from here. It counts for a game with no save here alone (PR-FIND-3.4). */
    fun system(rom: RemoteRom): String?

    /** How many games of this game's console the emulator was seen to play here from [folder]. None: only this app ever put a save of that console in it. */
    fun uses(rom: RemoteRom, folder: String): Int = 1

    /** The place of a save that lay in [folder], for the game as it is here now. */
    fun again(rom: RemoteRom, folder: String): String? = folder

    /** True when each save is kept with its game: no other folder is ever tried for it then. */
    val withGames: Boolean get() = false

    /** With its game, the folder for one of a system never played here: its save came from the folder [sent] on another device. */
    fun unplayed(rom: RemoteRom, sent: String): String? = null

    /** A folder as it means something on another device: without the part that only says where the games are here. */
    fun plain(rom: RemoteRom, folder: String): String = folder
}

/** Where a game's file is: the folder, as the tree of the games folders names it, and that folder's own name. */
data class GameAt(val folder: String, val name: String)

/** One line of RetroArch's own list of what was played: the game's name, the folder it is in, and the core. */
data class Played(val stem: String, val parent: String, val core: String, /** The game file's own name, extension included. */ val fileName: String = "", /** Inside an archive, the name of the game in it that was played. */ val inside: String? = null, /** The game file's whole path, as the list has it. */ val path: String = "")

/**
 * Which game file here a line of RetroArch's list is about (PR-MATCH-2): the one at the path the line has, whatever others are called. Only a
 * line whose file is not among those here, as for a game that was moved or one started from a playlist, is told by its name.
 */
class PlayedFiles(files: Collection<String>) {
    private val known = files.mapTo(HashSet(), ::plain)
    fun knows(line: Played): Boolean = line.path.isNotEmpty() && plain(line.path) in known

    companion object {
        // Android has several names for the storage inside the device, and tells no large letter from a small one.
        private val INSIDE = Regex("^(/sdcard|/mnt/sdcard|/storage/self/primary)(?=/)")
        fun plain(path: String): String = path.replace('\\', '/').replace(INSIDE, "/storage/emulated/0").lowercase()
        fun same(line: Played, file: String): Boolean = line.path.isNotEmpty() && plain(line.path) == plain(file)
    }
}

/** How RetroArch sorts saves into folders, as its own settings say. */
data class SaveSorting(val byCore: Boolean, val byGamesFolder: Boolean, val besideGames: Boolean)

/**
 * The folders RetroArch's own settings say it keeps saves and save states in. Null for one they do not name. [besideGames] is
 * true when they say that each save is kept in its game's own folder, and [statesBeside] when they say so of save states.
 */
data class SaveFolders(
    val saves: String?, val states: String?, val besideGames: Boolean = false,
    /** The settings speak of the save states' folder and do not name it: it is left at "default" (PR-STATE-2.3). */
    val statesUnnamed: Boolean = false,
    val statesBeside: Boolean = false,
)

/**
 * RetroArch's saves in the games folders, as one tree. The first folder's files go by their path in it, another's by its
 * number before that, so linking a further folder changes nothing said of the first. Only RetroArch's own ending is a save
 * here: beside a game, a file of another ending is another emulator's.
 */
class BesideTree(private val folders: List<File>, /** The consoles the player gave folders, by path. */ private val consoles: Map<String, String> = emptyMap()) : SaveTree {
    override val path: String get() = folders.firstOrNull()?.path.orEmpty()

    private fun prefix(at: Int) = if (at == 0) "" else "~${at + 1}/"

    /** A path below the games folders as this tree names it. Null for one that is not in them. */
    fun nameOf(file: File): String? = folders.withIndex().firstOrNull { file.path.startsWith(it.value.path + File.separator) }
        ?.let { prefix(it.index) + file.relativeTo(it.value).invariantSeparatorsPath }

    /** The file or folder a path of this tree stands for: the top of a further games folder too. */
    fun at(path: String): File {
        val at = folders.indices.drop(1).firstOrNull { "$path/".startsWith(prefix(it)) } ?: return File(folders[0], path)
        return File(folders[at], "$path/".removePrefix(prefix(at)).trimEnd('/'))
    }

    override fun files(): Map<String, Long> = files(::isSave).mapValues { it.value.lastModified() }

    private fun isSave(name: String) = (listOf(SaveScanner.SAVE_EXTENSIONS.first()) + Beside.ENDINGS).any { name.endsWith(it, ignoreCase = true) }

    /** The files in the games folders whose names are [wanted], by their path in this tree. */
    internal fun files(wanted: (String) -> Boolean): Map<String, File> {
        // A card that is out is not a folder without saves.
        check(folders.isNotEmpty() && folders.all { it.isDirectory }) { "a games folder is not there" }
        return folders.withIndex().flatMap { (at, folder) ->
            // Of a storage only the folders of the consoles are gone through.
            val own = if (RomFolders.isStorage(folder)) RomFolders.inside(folder, consoles).toSet() else null
            folder.walkTopDown().maxDepth(DEPTH).onEnter { it == folder || !(it.name.startsWith(".") || RomFolders.notForGames(it.name)) && (own == null || it.parentFile != folder || it in own) }
                .filter { own == null || it.parentFile != folder }
                .filter { wanted(it.name) && it.isFile }
                .map { prefix(at) + it.relativeTo(folder).invariantSeparatorsPath to it }.toList()
        }.toMap()
    }

    override fun read(path: String): ByteArray = at(path).readBytes()
    override fun write(path: String, data: ByteArray) = SyncRunner.writeSafely(at(path), data)
    /** The save alone: the folder it is in is its game's. */
    override fun delete(path: String) { at(path).delete() }

    companion object {
        /** A console's folder, one of the user's own in it, and the two RetroArch may add: the game folder's name again, and the core's. */
        const val DEPTH = 5
    }
}

/**
 * RetroArch's save states in the games folders, named and walked as its saves there are ([BesideTree]). Only a file named as
 * RetroArch names a state is one: beside a game, any other is another emulator's.
 */
class BesideStates(folders: List<File>, consoles: Map<String, String> = emptyMap()) : StateFolder {
    private val tree = BesideTree(folders, consoles)
    private val present = { folders.isNotEmpty() && folders.all { it.isDirectory } }

    override fun files(): Map<String, StateStamp> {
        // A card that is out is not a folder without states: the look ends here, and nothing is concluded from it.
        if (!present()) throw java.io.FileNotFoundException("a games folder is not there")
        return tree.files { StateScanner.parse(it) != null }.mapValues { StateStamp(it.value.length(), it.value.lastModified()) }
    }

    override fun read(path: String): ByteArray = tree.at(path).readBytes()
    override fun stamp(path: String): StateStamp? = tree.at(path).takeIf { it.isFile }?.let { StateStamp(it.length(), it.lastModified()) }
    override fun write(path: String, data: ByteArray, atMillis: Long): StateStamp {
        // Taken out since the look began: nothing is made where the card was.
        if (!present()) throw java.io.FileNotFoundException("a games folder is not there")
        return writeState(tree.at(path), data, atMillis)
    }

    internal fun nameOf(file: File): String? = tree.nameOf(file)
    /** The folder a path of [files] is in. */
    fun folderOf(path: String): File = tree.at(path).parentFile
    /** Whether a folder of this tree has a state of the game called [stem]. */
    internal fun holds(folder: String, stem: String): Boolean = tree.at(folder).listFiles().orEmpty().any { it.isFile && StateScanner.parse(it.name)?.first.equals(stem, ignoreCase = true) }
    /** The folders below one of this tree. */
    internal fun below(folder: String): List<String> = tree.at(folder).listFiles().orEmpty().filter { it.isDirectory }.map { it.name }
}

/**
 * Where a save state is kept with its game, as RetroArch sorts states from there: by the games folder's name when [sorting]
 * says so, then by the core.
 */
class StatePlaces(
    private val states: BesideStates, private val sorting: SaveSorting, private val played: List<Played>,
    private val corePlatforms: Map<String, Set<String>> = Matcher.DEFAULT_CORE_PLATFORMS,
) {
    /** The folder a game's file is in, as the tree of the games folders names it. */
    private fun at(game: String): GameAt? = File(game).let { file -> states.nameOf(file)?.let { GameAt(it.substringBeforeLast('/', ""), file.parentFile?.name.orEmpty()) } }
    /** The folders from the game's own down to the one a state is in. Null when the state is not with that game. */
    private fun below(at: GameAt, path: String): List<String>? {
        val folder = path.substringBeforeLast('/', "")
        return if (at.folder.isEmpty() || "$folder/".startsWith(at.folder + "/", ignoreCase = true)) folder.drop(at.folder.length).split('/').filter { it.isNotEmpty() } else null
    }

    /** Whether a state is with the [game] its name leads to: one of the same name in another console's folder is another game's. */
    fun holds(game: String, path: String): Boolean = at(game)?.let { below(it, path) == null } != true

    private fun runs(core: String): Set<String>? = Matcher.platformsOf(core, corePlatforms)?.map(Systems::canon)?.toSet()
    private fun join(vararg parts: String?) = parts.filterNot { it.isNullOrEmpty() }.joinToString("/")

    /** The core whose folder a state here is in. Null when it is in none: that its game is in "gba" is nothing to another device. */
    fun core(game: String?, path: String): String? {
        val at = game?.let(::at)
        val below = at?.let { below(it, path) } ?: return path.substringBeforeLast('/', "").substringAfterLast('/').takeIf { runs(it) != null }
        return (if (below.firstOrNull().equals(at.name, ignoreCase = true)) below.drop(1) else below).lastOrNull()
    }

    /**
     * The folder a state that arrives goes in: its game's, and in it the core's where RetroArch sorts by core. Only the core that
     * made a state opens it, so the core it was [sent] with counts; one sent without goes to the core this game is played with
     * here. Null while nothing tells the core: the state stays on the server.
     */
    fun folder(rom: RemoteRom, game: HereGame, sent: String?): String? {
        val at = at(game.path) ?: return null
        val base = join(at.folder, at.name.takeIf { sorting.byGamesFolder })
        if (!sorting.byCore) return base
        val here by lazy { states.below(base) }
        val core = when {
            sent != null && runs(sent) != null -> sent
            // Neither a core this app knows nor a console's folder: used when RetroArch has made that folder here.
            sent != null && Systems.of(sent) == null -> here.firstOrNull { it.equals(sent, ignoreCase = true) }
            else -> coreHere(rom, game) ?: here.filter { runs(it)?.contains(Systems.canon(rom.platform)) == true }.singleOrNull()
        }?.takeIf(::safeFolderName) ?: return null
        return join(base, here.firstOrNull { it.equals(core, ignoreCase = true) } ?: core)
    }

    /** The core this game was last played with here, else the one a game of its system was. */
    private fun coreHere(rom: RemoteRom, game: HereGame): String? {
        val system = Systems.canon(rom.platform)
        val able = played.filter { runs(it.core)?.contains(system) == true }
        // Its own line, by its file. One of its name from another folder is another game's.
        val folder = File(game.path).parentFile?.name.orEmpty()
        val own = (able.firstOrNull { PlayedFiles.same(it, game.path) } ?: able.firstOrNull { it.stem.equals(game.stem, ignoreCase = true) && (it.path.isEmpty() || it.parent.equals(folder, ignoreCase = true)) })?.core; if (own != null) return own
        // Its states lie with one core here: it is played with that one, whatever another game was tried with (PR-FIND-3.3).
        val base = at(game.path)?.let { join(it.folder, it.name.takeIf { sorting.byGamesFolder }) }
        return base?.let { states.below(it).filter { core -> runs(core)?.contains(system) == true && states.holds(join(it, core), game.stem) }.singleOrNull() }
            ?: able.firstOrNull { Systems.canon(it.parent) == system || runs(it.core)?.size == 1 }?.core
    }
}

/** Reads the two files of RetroArch's that say where it keeps a game's save. Neither is ever written. */
object RetroArchFiles {
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    /** RetroArch's list of what was played, newest first. A list that cannot be read says nothing. */
    fun played(text: String): List<Played> {
        val items = (runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject)?.get("items") as? JsonArray ?: return emptyList()
        return items.mapNotNull { item ->
            fun said(name: String) = ((item as? JsonObject)?.get(name) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull.orEmpty()
            // A game inside an archive is written "archive.zip#game.gba".
            val path = said("path").substringBefore('#').replace('\\', '/')
            val inside = said("path").substringAfter('#', "").replace('\\', '/').substringAfterLast('/').substringBeforeLast('.').ifBlank { null }
            // "Nintendo - Game Boy Advance (mGBA)": the core's own name, which is also its folder's, is in the brackets.
            val core = Regex("\\(([^()]+)\\)\\s*$").find(said("core_name"))?.groupValues?.get(1)?.trim().orEmpty()
            val stem = path.substringAfterLast('/').let { if ('.' in it) it.substringBeforeLast('.') else it }
            if (stem.isBlank() || !safeFolderName(core)) null else Played(stem, path.substringBeforeLast('/', "").substringAfterLast('/'), core, path.substringAfterLast('/'), inside, path)
        }
    }

    /** The whole path of the game file at the top of that list; for a game in an archive, the archive's. */
    fun lastPath(text: String): String? = (((runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject)?.get("items") as? JsonArray)?.firstOrNull() as? JsonObject)
        ?.let { (it["path"] as? JsonPrimitive)?.contentOrNull }?.substringBefore('#')?.replace('\\', '/')?.ifBlank { null }

    private fun on(text: String, name: String): Boolean? = Regex("(?m)^\\s*$name\\s*=\\s*\"?(true|false)\"?").find(text)?.groupValues?.get(1)?.toBooleanStrictOrNull()

    /**
     * The folders RetroArch saves to. One left at "default", or not used because files are kept beside the
     * games, is not named: what RetroArch does then is not made up here.
     */
    fun folders(text: String): SaveFolders {
        fun named(name: String): String? = Regex("(?m)^[ \\t]*$name[ \\t]*=[ \\t]*\"([^\"\\r\\n]*)\"").find(text)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotEmpty() && it != "default" && !it.startsWith(":") && !it.startsWith("~") }?.let { it.trimEnd('/').ifEmpty { null } }
        val withGames = on(text, "savestates_in_content_dir") == true
        val states = named("savestate_directory").takeIf { !withGames }
        return SaveFolders(
            named("savefile_directory").takeIf { on(text, "savefiles_in_content_dir") != true }, states,
            besideGames = on(text, "savefiles_in_content_dir") == true,
            statesUnnamed = states == null && !withGames && Regex("(?m)^[ \\t]*savestate_directory[ \\t]*=").containsMatchIn(text),
            statesBeside = withGames,
        )
    }

    /** How RetroArch sorts save states: apart from saves. What the settings leave out is as RetroArch itself has it at first. */
    fun stateSorting(text: String): SaveSorting =
        SaveSorting(on(text, "sort_savestates_enable") ?: true, on(text, "sort_savestates_by_content_enable") ?: false, on(text, "savestates_in_content_dir") ?: false)

    /** How RetroArch sorts saves. Null when the settings do not say. */
    fun sorting(text: String): SaveSorting? {
        fun on(name: String): Boolean? = on(text, name)
        return SaveSorting(on("sort_savefiles_enable") ?: return null, on("sort_savefiles_by_content_enable") ?: false, on("savefiles_in_content_dir") ?: false)
    }
}

/**
 * Of several games here of one name, the one RetroArch made a save for (PR-MATCH-2). It is told by where the save is: with its
 * game, for saves kept so; in a folder called as its game's is, as RetroArch sorts them. Else by what was played last under
 * that name with the core whose folder it is in. Null when nothing says.
 */
class RetroArchChoice(private val played: List<Played>, /** For saves kept with the games: the folder a game is in, as the saves' tree names it. */ private val beside: ((LocalGame) -> String?)? = null) {
    operator fun invoke(games: List<LocalGame>, save: LocalSave): LocalGame? {
        fun parent(game: LocalGame) = File(game.path).parentFile?.name.orEmpty()
        if (beside != null) {
            // The nearest folder counts: a game at the top is not the one a save further down is of.
            val within = games.mapNotNull { game -> beside.invoke(game)?.takeIf { it.isEmpty() || save.relativePath.startsWith("$it/", ignoreCase = true) }?.let { game to it.length } }
            val nearest = within.maxOfOrNull { it.second }
            return within.filter { it.second == nearest }.map { it.first }.singleOrNull()
        }
        games.filter { game -> save.folders.any { it.equals(parent(game), ignoreCase = true) } }.singleOrNull()?.let { return it }
        val last = played.firstOrNull { one -> one.stem.equals(save.stem, ignoreCase = true) && (save.folders.isEmpty() || save.folders.any { it.equals(one.core, ignoreCase = true) || it.equals(one.parent, ignoreCase = true) }) } ?: return null
        games.singleOrNull { PlayedFiles.same(last, it.path) }?.let { return it }
        val named = games.filter { it.fileName.equals(last.fileName, ignoreCase = true) }
        return named.singleOrNull() ?: named.singleOrNull { parent(it).equals(last.parent, ignoreCase = true) }
    }
}

/**
 * Where RetroArch plays games from, by its own list, newest first.
 *
 * With RetroArch's settings at hand the folder is known. Without them it is told by the folders that are
 * there: RetroArch makes a core's folder the first time that core runs a game. A folder the list points to
 * that is not there says the saves folder is another one now, or that saves were sorted differently then,
 * and nothing is taken from it.
 *
 * Saves kept with the games are sorted the same way, only that each game's own folder is the start of it: [beside]
 * says which that is.
 */
class RetroArchPlaces(
    private val savesRoot: File,
    private val played: List<Played>,
    private val sorting: SaveSorting?,
    /** The games on this device: the system each file name here is of. */
    here: List<Pair<String, String>>,
    private val corePlatforms: Map<String, Set<String>> = Matcher.DEFAULT_CORE_PLATFORMS,
    private val beside: ((RemoteRom) -> GameAt?)? = null,
    /** The files of the games on this device, by their path: the system each is of. */
    files: Map<String, String> = emptyMap(),
) : PlaysFrom {
    private val paths = PlayedFiles(files.keys)
    private val byFile = files.mapKeys { PlayedFiles.plain(it.key) }
    private val filesNamed = files.entries.groupBy({ it.key.replace('\\', '/').substringAfterLast('/').substringBeforeLast('.').lowercase() }, { it.value })
    private val byName = here.groupBy({ it.first.lowercase() }, { it.second })
    private val folders = mutableMapOf<Pair<Played, GameAt?>, List<String>>()

    private fun runs(core: String): Set<String>? = Matcher.platformsOf(core, corePlatforms)?.map(Systems::canon)?.toSet()

    /** Whether a line is about the game whose file here is [file], called [name]. */
    private fun isOf(line: Played, name: String?, file: String?): Boolean {
        if (file != null && paths.knows(line)) return PlayedFiles.same(line, file)
        if (!line.stem.equals(name, ignoreCase = true)) return false
        // Its file is not here any more: with several games of that name here, the folder it was in says which, or nothing does.
        val able = runs(line.core)
        return file == null || filesNamed[line.stem.lowercase()].orEmpty().count { able?.contains(it) != false } < 2 || File(file).parentFile?.name.equals(line.parent, ignoreCase = true)
    }

    override fun game(rom: RemoteRom, nameHere: String?, fileHere: String?): List<String> {
        val system = Systems.canon(rom.platform)
        val at = beside?.let { it(rom) ?: return emptyList() }
        // Not sorted by core, a save kept with its game has one place, played or not.
        if (at != null && sorting != null && !sorting.byCore) return listOf(join(at.folder, at.name.takeIf { sorting.byGamesFolder }))
        return played.filter { isOf(it, nameHere, fileHere) && runs(it.core)?.contains(system) != false }.map { foldersOf(it, at) }.firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    override fun before(rom: RemoteRom, called: String, fileHere: String?): List<String> {
        val at = beside?.let { it(rom) ?: return emptyList() }; val system = Systems.canon(rom.platform); val parent = fileHere?.let { File(it).parentFile?.name }
        return played.filter { !paths.knows(it) && it.stem.equals(called, ignoreCase = true) && (parent == null || it.parent.isEmpty() || it.parent.equals(parent, ignoreCase = true)) && runs(it.core)?.contains(system) != false }
            .map { foldersOf(it, at) }.firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    override fun uses(rom: RemoteRom, folder: String): Int {
        // In a folder that is no core's nothing depends on the core.
        val core = folder.split('/').lastOrNull { runs(it) != null } ?: return 1; val system = Systems.canon(rom.platform)
        return played.filter { it.core.equals(core, ignoreCase = true) && systemOf(it) == system }.distinctBy { it.stem.lowercase() }.size
    }

    override fun again(rom: RemoteRom, folder: String): String? {
        // With its game: the game's own folder as it is now, and in it that of the core.
        val at = beside?.let { it(rom) ?: return null } ?: return folder
        return join(at.folder, at.name.takeIf { sorting?.byGamesFolder == true }, folder.split('/').lastOrNull { runs(it) != null }.takeIf { sorting?.byCore != false })
    }

    private fun join(vararg parts: String?) = parts.filterNot { it.isNullOrEmpty() }.joinToString("/")

    /** The system the game of one line of the list is for. Null when that cannot be told. */
    private fun systemOf(entry: Played): String? {
        val able = runs(entry.core)
        byFile[PlayedFiles.plain(entry.path)]?.takeIf { able?.contains(it) != false }?.let { return it }
        return byName[entry.stem.lowercase()].orEmpty().filter { able?.contains(it) != false }.distinct().singleOrNull() ?: able?.singleOrNull()
            // Its file is gone or has another name now: the folder it was in says for which console it was.
            ?: Systems.of(entry.parent)?.id?.takeIf { able?.contains(it) == true }
    }

    /** The folder last used for each system, worked out once. */
    private val systems: Map<String, String> by lazy {
        val found = mutableMapOf<String, String>()
        for (entry in played) {
            val system = systemOf(entry) ?: continue
            // A game with a file in several folders does not say which of them is the one in use.
            if (system !in found) foldersOf(entry).singleOrNull()?.let { found[system] = it }
        }
        found
    }

    override fun system(rom: RemoteRom): String? {
        val system = Systems.canon(rom.platform)
        val at = beside?.let { it(rom) ?: return null } ?: return systems[system]
        return played.firstOrNull { systemOf(it) == system }?.let { foldersOf(it, at).singleOrNull() }
    }

    override val withGames: Boolean get() = beside != null

    override fun unplayed(rom: RemoteRom, sent: String): String? {
        val at = beside?.invoke(rom) ?: return null
        val base = join(at.folder, at.name.takeIf { sorting?.byGamesFolder == true })
        if (sorting?.byCore == false) return base
        val system = Systems.canon(rom.platform)
        // The one core whose folder is here already, for this system; else the core the save was played with elsewhere.
        val made = (if (base.isEmpty()) savesRoot else File(savesRoot, base)).listFiles().orEmpty().filter { it.isDirectory && runs(it.name)?.contains(system) == true }.map { it.name }
        return (made.singleOrNull() ?: sent.split('/').lastOrNull { runs(it)?.contains(system) == true })?.takeIf(::safeFolderName)?.let { join(base, it) }
    }

    override fun plain(rom: RemoteRom, folder: String): String {
        val at = beside?.invoke(rom)?.folder ?: return folder
        return if (folder == at) "" else folder.removePrefix("$at/")
    }

    private fun foldersOf(entry: Played, at: GameAt? = null): List<String> = folders.getOrPut(entry to at) {
        val set = sorting
        val base = at?.folder.orEmpty()
        val parent = at?.name ?: entry.parent
        if (set != null) {
            if (set.besideGames && at == null) return@getOrPut emptyList()
            val parts = listOfNotNull(parent.takeIf { set.byGamesFolder }, entry.core.takeIf { set.byCore })
            if (parts.any { !safeFolderName(it) }) return@getOrPut emptyList()
            // A core this app knows by its folder's name is taken at its word, made or not. Another's folder may be
            // called something else than the core is, and is used only when it is there.
            val sure = !set.byCore || runs(entry.core) != null
            return@getOrPut listOfNotNull(present(parts, base) ?: join(base, *parts.toTypedArray()).takeIf { sure })
        }
        val sorted = listOf(listOf(parent, entry.core), listOf(entry.core), listOf(parent)).mapNotNull { present(it, base) }.distinct()
        val holding = (sorted + base).filter { holds(it, entry.stem) }
        holding.ifEmpty { listOfNotNull(sorted.firstOrNull()) }
    }

    private fun isSave(name: String) = SaveScanner.SAVE_EXTENSIONS.any { name.endsWith(it, ignoreCase = true) }

    private fun holds(folder: String, stem: String): Boolean =
        (if (folder.isEmpty()) savesRoot else File(savesRoot, folder)).listFiles().orEmpty().any { it.isFile && isSave(it.name) && it.name.substringBeforeLast('.').equals(stem, ignoreCase = true) }

    /** A folder below the saves folder as it is spelled here, or null when it is not here. */
    private fun present(parts: List<String>, base: String): String? {
        if (parts.any { !safeFolderName(it) }) return null
        var at = if (base.isEmpty()) savesRoot else File(savesRoot, base)
        for (part in parts) {
            at = at.listFiles().orEmpty().filter { it.isDirectory }.let { here -> here.firstOrNull { it.name == part } ?: here.firstOrNull { it.name.equals(part, ignoreCase = true) } } ?: return null
        }
        return at.relativeTo(savesRoot).invariantSeparatorsPath
    }

}
