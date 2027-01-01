package io.github.anakin06labs.pixelrelay.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * The app's own icons (PR-SCREEN-3): rounded, drawn for it on a 24 by 24 grid. They are modern on
 * purpose, beside Disko, because an icon is read at a glance and at a small size.
 */

/** One piece of an icon: a shape that is filled, or a line of a width. One that is [cut] is taken out of what is under it. */
class Piece(val path: String, val line: Float?, val cut: Boolean) {
    val shape: Path by lazy { PathParser().parsePathString(path).toPath() }
}

private fun fill(path: String) = Piece(path, null, false)
private fun line(width: Double, path: String) = Piece(path, width.toFloat(), false)
private fun cut(path: String) = Piece(path, null, true)
private fun cutLine(width: Double, path: String) = Piece(path, width.toFloat(), true)
private fun round(x: Double, y: Double, r: Double) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"
private fun box(x: Double, y: Double, w: Double, h: Double, r: Double) =
    "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z"

/** Eight teeth round a wheel. */
private fun wheel(): String = buildString {
    for (tooth in 0 until 8) for ((step, at) in listOf(7.4 to -.27, 10.0 to -.17, 10.0 to .17, 7.4 to .27).withIndex()) {
        val angle = tooth * Math.PI / 4 + at.second
        append(if (tooth == 0 && step == 0) "M" else "L").append(12 + at.first * Math.cos(angle)).append(' ').append(12 + at.first * Math.sin(angle))
    }
    append('Z')
}

private const val CLOUD = "M7 19a5 5 0 0 1-.6-9.96A6.5 6.5 0 0 1 18.9 10.6 4.25 4.25 0 0 1 18 19z"

