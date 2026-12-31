package io.github.anakin06labs.pixelrelay.app

/**
 * How a save is said, the same on every page and at Disko (PR-SCREEN-3): first what it is and when, such as
 * "Save · Today, 6:50 AM", under it the device it came from and its size, such as "This device · 79 KB", and last the name of
 * its file, which is what a player knows it by. What is not known is left out.
 */
internal object SaveWords {
    const val SAVE = "Save"
    const val STATE = "Save state"

    fun kind(state: Boolean): String = if (state) STATE else SAVE
    /** What it is, in the heavier ink, and when. The time is left out where it is not known. */
    fun first(state: Boolean, time: String): DiskoBubbles.Line = DiskoBubbles.Line(if (time.isEmpty()) "" else " · $time", kind(state))
    /** Where it came from, and its size. What is not known is left out. */
    /** The end of that line that stays in sight where the device has a long name: the size (PR-SCREEN-5). */
    fun end(size: String): String = if (size.isEmpty()) "" else " · $size"
    fun second(device: String?, size: String = ""): String = listOf(device.orEmpty(), size).filter { it.isNotEmpty() }.joinToString(" · ")
}
