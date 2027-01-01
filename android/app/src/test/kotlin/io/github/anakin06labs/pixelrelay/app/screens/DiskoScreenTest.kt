package io.github.anakin06labs.pixelrelay.app.screens

import io.github.anakin06labs.pixelrelay.app.Alone
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.anakin06labs.pixelrelay.app.BottomCards
import io.github.anakin06labs.pixelrelay.app.Choice
import io.github.anakin06labs.pixelrelay.app.DiskoBubbles
import io.github.anakin06labs.pixelrelay.app.DiskoBubbles.Facts
import io.github.anakin06labs.pixelrelay.app.DiskoBubbles.GameFacts
import io.github.anakin06labs.pixelrelay.app.DiskoBubbles.Stand
import io.github.anakin06labs.pixelrelay.app.OpenDisko
import io.github.anakin06labs.pixelrelay.app.Px
import org.junit.Rule
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Disko over a game as he is really drawn (PR-DISKO-1): beside it, at the edge and pressed, in every state, on a stand-in for Android. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w640dp-h1100dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DiskoScreenTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    private val retroArch = DiskoBubbles.Emulator("retroarch", "RetroArch")
    private val peanuts = DiskoBubbles.Emulator("peanuts", "Peanuts Native")
    private val now = 1_766_800_000_000L
    private fun game(stand: Stand, tiles: List<BottomCards.SaveTile> = emptyList()) = GameFacts("ps2/Burnout Revenge.iso", "Burnout Revenge", if (tiles.isEmpty()) "" else "Burnout Revenge.srm", stand, now, tiles = tiles)
    private class State(val name: String, val facts: Facts, val moving: Boolean? = null, val arrived: Boolean = false)
    private val here = BottomCards.SaveTile("11:10 AM", "This device", "8 KB", Choice.MINE)
    private val there = BottomCards.SaveTile("11:02 AM", "Nova", "8 KB", Choice.THEIRS)
    private fun missing(name: String, console: String, disc: Boolean) = Facts(retroArch, GameFacts("x/$name", name, "", Stand.MISSING, console = console, disc = disc))
    private val inHand = listOf(
        State("nothing to do", Facts(retroArch, game(Stand.SYNCED))),
        State("save found", Facts(retroArch, game(Stand.FOUND), found = true)),
        State("uploading", Facts(retroArch, game(Stand.UP), moving = true), moving = true),
        State("synced", Facts(retroArch, game(Stand.SYNCED)), arrived = true),
        State("missing, disc", missing("Most Wanted", "PlayStation 2", true)),
        State("missing, cartridge", missing("Only Here", "Nintendo Entertainment System", false)),
    )
    private val others = listOf(
        State("downloading", Facts(retroArch, game(Stand.DOWN), moving = true), moving = false),
        State("not reached", Facts(retroArch, game(Stand.AWAY))),
        State("two saves", Facts(retroArch, game(Stand.TWO, listOf(here, there)))),
        State("list", Facts(retroArch, synced = listOf(DiskoBubbles.Synced("a", "Burnout Revenge", now, "Nova", false, file = "Burnout Revenge (USA).srm")))),
        State("list, a save state", Facts(retroArch, synced = listOf(DiskoBubbles.Synced("a", "Burnout Revenge", now, "This device", true, file = "Burnout Revenge (USA).state1")))),
        State("list, at work", Facts(retroArch, synced = listOf(DiskoBubbles.Synced("a", "Burnout Revenge", now, "Nova", false)), found = true)),
    )
    /** The longest name of an emulator, in every line of his that has it. */
    private val longNames = listOf(
        State("two saves", Facts(peanuts, game(Stand.TWO, listOf(here, there)))),
        State("a newer save", Facts(peanuts, game(Stand.NEWER, listOf(there)))),
        State("a newer save, no restart", Facts(peanuts, game(Stand.NEWER, listOf(there)).copy(restart = false))),
    )
    private val activity: Activity by lazy { Robolectric.buildActivity(Activity::class.java).setup().get() }
    private val looper get() = shadowOf(Looper.getMainLooper())
    private fun pass(millis: Long) = looper.idleFor(Duration.ofMillis(millis))
    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()

    @Before fun theme() { Px.dark = true; Px.picked = Px.Accents.first(); OpenDisko.reset() }
    @After fun over() { Px.dark = true; OpenDisko.reset() }

    /** The states one under another, each as on the approved sheet, on a ground as dark as a game's. */
    private fun sheet(states: List<State>): LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFF343A4A.toInt())
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        for (state in states) {
            val (figure, strip, bubble) = OpenDisko.drawn(activity, state.facts, state.moving, state.arrived)
            addView(LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(8)); contentDescription = state.name
                addView(FrameLayout(activity).apply { addView(figure, FrameLayout.LayoutParams(wrap, wrap, Gravity.CENTER)) }, LinearLayout.LayoutParams(dp(110), dp(110)))
                addView(FrameLayout(activity).apply { setBackgroundColor(0xFF2B303E.toInt()); addView(strip, FrameLayout.LayoutParams(dp(40), dp(96), Gravity.RIGHT or Gravity.CENTER_VERTICAL)) }, LinearLayout.LayoutParams(dp(90), dp(110)).apply { marginEnd = dp(20) })
                addView(bubble, LinearLayout.LayoutParams(dp(OpenDisko.BUBBLE_WIDE), wrap))
            })
        }
    }

    private fun shown(view: View): Bitmap { activity.setContentView(view); pass(50); return drawn(view) }
    private fun drawn(view: View): Bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    private fun save(name: String, picture: Bitmap) = File("../../private/qa/out/disko-at-work", "$name.png").also { it.parentFile!!.mkdirs() }.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    private fun texts(view: View): List<TextView> = if (view is TextView) listOf(view) else (view as? ViewGroup)?.let { group -> (0 until group.childCount).flatMap { texts(group.getChildAt(it)) } }.orEmpty()

    @Test
    fun `every word of Disko's bubbles is on the screen whole, in both themes`() {
        for (dark in listOf(true, false)) for ((name, states) in listOf("in-a-game" to inHand, "other" to others, "long-names" to longNames)) {
            Px.dark = dark
            val sheet = sheet(states)
            save("$name-${if (dark) "dark" else "light"}-1", shown(sheet)); pass(600); save("$name-${if (dark) "dark" else "light"}-2", drawn(sheet))
            for (text in texts(sheet)) {
                val seen = android.graphics.Rect(); text.getGlobalVisibleRect(seen)
                assertEquals(text.width to text.height, seen.width() to seen.height(), "'${text.text}' is cut off")
                assertTrue(text.layout.height <= text.height && (0 until text.layout.lineCount).all { text.layout.getEllipsisCount(it) == 0 && text.layout.getLineMax(it) <= text.width + 1 }, "'${text.text}' does not fit")
            }
        }
    }

    @Test
    fun `over a game Disko moves only while he is at work, at most ten times a second, and is not drawn again otherwise`() {
        for (state in inHand + others) {
            val works = DiskoBubbles.look(state.facts, state.moving, state.arrived).works
            val row = sheet(listOf(state)); val first = shown(row)
            var changes = 0; var last = first
            // Two pictures, used in turn: a new one each time, a hundred for every state, is more than a computer has memory for.
            var next = Bitmap.createBitmap(first.width, first.height, Bitmap.Config.ARGB_8888)
            repeat(100) { pass(10); next.eraseColor(0); row.draw(Canvas(next)); if (!next.sameAs(last)) changes++; last = next.also { next = last } }
            if (works) assertTrue(changes in 5..10, "${state.name}: drawn $changes times in a second") else assertEquals(0, changes, "${state.name}: moves with nothing to show")
            // At rest nothing is waiting to be done either: he costs the game nothing.
            if (!works) assertEquals(Duration.ZERO, looper.nextScheduledTaskTime, state.name)
        }
        // Taken away while he works, he stops.
        shown(sheet(listOf(inHand[1]))); activity.setContentView(View(activity)); pass(500)
        assertEquals(Duration.ZERO, looper.nextScheduledTaskTime); assertFalse(looper.isIdle.not())
    }

    /** The lines that name a save's file. */
    private fun named(view: View): List<TextView> = texts(view).filter { it.text.endsWith(".srm") || it.text.endsWith(".state1") || it.text.endsWith(".gci") || it.text.endsWith(".s01") }

    /** The list as it stands on a screen, with the longest names there are, and as many cards that need the player as told. */
    private fun fits(name: String) {
        val screen = activity.resources.displayMetrics
        val games = listOf("Dragon Quest Monsters - Tara no Fushigi na Kagi - Masters of the Lost Continent", "EEPROMFS Test 16k", "The Legend of Zelda - Majora's Mask - Collector's Edition Bonus Disc")
        val saves = games.mapIndexed { at, game -> DiskoBubbles.Synced("n64/$at", game, now - at * 90_000_000L, if (at == 2) "This device" else "Retroid Pocket Duo of the living room upstairs", at == 1, file = "$game (USA) (Rev 1)" + if (at == 1) ".state1" else ".srm") }
        for (needing in 0..3) {
            val needs = games.take(needing).mapIndexed { at, game -> GameFacts("n64/x$at", game, "$game (USA) (Rev 1).srm", Stand.TWO, now, tiles = listOf(here, there)) }
            val bubble = OpenDisko.drawn(activity, Facts(DiskoBubbles.Emulator("gopher64", "Gopher64"), needs = needs, synced = saves), null, false).third
            val ground = FrameLayout(activity).apply { setBackgroundColor(0xFF343A4A.toInt()); addView(bubble, FrameLayout.LayoutParams(dp(OpenDisko.BUBBLE_WIDE), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)) }
            bubble.measure(View.MeasureSpec.makeMeasureSpec(dp(OpenDisko.BUBBLE_WIDE), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            assertTrue(bubble.measuredHeight <= screen.heightPixels, "$name, $needing: the list is ${bubble.measuredHeight} high on a screen of ${screen.heightPixels}")
            shown(ground).let { picture -> save("list-$name-$needing", picture); File("../../private/qa/out/screens", "disko-list-$name-$needing-need-you.png").also { it.parentFile!!.mkdirs() }.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            assertTrue(texts(bubble).any { it.text == "Sync" }, "$name: no Sync")
            // Every card names its save's file, whose end stays in sight where the name is too long.
            assertEquals(3, named(bubble).size, "$name, $needing: files named: ${named(bubble).map { it.text }}"); for (file in named(bubble)) assertEquals(file.text.length, file.layout.getEllipsisStart(0).let { from -> if (file.layout.getEllipsisCount(0) == 0) file.text.length else maxOf(from + file.layout.getEllipsisCount(0) + 5, file.text.length) }, "the end of '${file.text}' is cut")
            // No line wraps but a name, nothing is cut at the top or bottom of its card, and the cards are as high as each other.
            val cards = (0 until (bubble as ViewGroup).childCount).map(bubble::getChildAt).filter { view -> games.any { view.contentDescription?.startsWith(it) == true } }
            assertEquals(3, cards.size, name); assertEquals(1, cards.map { it.height }.toSet().size, "$name: cards of ${cards.map { it.height }}")
            for (text in texts(bubble)) { assertTrue(text.layout.lineCount <= if (text.text.toString() in games) 2 else 1, "'${text.text}' wraps"); assertTrue(text.layout.height <= text.height, "'${text.text}' is cut") }
            for (card in cards) { val words = (card as ViewGroup).getChildAt(1); assertTrue(words.top >= 0 && words.bottom <= card.height, "$name: the words do not fit their card"); assertTrue(texts(card).sumOf { it.height } <= card.height - dp(8), "$name: ${texts(card).sumOf { it.height }} in ${card.height}") }
        }
    }

    /**
     * His bubble as it opens beside him on a screen of [name], wherever he stands on either side: at an emulator's menu, where Android's bars take
     * their part of the screen and his window lies between them, and over a game, where they are gone. All of it is seen, down to its last button.
     */
    private fun clears(name: String) {
        val app = org.robolectric.RuntimeEnvironment.getApplication(); org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        val store = io.github.anakin06labs.pixelrelay.app.Engine.forTest(app).store; val screen = app.resources.displayMetrics; val bar = (24 * screen.density).toInt(); val least = (4 * screen.density).toInt()
        val games = listOf("The Legend of Zelda - The Wind Waker", "Paper Mario - The Thousand-Year Door", "Teenage Mutant Ninja Turtles - Danger of the Ooze")
        val dolphin = DiskoBubbles.Emulator("dolphin", "Dolphin Emulator"); val saves = games.mapIndexed { at, game -> DiskoBubbles.Synced("ngc/$at", game, now - at * 90_000_000L, if (at == 1) "Retroid Pocket Duo" else "This device", at == 1, file = if (at == 1) "G8ME01.s01" else "01-GZLE-gczelda$at.gci") }
        fun needing(many: Int) = games.take(many).mapIndexed { at, game -> GameFacts("ngc/x$at", game, "$game.gci", Stand.TWO, now, tiles = listOf(here, there)) }
        val bubbles = listOf("list" to Facts(dolphin, synced = saves), "list-1-needs" to Facts(dolphin, needs = needing(1), synced = saves), "list-3-need" to Facts(dolphin, needs = needing(3), synced = saves),
            "list-short-names" to Facts(dolphin, synced = saves.mapIndexed { at, save -> save.copy(name = listOf("Burnout Revenge", "Okami", "Paper Mario")[at]) }),
            "game" to Facts(dolphin, game(Stand.SYNCED).copy(name = games[2])), "two-saves" to Facts(dolphin, game(Stand.TWO, listOf(here, there)).copy(name = games[2])), "older-save" to Facts(dolphin, game(Stand.HELD, listOf(here, there.copy(from = "Last synced"))).copy(name = games[2], matter = "Older save")),
            "newer-save" to Facts(dolphin, game(Stand.NEWER, listOf(there)).copy(name = games[2])))
        val most = screen.heightPixels / 2 - (40 * screen.density).toInt(); val faults = mutableListOf<String>()
        try {
            for ((what, facts) in bubbles) for (bars in listOf(true, false)) for (left in listOf(false, true)) for ((where, at) in listOf("default" to 0, "his" to (40 * screen.density).toInt(), "low" to most, "high" to -most)) {
                OpenDisko.reset(); OpenDisko.barsForTest = 2 * bar; store.setText("diskoAt", "$at"); store.setFlag(OpenDisko.LEFT, left); OpenDisko.over(app, facts); pass(50); OpenDisko.press(); pass(50)
                // His window, as Android lays it out: between the bars where they are, else the whole screen.
                val frame = OpenDisko.row!!.parent as FrameLayout; val high = if (bars) screen.heightPixels - 2 * bar else screen.heightPixels
                frame.measure(View.MeasureSpec.makeMeasureSpec(screen.widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(high, View.MeasureSpec.EXACTLY)); frame.layout(0, 0, screen.widthPixels, high)
                val row = OpenDisko.row!!; val bubble = row.getChildAt(if (left) 1 else 0) as ViewGroup; val top = row.top + row.translationY + bubble.top
                if (!left || what == "list") Bitmap.createBitmap(screen.widthPixels, screen.heightPixels, Bitmap.Config.ARGB_8888).let { picture ->
                    val on = Canvas(picture); on.drawColor(0xFF343A4A.toInt())
                    if (bars) android.graphics.Paint().apply { color = 0xFF101216.toInt() }.let { on.drawRect(0f, 0f, screen.widthPixels.toFloat(), bar.toFloat(), it); on.drawRect(0f, (screen.heightPixels - bar).toFloat(), screen.widthPixels.toFloat(), screen.heightPixels.toFloat(), it) }
                    on.save(); on.translate(0f, if (bars) bar.toFloat() else 0f); on.clipRect(0, 0, screen.widthPixels, high); frame.draw(on); on.restore()
                    File("../../private/qa/out/screens", "disko-clears-$name-$what-${if (bars) "bars" else "game"}-$where${if (left) "-left" else ""}.png").also { it.parentFile!!.mkdirs() }.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
                // It opens where he stands: beside him in the middle, and only as far from there as keeps it whole.
                val goes = row.translationY.toInt(); val far = (high - row.height) / 2 - (8 * screen.density).toInt()
                if (goes != at.coerceIn(-far, far)) faults += "$name, $what, ${if (bars) "bars" else "game"}, $where${if (left) ", left" else ""}: moved by $goes, and he stands at $at"
                // Measured with all the room it wants: a bubble pressed into less has lost something.
                val wants = bubble.let { it.measure(View.MeasureSpec.makeMeasureSpec(dp(OpenDisko.BUBBLE_WIDE).coerceAtLeast(it.width), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); it.measuredHeight }
                if (top < least || top + wants > high - least) faults += "$name, $what, ${if (bars) "bars" else "game"}, $where${if (left) ", left" else ""}: from ${top.toInt()} to ${(top + wants).toInt()} in $high"
                val files = if (what == "game") 0 else if (what.startsWith("list")) 3 else if (what == "newer-save") 2 else 3; if (named(bubble).size != files) faults += "$name, $what: files named: ${named(bubble).map { it.text }}"
                if (what.startsWith("list") && texts(bubble).none { it.text == "Sync" }) faults += "$name, $what: no Sync"
                for (text in texts(bubble)) if (text.text.toString() in games && (0 until text.layout.lineCount).any { text.layout.getEllipsisCount(it) > 0 }) faults += "$name, $what: '${text.text}' is cut"
            }
        } finally { OpenDisko.barsForTest = null; store.setText("diskoAt", "0"); store.setFlag(OpenDisko.LEFT, false) }
        assertTrue(faults.isEmpty(), "${faults.size} faults\n" + faults.joinToString("\n"))
    }

    @Test @Config(qualifiers = "w640dp-h480dp-land-xhdpi")
    fun `wherever Disko stands his whole bubble clears the screen's edges and Android's bars, on a nearly square screen`() = clears("nova")

    @Test @Config(qualifiers = "w832dp-h468dp-land-369dpi")
    fun `wherever Disko stands his whole bubble clears the screen's edges and Android's bars, on a wide screen`() = clears("duo")

    @Test @Config(qualifiers = "w640dp-h480dp-land-xhdpi")
    fun `Disko's list with the longest names is whole on a nearly square screen`() = fits("1280x960")

    @Test @Config(qualifiers = "w960dp-h540dp-land-xhdpi")
    fun `Disko's list with the longest names is whole on a wide screen`() = fits("1920x1080")

    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun `Disko's list with the longest names is whole on a low screen`() = fits("1280x720")
}
