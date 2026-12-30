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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.focus.onFocusChanged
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

    /**
     * Has the server look through all its folders, waits until that is over, and counts its games then: what was copied into its folders is
     * listed only after such a look. Null when it does not answer, or as soon as [on] is no longer so.
     */
    internal inline fun listed(engine: Engine, on: () -> Boolean, pause: (Long) -> Unit): Int? {
        // One that turns the order down still says how many it has. A look that never ends is not waited for beyond half an hour.
        runCatching { val asked = engine.client().startScan(emptyList()); var turns = 900; while (on() && turns-- > 0 && !runCatching { engine.client().taskEnded(asked) }.getOrDefault(false)) pause(2_000) }
        return if (!on()) null else runCatching { engine.client().platforms().sumOf { it.romCount } }.getOrNull()?.toInt()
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

/** The tiles of one group: three in a row, and two on a nearly square screen, so that a console's name has one line. */
@Composable
internal fun <T> TileRows(all: List<T>, tile: @Composable (Int, T, Modifier) -> Unit) {
    val across = if (LocalTight.current) 2 else 3
    for ((row, line) in all.chunked(across).withIndex()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Look.RowGap)) {
        for ((at, one) in line.withIndex()) tile(row * across + at, one, Modifier.weight(1f))
        repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** One console the server has games for (PR-SETUP-3.5): a press ticks it, another unticks it, and one that is downloading is stopped. */
@Composable
internal fun ConsoleTile(tile: LibraryTiles.Tile, ticked: Boolean, dim: Boolean, modifier: Modifier, focus: Any?, onFocus: (Boolean) -> Unit, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val kind = tile.kind
    val going = kind == LibraryTiles.Kind.DOWNLOADING || kind == LibraryTiles.Kind.HELPER
    val here = kind == LibraryTiles.Kind.HERE
    val on = ticked || going
    val live = tile.pressable && !dim
    val green = SignTone.FINE.colors().first
    Box(
        modifier.takesHighlight(focus).onFocusChanged { onFocus(it.isFocused) }.semantics { if (live) selected = on }.highlight(focused, Look.RowCorner).alpha(if (dim) 0.55f else 1f)
            .pixelPanel(if (here) androidx.compose.ui.graphics.lerp(Px.Card, green, if (Px.dark) 0.24f else 0.14f) else if (on) androidx.compose.ui.graphics.lerp(Px.Card, Px.Accent, if (Px.dark) 0.18f else 0.11f) else Px.Card, border = if (on) Px.Accent else if (here) green.copy(alpha = 0.7f) else Px.Rim, shadow = false, borderWidth = 1.5.dp, corner = Look.RowCorner)
            // One that arrives whole while the highlight is on it keeps the highlight, and does nothing when pressed.
            .clickable(interactionSource = source, indication = null, enabled = live || focused, role = Role.Checkbox) { if (live) onClick() }
            .height(TILE),
    ) {
        ConsoleWords(tile.name, tile.line, Modifier.fillMaxWidth().height(TILE)) { TickBox(on, here) }
        if (going) PixelBar(if (tile.games == 0) 0f else tile.arrived.toFloat() / tile.games, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 9.dp, vertical = 3.dp).height(3.dp))
    }
}

private val TILE = 50.dp

/** A console and its games, close together: the name may take two lines beside its tick box, and the games have the whole width. */
@Composable
private fun ConsoleWords(name: String, line: String, modifier: Modifier, tick: (@Composable () -> Unit)? = null) = Column(modifier.padding(horizontal = 9.dp), verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically)) {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        tick?.invoke()
        Text(name, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = Look.Small, lineHeight = 14.sp, maxLines = 2)
    }
    Text(line, color = Px.Dim, fontFamily = AppFont, fontSize = 11.5.sp, lineHeight = 14.sp, maxLines = 1)
}

/** One console with games the server lacks (UX-SLIB-86): outlined, with nothing to tick. A press lists its games. */
@Composable
internal fun MissingConsole(line: MoveChoice.Line, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    ConsoleWords(
        line.name, LibraryStep.games(line.games),
        modifier.highlight(focused, Look.RowCorner).outlined().clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick).height(TILE),
    )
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

/** Under the games only this handheld has: what that means for the saves, or that there are none. */
@Composable
internal fun MissingMark(none: Boolean) {
    if (none) SignMark(Sign.SYNCED, 15.dp, spoken = "") else Canvas(Modifier.size(7.dp)) { drawCircle(Px.Dim) }
    Text(if (none) LibraryStep.NONE else LibraryStep.NOT_SYNCED, color = Px.Dim, fontFamily = AppFont, fontSize = Look.Small, lineHeight = 15.sp, maxLines = 1)
}

/**
 * Where downloads go and the room there (PR-SETUP-3.6), in the row of the tabs: quiet words with an icon, and a press chooses another folder.
 * Without a games folder it is a button that makes one, and that is what comes next. Where [said] has too little room, it says what is [short].
 */
