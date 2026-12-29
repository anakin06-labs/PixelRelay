package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anakin06labs.pixelrelay.core.Systems
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * The one look of the app (PR-SCREEN-6): every size, corner, distance and tint is named here once, and every page takes
 * it from here. Nothing is scaled down to fit its room.
 */
object Look {
    // ---- text: the handheld's own typeface, in seven sizes ----
    /** The name on the large card of Home. */
    val Large = 20.sp
    /** A game's name at the top of its details. */
    val Title = 18.sp
    /** A name on a card, and a game's name in a row. */
    val Name = 14.5.sp
    /** The first line of a save, and of what the bottom card says. */
    val Line = 13.sp
    /** Words, tabs and buttons. */
    val Body = 12.5.sp
    /** What stands under a name. */
    val Small = 12.sp
    /** The letter on a key cap. */
    val Key = 7.2.sp

    // ---- corners ----
    /** A card, and the plate its picture stands on. */
    val Card = 16.dp
    val Plate = 11.dp
    /** A row of a list, and a button. */
    val RowCorner = 11.dp
    val Button = 9.dp
    /** Something as small as a cover, a tick box or a letter. */
    val Little = 5.dp

    // ---- distances ----
    /** Between two cards, and between two rows. */
    val Gap = 10.dp
    val RowGap = 7.dp
    /** The seven rows of Settings' first page, all on one screen. Drawn for the page, they are 48 dp and more on every handheld, as a finger needs. */
    val PartHeight = 43.dp
    val PartGap = 5.75.dp
    /** A button in a game's details beside the list, the least a finger hits. */
    val SmallButton = 24.dp
    /** The height of a row in a list, and of a save with the name of its file. */
    val RowHeight = 52.dp
    val SaveHeight = 68.dp

    // ---- pictures on their plates, from a color of the picture itself ----
    /** The plate under an emulator's icon. */
    fun plate(of: Color?, dark: Boolean = Px.dark): Color = tint(of, dark, 0.70f, 0.885f, 0.38f, 0.215f, Color(0xFFDADADA), Color(0xFF3A3A3C))
    /** The plate under a game's cover: quieter, for there are many of them. */
    fun coverPlate(of: Color?, dark: Boolean = Px.dark): Color = tint(of, dark, 0.38f, 0.865f, 0.22f, 0.20f, Color(0xFFE6E4DE), Color(0xFF33302C))

    private fun tint(of: Color?, dark: Boolean, s: Float, l: Float, darkS: Float, darkL: Float, plain: Color, darkPlain: Color): Color {
        if (of == null) return if (dark) darkPlain else plain
        val hue = hue(of)
        return if (dark) Color.hsl(hue, darkS, darkL) else Color.hsl(hue, s, l)
    }

    private fun hue(c: Color): Float {
        val most = maxOf(c.red, c.green, c.blue); val span = most - minOf(c.red, c.green, c.blue)
        if (span <= 0f) return 0f
        val h = when (most) { c.red -> ((c.green - c.blue) / span) % 6f; c.green -> (c.blue - c.red) / span + 2f; else -> (c.red - c.green) / span + 4f } * 60f
        return if (h < 0) h + 360f else h
    }

    /** The colors found, by what the picture belongs to: worked out once for each picture, whatever the theme. */
    private val found = java.util.concurrent.ConcurrentHashMap<String, Found>()
    private class Found(val color: Color?)
    internal fun known(key: String): Boolean = found.containsKey(key)
    internal fun colorHere(key: String): Color? = found[key]?.color
    internal fun colorOf(key: String, picture: ImageBitmap): Color? = found.getOrPut(key) { Found(strongest(picture)) }.color

