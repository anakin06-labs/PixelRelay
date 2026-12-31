package io.github.anakin06labs.pixelrelay.app

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * The parts of Set up game library, drawn (PR-SETUP-3): the consoles as rows, the room where games go, a console's
 * games that the server lacks, a folder's list of consoles, and the helper's page. What each says is worked out in
 * SetupSteps.kt and GameMove.kt.
 */

/** What ties the pages to PixelRelay Helper and to the server's look through its folders. */
object CableLink {
    /** Given once, as the app starts: what moves games with PixelRelay Helper. */
    fun install(context: Context, engine: Engine) {
        if (LibraryStep.mover == null) LibraryStep.mover = HelperMover(engine, android.os.Build.MODEL.orEmpty(), hold = HelperMover.holder(context.applicationContext))
    }

    /** The server is asked to look through the folders the games went to, or through all of them when one is new to it. */
    fun scan(engine: Engine, run: GamePackage.Run): String {
        val client = engine.client()
        val platforms = client.platforms()
        val ids = run.content.upload.map { it.console }.distinct().map { console -> platforms.firstOrNull { it.folder == console }?.id }
        return client.startScan(if (ids.any { it == null }) emptyList() else ids.filterNotNull())
    }

    /** How many games the server lists. Null when it does not answer. */
    internal fun total(engine: Engine): Int? = runCatching { engine.client().platforms().sumOf { it.romCount } }.getOrNull()?.toInt()

    /**
     * Has the server look through all its folders, waits until that is over, and counts its games then: what was copied into its folders is
     * listed only after such a look. Null when it does not answer, when it is looking already, or as soon as [on] is no longer so: it is asked again then.
     */
    internal inline fun listed(engine: Engine, on: () -> Boolean, pause: (Long) -> Unit): Int? {
        // One that does not let this handheld order a look still says how many it has. A look that never ends is not waited for beyond half an hour.
        val asked = runCatching { engine.client().startScan(emptyList()) }.getOrElse { if ((it as? io.github.anakin06labs.pixelrelay.core.RommException)?.code == LOOKS_ALREADY) return null else null }
        var turns = 900; while (asked != null && on() && turns-- > 0 && !runCatching { engine.client().taskEnded(asked) }.getOrDefault(false)) pause(2_000)
        return if (!on()) null else total(engine)
    }

    /** What the server answers while a look is under way: a second one is not begun. */
    internal const val LOOKS_ALREADY = 409
}

/** The tick box of a row: filled with its tick, or gray with one for a console whose games are all here. */
@Composable
private fun TickBox(on: Boolean, here: Boolean = false) {
    val (fill, ink) = if (here) Px.Dim to Px.Edge else if (on) Px.Accent to Px.OnAccent else Px.Card to Px.Dim
    Box(Modifier.size(15.dp).pixelPanel(fill, border = if (on || here) Color.Transparent else Px.Dim, shadow = false, borderWidth = 1.5.dp, corner = 4.dp), contentAlignment = Alignment.Center) {
        if (on || here) PixelIcon(PxIcon.Check, 10.dp, ink)
    }
}

/** A border of short strokes, for what is not on the server. */
private fun Modifier.outlined(): Modifier = drawBehind {
    val b = 1.2.dp.toPx(); val r = Look.RowCorner.toPx(); val dash = 4.dp.toPx()
    drawRoundRect(Px.Dim.copy(alpha = 0.7f), Offset(b / 2, b / 2), Size(size.width - b, size.height - b), CornerRadius(r), style = Stroke(b, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))))
}

/** The rows of one group, close together. */
@Composable
internal fun ConsoleRows(modifier: Modifier = Modifier, rows: @Composable () -> Unit) = Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.5.dp)) { rows() }

private val ROW = 24.dp

