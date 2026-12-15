package io.github.anakin06labs.pixelrelay.core

/** A ROM as the server knows it. */
@kotlinx.serialization.Serializable
data class RemoteRom(
    val id: Long,
    /** The server's folder name for the ROM's platform, such as `gba`. */
    val platform: String,
    /** The ROM's file name without its extension. */
    val nameNoExtension: String,
    /** The file or folder name on the server, extension included. Empty in lists saved by older versions. */
    val fileName: String = "",
    val sizeBytes: Long = 0,
    val md5: String? = null,
    /** The server's path to a small cover picture, when it has one. */
    val cover: String? = null,
    /** True when the game is one plain file, which is all this version fetches. */
    val singleFile: Boolean = true,
)

sealed interface MatchResult {
    data class Matched(val rom: RemoteRom, val reason: String) : MatchResult

    /** Several ROMs fit and nothing on the device settles which. */
    data class Ambiguous(val candidates: List<RemoteRom>, val reason: String) : MatchResult

    data class Unmatched(val reason: String) : MatchResult
}

/**
 * Matches a save to the server's ROM by the game's name.
 *
 * The game decides; the core only narrows the choice, because one core can run
 * several systems (mGBA runs Game Boy, Game Boy Color and Game Boy Advance).
 */
class Matcher(
    roms: List<RemoteRom>,
    /** RetroArch core folder name to the platforms that core can run. */
    private val corePlatforms: Map<String, Set<String>> = DEFAULT_CORE_PLATFORMS,
) {
    private val exact = roms.groupBy { it.nameNoExtension }
    private val relaxed = roms.groupBy { relax(it.nameNoExtension) }

    fun match(save: LocalSave): MatchResult {
        var found = exact[save.stem].orEmpty()
        var how = "a ROM has the same name"
        if (found.isEmpty()) {
            found = relaxed[relax(save.stem)].orEmpty()
            how = "a ROM has the same name apart from capitals and spacing"
        }
        if (found.isEmpty()) return MatchResult.Unmatched("no ROM on the server has this name")

        // The core is known when one of the save's folders is a core this app knows.
        val core = save.folders.lastOrNull { platformsOf(it, corePlatforms) != null }
        // Systems are compared under one name each, whatever the server's folder for them is called.
        val platforms = core?.let { platformsOf(it, corePlatforms) }.orEmpty().map(Systems::canon).toSet()
        if (found.size == 1) {
            val only = found.single()
            // A game of the same name on a system this core cannot run is a different game.
            if (core != null && Systems.canon(only.platform) !in platforms) {
                return MatchResult.Unmatched("the only ROM with this name is for ${only.platform}, which $core cannot run")
            }
            return MatchResult.Matched(only, how)
        }
        val narrowed = found.filter { Systems.canon(it.platform) in platforms }
        if (narrowed.size == 1) {
            return MatchResult.Matched(
                narrowed.single(),
                "${found.size} ROMs have this name; the folder it is in belongs to an emulator for only one of those systems",
            )
        }
        return MatchResult.Ambiguous(found, "${found.size} ROMs have this name")
    }

    companion object {
        /**
         * RetroArch's name for each core, which is also the folder it sorts saves into, with the systems
         * the core runs. A core missing from here narrows nothing: the game's name alone decides.
         */
        val DEFAULT_CORE_PLATFORMS: Map<String, Set<String>> = buildMap {
            fun cores(vararg names: String, systems: Set<String>) = names.forEach { put(it, systems) }
            cores("mGBA", "VBA-M", systems = setOf("gba", "gb", "gbc"))
            cores("VBA Next", "gpSP", "Beetle GBA", systems = setOf("gba"))
            cores("Gambatte", "SameBoy", "Gearboy", "TGB Dual", "DoubleCherryGB", systems = setOf("gb", "gbc"))
            cores("Mesen", "Nestopia", "FCEUmm", "QuickNES", "fixNES", systems = setOf("nes"))
            cores("Snes9x", "Snes9x 2010", "Snes9x 2005", "Snes9x 2005 Plus", "Snes9x 2002", "bsnes", "bsnes-hd beta", "bsnes-jg", "bsnes-mercury Accuracy", "bsnes-mercury Balanced", "bsnes-mercury Performance", "Beetle bsnes", "Mesen-S", systems = setOf("snes"))
            cores("Genesis Plus GX", "Genesis Plus GX Wide", systems = setOf("genesis", "sms", "gamegear", "segacd"))
            cores("PicoDrive", systems = setOf("genesis", "sms", "gamegear", "segacd", "sega32"))
            cores("BlastEm", systems = setOf("genesis"))
            cores("Gearsystem", "SMS Plus GX", systems = setOf("sms", "gamegear"))
            cores("Beetle PSX", "Beetle PSX HW", "PCSX-ReARMed", "SwanStation", "DuckStation", systems = setOf("psx"))
            cores("Mupen64Plus-Next", "ParaLLEl N64", systems = setOf("n64"))
            cores("melonDS", "melonDS DS", "DeSmuME", "DeSmuME 2015", systems = setOf("nds"))
            cores("Beetle PCE", "Beetle PCE Fast", "Beetle SuperGrafx", systems = setOf("tg16"))
            cores("Beetle Saturn", "YabaSanshiro", "Yabause", "Kronos", systems = setOf("saturn"))
            cores("Flycast", systems = setOf("dc"))
            cores("PPSSPP", systems = setOf("psp"))
            cores("Dolphin", systems = setOf("ngc", "wii"))
            cores("Beetle NeoPop", "RACE", systems = setOf("neo-geo-pocket", "neo-geo-pocket-color"))
            cores("Beetle Cygne", systems = setOf("wonderswan", "wonderswan-color"))
            cores("Beetle VB", systems = setOf("virtualboy"))
            cores("Handy", "Beetle Lynx", systems = setOf("lynx"))
            cores("Stella", "Stella 2014", systems = setOf("atari2600"))
            cores("ProSystem", systems = setOf("atari7800"))
            cores("FinalBurn Neo", "MAME", "MAME 2003-Plus", "MAME 2010", systems = setOf("arcade", "neogeoaes"))
        }

        /** The systems a core folder's core runs, capitals aside, or null when the folder is not a known core. */
        fun platformsOf(folder: String, table: Map<String, Set<String>> = DEFAULT_CORE_PLATFORMS): Set<String>? =
            table[folder] ?: table.entries.firstOrNull { it.key.equals(folder, ignoreCase = true) }?.value

        private fun relax(name: String) = name.lowercase().filter { it.isLetterOrDigit() }
    }
}
