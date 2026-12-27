package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/*
 * The frame every section of the app is drawn in (PR-SCREEN-5, PR-SCREEN-6): one slim bar along the top, and under it
 * the user's own things, on cards of one size.
 */

/** The space round every page, in the cards' own scale, so that a row of them still reaches both edges. */
val PagePadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 19.dp / ROUND_CARDS, vertical = 11.dp / ROUND_CARDS)

/** The bar's height, the height of everything in it, and the space between cards. */
val BarHeight = 60.dp
val ChipSize = 42.dp
/** How round a button in the bar, its tabs and a small button in a row are. */
val ChipCorner = 7.dp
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

/** The app's five sections, in the order LB and RB move through them. The first two are the status page's own. */
enum class Section(val word: String, val icon: PxIcon, val page: String) {
    EMULATORS("Emulators", PxIcon.Grid, "home"),
    RECENT("Recent", PxIcon.Pad, "home"),
    GAMES("Games", PxIcon.Server, "romm"),
    ACTIVITY("Activity", PxIcon.Clock, "history"),
    SETTINGS("Settings", PxIcon.Gear, "settings"),
}

/** Goes to a section. */
val LocalGo = staticCompositionLocalOf<(Section) -> Unit> { {} }

/**
 * The bar along the top of every section: Disko and the app's name on the left, or what he says in the
 * name's place; the five sections in the middle; what a section adds of its own on the right. On an
 * upright phone there is no room for the name beside the sections, so what he says goes under the bar.
 */
@Composable
fun TopBar(on: () -> Section, mood: Mood = LocalDisko.current.mood, say: String? = null, press: (() -> Unit)? = LocalDisko.current.press, right: @Composable () -> Unit = {}) {
    // Read here and not by the page, so moving between two sections of one page redraws the bar and not the page.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val here = on()
        val roomy = maxWidth >= 720.dp
        // The sections are in the middle of the screen, whatever stands to their sides.
        val beside = besideSections(maxWidth)
        Column {
            Box(Modifier.fillMaxWidth().height(BarHeight)) {
                Row(Modifier.align(Alignment.CenterStart), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    DiskoInBar(mood, say, press)
                    if (roomy) {
                        if (say != null) SmallSpeech(say, Modifier.widthIn(max = beside - 52.dp), press)
                        else Text("PIXELRELAY", color = Px.Ink, fontFamily = ArcadeFont, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(start = 4.dp))
                    }
                }
                Row(Modifier.align(if (roomy) Alignment.Center else Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (roomy) KeyChip("LB")
                    Sections(here, roomy)
                    if (roomy) KeyChip("RB") else right()
                }
                if (roomy) Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(7.dp)) { right() }
            }
            if (!roomy && say != null) SmallSpeech(say, Modifier.padding(bottom = 8.dp), press)
        }
    }
}

private val SectionsWidth = ChipSize * 4 + 136.dp

/** The room on either side of the sections and their LB and RB, in a bar this wide. */
fun besideSections(width: Dp): Dp = (width - SectionsWidth) / 2 - 44.dp

private val TabEdge = 7.dp

