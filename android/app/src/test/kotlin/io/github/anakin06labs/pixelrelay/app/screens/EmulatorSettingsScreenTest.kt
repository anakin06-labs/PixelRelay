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
 * An emulator's settings and the folder browser, as a player uses them: to stop and start an emulator's sync, and to point
 * the app at the saves it could not find by itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EmulatorSettingsScreenTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)

    @After fun close() = stage.close()

    private fun on(): String = stage.highlighted()?.name ?: "(nothing)"
    private fun none(wrong: List<String>) = assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    private fun row(name: String): Thing = stage.things().single { it.name.startsWith("$name. ") }
    /** The bottom card's words and what can be pressed on it. */
    private fun card(): String? = stage.card()?.let { card -> card.name + " / " + stage.inside(card).filter { it.pressable }.joinToString(" / ") { it.name } }
    /** Moves down until the highlight is on the thing that begins with [name]. */
    private fun downTo(name: String) { var most = 12; while (!on().startsWith(name) && most-- > 0) stage.press(Key.DOWN); assertTrue(on().startsWith(name), "down never led to '$name', but to '${on()}':\n" + stage.describe()) }

    @Test
    fun `every row of an emulator's settings is reached with the d-pad and left again, and B leads back to the emulator's page`() {
        stage.library(); stage.open("emu|ppsspp"); stage.press(Key.START)
        assertTrue(on().startsWith("Sync. "), "the settings open with the highlight on '${on()}'")
        val walked = stage.walk()
        val rows = listOf("Sync", "Saves", "Save states", "Access")
        val wrong = (walked.faults + rows.filter { one -> walked.stood.none { it.startsWith("$one. ") } }.map { "'$it' is never reached: " + walked.stood }).toMutableList()
        stage.press(Key.B)
        assertTrue(stage.has("Played") && "PPSSPP" in stage.begins("Back")!!.name, "B did not lead to the emulator's page")
        // Opened by a finger, the first press of the controller stands on the page's own things.
        stage.tap("Settings"); stage.press(Key.DOWN)
        stage.lost()?.let { wrong += "the first press after a finger opened the settings: $it" }
        none(wrong)
    }

    @Test
    fun `sync switched off in the settings is said the same on Home, on the emulator's page and in the settings, and Turn on ends it everywhere`() {
        stage.library(); stage.engine.store.setFlag("home:carousel", false); stage.open("emu|retroarch"); stage.press(Key.START)
        stage.press(Key.A); stage.settle(2_500)
        val wrong = mutableListOf<String>()
        assertTrue(row("Sync").name.endsWith("Off"), row("Sync").name); assertTrue(stage.engine.skipped("retroarch"))
        assertNull(Warnings.up)
        val inSettings = card()
        if (inSettings?.contains("Sync off") != true || !inSettings.contains("Turn on")) wrong += "the settings' card is '$inSettings'"
        stage.press(Key.B); stage.settle(1_500)
        if (card() != inSettings) wrong += "the emulator's page says '${card()}', its settings '$inSettings'"
        if (stage.begins("Game: Synced") != null) wrong += "a game is called synced while the sync is off: " + stage.begins("Game: ")?.name
        // Played on meanwhile: nothing goes to the server.
        stage.saveFile("Game").apply { writeBytes(ByteArray(400) { 55 }); setLastModified(System.currentTimeMillis() - 90_000) }
        stage.engine.sync(); stage.until("the look ends") { !stage.engine.snapshot.value.running }
        assertTrue(stage.server.saves.none { it.data.all { one -> one == 55.toByte() } }, "a save was sent while the sync is off")
        stage.press(Key.B); stage.settle(1_500); stage.picture("home-sync-off")
        val tile = stage.begins("RetroArch: ")!!.name
        if (tile == "RetroArch: Synced") wrong += "Home calls the emulator synced while its sync is off"
        if (card() != null) wrong += "Home has a card for an emulator the player switched off: " + card()
        // On again with X, from the emulator's page.
        stage.tap(stage.begins("RetroArch: ")!!); stage.settle(1_500); stage.press(Key.X)
        stage.until("the save made meanwhile is on the server") { stage.settle(300); stage.server.saves.any { it.data.all { one -> one == 55.toByte() } } }
        stage.until("the look ends") { !stage.engine.snapshot.value.running }; stage.settle(6_000)
        if (card()?.contains("Sync off") == true) wrong += "the card stays after Turn on: " + card()
        stage.press(Key.START); stage.settle(2_000)
        if (!row("Sync").name.endsWith("On")) wrong += "after Turn on the switch says '${row("Sync").name}'"
        none(wrong)
    }

    @Test
    fun `saves found in two folders are said with the same reason and button on Home, on the emulator's page and in its settings, and X opens the browser from each`() {
        stage.twoFolders()
        val said = linkedMapOf<String, String?>(); val wrong = mutableListOf<String>()
        for (page in listOf("home", "emu|melonds", "link|melonds")) {
            stage.open(page); stage.settle(2_000); stage.picture("two-folders-" + page.substringBefore('|'))
            said[page] = card()
            val stood = on()
            stage.press(Key.X)
            if (!stage.has("SD card")) { wrong += "$page: X did not open the folder browser:\n" + stage.describe(); continue }
            stage.lost()?.let { wrong += "$page: in the browser $it" }
            stage.press(Key.B)
            if (on() != stood) wrong += "$page: B on the places leads to '${on()}', the highlight stood on '$stood'"
        }
        if (said.values.toSet().size != 1 || said.values.first()?.let { "Saves found in 2 folders" in it && "Choose" in it } != true) wrong += said.entries.joinToString("\n")
        stage.settle(2_000)
        val row = row("Saves").name
        if ("Found in 2 folders" !in row || "Choose" !in row) wrong += "the row says '$row'"
        none(wrong)
    }

    @Test
    fun `the player walks to the folder the saves are in, up and down and by the steps, selects it, and it is the one in use with nothing moved`() {
        stage.twoFolders(); stage.open("emu|melonds"); stage.press(Key.START); stage.settle(2_000)
        val wrong = mutableListOf<String>()
        val before = stage.sdCard.walkTopDown().filter { it.isFile }.associate { it.path to it.readBytes().toList() }
        downTo("Saves. "); stage.press(Key.A)
        assertTrue(stage.has("SD card") && stage.has("This device"), stage.describe())
        assertNull(stage.card(), "a folder's card is up where no folder is stood in")
        downTo("SD card"); stage.press(Key.A)
        // Folders that hold saves come first, each with what is found in it.
        val rows = stage.things().filter { it.scroll != null && it.pressable }.map { it.name }
        if (rows.take(2) != listOf("Emulation: 1 save", "Old: 1 save") || "Music: 1 file" !in rows) wrong += "the card's folders are $rows"
        // Down to each folder, wherever the highlight is as its page opens: that is asked by itself, below.
        downTo("Emulation: "); stage.press(Key.A); downTo("nds: "); stage.press(Key.A); downTo("saves: ")
        // Up one with B, and in again.
        stage.press(Key.B); downTo("nds: "); stage.press(Key.A); downTo("saves: "); stage.press(Key.A); stage.picture("in-the-saves-folder")
        if (on() != "(nothing)") wrong += "in a folder that holds no folders the highlight is on '${on()}'"
        // A step of the way walked leads to that folder by a tap; the d-pad never goes there.
        for (key in listOf(Key.UP, Key.LEFT, Key.LEFT)) { stage.press(key); if (on() != "(nothing)") wrong += "$key leads to '${on()}'" }
        stage.tap("Emulation")
        if (stage.begins("nds: ") == null) wrong += "a tap on 'Emulation' did not lead to its folder:\n" + stage.describe()
        // After a finger the highlight comes back with the first press of the controller.
        downTo("nds"); stage.press(Key.A); downTo("saves: "); stage.press(Key.A)
        val folder = card().orEmpty()
        assertEquals(emptyList(), stage.server.saves.filter { it.romId == 8L }.map { it.fileName + " " + it.data.first() }, "a save was sent while the player had not said which folder it is")
        if ("1 save" !in folder || "in this folder" !in folder || "Select" !in folder) wrong += "the folder's card is '$folder'"
        stage.press(Key.X); stage.settle(2_500); stage.picture("after-select")
        if (!on().startsWith("Saves. ")) wrong += "after Select the highlight is on '${on()}'"
        val row = row("Saves").name
        if ("Emulation/nds/saves" !in row || "Found in" in row) wrong += "after Select the row says '$row'"
        stage.until("the chosen folder's save is on the server") { stage.server.saves.any { it.romId == 8L } }
        assertTrue(stage.server.saves.filter { it.romId == 8L }.none { it.data.count { one -> one == 5.toByte() } >= 400 }, "a save of another folder was sent")
        stage.until("the look ends") { !stage.engine.snapshot.value.running }; stage.settle(5_000)
        if (card() != null) wrong += "the card stays after Select: " + card()
        assertEquals(before, stage.sdCard.walkTopDown().filter { it.isFile }.associate { it.path to it.readBytes().toList() }, "a file was moved, changed or deleted")
        none(wrong)
    }

    @Test
    fun `in a folder that is gone into the highlight stands on its first folder, and B goes up onto the folder just come out of`() {
        stage.twoFolders(); stage.open("emu|melonds"); stage.press(Key.START); stage.settle(2_000); downTo("Saves. "); stage.press(Key.A); downTo("SD card")
        fun goes(key: Key) { stage.send(key, between = { stage.live(50) }); stage.live(1_000) }
        val seen = listOf(Key.A, Key.A, Key.A, Key.B, Key.A, Key.A).map { goes(it); on() }
        assertEquals(listOf("Emulation: 1 save", "nds: 1 save", "saves: 1 save", "nds: 1 save", "saves: 1 save", "(nothing)"), seen)
    }

    @Test
    fun `B out of a folder leads onto that folder, also while the folders above are still being counted`() {
        stage.twoFolders(); for (name in listOf("assets", "presets", "themes")) File(stage.sdCard, "Emulation/$name/one.txt").apply { parentFile!!.mkdirs(); writeText("x") }
        stage.open("browse|melonds"); downTo("SD card"); stage.press(Key.A); downTo("Emulation"); stage.press(Key.A); downTo("themes")
        fun goes(key: Key) { stage.send(key, between = { stage.live(50) }); stage.live(1_800) }
        // Read at once, longer than it takes to look for a lost highlight, and longer than the page waits before it shows the names alone.
        val stood = try { listOf(0L, 170L, 200L, 230L, 300L, 400L, 500L, 600L).map { slow -> FolderBrowser.slowForTest = 0; goes(Key.A); FolderBrowser.slowForTest = slow; goes(Key.B); (slow to on().substringBefore(":")).also { if (it.second != "themes") downTo("themes") } } } finally { FolderBrowser.slowForTest = 0 }
        assertEquals(emptyList(), stood.filter { it.second != "themes" }, "after B the highlight is elsewhere, by how long the counting took: $stood")
    }

    @Test
    fun `B leads onto the folder just come out of also in a long list, where that folder moves far as the counts come in`() {
        stage.twoFolders(); val many = (1..18).map { "folder %02d".format(it) }
        // By name at first; once counted those with saves stand on top. One goes from the end to the top, one from the top to the end, one is in the middle.
        for (name in many) File(stage.sdCard, "Long/$name/inside/${if (name in setOf("folder 09", "folder 10", "folder 18")) "Fourth.sav" else "one.txt"}").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(400) { 7 }) }
        stage.open("browse|melonds"); downTo("SD card"); stage.press(Key.A); downTo("Long"); stage.press(Key.A); stage.settle(1_000)
        fun goes(key: Key) { stage.send(key, between = { stage.live(50) }); stage.live(1_500) }
        fun to(name: String) { for (key in listOf(Key.DOWN, Key.UP)) { var most = 22; while (!on().startsWith(name) && most-- > 0) stage.press(key) }; assertTrue(on().startsWith(name), "$name is not reached: ${on()}") }
        val wrong = mutableListOf<String>()
        try { for (name in listOf("folder 18", "folder 01", "folder 12")) for (slow in listOf(0L, 180L, 300L, 500L)) {
            FolderBrowser.slowForTest = 0; to(name); goes(Key.A); if (!on().startsWith("inside")) wrong += "into $name: ${on()}"
            FolderBrowser.slowForTest = slow; goes(Key.B); if (!on().startsWith(name)) { wrong += "out of $name, counted in $slow ms: ${on()}"; stage.press(Key.DOWN) }
            stage.lost()?.let { if (it != "nothing is highlighted") wrong += "out of $name, counted in $slow ms: $it" }
        } } finally { FolderBrowser.slowForTest = 0 }
        none(wrong)
    }

    @Test
    fun `a folder left with B changes nothing`() {
        stage.twoFolders(); stage.open("link|ppsspp"); stage.settle(2_000)
        val given = stage.engine.given("ppsspp")
        downTo("Saves. "); val stood = on(); stage.press(Key.A)
        downTo("SD card"); stage.press(Key.A); stage.press(Key.A)
        stage.press(Key.B, 2)
        assertEquals("SD card", on(), "B from the card leads to its place")
        stage.press(Key.B)
        assertEquals(stood, on()); assertEquals(given, stage.engine.given("ppsspp"))
    }

    @Test
    fun `a locked emulator is unlocked from its row and with X, both leading to the same page, and B back to the settings`() {
        stage.library(unlocked = false); stage.open("link|nethersx2"); stage.settle(2_000)
        val card = card().orEmpty(); val row = row("Saves").name
        assertTrue("Locked by Android" in row && "Unlock" in row, row)
        assertTrue("locked by Android" in card && "Unlock" in card, card)
        downTo("Saves. "); stage.press(Key.A)
        val byRow = stage.things().map { it.name }.toSet(); assertTrue(stage.begins("Saves. ") == null, "A on the row led nowhere")
        stage.press(Key.B); assertNotNull(stage.begins("Saves. "), "B led to:\n" + stage.describe())
        stage.press(Key.X); assertEquals(byRow, stage.things().map { it.name }.toSet(), "X led elsewhere than the row")
        stage.press(Key.B); assertNotNull(stage.begins("Saves. "), "B led to:\n" + stage.describe())
    }

    @Test
    fun `on both screens an emulator's settings and the folder browser have no word cut and nothing out of reach`() {
        val wrong = mutableListOf<String>()
        File(stage.sdCard, "Emulation/A folder with quite a long name of its own/another one inside it that is long as well/saves").mkdirs()
        stage.twoFolders()
        fun look(size: Size, what: String) { stage.picture(what); wrong += LayoutChecks.laidOut(stage).map { "$size, $what: $it" } }
        // Where the highlight stands as a folder opens is asked by itself, above. Here it only has to be somewhere.
        fun into() { stage.press(Key.A); if (on() == "(nothing)") stage.press(Key.DOWN) }
        for (size in Size.entries) {
            for (id in listOf("retroarch", "ppsspp", "melonds")) { stage.open("link|$id", size); stage.settle(2_000); look(size, "settings-$id"); stage.press(Key.DOWN, 5); look(size, "settings-$id-foot") }
            stage.open("browse|melonds", size); look(size, "places")
            downTo("SD card"); into(); look(size, "folders")
            into(); downTo("A folder"); into(); into(); look(size, "long-way")
        }
        none(wrong)
    }

    // UX-BROW-30, UX-BROW-36
    @Test
    fun `Remove on the card of a save states folder is reached with the d-pad, and the app then looks there no more, with every file where it was`() {
        stage.twoFolders()
        File(stage.sdCard, "States/ULUS10025_1.00_0.ppst").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(300) { 3 }) }
        val folder = stage.sdCard.path + "/States"
        stage.engine.giveStatesOf("ppsspp", folder)
        val before = stage.sdCard.walkTopDown().filter { it.isFile }.associate { it.path to it.readBytes().toList() }
        val wrong = mutableListOf<String>()
        stage.open("link|ppsspp"); stage.settle(2_000)
        fun toFolder() { downTo("Save states. "); stage.press(Key.A); if (!stage.has("Select")) { downTo("SD card"); stage.press(Key.A); downTo("States"); stage.press(Key.A) } }
        toFolder(); stage.picture("states-folder")
        val card = card().orEmpty()
        assertTrue("States" in card && "Remove" in card && "Select" in card, "the folder's card is '$card'")
        // Down from the last row leads onto it.
        var most = 6; while (on() != "Remove" && most-- > 0) stage.press(Key.DOWN)
        assertEquals("Remove", on(), "down never led to Remove:\n" + stage.describe())
        stage.lost()?.let { if ("under the bottom card" !in it) wrong += it }
        stage.press(Key.A); stage.settle(2_000)
        assertNull(stage.engine.statesFolderOf("ppsspp"), "the app still looks in that folder")
        if (!on().startsWith("Save states. ")) wrong += "after Remove the highlight is on '${on()}'"
        if ("States" in row("Save states").name.removePrefix("Save states")) wrong += "after Remove the row says '${row("Save states").name}'"
        assertEquals(before, stage.sdCard.walkTopDown().filter { it.isFile }.associate { it.path to it.readBytes().toList() }, "a file was moved, changed or deleted")
        none(wrong)
    }
}