    /**
     * The color a picture is remembered by: the hue most of its colored points share, or null for a picture that is gray.
     * It looks at a few hundred points, off the screen's own thread.
     */
    internal fun strongest(picture: ImageBitmap): Color? = runCatching {
        val whole = picture.asAndroidBitmap()
        val soft = if (whole.config == android.graphics.Bitmap.Config.HARDWARE) whole.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else whole
        val few = android.graphics.Bitmap.createScaledBitmap(soft, 24, 24, true)
        val points = IntArray(24 * 24); few.getPixels(points, 0, 24, 0, 0, 24, 24)
        val weight = FloatArray(12); val red = FloatArray(12); val green = FloatArray(12); val blue = FloatArray(12)
        var seen = 0
        for (one in points) {
            if (one ushr 24 < 128) continue
            seen++
            val c = Color(one); val strong = maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue)
            if (strong < 0.12f) continue
            val at = (hue(c) / 30f).toInt().coerceIn(0, 11)
            weight[at] += strong; red[at] += c.red * strong; green[at] += c.green * strong; blue[at] += c.blue * strong
        }
        val best = weight.indices.maxByOrNull { weight[it] } ?: return@runCatching null
        // A picture with hardly any color is gray, whatever color its few points have.
        if (seen == 0 || weight.sum() / seen < 0.06f) null else Color(red[best] / weight[best], green[best] / weight[best], blue[best] / weight[best])
    }.getOrNull()

    /** The color of a console, for a game with no cover: each console has its own, and those that stand together in the list are far apart. */
    fun console(system: String): Color {
        val at = Systems.of(system)?.let(Systems.all::indexOf) ?: abs(system.lowercase().hashCode() % 97)
        return Color.hsl((108f + at * 137.5f) % 360f, 0.5f, 0.5f)
    }
}

/** The typeface of all text: the handheld's own. */
val AppFont: FontFamily = FontFamily.Default

/** The pixel typeface, for the name PixelRelay and nothing else. */
@Composable
fun WordMark(size: TextUnit = 14.sp, modifier: Modifier = Modifier, color: Color = Px.Ink) =
    Text("PIXELRELAY", color = color, fontFamily = HeadFont, fontWeight = FontWeight.Bold, fontSize = size, letterSpacing = 0.3.sp, maxLines = 1, softWrap = false, modifier = modifier)

/** Words of the app, in one of its sizes. */
@Composable
fun Words(text: String, size: TextUnit = Look.Body, modifier: Modifier = Modifier, color: Color = Px.Ink, bold: Boolean = false, lines: Int = Int.MAX_VALUE, align: TextAlign? = null) =
    Text(text, color = color, fontFamily = AppFont, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontSize = size, lineHeight = size * 1.3f, maxLines = lines, softWrap = lines > 1, textAlign = align, modifier = modifier)

/**
 * Text on one line, never cut with dots: what is too long fades at its end, and scrolls sideways while [moving], as its
 * card or row is highlighted. Its height is the same whatever it says.
 */
@Composable
fun OneLine(
    text: String, moving: Boolean, modifier: Modifier = Modifier, size: TextUnit = Look.Line, color: Color = Px.Ink, bold: Boolean = true,
    /** How the line ends where that end always stays in sight, and what is before it gives way: what tells two versions of a game apart, or a save's size. */
    keeps: String = SameName.endOf(text),
) {
    if (keeps.isEmpty() || keeps.length >= text.length || !text.endsWith(keeps)) { Line(text, moving, modifier, size, color, bold); return }
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val room = constraints.maxWidth
        val style = androidx.compose.ui.text.TextStyle(fontFamily = AppFont, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontSize = size)
        fun wide(words: String) = measure.measure(words, style, softWrap = false, maxLines = 1).size.width
        if (remember(text, room, size) { wide(text) <= room }) Line(text, moving, Modifier, size, color, bold)
        else androidx.compose.foundation.layout.Row {
            // Some of what is before it always shows. An end that is too long for that is cut down to what no other has.
            val said = remember(text, room, size) { if (wide(keeps) <= room * 7 / 10) keeps else SameName.leastOf(text).ifEmpty { keeps } }
            val end = remember(said, room, size) { minOf(wide(said) + 2, room * 85 / 100) }
            Line(text.removeSuffix(keeps), moving, Modifier.weight(1f), size, color, bold)
            Line(said, moving, with(androidx.compose.ui.platform.LocalDensity.current) { Modifier.width(end.toDp()) }, size, color, bold)
        }
    }
}

@Composable
private fun Line(text: String, moving: Boolean, modifier: Modifier, size: TextUnit, color: Color, bold: Boolean) {
    var room by remember { mutableIntStateOf(0) }
    var wide by remember(text) { mutableIntStateOf(0) }
    val cut = room in 1 until wide
    Box(modifier.onSizeChanged { room = it.width }.then(if (cut) Modifier.fadeAtEnd() else Modifier)) {
        Text(
            text, color = color, fontFamily = AppFont, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontSize = size, lineHeight = size * 1.3f, maxLines = 1, softWrap = false,
            onTextLayout = { wide = it.size.width }, modifier = Modifier.basicMarquee(iterations = if (moving) Int.MAX_VALUE else 0),
        )
    }
}

