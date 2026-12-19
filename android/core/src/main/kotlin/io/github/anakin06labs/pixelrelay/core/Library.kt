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

/** What a disc's name says of it. Only ever shown: which game a disc belongs to is what a playlist says (R94), never its name. */
object Discs {
    private val MARK = Regex("\\s*[(\\[](?:disc|disk|cd)\\s*(\\d+|[a-d])(?:\\s*of\\s*\\d+)?[)\\]]", RegexOption.IGNORE_CASE)

    /** "Disc 2" for a name that says so, null for a name that names no disc. */
    fun label(title: String): String? = MARK.find(title)?.groupValues?.get(1)?.let { "Disc ${it.uppercase()}" }
}

/**
 * The files a game's entry file names. A playlist (`.m3u`) names its discs; a disc sheet (`.cue`, `.gdi`)
 * names its tracks. Only what the entry itself says is gone by: no file is taken for part of a game
 * because of its name or its place. A name is followed only inside the entry's own folder.
 */
object GameFiles {
    val SHEETS = setOf("cue", "gdi")
    private val CUE = Regex("^FILE\\s+(?:\"([^\"]+)\"|(\\S+))", RegexOption.IGNORE_CASE)
    private val GDI = Regex("^\\d+\\s+\\d+\\s+\\d+\\s+\\d+\\s+(?:\"([^\"]+)\"|(\\S+))")
    private val DRIVE = Regex("^[A-Za-z]:")

    /**
     * The files [entry] names that are here, in the order it names them. Empty for a file that names none.
     * [listed] is what each folder holds, kept between calls: a folder of hundreds of playlists is read once, not once for each.
     */
    fun named(entry: File, listed: MutableMap<String, Array<File>> = mutableMapOf()): List<File> {
        val kind = entry.extension.lowercase()
        if (kind != "m3u" && kind !in SHEETS || entry.length() !in 1..262_144) return emptyList()
        val lines = runCatching { entry.readLines() }.getOrDefault(emptyList()).map { it.trim().removePrefix("\uFEFF") }
        fun first(found: kotlin.text.MatchResult): String = found.groupValues[1].ifEmpty { found.groupValues[2] }
        val names = when (kind) {
            "m3u" -> lines.filter { it.isNotEmpty() && !it.startsWith("#") }
            "cue" -> lines.mapNotNull { CUE.find(it)?.let(::first) }
            else -> lines.drop(1).mapNotNull { GDI.find(it)?.let(::first) }
        }
        val folder = entry.parentFile ?: return emptyList()
        return names.mapNotNull { find(folder, it, listed) }.filter { it.path != entry.path }.distinctBy { it.path }
    }

    /** Every file of the game [entry] starts: what it names, and what each disc sheet among those names. */
    fun members(entry: File, listed: MutableMap<String, Array<File>> = mutableMapOf()): List<File> =
        named(entry, listed).flatMap { listOf(it) + if (it.extension.lowercase() in SHEETS) named(it, listed) else emptyList() }.filter { it.path != entry.path }.distinctBy { it.path }

    /** A name as an entry writes it, found below [folder]. Capitals are not held against it: lists written on Windows often differ. */
    private fun find(folder: File, name: String, listed: MutableMap<String, Array<File>>): File? {
        val parts = name.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || ".." in parts || name.startsWith("/") || name.startsWith("\\") || DRIVE.containsMatchIn(name)) return null
        var at = folder
        // The file as the folder itself spells it: where capitals do not count, asking for a name finds it under any spelling.
        for (part in parts) at = listed.getOrPut(at.path) { at.listFiles() ?: emptyArray() }.let { inside -> inside.firstOrNull { it.name == part } ?: inside.firstOrNull { it.name.equals(part, ignoreCase = true) } } ?: return null
        return at.takeIf { it.isFile }
    }

    /** [file]'s path below [folder], with forward slashes. */
    fun below(folder: File, file: File): String = file.path.removePrefix(folder.path).replace('\\', '/').trimStart('/')
}

