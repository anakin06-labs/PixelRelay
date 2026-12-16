package io.github.anakin06labs.pixelrelay.core

/** When each app was last opened, and the app in front now. */
data class Openings(val at: Map<String, Long>, val front: String?)

/**
 * Whether a save was seen from the last time an emulator was opened. Two facts are compared and nothing is
 * concluded from them: a folder changed inside the emulator looks the same as playing without saving.
 */
object LastSave {
    /** From every page that came to the front, oldest first: an app is opened when the one before it was another app. */
    fun openings(fronts: Sequence<Pair<String, Long>>): Openings {
        val at = mutableMapOf<String, Long>()
        var front: String? = null
        for ((app, time) in fronts) { if (app != front) at[app] = time; front = app }
        return Openings(at, front)
    }

    /** True when an emulator was opened and left again, and the newest save in its folder is from before. Zero for never. */
    fun missing(openedAt: Long, savedAt: Long, givenAt: Long, open: Boolean): Boolean =
        !open && openedAt > 0 && openedAt > givenAt && savedAt < openedAt
}
