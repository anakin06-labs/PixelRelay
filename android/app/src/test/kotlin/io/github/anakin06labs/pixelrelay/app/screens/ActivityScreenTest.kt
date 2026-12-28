package io.github.anakin06labs.pixelrelay.app.screens

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import io.github.anakin06labs.pixelrelay.app.*
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Activity, as a player uses it: to see what was synced and what went wrong, and to get from there to the game or the emulator. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ActivityScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)

    @After fun close() = stage.close()

    private fun on(): String = stage.highlighted()?.name ?: "(nothing)"
    private fun none(wrong: List<String>) = assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    private val choices = listOf("All", "Saves", "Games", "Problems")
    private fun chosen(): String = choices.single { stage.thing(it).selected == true }
    /** The rows of the record that are on the page: what lies in the list and names more than a day. */
    private fun rows(): List<Thing> = stage.things().filter { it.scroll != null && it.name.count { one -> one == ',' } >= 2 && ("AM" in it.name || "PM" in it.name) }
    private fun row(what: String): Thing = rows().firstOrNull { what in it.name } ?: error("no row '$what':\n" + stage.describe())

    /** What a few days of use leave in the record, beside what the scene itself did. */
    private fun record() {
        stage.library()
        stage.engine.activity.add("Could not download Desert Bloom: Not enough room")
        stage.engine.activity.add("Offline. Will sync later.")
        stage.engine.activity.add("Long Gone: game downloaded (8 MB · ROMs/gba).")
        stage.engine.activity.add("PPSSPP is off."); stage.engine.activity.add("PPSSPP is on.")
        stage.engine.activity.add("Amber Road: game downloaded (8 MB · ROMs/gba).")
    }

    @Test
    fun `each choice shows its own rows, by A and by a tap, and is still chosen when the player comes back from another tab`() {
        record(); stage.open("history")
        val wrong = mutableListOf<String>()
        assertEquals("All", chosen()); assertTrue(rows().isNotEmpty(), stage.describe())
        fun look(choice: String, words: Set<String>) {
            if (chosen() != choice) wrong += "'$choice' was pressed and '${chosen()}' is chosen"
            val other = rows().filter { one -> words.none { it in one.name } }
            if (rows().isEmpty() || other.isNotEmpty()) wrong += "$choice shows " + rows().map { it.name }
            stage.lost()?.let { wrong += "$choice: $it" }
        }
        // Up from the first row to the choices, and along them.
        repeat(3) { if (on() !in choices) stage.press(Key.UP) }
        if (on() !in choices) wrong += "up from the rows leads to '${on()}', never to the choices"
        var most = 4; while (on() != "Saves" && most-- > 0) stage.press(if (choices.indexOf(on()) < 1) Key.RIGHT else Key.LEFT)
        stage.press(Key.A); look("Saves", setOf("Uploaded", "Downloaded", "Restored"))
        stage.tap("Games"); stage.press(Key.RB); stage.press(Key.LB)
        if (chosen() != "Games") wrong += "after another tab '${chosen()}' is chosen"
        stage.tap("Games"); if (rows().any { "ownloaded" !in it.name }) wrong += "Games shows " + rows().map { it.name }
        stage.tap("Problems")
        if (rows().size != 2 || rows().none { "Not enough room" in it.name } || rows().none { "Not synced" in it.name }) wrong += "Problems shows " + rows().map { it.name }
        none(wrong)
    }

    @Test
    fun `a row leads to its game or its emulator and B back to that row, and one that leads nowhere says nothing can be pressed`() {
        record(); stage.open("history")
        val wrong = mutableListOf<String>()
        fun to(what: String): String { var most = 12; while (what !in on() && most-- > 0) stage.press(Key.DOWN); assertTrue(what in on(), "down never led to '$what':\n" + stage.describe()); return on() }
        val game = to("Amber Road"); stage.press(Key.A)
        if (!stage.has("Delete") || stage.words().none { it.text == "Amber Road" }) wrong += "the row of Amber Road opened:\n" + stage.describe()
        stage.press(Key.B); if (on() != game) wrong += "B from the game's page leads to '${on()}'"
        val emulator = to("PPSSPP"); stage.press(Key.A)
        if (!stage.has("Played")) wrong += "the row of PPSSPP opened:\n" + stage.describe()
        stage.press(Key.B); if (on() != emulator) wrong += "B from the emulator's page leads to '${on()}'"
        // A game that is no longer here, and the server: nothing opens, and nothing says that something would.
        for (what in listOf("Long Gone", "Server")) {
            val row = to(what); stage.press(Key.A)
            if (on() != row) wrong += "A on '$row' leads to '${on()}'"
            if (row(what).pressable) wrong += "'${row(what).name}' is given as something that can be pressed, and a press does nothing"
        }
        none(wrong)
    }

    @Test
    fun `on both screens a long record is walked to its last row and back to the choices, with no word cut and the bottom card up`() {
        val wrong = mutableListOf<String>()
        record(); val at = listOf("The Extraordinary Adventures of Captain Bartholomew") + Stage.HERE.take(10)
        for (title in at) stage.engine.activity.add("$title: game downloaded (8 MB · ROMs/gba).")
        stage.engine.library.useFolder(null)
        for (size in Size.entries) {
            stage.open("history", size); stage.settle(1_500)
            assertNotNull(stage.card(), "no bottom card without a games folder")
            fun look(what: String) { stage.picture(what); wrong += LayoutChecks.laidOut(stage).map { "$size, $what: $it" } }
            look("top")
            var last = ""; var most = 60
            while (on() != last && most-- > 0) { last = on(); stage.press(Key.DOWN); stage.lost()?.let { wrong += "$size: $it" } }
            look("foot")
            most = 60; while (on() !in choices && most-- > 0) stage.press(Key.UP)
            // They may be passed by on the way up, as long as the d-pad leads to them from there.
            for (way in listOf(Key.LEFT, Key.RIGHT)) { most = 6; while (on() !in choices && most-- > 0) stage.press(way) }
            if (on() !in choices) wrong += "$size: up never led back to the choices, but to '${on()}'"
        }
        none(wrong)
    }
}
