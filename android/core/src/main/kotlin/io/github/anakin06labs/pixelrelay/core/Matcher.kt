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
) {
    /** What the server says this game's file is. Its number says nothing by itself: the server can come to have another file under it (PR-MATCH-1). */
    val content: String get() = if (singleFile) "$sizeBytes|${md5.orEmpty().lowercase()}" else "$SET$sizeBytes|$fileName"

    /** False when [before] was another file than the server has under this number now. What was not known then says nothing. */
    fun isStill(before: String?): Boolean {
        val now = content
        if (before == null || before == now) return true
        if (before.startsWith(SET) || now.startsWith(SET)) return false
        val (size, md5) = before.split('|').let { it[0] to it.getOrElse(1) { "" } }
        return size == sizeBytes.toString() && (md5.isEmpty() || this.md5.isNullOrEmpty())
    }
}

/** What stands before [RemoteRom.content] of a game of several files. */
private const val SET = "set|"

/** Which systems each RetroArch core runs. */
object Matcher {
    /**
     * RetroArch's name for each core, which is also the folder it sorts saves into, with the systems
     * the core runs. A core missing from here narrows nothing.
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
}
