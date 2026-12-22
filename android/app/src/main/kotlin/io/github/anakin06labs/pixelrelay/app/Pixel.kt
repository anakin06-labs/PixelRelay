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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.sp

/**
 * The app's palette. Two themes, dark and light, and one accent colour the user picks; everything on
 * screen uses these (R107). The dark theme is a warm near-black with an orange glow behind it, and its
 * panels are flat warm brown slabs: no outline, one hard shadow.
 */
object Px {
    /** Dark or light. Read by everything drawn, so changing it redraws the app. */
    var dark by mutableStateOf(true)
    /** The accent the user chose. */
    var picked by mutableStateOf(Color(0xFFFF7A00))
    /** The colour that glows behind the glass on the left: taken from the cover of the game last played. */
    var glow by mutableStateOf<Color?>(null)

    /** Above zero while a page the mascot leads is on screen: the backdrop is then that page's own. See [Backdrop]. */
    var stage by androidx.compose.runtime.mutableIntStateOf(0)

    val Bg get() = if (dark) Color(0xFF120E0B) else Color(0xFFECE7DD)
    val Panel get() = if (dark) Color(0xEB3A2D24) else Color(0xE6FFFCF5)
    /** The card an emulator or a game is on: darker than a panel, so its picture stands out. */
    val Card get() = if (dark) Color(0xFF2A201A) else Color(0xFFFFFCF5)
    val PanelHi get() = if (dark) Color(0xFF4A3A2E) else Color(0xFFFFFFFF)
    /** Darker than a panel: what is quieter than the panels round it. */
    val PanelLow get() = if (dark) Color(0xF21E1712) else Color(0xFFE2DACB)
    /** The opposite of [Ink]: what is written on something filled with Ink. */
    val Edge get() = if (dark) Color(0xFF000000) else Color(0xFFFFFCF3)
    val Ink get() = if (dark) Color(0xFFFFFFFF) else Color(0xFF1B1A17)
    val Dim get() = if (dark) Color(0xFFB4B4C0) else Color(0xFF5F5A50)
    /** The outline of a panel at rest: none (R107). A panel stands off the page by its shadow; only what the controller is on is outlined. */
    val Rim get() = Color.Transparent
    val Accent get() = picked
    /** What is written on something filled with the accent. */
    val OnAccent get() = if (0.299f * picked.red + 0.587f * picked.green + 0.114f * picked.blue > 0.55f) Color(0xFF000000) else Color(0xFFFFFFFF)

    /**
     * "This wants you". It is never the accent: the accent is decoration and the user may pick any colour
     * for it, so the one mark that must not be missed has a colour of its own.
     */
    val Need get() = if (dark) Color(0xFFFF8C1A) else Color(0xFFA85F00)
    /** The fill of a mark that wants the user; what is drawn on it is black. */
    val NeedFill = Color(0xFFFF8C1A)
    /** A soft warning: nothing is wrong and nothing is urgent, but it is not as it should be. */
    val AccentSoft get() = if (dark) Color(0xFFE9D08A) else Color(0xFF8A6A1E)

    /** The outline of whatever a gamepad or keyboard is on. One colour everywhere, so the eye learns one thing to look for. */
    val Focus get() = Accent
    /** Errors only. */
    val Bad = Color(0xFFFF4D2E)

    /** The accents offered in Settings. */
    val Accents = listOf(0xFFFF7A00, 0xFFFF4D6D, 0xFFFFD23F, 0xFF3DDC97, 0xFF2EC4FF, 0xFF7B8CFF, 0xFFC77DFF, 0xFFFFFFFF).map { Color(it) }
}

/*
 * Typefaces, all bundled under the SIL Open Font License; their licence texts ship in assets/licenses.
 * Silkscreen has capitals only, so it is never used for text where case matters.
 */

/** Headings, buttons and labels. */
val HeadFont: FontFamily = FontFamily(
    Font(R.font.silkscreen_regular, FontWeight.Normal),
    Font(R.font.silkscreen_bold, FontWeight.Bold),
)

