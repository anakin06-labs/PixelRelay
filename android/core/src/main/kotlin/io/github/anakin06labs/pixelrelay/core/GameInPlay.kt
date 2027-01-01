package io.github.anakin06labs.pixelrelay.core

import java.io.File

/**
 * Which game is being played, from what is seen of the files (PR-DISKO-1). A game's file opened by itself while its emulator
 * is open is that game being started, whether the emulator reads it whole and lets go of it or keeps it open for as long as it
 * is played. Several opened close together are a list being drawn or a folder being looked through, and say nothing. Only
 * games the open emulator can play count: some look through folders that are not theirs. A save that was written settles it.
 * Games go by the key the library gives them.
 */
class GameInPlay(private val apartMillis: Long = 1_500) {
    /** One file in use without a pause: from its first event to its last. */
    private class Use(val key: String, val from: Long, var to: Long, /** When it was last opened in it. Zero for one that was only let go of. */ var openedAt: Long, /** It began by being let go of: it was opened before. */ val beganClosing: Boolean, var closed: Boolean, val saved: Boolean = false, /** It was opened last, and not let go of since. */ var open: Boolean = false)

    private val uses = ArrayDeque<Use>()
    /** How often each file was opened and not let go of again. */
    private val held = HashMap<String, Int>()

    /** A game's file was opened. */
    @Synchronized
    fun opened(key: String, at: Long) = add(key, at, true)

    /** A game's file was let go of. By itself it says nothing: it was open before. */
    @Synchronized
    fun closed(key: String, at: Long) = add(key, at, false)

    /** Whether a game's file was opened since a moment. */
    @Synchronized
    fun openedSince(key: String, since: Long): Boolean = uses.any { it.key == key && !it.saved && it.openedAt >= since && it.openedAt > 0 }

    /** The same, between two moments. */
    @Synchronized
    fun openedIn(key: String, time: LongRange): Boolean = uses.any { it.key == key && !it.saved && it.openedAt in time && it.openedAt > 0 }

    /** Whether any game is known to have been played after a moment: a file opened since, or a save written well after it. What is written as a game is closed says nothing. */
    @Synchronized
    fun playedAfter(moment: Long): Boolean = uses.any { if (it.saved) it.from >= moment + CLOSING else it.openedAt > moment }

    /** A game's save was written: that is the game, whatever was read. */
    @Synchronized
    fun saved(key: String, at: Long) = keep(Use(key, at, at, 0, beganClosing = false, closed = false, saved = true))

    private fun add(key: String, at: Long, open: Boolean) {
        held[key] = ((held[key] ?: 0) + if (open) 1 else -1).coerceAtLeast(0)
        val last = uses.lastOrNull()
        // Opened again and again and never let go of: Peanuts does so with a game of its list for as long as the list is up. That is
        // no going on with it, or the start of that very game would not be told from the list.
        if (last != null && last.key == key && !last.saved && open && last.open) return
        if (last != null && last.key == key && !last.saved && at - last.to < apartMillis) {
            last.to = at; last.open = open
            if (open) last.openedAt = at else last.closed = true
        } else keep(Use(key, at, at, if (open) at else 0, beganClosing = !open, closed = !open, open = open))
    }

    private fun keep(one: Use) { uses.addLast(one); while (uses.size > MOST) uses.removeFirst() }

    /** The game being played in an emulator opened at [since] that can play what [plays] says; null while that is not known. */
    @Synchronized
    fun current(now: Long, since: Long, plays: (String) -> Boolean = { true }): String? {
        val here = uses.filter { it.to >= since && plays(it.key) }
        var game: String? = null
        // The game's file was still open when it was last seen.
        var held = false
        var at = 0
        while (at < here.size) {
            val one = here[at]
            if (one.saved) { if (game != one.key) held = false; game = one.key; at++; continue }
            // Everything used without a pause between, whatever the files.
            var end = at
            while (end + 1 < here.size && !here[end + 1].saved && here[end + 1].from - here[end].to < apartMillis) end++
            val together = here.subList(at, end + 1)
            at = end + 1
            if (together.all { it.key == one.key }) {
                // Some go on opening the file for as long as the game runs, as Peanuts does: the only one in use for a while is the game all the same.
                val settled = at < here.size || now - together.last().to >= apartMillis || now - together.first().from >= apartMillis
                // One only let go of was opened before. Another than the game known so far is told once nothing more can follow it.
                if (together.any { it.openedAt >= since } && (settled || game == one.key)) { game = one.key; held = together.none { it.closed } }
            } else if (played(together, since) != null) {
                // The one that was used among others only opened: its list was drawn as it started.
                val one = played(together, since)
                if (at < here.size || now - together.filter { it.key != one }.maxOf { it.to } >= apartMillis) { game = one; held = false }
            } else if (held && together.firstOrNull { it.key == game }?.beganClosing == true) {
                // The one file still open was let go of only as others were opened after it: it was the first of a list all along,
                // or its emulator is back at its list.
                game = null; held = false
            }
        }
        return game
    }

