package io.github.anakin06labs.pixelrelay.app

import android.os.FileObserver
import org.junit.Rule
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The one watch on each folder, on a stand-in that allows an app no more than one, as Android does (PR-SYNC-2.10, PR-DISKO-1.13). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [AndroidWatch::class])
class FolderWatchTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    private val watch = FolderWatch(); private val heard = mutableListOf<String>()
    private val both: File = Files.createTempDirectory("both").toFile(); private val other: File = Files.createTempDirectory("other").toFile()
    private fun want(who: String, folder: File, kinds: Int) = FolderWatch.Want(folder, kinds) { event, name -> heard += "$who $name ${event and 0xfff}" }
    private val written = FileObserver.CLOSE_WRITE; private val opened = FileObserver.OPEN

    @Before fun setUp() { AndroidWatch.clear() }
    @After fun tearDown() = watch.close()

    @Test
    fun `everybody who asked for a folder hears of it, each the kinds it asked for, in whatever order they asked and ask again`() {
        for (order in listOf(listOf("games", "saves"), listOf("saves", "games"), listOf("games", "saves", "games"), listOf("saves", "games", "saves"))) {
            heard.clear(); for (who in order) watch.ask(who, listOf(want(who, both, if (who == "games") opened else written)))
            AndroidWatch.happens(File(both, "a.sav"), opened); AndroidWatch.happens(File(both, "a.sav"), written)
            assertEquals(listOf("games a.sav $opened", "saves a.sav $written"), heard, "$order"); watch.close()
        }
        // Two emulators whose saves lie in one folder.
        heard.clear(); watch.ask("saves", listOf(want("one", both, written), want("two", both, written))); AndroidWatch.happens(File(both, "b.sav"), written); assertEquals(setOf("one b.sav $written", "two b.sav $written"), heard.toSet())
    }

    @Test
    fun `what one no longer asks for is still heard by the other, a folder nobody asks for is let go of, and one that stays is never set anew`() {
        watch.ask("games", listOf(want("games", both, opened))); watch.ask("saves", listOf(want("saves", both, written), want("saves", other, written)))
        assertEquals(2, AndroidWatch.set.size); assertTrue(AndroidWatch.happens(File(other, "x"), written)); heard.clear()
        // Its set changes: the folder that stays is not left alone for a moment.
        watch.ask("saves", listOf(want("saves", both, written))); assertFalse(AndroidWatch.watched(other)); assertEquals(2, AndroidWatch.set.size, "a watch that stands was set anew"); assertEquals(emptyList(), heard, "a folder let go of was taken for one that is gone")
        watch.ask("saves", emptyList()); AndroidWatch.happens(File(both, "a"), written); AndroidWatch.happens(File(both, "a"), opened); assertEquals(listOf("games a $opened"), heard); assertEquals(2, AndroidWatch.set.size)
        watch.ask("games", emptyList()); assertFalse(AndroidWatch.watched(both))
    }

    @Test
    fun `one folder written in two ways is one folder`() {
        val again = File(both.parentFile, both.name.uppercase()).takeIf { it.isDirectory } ?: File(both, "../" + both.name)
        watch.ask("games", listOf(want("games", both, opened))); watch.ask("saves", listOf(want("saves", again, written)))
        assertEquals(1, AndroidWatch.set.size); AndroidWatch.happens(File(both, "a"), opened); AndroidWatch.happens(File(both, "a"), written); assertEquals(listOf("games a $opened", "saves a $written"), heard)
    }

    @Test
    fun `a folder that is gone is told to all, and heard again once it is back`() {
        watch.ask("games", listOf(want("games", both, opened))); watch.ask("saves", listOf(want("saves", both, written)))
        AndroidWatch.gone(both); assertEquals(listOf("games null 0", "saves null 0"), heard); both.deleteRecursively(); watch.mend(); assertFalse(AndroidWatch.watched(both))
        both.mkdirs(); watch.mend(); heard.clear(); AndroidWatch.happens(File(both, "a"), written); AndroidWatch.happens(File(both, "a"), opened); assertEquals(listOf("saves a $written", "games a $opened"), heard)
    }
}
