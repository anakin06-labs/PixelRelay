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
import io.github.anakin06labs.pixelrelay.app.Px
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
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)

    @After fun close() = stage.close()

    /** A handheld in use, whose player chose the grid. */
    /** RetroArch's page in the other view, as after the choice in Settings. */
    private fun asList(list: Boolean, size: Size = Size.NOVA) { stage.engine.store.setFlag("emu:list", list); stage.open("emu|retroarch", size) }
    private fun library() { stage.library(); stage.engine.store.setFlag("emu:list", false) }
    private fun on(): String = stage.highlighted()?.name ?: "(nothing)"
    private fun none(wrong: List<String>) = assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    private fun tab(): String = listOf("Played", "On device", "On server").single { stage.thing(it).selected == true }
    /** The names of the games on the page now, in their order. */
    private fun games(): List<String> = stage.things().filter { it.pressable && it.within.isEmpty() && (": " in it.name) && it.scroll != null }.map { it.name.substringBefore(":") }
    private fun atHome(where: String): List<String> = listOfNotNull(stage.lost()?.let { "$where: $it" })

    @Test
    fun `down a long list the highlight keeps its column and every game on the handheld is reached, always whole on the screen, one missing on the server is passed over, and up leads back to the first`() {
        val wrong = linkedSetOf<String>(); val stood = linkedSetOf<String>()
        library()
        for (column in 0 until 3) {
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
            if (column == 2) {
                stage.picture("foot-of-the-list")
                repeat(14) { stage.press(Key.UP); wrong += atHome("on the way up") }
                if (on().substringBefore(":") !in games().take(4)) wrong += "up never led back to the first games: '${on()}'"
            }
        }
        (Stage.HERE + listOf("Game", "Other", "Third")).filter { it !in stood }.let { if (it.isNotEmpty()) wrong += "never reached by going down from any column: " + it }
        if (Stage.MISSING in stood) wrong += "the highlight stood on the game missing on the server"
        none(wrong.toList())
    }

    @Test
    fun `however fast down and up are pressed in the grid, the highlight stays in its column, and up leads back to the game it came from`() {
        val wrong = mutableListOf<String>(); library()
        for (every in listOf(16L, 32L, 48L, 96L)) for (column in 0..2) for (rows in listOf(4, 5)) {
            stage.open("emu|retroarch"); if (tab() != "On device") stage.press(Key.RB); stage.press(Key.RIGHT, column)
            val from = stage.highlighted()!!; val case = "column ${column + 1}, $rows rows, a press every $every ms"
            stage.rapid(Key.DOWN, rows, every); val low = stage.highlighted() ?: from.also { wrong += "$case: no highlight" }
            if (kotlin.math.abs(low.bounds.left - from.bounds.left) > 4) wrong += "$case: down leads from '${from.name}' to '${low.name}', in another column"
            if (low.name == from.name) wrong += "$case: down leads nowhere"
            stage.rapid(Key.UP, rows + 1, every); if (on() != from.name) wrong += "$case: up from '${low.name}' leads to '${on()}' and not back to '${from.name}'"
        }
        none(wrong)
    }

    @Test
    fun `down and up lead over a stretch of missing games longer than the screen, in the grid and in the list, and stop whole on the screen before one that ends the list`() {
        library(); val wrong = linkedSetOf<String>()
        for (n in 10..33) for (letter in listOf("Mm", "Zz")) File(stage.games, "gba/$letter $n.gba").writeBytes(ByteArray(64) { (letter.hashCode() + n * 7 + it).toByte() })
        stage.engine.library.refreshNow(); stage.engine.sync(); stage.until("the games are read") { stage.engine.library.flow.value.games.count { it.title.startsWith("Mm ") || it.title.startsWith("Zz ") } == 48 }
        for (size in Size.entries) for (list in listOf(false, true)) {
            val stood = linkedSetOf<String>(); val columns = if (list) 1 else if (size == Size.NOVA) 3 else 4
            for (column in 0 until columns) {
                asList(list, size); if (tab() != "On device") stage.press(Key.RB); stage.press(Key.RIGHT, column)
                fun walk(way: Key): List<String> { val seen = mutableListOf<String>(); while (seen.size < 60) { seen += on().substringBefore(":"); wrong += atHome("$size, list $list, column ${column + 1}, ${way.name}"); stage.press(way); if (on().substringBefore(":") == seen.last()) break }; return seen }
                val down = walk(Key.DOWN); stood += down; val up = walk(Key.UP); stood += up
                if (down.none { it > "Mm" }) wrong += "$size, list $list, column ${column + 1}: down ends on '${down.last()}'"
                if (up.last() >= "Mm") wrong += "$size, list $list, column ${column + 1}: up ends on '${up.last()}'"
                if (column == 0 && up.last() != down.first()) wrong += "$size, list $list: up leads back to '${up.last()}', not to '${down.first()}'"
            }
            if (stood.any { it.startsWith("Mm ") || it.startsWith("Zz ") }) wrong += "$size, list $list: the highlight stood on a missing game"
            (Stage.HERE + listOf("Game", "Other", "Third")).filter { it !in stood }.let { if (it.isNotEmpty()) wrong += "$size, list $list: never reached: $it" }
        }
        none(wrong.toList())
    }

    @Test
    fun `a game deep in the list is opened by A and by a tap, and B comes back to that game where it stood`() {
        library(); stage.open("emu|retroarch"); stage.press(Key.RB)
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
                stage.tap(stage.begins("Back")!!); stage.press(Key.DOWN)
                wrong += atHome("$view: the first press after a finger's Back")
                asList(true)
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
        library(); stage.open("emu|retroarch")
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
    fun `a letter brings its games in the grid and in the list, and the view chosen with Select is that of every emulator`() {
        library(); stage.open("emu|retroarch")
        val wrong = mutableListOf<String>()
        var most: Int
        if (stage.has("Sort") || !stage.has("View")) wrong += "the bar has Sort, or no View"
        stage.press(Key.RB); wrong += atHome("On device")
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
        if (stage.begins("Letter S") == null) wrong += "the list view has no letters"
        stage.open("emu|pokedaisy"); stage.press(Key.RB); stage.press(Key.RIGHT)
        if (on() != "Delete" && !on().startsWith("Also in")) wrong += "the next emulator opened in another view than the one chosen: right leads to '${on()}'"
        none(wrong)
    }

    @Test
    fun `games ticked under On server are downloaded with X from anywhere on the page, leave that tab, and stand under On device`() {
        library(); stage.open("emu|retroarch"); stage.press(Key.RB, 2)
        val wrong = mutableListOf<String>()
        stage.press(Key.A)
        // One ticked by mistake is taken back.
        stage.press(Key.RIGHT); stage.press(Key.A); stage.press(Key.A)
        stage.press(Key.RIGHT); stage.press(Key.A)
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

    /** The files of the games of [Stage.THERE] that came to the handheld. */
    private fun came() = Stage.THERE.filter { File(stage.games, "gba/$it.gba").isFile }

    @Test
    fun `where a game goes is the main games folder in the list and on the card, also when another folder has more of that console`() {
        library(); val other = File(stage.sdCard, "Other"); for (n in 1..60) File(other, "gba/Apart $n.gba").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64) { n.toByte() }) }
        stage.engine.library.addFolder(other.path); stage.engine.library.refreshNow(); stage.open("emu|retroarch", Size.DUO); stage.press(Key.RB, 2)
        stage.press(Key.A); stage.settle(); assertTrue(stage.words().any { it.text.endsWith("To " + stage.games.name) }, stage.describe()); stage.picture("main-folder-ticked")
        asList(true, Size.DUO); stage.press(Key.RB, 2); stage.settle(1_500); stage.picture("main-folder-list"); val said = stage.words().map { it.text }
        assertTrue(said.windowed(2).any { it == listOf(stage.games.name, "gba") }, "$said")
    }

    @Test
    fun `a tick under On server is gone with its card once the player leaves the tab, the grid or the emulator, and in the list X does nothing of its own`() {
        val wrong = mutableListOf<String>()
        library(); stage.open("emu|retroarch"); stage.press(Key.RB, 2)
        fun tick(where: String) { stage.press(Key.A); if (stage.card()?.name?.contains("1 game chosen") != true) wrong += "$where: a game could not be ticked: ${stage.card()}" }
        fun none(where: String) { stage.settle(600); if (stage.card()?.name?.contains("chosen") == true) wrong += "$where the card of the ticked games is still up" }
        for ((where, away, back) in listOf(Triple("on another tab", Key.LB, Key.RB), Triple("in the list", Key.SELECT, Key.SELECT))) {
            tick(where); stage.press(away); none(where); stage.press(back); if (tab() != "On server") { wrong += "$where: back is on ${tab()}"; return none(wrong) }; none("come back from $where,")
        }
        // A page opened on top is no leaving: come back to, this one is as it was left. The card is not that page's.
        tick("before the settings"); stage.press(Key.START); stage.settle(600); if (stage.card()?.name?.contains("chosen") == true) wrong += "the card of the ticked games is over the emulator's settings"
        stage.press(Key.B); stage.settle(1_000); if (stage.card()?.name?.contains("1 game chosen") != true) wrong += "back from the settings the tick is gone: ${stage.card()?.name}"
        stage.press(Key.A); none("taken back,")
        // Search is another list: it begins with nothing ticked, and what is ticked in it goes as it closes.
        tick("before Search"); stage.press(Key.Y); none("in Search"); stage.type("tower"); stage.toResults { it.startsWith("Glass Tower") }?.let { wrong += it }; tick("in Search"); stage.press(Key.B); none("with Search closed")
        tick("before Home"); stage.press(Key.B); none("on Home"); stage.open("emu|retroarch")
        // In the list nothing is ticked, and X is the bottom card's button alone: with no card it downloads nothing.
        stage.press(Key.RB, 2); tick("before the list"); stage.press(Key.SELECT); stage.press(Key.DOWN); stage.settle(1_000)
        if (!on().startsWith("Desert Bloom")) wrong += "the highlight is on '${on()}'"
        stage.press(Key.X); stage.settle(1_000)
        if (came().isNotEmpty() || stage.engine.library.flow.value.transfers.isNotEmpty()) wrong += "X on Desert Bloom in the list downloaded ${came()} ${stage.engine.library.flow.value.transfers.map { it.title }}"
        none(wrong)
    }

    @Test
    fun `the card of the games ticked on one emulator's page stays when the room on the device changes while another emulator's page lies under it`() {
        stage.library(); stage.engine.store.setFlag("emu:list", true); stage.open("emu|pokedaisy")
        // "Also in" leads to the other emulator's page, on top of this one.
        stage.press(Key.RIGHT); var most = 4; while (!on().startsWith("Also in") && most-- > 0) stage.press(Key.RIGHT); assertTrue(on().startsWith("Also in"), on()); stage.press(Key.A); stage.settle(1_500)
        assertTrue("RetroArch" in stage.begins("Back")!!.name, stage.describe())
        stage.press(Key.SELECT); stage.press(Key.RB); assertEquals("On server", tab()); stage.press(Key.A); assertTrue("1 game chosen" in stage.card()?.name.orEmpty(), "${stage.card()}")
        // A game comes in from outside the app: the room is another, and both pages are told.
        File(stage.games, "gba/Large.gba").writeBytes(ByteArray(30_000_000) { (it % 251).toByte() }); stage.engine.library.refreshNow(); stage.settle(2_000)
        assertTrue("1 game chosen" in stage.card()?.name.orEmpty(), "the card is gone: ${stage.card()}")
        // And back on the page below, with its own nothing ticked, the card is gone.
        stage.press(Key.B); stage.settle(1_000); assertTrue("chosen" !in stage.card()?.name.orEmpty(), "${stage.card()}")
    }

    @Test
    fun `Search on an emulator's page finds games of all its tabs, a result acts as on its tab, and B leads back to the results and then to the tab`() {
        library(); stage.open("emu|retroarch"); stage.press(Key.RB)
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
        library(); stage.server.down = true
        stage.engine.sync(); stage.until("the server is known to be away") { !stage.engine.snapshot.value.running }
        stage.open("emu|retroarch"); stage.settle(2_000)
        assertTrue("Server not reached" in stage.card()?.name.orEmpty(), "the card is '" + stage.card()?.name + "'")
        assertEquals(listOf("Game", "Third", "Other"), games())
        stage.press(Key.RB, 2)
        assertEquals(Stage.THERE, games(), "On server while the server is away")
        assertFalse(stage.has("No games found"))
    }

    @Test
    fun `Select turns the list into the grid and back, by the controller and by a tap, and the next emulator opens the same way`() {
        library(); val wrong = mutableListOf<String>()
        for (size in Size.entries) {
            asList(true, size); fun inList() = stage.things().any { it.name == "Delete" }
            if (!inList()) wrong += "$size: it does not open as the list"
            stage.press(Key.SELECT); if (inList() || stage.engine.store.flag("emu:list", true)) wrong += "$size: Select does not lead to the grid"
            stage.picture("view-grid"); wrong += LayoutChecks.cutWords(stage, mayBeCut = { it.text.length == 1 || it.text.startsWith("The Extraordinary") }).map { "$size: $it" }
            stage.open("emu|ppsspp", size); stage.open("emu|retroarch", size); if (inList()) wrong += "$size: the view was forgotten"
            stage.tap("View"); if (!inList()) wrong += "$size: a tap on View does not lead back to the list"
            stage.picture("view-list")
            // Nothing in the bar lies on anything else, and the tabs stand in the middle.
            val bar = stage.things().filter { it.bounds.bottom < stage.screen.height * 0.13f && it.pressable }
            val tabs = bar.filter { it.name in listOf("Played", "On device", "On server") }; val middle = (tabs.first().bounds.left + tabs.last().bounds.right) / 2
            if (kotlin.math.abs(middle - stage.screen.width / 2) > 3) wrong += "$size: the tabs' middle is at $middle of ${stage.screen.width}"
            for (one in bar) for (other in bar) if (one !== other && one.name < other.name && one.id !in other.within && other.id !in one.within && one.bounds.overlaps(other.bounds)) wrong += "$size: '${one.name}' lies on '${other.name}'"
        }
        none(wrong)
    }

    @Test
    fun `from game to game down the list the details stand still, each line at its height and all at one distance`() {
        val wrong = mutableListOf<String>()
        library()
        for (size in Size.entries) {
            asList(true, size); stage.press(Key.LB, 2); stage.press(Key.RB)
            var first: List<Int>? = null; val seen = mutableSetOf<String>()
            for (n in 1..12) {
                stage.settle(900)
                val name = on().substringBefore(":"); val right = stage.screen.width * 0.36f
                val words = stage.words().filter { it.bounds.left > right && it.text.isNotBlank() }
                val title = words.filter { it.text == name }.minByOrNull { it.bounds.top }
                val about = words.firstOrNull { it.text.startsWith("Game Boy Advance") }
                val ways = listOf("Game: ", "Saves: ").map { way -> stage.things().firstOrNull { it.name.startsWith(way) && it.bounds.left > right } }
                if (title == null || about == null || ways.any { it == null }) { wrong += "$size, '$name': a line is missing"; stage.press(Key.DOWN); continue }
                // The middles of the lines: the name's, the console's, the two folders'.
                fun middle(top: Float, bottom: Float) = Math.round((top + bottom) / 2)
                val at = listOf(middle(title.bounds.top, title.bounds.bottom), middle(about.bounds.top, about.bounds.bottom)) + ways.map { it!!.bounds.top.toInt() }
                if (first == null) first = at
                if (at.zip(first!!).any { (a, b) -> kotlin.math.abs(a - b) > 1 }) wrong += "$size: with '$name' the lines are at $at, with the first game at $first"
                seen += name; stage.press(Key.DOWN)
            }
            assertTrue(seen.size > 8, "only ${seen.size} games were looked at"); stage.picture("details-stand-still"); wrong += LayoutChecks.cutWords(stage, mayBeCut = { it.text.length == 1 || it.text.startsWith("The Extraordinary") }).map { "$size: $it" }
        }
        none(wrong)
    }

    @Test
    fun `when the saves folder or a game is moved, the open page shows the new place of each, and the place of its first save state`() {
        val wrong = mutableListOf<String>()
        library(); asList(true)
        var most = 6; while (!on().startsWith("Game: ") && most-- > 0) stage.press(Key.DOWN)
        fun place(of: String) = stage.things().firstOrNull { it.name.startsWith("$of: ") && it.bounds.left > stage.screen.width * 0.36f }?.name.orEmpty()
        assertTrue(place("Saves").endsWith("/retroarch/mGBA") && place("Game").endsWith("/ROMs/gba"), stage.describe())
        // The saves go to another folder, as after a change in RetroArch's settings. The page stays open, and the save is the same one.
        val old = File(stage.saves, "retroarch"); val new = File(stage.saves, "elsewhere/progress")
        old.copyRecursively(new); old.deleteRecursively()
        stage.engine.give(Engine.RETROARCH, new.path, "RetroArch"); stage.engine.sync(); stage.until("the look ends") { !stage.engine.snapshot.value.running }
        stage.settle(2_500)
        if (!place("Saves").endsWith("/elsewhere/progress/mGBA")) wrong += "the saves were moved, and the page says '${place("Saves")}'"
        // The game's file goes to a folder of its own.
        File(stage.games, "gba/Favorites").mkdirs(); File(stage.games, "gba/Game.gba").renameTo(File(stage.games, "gba/Favorites/Game.gba"))
        stage.engine.library.refreshNow(); stage.settle(2_500)
        if (!place("Game").endsWith("/ROMs/gba/Favorites")) wrong += "the game was moved, and the page says '${place("Game")}'"
        if (!place("Saves").endsWith("/elsewhere/progress/mGBA")) wrong += "after the game was moved the page says of its saves '${place("Saves")}'"
        // A game with no save state has no line for one; with its first the line comes, with the folder that state is in.
        if (place("States").isNotEmpty()) wrong += "with no save state the page says '${place("States")}'"
        val states = File(stage.saves, "slots"); File(states, "mGBA/Game.state").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(900) { 7 }) }
        stage.engine.store.setText("src:states", states.path)
        stage.until("the save state is known") { stage.engine.sync(); stage.engine.states.value.any { it.path == "mGBA/Game.state" } }
        stage.settle(2_500); stage.picture("details-with-states"); wrong += LayoutChecks.cutWords(stage, mayBeCut = { it.text.length == 1 })
        if (!place("States").endsWith("/slots/mGBA")) wrong += "with a save state the page says '${place("States")}'"
        none(wrong)
    }

    @Test
    fun `three versions of a game with a long name are told apart at a glance in the list, the grid and the details, on both screens`() {
        val long = "The Extraordinary Journeys of Captain Bartholomew"; val parts = listOf("(Europe)", "(USA) (Rev 1)", "(USA) (Virtual Console)"); val wrong = mutableListOf<String>()
        stage.setUp { for ((at, part) in parts.withIndex()) { stage.server.games += FakeServer.Game(60L + at, "gba", "$long $part"); File(stage.games, "gba/$long $part.gba").writeBytes(ByteArray(64) { (at * 7 + it).toByte() }) } }
        for (size in Size.entries) for (list in listOf(true, false)) {
            asList(list, size); if (tab() != "On device") stage.press(Key.RB); stage.settle(600); stage.picture(if (list) "versions-list" else "versions-grid")
            for (part in parts) {
                val row = stage.things().firstOrNull { it.name.startsWith("$long $part: ") }; if (row == null) { wrong += "$size, $list: no row for $part"; continue }
                val end = stage.words().filter { row.id in it.within && it.text.trim().endsWith("(" + part.substringAfterLast("(")) }
                if (end.none { (it.seen.height <= 0f || it.seen.width >= it.bounds.width - 1) && it.layout!!.getLineRight(it.layout.lineCount - 1) <= it.layout.size.width + 1.5f }) wrong += "$size, ${if (list) "list" else "grid"}: '$part' is not to be seen whole: " + stage.words().filter { row.id in it.within }.map { it.text }
            }
        }
        none(wrong)
    }

    @Test
    fun `a game that is not supported looks the same in the list, the grid, Search, its details and on its page, is opened, downloaded and deleted like any other, and its saves stay on this device`() {
        val wrong = mutableListOf<String>()
        stage.setUp {
            for ((at, one) in listOf("Shore Story.chd", "Far Shore.chd").withIndex()) { stage.server.games += FakeServer.Game(70L + at, "dc", one.substringBefore('.'), one); if (at == 0) File(stage.games, "dc/$one").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64) { 7 }) } }
        }
        // How its emulator stands with none of its games in the table.
        fun home(): String { stage.engine.store.setFlag("home:carousel", false); stage.open("home"); stage.settle(1_500); return stage.begins("RetroArch: ")!!.name }
        val before = try { io.github.anakin06labs.pixelrelay.app.SaveSources.limitsForTest = emptyList(); home() } finally { io.github.anakin06labs.pixelrelay.app.SaveSources.limitsForTest = null }
        for (size in Size.entries) for (list in listOf(true, false)) {
            asList(list, size); stage.press(Key.LB, 2); stage.press(Key.RB); stage.settle(800); val how = "$size, ${if (list) "list" else "grid"}"
            val row = stage.things().firstOrNull { it.name.startsWith("Shore Story") } ?: error("$how: it is not listed: " + stage.engine.library.flow.value.games.map { it.key to it.how } + "\n" + stage.describe()); if (!row.name.startsWith("Shore Story: Not supported")) wrong += "$how: it says '${row.name}'"; if (!row.pressable) wrong += "$how: it cannot be pressed"
            while (!on().startsWith("Shore Story")) { val was = on(); stage.press(if (list) Key.DOWN else Key.RIGHT); if (on() == was) { stage.press(Key.DOWN); if (on() == was) break } }
            stage.settle(1_500); stage.picture(if (list) "not-supported-list" else "not-supported-grid"); if (!on().startsWith("Shore Story")) wrong += "$how: the highlight never came to it"
            if (list) { val said = stage.words().map { it.text }; for (want in listOf("Not supported", "Saves stay on this device")) if (want !in said) wrong += "$how: its details do not say '$want': $said"; if ("Saves" in said) wrong += "$how: a folder is named for saves that have none"; stage.press(Key.RIGHT); if (on() != "Delete") wrong += "$how: right leads to '${on()}'" }
            else {
                stage.press(Key.A); stage.settle(1_500); stage.picture("not-supported-page"); val said = stage.words().map { it.text }
                if (on() != "Delete") wrong += "$how: its page opens on '${on()}'"; for (want in listOf("Not supported", "Saves stay on this device", "Game")) if (want !in said) wrong += "$how: its page does not say '$want': $said"; if ("Saves" in said || "States" in said || "No saves yet" in said) wrong += "$how: its page speaks of saves: $said"
                wrong += LayoutChecks.laidOut(stage).map { "$how, page: $it" }; stage.press(Key.B)
            }
            if (stage.card() != null) wrong += "$how: a card is up for it: " + stage.card()!!.name
            asList(list, size); stage.press(Key.RB, 2); stage.settle(1_200); stage.things().firstOrNull { it.name.startsWith("Far Shore") }.let { if (it == null || "Not supported" !in it.name) wrong += "$how: on the server it says '${it?.name}'" }; stage.picture(if (list) "not-supported-server-list" else "not-supported-server-grid")
        }
        home().let { if (it != before) wrong += "its emulator's mark changed from '$before' to '$it'" }
        stage.press(Key.Y); stage.type("shore"); stage.settle(600); stage.picture("not-supported-search"); if (stage.things().none { it.name.startsWith("Shore Story: Not supported") }) wrong += "Search says: " + stage.things().map { it.name }.filter { "Shore" in it }
        none(wrong)
    }

    @Test
    fun `a name longer than its place fades at its end and is never cut hard, on a card, a row and a folder's card`() {
        val wrong = mutableListOf<String>(); var seen = 0
        /** Every word that does not fit its place: at the end of the place there is nothing left of its ink. */
        fun look(where: String) {
            val shot = stage.drawn(); val ink = Px.Ink.let { Triple((it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt()) }
            for (words in stage.words().filter { it.layout != null && it.seen.height > 8 && it.seen.width > 40 }) {
                val last = words.layout!!.lineCount - 1; val whole = words.layout.layoutInput.text.text; val over = words.layout.getLineRight(last) > minOf(words.bounds.width, words.seen.width) + 2 || words.layout.multiParagraph.didExceedMaxLines
                if (!over || whole.length < 12) continue; seen++
                val end = androidx.compose.ui.geometry.Rect(words.seen.right - 3, words.seen.top, words.seen.right, words.seen.bottom)
                val hard = stage.ink(shot, end) { r, g, b -> kotlin.math.abs(r - ink.first) + kotlin.math.abs(g - ink.second) + kotlin.math.abs(b - ink.third) < 120 }
                if (hard > 0) wrong += "$where: '$whole' is cut hard at its end, at ${words.bounds}, seen ${words.seen}, its line ends at ${words.layout.getLineRight(last)}"
            }
        }
        library()
        for (size in Size.entries) for (list in listOf(true, false)) {
            asList(list, size); stage.press(Key.LB, 2); stage.press(Key.RB); var most = 40
            while (stage.things().none { it.name.startsWith("The Extraordinary") && it.seen.height >= it.bounds.height - 1 } && most-- > 0) stage.press(Key.DOWN)
            stage.settle(400); look("$size, ${if (list) "list" else "grid"}")
        }
        val long = File(stage.sdCard, "A folder with quite a long name of its own for every save there is/gba").apply { mkdirs() }; File(long, "One.gba").writeBytes(ByteArray(64) { 3 })
        for (size in Size.entries) { stage.open("browse|@games", size); stage.settle(600); while (on() != "SD card") { val was = on(); stage.press(Key.DOWN); if (on() == was) break }; stage.press(Key.A); stage.settle(600); var most = 12; while (!on().startsWith("A folder") && most-- > 0) stage.press(Key.DOWN); stage.press(Key.A); stage.settle(1_200); stage.picture("long-folder"); look("$size, a folder's card") }
        assertTrue(seen >= 4, "only $seen long names were found"); none(wrong)
    }

    @Test
    fun `each mark is read out once, a row with nothing to press is not told as one to press, and a switch says that it is one`() {
        val wrong = linkedSetOf<String>(); library(); val marks = io.github.anakin06labs.pixelrelay.app.Sign.entries.map { it.spoken }.toSet()
        for (page in listOf("home", "emu|retroarch", io.github.anakin06labs.pixelrelay.app.gamePage("gba/Game.gba", "retroarch"), "settings", "history", "link|retroarch")) {
            stage.open(page); stage.settle(1_000)
            // As a screen reader has it: what each thing says of itself and of all that is in it.
            for (thing in stage.things()) for (mark in marks) if (Regex("(?<![A-Za-z])" + Regex.escape(mark) + "(?![A-Za-z])").findAll(thing.described).count() > 1) wrong += "$page: '${thing.described}' says '$mark' twice"
        }
        stage.open("settings"); while (!on().startsWith("Emulators")) stage.press(Key.DOWN); stage.press(Key.A); stage.settle(500)
        val rows = stage.things().filter { it.scroll != null && it.within.isEmpty() }
        rows.single { "App storage" in it.name }.let { if (it.pressable) wrong += "'${it.name}' has nothing to press and is told as one" }
        rows.single { "Save states" in it.name }.let { if (it.role != "Switch") wrong += "'${it.name}' is told as ${it.role}"; if ("On" !in it.name) wrong += "'${it.name}' does not say how it stands" }
        none(wrong.toList())
    }

    @Test
    fun `on both screens an emulator's page has no word cut and nothing out of reach, in the grid, the list, On server and Search, with the bottom card up`() {
        val wrong = mutableListOf<String>()
        library()
        for (size in Size.entries) {
            stage.engine.store.setFlag("emu:list", false)
            stage.open("emu|retroarch", size); stage.press(Key.LB, 2); stage.press(Key.RB)
            // A letter at the edge fills its place; a name longer than its two lines fades and goes by once the highlight is on it.
            fun look(what: String) { stage.picture(what); wrong += LayoutChecks.laidOut(stage, mayBeCut = { it.text.length == 1 || it.text.startsWith("The Extraordinary") }).map { "$size, $what: $it" } }
            look("on-device")
            stage.press(Key.DOWN, 7); look("on-device-long-name")
            stage.press(Key.RB); stage.press(Key.A); assertNotNull(stage.card()); look("on-server-ticked")
            stage.press(Key.DOWN); look("on-server-foot"); stage.press(Key.UP)
            asList(true, size); stage.press(Key.RB); look("on-server-list")
            stage.press(Key.LB); look("list")
            stage.press(Key.RIGHT); look("list-details")
            stage.press(Key.Y); stage.type("the"); stage.picture("search")
            // Where the highlight is while words are typed is looked at by the test of Search.
            wrong += LayoutChecks.laidOut(stage, highlights = stage.things().count { it.highlighted }).map { "$size, search: $it" }
            stage.press(Key.B)
        }
        none(wrong)
    }
}
