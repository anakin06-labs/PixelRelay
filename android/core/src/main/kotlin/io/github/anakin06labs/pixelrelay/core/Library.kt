package io.github.anakin06labs.pixelrelay.core

import java.io.File

/** A game system, under the folder name RomM uses for it, with the other folder names people give it. */
class GameSystem(val id: String, val name: String, val disc: Boolean = false, vararg val aliases: String)

/** The systems this app recognizes by folder name, on the device and on the server alike. */
object Systems {
    val all = listOf(
        GameSystem("gb", "Game Boy", false, "gameboy"),
        GameSystem("gbc", "GBC", false, "gameboycolor"),
        GameSystem("gba", "GBA", false, "gameboyadvance"),
        GameSystem("nes", "NES", false, "famicom", "fc"),
        GameSystem("snes", "SNES", false, "sfc", "superfamicom", "snesna", "supernintendo", "supernintendoentertainmentsystem"),
        GameSystem("n64", "N64", false, "nintendo64"),
        GameSystem("nds", "DS", false, "ds", "nintendods"),
        GameSystem("3ds", "3DS", false, "n3ds", "nintendo3ds"),
        GameSystem("ngc", "GameCube", true, "gc", "gamecube"),
        GameSystem("wii", "Wii", true),
        GameSystem("wiiu", "Wii U", true),
        GameSystem("switch", "Switch", false, "nintendoswitch"),
        GameSystem("psx", "PS1", true, "ps1", "ps", "playstation", "playstation1", "psone"),
        GameSystem("ps2", "PS2", true, "playstation2"),
        GameSystem("ps3", "PS3", true),
        GameSystem("psp", "PSP", true),
        GameSystem("psvita", "PS Vita", false, "vita"),
        GameSystem("genesis", "Mega Drive", false, "megadrive", "md", "genesis-slash-megadrive", "megadrivegenesis"),
        GameSystem("sms", "Master System", false, "mastersystem", "mastersystemmarkiii"),
        GameSystem("gamegear", "Game Gear", false, "gg"),
        GameSystem("saturn", "Saturn", true, "segasaturn"),
        GameSystem("dc", "Dreamcast", true, "dreamcast"),
        GameSystem("segacd", "Mega-CD", true, "megacd", "megacdsegacd"),
        GameSystem("sega32", "32X", false, "sega32x", "32x"),
        GameSystem("tg16", "PC Engine", false, "pce", "pcengine", "turbografx16", "turbografx-16-slash-pc-engine", "pcengineturbografx16"),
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

    private val MAKERS = listOf("nintendo", "sony", "sega", "nec", "snk", "atari", "bandai")

    /** A name as compared: its letters and digits alone, so capitals, spaces and dashes make no difference. */
    private fun plain(name: String) = name.lowercase().filter { it.isLetterOrDigit() }

    /** Every way a system is written: its id, its other names, its short name and its full one. */
    private fun written(system: GameSystem): Set<String> = (listOf(system.id, system.name, fullName(system)) + system.aliases).map(::plain).toSet()

    // Lazy, for the full names are read from this object's own list.
    private val byName: Map<String, GameSystem> by lazy { all.flatMap { system -> written(system).map { it to system } }.toMap() }

    /** Names that would stand for more than one system. There are none; a check holds it so. */
    internal fun namesOfSeveral(): Map<String, List<String>> =
        all.flatMap { system -> written(system).map { it to system.id } }.groupBy({ it.first }, { it.second }).filter { it.value.size > 1 }

    /**
     * The system a folder name stands for, or null when it is not one this app knows. However it is written: short, in
     * full, with its maker before it, or with "games" or "roms" after it (PR-GAME-1).
     */
    fun of(folder: String): GameSystem? {
        val whole = plain(folder)
        val names = listOf(whole, whole.removeSuffix("games"), whole.removeSuffix("roms")).distinct()
        return names.firstNotNullOfOrNull { byName[it] }
            ?: names.firstNotNullOfOrNull { name -> MAKERS.firstOrNull { name.startsWith(it) }?.let { byName[name.removePrefix(it)] } }
    }

    /** A system's name written out, where there is room for it: "Game Boy Advance" for GBA. */
    fun fullName(system: String): String = of(system)?.let(::fullName) ?: name(system)

    private fun fullName(system: GameSystem): String = when (system.id) {
        "gbc" -> "Game Boy Color"; "gba" -> "Game Boy Advance"; "nes" -> "Nintendo Entertainment System"; "snes" -> "Super Nintendo"; "n64" -> "Nintendo 64"
        "nds" -> "Nintendo DS"; "3ds" -> "Nintendo 3DS"; "switch" -> "Nintendo Switch"; "psx" -> "PlayStation"; "ps2" -> "PlayStation 2"; "ps3" -> "PlayStation 3"
        "psp" -> "PlayStation Portable"; "psvita" -> "PlayStation Vita"
        else -> system.name
    }

    /** One id for a system whatever its folder is called; an unknown folder is its own id. */
    fun canon(folder: String): String = of(folder)?.id ?: folder.lowercase()

    fun name(id: String): String = of(id)?.name ?: id.uppercase()

    /** Every system this app knows, by its id. */
    val ids: List<String> get() = all.map { it.id }

    /**
     * What a new folder for a system is called: the short name in widest use, where the server's own is another. One list
     * for everyone, and only for a system that has no folder yet (PR-GAME-1).
     */
    fun folderName(system: String): String = FOLDERS[system] ?: system
    private val FOLDERS = mapOf(
        "ngc" to "gc", "3ds" to "n3ds", "dc" to "dreamcast", "sms" to "mastersystem", "sega32" to "sega32x", "neogeoaes" to "neogeo", "lynx" to "atarilynx",
        "neo-geo-pocket" to "ngp", "neo-geo-pocket-color" to "ngpc", "wonderswan-color" to "wonderswancolor",
    )
}

/** What a disc's name says of it. Only ever shown: which game a disc belongs to is what a playlist says (PR-GAME-2), never its name. */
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
        val lines = runCatching { OwnReads.of(entry).readLines() }.getOrDefault(emptyList()).map { it.trim().removePrefix("\uFEFF") }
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
    /** For such a disc: whether it is the first one named. */
    val firstOfPlaylist: Boolean = false,
) {
    val stem: String get() = fileName.substringBeforeLast('.', fileName)

    /** The file that says which game this is: a playlist's first disc, and of a disc sheet the disc itself (PR-GAME-1). */
    val firstDisc: String get() {
        val disc = discs.firstOrNull() ?: this
        val track = disc.members.firstOrNull()?.takeIf { disc.path.substringAfterLast('.').lowercase() in GameFiles.SHEETS } ?: return disc.path
        return File(File(disc.path).parentFile, track).path
    }
}

