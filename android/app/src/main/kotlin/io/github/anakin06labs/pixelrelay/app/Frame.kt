package io.github.anakin06labs.pixelrelay.app

import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.launch
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/*
 * The frame every page of the app is drawn in (PR-SCREEN-5, PR-SCREEN-6): floating pieces of one height along the top, and
 * under them the user's own things, on cards of one size. Nothing is fixed at the bottom; the bottom card floats there
 * only while there is something to show.
 */

/** The space round every page, in the cards' own scale, so that a row of them still reaches both edges. */
val PagePadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 19.dp / ROUND_CARDS, vertical = 11.dp / ROUND_CARDS)

/** The bar's height, the height of everything in it, and the space between cards. */
val BarHeight = 60.dp
val ChipSize = 42.dp
/** How round a button is, in a bar and in a row: less than a card (PR-SCREEN-6). */
val ChipCorner = 11.dp
val CardGap = 10.dp

/** What a card has beside its picture: the space round it, the two lines under it, and its shadow. */
private val CardInset = 7.dp
private val CardLabel = 43.dp
private val CardShadow = 4.dp

/** What is kept free under the cards of a page: for the blocks that say which page this is, or a long list's letters. */
val PageFoot = 16.dp

/** A card's size, and how many go across and down a page. */
data class CardSize(val across: Int, val down: Int, val width: Dp, val height: Dp)

/** The size every card has on a screen with this much room under the bar: the largest of which three rows fit (PR-SCREEN-6). */
fun cardSize(width: Dp, height: Dp): CardSize {
    fun at(across: Int): CardSize {
        val wide = (width - CardGap * (across - 1)) / across - 0.5.dp // so that rounding never leaves the last one short
        val high = wide - CardShadow - CardInset * 2 + CardInset + CardLabel + CardShadow
        return CardSize(across, ((height + CardGap) / (high + CardGap)).toInt().coerceAtLeast(1), wide, high)
    }
    return (2..16).map(::at).firstOrNull { it.down >= 3 } ?: at(16)
}

/** The same for a page of this size, measured at the scale of what is round the cards: the bar and the foot take their room first. */
fun cardsBeside(width: Dp, height: Dp): CardSize = cardSize(width * ROUND_CARDS, (height - BarHeight - CardGap - PageFoot) * ROUND_CARDS)

/** The size of a card on this screen, in the cards' own scale, worked out once for every page. */
val LocalCard = staticCompositionLocalOf { CardSize(6, 3, 146.dp, 182.dp) }

/** The app's three tabs, in the order LB and RB move through them (PR-SCREEN-5). All three are the same size. */
enum class Section(val word: String, val page: String) {
    HOME("Home", "home"),
    ACTIVITY("Activity", "history"),
    SETTINGS("Settings", "settings"),
}

/** Goes to a tab. */
val LocalGo = staticCompositionLocalOf<(Section) -> Unit> { {} }

/**
 * The three places of a bar (PR-SCREEN-5), floating pieces of one height: Disko and what stands beside him on the left,
 * the tabs in the middle of the screen, the page's own controls on the right. The right takes what it needs; the middle
 * is centered, and moves aside before anything on the left is cut.
 */
@Composable
private fun BarPlaces(left: @Composable () -> Unit, middle: (@Composable () -> Unit)?, right: @Composable () -> Unit, /** How small the middle may be drawn so that the name on the left is whole: 1 for a middle that is never drawn smaller. */ least: Float = 1f) {
    androidx.compose.ui.layout.Layout({
        Box { left() }
        Box { middle?.invoke() }
        Box { right() }
    }, Modifier.fillMaxWidth().height(BarHeight)) { parts, room ->
        val gap = 12.dp.roundToPx()
        val free = room.copy(minWidth = 0, minHeight = 0)
        val end = parts[2].measure(free)
        val between = (room.maxWidth - end.width - gap * 2).coerceAtLeast(0)
        // A middle that can be drawn smaller gives the name its room first (PR-SCREEN-6): on a nearly square screen the name was cut to a few letters.
        val most = if (least < 1f) barMiddle(between, parts[0].maxIntrinsicWidth(room.maxHeight), parts[1].maxIntrinsicWidth(room.maxHeight), least) else (between - 200.dp.roundToPx()).coerceAtLeast(0)
        val center = parts[1].measure(free.copy(maxWidth = most))
        val start = parts[0].measure(free.copy(maxWidth = (room.maxWidth - end.width - center.width - gap * 2).coerceAtLeast(0)))
        layout(room.maxWidth, room.maxHeight) {
            start.place(0, (room.maxHeight - start.height) / 2)
            center.place(middleAt(room.maxWidth, start.width, center.width, end.width, gap), (room.maxHeight - center.height) / 2)
            end.place(room.maxWidth - end.width, (room.maxHeight - end.height) / 2)
        }
    }
}