enum class PxIcon(vararg val pieces: Piece) {
    // ---- how a save stands (PR-SCREEN-3) ----
    Synced(fill(round(12.0, 12.0, 10.0)), cutLine(2.7, "M7.4 12.4l3.2 3.2 6-6.4")),
    Sync(line(2.7, "M19.6 10.2A8 8 0 0 0 5.4 7.6M4.4 13.8a8 8 0 0 0 14.2 2.6"), line(2.7, "M4.6 3.4v5h5M19.4 20.6v-5h-5")),
    Off(fill(CLOUD), cutLine(5.4, "M4 3.6l16.6 17"), line(2.3, "M4 3.6l16.6 17")),
    Alert(fill(round(12.0, 12.0, 10.0)), cutLine(2.7, "M12 6.8v5.8"), cut(round(12.0, 16.7, 1.6))),
    // ---- what the user keeps ----
    Save(line(2.0, "M5.4 3.6h10.4l4.6 4.6v10.4a1.8 1.8 0 0 1-1.8 1.8H5.4a1.8 1.8 0 0 1-1.8-1.8V5.4a1.8 1.8 0 0 1 1.8-1.8z"), line(1.9, "M7.8 3.8v4.4h6.4V3.8"), line(1.9, round(12.0, 14.2, 2.4))),
    /** A save state: a spot in the game that was marked to go back to. */
    State(fill("M7 3h10a2 2 0 0 1 2 2v15.1a.9.9 0 0 1-1.4.75L12 17l-5.6 3.85A.9.9 0 0 1 5 20.1V5a2 2 0 0 1 2-2z")),
    Pad(
        fill("M7.2 6.6h9.6a5 5 0 0 1 4.95 4.3l.75 5a2.75 2.75 0 0 1-4.85 2.15L15.3 15.2H8.7l-2.35 2.85A2.75 2.75 0 0 1 1.5 15.9l.75-5A5 5 0 0 1 7.2 6.6z"),
        cutLine(1.7, "M8 8.8v4.2M5.9 10.9h4.2"), cut(round(15.0, 12.0, 1.15)), cut(round(17.4, 9.8, 1.15)),
    ),
    Disc(fill(round(12.0, 12.0, 10.0)), cut(round(12.0, 12.0, 3.0)), cutLine(1.5, "M6.4 12A5.6 5.6 0 0 1 12 6.4")),
    Cart(fill("M6 2.6h12a2 2 0 0 1 2 2v14.8a2 2 0 0 1-2 2h-2.2v-2.2H8.2v2.2H6a2 2 0 0 1-2-2V4.6a2 2 0 0 1 2-2z"), cut(box(7.0, 5.6, 10.0, 7.6, 1.0))),
    Card(fill("M6 3h8.6L20 8.4V19a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z"), cutLine(1.7, "M8 6.2v3M11 6.2v3M14 6.6v2.6")),
    /** The storage a folder is on, beside its way: the SD card, and the device's own. */
    InCard(line(2.0, "M7 3h7.5L19 7.5V20a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z"), line(2.0, "M9.5 6.5v3M12.5 6.5v3")),
    InDevice(line(2.0, box(2.0, 6.5, 20.0, 11.0, 3.5)), line(1.8, box(8.0, 9.2, 8.0, 5.6, 0.8)), line(1.8, "M5 10.6v2.8M19 12h.01")),
    // ---- the sections, and what is on a page ----
    Grid(line(2.0, box(3.4, 3.4, 6.6, 6.6, 1.4)), line(2.0, box(14.0, 3.4, 6.6, 6.6, 1.4)), line(2.0, box(3.4, 14.0, 6.6, 6.6, 1.4)), line(2.0, box(14.0, 14.0, 6.6, 6.6, 1.4))),
    Server(fill(box(2.5, 3.6, 19.0, 7.4, 2.2)), fill(box(2.5, 13.0, 19.0, 7.4, 2.2)), cut(round(6.8, 7.3, 1.4)), cut(round(6.8, 16.7, 1.4))),
    Pc(fill(box(1.8, 3.6, 20.4, 13.4, 2.4)), cut(box(4.2, 6.0, 15.6, 8.6, 0.9)), fill(box(9.6, 16.6, 4.8, 2.8, 0.2)), fill(box(7.0, 19.0, 10.0, 2.2, 1.0))),
    Clock(fill(round(12.0, 12.0, 9.6)), cutLine(2.4, "M12 6.6V12l3.6 2.4")),
    Web(fill(round(12.0, 12.0, 9.8)), cutLine(1.7, "M2.2 12h19.6M12 2.2c-5 5.2-5 14.4 0 19.6M12 2.2c5 5.2 5 14.4 0 19.6")),
    Gear(line(1.9, wheel()), line(2.0, round(12.0, 12.0, 3.1))),
    Search(line(2.2, round(10.6, 10.6, 6.6)), line(2.2, "M15.6 15.6l5 5")),
    Folder(fill("M4 4.6h5.2a2 2 0 0 1 1.5.68L12.2 7H20a2 2 0 0 1 2 2v8.6a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2v-11a2 2 0 0 1 2-2z")),
    Handheld(fill(box(1.6, 5.4, 20.8, 13.2, 3.4)), cut(box(7.0, 7.8, 10.0, 8.4, 1.0)), cut(round(4.4, 12.0, 1.2)), cut(round(19.6, 12.0, 1.2))),
    Home(fill("M10.7 3.5a2 2 0 0 1 2.6 0l7 6A2 2 0 0 1 21 11v8a2 2 0 0 1-2 2h-4.4v-5.4H9.4V21H5a2 2 0 0 1-2-2v-8a2 2 0 0 1 .7-1.5z")),
    // ---- what can be done ----
    Left(line(2.2, "M20 12H4.6M11.2 5.2L4.4 12l6.8 6.8")),
    Right(line(3.0, "M9 5l7 7-7 7")),
    Down(line(3.0, "M5 9l7 7 7-7")),
    Restore(line(2.7, "M4.6 8.6A8.4 8.4 0 1 1 3.6 12.6"), line(2.7, "M4 3.6v5.4h5.4M12 7.6V12l3 2")),
    Download(line(2.9, "M12 3.6v11M6.8 9.8l5.2 5.2 5.2-5.2M4.4 20.2h15.2")),
    Upload(line(2.9, "M12 15.4v-11M6.8 9.2L12 4l5.2 5.2M4.4 20.2h15.2")),
    Trash(fill("M5.6 8h12.8l-.9 11.2A2 2 0 0 1 15.5 21h-7a2 2 0 0 1-2-1.8z"), line(2.5, "M4.2 5.6h15.6M9.6 3.4h4.8"), cutLine(1.7, "M10 11.6v5.6M14 11.6v5.6")),
    Sort(line(2.2, "M4 6.2h16M4 12h11M4 17.8h6")),
    Filter(line(2.9, "M3.6 6.4h16.8M7 12h10M10.4 17.6h3.2")),
    Queue(fill(round(4.6, 6.0, 1.9)), fill(round(4.6, 12.0, 1.9)), fill(round(4.6, 18.0, 1.9)), line(2.9, "M10 6h10.4M10 12h10.4M10 18h10.4")),
    Plus(line(3.2, "M12 4.6v14.8M4.6 12h14.8")),
    Check(line(3.4, "M4.8 12.8l4.7 4.7L19.4 7.2")),
    Play(fill("M8.2 5.3v13.4a1 1 0 0 0 1.52.86l10.9-6.7a1 1 0 0 0 0-1.72L9.72 4.44A1 1 0 0 0 8.2 5.3z")),
    Pause(fill(box(5.4, 4.0, 4.8, 16.0, 1.6)), fill(box(13.8, 4.0, 4.8, 16.0, 1.6))),
    /** Seen, or not. */
    Eye(line(2.2, "M2.4 12S5.8 5.6 12 5.6 21.6 12 21.6 12 18.2 18.4 12 18.4 2.4 12 2.4 12z"), line(2.2, round(12.0, 12.0, 2.7))),
    /** One side or the other. */
    Sides(line(2.4, "M7.6 7.2L2.9 12l4.7 4.8M16.4 7.2l4.7 4.8-4.7 4.8M3.2 12h17.6")),
    /** Larger and smaller. */
    Grow(line(2.4, "M14 4h6v6M10 20H4v-6M20 4l-6.6 6.6M4 20l6.6-6.6")),
    /** Half see-through. */
    Half(line(2.2, round(12.0, 12.0, 8.8)), fill("M12 3.2a8.8 8.8 0 0 1 0 17.6z")),
    // ---- the device ----
    Bell(fill("M12 2.6a6.6 6.6 0 0 1 6.6 6.6v4.2l1.7 2.9a1 1 0 0 1-.86 1.5H4.56a1 1 0 0 1-.86-1.5l1.7-2.9V9.2A6.6 6.6 0 0 1 12 2.6z"), line(2.4, "M10 20.8h4")),
    Battery(fill(box(2.0, 6.4, 17.4, 11.2, 2.6)), line(2.6, "M21.6 10.6v2.8"), cut(box(11.4, 8.8, 5.6, 6.4, 1.0))),
    Key(fill(round(7.4, 12.0, 5.2)), line(2.9, "M11 12h10M20.2 12v4M16 12v3"), cut(round(7.4, 12.0, 2.0))),
    Wifi(line(2.9, "M2.8 9.4a13.4 13.4 0 0 1 18.4 0M6.6 13.6a7.8 7.8 0 0 1 10.8 0"), fill(round(12.0, 18.0, 2.1))),
    Question(fill(round(12.0, 12.0, 10.0)), cutLine(2.4, "M9.2 9.6a2.9 2.9 0 1 1 4.4 2.5c-1 .6-1.6 1-1.6 2"), cut(round(12.0, 17.3, 1.5))),
    /** What the app is: the page About. */
    Info(fill(round(12.0, 12.0, 10.0)), cutLine(2.6, "M12 11.2v5.6"), cut(round(12.0, 7.3, 1.5))),
    /** Out through a door. */
    SignOut(line(2.4, "M13.6 7.6V5.8a2 2 0 0 0-2-2H5.8a2 2 0 0 0-2 2v12.4a2 2 0 0 0 2 2h5.8a2 2 0 0 0 2-2v-1.8M9.4 12h11.2M17 8.2l3.8 3.8-3.8 3.8")),
    Warn(fill("M10.2 3.9a2.1 2.1 0 0 1 3.6 0l8 13.9a2.1 2.1 0 0 1-1.8 3.2H4a2.1 2.1 0 0 1-1.8-3.2z"), cutLine(2.5, "M12 9v4.4"), cut(round(12.0, 17.2, 1.5))),
    // ---- what stands inside a mark's circle (PR-SCREEN-3) ----
    Lock(fill(box(4.6, 10.2, 14.8, 10.6, 2.6)), line(2.7, "M8 10.2V7.6a4 4 0 0 1 8 0v2.6")),
    /** An open lock: the handheld was unlocked. */
    LockOpen(fill(box(4.6, 10.2, 14.8, 10.6, 2.6)), line(2.7, "M8 10.2V7.6a4 4 0 0 1 7.7-1.5")),
    /** A core of RetroArch's: a chip. */
    Core(fill(box(6.0, 6.0, 12.0, 12.0, 2.4)), line(2.2, "M9.4 2.8v3.2M14.6 2.8v3.2M9.4 18v3.2M14.6 18v3.2M2.8 9.4h3.2M2.8 14.6h3.2M18 9.4h3.2M18 14.6h3.2"), cut(box(9.6, 9.6, 4.8, 4.8, 1.0))),
    /** No Wi-Fi: the waves, struck through. */
    WifiOff(line(2.9, "M2.8 9.4a13.4 13.4 0 0 1 18.4 0M6.6 13.6a7.8 7.8 0 0 1 10.8 0"), fill(round(12.0, 18.0, 2.1)), line(2.5, "M4.2 3.8l15.8 16.6")),
    /** An app that is not there: its install arrow, struck through. */
    NoApp(line(2.7, "M12 4v9.6M7.6 9.6l4.4 4.4 4.4-4.4M5.2 19.4h13.6"), cutLine(5.2, "M4.4 4l15.4 16"), line(2.4, "M4.4 4l15.4 16")),
    Hourglass(line(2.4, "M6.6 3.6h10.8M6.6 20.4h10.8M7.8 3.6c0 4.4 4.2 5.4 4.2 8.4s-4.2 4-4.2 8.4M16.2 3.6c0 4.4-4.2 5.4-4.2 8.4s4.2 4 4.2 8.4")),
    ArrowUp(line(3.1, "M12 19.6V5M5.6 11.4L12 5l6.4 6.4")),
    ArrowDown(line(3.1, "M12 4.4V19M5.6 12.6L12 19l6.4-6.4")),
    Bang(line(3.3, "M12 4.6v8.8"), fill(round(12.0, 18.6, 2.0))),
    Cross(line(3.0, "M6.2 6.2l11.6 11.6M17.8 6.2L6.2 17.8")),
    // ---- the two views of Home ----
    Carousel(line(2.0, box(7.4, 4.0, 9.2, 16.0, 1.6)), line(2.0, "M3.2 7.4v9.2M20.8 7.4v9.2")),
    // ---- the rows of setup ----
    Chat(fill("M5 3.6h14a2.6 2.6 0 0 1 2.6 2.6v8.4a2.6 2.6 0 0 1-2.6 2.6h-6.4l-4.9 3.9v-3.9H5a2.6 2.6 0 0 1-2.6-2.6V6.2A2.6 2.6 0 0 1 5 3.6z")),
    Pulse(line(2.7, "M2.6 12.4h4.2l2.6-7 4.4 13.6 2.9-6.6h4.7")),
    Moon(fill("M20.6 14.6A9 9 0 1 1 9.4 3.4a7.2 7.2 0 0 0 11.2 11.2z")),
    Palette(fill("M12 2.6a9.4 9.4 0 0 0 0 18.8c1.5 0 2.3-1 2.3-2.1 0-1.3-1-1.7-1-2.8 0-1 .8-1.8 1.9-1.8h2.3a3.9 3.9 0 0 0 3.9-3.9c0-4.6-4.2-8.2-9.4-8.2z"), cut(round(7.6, 11.2, 1.4)), cut(round(10.6, 7.2, 1.4)), cut(round(15.4, 7.6, 1.4))),
    Link(line(2.7, "M10 14a4.2 4.2 0 0 0 5.9 0l3.2-3.2a4.2 4.2 0 0 0-5.9-5.9l-1.1 1.1"), line(2.7, "M14 10a4.2 4.2 0 0 0-5.9 0l-3.2 3.2a4.2 4.2 0 0 0 5.9 5.9l1.1-1.1")),
    Terminal(fill(box(2.4, 4.0, 19.2, 16.0, 2.6)), cutLine(2.2, "M6.6 9.2l3.2 2.8-3.2 2.8M12.4 15.2h4.8")),
}