/** The five sections: icons, and the name of the one on show. */
@Composable
private fun Sections(on: Section, named: Boolean) {
    val go = LocalGo.current
    Row(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(ChipCorner)).background(Px.Panel)) {
        for (section in Section.entries) {
            val here = section == on
            val source = remember { MutableInteractionSource() }
            val focused by source.collectIsFocusedAsState()
            Row(
                Modifier.place("section:" + section.name).height(ChipSize).width(if (here && named) 136.dp else ChipSize)
                    .drawBehind {
                        if (here) drawRect(Px.Accent)
                        if (focused) drawRect(if (here) Px.Ink else Px.Focus, Offset(1.dp.toPx(), 1.dp.toPx()), Size(size.width - 3.dp.toPx(), size.height - 3.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                    }
                    .semantics { contentDescription = section.word; selected = here }
                    .clickable(interactionSource = source, indication = null, role = Role.Tab) { go(section) },
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelIcon(section.icon, 20.dp, if (here) Px.OnAccent else Px.Ink)
                if (here && named) Text(section.word, color = Px.OnAccent, fontFamily = HeadFont, fontSize = 13.sp, maxLines = 1)
            }
        }
    }
}

/** The name of a shoulder button, LB or RB, beside the sections it moves between. */
@Composable
private fun KeyChip(name: String) {
    Box(Modifier.drawBehind { drawRect(Px.PanelLow) }.padding(horizontal = 6.dp, vertical = 1.dp)) {
        Text(name, color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
    }
}

/** How Disko is on a page that says nothing of its own: what the app is doing, and where pressing him goes (PR-DISKO-3). */
class Disko(val mood: Mood, val press: () -> Unit)

val LocalDisko = androidx.compose.runtime.compositionLocalOf { Disko(Mood.HAPPY) {} }

/** Disko at the top left, the same size in the same place on every page (PR-DISKO-3). */
@Composable
private fun DiskoInBar(mood: Mood, say: String?, press: (() -> Unit)?) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        Modifier.place("disko").drawBehind { if (focused) drawRect(Px.Focus, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx())) }
            .then(if (press == null) Modifier else Modifier.semantics { contentDescription = "Disko" + (say?.let { ": $it" } ?: "") }.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = press)),
    ) { Mascot(if (mood == Mood.PLAY) Mood.HAPPY else mood, 46.dp) }
}

/** What Disko says in the bar: his bubble, in the size the bar has room for. Pressing it is pressing him. */
@Composable
fun SmallSpeech(text: String, modifier: Modifier, press: (() -> Unit)?) {
    val fill = if (Px.dark) Color(0xEBFFFFFF) else Px.Ink
    Box(
        modifier.padding(start = 8.dp).drawBehind {
            drawRect(fill)
            val t = 7.dp.toPx()
            drawRect(fill, Offset(-t, size.height / 2 - t / 2), Size(t, t))
        }.then(if (press == null) Modifier else Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = press))
            .padding(horizontal = 10.dp, vertical = 4.dp),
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

/**
 * The bar of a page opened from another (PR-SCREEN-5), of the height the sections' bar has: Disko, the way back and the
 * page's name, its tabs in the middle, its few actions on the right. What Disko has to say ([say]) stands after
 * the name, which is always there. On an upright phone that and the middle go under it, and so do actions too wide to stand
 * beside the name ([below]).
 */
@Composable
fun PageBar(
    title: String, back: () -> Unit, icon: androidx.compose.ui.graphics.ImageBitmap? = null, note: String = "", below: Boolean = false,
    say: String? = null, mood: Mood = LocalDisko.current.mood, press: () -> Unit = LocalDisko.current.press,
    right: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}, middle: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val roomy = maxWidth >= 720.dp
        val name: @Composable (Modifier) -> Unit = { modifier ->
            Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                DiskoInBar(mood, say, press)
                Chip("Back", back) { PixelIcon(PxIcon.Left, 20.dp, Px.Ink) }
                icon?.let { androidx.compose.foundation.Image(it, contentDescription = null, modifier = Modifier.size(30.dp)) }
                Text(title, color = Px.Ink, fontFamily = HeadFont, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (note.isNotEmpty()) Text(note, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, maxLines = 1)
                if (say != null && roomy) SmallSpeech(say, Modifier.weight(1f, fill = false), press)
            }
        }
        val actions: @Composable (Modifier) -> Unit = { modifier ->
            Row(modifier, horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically, content = right)
        }
        if (roomy) CompositionLocalProvider(LocalRoomy provides true) {
            androidx.compose.ui.layout.Layout({
                Box { name(Modifier) }
                Box { middle?.invoke() }
                Box { actions(Modifier) }
            }, Modifier.fillMaxWidth().height(BarHeight)) { parts, room ->
                val gap = 12.dp.roundToPx()
                val free = room.copy(minWidth = 0, minHeight = 0)
                // The actions take what they need; the middle leaves the way back and the start of a name; the name has the rest.
                val right = parts[2].measure(free)
                val center = parts[1].measure(free.copy(maxWidth = (room.maxWidth - right.width - gap * 2 - 200.dp.roundToPx()).coerceAtLeast(0)))
                val left = parts[0].measure(free.copy(maxWidth = (room.maxWidth - right.width - center.width - gap * 2).coerceAtLeast(0)))
                layout(room.maxWidth, room.maxHeight) {
                    left.place(0, (room.maxHeight - left.height) / 2)
                    center.place(middleAt(room.maxWidth, left.width, center.width, right.width, gap), (room.maxHeight - center.height) / 2)
                    right.place(room.maxWidth - right.width, (room.maxHeight - right.height) / 2)
                }
            }
        }
        else Column {
            Row(Modifier.fillMaxWidth().height(BarHeight), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                name(Modifier.weight(1f))
                if (!below) actions(Modifier)
            }
            if (say != null) SmallSpeech(say, Modifier.padding(bottom = 8.dp), press)
            if (middle != null || below) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { middle?.invoke() }
                if (below) actions(Modifier)
            }
        }
    }
}

