package io.github.anakin06labs.pixelrelay.core

import java.io.File

/** A game system, under the folder name RomM uses for it, with the other folder names people give it. */
class GameSystem(val id: String, val name: String, val disc: Boolean = false, vararg val aliases: String)

/** The systems this app recognises by folder name, on the device and on the server alike. */
object Systems {
    val all = listOf(
        GameSystem("gb", "Game Boy", false, "gameboy"),
        GameSystem("gbc", "GBC", false, "gameboycolor"),
        GameSystem("gba", "GBA", false, "gameboyadvance"),
        GameSystem("nes", "NES", false, "famicom", "fc"),
        GameSystem("snes", "SNES", false, "sfc", "superfamicom", "snesna", "supernintendo"),
        GameSystem("n64", "N64", false, "nintendo64"),
        GameSystem("nds", "DS", false, "ds", "nintendods"),
        GameSystem("3ds", "3DS", false, "n3ds", "nintendo3ds"),
        GameSystem("ngc", "GameCube", true, "gc", "gamecube"),
        GameSystem("wii", "Wii", true),
        GameSystem("wiiu", "Wii U", true),
        GameSystem("switch", "Switch", false, "nintendoswitch"),
        GameSystem("psx", "PS1", true, "ps1", "ps", "playstation"),
        GameSystem("ps2", "PS2", true, "playstation2"),
        GameSystem("ps3", "PS3", true),
        GameSystem("psp", "PSP", true),
        GameSystem("psvita", "PS Vita", false, "vita"),
        GameSystem("genesis", "Mega Drive", false, "megadrive", "md", "genesis-slash-megadrive"),
        GameSystem("sms", "Master System", false, "mastersystem"),
        GameSystem("gamegear", "Game Gear", false, "gg"),
        GameSystem("saturn", "Saturn", true, "segasaturn"),
        GameSystem("dc", "Dreamcast", true, "dreamcast"),
        GameSystem("segacd", "Mega-CD", true, "megacd"),
        GameSystem("sega32", "32X", false, "sega32x", "32x"),
        GameSystem("tg16", "PC Engine", false, "pce", "pcengine", "turbografx16", "turbografx-16-slash-pc-engine"),
        GameSystem("neogeoaes", "Neo Geo", false, "neogeo"),
        GameSystem("arcade", "Arcade", false, "mame", "fbneo", "fba"),
        GameSystem("atari2600", "Atari 2600"),
        GameSystem("atari7800", "Atari 7800"),
        GameSystem("lynx", "Lynx", false, "atarilynx"),
        GameSystem("neo-geo-pocket", "Neo Geo Pocket", false, "ngp"),
        GameSystem("neo-geo-pocket-color", "Neo Geo Pocket Color", false, "ngpc"),
        GameSystem("wonderswan", "WonderSwan", false, "ws"),
        GameSystem("wonderswan-color", "WonderSwan Color", false, "wsc", "wonderswancolor"),
        GameSystem("virtualboy", "Virtual Boy", false, "vb"),
    )

    private val byName: Map<String, GameSystem> =
        all.flatMap { system -> (listOf(system.id) + system.aliases).map { it.lowercase() to system } }.toMap()

    /** The system a folder name stands for, or null when it is not one this app knows. */
    fun of(folder: String): GameSystem? = byName[folder.lowercase()]

    /** One id for a system whatever its folder is called; an unknown folder is its own id. */
    fun canon(folder: String): String = of(folder)?.id ?: folder.lowercase()

    fun name(id: String): String = of(id)?.name ?: id.uppercase()
}

/** The discs of a multi-disc game, told by their names. */
object Discs {
    private val MARK = Regex("\\s*[(\\[](?:disc|disk|cd)\\s*(\\d+|[a-d])(?:\\s*of\\s*\\d+)?[)\\]]", RegexOption.IGNORE_CASE)

    /** A disc's name without the part that says which disc it is: the name of the game the disc belongs to. */
    fun gameTitle(title: String): String = MARK.replace(title, "").trim().ifEmpty { title }

    /** "Disc 2" for a name that says so, null for a name that names no disc. */
    fun label(title: String): String? = MARK.find(title)?.groupValues?.get(1)?.let { "Disc ${it.uppercase()}" }
}