/** Sentences, names and numbers: a terminal face, so the whole app is in pixel type. It is drawn larger than its size says, because it runs small. */
val BodyFont: FontFamily = FontFamily(Font(R.font.vt323))

/** The chunky arcade face, for the app's name, counts, the pairing code, addresses and paths. */
val ArcadeFont: FontFamily = FontFamily(Font(R.font.press_start_2p))

/** For addresses, folder paths and codes, where every digit and letter must be unmistakable. */
val TechText = TextStyle(fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 18.sp)

/** Material's colours, for the few stock parts the app uses, following the theme. */
@Composable
fun pixelColors() = if (Px.dark) darkColorScheme(primary = Px.Accent, onPrimary = Px.OnAccent, background = Px.Bg, surface = Px.Bg, surfaceVariant = Px.Panel, onSurface = Px.Ink, onSurfaceVariant = Px.Dim, outline = Px.Dim, error = Px.Bad)
else androidx.compose.material3.lightColorScheme(primary = Px.Accent, onPrimary = Px.OnAccent, background = Px.Bg, surface = Px.Bg, surfaceVariant = Px.Panel, onSurface = Px.Ink, onSurfaceVariant = Px.Dim, outline = Px.Dim, error = Px.Bad)

private fun head(size: Int) = TextStyle(fontFamily = HeadFont, fontWeight = FontWeight.Normal, fontSize = size.sp, lineHeight = (size * 1.3f).sp)
// Joined letter pairs ("fi", "ff") are switched off: in a pixel font they read as smudges.
private fun body(size: Int) = TextStyle(fontFamily = BodyFont, fontSize = size.sp, lineHeight = size.sp)

/*
 * The whole app is set in three sizes of each face, and no others, so that the same kind of thing is the
 * same size on every screen. Capitals: 13 for a small tag, 16 for a heading, a button and a row's name,
 * 22 for a page's title. Sentences: 16 for a detail, 19 for ordinary text, 24 for a count. The capitals
 * face has no small letters, so it reads smaller than its number: a heading at 16 stands a little taller
 * than the sentence at 19 under it, which is the point. The arcade face is 18 for the app's name and a
 * game's, and larger in one place only: the pairing code, which is read from across a room.
 */
val PixelType = Typography(
    displaySmall = head(22),
    headlineMedium = head(22),
    headlineSmall = head(22),
    titleLarge = head(22),
    titleMedium = head(16),
    labelLarge = head(16),
    bodyLarge = body(24),
    bodyMedium = body(19),
    bodySmall = body(16),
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

/**
 * The one scale (R107): lays every page out for the space it has. Pages are drawn for a 720dp-tall landscape or
 * a 470dp-wide portrait display, and shrink together to what is there, so a square handheld, a wide one and a
 * phone show the same page without clipping. A phone is held in the hand and touched, so it shrinks less. [content] is told which layout to use.
 */
@Composable
fun FitToScreen(content: @Composable (wide: Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = wholeHeight(maxWidth, maxHeight)
        val wide = maxWidth >= 560.dp && maxWidth > height
        val scale = if (wide) (height / 720.dp).coerceIn(0.5f, 0.72f) else (maxWidth / 470.dp).coerceIn(0.6f, 0.85f)
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
            content(wide)
        }
    }
}

/**
 * A hard-edged panel: a fill, a solid border, and a blocky shadow with no blur, down and to the right,
 * which is what makes it look like a slab standing off the page. A black shadow could not be seen on
 * black, so a filled panel's shadow is the side of the slab: a darker cut of what it is filled with.
 * It is drawn only where it shows, never under the glass itself.
 */