/** Where the middle of a page's bar starts: centered on the screen, or as far aside as the name or the actions need (PR-SCREEN-5). */
fun middleAt(whole: Int, name: Int, middle: Int, right: Int, gap: Int): Int =
    ((whole - middle) / 2).coerceAtMost(whole - right - gap - middle).coerceAtLeast(name + gap)

/** The tab LB (-1) or RB (1) goes to from the one [on] show, or null at the end. */
fun tabBeside(on: Int, by: Int, count: Int): Int? = (on + by).takeIf { it in 0 until count }

/** True in a bar with room for the names of LB and RB. */
private val LocalRoomy = staticCompositionLocalOf { false }

/** One of a page's tabs: its word, its picture, and how many things are behind it. */
class Tab(val word: String, val icon: PxIcon, /** Null while it is not known (PR-SCREEN-2). */ val count: Int?)

/**
 * A page's tabs, drawn as the sections are. Without room for words ([named] false) they are the picture and the number. With [keys], LB and RB
 * move between them. From [apartFrom] on, the tabs stand apart in a group of their own, and the one shown there is drawn in the quiet gray of the
 * not-on-server mark, never in the accent: it lists, and has nothing to do (PR-GAME-3). LB and RB still step through every tab in order.
 */
@Composable
fun Tabs(tabs: List<Tab>, on: Int, named: Boolean = true, keys: Boolean = false, apartFrom: Int? = null, pick: (Int) -> Unit) {
    val labeled = keys && LocalRoomy.current
    if (keys) {
        val now by androidx.compose.runtime.rememberUpdatedState { by: Int -> tabBeside(on, by, tabs.size)?.let(pick); Unit }
        androidx.compose.runtime.DisposableEffect(Unit) {
            val mine: (Int) -> Unit = { now(it) }
            Shoulders.tabs = mine
            onDispose { if (Shoulders.tabs === mine) Shoulders.tabs = null }
        }
    }
    val quiet = MarkLook.OFF.color()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    if (labeled) KeyChip("LB")
    for ((group, apart) in tabGroups(tabs.size, apartFrom)) {
    if (apart) Box(Modifier.width(10.dp))
    Row(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(ChipCorner)).background(Px.Panel)) {
        for (at in group) {
            val tab = tabs[at]
            val here = at == on
            val source = remember { MutableInteractionSource() }
            val focused by source.collectIsFocusedAsState()
            val ink = if (here && !apart) Px.OnAccent else Px.Ink
            Row(
                Modifier.place("tab:" + tab.word).height(ChipSize)
                    .drawBehind {
                        if (here && !apart) drawRect(Px.Accent)
                        // Apart and shown: a gray panel with a light outline.
                        if (here && apart) { drawRect(quiet.copy(alpha = 0.22f)); drawRect(quiet, Offset(1.dp.toPx(), 1.dp.toPx()), Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())) }
                        if (focused) drawRect(if (here && !apart) Px.Ink else Px.Focus, Offset(1.dp.toPx(), 1.dp.toPx()), Size(size.width - 3.dp.toPx(), size.height - 3.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                    }
                    .semantics { contentDescription = tab.word; selected = here }
                    .clickable(interactionSource = source, indication = null, role = Role.Tab) { pick(at) }
                    .padding(horizontal = if (named) 14.dp else TabEdge),
                horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelIcon(tab.icon, 18.dp, if (apart) quiet else ink)
                if (named) Text(tab.word, color = ink, fontFamily = HeadFont, fontSize = 13.sp, maxLines = 1)
                if (tab.count != null) Text(tab.count.toString(), color = if (here && !apart) Px.OnAccent else Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, maxLines = 1)
            }
        }
    }
    }
    if (labeled) KeyChip("RB")
    }
}

