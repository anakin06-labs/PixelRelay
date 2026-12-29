package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

/**
 * Lines added to the end of a file, within a fixed size (PR-PROJECT-1.5). The size is that of two files: the one written to, and the full
 * one before it, which goes when the next is full. So the oldest lines go first, and nothing is ever written twice. A line that cannot
 * be written is lost, and stops nothing. One that was cut off, as the power went, is taken off before the next is added.
 */
class RollingLog(private val file: File, private val maxBytes: Long, /** Told before the older half goes. */ private val rolls: () -> Unit = {}) {
    private val older = File(file.parentFile, file.name + ".1")
    /** The size of the file in hand, known once its end has been looked at. Negative while it is not. */
    private var size = -1L

    fun add(line: String) = addAll(listOf(line))

    /** The same for several lines, in one write. */
    @Synchronized
    fun addAll(lines: List<String>) {
        val bytes = lines.joinToString("") { it.replace('\n', ' ').replace('\r', ' ') + "\n" }.toByteArray()
        try {
            if (size < 0) size = wholeLines()
            if (size > 0 && size + bytes.size > maxBytes / 2) {
                runCatching(rolls)
                older.delete()
                if (!file.renameTo(older)) file.delete()
                size = 0
            }
            FileOutputStream(file, true).use { it.write(bytes) }
            size += bytes.size
        } catch (error: Exception) {
            // Whatever got into the file is looked at before the next line.
            size = -1
        }
    }

    /** Takes a line without its end off the file, and says how large it is then. */
    private fun wholeLines(): Long {
        file.parentFile?.mkdirs()
        if (!file.isFile) return 0
        RandomAccessFile(file, "rw").use { open ->
            var end = open.length()
            val piece = ByteArray(4_096)
            while (end > 0) {
                val from = maxOf(0, end - piece.size); val count = (end - from).toInt()
                open.seek(from); open.readFully(piece, 0, count)
                val at = (count - 1 downTo 0).firstOrNull { piece[it] == '\n'.code.toByte() }
                if (at != null) { end = from + at + 1; break }
                end = from
            }
            if (end < open.length()) open.setLength(end)
            return end
        }
    }

    /** Every whole line, the oldest first. */
    @Synchronized
    fun lines(): List<String> = listOf(older, file).flatMap { one ->
        runCatching { if (one.isFile) one.readText().let { it.substring(0, it.lastIndexOf('\n') + 1) }.split('\n').filter { it.isNotEmpty() } else emptyList() }.getOrDefault(emptyList())
    }

    /** The bytes it takes on the device. */
    fun bytes(): Long = file.length() + older.length()
}

/** One step on the way of a save from one device to the other. */
enum class Step(/** As the report says it. */ val said: String) {
    /** An emulator was seen to write a file of its saves. Which save that is, the look after it says. */ WRITTEN("written by its emulator"),
    /** The look after that read its saves, and found no new one. */ UNSEEN("no new save found in it"),
    /** A look read a save it did not know. */ NOTICED("noticed"),
    SENT("on its way to the server"),
    CONFIRMED("confirmed by the server"),
    RECEIVED("received from the server"),
    PLACED("put in place"),
    /** It is the server's, without having moved. */ AGREES("the same as the server's"),
    /** It goes no further for now; why, is on the line. */ STOPPED("stopped"),
    /** The app does not look after it any more; why, is on the line. */ LEFT("not looked after any more");

    /** Its way is over: nothing is owed to it. */
    val ends: Boolean get() = this == CONFIRMED || this == PLACED || this == AGREES
    /** It is about a file, and not yet about a save. */
    val ofFile: Boolean get() = this == WRITTEN || this == UNSEEN
}

/**
 * The record of the way of each save (PR-PROJECT-1.5), always on. One line for each step, and none for a save that stands as it stood. What a
 * save is compared with is what the record itself last said of it, so a restart or a list that was emptied writes nothing anew.
 *
 * It writes down what happened and judges nothing. The last step of a save stays known when its lines have made room for newer ones.
 */
class Recorder(folder: File, bytes: Long = BYTES, private val clock: () -> Long = System::currentTimeMillis) {
    /** One line. [key] tells one save on this device from another, [tie] ties the steps of one version of it together, on both devices. */
    data class Line(val at: Long, val step: Step, val emulator: String, val key: String, val title: String, val tie: String = "", val why: String = "")

    /** A save as a look left it. [ended] when it is the server's, by a step that ended its way or without one. */
    data class Stood(val key: String, val emulator: String, val title: String, val state: GameState, val why: String, val tie: String = "")

    private val lastFile = File(folder, "saves.last")
    private val log = RollingLog(File(folder, "saves.log"), bytes) { keepLast() }
    private val last: LinkedHashMap<String, Line> by lazy {
        LinkedHashMap<String, Line>().also { all ->
            (runCatching { lastFile.readLines() }.getOrDefault(emptyList()) + log.lines()).mapNotNull(::read).filter { !it.step.ofFile }.forEach { all.remove(it.key); all[it.key] = it }
        }
    }

