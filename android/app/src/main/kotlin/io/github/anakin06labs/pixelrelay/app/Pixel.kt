package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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

/** The app's small fixed palette: dark greys, one orange, and white. Everything on screen uses these. */
object Px {
    val Bg = Color(0xFF1A1A1A)
    val Panel = Color(0xFF262626)
    val PanelHi = Color(0xFF363636)
    val Edge = Color(0xFF000000)
    val Ink = Color(0xFFFFFFFF)
    val Dim = Color(0xFFB0B0B0)
    val Accent = Color(0xFFFF7A00)
    val AccentSoft = Color(0xFFFFB066)

    /**
     * The outline of whatever a gamepad or keyboard is on. One colour everywhere, so the eye learns one
     * thing to look for. The single exception is a button that is itself orange, where an orange outline
     * could not be seen: that one is outlined in white.
     */
    val Focus = Accent
    /** Errors only. */
    val Bad = Color(0xFFFF4D2E)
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

/** Sentences. */
// A plain face: names, numbers and sentences have to be read at a glance, and a pixel face slows that down.
val BodyFont: FontFamily = FontFamily.SansSerif

/** The chunky arcade face, for the app's name, counts, the pairing code, addresses and paths. */
val ArcadeFont: FontFamily = FontFamily(Font(R.font.press_start_2p))

/** For addresses, folder paths and codes, where every digit and letter must be unmistakable. */
val TechText = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp)

val PixelColors = darkColorScheme(
    primary = Px.Accent,
    onPrimary = Px.Edge,
    background = Px.Bg,
    surface = Px.Bg,
    surfaceVariant = Px.Panel,
    onSurface = Px.Ink,
    onSurfaceVariant = Px.Dim,
    outline = Px.Dim,
    error = Px.Bad,
)

private fun head(size: Int) = TextStyle(fontFamily = HeadFont, fontWeight = FontWeight.Normal, fontSize = size.sp, lineHeight = (size * 1.3f).sp)
// Joined letter pairs ("fi", "ff") are switched off: in a pixel font they read as smudges.
private fun body(size: Int) = TextStyle(fontFamily = BodyFont, fontSize = size.sp, lineHeight = (size * 1.25f).sp)

val PixelType = Typography(
    displaySmall = head(30),
    headlineMedium = head(24),
    headlineSmall = head(20),
    titleLarge = head(18),
    titleMedium = head(15),
    labelLarge = head(13),
    bodyLarge = body(18),
    bodyMedium = body(16),
    bodySmall = body(13),
)

/**
 * Lays a screen out for the space it has. Screens are drawn for a 520dp-tall landscape or a 400dp-wide
 * portrait display; on anything smaller, everything shrinks together (never below 70%), so a short 16:9
 * handheld and a narrow phone show the same page without clipping. [content] is told which layout to use.
 */
@Composable
fun FitToScreen(content: @Composable (wide: Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 560.dp && maxWidth > maxHeight
        val scale = (if (wide) maxHeight / 520.dp else maxWidth / 400.dp).coerceIn(0.7f, 1f)
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
            content(wide)
        }
    }
}

/** A hard-edged panel: flat fill, solid border, and a blocky shadow with no blur. */
fun Modifier.pixelPanel(fill: Color, border: Color = Px.Edge, shadow: Boolean = true, borderWidth: Dp = 3.dp): Modifier =
    drawBehind {
        val drop = 4.dp.toPx()
        if (shadow) drawRect(Color.Black.copy(alpha = 0.6f), topLeft = Offset(drop, drop), size = size)
        drawRect(fill)
        val b = borderWidth.toPx()
        drawRect(border, topLeft = Offset(b / 2, b / 2), size = Size(size.width - b, size.height - b), style = Stroke(b))
    }

