package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/*
 * The parts of Set up game library, drawn (PR-SETUP-3): the consoles as tiles, the room where games go, a console's
 * games that the server lacks, a folder's list of consoles, and the helper's page. What each says is worked out in
 * SetupSteps.kt and GameMove.kt.
 */

/** What ties the pages to the handheld itself: where a PC finds the server setup, and Android's index of files. */
object CableLink {
    /** The folder in internal shared storage that a PC shows: the server setup lies in it. */
    fun folder(): File = File(android.os.Environment.getExternalStorageDirectory(), GamePackage.FOLDER)

    /** Hands files to Android's index at once, so that a PC sees the folder as it is. */
    fun show(context: Context, files: List<File>) {
        runCatching { android.media.MediaScannerConnection.scanFile(context.applicationContext, files.map { it.path }.toTypedArray(), null, null) }
    }

    /** Given once, as the app starts: what fetches the server setup, and what moves games with PixelRelay Helper. */
    fun install(context: Context, engine: Engine) {
        val app = context.applicationContext
        if (HelperPage.fetch == null) HelperPage.fetch = HelperFetcher(
            HelperFetcher.trial(engine.store.text(TRIAL), app.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0)
                ?: HelperFetcher.address(ServerGuideWords.ADDRESS),
            folder(), File(app.cacheDir, GamePackage.HELPER),
            known = { engine.store.text(FETCHED) }, remember = { engine.store.setText(FETCHED, it) }, visible = { show(app, listOf(it)) },
        )
        if (LibraryStep.mover == null) LibraryStep.mover = HelperMover(engine, android.os.Build.MODEL.orEmpty(), hold = HelperMover.holder(app))
    }

    /** The server is asked to look through the folders the games went to, or through all of them when one is new to it. */
    fun scan(engine: Engine, run: GamePackage.Run): String {
        val client = engine.client()
        val platforms = client.platforms()
        val ids = run.content.upload.map { it.console }.distinct().map { console -> platforms.firstOrNull { it.folder == console }?.id }
        return client.startScan(if (ids.any { it == null }) emptyList() else ids.filterNotNull())
    }

    private const val FETCHED = "helper:fetched"
    /** A debug build's own address for the server setup, for trying the fetch. */
    const val TRIAL = "helper:trial"
}

/** A tick box in a tile: filled with its tick, or green for a console whose games are all here. */
@Composable
private fun TickBox(on: Boolean, here: Boolean = false) {
    val (fill, ink) = if (here) SignTone.FINE.colors() else if (on) Px.Accent to Px.OnAccent else Px.Card to Px.Dim
    Box(Modifier.size(16.dp).pixelPanel(fill, border = if (on || here) Color.Transparent else Px.Dim, shadow = false, borderWidth = 1.5.dp, corner = Look.Little), contentAlignment = Alignment.Center) {
        if (on || here) PixelIcon(PxIcon.Check, 11.dp, ink)
    }
}

/** A border of short strokes, for what is not on the server. */
private fun Modifier.outlined(): Modifier = drawBehind {
    val b = 1.2.dp.toPx(); val r = Look.RowCorner.toPx(); val dash = 4.dp.toPx()
    drawRoundRect(Px.Dim.copy(alpha = 0.7f), Offset(b / 2, b / 2), Size(size.width - b, size.height - b), CornerRadius(r), style = Stroke(b, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))))
}

/** The tiles of one group, three in a row. */
@Composable
internal fun <T> TileRows(all: List<T>, tile: @Composable (Int, T, Modifier) -> Unit) {
    for ((row, line) in all.chunked(ACROSS).withIndex()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Look.RowGap)) {
        for ((at, one) in line.withIndex()) tile(row * ACROSS + at, one, Modifier.weight(1f))
        repeat(ACROSS - line.size) { Spacer(Modifier.weight(1f)) }
    }
}

private const val ACROSS = 3

