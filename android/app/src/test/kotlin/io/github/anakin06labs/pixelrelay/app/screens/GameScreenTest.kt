package io.github.anakin06labs.pixelrelay.app.screens

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import io.github.anakin06labs.pixelrelay.app.*
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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
 * A game's page, as a player uses it: to see which save is in use, to go back to an earlier one, to settle two different
 * saves, and to delete the game to make room. What is pressed is looked for in the files, not only on the page.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GameScreenTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)

    @After fun close() = stage.close()

    private fun on(): String = stage.highlighted()?.name ?: "(nothing)"
    private fun none(wrong: List<String>) = assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    private fun rows(): List<Thing> = stage.things().filter { it.name.startsWith("Save · ") || it.name.startsWith("Save state · ") }
    /** What stands on the right of each save, the newest first. */
    private fun sides(): List<String> = rows().map { it.name.substringAfterLast(". ") }
    private fun inUse(): Byte = stage.saveFile("Game").readBytes().distinct().single()
    private fun game() = File(stage.games, "gba/Game.gba")
    private val EARLIER = listOf("In use", "Restore", "Restore", "Restore")
    /** The warning that is up, or null. */
    private fun warning(): Thing? = stage.things().firstOrNull { it.says("Delete Game?") }
    private fun fromPlayed() { stage.engine.store.setFlag("emu:list", false); stage.open("emu|retroarch"); assertTrue(on().startsWith("Game: "), on()); stage.press(Key.A) }

    /** Up from the saves to the buttons beside the game. */
    private fun toDelete() { repeat(12) { if (on() != "Delete") stage.press(Key.UP) }; assertEquals("Delete", on(), "up from the saves") }

    /** Another handheld and this one both went on from the same save: two different saves. */
    private fun conflict(theirs: Int = 9, ours: Int = 8) {
        val slot = stage.server.saves.last { it.romId == 5L && it.fileName.endsWith(".srm") }.slot
        stage.server.hold(5, slot, "Game.srm", ByteArray(400) { theirs.toByte() })
        stage.saveFile("Game").apply { writeBytes(ByteArray(400) { ours.toByte() }); setLastModified(System.currentTimeMillis() - 90_000) }
        stage.until("the two saves are found to differ") { stage.engine.sync(); stage.engine.snapshot.value.statuses.any { it.title == "Game" && it.state == io.github.anakin06labs.pixelrelay.core.GameState.CONFLICT } && !stage.engine.snapshot.value.running }
    }

    @Test
    fun `an earlier save is restored with one press, the save it replaced can be restored in turn, and the page opened again says which is in use`() {
        stage.library(); fromPlayed()
        assertEquals(EARLIER, sides(), stage.describe())
        assertTrue(on().endsWith("In use"), "the page opens with the highlight on '${on()}'")
        // A on the save in use does nothing.
        stage.press(Key.A); assertEquals(43, inUse()); assertEquals(EARLIER, sides())
        stage.press(Key.DOWN, 2); assertTrue(on().endsWith("Restore"), on())
        stage.press(Key.A)
        assertNull(stage.engine.let { Warnings.up }, "Restore asked first")
        stage.until("the first save is back") { stage.settle(300); inUse() == 41.toByte() && sides().contains("Restored") }
        stage.picture("restored")
        assertNull(stage.lost())
        // Left and opened again, with nothing else done.
        stage.press(Key.B); assertNotNull(stage.begins("Game: "), "B did not lead to the emulator's page"); fromPlayed()
        stage.until("the page has read the saves again") { stage.settle(500); sides().count { it == "In use" } == 1 && sides().size >= 3 }
        assertEquals(1, sides().count { it == "In use" }); assertTrue("Restored" !in sides(), sides().toString())
        // Undone: the save that was replaced is put back.
        val replaced = rows().first { it.name.endsWith("Restore") }
        stage.finger(replaced.seen.let { androidx.compose.ui.geometry.Offset(it.right - it.width * 0.05f, it.center.y) })
        stage.until("the save that was replaced is back") { stage.settle(300); inUse() == 43.toByte() }
    }

    @Test
    fun `after Restore the page that stays open says Synced once the server has the save, and with the time things are shown on a handheld`() {
        // With no patience at all, as every other page is tried, what is shown for a moment is never seen to stay.
        stage.calm = { io.github.anakin06labs.pixelrelay.core.Calm { System.nanoTime() / 1_000_000 } }; stage.library(); fromPlayed(); val sent = stage.server.uploads
        fun checking() = stage.things().filter { "Checking" in it.name }.map { it.name }
        stage.until("the page is read") { stage.settle(300); checking().isEmpty() && sides() == EARLIER }; stage.press(Key.DOWN, 2)
        // As over Wi-Fi: the upload takes its time, and it is seen to be on its way.
        stage.server.trouble = { asked -> if (asked.startsWith("POST /api/saves")) Thread.sleep(900); null }; stage.press(Key.A)
        stage.until("the earlier save is back, and on the server") { stage.settle(300); inUse() == 41.toByte() && stage.server.uploads > sent && !stage.engine.snapshot.value.running && sides().contains("Restored") }
        val end = System.currentTimeMillis() + 8_000; while (checking().isNotEmpty() && System.currentTimeMillis() < end) { Thread.sleep(100); stage.settle(100) }
        assertEquals(emptyList(), checking(), "the server has it for seconds, and the page still says so: " + stage.describe()); assertTrue(stage.things().any { it.name.startsWith("Synced") || "Synced ·" in it.name }, stage.describe())
    }

    @Test
    fun `Delete asks first, and A pressed at once, B and a tap beside the warning all delete nothing`() {
        stage.library()
        for (way in listOf("A", "B", "a tap beside it")) {
            fromPlayed(); toDelete(); stage.press(Key.A)
            assertTrue((warning() != null), "$way: no warning:\n" + stage.describe())
            assertEquals("B Cancel", on(), "what is highlighted as the warning comes up")
            when (way) {
                "A" -> stage.press(Key.A)
                "B" -> stage.press(Key.B)
                else -> stage.tap(Thing(-1, "", "beside", stage.screen, androidx.compose.ui.geometry.Rect(4f, stage.screen.height - 12f, 12f, stage.screen.height - 4f), false, false, false, null, null, emptyList(), null, 1f))
            }
            if (way == "a tap beside it") { if ((warning() != null)) stage.press(Key.B) }
            assertFalse((warning() != null), "$way did not close the warning")
            assertTrue(stage.begins("Save · ") != null, "$way left the game's page")
            stage.until("nothing is being done") { !stage.engine.library.flow.value.loading }
            assertTrue(game().isFile, "$way deleted the game")
        }
    }

    @Test
    fun `Delete takes the game and nothing else, its save stays, and the player is led to the game under On server`() {
        stage.library(); fromPlayed()
        val others = stage.games.walkTopDown().filter { it.isFile && it != game() }.map { it.path }.toSet()
        toDelete(); stage.press(Key.A); stage.press(Key.RIGHT)
        assertEquals("Delete", on(), "right of Cancel")
        stage.press(Key.A)
        stage.until("the game is gone from the handheld") { !game().exists() }
        stage.until("the games are read again") { !stage.engine.library.flow.value.loading }
        stage.settle(2_500); stage.picture("deleted")
        assertEquals(others, stage.games.walkTopDown().filter { it.isFile }.map { it.path }.toSet(), "another file went with it")
        assertEquals(43, inUse(), "the save changed"); assertTrue(stage.server.games.any { it.id == 5L })
        assertFalse(stage.has("Delete"), "the page of the deleted game is still shown")
        stage.press(Key.RB, 2)
        assertNotNull(stage.begins("Game: "), "the deleted game is not under On server:\n" + stage.describe())
    }

    @Test
    fun `after a Delete the highlight stands on a game of the page that is led to`() {
        stage.library(); fromPlayed(); toDelete(); stage.press(Key.A); stage.press(Key.RIGHT); assertEquals("Delete", on(), "right of Cancel")
        stage.send(Key.A, between = { stage.live(50) }); stage.live(4_000); assertFalse(game().exists())
        assertNull(stage.lost(), "after Delete: " + stage.lost()); assertTrue("Synced" in on(), on())
    }

    @Test
    fun `a Delete the server cannot be asked about leaves the game where it is and says so`() {
        stage.library(); fromPlayed()
        stage.server.down = true
        toDelete(); stage.press(Key.A); stage.press(Key.RIGHT); stage.press(Key.A)
        stage.until("the answer is on the card") { stage.settle(300); "Not deleted" in stage.card()?.name.orEmpty() }
        stage.picture("not-deleted")
        assertTrue(game().isFile, "the only copy that can be reached was deleted")
        assertTrue(stage.has("Delete"), "the game's page was left")
        assertNull(stage.lost(), stage.lost())
    }

    @Test
    fun `a finger restores a save by its button alone, however it touches the row besides or scrolls over it, and the controller by A on the row`() {
        stage.library(); val wrong = mutableListOf<String>()
        for (size in Size.entries) for (list in listOf(false, true)) {
            stage.engine.store.setFlag("emu:list", list); if (list) { stage.open("emu|retroarch", size); stage.press(Key.RIGHT) } else stage.open(gamePage("gba/Game.gba", "retroarch"), size); stage.settle(1_500)
            val where = "$size, list $list"; val was = inUse(); fun row() = rows().first { it.name.endsWith("Restore") && it.seen.height > it.bounds.height - 2 }
            fun at(across: Float, down: Float) = row().seen.let { androidx.compose.ui.geometry.Offset(it.left + it.width * across, it.top + it.height * down) }
            for (across in listOf(0.03f, 0.3f, 0.6f)) { stage.finger(at(across, 0.5f)); stage.settle(2_000); if (inUse() != was || rows().any { it.name.endsWith("Restored") }) wrong += "$where: a touch at $across of the row restored it" }
            // Scrolling, begun beside the button and on it, and a finger that slides off the button.
            for (across in listOf(0.3f, 0.95f)) for (far in listOf(-120f, 120f)) { val from = at(across, 0.5f); stage.finger(from, from.copy(y = from.y + far)); stage.settle(2_000); if (inUse() != was) wrong += "$where: scrolling from $across restored" }
            stage.finger(at(0.95f, 0.5f), at(0.5f, 0.5f)); stage.settle(2_000); if (inUse() != was) wrong += "$where: a finger that slid off the button restored"
            // The button takes a finger over the whole height of its row, which is no less than 48 dp.
            if (row().bounds.height / stage.density < 48f) wrong += "$where: the row is ${row().bounds.height / stage.density} dp high"
            stage.finger(at(0.95f, 0.06f)); stage.until("the button restores, $where") { stage.settle(400); inUse() != was }; stage.settle(2_500)
            val now = inUse(); stage.press(Key.DOWN); if (list && !on().startsWith("Save")) stage.press(Key.RIGHT); var most = 8; while (!on().endsWith("Restore") && most-- > 0) stage.press(Key.DOWN); stage.press(Key.A); stage.until("A restores, $where") { stage.settle(400); inUse() != now }; stage.settle(2_500)
        }
        none(wrong)
    }

    @Test
    fun `a finger scrolls the list of saves wherever on a row it begins, slowly and as a fling, and restores none`() {
        // A minute between two saves, so that each row has a name of its own.
        stage.server.began = System.currentTimeMillis() / 1000 - 86_400
        stage.library(); val slot = stage.server.saves.last { it.romId == 5L && it.fileName.endsWith(".srm") }.slot; val wrong = mutableListOf<String>(); val far = mutableListOf<String>()
        for (one in 0..13) stage.server.hold(5, slot, "Game.srm", ByteArray(400) { (50 + one).toByte() }); stage.until("the newest is here") { stage.engine.sync(); inUse() == 63.toByte() }
        for (size in Size.entries) for (list in listOf(false, true)) {
            stage.engine.store.setFlag("emu:list", list); if (list) { stage.open("emu|retroarch", size); stage.press(Key.RIGHT) } else stage.open(gamePage("gba/Game.gba", "retroarch"), size); stage.settle(1_500)
            for (across in listOf(0.03f, 0.3f, 0.6f, 0.95f)) for ((how, every) in listOf("slow" to 40L, "a fling" to 4L)) for (up in listOf(true, false)) {
                val where = "$size, list $list, $how from $across, ${if (up) "up" else "down"}"; val was = inUse()
                // One that is whole on the screen and earlier than the one in use, touched in the middle of its height.
                val seen = rows().filter { it.name.endsWith("Restore") && it.seen.height > it.bounds.height - 2 }; val row = if (up) seen.lastOrNull() else seen.firstOrNull(); if (row == null) { wrong += "$where: no save is whole on the screen"; continue }
                // How far the row itself went up; one that is no longer drawn has gone far.
                fun place() = rows().firstOrNull { it.name == row.name }?.let { -it.bounds.top } ?: Float.NaN
                val from = row.seen.let { androidx.compose.ui.geometry.Offset(it.left + it.width * across, it.center.y) }; val before = place()
                stage.finger(from, from.copy(y = from.y + if (up) -120f else 120f), every); stage.settle(1_500); val moved = (place() - before).let { if (it.isNaN()) (if (up) 999f else -999f) else it }
                far += "$where: ${moved.toInt()}"; if (if (up) moved < 40f else moved > -40f) wrong += "$where: the list moved by $moved, from $before"
                if (inUse() != was || rows().any { it.name.endsWith("Restored") }) wrong += "$where: a save was restored"
            }
        }
        println(far.joinToString("\n")); none(wrong)
    }

    @Test
    fun `after Restore the highlight is on the save that was restored, whole on the screen, and a second press of A does nothing`() {
        stage.library(); val slot = stage.server.saves.last { it.romId == 5L && it.fileName.endsWith(".srm") }.slot; val wrong = mutableListOf<String>()
        for ((at, size) in Size.entries.withIndex()) for (list in listOf(false, true)) {
            // Saves of the other handheld that this one never had, and then a newer one, which comes here.
            val byte = 100 + at * 10 + (if (list) 5 else 0); for (one in 0..3) stage.server.hold(5, slot, "Game.srm", ByteArray(400) { (byte + one).toByte() })
            stage.until("the newest is here") { stage.engine.sync(); inUse() == (byte + 3).toByte() }
            stage.engine.store.setFlag("emu:list", list); if (list) { stage.open("emu|retroarch", size); stage.press(Key.RIGHT); stage.press(Key.DOWN) } else stage.open(gamePage("gba/Game.gba", "retroarch"), size)
            stage.settle(1_500); var most = 6; while (!on().endsWith("Restore") && most-- > 0) stage.press(Key.DOWN); stage.press(Key.DOWN, 1); val was = on(); assertTrue(was.endsWith("Restore"), "$size, list $list: $was\n" + rows().joinToString("\n") { it.name })
            stage.press(Key.A); stage.until("it is restored") { stage.settle(500); rows().any { it.name.endsWith("Restored") } }; stage.settle(3_000)
            val now = inUse(); stage.lost()?.let { wrong += "$size, list $list: $it" }
            if (!on().endsWith("Restored") || on().substringBeforeLast(". ") != was.substringBeforeLast(". ")) wrong += "$size, list $list: from '$was' to '${on()}'"
            stage.highlighted()?.let { if (it.seen.height < it.bounds.height - 2) wrong += "$size, list $list: the restored save is not whole on the screen" }
            stage.press(Key.A); stage.settle(2_500); if (inUse() != now) wrong += "$size, list $list: a second press put another save back"
        }
        none(wrong)
    }

    @Test
    fun `two different saves are said the same on Home, on the emulator's page and on the game's page, and X brings the highlight to the two`() {
        stage.library(); conflict()
        val said = linkedMapOf<String, String>()
        for (page in listOf("home", "emu|retroarch", gamePage("gba/Game.gba", "retroarch"))) {
            stage.open(page); stage.settle(1_500)
            val card = assertNotNull(stage.card(), "$page has no bottom card:\n" + stage.describe())
            stage.picture("two-saves-on-" + page.substringBefore('|'))
            said[page] = card.name + " / " + stage.inside(card).filter { it.pressable }.joinToString(" / ") { it.name }
            stage.press(Key.X)
            val at = stage.highlighted()
            assertTrue(at != null && card.name.isNotEmpty() && at.bounds.top >= card.bounds.top - 2, "$page: X leads to '${on()}', not onto the saves")
            assertEquals(8, inUse(), "$page: X chose a save by itself")
        }
        assertEquals(1, said.values.toSet().size, said.entries.joinToString("\n"))
        assertTrue("Two different saves" in said.values.first() && "Pick the one to play · Both are kept" in said.values.first() && "Second handheld" in said.values.first(), said.values.first())
    }

    /**
     * When the save in use was made, which the pages say beside what stands of it: today, yesterday, and over a year ago, each at an hour of two
     * digits, as long as a save's time is ever written. All lie before any moment of the day at which this runs. The newer save comes a minute later.
     */
    private fun made(): List<Pair<String, java.time.Instant>> = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).let {
        listOf("today" to it.toInstant(), "yesterday" to it.minusMinutes(24).toInstant(), "last year" to it.minusDays(400).minusMinutes(24).toInstant())
    }

    /** Another handheld and another server: nothing the app kept of the scene before is left, such as when the save in use there was made. */
    private fun anew() {
        stage.server.games.clear(); stage.server.saves.clear(); val app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("pixelrelay", android.content.Context.MODE_PRIVATE).edit().clear().commit(); File(app.filesDir, "ledger").deleteRecursively()
    }

    /**
     * The line under the game's name beside the list, read as it stands (UX-EMU-16): what is so of its save, with the time of the save in use behind it
     * where the line has room for both ([whole]), and the words alone where it has not. It is never cut. Null when it is as it should be.
     */
    private fun besideTheList(whole: Boolean?, made: java.time.Instant): String? {
        val card = stage.card(); val words = "Newer save found"; val all = words + " · " + io.github.anakin06labs.pixelrelay.app.savedLong(made.toEpochMilli())
        val lines = stage.words().filter { it.text.startsWith(words) && (card == null || card.id !in it.within) }
        val one = lines.singleOrNull() ?: return "beside the list ${lines.size} lines say it: ${lines.map { it.text }}"
        if (one.layout?.didOverflowWidth == true || one.seen.width < one.bounds.width - 1) return "beside the list '${one.text}' is cut"
        val wanted = when (whole) { true -> listOf(all); false -> listOf(words); null -> listOf(all, words) }
        return if (one.text in wanted) null else "beside the list stands '${one.text}', and not $wanted"
    }

    /** The game is open here while the other handheld saves on: its save waits. What the card says of it on Home, on the emulator's page and on the game's, on both screens. */
    private fun newer(unlocked: Boolean, look: (where: String, said: List<String>) -> Unit): List<String> {
        val wrong = mutableListOf<String>(); val app = io.github.anakin06labs.pixelrelay.app.Emulators.known.first { it.id == "retroarch" }.packages.first()
        for (size in Size.entries) for ((day, moment) in made().take(2)) {
            // Each day on a handheld and a server of its own: what they held of the day before would be moved in time with it, or be taken for this day's.
            anew(); stage.setUp(unlocked = unlocked); stage.engine.store.setFlag("home:carousel", false); stage.engine.stopForTest = if (unlocked) ({ }) else null; stage.engine.store.setFlag("live:retroarch", true)
            io.github.anakin06labs.pixelrelay.app.Foreground.frontForTest = { app }
            stage.server.nextFallsOn(moment.plusSeconds(60)); stage.server.hold(5, stage.server.saves.last { it.romId == 5L }.slot, "Game.srm", ByteArray(400) { (it % 7 + if (size == Size.NOVA) 9 else 19).toByte() })
            stage.until("the newer save waits") { stage.engine.sync(); stage.engine.snapshot.value.statuses.any { it.title == "Game" && it.state == io.github.anakin06labs.pixelrelay.core.GameState.WAITING_FOR_EMULATOR } && !stage.engine.snapshot.value.running }
            for (page in listOf("home", "emu|retroarch", io.github.anakin06labs.pixelrelay.app.gamePage("gba/Game.gba", "retroarch"))) {
                stage.open(page, size); stage.settle(1_500); look("$size, $page, a save of $day", stage.card()?.let(stage::wordsIn).orEmpty().map { it.text })
                wrong += LayoutChecks.laidOut(stage).map { "$size, $page, a save of $day: $it" }; stage.picture((if (unlocked) "newer-restart" else "newer-close") + if (day == "today") "-today" else "")
                // On the nearly square screen the whole line has room for a save of today, and not for one of yesterday at an hour of two digits.
                if (page == "emu|retroarch") besideTheList(size == Size.DUO || day == "today", moment)?.let { wrong += "$size, a save of $day: $it" }
            }
            stage.close()
        }
        return wrong
    }

    @Test
    fun `before Restart closes the emulator the card says that it does, on Home, on the emulator's page and on the game's, on both screens`() {
        val wrong = mutableListOf<String>()
        wrong += newer(unlocked = true) { where, said -> if (!said.containsAll(listOf("Newer save found", "Closes RetroArch to load it", "Restart"))) wrong += "$where: the card says $said" }
        none(wrong)
    }

    @Test
    fun `without Unlock a newer save says to close the emulator, never speaks of a restart, and has nothing to press`() {
        val wrong = mutableListOf<String>()
        wrong += newer(unlocked = false) { where, said -> if (!said.containsAll(listOf("Newer save found", "Close RetroArch to load it")) || said.any { "Restart" in it }) wrong += "$where: the card says $said" }
        none(wrong)
    }

    @Test
    fun `what the bottom card says is whole for two saves and for a newer one, with the longest name of an emulator and with larger text, on both screens`() {
        val wrong = mutableListOf<String>(); val long = "Peanuts Native"; var of = ""; var madeAt = java.time.Instant.EPOCH
        @Suppress("UNCHECKED_CAST") val labels = io.github.anakin06labs.pixelrelay.app.Emulators.javaClass.getDeclaredField("labels").apply { isAccessible = true }.get(null) as MutableMap<String, String>
        val app = io.github.anakin06labs.pixelrelay.app.Emulators.known.first { it.id == "retroarch" }.packages.first()
        fun look(what: String, size: Size, text: Float, vararg says: String) {
            for (page in listOf("home", "emu|retroarch", io.github.anakin06labs.pixelrelay.app.gamePage("gba/Game.gba", "retroarch"))) for (carousel in if (page == "home") listOf(false, true) else listOf(false)) {
                stage.engine.store.setFlag("home:carousel", carousel); stage.open(page, size); stage.settle(1_500)
                val how = "$what, a save of $of, $size, text x$text, $page" + if (carousel) ", carousel" else ""; val said = stage.card()?.let(stage::wordsIn).orEmpty().map { it.text }
                for (one in says) if (one !in said) wrong += "$how: the card says $said"
                // With larger text the wide screen may have room for the whole line or not: either way it is whole.
                if (page == "emu|retroarch" && "Newer save found" in says) besideTheList(if (text > 1f) (if (size == Size.DUO) null else false) else size == Size.DUO || of == "today", madeAt)?.let { wrong += "$how: $it" }
                stage.picture("card-$what" + (if (carousel) "-carousel" else "") + if (text > 1f) "-large" else "")
                // The cards beside the middle one are cut at the sides, which shows that there is more. With larger text the card alone is looked at.
                wrong += LayoutChecks.laidOut(stage, within = stage.card().takeIf { text > 1f }, highlights = stage.things().count { it.highlighted }, mayBeCut = { carousel && it.bounds.center.x !in stage.screen.width / 3..stage.screen.width * 2 / 3 && it.bounds.bottom < stage.card()!!.bounds.top }).map { "$how: $it" }
            }
        }
        try {
            for (text in listOf(1f, 1.3f)) {
                RuntimeEnvironment.setFontScale(text)
                // With larger text the card alone is looked at: one day is enough for it.
                for (unlocked in listOf(true, false)) for ((day, moment) in made().filter { text == 1f || it.first == "yesterday" }) {
                    of = day; madeAt = moment; anew(); stage.setUp(unlocked = unlocked, emulators = listOf("retroarch" to long)); labels["retroarch"] = long
                    // Unlock was never done: nothing of the scene before is left of it.
                    if (!unlocked) File(RuntimeEnvironment.getApplication().noBackupFilesDir, "bridge-key.pem").delete()
                    stage.engine.stopForTest = if (unlocked) ({ }) else null; stage.engine.store.setFlag("live:retroarch", true); io.github.anakin06labs.pixelrelay.app.Foreground.frontForTest = { app }
                    stage.server.nextFallsOn(moment.plusSeconds(60)); stage.server.hold(5, stage.server.saves.last { it.romId == 5L }.slot, "Game.srm", ByteArray(400) { (it % 7 + 9).toByte() })
                    stage.until("the newer save waits") { stage.engine.sync(); stage.engine.snapshot.value.statuses.any { it.title == "Game" && it.state == io.github.anakin06labs.pixelrelay.core.GameState.WAITING_FOR_EMULATOR } && !stage.engine.snapshot.value.running }
                    for (size in Size.entries) look(if (unlocked) "restart" else "close", size, text, "Newer save found", if (unlocked) "Closes $long to load it" else "Close $long to load it")
                    io.github.anakin06labs.pixelrelay.app.Foreground.frontForTest = null
                    if (unlocked && day == "yesterday") { conflict(); for (size in Size.entries) look("two", size, text, "Two different saves", "Pick the one to play · Both are kept") }
                    stage.close()
                }
            }
        } finally { RuntimeEnvironment.setFontScale(1f); labels.remove("retroarch") }
        none(wrong)
    }

    @Test
    fun `the bottom card names the file of the save it asks about on one line, also a long one, on both screens`() {
        stage.library(); val wrong = mutableListOf<String>(); val long = "The Extraordinary Adventures of Captain Bartholomew"; val id = stage.server.games.first { it.name == long }.id
        stage.play(long, id, 61); stage.server.hold(id, stage.server.saves.last { it.romId == id }.slot, "$long.srm", ByteArray(400) { 9 })
        stage.saveFile(long).apply { writeBytes(ByteArray(400) { 8 }); setLastModified(System.currentTimeMillis() - 90_000) }
        stage.until("the two saves are found to differ") { stage.engine.sync(); stage.engine.snapshot.value.statuses.any { it.title == long && it.state == io.github.anakin06labs.pixelrelay.core.GameState.CONFLICT } && !stage.engine.snapshot.value.running }
        for (size in Size.entries) {
            stage.engine.store.setFlag("home:carousel", false); stage.open("home", size); stage.settle(1_500); stage.picture("two-saves-long-file"); val card = assertNotNull(stage.card())
            // A long name makes the card no higher than a short one does: its middle gives way.
            if (card.bounds.height > io.github.anakin06labs.pixelrelay.app.BottomCardHeight.value * card.scale * 1.75f) wrong += "$size: the card is ${card.bounds.height / card.scale} dp high"
            if ("$long.srm" !in card.name || stage.wordsIn(card).none { "$long.srm".endsWith(it.text) && it.text.endsWith(".srm") && it.seen.width >= it.layout!!.getLineRight(0) - 1.5f }) wrong += "$size: the card says " + stage.wordsIn(card).map { it.text }
            wrong += LayoutChecks.laidOut(stage).map { "$size: $it" }
        }
        none(wrong)
    }

    @Test
    fun `of two different saves from a device with a long name both sizes stay in sight, on both screens`() {
        stage.server.names["another"] = "The handheld that lives in the living room"; stage.library(); conflict(); val wrong = mutableListOf<String>()
        for (size in Size.entries) {
            stage.open("home", size); stage.settle(1_500); stage.picture("two-saves-long-device"); val card = assertNotNull(stage.card())
            val tiles = stage.inside(card).filter { it.pressable }; assertEquals(2, tiles.size)
            for (tile in tiles) if (stage.words().none { tile.id in it.within && it.text.endsWith("· " + tile.name.substringAfterLast(", ")) && it.seen.width >= it.layout!!.getLineRight(0) - 1.5f }) wrong += "$size: the size is not to be seen in '${tile.name}': " + stage.words().filter { tile.id in it.within }.map { it.text }
        }
        none(wrong)
    }

    @Test
    fun `of two different saves the one that is pressed is the one in use, the other stays in the list, and the card goes`() {
        stage.library(); conflict()
        stage.open(gamePage("gba/Game.gba", "retroarch")); stage.settle(1_500)
        val theirs = stage.inside(stage.card()!!).single { "Second handheld" in it.name }
        stage.tap(theirs)
        stage.until("the other handheld's save is in use") { stage.settle(300); inUse() == 9.toByte() }
        stage.until("the choice is settled") { stage.settle(500); "Two different saves" !in stage.card()?.name.orEmpty() && sides().count { it == "In use" } == 1 }
        stage.picture("after-the-choice")
        assertTrue(rows().first { it.name.endsWith("In use") }.name.contains("Second handheld"), rows().joinToString("\n") { it.name })
        assertTrue(rows().count { it.name.endsWith("Restore") } >= 3, "the save that was not chosen is not in the list:\n" + rows().joinToString("\n") { it.name })
        stage.press(Key.DOWN); assertNull(stage.lost(), stage.lost())
    }

    @Test
    fun `after a pick on the bottom card the save in use is in view with the highlight on it, and without the server it is not said to be checked`() {
        val wrong = mutableListOf<String>()
        stage.library(); for (byte in 44..51) stage.play("Game", 5, byte, ago = 190_000L - (byte - 44) * 12_000)
        for ((size, theirs) in listOf(Size.NOVA to true, Size.DUO to false)) {
            if (theirs) conflict() else conflict(19, 18); stage.open(gamePage("gba/Game.gba", "retroarch"), size); stage.settle(1_500); stage.press(Key.DOWN, 12)
            stage.press(Key.X); val card = assertNotNull(stage.card()); val tiles = stage.inside(card).filter { it.pressable }
            val pick = tiles.first { ("Second handheld" in it.name) == theirs }; stage.tap(pick)
            stage.until("the choice is settled") { stage.settle(500); "Two different saves" !in stage.card()?.name.orEmpty() && sides().count { it == "In use" } == 1 }; stage.settle(1_000)
            stage.picture("in-view-after-the-choice"); val use = rows().single { it.name.endsWith("In use") }
            if (use.seen.height < use.bounds.height - 2 || use.bounds.top < 0) wrong += "$size: the save in use is not in view: ${use.bounds}"
        }
        // Saved in with the server away: it waits, and nothing is being checked.
        stage.server.down = true; stage.saveFile("Game").apply { writeBytes(ByteArray(400) { 60 }); setLastModified(System.currentTimeMillis() - 30_000) }; stage.engine.sync()
        stage.open(gamePage("gba/Game.gba", "retroarch")); stage.settle(2_000); stage.picture("saved-while-away")
        if (stage.words().any { "Checking" in it.text }) wrong += "it says that it is checking while the server is away"
        if (stage.words().none { it.text.startsWith("Not synced") }) wrong += "it does not say that the save is not synced: " + stage.words().take(12).map { it.text }
        none(wrong)
    }

    @Test
    fun `a game saved in two emulators shows each one's saves apart, and Also in leads to the other and B back`() {
        stage.library(); fromPlayed()
        assertEquals(4, rows().size)
        val line = "Also in PokeDaisy"
        assertTrue(stage.has(line), stage.describe())
        toDelete(); stage.press(Key.UP); assertEquals(line, on())
        stage.press(Key.A)
        stage.until("the other emulator's page is read") { stage.settle(300); stage.has("Also in RetroArch") }
        assertEquals(listOf("In use"), sides()); assertTrue("PokeDaisy" in rows().single().name, rows().single().name)
        assertNull(stage.lost(), stage.lost())
        stage.press(Key.B)
        assertEquals(line, on(), "B did not lead back to where the player was"); assertEquals(4, rows().size)
    }

    /** The list view of an emulator: what the highlight is on, the tab, and the game its right side is about. */
    private fun inList(game: String): List<String> {
        val row = stage.highlighted() ?: return listOf("the highlight is on nothing")
        return listOfNotNull(
            "the highlight is on '${row.name}', not on '$game'".takeIf { !row.name.startsWith("$game: ") },
            "its details are not beside it".takeIf { stage.words().count { it.text == game } < 2 },
            stage.lost(),
        )
    }

    @Test
    fun `Also in in the list view keeps the view, and brings the same game of the other emulator into the middle of its list, lit up once`() {
        stage.library()
        // One far down a long list, with a save in both; and beside it another game that is shown by the very same name.
        val far = "Velvet Storm"; val rom = 20L + Stage.HERE.indexOf(far)
        stage.server.games += io.github.anakin06labs.pixelrelay.app.FakeServer.Game(71, "gba", "$far (Europe)"); File(stage.games, "gba/$far (Europe).gba").writeBytes(ByteArray(64) { (it * 7).toByte() }); stage.engine.library.refreshNow()
        stage.play(far, rom, 61, ago = 900_000)
        File(stage.saves, "poke/saves/$far.sav").apply { writeBytes(ByteArray(400) { 62 }); setLastModified(System.currentTimeMillis() - 7_000_000) }
        stage.until("its save in the second emulator is on the server") { stage.engine.sync(); stage.server.saves.any { it.romId == rom && "pokedaisy" in it.slot } && !stage.engine.snapshot.value.running }
        for ((size, light) in listOf(Size.NOVA to false, Size.DUO to true)) {
            stage.engine.store.setFlag("emu:list", true); stage.open("emu|retroarch", size, light)
            stage.tap("Played"); stage.press(Key.DOWN); repeat(6) { if (!on().startsWith("$far: ")) stage.press(Key.DOWN) }; assertTrue(on().startsWith("$far: "), on())
            stage.press(Key.RIGHT); repeat(4) { if (!on().startsWith("Also in")) stage.press(Key.RIGHT) }; assertEquals("Also in PokeDaisy", on())
            // The moment it lands: the row is filled with the accent, and by and by the page is as always.
            stage.press(Key.A)
            assertEquals("On device", stage.things().single { it.selected == true && it.name in setOf("Played", "On device", "On server") }.name)
            none(inList(far)); assertTrue(stage.has("Also in RetroArch"), stage.describe())
            // B: back to the button it was pressed on, and nothing lights up there.
            stage.press(Key.B); assertEquals("Also in PokeDaisy", on(), "B did not lead back to where the player was"); assertTrue(stage.words().count { it.text == far } >= 2)
            // From there on to the page that is open already, whose list of games on the device is long.
            stage.press(Key.A); none(inList(far)); stage.press(Key.RIGHT); repeat(4) { if (!on().startsWith("Also in")) stage.press(Key.RIGHT) }
            val before = stage.drawn(); val frames = stage.strip("also-in") { stage.send(Key.A) }; assertTrue(frames.size > 30, "nothing was seen: ${frames.size} pictures")
            // Nothing blinks on the way: no picture is unlike both the one before it and the one after it while those two are alike.
            val shots = frames.map { android.graphics.BitmapFactory.decodeFile(it.path) }
            fun apart(a: android.graphics.Bitmap, b: android.graphics.Bitmap): Int { var sum = 0; for (x in 0 until a.width step 12) for (y in 0 until a.height step 12) sum += kotlin.math.abs(android.graphics.Color.green(a.getPixel(x, y)) - android.graphics.Color.green(b.getPixel(x, y))); return sum }
            for (at in 1 until shots.size - 1) { val (one, two, over) = Triple(apart(shots[at - 1], shots[at]), apart(shots[at], shots[at + 1]), apart(shots[at - 1], shots[at + 1])); assertTrue(minOf(one, two) < over + 9_000, "picture $at blinks: $one, $two, $over") }
            assertTrue(!before.sameAs(stage.drawn()))
            none(inList(far)); assertTrue(stage.has("Also in PokeDaisy"), stage.describe())
            assertTrue("Synced" in on(), "it is the other game of that name, which has no save: " + on())
            val row = stage.highlighted()!!; val middle = row.bounds.center.y / stage.screen.height
            assertTrue(middle in 0.4f..0.7f, "the row stands at $middle of the screen"); stage.picture("also-in")
            // In the middle of it another press acts as always, and the page is quiet at once.
            stage.press(Key.DOWN); assertTrue(on() != row.name, "down did nothing after the jump")
            // It was gone back to, not opened once more: one press leads home.
            stage.press(Key.B); assertTrue(stage.has("Home"), "a page was left on the way: " + stage.describe())
        }
    }

    @Test
    fun `everything on a game's page is reached with the d-pad and left again, also after a finger opened it`() {
        stage.library(); fromPlayed()
        val walked = stage.walk()
        val wanted = rows().map { it.name } + listOf("Delete", "Also in PokeDaisy")
        val wrong = (walked.faults + wanted.filter { it !in walked.stood }.map { "'$it' is never reached: " + walked.stood }).toMutableList()
        stage.press(Key.B); stage.tap(stage.begins("Game: ")!!); stage.press(Key.DOWN)
        stage.lost()?.let { wrong += "the first press after a finger opened the page: $it" }
        none(wrong)
    }

    @Test
    fun `on both screens a game's page has no word cut and nothing out of reach, with many saves, a choice and the warning`() {
        val wrong = mutableListOf<String>()
        stage.library(); for (byte in 44..49) stage.play("Game", 5, byte, ago = 190_000L - (byte - 44) * 15_000)
        fun look(size: Size, what: String, within: Thing? = null) { stage.picture(what); wrong += LayoutChecks.laidOut(stage, within).map { "$size, $what: $it" } }
        for (size in Size.entries) {
            stage.open(gamePage("gba/Game.gba", "retroarch"), size)
            look(size, "many-saves"); stage.press(Key.DOWN, 9); look(size, "many-saves-foot")
            toDelete(); stage.press(Key.A); look(size, "delete-warning", warning()); stage.press(Key.B)
        }
        conflict()
        for (size in Size.entries) { stage.open(gamePage("gba/Game.gba", "retroarch"), size); stage.settle(1_500); assertNotNull(stage.card()); look(size, "two-saves"); stage.press(Key.DOWN, 10); look(size, "two-saves-foot") }
        for (size in Size.entries) { stage.open(gamePage("gba/The Extraordinary Adventures of Captain Bartholomew.gba", "retroarch"), size); look(size, "long-name-no-saves") }
        none(wrong)
    }
}
