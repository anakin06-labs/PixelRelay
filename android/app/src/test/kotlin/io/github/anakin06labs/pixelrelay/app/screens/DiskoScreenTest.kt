package io.github.anakin06labs.pixelrelay.app.screens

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
    private val retroArch = DiskoBubbles.Emulator("retroarch", "RetroArch")
    private val now = 1_766_800_000_000L
    private fun game(stand: Stand, tiles: List<BottomCards.SaveTile> = emptyList()) = GameFacts("ps2/Burnout Revenge.iso", "Burnout Revenge", if (tiles.isEmpty()) "" else "Burnout Revenge.srm", stand, now, tiles = tiles)
    private class State(val name: String, val facts: Facts, val moving: Boolean? = null, val arrived: Boolean = false)
    private val here = BottomCards.SaveTile("11:10 AM", "from this device", "8 KB", Choice.MINE)
    private val there = BottomCards.SaveTile("11:02 AM", "from Nova", "8 KB", Choice.THEIRS)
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
        State("list", Facts(retroArch, synced = listOf(DiskoBubbles.Synced("a", "Burnout Revenge", now, "Nova", "Burnout Revenge.srm", false)))),
        State("list, at work", Facts(retroArch, synced = listOf(DiskoBubbles.Synced("a", "Burnout Revenge", now, "Nova", "Burnout Revenge.srm", false)), found = true)),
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
        for (dark in listOf(true, false)) for ((name, states) in listOf("in-a-game" to inHand, "other" to others)) {
            Px.dark = dark
            val sheet = sheet(states)
            save("$name-${if (dark) "dark" else "light"}-1", shown(sheet)); pass(600); save("$name-${if (dark) "dark" else "light"}-2", drawn(sheet))
            for (text in texts(sheet)) {
                val seen = android.graphics.Rect(); text.getGlobalVisibleRect(seen)
                assertEquals(text.width to text.height, seen.width() to seen.height(), "'${text.text}' is cut off")
                assertTrue(text.layout.height <= text.height && (0 until text.layout.lineCount).all { text.layout.getEllipsisCount(it) == 0 && text.layout.getLineWidth(it) <= text.width + 1 }, "'${text.text}' does not fit")
            }
        }
    }

    @Test
    fun `over a game Disko moves only while he is at work, at most ten times a second, and is not drawn again otherwise`() {
        for (state in inHand + others) {
            val works = DiskoBubbles.look(state.facts, state.moving, state.arrived).works
            val row = sheet(listOf(state)); val first = shown(row)
            var changes = 0; var last = first
            repeat(100) { pass(10); val now = drawn(row); if (!now.sameAs(last)) changes++; last = now }
            if (works) assertTrue(changes in 5..10, "${state.name}: drawn $changes times in a second") else assertEquals(0, changes, "${state.name}: moves with nothing to show")
            // At rest nothing is waiting to be done either: he costs the game nothing.
            if (!works) assertEquals(Duration.ZERO, looper.nextScheduledTaskTime, state.name)
        }
        // Taken away while he works, he stops.
        shown(sheet(listOf(inHand[1]))); activity.setContentView(View(activity)); pass(500)
        assertEquals(Duration.ZERO, looper.nextScheduledTaskTime); assertFalse(looper.isIdle.not())
    }
}
