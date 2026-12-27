package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * The few things the mascot stands beside while it explains a page. Each is a handful of rectangles,
 * drawn in one place, so every page's scene is built from the same small kit.
 */
enum class Prop {
    NONE,
    /** A server with its cable lying loose beside it. */
    SERVER_OFF,
    /** The same server, plugged in, its lights on. */
    SERVER_ON,
    DRAWER, DRAWER_LOCKED, DRAWER_OPEN,
    PADLOCK, PADLOCK_OPEN,
    /** A game on a screen. */
    SCREEN,
    /** The screen gone dark: the game has closed. */
    SCREEN_OFF,
    CLOCK,
    /** A note with a mark on it, on its way to the player. */
    NOTE,
    /** A file: a sheet with a folded corner. */
    FILE,
    /** A desktop computer: a monitor on its stand. */
    PC,
    /** A shelf of game cartridges: the user's games. Empty until the games folder is known. */
    SHELF, SHELF_EMPTY,
    /** The one object beside Disko on a step of setup, the same through the whole step: a battery, a row of books, a palette, a floppy disk. */
    BATTERY, BOOKS, PALETTE, FLOPPY,
}

/** One thing from the kit, drawn to fill the space it is given. [tick] moves the parts that move. */
@Composable
fun StageProp(prop: Prop, modifier: Modifier = Modifier) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(prop) { while (true) { delay(360); tick++ } }
    val accent = Px.Accent
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val body = Color(0xFF2B2B31)
        val b = w * 0.05f
        fun box(x: Float, y: Float, bw: Float, bh: Float, fill: Color, shadow: Boolean = true) {
            if (shadow) drawRect(Color.Black, Offset(x + b, y + b), Size(bw, bh))
            drawRect(Color.Black, Offset(x, y), Size(bw, bh))
            drawRect(fill, Offset(x + b * 0.6f, y + b * 0.6f), Size(bw - b * 1.2f, bh - b * 1.2f))
        }
        when (prop) {
            Prop.NONE -> Unit
            Prop.SERVER_OFF, Prop.SERVER_ON -> {
                val on = prop == Prop.SERVER_ON
                val x = w * 0.34f
                box(x, 0f, w * 0.62f, h, body)
                for (i in 0..2) {
                    val y = h * (0.12f + i * 0.27f)
                    drawRect(Color.Black, Offset(x + w * 0.09f, y), Size(w * 0.44f, h * 0.17f))
                    drawRect(if (on && (i != tick % 3 || tick % 2 == 0)) accent else Color(0xFF444444), Offset(x + w * 0.42f, y + h * 0.05f), Size(w * 0.06f, w * 0.06f))
                }
                // The cable: loose on the floor, or run into the server.
                val cy = h * 0.72f
                if (on) drawRect(Color(0xFFD9D9E0), Offset(0f, cy), Size(x, h * 0.04f))
                else {
                    drawRect(Color(0xFFD9D9E0), Offset(0f, cy), Size(w * 0.16f, h * 0.04f))
                    drawRect(Color.Black, Offset(w * 0.15f, cy - h * 0.035f), Size(w * 0.09f, h * 0.11f))
                    drawRect(Color(0xFFD9D9E0), Offset(w * 0.165f, cy - h * 0.02f), Size(w * 0.06f, h * 0.08f))
                }
            }
            Prop.DRAWER, Prop.DRAWER_LOCKED, Prop.DRAWER_OPEN -> {
                val x = w * 0.2f
                box(x, h * 0.1f, w * 0.76f, h * 0.9f, body)
                for (i in 0..2) {
                    val open = prop == Prop.DRAWER_OPEN && i == 1
                    val dx = if (open) -w * 0.18f else 0f
                    val y = h * (0.17f + i * 0.27f)
                    drawRect(Color.Black, Offset(x + w * 0.07f + dx, y), Size(w * 0.62f, h * 0.2f))
                    drawRect(if (open) accent else Color(0xFF3D3D46), Offset(x + w * 0.09f + dx, y + h * 0.02f), Size(w * 0.58f, h * 0.16f))
                    drawRect(Color.Black, Offset(x + w * 0.29f + dx, y + h * 0.08f), Size(w * 0.18f, h * 0.04f))
                }
                if (prop == Prop.DRAWER_LOCKED) {
                    val lx = x + w * 0.52f
                    val ly = h * 0.46f
                    drawRect(Color.Black, Offset(lx + w * 0.03f, ly - h * 0.09f), Size(w * 0.12f, h * 0.12f))
                    drawRect(body, Offset(lx + w * 0.06f, ly - h * 0.06f), Size(w * 0.06f, h * 0.09f))
                    drawRect(Color.Black, Offset(lx, ly), Size(w * 0.18f, h * 0.15f))
                    drawRect(Px.NeedFill, Offset(lx + w * 0.025f, ly + h * 0.02f), Size(w * 0.13f, h * 0.11f))
                }
            }
            Prop.PADLOCK, Prop.PADLOCK_OPEN -> {
                val open = prop == Prop.PADLOCK_OPEN
                val x = w * 0.26f
                val top = h * 0.4f
                // The shackle: seated, or lifted and swung aside.
                val sx = x + (if (open) w * 0.3f else w * 0.12f)
                val sy = top - h * (if (open) 0.36f else 0.26f)
                val t = w * 0.1f
                drawRect(Color(0xFFD9D9E0), Offset(sx, sy), Size(w * 0.4f, t))
                drawRect(Color(0xFFD9D9E0), Offset(sx, sy), Size(t, h * 0.3f))
                if (!open) drawRect(Color(0xFFD9D9E0), Offset(sx + w * 0.4f - t, sy), Size(t, h * 0.3f))
                else drawRect(Color(0xFFD9D9E0), Offset(sx + w * 0.4f - t, sy), Size(t, h * 0.14f))
                box(x, top, w * 0.64f, h * 0.6f, body)
                drawRect(Color.Black, Offset(x + w * 0.25f, top + h * 0.18f), Size(w * 0.14f, h * 0.24f))
                drawRect(if (open) accent else Px.NeedFill, Offset(x + w * 0.275f, top + h * 0.2f), Size(w * 0.09f, h * 0.2f))
            }
            Prop.SCREEN, Prop.SCREEN_OFF -> {
                val on = prop == Prop.SCREEN
                val x = w * 0.1f
                val leg = w * 0.07f
                drawRect(Color(0xFFD9D9E0), Offset(x + leg * 2, h * 0.86f), Size(leg, h * 0.14f))
                drawRect(Color(0xFFD9D9E0), Offset(x + w * 0.86f - leg * 3, h * 0.86f), Size(leg, h * 0.14f))
                box(x, h * 0.2f, w * 0.86f, h * 0.66f, body)
                drawRect(Color.Black, Offset(x + w * 0.08f, h * 0.27f), Size(w * 0.56f, h * 0.52f))
                if (on) {
                    drawRect(accent.copy(alpha = 0.85f), Offset(x + w * 0.1f, h * 0.29f), Size(w * 0.52f, h * 0.48f))
                    // Something moving on it, so it reads as a game being played.
                    val px = x + w * (0.16f + (tick % 4) * 0.09f)
                    drawRect(Color.Black, Offset(px, h * 0.55f), Size(w * 0.09f, h * 0.12f))
                    drawRect(Color.White, Offset(x + w * 0.5f, h * 0.36f), Size(w * 0.06f, h * 0.06f))
                }
                drawRect(Color(0xFFD9D9E0), Offset(x + w * 0.72f, h * 0.32f), Size(w * 0.07f, w * 0.07f))
                drawRect(Color(0xFFD9D9E0), Offset(x + w * 0.72f, h * 0.48f), Size(w * 0.07f, w * 0.07f))
            }
            Prop.CLOCK -> {
                val s = minOf(w, h) * 0.78f
                val x = (w - s) / 2
                val y = h - s - h * 0.06f
                box(x, y, s, s, Color(0xFFECE7DD))
                val c = Offset(x + s / 2, y + s / 2)
                val t = s * 0.07f
                drawRect(Color.Black, Offset(c.x - t / 2, c.y - s * 0.32f), Size(t, s * 0.34f))
                // The long hand goes round a quarter at a time.
                when (tick % 4) {
                    0 -> drawRect(Color.Black, Offset(c.x - t / 2, c.y - s * 0.36f), Size(t, s * 0.38f))
                    1 -> drawRect(Color.Black, Offset(c.x, c.y - t / 2), Size(s * 0.36f, t))
                    2 -> drawRect(Color.Black, Offset(c.x - t / 2, c.y), Size(t, s * 0.36f))
                    else -> drawRect(Color.Black, Offset(c.x - s * 0.36f, c.y - t / 2), Size(s * 0.36f, t))
                }
                drawRect(accent, Offset(c.x - t, c.y - t), Size(t * 2, t * 2))
            }
            Prop.SHELF, Prop.SHELF_EMPTY -> {
                // Two boards, and on them the games, each a cartridge with its label.
                val full = prop == Prop.SHELF
                for (row in 0..1) {
                    val y = h * (0.46f + row * 0.46f)
                    drawRect(Color.Black, Offset(w * 0.06f + b, y + b), Size(w * 0.9f, h * 0.06f))
                    drawRect(Color(0xFF8A7A66), Offset(w * 0.06f, y), Size(w * 0.9f, h * 0.06f))
                    if (full) for (i in 0..3) {
                        if (row == 1 && i == 3) continue
                        val x = w * (0.1f + i * 0.21f)
                        val tall = h * (if ((i + row) % 2 == 0) 0.34f else 0.3f)
                        drawRect(Color.Black, Offset(x, y - tall), Size(w * 0.18f, tall))
                        drawRect(if ((i + row) % 3 == 0) accent else Color(0xFF55555E), Offset(x + b * 0.5f, y - tall + b * 0.5f), Size(w * 0.18f - b, tall - b * 0.5f))
                        drawRect(Color.White, Offset(x + w * 0.04f, y - tall + h * 0.07f), Size(w * 0.1f, h * 0.1f))
                    }
                }
            }
            Prop.FILE -> {
                val x = w * 0.2f
                box(x, h * 0.08f, w * 0.6f, h * 0.84f, Color.White)
                // The folded corner, and a few lines of writing.
                drawRect(Color.Black, Offset(x + w * 0.4f, h * 0.08f), Size(w * 0.2f, h * 0.2f))
                drawRect(Color(0xFFB0B0B0), Offset(x + w * 0.43f, h * 0.11f), Size(w * 0.14f, h * 0.14f))
                for (i in 0..2) drawRect(Color(0xFF8E8E96), Offset(x + w * 0.1f, h * (0.42f + i * 0.14f)), Size(w * (if (i == 2) 0.24f else 0.4f), h * 0.06f))
                drawRect(accent, Offset(x + w * 0.1f, h * 0.2f), Size(w * 0.22f, h * 0.12f))
            }
            Prop.PC -> {
                box(w * 0.06f, h * 0.1f, w * 0.88f, h * 0.6f, body)
                drawRect(accent.copy(alpha = 0.85f), Offset(w * 0.12f, h * 0.17f), Size(w * 0.76f, h * 0.46f))
                drawRect(Color.Black, Offset(w * 0.2f, h * 0.27f), Size(w * 0.34f, h * 0.06f))
                drawRect(Color.Black, Offset(w * 0.2f, h * 0.39f), Size(w * (0.2f + (tick % 3) * 0.1f), h * 0.06f))
                drawRect(Color.Black, Offset(w * 0.42f, h * 0.7f), Size(w * 0.16f, h * 0.16f))
                drawRect(Color.Black, Offset(w * 0.24f, h * 0.86f), Size(w * 0.52f, h * 0.1f))
            }
            Prop.BATTERY -> {
                box(w * 0.12f, h * 0.36f, w * 0.68f, h * 0.5f, body)
                drawRect(Color.Black, Offset(w * 0.8f, h * 0.5f), Size(w * 0.08f, h * 0.22f))
                for (i in 0..2) drawRect(accent, Offset(w * (0.18f + i * 0.19f), h * 0.44f), Size(w * 0.15f, h * 0.34f))
            }
            Prop.BOOKS -> {
                drawRect(Color.Black, Offset(w * 0.06f + b, h * 0.92f + b), Size(w * 0.9f, h * 0.06f))
                drawRect(Color(0xFF8A7A66), Offset(w * 0.06f, h * 0.92f), Size(w * 0.9f, h * 0.06f))
                for ((i, tall) in listOf(0.62f, 0.5f, 0.7f, 0.56f, 0.64f).withIndex()) {
                    val x = w * (0.1f + i * 0.165f)
                    val top = h * (0.92f - tall)
                    drawRect(Color.Black, Offset(x, top), Size(w * 0.15f, h * tall))
                    drawRect(if (i % 2 == 0) accent else Color(0xFF55555E), Offset(x + b * 0.5f, top + b * 0.5f), Size(w * 0.15f - b, h * tall - b * 0.5f))
                    drawRect(Color.White, Offset(x + w * 0.035f, top + h * 0.08f), Size(w * 0.08f, h * 0.05f))
                }
            }
            Prop.PALETTE -> {
                box(w * 0.1f, h * 0.3f, w * 0.8f, h * 0.6f, Color(0xFFECE7DD))
                for ((i, dab) in Px.Accents.take(6).withIndex()) drawRect(dab, Offset(w * (0.2f + (i % 3) * 0.22f), h * (0.4f + (i / 3) * 0.22f)), Size(w * 0.14f, h * 0.14f))
            }
            Prop.FLOPPY -> {
                val s = minOf(w, h) * 0.8f
                val x = (w - s) / 2
                val y = h - s - h * 0.04f
                box(x, y, s, s, body)
                drawRect(Color(0xFFD9D9E0), Offset(x + s * 0.24f, y + s * 0.06f), Size(s * 0.46f, s * 0.3f))
                drawRect(Color.Black, Offset(x + s * 0.52f, y + s * 0.1f), Size(s * 0.1f, s * 0.2f))
                drawRect(accent, Offset(x + s * 0.16f, y + s * 0.52f), Size(s * 0.68f, s * 0.38f))
            }
            Prop.NOTE -> {
                val lift = if (tick % 2 == 0) 0f else -h * 0.05f
                val x = w * 0.18f
                val y = h * 0.22f + lift
                box(x, y, w * 0.66f, h * 0.5f, Color.White)
                drawRect(Color(0xFFB0B0B0), Offset(x + w * 0.1f, y + h * 0.12f), Size(w * 0.3f, h * 0.05f))
                drawRect(Color(0xFFB0B0B0), Offset(x + w * 0.1f, y + h * 0.24f), Size(w * 0.22f, h * 0.05f))
                drawRect(Color.Black, Offset(x + w * 0.44f, y + h * 0.08f), Size(w * 0.15f, h * 0.34f))
                drawRect(Px.NeedFill, Offset(x + w * 0.485f, y + h * 0.11f), Size(w * 0.06f, h * 0.17f))
                drawRect(Px.NeedFill, Offset(x + w * 0.485f, y + h * 0.32f), Size(w * 0.06f, h * 0.06f))
            }
        }
    }
}

