package io.github.anakin06labs.pixelrelay.core

/**
 * Which game is being played, from what is seen of the files (PR-DISKO-1). A game's file read by itself while its emulator
 * is open is that game being started. Several read close together are a list being drawn or a folder being looked
 * through, and say nothing. Only games the open emulator can play count: another emulator lets go of its game as this
 * one opens, and some look through folders that are not theirs. A save that was written settles it. Games go by the
 * key the library gives them.
 */
class GameInPlay(private val apartMillis: Long = 1_500) {
    private class Seen(val key: String, val at: Long, val saved: Boolean)

    private val seen = ArrayDeque<Seen>()

    /** A game's file was read. */
    @Synchronized
    fun read(key: String, at: Long) = add(Seen(key, at, false))

    /** Whether a game's file was read since a moment. */
    @Synchronized
    fun readSince(key: String, since: Long): Boolean = seen.any { it.key == key && !it.saved && it.at >= since }

    /** A game's save was written: that is the game, whatever was read. */
    @Synchronized
    fun saved(key: String, at: Long) = add(Seen(key, at, true))

    private fun add(one: Seen) {
        // One game read over and over says no more than the first and the last time.
        val end = seen.size
        if (!one.saved && end >= 2 && seen.subList(end - 2, end).all { it.key == one.key && !it.saved }) seen.removeLast()
        seen.addLast(one)
        while (seen.size > MOST) seen.removeFirst()
    }

    /** The game being played in an emulator opened at [since] that can play what [plays] says; null while that is not known. */
    @Synchronized
    fun current(now: Long, since: Long, plays: (String) -> Boolean = { true }): String? {
        val here = seen.filter { it.at >= since && plays(it.key) }
        var game: String? = null
        here.forEachIndexed { index, one ->
            if (one.saved) { game = one.key; return@forEachIndexed }
            val before = here.getOrNull(index - 1); val after = here.getOrNull(index + 1)
            val follows = before != null && before.key != one.key && !before.saved && one.at - before.at < apartMillis
            val followed = if (after == null) now - one.at < apartMillis else after.key != one.key && !after.saved && after.at - one.at < apartMillis
            // Read twice in a row: the first of the two has to stand alone before it, and the last after it.
            if (!follows && !followed && (after == null || after.key != one.key)) {
                val first = here.getOrNull(index - 1)?.takeIf { it.key == one.key && !it.saved }
                val earlier = first?.let { here.getOrNull(index - 2) }
                if (first == null || one.at - first.at >= apartMillis || earlier == null || earlier.saved || first.at - earlier.at >= apartMillis) game = one.key
            }
        }
        return game
    }

    @Synchronized
    fun clear() = seen.clear()

    private companion object { const val MOST = 4_000 }
}
