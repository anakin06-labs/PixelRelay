package io.github.anakin06labs.pixelrelay.app

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * The frame every page of the app is drawn in (PR-SCREEN-5, PR-SCREEN-6): a fixed bar of pieces of one height along the
 * top, and below it the user's own things. Nothing passes under the bar, and nothing is fixed at the bottom; the bottom
 * card floats there only while there is something to show.
 */

/** The space round every page. A list runs on to the lower edge of the screen: a row cut off there shows that there is more. */
val PagePadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp)

/** The room of the bar. Its pieces are drawn less tall than this; a finger has the whole height. */
val BarHeight = 48.dp
/** The height a piece of the bar is drawn with. */
val PieceHeight = 32.dp
/** The line every page's content begins on, below the bar. */
val ContentTop = 52.dp
/** The height of a control that stands on a page, and how round it is. */
val ChipSize = 34.dp
val ChipCorner = Look.Button
val CardGap = Look.Gap
/** What a list keeps free below its last row. */
val PageFoot = 12.dp

/** The app's three tabs, in the order LB and RB move through them (PR-SCREEN-5). All three are the same size. */
enum class Section(val word: String, val page: String) {
    HOME("Home", "home"),
    ACTIVITY("Activity", "history"),
    SETTINGS("Settings", "settings"),
}

/** Goes to a tab. */
val LocalGo = staticCompositionLocalOf<(Section) -> Unit> { {} }

/**
 * The three places of a bar (PR-SCREEN-5): Disko and what stands beside him on the left, the tabs in the middle, the
 * page's own controls on the right. Each piece has one size, whatever the page shows, so none of them ever moves. The
 * middle is in the middle of the screen, or of the room between the other two where that is not the same.
 */
@Composable
private fun BarPlaces(left: @Composable () -> Unit, middle: (@Composable () -> Unit)?, right: @Composable () -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current; val tight = LocalTight.current
    // On a nearly square screen the bar has no room for larger words than its own.
    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides if (tight) androidx.compose.ui.unit.Density(density.density, 1f) else density) {
    androidx.compose.ui.layout.Layout({
        Box { left() }
        Box { middle?.invoke() }
        Box { right() }
    }, Modifier.fillMaxWidth().height(BarHeight)) { parts, room ->
        val gap = (if (tight) 5.dp else 8.dp).roundToPx()
        val free = room.copy(minWidth = 0, minHeight = 0)
        val end = parts[2].measure(free)
        val center = parts[1].measure(free.copy(maxWidth = (room.maxWidth - end.width - gap * 2).coerceAtLeast(0)))
        val start = parts[0].measure(free.copy(maxWidth = (room.maxWidth - end.width - center.width - (if (center.width > 0) gap * 2 else gap)).coerceAtLeast(0)))
        layout(room.maxWidth, room.maxHeight) {
            start.place(0, (room.maxHeight - start.height) / 2)
            center.place(middleAt(room.maxWidth, start.width, center.width, end.width, gap), (room.maxHeight - center.height) / 2)
            end.place(room.maxWidth - end.width, (room.maxHeight - end.height) / 2)
        }
    }
    }
}

/** Where the middle of a bar starts: in the middle of the screen, else, where a piece at its side is in the way, in the middle of the room between the two. */
fun middleAt(whole: Int, left: Int, middle: Int, right: Int, gap: Int): Int {
    val centered = (whole - middle) / 2
    return if (centered >= left + gap && centered + middle <= whole - right - gap) centered else (left + whole - right - middle) / 2
}

/** Draws a piece of the bar behind what it holds: a pill of the one height, in the middle of the bar's room. */
private fun Modifier.piece(): Modifier = drawBehind {
    val high = PieceHeight.toPx(); val top = (size.height - high) / 2; val round = CornerRadius(high / 2)
    drawRoundRect(Px.Card, Offset(0f, top), Size(size.width, high), round)
    val line = Hairline.toPx()
    drawRoundRect(Px.Rim, Offset(line / 2, top + line / 2), Size(size.width - line, high - line), round, Stroke(line))
}

/**
 * The bar of Home, Activity and Settings (PR-SCREEN-5): Disko with the app's name on the left, the three tabs in the
 * middle, and on the right what a page that lists games adds: Search and View. [middle] stands in the place of the tabs
 * while it is given: Search. The tabs stand in the middle of the screen on all three.
 */