/** What a console's row says: its name, and at the right end its games. */
@Composable
private fun ConsoleWords(name: String, line: String, modifier: Modifier, ink: Color = Px.Dim, tick: (@Composable () -> Unit)? = null) =
    Row(modifier.heightIn(min = ROW).padding(horizontal = 9.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        tick?.invoke()
        Text(name, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = Look.Small, lineHeight = 15.sp, modifier = Modifier.weight(1f))
        Text(line, color = ink, fontFamily = AppFont, fontSize = 11.5.sp, lineHeight = 15.sp, maxLines = 1, softWrap = false)
    }

/**
 * One console the server has games for (PR-SETUP-3.5): a press ticks it, another unticks it, and one that is downloading is stopped. While its
 * games arrive it has no tick box and fills from the left. One whose games are all here is translucent, and is neither pressed nor highlighted.
 */
@Composable
internal fun ConsoleRow(tile: LibraryTiles.Tile, ticked: Boolean, dim: Boolean, /** Its download has just failed: that is said in the place of its games. */ failed: Boolean = false, focus: Any?, onFocus: (Boolean) -> Unit, /** Told whether the whole of it is in sight, as often as it moves. */ onSight: (Boolean) -> Unit = { }, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val going = tile.kind == LibraryTiles.Kind.DOWNLOADING || tile.kind == LibraryTiles.Kind.HELPER
    val here = tile.kind == LibraryTiles.Kind.HERE
    val on = ticked || going
    val live = tile.pressable && !dim
    val fill = Px.Accent.copy(alpha = if (Px.dark) 0.30f else 0.22f)
    ConsoleWords(
        tile.name, if (failed) LibraryStep.NOT_DOWNLOADED else tile.line,
        Modifier.fillMaxWidth().takesHighlight(focus).onFocusChanged { onFocus(it.isFocused) }.semantics(mergeDescendants = true) { if (live) selected = on }.onGloballyPositioned { onSight(it.boundsInRoot().height >= it.size.height - 1f) }.highlight(focused, Look.RowCorner).alpha(if (here) 0.4f else if (dim) 0.55f else 1f)
            .pixelPanel(Px.Card, border = if (on) Px.Accent else Px.Rim, shadow = false, borderWidth = 1.5.dp, corner = Look.RowCorner)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(Look.RowCorner)).drawBehind { if (going) drawRect(fill, size = Size(size.width * tile.share.coerceIn(0f, 1f), size.height)) }
            // One that becomes complete under the highlight keeps it until the player moves on, and does nothing when pressed.
            .then(if (here && !focused) Modifier else Modifier.clickable(interactionSource = source, indication = null, enabled = live || focused, role = Role.Checkbox) { if (live) onClick() }),
        ink = if (failed) Px.Need else Px.Dim, tick = if (going) null else ({ TickBox(on, here) }),
    )
}

/** One console with games the server lacks (UX-SLIB-86): with nothing to tick. A press lists its games. */
@Composable
internal fun MissingConsole(line: MoveChoice.Line, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    ConsoleWords(
        line.name, LibraryStep.games(line.games),
        Modifier.fillMaxWidth().highlight(focused, Look.RowCorner).pixelPanel(Color.Transparent, border = Px.Border, shadow = false, borderWidth = 1.5.dp, corner = Look.RowCorner)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
    )
}

/** The two sides of the page, in the line of its heading: two words, the open one with a thin line under it. LB and RB, whose letters stand beside them, and a tap go from one to the other. */
@Composable
internal fun SideSwitch(words: List<String>, on: Int, pick: (Int) -> Unit) {
    OnPad(PadKey.LB) { tabBeside(on, -1, words.size)?.let(pick) }
    OnPad(PadKey.RB) { tabBeside(on, 1, words.size)?.let(pick) }
    Row(horizontalArrangement = Arrangement.spacedBy(if (LocalTight.current) 2.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.alpha(0.5f)) { KeyCap(PadKey.LB) }
        for ((at, word) in words.withIndex()) Box(
            Modifier.byButton().semantics { contentDescription = word; selected = at == on }.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { pick(at) }
                .heightIn(min = 26.dp).padding(horizontal = if (LocalTight.current) 3.dp else 4.dp).drawBehind { if (at == on) drawRect(Px.Accent, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 1.5.dp.toPx())) },
            contentAlignment = Alignment.Center,
        ) { Text(word, color = if (at == on) Px.Ink else Px.Dim, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, maxLines = 1, softWrap = false) }
        Box(Modifier.alpha(0.5f)) { KeyCap(PadKey.RB) }
    }
}

/** One outlined line in the place of the rows, for a server with no games. */
@Composable
internal fun OutlinedLine(text: String) {
    Box(Modifier.fillMaxWidth().outlined().padding(horizontal = 12.dp, vertical = 14.dp)) { Text(text, color = Px.Dim, fontFamily = AppFont, fontSize = Look.Line, lineHeight = 17.sp) }
}

/** The label over a group of rows, with what stands at its right. */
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
 * Where downloads go and the room there (PR-SETUP-3.6), at the foot: quiet words with an icon, and a press chooses another folder.
 * Without a games folder it is a button that makes one, and that is what comes next. Where [said] has too little room, it says what is [short].
 */
@Composable
internal fun StorageButton(said: String, short: String, icon: PxIcon, over: Boolean, next: Boolean, focus: Any?, /** All of it is shown, also where it takes two lines. */ whole: Boolean = over, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val ink = if (next) Px.OnAccent else if (over) Px.Need else Px.Dim
    Row(
        Modifier.takesHighlight(focus).highlight(focused, PillCorner, onAccent = next).then(if (next) Modifier.pixelPanel(Px.Accent, border = Color.Transparent, shadow = false, corner = PillCorner) else Modifier)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick).heightIn(min = 26.dp).padding(horizontal = if (!next) 4.dp else if (LocalTight.current) 7.dp else 9.dp),
        horizontalArrangement = Arrangement.spacedBy(if (next && LocalTight.current) 4.dp else 6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(icon, 13.dp, ink)
        if (next) { WholeWords(said, ink, Modifier.weight(1f, fill = false)); return@Row }
        // What is ticked against the room, or that there is too little, is said in full, on two lines where one is too short. A number keeps its unit.
        if (whole) Text((if (over || !LocalTight.current) said else short).replace(Regex("(\\d) ([KMG]B)"), "$1\u00a0$2"), color = ink, fontFamily = AppFont, fontSize = Look.Small, lineHeight = 15.sp, maxLines = 2, modifier = Modifier.weight(1f, fill = false)) else FitWords(said, short, Look.Small, Modifier.weight(1f, fill = false), ink)
        if (!next) PixelIcon(PxIcon.Right, 9.dp, Px.Dim)
    }
}