/** What the mascot says on its stage: a box with a tail that points down at it. */
@Composable
fun StageSpeech(text: String, modifier: Modifier = Modifier, oneLine: Boolean = false) {
    val fill = if (Px.dark) Color(0xEBFFFFFF) else Px.Ink
    val ink = if (Px.dark) Color(0xFF111111) else Color.White
    Box(modifier.padding(bottom = 10.dp).drawBehind {
        // Rounded like a card (PR-SCREEN-6).
        drawRoundRect(fill, cornerRadius = androidx.compose.ui.geometry.CornerRadius(CardCorner.toPx(), CardCorner.toPx()))
        val t = 10.dp.toPx()
        drawRect(fill, Offset(t * 4.2f, size.height - t / 2), Size(t, t))
    }.padding(horizontal = 12.dp, vertical = 9.dp)) {
        Text(text, color = ink, fontFamily = BodyFont, fontSize = 22.sp, lineHeight = 23.sp, softWrap = !oneLine, maxLines = if (oneLine) 1 else Int.MAX_VALUE)
    }
}

/** How far through a run of steps the user is: one block a step, the present one long and in the accent. */
@Composable
fun StageSteps(step: Int, of: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..of) Box(
            Modifier.size(width = if (i == step) 40.dp else 16.dp, height = 12.dp)
                .pixelPanel(if (i == step) Px.Accent else if (i < step) Px.Ink else Px.Panel, shadow = false, borderWidth = 2.dp),
        )
        Text("$step of $of", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp))
    }
}

