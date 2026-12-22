package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Reads the theme and the accent the user chose. Called once, before anything is drawn. */
fun Px.load(store: Store) {
    dark = !store.flag("themeLight")
    store.text("accent")?.toLongOrNull()?.let { picked = Color(it.toInt()) }
}

fun Px.choose(store: Store, light: Boolean = !dark, colour: Color = picked) {
    dark = !light
    picked = colour
    store.setFlag("themeLight", light)
    store.setText("accent", colour.toArgb().toString())
}

/**
 * What the glass sits on: two soft glows on the plain background, one in the colour of the game last
 * played and one in the accent. They are plain gradients, drawn once, so the panels above need no blur.
 */
@Composable
fun Backdrop() {
    // With no cover to take a colour from, the left glow is the accent again, but fainter, so the page is not all one colour.
    val left = Color(0xFFFF9628)
    val right = Px.Accent
    val strength = if (Px.dark) 1f else 0.7f
    val stage = Px.stage > 0 && Px.dark
    Box(Modifier.fillMaxSize().drawBehind {
        // A page the mascot leads: one light across the whole page, warm and lit on the mascot's side, falling to black on the other.
        if (stage) {
            drawRect(Brush.horizontalGradient(0f to Color(0xFF403D35), 0.24f to Color(0xFF2E2B25), 0.5f to Color(0xFF191713), 0.76f to Color(0xFF0A0908), 1f to Color(0xFF020202)))
            return@drawBehind
        }
        // Warm (R107): a dark warm page, the accent glowing up from the bottom right, and a fainter warmth at the top left.
        drawRect(Px.Bg)
        val corner = Offset(size.width, size.height)
        drawRect(Brush.radialGradient(0f to right.copy(alpha = 0.42f * strength), 0.55f to right.copy(alpha = 0.10f * strength), 1f to Color.Transparent, center = corner, radius = size.width * 0.75f))
        drawRect(Brush.radialGradient(listOf(left.copy(alpha = 0.14f * strength), Color.Transparent), Offset.Zero, size.width * 0.5f))
    })
}

/** One colour that stands for a picture: its average, a little stronger, so a pale cover still glows. */
fun tintOf(picture: ImageBitmap): Color? = runCatching {
    val one = android.graphics.Bitmap.createScaledBitmap(picture.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false), 1, 1, true)
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(one.getPixel(0, 0), hsv)
    hsv[1] = (hsv[1] * 1.6f).coerceAtMost(1f)
    hsv[2] = hsv[2].coerceIn(0.45f, 0.9f)
    Color(android.graphics.Color.HSVToColor(hsv))
}.getOrNull()

/**
 * The mascot's own progress bar, carried over its head like a character's in a game. With a known end
 * it fills; with none, one lit block keeps travelling. It belongs to the mascot, not to the screen, so
 * it looks the same wherever the mascot is working.
 */
@Composable
fun MascotBar(fraction: Float?, width: Dp) {
    var at by remember { mutableIntStateOf(0) }
    LaunchedEffect(fraction == null) { while (fraction == null) { delay(140); at = (at + 1) % 6 } }
    Canvas(Modifier.size(width, width * 0.22f)) {
        drawRect(Color.Black)
        val pad = size.height * 0.2f
        val gap = pad * 0.6f
        val cell = (size.width - pad * 2 - gap * 5) / 6
        val lit = fraction?.let { (it.coerceIn(0f, 1f) * 6).toInt().coerceAtLeast(1) }
        for (i in 0 until 6) {
            val on = if (lit != null) i < lit else i == at || i == (at + 5) % 6
            drawRect(if (on) Px.Accent else Color(0xFF444444), Offset(pad + i * (cell + gap), pad), Size(cell, size.height - pad * 2))
        }
    }
}

/**
 * Where the mascot lives: a corner of the home screen's top card. Left alone it sits at a small
 * television and plays the game last played, whose cover is on the screen. When there is work it
 * puts the controller down, gets up and walks the floor to and fro with its parcel, its bar over its
 * head; when something wants the user it turns and hops; when sync is paused or the server is away it
 * sleeps where it sat.
 */