/** Finds the games folder and the games in it, by looking at what the storage holds. */
object RomFolders {
    private val ARCHIVES = setOf("zip", "7z")
    private val CD = setOf("cue", "bin", "chd", "iso", "img", "ccd", "mds", "mdf", "toc")

    /**
     * The game files the emulators of each system open, by their endings (PR-GAME-1). A file of any other kind is not a game,
     * whatever lies in the folder: a save, a picture, a note, an emulator's or a front end's own file. A playlist is not in
     * the list: it is a game only by the discs it names (PR-GAME-2).
     */
    private val PLAYED: Map<String, Set<String>> = mapOf(
        "gb" to setOf("gb", "gbc", "sgb", "dmg") + ARCHIVES,
        "gbc" to setOf("gbc", "gb", "cgb") + ARCHIVES,
        "gba" to setOf("gba", "agb", "srl", "bin", "gb", "gbc") + ARCHIVES,
        "nes" to setOf("nes", "fds", "unf", "unif") + ARCHIVES,
        "snes" to setOf("sfc", "smc", "fig", "swc", "bs", "st") + ARCHIVES,
        "n64" to setOf("z64", "n64", "v64", "ndd", "bin", "rom") + ARCHIVES,
        "nds" to setOf("nds", "dsi", "ids", "srl") + ARCHIVES,
        "3ds" to setOf("3ds", "3dsx", "cci", "cxi", "cia", "app", "elf", "axf", "zcci", "zcxi", "zcia", "z3dsx") + ARCHIVES,
        "ngc" to setOf("iso", "gcm", "rvz", "wia", "gcz", "ciso", "tgc", "dol", "elf") + ARCHIVES,
        "wii" to setOf("iso", "wbfs", "rvz", "wia", "gcz", "ciso", "wad", "dol", "elf") + ARCHIVES,
        "wiiu" to setOf("wud", "wux", "wua", "rpx", "iso"),
        "switch" to setOf("nup", "nsp", "xci", "nsz", "xcz", "nca", "nro", "nso"),
        "psx" to CD + setOf("pbp", "ecm", "cbn", "exe") + ARCHIVES,
        "ps2" to CD + setOf("cso", "zso", "gz", "nrg", "elf") + ARCHIVES,
        "ps3" to setOf("iso", "pkg", "ps3"),
        "psp" to setOf("iso", "cso", "zso", "chd", "pbp", "elf", "prx") + ARCHIVES,
        "psvita" to setOf("vpk", "pkg", "psvita") + ARCHIVES,
        "genesis" to setOf("md", "gen", "smd", "bin", "68k", "sgd", "sms") + ARCHIVES,
        "sms" to setOf("sms", "bin", "sg") + ARCHIVES,
        "gamegear" to setOf("gg", "sms", "bin") + ARCHIVES,
        "saturn" to CD + ARCHIVES,
        "dc" to CD + setOf("gdi", "cdi", "elf") + ARCHIVES,
        "segacd" to CD + ARCHIVES,
        "sega32" to setOf("32x", "bin", "md", "smd") + ARCHIVES,
        "tg16" to CD + setOf("pce", "sgx") + ARCHIVES,
        "neogeoaes" to CD + setOf("neo") + ARCHIVES,
        "arcade" to setOf("chd") + ARCHIVES,
        "atari2600" to setOf("a26", "bin", "rom") + ARCHIVES,
        "atari7800" to setOf("a78", "bin", "cdf") + ARCHIVES,
        "lynx" to setOf("lnx", "lyx", "bll", "o") + ARCHIVES,
        "neo-geo-pocket" to setOf("ngp", "ngc", "ngpc", "npc") + ARCHIVES,
        "neo-geo-pocket-color" to setOf("ngc", "ngpc", "ngp", "npc") + ARCHIVES,
        "wonderswan" to setOf("ws", "wsc", "pc2") + ARCHIVES,
        "wonderswan-color" to setOf("wsc", "ws", "pc2") + ARCHIVES,
        "virtualboy" to setOf("vb", "vboy", "bin") + ARCHIVES,
    )

