package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * The app's palette. Two themes, dark and light, and one accent color the user picks; everything on
 * screen uses these (PR-SCREEN-6). The dark theme is a warm near-black with a warm glow behind it; its cards are
 * flat and rounded, with a thin border and room between them.
 */
object Px {
    /** Dark or light. Read by everything drawn, so changing it redraws the app. */
    var dark by mutableStateOf(true)
    /** The accent the user chose. */
    var picked by mutableStateOf(Color(0xFFFF7A00))
    /** The color that glows behind the glass on the left: taken from the cover of the game last played. */
    var glow by mutableStateOf<Color?>(null)

    val Bg get() = if (dark) Color(0xFF131211) else Color(0xFFF3F2EE)
    /** The card everything stands on: an emulator, a game, a row, a piece of the bar. */
    val Card get() = if (dark) Color(0xFF24211F) else Color(0xFFFFFFFF)
    val Panel get() = Card
    /** A little stronger than a card: the track of a bar, the row whose details are shown. */
    val PanelHi get() = if (dark) Color(0xFF3A3632) else Color(0xFFE6E4DE)
    /** A little quieter than a card: what is below the cards round it. */
    val PanelLow get() = if (dark) Color(0xFF1C1A18) else Color(0xFFECE9E2)
    /** The opposite of [Ink]: what is written on something filled with Ink. */
    val Edge get() = if (dark) Color(0xFF131211) else Color(0xFFFFFFFF)
    val Ink get() = if (dark) Color(0xFFF3EFEA) else Color(0xFF1A1A1A)
    /** What stands under a name. */
    val Dim get() = if (dark) Color(0xFFB8B1A8) else Color(0xFF5E5E5E)
    /** The quietest words: the label of a line, the second line of a row, a letter of the index. */
    val Quiet get() = if (dark) Color(0xFF9A9289) else Color(0xFF757575)
    /** The thin border of a card, a row or a pill at rest (PR-SCREEN-6). What the controller is on carries the highlight instead. */
    val Rim get() = if (dark) Color(0x14FFFFFF) else Color(0x14000000)
    /** The border of a plain button, which says that it can be pressed. */
    val Border get() = if (dark) Color(0x3DFFFFFF) else Color(0x33000000)
    /** The accent as it is drawn. White cannot be seen on the light theme, so there it is drawn as ink. */
    val Accent get() = if (!dark && minOf(picked.red, picked.green, picked.blue) > 0.9f) Color(0xFF1A1A1A) else picked
    /** What is written on something filled with the accent. */
    val OnAccent get() = Accent.let { if (0.299f * it.red + 0.587f * it.green + 0.114f * it.blue > 0.62f) Color(0xFF1A1A1A) else Color(0xFFFFFFFF) }

    /**
     * "This wants you". It is never the accent: the accent is decoration and the user may pick any color
     * for it, so the one mark that must not be missed has a color of its own.
     */
    val Need get() = MarkLook.NEEDS.color()
    /** Disko's own sign that he wants the user, in the app and outside it. */
    val NeedFill = Color(0xFFFF8C1A)
    /** A soft warning: nothing is wrong and nothing is urgent, but it is not as it should be. */
    val AccentSoft get() = if (dark) Color(0xFFE9D08A) else Color(0xFF8A6A1E)

    /** The outline of whatever a gamepad or keyboard is on. One color everywhere, so the eye learns one thing to look for. */
    val Focus get() = Accent
    /** Errors only. */
    val Bad = Color(0xFFFF4D2E)

    /** The accents offered in Settings. */
    val Accents = listOf(0xFFFF7A00, 0xFFFF4D6D, 0xFFFFD23F, 0xFF3DDC97, 0xFF2EC4FF, 0xFF7B8CFF, 0xFFC77DFF, 0xFFFFFFFF).map { Color(it) }
}

/*
 * The one bundled typeface, under the SIL Open Font License; its license text ships in assets/licenses.
 */

/** The pixel typeface of the app's name. All other text is in [AppFont], the handheld's own. */
val HeadFont: FontFamily = FontFamily(Font(R.font.silkscreen_bold, FontWeight.Bold))