/** An icon in one color, [size] across. */
@Composable
fun PixelIcon(icon: PxIcon, size: Dp, color: Color, modifier: Modifier = Modifier) {
    // What is cut out shows whatever the icon lies on, so an icon with a cut is put together on a sheet of its own first.
    val sheet = if (icon.pieces.any { it.cut }) Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen } else Modifier
    Canvas(modifier.size(size).then(sheet)) {
        scale(this.size.width / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            for (piece in icon.pieces) drawPath(
                piece.shape, color, style = piece.line?.let { Stroke(it, cap = StrokeCap.Round, join = StrokeJoin.Round) } ?: Fill,
                blendMode = if (piece.cut) BlendMode.Clear else BlendMode.SrcOver,
            )
        }
    }
}

/** How a game or an emulator stands, as it is drawn: the shape, its color on the dark theme and on the light one, and what a screen reader says. */
enum class MarkLook(val mark: Engine.Mark, val icon: PxIcon, private val onDark: Color, private val onLight: Color, val spoken: String) {
    SYNCED(Engine.Mark.SYNCED, PxIcon.Synced, Color(0xFF8FCB6B), Color(0xFF3B6D11), "Synced"),
    GOING(Engine.Mark.GOING, PxIcon.Sync, Color(0xFFFFA047), Color(0xFFA85800), "Syncing"),
    NEEDS(Engine.Mark.NEEDS, PxIcon.Alert, Color(0xFFFF6B5E), Color(0xFFB3261E), "Decision needed");