    /**
     * The game among several files in use at once: the only one that was opened and let go of, where the others were opened and
     * nothing more. PPSSPP opens each game of its list so as one is started. One only let go of is the game before, not this one. Null when there is none, or more than one: a list
     * whose files are looked into.
     */
    private fun played(together: List<Use>, since: Long): String? = wentOn(together, since) ?:
        together.filter { it.closed && it.openedAt > 0 && it.openedAt >= since }.map { it.key }.distinct().singleOrNull()

    /**
     * The game that went on being used long after everything else had come to rest: a list was still being drawn as it was started.
     * The last file of a list is not used for so long.
     */
    private fun wentOn(together: List<Use>, since: Long): String? {
        val last = together.last(); val others = together.filter { it.key != last.key }.maxOfOrNull { it.to } ?: return null
        return last.key.takeIf { last.closed && last.openedAt > others && last.openedAt >= since && last.to - others >= 2 * apartMillis }
    }

    /**
     * The game that runs in an emulator whose game screen came up at [screenAt], where the files alone did not say it: its list was still
     * being drawn, or looked through, as the game was started. The game is the one file opened with that screen that stays in use
     * under it: still open, or opened again long after everything that was looked through then. A file that was opened and let go of names nobody, nor do two.
     */
    @Synchronized
    fun underScreen(now: Long, screenAt: Long, plays: (String) -> Boolean = { true }): String? {
        if (now - screenAt < 2 * apartMillis) return null
        val opened = uses.filter { !it.saved && plays(it.key) && it.openedAt >= screenAt - 2 * apartMillis }.groupBy { it.key }.mapValues { (_, all) -> all.maxOf { it.openedAt } }
        return opened.filter { (key, at) -> (held[key] ?: 0) > 0 || at >= screenAt + 2 * apartMillis }.keys.singleOrNull()
    }

    /** The last files in use since a moment, each with when it was used from and to, counted back from now. For the notes. */
    @Synchronized
    fun describe(since: Long, now: Long = System.currentTimeMillis()): String = uses.filter { it.to >= since }.takeLast(5)
        .joinToString("; ") { "${it.key} ${now - it.from} to ${now - it.to} ms ago" + (if (it.openedAt > 0) ", opened" else "") + (if (it.closed) ", let go of" else "") + if (it.saved) ", saved" else "" }

    @Synchronized
    fun clear() { uses.clear(); held.clear() }

    private companion object { const val MOST = 4_000; const val CLOSING = 10_000L }
}

/**
 * What the watch on the games' folders is told, as the notes keep it. Some emulators open their game's file many times a second for as
 * long as it runs, and some look into every game they have: a line for each would leave no room for the rest of an evening. So one line
 * stands for a while of it, with how often each file was opened and let go of, and when first and last.
 */
class GameFileNotes(private val whileMillis: Long = 60_000) {
    private class Seen(val from: Long) { var opened = 0; var closed = 0; var to = from }
    private val seen = LinkedHashMap<String, Seen>()
    private var since = 0L

    /** One file was opened or let go of. Gives back the line of the while before, once that is over. */
    @Synchronized
    fun take(file: String, opened: Boolean, at: Long): String? {
        val line = if (seen.isNotEmpty() && at - since !in 0 until whileMillis) rest() else null
        if (seen.isEmpty()) since = at
        seen.getOrPut(file) { Seen(at) }.run { if (opened) this.opened++ else closed++; to = at }
        return line
    }

    /** The line of what was not told yet, or null. */
    @Synchronized
    fun rest(): String? {
        if (seen.isEmpty()) return null
        // The last ones used say which game was started; of a long list the rest is a number.
        val told = seen.entries.sortedBy { it.value.to }.takeLast(TOLD)
        val line = "game files" + (if (seen.size > told.size) ", ${seen.size} in all" else "") + ": " + told.joinToString("; ") { (file, one) -> "$file opened ${one.opened}, let go of ${one.closed}, after ${one.from - since} to ${one.to - since} ms" }
        seen.clear(); return line
    }

    private companion object { const val TOLD = 4 }
}

/**
 * The game files this app opens itself, to tell what is in them. A watch on a folder is not told who opened a file, and one the app
 * looked into is not a game being started (PR-DISKO-1.7). It counts only for the moment in which the watch is told of it.
 */
object OwnReads {
    private val at = object : LinkedHashMap<String, Long>() { override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?) = size > 4_000 }

    /** Called just before a game's file is opened. */
    @Synchronized
    fun of(file: File, now: Long = System.currentTimeMillis()): File { at[file.path] = now; heardForTest?.invoke(file); return file }

    /** Tests only: told of each file this app opens, as Android's watch on its folder would be. */
    @Volatile var heardForTest: ((File) -> Unit)? = null

    @Synchronized
    fun has(path: String, now: Long = System.currentTimeMillis()): Boolean = at[path]?.let { now - it in 0..MOMENT } == true

    private const val MOMENT = 1_000L
}
