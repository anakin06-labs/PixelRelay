package io.github.anakin06labs.pixelrelay.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop

/*
 * The frame every section of the app is drawn in (R100, R107): one slim bar along the top, and under it
 * the user's own things, on cards of one size.
 */

/** The space round every page. */
val PagePadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 19.dp, vertical = 11.dp)

/** The bar's height, the height of everything in it, and the space between cards. */
val BarHeight = 60.dp
val ChipSize = 42.dp
val CardGap = 10.dp

/** What a card has beside its picture: the space round it, the two lines under it, and its shadow. */
private val CardInset = 7.dp
private val CardLabel = 43.dp
private val CardShadow = 4.dp

/** A card's size, and how many go across and down a page. */
data class CardSize(val across: Int, val down: Int, val width: Dp, val height: Dp)

/** The size every card has on a screen with this much room under the bar: the largest of which three rows fit (R107). */
fun cardSize(width: Dp, height: Dp): CardSize {
    fun at(across: Int): CardSize {
        val wide = (width - CardGap * (across - 1)) / across - 0.5.dp // so that rounding never leaves the last one short
        val high = wide - CardShadow - CardInset * 2 + CardInset + CardLabel + CardShadow
        return CardSize(across, ((height + CardGap) / (high + CardGap)).toInt().coerceAtLeast(1), wide, high)
    }
    return (2..16).map(::at).firstOrNull { it.down >= 3 } ?: at(16)
}