@Composable
fun TopBar(on: () -> Section, middle: (@Composable () -> Unit)? = null, right: @Composable () -> Unit = {}) {
    val go = LocalGo.current
    BarPlaces(
        left = {
            Row(Modifier.fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                DiskoInBar(LocalDisko.current.mood)
                // On the nearly square screen a little smaller: it leaves the tabs the middle of the screen, and room beside them.
                if (LocalTight.current) WordMark(11.2.sp) else WordMark()
            }
        },
        // Read here and not by the page, so moving between tabs redraws the bar and not the page.
        middle = middle ?: { Tabs(Section.entries.map { Tab(it.word) }, on().ordinal, keys = true) { go(Section.entries[it]) } },
        right = { Row(verticalAlignment = Alignment.CenterVertically) { right() } },
    )
}

/** The letter of a controller's button, on the control it presses (PR-SCREEN-7): one kind of cap, the same everywhere. */
@Composable
fun KeyCap(key: PadKey, onAccent: Boolean = false) = KeyCap(key.letter, onAccent)

@Composable
fun KeyCap(letter: String, onAccent: Boolean = false) {
    val fill = if (onAccent) Color(0xFF1A1A1A) else Px.Ink
    Box(
        Modifier.size(CapWidth, CapHeight).drawBehind { drawRoundRect(fill, cornerRadius = CornerRadius(3.dp.toPx())) },
        contentAlignment = Alignment.Center,
    ) { Text(letter, color = if (onAccent) Color.White else Px.Edge, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = Look.Key, lineHeight = 9.sp, maxLines = 1, softWrap = false) }
}

/** How Disko is on the app's pages (PR-DISKO-3): his mood shows how things stand, as the cards' marks and the bottom card do. He has no words there. */
class Disko(val mood: Mood)

val LocalDisko = androidx.compose.runtime.compositionLocalOf { Disko(Mood.HAPPY) }

/** Disko at the top left, the same size in the same place on every page (PR-DISKO-3). He is not pressed: the highlight never stands on him, and a tap on him does nothing. */
@Composable
private fun DiskoInBar(mood: Mood) {
    Box(Modifier.semantics { contentDescription = "Disko" }) { Mascot(if (mood == Mood.PLAY) Mood.HAPPY else mood, 32.dp) }
}

/** True inside the app's own frame. Setup, which has none, keeps Disko's scene (PR-SCREEN-5). */
val LocalFramed = staticCompositionLocalOf { false }

/** The right piece of Home and of Activity: as wide as Disko and the name are on the left. */
@Composable
fun SidePiece(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = BarPiece(modifier.width(sideWidth()), Arrangement.Center, content)

/** How wide a tab of Home, Activity and Settings is, for what is filled beside them. */
@Composable
internal fun tabWidth(): Dp = if (LocalTight.current) 54.dp else 60.dp

/** How wide the bar is left and right of its middle: Disko with the name, and the piece across from them. */
@Composable
internal fun sideWidth(): Dp = if (LocalTight.current) 133.dp else 151.dp

/** The bar's one set of measures: the room at both ends of a piece, between a picture and its letter, and between two controls; and how high what is filled is. */
internal val PieceEnd = 8.5.dp
internal val PieceNear = 4.5.dp
internal val PieceFar = 13.dp
internal val FillHeight = 21.dp
/** A key cap is of one size, whatever it says. */
internal val CapWidth = 17.dp
internal val CapHeight = 11.5.dp

/** One piece of a bar (PR-SCREEN-5): a pill of the bar's one height, holding what stands together. */
@Composable
fun BarPiece(modifier: Modifier = Modifier, arranged: Arrangement.Horizontal = Arrangement.Start, content: @Composable RowScope.() -> Unit) {
    Row(modifier.height(BarHeight).piece().padding(horizontal = PieceEnd - PieceFar / 2), horizontalArrangement = arranged, verticalAlignment = Alignment.CenterVertically, content = content)
}

/**
 * Something of the bar (PR-SCREEN-7): pressed by its own button of the controller or by a tap. The highlight never goes
 * there: it moves among the page's own things only.
 */
fun Modifier.byButton(): Modifier = focusProperties { canFocus = false }

/** A control inside a piece: its picture, and the letter of the controller's button that presses it (PR-SCREEN-7). A finger has the whole height of the bar for it. */
@Composable
fun PieceControl(label: String, icon: PxIcon, key: PadKey?, on: Boolean = false, /** Something behind it needs the player: a red dot. */ dot: Boolean = false, /** One of three beside the tabs: closer to the others on a narrow screen. */ close: Boolean = false, onClick: () -> Unit) {
    val tight = LocalTight.current
    Row(
        Modifier.byButton().height(BarHeight).widthIn(min = 26.dp)
            .drawBehind { if (on) { val high = FillHeight.toPx(); drawRoundRect(Px.Accent, Offset(0f, (size.height - high) / 2), Size(size.width, high), CornerRadius(high / 2)) } }
            .semantics { contentDescription = label }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick).padding(horizontal = if (close && tight) 4.dp else PieceFar / 2),
        horizontalArrangement = Arrangement.spacedBy(PieceNear, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            PixelIcon(icon, 14.dp, if (on) Px.OnAccent else Px.Ink)
            if (dot) Box(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp).size(6.dp).drawBehind { drawCircle(SignTone.NEEDS.colors().first) })
        }
        if (key != null) KeyCap(key, onAccent = on)
    }
}

