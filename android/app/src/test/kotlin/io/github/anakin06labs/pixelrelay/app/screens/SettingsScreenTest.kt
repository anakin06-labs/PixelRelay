package io.github.anakin06labs.pixelrelay.app.screens

import io.github.anakin06labs.pixelrelay.app.Alone
import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import io.github.anakin06labs.pixelrelay.app.Engine
import io.github.anakin06labs.pixelrelay.app.Px
import io.github.anakin06labs.pixelrelay.app.SaveSources
import io.github.anakin06labs.pixelrelay.app.Warnings
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Settings, on the screen: the real page in the real app, on a stand-in for Android, read and pressed as a player reads
 * and presses it. What it has to show and do is the UXR guide's chapter on Settings (docs/ux/uxr/08_settings.py); each
 * test is named for what it proves, and says above itself which statements of the guide it covers.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)

    @After
    fun close() = stage.close()

    // ---- reading the page ----

    private val parts = listOf("Server", "Emulators", "Games", "Appearance", "Permissions", "Help", "More")

    /** The warning that is up, or null. */
    private fun warning(): Thing? = Warnings.up?.let { asked -> stage.things().firstOrNull { it.described == asked.warning.heading && !it.pressable } }

    /** The rows of the page: what scrolls under the bar, each a thing of its own. */
    private fun rows(): List<Thing> = stage.things().filter { it.scroll != null && it.within.isEmpty() }
    private fun said(): List<String> = rows().map { it.words }
    private fun rowsNamed(name: String): List<Thing> = rows().filter { it.words == name || it.words.startsWith("$name ") }
    private fun row(name: String): Thing = rowsNamed(name).let { found -> check(found.size == 1) { "'$name' is a row ${found.size} times:\n" + stage.describe() }; found.single() }

    /** What stands in the bar, by name: Disko as "Disko" whatever he says, and not his words beside him. */
    private fun bar(): List<String> {
        val card = stage.card()
        val up = warning()
        val pieces = stage.things().filter { it.scroll == null && it.within.isEmpty() && it.id != card?.id && it.id != up?.id }
        val speech = pieces.firstOrNull { it.described.startsWith("Disko: ") }?.described?.removePrefix("Disko: ")
        return pieces.filter { it.words != speech || speech == null }.map { if (it.described.startsWith("Disko")) "Disko" else it.name }
    }

    /** The row the highlight is on, by its words, or what else it is on. */
    private fun on(): String = stage.highlighted()?.let { it.words.ifEmpty { it.described } } ?: "nothing"

    private fun onRow(name: String): Boolean = on().let { it == name || it.startsWith("$name ") }

    /** Moves the highlight to the row called [name], with the D-pad. */
    private fun moveTo(name: String) {
        repeat(14) {
            if (onRow(name)) return
            val all = rows()
            val to = all.indexOfFirst { it.words == name || it.words.startsWith("$name ") }
            check(to >= 0) { "no row is called '$name':\n" + stage.describe() }
            val from = all.indexOfFirst { it.highlighted }
            stage.press(if (from in 0 until to || from < 0) Key.DOWN else Key.UP)
        }
        assertTrue(onRow(name), "the highlight never reached '$name': it is on '${on()}'")
    }

    /** Opens a part with the controller: the highlight to its row, and A. */
    private fun openPart(name: String) {
        moveTo(name); stage.press(Key.A)
        assertEquals(listOf("Disko", "Back", name), bar(), "A on '$name' did not open that part")
    }

    /** The words of every run of text that lies in [thing], in the order they are laid down. */
    private fun textsIn(thing: Thing): List<String> = stage.wordsIn(thing).map { it.text }

    /** The mark a row carries: what it is described as, or null when it carries none. */
    private fun markOf(row: Thing): Thing? = stage.things(merged = false).firstOrNull { it.described in setOf("Not synced", "Locked by Android") && row.id in it.within && it.bounds.width < row.bounds.height }

    /** Whether the mark is drawn in the red of what needs the player. */
    private fun red(mark: Thing): Boolean = stage.colorIn(mark.bounds, across = 0.15f).let { (r, g, b) -> r > 160 && g < 130 && b < 130 }

    /** How a games folder says its games. The count is by the folder's path, which a PC with Windows writes otherwise than a handheld does: there only its form is checked. */
    private fun games(count: Int): Regex = if (File.separatorChar == '/') Regex(Regex.escape("$count games")) else Regex("\\d+ games")

    private fun started(): Intent? = shadowOf(stage.activity).nextStartedActivity

    private fun assertRows(expected: List<String>, why: String = "") = assertEquals(expected, said(), why)

    /**
     * Comes to Settings as a player holding the controller does: the app opens on Home, and RB is pressed twice. A page
     * opened straight from outside has its highlight placed for it, which a player never meets. [first] changes the scene
     * before the app opens.
     */
    private fun arrive(first: () -> Unit = {}) {
        stage.setUp(); first()
        stage.open("home")
        stage.press(Key.RB, 2)
        stage.nowOn("settings")
        assertEquals(true, stage.thing("Settings").selected, "RB twice from Home did not lead to Settings")
    }

    // ---- what is on it ----

    // UX-SET-01, UX-SET-03, UX-SET-04, UX-SET-05, UX-SET-06 (nothing left to allow), UX-SET-42, UX-ALL-01
    @Test
    fun `Settings shows seven rows in their order with how each stands, under Disko and the three tabs and nothing else`() {
        stage.setUp()
        stage.open("settings")
        val rows = said()
        assertEquals(listOf("Server server.test", "Emulators 3 found · App storage unlocked", "Appearance Dark", "Permissions All allowed", "Help Questions, logs", "More Setup, sign out, about"), rows.filterNot { it.startsWith("Games") }, stage.describe())
        assertEquals(2, rows.indexOfFirst { it.startsWith("Games") }, "Games is the third row")
        assertTrue(Regex("Games 1 folder · " + games(3).pattern).matches(rows[2]), rows[2])
        // The bar holds Disko and the three tabs, with the letters of the buttons that change tab: no Search and no View.
        assertEquals(listOf("Disko", "PIXELRELAY", "LB", "Home", "Activity", "Settings", "RB"), bar())
        assertEquals(listOf(false, false, true), listOf("Home", "Activity", "Settings").map { stage.thing(it).selected })
        // Nothing needs the player: no row carries a mark, and no card is up.
        assertEquals(emptyList(), rows().filter { markOf(it) != null }.map { it.words })
        assertNull(stage.card(), "a card is up with nothing to show")
        // The seven rows fit without scrolling.
        assertTrue(rows().all { it.seen == it.bounds && it.scroll!!.most == 0f }, "the seven rows do not fit the screen")
        // Each is as high as a finger needs, by the handheld's own measure.
        val dp = stage.activity.resources.displayMetrics.density; assertTrue(rows().all { it.bounds.height >= 48 * dp }, "${rows().map { it.bounds.height / dp }}")
        stage.picture("set-up-first")
    }

    // UX-SET-04, UX-SET-53 (the row), UX-SET-54 (the rows), UX-SET-03
    @Test
    fun `with nothing set up, Server and Permissions say what is missing and carry the red mark, and no other row does`() {
        stage.fresh()
        stage.open("settings")
        assertRows(listOf("Server Not connected", "Emulators No emulators found", "Games No games folder", "Appearance Dark", "Permissions 5 to allow", "Help Questions, logs", "More Setup, sign out, about"))
        val marked = rows().filter { markOf(it) != null }
        assertEquals(listOf("Server Not connected", "Permissions 5 to allow"), marked.map { it.words })
        for (row in marked) assertTrue(red(markOf(row)!!), "the mark of '${row.words}' is not red: " + stage.colorIn(markOf(row)!!.bounds, across = 0.15f))
        stage.picture("fresh-first")
    }

    // UX-SET-06, UX-SET-04, UX-SET-03
    @Test
    fun `while app storage is locked Emulators says so and carries the red lock, and one permission to allow is counted`() {
        stage.setUp(unlocked = false, emulators = listOf("retroarch" to "RetroArch", "ppsspp" to "PPSSPP", "nethersx2" to "NetherSX2", "armsx2" to "ARMSX2"))
        stage.allow(background = false)
        stage.open("settings")
        assertEquals("Emulators 4 found · 2 locked", said()[1])
        assertEquals("Permissions 1 to allow", said()[4])
        val lock = markOf(rows()[1])
        assertEquals("Locked by Android", lock?.described); assertTrue(red(lock!!), "the lock is not red")
        assertEquals("Not synced", markOf(rows()[4])?.described)
        assertEquals(listOf(1, 4), rows().mapIndexedNotNull { at, row -> at.takeIf { markOf(row) != null } }, "only what needs the player carries a mark")
        stage.picture("locked-first")
    }

    // UX-SET-08, UX-SET-07, UX-SET-43
    @Test
    fun `inside every part the bar holds Disko, Back with Settings and B, and the part's name, and no tabs`() {
        arrive()
        for (part in parts) {
            openPart(part)
            val back = stage.thing("Back")
            assertEquals("B Settings", back.words, "Back carries its letter and the name of the page it leads to")
            assertTrue(back.pressable)
            for (gone in listOf("Home", "Activity", "LB", "RB", "Search", "View")) assertFalse(stage.has(gone), "'$gone' is in the bar of $part")
            // The part's name stands at the right, and is not pressed.
            val name = stage.things().single { it.says(part) && it.scroll == null }
            assertFalse(name.pressable); assertTrue(name.bounds.center.x > stage.screen.width * 0.75f, "the name of $part is not at the right")
            assertTrue(rows().isNotEmpty() && rows().any { it.highlighted }, "inside $part the highlight is on none of its rows: it is on '${on()}'")
            stage.press(Key.B)
        }
    }

    // UX-SET-02, UX-SET-09, UX-SET-10, UX-SET-20, UX-SET-28
    @Test
    fun `every row is drawn with its picture at the left and its one control at the right, a switch in the accent while it is on, and nothing at the right of a row with nothing to press`() {
        stage.setUp()
        stage.open("settings")
        val wrong = mutableListOf<String>()
        /** What is drawn in the place of a row's picture, and in the place of its control. */
        fun drawn(row: Thing, shot: android.graphics.Bitmap): Pair<Int, Int> {
            val dp = row.scale
            val picture = androidx.compose.ui.geometry.Rect(row.bounds.left + 12 * dp, row.bounds.top + 4 * dp, row.bounds.left + 40 * dp, row.bounds.bottom - 4 * dp)
            val control = androidx.compose.ui.geometry.Rect(row.bounds.right - 118 * dp, row.bounds.top + 4 * dp, row.bounds.right - 8 * dp, row.bounds.bottom - 4 * dp)
            return stage.ink(shot, picture) to stage.ink(shot, control)
        }
        fun look(page: String, bare: Set<String> = emptySet()) {
            // The highlight is taken off the rows, so that its outline is not counted as something drawn in them.
            stage.press(Key.UP, 8)
            val shot = stage.drawn()
            for (row in rows()) {
                val name = stage.wordsIn(row).first().text
                val (picture, control) = drawn(row, shot)
                if (picture == 0) wrong += "$page: '$name' has no picture at its left"
                if (name in bare) { if (control > 0) wrong += "$page: '$name' has nothing to press, and something is drawn in the place of a control" }
                else if (control == 0) wrong += "$page: '$name' has no control at its right"
            }
        }
        look("the seven rows")
        for (part in parts) { openPart(part); look(part, bare = setOf("App storage")); stage.press(Key.B) }
        // A switch is filled with the accent while it is on, and is not while it is off.
        openPart("Emulators")
        fun accent(row: Thing): Int {
            val (red, green, blue) = Px.Accent.let { Triple((it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt()) }
            return stage.ink(stage.drawn(), androidx.compose.ui.geometry.Rect(row.bounds.right - 118 * row.scale, row.bounds.top, row.bounds.right - 8 * row.scale, row.bounds.bottom)) { r, g, b -> kotlin.math.abs(r - red) + kotlin.math.abs(g - green) + kotlin.math.abs(b - blue) < 24 }
        }
        for ((name, page) in listOf("Save states" to null, "Show Disko" to "Disko")) {
            if (page != null) { moveTo(page); stage.press(Key.A) }
            moveTo(name); stage.press(Key.DOWN)
            if (accent(row(name)) == 0) wrong += "'$name' is on, and its switch is not in the accent"
            moveTo(name); stage.press(Key.A); stage.press(Key.DOWN)
            if (accent(row(name)) != 0) wrong += "'$name' is off, and its switch is still in the accent"
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    // ---- the parts, row by row ----

    // UX-SET-18, UX-SET-19, UX-SET-20, UX-SET-09
    @Test
    fun `Server holds Address with Change, Server website with Open, and Devices with a line for each device, its last save at the right, and nothing to press`() {
        stage.setUp()
        // Another handheld sent a save.
        stage.server.hold(6, "", "Other.srm", ByteArray(300) { 9 })
        stage.open("settings")
        openPart("Server")
        stage.settle(1_700)
        val rows = said()
        assertEquals(listOf("Address server.test Change", "Server website Open"), rows.take(2))
        assertEquals(3, rows.size, rows.toString())
        val lines = stage.wordsIn(row("Devices")).drop(1).groupBy { it.bounds.center.y.toInt() / 8 }.values.map { line -> line.sortedBy { it.bounds.left }.map { it.text } }
        assertEquals(2, lines.size, "Devices lists this device and the other one: $lines")
        assertTrue(lines.any { it.size == 2 && it[0] == "Second handheld" && Regex("last save .+").matches(it[1]) }, "the other device is not named with its last save: $lines")
        assertTrue(lines.any { it.last() == "this device" }, "this device is not called so: $lines")
        assertTrue(stage.wordsIn(row("Devices")).all { it.lines == 1 }, "a line of Devices is broken")
        // Nothing on it is pressed: A and a tap leave the page as it is.
        moveTo("Devices")
        val before = stage.describe()
        stage.press(Key.A); assertEquals(before, stage.describe()); assertNull(started())
        stage.picture("set-up-Server-devices")
    }

    // UX-SET-53
    @Test
    fun `with no server connected, Server holds Address alone, saying Not connected with the red mark and Connect`() {
        stage.fresh()
        stage.open("settings")
        openPart("Server")
        assertRows(listOf("Address Not connected Connect"))
        assertTrue(red(markOf(row("Address"))!!))
        stage.picture("fresh-Server")
    }

    // UX-SET-11, UX-SET-13, UX-SET-14, UX-SET-15, UX-SET-09, UX-SET-10, UX-SET-17
    @Test
    fun `Emulators holds App storage, Save states, Disko and Earlier saves, and nothing else`() {
        stage.setUp()
        stage.engine.versionsKept = 10
        stage.open("settings")
        openPart("Emulators")
        assertEquals(listOf("App storage Unlocked", "Save states On · all supported emulators", "Disko On · while an emulator is open Open", "Earlier saves kept for each game 10"), said(), "one emulator's own settings are not here")
        // Minus and plus stand on Earlier saves, and on no other row.
        assertEquals(listOf("Minus", "Plus"), stage.inside(row("Earlier saves")).map { it.described })
        assertEquals(2, stage.things().count { it.described == "Minus" || it.described == "Plus" })
        assertNull(markOf(row("App storage")), "App storage carries a mark while it is unlocked")
        stage.picture("set-up-Emulators")
    }

    // UX-SET-12, UX-SET-56, UX-SET-51, UX-SET-52, UX-ALL-18
    @Test
    fun `while app storage is locked its row says Locked by Android with the red lock and Unlock, and the card that says the same stands on every other page`() {
        stage.setUp(unlocked = false, emulators = listOf("retroarch" to "RetroArch", "ppsspp" to "PPSSPP", "nethersx2" to "NetherSX2", "armsx2" to "ARMSX2"))
        stage.open("settings", Size.DUO)
        openPart("Emulators")
        assertEquals("App storage Locked by Android Unlock", said().first())
        val lock = markOf(row("App storage")); assertEquals("Locked by Android", lock?.described); assertTrue(red(lock!!))
        // The row has the button: no card says the same beside it.
        assertNull(stage.card(), "a card says what the row above it says"); stage.press(Key.X); assertTrue(rowsNamed("App storage").isNotEmpty(), "X did something with no card up")
        stage.picture("locked-Emulators")
        stage.press(Key.B); stage.settle(600)
        val card = assertNotNull(stage.card(), "no card is up on the first page while two emulators are locked")
        assertEquals(listOf("2 emulators", "Saves locked by Android", "Not synced", "Unlock once, for all of them", "X", "Unlock"), textsIn(card))
        // X presses the card's button from anywhere on the page: the Unlock page opens, the same as the row's button does.
        stage.press(Key.X)
        assertTrue(stage.has("UNLOCK"), "X did not open the Unlock page:\n" + stage.describe())
        stage.press(Key.B); openPart("Emulators")
        moveTo("App storage"); stage.press(Key.A)
        assertTrue(stage.has("UNLOCK"), "A on App storage did not open the Unlock page:\n" + stage.describe())
    }

    // UX-SET-22, UX-SET-57, UX-SET-55, UX-SET-58
    @Test
    fun `Games holds a row named by the games folder with its games, then Add folder and Set up game library, and no button removes`() {
        stage.setUp()
        stage.open("settings")
        openPart("Games")
        val rows = said()
        assertEquals(3, rows.size, rows.toString())
        assertTrue(Regex(Regex.escape(stage.games.name) + " " + games(3).pattern + " Change").matches(rows[0]), rows[0])
        assertEquals("Add folder Choose", rows[1])
        assertTrue(rows[2].startsWith("Set up game library ") && rows[2].endsWith(" Open"), rows[2])
        assertFalse(stage.words().any { it.text in setOf("Remove", "Delete") }, "a row of Games has a button that removes")
        stage.picture("set-up-Games")
    }

    // UX-SET-23
    @Test
    fun `with several games folders Games holds a row for each, and its row among the seven counts the folders and all their games`() {
        stage.setUp()
        val second = File(stage.games.parentFile, stage.games.name + "-more").apply { File(this, "gba/Fourth.gba").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64) { 4 }) } }
        stage.engine.library.addFolder(second.path); stage.engine.library.refreshNow()
        try {
            stage.open("settings")
            assertTrue(Regex("Games 2 folders · " + games(4).pattern).matches(said()[2]), said()[2])
            openPart("Games")
            val rows = said()
            assertEquals(listOf(stage.games.name, second.name), rows().take(2).map { textsIn(it).first() })
            assertTrue(rows().take(2).all { it.words.endsWith(" Change") })
            assertEquals(listOf("Add folder Choose"), rows.drop(2).take(1)); assertEquals(4, rows.size)
            stage.picture("two-folders-Games")
        } finally { second.deleteRecursively() }
    }

    // UX-SET-54, UX-SET-55
    @Test
    fun `with no games folder, Games folder says so and has Choose, and Set up game library stands under it`() {
        stage.fresh()
        stage.open("settings")
        openPart("Games")
        assertEquals("Games folder No games folder Choose", said().first())
        assertEquals(listOf("Games folder", "Set up game library"), rows().map { textsIn(it).first() })
        stage.picture("fresh-Games")
    }

    // UX-SET-24, UX-SET-25, UX-SET-09
    @Test
    fun `Appearance holds Theme with Dark and Light and Color with eight colors, each with the chosen one marked`() {
        stage.setUp()
        stage.open("settings")
        openPart("Appearance")
        assertRows(listOf("Theme", "Color"))
        assertEquals(listOf("Dark" to true, "Light" to false), stage.inside(row("Theme")).map { it.described to it.selected })
        val colors = stage.inside(row("Color"))
        assertEquals(8, colors.size); assertEquals(8, colors.map { it.described }.toSet().size, "two colors are called the same")
        assertEquals(listOf(true) + List(7) { false }, colors.map { it.selected })
        // The eight stand in one row.
        assertEquals(1, colors.map { it.bounds.top }.toSet().size)
        stage.picture("set-up-Appearance")
    }

    // UX-SET-26, UX-SET-27, UX-SET-29
    @Test
    fun `Permissions has its five rows, each with what it is for and Allow, and the red mark only on what sync cannot do without`() {
        stage.fresh()
        stage.open("settings")
        openPart("Permissions")
        assertRows(listOf(
            "Files Read saves and games Allow", "Background Sync while you play Allow", "Notifications When a save needs you Allow",
            "Over other apps Disko, while an emulator is open Allow", "Usage access Sync as soon as you close a game Allow",
        ))
        for (row in rows()) if (textsIn(row).first() in setOf("Files", "Background")) assertTrue(markOf(row)?.let(::red) == true, "'${row.words}' carries no red mark") else assertNull(markOf(row), row.words)
        stage.picture("fresh-Permissions")
    }

    // UX-SET-28, UX-SET-26, UX-SET-44
    @Test
    fun `with nothing left to allow Permissions still has its five rows, each saying Allowed with nothing to press`() {
        stage.setUp()
        stage.open("settings")
        openPart("Permissions")
        val uses = listOf("Files Read saves and games", "Background Sync while you play", "Notifications When a save needs you", "Over other apps Disko, while an emulator is open", "Usage access Sync as soon as you close a game")
        assertRows(uses.map { "$it Allowed" }); assertTrue(rows().none { markOf(it) != null })
        val before = stage.describe()
        stage.press(Key.A); assertEquals(before, stage.describe(), "A on an allowed permission did something"); assertNull(started())
        stage.picture("set-up-Permissions")
        // One that Android takes back is listed again, by itself.
        stage.allow(usage = false)
        stage.step(2_000); stage.settle()
        assertRows(uses.dropLast(1).map { "$it Allowed" } + "Usage access Sync as soon as you close a game Allow"); assertNull(markOf(rows().last()))
        stage.press(Key.B); assertEquals("Permissions 1 to allow", row("Permissions").words); assertNull(markOf(row("Permissions")), "red, though sync can do without it")
    }

    // UX-SET-30, UX-SET-31, UX-SET-32, UX-SET-33
    @Test
    fun `More holds Setup, Sign out, Reset app and About, each with what it does and its button, red on the two that take something away`() {
        stage.setUp()
        stage.open("settings")
        openPart("More")
        val version = Engine.appVersion(RuntimeEnvironment.getApplication())
        assertRows(listOf(
            "Setup Run it again. Nothing is erased Open", "Sign out Saves, games and earlier saves stay Sign out",
            "Reset app Forgets server, folders and Unlock Reset", "About PixelRelay $version Open",
        ))
        fun redIn(name: String) = row(name).let { r -> stage.ink(stage.drawn(), androidx.compose.ui.geometry.Rect(r.bounds.right - 80 * r.scale, r.bounds.top, r.bounds.right - 12 * r.scale, r.bounds.bottom)) { red, g, b -> red > 150 && g < 120 && b < 120 } > 0 }
        assertEquals(listOf(false, true, true, false), listOf("Setup", "Sign out", "Reset app", "About").map { redIn(it) })
        stage.picture("set-up-More")
    }

    // ---- what a press does ----

    // UX-SET-07, UX-SET-44, UX-SET-46, UX-ALL-15, UX-ALL-16, UX-ALL-23
    @Test
    fun `A on each of the seven rows opens its part, and B comes back to the seven rows with the highlight on the row that was opened`() {
        arrive()
        for (part in parts) {
            openPart(part)
            stage.press(Key.B)
            assertEquals(listOf("Disko", "PIXELRELAY", "LB", "Home", "Activity", "Settings", "RB"), bar(), "B in $part did not lead back to the seven rows")
            assertEquals(7, rows().size)
            assertTrue(onRow(part), "back from $part the highlight is on '${on()}'")
        }
        // A keyboard does the same: Enter is A, and Escape is B.
        moveTo("Games"); stage.press(Key.ENTER)
        assertEquals(listOf("Disko", "Back", "Games"), bar())
        stage.press(Key.ESCAPE)
        assertTrue(onRow("Games"), "back from Games by Escape the highlight is on '${on()}'")
    }

    // UX-SET-50, UX-ALL-24, UX-ALL-12
    @Test
    fun `a tap on a row opens its part and a tap on Back leaves it, and the next button of the controller shows the highlight again`() {
        stage.setUp()
        stage.open("settings", touch = true)
        assertNull(stage.highlighted(), "opened by a finger, the page shows a highlight before any button was pressed")
        for (part in parts) {
            stage.tap(row(part))
            assertEquals(listOf("Disko", "Back", part), bar(), "a tap on '$part' did not open it")
            stage.tap("Back")
            assertEquals(7, rows().size, "a tap on Back in $part did not lead back")
        }
        stage.press(Key.DOWN)
        assertTrue(rows().count { it.highlighted } == 1, "after a button was pressed the highlight is on '${on()}'")
    }

    // UX-SET-43, UX-ALL-12, UX-ALL-14
    @Test
    fun `the D-pad moves the highlight row by row and stops at the last row, and left and right leave it where it is`() {
        arrive()
        assertTrue(onRow("Server"), "Settings opens with the highlight on '${on()}', not on its first row")
        for (next in parts.drop(1)) { stage.press(Key.DOWN); assertTrue(onRow(next), "down did not lead to $next but to '${on()}'") }
        stage.press(Key.DOWN); assertTrue(onRow("More"), "down from the last row led to '${on()}'")
        stage.press(Key.LEFT); assertTrue(onRow("More"), "left on a row led to '${on()}'")
        stage.press(Key.RIGHT); assertTrue(onRow("More"), "right on a row led to '${on()}'")
        for (next in parts.reversed().drop(1)) { stage.press(Key.UP); assertTrue(onRow(next), "up did not lead to $next but to '${on()}'") }
        // Inside a part it is the same.
        openPart("More")
        val inside = listOf("Setup", "Sign out", "Reset app", "About")
        assertTrue(onRow("Setup"), "More opens with the highlight on '${on()}'")
        for (next in inside.drop(1)) { stage.press(Key.DOWN); assertTrue(onRow(next), "down did not lead to $next but to '${on()}'") }
        stage.press(Key.DOWN); assertTrue(onRow("About"), "down from the last row led to '${on()}'")
        for (next in inside.reversed().drop(1)) { stage.press(Key.UP); assertTrue(onRow(next), "up did not lead to $next but to '${on()}'") }
    }

    // UX-ALL-12, UX-ALL-14, UX-ALL-23, PR-SCREEN-7.2
    @Test
    fun `up from the first row leaves the highlight where it is, and it never goes into the bar, the same before and after a part was opened`() {
        arrive()
        fun upAndDown(where: String) {
            assertTrue(onRow("Server"), "$where: the highlight is on '${on()}'")
            stage.press(Key.UP, 2)
            assertTrue(onRow("Server"), "$where: up from the first row led to '${on()}'")
            stage.press(Key.DOWN); assertTrue(onRow("Emulators"), "$where: down led to '${on()}'")
            stage.press(Key.UP)
        }
        upAndDown("as Settings opens")
        // Inside a part it is the same.
        openPart("Emulators")
        stage.press(Key.UP, 2); assertTrue(onRow("App storage"), "up from the first row of a part led to '${on()}'")
        stage.press(Key.B); moveTo("Server")
        upAndDown("after Emulators was opened and left")
        for (part in parts) { openPart(part); stage.press(Key.B); moveTo("Server"); upAndDown("after $part was opened and left") }
    }

    // UX-ALL-12, UX-ALL-14, UX-ALL-23, PR-SCREEN-7.2
    @Test
    fun `after the parts were opened one after another, up stops at the first row and down still moves the highlight`() {
        arrive()
        for (part in parts.dropLast(1)) { assertTrue(onRow(part), "the highlight is on '${on()}', not on $part"); stage.press(Key.A); stage.press(Key.B); stage.press(Key.DOWN) }
        stage.press(Key.UP, 6)
        assertTrue(onRow("Server"), "the highlight is on '${on()}'")
        stage.press(Key.DOWN)
        assertTrue(onRow("Emulators"), "down from Server led to '${on()}'")
    }

    // ---- arriving as a player arrives ----

    /** The three tabs of the bar. */
    private fun tabs(): List<Thing> = stage.things().filter { it.scroll == null && it.selected != null && it.name in setOf("Home", "Activity", "Settings") }
    private fun section(): String = tabs().single { it.selected == true }.name

    /**
     * What is wrong with the highlight on a section a player has just come to: it has to be there, on the page's own
     * things, and the first Down has to lead into the page, never to the tab of another section.
     */
    private fun arrived(how: String): List<String> {
        val wrong = mutableListOf<String>()
        val name = section()
        val at = stage.highlighted()
        if (at == null) wrong += "$how: on $name nothing is highlighted"
        else if (at.id in tabs().map { it.id }) wrong += "$how: on $name the highlight is on the tab '${at.name}'"
        stage.press(Key.DOWN)
        val then = stage.highlighted()
        if (then == null) wrong += "$how: after Down on $name nothing is highlighted"
        else if (then.id in tabs().map { it.id }) wrong += "$how: after Down on $name the highlight is on the tab '${then.name}'" + if (then.name != name) ", and A there leaves $name" else ""
        if (section() != name) wrong += "$how: Down left $name for ${section()}"
        return wrong
    }

    // UX-ALL-12, UX-ALL-14, UX-ALL-17, UX-SET-43, UX-ACT-29
    @Test
    fun `in an app opened by a finger, a section come to by RB has the highlight on its own things, and the first Down never leads to another section's tab`() {
        val wrong = mutableListOf<String>()
        stage.setUp()
        stage.open("home", touch = true)
        stage.press(Key.RB, 2)
        assertEquals("Settings", section(), "RB twice from Home did not lead to Settings")
        stage.nowOn("settings")
        stage.picture("arrived-by-RB-after-a-finger")
        wrong += arrived("from Home by RB twice")
        stage.picture("arrived-by-RB-after-a-finger-then-Down")
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    // UX-ALL-12, UX-ALL-14, UX-ALL-17, UX-ACT-29
    @Test
    fun `in an app opened by a finger, Activity come to by RB has the highlight on its own things, and the first Down never leads to another section's tab`() {
        stage.setUp()
        stage.open("home", touch = true)
        stage.press(Key.RB)
        assertEquals("Activity", section())
        val wrong = arrived("from Home by RB")
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    // UX-ALL-12, UX-ALL-14, UX-SET-43
    @Test
    fun `opened by a finger straight on Settings, the first Down leads to its first row and never to another section's tab`() {
        stage.setUp()
        stage.open("settings", touch = true)
        stage.press(Key.DOWN)
        val at = stage.highlighted()
        assertTrue(at != null && onRow("Server"), "after the first Down the highlight is on '${on()}'")
    }

    // UX-ALL-12, UX-ALL-14, UX-ALL-17, UX-ALL-23, UX-SET-43, UX-ACT-29
    @Test
    fun `in an app held by its controller, Settings and Activity come to by RB and LB have the highlight on their own things, at once and after the tabs were made ready`() {
        val wrong = mutableListOf<String>()
        stage.setUp()
        stage.open("home")
        assertNotNull(stage.highlighted(), "Home opens with nothing highlighted")
        // LB on the first tab leads nowhere: the bar does not go round.
        stage.press(Key.LB); assertEquals("Home", section(), "LB on Home left it")
        stage.press(Key.RB, 2)
        assertEquals("Settings", section())
        wrong += arrived("at once, from Home by RB twice")
        stage.press(Key.LB)
        assertEquals("Activity", section())
        wrong += arrived("from Settings by LB")
        stage.press(Key.LB); assertEquals("Home", section())
        // A moment later the other tabs are kept ready beside the screen: the same has to hold.
        stage.step(4_000); stage.settle()
        stage.press(Key.RB)
        wrong += arrived("later, from Home by RB")
        stage.press(Key.RB)
        if (stage.highlighted()?.let { it.id in tabs().map { tab -> tab.id } } != false) wrong += "later, back on Settings the highlight is on '${on()}'"
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    // UX-ALL-26, UX-ALL-13, UX-SET-07, UX-SET-36: pictures of each move for somebody to look at. Nothing is judged here but that a move ends in the page as it settles.
    @Test
    fun `every move on Settings ends in the page as it settles, and is kept frame by frame`() {
        stage.setUp()
        stage.open("home")
        val kept = mutableListOf<Int>()
        stage.press(Key.RB)
        kept += stage.strip("section-Activity-to-Settings-by-RB") { stage.send(Key.RB) }.size
        kept += stage.strip("section-Settings-to-Activity-by-LB") { stage.send(Key.LB) }.size
        stage.press(Key.RB); moveTo("Server")
        kept += stage.strip("highlight-one-row-down") { stage.send(Key.DOWN) }.size
        kept += stage.strip("part-Emulators-opening") { stage.send(Key.A) }.size
        kept += stage.strip("part-Emulators-closing") { stage.send(Key.B) }.size
        openPart("More"); moveTo("Sign out")
        kept += stage.strip("warning-opening") { stage.send(Key.A) }.size
        assertNotNull(warning())
        kept += stage.strip("warning-closing") { stage.send(Key.B) }.size
        assertNull(warning())
        assertTrue(kept.all { it >= 2 }, "a move left no frames: $kept")
    }

    // UX-SET-47, UX-ALL-17, UX-ALL-23, UX-ALL-02
    @Test
    fun `LB leads from Settings to Activity and to Home, RB back, and Settings is come back to with the highlight where it stood`() {
        arrive()
        moveTo("Appearance")
        stage.press(Key.RB)
        assertEquals(true, stage.thing("Settings").selected, "RB on the last tab left Settings"); assertTrue(onRow("Appearance"))
        stage.press(Key.LB)
        assertEquals(listOf(false, true, false), listOf("Home", "Activity", "Settings").map { stage.thing(it).selected }, "LB did not lead to Activity")
        assertEquals(0, rowsNamed("Appearance").size, "the rows of Settings are still on the page")
        stage.press(Key.RB)
        assertEquals(true, stage.thing("Settings").selected)
        assertTrue(onRow("Appearance"), "back on Settings the highlight is on '${on()}'")
        stage.press(Key.LB, 2)
        assertEquals(true, stage.thing("Home").selected, "LB twice did not lead to Home")
        stage.press(Key.RB, 2)
        assertEquals(true, stage.thing("Settings").selected)
        // A tap on a tab does the same.
        stage.tap("Activity")
        assertEquals(true, stage.thing("Activity").selected, "a tap on Activity did not lead there")
    }

    // UX-SET-49
    @Test
    fun `inside a part LB, RB, X, Y, Select and Start do nothing`() {
        arrive()
        for (part in listOf("Emulators", "Appearance", "More")) {
            openPart(part)
            val before = stage.describe()
            for (key in listOf(Key.LB, Key.RB, Key.X, Key.Y, Key.SELECT, Key.START)) { stage.press(key); assertEquals(before, stage.describe(), "$key did something inside $part") }
            stage.press(Key.B)
        }
    }

    // UX-SET-10, UX-SET-13, UX-SET-14, UX-SET-44, UX-SET-50
    @Test
    fun `A, Enter or a tap flips Save states and Show Disko, and the row says On or Off`() {
        arrive()
        openPart("Emulators")
        moveTo("Save states"); stage.press(Key.A)
        assertEquals("Save states Off", row("Save states").words); assertFalse(stage.engine.statesOn)
        assertTrue(onRow("Save states"), "the highlight left the row that was pressed: '${on()}'")
        stage.press(Key.ENTER)
        assertEquals("Save states On · all supported emulators", row("Save states").words); assertTrue(stage.engine.statesOn)
        moveTo("Disko"); stage.press(Key.A); assertTrue(onRow("Show Disko"), "Disko's page opens on '${on()}'")
        stage.press(Key.A); assertEquals("Show Disko Off", row("Show Disko").words); assertTrue(stage.engine.store.flag("openOff"), "Disko still comes up over emulators")
        stage.press(Key.B); assertTrue(onRow("Disko"), "B left Disko's page for '${on()}'"); assertEquals("Disko Off · saves still sync Open", row("Disko").words)
        stage.picture("set-up-Emulators-off")
        stage.tap(row("Disko")); stage.tap(row("Show Disko"))
        assertEquals("Show Disko On", row("Show Disko").words); assertFalse(stage.engine.store.flag("openOff")); stage.press(Key.B); stage.settle()
        assertEquals("Disko On · while an emulator is open Open", row("Disko").words)
        stage.tap(row("Save states"))
        assertEquals("Save states Off", row("Save states").words)
    }

    // UX-SET-14
    @Test
    fun `Disko's page holds his five choices, each changed by left and right or a tap, kept at once, and in step with where he was dragged`() {
        for (shape in listOf("dark", "light")) {
            if (shape == "light") { stage.press(Key.B, 4); stage.open("settings", light = true) } else arrive()
            openPart("Emulators"); moveTo("Disko"); stage.press(Key.A)
            assertEquals(listOf("Disko", "Back", "Disko"), bar()); assertEquals("B Emulators", stage.thing("Back").words, "Back names a page it does not lead to")
            if (shape == "dark") assertEquals(listOf("Show Disko On", "Side", "Starts as Disko", "Size Medium", "Transparency Medium"), said())
            stage.picture("disko-page-$shape")
        }
        stage.press(Key.B, 4); stage.open("settings"); openPart("Emulators"); moveTo("Disko"); stage.press(Key.A)
        val store = stage.engine.store
        fun chosen(name: String) = stage.inside(row(name)).single { it.selected == true }.described
        moveTo("Side"); assertEquals("Right", chosen("Side")); stage.press(Key.LEFT); assertEquals("Left", chosen("Side")); assertTrue(store.flag("diskoLeft"))
        // Dragged across over a game, the row says so.
        store.setFlag("diskoLeft", false); stage.settle(2_000); assertEquals("Right", chosen("Side"))
        moveTo("Starts as"); stage.press(Key.RIGHT); assertEquals("Edge strip", chosen("Starts as")); assertEquals("Starts as Edge strip", row("Starts as").words); assertTrue(store.flag("diskoTucked"))
        moveTo("Size"); stage.press(Key.RIGHT); assertEquals("Size Large", row("Size").words); stage.press(Key.RIGHT); assertEquals("Large", chosen("Size")); stage.press(Key.LEFT, 2); assertEquals("Small", chosen("Size")); assertEquals("0", store.text("diskoSize"))
        moveTo("Transparency"); stage.tap(stage.inside(row("Transparency")).single { it.described == "High" }); assertEquals("Transparency High", row("Transparency").words); assertEquals("2", store.text("diskoClear"))
        stage.picture("disko-page-changed")
        stage.press(Key.UP); stage.press(Key.B); assertTrue(onRow("Disko")); stage.press(Key.B); assertTrue(onRow("Emulators"))
    }

    // UX-SET-15, UX-SET-16, UX-SET-45, UX-SET-50
    @Test
    fun `on Earlier saves right is plus and left is minus through 5, 10, 20 and 50, with minus dimmed at 5 and plus at 50`() {
        stage.setUp()
        stage.engine.versionsKept = 5
        stage.open("settings")
        openPart("Emulators")
        moveTo("Earlier saves")
        fun dimmed() = stage.inside(row("Earlier saves")).map { it.described to it.dimmed }
        assertEquals("Earlier saves kept for each game 5", row("Earlier saves").words); assertEquals(listOf("Minus" to true, "Plus" to false), dimmed())
        stage.press(Key.LEFT); assertEquals(5, stage.engine.versionsKept); assertNull(warning(), "left at 5 asked something")
        for (next in listOf(10, 20, 50)) {
            stage.press(Key.RIGHT)
            assertEquals("Earlier saves kept for each game $next", row("Earlier saves").words); assertEquals(next, stage.engine.versionsKept)
            assertEquals(listOf("Minus" to false, "Plus" to (next == 50)), dimmed())
            assertTrue(onRow("Earlier saves"), "the highlight left the row: '${on()}'")
        }
        stage.press(Key.RIGHT); assertEquals(50, stage.engine.versionsKept)
        stage.picture("set-up-Emulators-50")
        // A on the row presses nothing: it has minus and plus, and they answer to left and right.
        stage.press(Key.A); assertEquals(50, stage.engine.versionsKept); assertNull(warning())
        // A tap on plus is right.
        stage.engine.versionsKept = 5; stage.step(1_600); stage.settle()
        stage.tap(stage.inside(row("Earlier saves")).single { it.described == "Plus" })
        assertEquals(10, stage.engine.versionsKept); assertEquals("Earlier saves kept for each game 10", row("Earlier saves").words)
    }

    // UX-SET-35, UX-SET-36, UX-SET-38, UX-SET-41, UX-SET-62, UX-ALL-38, UX-ALL-39
    @Test
    fun `a smaller number of earlier saves asks once, naming the number, with the row as it was, and not again until the part was left`() {
        stage.setUp()
        stage.engine.versionsKept = 20
        stage.open("settings")
        openPart("Emulators")
        moveTo("Earlier saves")
        val behind = stage.colorIn(row("Save states").bounds, across = 0.3f, down = 0.1f)
        stage.press(Key.LEFT)
        val up = assertNotNull(warning(), "left on Earlier saves did not ask first")
        assertEquals(listOf("Keep 10?", "Earlier saves beyond 10 for each game are cleared from this device. Your saves stay.", "B", "Cancel", "Keep fewer"), textsIn(up))
        assertEquals(20, stage.engine.versionsKept); assertEquals("Earlier saves kept for each game 20", row("Earlier saves").words, "the row shows another number while the warning is up")
        assertEquals("B Cancel", on(), "Cancel is not highlighted first")
        // In the middle of the page, the page behind it dimmed, the act in red.
        assertTrue(kotlin.math.abs(up.bounds.center.x - stage.screen.center.x) < 4f && kotlin.math.abs(up.bounds.center.y - stage.screen.center.y) < stage.screen.height * 0.08f, "the warning is not in the middle: " + up.bounds.box())
        val dimmed = stage.colorIn(row("Save states").bounds, across = 0.3f, down = 0.1f)
        assertTrue(dimmed.first + dimmed.second + dimmed.third < behind.first + behind.second + behind.third, "the page behind the warning is not dimmed: $behind, then $dimmed")
        assertTrue(stage.colorIn(stage.thing("Keep fewer").bounds, across = 0.08f).let { (r, g, b) -> r > 160 && g < 130 && b < 130 }, "Keep fewer is not red")
        assertEquals(emptyList(), LayoutChecks.all(stage, within = up))
        stage.picture("warning-Keep-fewer")
        // B is Cancel: nothing changes.
        stage.press(Key.B)
        assertNull(warning()); assertEquals(20, stage.engine.versionsKept)
        // Not confirmed, it asks again; the highlight cannot leave the warning; Keep fewer goes one step down.
        moveTo("Earlier saves")
        stage.press(Key.LEFT); assertNotNull(warning(), "after Cancel, minus no longer asks")
        stage.press(Key.UP); stage.press(Key.DOWN); stage.press(Key.LEFT)
        assertEquals("B Cancel", on(), "the highlight left the warning")
        stage.press(Key.RIGHT); assertEquals("Keep fewer", on())
        stage.press(Key.A)
        assertNull(warning()); assertEquals(10, stage.engine.versionsKept); assertEquals("Earlier saves kept for each game 10", row("Earlier saves").words)
        // While the player stays in the part, minus does not ask again.
        moveTo("Earlier saves")
        stage.press(Key.LEFT)
        assertNull(warning(), "minus asked a second time in one visit"); assertEquals(5, stage.engine.versionsKept)
        // After the part was left, it asks again.
        stage.press(Key.B); openPart("Emulators"); moveTo("Earlier saves")
        stage.press(Key.RIGHT); assertEquals(10, stage.engine.versionsKept); assertNull(warning(), "plus asked something")
        stage.press(Key.LEFT)
        assertNotNull(warning(), "after the part was left, minus did not ask again"); assertEquals(10, stage.engine.versionsKept)
    }

    // UX-SET-48, UX-SET-24, UX-SET-25, UX-SET-50, UX-SET-03
    @Test
    fun `on Theme and on Color left and right move the choice, A takes the next one and begins again after the last, the look changes at once, and a tap chooses as well`() {
        arrive()
        openPart("Appearance")
        fun theme() = stage.inside(row("Theme")).single { it.selected == true }.described
        fun color() = stage.inside(row("Color")).filter { it.selected == true }.map { it.described }
        fun ground() = stage.colorIn(stage.screen, across = 0.5f, down = 0.97f).let { it.first + it.second + it.third }
        assertTrue(onRow("Theme")); assertEquals("Dark", theme())
        val dark = ground()
        stage.press(Key.LEFT); assertEquals("Dark", theme())
        stage.press(Key.RIGHT)
        assertEquals("Light", theme()); assertFalse(Px.dark); assertTrue(ground() > dark + 200, "the page did not turn light at once")
        assertTrue(onRow("Theme"), "the highlight left Theme: '${on()}'")
        stage.picture("set-up-Appearance-light")
        stage.press(Key.RIGHT); assertEquals("Light", theme())
        // A takes the other one.
        stage.press(Key.A); assertEquals("Dark", theme()); assertTrue(Px.dark); stage.press(Key.A); assertEquals("Light", theme())
        stage.press(Key.LEFT); assertEquals("Dark", theme()); assertTrue(Px.dark)
        moveTo("Color")
        val names = stage.inside(row("Color")).map { it.described }
        stage.press(Key.LEFT); assertEquals(listOf(names[0]), color())
        for (at in 1..7) { stage.press(Key.RIGHT); assertEquals(listOf(names[at]), color()); assertEquals(Px.Accents[at], Px.picked) }
        stage.press(Key.RIGHT); assertEquals(listOf(names[7]), color())
        // A goes on to the next, and from the last to the first.
        stage.press(Key.A); assertEquals(listOf(names[0]), color()); stage.press(Key.A); assertEquals(listOf(names[1]), color()); stage.press(Key.LEFT, 2); stage.press(Key.RIGHT, 7)
        assertTrue(onRow("Color"), "the highlight left Color: '${on()}'")
        stage.press(Key.LEFT, 4); assertEquals(listOf(names[3]), color())
        // By touch.
        stage.tap(stage.inside(row("Color"))[5]); assertEquals(listOf(names[5]), color()); assertEquals(Px.Accents[5], Px.picked)
        stage.tap("Light"); assertEquals("Light", theme()); assertFalse(Px.dark)
        // The row among the seven says the look that was chosen.
        stage.press(Key.B)
        assertEquals("Appearance Light", row("Appearance").words)
    }

    // UX-SET-21, UX-SET-19, UX-ALL-23
    @Test
    fun `Change on Address opens the server page with Use another and leads back to Server, and Open on Server website opens the browser`() {
        stage.setUp()
        stage.open("settings")
        openPart("Server")
        moveTo("Address"); stage.press(Key.A)
        assertTrue(stage.has("SERVER") && !stage.has("Next") && listOf("Connected", "server.test", "Use another").all { want -> stage.words().any { it.text == want } }, "Change did not open the server step with the connected server:\n" + stage.describe())
        stage.picture("set-up-Server-step"); assertTrue("Use another" in on(), on())
        // Another server: it asks as Sign out does, Cancel changes nothing, and after it the two ways to a server are there.
        stage.press(Key.A); assertEquals("Sign out?", warning()?.described); stage.press(Key.B); assertNull(warning()); assertTrue(stage.engine.store.paired)
        stage.press(Key.B)
        assertEquals(listOf("Disko", "Back", "Server"), bar(), "leaving the server step did not lead back to Server")
        assertTrue(onRow("Address"), "back on Server the highlight is on '${on()}'")
        moveTo("Server website"); stage.press(Key.A)
        val opened = assertNotNull(started(), "Open on Server website started nothing")
        assertEquals(Intent.ACTION_VIEW, opened.action); assertEquals("http://server.test", opened.dataString)
        assertEquals(listOf("Disko", "Back", "Server"), bar(), "the website opened inside the app")
        moveTo("Address"); stage.press(Key.A); stage.press(Key.A); stage.press(Key.RIGHT); stage.press(Key.A); stage.until("the app has signed out") { !stage.engine.store.paired }; stage.settle(800)
        assertTrue(stage.has("I HAVE A SERVER") || stage.words().any { it.text == "I HAVE A SERVER" }, "after Sign out the two ways to a server are not there:\n" + stage.describe()); stage.picture("another-Server")
        stage.press(Key.B); assertEquals(listOf("Disko", "Back", "Server"), bar()); assertEquals("Address Not connected Connect", said().single())
    }

    // UX-SET-63, UX-SET-51, UX-ALL-36
    @Test
    fun `with no server connected the bottom card shows Server and Not connected with the red mark, then Not synced and Connect your server, and Connect`() {
        stage.fresh()
        stage.open("settings", Size.DUO)
        val card = assertNotNull(stage.card(), "no card is up while no server is connected")
        stage.picture("fresh-card")
        assertTrue(stage.ink(stage.drawn(), card.bounds) { r, g, b -> r > 160 && g < 90 && b < 90 } > 50, "the card carries no red mark")
        // Left to right: what it is about and how it stands, the two lines, the button with its letter.
        assertEquals(listOf("Server", "Not connected", "Not synced", "Connect your server", "X", "Connect"), textsIn(card))
    }

    // UX-SET-53, UX-SET-63, UX-SET-52, UX-ALL-18
    @Test
    fun `with no server connected, X or a tap on the card's Connect and A on the row's Connect all open the server step`() {
        stage.fresh()
        stage.open("settings", Size.DUO)
        assertNotNull(stage.card(), "no card is up while no server is connected")
        // X on the card, from the seven rows and from inside Server, and A on the row: the same step.
        stage.press(Key.X)
        assertTrue(stage.has("SERVER"), "X on the seven rows did not open the server step:\n" + stage.describe())
        stage.press(Key.B)
        assertEquals(7, rows().size, "B on the server step did not lead back to the seven rows")
        openPart("Server")
        // The row says it with the same button: no card beside it, and X does nothing.
        stage.settle(600); val again = { stage.card()?.let { "Connect your server" in textsIn(it) } == true }
        assertFalse(again(), "a card says what the row says")
        moveTo("Address"); stage.press(Key.A)
        assertTrue(stage.has("SERVER"), "Connect on Address did not open the server step:\n" + stage.describe())
        stage.press(Key.B)
        assertTrue(onRow("Address"), "back on Server the highlight is on '${on()}'")
        // In More the row Sign out has the button. And a tap on the card's button, on the first page.
        stage.press(Key.B); openPart("More"); assertEquals("Sign out Not connected Connect", row("Sign out").words); stage.settle(600); assertFalse(again()); stage.picture("fresh-More-Duo")
        moveTo("Sign out"); stage.press(Key.A); assertTrue(stage.has("SERVER") && Warnings.up == null, "Connect on Sign out did not open the server page:\n" + stage.describe()); stage.press(Key.B); stage.press(Key.B); stage.settle(600)
        stage.tap("Connect")
        assertTrue(stage.has("SERVER"), "a tap on Connect did not open the server step:\n" + stage.describe())
    }

    @Test
    fun `a device the server refuses is not connected on every page, and Connect asks for a code of that server, after which all is as before`() {
        val made = "http://192.0.2.7:8080"; var approved = false; val wrong = mutableListOf<String>()
        io.github.anakin06labs.pixelrelay.app.LocalWeb { _, address, _ ->
            when (address.substringAfter("://").substringAfter('/')) {
                "api/heartbeat" -> io.github.anakin06labs.pixelrelay.app.LocalWeb.heartbeat("5.5.2")
                "api/auth/device/init" -> 201 to """{"device_code":"secret","user_code":"KQ7M","verification_path_complete":"/pair?user_code=KQ7M","expires_in":600,"interval":1}"""
                "api/auth/device/token" -> if (approved) 200 to """{"access_token":"rmm_made_up","device_id":"this-device","scopes":["roms.read","assets.write"]}""" else 400 to """{"detail":"authorization_pending"}"""
                else -> 404 to ""
            }
        }.forEveryAddress().use { web ->
            for (size in Size.entries) {
                approved = false; stage.setUp(); stage.engine.store.serverUrl = made; stage.server.trouble = { if (approved) null else io.github.anakin06labs.pixelrelay.core.HttpResponse(401, ByteArray(0)) }
                stage.engine.sync(); stage.until("the server refuses the device") { stage.engine.standing == io.github.anakin06labs.pixelrelay.app.LookEnd.REFUSED && !stage.engine.snapshot.value.running }
                /** The page with the code, for the server that is known. */
                fun code(from: String) {
                    runCatching { stage.until("the code", 10) { stage.settle(200); stage.has("KQ7M") || stage.words().any { it.text == "KQ7M" } } }.onFailure { wrong += "$size, $from: no code is shown:\n" + stage.describe(); return }
                    if (stage.words().any { it.text == "Connected" }) wrong += "$size, $from: the page says Connected"
                    if (stage.words().none { it.text == "192.0.2.7:8080" }) wrong += "$size, $from: the server is not named"
                    if (stage.highlighted()?.name?.contains("Open") != true && stage.highlighted()?.words?.contains("KQ7M") != true) wrong += "$size, $from: the highlight is on '${on()}'"
                }
                stage.open("home", size); stage.settle(1_000)
                val card = stage.card(); if (card == null || "Not connected" !in textsIn(card)) wrong += "$size: Home's card is '${card?.name}'"
                stage.press(Key.X); code("Connect on Home"); stage.picture("refused-code"); wrong += LayoutChecks.laidOut(stage).map { "$size, the code: $it" }
                stage.press(Key.B); if (stage.words().any { it.text == "KQ7M" }) wrong += "$size: B did not leave the code"
                stage.press(Key.RB, 2); stage.settle(2_000)
                if (row("Server").words != "Server Not connected" || markOf(row("Server")) == null) wrong += "$size: Settings says '${row("Server").words}'"
                openPart("Server"); stage.settle(1_000); stage.picture("refused-server"); wrong += LayoutChecks.laidOut(stage).map { "$size, Server: $it" }
                // The server is known: what is of it stays, and one row connects it again.
                if (said() != listOf("Server Not connected Connect", "Address 192.0.2.7:8080 Change", "Server website Open", "Devices The server no longer accepts this device")) wrong += "$size: Server holds ${said()}"
                // Change is for another server: the app signs out first, and asks.
                moveTo("Address"); stage.press(Key.A); if (Warnings.up?.warning?.heading != "Sign out?") wrong += "$size: Change leads to ${Warnings.up?.warning?.heading}:\n" + stage.describe(); stage.press(Key.B); if (stage.engine.store.serverUrl != made) wrong += "$size: B signed out"
                if (stage.card()?.let { "Connect your server" in textsIn(it) } == true) wrong += "$size: a card says what the row says"
                stage.press(Key.B); openPart("More"); stage.settle(600)
                // To leave this server for another, Sign out stays; its row has no Connect, so the card does.
                if (!row("Sign out").words.endsWith("Sign out")) wrong += "$size: More says '${row("Sign out").words}'"
                if (stage.card()?.let { "Connect your server" in textsIn(it) } != true) wrong += "$size: no card in More"
                stage.press(Key.B); openPart("Server"); moveTo("Server"); stage.press(Key.A); code("Connect in Settings")
                approved = true
                runCatching { stage.until("the page says that it is connected", 15) { stage.settle(300); stage.words().any { it.text == "Connected" } } }.onFailure { wrong += "$size: approved, and the page is:\n" + stage.describe() }
                stage.press(Key.B); stage.settle(2_000); if (said().firstOrNull() != "Address 192.0.2.7:8080 Change") wrong += "$size: approved, and Server holds ${said()}"
                stage.until("the saves are looked at again") { stage.engine.sync(); !stage.engine.snapshot.value.running && stage.engine.standing == io.github.anakin06labs.pixelrelay.app.LookEnd.FINE }
                stage.settle(1_000); if (stage.card()?.let { "Not connected" in textsIn(it) } == true) wrong += "$size: approved, and the card is still up"
                if (web.asked.count { it.endsWith("device/init") } > 2 * (size.ordinal + 1)) wrong += "$size: more codes were asked for than Connect was pressed: ${web.asked}"
                stage.close()
            }
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    @Test
    fun `setup opened again while the server refuses this device does not call it connected, and does not go on with it`() {
        for (size in Size.entries) {
            stage.setUp(); stage.server.trouble = { io.github.anakin06labs.pixelrelay.core.HttpResponse(401, ByteArray(0)) }
            stage.engine.sync(); stage.until("the server refuses the device") { stage.engine.refused && !stage.engine.snapshot.value.running }
            stage.open("home", size) { putExtra("setupPage", io.github.anakin06labs.pixelrelay.app.SetupSteps.SERVER) }; stage.settle(1_500); stage.picture("refused-setup")
            assertTrue(stage.has("ROMM SERVER"), stage.describe()); assertTrue(stage.words().none { it.text == "Connected" }, "$size: setup says Connected")
            assertTrue(stage.things().filter { it.name == "Next" }.all { it.dimmed || !it.pressable }, "$size: Next is lit"); stage.close()
        }
    }

    @Test
    fun `the server page asks for a code only after Connect was pressed, and leaves it when the server takes this device again`() {
        io.github.anakin06labs.pixelrelay.app.LocalWeb { _, address, _ ->
            when (address.substringAfter("://").substringAfter('/')) {
                // The rest of the network, which the page looks through, has no server.
                "api/heartbeat" -> if ("192.0.2.7" !in address) 404 to "" else io.github.anakin06labs.pixelrelay.app.LocalWeb.heartbeat("5.5.2")
                "api/auth/device/init" -> 201 to """{"device_code":"secret","user_code":"KQ7M","verification_path_complete":"/pair?user_code=KQ7M","expires_in":600,"interval":1}"""
                "api/auth/device/token" -> 400 to """{"detail":"authorization_pending"}"""
                else -> 404 to ""
            }
        }.forEveryAddress().use { web ->
            fun codes() = web.asked.count { it.endsWith("device/init") }
            stage.setUp(); stage.engine.store.serverUrl = "http://192.0.2.7:8080"; var refused = false
            stage.server.trouble = { if (refused) io.github.anakin06labs.pixelrelay.core.HttpResponse(401, ByteArray(0)) else null }
            fun look() { stage.engine.sync(); stage.until("the look is over") { !stage.engine.snapshot.value.running }; stage.settle(1_500) }
            // The page is open as the server stops taking the device: it says so, and asks for nothing.
            stage.open("settings"); openPart("Server"); stage.press(Key.A); assertTrue(stage.words().any { it.text == "Connected" }, stage.describe())
            refused = true; look(); assertTrue(stage.words().none { it.text == "Connected" }, "the page still says Connected"); assertEquals(0, codes(), "a code was asked for that nobody pressed for")
            // Connect, and the server takes the device again before the code is approved.
            stage.press(Key.B); stage.settle(1_500); moveTo("Server"); stage.press(Key.A); stage.until("the code") { stage.settle(200); stage.words().any { it.text == "KQ7M" } }; assertEquals(1, codes())
            refused = false; look(); assertTrue(stage.words().none { it.text == "KQ7M" } && stage.words().any { it.text == "Connected" }, stage.describe())
        }
    }

    // UX-SET-11, UX-SET-12, UX-ALL-23
    @Test
    fun `App storage is always the first row of Emulators, unlocked or not needed with nothing to press`() {
        for ((words, scene) in listOf("App storage Not needed" to { stage.setUp(unlocked = false, emulators = listOf("retroarch" to "RetroArch")) }, "App storage Unlocked" to { stage.unlockNow() })) {
            scene(); stage.open("settings"); openPart("Emulators"); assertEquals(words, said().first()); stage.picture("app-storage-" + words.substringAfterLast(' '))
            moveTo("App storage"); val before = stage.describe(); stage.press(Key.A); assertEquals(before, stage.describe(), "A on '$words' did something")
        }
    }

    // UX-SET-22, UX-SET-57, UX-SET-55, UX-ALL-23
    @Test
    fun `Change opens the folder browser in that folder and under its name, Choose opens it as Add folder, and Set up game library opens by itself and leads back to Games`() {
        stage.setUp()
        stage.open("settings")
        openPart("Games")
        for ((name, called) in listOf(stage.games.name to stage.games.name, "Add folder" to "Add folder")) {
            moveTo(name); stage.press(Key.A)
            assertEquals(listOf("Disko", "Back", called), bar().take(2) + bar().last(), "'$name' did not open the folder browser")
            // Opened inside a folder, B goes up one: there Back names no page.
            assertEquals(if (name == "Add folder") "B Settings" else "B", stage.thing("Back").words)
            stage.picture("set-up-browser-" + name.replace(' ', '-'))
            // B goes up from the folder, one after another, to the places and out.
            repeat(12) { if (bar().last() == called) stage.press(Key.B) }
            assertEquals(listOf("Disko", "Back", "Games"), bar(), "B in the folder browser did not lead back to Games")
            assertTrue(onRow(name), "back on Games the highlight is on '${on()}'")
        }
        moveTo("Set up game library"); stage.press(Key.A)
        assertTrue(stage.has("SET UP GAME LIBRARY"), "Open did not open Set up game library:\n" + stage.describe())
        stage.press(Key.B)
        assertEquals(listOf("Disko", "Back", "Games"), bar(), "leaving that page did not lead back to Games")
        assertTrue(onRow("Set up game library"), "back on Games the highlight is on '${on()}'")
    }

    // UX-SET-26, UX-SET-29
    @Test
    fun `Allow on each permission opens Android's own screen for it, and one that was allowed says so in its place`() {
        stage.fresh()
        stage.open("settings")
        openPart("Permissions")
        val screens = mapOf(
            "Files" to android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, "Background" to android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            "Notifications" to "android.content.pm.action.REQUEST_PERMISSIONS", "Over other apps" to android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            "Usage access" to android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS,
        )
        for ((name, action) in screens) {
            moveTo(name); stage.press(Key.A)
            assertEquals(action, started()?.action, "Allow on $name")
            assertTrue(onRow(name), "after Allow on $name the highlight is on '${on()}'")
        }
        // Back in the app, an allowed row says so in its place, and the highlight is still on it.
        stage.allow(files = false, background = false, notifications = false, overApps = false, usage = true)
        stage.step(2_000); stage.settle()
        assertEquals(listOf("Allow", "Allow", "Allow", "Allow", "Allowed"), rows().map { textsIn(it).last() }); assertTrue(onRow("Usage access"), on())
        assertNotNull(stage.highlighted(), "after its row went, the highlight is on nothing")
        stage.press(Key.B)
        assertEquals("Permissions 4 to allow", row("Permissions").words)
    }

    // UX-SET-30
    @Test
    fun `Open on Setup runs setup again, and nothing is erased`() {
        stage.setUp()
        stage.open("settings")
        openPart("More")
        moveTo("Setup"); stage.press(Key.A)
        assertTrue(stage.words().any { Regex("\\d of 6").matches(it.text) }, "setup did not open:\n" + stage.describe())
        stage.picture("set-up-Setup-again")
        assertTrue(stage.engine.store.paired, "the server was forgotten")
        assertEquals(listOf(stage.games.path), stage.engine.library.romsRoots.map { it.path }, "the games folder was forgotten")
        assertTrue(File(stage.saves, "retroarch/mGBA/Game.srm").isFile && File(stage.games, "gba/Game.gba").isFile)
    }

    // PR-SETUP-1.14, PR-SYNC-1.1, UX-SWEL-11
    @Test
    fun `Setup opened again is a page and not a state of the app - sync goes on, B leads back, and closed there the app opens on Home`() {
        stage.setUp(); val store = stage.engine.store
        // As a handheld that was set up before the app kept which server its first sync went through with.
        store.setText(io.github.anakin06labs.pixelrelay.app.SetupSession.SYNCED_WITH, ""); val app = RuntimeEnvironment.getApplication()
        fun openSetup() { openPart("More"); moveTo("Setup"); stage.press(Key.A); assertTrue(stage.words().any { it.text == "YOU SAVE" }, "setup did not open at its first page:\n" + stage.describe()) }
        stage.open("settings"); openSetup()
        // A save written while it is open goes up as at any other time.
        assertTrue(store.setupDone, "the press undid the setup"); stage.play("Game", 5, 77)
        // The handheld restarts, or Android ends the app: the service starts, which is what syncs.
        while (shadowOf(app).nextStartedService != null) Unit
        runCatching { io.github.anakin06labs.pixelrelay.app.SyncService.ensureRunning(app) }
        assertEquals(io.github.anakin06labs.pixelrelay.app.SyncService::class.java.name, shadowOf(app).nextStartedService?.component?.className, "sync is not started while Setup was left open")
        // B leads back to Settings.
        stage.press(Key.B); stage.settle(500); assertEquals(7, rows().size, "B on Welcome did not lead back to Settings:\n" + stage.describe())
        // Closed in the middle of it, the app opens on Home the next time.
        openSetup(); stage.press(Key.A); stage.settle(500); stage.open("home"); assertEquals(true, stage.thing("Home").selected, "the app opened in setup:\n" + stage.describe())
        // The same with no server connected: looked at and left again.
        stage.engine.disconnect(); stage.open("settings"); openPart("More"); moveTo("Setup"); stage.press(Key.A); stage.settle(500)
        assertTrue(stage.words().any { it.text == "YOU SAVE" }, stage.describe()); stage.press(Key.B); stage.settle(500); assertEquals(7, rows().size, "B on Welcome did not lead back:\n" + stage.describe())
    }

    // UX-SET-31, UX-SET-35, UX-SET-36, UX-SET-38, UX-SET-39, UX-SET-40, UX-SET-62, UX-ALL-38, UX-ALL-39
    @Test
    fun `Sign out asks first with Cancel highlighted and B as Cancel, and only its own red button signs out, and its row then says Not connected with Connect`() {
        stage.setUp()
        stage.open("settings")
        openPart("More")
        val rowsBefore = said()
        moveTo("Sign out"); stage.press(Key.A)
        val up = assertNotNull(warning(), "A on Sign out did not ask first")
        assertEquals(listOf("Sign out?", "The app forgets the server. Your saves, games and earlier saves stay.", "B", "Cancel", "Sign out"), textsIn(up))
        assertEquals("B Cancel", on(), "Cancel is not highlighted first")
        assertTrue(stage.colorIn(stage.thing("Sign out").bounds, across = 0.08f).let { (r, g, b) -> r > 160 && g < 130 && b < 130 }, "Sign out is not red")
        assertEquals(emptyList(), LayoutChecks.all(stage, within = up))
        stage.picture("warning-Sign-out")
        // A second press of A is Cancel, not the act: nothing is confirmed by pressing twice.
        stage.press(Key.A)
        assertNull(warning()); assertTrue(stage.engine.store.paired, "pressing A twice signed out")
        // B is Cancel.
        moveTo("Sign out"); stage.press(Key.A); assertNotNull(warning()); stage.press(Key.B)
        assertNull(warning()); assertTrue(stage.engine.store.paired, "B signed out")
        // While it is up, no button of the controller does what it does on the page under it.
        moveTo("Sign out"); stage.press(Key.A)
        for (key in listOf(Key.LB, Key.RB, Key.X, Key.Y, Key.START, Key.SELECT, Key.UP, Key.DOWN, Key.LEFT)) stage.press(key)
        assertNotNull(warning(), "a button of the controller closed the warning"); assertEquals("B Cancel", on())
        // A tap beside it does nothing.
        stage.tap(row("Setup")); assertNotNull(warning(), "a tap beside the warning closed it")
        // The finger put the highlight away: the next keys bring it back inside the warning, and right leads to the act.
        val walked = mutableListOf<String>()
        repeat(4) { if (on() != "Sign out") { stage.press(Key.RIGHT); walked += on() } }
        assertEquals("Sign out", on(), "right did not lead to Sign out: $walked")
        stage.press(Key.A)
        stage.until("the server is forgotten") { !stage.engine.store.paired }
        stage.step(2_000); stage.settle()
        assertNull(warning())
        assertEquals(listOf("Disko", "Back", "More"), bar().take(3), "after Sign out the app left More")
        assertEquals(rowsBefore.map { if (it.startsWith("Sign out")) "Sign out Not connected Connect" else it }, said())
        assertNull(stage.card(), "a card says what the row says")
        stage.picture("signed-out-More")
        // The saves, the games and the earlier saves stay.
        assertTrue(File(stage.saves, "retroarch/mGBA/Game.srm").isFile && File(stage.games, "gba/Game.gba").isFile)
        assertEquals(listOf(stage.games.path), stage.engine.library.romsRoots.map { it.path })
        stage.press(Key.B)
        assertEquals("Server Not connected", row("Server").words); stage.settle(600)
        assertTrue(textsIn(assertNotNull(stage.card(), "no card is up after Sign out")).containsAll(listOf("Not synced", "Connect your server", "Connect")))
    }

    // UX-SET-32, UX-SET-35, UX-SET-37, UX-SET-38, UX-SET-39, UX-SET-62
    @Test
    fun `Reset app asks first, naming what the app forgets and what stays, and Cancel, B or a second press of A reset nothing`() {
        stage.setUp()
        stage.open("settings", Size.DUO, light = true)
        openPart("More")
        moveTo("Reset app"); stage.press(Key.A)
        val up = assertNotNull(warning(), "A on Reset app did not ask first")
        assertEquals(listOf("Reset app?", "The app forgets the server, the folders, Unlock and the earlier saves it kept. Your saves and games stay.", "B", "Cancel", "Reset"), textsIn(up))
        assertEquals("B Cancel", on(), "Cancel is not highlighted first")
        assertTrue(stage.colorIn(stage.thing("Reset").bounds, across = 0.08f).let { (r, g, b) -> r > 160 && g < 130 && b < 130 }, "Reset is not red")
        assertTrue(kotlin.math.abs(up.bounds.center.x - stage.screen.center.x) < 4f, "the warning is not in the middle: " + up.bounds.box())
        assertEquals(emptyList(), LayoutChecks.all(stage, within = up))
        stage.picture("warning-Reset")
        stage.press(Key.A)
        assertNull(warning()); assertTrue(stage.engine.store.paired && stage.engine.store.setupDone, "pressing A twice erased")
        moveTo("Reset app"); stage.press(Key.A); assertNotNull(warning()); stage.press(Key.B)
        assertNull(warning()); assertTrue(stage.engine.store.paired && stage.engine.store.setupDone, "B erased")
        moveTo("Reset app"); stage.press(Key.A); assertNotNull(warning()); stage.tap("B Cancel")
        assertNull(warning()); assertTrue(stage.engine.store.paired && stage.engine.store.setupDone, "a tap on Cancel erased")
        assertEquals(listOf("Disko", "Back", "More"), bar())
    }

    // PR-SETUP-5.3, UX-SET-37
    @Test
    fun `Reset app takes the server, the folders, Unlock and the earlier saves, leaves every save and game as it was, and the app opens at More with Connect`() {
        stage.setUp(); for (byte in 51..53) stage.play("Game", 5, byte, ago = 90_000L - (byte - 51) * 20_000); val app = RuntimeEnvironment.getApplication(); val engine = stage.engine
        fun own() = (stage.games.walkTopDown() + stage.saves.walkTopDown()).filter { it.isFile }.associate { it.path to it.readBytes().toList() }
        val before = own(); assertTrue(before.size > 3); assertTrue(engine.ledger.records().isNotEmpty() && engine.store.paired && engine.library.romsRoots.isNotEmpty() && File(app.noBackupFilesDir, "bridge-key.pem").isFile, "there is nothing to forget")
        assertFalse((stage.games.path + stage.saves.path).startsWith(app.dataDir.path), "the scene keeps its games in the app's own folder"); engine.forgetEverything()
        assertEquals(before, own(), "a save or a game was touched")
        val left = app.dataDir.walkTopDown().filter { it.isFile }.map { it.relativeTo(app.dataDir).invariantSeparatorsPath }.toList(); assertTrue(left.all { it.startsWith("shared_prefs/") || it.startsWith("lib/") }, "left behind: $left")
        // The app as it starts afterward: nothing in mind but what is on the device.
        val anew = Engine.forTest(app); assertFalse(anew.store.paired); assertTrue(anew.library.romsRoots.isEmpty() && anew.store.chosenIds().isEmpty() && anew.ledger.records().isEmpty(), "something is remembered"); assertTrue(anew.store.setupDone && anew.store.flag(Engine.OPEN_MORE))
        assertFalse(io.github.anakin06labs.pixelrelay.app.ProtectedAccess.paired(app), "Unlock was kept")
    }

    // UX-SET-25, UX-ALL-12
    @Test
    fun `each of the eight colors can be told from what it stands on, as a color to pick, as the highlight, as the chosen tab and in a switch, in both looks`() {
        val wrong = mutableListOf<String>()
        fun far(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color) = ((kotlin.math.abs(a.red - b.red) + kotlin.math.abs(a.green - b.green) + kotlin.math.abs(a.blue - b.blue)) * 255).toInt()
        stage.setUp()
        for (light in listOf(false, true)) {
            stage.open("settings", light = light); openPart("Appearance"); val names = stage.inside(row("Color")).map { it.described }
            for ((at, name) in names.withIndex()) {
                stage.tap(stage.inside(row("Color"))[at]); stage.settle(300); val look = (if (light) "light" else "dark") + ", " + name
                for ((what, under) in listOf("the page" to Px.Bg, "a card" to Px.Card, "a switch that is off" to Px.PanelHi)) if (far(Px.Accent, under) < 90) wrong += "$look: the accent on $what differs by ${far(Px.Accent, under)}"
                if (far(Px.Accent, Px.OnAccent) < 200) wrong += "$look: words on it differ by ${far(Px.Accent, Px.OnAccent)}"
                val shot = stage.drawn(); for (one in stage.inside(row("Color"))) if (stage.ink(shot, one.bounds) < 20) wrong += "$look: '${one.described}' cannot be seen among the colors"
                stage.inside(row("Color")).filter { it.selected == true }.map { it.described }.let { if (it != listOf(name)) wrong += "$look: the color shown as chosen is $it" }
            }
            stage.picture("colors-" + if (light) "light" else "dark"); stage.press(Key.B)
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    // UX-ALL-12, UX-ALL-23, UX-SET-38
    @Test
    fun `when a warning closes, by Cancel or by its act, the highlight is on the row it came from`() {
        arrive {stage.engine.versionsKept = 20 }
        val wrong = mutableListOf<String>()
        openPart("More")
        for ((name, key) in listOf("Sign out" to Key.B, "Reset app" to Key.A)) {
            moveTo(name); stage.press(Key.A); assertNotNull(warning(), "A on $name did not ask first")
            stage.press(key)
            assertNull(warning())
            if (!onRow(name)) wrong += "after Cancel on '$name' the highlight is on '${on()}'"
        }
        stage.press(Key.B)
        openPart("Emulators")
        moveTo("Earlier saves"); stage.press(Key.LEFT); assertNotNull(warning()); stage.press(Key.B)
        if (!onRow("Earlier saves")) wrong += "after Cancel on 'Keep fewer?' the highlight is on '${on()}'"
        moveTo("Earlier saves"); stage.press(Key.LEFT); assertNotNull(warning()); stage.press(Key.RIGHT); stage.press(Key.A)
        assertNull(warning()); assertEquals(10, stage.engine.versionsKept)
        if (!onRow("Earlier saves")) wrong += "after 'Keep fewer' the highlight is on '${on()}'"
        stage.picture("after-warning")
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    // UX-SET-33, UX-SET-34, UX-SET-59, UX-SET-61
    @Test
    fun `Open on About opens it with Back to More, its two rows, and the developer tools in a development build alone, and B leads back to More with the highlight on About`() {
        arrive()
        openPart("More")
        moveTo("About"); stage.press(Key.A)
        assertEquals(listOf("Disko", "Back", "About"), bar()); assertEquals("B More", stage.thing("Back").words)
        val version = Engine.appVersion(RuntimeEnvironment.getApplication())
        assertRows(listOf("PixelRelay Version $version", "License GNU GPL version 3", "Developer tools Open"))
        assertEquals(1, rows().count { it.highlighted }, "About opens with the highlight on '${on()}'")
        assertEquals(emptyList(), LayoutChecks.all(stage))
        stage.picture("set-up-About")
        // The rows of the name and of the license have nothing to press.
        for (name in listOf("PixelRelay", "License")) { moveTo(name); val before = stage.describe(); stage.press(Key.A); assertEquals(before, stage.describe(), "A on $name did something"); assertNull(started()) }
        stage.press(Key.LB); stage.press(Key.RB); assertEquals(listOf("Disko", "Back", "About"), bar(), "LB or RB did something on About")
        stage.press(Key.B)
        assertEquals(listOf("Disko", "Back", "More"), bar(), "B on About did not lead back to More")
        assertTrue(onRow("About"), "back on More the highlight is on '${on()}'")
        // In the app users get there are no developer tools, whoever asks for them.
        try {
            io.github.anakin06labs.pixelrelay.app.builtForUsers = true; stage.press(Key.A)
            assertRows(listOf("PixelRelay Version $version", "License GNU GPL version 3"))
            for (page in listOf("developer", "mascots")) { stage.open(page); stage.settle(500); assertFalse(stage.words().any { it.text in setOf("Developer tools", "Test crash", "Playing", "Mascot") }, "$page opened:\n" + stage.describe()) }
        } finally { io.github.anakin06labs.pixelrelay.app.builtForUsers = false }
    }

    /** What was handed to Android for sharing, once the file is made: that takes real time, as the server is asked its version. */
    private fun shared(): Intent? {
        val own = io.github.anakin06labs.pixelrelay.app.Diag.handedAs
        io.github.anakin06labs.pixelrelay.app.Diag.handedAs = { _, file -> assertTrue(file.length() > 0); android.net.Uri.parse("content://logs/" + file.name) }
        try { stage.press(Key.A); return sent() } finally { io.github.anakin06labs.pixelrelay.app.Diag.handedAs = own }
    }
    private fun sent(): Intent? { repeat(200) { started()?.let { return it }; Thread.sleep(100); stage.settle(50) }; return null }

    // UX-SET-86, UX-SET-87, UX-SET-88, UX-SET-59
    @Test
    fun `Help has Questions, which the browser opens, and Logs, which are shared, and B leads back to its row`() {
        arrive(); openPart("Help"); assertRows(listOf("Questions Opens in browser Open", "Logs Share")); assertTrue(onRow("Questions"), "Help opens with the highlight on '${on()}'")
        assertEquals(emptyList(), LayoutChecks.all(stage)); stage.picture("set-up-Help")
        val asked = stage.server.asked.size
        stage.press(Key.A); assertNotNull(started(), "Open started nothing").let { assertEquals(Intent.ACTION_VIEW, it.action); assertEquals("https://github.com/anakin06-labs/PixelRelay/blob/main/docs/HELP.md", it.dataString) }
        assertEquals(asked, stage.server.asked.size, "the app itself asked something"); assertRows(listOf("Questions Opens in browser Open", "Logs Share"))
        moveTo("Logs")
        val sent = shared(); assertEquals(Intent.ACTION_CHOOSER, sent?.action)
        stage.settle(300); assertRows(listOf("Questions Opens in browser Open", "Logs Share"))
        stage.press(Key.B); assertTrue(onRow("Help"), "back from Help the highlight is on '${on()}'")
    }

    // UX-SET-89, UX-SET-90, UX-SET-91
    @Test
    fun `a handheld without a browser, a file being made and one that could not be made are said on the rows of Help`() {
        arrive(); openPart("Help")
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true)
        try { stage.press(Key.A); stage.settle(200); assertEquals("Questions No browser found Open", row("Questions").words); stage.picture("help-no-browser") } finally { shadowOf(RuntimeEnvironment.getApplication()).checkActivities(false) }
        // Where the file would go there is something in the way: it is not made, and Retry makes it once that is gone.
        val share = java.io.File(RuntimeEnvironment.getApplication().cacheDir, "share"); share.deleteRecursively(); share.writeText("in its place")
        moveTo("Logs"); stage.press(Key.A)
        repeat(100) { if ("File not created" !in row("Logs").words) { Thread.sleep(100); stage.settle(50) } }; assertEquals("Logs File not created Retry", row("Logs").words); stage.picture("help-not-made"); assertEquals(emptyList(), LayoutChecks.all(stage))
        assertTrue(share.delete()); assertNotNull(shared(), "Retry shared nothing")
        // Opened again, Help is as it was at first.
        stage.press(Key.B); openPart("Help"); assertRows(listOf("Questions Opens in browser Open", "Logs Share"))
    }

    // UX-SET-42, UX-ALL-06, UX-ALL-07, UX-ALL-08, UX-ALL-09
    @Test
    fun `rows that do not fit scroll up and down, and the row the highlight goes to is brought clear of the bar and of the bottom card`() {
        stage.setUp(unlocked = false, emulators = listOf("retroarch" to "RetroArch", "ppsspp" to "PPSSPP", "nethersx2" to "NetherSX2", "armsx2" to "ARMSX2"))
        // Seven games folders: with "Add folder" and "Set up game library" under them, more rows than the nearly square screen holds.
        val more = (2..7).map { File(stage.games.parentFile, stage.games.name + "-$it").apply { File(this, "gba/Game $it.gba").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64) { 4 }) } } }
        for (folder in more) stage.engine.library.addFolder(folder.path)
        stage.engine.library.refreshNow()
        try {
            stage.open("settings")
            openPart("Games")
            val card = assertNotNull(stage.card())
            val scroll = rows().first().scroll!!
            assertTrue(scroll.most > 0f, "the rows of Games fit the nearly square screen: this check needs them not to")
            val barFoot = stage.thing("Back").bounds.bottom
            val folders = (listOf(stage.games) + more).map { it.name }
            val down = folders.drop(1) + listOf("Add folder", "Set up game library")
            for (name in down + down.reversed().drop(1) + folders.first()) {
                moveTo(name)
                val at = rows().single { textsIn(it).first() == name }
                // A row taller than the room between the bar and the card cannot be clear of both: its top is brought under the bar.
                val fits = at.bounds.height <= card.bounds.top - barFoot
                assertTrue(at.bounds.top >= barFoot - 1f, "'$name' has the highlight and lies under the bar by " + (barFoot - at.bounds.top).toInt() + " px")
                if (fits) assertTrue(at.bounds.bottom <= card.bounds.top + 1f, "'$name' has the highlight and lies under the bottom card by " + (at.bounds.bottom - card.bounds.top).toInt() + " px")
                if (name == "Set up game library") stage.picture("locked-Games-last-row")
            }
            // The bar and the card did not move, and nothing scrolls sideways.
            assertEquals(card.bounds, stage.card()!!.bounds); assertEquals(barFoot, stage.thing("Back").bounds.bottom)
            assertTrue(rows().all { it.bounds.left == rows().first().bounds.left })
            // By the end of the list, the last row is whole above the card or as far up as it goes.
            moveTo("Set up game library")
            val last = row("Set up game library")
            assertTrue(last.scroll!!.at > 0f, "the list did not scroll")
        } finally { more.forEach { it.deleteRecursively() } }
    }

    // ---- the layout, at both sizes and in both looks ----

    /** Walks Settings and its seven parts in one scene, checks the layout of each, and keeps a picture of each. */
    private fun walk(scene: String, size: Size, light: Boolean) {
        if (scene == "fresh") stage.fresh() else stage.setUp()
        stage.open("settings", size, light)
        val faults = mutableListOf<String>()
        fun look(page: String) {
            faults += LayoutChecks.all(stage).map { "$page: $it" }
            stage.picture("$scene-$page")
        }
        look("first")
        for (part in parts) { openPart(part); look(part); stage.press(Key.B) }
        assertTrue(faults.isEmpty(), faults.size.toString() + " faults:\n" + faults.joinToString("\n"))
    }

    // UX-ALL-12, UX-ALL-43, UX-ALL-07, UX-ALL-09, UX-ALL-24, UX-ALL-35, UX-SET-02, UX-SET-09, UX-SET-42
    @Test
    fun `on the nearly square screen in the dark look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed`() = walk("set-up", Size.NOVA, light = false)

    // UX-ALL-12, UX-ALL-43, UX-ALL-07, UX-ALL-09, UX-ALL-24, UX-ALL-35, UX-SET-02, UX-SET-09, UX-SET-42
    @Test
    fun `on the nearly square screen in the light look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed`() = walk("set-up", Size.NOVA, light = true)

    // UX-ALL-12, UX-ALL-43, UX-ALL-07, UX-ALL-09, UX-ALL-24, UX-ALL-35, UX-SET-02, UX-SET-09, UX-SET-42
    @Test
    fun `on the wide screen in the dark look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed`() = walk("set-up", Size.DUO, light = false)

    // UX-ALL-12, UX-ALL-43, UX-ALL-07, UX-ALL-09, UX-ALL-24, UX-ALL-35, UX-SET-02, UX-SET-09, UX-SET-42
    @Test
    fun `on the wide screen in the light look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed`() = walk("set-up", Size.DUO, light = true)

    // The same four with nothing set up: the card is up on every page, and Permissions has its five rows.

    // UX-ALL-12, UX-ALL-43, UX-ALL-07, UX-ALL-09, UX-ALL-24, UX-ALL-35, UX-SET-02, UX-SET-09, UX-SET-42
    @Test
    fun `with nothing set up, on the nearly square screen in the dark look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed`() = walk("fresh", Size.NOVA, light = false)

    // UX-ALL-12, UX-ALL-43, UX-ALL-07, UX-ALL-09, UX-ALL-24, UX-ALL-35, UX-SET-02, UX-SET-09, UX-SET-42
    @Test
    fun `with nothing set up, on the nearly square screen in the light look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed`() = walk("fresh", Size.NOVA, light = true)

    // UX-ALL-12, UX-ALL-43, UX-ALL-07, UX-ALL-09, UX-ALL-24, UX-ALL-35, UX-SET-02, UX-SET-09, UX-SET-42
    @Test
    fun `with nothing set up, on the wide screen in the dark look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed`() = walk("fresh", Size.DUO, light = false)

    // UX-ALL-12, UX-ALL-43, UX-ALL-07, UX-ALL-09, UX-ALL-24, UX-ALL-35, UX-SET-02, UX-SET-09, UX-SET-42
    @Test
    fun `with nothing set up, on the wide screen in the light look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed`() = walk("fresh", Size.DUO, light = true)
}