/** A game file found on this device. */
data class LocalGame(
    /** The system's id, as [Systems.canon] gives it. */
    val system: String,
    /** The file's name, extension included. */
    val fileName: String,
    val path: String,
    val sizeBytes: Long,
    /** False for a game made of several files, which this version does not send. */
    val singleFile: Boolean = true,
    /** For a game that is a playlist of discs: each disc, as the game file it also is. */
    val discs: List<LocalGame> = emptyList(),
) {
    val stem: String get() = fileName.substringBeforeLast('.', fileName)
}

/** Finds the games folder and the games in it, by looking at what the storage holds. */
object RomFolders {
    private val NOT_GAMES = setOf(
        "txt", "xml", "srm", "sav", "state", "png", "jpg", "jpeg", "gif", "cfg", "ini", "nfo", "dat", "db",
        "bak", "mp4", "pdf", "json", "log", "m3u", "sbi", "ips", "bps", "part", "nomedia", "oops",
    )
    private val NOT_GAME_FOLDERS = setOf(
        "media", "images", "videos", "saves", "states", "manuals", "covers", "bios", "system", "3dboxes", "backcovers", "fanart",
        "marquees", "miximages", "physicalmedia", "screenshots", "titlescreens", "boxart", "snaps", "wheel",
        // An emulator that keeps its own data beside the games (Azahar, Dolphin and others do).
        "cheats", "config", "gpu_drivers", "log", "logs", "nand", "sdmc", "shaders", "sysdata", "cache", "dump", "load", "textures", "user",
    )
    private val NOT_ROOTS = setOf("downloaded_media", "media", "gamelists", "saves", "states", "bios", "themes")
    private val SKIPPED_TOP = setOf("android", "dcim", "pictures", "music", "movies", "alarms", "notifications", "ringtones", "podcasts")

    /** How many system folders below [folder] hold at least one game. */
    fun score(folder: File): Int {
        // A front end's artwork folder also has a folder per system; it holds pictures, not games.
        if (folder.name.lowercase() in NOT_ROOTS) return 0
        return folder.listFiles().orEmpty().count { child ->
            child.isDirectory && Systems.of(child.name) != null && child.listFiles().orEmpty().any { inside ->
                isGame(inside) || (inside.isDirectory && inside.name.lowercase() !in NOT_GAME_FOLDERS && inside.listFiles().orEmpty().any(::isGame))
            }
        }
    }