/** Small pictures drawn on a 9 by 9 grid, in one colour. */
enum class PxIcon(vararg val rows: String) {
    Server("#########", "#.......#", "#.##..#.#", "#########", "#.......#", "#.##..#.#", "#########", "...#.#...", ".#######."),
    Folder(".........", ".####....", "#########", "#.......#", "#.......#", "#.......#", "#.......#", "#########", "........."),
    Bell("....#....", "...###...", "..#####..", "..#####..", "..#####..", ".#######.", "#########", ".........", "...###..."),
    Battery(".........", ".........", "########.", "#......##", "#.####.##", "#.####.##", "#......##", "########.", "........."),
    Key(".........", ".###.....", "#...#....", "#...#####", "#...#.#.#", ".###.....", ".........", ".........", "........."),
    Check(".........", ".......##", "......##.", ".....##..", "##..##...", ".####....", "..##.....", ".........", "........."),
    Alert("...###...", "...###...", "...###...", "...###...", "...###...", ".........", "...###...", "...###...", "........."),
    Question("..#####..", ".##...##.", "......##.", ".....##..", "....##...", "....##...", ".........", "....##...", "....##..."),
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
        primary -> Px.Edge
        else -> Px.Ink
    }
    val shift = if (pressed) 3.dp else 0.dp
    Row(
        modifier
            .padding(end = 4.dp, bottom = 4.dp)
            .offset(shift, shift)
            .pixelPanel(
                fill,
                border = if (focused) (if (fill == Px.Accent) Px.Ink else Px.Focus) else Px.Edge,
                shadow = enabled && !pressed,
                borderWidth = if (focused) 5.dp else 3.dp,
            )
            .focusRequester(requester)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 50.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null && !iconAfter) PixelIcon(icon, 18.dp, ink)
        Text(text.uppercase(), color = ink, fontFamily = HeadFont, fontWeight = FontWeight.Normal, fontSize = 14.sp)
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
                .pixelPanel(Px.Panel, border = if (focused) Px.Focus else Px.Edge, shadow = false, borderWidth = if (focused) 5.dp else 3.dp)
                .clickable(interactionSource = source, indication = null, role = Role.Button) { editing = true }
                .defaultMinSize(minHeight = 50.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(value.ifBlank { hint }, style = TechText, color = if (value.isBlank()) Px.Dim else Px.Ink, modifier = Modifier.weight(1f), maxLines = 1)
            Text("EDIT", color = Px.Dim, fontFamily = HeadFont, fontSize = 12.sp)
        }
        return
    }
    // Typing happens in Android's own box; it closes when Done is pressed or the box is left.
    var had by remember { mutableStateOf(false) }
    Row(
        modifier.padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel, border = Px.Focus, shadow = false, borderWidth = 5.dp)
            .defaultMinSize(minHeight = 50.dp).padding(horizontal = 14.dp, vertical = 12.dp),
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
            .pixelPanel(if (on) Px.Ink else Px.PanelHi, border = if (focused) Px.Focus else Px.Edge, shadow = false, borderWidth = if (focused) 5.dp else 3.dp)
            .clickable(interactionSource = source, indication = null, role = Role.Switch) { onChange(!on) }
            .defaultMinSize(minHeight = 46.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (on) Text(onLabel, color = Px.Edge, fontFamily = HeadFont, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
        Box(Modifier.size(22.dp).pixelPanel(if (on) Px.Edge else Px.Dim, shadow = false, borderWidth = 2.dp))
        if (!on) Text(offLabel, color = Px.Ink, fontFamily = HeadFont, fontSize = 12.sp, modifier = Modifier.padding(end = 4.dp))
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
        Text(text.uppercase(), color = color, fontFamily = HeadFont, fontWeight = FontWeight.Normal, fontSize = 12.sp)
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
        PixelIcon(icon, size * 0.56f, Px.Edge)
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
                    'X' -> Px.Edge
                    'O' -> Px.Accent
                    'G' -> Px.Dim
                    'W' -> Px.Ink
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
                .pixelPanel(if (on) Px.Ink else Px.Panel, border = if (focused) Px.Focus else Px.Edge, shadow = false, borderWidth = if (focused) 5.dp else 3.dp)
                .clickable(interactionSource = source, indication = null, role = Role.Tab) { select(id) }
                .padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box {
                PixelIcon(icon, 22.dp, if (on) Px.Edge else Px.Ink)
                if (id == "home" && badge > 0 && !on) Box(Modifier.size(8.dp).offset(18.dp, (-2).dp).pixelPanel(Px.Accent, shadow = false, borderWidth = 1.dp))
            }
            Text(label.uppercase(), color = if (on) Px.Edge else Px.Dim, fontFamily = HeadFont, fontSize = 11.sp)
        }
    }
    if (wide) Column(Modifier.width(96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (i in items) item(i, Modifier.fillMaxWidth()) }
    else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (i in items) item(i, Modifier.weight(1f)) }
}


/** A section heading: pixel capitals with a rule running to the edge, so it can never be read as content. */
@Composable
fun Heading(text: String, count: String? = null, modifier: Modifier = Modifier.fillMaxWidth()) {
    Row(modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), color = Px.Ink, fontFamily = HeadFont, fontSize = 12.sp)
        if (count != null) Text(count, color = Px.Dim, fontFamily = BodyFont, fontSize = 13.sp)
        Box(Modifier.weight(1f).height(2.dp).pixelPanel(Px.PanelHi, border = Px.PanelHi, shadow = false, borderWidth = 0.dp))
    }
}


/**
 * How loudly a mark speaks. [NEEDS] is full orange and always means "this wants you now". [SOFT] is a
 * pale orange for a soft warning: nothing is wrong and nothing is urgent, but it is not as it should be.
 */
