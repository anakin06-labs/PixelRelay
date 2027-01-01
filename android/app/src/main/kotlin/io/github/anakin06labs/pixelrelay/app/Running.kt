package io.github.anakin06labs.pixelrelay.app

/**
 * Whether an emulator is really open, on the screen or behind it (PR-CARD-3). Android keeps a process of an app that was closed,
 * or starts an empty one ahead of time: that one has no screen, holds no memory card, and nothing waits for it.
 */
internal object Running {
    /**
     * Asked through the unlock: the app's processes, and then the processes that have a screen, as Android lists them. Two marks of its own tell
     * a whole answer from one that was cut off: after the processes, with how that question ended, and at the end.
     */
    fun command(packageName: String): String = "pidof $packageName; echo $SCREENS \$?; dumpsys activity activities | grep -o -e 'ProcessRecord{[^}]*}' -e '$GAVE_UP' | sort -u; echo $END"
    private const val SCREENS = "screens"
    private const val END = "end"
    /** Android's own word where it stopped in the middle of its list. */
    private const val GAVE_UP = "DUMP TIMEOUT"

    /** What an answer says of the app. [UNCLEAR] wherever it proves neither: that is never taken for closed. */
    enum class Said { OPEN, CLOSED, UNCLEAR }

    /** The app's processes. Null when the answer ends before they were all told, or they could not be asked for. */
    private fun processes(lines: List<String>): List<String>? {
        val mark = lines.indexOfFirst { it == SCREENS || it.startsWith("$SCREENS ") }.takeIf { it >= 0 } ?: return null
        // 126 and 127: the question itself could not be run.
        if (lines[mark].removePrefix(SCREENS).trim() in setOf("126", "127")) return null
        return lines.take(mark).flatMap { it.split(' ') }.filter { it.isNotEmpty() }
    }
    private fun linesOf(answer: String) = answer.lines().map { it.trim() }

    fun said(packageName: String, answer: String): Said {
        val lines = linesOf(answer); val pids = processes(lines)
        if (pids == null || lines.last { it.isNotEmpty() } != END) return Said.UNCLEAR
        if (apart(packageName, lines).isNotEmpty()) return Said.OPEN
        if (pids.isEmpty()) return Said.CLOSED
        val screens = lines.filter { it.startsWith("ProcessRecord{") }
        if (screens.any { line -> pids.any { " $it:$packageName/" in line } }) return Said.OPEN
        // Not among them: only where the list is whole, and every line that could be the app's can be read.
        val read = screens.filter { KNOWN.containsMatchIn(it) }
        return if (read.isEmpty() || GAVE_UP in lines || (screens - read.toSet()).any { packageName in it }) Said.UNCLEAR else Said.CLOSED
    }
    /** The processes with a screen that an app runs beside its main one, named "app:name": its game may be in one, and the first question does not tell of them. */
    private fun apart(packageName: String, lines: List<String>): List<String> = Regex(" ([1-9]\\d*):" + Regex.escape(packageName) + ":[^\\s/}]+/").let { own -> lines.filter { it.startsWith("ProcessRecord{") }.mapNotNull { own.find(it)?.groupValues?.get(1) } }

    /** A process as Android is known to name it: its number, and the app it is of. */
    private val KNOWN = Regex(" \\d+:[^\\s/}]+/")

    /**
     * What tells one run of an emulator from the next: its process, while it is not known to have no screen. An empty one started after it was
     * closed is none, though the emulator may go on in it. Null when it is closed, and when the answer does not tell its process: see [said].
     */
    fun run(packageName: String, answer: String): String? {
        if (said(packageName, answer) == Said.CLOSED) return null
        val lines = linesOf(answer); return processes(lines)?.ifEmpty { apart(packageName, lines) }?.joinToString(" ")?.ifEmpty { null }
    }

    /** Whether it has to be taken for open: anything but an answer that proves it closed, so that no open card is ever written to (PR-CARD-3.3). */
    fun hasScreen(packageName: String, answer: String): Boolean = said(packageName, answer) != Said.CLOSED
}
