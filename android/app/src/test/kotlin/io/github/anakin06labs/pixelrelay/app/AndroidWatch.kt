package io.github.anakin06labs.pixelrelay.app

import android.os.FileObserver
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.util.ReflectionHelpers
import java.io.File

/**
 * Android's watch on folders as it is, in place of the bench's own, which hears nothing at all. One app has one listener and one watch for a folder: a second
 * [FileObserver] on it takes the first one's place, with its own kinds of events, and stopping either ends it for both, which the one there now
 * is told. So Android's source has it, and so it was recorded on two handhelds: on one the games of a folder went unheard, on the other its saves.
 */
@Implements(FileObserver::class)
class AndroidWatch {
    @RealObject private lateinit var real: FileObserver
    private var mine = emptyList<String>()

    @Implementation
    fun startWatching() {
        val kinds = ReflectionHelpers.getField<Int>(real, "mMask")
        mine = ReflectionHelpers.getField<List<File>>(real, "mFiles").filter { it.isDirectory }.map { key(it) }.onEach { synchronized(there) { there[it] = kinds to real; set += it } }
    }

    @Implementation
    fun stopWatching() { for (one in mine) synchronized(there) { there.remove(one) }?.second?.onEvent(IGNORED, null); mine = emptyList() }

    companion object {
        const val IGNORED = 0x8000
        private val there = HashMap<String, Pair<Int, FileObserver>>()
        /** Every watch that was set, by its folder. */
        val set: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf())
        private fun key(folder: File) = folder.canonicalPath.lowercase()

        /** Something happens to a file, whoever does it. False when nobody hears of it. */
        fun happens(file: File, event: Int): Boolean {
            val (kinds, one) = synchronized(there) { there[key(file.parentFile!!)] } ?: return false
            if (kinds and event == 0) return false
            one.onEvent(event, file.name); return true
        }
        /** A folder is deleted, or its card taken out. */
        fun gone(folder: File) { synchronized(there) { there.remove(key(folder)) }?.second?.onEvent(IGNORED, null) }
        fun watched(folder: File) = synchronized(there) { key(folder) in there }
        fun clear() = synchronized(there) { there.clear(); set.clear() }
    }
}