/** One line of words, whole where there is room for it, and in its [short] form where there is not. */
@Composable
fun FitWords(text: String, short: String, size: TextUnit, modifier: Modifier = Modifier, color: Color = Px.Dim, align: Alignment = Alignment.CenterStart) {
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier, contentAlignment = align) {
        val room = constraints.maxWidth
        val style = androidx.compose.ui.text.TextStyle(fontFamily = AppFont, fontSize = size)
        Words(if (short == text || remember(text, room, size) { measure.measure(text, style, softWrap = false, maxLines = 1).size.width <= room }) text else short, size, color = color, lines = 1)
    }
}

/** Fades over the last points of a line, which says that it goes on. */
internal fun Modifier.fadeAtEnd(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val soft = 18.dp.toPx().coerceAtMost(size.width / 3)
    drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - soft, size.width), Offset(size.width - soft, 0f), Size(soft, size.height), blendMode = BlendMode.DstIn)
}

/** A name on two lines, in the middle of a card: one line stands in the middle of the two, so all cards have one height. A name longer than that fades at its end, and goes by on one line while the highlight is on it. */
@Composable
fun TwoLines(text: String, moving: Boolean, modifier: Modifier = Modifier, size: TextUnit = Look.Name, color: Color = Px.Ink) {
    var cut by remember(text) { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        val keeps = SameName.endOf(text)
        // What tells it from another version has the second line for itself.
        if (cut && keeps.isNotEmpty()) androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
            OneLine(text.removeSuffix(keeps), moving, size = size, color = color); OneLine(keeps.trim(), moving, size = size, color = color)
        } else if (cut && moving) OneLine(text, true, size = size, color = color)
        else Text(
            text, color = color, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = size, lineHeight = size * 1.28f, maxLines = 2, textAlign = TextAlign.Center,
            onTextLayout = { cut = it.hasVisualOverflow },
            modifier = if (!cut) Modifier else Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                val half = this.size.height / 2
                drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), this.size.width * 0.6f, this.size.width), Offset(0f, half), Size(this.size.width, half), blendMode = BlendMode.DstIn)
            },
        )
    }
}

/** The soft shadow under a card in the light theme: a few flat shapes, which cost nothing to draw again. The dark theme has none. */
internal fun DrawScope.softShadow(corner: Float, strength: Float = 1f, top: Float = 0f) {
    if (Px.dark) return
    for (ring in 3 downTo 1) {
        val out = ring * 0.7.dp.toPx(); val down = 1.dp.toPx()
        drawRoundRect(Color.Black.copy(alpha = 0.032f * strength), Offset(-out, top + down - out * 0.6f), Size(size.width + out * 2, size.height - top + out * 1.6f), CornerRadius(corner + out))
    }
}

/** A picture and the color its plate has. The picture that is known already is there in the first frame, and nothing goes blank. */
@Composable
internal fun rememberTint(key: String?, picture: ImageBitmap?): Color? {
    val color by produceState(key?.let(Look::colorHere), key, picture) {
        value = if (key == null || picture == null) null else if (Look.known(key)) Look.colorHere(key) else withContext(Dispatchers.Default) { Look.colorOf(key, picture) }
    }
    return color
}

/** An emulator's icon as it stands on its plate: its corners rounded, with a little shadow. */
@Composable
internal fun EmulatorIcon(icon: ImageBitmap?, size: Dp, modifier: Modifier = Modifier, shadow: Boolean = true, /** Without its colors: the emulator is not installed. */ gray: Boolean = false) {
    val round = size * 0.22f
    Box(modifier.size(size).drawBehind { if (shadow && !Px.dark) for (ring in 1..3) { val out = ring * 1.2.dp.toPx(); drawRoundRect(Color.Black.copy(alpha = 0.035f), Offset(-out, 2.dp.toPx() - out), Size(this.size.width + out * 2, this.size.height + out * 2), CornerRadius(round.toPx() + out)) } }, contentAlignment = Alignment.Center) {
        if (icon != null) Image(icon, contentDescription = null, colorFilter = if (gray) NoColor else null, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(round)), filterQuality = FilterQuality.Medium)
        else Box(Modifier.fillMaxSize().drawBehind { drawRoundRect(Px.Card, cornerRadius = CornerRadius(round.toPx())) }, contentAlignment = Alignment.Center) { PixelIcon(PxIcon.Pad, size * 0.55f, Px.Dim) }
    }
}