@Composable
fun MascotAtHome(mood: Mood, cover: ImageBitmap?, fraction: Float?, modifier: Modifier = Modifier) {
    val working = mood == Mood.WORKING || mood == Mood.CARRY
    val playing = mood == Mood.PLAY
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(playing) { while (playing) { delay(420); tick++ } }
    // Its walk: one step each time its feet move, along the floor and back, turned the way it goes.
    var walk by remember { mutableIntStateOf(0) }
    LaunchedEffect(working) { walk = 0; while (working) { delay(160); walk++ } }
    val leg = 40
    val back = working && (walk / leg) % 2 == 1
    val along = if (!working) 0 else if (back) leg - walk % leg else walk % leg
    val line = Color.White.copy(alpha = if (Px.dark) 0.55f else 1f)
    val edge = if (Px.dark) line else Px.Ink
    Box(modifier.size(width = 196.dp, height = 112.dp)) {
        // The floor it all stands on.
        Box(Modifier.align(Alignment.BottomStart).width(196.dp).height(3.dp).drawBehind { drawRect(Px.PanelHi) })
        // The television, its legs, and the game on its screen.
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 12.dp).size(width = 92.dp, height = 68.dp).drawBehind {
            // The screen's light, falling toward the player.
            if (!working && mood != Mood.ASLEEP) drawRect(Brush.radialGradient(listOf(Px.Accent.copy(alpha = 0.28f), Color.Transparent), Offset(-size.width * 0.1f, size.height * 0.6f), size.width * 0.9f), Offset(-size.width, -size.height * 0.4f), Size(size.width * 1.6f, size.height * 1.8f))
            val leg = 6.dp.toPx()
            drawRect(edge, Offset(leg * 1.6f, size.height), Size(leg, leg * 1.6f))
            drawRect(edge, Offset(size.width - leg * 2.6f, size.height), Size(leg, leg * 1.6f))
            drawRect(Color(0xFF26262B))
            val b = 3.dp.toPx()
            drawRect(edge, Offset(b / 2, b / 2), Size(size.width - b, size.height - b), style = androidx.compose.ui.graphics.drawscope.Stroke(b))
            val knob = 7.dp.toPx()
            drawRect(line, Offset(size.width - knob * 2f, knob * 1.2f), Size(knob, knob))
            drawRect(line, Offset(size.width - knob * 2f, knob * 3f), Size(knob, knob))
        }) {
            Box(Modifier.padding(start = 7.dp, top = 7.dp).size(width = 62.dp, height = 54.dp).drawBehind { drawRect(Color.Black) }.padding(2.dp)) {
                if (cover != null && mood != Mood.ASLEEP) Image(cover, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
                // A game with no picture still gives it something to play.
                else if (mood != Mood.ASLEEP) PixelIcon(PxIcon.Pad, 30.dp, Px.Accent, Modifier.align(Alignment.Center))
            }
        }
        // The controller and its lead, only while it plays. A thumb goes down now and then.
        if (playing) Box(Modifier.align(Alignment.BottomStart).offset(x = 62.dp, y = if (tick % 3 == 0) (-13).dp else (-14).dp).size(width = 30.dp, height = 12.dp).drawBehind {
            drawRect(Color.Black, Offset(size.width * 0.7f, size.height * 0.35f), Size(size.width * 0.5f, size.height * 0.25f))
            drawRect(Color.Black, size = Size(size.width * 0.72f, size.height))
            val i = size.height * 0.2f
            drawRect(Color(0xFFD9D9E0), Offset(i, i), Size(size.width * 0.72f - i * 2, size.height - i * 2))
        })
        Box(Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = if (playing) 0.dp else 3.dp).offset(x = (along * 3).dp)) {
            Mascot(mood, 54.dp, Modifier.graphicsLayer { scaleX = if (back) -1f else 1f })
            if (working) Box(Modifier.align(Alignment.TopCenter).offset(y = (-14).dp)) { MascotBar(fraction, 46.dp) }
        }
    }
}

/** What the mascot says: one short sentence in a box with a tail that points at it. */
@Composable
fun Speech(text: String, modifier: Modifier = Modifier, left: Boolean = false) {
    val fill = if (Px.dark) Color(0xEBFFFFFF) else Px.Ink
    val ink = if (Px.dark) Color(0xFF111111) else Color.White
    // The tail points at the mascot: out of the right side, or the left when it stands on that side.
    Box(modifier.padding(start = if (left) 10.dp else 0.dp, end = if (left) 0.dp else 10.dp).drawBehind {
        drawRect(fill)
        val t = 10.dp.toPx()
        if (left) drawRect(fill, Offset(-t, size.height / 2 - t / 2), Size(t, t))
        else drawRect(fill, Offset(size.width, size.height - t * 2.2f), Size(t, t))
    }.padding(horizontal = 12.dp, vertical = 9.dp)) {
        Text(text, color = ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
    }
}