/**
 * The bar of Home, Activity and Settings (PR-SCREEN-5): Disko on the left, the three tabs in the middle, and on the right
 * what a page that lists games adds: Search and View. [middle] stands in the place of the tabs while it is given: Search.
 */
@Composable
fun TopBar(on: () -> Section, middle: (@Composable () -> Unit)? = null, right: @Composable () -> Unit = {}) {
    val go = LocalGo.current
    BarPlaces(
        left = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                var tapped by remember { androidx.compose.runtime.mutableStateOf(false) }
                val words = diskoSays(null, LocalDisko.current, tapped)
                DiskoInBar(LocalDisko.current.mood, words) { tapped = !tapped }
                if (words != null) SmallSpeech(words, Modifier.weight(1f, fill = false))
            }
        },
        // Read here and not by the page, so moving between tabs redraws the bar and not the page.
        middle = middle ?: { Tabs(Section.entries.map { Tab(it.word) }, on().ordinal, keys = true) { go(Section.entries[it]) } },
        right = { Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) { right() } },
    )
}

/** The letter of a controller's button, on the control it presses (PR-SCREEN-7): round for a face button, as on the controller. */
@Composable
fun KeyCap(key: PadKey, onAccent: Boolean = false) {
    val fill = if (onAccent) Color.Black else Px.Ink
    Box(
        Modifier.height(20.dp).widthIn(min = 20.dp).drawBehind { drawRoundRect(fill, cornerRadius = androidx.compose.ui.geometry.CornerRadius(if (key.round) size.height / 2 else 5.dp.toPx())) }.padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) { Text(key.letter, color = if (onAccent) Color.White else Px.Bg, fontFamily = HeadFont, fontSize = 13.sp, lineHeight = 13.sp, maxLines = 1) }
}

/**
 * How Disko is on the app's pages (PR-DISKO-3): his mood shows how things stand, as the cards' marks and the bottom card
 * do. [asks] is what he asks the player for, which he says by himself. [line] is his one line otherwise, the last save
 * that moved, which waits for a tap on him.
 */
class Disko(val mood: Mood, val asks: String? = null, val line: String? = null)

val LocalDisko = androidx.compose.runtime.compositionLocalOf { Disko(Mood.HAPPY) }

/**
 * Disko at the top left, the same size in the same place on every page (PR-DISKO-3). The highlight never stands on him:
 * he is tapped, and then says his one line.
 */
@Composable
private fun DiskoInBar(mood: Mood, words: String?, tap: () -> Unit) {
    val now = androidx.compose.runtime.rememberUpdatedState(tap)
    Box(Modifier.semantics { contentDescription = "Disko" + (words?.let { ": $it" } ?: "") }.pointerInput(Unit) { detectTapGestures { now.value() } }) {
        Mascot(if (mood == Mood.PLAY) Mood.HAPPY else mood, 46.dp)
    }
}

/**
 * What Disko says in a bar now (PR-DISKO-3): what the page has him say, else what he asks the player for, which he says by
 * himself; else, once he was tapped, his one line: the last save that moved.
 */
fun diskoSays(page: String?, disko: Disko, tapped: Boolean): String? = page ?: disko.asks ?: disko.line?.takeIf { tapped }

/** What Disko says in the bar: his bubble, rounded like a card, in the size the bar has room for. */
@Composable
fun SmallSpeech(text: String, modifier: Modifier) {
    val fill = if (Px.dark) Color(0xEBFFFFFF) else Px.Ink
    Box(
        modifier.padding(start = 8.dp).drawBehind {
            drawRoundRect(fill, cornerRadius = androidx.compose.ui.geometry.CornerRadius(minOf(CardCorner.toPx(), size.height / 2)))
            val t = 7.dp.toPx()
            drawRect(fill, Offset(-t / 2, size.height / 2 - t / 2), Size(t, t))
        }.padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        // As large as the bar has room for: a long line is smaller, never cut off.
        Text(
            text, color = if (Px.dark) Color(0xFF111111) else Color.White, fontFamily = BodyFont, lineHeight = 0.9.em, maxLines = 3,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 19.sp, stepSize = 1.sp),
        )
    }
}

