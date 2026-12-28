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
    fun reasons(before: ByteArray, after: ByteArray, settings: SuspicionSettings = SuspicionSettings()): List<String> {
        val (previous, new) = alike(before, after)
        val reasons = mutableListOf<String>()
        // Empty space at the end is not part of a save: an emulator may write it one time and not the next.
        if (previous.isNotEmpty() && new.size < dataEnd(previous) * settings.shrinkShare) {
            reasons += "the save shrank from ${previous.size} to ${new.size} bytes"
        }
        // Many real saves are mostly filler, so a wiped save is also caught when the previous one was sparse.
        val wiped = hasNoData(new) && !hasNoData(previous)
        // Both are measured over the same stretch, the part where either holds data, so that empty space one of them
        // has at its end and the other has not counts for neither.
        val width = maxOf(dataEnd(previous), dataEnd(new))
        val nowMostlyBlank = width > 0 && blankShare(new, width) >= settings.blankShare &&
            (previous.isEmpty() || blankShare(previous, width) < settings.blankShare)
        // One that was cut short and still holds data is smaller, not blank.
        if (new.isNotEmpty() && (wiped || nowMostlyBlank && reasons.isEmpty())) {
            reasons += "the save is now almost entirely blank"
        }
        // Measured over the bytes that hold data, not the whole file: a small save inside a large,
        // mostly empty file would otherwise never look rewritten.
        val (share, dataBytes) = rewritten(before, after)
        if (dataBytes >= settings.minCheckedSize && share >= settings.rewrittenShare) {
            reasons += "${(share * 100).toInt()}% of the save's data changed in one step"
        }
        if (onlyLost(before, after)) reasons += "part of the save is no longer there, and nothing else in it changed"
        if (addedBehind(previous, new)) reasons += "another emulator's save was added behind it, which is a different format"
        return reasons
    }

    /**
     * True when a save of several files has fewer of them and is otherwise as it was. A game that saves writes something:
     * where the only news is what is missing, nothing was played and something was lost.
     */
    private fun onlyLost(previous: ByteArray, new: ByteArray): Boolean {
        val before = filesIn(previous) ?: return false
        val after = filesIn(new) ?: return false
        return after.all { (name, data) -> before[name]?.contentEquals(data) == true } && (before - after.keys).values.any { !hasNoData(it) }
    }

    /**
     * True when the whole earlier save is there untouched and more data follows it. A save of a fixed size does
     * not grow: this is what a core leaves that looked for the save elsewhere in the file, did not find it, and put a
     * new one where it looks. A few bytes at the end are a game's clock, and are no such thing.
     */
    private fun addedBehind(previous: ByteArray, new: ByteArray): Boolean =
        previous.size >= 512 && Integer.bitCount(previous.size) == 1 && new.size > previous.size + 64 &&
            (previous.size until new.size).any { !isFiller(new[it]) } && previous.indices.all { previous[it] == new[it] }

    /**
     * True when a save holds nothing but filler. Emulators create such files for games that were opened and
     * never saved in. Sparse real saves (a few hundred bytes in 128 KB) are not counted.
     */
    fun hasNoData(data: ByteArray): Boolean = data.all { it == 0.toByte() || it == 0xFF.toByte() } ||
        // A save of an emulator's own files is sent as one: it holds nothing when none of them does.
        SaveBundle.isOne(data) && runCatching { SaveBundle.unpack(data).values.all { file -> file.all { it == 0.toByte() || it == 0xFF.toByte() } } }.getOrDefault(false)

    /** A save without the empty space at its end, of either kind. */
    fun withoutEnd(data: ByteArray): ByteArray {
        var end = data.size
        while (end > 0 && isFiller(data[end - 1])) end--
        return data.copyOf(end)
    }

    /** Where a save's data ends: what follows is one run of the same filler, up to the end of the file. */
    private fun dataEnd(data: ByteArray): Int {
        val last = data.lastOrNull()?.takeIf(::isFiller) ?: return data.size
        var end = data.size
        while (end > 0 && data[end - 1] == last) end--
        return end
    }

    /**
     * True when two files are the same save: the same bytes, or the same but for empty space after the end of
     * the shorter one. RetroArch's cores write a save padded while a game runs and without it when it closes.
     */
    fun sameSave(a: ByteArray, b: ByteArray): Boolean {
        if (a.size == b.size) return a.contentEquals(b)
        val (short, long) = if (a.size < b.size) a to b else b to a
        return short.isNotEmpty() && dataEnd(long) <= short.size && short.indices.all { short[it] == long[it] }
    }

    /** How much of the first [width] bytes is filler. Where the data is shorter than that, the rest counts as filler. */
    fun blankShare(data: ByteArray, width: Int = data.size): Double =
        1.0 - (0 until minOf(width, data.size)).count { !isFiller(data[it]) }.toDouble() / width

    /**
     * A save made of several files is compared file by file: each file is set beside the same file of
     * the other save. Compared as one run of bytes, a file that grew by a few bytes pushed every file
     * after it out of step, and ordinary progress read as nearly the whole save having changed. A save
     * that is one file is returned as it is.
     */
    fun alike(previous: ByteArray, new: ByteArray): Pair<ByteArray, ByteArray> {
        val before = filesIn(previous) ?: return previous to new
        val after = filesIn(new) ?: return previous to new
        val a = java.io.ByteArrayOutputStream()
        val b = java.io.ByteArrayOutputStream()
        for (name in (before.keys + after.keys).toSortedSet()) {
            val old = before[name] ?: ByteArray(0)
            val now = after[name] ?: ByteArray(0)
            val width = maxOf(old.size, now.size)
            a.write(old.copyOf(width))
            b.write(now.copyOf(width))
        }
        return a.toByteArray() to b.toByteArray()
    }

    private fun filesIn(save: ByteArray): Map<String, ByteArray>? =
        runCatching { SaveBundle.unpack(save) }.getOrNull()?.takeIf { it.isNotEmpty() }

    /**
     * How much of the save's real data differs, and how many bytes of real data that was measured over. Each file
     * of a save is measured by itself, in the way its bytes can be read:
     * - noise on both sides, an encrypted or compressed file: not at all. It changes throughout whenever it is written.
     * - a file whose bytes keep their places: place by place, wherever either side holds more than filler.
     * - any other: by its contents, wherever in the file they now are.
     */
    fun rewritten(before: ByteArray, after: ByteArray): Pair<Double, Int> {
        var data = 0
        var differing = 0
        for ((previous, new) in files(before, after)) {
            if (isNoise(previous) && isNoise(new)) continue
            if (!keepsPlaces(previous, new)) {
                // Both ways round: what is new in the one, and what is no longer there of the other.
                for ((changed, all) in listOf(moved(previous, new), moved(new, previous))) {
                    data += all
                    differing += changed
                }
                continue
            }
            for (i in 0 until maxOf(previous.size, new.size)) {
                val a = previous.getOrNull(i)
                val b = new.getOrNull(i)
                if ((a == null || isFiller(a)) && (b == null || isFiller(b))) continue
                data++
                if (a != b) differing++
            }
        }
        return (if (data == 0) 0.0 else differing.toDouble() / data) to data
    }

    /** Each file of one save beside the same file of the other. A save that is one file is one pair. */
    private fun files(previous: ByteArray, new: ByteArray): List<Pair<ByteArray, ByteArray>> {
        val before = filesIn(previous) ?: return listOf(previous to new)
        val after = filesIn(new) ?: return listOf(previous to new)
        return (before.keys + after.keys).toSortedSet().map { (before[it] ?: ByteArray(0)) to (after[it] ?: ByteArray(0)) }
    }

    /** True when a byte means the same thing in both: the same size, the same but for empty space, or the contents of a memory chip. */
    private fun keepsPlaces(a: ByteArray, b: ByteArray): Boolean {
        if (a.size == b.size || a.isEmpty() || b.isEmpty()) return true
        if (Integer.bitCount(a.size) == 1 && Integer.bitCount(b.size) == 1) return true
        val (short, long) = if (a.size < b.size) a to b else b to a
        return dataEnd(long) <= short.size
    }

    /** How many bytes of [new] are in no run of [RUN] bytes that [previous] also holds, and how many there are. Filler is not counted. */
    private fun moved(previous: ByteArray, new: ByteArray): Pair<Int, Int> {
        fun run(data: ByteArray, at: Int): Int { var hash = 0; for (i in at until at + RUN) hash = hash * 31 + data[i]; return hash }
        val known = IntArray(maxOf(0, previous.size - RUN + 1)) { run(previous, it) }.also { it.sort() }
        var all = 0
        var changed = 0
        var coveredTo = 0
        for (i in new.indices) {
            if (i + RUN <= new.size && known.binarySearch(run(new, i)) >= 0) coveredTo = i + RUN
            if (isFiller(new[i])) continue
            all++
            if (i >= coveredTo) changed++
        }
        return changed to all
    }

    /**
     * True for encrypted or compressed data: every byte, and every step from one byte to the next, is as likely as
     * any other. On real saves such data measures above [NOISE] and all else well below it.
     */
    internal fun isNoise(data: ByteArray): Boolean {
        val bytes = IntArray(256)
        val steps = IntArray(256)
        var last = 0
        var count = 0
        for (byte in data) {
            if (isFiller(byte)) continue
            val value = byte.toInt() and 0xFF
            bytes[value]++
            steps[(value - last) and 0xFF]++
            last = value
            count++
        }
        if (count < 512) return false
        // What chance alone would give for this many bytes, so that a short file is not taken for an orderly one.
        val most = kotlin.math.ln(254.0) - 253.0 / (2 * count)
        fun evenness(counts: IntArray) = counts.sumOf { n -> if (n == 0) 0.0 else -(n.toDouble() / count) * kotlin.math.ln(n.toDouble() / count) } / most
        return evenness(bytes) >= NOISE && evenness(steps) >= NOISE
    }

    private const val RUN = 8
    private const val NOISE = 0.975

    private fun isFiller(byte: Byte) = byte == 0.toByte() || byte == 0xFF.toByte()
}