/** The size of a card on this screen, worked out once for every page. */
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
fun TopBar(on: () -> Section, mood: Mood = Mood.HAPPY, say: String? = null, press: (() -> Unit)? = null, right: @Composable () -> Unit = {}) {
    // Read here and not by the page, so moving between two sections of one page redraws the bar and not the page.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val here = on()
        val roomy = maxWidth >= 720.dp
        // The sections are in the middle of the screen, whatever stands to their sides.
        val beside = (maxWidth - SectionsWidth) / 2 - 44.dp
        Column {
            Box(Modifier.fillMaxWidth().height(BarHeight)) {
                Row(Modifier.align(Alignment.CenterStart), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val source = remember { MutableInteractionSource() }
                    val focused by source.collectIsFocusedAsState()
                    Box(
                        Modifier.drawBehind { if (focused) drawRect(Px.Focus, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx())) }
                            .then(if (press == null) Modifier else Modifier.semantics { contentDescription = "Disko" + (say?.let { ": $it" } ?: "") }.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = press)),
                    ) { Mascot(if (mood == Mood.PLAY) Mood.HAPPY else mood, 46.dp) }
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

/** The five sections: icons, and the name of the one on show. */
@Composable
private fun Sections(on: Section, named: Boolean) {
    val go = LocalGo.current
    Row(Modifier.drawBehind { drawRect(Px.Panel) }) {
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

/** What Disko says in the bar: his bubble, in the size the bar has room for. Pressing it is pressing him. */
@Composable
private fun SmallSpeech(text: String, modifier: Modifier, press: (() -> Unit)?) {
    val fill = if (Px.dark) Color(0xEBFFFFFF) else Px.Ink
    Box(
        modifier.padding(start = 8.dp).drawBehind {
            drawRect(fill)
            val t = 7.dp.toPx()
            drawRect(fill, Offset(-t, size.height / 2 - t / 2), Size(t, t))
        }.then(if (press == null) Modifier else Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = press))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) { Text(text, color = if (Px.dark) Color(0xFF111111) else Color.White, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis) }
}

/** A square button in the bar, the size of a section. */
@Composable
fun Chip(label: String, onClick: () -> Unit, dot: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        Modifier.place("icon:$label").size(ChipSize).pixelPanel(Px.Panel, border = if (focused) Px.Focus else Px.Rim, shadow = false, borderWidth = 3.dp)
            // Said aloud by a screen reader: the button shows only a picture.
            .semantics { contentDescription = label }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
        if (dot) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(8.dp).drawBehind { drawRect(Px.Need) })
    }
}

/** The one cloud (R71), cell by cell: # the cloud, o the shape in it. */
enum class Cloud(vararg val rows: String) {
    ARROW("....###....", "..#######..", ".####o####.", "####ooo####", "###ooooo###", "#####o#####", ".####o####."),
    CHECK("....###....", "..#######..", ".#######o#.", "#######o###", "##o###o####", "###o#o#####", ".###o#####."),
    NEEDS("....###....", "..###o###..", ".####o####.", "#####o#####", "#####o#####", "###########", ".####o####."),
    /** Sync is paused, or the server is away. */
    AWAY("....###....", "..#######..", ".#########.", "###########", "##ooooooo##", "###########", ".#########."),
}

/** The cloud, [width] across. While [moving], the arrow in it climbs. */
@Composable
fun CloudMark(cloud: Cloud, width: Dp, color: Color, inner: Color, modifier: Modifier = Modifier, moving: Boolean = false) {
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(moving) { step = 0; while (moving) { delay(260); step = (step + 1) % 3 } }
    Canvas(modifier.size(width, width * 7 / 11)) {
        val cell = size.width / 11f
        fun dot(x: Int, y: Int, c: Color) = drawRect(c, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
        val up = if (moving) 1 - step else 0
        cloud.rows.forEachIndexed { y, row -> row.forEachIndexed { x, c -> if (c != '.') dot(x, y, color) } }
        cloud.rows.forEachIndexed { y, row -> row.forEachIndexed { x, c -> if (c == 'o' && y + up in 1..6) dot(x, y + up, inner) } }
    }
}

/**
 * The one card (R107): a picture filling a square, a name, a line under it, and the cloud in the
 * picture's corner. An emulator and a game are both this, everywhere they are shown.
 */
@Composable
fun ArtCard(
    name: String, line: String, mark: Engine.Mark?, modifier: Modifier = Modifier,
    lineColour: Color = Px.Dim, dimmed: Boolean = false, spoken: String = name, onClick: () -> Unit,
    /** Something else for the picture's corners, such as a tick box. */
    corners: @Composable BoxScope.() -> Unit = {},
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
            if (mark != null) Box(Modifier.align(Alignment.TopEnd)) { MarkBadge(mark) }
            corners()
        }
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 6.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(name, color = if (dimmed) Px.Dim else Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            if (line.isNotEmpty()) Text(line, color = lineColour, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

/**
 * [count] cards in pages of one grid (R100), swiped to left and right. Every card has the same size
 * whatever the count; a page that is not full keeps its gaps, and more than one page has a block for each under them.
 */
@Composable
fun CardPages(count: Int, card: @Composable (Int) -> Unit) {
    val size = LocalCard.current
    val each = size.across * size.down
    val pages = (count + each - 1) / each
    Box(Modifier.fillMaxSize()) {
        val pager = rememberPagerState { pages }
        HorizontalPager(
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
        }
        if (pages > 1) Row(Modifier.align(Alignment.BottomCenter).offset(y = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(pages) { i -> Box(Modifier.size(width = if (i == pager.currentPage) 19.dp else 8.dp, height = 6.dp).drawBehind { drawRect(if (i == pager.currentPage) Px.Accent else Px.PanelHi) }) }
        }
    }
}

/**
 * Two things in one place, of which one is on show. Both are kept ready, so changing over draws nothing
 * anew: the one coming in slides the last little way from its own side. The other is not placed at all,
 * so it cannot be seen, touched or reached with a controller.
 */
@Composable
fun Switched(on: () -> Int, modifier: Modifier = Modifier, content: @Composable BoxScope.(Int) -> Unit) {
    val slide = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { on() }.drop(1).collectLatest { slide.snapTo(0f); slide.animateTo(1f, tween(180, easing = FastOutSlowInEasing)) }
    }
    Box(modifier) {
        for (i in 0..1) Box(Modifier.fillMaxSize().layout { what, room ->
            val placed = what.measure(room)
            layout(placed.width, placed.height) {
                if (i == on()) placed.placeWithLayer(0, 0) {
                    alpha = 0.25f + 0.75f * slide.value
                    translationX = (1f - slide.value) * 40.dp.toPx() * (if (i == 0) -1 else 1)
                }
            }
        }) { content(i) }
    }
}