/** True inside the app's own frame. Setup, which has none, keeps Disko's scene (PR-SCREEN-5). */
val LocalFramed = staticCompositionLocalOf { false }

/** One floating piece of a bar (PR-SCREEN-5): a pill of the bar's one height, holding what stands together. */
@Composable
fun BarPiece(modifier: Modifier = Modifier, /** On a screen with little room across: the same things, closer together. */ compact: Boolean = false, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(modifier.height(ChipSize).pixelPanel(Px.Card, corner = PillCorner).padding(horizontal = if (compact) 4.dp else 8.dp), horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp), verticalAlignment = Alignment.CenterVertically, content = content)
}

/**
 * Draws what is too wide for the room it has smaller, as a whole, so that nothing of it is cut (PR-SCREEN-6): the tabs of an
 * emulator's page on a nearly square screen. What fits is drawn as it is.
 */
@Composable
fun ShrinkToFit(content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content) { parts, room ->
        val whole = parts.first().measure(room.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity))
        val by = shrinkBy(whole.width, room.maxWidth)
        layout((whole.width * by).toInt(), whole.height) {
            whole.placeWithLayer(0, 0) { scaleX = by; scaleY = by; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
        }
    }
}

/** How much smaller something [wide] is drawn to fit [room]: 1 when it fits. */
fun shrinkBy(wide: Int, room: Int): Float = if (wide <= room || wide <= 0) 1f else room / wide.toFloat()

/**
 * Something of the bar (PR-SCREEN-7): pressed by its own button of the controller or by a tap. The highlight never goes
 * there: it moves among the page's own things only.
 */
fun Modifier.byButton(): Modifier = focusProperties { canFocus = false }

/** A control inside a piece: its picture, and the letter of the controller's button that presses it (PR-SCREEN-7). */
@Composable
fun PieceControl(label: String, icon: PxIcon, key: PadKey?, on: Boolean = false, /** Something behind it needs the player: a red dot. */ dot: Boolean = false, compact: Boolean = false, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.byButton().height(ChipSize - 10.dp).drawBehind { if (on) drawRoundRect(Px.Accent, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)) }
            .semantics { contentDescription = label }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick).padding(horizontal = if (compact) 4.dp else 7.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 5.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            PixelIcon(icon, 20.dp, if (on) Px.OnAccent else Px.Dim)
            if (dot) Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).size(8.dp).drawBehind { drawCircle(Px.Need) })
        }
        if (key != null) KeyCap(key, onAccent = on)
    }
}

/**
 * The bar of a page opened from another (PR-SCREEN-5), of the height the tabs' bar has: Disko, then Back with the page's
 * name and the letter B, its tabs in the middle, its few controls on the right. What Disko has to say ([say]) stands
 * after the name, which is always there.
 */
@Composable
fun PageBar(
    title: String, back: () -> Unit, icon: androidx.compose.ui.graphics.ImageBitmap? = null, note: String = "", below: Boolean = false,
    say: String? = null, mood: Mood = LocalDisko.current.mood,
    right: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}, middle: (@Composable () -> Unit)? = null,
    /** How small the middle may be drawn to leave the name whole, see [barMiddle]. */ least: Float = 1f,
    /** On a screen with little room across: Back's own things stand closer together, and the name has the room. */ compact: Boolean = false,
) {
    BarPlaces(
        left = {
            var tapped by remember { androidx.compose.runtime.mutableStateOf(false) }
            val words = diskoSays(say, LocalDisko.current, tapped)
            val gap = if (compact) 4.dp else 8.dp
            NameThenSpeech(
                gap,
                name = {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                        DiskoInBar(mood, words) { tapped = !tapped }
                        BackPiece(back, Modifier.weight(1f, fill = false), compact) {
                            icon?.let { androidx.compose.foundation.Image(it, contentDescription = null, modifier = Modifier.size(26.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))) }
                            Text(title, color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f, fill = false).basicMarquee(iterations = 1))
                            if (note.isNotEmpty()) Text(note, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, maxLines = 1)
                        }
                    }
                },
                speech = if (words != null) { { SmallSpeech(words, Modifier) } } else null,
            )
        },
        middle = middle,
        right = { Row(horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically, content = right) },
        least = least,
    )
}