/** For addresses, folder paths and codes. */
val TechText = TextStyle(fontFamily = AppFont, fontSize = 12.5.sp, lineHeight = 16.sp)

/** Material's colors, for the few stock parts the app uses, following the theme. */
@Composable
fun pixelColors() = if (Px.dark) darkColorScheme(primary = Px.Accent, onPrimary = Px.OnAccent, background = Px.Bg, surface = Px.Bg, surfaceVariant = Px.Panel, onSurface = Px.Ink, onSurfaceVariant = Px.Dim, outline = Px.Dim, error = Px.Bad)
else androidx.compose.material3.lightColorScheme(primary = Px.Accent, onPrimary = Px.OnAccent, background = Px.Bg, surface = Px.Bg, surfaceVariant = Px.Panel, onSurface = Px.Ink, onSurfaceVariant = Px.Dim, outline = Px.Dim, error = Px.Bad)

private fun head(size: Double) = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.3).sp)
private fun body(size: Double) = TextStyle(fontFamily = AppFont, fontSize = size.sp, lineHeight = (size * 1.3).sp)

/** The sizes of [Look], for the few stock parts of Material the app uses. */
val PixelType = Typography(
    displaySmall = head(18.0),
    headlineMedium = head(18.0),
    headlineSmall = head(18.0),
    titleLarge = head(18.0),
    titleMedium = head(14.5),
    labelLarge = head(12.5),
    bodyLarge = body(14.5),
    bodyMedium = body(12.5),
    bodySmall = body(12.0),
)

/**
 * The height a page has without the keyboard: the most it has had at this width. The keyboard leaves less
 * room, and no size is taken from that.
 */
@Composable
fun wholeHeight(width: Dp, height: Dp): Dp {
    val most = remember(width) { floatArrayOf(0f) }
    most[0] = maxOf(most[0], height.value)
    return Dp(most[0])
}

/** Whether the screen is nearly square: a bar has less room between its pieces and round their words there, and the same words and pictures. */
val LocalTight = androidx.compose.runtime.staticCompositionLocalOf { false }

/** The page every size in the app is given for: this tall lying down, this wide standing up. */
private const val TALL = 410f
private const val WIDE = 267f

/**
 * The one scale (PR-SCREEN-6): lays every page out for the space it has. Pages are drawn for a page 410 dp tall and
 * lying down, less than a handheld has, so that everything is large enough to be read at arm's length; every screen shows
 * the same page larger or smaller, as a whole and once. Nothing on a page is ever scaled by itself. [content] is told which layout to use.
 */
@Composable
fun FitToScreen(content: @Composable (wide: Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = wholeHeight(maxWidth, maxHeight)
        val wide = maxWidth >= 560.dp && maxWidth > height
        val scale = if (wide) (height.value / TALL).coerceIn(0.88f, 1.27f) else (maxWidth.value / WIDE).coerceIn(1.05f, 1.5f)
        val density = LocalDensity.current
        // Text the player has made larger in Android grows here too, as far as the fixed places have room for it.
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale.coerceAtMost(1.1f)), LocalTight provides (wide && maxWidth.value / scale < 600f)) { content(wide) }
    }
}

/** How round things are (PR-SCREEN-6): a card more than a button, a pill fully. One size of each on every page. */
val CardCorner = 16.dp
/** A pill is as round as it is tall. */
val PillCorner = 999.dp
/** The thin border everything has at rest, and the widest border a panel may have. */
val Hairline = 1.dp
val HighlightWidth = 2.dp

/**
 * A panel in the app's look (PR-SCREEN-6): a flat fill with round corners, a thin border, and in the light theme a soft
 * [shadow]. At rest the border is the hairline; any other border (a mark's color, the accent of something switched on) is
 * the highlight's width. A card's corner unless another is asked for; something tiny is a pill.
 */
