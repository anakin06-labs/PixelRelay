package io.github.anakin06labs.pixelrelay.app.screens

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

    @Test fun `on every page of the nearly square screen the highlight never goes into the header`() = walk(Size.NOVA)

    @Test fun `on every page of the wide screen the highlight never goes into the header`() = walk(Size.DUO)
}