/** Disko's own width in a bar. */
private val DiskoWidth = 46.dp

/**
 * How the left of a page's bar shares its [room] (PR-SCREEN-5): Disko and Back with the name have all of it, until Disko
 * speaks; then the name and what he says each have half of what Disko leaves. The first is the most for Disko with the
 * name, the second for what he says.
 */
fun barLeft(room: Int, disko: Int, gap: Int, speaks: Boolean): Pair<Int, Int> =
    if (!speaks) room to 0 else ((room - disko - gap * 2).coerceAtLeast(0) / 2).let { half -> (disko + gap + half) to half }

/**
 * The left of a page's bar: Disko and Back with the name, then what Disko says. The room it asks for is the name's alone:
 * what Disko says never makes the tabs smaller, so no tab changes its size as he speaks (PR-SCREEN-5).
 */
@Composable
private fun NameThenSpeech(gap: Dp, name: @Composable () -> Unit, speech: (@Composable () -> Unit)?) {
    val policy = remember(gap) {
        object : androidx.compose.ui.layout.MeasurePolicy {
            override fun androidx.compose.ui.layout.MeasureScope.measure(measurables: List<androidx.compose.ui.layout.Measurable>, constraints: androidx.compose.ui.unit.Constraints): androidx.compose.ui.layout.MeasureResult {
                val free = constraints.copy(minWidth = 0, minHeight = 0)
                val between = gap.roundToPx()
                val (most, said) = if (constraints.hasBoundedWidth) barLeft(constraints.maxWidth, DiskoWidth.roundToPx(), between, measurables.size > 1) else constraints.maxWidth to constraints.maxWidth
                val first = measurables[0].measure(free.copy(maxWidth = most))
                val second = measurables.getOrNull(1)?.measure(free.copy(maxWidth = said))
                val width = first.width + (second?.let { between + it.width } ?: 0)
                val height = maxOf(first.height, second?.height ?: 0)
                return layout(width, height) {
                    first.place(0, (height - first.height) / 2)
                    second?.place(first.width + between, (height - second.height) / 2)
                }
            }
            override fun androidx.compose.ui.layout.IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<androidx.compose.ui.layout.IntrinsicMeasurable>, height: Int): Int = measurables.first().maxIntrinsicWidth(height)
            override fun androidx.compose.ui.layout.IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<androidx.compose.ui.layout.IntrinsicMeasurable>, height: Int): Int = measurables.first().minIntrinsicWidth(height)
        }
    }
    androidx.compose.ui.layout.Layout({ Box { name() }; if (speech != null) Box { speech() } }, measurePolicy = policy)
}

/** Back, as one piece with what it leads away from (PR-SCREEN-7): the letter B, the arrow, and the name. */
@Composable
private fun BackPiece(back: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false, /** The name: one too long for its line scrolls past once as the page opens, and is never cut with dots. */ name: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        modifier.byButton().height(ChipSize).pixelPanel(Px.Card, corner = PillCorner)
            .semantics { contentDescription = "Back" }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = back).padding(start = if (compact) 6.dp else 10.dp, end = if (compact) 9.dp else 14.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        KeyCap(PadKey.B)
        PixelIcon(PxIcon.Left, 18.dp, Px.Dim)
        name()
    }
}

/**
 * Search, in the place of the tabs (PR-SCREEN-5): the field takes the keyboard as it opens, and ends in a cross that
 * carries B. B, or a tap on the cross, closes Search and brings the tabs back.
 */
