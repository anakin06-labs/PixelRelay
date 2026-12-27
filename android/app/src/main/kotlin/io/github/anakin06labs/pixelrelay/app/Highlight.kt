package io.github.anakin06labs.pixelrelay.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize

/*
 * The one highlight (PR-SCREEN-7): what the controller is on is marked by one outline, drawn once over the whole app. It
 * is on exactly one thing, and it glides from the thing it left to the thing it is on now. Nothing it is on changes its
 * size: the outline lies on the thing's own edge.
 */

/** How long the highlight takes from one thing to the next. */
const val GLIDE_MILLIS = 110

/** Where the highlight is, and where it came from. Plain, so that what it does can be checked without a screen. */
class Highlight {
    private var owner: Any? = null
    /** The thing it is on, in the app's own frame; null while the controller is on nothing that shows it (touch). */
    var at by mutableStateOf<Rect?>(null)
        private set
    var corner: Float = 0f
        private set
    var onAccent: Boolean = false
        private set
    /** Where it stood last: the start of its glide. */
    var from: Rect? = null
        private set
    /** Counts each move from one thing to another. */
    var moves by mutableIntStateOf(0)
        private set
    private var last: Rect? = null

    /** [who] has the controller, and is at [where]. Said again whenever it moves, as a list scrolls under it. */
    fun on(who: Any, where: Rect, corner: Float, onAccent: Boolean) {
        if (owner !== who) { from = at ?: last; owner = who; moves++ }
        at = where; last = where; this.corner = corner; this.onAccent = onAccent
    }

    /** [who] has it no longer. Only the one it is on can take it away: it is never on two things, and never lost to a third. */
    fun off(who: Any) { if (owner === who) { owner = null; at = null } }

    companion object {
        /** Where it is drawn, [t] of the way (0 to 1) from where it stood to where it is. */
        fun between(from: Rect?, to: Rect, t: Float): Rect = if (from == null || t >= 1f) to else androidx.compose.ui.geometry.lerp(from, to, t.coerceIn(0f, 1f))
    }
}

val LocalHighlight = staticCompositionLocalOf<Highlight?> { null }

/** One place the highlight can be on: remembers where it lies. */
private class Spot { var rect: Rect? = null }

/** Marks this as what the controller is on while [focused]. [corner] is the thing's own; [onAccent] for something filled with the accent. */
@Composable
fun Modifier.highlight(focused: Boolean, corner: Dp = CardCorner, onAccent: Boolean = false): Modifier {
    val highlight = LocalHighlight.current ?: return this
    val spot = remember { Spot() }
    val round = with(LocalDensity.current) { corner.toPx() }
    DisposableEffect(focused) {
        if (focused) spot.rect?.let { highlight.on(spot, it, round, onAccent) } else highlight.off(spot)
        onDispose { highlight.off(spot) }
    }
    return onGloballyPositioned { where ->
        val rect = Rect(where.positionInRoot(), where.size.toSize())
        spot.rect = rect
        if (focused) highlight.on(spot, rect, round, onAccent)
    }
}

/** Draws the highlight, over everything, once. */
@Composable
fun HighlightLayer(highlight: Highlight) {
    val glide = remember { Animatable(1f) }
    LaunchedEffect(highlight.moves) { if (highlight.from != null) { glide.snapTo(0f); glide.animateTo(1f, tween(GLIDE_MILLIS)) } }
    val color = if (highlight.onAccent) Px.Ink else Px.Focus
    Canvas(Modifier.fillMaxSize()) {
        val to = highlight.at ?: return@Canvas
        val w = HighlightWidth.toPx()
        val rect = Highlight.between(highlight.from, to, glide.value).deflate(w / 2)
        val r = minOf(highlight.corner, rect.minDimension / 2).coerceAtLeast(0f)
        drawRoundRect(color, rect.topLeft, rect.size, CornerRadius(r), style = Stroke(w))
    }
}