/**
 * The mascot's side of a page: the app's name, what it says, the mascot itself standing beside one
 * thing from the kit, and, in setup, how far along the user is. It has no card of its own: it stands
 * on the page, and a line down its right-hand side is its boundary.
 */
@Composable
fun Stage(mood: Mood, say: String, prop: Prop, modifier: Modifier = Modifier, step: Int? = null, of: Int = 5) {
    Column(modifier.padding(end = 14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("PIXELRELAY", color = Px.Ink, fontFamily = ArcadeFont, fontSize = 13.sp, maxLines = 1)
            Box(Modifier.size(width = 7.dp, height = 13.dp).pixelPanel(Px.Accent, shadow = false, borderWidth = 0.dp))
        }
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
            StageSpeech(say, Modifier.padding(start = 4.dp))
            Box(Modifier.fillMaxWidth().height(132.dp).drawBehind {
                // The floor.
                drawRect(if (Px.dark) Color(0x8C000000) else Px.Rim, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx()))
            }) {
                Box(Modifier.align(Alignment.BottomStart).padding(start = 22.dp, bottom = 1.dp)) { Mascot(mood, 84.dp) }
                if (prop != Prop.NONE) StageProp(prop, Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 3.dp).size(width = 112.dp, height = 122.dp))
            }
        }
        if (step != null) StageSteps(step, of)
    }
}

