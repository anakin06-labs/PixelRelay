package io.github.anakin06labs.pixelrelay.core

/** When each app was opened, oldest first, and the app in front now. */
data class Openings(val at: Map<String, List<Long>>, val front: String?)

/** How many openings in a row had no new save, and when the last one counted was. Zero for none. */
data class Streak(val count: Int, val lastAt: Long) {
    /** Enough of them to say something. Once or twice is only playing without saving. */
    fun flagged(enough: Int = LastSave.ENOUGH): Boolean = count >= enough
}

/**
 * Whether a save was seen from the last time an emulator was opened. Two facts are compared and nothing is
 * concluded from them: a folder changed inside the emulator looks the same as playing without saving.
 */
object LastSave {
    const val ENOUGH = 5
    /** Openings closer together than this are one: about one for each day, whatever the hour it is played at. */
    const val APART_MILLIS = 12 * 3_600_000L

    /**
     * Counts on from [before]: each opening since the last save, and since the folder was given, that is far
     * enough after the one counted before it. One still open is left for later, as it may yet save.
     */
    fun streak(before: Streak, openings: List<Long>, savedAt: Long, givenAt: Long, open: Boolean, apart: Long = APART_MILLIS): Streak {
        val since = maxOf(savedAt, givenAt)
        var now = if (before.lastAt > since) before else Streak(0, 0)
        for (at in openings.sorted().let { if (open) it.dropLast(1) else it })
            if (at > since && (now.count == 0 || (at > now.lastAt && at - now.lastAt >= apart))) now = Streak(now.count + 1, at)
        return now
    }

    /** From every page that came to the front, oldest first: an app is opened when the one before it was another app. */
    fun openings(fronts: Sequence<Pair<String, Long>>): Openings {
        val at = mutableMapOf<String, MutableList<Long>>()
        var front: String? = null
        for ((app, time) in fronts) { if (app != front) at.getOrPut(app) { mutableListOf() } += time; front = app }
        return Openings(at, front)
    }

    /** True when an emulator was opened and left again, and the newest save in its folder is from before. Zero for never. */
    fun missing(openedAt: Long, savedAt: Long, givenAt: Long, open: Boolean): Boolean =
        !open && openedAt > 0 && openedAt > givenAt && savedAt < openedAt
}

/**
 * What came to the front since it was last asked, by when it happened and not by when it was heard of: Android can hand
 * an event over some seconds late. Each look goes back over the last [BACK_MILLIS], and what was seen before is not news.
 */
class Fronts(startedAt: Long) {
    private var upTo = startedAt

    /** The app that came to the front last among [events] (app and time), or null when none is newer than what was seen. */
    fun news(events: Sequence<Pair<String, Long>>): String? =
        events.filter { it.second > upTo }.maxByOrNull { it.second }?.also { upTo = it.second }?.first

    companion object { const val BACK_MILLIS = 5 * 60_000L }
}