fun Modifier.pixelPanel(fill: Color, border: Color = Px.Rim, shadow: Boolean = true, borderWidth: Dp = 3.dp, drop: Dp = 5.dp): Modifier =
    drawBehind {
        // One hard shadow, down and to the right, and only under something that is filled.
        if (shadow && fill.alpha > 0f) {
            val d = drop.toPx()
            val side = if (Px.dark) Color(0x8C000000) else Color(0x401B1A17)
            drawRect(side, Offset(size.width, d), Size(d, size.height))
            drawRect(side, Offset(d, size.height), Size(size.width - d, d))
        }
        drawRect(fill)
        val b = borderWidth.toPx()
        // An outline that cannot be seen is not drawn: nothing of it shows at an edge (R107).
        if (b > 0f && border.alpha > 0f) drawRect(border, topLeft = Offset(b / 2, b / 2), size = Size(size.width - b, size.height - b), style = Stroke(b))
    }

/** Small pictures drawn on a 9 by 9 grid, in one colour. */
/**
 * Text a controller can move onto. A page scrolls to where the controller is, so words below the last
 * button are never seen unless they are a place it can land on.
 */
@Composable
fun Modifier.reachable(): Modifier {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    return drawBehind { if (focused) drawRect(Px.Focus, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())) }
        .then(Modifier.focusable(interactionSource = source))
}

enum class PxIcon(vararg val rows: String) {
    Grid("####.####", "####.####", "####.####", "####.####", ".........", "####.####", "####.####", "####.####", "####.####"),
    Server("#########", "#.......#", "#.##..#.#", "#########", "#.......#", "#.##..#.#", "#########", "...#.#...", ".#######."),
    Folder(".........", ".####....", "#########", "#.......#", "#.......#", "#.......#", "#.......#", "#########", "........."),
    Bell("....#....", "...###...", "..#####..", "..#####..", "..#####..", ".#######.", "#########", ".........", "...###..."),
    Battery(".........", ".........", "########.", "#......##", "#.####.##", "#.####.##", "#......##", "########.", "........."),
    Key(".........", ".###.....", "#...#....", "#...#####", "#...#.#.#", ".###.....", ".........", ".........", "........."),
    Check(".........", ".......##", "......##.", ".....##..", "##..##...", ".####....", "..##.....", ".........", "........."),
    Alert("...###...", "...###...", "...###...", "...###...", "...###...", ".........", "...###...", "...###...", "........."),
    Question("..#####..", ".##...##.", "......##.", ".....##..", "....##...", "....##...", ".........", "....##...", "....##..."),
    Down("....#....", "....#....", "....#....", "....#....", "#...#...#", ".#..#..#.", "..#.#.#..", "...###...", "....#...."),
    Right(".........", "....#....", "....##...", "#######..", "########.", "#######..", "....##...", "....#....", "........."),
    Left(".........", "....#....", "...##....", "..#######", ".########", "..#######", "...##....", "....#....", "........."),
    Sync("..#......", ".###.....", "#####.#..", "..#...#..", "..#...#..", "..#...#..", "..#.#####", ".....###.", "......#.."),
    Warn("....#....", "...###...", "...#.#...", "..##.##..", "..##.##..", ".###.###.", ".#######.", "####.####", "#########"),
    Save("#######..", "#.###.##.", "#.###.###", "#.....###", "#########", "#.#####.#", "#.#...#.#", "#.#####.#", "#########"),
    Handheld(".........", "#########", "#.#####.#", "###...###", "#.#...#.#", "###...###", "#.#####.#", "#########", "........."),
    Card("######...", "#.#.#.#..", "#.#.#.##.", "#......##", "#.......#", "#.#####.#", "#.#####.#", "#.......#", "#########"),
    Plus(".........", "...###...", "...###...", ".#######.", ".#######.", ".#######.", "...###...", "...###...", "........."),
    Download("...###...", "...###...", "...###...", ".#######.", "..#####..", "...###...", "....#....", ".........", "#########"),
    Upload("....#....", "...###...", "..#####..", ".#######.", "...###...", "...###...", "...###...", ".........", "#########"),
    Search(".####....", "#....#...", "#....#...", "#....#...", "#....#...", ".####....", ".....##..", "......##.", ".......##"),
    Gear("...###...", ".#.###.#.", ".#######.", "###...###", "###...###", "###...###", ".#######.", ".#.###.#.", "...###..."),
    Home("....#....", "...###...", "..#####..", ".#######.", "#########", ".##...##.", ".##...##.", ".##...##.", "........."),
    Pad(".........", "..#...#..", ".#######.", "#########", "##.###.##", "#########", ".##...##.", ".........", "........."),
    Disc("..#####..", ".#######.", "###...###", "##.....##", "##..#..##", "##.....##", "###...###", ".#######.", "..#####.."),
    Cart(".#######.", ".#######.", ".#.....#.", ".#.....#.", ".#######.", ".#######.", ".#######.", ".##.#.##.", "........."),
    Clock("..#####..", ".#..#..#.", "#...#...#", "#...#...#", "#...###.#", "#.......#", "#.......#", ".#.....#.", "..#####.."),
    Pause(".........", ".##...##.", ".##...##.", ".##...##.", ".##...##.", ".##...##.", ".##...##.", ".##...##.", "........."),
    Wifi(".........", ".#######.", "#.......#", "..#####..", ".#.....#.", "...###...", ".........", "....#....", "........."),
}

