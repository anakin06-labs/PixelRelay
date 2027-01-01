package io.github.anakin06labs.pixelrelay.app.screens

import io.github.anakin06labs.pixelrelay.app.Alone
import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Home, as a player uses it: to see how things stand, to get to a game or an emulator, and to settle what the bottom card
 * asks. Every step is a press of a controller's button or a tap of a finger on the real page.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeScreenTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)

    @After fun close() = stage.close()

    private val emulators = listOf("RetroArch", "PPSSPP", "NetherSX2", "PokeDaisy")
    private fun on(): String = stage.highlighted()?.name ?: "(nothing)"
    private fun onHome(): Boolean = stage.begins("Last played") != null || stage.begins("RetroArch: ") != null
    /** Opens Home and stands on its first card, wherever the highlight was as it opened. */
    private fun home() { stage.engine.store.setFlag("home:carousel", false); stage.open("home"); stage.until("the game last played is read") { stage.begins("Last played") != null || run { stage.settle(200); false } }; if (on() == "Home") stage.press(Key.DOWN); assertTrue(on().startsWith("Last played: Game"), "down from the Home tab leads to '${on()}'") }
    private fun none(wrong: List<String>) = assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))

    @Test
    fun `Home is walked with the d-pad, in the grid, and every card is reached and left again`() {
        stage.library(); home()
        val walked = stage.walk()
        val wanted = listOf("Last played: Game") + emulators.map { "$it: " }
        none(walked.faults + wanted.filter { one -> walked.stood.none { it.startsWith(one) } }.map { "'$it' is never reached: " + walked.stood })
    }

    @Test
    fun `opened by a player who holds the controller, Home has its highlight on its first card, in the grid and in the carousel`() {
        stage.library(); stage.open("home")
        val carousel = on(); stage.picture("opened")
        stage.engine.store.setFlag("home:carousel", false); stage.open("home")
        assertEquals("Card 1 of 5 and Last played: Game", carousel + " and " + on().substringBefore(": Synced"))
    }

    @Test
    fun `opened for the first time as the grid, Home has its highlight on Last played and not on the emulator beside it`() {
        stage.library(); stage.engine.store.setFlag("home:carousel", false); stage.open("home")
        assertTrue(on().startsWith("Last played: Game"), "it is on '${on()}'")
    }

    /** The cards of Home in their order, each by its name alone, and what the highlight is on, at every frame from the first one that has cards, until the page has stood for a while. */
    private fun frames(held: java.util.concurrent.CountDownLatch, during: () -> Boolean = { true }): List<Pair<List<String>, String>> {
        val seen = mutableListOf<Pair<List<String>, String>>(); var marks = 0
        for (n in 0 until 260) {
            stage.step(50); Thread.sleep(10)
            val cards = stage.things().filter { it.within.isEmpty() && (it.name.startsWith("Last played: ") || emulators.any { one -> it.name.startsWith("$one: ") }) }
            if (cards.isEmpty()) { check(seen.isEmpty()) { "the cards went away" }; continue }
            val read = stage.engine.library.flow.value.read; if (!read && cards.any { it.name.startsWith("Last played") && it.name.endsWith("Synced") }) marks++
            val now = cards.map { (if (it.name.startsWith("Last played")) it.name.split(": ").take(2).joinToString(": ") else it.name.substringBefore(":")) + " @" + it.bounds.left.toInt() + "," + it.bounds.top.toInt() } to on().split(": ").let { if (it[0] == "Last played") it.take(2).joinToString(": ") else it[0] }
            if (seen.lastOrNull() != now) seen += now
            if (during() && n > 30) held.countDown(); if (read && n > 120) break
        }
        assertEquals(0, marks, "called synced before anything was read"); assertTrue(stage.engine.library.flow.value.read, "the games were never read"); return seen
    }

    @Test
    fun `at a cold start Last played stands there with the first cards and the highlight on it, and nothing moves when the games have been read`() {
        val wrong = mutableListOf<String>(); stage.library()
        for (size in Size.entries) for (carousel in listOf(false, true)) {
            stage.engine.store.setFlag("home:carousel", carousel); stage.open("home", size); val was = on(); assertTrue(was.startsWith("Last played: Game") || carousel, was)
            val held = java.util.concurrent.CountDownLatch(1); stage.coldStart(held); stage.open("home", size, settled = false); val seen = frames(held); stage.settle()
            val still = seen.map { it.second }.dropWhile { it == "(nothing)" }.distinct()
            if (carousel) { if (seen.first().first.none { it.startsWith("Last played: Game") }) wrong += "$size, carousel: it comes later: ${seen.map { it.first }}"; if (still.size > 1) wrong += "$size, carousel: $still" }
            else { if (!seen.first().first.first().startsWith("Last played: Game")) wrong += "$size: the first cards are ${seen.first().first}"; if (seen.map { it.first }.distinct().size > 1) wrong += "$size: the cards moved: ${seen.map { it.first }.distinct()}"; if (still != listOf("Last played: Game")) wrong += "$size: the highlight was on $still" }
            if (!carousel && on() != was) wrong += "$size: it ends on '${on()}', and stood on '$was' before"
        }
        none(wrong)
    }

    @Test
    fun `at the very first opening the game last played may come after the emulators, and the highlight is on it unless the player went to an emulator, which stays theirs`() {
        val wrong = mutableListOf<String>(); stage.library(); stage.engine.store.setFlag("home:carousel", false)
        for (size in Size.entries) for (goes in listOf(false, true)) {
            stage.engine.store.setText("home:last", ""); val held = java.util.concurrent.CountDownLatch(1); stage.coldStart(held); stage.open("home", size, settled = false)
            var to: String? = null; var late = false
            frames(held) { if (stage.begins("Last played") == null) late = true; if (goes && to == null && on().startsWith("RetroArch")) { stage.press(Key.RIGHT); to = on().substringBefore(":") }; !goes || to != null }
            stage.settle(); if (!late) wrong += "$size: it did not come later"; if (stage.begins("Last played") == null) wrong += "$size: it never came"
            val now = on(); if (if (goes) now.substringBefore(":") != to || to == "RetroArch" else !now.startsWith("Last played: Game")) wrong += "$size, goes $goes: the highlight ends on '$now', the player went to '$to'"
            stage.press(Key.A); if (goes && to!! !in stage.begins("Back")!!.name || !goes && !stage.has("Delete")) wrong += "$size, goes $goes: A on '$now' opened something else"
        }
        none(wrong)
    }

    @Test
    fun `a game last played that is gone at the next start takes its card with it, and a highlight the player moved stays on its emulator`() {
        val wrong = mutableListOf<String>(); stage.library()
        for (carousel in listOf(false, true)) {
            stage.engine.store.setFlag("home:carousel", carousel); stage.open("home")
            stage.engine.store.setText("home:last", stage.engine.store.text("home:last")!!.replace("gba/Game.gba", "gba/Gone.gba").replace("Game", "Gone"))
            val held = java.util.concurrent.CountDownLatch(1); stage.coldStart(held); stage.open("home", settled = false); var moved = false; val seen = mutableListOf<String>()
            frames(held) { if (!moved && on() != "(nothing)") { moved = true; stage.press(Key.RIGHT) }; if (moved) seen += if (carousel) stage.thing(on()).name.substringBefore(" of") + "/" + stage.things().filter { it.name.substringBefore(":") in emulators }.minByOrNull { kotlin.math.abs(it.bounds.center.x - stage.screen.center.x) }?.name?.substringBefore(":") else on().substringBefore(":"); moved }
            stage.settle(); if (stage.things().any { it.name.startsWith("Last played: Gone") }) wrong += "carousel $carousel: the card of a game that is gone stays"
            val on = seen.map { it.substringAfter("/") }.distinct(); if (on != listOf("RetroArch")) wrong += "carousel $carousel: the highlight went by itself: ${seen.distinct()}"
        }
        none(wrong)
    }

    @Test
    fun `everything that is pressed on Home, on an emulator's page, a game's page and Activity is large enough for a finger, on both screens`() {
        val wrong = linkedSetOf<String>()
        stage.library()
        for (size in Size.entries) for (page in listOf("home", "emu|retroarch", io.github.anakin06labs.pixelrelay.app.gamePage("gba/Game.gba", "retroarch"), "link|ppsspp", "history")) {
            stage.open(page, size)
            // The letters beside a long list are an index, small on purpose.
            wrong += LayoutChecks.tooSmall(stage).filter { "'Letter " !in it }.map { "$size, ${page.substringBefore('|')}: $it" }
            if (page == "home" || page.startsWith("emu")) { stage.press(Key.Y); wrong += LayoutChecks.tooSmall(stage).map { "$size, ${page.substringBefore('|')}, Search: $it" } }
        }
        none(wrong.toList())
    }

    @Test
    fun `each card of Home opens what it shows, by A and by a tap, and B comes back to that card`() {
        stage.library(); home()
        val wrong = mutableListOf<String>()
        // By the controller: across the cards in their order.
        stage.press(Key.A)
        assertTrue(stage.has("Delete") && stage.begins("Save · ") != null, "'Last played' did not open the game's page:\n" + stage.describe())
        stage.press(Key.B)
        if (!on().startsWith("Last played")) wrong += "back from the game's page the highlight is on '${on()}'"
        for (way in listOf(Key.RIGHT, Key.RIGHT, Key.DOWN)) {
            stage.press(way)
            val card = on(); val name = card.substringBefore(":")
            assertTrue(name in emulators, "the highlight is on '$card'")
            stage.press(Key.A)
            if (stage.begins("Played")?.selected != true || name !in stage.begins("Back")!!.name) wrong += "'$name' did not open that emulator on Played"
            // An emulator without a game has nothing the highlight could stand on: there is none, and not one on the bar, and every button still answers.
            if (stage.has("Games listed: 0")) { if (stage.things().any { it.highlighted }) wrong += "on the page of $name, which lists nothing, the highlight is on '${on()}'"; if (stage.words().none { it.text == "No games played" }) wrong += "the page of $name says nothing of its being empty"; stage.press(Key.RB); if (stage.begins("On device")?.selected != true) wrong += "RB does nothing on the page of $name"; stage.press(Key.LB) }
            else stage.lost()?.let { wrong += "on the page of $name: $it" }
            stage.press(Key.B)
            if (on() != card) wrong += "back from $name the highlight is on '${on()}'"
        }
        // By a finger.
        stage.tap(stage.begins("PokeDaisy: ")!!)
        if ("PokeDaisy" !in stage.begins("Back")!!.name || !stage.has("On server")) wrong += "a tap on PokeDaisy's card did not open it"
        stage.tap(stage.begins("Back")!!)
        if (!onHome()) wrong += "a tap on Back did not lead to Home"
        stage.press(Key.DOWN)
        stage.lost()?.let { wrong += "the first press after a finger's Back: $it" }
        none(wrong)
    }

    @Test
    fun `the carousel shows each card in turn, A opens the one in the middle, B comes back to it, and the view is still chosen when the app is opened again`() {
        stage.library(); home()
        stage.press(Key.SELECT)
        stage.picture("carousel")
        val wrong = mutableListOf<String>()
        assertTrue(stage.begins("Card 1 of 5") != null, "Select did not bring up the carousel:\n" + stage.describe())
        if (on() != "Card 1 of 5") { wrong += "as the carousel comes up the highlight is on '${on()}'"; stage.press(Key.DOWN) }
        stage.press(Key.LEFT); if (on() != "Card 1 of 5") wrong += "left of the first card is '${on()}'"
        for (at in 2..5) { stage.press(Key.RIGHT); if (on() != "Card $at of 5") wrong += "right led to '${on()}', not to card $at"; stage.lost()?.let { wrong += it } }
        stage.press(Key.RIGHT); if (on() != "Card 5 of 5") wrong += "right of the last card is '${on()}'"
        stage.press(Key.LEFT, 2); stage.press(Key.A)
        if (!stage.has("On server")) wrong += "A on the third card opened no emulator:\n" + stage.describe()
        stage.press(Key.B)
        if (on() != "Card 3 of 5") wrong += "back from the emulator the highlight is on '${on()}'"
        // Up and down lead nowhere from here: every control of the bar has its own button.
        for (way in listOf(Key.UP, Key.DOWN)) { stage.press(way); if (on() != "Card 3 of 5") wrong += "$way from the carousel leads to '${on()}'" }
        // Closed and opened again, as on the next day.
        stage.open("home")
        if (stage.begins("Card ") == null) wrong += "opened again, Home shows the grid"
        none(wrong)
    }

    /** The ten emulators whose saves are synced: with "Last played" a carousel of eleven cards, as long as it gets. */
    private val ten get() = io.github.anakin06labs.pixelrelay.app.Emulators.known.filter { io.github.anakin06labs.pixelrelay.app.Emulators.synced(it.id) }.map { it.id to it.name }.also { assertEquals(10, it.size, "$it") }

    @Test
    fun `with ten emulators and the carousel at its last card, Activity, Settings and its parts are drawn as from the first card, and a tap beside their rows does nothing on Home`() {
        val wrong = mutableListOf<String>()
        for (size in Size.entries) {
            stage.setUp(emulators = ten); stage.engine.store.setFlag("home:carousel", true); stage.open("home", size)
            stage.until("the game last played is read") { stage.settle(300); stage.begins("Card 1 of 11") != null }
            // The other tabs are made ready a moment after the first.
            stage.settle(4_000)
            /** What is under the bar, where nothing moves by itself, on each page gone to from Home as it stands. */
            fun pages(): Map<String, android.graphics.Bitmap> {
                val seen = linkedMapOf<String, android.graphics.Bitmap>()
                fun look(what: String) { stage.settle(1_500); val top = (60 * stage.thing("Back".takeIf(stage::has) ?: "Home").scale).toInt(); seen[what] = stage.drawn().let { android.graphics.Bitmap.createBitmap(it, 0, top, it.width, it.height - top) } }
                stage.press(Key.RB); look("Activity"); stage.press(Key.RB); look("Settings")
                for (row in listOf("Server", "Emulators", "Games", "Appearance", "Permissions", "Help", "More")) { stage.press(Key.A); look("Settings, $row"); stage.press(Key.B); stage.press(Key.DOWN) }
                stage.press(Key.UP, 7); stage.press(Key.LB, 2)
                return seen
            }
            val first = pages()
            stage.press(Key.RIGHT, 10); assertEquals("Card 11 of 11", on())
            for ((page, shot) in pages()) {
                val before = first.getValue(page); var other = 0
                for (x in 0 until shot.width) for (y in 0 until shot.height) if (shot.getPixel(x, y) != before.getPixel(x, y)) other++
                if (other > 0) { wrong += "$size, $page: $other points are drawn otherwise than from the first card" }
            }
            assertEquals("Card 11 of 11", on(), "Home is not as it was left")
            // A finger beside what the page shows reaches nothing of Home, whose cards lie to the side. Help is the shortest page.
            stage.press(Key.RB, 2); stage.tap(stage.begins("Help")!!)
            if (wrong.isNotEmpty()) stage.picture("from-the-last-card")
            for (down in listOf(0.55f, 0.7f, 0.9f)) for (across in 1..19) stage.finger(androidx.compose.ui.geometry.Offset(stage.screen.width * across / 20, stage.screen.height * down))
            if (stage.things().none { it.name.startsWith("Questions") }) wrong += "$size: a tap beside the rows of Help left the page"
            stage.press(Key.B); stage.press(Key.LB, 2)
            if (stage.begins("Card 11 of 11") == null) wrong += "$size: a tap on a page beside Home turned Home's cards, to ${stage.begins("Card ")?.name}"
            stage.close()
        }
        none(wrong)
    }

    @Test
    fun `Search on Home finds a game in each emulator that has it, a result opens its page, and B leads back to the results and then to Home`() {
        stage.library(); stage.open("home")
        val wrong = mutableListOf<String>()
        stage.press(Key.Y); stage.type("game")
        stage.picture("search")
        val results = stage.things().filter { it.name.startsWith("Game: ") && it.pressable }
        assertEquals(2, results.size, "'Game' is played in RetroArch and in PokeDaisy:\n" + stage.describe())
        // From the text box the controller gets to the results.
        stage.toResults { it.startsWith("Game: ") }?.let { wrong += it }
        val byKeys = on().startsWith("Game: ")
        if (byKeys) stage.press(Key.A) else stage.tap(results.first())
        if (!stage.has("Delete")) wrong += "A on a result did not open the game's page:\n" + stage.describe()
        stage.press(Key.B)
        if (stage.things().count { it.name.startsWith("Game: ") && it.pressable } != 2) wrong += "B from the game's page did not lead back to the results:\n" + stage.describe()
        else if (byKeys && !on().startsWith("Game: ")) wrong += "back at the results the highlight is on '${on()}'"
        stage.press(Key.B)
        if (!onHome()) wrong += "B did not close Search"
        // A game that is only on the server, and nonsense, are both answered in words.
        stage.press(Key.Y); stage.type("zzzz")
        if (!stage.has("No results")) wrong += "nothing is said when nothing is found"
        stage.press(Key.B); stage.press(Key.DOWN); stage.lost()?.let { wrong += "with Search closed, after down: $it" }
        none(wrong)
    }

    @Test
    fun `an emulator locked by Android is said on Home, and X leads to the page that unlocks it and B back`() {
        stage.library(unlocked = false); stage.open("home")
        val card = assertNotNull(stage.card(), "no bottom card for a locked emulator:\n" + stage.describe())
        assertTrue("Not synced" in card.name && "Unlock" in stage.inside(card).map { it.name }, card.name)
        val stood = on()
        stage.press(Key.X)
        assertTrue(!onHome() && stage.things().any { it.name.contains("Unlock") }, "X did not lead to Unlock:\n" + stage.describe())
        stage.press(Key.B)
        assertTrue(onHome()); assertEquals(stood, on(), "back on Home the highlight moved")
    }

    @Test
    fun `with the server away Home says so at once with nothing to press, its games can still be opened, and the card goes when the server is back`() {
        stage.library(); home()
        // On a fast computer the page is there before the word of the save that has just gone up is over.
        stage.until("the word that a save is synced is over") { stage.settle(300); stage.card()?.name?.contains("Synced") != true }
        assertNull(stage.card(), "a card is up while all is synced: " + stage.card()?.name)
        stage.server.down = true; stage.engine.sync()
        stage.until("the server is known to be away") { !stage.engine.snapshot.value.running }
        stage.settle(2_000); stage.picture("server-away")
        val card = assertNotNull(stage.card(), "nothing is said of the server being away")
        assertTrue("Server not reached" in card.name && "Saves sync when it is back" in card.name, card.name)
        assertEquals(emptyList(), stage.inside(card).filter { it.pressable }.map { it.name })
        stage.press(Key.A)
        assertTrue(stage.has("Delete"), "the last game cannot be opened while the server is away")
        stage.press(Key.B)
        stage.server.down = false; stage.engine.sync()
        stage.until("the server is known to be back") { !stage.engine.snapshot.value.running }
        stage.settle(4_000)
        assertNull(stage.card(), "the card stays after the server is back: " + stage.card()?.name)
    }

    @Test
    fun `on both screens Home, its carousel and its search results have no word cut and nothing out of reach, with the bottom card up`() {
        val wrong = mutableListOf<String>()
        stage.library(unlocked = false)
        for (size in Size.entries) {
            stage.engine.store.setFlag("home:carousel", false)
            stage.open("home", size)
            assertNotNull(stage.card(), "the bottom card is not up")
            fun look(what: String) { stage.picture(what); wrong += LayoutChecks.laidOut(stage).map { "$size, $what: $it" } }
            look("grid-with-card")
            stage.press(Key.DOWN, 3); look("grid-foot-with-card")
            // In the carousel the cards beside the middle one are cut at the sides, which shows that there is more.
            stage.press(Key.SELECT); stage.picture("carousel-with-card")
            wrong += LayoutChecks.laidOut(stage, mayBeCut = { it.bounds.center.x !in stage.screen.width / 3..stage.screen.width * 2 / 3 }).map { "$size, carousel-with-card: $it" }
            stage.press(Key.SELECT)
            stage.press(Key.Y); stage.type("a"); stage.picture("search-with-card")
            // Where the highlight is while words are typed is looked at by the test of Search.
            wrong += LayoutChecks.laidOut(stage, highlights = stage.things().count { it.highlighted }).map { "$size, search-with-card: $it" }
        }
        none(wrong)
    }

    @Test
    fun `Home in view on a second screen follows a save from the moment it is written`() {
        stage.library(); stage.engine.store.setFlag("home:carousel", false); stage.open("home"); stage.settle(1_000)
        fun card() = stage.things().single { it.described.startsWith("RetroArch: ") }.described
        assertTrue("Synced" in card(), card())
        stage.engine.wrote(io.github.anakin06labs.pixelrelay.app.Engine.RETROARCH); stage.settle(300); assertTrue("Synced" !in card(), "it still says so: ${card()}")
    }

    @Test
    fun `a newer version is offered on Home once a day after everything that needs the player, goes when the player goes on, and About offers it too`() {
        val content = ByteArray(2_000) { 5 }; val started = java.util.concurrent.atomic.AtomicInteger(); val new = io.github.anakin06labs.pixelrelay.app.Release("0.9.2", 24L shl 20, "0", "http://127.0.0.1:1/x.apk")
        val phone = object : io.github.anakin06labs.pixelrelay.app.Installer { override val running = io.github.anakin06labs.pixelrelay.app.Apk("a", 1, setOf("s")); override fun inspect(file: java.io.File) = null; override fun install(file: java.io.File, asked: () -> Unit, ended: (io.github.anakin06labs.pixelrelay.app.Installer.End) -> Unit) = Unit }
        fun updater() = io.github.anakin06labs.pixelrelay.app.Updater(java.io.File(stage.saves, "update"), "0.2.0", phone, { listOf(new.version, new.size, new.sha256, new.url).joinToString("\n") }, {}, { System.currentTimeMillis() }, {}, { true }, { true }, start = { started.incrementAndGet() })
        try {
            stage.library(); io.github.anakin06labs.pixelrelay.app.Updates.forTest = updater(); val wrong = mutableListOf<String>(); assertTrue(content.isNotEmpty())
            for (size in Size.entries) {
                stage.engine.store.setText("update:shown", ""); stage.open("home", size); stage.settle(1_500); stage.picture("update-ready")
                val card = assertNotNull(stage.card(), "$size: nothing is offered:\n" + stage.describe()); for (want in listOf("PixelRelay", "Version 0.9.2", "Update ready", "24 MB")) if (want !in card.name) wrong += "$size: the card says '${card.name}', not '$want'"
                wrong += LayoutChecks.laidOut(stage, mayBeCut = { it.bounds.center.x !in stage.screen.width / 3..stage.screen.width * 2 / 3 && it.bounds.bottom < card.bounds.top }).map { "$size: $it" }
                // On to another page and back: it was seen today.
                stage.press(Key.RB); stage.settle(600); if (stage.card() != null) wrong += "$size: the card follows to Activity: " + stage.card()!!.name; stage.press(Key.LB); stage.settle(1_000); if (stage.card() != null) wrong += "$size: offered twice on one day"
            }
            stage.open("home"); stage.settle(1_000); if (stage.card() != null) wrong += "opened again the same day it is offered again"
            // About has it at any time.
            stage.open("about"); stage.settle(1_000); stage.picture("update-about"); val row = stage.things().first { "Version" in it.name && it.scroll != null }
            if ("0.9.2 is ready" !in row.name || !row.pressable) wrong += "About says '${row.name}'"; if (!on().startsWith("PixelRelay")) wrong += "About opens on '${on()}'"
            stage.press(Key.A); stage.settle(600); assertEquals(1, started.get(), "Update in About did nothing"); stage.picture("update-downloading"); if (stage.card()?.name?.contains("Downloading") != true) wrong += "the card says '${stage.card()?.name}' while it is fetched"
            none(wrong)
        } finally { io.github.anakin06labs.pixelrelay.app.Updates.forTest = null }
    }

    @Test
    fun `Search on Home finds a game that is only on the server, as Search in an emulator does, and leads to it under On server, where it is downloaded`() {
        val wrong = mutableListOf<String>()
        for (size in Size.entries) for (list in listOf(true, false)) {
            val how = "$size, " + if (list) "list" else "grid"
            stage.server.games.clear(); stage.library(); stage.engine.store.setFlag("emu:list", list); stage.open("home", size)
            fun titles() = stage.things().filter { it.pressable && it.scroll != null && ": " in it.name }.map { it.name.substringBefore(":") }
            stage.press(Key.Y); stage.type("tower"); stage.picture("search-on-server-" + if (list) "list" else "grid")
            if (titles().distinct() != listOf("Glass Tower")) { wrong += "$how: 'tower' finds ${titles()}:\n" + stage.describe(); stage.close(); continue }
            wrong += LayoutChecks.laidOut(stage, highlights = stage.things().count { it.highlighted }).map { "$how, a result on the server: $it" }
            // What is here comes first, and what an emulator's own Search finds is found here too.
            stage.type("orchard"); if (titles().take(2) != listOf("Iron Orchard", "Wild Orchard")) wrong += "$how: 'orchard' finds ${titles()}"
            stage.type("tower"); stage.toResults { it.startsWith("Glass Tower") }?.let { wrong += "$how: $it" }
            stage.press(Key.A); stage.settle(1_500)
            if (stage.things().none { it.name == "On server" && it.selected == true } || !on().startsWith("Glass Tower")) wrong += "$how: the result leads to '${on()}':\n" + stage.describe()
            stage.picture("led-to-on-server-" + if (list) "list" else "grid")
            // B leads back to the results, with the highlight on the one that was opened.
            stage.press(Key.B); if (!on().startsWith("Glass Tower")) wrong += "$how: back at the results the highlight is on '${on()}'"
            stage.press(Key.A); stage.settle(1_500)
            // Fetched there: ticked in the grid and X on the card, or in the list A onto its details, where the highlight is on "Download", and A.
            stage.press(Key.A); if (list && on() != "Download") wrong += "$how: A on the game leads to '${on()}'"; stage.press(if (list) Key.A else Key.X)
            runCatching { stage.until("it is on the handheld", 10) { java.io.File(stage.games, "gba/Glass Tower.gba").isFile && stage.engine.library.flow.value.transfers.all { it.done } } }.onFailure { wrong += "$how: it was not downloaded" }
            stage.close()
        }
        none(wrong)
    }

    @Test
    fun `a result of Search on Home has the highlight under On server however long the emulator's games take to be read`() {
        val wrong = mutableListOf<String>()
        // The games of an emulator's page are read on another thread, and on a handheld they come after the page. Held here, and let go so many pictures after the press.
        for ((list, pictures) in listOf(0, 3, 6, 9, 12, 15, 18, 21).map { false to it } + listOf(0, 9).map { true to it }) {
            val how = (if (list) "list" else "grid") + ", the games read " + pictures + " pictures after the press"
            stage.server.games.clear(); stage.library(); stage.engine.store.setFlag("emu:list", list); stage.open("home")
            stage.press(Key.Y); stage.type("tower")
            val lost = stage.toResults { it.startsWith("Glass Tower") }
            if (lost != null) { wrong += "$how: $lost"; stage.close(); continue }
            val read = java.util.concurrent.CountDownLatch(1); stage.engine.pageReadForTest = { read.await(20, java.util.concurrent.TimeUnit.SECONDS) }
            stage.send(Key.A); repeat(pictures) { stage.step(16) }
            read.countDown(); stage.engine.pageReadForTest = null; stage.until("the games are read") { !stage.busy() }
            repeat(40) { stage.step(16) }; stage.settle(1_000)
            if (stage.things().none { it.name == "On server" && it.selected == true } || !on().startsWith("Glass Tower")) wrong += "$how: the result leads to '${on()}'"
            stage.close()
        }
        none(wrong)
    }

    @Test
    fun `while everything is paused one card says so on every page, no emulator says that its sync is off, and Resume ends it`() {
        val wrong = mutableListOf<String>()
        for (size in Size.entries) {
            stage.library(); stage.engine.store.setFlag("home:carousel", false); stage.engine.store.pausedAll = true
            // One whose own sync is switched off goes on saying so.
            stage.engine.remove("ppsspp", "PPSSPP")
            stage.engine.sync(); stage.until("the look is over") { !stage.engine.snapshot.value.running }
            fun said() = stage.card()?.let(stage::wordsIn).orEmpty().map { it.text }
            for (page in listOf("home", "history", "settings", "emu|retroarch", io.github.anakin06labs.pixelrelay.app.gamePage("gba/Game.gba", "retroarch"), "link|retroarch", "about")) {
                stage.open(page, size); stage.settle(1_500); stage.picture("paused")
                if (said() != listOf("PixelRelay", "Paused", "X", "Resume")) wrong += "$size, $page: the card says ${said()}"
                // Home says it of the one that is off, and Activity keeps when it was switched off.
                if (page !in setOf("home", "history") && stage.words().any { it.text == "Sync off" }) wrong += "$size, $page says that a sync is off"
                wrong += LayoutChecks.laidOut(stage).map { "$size, $page: $it" }
            }
            stage.open("home", size); stage.settle(1_500)
            for (one in listOf("RetroArch: Paused", "PokeDaisy: Paused", "PPSSPP: Sync off")) if (!stage.has(one)) wrong += "$size: Home does not say '$one':\n" + stage.describe()
            stage.press(Key.X); stage.settle(1_000)
            if (stage.engine.store.pausedAll || "Paused" in said()) wrong += "$size: X did not end the pause: ${said()}"
            // From the press on, and before any look: they are being checked, and none is paused or off any more.
            for (one in listOf("RetroArch: Checking", "PokeDaisy: Checking", "PPSSPP: Sync off")) if (!stage.has(one)) wrong += "$size: right after Resume Home does not say '$one':\n" + stage.describe()
            stage.engine.sync(); stage.until("the look is over") { !stage.engine.snapshot.value.running }; stage.settle(1_500)
            if (stage.begins("RetroArch: ")?.name != "RetroArch: Synced") wrong += "$size: resumed and looked at, Home says '${stage.begins("RetroArch: ")?.name}'"
            stage.close()
        }
        none(wrong)
    }

    @Test
    fun `after a restart without Wi-Fi and with the SD card out, Home, the emulator and its settings say what the saves wait for, and none asks for a folder`() {
        val wrong = mutableListOf<String>(); val access = io.github.anakin06labs.pixelrelay.app.ProtectedAccess
        try {
            for (size in Size.entries) for ((id, name, folder) in listOf(Triple("nethersx2", "NetherSX2", "/storage/emulated/0/Android/data/xyz.aethersx2.android/files/memcards"), Triple("ppsspp", "PPSSPP", "/storage/1A2B-3C4D/PSP/SAVEDATA"))) {
                val restarted = id == "nethersx2"; val reason = if (restarted) "Saves are locked after a restart" else "Saves cannot be reached"; val then = if (restarted) "Turn Wi-Fi on once" else "SD card not found"
                stage.setUp(); stage.engine.store.setFlag("home:carousel", false); stage.engine.pairedForTest = true; access.shut = restarted
                stage.since(restarted = true, wifi = false)
                stage.engine.give(id, folder, name); stage.engine.store.setFlag("look:$id", false); stage.engine.store.setFlag("live:$id", true)
                stage.engine.sync(); stage.until("the look is over") { !stage.engine.snapshot.value.running }; access.shut = restarted
                fun said() = stage.card()?.let(stage::wordsIn).orEmpty().map { it.text }
                for (page in listOf("home", "emu|$id", "link|$id")) {
                    stage.open(page, size); stage.settle(1_500); stage.picture("waits-" + if (restarted) "wifi" else "card")
                    if (said() != listOf(name, reason, "Not synced", then)) wrong += "$size, $page: the card says ${said()}"
                    if (stage.words().any { it.text == "Choose" }) wrong += "$size, $page asks for a folder:\n" + stage.describe()
                    // An emulator with no games here has nothing for the highlight.
                    wrong += LayoutChecks.laidOut(stage, highlights = stage.things().count { it.highlighted }).map { "$size, $page: $it" }
                    if (page == "home" && stage.begins("$name: ")?.name != "$name: Not synced") wrong += "$size: Home says '${stage.begins("$name: ")?.name}'"
                    if (page.startsWith("link") && stage.words().none { it.text == if (restarted) "Locked after a restart" else then }) wrong += "$size: the settings do not say it:\n" + stage.describe()
                }
                access.shut = false; stage.close()
            }
        } finally { access.shut = false }
        none(wrong)
    }

    @Test
    fun `after a folder was chosen by hand Home and the game say to save once in the game, until one save there settles it`() {
        val wrong = mutableListOf<String>()
        for (size in Size.entries) {
            stage.setUp(); stage.engine.store.setFlag("home:carousel", false); stage.engine.store.setFlag("live:retroarch", false); stage.engine.sync(); stage.until("the look is over") { !stage.engine.snapshot.value.running }
            fun words() = stage.words().map { it.text }
            stage.open("home", size); stage.settle(1_500); stage.picture("save-once"); wrong += LayoutChecks.laidOut(stage).map { "$size, Home: $it" }
            if (stage.begins("RetroArch: ")?.name != "RetroArch: Save once in the game") wrong += "$size: Home says '${stage.begins("RetroArch: ")?.name}'"
            stage.press(Key.SELECT); if ("Save once in the game" !in words()) wrong += "$size: the carousel does not say it: ${words()}"; stage.press(Key.SELECT)
            for (list in listOf(true, false)) {
                stage.engine.store.setFlag("emu:list", list); stage.open("emu|retroarch", size); if (!list) stage.press(Key.A); stage.settle(1_500); stage.picture("save-once-" + if (list) "list" else "page")
                if ("Not synced · Save once in the game" !in words()) wrong += "$size, ${if (list) "in the list" else "on its page"} the game says ${words().filter { "sync" in it.lowercase() }}"
                wrong += LayoutChecks.laidOut(stage).map { "$size, list $list: $it" }
            }
            // The save that settles it: at the end, as the next scene begins with none.
            if (size == Size.entries.last()) { stage.play("Game", 5, 61); stage.open("home", size); stage.settle(1_500)
            if (stage.begins("RetroArch: ")?.name != "RetroArch: Synced") wrong += "$size: after a save in the game Home says '${stage.begins("RetroArch: ")?.name}'" }
            stage.close()
        }
        none(wrong)
    }

    /** What is wrong with Back, which leads to a page called [name], or to one it has no name for; and with who the bar says the page is about. */
    private fun back(where: String, name: String?, whose: String): List<String> {
        stage.settle(800); val said = stage.begins("Back")?.words ?: return listOf("$where there is no Back:\n" + stage.describe())
        return listOfNotNull(
            "$where Back says '$said' and leads to ${name ?: "a page it has no name for"}".takeIf { said != listOfNotNull("B", name).joinToString(" ") },
            "$where nothing in the bar says $whose".takeIf { stage.words().none { it.text == whose && it.seen.bottom < 60 * stage.begins("Back")!!.scale } },
        )
    }

    @Test
    fun `the folder browser's Back names the emulator only where it leads to it, and whose folder is chosen stays in the bar`() {
        val wrong = mutableListOf<String>()
        for (size in Size.entries) {
            stage.twoFolders(); stage.open("home", size); stage.press(Key.X); wrong += back("$size: Choose on Home", null, "melonDS"); stage.picture("browser-from-home"); wrong += LayoutChecks.laidOut(stage).map { "$size, the browser from Home: $it" }
            // From the emulator's settings, and inside a folder, where B goes up one.
            stage.open("link|melonds", size); stage.settle(1_500); stage.press(Key.X); wrong += back("$size: Choose in its settings", "melonDS", "melonDS")
            stage.press(Key.A); wrong += back("$size: in a folder", null, "melonDS"); stage.picture("browser-in-a-folder"); wrong += LayoutChecks.laidOut(stage).map { "$size, the browser in a folder: $it" }
            stage.press(Key.B); wrong += back("$size: come back to the places", "melonDS", "melonDS"); stage.close()
        }
        none(wrong)
    }

    @Test
    fun `Back carries the name of the page it leads to or none, and whose game a page is about stays on it`() {
        val wrong = mutableListOf<String>()
        for (size in Size.entries) {
            stage.library(); stage.engine.store.setFlag("home:carousel", false); stage.engine.store.setFlag("emu:list", false); stage.open("home", size)
            stage.until("the game last played is read") { stage.settle(200); stage.begins("Last played") != null }
            stage.press(Key.A); wrong += back("$size: from Home's Last played", null, "RetroArch"); stage.picture("game-from-home"); wrong += LayoutChecks.laidOut(stage).map { "$size, a game from Home: $it" }; stage.press(Key.B)
            if (!onHome()) wrong += "$size: B did not lead to Home"
            stage.open("emu|retroarch", size); stage.press(Key.A); wrong += back("$size: from the emulator", "RetroArch", "RetroArch"); stage.picture("game-from-emulator"); stage.close()
            // Settings: Disko's page is behind Emulators; a part can be opened from Activity.
            stage.library(); stage.open("settings", size); stage.press(Key.DOWN); stage.press(Key.A); wrong += back("$size: a part", "Settings", "Emulators")
            stage.press(Key.DOWN, 2); stage.press(Key.A); wrong += back("$size: Disko's page", "Emulators", "Disko"); stage.press(Key.B); wrong += back("$size: from Disko's page", "Settings", "Emulators"); stage.close()
        }
        none(wrong)
    }

    // ---- PR-PROJECT-1.4: development switches do nothing in the app users get ----

    @Test
    fun `in the app users get nothing but a page to open is taken from what another app hands it, and a development build takes its switches`() {
        // Every name the code reads from what it is started with, so that a new one is tried by itself.
        val sources = java.io.File("src/main/kotlin").walkTopDown().filter { it.extension == "kt" }.joinToString("\n") { it.readText() }
        val read = Regex("get(String|Int|Boolean|Long|Float)Extra\\(\"([A-Za-z]+)\"").findAll(sources).map { it.groupValues[2] to it.groupValues[1] }.toSet()
        assertTrue(read.map { it.first }.containsAll(listOf("open", "updateFrom", "setupPage", "screen")), read.toString())
        fun Intent.all() { for ((name, kind) in read) if (name != "open") when (kind) {
            "String" -> putExtra(name, if (name == "screen") "settings" else if (name == "updateFrom") "http://127.0.0.1:1/x.json" else "build_number")
            "Int" -> putExtra(name, 2); "Boolean" -> putExtra(name, true); "Long" -> putExtra(name, 2L); else -> putExtra(name, 2f)
        } }
        stage.setUp(); val app = org.robolectric.RuntimeEnvironment.getApplication(); val flags = app.applicationInfo.flags
        fun kept() = java.io.File(app.applicationInfo.dataDir, "shared_prefs").listFiles().orEmpty().map { it.nameWithoutExtension }.flatMap { file -> app.getSharedPreferences(file, 0).all.map { (key, value) -> "$file/$key" to value.toString() } }.toMap()
        fun inSettings() = stage.things().any { it.words.startsWith("Server ") && it.scroll != null }
        fun started() = generateSequence { org.robolectric.Shadows.shadowOf(app).nextStartedActivity }.toList().size
        try {
            app.applicationInfo.flags = flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE.inv()
            stage.open("home"); stage.settle(); val before = kept(); started()
            stage.open("settings") { all() }; stage.settle()
            assertTrue(!inSettings() && stage.things().any { "Last played" in it.described || it.described.startsWith("Card ") }, "it opened where it was told: " + stage.describe()); assertEquals(0, started(), "it opened something of Android's")
            assertEquals(emptyMap(), kept().filter { (key, value) -> before[key] != value && !key.endsWith("lastRunMillis") && !key.endsWith("lastRun") }, "something was kept")
            assertFalse(io.github.anakin06labs.pixelrelay.app.ProtectedAccess.pretendLocked); assertEquals(0L, io.github.anakin06labs.pixelrelay.app.ProtectedAccess.unlockedAt); assertTrue(stage.engine.store.setupDone)
            // A page of the app's own is what its notifications ask for.
            stage.open("home") { putExtra("open", "emu|retroarch") }; stage.settle(1_000); assertTrue(stage.has("Played"), stage.describe())
            // In a development build the same switches do what they are for.
            app.applicationInfo.flags = flags or android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE
            stage.open("settings") { putExtra("updateFrom", "http://127.0.0.1:1/x.json") }; stage.settle(); assertTrue(inSettings(), stage.describe()); assertEquals("http://127.0.0.1:1/x.json", stage.engine.store.text(io.github.anakin06labs.pixelrelay.app.Updates.TRIAL))
        } finally { app.applicationInfo.flags = flags; io.github.anakin06labs.pixelrelay.app.ProtectedAccess.pretendLocked = false; io.github.anakin06labs.pixelrelay.app.ProtectedAccess.unlockedAt = 0 }
    }

    // ---- PR-MATCH-5: an emulator that is not installed ----

    private val apps = mutableMapOf<String, Boolean>()
    /** Android says that PokeDaisy was taken off, or is installed again. "Game" has a save in it, and one in RetroArch. */
    private fun poke(there: Boolean) {
        val all = listOf(io.github.anakin06labs.pixelrelay.app.Engine.RETROARCH to "RetroArch", "ppsspp" to "PPSSPP", "nethersx2" to "NetherSX2", "pokedaisy" to "PokeDaisy").filter { there || it.first != "pokedaisy" }.map { stage.emulator(it.first, it.second) }
        val packages = all.map { it.packageName }.toSet(); stage.engine.presentForTest = { it in packages }
        io.github.anakin06labs.pixelrelay.app.Engine.installedForTest = { all }
        io.github.anakin06labs.pixelrelay.app.Emulators.javaClass.getDeclaredField("lastLook").apply { isAccessible = true }.set(null, Long.MAX_VALUE / 2 to all)
        if (there) stage.engine.whoIsHere() else assertTrue(stage.engine.removed(stage.emulator("pokedaisy", "PokeDaisy").packageName))
        repeat(2) { stage.engine.sync(); stage.until("a look ends") { !stage.engine.busy } }
        if (!there) stage.until("nothing of it is left to go") { stage.engine.sync(); Thread.sleep(100); stage.engine.safeThere("pokedaisy") }
    }
    private fun warned(): Boolean = stage.things().any { it.described == "Hide PokeDaisy?" || it.described == "PokeDaisy is not installed" }

    @Test
    fun `an emulator that was taken off stands gray with a minus on its corner, is hidden after a question, and nothing in the app leads to a page of it`() {
        stage.library(); stage.engine.whoIsHere()
        for ((size, light) in listOf(Size.NOVA to false, Size.DUO to true)) for (carousel in listOf(false, true)) {
            poke(there = true); poke(there = false)
            stage.engine.store.setFlag("home:carousel", carousel); stage.open("home", size, light); stage.settle(1_500)
            fun onGray() = if (carousel) stage.things().any { it.described.startsWith("Hide PokeDaisy") } else stage.highlighted()?.described?.startsWith("PokeDaisy: Not installed") == true
            var most = 14; while (!onGray() && most-- > 0) stage.press(if (carousel) Key.RIGHT else if (most % 4 == 0) Key.DOWN else Key.RIGHT)
            if (!onGray()) { most = 8; while (!onGray() && most-- > 0) stage.press(Key.LEFT) }
            assertTrue(onGray(), "the gray card is not reached: " + stage.describe()); val view = if (carousel) "carousel" else "grid"
            stage.picture("gray-$view")
            // The minus takes a finger's width, and is whole on the screen.
            val minus = stage.things().single { it.described == "Hide PokeDaisy" }; assertTrue(minus.bounds.width / minus.scale >= 40, "the minus is ${minus.bounds.width / minus.scale} wide"); assertTrue(minus.bounds.center.x < stage.screen.width && minus.bounds.center.y > 0)
            // A asks, with the highlight on Cancel. Cancel changes nothing.
            stage.press(Key.A); assertTrue(warned(), stage.describe()); assertTrue(stage.words().any { "Its saves stay on your server" in it.text }); assertTrue(stage.highlighted()!!.words.contains("Cancel")); stage.picture("hide-question-$view")
            stage.press(Key.A); assertFalse(warned()); assertEquals(io.github.anakin06labs.pixelrelay.app.Engine.Presence.GONE, stage.engine.presence("pokedaisy")); assertTrue(onGray())
            // An installed one has no minus.
            assertEquals(1, stage.things().count { it.described.startsWith("Hide ") }, "a minus on an emulator that is installed"); stage.press(Key.LEFT)
            if (carousel) assertTrue(stage.things().none { it.described.startsWith("Hide ") }, "a minus on an emulator that is installed"); stage.press(Key.RIGHT)
            if (!onGray()) { most = 14; while (!onGray() && most-- > 0) stage.press(if (carousel) Key.RIGHT else if (most % 4 == 0) Key.DOWN else Key.RIGHT) }
            // The minus asks the same; Hide takes the card away, and the highlight is on something.
            stage.tap(stage.things().single { it.described == "Hide PokeDaisy" }); assertTrue(warned()); stage.tap("Hide"); stage.settle(1_000)
            assertEquals(io.github.anakin06labs.pixelrelay.app.Engine.Presence.HIDDEN, stage.engine.presence("pokedaisy")); assertTrue(stage.things().none { "PokeDaisy" in it.described }, "its card is still there"); stage.press(Key.LEFT); assertNull(stage.lost(), stage.lost())
            stage.picture("hidden-$view")
        }
        // Whatever still names it: its rows of Activity, the other emulator's page of the same game, Search, Settings, a page of it asked for from outside.
        stage.engine.activity.add("Game: uploaded", stage.engine.about(5, "pokedaisy")); stage.open("history"); stage.settle(1_000)
        assertTrue(stage.highlighted()!!.described.startsWith("Game, Save"), stage.highlighted()!!.described); stage.press(Key.A)
        assertTrue("Not installed" in stage.highlighted()!!.described, "the row does not say it: " + stage.highlighted()!!.described); assertTrue(stage.has("Activity") && !warned()); stage.picture("not-installed-row"); stage.settle(3_500); assertTrue("Uploaded" in stage.highlighted()!!.described, "it stays said")
        for (route in listOf("emu|pokedaisy", "link|pokedaisy", "game|@pokedaisy|gba/Game.gba", "browse|pokedaisy", "pairing|pokedaisy")) {
            stage.open("home"); io.github.anakin06labs.pixelrelay.app.MainActivity.wanted.value = route; stage.settle(1_200); assertTrue(warned(), "$route led to a page: " + stage.describe()); stage.press(Key.B); assertFalse(warned()); assertTrue(stage.has("Home"))
        }
        stage.open("game|@retroarch|gba/Game.gba"); assertTrue(stage.has("Delete")); assertFalse(stage.begins("Also in") != null, "Also in names an emulator that is not installed")
        stage.open("settings"); assertTrue(stage.words().any { "3 found" in it.text }, stage.describe())
        // Installed again it stands there in color, by itself, and Also in names it again.
        poke(there = true); stage.open("home"); stage.settle(1_500); stage.engine.store.setFlag("home:carousel", false); stage.open("home"); stage.settle(1_500)
        assertTrue(stage.engine.tiles().any { it.id == "pokedaisy" && it.words == "All synced" }, stage.engine.tiles().toString()); stage.open("game|@retroarch|gba/Game.gba"); assertTrue(stage.begins("Also in") != null)
    }

    @Test
    fun `the gray card and its question say where the saves are when sync was off or when some may not have reached the server`() {
        stage.library(); poke(there = true)
        for ((left, words, asked) in listOf(Triple("DEVICE", "1 game · saves on this device", "Its saves stay on this device."), Triple("PART", "Some saves may not be on server", "Some of its saves may not be on your server."))) for (size in listOf(Size.NOVA, Size.DUO)) {
            if (left == "DEVICE") { stage.engine.remove("pokedaisy", "PokeDaisy"); stage.engine.sync() }
            val all = listOf("retroarch" to "RetroArch", "ppsspp" to "PPSSPP", "nethersx2" to "NetherSX2").map { stage.emulator(it.first, it.second) }; stage.engine.presentForTest = { name -> all.any { it.packageName == name } }
            assertTrue(stage.engine.removed(stage.emulator("pokedaisy", "PokeDaisy").packageName)); if (left == "PART") stage.engine.store.setText("left:pokedaisy", left)
            assertEquals(left, stage.engine.left("pokedaisy").name)
            stage.engine.store.setFlag("home:carousel", true); stage.open("home", size); stage.settle(1_500)
            var most = 14; while (stage.things().none { it.described == "Hide PokeDaisy" } && most-- > 0) stage.press(Key.RIGHT)
            assertTrue(stage.words().any { it.text == words }, stage.describe()); stage.picture("gray-$left")
            stage.press(Key.A); assertTrue(stage.words().any { it.text.startsWith(asked) }, stage.describe()); stage.picture("hide-question-$left"); stage.press(Key.B)
            stage.engine.turnOn("pokedaisy", "PokeDaisy"); poke(there = true)
        }
    }

    @Test
    fun `a page of an emulator that is open as it is taken off the device leads home`() {
        stage.library(); poke(there = true)
        for (route in listOf("emu|pokedaisy", "link|pokedaisy", "game|@pokedaisy|gba/Game.gba")) {
            poke(there = true); stage.open(route); assertFalse(stage.has("Home"), route); poke(there = false); stage.settle(2_500); assertTrue(stage.has("Home"), "$route stayed open: " + stage.describe())
        }
    }
}
