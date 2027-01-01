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
    private val screen = OnScreen()
    /** An app that came to the front while an emulator stayed on a screen: it counts once the emulator has left. */
    private var passed: String? = null

    /** The app that came to the front last among [events] (app and time), or null when none is newer than what was seen. */
    fun news(events: Sequence<Pair<String, Long>>): String? = news(events.map { Shown(it.first, null, it.second, true) }, emptySet())

    /**
     * The same, on a device with more than one screen: an app that comes up on one screen while one of [held] (the emulators)
     * is still shown on another has not taken its place. It is news only once that emulator has left its screen (PR-DISKO-1, PR-SYNC-5).
     */
    fun news(events: Sequence<Shown>, held: Set<String>): String? {
        val fresh = events.filter { it.at > upTo }.sortedBy { it.at }.toList()
        if (fresh.isEmpty()) return null
        upTo = fresh.last().at
        fresh.forEach(screen::take)
        val came = fresh.lastOrNull { it.resumed }?.app
        val stays = screen.shown(held)
        // Something came up beside an emulator that is still shown. If that emulator came up in these same events, it is the news.
        if (came != null && came !in held && stays != null) { passed = came; return fresh.lastOrNull { it.resumed && it.app in held }?.app }
        if (came != null) { passed = null; return came }
        return if (stays == null) passed.also { passed = null } else null
    }

    companion object { const val BACK_MILLIS = 5 * 60_000L }
}

/** One thing Android says of an app's screen: it came up ([resumed]) or went ([resumed] false), and when. */
class Shown(val app: String, val screen: String?, val at: Long, val resumed: Boolean)

/**
 * Which apps are shown, from what Android says as it happens. On a device with two screens more than one app is: the one
 * that came up last has not replaced the others. Events may be handed in again, in the order they happened.
 */
class OnScreen {
    private val open = LinkedHashMap<String, Long>()
    private var last: String? = null

    fun take(event: Shown) {
        val key = event.app + "/" + event.screen.orEmpty()
        if (event.resumed) { open[key] = event.at; last = event.app } else open.remove(key)
    }

    /** An app that this one closed itself at a moment: Android says so only some seconds later. One that came up since is shown. */
    fun gone(app: String, at: Long) {
        open.entries.removeAll { it.key.substringBefore('/') == app && it.value <= at }
        if (last == app && open.keys.none { it.substringBefore('/') == app }) last = null
    }

    /** The one of [apps] that is still shown, the latest to come up; null when none is. */
    fun shown(apps: Set<String>): String? = open.entries.filter { it.key.substringBefore('/') in apps }.maxByOrNull { it.value }?.key?.substringBefore('/')

    /** The screen of an app that is shown, the latest to come up; null when none is. */
    fun screenOf(app: String): String? = open.entries.filter { it.key.substringBefore('/') == app }.maxByOrNull { it.value }?.key?.substringAfter('/')?.ifEmpty { null }

    /** Since when that screen is up; null when none is. */
    fun screenSince(app: String): Long? = open.entries.filter { it.key.substringBefore('/') == app }.maxOfOrNull { it.value }

    /** The app in front: one of [held] that is still shown, else the last that came up. */
    fun front(held: Set<String>): String? = shown(held) ?: last

    companion object {
        /**
         * Whether [app] was in front at [since] and has stayed there: nothing came up after it, no other app and no screen of its own. An
         * emulator that ended and was opened again came up anew, so this is the same run of it (PR-DISKO-1.7).
         */
        fun stayed(events: Sequence<Shown>, app: String, since: Long): Boolean {
            val screen = OnScreen(); var anew = false
            for (event in events) { screen.take(event); if (event.resumed && event.at > since) anew = true }
            return !anew && screen.shown(setOf(app)) != null && screen.last == app
        }
    }
}

/**
 * Whether the screen an emulator shows is the one it plays games on (PR-DISKO-1.7). Most have a screen of their own for that, and
 * its name says so, in every emulator by the same few words. Null for one that shows its menu and its games on one screen,
 * and for any other screen, such as its settings, which may lie over a game.
 */
object GameScreen {
    private val PLAYS = Regex("(?:Emulation|Emulator|Game|N64|PokeDaisy)Activity$")
    private val MENUS = Regex("(?:Main|Library|RomList|Slint)Activity$")
    private val BOTH = setOf("RetroActivityFuture", "RetroActivityPast", "PpssppActivity", "Main")

    fun plays(screen: String?): Boolean? {
        val name = screen?.substringAfterLast('.')?.ifEmpty { null } ?: return null
        return if (name in BOTH) null else if (PLAYS.containsMatchIn(name)) true else if (MENUS.containsMatchIn(name)) false else null
    }
}