@Composable
fun PixelIcon(icon: PxIcon, size: Dp, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val cell = this.size.width / 9f
        icon.rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, c ->
                // Cells overlap by a hair so no seams show between them.
                if (c == '#') drawRect(color, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}

/** Where a controller was on a page: kept while another page is open on top, and gone back to once. */
class Place(val last: androidx.compose.runtime.MutableState<String?>) { var owed: String? = last.value }

val LocalPlace = androidx.compose.runtime.staticCompositionLocalOf<Place?> { null }

/** Something on a page that leads to another page. Coming back, the controller stands on it again. Touch is unaffected. */
@Composable
fun Modifier.place(id: String): Modifier {
    val place = LocalPlace.current ?: return this
    val requester = remember { FocusRequester() }
    LaunchedEffect(id) {
        if (place.owed == id) {
            androidx.compose.runtime.withFrameNanos { }
            place.owed = null
            runCatching { requester.requestFocus() }
        }
    }
    return focusRequester(requester).onFocusChanged { if (it.hasFocus) { place.last.value = id; place.owed = null } }
}

/** A button that sinks when pressed and shows a white border when a gamepad or keyboard has it focused. */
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
) {
    val source = remember { MutableInteractionSource() }
    val requester = remember { FocusRequester() }
    if (autoFocus != null) LaunchedEffect(autoFocus, enabled) { if (enabled) runCatching { requester.requestFocus() } }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val fill = when {
        !enabled -> Px.Panel
        primary -> Px.Accent
        else -> Px.PanelHi
    }
    val ink = when {
        !enabled -> Px.Dim.copy(alpha = 0.5f)
        primary -> Px.OnAccent
        else -> Px.Ink
    }
    val shift = if (pressed) 3.dp else 0.dp
    Row(
        modifier
            .padding(end = 4.dp, bottom = 4.dp)
            .offset(shift, shift)
            .pixelPanel(
                fill,
                border = if (focused) (if (fill == Px.Accent) Px.Ink else Px.Focus) else Px.Rim,
                shadow = enabled && !pressed,
                borderWidth = if (focused) 5.dp else 3.dp,
            )
            .focusRequester(requester)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = if (compact) 36.dp else ChipSize)
            .padding(horizontal = if (compact) 14.dp else 16.dp, vertical = if (compact) 7.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null && !iconAfter) PixelIcon(icon, 18.dp, ink)
        Text(text, color = ink, fontFamily = HeadFont, fontWeight = FontWeight.Normal, fontSize = 16.sp)
        if (icon != null && iconAfter) PixelIcon(icon, 18.dp, ink)
    }
}