    /**
     * The folder most likely to be the games folder: the one, up to two levels below a storage root,
     * with the most system-named folders in it. [hints] are folders named by a front end's settings.
     */
    fun detect(storageRoots: List<File>, hints: List<File> = emptyList()): File? {
        val candidates = hints.toMutableList()
        for (root in storageRoots) {
            for (top in root.listFiles().orEmpty().filter { it.isDirectory && it.name.lowercase() !in SKIPPED_TOP && !it.name.startsWith(".") }) {
                candidates += top
                candidates += top.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith(".") }
            }
        }
        return candidates.distinctBy { it.path }.map { it to score(it) }.filter { it.second > 0 }.maxByOrNull { it.second }?.first
    }

    /**
     * The games folder on each storage that has one: for every storage root, the folder up to two
     * levels below it with the most system-named folders. The fullest comes first. A folder a front end
     * names counts for the storage it is on.
     */
    fun detectAll(storageRoots: List<File>, hints: List<File> = emptyList()): List<File> =
        storageRoots.mapNotNull { root ->
            val best = detect(listOf(root), hints.filter { it.path == root.path || it.path.startsWith(root.path + File.separator) }) ?: return@mapNotNull null
            best to score(best)
        }.distinctBy { it.first.path }.sortedByDescending { it.second }.map { it.first }

    /** The games folder an ES-DE settings file names, if it names one. */
    fun fromEsDe(settingsXml: String, home: String): File? =
        Regex("name=\"ROMDirectory\"\\s+value=\"([^\"]+)\"").find(settingsXml)?.groupValues?.get(1)
            ?.takeIf { it.isNotBlank() }?.replace("~", home)?.let(::File)

    /**
     * The games in a folder the user linked: either a folder holding a folder per system, or one
     * system's own folder (named after the system), for people who keep an emulator's games apart.
     */
    fun scanAny(folder: File): List<LocalGame> =
        if (score(folder) == 0 && Systems.of(folder.name) != null) scan(folder.parentFile ?: folder, only = folder) else scan(folder)

    /** A line of a front end's game list naming the emulator it launches a system with, if it names one. */
    fun esDeEmulator(gamelistXml: String): String? =
        Regex("<alternativeEmulator>\\s*<label>([^<]+)</label>").find(gamelistXml)?.groupValues?.get(1)?.trim()

    /** One setting from RetroArch's own settings file, such as `savefile_directory`. */
    fun retroArchSetting(cfg: String, name: String): String? =
        Regex("^" + Regex.escape(name) + "\\s*=\\s*\"([^\"]*)\"", RegexOption.MULTILINE).find(cfg)?.groupValues?.get(1)?.takeIf { it.isNotBlank() && it != "default" }

    /** Every game in a games folder: files in each system folder, and one folder further down. */
    fun scan(root: File, only: File? = null): List<LocalGame> {
        val games = mutableListOf<LocalGame>()
        for (folder in (only?.let(::listOf) ?: root.listFiles().orEmpty().filter { it.isDirectory }.sortedBy { it.name })) {
            val system = Systems.of(folder.name) ?: continue
            val entries = folder.listFiles().orEmpty()
            val files = entries.filter(::isGame) +
                entries.filter { it.isDirectory && it.name.lowercase() !in NOT_GAME_FOLDERS && !it.name.startsWith(".") }
                    .flatMap { it.listFiles().orEmpty().filter(::isGame) }
            // A disc described by a .cue (or .gdi) comes with track files of the same folder: one game, several files.
            val sheets = files.filter { it.extension.lowercase() in setOf("cue", "gdi") }
            val sheetFolders = sheets.map { it.parentFile }.toSet()
            // A playlist (.m3u) names the discs of one game: the game is shown once, under the playlist's name.
            val playlists = (entries.toList() + entries.filter { it.isDirectory && it.name.lowercase() !in NOT_GAME_FOLDERS }.flatMap { it.listFiles().orEmpty().toList() })
                .filter { it.isFile && it.extension.equals("m3u", ignoreCase = true) && it.length() in 1..65_536 }
            val discs = mutableSetOf<String>()
            for (list in playlists.sortedBy { it.name.lowercase() }) {
                val named = runCatching { list.readLines() }.getOrDefault(emptyList()).map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
                    .map { File(list.parentFile, it) }.filter { it.isFile }.distinctBy { it.path }
                // A playlist naming one file is only another way to start that file: the file stays the game.
                if (named.size < 2) continue
                discs += named.map { it.path }
                games += LocalGame(
                    system.id, list.name, list.path, named.sumOf { it.length() }, singleFile = false,
                    discs = named.map { LocalGame(system.id, it.name, it.path, it.length(), singleFile = it.extension.lowercase() !in setOf("cue", "gdi")) },
                )
            }
            for (file in files.sortedBy { it.name.lowercase() }) {
                val ext = file.extension.lowercase()
                if (file.path in discs) continue
                if (ext in setOf("bin", "img", "raw", "sub", "ccd") && file.parentFile in sheetFolders) continue
                games += LocalGame(system.id, file.name, file.path, file.length(), singleFile = ext !in setOf("cue", "gdi"))
            }
        }
        return games
    }

    fun notAGame(fileName: String): Boolean = '.' in fileName && fileName.substringAfterLast('.').lowercase() in NOT_GAMES

    private fun isGame(file: File): Boolean =
        // A game file has an extension. A bare name such as play_time is an emulator's own note.
        file.isFile && !file.name.startsWith(".") && file.length() > 0 && file.extension.isNotEmpty() && file.extension.lowercase() !in NOT_GAMES
}