    fun color(dark: Boolean = Px.dark): Color = if (dark) onDark else onLight

    companion object { fun of(mark: Engine.Mark) = entries.first { it.mark == mark } }
}

/** True while saves or games are moving: then, and only then, the arrows of what is on its way turn. */
val LocalMoving = staticCompositionLocalOf { false }

/** What a mark says, by its color (PR-SCREEN-3): green for synced, the accent for what is moving, gray for waiting, red for what needs the player. */
enum class SignTone { FINE, MOVING, QUIET, NEEDS }

/**
 * The one mark (PR-SCREEN-3): a small round sign that says how a save stands, the same on a game, on its emulator, on the
 * bottom card and at Disko. Each differs from the others by its shape and by its color.
 */
enum class Sign(val icon: PxIcon, val tone: SignTone, val spoken: String) {
    SYNCED(PxIcon.Check, SignTone.FINE, "Synced"),
    CHECKING(PxIcon.Sync, SignTone.MOVING, "Checking"),
    UP(PxIcon.ArrowUp, SignTone.MOVING, "Uploading"),
    DOWN(PxIcon.ArrowDown, SignTone.MOVING, "Downloading"),
    /** The emulator waits for its first save: nothing is asked. */
    WAITING(PxIcon.Hourglass, SignTone.QUIET, "Waiting for a first save"),
    /** Sync is switched off. */
    PAUSED(PxIcon.Pause, SignTone.QUIET, "Sync off"),
    /** Not on the server, or the server is not reached: nothing the player can do here. */
    AWAY(PxIcon.Off, SignTone.QUIET, "Not on server"),
    /** A game whose saves cannot be synced (PR-FIND-8). */
    UNSUPPORTED(PxIcon.Off, SignTone.QUIET, "Not supported"),
    /** An emulator that is not on this device any more. */
    GONE(PxIcon.NoApp, SignTone.QUIET, "Not installed"),
    /** Nothing was found. */
    NONE(PxIcon.Search, SignTone.QUIET, "Not found"),
    LOCKED(PxIcon.Lock, SignTone.NEEDS, "Locked by Android"),
    NEEDS(PxIcon.Bang, SignTone.NEEDS, "Not synced"),
    /** A newer save waits to be loaded. */
    NEWER(PxIcon.ArrowDown, SignTone.NEEDS, "Newer save found"),
    /** A game on the server that is not on this device: it can be downloaded. */
    SERVER(PxIcon.ArrowDown, SignTone.QUIET, "On server"),
    /** What failed, in red: a download, a "Delete", a restore. */
    NOT_DOWNLOADED(PxIcon.Download, SignTone.NEEDS, "Not downloaded"),
    NOT_DELETED(PxIcon.Trash, SignTone.NEEDS, "Not deleted"),
    NOT_RESTORED(PxIcon.Restore, SignTone.NEEDS, "Not restored"),
    /** A restore that cannot start: the game is running. */
    GAME_OPEN(PxIcon.Play, SignTone.NEEDS, "Game still open"),
    /** A folder in the folder browser: nothing is said of it. */
    FOLDER(PxIcon.Folder, SignTone.QUIET, "Folder"),
    /** The folder stood in holds what is looked for. */
    FOUND(PxIcon.Check, SignTone.FINE, "Found"),
    /** A place that cannot be opened until the handheld was on Wi-Fi once. */
    NO_WIFI(PxIcon.WifiOff, SignTone.NEEDS, "Cannot be opened");