@Composable
fun SearchPiece(value: String, onChange: (String) -> Unit, close: () -> Unit) {
    var box by remember { androidx.compose.runtime.mutableStateOf<android.widget.EditText?>(null) }
    LaunchedEffect(box) { box?.let { it.requestFocus(); it.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(it, 0) } }
    Row(
        Modifier.width(430.dp).height(ChipSize).pixelPanel(Px.Card, corner = PillCorner).padding(start = 14.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(PxIcon.Search, 18.dp, Px.Dim)
        // The results are on screen as the name is typed, so the keyboard's Search key only puts the keyboard away.
        NativeTextBox(value, onChange, "Search", Modifier.weight(1f), search = true, holder = { box = it })
        Row(
            Modifier.semantics { contentDescription = "Close search" }.focusProperties { canFocus = false }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                    box?.let { it.clearFocus(); it.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0) }
                    close()
                }.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            KeyCap(PadKey.B)
            PixelIcon(PxIcon.Cross, 16.dp, Px.Dim)
        }
    }
}

/**
 * How far a list scrolls to bring what the highlight is on clear of the floating pieces at the top and of the bottom
 * card (PR-SCREEN-5): [offset] and [size] are the thing's, in a list [container] long, of which [top] and [bottom] are
 * covered. Nothing when it is clear already; something taller than the clear room is brought to its start.
 */
fun scrollToClear(offset: Float, size: Float, container: Float, top: Float, bottom: Float): Float {
    val end = container - bottom
    return when {
        offset < top -> offset - top
        offset + size > end -> if (size > end - top) offset - top else offset + size - end
        else -> 0f
    }
}

/** Where a list lies on the screen, from its top edge down. */
private class ListRoom { var top = 0f; var height = 0f }

/**
 * A list under the bar (PR-SCREEN-5): it ends [top] down, below the bar, and nothing of it is ever seen behind the bar. It
 * passes under the bottom card and keeps [bottom] at its foot, so its last row can always be brought clear; and when the highlight goes to a row that
 * is partly covered, the list scrolls until the row is clear, as one movement with the highlight.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun UnderPieces(top: Dp, bottom: Dp, content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val spec = remember(bottom, density) {
        val below = with(density) { bottom.toPx() }
        object : androidx.compose.foundation.gestures.BringIntoViewSpec {
            // The same spring as the highlight, so that the two are one movement. A spring, because the list asks for it anew at every frame.
            @Deprecated("Still read by the list.")
            override val scrollAnimationSpec: androidx.compose.animation.core.AnimationSpec<Float> = androidx.compose.animation.core.spring(stiffness = GLIDE_STIFFNESS)
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = scrollToClear(offset, size, containerSize, 0f, below)
        }
    }
    val room = remember { ListRoom() }
    // What the list has still to go for a thing that lies there, so that the highlight goes straight to where the thing comes to lie.
    val toScroll: (androidx.compose.ui.geometry.Rect) -> Float = remember(spec, room) { { thing -> if (room.height <= 0f) 0f else spec.calculateScrollDistance(thing.top - room.top, thing.height, room.height) } }
    CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides spec, LocalToScroll provides toScroll) {
        Box(Modifier.fillMaxSize().padding(top = top).onGloballyPositioned { room.top = it.positionInRoot().y; room.height = it.size.height.toFloat() }) {
            content(androidx.compose.foundation.layout.PaddingValues(bottom = bottom + 4.dp))
        }
    }
}

/**
 * How wide the middle of a page's bar may be, where it can be drawn smaller (PR-SCREEN-6): what the [name] on the left
 * leaves of the [room] between the left edge and the right piece, never more than the [middle] needs, and never less
 * than [least] of it. So the name stands whole wherever the middle can make the room for it.
 */
fun barMiddle(room: Int, name: Int, middle: Int, least: Float): Int = (room - name).coerceIn((middle * least).toInt().coerceAtMost(middle), middle).coerceAtMost(room.coerceAtLeast(0))

/** Where the middle of a page's bar starts: centered on the screen, or as far aside as the name or the actions need (PR-SCREEN-5). */
fun middleAt(whole: Int, name: Int, middle: Int, right: Int, gap: Int): Int =
    ((whole - middle) / 2).coerceAtMost(whole - right - gap - middle).coerceAtLeast(name + gap)

/** The tab LB (-1) or RB (1) goes to from the one [on] show, or null at the end. */
fun tabBeside(on: Int, by: Int, count: Int): Int? = (on + by).takeIf { it in 0 until count }

/** One of a page's tabs: its word. No tab carries a count or a picture: every tab is its word, and all are the same size. */
class Tab(val word: String)