    /** The endings that by themselves say which system a file is for, for one kept in a folder that does not (PR-GAME-1). */
    internal val OWN: Map<String, String> = mapOf(
        "gb" to setOf("gb", "sgb", "dmg"), "gbc" to setOf("gbc", "cgb"), "gba" to setOf("gba", "agb"), "nes" to setOf("nes", "fds", "unf", "unif"),
        "snes" to setOf("sfc", "smc"), "n64" to setOf("z64", "n64", "v64", "ndd"), "nds" to setOf("nds", "dsi"),
        "3ds" to setOf("3ds", "3dsx", "cci", "cxi", "cia", "zcci", "zcxi", "zcia", "z3dsx"), "ngc" to setOf("gcm", "tgc"), "wii" to setOf("wbfs"),
        "switch" to setOf("nup", "nsp", "xci", "nsz", "xcz"), "genesis" to setOf("md", "gen"), "gamegear" to setOf("gg"), "dc" to setOf("gdi", "cdi"),
        "sega32" to setOf("32x"), "tg16" to setOf("pce", "sgx"), "atari2600" to setOf("a26"), "atari7800" to setOf("a78"), "lynx" to setOf("lnx", "lyx"), "virtualboy" to setOf("vb", "vboy"),
    ).flatMap { (system, endings) -> endings.map { it to system } }.toMap()