/** The page this one was opened from: where Back leads. Null for a tab, and outside the app's frame. */
internal val LocalBeneath = androidx.compose.runtime.compositionLocalOf<String?> { null }

/** Whether Back leads to a page of the emulator [id]: its games or its settings. Only then does Back carry its name (PR-SCREEN-5.8). */
@Composable
internal fun backToEmulator(id: String): Boolean = LocalBeneath.current.let { it != null && it.substringBefore('|') in setOf("emu", "link") && Emulators.familyOf(it.substringAfter('|')) == Emulators.familyOf(id) }

/** Whose page it is, for a piece at the right of the bar: said there where Back does not lead to that emulator. Nothing is pressed on it. */
@Composable
internal fun Whose(name: String, icon: androidx.compose.ui.graphics.ImageBitmap?) {
    if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.padding(start = 6.dp).size(20.dp).clip(RoundedCornerShape(Look.Little)))
    else PixelIcon(PxIcon.Pad, 20.dp, Px.Dim, Modifier.padding(start = 6.dp))
    OneLine(name, moving = false, modifier = Modifier.padding(start = 4.dp, end = 8.dp).widthIn(max = 180.dp))
}

/**
 * The bar of a page opened from another (PR-SCREEN-5): Disko, then Back with the letter B, and with the [icon] and the
 * [title] of the page it leads to, or the arrow alone where that has no name here (PR-SCREEN-5.8); its tabs in the middle, its few controls on the right. Inside an emulator the
 * icon says which one it is and [title] is not given; it is still said aloud, by [spoken].
 */
@Composable
fun PageBar(
    title: String?, back: () -> Unit, icon: androidx.compose.ui.graphics.ImageBitmap? = null, spoken: String? = title, mood: Mood = LocalDisko.current.mood,
    /** The page belongs to an emulator: its icon has its place, also where the emulator gives none. */
    emulator: Boolean = title == null,
    /** B closes something on the page first, and says so there: its letter is not said twice. */
    letter: Boolean = true,
    right: @Composable RowScope.() -> Unit = {}, middle: (@Composable () -> Unit)? = null,
) {
    val tight = LocalTight.current
    val pictured = icon != null || emulator
    BarPlaces(
        left = {
            Row(Modifier.fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(if (tight) 5.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
                DiskoInBar(mood)
                Row(
                    Modifier.weight(1f, fill = false).byButton().height(BarHeight).piece()
                        .semantics { contentDescription = "Back" }
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = back).padding(start = PieceEnd, end = if (title != null) 12.dp else PieceEnd),
                    horizontalArrangement = Arrangement.spacedBy(PieceNear), verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (letter) KeyCap(PadKey.B)
                    // Beside the emulator's icon there is no room for the arrow on a nearly square screen: the letter says it.
                    if (!pictured || letter && (!tight || title != null)) PixelIcon(PxIcon.Left, 14.dp, Px.Ink)
                    if (pictured) Box(Modifier.semantics { if (title == null && spoken != null) contentDescription = spoken }) {
                        if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(20.dp).clip(RoundedCornerShape(Look.Little)))
                        else PixelIcon(PxIcon.Pad, 20.dp, Px.Dim)
                    }
                    if (title != null) OneLine(title, moving = false, modifier = Modifier.weight(1f, fill = false))
                }
            }
        },
        middle = middle,
        right = { Row(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically, content = right) },
    )
}