/**
 * A page's tabs (PR-SCREEN-5), one pill: every tab the same size, and the chosen one differs by its color only; none grows
 * and none moves. With [keys], LB and RB go to the tab on the left or right, and their letters stand at the two ends.
 */
@Composable
fun Tabs(tabs: List<Tab>, on: Int, named: Boolean = true, keys: Boolean = false, /** On a screen with little room across: the same tabs, with less room round their words. */ compact: Boolean = false, pick: (Int) -> Unit) {
    if (keys) {
        // The tab gone to last, known at the press itself: a second press comes before the screen has shown the first.
        // Taken afresh when the page is shown again: the bar of a page kept ready does not hear where the player went from it.
        val gone = remember(LocalShown.current) { intArrayOf(on) }
        androidx.compose.runtime.SideEffect { gone[0] = on }
        fun by(step: Int) { tabBeside(gone[0], step, tabs.size)?.let { gone[0] = it; pick(it) } }
        OnPad(PadKey.LB) { by(-1) }
        OnPad(PadKey.RB) { by(1) }
    }
    Row(Modifier.height(ChipSize).pixelPanel(Px.Card, corner = PillCorner).padding(horizontal = if (compact) 5.dp else 7.dp), horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (keys) KeyCap(PadKey.LB)
        // As wide as its widest word needs, each of them.
        Row(Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for ((at, tab) in tabs.withIndex()) {
                val here = at == on
                val source = remember { MutableInteractionSource() }
                Box(
                    Modifier.byButton().weight(1f).height(ChipSize - 10.dp)
                        .drawBehind { if (here) drawRoundRect(Px.Accent, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)) }
                        .semantics { contentDescription = tab.word; selected = here }
                        .clickable(interactionSource = source, indication = null, role = Role.Tab) { pick(at) }
                        .padding(horizontal = if (compact) 7.dp else 16.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(tab.word, color = if (here) Px.OnAccent else Px.Dim, fontFamily = HeadFont, fontSize = 13.sp, maxLines = 1, softWrap = false) }
            }
        }
        if (keys) KeyCap(PadKey.RB)
    }
}

/** A few words to choose one of, in a row under the bar: how a page is sorted, or what it shows (PR-SCREEN-5). */
@Composable
fun Choices(words: List<String>, on: Int, pick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        words.forEachIndexed { at, word ->
            val source = remember { MutableInteractionSource() }
            val focused by source.collectIsFocusedAsState()
            Box(
                Modifier.place("choice:$word").height(ChipSize - 6.dp).highlight(focused, PillCorner, onAccent = at == on).pixelPanel(if (at == on) Px.Accent else Px.Card, border = if (at == on) Color.Transparent else Px.Rim, shadow = false, corner = PillCorner)
                    .semantics { contentDescription = word; selected = at == on }
                    .clickable(interactionSource = source, indication = null, role = Role.RadioButton) { pick(at) }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text(word, color = if (at == on) Px.OnAccent else Px.Ink, fontFamily = HeadFont, fontSize = 13.sp, maxLines = 1) }
        }
    }
}

/** Nothing to show, said in a word, so an empty page never looks like a broken one. */
@Composable
fun Empty(word: String) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(word, color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
    }
}

/** A tick box in the corner of a card's picture. Without [onTick] it only shows; the card itself is what is pressed. */
@Composable
fun BoxScope.TickBox(ticked: Boolean, onTick: (() -> Unit)? = null) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        // Small to look at, so the picture stays whole; the place to press is larger than the box.
        Modifier.align(Alignment.TopEnd).size(40.dp)
            .then(if (onTick == null) Modifier else Modifier.clickable(interactionSource = source, indication = null, role = Role.Checkbox, onClick = onTick))
            .padding(7.dp).highlight(focused, 7.dp, onAccent = ticked)
            .pixelPanel(if (ticked) Px.Accent else Color(0xCC16110D), border = Color(0x59FFFFFF), shadow = false, borderWidth = 1.dp, corner = 7.dp),
        contentAlignment = Alignment.Center,
    ) { if (ticked) PixelIcon(PxIcon.Check, 18.dp, Px.OnAccent) }
}