    private val zipsRead = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** The one system a file can be for, by its ending, or for a .zip by the ending of the one file in it. Null when that does not say. */
    private fun systemOf(file: File): String? {
        val ending = file.extension.lowercase()
        if (ending != "zip" || !file.isFile) return OWN[ending]
        // A pack that was read is not opened again while it is the same file.
        return zipsRead.getOrPut(file.path + "|" + file.length() + "|" + file.lastModified()) {
            runCatching { java.util.zip.ZipFile(OwnReads.of(file)).use { zip -> zip.entries().asSequence().filter { !it.isDirectory }.take(2).toList() } }.getOrNull()?.singleOrNull()?.let { OWN[it.name.substringAfterLast('.').lowercase()] }.orEmpty()
        }.ifEmpty { null }
    }

    /** The systems whose game files are listed. A check holds it to be every system the app knows. */
    internal val systemsListed: Set<String> get() = PLAYED.keys

    /** Whether a file of this name is a game of [system], by its ending. */
    fun playable(system: String, fileName: String): Boolean = fileName.substringAfterLast('.', "").lowercase() in PLAYED[system].orEmpty()
    private val NOT_GAME_FOLDERS = setOf(
        "media", "images", "videos", "saves", "states", "manuals", "covers", "bios", "system", "3dboxes", "backcovers", "fanart",
        "marquees", "miximages", "physicalmedia", "screenshots", "titlescreens", "boxart", "snaps", "wheel",
        // An emulator that keeps its own data beside the games (Azahar, Dolphin and others do).
        "cheats", "config", "gpu_drivers", "log", "logs", "nand", "sdmc", "shaders", "sysdata", "cache", "dump", "load", "textures", "user",
    )
    /** Whether a folder of this name, in a games folder, is an emulator's or a front end's and holds no games. */
    fun notForGames(name: String) = name.lowercase() in NOT_GAME_FOLDERS

    /** What a front end may keep in a system folder that has no games yet: lists and notes. Pictures make it an artwork folder. */
    private val NOTES = setOf("txt", "xml", "json", "ini", "cfg", "dat", "db", "nfo", "log", "nomedia")
    private val NOT_ROOTS = setOf("downloaded_media", "media", "gamelists", "saves", "states", "bios", "themes")
    private val SKIPPED_TOP = setOf("android", "dcim", "pictures", "music", "movies", "alarms", "notifications", "ringtones", "podcasts")

    /** How many system folders below [folder] hold at least one game. */
    fun score(folder: File): Int {
        // A front end's artwork folder also has a folder per system; it holds pictures, not games.
        if (folder.name.lowercase() in NOT_ROOTS) return 0
        return folder.listFiles().orEmpty().count { child ->
            val system = Systems.of(child.name)?.id
            child.isDirectory && system != null && child.listFiles().orEmpty().any { inside ->
                isGame(system, inside) || (inside.isDirectory && holdsGame(system, inside))
            }
        }
    }

    /**
     * The folder most likely to be the games folder: the one, up to two levels below a storage root,
     * with the most system-named folders in it.
     */
    fun detect(storageRoots: List<File>): File? = best(storageRoots, ::score)

