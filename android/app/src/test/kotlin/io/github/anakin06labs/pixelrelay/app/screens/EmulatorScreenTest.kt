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

/**
 * An emulator's page, as a player uses it: to find a game among many, to open it, to download from the server and to make
 * room. Every step is a press of a controller's button or a tap of a finger on the real page.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EmulatorScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)

    @After fun close() = stage.close()

    private fun on(): String = stage.highlighted()?.name ?: "(nothing)"
    private fun none(wrong: List<String>) = assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    private fun tab(): String = listOf("Played", "On device", "On server").single { stage.thing(it).selected == true }
    /** The names of the games on the page now, in their order. */
    private fun games(): List<String> = stage.things().filter { it.pressable && it.within.isEmpty() && (": " in it.name) && it.scroll != null }.map { it.name.substringBefore(":") }
    private fun atHome(where: String): List<String> = listOfNotNull(stage.lost()?.let { "$where: $it" })

    @Test
    fun `down a long list the highlight keeps its column and every game on the handheld is reached, always whole on the screen, one missing on the server is passed over, and up leads back to the bar`() {
        val wrong = linkedSetOf<String>(); val stood = linkedSetOf<String>()
        stage.library(); stage.engine.store.setFlag("emu:list", false)
        for (column in 0 until 4) {
            stage.open("emu|retroarch"); if (tab() != "On device") stage.press(Key.RB)
            assertEquals("On device", tab())
            stage.press(Key.RIGHT, column)
            var most = 14
            while (most-- > 0) {
                val from = stage.highlighted()!!
                stood += from.name.substringBefore(":"); wrong += atHome("column ${column + 1}")
                stage.press(Key.DOWN)
                val to = stage.highlighted() ?: break
                if (to.name == from.name) break
                // Another column only where this one holds no game that can be stood on.
                val below = stage.things().firstOrNull { it.pressable && it.scroll != null && ": " in it.name && it.id != to.id && kotlin.math.abs(it.bounds.left - from.bounds.left) < 4 && kotlin.math.abs(it.bounds.top - to.bounds.top) < 4 }
                if (kotlin.math.abs(to.bounds.left - from.bounds.left) > 4 && below != null) wrong += "down from '${from.name.substringBefore(":")}' leads to '${to.name.substringBefore(":")}', and '${below.name.substringBefore(":")}' is under it"
            }
            if (column == 3) {
                stage.picture("foot-of-the-list")
                most = 14; while (stage.highlighted()?.scroll != null && most-- > 0) { stage.press(Key.UP); wrong += atHome("on the way up") }
                if (stage.highlighted()?.scroll != null) wrong += "up never led to the bar: '${on()}'"
                stage.press(Key.DOWN)
                if (stage.highlighted()?.scroll == null) wrong += "down from the bar led to '${on()}'"
            }
        }
        (Stage.HERE + listOf("Game", "Other", "Third")).filter { it !in stood }.let { if (it.isNotEmpty()) wrong += "never reached by going down from any column: " + it }
        if (Stage.MISSING in stood) wrong += "the highlight stood on the game missing on the server"
        none(wrong.toList())
    }

    @Test
    fun `a game deep in the list is opened by A and by a tap, and B comes back to that game where it stood`() {
        stage.library(); stage.open("emu|retroarch"); stage.press(Key.RB)
        val wrong = mutableListOf<String>()
        for (view in listOf("grid", "list")) {
            stage.press(Key.DOWN, 5)
            val before = stage.highlighted()!!
            if (view == "grid") {
                stage.press(Key.A)
                assertTrue(stage.has("Delete") && !stage.has("Played"), "A on '${before.name}' did not open its page:\n" + stage.describe())
                assertTrue(stage.words().any { it.text == before.name.substringBefore(":") }, "the page opened is not of '${before.name}'")
                stage.press(Key.B)
                val after = stage.highlighted()
                if (after?.name != before.name) wrong += "$view: back from '${before.name}' the highlight is on '${on()}'"
                else if (kotlin.math.abs(after.bounds.top - before.bounds.top) > 4) wrong += "$view: the list moved while the game's page was open: ${before.bounds.top} and ${after.bounds.top}"
                // The same by a finger.
                stage.tap(stage.highlighted()!!)
                if (!stage.has("Delete")) wrong += "$view: a tap did not open the game"
                stage.tap("Back"); stage.press(Key.DOWN)
                wrong += atHome("$view: the first press after a finger's Back")
                stage.press(Key.SELECT)
            } else {
                // In the list the right side is the game's: right goes to it, left comes back.
                val name = before.name.substringBefore(":")
                if (stage.words().count { it.text == name } < 2) wrong += "the details beside the list are not those of '$name'"
                stage.press(Key.RIGHT)
                if (on() != "Delete") wrong += "right from '$name' leads to '${on()}'"
                stage.press(Key.LEFT)
                if (on() != before.name) wrong += "left from the details leads to '${on()}', not back to '${before.name}'"
                stage.press(Key.A)
                if (on() != "Delete") wrong += "A on '$name' in the list leads to '${on()}'"
                stage.press(Key.LEFT); stage.press(Key.DOWN)
                val next = on().substringBefore(":")
                if (next == name || stage.words().count { it.text == next } < 2) wrong += "the details did not follow the highlight to '$next'"
                wrong += atHome("list")
            }
        }
        none(wrong)
    }

    @Test
    fun `LB and RB lead through Played, On device and On server, each lists its own games, and the highlight is on a game each time`() {
        stage.library(); stage.open("emu|retroarch")
        val wrong = mutableListOf<String>()
        assertEquals("Played", tab()); assertEquals(listOf("Game", "Third", "Other"), games(), "the game played last stands first")
        wrong += atHome("Played")
        stage.press(Key.LB); assertEquals("Played", tab(), "LB on the first tab left it")
        stage.press(Key.RB); assertEquals("On device", tab()); wrong += atHome("On device")
        if (!on().startsWith("Amber Road")) wrong += "On device opens with the highlight on '${on()}'"
        if (Stage.THERE.any { stage.begins("$it: ") != null }) wrong += "a game that is only on the server is listed as on the device"
        stage.press(Key.RB); assertEquals("On server", tab()); wrong += atHome("On server")
        assertEquals(Stage.THERE, games())
        stage.press(Key.RB); assertEquals("On server", tab(), "RB on the last tab left it")
        // The same by a finger, and then the controller again.
        stage.tap("Played"); assertEquals("Played", tab())
        stage.press(Key.DOWN); wrong += atHome("the first press after a tap on a tab")
        assertEquals("Played", tab(), "the first press after a tap on a tab left it")
        none(wrong)
    }

    @Test
    fun `Sort turns the order round, a letter brings its games, and the view chosen here is the view of the next emulator`() {
        stage.library(); stage.open("emu|retroarch")
        val wrong = mutableListOf<String>()
        stage.press(Key.UP); var most = 6; while (on() != "Sort" && most-- > 0) stage.press(Key.RIGHT)
        assertEquals("Sort", on(), "Sort is not reached with the d-pad"); stage.press(Key.A)
        if (games() != listOf("Game", "Other", "Third")) wrong += "Sort on Played gives " + games()
        stage.press(Key.RB); wrong += atHome("On device after Sort")
        // The index at the right edge is reached with right, and leads to its letter's first game.
        most = 6; while (on().contains(": ") && most-- > 0) stage.press(Key.RIGHT)
        if (!on().startsWith("Letter ")) wrong += "right from the last game of a row leads to '${on()}', not to the letters"
        most = 30; while (on() != "Letter S" && most-- > 0) stage.press(Key.DOWN)
        stage.press(Key.A)
        if (!on().startsWith("Silver Compass")) wrong += "the letter S leads to '${on()}'"
        wrong += atHome("after a letter")
        val silver = stage.begins("Silver Compass: ")
        if (silver == null || silver.seen.height < silver.bounds.height - 2) wrong += "the letter S did not bring 'Silver Compass' whole onto the screen"
        stage.picture("after-letter-S")
        stage.press(Key.SELECT)
        if (stage.begins("Letter ") != null) wrong += "the list view shows the letters of the grid"
        stage.press(Key.B)
        assertTrue(stage.has("Home"), "B did not lead to Home")
        stage.open("emu|pokedaisy"); stage.press(Key.RB); stage.press(Key.RIGHT)
        if (on() != "Delete" && !on().startsWith("Also saved")) wrong += "the next emulator opened in another view than the one chosen: right leads to '${on()}'"
        none(wrong)
    }

    @Test
    fun `games ticked under On server are downloaded with X from anywhere on the page, leave that tab, and stand under On device`() {
        stage.library(); stage.open("emu|retroarch"); stage.press(Key.RB, 2)
        val wrong = mutableListOf<String>()
        stage.press(Key.A); stage.press(Key.RIGHT); stage.press(Key.RIGHT); stage.press(Key.A)
        // One ticked by mistake is taken back.
        stage.press(Key.RIGHT); stage.press(Key.A); stage.press(Key.A)
        val card = assertNotNull(stage.card(), "no bottom card for ticked games")
        assertTrue("2 games chosen" in card.name && stage.inside(card).any { it.name == "Download" }, card.name)
        stage.picture("two-ticked")
        wrong += atHome("with two games ticked")
        stage.press(Key.X)
        stage.until("both games are on the handheld") { File(stage.games, "gba/Alpine Dash.gba").isFile && File(stage.games, "gba/Glass Tower.gba").isFile }
        stage.until("they are no longer on their way") { stage.engine.library.flow.value.transfers.all { it.done } && !stage.engine.library.flow.value.loading }
        stage.settle(4_000)
        if (games() != listOf("Desert Bloom", "Midnight Ferry", "Sunken City", "Wild Orchard")) wrong += "On server lists " + games()
        if (File(stage.games, "gba/Desert Bloom.gba").exists()) wrong += "a game whose tick was taken back was downloaded"
        wrong += atHome("after the games went")
        stage.press(Key.LB)
        if (stage.begins("Alpine Dash: ") == null) wrong += "a downloaded game is not under On device"
        assertEquals(3_000, File(stage.games, "gba/Alpine Dash.gba").length())
        none(wrong)
    }

    @Test
    fun `Search on an emulator's page finds games of all its tabs, a result acts as on its tab, and B leads back to the results and then to the tab`() {
        stage.library(); stage.open("emu|retroarch"); stage.press(Key.RB)
        val wrong = mutableListOf<String>()
        stage.press(Key.Y); stage.type("a")
        val found = games()
        if (found.firstOrNull() != "Game") wrong += "played games are not first: " + found
        stage.type("tower")
        if (games() != listOf("Quarry Town", "Glass Tower").filter { "tower" in it.lowercase() }) wrong += "'tower' finds " + games()
        stage.type("harbor")
        if (games().toSet() != setOf("Harbor Lights", "Moonlit Harbor")) wrong += "'harbor' finds " + games()
        stage.toResults { "Harbor" in it }?.let { wrong += it }
        val byKeys = "Harbor" in on()
        val result = if (on().contains("Harbor")) on() else stage.begins("Harbor Lights: ")!!.name
        if (byKeys) stage.press(Key.A) else stage.tap(stage.begins(result)!!)
        if (!stage.has("Delete")) wrong += "A on a result did not open its page"
        stage.press(Key.B)
        if (games().toSet() != setOf("Harbor Lights", "Moonlit Harbor")) wrong += "B did not lead back to the results: " + games()
        if (byKeys && on() != result) wrong += "back at the results the highlight is on '${on()}', not on '$result'"
        stage.press(Key.B)
        assertEquals("On device", tab(), "Search was not closed to the tab it was opened from")
        stage.press(Key.DOWN); wrong += atHome("with Search closed, after down")
        stage.press(Key.B)
        assertTrue(stage.has("Home"))
        none(wrong)
    }

    @Test
    fun `with the server away the emulator's page still lists what the server had, and says that it is away`() {
        stage.library(); stage.server.down = true
        stage.engine.sync(); stage.until("the server is known to be away") { !stage.engine.snapshot.value.running }
        stage.open("emu|retroarch"); stage.settle(2_000)
        assertTrue("Server not reached" in stage.card()?.name.orEmpty(), "the card is '" + stage.card()?.name + "'")
        assertEquals(listOf("Game", "Third", "Other"), games())
        stage.press(Key.RB, 2)
        assertEquals(Stage.THERE, games(), "On server while the server is away")
        assertFalse(stage.has("No games found"))
    }

    @Test
    fun `on both screens an emulator's page has no word cut and nothing out of reach, in the grid, the list, On server and Search, with the bottom card up`() {
        val wrong = mutableListOf<String>()
        stage.library()
        for (size in Size.entries) {
            stage.engine.store.setFlag("emu:list", false)
            stage.open("emu|retroarch", size); stage.press(Key.LB, 2); stage.press(Key.RB)
            fun look(what: String) { stage.picture(what); wrong += LayoutChecks.laidOut(stage, mayBeCut = { it.text.length == 1 }).map { "$size, $what: $it" } }
            look("on-device")
            stage.press(Key.DOWN, 7); look("on-device-long-name")
            stage.press(Key.RB); stage.press(Key.A); assertNotNull(stage.card()); look("on-server-ticked")
            stage.press(Key.DOWN); look("on-server-foot"); stage.press(Key.UP)
            stage.press(Key.SELECT); look("on-server-list")
            stage.press(Key.LB); look("list")
            stage.press(Key.RIGHT); look("list-details")
            stage.press(Key.Y); stage.type("the"); stage.picture("search")
            // Where the highlight is while words are typed is looked at by the test of Search.
            wrong += LayoutChecks.laidOut(stage, highlights = stage.things().count { it.highlighted }).map { "$size, search: $it" }
            stage.press(Key.B); stage.press(Key.RB, 2); stage.press(Key.SELECT); stage.press(Key.A)
        }
        none(wrong)
    }
}