/** One console the server has games for (PR-SETUP-3.5): a press ticks it, another unticks it, and one that is downloading is stopped. */
@Composable
internal fun ConsoleTile(tile: LibraryTiles.Tile, ticked: Boolean, dim: Boolean, modifier: Modifier, focus: Any?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val kind = tile.kind
    val going = kind == LibraryTiles.Kind.DOWNLOADING || kind == LibraryTiles.Kind.HELPER
    val here = kind == LibraryTiles.Kind.HERE; val none = kind == LibraryTiles.Kind.NO_EMULATOR
    val on = ticked || going
    val live = tile.pressable && !dim
    val green = SignTone.FINE.colors().first
    Box(
        modifier.takesHighlight(focus).semantics { if (live) selected = on }.highlight(focused, Look.RowCorner).alpha(if (dim || none) 0.55f else 1f)
            .pixelPanel(if (here) androidx.compose.ui.graphics.lerp(Px.Card, green, if (Px.dark) 0.24f else 0.14f) else if (none) Px.PanelLow else if (on) androidx.compose.ui.graphics.lerp(Px.Card, Px.Accent, if (Px.dark) 0.18f else 0.11f) else Px.Card, border = if (on) Px.Accent else if (here) green.copy(alpha = 0.7f) else Px.Rim, shadow = false, borderWidth = 1.5.dp, corner = Look.RowCorner)
            // One that arrives whole while the highlight is on it keeps the highlight, and does nothing when pressed.
            .clickable(interactionSource = source, indication = null, enabled = live || focused, role = Role.Checkbox) { if (live) onClick() }
            .height(TILE),
    ) {
        Column(Modifier.fillMaxWidth().height(TILE).padding(horizontal = 9.dp, vertical = 7.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                if (!none) TickBox(on, here)
                Text(tile.name, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = Look.Line, lineHeight = 15.sp, maxLines = 2)
            }
            Text(tile.line, color = Px.Dim, fontFamily = AppFont, fontSize = Look.Small, lineHeight = 15.sp, maxLines = 1)
        }
        if (going) PixelBar(if (tile.games == 0) 0f else tile.arrived.toFloat() / tile.games, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 9.dp, vertical = 3.dp).height(3.dp))
    }
}

private val TILE = 66.dp

/** One console with games the server lacks (UX-SLIB-86): outlined, with nothing to tick. A press lists its games. */
@Composable
internal fun MissingConsole(line: MoveChoice.Line, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column(
        modifier.highlight(focused, Look.RowCorner).outlined().clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick).height(TILE - 3.dp).padding(horizontal = 9.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(line.name, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = Look.Line, lineHeight = 15.sp, maxLines = 2)
        Text(LibraryStep.games(line.games), color = Px.Dim, fontFamily = AppFont, fontSize = Look.Small, lineHeight = 15.sp, maxLines = 1)
    }
}

/** One outlined line in the place of the tiles, for a server with no games. */
@Composable
internal fun OutlinedLine(text: String) {
    Box(Modifier.fillMaxWidth().outlined().padding(horizontal = 12.dp, vertical = 14.dp)) { Text(text, color = Px.Dim, fontFamily = AppFont, fontSize = Look.Line, lineHeight = 17.sp) }
}

/** The label over a group of tiles, with what stands at its right. */
@Composable
internal fun GroupLabel(text: String, right: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = Look.Small, letterSpacing = 0.3.sp, maxLines = 1, softWrap = false)
        right()
    }
}

/** Beside "Missing on server": what that means for the saves, or that nothing is. */
@Composable
internal fun MissingMark(none: Boolean) {
    if (none) SignMark(Sign.SYNCED, 15.dp, spoken = "") else Canvas(Modifier.size(7.dp)) { drawCircle(Px.Dim) }
    Text(if (none) LibraryStep.NONE else LibraryStep.NOT_SYNCED, color = Px.Dim, fontFamily = AppFont, fontSize = Look.Small, lineHeight = 15.sp, maxLines = 1)
}

/** The room where games go (PR-SETUP-3.6): what is said of it, how full that storage is with what is ticked on top, and the button. */
@Composable
internal fun RoomLine(said: String, used: Float, more: Float, over: Boolean, folder: Boolean, button: String, focus: Any?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        // The bar and the button have their places; where the words have too little room, the storage is not named.
        FitWords(said, said.substringAfter(" · "), Look.Small, Modifier.weight(1f), if (over) Px.Need else Px.Dim, Alignment.CenterEnd)
        if (folder) Canvas(Modifier.width(if (LocalTight.current) 44.dp else 62.dp).height(5.dp)) {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(Px.PanelHi, cornerRadius = r)
            if (over) drawRoundRect(Px.Bad, cornerRadius = r)
            else {
                drawRoundRect(if (more > 0f) Px.Accent else Px.Dim, size = Size(size.width * (used + more).coerceIn(0f, 1f), size.height), cornerRadius = r)
                if (more > 0f) drawRoundRect(Px.Dim, size = Size(size.width * used.coerceIn(0f, 1f), size.height), cornerRadius = r)
            }
        }
        Box(Modifier.takesHighlight(focus).highlight(focused, ChipCorner).clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)) { ButtonLook(button) }
    }
}