    private fun best(storageRoots: List<File>, score: (File) -> Int): File? {
        val candidates = mutableListOf<File>()
        for (root in storageRoots) {
            for (top in root.listFiles().orEmpty().filter { it.isDirectory && it.name.lowercase() !in SKIPPED_TOP && !it.name.startsWith(".") }) {
                candidates += top
                candidates += top.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith(".") }
            }
        }
        return candidates.distinctBy { it.path }.map { it to score(it) }.filter { it.second > 0 }.maxByOrNull { it.second }?.first
    }

    /** Whether a folder is a games folder: with folders of consoles that hold games, or one console's own with games in it. */
    fun holdsGames(folder: File): Boolean = folder.isDirectory && forGames(folder) && (score(folder) > 0 || Systems.of(folder.name)?.let { system -> folder.listFiles().orEmpty().any { isGame(system.id, it) || (it.isDirectory && holdsGame(system.id, it)) } } == true)

    /** Every games folder up to two levels below a storage root, and none that lies in another. */
    fun everywhere(storageRoots: List<File>): List<File> {
        fun below(folder: File) = folder.listFiles().orEmpty().filter { it.isDirectory && forGames(it) }
        return storageRoots.flatMap { root -> below(root).flatMap { top -> if (score(top) > 0) listOf(top) else below(top).filter { score(it) > 0 } } }.distinctBy { it.path }
    }

    /**
     * The games folder on each storage that has one: for every storage root, the folder up to two
     * levels below it with the most system-named folders. The fullest comes first. With no games anywhere, the
     * folders a front end made ahead for them (PR-GAME-1).
     */
    fun detectAll(storageRoots: List<File>): List<File> = eachBy(storageRoots, ::score).ifEmpty { eachBy(storageRoots) { folder -> prepared(folder).takeIf { it >= 3 } ?: 0 } }

    private fun eachBy(storageRoots: List<File>, score: (File) -> Int): List<File> =
        storageRoots.mapNotNull { root -> best(listOf(root), score)?.let { it to score(it) } }.distinctBy { it.first.path }.sortedByDescending { it.second }.map { it.first }

    /**
     * Where a game of a system goes (PR-GAME-1.4): into the [main] games folder, the one the player picked, however many of its games lie in another.
     * There it is the folder with the most of its games; with none, the one of the common name; else any that is the system's; else a new one.
     */
    fun folderFor(main: File, system: String): File {
        val common = Systems.folderName(system)
        val there = (if (Systems.of(main.name) != null) listOf(main) else main.listFiles().orEmpty().filter { it.isDirectory }.sortedBy { it.name }).filter { Systems.canon(it.name) == system }
        val games = there.associateWith { folder -> folder.listFiles().orEmpty().count { isGame(system, it) || (it.isDirectory && holdsGame(system, it)) } }
        // The first of the best, by name.
        return there.maxWithOrNull(compareBy<File> { games[it] }.thenBy { it.name.equals(common, ignoreCase = true) }.thenByDescending { there.indexOf(it) })
            ?: File(if (Systems.of(main.name) != null) main.parentFile ?: main else main, common)
    }

    /** A folder beside or below a system's own that holds a game, and is not an emulator's or a front end's. */
    private fun holdsGame(system: String, folder: File) = folder.name.lowercase() !in NOT_GAME_FOLDERS && folder.listFiles().orEmpty().any { isGame(system, it) }

    /** How many system folders below [folder] are still empty, but for lists, notes and empty folders. */
    private fun prepared(folder: File): Int {
        if (folder.name.lowercase() in NOT_ROOTS) return 0
        return folder.listFiles().orEmpty().count { child ->
            child.isDirectory && Systems.of(child.name) != null && child.listFiles().orEmpty().all { if (it.isDirectory) it.listFiles().isNullOrEmpty() else it.extension.lowercase() in NOTES }
        }
    }

    /**
     * The games in a folder the user linked: either a folder holding a folder per system, or one
     * system's own folder (named after the system, or one [consoles] names the system of), for people who keep an emulator's games apart.
     */
    fun scanAny(folder: File, consoles: Map<String, String> = emptyMap(), seen: ((Int) -> Unit)? = null): List<LocalGame> =
        if (score(folder) == 0 && (Systems.of(folder.name) != null || consoles[folder.path]?.let(Systems::of) != null)) scan(folder.parentFile ?: folder, only = folder, consoles = consoles, seen = seen) else scan(folder, consoles = consoles, seen = seen)

    /** Whether a folder in a games folder is looked into for games at all: not an emulator's, a front end's or a hidden one. */
    private fun forGames(folder: File): Boolean = folder.name.lowercase().let { it !in NOT_GAME_FOLDERS && it !in NOT_ROOTS && it !in SKIPPED_TOP && !it.startsWith(".") }

    /**
     * The games a folder is shown to hold where folders are browsed for a games folder: what [scanAny] finds in it, and
     * none in a folder that is never looked into for games (a BIOS folder, saves, a front end's own), whatever lies in it.
     */
    fun shown(folder: File, consoles: Map<String, String> = emptyMap()): List<LocalGame> = if (forGames(folder)) scanAny(folder, consoles) else emptyList()

    /** The most folders that are gone through for a count: a library has a few hundred, as the folders of single games are not among them. */
    const val MOST_FOLDERS = 3_000

    /**
     * The games in a folder and in every folder below it, each once: for the count where folders are browsed (PR-GAME-1), where a library may lie
     * deeper than [shown] looks. Each folder is gone through by the same rules, and [into] keeps out what cannot be opened. Null for one
     * with more than [MOST_FOLDERS] below it: a count of a part would be a wrong number.
     */
    fun below(folder: File, into: (File) -> Boolean = { true }): List<LocalGame>? {
        val found = LinkedHashMap<String, LocalGame>(); val next = ArrayDeque(listOf(folder)); var gone = 0
        while (true) {
            val here = next.removeFirstOrNull() ?: return found.values.toList()
            if (++gone > MOST_FOLDERS) return null
            for (game in shown(here)) found.putIfAbsent(game.path, game)
            val library = score(here) > 0
            // In one console's own folder every folder is a game's, and was seen to with it.
            if (Systems.of(here.name) != null && !library) continue
            for (one in here.listFiles().orEmpty()) if (one.isDirectory && forGames(one) && into(one) && (Systems.of(one.name) == null || score(one) > 0)) next += one
        }
    }

    /** Every ending any system's games have. */
    private val ANY_GAME: Set<String> by lazy { PLAYED.values.flatten().toSet() }

    /**
     * The folders in a games folder whose console the app cannot tell (PR-PROJECT-2.2): named after no system, with none
     * chosen in [consoles] (a folder's path to the system chosen for it), and holding files that are games by their
     * ending, which more than one system has. Each with how many such files it holds.
     */
    fun unknown(root: File, consoles: Map<String, String> = emptyMap()): List<Pair<File, Int>> =
        // One system's own folder, linked by itself: every folder in it holds that system's games.
        if (score(root) == 0 && Systems.of(root.name) != null) emptyList() else root.listFiles().orEmpty().filter { it.isDirectory && Systems.of(it.name) == null && it.path !in consoles && forGames(it) }.sortedBy { it.name.lowercase() }
            .map { folder -> folder to folder.listFiles().orEmpty().count { it.isFile && !it.name.startsWith(".") && it.length() > 0 && it.extension.lowercase() in ANY_GAME && systemOf(it) == null } }
            .filter { it.second > 0 }

    /**
     * Every game in a games folder: files in each system folder, and one folder further down. In a folder that is named after
     * no system, and in the games folder itself, a file is a game when its ending can only be one system's. [consoles]
     * names the system the player chose for such a folder, by the folder's path. [seen] is told how many games were found so
     * far, after each system's folder.
     */
    fun scan(root: File, only: File? = null, consoles: Map<String, String> = emptyMap(), seen: ((Int) -> Unit)? = null): List<LocalGame> {
        val games = mutableListOf<LocalGame>()
        fun loose(file: File) = systemOf(file)?.takeIf { isGame(it, file) }?.let { games += LocalGame(it, file.name, file.path, file.length()) }
        if (only == null) root.listFiles().orEmpty().sortedBy { it.name.lowercase() }.forEach(::loose)
        for (folder in (only?.let(::listOf) ?: root.listFiles().orEmpty().filter { it.isDirectory }.sortedBy { it.name })) {
            // A folder named after no system is the system the player chose for it, where one was chosen (PR-PROJECT-2.2).
            val system = Systems.of(folder.name) ?: consoles[folder.path]?.let(Systems::of)
            if (system == null) {
                if (forGames(folder)) folder.listFiles().orEmpty().sortedBy { it.name.lowercase() }.forEach(::loose)
                continue
            }
            val entries = folder.listFiles().orEmpty()
            val files = entries.filter { isGame(system.id, it) } +
                entries.filter { it.isDirectory && it.name.lowercase() !in NOT_GAME_FOLDERS && !it.name.startsWith(".") }
                    .flatMap { it.listFiles().orEmpty().filter { file -> isGame(system.id, file) } }
            // A playlist (.m3u) names the discs of one game, and a disc sheet (.cue, .gdi) its tracks: the game is its
            // entry file and every file that names. It is shown once, under the entry's name.
            val playlists = (entries.toList() + entries.filter { it.isDirectory && it.name.lowercase() !in NOT_GAME_FOLDERS }.flatMap { it.listFiles().orEmpty().toList() })
                .filter { it.isFile && it.extension.equals("m3u", ignoreCase = true) }
            fun whole(entry: File, parts: List<File>, discs: List<LocalGame> = emptyList(), playlist: String? = null, first: Boolean = false) = LocalGame(
                system.id, entry.name, entry.path, entry.length() + parts.sumOf { it.length() }, singleFile = parts.isEmpty(), discs = discs,
                members = parts.map { GameFiles.below(entry.parentFile, it) }, playlist = playlist, firstOfPlaylist = first,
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
                games += whole(list, parts, named.mapIndexed { at, it -> whole(it, GameFiles.named(it, listed).takeIf { _ -> it.extension.lowercase() in GameFiles.SHEETS }.orEmpty(), playlist = list.nameWithoutExtension, first = at == 0) })
            }
            val tracks = files.filter { it.extension.lowercase() in GameFiles.SHEETS && it.path !in taken }.associateWith { GameFiles.named(it, listed) }
            taken += tracks.values.flatten().map { it.path }
            for (file in files.sortedBy { it.name.lowercase() }) {
                if (file.path in taken) continue
                games += whole(file, tracks[file].orEmpty())
            }
            // Told once for each system folder, not for each game: the count so far, for a page that shows it grow (PR-SETUP-3.2).
            seen?.invoke(games.size)
        }
        return games
    }

    private fun isGame(system: String, file: File): Boolean = file.isFile && !file.name.startsWith(".") && playable(system, file.name) && file.length() > 0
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
    /** For a game of several files that is on both sides: the server holds only some of them. */
    val partThere: Boolean = false,
    /** Tells games of one file name apart: a file here and another game's on the server, or two files here in two folders. */
    val mark: String = "",
) {
    /** It is here and the server does not have it, or not all of it. The app does not upload it (PR-GAME-3). */
    val onlyHere: Boolean get() = here && (!onServer || partThere)
    /** The server has it and this device does not: it can be fetched. */
    /** Here and, whole, on the server: it can be removed from this device (PR-GAME-6). */
    val canRemove: Boolean get() = here && onServer && !partThere
    val canFetch: Boolean get() = !here && onServer && rom!!.fileName.isNotEmpty()
    val key: String get() = system + "/" + (local?.fileName ?: rom?.fileName?.ifEmpty { rom.nameNoExtension } ?: title) + mark
    val here: Boolean get() = local != null
    val onServer: Boolean get() = rom != null
    val sizeBytes: Long get() = local?.sizeBytes ?: rom?.sizeBytes ?: 0
}