enum class Tone { FINE, NEEDS, SOFT, QUIET }

/**
 * A small square mark meant to be read at a glance: white with a dark icon when all is well, orange
 * when something wants the user, grey when it is neither. Every state mark in the app is one of these.
 */
@Composable
fun Badge(icon: PxIcon, tone: Tone, size: Dp = 20.dp) {
    Box(
        Modifier.size(size).pixelPanel(when (tone) { Tone.FINE -> Px.Ink; Tone.NEEDS -> Px.Accent; Tone.SOFT -> Px.AccentSoft; Tone.QUIET -> Px.PanelHi }, shadow = false, borderWidth = 2.dp),
        contentAlignment = Alignment.Center,
    ) { PixelIcon(icon, size * 0.55f, if (tone == Tone.QUIET) Px.Dim else Px.Edge) }
}


/** What the app's little disk is up to. */
enum class Mood {
    HAPPY, WORKING, ALERT, ASLEEP,

    /** Trotting with a parcel overhead: a game or a save is being moved. */
    CARRY,

    /** A short cheer: something the user asked for has just been done. */
    DONE,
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
 * trots with a parcel of arrows when it is syncing or moving games, hops under an orange "!" when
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
        val top = 2 + hop
        DISK.forEachIndexed { y, row ->
            row.forEachIndexed { x, c ->
                val color = when (c) { 'X' -> Px.Edge; 'O' -> Px.Accent; 'G' -> Px.Dim; 'W' -> Px.Ink; else -> null }
                if (color != null) dot(x + 1, y + top, color)
            }
        }
        // The face, on the label.
        val dark = Color(0xFF2A2A2A)
        val blink = mood == Mood.HAPPY && tick % 12 == 0
        when {
            mood == Mood.ASLEEP || blink -> { dot(4, top + 6, dark); dot(5, top + 6, dark); dot(7, top + 6, dark); dot(8, top + 6, dark) }
            mood == Mood.ALERT -> { dot(4, top + 5, dark); dot(4, top + 6, dark); dot(8, top + 5, dark); dot(8, top + 6, dark) }
            else -> { dot(4, top + 6, dark); dot(8, top + 6, dark) }
        }
        when (mood) {
            Mood.HAPPY, Mood.DONE -> { dot(5, top + 8, dark); dot(6, top + 8, dark); dot(7, top + 8, dark); dot(4, top + 7, dark); dot(8, top + 7, dark) }
            Mood.WORKING, Mood.CARRY -> { dot(6, top + 8, dark); dot(7, top + 8, dark) }
            Mood.ALERT -> { dot(5, top + 8, dark); dot(6, top + 8, dark); dot(7, top + 8, dark); dot(5, top + 7, dark); dot(7, top + 7, dark) }
            Mood.ASLEEP -> dot(6, top + 8, dark)
        }
        // Feet: still, or stepping.
        val feet = if (moving && tick % 2 == 0) listOf(2, 3, 8, 9) else if (moving) listOf(4, 5, 6, 7) else if (mood == Mood.DONE && hop == 0) listOf(2, 3, 8, 9) else listOf(3, 4, 7, 8)
        if (hop == 0 || moving) for (x in feet) dot(x, 12, Px.Dim)
        // The sky: an orange "!" that flashes, a drifting "z", or arrows passing by.
        when (mood) {
            Mood.ALERT -> if (tick % 4 < 3) { dot(11, 0, Px.Accent); dot(11, 1, Px.Accent); dot(11, 2, Px.Accent); dot(11, 4, Px.Accent) }
            Mood.ASLEEP -> { val drift = (tick / 2) % 3; dot(9 + drift, 1 - minOf(drift, 1), Px.Dim); dot(10 + drift.coerceAtMost(1), 0, Px.Dim) }
            Mood.WORKING -> { val x = 11 - tick % 4; dot(x, 0, Px.Ink); dot(x.coerceAtMost(10) + 1, 0, Px.Ink); dot(x, 1, Px.Dim) }
            // A parcel held overhead, riding each step.
            Mood.CARRY -> { for (x in 4..7) { dot(x, hop, Px.Ink); dot(x, hop + 1, Px.Ink) }; dot(5, hop, Px.Dim); dot(6, hop + 1, Px.Dim) }
            // Sparkles either side, taking turns.
            Mood.DONE -> if (tick % 2 == 0) { dot(0, 4, Px.Ink); dot(11, 1, Px.Ink); dot(3, 0, Px.Ink) } else { dot(0, 1, Px.Ink); dot(11, 5, Px.Ink); dot(8, 0, Px.Ink) }
            Mood.HAPPY -> Unit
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
                typeface = android.graphics.Typeface.MONOSPACE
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