    /** What was last said of each save, written down before the lines that say it go. */
    private fun keepLast() {
        // A save whose way is over says nothing more; of the others the newest are kept, should there ever be so many.
        val open = last.values.filter { !it.step.ends }.takeLast(MOST_OPEN)
        last.clear(); open.forEach { last[it.key] = it }
        val next = File(lastFile.parentFile, lastFile.name + ".new")
        next.writeText(open.joinToString("") { write(it) + "\n" })
        if (!next.renameTo(lastFile)) { lastFile.delete(); next.renameTo(lastFile) }
    }

    private fun plain(text: String) = text.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
    private fun write(line: Line) = listOf(line.at.toString(), line.step.name, line.emulator, line.key, line.title, line.tie, line.why).joinToString("\t", transform = ::plain)
    private fun read(line: String): Line? = line.split('\t').takeIf { it.size == 7 }?.let { part ->
        Line(part[0].toLongOrNull() ?: return null, Step.entries.firstOrNull { it.name == part[1] } ?: return null, part[2], part[3], part[4], part[5], part[6])
    }

    /** Writes down one step that was taken now. */
    @Synchronized
    fun step(step: Step, emulator: String, key: String, title: String, tie: String = "", why: String = "") {
        runCatching {
            val line = Line(clock(), step, plain(emulator), plain(key), plain(title), plain(tie), plain(why))
            if (!step.ofFile) { last.remove(line.key); last[line.key] = line }
            log.add(write(line))
        }
    }

    /** A save that was received is in its place now: said at that moment, not at the end of the look that brought it. One that was not received is no news. */
    @Synchronized
    fun placed(key: String) { last[plain(key)]?.takeIf { it.step == Step.RECEIVED }?.let { step(Step.PLACED, it.emulator, it.key, it.title, it.tie) } }

    /** What a look found. [compared] when the server said what it has: without that, no save is said to be the same as its. */
    @Synchronized
    fun look(saves: List<Stood>, compared: Boolean = true, by: String = "") {
        runCatching {
            for (one in saves) {
                val was = last[plain(one.key)]
                // Another version than the one whose way is over. The server's number of it is known only to the step that sent or fetched it.
                val another = was == null || !was.step.ends || one.tie.isNotEmpty() && was.tie.substringBefore(' ') != plain(one.tie)
                fun now(step: Step, why: String = "") = step(step, one.emulator, one.key, one.title, one.tie, why + if (by.isEmpty()) "" else "$BY$by)")
                when (one.state) {
                    // Said as they happened. What was not is said here: once for each version.
                    GameState.SENT -> if (another) now(Step.CONFIRMED)
                    GameState.RECEIVED -> if (another) now(Step.PLACED)
                    GameState.IN_SYNC -> if (compared && was != null && !was.step.ends) now(Step.AGREES)
                    GameState.EMPTY -> if (was != null && !was.step.ends) now(Step.LEFT, "no save in it")
                    else -> { val why = one.state.name + ": " + one.why; if (was == null || was.step != Step.STOPPED || (was.why != plain(why) && !was.why.startsWith(plain(why + BY)))) now(Step.STOPPED, why) }
                }
            }
        }
    }

    /** These saves leave the app's care. Those whose way was not over keep their last step, with the reason. */
    @Synchronized
    fun left(why: String, which: (Line) -> Boolean) { runCatching { for (one in last.values.filter { !it.step.ends && it.step != Step.LEFT && which(it) }) step(Step.LEFT, one.emulator, one.key, one.title, one.tie, "$why; before that: ${one.step.said}" + if (one.why.isEmpty()) "" else ", ${one.why}") } }

    /** Every line there is, the oldest first. */
    @Synchronized
    fun lines(): List<Line> = runCatching { log.lines().mapNotNull(::read) }.getOrDefault(emptyList())

    /** The saves whose last step did not end their way, with that step, the newest first. It is what happened, and says nothing of whose fault that is. */
    @Synchronized
    fun open(): List<Line> = runCatching { last.values.filter { !it.step.ends }.sortedByDescending { it.at } }.getOrDefault(emptyList())

    fun bytes(): Long = log.bytes() + lastFile.length()

    companion object {
        /** What the lines may take, both halves together. A line is 100 to 150 bytes, and a save that travels has four. */
        const val BYTES = 1L shl 20
        /** How many saves whose way is not over are remembered beyond their lines. */
        const val MOST_OPEN = 5_000
        /** What comes behind a reason: who asked for it. */
        private const val BY = " (at "

        /** What ties one version of a save together on every device: the beginning of its fingerprint, and the server's number of it. */
        fun tie(md5: String?, saveId: Long? = null): String = listOfNotNull(md5?.take(8), saveId?.let { "#$it" }).joinToString(" ")
    }
}