    /** The words beside it on a card (PR-SCREEN-3): what is not synced is said in one way, and the shape and the color say which kind it is. */
    val word: String get() = when (this) {
        WAITING -> "No save yet"
        AWAY, LOCKED, NEEDS, NONE -> "Not synced"
        else -> spoken
    }

    /** The one mark that turns: the save is being checked (PR-SCREEN-3). No other mark moves. */
    val turns: Boolean get() = this == CHECKING

    companion object {
        /** How long one turn of the checking mark takes, on a page and on Disko's bubble alike. */
        const val TURN_MILLIS = 1_400

        /** The sign of a game's or an emulator's mark, as the engine works it out. */
        fun of(mark: Engine.Mark): Sign = when (mark) { Engine.Mark.SYNCED -> SYNCED; Engine.Mark.GOING -> CHECKING; Engine.Mark.NEEDS -> NEEDS }
    }
}

/** The circle and the shape of a tone: what the sign stands on, and what it is drawn in. */
fun SignTone.colors(dark: Boolean = Px.dark, accent: Color = Px.Accent, onAccent: Color = Px.OnAccent): Pair<Color, Color> = when (this) {
    SignTone.FINE -> Color(0xFF4C9A2A) to Color(0xFFFFFFFF)
    SignTone.MOVING -> accent to onAccent
    SignTone.QUIET -> (if (dark) Color(0xFF6B655E) else Color(0xFF8F8C86)) to Color(0xFFFFFFFF)
    SignTone.NEEDS -> Color(0xFFC23B32) to Color(0xFFFFFFFF)
}