/** Puts the device's games and the server's games side by side. */
object LibraryBuilder {
    private fun relax(name: String) = name.lowercase().filter { it.isLetterOrDigit() }

    /**
     * A game on both sides is one whose contents are the same (PR-MATCH-1): [known] says what was found of a file so far. Where
     * nothing was compared yet, a file of the same name and size is put beside the server's game as the likely one
     * ([Linked.LIKELY]). That is for the list alone: no save goes by it. [apart] says which game a file was found not to be.
     */
    fun build(
        local: List<LocalGame>,
        remote: List<RemoteRom>,
        known: (LocalGame) -> Tie? = { null },
        apart: (LocalGame, RemoteRom) -> Boolean = { _, _ -> false },
    ): List<LibraryGame> {
        val result = mutableListOf<LibraryGame>()
        // The server lists every file in its folder as a game. The same is a game there as here (PR-GAME-1); a game kept as a folder is
        // one by its files, and a system this app has no name for is left as the server has it.
        val remoteBySystem = remote.groupBy { Systems.canon(it.platform) }
            .mapValues { (system, roms) -> if (Systems.of(system) == null) roms else roms.filter { !it.singleFile || '.' !in it.fileName || RomFolders.playable(system, it.fileName) } }
        fun likely(game: LocalGame, rom: RemoteRom) =
            // A game of several files may have been sent in part, or hold a sheet that differs: its size says nothing against it.
            (if (rom.singleFile && game.members.isEmpty()) rom.sizeBytes == game.sizeBytes else !(rom.singleFile && rom.sizeBytes > game.sizeBytes)) &&
                relax(rom.nameNoExtension) == relax(game.stem) && !apart(game, rom)
        for (system in (remoteBySystem.keys + local.map { it.system }).distinct()) {
            val there = remoteBySystem[system].orEmpty()
            val names = there.groupBy { relax(it.nameNoExtension) }
            fun likelyOf(game: LocalGame) = names[relax(game.stem)].orEmpty().filter { likely(game, it) }.minByOrNull { (if (it.fileName == game.fileName) 0 else 1) }
            // A playlist of discs is one game. Only where the server lists its discs as games of their own is it shown disc by
            // disc, as the server has it: each disc is then a game there.
            val here = local.filter { it.system == system }.flatMap { game ->
                if (game.discs.isNotEmpty() && known(game) !is Tie.Same && likelyOf(game) == null && game.discs.any { known(it) is Tie.Same || likelyOf(it) != null }) game.discs else listOf(game)
            }
            val taken = mutableSetOf<Long>()
            val ties = here.associateWith { (known(it) as? Tie.Same)?.takeIf { tie -> there.any { rom -> rom.id == tie.rom.id } } }
            taken += ties.values.mapNotNull { it?.rom?.id }
            for (game in here) {
                val tie = ties.getValue(game)
                val rom = tie?.rom ?: names[relax(game.stem)].orEmpty().filter { it.id !in taken && likely(game, it) }.minByOrNull { (if (it.fileName == game.fileName) 0 else 1) }?.also { taken += it.id }
                result += LibraryGame(system, game.stem, game, rom, if (tie != null) Linked.CONTENTS else if (rom != null) Linked.LIKELY else null, partThere = tie?.whole == false)
            }
            for (rom in there) if (rom.id !in taken) result += LibraryGame(system, rom.nameNoExtension, null, rom)
        }
        // Two entries never go by one key: what waits in a queue under it would be the other's.
        val used = mutableSetOf<String>()
        val told = result.sortedBy { it.local == null }.map { game ->
            if (used.add(game.key)) game else game.copy(mark = if (game.local == null) "#${game.rom!!.id}" else "#" + Signature.sha1(game.local.path.toByteArray()).take(8)).also { used += it.key }
        }
        return told.sortedWith(compareBy({ it.system }, { it.title.lowercase() }))
    }
}