/**
 * A page that the mascot leads: its stage on the left third, and on the right the page's name, one
 * line saying what the page is, the page's own cards, and the buttons along the bottom. On a narrow
 * screen the mascot moves to a short band across the top. Setup's pages and the pages reached from
 * them all have this one shape.
 */
@Composable
fun StagePage(
    mood: Mood, say: String, prop: Prop, title: String, sub: String,
    step: Int? = null, of: Int = 5, icon: ImageBitmap? = null,
    /** Kept in view above the part that scrolls: where the user is, on a page that has places. */
    pinned: (@Composable () -> Unit)? = null,
    /** The way back, for a page opened from another. Inside the app's frame it is in the page's bar, with everything the footer holds (PR-SCREEN-5). */
    back: (() -> Unit)? = null,
    /** A page of setup, or the Unlock page: nothing floats over it (PR-SETUP-1), and on a nearly square screen its left column is narrower. */
    setup: Boolean = false,
    /** Kept in view under the part that scrolls: what a list comes to, at its foot. */
    under: (@Composable () -> Unit)? = null,
    footer: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (back != null && LocalFramed.current) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(CardGap)) {
            // He speaks when the page wants something or is at work; how it is otherwise is on the page itself (PR-DISKO-3).
            PageBar(title, back, icon, say = say.takeIf { mood == Mood.ALERT || mood == Mood.WORKING }, mood = mood, right = footer)
            pinned?.invoke()
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (sub.isNotEmpty()) Text(sub, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
                content()
            }
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 560.dp && maxWidth > maxHeight
        // On a nearly square screen a setup page keeps its two columns, and the left one is narrower.
        val left = if (setup && maxWidth < maxHeight * 1.5f) 0.3f else 0.34f
        val main: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(30.dp)) }
                    Text(title, color = Px.Ink, fontFamily = HeadFont, fontSize = 22.sp, lineHeight = 24.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                if (sub.isNotEmpty()) Text(sub, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
                pinned?.invoke()
                val scroll = rememberScrollState()
                Box(Modifier.weight(1f).fillMaxWidth().padding(top = 2.dp)) {
                    Column(Modifier.fillMaxSize().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
                    // More below than fits: said, so nothing under the fold is missed.
                    if (scroll.canScrollForward && !setup) Row(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).pixelPanel(Px.Accent, shadow = false, borderWidth = 2.dp, corner = ChipCorner).padding(horizontal = 8.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("MORE", color = Px.OnAccent, fontFamily = HeadFont, fontSize = 13.sp)
                        PixelIcon(PxIcon.Down, 12.dp, Px.OnAccent)
                    }
                }
                under?.invoke()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    if (back != null) PixelButton("Back", back, primary = false, icon = PxIcon.Left)
                    footer()
                }
            }
        }
        if (wide) Row(Modifier.fillMaxSize()) {
            Stage(mood, say, prop, Modifier.weight(left).fillMaxHeight(), step, of)
            // The stage's boundary: a dark line with a thin light edge.
            Box(Modifier.fillMaxHeight().width(4.dp).drawBehind { drawRect(Color.Black); drawRect(Color(0x1AFFFFFF), Offset(size.width, 0f), Size(1.5.dp.toPx(), size.height)) })
            main(Modifier.weight(1f - left).fillMaxHeight().padding(start = 26.dp))
        } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Mascot(mood, 48.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (step != null) StageSteps(step, of)
                    Text(say, color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
                }
            }
            main(Modifier.weight(1f).fillMaxWidth())
        }
    }
}