/** A button's words on one line where that has room, else under each other. A word is never broken: where the longest has no room, all are a little smaller. */
@Composable
private fun WholeWords(said: String, ink: Color, modifier: Modifier) {
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val style = remember(said, constraints.maxWidth) {
            fun wide(text: String, size: Float) = measure.measure(text, androidx.compose.ui.text.TextStyle(fontFamily = AppFont, fontSize = size.sp), softWrap = false, maxLines = 1).size.width
            val size = generateSequence(Look.Small.value) { it - 0.5f }.takeWhile { it >= 9f }.firstOrNull { size -> said.split(' ').all { wide(it, size) <= constraints.maxWidth } } ?: 9f
            androidx.compose.ui.text.TextStyle(fontFamily = AppFont, fontSize = size.sp, lineHeight = 15.sp)
        }
        Text(said, color = ink, style = style, maxLines = 2)
    }
}

/**
 * The same in setup: plain text. Another folder is picked on the page Games folder.
 */
@Composable
internal fun StorageLine(said: String, short: String, over: Boolean) {
    val ink = if (over) Px.Need else Px.Dim
    Row(
        Modifier.heightIn(min = 26.dp).padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        // The room is said on one line: where all of it does not fit, without the storage's name. Only what is too long even so takes two, and a number keeps its unit.
        val style = androidx.compose.ui.text.TextStyle(fontFamily = AppFont, fontSize = Look.Small, lineHeight = 15.sp)
        val measure = androidx.compose.ui.text.rememberTextMeasurer()
        BoxWithConstraints(Modifier.weight(1f, fill = false)) {
            val fits = remember(said, constraints.maxWidth) { measure.measure(said, style, softWrap = false, maxLines = 1).size.width <= constraints.maxWidth }
            Text((if (fits || over) said else short).replace(Regex("(\\d) ([KMG]B)"), "$1\u00a0$2"), color = ink, style = style, maxLines = 2)
        }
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
        GroupLabel(io.github.anakin06labs.pixelrelay.core.Systems.fullName(system)) { }
        // Under the name, where it has the whole width: beside a long name it would be cut.
        Row(Modifier.padding(start = 2.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) { MissingMark(false) }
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
internal fun HelperCard(title: String, line: String = "", lead: (@Composable () -> Unit)? = null, focus: Any? = null, onClick: (() -> Unit)? = null, end: @Composable () -> Unit = {}) {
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
            if (line.isNotEmpty()) Text(line, color = Px.Dim, fontFamily = AppFont, fontSize = Look.Body, lineHeight = 16.sp)
        }
        end()
    }
}

/** A numbered step. */
@Composable
internal fun HelperStepCard(number: Int, step: HelperStep) = HelperCard(step.title, step.line, lead = {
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
 * be done there, in three steps, and then how it stands. The helper is looked for as long as the page is open. A copy goes on without the page (PR-SETUP-3.22).
 */
@Composable
internal fun MoveHelperPage(session: SetupSession, step: Int?) {
    val mover = LibraryStep.mover ?: return
    val now by mover.state.collectAsState()
    // The player is at the PC now, and the helper lets a handheld go that falls asleep.
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val leave = { mover.leave(); session.helping = false }
    androidx.lifecycle.compose.LifecycleResumeEffect(mover) { mover.front(true); onPauseOrDispose { mover.front(false) } }
    val said = MovePage.said(now, mover.name); val main = MovePage.main(now)
    // "Continue" leads to the games that came, and Back to the three steps, for more. Until then the player is at the PC, and there is nothing to go on to: Back alone.
    val back = { if (main != null) mover.again() else leave() }
    BackHandler { back() }
    SetupPage(MovePage.disko(now), Prop.SERVER_ON, MovePage.HEADING, MovePage.LINE, step, back, main, Unit, onMain = leave) {
        if (said != null) HelperNow(said, MovePage.fraction(now))
        else for ((at, one) in MovePage.STEPS.withIndex()) HelperStepCard(at + 1, one)
    }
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
    if (said.address) line(plain("Download: " + ServerGuideWords.ADDRESS), Px.Dim, Look.Body, 16.sp)
}
