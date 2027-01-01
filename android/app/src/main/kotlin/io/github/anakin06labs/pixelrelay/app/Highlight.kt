package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * The one highlight (PR-SCREEN-7): what the controller is on is marked by one outline and a thin tint inside it, drawn once
 * over the whole app. It is on exactly one thing, and it glides from the thing it left to the thing it is on now. Nothing it
 * is on changes its size: the outline lies just outside the thing's own edge. Between two pages it does not fly: on another
 * page it is on its thing from the start, goes where the thing goes, and fades in as the page has come.
 */

/**
 * How quick each edge of the highlight is, per second: a spring that never swings, half way after about 70 ms and at rest
 * after about 200. A list that scrolls to show a thing has the same spring, so the two are one movement.
 */
const val GLIDE_PACE = 25f

/** The same, as an animation of Compose is told it. */
const val GLIDE_STIFFNESS = GLIDE_PACE * GLIDE_PACE

/** How long after a glide a list may still be on its way to where it brings the thing: after that it is taken to stand still. */
private const val SCROLL_SECONDS = 0.25f

/** On another page: how long until it begins to show, while the page still comes in, and how long it takes to be there. */
private const val WAITS_SECONDS = 0.10f
private const val FADES_SECONDS = 0.12f

/** The longest step of one picture. After a longer wait the glide goes on from where the player last saw it. */
private const val LONGEST_STEP = 0.034f

/** Nearer than this to its goal, in pixels, and as good as standing, it is there. */
private const val THERE = 0.4f

/**
 * Where the highlight is, and how it gets there. Plain, so that what it does can be checked without a screen.
 *
 * It is drawn in one place, [drawn], and every glide begins there. A press that comes while it is on its way changes its
 * goal and nothing else: it keeps its place and its speed, never goes back to the thing left, and never shows at its goal
 * before it set out.
 */
class Highlight {
    private var owner: Any? = null
    /** What a thing said of itself as it took the highlight, or as it moved under it. */
    private class Said(val who: Any, val where: Rect, val corner: Float, val onAccent: Boolean, val toScroll: (Rect) -> Float, val on: Any?, val laid: Boolean)
    private var said: Said? = null
    /** The thing it was on when a thing of another page took it, until that thing says itself that it has it no longer. */
    private var before: Said? = null
    /** The thing it is on, in the app's own frame; null while the controller is on nothing that shows it (touch). */
    var at by mutableStateOf<Rect?>(null)
        private set
    /** The rounding of the thing it is on, and whether that thing is filled with the accent. */
    private var corner = 0f
    var onAccent: Boolean = false
        private set
    /** Where it was drawn as it was taken off its thing. Shown for a moment more: between two things there is a picture or two, and it never blinks. */
    var held by mutableStateOf<Rect?>(null)
        private set
    fun release() { held = null }
    /** How much wider its outline is for a moment, 0 to 1: set by a page that shows where the player has just been led. Read as it is drawn. */
    var wider by mutableStateOf<(() -> Float)?>(null)
    /** The thing it is on can be taken off the page: a round minus stands on its corner, over the outline. */
    var minus by mutableStateOf(false)
    /** Counts each move from one thing to another. */
    var moves = 0
        private set
    /** It is on its thing, and goes wherever the thing goes. */
    private var arrived by mutableStateOf(true)
    /** Whether it is on its way: only then is a picture asked for. */
    val going: Boolean get() = !arrived || shade() < 1f
    /** The page of the thing it is on, and for how long it has been on that page. */
    private var page: Any? = null
    private var since by mutableFloatStateOf(WAITS_SECONDS + FADES_SECONDS)
    /** How much of it shows, 0 to 1: all of it, but for the moment after another page has come. */
    fun shade(): Float = ((since - WAITS_SECONDS) / FADES_SECONDS).coerceIn(0f, 1f)
    /** How far the list the thing is in still has to scroll to show it whole. */
    private var toScroll: (Rect) -> Float = NOTHING
    /** Between which sides the last thing lay that this list had laid out. */
    private var sides: Rect? = null
    /** Its four edges and its rounding, as drawn, and the speed of each per second. */
    private val place = FloatArray(PARTS)
    private val speed = FloatArray(PARTS)
    private var known = false
    private var rested = 0f
    /** Counts the pictures of a glide: what draws the highlight reads it, and nothing else does. */
    private var picture by mutableIntStateOf(0)