private val NoColor = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) })

// ---- the small pictures of consoles, for a game with no cover ----

private val PICTURE_DISC = listOf(
    "....XXXX....", "..XXLLLLXX..", ".XLLLMMMLLX.", ".XLLMMMMMLX.", "XLLMMXXMMLLX", "XLLMXCCXMLLX",
    "XLLMXCCXMLLX", "XLLMMXXMMLLX", ".XLMMMMMLLX.", ".XLLMMMLLLX.", "..XXLLLLXX..", "....XXXX....",
)
private val PICTURE_CART = listOf(
    ".XXXXXXXXXX.", "XMMMMMMMMMMX", "XMLMLMLMLMMX", "XMMMMMMMMMMX", "XMCCCCCCCCMX", "XMCLLLLLLCMX",
    "XMCLCCCCLCMX", "XMCLLLLLLCMX", "XMCCCCCCCCMX", "XMMMMMMMMMMX", "XXXMMMMMMXXX", "..XXXXXXXX..",
)
private val PICTURE_CARD = listOf(
    "..XXXXXXXX..", ".XMMMMMMMMX.", ".XMLMLMLMMX.", ".XMMMMMMMMX.", ".XCCCCCCCCX.", ".XCLLLLLLCX.",
    ".XCLCCCCLCX.", ".XCLLLLLLCX.", ".XCCCCCCCCX.", ".XMMMMMMMMX.", ".XMMMMMMMMX.", ".XXXXXXXXXX.",
)
private val PICTURE_POCKET = listOf(
    "..XXXXXXXX..", ".XMMMMMMMMX.", ".XMXXXXXXMX.", ".XMXLLLLXMX.", ".XMXLCCLXMX.", ".XMXLLLLXMX.",
    ".XMXXXXXXMX.", ".XMMMMMMMMX.", ".XMMXMMMCMX.", ".XMXXXMCMMX.", ".XMMXMMMMMX.", "..XXXXXXXX..",
)

/** Which small picture a console has: a pocket console, a flat game card, a disc, or a cartridge. */
internal fun consolePicture(system: String): List<String> {
    val known = Systems.of(system)
    return when {
        known?.id in setOf("gb", "gbc", "gba", "gamegear", "lynx", "neo-geo-pocket", "neo-geo-pocket-color", "wonderswan", "wonderswan-color") -> PICTURE_POCKET
        known?.id in setOf("nds", "3ds", "switch", "psvita") -> PICTURE_CARD
        known?.disc == true -> PICTURE_DISC
        else -> PICTURE_CART
    }
}

/**
 * The face of a game that has no cover: a sheet in the console's own color with the console's small pixel picture in the
 * middle. It is as finished as a cover, because most games have none.
 */
@Composable
internal fun ConsoleFace(system: String, modifier: Modifier = Modifier) {
    val picture = remember(system) { consolePicture(system) }
    val seed = remember(system) { Look.console(system) }
    Canvas(modifier) { consoleFace(picture, seed) }
}

private fun DrawScope.consoleFace(picture: List<String>, seed: Color) {
    val dark = Px.dark
    drawRect(androidx.compose.ui.graphics.lerp(Look.coverPlate(seed, dark), Color.White, if (dark) 0.07f else 0.45f))
    val edge = androidx.compose.ui.graphics.lerp(seed, Color.Black, 0.55f); val body = androidx.compose.ui.graphics.lerp(seed, if (dark) Color.Black else Color.White, 0.25f)
    val light = androidx.compose.ui.graphics.lerp(seed, Color.White, 0.8f)
    // Whole points only, so that the picture is as sharp as Disko.
    val cell = kotlin.math.floor(minOf(size.width * 0.62f, size.height * 0.5f) / 12f).coerceAtLeast(1f)
    val left = kotlin.math.floor((size.width - cell * 12) / 2); val top = kotlin.math.floor((size.height - cell * picture.size) / 2)
    picture.forEachIndexed { y, row -> row.forEachIndexed { x, c ->
        val color = when (c) { 'X' -> edge; 'M' -> body; 'L' -> light; 'C' -> seed; else -> null }
        if (color != null) drawRect(color, Offset(left + x * cell, top + y * cell), Size(cell, cell))
    } }
}