/** One game as the library shows it: on this device, on the server, or both. */
data class LibraryGame(
    val system: String,
    /** The file name without its extension. */
    val title: String,
    val local: LocalGame?,
    val rom: RemoteRom?,
    /** How the file here and the game on the server were tied together; see [Linked]. Null when they are not. */
    val how: String? = null,
) {
    val key: String get() = system + "/" + (local?.fileName ?: rom?.fileName?.ifEmpty { rom.nameNoExtension } ?: title)
    val here: Boolean get() = local != null
    val onServer: Boolean get() = rom != null
    val sizeBytes: Long get() = local?.sizeBytes ?: rom?.sizeBytes ?: 0
}

/** Puts the device's games and the server's games side by side. */
object LibraryBuilder {
    private fun relax(name: String) = name.lowercase().filter { it.isLetterOrDigit() }

    /**
     * A game on both sides is found by its file name, then by its name apart from capitals and spacing,
     * then by its contents: [md5Of] is asked only for small files that no name matched.
     */
    fun build(
        local: List<LocalGame>,
        remote: List<RemoteRom>,
        /** A link kept from an earlier look: the server's id for this file's game. It is used before any name is compared. */
        kept: (LocalGame) -> Long? = { null },
        md5Of: (LocalGame) -> String? = { null },
    ): List<LibraryGame> {
        val result = mutableListOf<LibraryGame>()
        // A stray text or picture file in the server's folder is listed there as a game; it is not one.
        val remoteBySystem = remote.filterNot { RomFolders.notAGame(it.fileName) }.groupBy { Systems.canon(it.platform) }
        // A playlist of discs is shown as one game only where the server holds it as one game. Anywhere else
        // its discs are listed one by one, as the files they are: each can be sent, and each has its own save.
        val remoteNames = remoteBySystem.mapValues { (_, roms) -> roms.map { relax(it.nameNoExtension) }.toSet() }
        val localBySystem = local.flatMap { game ->
            if (game.discs.isNotEmpty() && relax(game.stem) !in remoteNames[game.system].orEmpty()) game.discs else listOf(game)
        }.groupBy { it.system }
        for (system in (remoteBySystem.keys + localBySystem.keys)) {
            val left = remoteBySystem[system].orEmpty().toMutableList()
            val unmatched = mutableListOf<LocalGame>()
            // Kept links first, so a file that was tied to a game stays tied to it whatever else has the same name.
            val fresh = mutableListOf<LocalGame>()
            for (game in localBySystem[system].orEmpty()) {
                val id = kept(game)
                // "None of them", said by hand: the file stays untied, and no name is compared.
                if (id == LinkLedger.NONE) { result += LibraryGame(system, game.stem, game, null, Linked.HAND); continue }
                val rom = id?.let { left.firstOrNull { rom -> rom.id == it } }
                if (rom != null) { left -= rom; result += LibraryGame(system, game.stem, game, rom, "kept") } else fresh += game
            }
            for (game in fresh) {
                val exact = left.firstOrNull { it.fileName == game.fileName } ?: left.firstOrNull { it.nameNoExtension == game.stem }
                val rom = exact ?: left.firstOrNull { relax(it.nameNoExtension) == relax(game.stem) }
                if (rom != null) { left -= rom; result += LibraryGame(system, game.stem, game, rom, if (exact != null) Linked.NAME else Linked.LOOSE) } else unmatched += game
            }
            val byHash = left.filter { it.md5 != null }.groupBy { it.md5!!.lowercase() }
            for (game in unmatched) {
                val rom = if (byHash.isEmpty() || game.sizeBytes > HASH_LIMIT) null
                else left.firstOrNull { it.sizeBytes == game.sizeBytes && it.md5 != null }?.let { md5Of(game)?.lowercase()?.let { hash -> byHash[hash]?.firstOrNull { it in left } } }
                if (rom != null) left -= rom
                result += LibraryGame(system, game.stem, game, rom, if (rom != null) Linked.CONTENTS else null)
            }
            for (rom in left) result += LibraryGame(system, rom.nameNoExtension, null, rom)
        }
        return result.sortedWith(compareBy({ it.system }, { it.title.lowercase() }))
    }

    /** Files larger than this are matched by name only; reading a whole disc image to compare it is too slow. */
    const val HASH_LIMIT = 64L * 1024 * 1024
}
