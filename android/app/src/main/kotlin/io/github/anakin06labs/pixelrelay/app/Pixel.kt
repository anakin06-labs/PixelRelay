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
val BodyFont: FontFamily = FontFamily(Font(R.font.vt323))

/** The chunky arcade face, for the app's name, counts, the pairing code, addresses and paths. */
val ArcadeFont: FontFamily = FontFamily(Font(R.font.press_start_2p))

/** For addresses, folder paths and codes, where every digit and letter must be unmistakable. */
val TechText = TextStyle(fontFamily = ArcadeFont, fontSize = 12.sp, lineHeight = 20.sp)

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
private fun body(size: Int) = TextStyle(fontFamily = BodyFont, fontSize = size.sp, lineHeight = (size * 1.1f).sp)

val PixelType = Typography(
    displaySmall = head(30),
    headlineMedium = head(24),
    headlineSmall = head(20),
    titleLarge = head(18),
    titleMedium = head(15),
    labelLarge = head(13),
    bodyLarge = body(24),
    bodyMedium = body(21),
    bodySmall = body(18),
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
    Upload("....#....", "...###...", "..#####..", ".#######.", "...###...", "...###...", "...###...", ".........", "#########"),
    Search(".####....", "#....#...", "#....#...", "#....#...", "#....#...", ".####....", ".....##..", "......##.", ".......##"),
    Gear("...###...", ".#.###.#.", ".#######.", "###...###", "###...###", "###...###", ".#######.", ".#.###.#.", "...###..."),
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
) {
    val source = remember { MutableInteractionSource() }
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
                border = if (focused) Px.Ink else Px.Edge,
                shadow = enabled && !pressed,
                borderWidth = if (focused) 5.dp else 3.dp,
            )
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

/** An on/off switch in the same blocky style. Works with a gamepad: it takes focus and toggles on press. */
@Composable
fun PixelSwitch(on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, onLabel: String = "ON", offLabel: String = "OFF") {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        modifier
            .pixelPanel(if (on) Px.Accent else Px.PanelHi, border = if (focused) Px.Ink else Px.Edge, shadow = false, borderWidth = if (focused) 4.dp else 3.dp)
            .clickable(interactionSource = source, indication = null, role = Role.Switch) { onChange(!on) }
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (on) Text(onLabel, color = Px.Edge, fontFamily = HeadFont, fontSize = 10.sp, modifier = Modifier.padding(start = 4.dp))
        Box(Modifier.size(18.dp).pixelPanel(if (on) Px.Edge else Px.Dim, shadow = false, borderWidth = 2.dp))
        if (!on) Text(offLabel, color = Px.Dim, fontFamily = HeadFont, fontSize = 10.sp, modifier = Modifier.padding(end = 4.dp))
    }
}

/** A small flat label, such as DONE or NEEDED, with an optional icon. */
@Composable
fun PixelTag(text: String, color: Color, icon: PxIcon? = null) {
    Row(
        Modifier.pixelPanel(color, shadow = false, borderWidth = 2.dp).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) PixelIcon(icon, 11.dp, Px.Edge)
        Text(text.uppercase(), color = Px.Edge, fontFamily = HeadFont, fontWeight = FontWeight.Normal, fontSize = 10.sp)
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