/** A row inside a setup card: a name, one line under it, and at most one thing to press. */
@Composable
fun StageRow(name: String, line: String, modifier: Modifier = Modifier, lead: (@Composable () -> Unit)? = null, lineColor: Color = Px.Dim, trail: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        lead?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp, lineHeight = 20.sp)
            if (line.isNotEmpty()) Text(line, color = lineColor, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
        }
        trail?.invoke()
    }
}

/** A card whose rows sit close together, for a page that has many of them. */
@Composable
fun StageCard(modifier: Modifier = Modifier, fill: Color = Px.Panel, border: Color = Px.Rim, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.padding(end = 4.dp, bottom = 4.dp).pixelPanel(fill, border = border).padding(horizontal = 14.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(3.dp), content = content)
}

/** A line between the rows of a card. */
@Composable
fun StageRule() {
    Box(Modifier.fillMaxWidth().height(2.dp).drawBehind { drawRect(if (Px.dark) Color(0x73000000) else Px.Rim.copy(alpha = 0.3f)) })
}

/** A small heading over a card: what the rows under it have in common. */
@Composable
fun StageLabel(text: String, color: Color = Px.Dim) {
    Text(text, color = color, fontFamily = HeadFont, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
}

/** The mark that says a row wants the user, the same as on a card (PR-SCREEN-3). */
@Composable
fun NeedMark(size: Dp = 22.dp) = PixelIcon(PxIcon.Alert, size, Px.Need)

/** The floor line a scene stands on, for scenes drawn outside [Stage]. */
fun DrawScope.floor(color: Color, thickness: Float) = drawRect(color, Offset(0f, size.height - thickness), Size(size.width, thickness))