/** The groups a page's tabs are drawn in, each with whether it stands apart: all together, or two groups split at [apartFrom]. */
fun tabGroups(count: Int, apartFrom: Int?): List<Pair<IntRange, Boolean>> =
    if (apartFrom == null || apartFrom !in 1 until count) listOf((0 until count) to false) else listOf((0 until apartFrom) to false, (apartFrom until count) to true)

/** A few words to choose one of, in a row under the bar: how a page is sorted, or what it shows (PR-SCREEN-5). */
@Composable
fun Choices(words: List<String>, on: Int, pick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        words.forEachIndexed { at, word ->
            val source = remember { MutableInteractionSource() }
            val focused by source.collectIsFocusedAsState()
            Box(
                Modifier.place("choice:$word").height(ChipSize).pixelPanel(if (at == on) Px.Accent else Px.Panel, border = if (focused) (if (at == on) Px.Ink else Px.Focus) else Px.Rim, shadow = false, borderWidth = 3.dp, corner = ChipCorner)
                    .semantics { contentDescription = word; selected = at == on }
                    .clickable(interactionSource = source, indication = null, role = Role.RadioButton) { pick(at) }.padding(horizontal = 14.dp),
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
            .padding(7.dp)
            .pixelPanel(if (ticked) Px.Accent else Color(0xCC16110D), border = if (focused) Px.Ink else Color(0x59FFFFFF), shadow = false, borderWidth = 2.dp, corner = ChipCorner),
        contentAlignment = Alignment.Center,
    ) { if (ticked) PixelIcon(PxIcon.Check, 18.dp, Px.OnAccent) }
}

/** A square button in the bar, the size of a section. [on] fills it, for something switched. */
@Composable
fun Chip(label: String, onClick: () -> Unit, dot: Boolean = false, on: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        Modifier.place("icon:$label").size(ChipSize).pixelPanel(if (on) Px.Accent else Px.Panel, border = if (focused) (if (on) Px.Ink else Px.Focus) else Px.Rim, shadow = false, borderWidth = 3.dp, corner = ChipCorner)
            // Said aloud by a screen reader: the button shows only a picture.
            .semantics { contentDescription = label }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
        if (dot) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(8.dp).drawBehind { drawCircle(Px.Need) })
    }
}

/**
 * The one card (PR-SCREEN-6): a picture filling a square, a name, and a line under it that starts with the mark (PR-SCREEN-3).
 * An emulator and a game are both this, everywhere they are shown.
 */
