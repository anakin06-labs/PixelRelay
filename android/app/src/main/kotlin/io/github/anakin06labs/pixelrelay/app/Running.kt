package io.github.anakin06labs.pixelrelay.app

/**
 * Whether an emulator is really open, on the screen or behind it (PR-CARD-3). Android keeps a process of an app that was closed,
 * or starts an empty one ahead of time: that one has no screen, holds no memory card, and nothing waits for it.
 */
internal object Running {
    /** Asked through the unlock: the app's processes, and then the processes that have a screen, as Android lists them. */
    fun command(packageName: String): String = "pidof $packageName; echo screens; dumpsys activity activities | grep -o 'ProcessRecord{[^}]*}' | sort -u"

    /** What tells one run of an emulator from the next: its process, while it has a screen. An empty one started after it was closed is none, though the emulator may go on in it. */
    fun run(packageName: String, answer: String): String? = answer.substringBefore("screens").trim().takeIf { it.isNotEmpty() && hasScreen(packageName, answer) }

    /** An answer that names no screen at all is not understood: the process alone decides then, so that no open card is ever written to. */
    fun hasScreen(packageName: String, answer: String): Boolean {
        val pids = answer.substringBefore("screens").split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (pids.isEmpty()) return false
        val screens = answer.substringAfter("screens", "").lines().filter { it.startsWith("ProcessRecord{") }
        return screens.isEmpty() || screens.any { line -> pids.any { " $it:$packageName/" in line } }
    }
}