fun Modifier.pixelPanel(fill: Color, border: Color = Px.Rim, shadow: Boolean = true, borderWidth: Dp = 3.dp, corner: Dp = CardCorner): Modifier =
    drawBehind {
        val r = minOf(corner.toPx(), size.minDimension / 2)
        if (shadow && fill.alpha > 0.9f) softShadow(r)
        if (fill.alpha > 0f) drawRoundRect(fill, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
        val b = if (borderWidth <= 0.dp) 0f else if (border == Px.Rim || border == Px.Border) Hairline.toPx() else minOf(borderWidth, HighlightWidth).toPx()
        // A border that cannot be seen is not drawn: nothing of it shows at an edge (PR-SCREEN-6).
        if (b > 0f && border.alpha > 0f) drawRoundRect(border, topLeft = Offset(b / 2, b / 2), size = Size(size.width - b, size.height - b), cornerRadius = androidx.compose.ui.geometry.CornerRadius((r - b / 2).coerceAtLeast(0f)), style = Stroke(b))
    }

/**
 * Text a controller can move onto. A page scrolls to where the controller is, so words below the last
 * button are never seen unless they are a place it can land on.
 */
@Composable
fun Modifier.reachable(): Modifier {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    return highlight(focused, ChipCorner).then(Modifier.focusable(interactionSource = source))
}

/** Where a controller was on a page: kept while another page is open on top, and gone back to once. */
class Place(val last: androidx.compose.runtime.MutableState<String?>) {
    var owed: String? = last.value
    /** The thing the page asks the controller to stand on now: its first card as it opens, so the highlight is always on something (PR-SCREEN-7). */
    var ask by mutableStateOf<String?>(null)
    /** The page's first thing: where the highlight goes when it has no other place. */
    var first: String? = null
}

/**
 * The highlight always has a place on the page (PR-SCREEN-7.1). When what it stood on is gone (a letter of another tab, a
 * game that was deleted), it goes to where it stood last if that is there, else to the page's first thing. Nothing is done
 * while the screen is used by touch, which shows no highlight, or while a name is typed.
 */
@Composable
fun KeepHighlight(place: Place) {
    val highlight = LocalHighlight.current ?: return
    val shown = LocalShown.current
    val view = androidx.compose.ui.platform.LocalView.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    // Not the place itself: the page is not made anew each time the highlight moves.
    val lost by remember(highlight) { androidx.compose.runtime.derivedStateOf { highlight.at == null } }
    val input = androidx.compose.ui.platform.LocalInputModeManager.current
    val touched = input.inputMode == androidx.compose.ui.input.InputMode.Touch
    // A warning over the page takes the highlight; as it closes, the highlight is where it was before.
    val warned = Warnings.up != null
    val before = remember(place) { arrayOfNulls<String>(1) }
    LaunchedEffect(place, warned) {
        if (warned) before[0] = place.last.value
        else before[0]?.let { was -> before[0] = null; if (shown) { delay(50); place.ask = was } }
    }
    LaunchedEffect(place, shown, lost, touched, warned) {
        if (!shown || !lost || touched || warned) return@LaunchedEffect
        // Between two things it is on none for a frame or two, and a page that opens asks for its own first.
        delay(150)
        for (n in 1..20) for (to in listOf(place.last.value, place.first)) {
            if (view.findFocus() is android.widget.EditText) return@LaunchedEffect
            if (to != null) { place.ask = to; delay(100); if (place.ask == to) place.ask = null }
            // Asked anew: a page whose contents came in this moment has put the highlight on its first thing, and it would go one further.
            else if (n > 3 && place.last.value == null && place.first == null && place.ask == null) { runCatching { focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }; delay(100) }
            else if (n > 3) delay(100)
        }
    }
}

val LocalPlace = androidx.compose.runtime.staticCompositionLocalOf<Place?> { null }

/** Whether the page is the one on the screen: a section kept ready beside the one shown is not (PR-SCREEN-5). */
val LocalShown = androidx.compose.runtime.compositionLocalOf { true }

/** How many times the page has been come to: what a page does as it is opened, it does at each of these. */
val LocalVisit = androidx.compose.runtime.compositionLocalOf { 0 }

/** Something on a page that leads to another page. Coming back, the controller stands on it again. Touch is unaffected. */
@Composable
fun Modifier.place(id: String): Modifier {
    val place = LocalPlace.current ?: return this
    val requester = remember { FocusRequester() }
    val visit = LocalVisit.current
    LaunchedEffect(id, visit) {
        // After the page's own note of where it stood, which is made in the same frame.
        if (visit > 1) androidx.compose.runtime.withFrameNanos { }
        if (place.owed == id) {
            androidx.compose.runtime.withFrameNanos { }
            place.owed = null
            runCatching { requester.requestFocus() }
        }
    }
    val asked = place.ask == id
    LaunchedEffect(asked) {
        // Another thing may have been asked for meanwhile: that one still gets its turn.
        if (asked) { androidx.compose.runtime.withFrameNanos { }; if (place.ask == id) place.ask = null; runCatching { requester.requestFocus() } }
    }
    return focusRequester(requester).onFocusChanged { if (it.hasFocus) { place.last.value = id; place.owed = null } }
}

/**
 * A button (PR-SCREEN-6): rounded, flat, at most two words. The main one is filled with the accent; a plain one has the
 * thin border. With [key], the controller's button that presses it from anywhere is shown on it (PR-SCREEN-7).
 */
@Composable
fun PixelButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = true,
    icon: PxIcon? = null,
    iconAfter: Boolean = false,
    /** Takes gamepad focus when it appears, so the page's main action is one press away. Touch is unaffected. */
    autoFocus: Any? = null,
    /** A little shorter, for a button that sits inside a row of a list. */
    compact: Boolean = false,
    /** Smaller still, for a button in a game's details, which has the same size in every one of them. */
    small: Boolean = false,
    /** The controller's button that presses it, shown on it. */
    key: PadKey? = null,
) {
    val source = remember { MutableInteractionSource() }
    val requester = remember { FocusRequester() }
    if (autoFocus != null) LaunchedEffect(autoFocus, enabled) { if (enabled) runCatching { requester.requestFocus() } }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val fill = when {
        !enabled -> Px.PanelLow
        primary -> Px.Accent
        else -> Px.Card
    }
    val ink = when {
        !enabled -> Px.Dim.copy(alpha = 0.5f)
        primary -> Px.OnAccent
        else -> Px.Ink
    }
    val shift = if (pressed) 1.dp else 0.dp
    Row(
        modifier
            .offset(shift, shift)
            .highlight(focused, ChipCorner, onAccent = fill == Px.Accent)
            .pixelPanel(
                fill,
                border = if (fill == Px.Accent) Color.Transparent else if (enabled) Px.Border else Px.Rim,
                shadow = false,
                borderWidth = 2.5.dp,
                corner = ChipCorner,
            )
            .focusRequester(requester)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minWidth = 50.dp, minHeight = if (small) Look.SmallButton else if (compact) 30.dp else 34.dp)
            .padding(horizontal = if (compact) 14.dp else 16.dp, vertical = if (small) 2.dp else 5.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (key != null) KeyCap(key, onAccent = fill == Px.Accent)
        if (icon != null && !iconAfter) PixelIcon(icon, 14.dp, ink)
        Text(text, color = ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = Look.Body, lineHeight = Look.Body * 1.3f, maxLines = 1, softWrap = false)
        if (icon != null && iconAfter) PixelIcon(icon, 14.dp, ink)
    }
}