/** A sign, drawn: its shape, smooth, on a circle of its color. The arrows of a check turn while saves are moving. */
@Composable
fun SignMark(sign: Sign, size: Dp, modifier: Modifier = Modifier, /** What is read out for it. Null where the row or card it is on says it already: nothing is said twice. */ spoken: String? = sign.spoken) {
    val (circle, shape) = sign.tone.colors()
    val turned = if (sign.turns && LocalMoving.current) rememberInfiniteTransition(label = "going").animateFloat(0f, -360f, infiniteRepeatable(tween(Sign.TURN_MILLIS, easing = LinearEasing)), label = "going") else null
    androidx.compose.foundation.layout.Box(
        modifier.size(size).then(if (spoken.isNullOrEmpty()) Modifier else Modifier.semantics { contentDescription = spoken }).drawBehind { drawCircle(circle) },
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) { PixelIcon(sign.icon, size * 0.62f, shape, Modifier.graphicsLayer { rotationZ = turned?.value ?: 0f }) }
}

/** Work going on, as an arc that turns, where a row is to say so in words as well. It stands still where nothing on the screen may move. */
@Composable
internal fun WorkingCircle() {
    val turned = if (LocalMoving.current) androidx.compose.animation.core.rememberInfiniteTransition(label = "working").animateFloat(0f, 360f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(Sign.TURN_MILLIS, easing = androidx.compose.animation.core.LinearEasing)), label = "working") else null
    val track = Px.Border; val lit = Px.Accent
    androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
        val line = 2.25.dp.toPx(); val at = androidx.compose.ui.geometry.Offset(line / 2, line / 2); val round = androidx.compose.ui.geometry.Size(size.width - line, size.height - line)
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(line, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawArc(track, 0f, 360f, false, at, round, style = stroke); drawArc(lit, 225f + (turned?.value ?: 0f), 90f, false, at, round, style = stroke)
    }
}

/** The mark (PR-SCREEN-3): beside the line it belongs to, never on a picture. Spoken as the engine's mark is. */
@Composable
fun MarkIcon(mark: Engine.Mark, size: Dp, modifier: Modifier = Modifier) {
    val look = MarkLook.of(mark)
    SignMark(Sign.of(mark), size, modifier, look.spoken)
}
