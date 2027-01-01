package io.github.anakin06labs.pixelrelay.app.screens

import io.github.anakin06labs.pixelrelay.app.Alone
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertTrue

/** The highlight moves among a page's own things and never into its header, on any page (PR-SCREEN-7.1). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HeaderStaysFreeTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)
    private val wrong = mutableListOf<String>()
    private var looked = 0

    @After
    fun close() = stage.close()

    /** Pushes the highlight as far up as it goes, then to both sides and up again, and looks at it after each press. */
    private fun push(page: String, header: Set<String> = emptySet()) {
        for (key in List(7) { Key.UP } + listOf(Key.LEFT, Key.LEFT, Key.UP, Key.UP, Key.RIGHT, Key.RIGHT, Key.RIGHT, Key.UP, Key.UP, Key.DOWN, Key.UP, Key.UP)) {
            stage.press(key); looked++
            val on = stage.highlighted() ?: continue
            if (on.bounds.top < 48f * on.scale || on.name in header) { wrong += "$page: $key leads into the header, to $on"; return }
        }
        if (stage.highlighted() == null) wrong += "$page: the highlight is on nothing"
    }

    private fun walk(size: Size) {
        stage.library(); stage.play("Amber Road", 20L, 7)
        File(stage.sdCard, "ROMs/gba").mkdirs(); File(stage.sdCard, "Music").mkdirs()
        stage.open("home", size); push("$size, Home"); stage.press(Key.SELECT); push("$size, Home, other view")
        stage.open("history", size); push("$size, Activity")
        stage.open("settings", size); push("$size, Settings")
        for (row in listOf("Server", "Games", "Sync", "More")) stage.begins(row)?.let { stage.tap(it); push("$size, Settings, $row"); stage.press(Key.B) }
        for (list in listOf(true, false)) {
            stage.engine.store.setFlag("emu:list", list); stage.open("emu|retroarch", size)
            for (tab in listOf("Played", "On device", "On server")) { push("$size, an emulator, $tab, " + if (list) "list" else "grid"); stage.press(Key.RB) }
        }
        stage.open("emu|retroarch", size); stage.press(Key.RB); stage.press(Key.A); push("$size, a game")
        stage.open("link|retroarch", size); stage.settle(1_500); push("$size, an emulator's settings")
        stage.open("browse|melonds", size); push("$size, the places")
        stage.tap("SD card"); push("$size, a folder", setOf("SD card"))
        assertTrue(looked > 150, "only $looked presses were looked at")
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    /** The pieces of the bar, by name and place: what does not scroll at the top of the page. */
    private fun bar(): Map<String, androidx.compose.ui.geometry.Rect> = stage.things().filter { it.scroll == null && it.within.isEmpty() && it.bounds.bottom < 60f * it.scale && it.bounds.width > 4f }.associate { (if (it.described.startsWith("Disko")) "Disko" else it.name) to it.bounds }

    /** Nothing of the bar lies on another piece, is cut, or stands elsewhere than [before]. */
    private fun sound(where: String, before: Map<String, androidx.compose.ui.geometry.Rect>? = null): Map<String, androidx.compose.ui.geometry.Rect> {
        val now = bar(); val pieces = now.entries.toList(); looked++
        for ((at, one) in pieces.withIndex()) for (other in pieces.drop(at + 1)) {
            val wide = minOf(one.value.right, other.value.right) - maxOf(one.value.left, other.value.left); if (wide > 1.5f && one.value.width < stage.screen.width && other.value.width < stage.screen.width) wrong += "$where: '${one.key}' and '${other.key}' lie on each other by ${wide.toInt()} px"
        }
        for ((name, at) in now) if (at.left < -1f || at.right > stage.screen.width + 1f) wrong += "$where: '$name' is cut by the edge"
        for (words in stage.words().filter { it.scroll == null && it.bounds.bottom < 60f * 2 && it.layout != null }) if (words.layout!!.getLineRight(0) > words.bounds.width + 1.5f || words.dots) wrong += "$where: '${words.text}' is cut in the bar"
        if (before != null && now != before) wrong += "$where: the bar was $before and is $now"
        return now
    }

    @Test
    fun `the bar is whole and stands still on every page, after a change of view and back, after another page, after Search, and with larger text`() {
        stage.library()
        try {
            for (text in listOf(1f, 1.3f)) for (size in Size.entries) {
                org.robolectric.RuntimeEnvironment.setFontScale(text); val how = "$size, text x$text"
                for (page in listOf("home", "history", "settings", "emu|retroarch", "emu|pokedaisy", io.github.anakin06labs.pixelrelay.app.gamePage("gba/Game.gba", "retroarch"), "link|retroarch", "browse|melonds", "about")) {
                    stage.open(page, size); stage.settle(800); val first = sound("$how, $page"); if (first.size < 2) wrong += "$how, $page: no bar was found: $first"
                    if (page == "home" || page.startsWith("emu")) {
                        stage.press(Key.SELECT); stage.settle(500); sound("$how, $page, the other view"); stage.press(Key.SELECT); stage.settle(500); sound("$how, $page, the view again", first)
                        stage.press(Key.Y); stage.settle(500); sound("$how, $page, Search"); stage.press(Key.B); stage.settle(500); sound("$how, $page, Search closed", first)
                        // Where A opened another page, back from it.
                        stage.press(Key.A); stage.settle(800); if (bar() != first) { stage.press(Key.B); stage.settle(800) }; sound("$how, $page, come back to", first)
                    }
                }
                if (text > 1f) stage.picture("larger-text")
            }
        } finally { org.robolectric.RuntimeEnvironment.setFontScale(1f) }
        assertTrue(looked > 60, "only $looked looks"); assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    @Test
    fun `however far a list is scrolled nothing of it is drawn over the bar or above where it begins`() {
        stage.library(); repeat(30) { stage.engine.activity.add("RetroArch is off.", stage.engine.about(null, "retroarch")); stage.engine.activity.add("RetroArch is on.", stage.engine.about(null, "retroarch")) }
        for (size in Size.entries) for ((page, list) in listOf("emu|retroarch" to true, "emu|retroarch" to false, "history" to false)) {
            stage.engine.store.setFlag("emu:list", list); stage.open(page, size); if (page.startsWith("emu")) stage.press(Key.RB); stage.settle(800)
            // The strip the bar stands in, without Disko, who moves.
            val foot = bar().values.maxOf { it.bottom }.toInt(); val from = bar().getValue("Disko").right.toInt() + 4
            fun strip() = stage.drawn().let { shot -> IntArray((shot.width - from) * foot).also { shot.getPixels(it, 0, shot.width - from, from, 0, shot.width - from, foot) } }
            val before = strip(); stage.press(Key.DOWN, 9); stage.settle(1_200); val after = strip(); looked++
            assertTrue(stage.highlighted()?.scroll != null, "$page: down leads nowhere")
            val other = before.indices.count { before[it] != after[it] }; if (other > 0) wrong += "$size, $page, ${if (list) "list" else "grid"}: $other points of the bar's strip changed"
            stage.picture("scrolled-under-the-bar")
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    @Test fun `on every page of the nearly square screen the highlight never goes into the header`() = walk(Size.NOVA)

    @Test fun `on every page of the wide screen the highlight never goes into the header`() = walk(Size.DUO)
}