@Composable
fun PixelCard(modifier: Modifier = Modifier, fill: Color = Px.Panel, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.padding(end = 4.dp, bottom = 4.dp).pixelPanel(fill).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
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
            modifier.padding(end = 4.dp, bottom = 4.dp)
                .pixelPanel(Px.Panel, border = if (focused) Px.Focus else Px.Rim, shadow = false, borderWidth = if (focused) 5.dp else 3.dp)
                .clickable(interactionSource = source, indication = null, role = Role.Button) { editing = true }
                .defaultMinSize(minHeight = 46.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(value.ifBlank { hint }, style = TechText, color = if (value.isBlank()) Px.Dim else Px.Ink, modifier = Modifier.weight(1f), maxLines = 1)
            Text("EDIT", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
        }
        return
    }
    // Typing happens in Android's own box; it closes when Done is pressed or the box is left.
    var had by remember { mutableStateOf(false) }
    Row(
        modifier.padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel, border = Px.Focus, shadow = false, borderWidth = 5.dp)
            .defaultMinSize(minHeight = 46.dp).padding(horizontal = 14.dp, vertical = 12.dp),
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
            .pixelPanel(if (on) Px.Ink else Px.PanelHi, border = if (focused) Px.Focus else Px.Rim, shadow = false, borderWidth = if (focused) 5.dp else 3.dp)
            .clickable(interactionSource = source, indication = null, role = Role.Switch) { onChange(!on) }
            .defaultMinSize(minHeight = 46.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (on) Text(onLabel, color = Px.Edge, fontFamily = HeadFont, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp))
        Box(Modifier.size(22.dp).pixelPanel(if (on) Px.Edge else Px.Dim, shadow = false, borderWidth = 2.dp))
        if (!on) Text(offLabel, color = Px.Ink, fontFamily = HeadFont, fontSize = 13.sp, modifier = Modifier.padding(end = 4.dp))
    }
}

/** A small flat label, such as DONE or NEEDED, with an optional icon. */
@Composable
fun PixelTag(text: String, color: Color, icon: PxIcon? = null) {
    Row(
        Modifier.pixelPanel(Color.Transparent, border = color, shadow = false, borderWidth = 2.dp).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) PixelIcon(icon, 12.dp, color)
        Text(text, color = color, fontFamily = HeadFont, fontWeight = FontWeight.Normal, fontSize = 13.sp)
    }
}

/** Progress through the setup: one block per step, the current one wide and orange. */
@Composable
fun PixelSteps(count: Int, active: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val color = when {
                i == active -> Px.Accent
                i < active -> Px.Ink
                else -> Px.PanelHi
            }
            Box(Modifier.width(if (i == active) 30.dp else 12.dp).height(12.dp).pixelPanel(color, shadow = false, borderWidth = 2.dp))
        }
    }
}

