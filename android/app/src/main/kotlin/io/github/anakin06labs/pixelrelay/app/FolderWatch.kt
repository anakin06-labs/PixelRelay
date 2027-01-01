package io.github.anakin06labs.pixelrelay.app

import android.os.FileObserver
import android.system.Os
import java.io.File

/**
 * The one watch this app has on each folder (PR-SYNC-2.10, PR-DISKO-1.13). Android gives an app no more than one: a second [FileObserver] on
 * the same folder takes the place of the first without a word, and stopping either stops both. Games and saves often lie in one folder, and so do
 * the saves of two emulators. So nobody else in the app makes an observer: what is to be heard is asked for here, and every event goes to all who asked for its kind.
 */
class FolderWatch {
    /** One who listens to a folder: the [kinds] of events, and what is done with one. That the folder is gone, or its card was taken out, is told to all, with no name. */
    class Want(val folder: File, val kinds: Int, val hear: (event: Int, name: String?) -> Unit)

    private class Standing(folder: File, @Volatile var wants: List<Want>) {
        /** Over: let go of, or its folder is gone. */
        @Volatile var ended = false
        // Every kind from the start: another mask later would need another observer, and that one would take the place of this.
        private val observer = object : FileObserver(folder, ALL) {
            override fun onEvent(event: Int, path: String?) {
                if (ended) return
                val gone = event and GONE != 0; if (gone) ended = true
                for (want in wants) if (gone || event and want.kinds != 0) runCatching { want.hear(event, path) }.onFailure { Diag.error("a file in a folder", it) }
            }
        }
        fun start() = observer.startWatching()
        fun stop() { ended = true; observer.stopWatching() }
    }

    private val asked = LinkedHashMap<String, List<Want>>()
    private val standing = HashMap<String, Standing>()

    /**
     * What [who] listens to from now on, in place of what it asked for before. The watch on a folder that stays is not touched, so nothing
     * goes unheard meanwhile; one that nobody asks for any more is let go of.
     */
    @Synchronized
    fun ask(who: String, wants: List<Want>) { if (wants.isEmpty()) asked.remove(who) else asked[who] = wants; mend() }

    /** Sets up what was asked for and does not stand: a folder that is back, or was not there yet. */
    @Synchronized
    fun mend() {
        val folders = LinkedHashMap<String, MutableList<Want>>()
        for (want in asked.values.flatten()) folders.getOrPut(keyOf(want.folder) ?: continue) { mutableListOf() } += want
        // What is let go of goes first: Android may know a new folder by the number of one that is gone.
        for (key in standing.keys - folders.keys) standing.remove(key)?.stop()
        for ((key, wants) in folders) {
            val now = standing[key]?.takeUnless { it.ended }
            if (now != null) now.wants = wants else standing[key] = Standing(wants.first().folder, wants).also { it.start() }
        }
    }

    @Synchronized
    fun close() { asked.clear(); mend() }

    /** What Android knows a folder by, whichever way its path is written: through a link, or in other capitals on a card. Null for one that is not there. */
    private fun keyOf(folder: File): String? {
        if (!folder.isDirectory) return null
        return runCatching { Os.stat(folder.path) }.getOrNull()?.takeIf { it.st_ino != 0L }?.let { "${it.st_dev}:${it.st_ino}" }
            ?: runCatching { folder.canonicalPath }.getOrDefault(folder.path).lowercase()
    }

    private companion object {
        const val ALL = FileObserver.OPEN or FileObserver.CLOSE_NOWRITE or FileObserver.CLOSE_WRITE or FileObserver.CREATE or FileObserver.DELETE or FileObserver.MOVED_FROM or FileObserver.MOVED_TO
        /** Told of every watch without being asked for: the storage was taken out, or the watch is over as its folder is gone. */
        const val GONE = 0x2000 or 0x8000
    }
}