    /**
     * [who] has the controller, and is at [where] on the page [on]. Said again whenever it moves, as a list scrolls under it. [toScroll]
     * tells how far the list has still to go for a thing that lies there. A thing beyond what the list lays out ([laid] false) is kept by it
     * at the left edge, whatever its column: until it comes into the list the highlight stays between the sides it had.
     */
    fun on(who: Any, where: Rect, corner: Float, onAccent: Boolean, toScroll: (Rect) -> Float = NOTHING, on: Any? = null, laid: Boolean = true) {
        if (toScroll !== this.toScroll || page != on) sides = null
        if (laid) sides = where
        @Suppress("NAME_SHADOWING") val where = sides?.takeIf { !laid }?.let { where.copy(left = it.left, right = it.right) } ?: where
        if (owner !== who) {
            before = said?.takeIf { it.who === owner }
            keep()
            // A thing of another page is not glided to: what lies between the two is nothing the player went through.
            val turned = known && page != on
            owner = who; arrived = !known || turned; rested = 0f; moves++
            if (turned) since = 0f
        }
        page = on
        said = Said(who, where, corner, onAccent, toScroll, on, laid)
        at = where; held = null; this.toScroll = toScroll; this.corner = minOf(corner, where.minDimension / 2); this.onAccent = onAccent
    }

    /**
     * [who] has it no longer. Only the one it is on can take it away: it is never on two things, and never lost to a third.
     * A thing of the page left says where it lies once more as its page is moved away, before it knows that the controller is on
     * a thing of the page come to, and takes the highlight from that one. As it gives it up, the thing of the other page has it
     * again, unless that one gave it up itself meanwhile: a page that is opened does not lose its highlight to the page left.
     */
    fun off(who: Any) {
        if (before?.who === who) before = null
        if (owner !== who) return
        val back = before?.takeIf { it.on != page }
        before = null; said = null
        held = drawn(); keep(); owner = null; at = null
        if (back != null) on(back.who, back.where, back.corner, back.onAccent, back.toScroll, back.on, back.laid)
    }

    /** While it lies on its thing the thing says where it is: a glide sets out from there, standing. */
    private fun keep() {
        val thing = at ?: return
        if (arrived) { put(thing); speed.fill(0f) }
        known = true
    }

    private fun put(on: Rect) { place[0] = on.left; place[1] = on.top; place[2] = on.right; place[3] = on.bottom; place[4] = corner }

    /** Its glide is over and the list stands still: from now on it lies on its thing, whatever moves the thing. */
    fun arrive() { arrived = true; speed.fill(0f) }

    /** One picture later, by [seconds]. While a list scrolls to show the thing, the goal is where the thing will come to lie, not where it is at the moment. */
    fun advance(seconds: Float) {
        if (shade() < 1f) since += seconds.coerceIn(0f, LONGEST_STEP)
        if (arrived) return
        val thing = at
        // Taken off its thing and given to no other: the next glide sets out from here, standing.
        if (thing == null) { arrive(); return }
        val left = toScroll(thing); val step = seconds.coerceIn(0f, LONGEST_STEP); val fall = exp(-GLIDE_PACE * step)
        var there = true
        for (part in 0 until PARTS) {
            val goal = when (part) { 0 -> thing.left; 1 -> thing.top - left; 2 -> thing.right; 3 -> thing.bottom - left; else -> corner }
            // The spring worked out exactly, so that it is the same movement at every rate of the display.
            val away = place[part] - goal; val turn = speed[part] + GLIDE_PACE * away
            place[part] = goal + (away + turn * step) * fall
            speed[part] = (turn - GLIDE_PACE * (away + turn * step)) * fall
            if (abs(place[part] - goal) > THERE || abs(speed[part]) > THERE * GLIDE_PACE) there = false
        }
        if (there) { rested += step; if (abs(left) <= THERE || rested > SCROLL_SECONDS) arrive() } else rested = 0f
        picture++
    }