@Composable
fun ArtCard(
    name: String, line: String, mark: Engine.Mark?, modifier: Modifier = Modifier,
    lineColor: Color = Px.Dim, dimmed: Boolean = false, spoken: String = name, onClick: () -> Unit,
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
            .pixelPanel(if (dimmed) Px.Card.copy(alpha = 0.6f) else Px.Card, border = if (focused) Px.Focus else Px.Rim, shadow = !dimmed, borderWidth = 3.dp, drop = CardShadow)
            .semantics { contentDescription = spoken }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.padding(start = CardInset, end = CardInset, top = CardInset).fillMaxWidth().aspectRatio(1f).clipToBounds(), contentAlignment = Alignment.Center) {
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

/** For each letter there is, the page its first card is on, [each] cards to a page. */
fun letterPages(letters: List<Char>, each: Int): Map<Char, Int> =
    letters.withIndex().groupBy({ it.value }, { it.index }).mapValues { it.value.first() / each }

/**
 * [count] cards in pages of one grid (PR-SCREEN-5), swiped to left and right. Every card has the same size
 * whatever the count; a page that is not full keeps its gaps, and more than one page has a block for each under them.
 * A long list from A to Z has its [letters] there instead: pressing one goes to its page.
 */
@Composable
fun CardPages(count: Int, letters: List<Char>? = null, card: @Composable (Int) -> Unit) {
    val size = LocalCard.current
    val each = size.across * size.down
    val pages = (count + each - 1) / each
    Box(Modifier.fillMaxSize()) {
        val pager = rememberPagerState { pages }
        AtCardScale { HorizontalPager(
            pager, Modifier.fillMaxSize(), pageSpacing = CardGap, verticalAlignment = Alignment.Top,
            // The next page is kept ready, so a controller moving right off one page lands on it.
            beyondViewportPageCount = 1,
        ) { page ->
            // As tall as its rows, whatever room there is: with the keyboard up the lower rows are covered, never squeezed.
            Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true), verticalArrangement = Arrangement.spacedBy(CardGap)) {
                for (row in 0 until size.down) Row(horizontalArrangement = Arrangement.spacedBy(CardGap)) {
                    for (col in 0 until size.across) { val at = page * each + row * size.across + col; if (at < count) card(at) }
                }
            }
        } }
        if (letters != null && pages > 3) {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val at = remember(letters, each) { letterPages(letters, each) }
            // Every letter with a card on this page is lit, so the one just pressed always is.
            val here = letters.drop(pager.currentPage * each).take(each).toSet()
            Row(Modifier.align(Alignment.BottomCenter).offset(y = 9.dp).fillMaxWidth().height(24.dp)) {
                for (letter in listOf('#') + ('A'..'Z')) {
                    val page = at[letter]
                    val source = remember { MutableInteractionSource() }
                    val focused by source.collectIsFocusedAsState()
                    Box(
                        Modifier.weight(1f).height(24.dp).drawBehind { if (letter in here) drawRect(Px.Accent) else if (focused) drawRect(Px.PanelHi) }
                            .then(if (page == null) Modifier else Modifier.clickable(interactionSource = source, indication = null, role = Role.Button) { scope.launch { pager.scrollToPage(page) } }),
                        contentAlignment = Alignment.Center,
                    ) { Text(letter.toString(), color = if (letter in here) Px.OnAccent else if (page != null) Px.Ink else Px.PanelHi, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 19.sp, maxLines = 1) }
                }
            }
        }
        else if (pages > 24) Text("${pager.currentPage + 1} / $pages", color = Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, modifier = Modifier.align(Alignment.BottomCenter).offset(y = 9.dp))
        else if (pages > 1) Row(Modifier.align(Alignment.BottomCenter).offset(y = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(pages) { i -> Box(Modifier.size(width = if (i == pager.currentPage) 19.dp else 8.dp, height = 6.dp).drawBehind { drawRect(if (i == pager.currentPage) Px.Accent else Px.PanelHi) }) }
        }
    }
}

/**
 * Two things in one place, of which one is on show. Both are kept ready, so changing over draws nothing
 * anew: the one coming in slides the last little way from its own side. The other is not placed at all,
 * so it cannot be seen, touched or reached with a controller.
 */
/**
 * How what is under the bar comes in when the user moves from one of the five sections to another: the one movement for all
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

@Composable
fun Switched(on: () -> Int, modifier: Modifier = Modifier, content: @Composable BoxScope.(Int) -> Unit) {
    val slide = remember { Slide(on()) }
    LaunchedEffect(Unit) { androidx.compose.runtime.snapshotFlow { on() }.drop(1).collectLatest { slide.to(it) } }
    Box(modifier) {
        // The tab that waits is parked beside the screen in a layer of its own and keeps its cards, as a waiting section does
        // (Sections.Kept); the controller does not enter it there.
        for (i in 0..1) Box(Modifier.fillMaxSize().layout { what, room ->
            val placed = what.measure(room)
            layout(placed.width, placed.height) {
                val here = i == on()
                placed.placeWithLayer(if (here) 0 else placed.width * 3, 0) {
                    if (here) { val t = slide.at(i); alpha = Slide.alpha(t); translationX = Slide.aside(t, 40.dp.toPx()) * (if (i == 0) -1 else 1) }
                }
            }
        }.focusProperties { if (i != on()) onEnter = { cancelFocusChange() } }.focusGroup()) { content(i) }
    }
}
