package io.github.anakin06labs.pixelrelay.core

/**
 * Thresholds for deciding that a changed save looks like a restart or a damaged
 * file. They are first guesses, to be tuned on real saves.
 */
data class SuspicionSettings(
    /** A change is "rewritten" when at least this share of the save differs. */
    val rewrittenShare: Double = 0.9,
    /** A save is "blank" when at least this share of it is 0x00 or 0xFF filler. */
    val blankShare: Double = 0.98,
    /** A save "shrank" when it is smaller than this share of the previous size. */
    val shrinkShare: Double = 0.5,
    /** Smaller saves are not checked for rewriting; they change wholesale in normal play. */
    val minCheckedSize: Int = 512,
)

object Suspicion {
    /**
     * Says why going from [previous] to [new] looks like a restart or a damaged
     * save. An empty list means the change looks like normal play.
     *
     * File times are never consulted: a newer file is not further progress.
     */
    fun reasons(previous: ByteArray, new: ByteArray, settings: SuspicionSettings = SuspicionSettings()): List<String> {
        val reasons = mutableListOf<String>()
        if (previous.isNotEmpty() && new.size < previous.size * settings.shrinkShare) {
            reasons += "the save shrank from ${previous.size} to ${new.size} bytes"
        }
        // Many real saves are mostly filler, so a wiped save is also caught when the previous one was sparse.
        val wiped = hasNoData(new) && !hasNoData(previous)
        val nowMostlyBlank = blankShare(new) >= settings.blankShare &&
            (previous.isEmpty() || blankShare(previous) < settings.blankShare)
        if (new.isNotEmpty() && (wiped || nowMostlyBlank)) {
            reasons += "the save is now almost entirely blank"
        }
        if (minOf(previous.size, new.size) >= settings.minCheckedSize) {
            val share = changedShare(previous, new)
            if (share >= settings.rewrittenShare) {
                reasons += "${(share * 100).toInt()}% of the save changed in one step"
            }
        }
        return reasons
    }

    /**
     * True when a save holds nothing but filler. Emulators create such files for games that were opened and
     * never saved in. Sparse real saves (a few hundred bytes in 128 KB) are not counted.
     */
    fun hasNoData(data: ByteArray): Boolean = data.all { it == 0.toByte() || it == 0xFF.toByte() }

    fun blankShare(data: ByteArray): Double =
        data.count { it == 0.toByte() || it == 0xFF.toByte() }.toDouble() / data.size

    fun changedShare(previous: ByteArray, new: ByteArray): Double {
        val shared = minOf(previous.size, new.size)
        var differing = maxOf(previous.size, new.size) - shared
        for (i in 0 until shared) if (previous[i] != new[i]) differing++
        return differing.toDouble() / maxOf(previous.size, new.size)
    }
}