    /** Where it is drawn now: round this lies its outline. */
    fun drawn(): Rect? {
        val thing = at ?: return null
        if (arrived) return thing
        picture
        return Rect(place[0], place[1], place[2], place[3])
    }

    /** The rounding it is drawn with now. */
    fun rounding(): Float = if (arrived) corner else place[4]

    private companion object {
        val NOTHING: (Rect) -> Float = { 0f }
        const val PARTS = 5
    }
}

/**
 * How the highlight is drawn round a thing: stepped corners like Disko's, that follow the thing's own rounding. All in
 * pixels. On something small, a letter or a tick, the steps and the distance are smaller.
 */
object HighlightShape {
    /** The width of the outline, and the size of a step of its corners. */
    val Step = 2.5.dp
    /** How far outside the thing's edge the outline ends. */
    val Gap = 3.dp
    /** Round something filled with the accent it stands a little further off, so that the page shows between the two. */
    val GapOnAccent = 5.dp
    private val Whole = 30.dp
    private const val LEAST = 0.45f

    /** How much of its full size it has round something whose shorter side is [side], with [density] pixels to a dp. */
    fun scale(side: Float, density: Float): Float = (side / (Whole.value * density)).coerceIn(LEAST, 1f)

    /** Adds to [path] the box [l], [t], [r], [b] with corners of [round], in steps of [unit]. */
    fun steps(path: Path, l: Float, t: Float, r: Float, b: Float, round: Float, unit: Float) {
        if (r <= l || b <= t || unit <= 0f) return
        val round = round.coerceIn(0f, minOf(r - l, b - t) / 2)
        val n = (round / unit).toInt()
        /** How far in the edge stands at the step [i] from the top. */
        fun inset(i: Int): Float { val down = round - (i + 0.5f) * unit; return ((round - sqrt((round * round - down * down).coerceAtLeast(0f))) / unit).roundToInt() * unit }
        path.moveTo(l, t + n * unit)
        for (i in n - 1 downTo 0) { val x = inset(i); path.lineTo(l + x, t + (i + 1) * unit); path.lineTo(l + x, t + i * unit) }
        for (i in 0 until n) { val x = inset(i); path.lineTo(r - x, t + i * unit); path.lineTo(r - x, t + (i + 1) * unit) }
        path.lineTo(r, t + n * unit); path.lineTo(r, b - n * unit)
        for (i in n - 1 downTo 0) { val x = inset(i); path.lineTo(r - x, b - (i + 1) * unit); path.lineTo(r - x, b - i * unit) }
        for (i in 0 until n) { val x = inset(i); path.lineTo(l + x, b - i * unit); path.lineTo(l + x, b - (i + 1) * unit) }
        path.lineTo(l, b - n * unit)
        path.close()
    }
}

val LocalHighlight = staticCompositionLocalOf<Highlight?> { null }

/** The page a thing is on, with its tab and its view. From one to another the highlight does not glide. */
val LocalHighlightPage = androidx.compose.runtime.compositionLocalOf<Any?> { null }

/** Inside a list that scrolls by itself: how far it has still to go to show a thing that lies there, in the app's own frame. */
val LocalToScroll = staticCompositionLocalOf<((Rect) -> Float)?> { null }

/** Inside the same list: whether a thing that lies there is among what the list lays out now, seen or just beyond its edge. */
val LocalLaid = staticCompositionLocalOf<((Rect) -> Boolean)?> { null }

/** One place the highlight can be on: remembers where it lies. */
private class Spot { var rect: Rect? = null }
private val NoList: (Rect) -> Float = { 0f }