/** The same face drawn on Android's own [canvas], [wide] by [high] pixels, for Disko's bubble, which is outside the app's pages. */
internal fun drawConsoleFace(canvas: android.graphics.Canvas, system: String, wide: Int, high: Int) =
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(canvas), Size(wide.toFloat(), high.toFloat())) {
        consoleFace(consolePicture(system), Look.console(system))
    }

// ---- a game's cover on its plate ----

/** A game's cover as the pages draw it: the picture, or the console's own face where the server has none. */
internal class Picture(val image: ImageBitmap?, /** The server has one that has not come yet: the plate stands plain until it does. */ val coming: Boolean, val system: String, private val tint: Color?) {
    /** The plate under it: a soft tint of the cover's own color, or of the console's where there is no cover. */
    fun plate(): Color = Look.coverPlate(if (image != null) tint else Look.console(system))
}

/** Reads a game's cover, off the screen's own thread. One that is known already is there in the first frame. */
@Composable
internal fun rememberPicture(engine: Engine, entry: Entry?, system: String): Picture {
    val here = entry?.let { engine.library.coverHere(it) }
    val image by produceState(here, entry?.key, entry?.game?.rom?.cover) {
        value = if (entry == null) null else engine.library.coverHere(entry) ?: withContext(Dispatchers.IO) { runCatching { engine.library.cover(entry)?.also { Look.colorOf("cover:" + entry.key, it) } }.getOrNull() }
    }
    var asked by remember(entry?.key) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(entry?.key) { if (entry != null && engine.library.coverToCome(entry)) { kotlinx.coroutines.delay(1_500); asked = true } }
    val tint = rememberTint(entry?.let { "cover:" + it.key }, image)
    return Picture(image, image == null && !asked && entry != null && engine.library.coverToCome(entry), system, tint)
}

/**
 * A game's picture in a room of [wide] by [high]: the whole cover in its own proportion, or the console's face. A cover that
 * comes later fades in, and nothing beside it moves.
 */
@Composable
internal fun GamePicture(picture: Picture, wide: Dp, high: Dp, modifier: Modifier = Modifier, corner: Dp = Look.Little, dimmed: Boolean = false, /** It fills the room, and what is over at its edges is not shown. */ fill: Boolean = false) {
    val first = remember(picture.system) { !picture.coming }
    val shown by androidx.compose.animation.core.animateFloatAsState(if (picture.coming) 0f else 1f, androidx.compose.animation.core.tween(180), label = "cover")
    val image = picture.image
    val part = if (fill) wide / high else if (image == null || image.height == 0) 0.745f else image.width / image.height.toFloat()
    val w = if (wide / high > part) high * part else wide; val h = if (wide / high > part) high else wide / part
    Box(modifier.size(wide, high).graphicsLayer { alpha = (if (first) 1f else shown) * (if (dimmed) 0.55f else 1f) }, contentAlignment = Alignment.Center) {
        if (!picture.coming) Box(
            Modifier.size(w, h).drawBehind { if (!Px.dark) for (ring in 1..3) { val out = ring * 0.9.dp.toPx(); drawRoundRect(Color.Black.copy(alpha = 0.04f), Offset(-out, 1.dp.toPx() - out), Size(size.width + out * 2, size.height + out * 2), CornerRadius(corner.toPx() + out)) } }
                .clip(RoundedCornerShape(corner)),
        ) { if (image != null) Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = if (fill) ContentScale.Crop else ContentScale.FillBounds, filterQuality = FilterQuality.Medium) else ConsoleFace(picture.system, Modifier.fillMaxSize()) }
    }
}

/** The cover beside a game's details: a place of one size, tinted like the plate of its card, with the whole cover in it. */
@Composable
internal fun GameFace(engine: Engine, entry: Entry?, system: String, wide: Dp, high: Dp, dimmed: Boolean = false) {
    val picture = rememberPicture(engine, entry, system)
    val plate = if (dimmed) Look.coverPlate(null) else picture.plate()
    Box(Modifier.size(wide, high).clip(RoundedCornerShape(Look.Gap)).drawBehind { drawRect(plate) }, contentAlignment = Alignment.Center) {
        // A cover of about the place's own proportion fills it. A square or a wide one stands whole in it.
        val image = picture.image
        val fills = image == null || kotlin.math.abs(image.width / image.height.coerceAtLeast(1).toFloat() - wide / high) < 0.06f
        if (fills) GamePicture(picture, wide, high, corner = Look.Gap, dimmed = dimmed, fill = true) else GamePicture(picture, wide - 10.dp, high - 10.dp, dimmed = dimmed)
    }
}