@Composable
fun PixelCard(modifier: Modifier = Modifier, fill: Color = Px.Panel, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.pixelPanel(fill).padding(horizontal = 10.5.dp, vertical = 7.5.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

/**
 * A one-line text box that a gamepad can pass over. It rests as a button showing its text; pressing it
 * opens the keyboard, and Done, Up or Down closes it again. A plain text box would open the keyboard the
 * moment focus touched it and hold the gamepad there.
 */
@Composable
fun PixelField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, address: Boolean = false, onDone: () -> Unit = {}) {
    val focus = LocalFocusManager.current
    var editing by remember { mutableStateOf(false) }
    if (!editing) {
        val source = remember { MutableInteractionSource() }
        val focused by source.collectIsFocusedAsState()
        Row(
            modifier
                .highlight(focused, ChipCorner).pixelPanel(Px.Panel, shadow = false, corner = ChipCorner)
                .clickable(interactionSource = source, indication = null, role = Role.Button) { editing = true }
                .defaultMinSize(minHeight = 34.5.dp).padding(horizontal = 10.5.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(7.5.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(value.ifBlank { hint }, style = TechText, color = if (value.isBlank()) Px.Dim else Px.Ink, modifier = Modifier.weight(1f), maxLines = 1)
            Text("EDIT", color = Px.Dim, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        }
        return
    }
    // Typing happens in Android's own box; it closes when Done is pressed or the box is left.
    var had by remember { mutableStateOf(false) }
    Row(
        modifier.pixelPanel(Px.Panel, border = Px.Focus, shadow = false, corner = ChipCorner)
            .defaultMinSize(minHeight = 34.5.dp).padding(horizontal = 10.5.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NativeTextBox(
            value, onChange, hint, Modifier.weight(1f), address = address, focusNow = true,
            onFocus = { has -> if (has) had = true else if (had) editing = false },
        ) { focus.clearFocus(); editing = false; onDone() }
    }
}

/** An on/off switch in the same blocky style. Works with a gamepad: it takes focus and toggles on press. */
@Composable
fun PixelSwitch(on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, onLabel: String = "ON", offLabel: String = "OFF") {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        modifier
            .highlight(focused, PillCorner).pixelPanel(if (on) Px.Ink else Px.PanelHi, shadow = false, corner = PillCorner)
            .clickable(interactionSource = source, indication = null, role = Role.Switch) { onChange(!on) }
            .defaultMinSize(minHeight = 34.5.dp)
            .padding(horizontal = 6.dp, vertical = 4.5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (on) Text(onLabel, color = Px.Edge, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(start = 3.dp))
        Box(Modifier.size(16.5.dp).pixelPanel(if (on) Px.Edge else Px.Dim, shadow = false, borderWidth = 0.dp, corner = PillCorner))
        if (!on) Text(offLabel, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(end = 3.dp))
    }
}

private val LOGO = listOf(
    "XXXXXXXXX.",
    "XOGGGGGOXX",
    "XOGGGXGOOX",
    "XOGGGGGOOX",
    "XOOOOOOOOX",
    "XOWWWWWWOX",
    "XOWDDDDWOX",
    "XOWWWWWWOX",
    "XOWDDDWWOX",
    "XXXXXXXXXX",
)

/** The app's mark, an orange save disk drawn on a 10 by 10 grid. */
@Composable
fun PixelLogo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val cell = this.size.width / LOGO.size
        LOGO.forEachIndexed { y, row ->
            row.forEachIndexed { x, c ->
                val color = when (c) {
                    'X' -> Color.Black
                    'O' -> Px.Accent
                    'G' -> Color(0xFFB0B0B0)
                    'W' -> Color.White
                    'D' -> Color(0xFF6A6A6A)
                    else -> null
                }
                if (color != null) drawRect(color, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}


/** "2 min ago", "3 h ago", "yesterday": how long since something happened, in as few words as possible. */
fun ago(millis: Long, now: Long = System.currentTimeMillis()): String {
    val seconds = (now - millis) / 1000
    return when {
        millis <= 0 -> "never"
        seconds < 60 -> "just now"
        seconds < 3600 -> "${seconds / 60} min ago"
        seconds < 86_400 -> "${seconds / 3600} h ago"
        seconds < 172_800 -> "yesterday"
        else -> "${seconds / 86_400} days ago"
    }
}

/** A section heading: pixel capitals with a rule running to the edge, so it can never be read as content. */
@Composable
fun Heading(text: String, count: String? = null, modifier: Modifier = Modifier.fillMaxWidth()) {
    Row(modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        if (count != null) Text(count, color = Px.Dim, fontFamily = AppFont, fontSize = 11.5.sp)
        Box(Modifier.weight(1f).height(2.dp).pixelPanel(Px.PanelHi, border = Px.PanelHi, shadow = false, borderWidth = 0.dp))
    }
}


/**
 * How loudly a mark speaks. [NEEDS] is the yellow mark and always means "this wants you now". [SOFT] is a
 * pale one for a soft warning: nothing is wrong and nothing is urgent, but it is not as it should be.
 */
enum class Tone { FINE, NEEDS, SOFT, QUIET }


/** What the app's little disk is up to. */
enum class Mood {
    HAPPY, WORKING, ALERT, ASLEEP,

    /** Trotting with a parcel overhead: a game or a save is being moved. */
    CARRY,

    /** A short cheer: something the user asked for has just been done. */
    DONE,

    /** Sitting down with a controller, looking at its television: nothing to do, so it plays. */
    PLAY,
}

/** The mascot's body, cell by cell: X outline, O orange, G the gray shutter, W the white label. */
val DISK = listOf(
    "XXXXXXXXX.",
    "XOGGGGGOXX",
    "XOGGGXGOOX",
    "XOGGGGGOOX",
    "XOOOOOOOOX",
    "XOWWWWWWOX",
    "XOWWWWWWOX",
    "XOWWWWWWOX",
    "XOWWWWWWOX",
    "XXXXXXXXXX",
)

/** Disko standing still, as a picture of himself among others: nothing on him moves. */
@Composable
internal fun StillDisko(size: Dp, modifier: Modifier = Modifier) = Canvas(modifier.size(width = size, height = size)) {
    val cell = this.size.width / 11f
    fun dot(x: Int, y: Int, color: Color) = drawRect(color, Offset((x + 0.5f) * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
    DISK.forEachIndexed { y, row -> row.forEachIndexed { x, c -> when (c) { 'X' -> Color.Black; 'O' -> Px.Accent; 'G' -> Color(0xFFB0B0B0); 'W' -> Color.White; else -> null }?.let { dot(x, y, it) } } }
    val dark = Color(0xFF2A2A2A)
    for ((x, y) in listOf(3 to 5, 7 to 5, 3 to 6, 7 to 6, 4 to 8, 5 to 8, 6 to 8)) dot(x, y, dark)
    for (x in listOf(2, 3, 6, 7)) dot(x, 10, Color(0xFF8E8E96))
}

/**
 * The app's mark come to life: the save disk with a face and feet. It blinks when all is well,
 * trots with a parcel of arrows when it is syncing or moving games, hops under a yellow "!" when
 * something wants the user, and dozes when sync is paused or the server is out of reach. It is the
 * status badge; the word beside it says the same thing for anyone who does not read faces.
 */
@Composable
fun Mascot(mood: Mood, size: Dp, modifier: Modifier = Modifier) {
    var tick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val moving = mood == Mood.WORKING || mood == Mood.CARRY
    LaunchedEffect(mood) { while (true) { kotlinx.coroutines.delay(if (moving) 160 else if (mood == Mood.DONE) 200 else 320); tick++ } }
    // It is taller than it is wide, and takes the room it is drawn in: nothing of it hangs outside.
    Canvas(modifier.size(width = size, height = size * 14 / 12)) {
        // 12 cells wide, 14 tall: two rows of sky for a mark, ten of disk, two of feet.
        val cell = this.size.width / 12f
        fun dot(x: Int, y: Int, color: Color) = drawRect(color, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
        val hop = when (mood) { Mood.WORKING, Mood.CARRY -> tick % 2; Mood.ALERT -> if (tick % 4 < 2) 0 else 1; Mood.DONE -> if (tick % 4 < 2) 1 else 0; else -> 0 }
        // Sitting, it is one row lower and its feet stick out in front.
        val top = if (mood == Mood.PLAY) 3 else 2 + hop
        DISK.forEachIndexed { y, row ->
            row.forEachIndexed { x, c ->
                // The outline, shutter and label are its own and never change; its body takes the accent.
                val color = when (c) { 'X' -> Color.Black; 'O' -> Px.Accent; 'G' -> Color(0xFFB0B0B0); 'W' -> Color.White; else -> null }
                if (color != null) dot(x + 1, y + top, color)
            }
        }
        // The face, on the label.
        val dark = Color(0xFF2A2A2A)
        val blink = (mood == Mood.HAPPY || mood == Mood.PLAY) && tick % 12 == 0
        when {
            mood == Mood.ASLEEP || blink -> { dot(4, top + 6, dark); dot(5, top + 6, dark); dot(7, top + 6, dark); dot(8, top + 6, dark) }
            mood == Mood.ALERT -> { dot(4, top + 5, dark); dot(4, top + 6, dark); dot(8, top + 5, dark); dot(8, top + 6, dark) }
            // Eyes turned toward the screen.
            mood == Mood.PLAY -> { dot(5, top + 6, dark); dot(8, top + 6, dark) }
            else -> { dot(4, top + 6, dark); dot(8, top + 6, dark) }
        }
        when (mood) {
            Mood.HAPPY, Mood.DONE -> { dot(5, top + 8, dark); dot(6, top + 8, dark); dot(7, top + 8, dark); dot(4, top + 7, dark); dot(8, top + 7, dark) }
            Mood.WORKING, Mood.CARRY -> { dot(6, top + 8, dark); dot(7, top + 8, dark) }
            Mood.ALERT -> { dot(5, top + 8, dark); dot(6, top + 8, dark); dot(7, top + 8, dark); dot(5, top + 7, dark); dot(7, top + 7, dark) }
            Mood.ASLEEP -> dot(6, top + 8, dark)
            // A small mouth, set in concentration; now and then a grin.
            Mood.PLAY -> if (tick % 9 < 2) { dot(6, top + 8, dark); dot(7, top + 8, dark); dot(8, top + 7, dark) } else dot(7, top + 8, dark)
        }
        // Feet: still, or stepping.
        val feet = if (moving && tick % 2 == 0) listOf(2, 3, 8, 9) else if (moving) listOf(4, 5, 6, 7) else if (mood == Mood.DONE && hop == 0) listOf(2, 3, 8, 9) else listOf(3, 4, 7, 8)
        val gray = Color(0xFF8E8E96)
        if (mood == Mood.PLAY) for (x in 8..11) dot(x, 13, gray)
        else if (hop == 0 || moving) for (x in feet) dot(x, 12, gray)
        // The sky: an orange "!" that flashes, a drifting "z", or arrows passing by.
        when (mood) {
            // The mark that wants the user is yellow here as everywhere, whatever the accent is.
            Mood.ALERT -> if (tick % 4 < 3) { dot(11, 0, Px.NeedFill); dot(11, 1, Px.NeedFill); dot(11, 2, Px.NeedFill); dot(11, 4, Px.NeedFill) }
            Mood.ASLEEP -> { val drift = (tick / 2) % 3; dot(9 + drift, 1 - minOf(drift, 1), Px.Dim); dot(10 + drift.coerceAtMost(1), 0, Px.Dim) }
            Mood.WORKING -> { val x = 11 - tick % 4; dot(x, 0, Px.Ink); dot(x.coerceAtMost(10) + 1, 0, Px.Ink); dot(x, 1, Px.Dim) }
            // A parcel held overhead, riding each step.
            Mood.CARRY -> { for (x in 4..7) { dot(x, hop, Px.Ink); dot(x, hop + 1, Px.Ink) }; dot(5, hop, Px.Dim); dot(6, hop + 1, Px.Dim) }
            // Sparkles either side, taking turns.
            Mood.DONE -> if (tick % 2 == 0) { dot(0, 4, Px.Ink); dot(11, 1, Px.Ink); dot(3, 0, Px.Ink) } else { dot(0, 1, Px.Ink); dot(11, 5, Px.Ink); dot(8, 0, Px.Ink) }
            Mood.HAPPY, Mood.PLAY -> Unit
        }
    }
}


/** What each screen was showing, kept for as long as the app is open, so coming Back lands where the user left. */
private val stickyValues = androidx.compose.runtime.mutableStateMapOf<String, String>()

/** A choice on a screen that survives leaving the screen and coming back: a tab, a filter, a selected line. */
class Sticky(private val key: String, private val default: String) {
    var value: String
        get() = stickyValues[key] ?: default
        set(new) { stickyValues[key] = new }
}

fun sticky(key: String, default: String) = Sticky(key, default)


/**
 * Android's own text box, told never to hand the typing over to a full-screen keyboard. A handheld is
 * held sideways, where the keyboard would otherwise cover the page with its own copy of the text: the
 * page could not be seen while typing, and that copy did not keep up with deleting.
 */
@Composable
fun NativeTextBox(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier,
    address: Boolean = false, search: Boolean = false, focusNow: Boolean = false,
    onFocus: (Boolean) -> Unit = {}, holder: (android.widget.EditText) -> Unit = {},
    /** B, or Android's Back, while the field is typed in. Null leaves it to Android, which puts its keyboard away. */
    onBack: (() -> Unit)? = null, onAction: () -> Unit = {},
) {
    val change = androidx.compose.runtime.rememberUpdatedState(onChange)
    val action = androidx.compose.runtime.rememberUpdatedState(onAction)
    val focus = androidx.compose.runtime.rememberUpdatedState(onFocus)
    val back = androidx.compose.runtime.rememberUpdatedState(onBack)
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { context ->
            val keyboard = context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            // Lint takes a plain field for one of the library's; the app has no theme of the library's to tint it with.
            @android.annotation.SuppressLint("AppCompatCustomView")
            val field = object : android.widget.EditText(context) {
                // The keyboard on the screen is asked before the field, and keeps B to itself: it is taken before that.
                override fun onKeyPreIme(code: Int, event: android.view.KeyEvent): Boolean {
                    val go = back.value
                    if (go == null || code != android.view.KeyEvent.KEYCODE_BUTTON_B && code != android.view.KeyEvent.KEYCODE_BACK) return super.onKeyPreIme(code, event)
                    if (event.action == android.view.KeyEvent.ACTION_UP) go()
                    return true
                }
            }
            field.apply {
                background = null
                setPadding(0, 0, 0, 0)
                setSingleLine()
                this.hint = hint
                setHintTextColor(Px.Dim.toArgb())
                setTextColor(Px.Ink.toArgb())
                typeface = android.graphics.Typeface.DEFAULT
                textSize = 13f
                inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    (if (address) android.text.InputType.TYPE_TEXT_VARIATION_URI else android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
                imeOptions = (if (search) android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH else android.view.inputmethod.EditorInfo.IME_ACTION_DONE) or
                    android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI or android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN
                setText(value)
                setSelection(value.length)
                addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(text: android.text.Editable?) { change.value(text?.toString().orEmpty()) }
                })
                // The keyboard's own Search or Done key puts the keyboard away, then says so.
                setOnEditorActionListener { view, _, _ ->
                    view.clearFocus()
                    keyboard.hideSoftInputFromWindow(view.windowToken, 0)
                    action.value()
                    true
                }
                setOnFocusChangeListener { _, has -> focus.value(has) }
                holder(this)
                if (focusNow) post { requestFocus(); keyboard.showSoftInput(this, 0) }
            }
        },
        // Only when the text was changed from outside: cleared by a button, or by leaving the page.
        update = { view -> if (view.text.toString() != value) { view.setText(value); view.setSelection(value.length) } },
        modifier = modifier,
    )
}


/** How far along something with a known end is (PR-SCREEN-6): a thin round track that fills from the left in the accent. */
@Composable
fun PixelBar(fraction: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.height(4.5.dp)) {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
        drawRoundRect(Px.PanelHi, cornerRadius = r)
        val lit = size.width * fraction.coerceIn(0f, 1f)
        if (lit > 0f) drawRoundRect(Px.Accent, size = Size(maxOf(lit, size.height), size.height), cornerRadius = r)
    }
}