/** A control of a bar that stands by itself: a rounded piece the height of the bar's pieces. [on] fills it, for something switched. */
@Composable
fun Chip(label: String, onClick: () -> Unit, dot: Boolean = false, on: Boolean = false, key: PadKey? = null, content: @Composable BoxScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        Modifier.place("icon:$label").height(ChipSize).widthIn(min = ChipSize).highlight(focused, ChipCorner, onAccent = on).pixelPanel(if (on) Px.Accent else Px.Card, border = if (on) Color.Transparent else Px.Rim, shadow = false, borderWidth = 3.dp, corner = ChipCorner)
            // Said aloud by a screen reader: the button shows only a picture.
            .semantics { contentDescription = label }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick).padding(horizontal = if (key == null) 0.dp else 9.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
            // Something in it needs the player.
            if (dot) Box(Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-5).dp).size(8.dp).drawBehind { drawCircle(Px.Need) })
        }
        if (key != null) KeyCap(key, onAccent = on)
    }
}

/**
 * The one card (PR-SCREEN-6): a picture filling a square, a name, and a line under it that starts with the mark (PR-SCREEN-3).
 * An emulator and a game are both this, everywhere they are shown.
 */
@Composable
fun ArtCard(
    name: String, line: String, mark: Engine.Mark?, modifier: Modifier = Modifier,
    lineColor: Color = Px.Dim, dimmed: Boolean = false, spoken: String = name, /** False for a card that only shows: the highlight passes over it, and a tap does nothing. */ enabled: Boolean = true, onClick: () -> Unit,
    /** Something else for the picture's corners, such as a tick box. */
    corners: @Composable BoxScope.() -> Unit = {},
    /** The storage it is on, as a small icon after its mark: a card, or the device itself. Null where that is not said. */
    storage: PxIcon? = null,
    art: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val card = LocalCard.current
    Column(
        modifier.size(card.width, card.height).padding(end = CardShadow, bottom = CardShadow)
            .highlight(focused).pixelPanel(if (dimmed) Px.Card.copy(alpha = 0.6f) else Px.Card)
            .semantics { contentDescription = spoken }
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.padding(start = CardInset, end = CardInset, top = CardInset).fillMaxWidth().aspectRatio(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
            art()
            corners()
        }
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 6.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(name, color = if (dimmed) Px.Dim else Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            if (mark != null || line.isNotEmpty() || storage != null) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (mark != null) MarkIcon(mark, 16.dp)
                if (storage != null) PixelIcon(storage, 12.dp, Px.Dim)
                if (line.isNotEmpty()) CardLine(line, lineColor, Modifier.weight(1f, fill = false))
            }
        }
    }
}

/** The line under a card's name. Too long for the card, the system's name is cut and never the time after it. */
@Composable
private fun CardLine(line: String, color: Color, modifier: Modifier) {
    val time = line.substringAfterLast(" · ", "")
    @Composable fun part(text: String, modifier: Modifier = Modifier) = Text(text, color = color, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
    Row(modifier) {
        part(line.substringBeforeLast(" · "), Modifier.weight(1f, fill = false))
        if (time.isNotEmpty()) part(" · $time")
    }
}

/** The letter a title is found under: A to Z, and # for everything else. */
fun letterOf(title: String): Char = title.trim().firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' } ?: '#'

/**
 * How what is under the bar comes in when the user moves from one of the three tabs to another: the one movement for all
 * of them, so no move looks quicker or slower than the next (PR-SCREEN-5). What is come to starts faded and a little aside from
 * the very first frame it is drawn in, and never shows whole before it has come in: that jump read as a shake.
 */
const val SLIDE_MILLIS = 220
class Slide(first: Any?) {
    private val by = androidx.compose.animation.core.Animatable(1f)
    private var of by androidx.compose.runtime.mutableStateOf(first)
    /** How far [what] has come in, 0 to 1: nothing at all until its own movement has begun. */
    fun at(what: Any?): Float = if (of == what) by.value else 0f
    suspend fun to(what: Any?) {
        by.snapTo(0f); of = what
        // It begins once the page come to has been drawn once, so none of it is lost in that first, longer frame.
        androidx.compose.runtime.withFrameNanos { }; androidx.compose.runtime.withFrameNanos { }
        by.animateTo(1f, tween(SLIDE_MILLIS, easing = FastOutSlowInEasing))
    }
    companion object {
        fun alpha(t: Float) = 0.25f + 0.75f * t
        fun aside(t: Float, room: Float) = (1f - t) * room
    }
}