@Composable
internal fun StorageButton(said: String, short: String, icon: PxIcon, over: Boolean, next: Boolean, focus: Any?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val ink = if (next) Px.OnAccent else if (over) Px.Need else Px.Dim
    Row(
        Modifier.takesHighlight(focus).highlight(focused, PillCorner, onAccent = next).then(if (next) Modifier.pixelPanel(Px.Accent, border = Color.Transparent, shadow = false, corner = PillCorner) else Modifier)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick).heightIn(min = 26.dp).padding(horizontal = if (next) 9.dp else 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(icon, 13.dp, ink)
        // That there is too little is said in full, on two lines where one is too short.
        if (over) Text(said, color = ink, fontFamily = AppFont, fontSize = Look.Small, lineHeight = 15.sp, maxLines = 2, modifier = Modifier.weight(1f, fill = false)) else FitWords(said, short, Look.Small, Modifier.weight(1f, fill = false), ink)
        if (!next) PixelIcon(PxIcon.Right, 9.dp, Px.Dim)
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
        Mood.HAPPY to LibraryStep.MISSING_SAYS, Prop.BOOKS, LibraryStep.HEADING, "", step,
        leave, Main(LibraryStep.HELPER, helper), Unit, onMain = useHelper,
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
    SetupPage(Mood.ALERT to LibraryStep.WHICH_CONSOLE, Prop.BOOKS, LibraryStep.HEADING, "", step, leave, null, null, onMain = {}) {
        SetupStrip(Strip(LibraryStep.unknownName(folder), count = LibraryStep.games(games)))
        for ((at, console) in consoles.withIndex()) SetupRow(PxIcon.Pad, console.second, "", nameWidth = 248.5.dp, focus = if (at == 0) Unit else null) {
            // The folder's games are that console's: they are read and compared again, with the rest.
            engine.library.chooseConsole(folder, console.first)
            leave(); session.compare()
        }
    }
}


// ---- the pages of the helper: "I need a server" and "Use helper" ----

/** One card of these pages: what stands before it, its title and the line that belongs to it, and what stands at its end. */
@Composable
internal fun HelperCard(title: String, line: String = "", address: String = "", lead: (@Composable () -> Unit)? = null, focus: Any? = null, onClick: (() -> Unit)? = null, end: @Composable () -> Unit = {}) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        Modifier.fillMaxWidth().takesHighlight(focus).rowCard(focused).then(if (onClick != null) Modifier.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) { })
            .heightIn(min = 36.dp).padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        lead?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, color = Px.Ink, fontFamily = AppFont, fontSize = Look.Line, lineHeight = 17.sp)
            if (line.isNotEmpty() || address.isNotEmpty()) Text(
                androidx.compose.ui.text.buildAnnotatedString { append(line); if (address.isNotEmpty()) { pushStyle(androidx.compose.ui.text.SpanStyle(color = Px.Accent)); append(address); pop() } },
                color = Px.Dim, fontFamily = AppFont, fontSize = Look.Body, lineHeight = 16.sp,
            )
        }
        end()
    }
}

/** A numbered step. */
@Composable
internal fun HelperStepCard(number: Int, step: HelperStep) = HelperCard(step.title, step.line, step.address, lead = {
    Box(Modifier.size(22.dp).drawBehind { drawCircle(Px.PanelHi) }, contentAlignment = Alignment.Center) { Text("$number", color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = Look.Small, lineHeight = 14.sp) }
})

/** How it stands, at the foot of these pages: always two lines, and the bar or the tick. */
@Composable
internal fun HelperStrip(strip: Strip) = HelperCard(strip.text, strip.line) {
    if (strip.bar) WorkingBar(Modifier.width(83.dp))
    strip.sign?.let { SignMark(it, 19.5.dp, spoken = null) }
}

/**
 * "Use helper" (PR-SETUP-3.8, PR-SETUP-3.21): one page for every way games are copied, as the way is chosen on the PC. It says what is to
 * be done there next, and then how it stands. The helper is looked for as long as the page is open. A copy goes on without the page (PR-SETUP-3.22).
 */
@Composable
internal fun MoveHelperPage(session: SetupSession, step: Int?) {
    val mover = LibraryStep.mover ?: return
    val now by mover.state.collectAsState()
    // The player is at the PC now, and the helper lets a handheld go that falls asleep.
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val leave = { mover.leave(); session.helping = false }
    BackHandler { leave() }
    val said = MovePage.said(now, mover.name)
    SetupPage(
        MovePage.disko(now), Prop.SERVER_ON, MovePage.HEADING, if (said.onPc) MovePage.ON_PC else MovePage.LINE, step, leave,
        MovePage.MAIN.takeIf { now.ended }, Unit, onMain = leave, second = MovePage.MAIN.takeIf { !now.ended }, onSecond = leave,
    ) { HelperNow(said, MovePage.fraction(now)) }
}

/** What is to be done now, or how it stands, large and in the middle of the page: nothing else is on it. */
@Composable
private fun HelperNow(said: MovePage.Said, fraction: Float?) = Column(
    Modifier.fillMaxWidth().pixelPanel(Px.Card, shadow = false, corner = Look.RowCorner).heightIn(min = 158.dp).padding(horizontal = 12.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
) {
    @Composable fun line(text: androidx.compose.ui.text.AnnotatedString, color: Color, size: androidx.compose.ui.unit.TextUnit, high: androidx.compose.ui.unit.TextUnit) =
        Text(text, color = color, fontFamily = AppFont, fontSize = size, lineHeight = high, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    fun plain(text: String) = androidx.compose.ui.text.AnnotatedString(text)
    if (said.onPc) {
        line(plain(said.where), Px.Dim, 14.sp, 19.sp)
        line(androidx.compose.ui.text.buildAnnotatedString { append(said.path); pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold)); append(said.press); pop() }, Px.Ink, 15.sp, 21.sp)
    } else line(plain(said.text), Px.Ink, 16.sp, 21.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        if (said.bar) { if (fraction != null) PixelBar(fraction, Modifier.width(120.dp)) else WorkingBar(Modifier.width(60.dp)) }
        said.sign?.let { SignMark(it, 18.dp, spoken = null) }
        line(plain(said.state), Px.Dim, Look.Body, 17.sp)
    }
    if (said.address) line(androidx.compose.ui.text.buildAnnotatedString { append("Download: "); pushStyle(androidx.compose.ui.text.SpanStyle(color = Px.Accent)); append(ServerGuideWords.ADDRESS); pop() }, Px.Dim, Look.Body, 16.sp)
}