/** A square orange tile holding one icon, used to head each setup page. */
@Composable
fun IconTile(icon: PxIcon, size: Dp) {
    Box(Modifier.padding(end = 4.dp, bottom = 4.dp).size(size).pixelPanel(Px.Accent), contentAlignment = Alignment.Center) {
        PixelIcon(icon, size * 0.56f, Px.OnAccent)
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

/** The app's three places. Shown as a rail on a wide screen and a bar along the bottom on a tall one. */
@Composable
fun PixelNav(current: String, wide: Boolean, badge: Int, select: (String) -> Unit) {
    val items = listOf(Triple("home", "Library", PxIcon.Pad), Triple("history", "Activity", PxIcon.Clock), Triple("settings", "Settings", PxIcon.Gear))
    val item: @Composable (Triple<String, String, PxIcon>, Modifier) -> Unit = { (id, label, icon), modifier ->
        val source = remember { MutableInteractionSource() }
        val focused by source.collectIsFocusedAsState()
        val on = current == id
        Column(
            modifier
                .pixelPanel(if (on) Px.Ink else Px.Panel, border = if (focused) Px.Focus else Px.Rim, shadow = false, borderWidth = if (focused) 5.dp else 3.dp)
                .clickable(interactionSource = source, indication = null, role = Role.Tab) { select(id) }
                .padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box {
                PixelIcon(icon, 22.dp, if (on) Px.Edge else Px.Ink)
                if (id == "home" && badge > 0 && !on) Box(Modifier.size(8.dp).offset(18.dp, (-2).dp).pixelPanel(Px.Accent, shadow = false, borderWidth = 1.dp))
            }
            Text(label, color = if (on) Px.Edge else Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
        }
    }
    if (wide) Column(Modifier.width(96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (i in items) item(i, Modifier.fillMaxWidth()) }
    else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (i in items) item(i, Modifier.weight(1f)) }
}


/** A section heading: pixel capitals with a rule running to the edge, so it can never be read as content. */
@Composable
fun Heading(text: String, count: String? = null, modifier: Modifier = Modifier.fillMaxWidth()) {
    Row(modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = Px.Ink, fontFamily = HeadFont, fontSize = 13.sp)
        if (count != null) Text(count, color = Px.Dim, fontFamily = BodyFont, fontSize = 16.sp)
        Box(Modifier.weight(1f).height(2.dp).pixelPanel(Px.PanelHi, border = Px.PanelHi, shadow = false, borderWidth = 0.dp))
    }
}


/**
 * How loudly a mark speaks. [NEEDS] is the yellow mark and always means "this wants you now". [SOFT] is a
 * pale one for a soft warning: nothing is wrong and nothing is urgent, but it is not as it should be.
 */
enum class Tone { FINE, NEEDS, SOFT, QUIET }

/**
 * A small square mark meant to be read at a glance: white with a dark icon when all is well, orange
 * when something wants the user, grey when it is neither. Every state mark in the app is one of these.
 */
@Composable
fun Badge(icon: PxIcon, tone: Tone, size: Dp = 20.dp) {
    Box(
        Modifier.size(size).pixelPanel(when (tone) { Tone.FINE -> Px.Ink; Tone.NEEDS -> Px.NeedFill; Tone.SOFT -> Px.AccentSoft; Tone.QUIET -> Px.PanelHi }, border = if (tone == Tone.NEEDS) Color.Black else Px.Rim, shadow = false, borderWidth = 2.dp),
        contentAlignment = Alignment.Center,
    ) { PixelIcon(icon, size * 0.55f, when (tone) { Tone.QUIET -> Px.Dim; Tone.NEEDS -> Color.Black; else -> Px.Edge }) }
}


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

/** The mascot's body, cell by cell: X outline, O orange, G the grey shutter, W the white label. */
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
        val grey = Color(0xFF8E8E96)
        if (mood == Mood.PLAY) for (x in 8..11) dot(x, 13, grey)
        else if (hop == 0 || moving) for (x in feet) dot(x, 12, grey)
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
    onFocus: (Boolean) -> Unit = {}, holder: (android.widget.EditText) -> Unit = {}, onAction: () -> Unit = {},
) {
    val change = androidx.compose.runtime.rememberUpdatedState(onChange)
    val action = androidx.compose.runtime.rememberUpdatedState(onAction)
    val focus = androidx.compose.runtime.rememberUpdatedState(onFocus)
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { context ->
            val keyboard = context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            android.widget.EditText(context).apply {
                background = null
                setPadding(0, 0, 0, 0)
                setSingleLine()
                this.hint = hint
                setHintTextColor(Px.Dim.toArgb())
                setTextColor(Px.Ink.toArgb())
                typeface = context.resources.getFont(R.font.vt323)
                textSize = 19f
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


/**
 * How far along something with a known end is: a track that fills from the left in blocks. White, like
 * every other mark that says "this is going well"; orange is kept for what needs the user.
 */
@Composable
fun PixelBar(fraction: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.height(14.dp).pixelPanel(Px.Bg, shadow = false, borderWidth = 2.dp)) {
        val inset = 4.dp.toPx()
        val cells = 24
        val gap = 2.dp.toPx()
        val cell = (size.width - inset * 2 - gap * (cells - 1)) / cells
        val lit = (fraction.coerceIn(0f, 1f) * cells).let { if (fraction > 0f) maxOf(1, it.toInt()) else 0 }
        for (i in 0 until cells) {
            drawRect(if (i < lit) Px.Ink else Px.PanelHi, Offset(inset + i * (cell + gap), inset), Size(cell, size.height - inset * 2))
        }
    }
}
