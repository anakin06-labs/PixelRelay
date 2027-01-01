package io.github.anakin06labs.pixelrelay.app.screens

import io.github.anakin06labs.pixelrelay.app.Alone
import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import io.github.anakin06labs.pixelrelay.app.FakeServer
import io.github.anakin06labs.pixelrelay.app.MainActivity
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The buttons that have a control of their own (PR-SCREEN-7.2), when the app was opened again over itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShoulderButtonsTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)

    @After
    fun close() = stage.close()

    @Test
    fun `opened again while its last screen is still being put away, the app answers to LB and RB`() {
        stage.setUp()
        val old = Robolectric.buildActivity(MainActivity::class.java, Intent(RuntimeEnvironment.getApplication(), MainActivity::class.java)).setup()
        // A launcher that starts the app afresh: Android builds the new screen first, and only then takes the old one down.
        stage.open("home")
        old.pause().stop().destroy()
        stage.settle()
        stage.press(Key.RB)
        assertEquals(true, stage.thing("Activity").selected, "RB did nothing")
        stage.press(Key.LB)
        assertEquals(true, stage.thing("Home").selected, "LB did nothing")
    }

    private fun tabsStay(size: Size) {
        stage.setUp(); stage.open("home", size)
        fun tabs() = listOf("Home", "Activity", "Settings").map { stage.thing(it).bounds }
        val home = tabs(); val middle = (home.first().left + home.last().right) / 2; val screen = size.widthDp.toFloat()
        assertTrue(kotlin.math.abs(middle - screen) <= 2f, "the tabs are in the middle of $middle, the screen's is $screen")
        for (section in listOf("Activity", "Settings")) {
            stage.press(Key.RB)
            assertEquals(true, stage.thing(section).selected); assertEquals(home, tabs(), "the tabs moved on $section")
        }
    }

    @Test fun `the three tabs stand in the middle of the nearly square screen, in one place on Home, Activity and Settings`() = tabsStay(Size.NOVA)

    @Test fun `the three tabs stand in the middle of the wide screen, in one place on Home, Activity and Settings`() = tabsStay(Size.DUO)

    /** RetroArch's page with many games, as a grid or as a list. */
    private fun emulator(size: Size, list: Boolean) {
        stage.setUp()
        for (at in 0 until 52) {
            val name = "${'A' + at / 2} Game $at"
            stage.server.games += FakeServer.Game(100L + at, "gba", name)
            if (at % 4 != 0) File(stage.games, "gba/$name.gba").writeBytes(ByteArray(64) { (at * 7 + it).toByte() })
        }
        stage.engine.library.refreshNow()
        stage.engine.store.setFlag("emu:list", list)
        stage.open("emu|retroarch", size)
        stage.press(Key.LB, 2)
    }

    private fun tab() = stage.things().single { it.selected == true && it.name in setOf("Played", "On device", "On server") }.name
    private fun barEnd() = stage.things().first { it.name.startsWith("Back") || it.name == "Home" }.bounds.bottom
    private fun inPage(where: String) {
        val at = assertNotNull(stage.highlighted(), "$where: nothing is highlighted\n" + stage.describe())
        assertTrue(at.bounds.top >= barEnd(), "$where: the highlight is in the bar, on '${at.name}'")
    }

    @Test
    fun `inside an emulator RB and LB go one tab at each press, also pressed faster than the page is drawn, and with the highlight on a letter`() {
        for (size in Size.entries) {
            emulator(size, list = false)
            assertEquals("Played", tab())
            // Two presses before the page is drawn again.
            stage.send(Key.RB); stage.send(Key.RB); stage.settle()
            assertEquals("On server", tab(), "$size: RB twice, quickly")
            stage.send(Key.LB); stage.send(Key.LB); stage.settle()
            assertEquals("Played", tab(), "$size: LB twice, quickly")
            stage.press(Key.RB)
            // Onto the letters at the right edge, then to the tab beside and back.
            for (n in 1..6) if (stage.highlighted()?.name?.startsWith("Letter") != true) stage.press(Key.RIGHT)
            assertTrue(stage.highlighted()!!.name.startsWith("Letter"), "right did not lead to the letters")
            stage.press(Key.RB); assertEquals("On server", tab(), "$size: RB from a letter"); inPage("$size: RB from a letter")
            for (n in 1..6) if (stage.highlighted()?.name?.startsWith("Letter") != true) stage.press(Key.RIGHT)
            stage.press(Key.LB, 2); assertEquals("Played", tab(), "$size: LB twice from a letter"); inPage("$size: LB from a letter")
            stage.close()
        }
    }

    @Test
    fun `in the list view the details are those of the game the highlight rests on, and right goes into no other game's`() {
        emulator(Size.DUO, list = true); stage.press(Key.RB)
        fun details() = stage.words().filter { it.bounds.left > stage.screen.width * 0.36f && it.bounds.top > barEnd() }.joinToString("|") { it.text }
        fun game() = stage.highlighted()!!.name.substringBefore(":")
        stage.press(Key.DOWN, 2); val here = game()
        assertTrue(here in details(), "the details are not those of $here: ${details()}")
        // Passed over quickly, the games between are not read; right straight after belongs to the game it stands on.
        for (n in 1..4) { stage.send(Key.DOWN); stage.step(32) }
        val there = game(); assertTrue(there != here)
        stage.send(Key.RIGHT)
        // In no picture on the way does it stand in the details of another game, where "Delete" is.
        repeat(25) {
            stage.step(16)
            if (stage.highlighted().let { it != null && it.bounds.left > stage.screen.width * 0.36f }) assertTrue(there in details(), "the highlight is in the details of another game: ${details()}")
        }
        stage.settle()
        assertTrue(there in details() && here !in details(), "right after $there led into: ${details()}")
        assertTrue(stage.highlighted()!!.bounds.left > stage.screen.width * 0.36f, "the highlight did not go into the details: ${stage.highlighted()}")
    }

    @Test
    fun `on every page the highlight has a place as the page opens, and the D-pad never takes it into the bar`() {
        for (page in listOf("home", "history", "settings", "emu|retroarch", "link|retroarch", "about", "developer")) {
            stage.setUp(); stage.open(page)
            // What a page lists is read on another thread.
            runCatching { stage.until("the highlight has a place", 10) { stage.settle(100); stage.highlighted() != null } }
            inPage(page)
            for (key in listOf(Key.UP, Key.UP, Key.LEFT, Key.UP, Key.RIGHT, Key.RIGHT, Key.UP, Key.UP)) { stage.press(key); inPage("$page, $key") }
            stage.close()
        }
    }

    @Test
    fun `nothing that scrolls is seen behind the bar, in the grid and in the list`() {
        for (size in Size.entries) for (list in listOf(false, true)) {
            emulator(size, list); stage.press(Key.RB)
            for (n in 1..12) {
                stage.press(Key.DOWN)
                val end = barEnd()
                for (thing in stage.things()) if (thing.scroll != null && !thing.seen.isEmpty) assertTrue(thing.seen.top >= end, "$size, list $list, $n down: $thing is seen behind the bar, which ends at $end")
                val at = assertNotNull(stage.highlighted()); assertTrue(at.seen.height >= at.bounds.height - 1, "$size, list $list, $n down: the highlight stands on a card that is cut")
            }
            stage.close()
        }
    }
}