/** A game file found on this device. */
data class LocalGame(
    /** The system's id, as [Systems.canon] gives it. */
    val system: String,
    /** The file's name, extension included. */
    val fileName: String,
    val path: String,
    val sizeBytes: Long,
    /** False for a game made of several files: its entry file, here, and [members]. */
    val singleFile: Boolean = true,
    /** For a game that is a playlist of discs: each disc, as the game file it also is. */
    val discs: List<LocalGame> = emptyList(),
    /** Every other file of the game, as the entry file names them: paths below the entry's folder. [sizeBytes] counts them. */
    val members: List<String> = emptyList(),
    /** For a disc a playlist names: the playlist's name without its ending, which is the game the disc belongs to. */
    val playlist: String? = null,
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
     * with the most system-named folders in it.
     */
    fun detect(storageRoots: List<File>): File? {
        val candidates = mutableListOf<File>()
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
     * levels below it with the most system-named folders. The fullest comes first.
     */
    fun detectAll(storageRoots: List<File>): List<File> =
        storageRoots.mapNotNull { root ->
            val best = detect(listOf(root)) ?: return@mapNotNull null
            best to score(best)
        }.distinctBy { it.first.path }.sortedByDescending { it.second }.map { it.first }

    /**
     * The games in a folder the user linked: either a folder holding a folder per system, or one
     * system's own folder (named after the system), for people who keep an emulator's games apart.
     */
    fun scanAny(folder: File): List<LocalGame> =
        if (score(folder) == 0 && Systems.of(folder.name) != null) scan(folder.parentFile ?: folder, only = folder) else scan(folder)

    /** Every game in a games folder: files in each system folder, and one folder further down. */
    fun scan(root: File, only: File? = null): List<LocalGame> {
        val games = mutableListOf<LocalGame>()
        for (folder in (only?.let(::listOf) ?: root.listFiles().orEmpty().filter { it.isDirectory }.sortedBy { it.name })) {
            val system = Systems.of(folder.name) ?: continue
            val entries = folder.listFiles().orEmpty()
            val files = entries.filter(::isGame) +
                entries.filter { it.isDirectory && it.name.lowercase() !in NOT_GAME_FOLDERS && !it.name.startsWith(".") }
                    .flatMap { it.listFiles().orEmpty().filter(::isGame) }
            // A playlist (.m3u) names the discs of one game, and a disc sheet (.cue, .gdi) its tracks: the game is its
            // entry file and every file that names. It is shown once, under the entry's name.
            val playlists = (entries.toList() + entries.filter { it.isDirectory && it.name.lowercase() !in NOT_GAME_FOLDERS }.flatMap { it.listFiles().orEmpty().toList() })
                .filter { it.isFile && it.extension.equals("m3u", ignoreCase = true) }
            fun whole(entry: File, parts: List<File>, discs: List<LocalGame> = emptyList(), playlist: String? = null) = LocalGame(
                system.id, entry.name, entry.path, entry.length() + parts.sumOf { it.length() }, singleFile = parts.isEmpty(), discs = discs,
                members = parts.map { GameFiles.below(entry.parentFile, it) }, playlist = playlist,
            )
            val taken = mutableSetOf<String>()
            // What each folder holds, read once for the whole system however many playlists and sheets name files in it.
            val listed = mutableMapOf<String, Array<File>>()
            for (list in playlists.sortedBy { it.name.lowercase() }) {
                val named = GameFiles.named(list, listed)
                // A playlist naming one file is only another way to start that file: the file stays the game.
                if (named.size < 2) continue
                val parts = GameFiles.members(list, listed)
                taken += parts.map { it.path }
                games += whole(list, parts, named.map { whole(it, GameFiles.named(it, listed).takeIf { _ -> it.extension.lowercase() in GameFiles.SHEETS }.orEmpty(), playlist = list.nameWithoutExtension) })
            }
            val tracks = files.filter { it.extension.lowercase() in GameFiles.SHEETS && it.path !in taken }.associateWith { GameFiles.named(it, listed) }
            taken += tracks.values.flatten().map { it.path }
            for (file in files.sortedBy { it.name.lowercase() }) {
                if (file.path in taken) continue
                games += whole(file, tracks[file].orEmpty())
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
    /** For a game of several files that is on both sides: the server holds only some of them. The rest can be sent. */
    val partThere: Boolean = false,
) {
    /** It is here and the server does not have it, or not all of it: it can be sent. */
    val canSend: Boolean get() = here && (!onServer || partThere)
    /** The server has it and this device does not: it can be fetched. */
    val canFetch: Boolean get() = !here && onServer && rom!!.fileName.isNotEmpty()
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
        // A playlist of discs is one game. Only where the server already lists its discs as games of their own is
        // it shown disc by disc, as the server has it: each disc is then tied to its own game there.
        val remoteNames = remoteBySystem.mapValues { (_, roms) -> roms.map { relax(it.nameNoExtension) }.toSet() }
        val localBySystem = local.flatMap { game ->
            val there = remoteNames[game.system].orEmpty()
            if (game.discs.isNotEmpty() && relax(game.stem) !in there && game.discs.any { relax(it.stem) in there }) game.discs else listOf(game)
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
