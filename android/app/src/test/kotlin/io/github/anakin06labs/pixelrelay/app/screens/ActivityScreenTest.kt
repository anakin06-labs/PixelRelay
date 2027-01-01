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
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)

    @After fun close() = stage.close()

    private fun on(): String = stage.highlighted()?.name ?: "(nothing)"
    private fun none(wrong: List<String>) = assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    private val choices = listOf("All", "Saves", "Games")
    /** What the button in the bar says: the choice that is on, "All" when it says "Filter". */
    private fun chosen(): String = stage.things().single { it.name == "Filter" || it.name.startsWith("Filter: ") }.name.substringAfter("Filter: ").let { if (it == "Filter") "All" else it }
    private fun open(): Boolean = stage.things().any { it.name == "All" }
    /** Picks a choice as a player with the controller does. */
    private fun choose(what: String) { stage.press(Key.Y); var most = 6; while (on() != what && most-- > 0) stage.press(if (choices.indexOf(on()) < choices.indexOf(what)) Key.DOWN else Key.UP); stage.press(Key.A) }
    /** The rows of the record that are on the page: what lies in the list and names more than a day. */
    private fun rows(): List<Thing> = stage.things().filter { it.scroll != null && it.name.count { one -> one == ',' } >= 2 && ("AM" in it.name || "PM" in it.name) }
    private fun row(what: String): Thing = rows().firstOrNull { what in it.name } ?: error("no row '$what':\n" + stage.describe())

    /** What a few days of use leave in the record, beside what the scene itself did. */
    private fun record() {
        stage.library()
        stage.engine.activity.add("Could not download Desert Bloom: Not enough storage", of("Desert Bloom"))
        stage.engine.activity.add("Offline. Will sync later.")
        stage.engine.activity.add("Long Gone: game downloaded (8 MB · ROMs/gba).", stage.engine.about(999, Engine.RETROARCH))
        stage.engine.activity.add("PPSSPP is off.", stage.engine.about(null, "ppsspp")); stage.engine.activity.add("PPSSPP is on.", stage.engine.about(null, "ppsspp"))
        stage.engine.activity.add("Amber Road: game downloaded (8 MB · ROMs/gba).", of("Amber Road"))
    }

    /** What a row about a game says it is about: the server's number of the game. */
    private fun of(title: String): String = stage.engine.about(stage.server.games.first { it.name == title }.id)

    @Test
    fun `a row that arrives leaves the highlight on the row it stands on, on the first and further down, also when it is the same thing once more`() {
        record(); val wrong = mutableListOf<String>()
        for (down in listOf(0, 3, 7)) for (more in listOf("Harbor Lights", "Amber Road")) {
            stage.engine.activity.add("Harbor Lights: game downloaded (8 MB · ROMs/gba).", of("Harbor Lights")); stage.engine.activity.add("Amber Road: game downloaded (8 MB · ROMs/gba).", of("Amber Road"))
            stage.open("history"); stage.press(Key.DOWN, down); val was = on(); val name = was.substringBefore(","); val at = rows().indexOfFirst { it.name == was }; assertTrue(at >= 0, was)
            stage.engine.activity.add("$more: game downloaded (8 MB · ROMs/gba).", of(more)); stage.until("the row is there") { stage.settle(1_000); rows().firstOrNull()?.name?.startsWith(more) == true || stage.begins(more) != null }
            stage.settle(5_000); if (on().substringBefore(",") != name || (down > 0 && on() != was)) wrong += "$down down, $more arrives: from '$was' to '${on()}'"
            stage.lost()?.let { wrong += "$down down, $more arrives: $it" }
        }
        none(wrong)
    }

    @Test
    fun `the filter shows each choice's own rows, by the controller and by a tap, and is kept when the player comes back from another tab`() {
        record(); stage.open("history")
        val wrong = mutableListOf<String>()
        assertEquals("All", chosen()); assertTrue(rows().isNotEmpty(), stage.describe())
        fun look(choice: String, words: Set<String>) {
            if (chosen() != choice) wrong += "'$choice' was picked and '${chosen()}' is on"
            if (open()) wrong += "$choice: the menu is still open"
            val other = rows().filter { one -> words.none { it in one.name } }
            if (rows().isEmpty() || other.isNotEmpty()) wrong += "$choice shows " + rows().map { it.name }
            if (rows().firstOrNull()?.name != on()) wrong += "$choice: the highlight is on '${on()}', not on the first row"
        }
        choose("Saves"); look("Saves", setOf("Uploaded", "Downloaded", "Restored", "Not synced"))
        if (rows().none { "Not synced" in it.name }) wrong += "Saves leaves out that they could not be synced"
        choose("Games"); look("Games", setOf("ownloaded"))
        if (rows().none { "Not enough storage" in it.name }) wrong += "Games leaves out the download that failed"
        stage.press(Key.RB); stage.press(Key.LB); if (chosen() != "Games") wrong += "after another tab '${chosen()}' is on"
        stage.tap("Filter: Games"); stage.tap("Saves")
        if (chosen() != "Saves" || rows().isEmpty() || rows().any { "Game downloaded" in it.name }) wrong += "a tap on Saves shows " + rows().map { it.name }
        none(wrong)
    }

    @Test
    fun `with the filter's menu open the highlight is in it at once and never leaves it, and B leads back to the row it came from`() {
        record(); val wrong = mutableListOf<String>()
        for (size in Size.entries) {
            stage.open("history", size); stage.press(Key.DOWN, 2); val row = on(); val all = rows().map { it.name }
            stage.press(Key.Y); stage.picture("filter-open")
            if (on() != "All") wrong += "$size: the menu opens with the highlight on '${on()}'"
            // The menu lies over the rows, as a menu does; anything else has to be as on every page.
            wrong += LayoutChecks.laidOut(stage).filter { fault -> "overlap" !in fault || (choices + "Close").none { "'$it'" in fault } }.map { "$size, menu: $it" }
            for ((key, to) in listOf(Key.UP to "All", Key.LEFT to "All", Key.DOWN to "Saves", Key.RIGHT to "Saves", Key.DOWN to "Games", Key.DOWN to "Games")) {
                stage.press(key); if (on() != to) wrong += "$size: $key leads to '${on()}', not to '$to'"
            }
            stage.press(Key.B)
            if (open() || chosen() != "All" || rows().map { it.name } != all) wrong += "$size: B did not close the menu, or changed something"
            if (on() != row) wrong += "$size: B leads to '${on()}', not back to '$row'"
            stage.press(Key.Y); stage.press(Key.Y); if (open() || on() != row) wrong += "$size: Y again does not close the menu, or leaves the highlight on '${on()}'"
            choose("Games"); stage.picture("filter-on"); wrong += LayoutChecks.laidOut(stage).map { "$size, Games on: $it" }; choose("All")
            // The d-pad never leads into the bar.
            stage.press(Key.UP, 4); if (rows().none { it.name == on() }) wrong += "$size: up from the first row leads to '${on()}'"
            stage.press(Key.DOWN); if (rows().none { it.name == on() }) wrong += "$size: down leads to '${on()}'"
        }
        none(wrong)
    }

    @Test
    fun `every kind of row leads to its game, its emulator or the server, and B back to that row`() {
        record(); stage.open("history")
        val wrong = mutableListOf<String>()
        fun to(what: String): String { var most = 12; while (what !in on() && most-- > 0) stage.press(Key.DOWN); assertTrue(what in on(), "down never led to '$what':\n" + stage.describe()); return on() }
        val game = to("Amber Road"); stage.press(Key.A)
        if (!stage.has("Delete") || stage.words().none { it.text == "Amber Road" }) wrong += "the row of Amber Road opened:\n" + stage.describe()
        stage.press(Key.B); if (on() != game) wrong += "B from the game's page leads to '${on()}'"
        val emulator = to("PPSSPP"); stage.press(Key.A)
        if (!stage.has("Played")) wrong += "the row of PPSSPP opened:\n" + stage.describe()
        stage.press(Key.B); if (on() != emulator) wrong += "B from the emulator's page leads to '${on()}'"
        // A game that is not here: its emulator, at the games on the server.
        val gone = to("Long Gone"); stage.press(Key.A)
        if (stage.things().none { it.name == "On server" && it.selected == true }) wrong += "the row of Long Gone opened:\n" + stage.describe()
        stage.press(Key.B); if (on() != gone) wrong += "B from there leads to '${on()}'"
        // The server: its part of Settings.
        val server = to("Server"); stage.press(Key.A); if (stage.begins("Address") == null) wrong += "the row of the server opened:\n" + stage.describe()
        // It leads back to Activity, so Back does not say "Settings".
        if (stage.begins("Back")?.words != "B") wrong += "from Activity Back in the server's part says '${stage.begins("Back")?.words}'"
        stage.press(Key.B); if (on() != server) wrong += "B from the server's page leads to '${on()}', not to '$server':\n" + rows().joinToString("\n") { it.name + " " + it.highlighted }
        // A save opens its game in the emulator it was played in, also where another emulator has saved the same game.
        for ((what, other) in listOf("Game, " to "PokeDaisy")) {
            val row = to(what); stage.press(Key.A); if (!stage.has("Also in $other")) wrong += "'$row' opened:\n" + stage.describe(); stage.press(Key.B); if (on() != row) wrong += "B from '$row' leads to '${on()}'"
        }
        none(wrong)
    }

    @Test
    fun `a row of Activity is told as pressable only where a press does something`() {
        record(); stage.engine.activity.add("Nowhere at all: game downloaded (8 MB · ROMs/gba).", stage.engine.about(998)); stage.open("history"); val wrong = mutableListOf<String>(); var looked = 0; var most = 14
        while (most-- > 0) {
            val row = stage.highlighted() ?: break; val before = stage.describe(); stage.press(Key.A); stage.settle(500); val did = stage.describe() != before; looked++
            if (did != row.pressable) wrong += "'${row.name}' is told as " + (if (row.pressable) "pressable, and a press does nothing" else "not pressable, and a press does something")
            if (did && stage.things().none { it.name == row.name }) { stage.press(Key.B); stage.settle(500) }
            val was = on(); stage.press(Key.DOWN); if (on() == was) break
        }
        assertTrue(looked > 4, "only $looked rows"); none(wrong)
    }

    @Test
    fun `a save and a save state that moved are named by their files, on both screens`() {
        stage.library(); val wrong = mutableListOf<String>(); val long = "The Extraordinary Adventures of Captain Bartholomew"
        stage.play(long, stage.server.games.first { it.name == long }.id, 61)
        File(stage.saves, "slots/mGBA/$long.state1").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(900) { 7 }); setLastModified(System.currentTimeMillis() - 600_000) }
        stage.engine.giveStates(File(stage.saves, "slots").path); stage.until("the state goes up") { stage.engine.sync(); stage.server.states.isNotEmpty() && !stage.engine.snapshot.value.running }
        for (size in Size.entries) {
            stage.open("history", size); stage.settle(1_500); stage.picture("file-names")
            // One that travels as a package of the app's is named by the file in it.
            for (one in listOf("$long, Save state · This device · $long.state1, Uploaded", "$long, Save · This device · $long.srm, Uploaded", "Game, Save · This device · Game.srm, Uploaded", "Game, Save · This device · Game.sav, Uploaded"))
                if (rows().none { it.name.startsWith(one) }) wrong += "$size: no row '$one' in " + rows().map { it.name }
            // Whatever gives way, the end of the name is in sight: it says which of the two kinds the file is.
            for (end in listOf(".state1", ".srm")) if (stage.words().none { it.text.endsWith(end) && long.takeLast(4) in it.text && it.seen.width >= it.layout!!.getLineRight(0) - 1.5f && it.layout!!.size.width - it.seen.width < 2f }) wrong += "$size: the end of the file's name '$end' is not to be seen"
            wrong += LayoutChecks.laidOut(stage).map { "$size: $it" }
        }
        none(wrong)
    }

    @Test
    fun `on both screens a long record is walked to its last row and back to its first, with no word cut and the bottom card up`() {
        val wrong = mutableListOf<String>()
        record(); val at = listOf("The Extraordinary Adventures of Captain Bartholomew") + Stage.HERE.take(10)
        for (title in at) stage.engine.activity.add("$title: game downloaded (8 MB · ROMs/gba).", of(title))
        stage.engine.library.useFolder(null)
        for (size in Size.entries) {
            stage.open("history", size); stage.settle(1_500)
            assertNotNull(stage.card(), "no bottom card without a games folder")
            fun look(what: String) { stage.picture(what); wrong += LayoutChecks.laidOut(stage).map { "$size, $what: $it" } }
            look("top")
            var last = ""; var most = 60
            while (on() != last && most-- > 0) { last = on(); stage.press(Key.DOWN); stage.lost()?.let { wrong += "$size: $it" } }
            look("foot")
            val foot = on(); last = ""; most = 60
            while (on() != last && most-- > 0) { last = on(); stage.press(Key.UP) }
            if (on() == foot || rows().firstOrNull()?.name != on()) wrong += "$size: up led back to '${on()}', not to the first row"
        }
        none(wrong)
    }
}