/** The games of one console that the server lacks (UX-SLIB-89, UX-SLIB-90): by name and size, with nothing to tick. */
@Composable
internal fun MissingPage(engine: Engine, session: SetupSession, step: Int?, system: String, helper: Boolean, useHelper: () -> Unit) {
    val library by engine.library.flow.collectAsState()
    val games = remember(library.games, system) { library.games.filter { it.system == system && it.here && !it.onServer }.sortedBy { it.title.lowercase() } }
    val leave = { session.missing = null }
    BackHandler { leave() }
    SetupPage(
        Mood.HAPPY to "These aren't on your server.", Prop.BOOKS, LibraryStep.HEADING, if (step != null) LibraryStep.LINE else LibraryStep.LINE_ALONE, step,
        leave, null, null, onMain = {}, helper = Main(LibraryStep.HELPER, helper), helperFocus = if (helper) Unit else null, onHelper = useHelper,
    ) {
        GroupLabel(io.github.anakin06labs.pixelrelay.core.Systems.fullName(system)) { MissingMark(false) }
        Column(Modifier.fillMaxWidth().pixelPanel(Px.Card, shadow = false, corner = Look.RowCorner).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (game in games.take(LibraryTiles.NAMED)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(game.title, color = Px.Ink, fontFamily = AppFont, fontSize = Look.Line, lineHeight = 17.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(MoveChoice.size(game.sizeBytes), color = Px.Dim, fontFamily = AppFont, fontSize = Look.Line, lineHeight = 17.sp, maxLines = 1)
            }
            if (games.size > LibraryTiles.NAMED) Text("%,d more".format(games.size - LibraryTiles.NAMED), color = Px.Dim, fontFamily = AppFont, fontSize = Look.Line, lineHeight = 17.sp)
        }
    }
}

/** The list of consoles for a folder whose console the app cannot tell (PR-PROJECT-2.2): one press answers it. */
@Composable
internal fun ConsolePage(engine: Engine, session: SetupSession, step: Int?, folder: String) {
    val library by engine.library.flow.collectAsState()
    val games = remember(folder) { library.unknown.firstOrNull { it.first == folder }?.second ?: 0 }
    val consoles = remember { LibraryStep.consoles() }
    val leave = { session.console = null }
    BackHandler { leave() }
    SetupPage(Mood.ALERT to LibraryStep.WHICH_CONSOLE, Prop.BOOKS, LibraryStep.HEADING, LibraryStep.LINE, step, leave, null, null, onMain = {}) {
        SetupStrip(Strip(LibraryStep.unknownName(folder), count = LibraryStep.games(games)))
        for ((at, console) in consoles.withIndex()) SetupRow(PxIcon.Pad, console.second, "", nameWidth = 248.5.dp, focus = if (at == 0) Unit else null) {
            // The folder's games are that console's: they are read and compared again, with the rest.
            engine.library.chooseConsole(folder, console.first)
            leave(); session.compare()
        }
    }
}


// ---- the helper's page (drawings 4.14 to 4.17) ----

private val HANDHELD = listOf(
    ".XXXXXXXXXXXXXXXXXX.", "XXXXXXXXXXXXXXXXXXXX", "XXXXAAAAAAAAAAAAXXXX", "XGXXAAAAAAAAAAAAXXGX", "GGGXAAAAAAAAAAAAXGXG",
    "XGXXAAAAAAAAAAAAXXGX", "XXXXAAAAAAAAAAAAXXXX", "XXXXXXXXXXXXXXXXXXXX", ".XXXXXXXXXXXXXXXXXX.",
)
private val FLOPPY = listOf(
    "XXXXXXXXXXXX..", "XAAWWWWWWXAAX.", "XAAWWWWXWXAAAX", "XAAWWWWXWXAAAX", "XAAWWWWWWXAAAX", "XAAAAAAAAAAAAX", "XAAAAAAAAAAAAX",
    "XAWWWWWWWWWWAX", "XAWWWWWWWWWWAX", "XAWWWWWWWWWWAX", "XAWWWWWWWWWWAX", "XXXXXXXXXXXXXX",
)
private val SERVER = listOf(
    "XXXXXXXXXXXXXX", "XWWWWWWWWWWWWX", "XWAWWWGGGGGGWX", "XWWWWWWWWWWWWX", "XXXXXXXXXXXXXX", "XWWWWWWWWWWWWX", "XWAWWWGGGGGGWX",
    "XWWWWWWWWWWWWX", "XXXXXXXXXXXXXX", "XWWWWWWWWWWWWX", "XWAWWWGGGGGGWX", "XWWWWWWWWWWWWX", "XXXXXXXXXXXXXX",
)
private val ARROW = listOf("X..", "XX.", "XXX", "XX.", "X..")

/** One pixel picture in whole points, with its name under it. */
@Composable
private fun Picture(picture: List<String>, name: String, under: String = "") {
    Column(Modifier.widthIn(min = 64.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Canvas(Modifier.size(width = 64.dp, height = 44.dp)) {
            val cell = kotlin.math.floor(minOf(size.width / 20f, size.height / 13f)).coerceAtLeast(1f)
            val left = kotlin.math.floor((size.width - cell * picture[0].length) / 2); val top = kotlin.math.floor((size.height - cell * picture.size) / 2)
            picture.forEachIndexed { y, row -> row.forEachIndexed { x, c ->
                val color = when (c) { 'X' -> if (Px.dark) Color(0xFF6A6A74) else Color(0xFF2A2A2A); 'A' -> Px.Accent; 'W' -> Color.White; 'G' -> Color(0xFF9A9A9A); else -> null }
                if (color != null) drawRect(color, Offset(left + x * cell, top + y * cell), Size(cell, cell))
            } }
        }
        Text(name, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = Look.Small, lineHeight = 14.sp, softWrap = false, maxLines = 1)
        Text(under, color = Px.Dim, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = Look.Small, lineHeight = 14.sp, softWrap = false, maxLines = 1)
    }
}

/** A dotted arrow away from the helper, with what goes that way under it. A way nothing goes carries no numbers (UX-SLIB-98). */
@Composable
private fun Way(left: Boolean, games: Int, bytes: Long, modifier: Modifier) {
    Column(modifier.padding(top = 19.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Canvas(Modifier.fillMaxWidth().height(10.dp)) {
            val cell = 2.dp.toPx(); val color = if (games > 0) Px.Accent else Px.Dim.copy(alpha = 0.5f)
            val head = cell * 3; val middle = cell * 2
            var x = if (left) head + cell * 2 else 0f; val end = if (left) size.width else size.width - head - cell * 2
            while (x + cell * 2 <= end) { drawRect(color, Offset(x, middle), Size(cell * 2, cell)); x += cell * 4 }
            ARROW.forEachIndexed { y, row -> row.forEachIndexed { n, c -> if (c == 'X') drawRect(color, Offset(if (left) (2 - n) * cell else size.width - head + n * cell, y * cell), Size(cell, cell)) } }
        }
        Text(if (games > 0) LibraryStep.games(games).uppercase() else "", color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = Look.Small, lineHeight = 14.sp, softWrap = false, maxLines = 1)
        Text(if (games > 0) MoveChoice.size(bytes) else "", color = Px.Dim, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = Look.Small, lineHeight = 14.sp, softWrap = false, maxLines = 1)
    }
}

/** One numbered step, ticked once it is done. */
@Composable
private fun Step(number: Int, text: String, under: String?, done: Boolean) {
    Row(Modifier.fillMaxWidth().pixelPanel(Px.Card, shadow = false, corner = Look.RowCorner).padding(horizontal = 12.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (done) SignMark(Sign.SYNCED, 20.dp, spoken = "Done")
        else Box(Modifier.size(20.dp).drawBehind { drawCircle(Px.PanelHi) }, contentAlignment = Alignment.Center) { Text("$number", color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = Look.Small, lineHeight = 14.sp) }
        Column(Modifier.weight(1f)) {
            Text(text, color = Px.Ink, fontFamily = AppFont, fontSize = Look.Line, lineHeight = 17.sp)
            if (under != null) Text(under, color = Px.Accent, fontFamily = AppFont, fontSize = Look.Line, lineHeight = 17.sp, maxLines = 1)
        }
    }
}

/**
 * PixelRelay Helper's page (PR-SETUP-3.8, PR-SETUP-3.21): a picture of what goes where, two steps, and how it stands. The
 * helper is looked for as long as the page is open. Back is always lit: a move goes on without the page (PR-SETUP-3.22).
 */
@Composable
internal fun MoveHelperPage(session: SetupSession, step: Int?) {
    val mover = LibraryStep.mover ?: return
    val now by mover.state.collectAsState()
    // The run is kept for the picture while the page closes.
    val content = (now.run ?: remember { mover.state.value.run } ?: return).content
    // The player is at the PC now, and the helper lets a handheld go that falls asleep.
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val leave = { mover.leave(); session.helping = false }
    BackHandler { leave() }
    val main = MovePage.main(now)
    SetupPage(MovePage.disko(now), Prop.BOOKS, MovePage.HEADING, MovePage.LINE, step, leave, main, if (main.lit) now.stage else null, onMain = leave) {
        Row(Modifier.fillMaxWidth().pixelPanel(Px.Card, shadow = false, corner = Look.RowCorner).padding(horizontal = 10.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Picture(HANDHELD, "HANDHELD")
            Way(true, content.download.size, content.downBytes, Modifier.weight(1f))
            Picture(FLOPPY, "HELPER", "ON YOUR PC")
            Way(false, content.upload.size, content.upBytes, Modifier.weight(1f))
            Picture(SERVER, "SERVER")
        }
        val begun = now.moving || now.ended
        Step(1, MovePage.GET, ServerGuideWords.ADDRESS, begun)
        Step(2, MovePage.START, null, begun)
        SetupStrip(MovePage.strip(now), fraction = MovePage.fraction(now))
    }
}
