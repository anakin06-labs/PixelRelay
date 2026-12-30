package io.github.anakin06labs.pixelrelay.core

import java.io.File

/**
 * Which core made each of RetroArch's save states: only that core opens it (PR-STATE-1.2). It is told by the folder a state is in, where
 * states are sorted by core, else by RetroArch's own list of what was played, [played], newest first. What neither says is not known, and
 * not known is not the same: such a state is put over no other, and no other over it.
 */
class StateCores(
    private val played: List<Played> = emptyList(),
    /** When RetroArch last wrote that list: a few seconds into a game, and only when that game, or its core, was not at the top already. Null when that cannot be told. */
    private val listedAt: Long? = null,
    /** How states are sorted here. Null when the settings cannot be read: a state then goes where it was on the device that sent it. */
    private val sorting: SaveSorting? = null,
    /** The cores RetroArch has a play log of for a game's name, and when each was last closed with it: it keeps those apart from the list. */
    private val logged: (String) -> Map<String, Long> = { emptyMap() },
    /** How many lines the list has before the oldest are dropped. */
    private val longest: Int = 200,
    private val corePlatforms: Map<String, Set<String>> = Matcher.DEFAULT_CORE_PLATFORMS,
) {
    private fun isCore(folder: String) = Matcher.platformsOf(folder, corePlatforms) != null

    /** The core a folder is called after. Null for a console's, and for one of the user's own where states are sorted by those. */
    fun ofFolder(folder: String?, withGame: Boolean): String? = folder?.takeIf { it.isNotEmpty() && (isCore(it) || withGame || Systems.of(it) == null && sorting?.byCore != false && sorting?.byGamesFolder != true) }

    /**
     * The core a state named [stem] of the [game] was made with. RetroArch's list has a line for each core a game was played with, and no
     * times. Since it was last written only the game at its top was started: a state written later is of that line's core. For an older one,
     * only a game played with one core tells, and only while the list is whole. A core that has a play log says the same as a line.
     */
    fun madeWith(game: String, stem: String, writtenAt: Long): String? {
        val folder = File(game).parentFile?.name.orEmpty()
        // RetroArch names a state after the file it was started with, which for a game of several discs is not the disc's.
        val lines = played.filter { PlayedFiles.same(it, game) || it.stem.equals(stem, ignoreCase = true) && (it.path.isEmpty() || it.parent.equals(folder, ignoreCase = true)) }
        if (lines.isEmpty()) return null
        val logs = logged(stem); val top = played.first()
        if (listedAt != null && writtenAt >= listedAt && lines.any { it === top } && logs.none { (core, at) -> at > listedAt && !core.equals(top.core, ignoreCase = true) }) return top.core
        return (lines.map { it.core } + logs.keys).distinctBy { it.lowercase() }.singleOrNull()?.takeIf { played.size < longest }
    }

    /** What the server is told of a state: the folder it is in, and its core where that is not the folder's name. */
    fun sent(folder: String?, core: String?): String? =
        if (core == null || core.equals(folder, ignoreCase = true)) folder else "${folder.orEmpty()}/$core".takeIf { it.length <= LONGEST } ?: folder

    /** The core of a state on the server. */
    fun of(state: RemoteState): String? = state.folder?.let { said -> if ('/' in said) said.substringAfter('/').ifEmpty { null } else said.takeIf { isCore(it) || Systems.of(it) == null } }

    /** The folder it was in on the device that sent it. Null for none. */
    fun folderOf(state: RemoteState): String? = state.folder?.substringBefore('/')?.ifEmpty { null }

    /** The folder this RetroArch reads a state of [game] from, made with [core]. Null when that cannot be told here. "" for the top. */
    fun place(game: String, core: String?, paths: Set<String>): String? {
        if (sorting == null || sorting.byCore && core == null) return null
        val wanted = listOfNotNull(if (sorting.byGamesFolder) File(game).parentFile?.name else null, if (sorting.byCore) core else null)
        // A folder already here under other capitals is that folder.
        return wanted.fold("") { above, name ->
            val start = if (above.isEmpty()) "" else "$above/"
            start + (paths.firstOrNull { it.startsWith("$start$name/", ignoreCase = true) }?.drop(start.length)?.substringBefore('/') ?: name)
        }
    }

    private companion object {
        /** The server takes no longer one. */
        const val LONGEST = 50
    }
}
