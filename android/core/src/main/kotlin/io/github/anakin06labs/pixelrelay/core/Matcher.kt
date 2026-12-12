package io.github.anakin06labs.pixelrelay.core

/** A ROM as the server knows it. */
data class RemoteRom(
    val id: Long,
    /** The server's folder name for the ROM's platform, such as `gba`. */
    val platform: String,
    /** The ROM's file name without its extension. */
    val nameNoExtension: String,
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
        if (found.size == 1) return MatchResult.Matched(found.single(), how)

        val platforms = save.folder?.let { corePlatforms[it] }.orEmpty()
        val narrowed = found.filter { it.platform in platforms }
        if (narrowed.size == 1) {
            return MatchResult.Matched(
                narrowed.single(),
                "${found.size} ROMs have this name; the core runs only one of those systems",
            )
        }
        return MatchResult.Ambiguous(found, "${found.size} ROMs have this name")
    }

    companion object {
        /** Platform names follow the server's folder names. Extended as more systems are added. */
        val DEFAULT_CORE_PLATFORMS: Map<String, Set<String>> = mapOf(
            "mGBA" to setOf("gba", "gb", "gbc"),
            "Gambatte" to setOf("gb", "gbc"),
            "Mesen" to setOf("nes"),
            "Snes9x" to setOf("snes"),
            "Genesis Plus GX" to setOf("genesis"),
            "PicoDrive" to setOf("genesis"),
            "Beetle PSX" to setOf("psx"),
        )

        private fun relax(name: String) = name.lowercase().filter { it.isLetterOrDigit() }
    }
}