/** Marks this as what the controller is on while [focused]. [corner] is the thing's own; [onAccent] for something filled with the accent. */
@Composable
fun Modifier.highlight(focused: Boolean, corner: Dp = CardCorner, onAccent: Boolean = false): Modifier {
    val highlight = LocalHighlight.current ?: return this
    val list = LocalToScroll.current ?: NoList
    val laid = LocalLaid.current
    val page = LocalHighlightPage.current
    val spot = remember { Spot() }
    val round = with(LocalDensity.current) { corner.toPx() }
    DisposableEffect(focused) {
        if (focused) spot.rect?.let { highlight.on(spot, it, round, onAccent, list, page, laid?.invoke(it) != false) } else highlight.off(spot)
        onDispose { highlight.off(spot) }
    }
    return onGloballyPositioned { where ->
        // As it is drawn: something drawn smaller has a smaller outline.
        val rect = where.findRootCoordinates().localBoundingBoxOf(where, clipBounds = false)
        spot.rect = rect
        if (focused) highlight.on(spot, rect, round, onAccent, list, page, laid?.invoke(rect) != false)
    }
}

/**
 * Draws the highlight, over everything, once. It is a layer of its own, and the one thing drawn again while it moves: no
 * page is made or drawn anew for a picture of it.
 */
@Composable
fun HighlightLayer(highlight: Highlight) {
    LaunchedEffect(highlight, highlight.going) {
        var last = 0L
        while (highlight.going) withFrameNanos { now -> highlight.advance(if (last == 0L) FIRST_STEP else (now - last) / 1e9f); last = now }
    }
    // Taken off and given to nothing else, as by a finger: it goes.
    LaunchedEffect(highlight, highlight.held == null) { if (highlight.held != null) { kotlinx.coroutines.delay(HELD_MILLIS); highlight.release() } }
    val ring = remember { Path().apply { fillType = PathFillType.EvenOdd } }
    val inside = remember { Path() }
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val shade = highlight.shade()
        if (shade == 0f) return@Canvas
        val on = highlight.drawn() ?: highlight.held ?: return@Canvas
        val scale = HighlightShape.scale(on.minDimension, density)
        val more = highlight.wider?.invoke() ?: 0f
        val unit = HighlightShape.Step.toPx() * scale * (1f + 0.6f * more)
        val gap = (if (highlight.onAccent) HighlightShape.GapOnAccent else HighlightShape.Gap).toPx() * scale + 2.dp.toPx() * more
        // Never cut by the edge of the screen.
        val l = (on.left - gap).coerceAtLeast(0f); val t = (on.top - gap).coerceAtLeast(0f)
        val r = (on.right + gap).coerceAtMost(size.width); val b = (on.bottom + gap).coerceAtMost(size.height)
        val round = highlight.rounding() + gap
        ring.rewind(); ring.fillType = PathFillType.EvenOdd; inside.rewind()
        HighlightShape.steps(inside, l + unit, t + unit, r - unit, b - unit, round - unit, unit)
        HighlightShape.steps(ring, l, t, r, b, round, unit); ring.addPath(inside)
        drawPath(inside, Px.Focus.copy(alpha = (if (Px.dark) 0.11f else 0.075f) * shade))
        drawPath(ring, Px.Focus, alpha = shade)
        // Only once it lies on its card: it does not fly there. Half outside the card, and never off the screen.
        if (highlight.minus && !highlight.going) {
            val r = Minus.Round.toPx(); val rim = Minus.Rim.toPx()
            val at = androidx.compose.ui.geometry.Offset((on.right - Minus.In.toPx()).coerceAtMost(size.width - r - rim), (on.top + Minus.In.toPx()).coerceAtLeast(r + rim))
            drawCircle(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.28f), r + rim * 1.8f, at + androidx.compose.ui.geometry.Offset(0f, rim * 0.7f))
            drawCircle(Px.Bg, r + rim, at); drawCircle(Px.Ink, r, at)
            val w = r * 0.86f; val h = 2.6.dp.toPx()
            drawRoundRect(Px.Bg, at - androidx.compose.ui.geometry.Offset(w / 2, h / 2), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(h / 2))
        }
    }
}

/** The round minus on the corner of a card: how large it is, its rim in the color of the page, and how far inside the card's corner its middle lies. */
internal object Minus { val Round = 11.dp; val Rim = 2.dp; val In = 5.dp; /** What takes a finger there. */ val Touch = 48.dp }

/** How long it stays where it was, once it is on nothing. */
private const val HELD_MILLIS = 60L

/** What the first picture of a glide is ahead of its start: the time of one picture at 120 a second. */
private const val FIRST_STEP = 1 / 120f