/**
 * Search, in the place of the tabs and as wide as they are (PR-SCREEN-5): the field takes the keyboard as it opens, and
 * ends in a cross that carries B. B, or a tap on the cross, closes Search and brings the tabs back. Down leaves the field
 * for the first result, [down].
 */
@Composable
fun SearchPiece(value: String, onChange: (String) -> Unit, down: () -> Unit = {}, /** As wide as the tabs of this page: Home's are shorter words, and the app's name stands beside them. */ width: Dp = if (LocalTight.current) 253.dp else 290.dp, close: () -> Unit) {
    var box by remember { androidx.compose.runtime.mutableStateOf<android.widget.EditText?>(null) }
    val go = androidx.compose.runtime.rememberUpdatedState(down)
    fun keyboard(it: android.widget.EditText) = it.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
    LaunchedEffect(box) {
        box?.let { field ->
            field.requestFocus(); keyboard(field).showSoftInput(field, 0)
            // Android's own box holds the controller while a name is typed. Down is the way out of it, to what was found.
            field.setOnKeyListener { _, code, event ->
                if (code != android.view.KeyEvent.KEYCODE_DPAD_DOWN) false
                else { if (event.action == android.view.KeyEvent.ACTION_DOWN) { keyboard(field).hideSoftInputFromWindow(field.windowToken, 0); go.value() }; true }
            }
        }
    }
    // One press closes the keyboard and Search together.
    val leave = { box?.let { it.clearFocus(); keyboard(it).hideSoftInputFromWindow(it.windowToken, 0) }; close() }
    // About as wide as the tabs it stands in the place of, so nothing beside it moves.
    Row(
        Modifier.width(width).height(BarHeight).piece().padding(start = PieceEnd),
        horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(PxIcon.Search, 14.dp, Px.Dim)
        // The results are on screen as the name is typed, so the keyboard's Search key only puts the keyboard away.
        NativeTextBox(value, onChange, "Search", Modifier.weight(1f), search = true, holder = { box = it }, onBack = leave)
        Row(
            Modifier.semantics { contentDescription = "Close search" }.byButton().height(BarHeight)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                    leave()
                }.padding(start = PieceEnd, end = PieceEnd),
            horizontalArrangement = Arrangement.spacedBy(PieceNear), verticalAlignment = Alignment.CenterVertically,
        ) {
            KeyCap(PadKey.B)
            PixelIcon(PxIcon.Cross, 13.dp, Px.Dim)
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
 * How far a list is laid out beyond what is seen of it, above and below: a little more than the room between two rows. The
 * row the highlight goes to next is then always there to go to, in the same column, and is made before it is seen.
 */
private val Ahead = 40.dp

/** What is seen of a list: from just above its first row down, and all of its width with the outline round it. */
private val ListWindow = androidx.compose.foundation.shape.GenericShape { size, _ -> addRect(androidx.compose.ui.geometry.Rect(-200f, -8f, size.width + 200f, size.height)) }

/**
 * A list under the bar (PR-SCREEN-5): it begins [top] down, below the bar, and nothing of it is ever seen behind the bar. It
 * passes under the bottom card and keeps [bottom] at its foot, so its last row can always be brought clear; and when the
 * highlight goes to a row that is partly covered, the list scrolls until the row is clear, as one movement with the highlight.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun UnderPieces(top: Dp, bottom: Dp, content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val spec = remember(bottom, density) {
        val ahead = with(density) { Ahead.toPx() }; val below = ahead + with(density) { (bottom + 8.dp).toPx() }
        // A little above the edge, so that the highlight is whole there too.
        object : androidx.compose.foundation.gestures.BringIntoViewSpec {
            // The same spring as the highlight, so that the two are one movement. A spring, because the list asks for it anew at every frame.
            @Deprecated("Still read by the list.")
            override val scrollAnimationSpec: androidx.compose.animation.core.AnimationSpec<Float> = androidx.compose.animation.core.spring(stiffness = GLIDE_STIFFNESS)
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = scrollToClear(offset, size, containerSize, ahead, below)
        }
    }
    val room = remember { ListRoom() }
    // What the list has still to go for a thing that lies there, so that the highlight goes straight to where the thing comes to lie.
    val toScroll: (androidx.compose.ui.geometry.Rect) -> Float = remember(spec, room) { { thing -> if (room.height <= 0f) 0f else spec.calculateScrollDistance(thing.top - room.top, thing.height, room.height) } }
    val laid: (androidx.compose.ui.geometry.Rect) -> Boolean = remember(room) { { thing -> room.height <= 0f || thing.top < room.top + room.height && thing.bottom > room.top } }
    CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides spec, LocalToScroll provides toScroll, LocalLaid provides laid) {
        Box(Modifier.fillMaxSize().padding(top = top).clip(ListWindow)) {
            Box(
                Modifier.layout { what, space ->
                    val more = Ahead.roundToPx()
                    val placed = what.measure(space.copy(minHeight = space.maxHeight + more * 2, maxHeight = space.maxHeight + more * 2))
                    layout(placed.width, space.maxHeight) { placed.place(0, -more) }
                }.onGloballyPositioned { room.top = it.positionInRoot().y; room.height = it.size.height.toFloat() },
            ) { content(androidx.compose.foundation.layout.PaddingValues(top = Ahead, bottom = Ahead + bottom + PageFoot)) }
        }
    }
}

/** The tab LB (-1) or RB (1) goes to from the one [on] show, or null at the end. */
fun tabBeside(on: Int, by: Int, count: Int): Int? = (on + by).takeIf { it in 0 until count }

/** One of a page's tabs: its word. No tab carries a count or a picture: every tab is its word, and all are the same size. */
class Tab(val word: String)

/**
 * A page's tabs (PR-SCREEN-5), one pill: every tab the same size, and the chosen one differs by its color only; none grows
 * and none moves. With [keys], LB and RB go to the tab on the left or right, and their letters stand at the two ends.
 */
@Composable
fun Tabs(tabs: List<Tab>, on: Int, keys: Boolean = false, /** Closer together on a narrow screen, beside a bar with three buttons. */ close: Boolean = false, pick: (Int) -> Unit) {
    if (keys) {
        // The tab gone to last, known at the press itself: a second press comes before the screen has shown the first.
        // Taken afresh when the page is shown again: the bar of a page kept ready does not hear where the player went from it.
        val gone = remember(LocalShown.current) { intArrayOf(on) }
        androidx.compose.runtime.SideEffect { gone[0] = on }
        fun by(step: Int) { tabBeside(gone[0], step, tabs.size)?.let { gone[0] = it; pick(it) } }
        OnPad(PadKey.LB) { by(-1) }
        OnPad(PadKey.RB) { by(1) }
    }
    val tight = LocalTight.current
    Row(Modifier.height(BarHeight).piece().padding(horizontal = PieceEnd), horizontalArrangement = Arrangement.spacedBy(PieceNear), verticalAlignment = Alignment.CenterVertically) {
        if (keys) KeyCap(PadKey.LB)
        // As wide as its widest word needs, each of them.
        Row(Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max)) {
            for ((at, tab) in tabs.withIndex()) {
                val here = at == on
                Box(
                    Modifier.byButton().weight(1f).height(BarHeight)
                        .drawBehind { if (here) { val high = FillHeight.toPx(); drawRoundRect(Px.Accent, Offset(0f, (size.height - high) / 2), Size(size.width, high), CornerRadius(high / 2)) } }
                        .semantics { contentDescription = tab.word; selected = here }
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { pick(at) }
                        .padding(horizontal = if (tight && close) 4.dp else if (tight) 6.dp else 9.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(tab.word, color = if (here) Px.OnAccent else Px.Dim, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, softWrap = false) }
            }
        }
        if (keys) KeyCap(PadKey.RB)
    }
}

/** Nothing to show, said in a word, so an empty page never looks like a broken one. */
@Composable
fun Empty(word: String) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { Words(word, Look.Body, color = Px.Dim) }
}

/** A tick box in the corner of a card's picture. It only shows: the card itself is what is pressed. */
@Composable
fun TickBox(ticked: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier.size(20.dp).drawBehind {
            val line = 1.5.dp.toPx(); val round = CornerRadius(6.dp.toPx())
            drawRoundRect(if (ticked) Px.Accent else Px.Card, cornerRadius = round)
            drawRoundRect(if (ticked) androidx.compose.ui.graphics.lerp(Px.Accent, Color.Black, 0.18f) else Color(0xFF8A8A8A), Offset(line / 2, line / 2), Size(size.width - line, size.height - line), round, Stroke(line))
        },
        contentAlignment = Alignment.Center,
    ) { if (ticked) PixelIcon(PxIcon.Check, 13.dp, Px.OnAccent) }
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
