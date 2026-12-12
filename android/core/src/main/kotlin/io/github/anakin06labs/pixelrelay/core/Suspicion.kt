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
    /**
     * Saves holding fewer bytes of real data than this are not checked for rewriting: so little data
     * changes wholesale in normal play.
     */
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
        // Measured over the bytes that hold data, not the whole file: a small save inside a large,
        // mostly empty file would otherwise never look rewritten.
        val (share, dataBytes) = rewritten(previous, new)
        if (dataBytes >= settings.minCheckedSize && share >= settings.rewrittenShare) {
            reasons += "${(share * 100).toInt()}% of the save's data changed in one step"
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

    /**
     * How much of the save's real data differs, and how many bytes of real data there are. A position
     * counts when either version holds something other than filler there.
     */
    fun rewritten(previous: ByteArray, new: ByteArray): Pair<Double, Int> {
        var data = 0
        var differing = 0
        for (i in 0 until maxOf(previous.size, new.size)) {
            val a = previous.getOrNull(i)
            val b = new.getOrNull(i)
            if ((a == null || isFiller(a)) && (b == null || isFiller(b))) continue
            data++
            if (a != b) differing++
        }
        return (if (data == 0) 0.0 else differing.toDouble() / data) to data
    }

    private fun isFiller(byte: Byte) = byte == 0.toByte() || byte == 0xFF.toByte()

    fun changedShare(previous: ByteArray, new: ByteArray): Double {
        val shared = minOf(previous.size, new.size)
        var differing = maxOf(previous.size, new.size) - shared
        for (i in 0 until shared) if (previous[i] != new[i]) differing++
        return differing.toDouble() / maxOf(previous.size, new.size)
    }
}
