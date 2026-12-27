package io.github.anakin06labs.pixelrelay.app

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.Image
import io.github.anakin06labs.pixelrelay.core.Systems
import java.io.File
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.SaveRows
import io.github.anakin06labs.pixelrelay.core.PairingStart
import io.github.anakin06labs.pixelrelay.core.PairingStatus
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.SaveScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The steps setup has (PR-SETUP-1): Welcome, Access, Server, Set up game library, Appearance, Your saves. */
const val SETUP_STEPS = SetupSteps.COUNT

fun backgroundAllowed(context: Context): Boolean = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

/** What Android has allowed of the five rows of Access, in their order. */
fun accessGiven(context: Context): List<Boolean> = listOf(
    Engine.hasAllFilesAccess(),
    backgroundAllowed(context),
    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
    Settings.canDrawOverlays(context),
    Foreground.allowed(context),
)

/**
 * What setup has found and settled since it was opened (PR-SETUP-1.15). It is kept above the steps, so going back and
 * forward between them repeats no work: the servers found stay found, the games compared stay compared, and the
 * emulators looked through keep their marks. What lasts longer is kept by the app itself: the server, the permissions,
 * the games folder and the saves.
 */
internal class SetupSession(private val engine: Engine, context: Context, private val scope: CoroutineScope) {
    val link = ServerLink(engine, context, scope)
    /** "I need a server" is open: the helper's page. */
    var helper by mutableStateOf(false)

    // ---- Set up game library ----
    /** The page has asked for the games to be read and compared, and that is not over. */
    var asked by mutableStateOf(false)
    /** In that, the games are still being read; then they are compared. */
    var reading by mutableStateOf(false)
    /** The page has asked once, and it is over. */
    var tried by mutableStateOf(false)
    /** The games folders that were compared, to see whether another one was chosen since. */
    var comparedFolders: List<String>? = null

    /** Reads the games on this handheld and compares them with the server. Once at a time. */
    fun compare() {
        if (asked) return
        asked = true; reading = true; notWritten = false
        scope.launch {
            val watch = launch { engine.library.flow.dropWhile { !(it.loading && it.hereRead == null) }.first { it.hereRead != null }; reading = false }
            withContext(Dispatchers.IO) { runCatching { engine.library.refreshNow() } }
            watch.cancel()
            val folders = engine.library.romsRoots.map { it.path }
            // Another games folder: what was chosen to move is dropped, and nothing is ticked.
            if (comparedFolders != null && comparedFolders != folders) { upload = emptySet(); download = emptySet(); moved = null; passedUnknown = false }
            comparedFolders = folders
            reading = false; tried = true; asked = false
        }
    }

    // ---- Moving games (PR-SETUP-3.5 to 3.9) ----
    /** The systems ticked to upload, and to download. Nothing is ticked to start with. */
    var upload by mutableStateOf(setOf<String>())
    var download by mutableStateOf(setOf<String>())
    /** The list of systems that is open: Upload's (true), Download's (false), or none. */
    var choosing by mutableStateOf<Boolean?>(null)
    /** The folder whose list of consoles is open, or none. */
    var console by mutableStateOf<String?>(null)
    /** The folders whose console is not known were left as they are, with "Next". */
    var passedUnknown by mutableStateOf(false)
    /** The package is being written. */
    var writing by mutableStateOf(false)
    /** The package could not be written: the server did not say what it holds. */
    var notWritten by mutableStateOf(false)
    /** The helper's page is open, for this package. */
    var run by mutableStateOf<GamePackage.Run?>(null)
    /** How the run on show has ended, once the games were read again: until then the page still counts. */
    var ended by mutableStateOf(MovePage.End.NONE)
    var progress by mutableStateOf(MovePage.Progress(0, 0, 0, 0))
    /** What a finished run moved: how many up, how many down. */
    var moved by mutableStateOf<Pair<Int, Int>?>(null)

    /** "Move games": everything is written into one package, and the helper's page opens. */
    fun move() {
        val mover = LibraryStep.mover ?: return
        if (writing) return
        writing = true
        scope.launch {
            val written = withContext(Dispatchers.IO) { runCatching { mover.move(upload, download) }.getOrNull() }
            writing = false
            if (written == null) notWritten = true
            else { ended = MovePage.End.NONE; progress = MovePage.Progress(written.content.down, 0, written.content.up, 0); moved = null; run = written }
        }
    }

    // ---- Your saves ----
    var running by mutableStateOf(false)
    var notReached by mutableStateOf(false)
    /** The emulator in hand, by its name, which one it is, and of how many. */
    var inHand by mutableStateOf<String?>(null)
    var step by mutableStateOf<Int?>(null)
    var of by mutableStateOf<Int?>(null)
    /** The emulators that were looked through, by name. */
    var done by mutableStateOf(setOf<String>())
    /** The cards as they were last worked out: shown at once when the step is opened again. */
    var tiles by mutableStateOf<List<Engine.Tile>?>(null)
    /** Whether Unlock was done when the Unlock page was opened from here. */
    var unlockedBefore = true

    /** The first sync, started by the player (PR-SETUP-1.13): the emulators are looked through one after the other. */
    fun sync() {
        if (running) return
        running = true; notReached = false; inHand = null; step = null; of = null
        scope.launch {
            val watch = launch {
                engine.progress.collect { now ->
                    if (now != null) { inHand?.let { if (it != now.name) done = done + it }; inHand = now.name; step = now.step; of = now.of }
                }
            }
            withContext(Dispatchers.IO) {
                // Done when what the page shows will not change by itself any more: the look at everything, its save states,
                // and one more look where the first one moved saves. Home then opens as it will stay (PR-SETUP-3.16).
                for (round in 0 until 3) {
                    if (round > 0 && engine.tiles().none { it.mark == Engine.Mark.GOING || it.words == Engine.LAST_SAVE }) break
                    runCatching { engine.sync("setup") }
                    delay(200); val until = System.currentTimeMillis() + 90_000
                    while (engine.busy && System.currentTimeMillis() < until) delay(200)
                }
            }
            watch.cancel()
            val now = withContext(Dispatchers.IO) { engine.tiles() }
            tiles = now
            notReached = SavesStep.unreached(now)
            if (!notReached) { done = now.map { it.name }.toSet(); inHand = null; engine.store.serverUrl?.let { engine.store.setText(SYNCED_WITH, it) } }
            running = false
        }
    }

    companion object {
        /** The server the first sync of setup went through with: opened again, the last step shows its result at once. */
        const val SYNCED_WITH = "setupSynced"
        /** Setup was finished on this device once. */
        const val FINISHED_ONCE = "setup:finishedOnce"
    }
}

/**
 * Setup (PR-SETUP-1): six steps, led by Disko, the same on a first device and an added one. Welcome, what Android has
 * to allow, the server, the game library, the look, and the saves of every emulator found. Nothing is asked about an
 * emulator and no saves folder is picked. No page moves on by itself: a button lights up, and the player presses it.
 */
@Composable
fun Onboarding(engine: Engine, refresh: Int, startPage: Int? = null, changed: () -> Unit) {
    val context = LocalContext.current
    val store = engine.store
    val scope = rememberCoroutineScope()
    val session = remember { SetupSession(engine, context, scope) }
    // Opened again from Settings, B on Welcome leads back there. A device that has no server is not that.
    val again = remember { SetupSteps.again(store.flag(SetupSession.FINISHED_ONCE), store.setupDone, store.paired, Engine.hasAllFilesAccess()) }
    var index by rememberSaveable {
        mutableIntStateOf(startPage?.coerceIn(SetupSteps.WELCOME, SetupSteps.SAVES) ?: SetupSteps.opensAt(store.setupDone, Engine.hasAllFilesAccess(), backgroundAllowed(context), store.paired))
    }
    // A page opened from a step: the Unlock page, or the games folders.
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    val finish = {
        // An emulator not found yet is left undecided: it is picked up at its first save (PR-FIND-1).
        store.setupDone = true
        store.setFlag("fromStart", false)
        store.setFlag(SetupSession.FINISHED_ONCE, true)
        engine.activity.add("Setup finished.")
        SyncService.ensureRunning(context)
        engine.library.refreshSoon()
        changed()
    }
    val leave = {
        val was = sub
        sub = null
        // Back from the Unlock page with Unlock done: the unlocked emulators are looked through (PR-SETUP-2).
        if (was == "unlock" && !session.unlockedBefore && ProtectedAccess.paired(context)) session.sync()
        changed()
    }
    sub?.let { page ->
        BackHandler { leave() }
        FitToScreen { Box(Modifier.fillMaxSize().padding(PagePadding)) {
            when (page) {
                "unlock" -> UnlockPage(engine, leave)
                // The folder browser, for a games folder to choose or to change.
                else -> SetupBrowser(engine, page.substringAfter('|'), leave)
            }
        } }
        return
    }
    val forward = { index = SetupSteps.after(index) }
    val backward = { index = SetupSteps.before(index) }
    // On the game library step B belongs to the page that is open in it: a list, the helper's page, or the rows.
    BackHandler(enabled = index > SetupSteps.WELCOME && index != SetupSteps.LIBRARY) { backward() }

    FitToScreen { Box(Modifier.fillMaxSize().padding(PagePadding)) {
        when (index) {
            SetupSteps.WELCOME -> Welcome(again, forward) { store.setupDone = true; MainActivity.wanted.value = "settings"; changed() }
            SetupSteps.ACCESS -> AccessPage(refresh, backward, changed, forward)
            SetupSteps.SERVER -> ServerPage(engine, session, refresh, SetupSteps.SERVER, backward, changed, forward)
            SetupSteps.LIBRARY -> LibraryPage(engine, session, SetupSteps.LIBRARY, backward, forward) { sub = FolderBrowser.gamesRoute(it) }
            SetupSteps.LOOK -> LookPage(engine, backward, forward)
            else -> SavesPage(engine, session, backward, { session.unlockedBefore = ProtectedAccess.paired(context); sub = "unlock" }, finish)
        }
    } }
}

/**
 * The server step by itself, as Settings opens it (PR-SETUP-1.15): it shows the server that is connected at once, and
 * has no step counter and no "Next". Leaving it leads back to where it was opened from.
 */
@Composable
fun SetupServerPage(engine: Engine, refresh: Int, back: () -> Unit, changed: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session = remember { SetupSession(engine, context, scope) }
    ServerPage(engine, session, refresh, null, back, changed, null)
}

/**
 * Set up game library by itself, as Settings opens it (PR-SETUP-3.12): the same page, not tied to the steps before it,
 * with no step counter and no "Next". [folders] opens the folder browser, for a games folder to add or, given one, to change.
 */
@Composable
fun SetupLibraryPage(engine: Engine, folders: (String?) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session = remember { SetupSession(engine, context, scope) }
    LibraryPage(engine, session, null, back, null, folders)
}

// ------------------------------------------------------------------------------- what every page is made of

/** Takes the highlight when [key] is given or changes: as a page opens, and when what the page waited for has happened (PR-SCREEN-7). */
@Composable
internal fun Modifier.takesHighlight(key: Any?): Modifier {
    val requester = remember { FocusRequester() }
    if (key != null) LaunchedEffect(key) { runCatching { requester.requestFocus() } }
    return focusRequester(requester)
}

/** The letter of the controller's button that presses what it stands on. */
@Composable
private fun LetterCap(letter: String, onAccent: Boolean) {
    val fill = if (onAccent) Color.Black else Px.Ink
    Box(
        Modifier.height(20.dp).widthIn(min = 20.dp).drawBehind { drawRoundRect(fill, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)) }.padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) { Text(letter, color = if (onAccent) Color.White else Px.Bg, fontFamily = HeadFont, fontSize = 13.sp, lineHeight = 13.sp, maxLines = 1) }
}

/**
 * A button at the foot of a setup page (PR-SCREEN-7.2). Back carries the letter B. The main button shows the letter A
 * while the highlight is on it; a dim one cannot be pressed and shows no letter.
 */
@Composable
private fun FootButton(text: String, onClick: () -> Unit, enabled: Boolean = true, main: Boolean = true, focus: Any? = null) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val fill = if (!enabled) Px.Panel else if (main) Px.Accent else Px.PanelHi
    val ink = if (!enabled) Px.Dim.copy(alpha = 0.5f) else if (main) Px.OnAccent else Px.Ink
    Row(
        Modifier.padding(end = 4.dp, bottom = 4.dp).takesHighlight(focus.takeIf { enabled })
            .highlight(focused, ChipCorner, onAccent = fill == Px.Accent)
            .pixelPanel(fill, border = if (fill == Px.Accent) Color.Transparent else Px.Rim, shadow = false, corner = ChipCorner)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = ChipSize).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!main) { if (enabled) KeyCap(PadKey.B); PixelIcon(PxIcon.Left, 18.dp, ink) }
        if (main && enabled && focused) LetterCap("A", onAccent = true)
        Text(text, color = ink, fontFamily = HeadFont, fontSize = 16.sp)
    }
}

/**
 * A page of setup, and the Unlock page (PR-SETUP-1, PR-SETUP-2): Disko with his one line and his scene on the left, the
 * heading in capitals, one line under it and the page's rows on the right, the counter bottom left, Back and the main
 * button at the foot. Nothing floats over it.
 */
@Composable
internal fun SetupPage(
    disko: Pair<Mood, String>, prop: Prop, heading: String, line: String, step: Int?,
    back: (() -> Unit)?, main: Main?, mainFocus: Any?, onMain: () -> Unit, backLit: Boolean = true,
    /** A strip kept in view at the foot of a list that scrolls. */
    under: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    StagePage(
        disko.first, disko.second, prop, heading, line, step = step?.plus(1), of = SetupSteps.COUNT, setup = true, under = under,
        footer = {
            if (back != null) FootButton("Back", back, enabled = backLit, main = false) else Spacer(Modifier.width(1.dp))
            if (main != null) FootButton(main.text, onMain, enabled = main.lit, focus = mainFocus) else Spacer(Modifier.width(1.dp))
        },
        content = content,
    )
}

/** How a button looks inside a row or a strip. It is pressed with its row: the highlight is on the row. */
@Composable
internal fun ButtonLook(text: String) {
    Box(
        Modifier.pixelPanel(Px.PanelHi, shadow = false, corner = ChipCorner).defaultMinSize(minWidth = 86.dp, minHeight = 36.dp).padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp, maxLines = 1) }
}

/**
 * A row of a setup page (PR-SCREEN-1): its icon or number, its name, what it is for, and at its right end a mark or a
 * button. A row with a button is pressed as a whole, by A or by a tap. A row with nothing to press is passed over by
 * the highlight, unless [reach] says it can stand on it.
 */
@Composable
internal fun SetupRow(
    icon: PxIcon?, name: String, line: String, modifier: Modifier = Modifier, nameWidth: Dp = 190.dp,
    lead: (@Composable () -> Unit)? = null, note: String? = null, code: String? = null, small: String? = null,
    sign: Sign? = null, bar: Boolean = false, button: String? = null,
    focus: Any? = null, reach: Boolean = false, onFocus: (() -> Unit)? = null,
    trail: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val press = when {
        onClick != null -> Modifier.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
        reach -> Modifier.focusable(interactionSource = source)
        else -> Modifier
    }
    Row(
        modifier.fillMaxWidth().takesHighlight(focus).onFocusChanged { if (it.isFocused) onFocus?.invoke() }.highlight(focused).pixelPanel(Px.Panel).then(press)
            .heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (lead != null) lead() else if (icon != null) PixelIcon(icon, 22.dp, Px.Dim)
        Text(name, color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp, lineHeight = 20.sp, modifier = Modifier.width(nameWidth))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (code != null) Text(code, color = Px.Accent, fontFamily = ArcadeFont, fontSize = 22.sp, letterSpacing = 2.sp, maxLines = 1)
            if (line.isNotEmpty()) Text(line, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
            if (small != null) Text(small, color = Px.Ink, fontFamily = ArcadeFont, fontSize = 11.sp, maxLines = 1)
            if (note != null) Text(note, color = Px.Need, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
        }
        trail?.invoke()
        if (bar) WorkingBar(Modifier.width(110.dp))
        if (sign != null) SignMark(sign, 26.dp)
        if (button != null) ButtonLook(button)
    }
}

/**
 * The one strip of a page (PR-SCREEN-2.5): where things stand, a count where there is one, the bar while work goes on,
 * a mark when it has ended. With a button it is pressed as a whole, like a row.
 */
@Composable
internal fun SetupStrip(strip: Strip, fraction: Float? = null, focus: Any? = null, onClick: (() -> Unit)? = null) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val press = if (strip.button != null && onClick != null) Modifier.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick) else Modifier
    Row(
        Modifier.fillMaxWidth().takesHighlight(focus).highlight(focused).pixelPanel(Px.PanelLow).then(press).heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(strip.text, color = Px.Ink, fontFamily = BodyFont, fontSize = 22.sp, lineHeight = 22.sp, modifier = Modifier.weight(1f))
        if (strip.count.isNotEmpty()) Text(strip.count, color = Px.Dim, fontFamily = BodyFont, fontSize = 22.sp, lineHeight = 22.sp, maxLines = 1)
        if (strip.bar) { if (fraction != null) PixelBar(fraction, Modifier.width(110.dp)) else WorkingBar(Modifier.width(110.dp)) }
        strip.sign?.let { SignMark(it, 26.dp) }
        strip.button?.let { ButtonLook(it) }
    }
}

/** What went wrong, under the rows, in the color of what needs the player. */
@Composable
private fun Trouble(text: String?) {
    if (!text.isNullOrEmpty()) Text(text, color = Px.Need, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
}

// ------------------------------------------------------------------------------------- 1. welcome

/** A handheld, for the welcome scene: lit with a game on it, or waiting. */
@Composable
private fun Handheld(lit: Boolean, modifier: Modifier = Modifier) {
    val accent = Px.Accent
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val b = w * 0.03f
        drawRect(Color.Black, Offset(b, b), Size(w, h))
        drawRect(Color.Black, size = size)
        drawRect(Color(0xFF2B2B31), Offset(b, b), Size(w - b * 2, h - b * 2))
        drawRect(Color.Black, Offset(w * 0.28f, h * 0.14f), Size(w * 0.44f, h * 0.72f))
        if (lit) {
            drawRect(accent.copy(alpha = 0.9f), Offset(w * 0.3f, h * 0.18f), Size(w * 0.4f, h * 0.64f))
            drawRect(Color.Black, Offset(w * 0.42f, h * 0.42f), Size(w * 0.07f, h * 0.2f))
            drawRect(Color.White, Offset(w * 0.56f, h * 0.3f), Size(w * 0.05f, h * 0.1f))
        }
        // The pad on the left, two buttons on the right.
        val k = w * 0.035f
        drawRect(Color.Black, Offset(w * 0.11f, h * 0.44f), Size(k * 3, k))
        drawRect(Color.Black, Offset(w * 0.11f + k, h * 0.44f - k), Size(k, k * 3))
        drawRect(if (lit) accent else Color(0xFF55555E), Offset(w * 0.8f, h * 0.54f), Size(k * 1.2f, k * 1.2f))
        drawRect(if (lit) accent else Color(0xFF55555E), Offset(w * 0.87f, h * 0.38f), Size(k * 1.2f, k * 1.2f))
    }
}

/**
 * The first page (PR-SETUP-1): the app's name, what it does in four words, and Disko acting it out. A save leaves one
 * handheld, is kept on the server, and is ready on the next. The server has no name on it. It has one state, no Back,
 * and "Start" can be pressed at once.
 */
@Composable
private fun Welcome(again: Boolean, start: () -> Unit, toSettings: () -> Unit) {
    // B does nothing here. Opened again from Settings, it returns there.
    BackHandler { if (again) toSettings() }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(WelcomeStep.NAME, color = Px.Ink, fontFamily = ArcadeFont, fontSize = 38.sp, maxLines = 1)
            Box(Modifier.size(width = 18.dp, height = 38.dp).pixelPanel(Px.Accent, shadow = false, borderWidth = 0.dp))
        }
        Text(WelcomeStep.LINE, color = Px.Dim, fontFamily = BodyFont, fontSize = 28.sp, modifier = Modifier.padding(top = 10.dp))
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
            Row(
                Modifier.fillMaxWidth().height(170.dp).drawBehind {
                    floor(if (Px.dark) Color(0x8C000000) else Px.Rim, 3.dp.toPx())
                }.padding(horizontal = 30.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Handheld(true, Modifier.padding(bottom = 4.dp).size(width = 180.dp, height = 96.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.BottomCenter) {
                    Column(horizontalAlignment = Alignment.Start) {
                        StageSpeech(WelcomeStep.DISKO, Modifier.wrapContentWidth(Alignment.Start, unbounded = true), oneLine = true)
                        Mascot(Mood.HAPPY, 72.dp, Modifier.padding(start = 8.dp, bottom = 1.dp))
                    }
                }
                StageProp(Prop.SERVER_ON, Modifier.padding(bottom = 3.dp).size(width = 118.dp, height = 124.dp))
                Box(Modifier.weight(1f))
                Box(Modifier.padding(bottom = 4.dp)) { Handheld(false, Modifier.size(width = 180.dp, height = 96.dp)) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, start = 30.dp, end = 30.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                for ((number, words) in WelcomeStep.LABELS) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(number, color = Px.Accent, fontFamily = ArcadeFont, fontSize = 13.sp)
                        Text(words, color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp, maxLines = 1)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            StageSteps(1, SetupSteps.COUNT)
            FootButton(WelcomeStep.MAIN.text, start, focus = Unit)
        }
    }
}

// --------------------------------------------------------------------------------------- 2. access

/**
 * Access (PR-SETUP-1.8): what Android has to allow, in two groups. A row ticks itself as soon as Android reports it,
 * and the highlight moves to the next row still open. Disko's line belongs to the row that is highlighted.
 */
@Composable
private fun AccessPage(refresh: Int, back: () -> Unit, changed: () -> Unit, next: () -> Unit) {
    val context = LocalContext.current
    val app = Uri.parse("package:${context.packageName}")
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1_000); tick++ } }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Refused before: Android no longer asks, so the app's own notification settings are opened.
        if (!granted) runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
        changed()
    }
    // How each is asked for: in Android's own question, or on its own settings page.
    val asks: List<() -> Unit> = remember {
        listOf(
            { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, app)) } },
            { runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app)) } },
            { askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) },
            { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app)) } },
            { runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } },
        )
    }
    val given = remember(refresh, tick) { accessGiven(context) }
    // Where the highlight is asked to stand: a row, or null for "Next". Asked again, by [turn], each time a row ticks itself.
    var target by remember { mutableStateOf(AccessStep.first(given)) }
    var turn by remember { mutableIntStateOf(0) }
    val before = remember { arrayOf(given) }
    LaunchedEffect(given) {
        val ticked = given.indices.firstOrNull { given[it] && !before[0][it] }
        before[0] = given
        if (ticked != null) { target = AccessStep.afterTick(given, ticked); turn++ }
    }
    // Disko's line is for the row the highlight is on; on Back or "Next" he keeps the line he said last.
    var at by rememberSaveable { mutableIntStateOf(-1) }
    val shown = if (at >= 0) at else AccessStep.first(given) ?: 0

    SetupPage(
        AccessStep.says(shown, given[shown]), Prop.BATTERY, AccessStep.HEADING, "", SetupSteps.ACCESS,
        back, AccessStep.main(given), if (target == null) "next$turn" else null, next,
    ) {
        for (needed in listOf(true, false)) {
            StageLabel(AccessStep.label(needed))
            for (i in AccessStep.rows.indices.filter { AccessStep.rows[it].needed == needed }) {
                val row = AccessStep.rows[i]
                SetupRow(
                    row.icon, row.name, row.line, sign = Sign.SYNCED.takeIf { given[i] }, button = AccessStep.button(given[i]),
                    focus = if (target == i) "row$turn" else null, reach = true, onFocus = { at = i },
                    onClick = if (given[i]) null else ({ at = i; asks[i]() }),
                )
            }
        }
    }
}

// --------------------------------------------------------------------------------------- 3. server

/** A QR code for [text], drawn by the app itself. Nothing is sent anywhere to make it. */
@Composable
fun QrCode(text: String, size: Dp, modifier: Modifier = Modifier) {
    val matrix = remember(text) { runCatching { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(com.google.zxing.EncodeHintType.MARGIN to 1)) }.getOrNull() }
    Canvas(modifier.size(size)) {
        drawRect(Color.White)
        val m = matrix ?: return@Canvas
        val cell = this.size.width / m.width
        for (y in 0 until m.height) for (x in 0 until m.width) if (m[x, y]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
    }
}

/**
 * Finding and connecting to the server, as state the page reads. It searches the network once and keeps what it found,
 * notices a server that has only just been set up and still waits for its first account, and shows the code to
 * approve. The app never sees the server password.
 */
internal class ServerLink(private val engine: Engine, private val context: Context, private val scope: CoroutineScope) {
    var looked by mutableStateOf(false)
    /** A search of the whole network is under way. */
    var searching by mutableStateOf(false)
    var found by mutableStateOf<List<FoundServer>>(emptyList())
    var typing by mutableStateOf(false)
    var address by mutableStateOf("")
    var pairing by mutableStateOf<PairingStart?>(null)
    var chosen by mutableStateOf("")
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    /** How the last code ended without being approved, or null. A new one is asked for only when the user presses for it (PR-SETUP-4). */
    var lapsed by mutableStateOf<String?>(null)

    /** One search of the whole network. A server is shown the moment it answers, not when the whole search is over. */
    fun search() {
        if (searching) return
        searching = true
        scope.launch {
            val all = withContext(Dispatchers.IO) { runCatching { Discovery.find { server -> if (found.none { it.url == server.url }) found = found + server } }.getOrDefault(emptyList()) }
            found = (found + all).distinctBy { it.url }
            searching = false
            looked = true
        }
    }

    /**
     * While a page is open: the servers that are known are asked again, so that one whose first account was made since
     * gets its button. With [searchOn], and none known, the network is searched again and again: the helper's page
     * waits for a server to appear.
     */
    suspend fun watch(searchOn: Boolean) {
        while (true) {
            delay(3_000)
            if (pairing != null || busy || searching) continue
            val known = found
            if (known.isNotEmpty()) {
                val now = withContext(Dispatchers.IO) { known.map { Discovery.look(it.url, 1_500) ?: it } }
                if (found == known) found = now
            } else if (searchOn) search()
        }
    }

    /** Looks until told to stop. With nothing found it searches the whole network; with something found it only asks those again. */
    suspend fun keepLooking() {
        while (true) {
            if (pairing == null && !busy) {
                val known = found
                val now = withContext(Dispatchers.IO) {
                    // A server is shown the moment it answers, not when the whole search is over.
                    if (known.isEmpty()) Discovery.find { server -> if (found.none { it.url == server.url }) found = found + server }
                    else known.mapNotNull { Discovery.look(it.url, 1_500) }.ifEmpty { Discovery.find() }
                }
                found = now
                looked = true
            }
            delay(if (found.isEmpty()) 5_000 else 3_000)
        }
    }

    fun connect(url: String) {
        // An address typed without "http://" is still an address.
        val typed = url.trim().trimEnd('/')
        val clean = if ("://" in typed) typed else "http://$typed"
        val host = runCatching { java.net.URI(clean).host }.getOrNull().orEmpty().lowercase()
        // "localhost" is this handheld, not the computer the server runs on: said plainly, since it works in a browser on that computer.
        if (host == "localhost" || host.startsWith("127.") || host == "::1" || host == "[::1]") {
            message = "Enter the address of the PC, not \"localhost\""
            return
        }
        busy = true
        message = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val server = Discovery.look(clean) ?: return@withContext ServerStep.NOT_FOUND
                if (Discovery.tooOld(server.version)) return@withContext "That is RomM ${server.version}. PixelRelay needs 5.5 or newer."
                if (server.fresh) return@withContext ServerStep.NO_ACCOUNT
                runCatching { RommClient(clean).startPairing(Engine.deviceIdentifier(context), android.os.Build.MODEL, Engine.appVersion(context)) }
                    .fold({ it }, { Diag.error("pairing", it); "The server did not start the approval. Try again." })
            }
            busy = false
            if (result is PairingStart) { chosen = clean; lapsed = null; pairing = result } else message = result as String
        }
    }

    /** A code that was refused or ran out: it is taken off the page and that is said. No new one is asked for here. */
    fun ended(status: PairingStatus) {
        lapsed = ServerStep.ended(status == PairingStatus.Denied)
        message = null
        pairing = null
    }

    /** A new code from the server the last one was for. */
    fun again() = connect(chosen)

    /** Waits for the code to be approved on the server. Returns true once this device is connected. */
    suspend fun awaitApproval(current: PairingStart): Boolean {
        var wait = current.pollEverySeconds
        while (true) {
            delay(wait * 1000)
            val status = try {
                withContext(Dispatchers.IO) { RommClient(chosen).pollPairing(current.deviceCode) }
            } catch (error: Exception) {
                message = "Connection to the server lost."
                continue
            }
            when (status) {
                PairingStatus.Pending -> message = null
                PairingStatus.SlowDown -> wait += 5
                PairingStatus.Denied, PairingStatus.Expired -> { ended(status); return false }
                is PairingStatus.Approved -> {
                    withContext(Dispatchers.IO) { engine.connect(chosen, status.token, status.deviceId, status.scopes) }
                    pairing = null
                    return true
                }
            }
        }
    }
}

/**
 * Connecting a server, the same in setup and in Settings (PR-SETUP-4): what is found on the network, an address typed, the guide
 * for someone with none, and the code to approve, as a picture for a phone too. Without a [guide] it is for the one server
 * that is connected already, which is asked for more: only the code is shown.
 */
@Composable
internal fun ConnectCards(link: ServerLink, guide: (() -> Unit)?) {
    val context = LocalContext.current
    val current = link.pairing
    val fresh = link.found.filter { it.fresh }
    val ready = link.found.filter { !it.fresh }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            current != null -> {
                PixelCard(Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("APPROVE THIS CODE", color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                            Text(current.userCode, color = Px.Accent, fontFamily = ArcadeFont, fontSize = 28.sp, letterSpacing = 2.sp)
                            Text("Scan with your phone, or open on your PC:", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
                            Text(current.approvalUrl, style = TechText, color = Px.Ink)
                        }
                        QrCode(current.approvalUrl, 112.dp)
                    }
                    // A phone on a VPN does not reach an address inside the home network. What to do is the part in color.
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        NeedMark(18.dp)
                        Text(
                            androidx.compose.ui.text.buildAnnotatedString {
                                append("Page not loading? ")
                                pushStyle(androidx.compose.ui.text.SpanStyle(color = Px.Need)); append("Turn off VPN"); pop()
                            },
                            color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp,
                        )
                    }
                    StageRule()
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        PixelButton("Open", { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(current.approvalUrl))) } }, primary = false, autoFocus = current.deviceCode)
                        PixelButton("Cancel", { link.pairing = null }, primary = false)
                        Text("Waiting…", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
                        WorkingBar(Modifier.width(110.dp))
                    }
                }
            }
            // The code was refused or ran out: said, with the one button that asks for a new one. None is asked for by itself.
            link.lapsed != null && !link.busy -> PixelCard(Modifier.fillMaxWidth()) {
                StageRow(link.lapsed.orEmpty(), "A new code is needed", lead = { NeedMark() }, lineColor = Px.Ink) { PixelButton("Try again", { link.again() }, icon = PxIcon.Server, autoFocus = Unit) }
            }
            guide == null -> if (link.busy) WorkingBar(Modifier.width(110.dp))
            else -> {
                for (server in ready) PixelCard(Modifier.fillMaxWidth()) {
                    StageRow("Found on your network", server.url + " · RomM " + server.version, lineColor = Px.Ink) {
                        PixelButton("Connect", { link.connect(server.url) }, enabled = !link.busy, icon = PxIcon.Server, autoFocus = server.url)
                    }
                }
                for (server in fresh) PixelCard(Modifier.fillMaxWidth()) {
                    StageRow("Found your new server", server.url + " · RomM " + server.version, lineColor = Px.Ink)
                    StageRule()
                    StageRow("Make your account on the PC", "Setup then continues") { WorkingBar(Modifier.width(90.dp)) }
                }
                // The two ways forward are on the page from the first moment. Looking goes on behind them, and a server that is found appears above.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PixelCard(Modifier.weight(1f)) {
                        Text("I HAVE A SERVER", color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                        Text("Enter the server address", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.height(44.dp))
                        PixelButton("Type", { link.typing = true }, primary = link.found.isEmpty(), autoFocus = if (link.found.isEmpty() && !link.typing) Unit else null)
                    }
                    PixelCard(Modifier.weight(1f)) {
                        Text("I NEED A SERVER", color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                        Text(ServerStep.NEED_LINE, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.height(44.dp))
                        PixelButton("Guide", guide, primary = link.found.isEmpty())
                    }
                }
                if (link.typing) {
                    PixelField(link.address, { link.address = it }, "http://192.168.1.20:8080", Modifier.fillMaxWidth(), address = true) { if (link.address.length > 8) link.connect(link.address) }
                    PixelButton("Connect", { link.connect(link.address) }, enabled = !link.busy && link.address.length > 8, icon = PxIcon.Server)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    WorkingBar(Modifier.width(110.dp))
                    Text(if (link.busy) "Connecting to the server…" else if (link.found.isEmpty()) (if (link.looked) "Still searching the network…" else "Searching the network…") else "Searching for other servers…", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
                }
            }
        }
        link.message?.let { Text(it, color = Px.Bad, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp) }
    }
}

/** One of the four parts of the server guide: its number and a small picture, what to do, one line on it, and a button when it has one. All four are the same size. */
@Composable
private fun GuideTile(number: String, prop: Prop, name: String, line: String, modifier: Modifier = Modifier, lineColor: Color = Px.Dim, extra: (@Composable () -> Unit)? = null) {
    Row(
        modifier.height(166.dp).padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberMark(number)
            StageProp(prop, Modifier.size(width = 58.dp, height = 62.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(name, color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp, lineHeight = 20.sp, maxLines = 1)
            Text(line, color = lineColor, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
            extra?.invoke()
        }
    }
}

/**
 * For someone with no server: what one is, and the four things to do that end with it running on
 * their Windows PC. Each part is an instruction, with a picture and one line that says exactly what
 * happens, so nobody has to know already what a server or "the helper" is.
 */
@Composable
fun ServerGuide(step: Int? = 3, of: Int = SETUP_STEPS, back: () -> Unit) {
    StagePage(
        Mood.HAPPY, "I'll set one up with you.", Prop.SERVER_OFF,
        "Set up a server", HelperPage.LINE,
        step = step, of = of, back = back.takeIf { step == null },
        footer = { if (step != null) PixelButton("Back", back, primary = false, icon = PxIcon.Left, autoFocus = Unit) },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GuideTile("1", Prop.PC, "Windows PC", "One that stays on while you play", Modifier.weight(1f))
            // The installer is fetched on the PC, from the project's own page: the PC needs the internet for the rest anyway, and
            // the newest installer is always the one there. Nothing is copied off the handheld (PR-SETUP-4).
            GuideTile("2", Prop.FILE, "Installer", ServerGuideWords.GET, Modifier.weight(1f)) {
                Text(ServerGuideWords.ADDRESS, color = Px.Ink, fontFamily = ArcadeFont, fontSize = 11.sp, maxLines = 1)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GuideTile("3", Prop.SERVER_OFF, "Run it", "Double-click it on the PC. Expect one restart", Modifier.weight(1f))
            GuideTile("4", Prop.SERVER_ON, "Account", "Make it on the PC, then come back here", Modifier.weight(1f))
        }
    }
}

/** Where the installer for a server is fetched, as the page says it. The address is the project's own page, which does not change. */
object ServerGuideWords {
    const val GET = "On the PC, open this page and download it"
    const val ADDRESS = "github.com/anakin06-labs/PixelRelay"
}

@Composable
fun NumberMark(number: String) {
    Box(Modifier.size(30.dp).pixelPanel(Px.Accent, shadow = false, borderWidth = 2.dp), contentAlignment = Alignment.Center) {
        Text(number, color = Px.OnAccent, fontFamily = ArcadeFont, fontSize = 13.sp)
    }
}

/** One of the two ways on, as a card: what it is, one line, and its button. The card is pressed as a whole. */
@Composable
private fun WayCard(name: String, line: String, button: String, modifier: Modifier, focus: Any?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column(
        modifier.takesHighlight(focus).highlight(focused).pixelPanel(Px.Panel).clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(name, color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
        Text(line, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
        ButtonLook(button)
    }
}

/**
 * Server (PR-SETUP-1.2, PR-SETUP-1.7): the first page with the search, an address typed, the code to approve, the
 * server connected, and the helper's page for a player who needs a server. The step is left forward by "Next" alone,
 * which is dim until a server is connected. [step] and [next] are null when the step is opened by itself from Settings.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerPage(engine: Engine, session: SetupSession, refresh: Int, step: Int?, back: () -> Unit, changed: () -> Unit, next: (() -> Unit)?) {
    val context = LocalContext.current
    val store = engine.store
    val paired = remember(refresh) { store.paired }
    val link = session.link
    val current = link.pairing
    val page = ServerStep.page(paired, current != null, link.lapsed != null, link.typing, session.helper)
    // The search starts by itself when the page opens, and is not made again while a server is known (PR-SETUP-1.15).
    // The helper's page waits for the server to appear on the network, and follows nothing else (PR-SETUP-4.7).
    LaunchedEffect(page == ServerStep.Page.FIRST, page == ServerStep.Page.HELPER) {
        if (page == ServerStep.Page.FIRST) { if (link.found.isEmpty()) link.search(); link.watch(searchOn = false) }
        else if (page == ServerStep.Page.HELPER) { if (link.found.isEmpty()) link.search(); link.watch(searchOn = true) }
    }
    LaunchedEffect(current?.deviceCode) { if (current != null && link.awaitApproval(current)) changed() }
    // B goes back one page: from the field, the code or the helper's page to the first page of the step, and from there to Access.
    val within = page == ServerStep.Page.TYPING || page == ServerStep.Page.CODE || page == ServerStep.Page.HELPER
    val up: () -> Unit = {
        when (page) {
            ServerStep.Page.TYPING -> { link.typing = false; link.message = null }
            ServerStep.Page.CODE -> { link.pairing = null; link.lapsed = null; link.message = null; link.typing = false }
            ServerStep.Page.HELPER -> session.helper = false
            else -> back()
        }
    }
    BackHandler(enabled = within) { up() }
    val servers = ServerStep.ordered(link.found)
    val fetch = HelperPage.fetch
    val fetched = fetch?.state?.collectAsState()?.value
    val found = servers.isNotEmpty()
    val main = when {
        page == ServerStep.Page.HELPER -> HelperPage.main(found)
        page == ServerStep.Page.TYPING -> ServerStep.main(page, link.address, link.busy)
        next == null -> null
        else -> ServerStep.main(page)
    }
    val disko = if (page == ServerStep.Page.HELPER) HelperPage.disko(fetched, found) else ServerStep.disko(page, servers.size, link.lapsed)
    SetupPage(
        disko, Prop.SERVER_ON, ServerStep.HEADING, if (page == ServerStep.Page.HELPER) HelperPage.LINE else ServerStep.LINE, step,
        up, main, if (main?.lit == true && page != ServerStep.Page.TYPING) page.name + found else null,
        onMain = {
            when (page) {
                ServerStep.Page.HELPER -> session.helper = false
                ServerStep.Page.TYPING -> link.connect(link.address)
                else -> next?.invoke()
            }
        },
    ) {
        when (page) {
            ServerStep.Page.CONNECTED -> SetupRow(PxIcon.Server, ServerStep.CONNECTED, ServerStep.address(store.serverUrl.orEmpty()), sign = Sign.SYNCED)
            ServerStep.Page.CODE -> {
                SetupRow(PxIcon.Server, ServerStep.SERVER, ServerStep.address(link.chosen))
                if (current != null) SetupRow(PxIcon.Key, ServerStep.APPROVE, "", code = current.userCode, button = ServerStep.OPEN, focus = current.deviceCode) {
                    // The server's own page opens in the browser, never inside the app (PR-SETUP-3.13).
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(current.approvalUrl))) }
                }
                // Refused, or run out: said, with no code, and the one button that asks for a new one. None is asked for by itself.
                else SetupRow(PxIcon.Key, link.lapsed.orEmpty(), "", sign = Sign.NEEDS, button = ServerStep.AGAIN, focus = link.lapsed, onClick = if (link.busy) null else ({ link.again() }))
                Trouble(link.message)
            }
            ServerStep.Page.TYPING -> {
                // Back to the two cards when the keyboard is closed with nothing asked of the address.
                var shown by remember { mutableStateOf(false) }
                var sent by remember { mutableStateOf(false) }
                val keyboard = WindowInsets.isImeVisible
                LaunchedEffect(keyboard) { if (keyboard) shown = true else if (shown && !sent && !link.busy && link.message == null) link.typing = false }
                val connect: () -> Unit = { if (link.address.isNotBlank() && !link.busy) { sent = true; link.connect(link.address) } }
                SetupRow(PxIcon.Server, ServerStep.FIELD, "", trail = {
                    NativeTextBox(link.address, { link.address = it; link.message = null; sent = false }, "", Modifier.width(330.dp), address = true, focusNow = true, onAction = connect)
                })
                Trouble(ServerStep.typed(link.busy, link.message))
            }
            ServerStep.Page.HELPER -> {
                LaunchedEffect(Unit) { fetch?.fetch() }
                val card = HelperPage.card(fetched)
                SetupRow(
                    PxIcon.Terminal, HelperPage.CARD, card.line, small = card.address, sign = card.sign, bar = card.bar, button = card.button,
                    focus = card.button, onClick = if (card.button != null) ({ fetch?.fetch(); Unit }) else null,
                )
                // Words only: none has a button and none is ticked.
                HelperSteps(HelperPage.steps(fetched))
                HelperPage.strip(fetched, found)?.let { SetupStrip(it) }
            }
            ServerStep.Page.FIRST -> {
                val target = ServerStep.highlight(servers)
                for ((at, server) in servers.withIndex()) SetupRow(
                    PxIcon.Server, ServerStep.FOUND, ServerStep.line(server), note = ServerStep.NO_ACCOUNT.takeIf { server.fresh }, button = ServerStep.button(server),
                    focus = if (target == at) server.url else null, onClick = if (server.fresh || link.busy) null else ({ link.connect(server.url) }),
                )
                // The two ways on are on the page from the first moment. The search goes on behind them, and a server that is found appears above.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    WayCard(ServerStep.HAVE, ServerStep.HAVE_LINE, ServerStep.HAVE_BUTTON, Modifier.weight(1f), if (target == null) Unit else null) { link.message = null; link.typing = true }
                    WayCard(ServerStep.NEED, ServerStep.NEED_LINE, ServerStep.NEED_BUTTON, Modifier.weight(1f), null) { session.helper = true }
                }
                SetupStrip(ServerStep.strip(link.searching, servers.size))
                Trouble(link.message)
            }
        }
    }
}

/**
 * The helper's four numbered steps (PR-SETUP-4.4): words only. Under the first, where moving games needs it, stands what
 * is still off on this handheld, with the one button that opens it: [note], [button], pressed as a whole.
 */
@Composable
internal fun HelperSteps(steps: List<String>, note: String? = null, button: String? = null, focus: Any? = null, onClick: () -> Unit = {}) {
    if (steps.isEmpty()) return
    Column(Modifier.fillMaxWidth().pixelPanel(Px.Panel).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((at, words) in steps.withIndex()) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${at + 1}", color = Px.Accent, fontFamily = ArcadeFont, fontSize = 13.sp)
                Text(words, color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
            }
            if (at == 0 && note != null && button != null) {
                val source = remember { MutableInteractionSource() }
                val focused by source.collectIsFocusedAsState()
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp).takesHighlight(focus).highlight(focused, ChipCorner)
                        .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick).padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(note, color = Px.Need, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
                    ButtonLook(button)
                }
            }
        }
    }
}

// --------------------------------------------------------------------------- 4. set up game library

/**
 * Set up game library (PR-SETUP-3): it reads the games on this handheld by itself, compares them with the server, and
 * states where the games stand. Opened again it shows what is known at once, and reads and compares only when a games
 * folder or the server has changed. The step can be passed with nothing moved. "Choose" on a row under "To move" opens
 * its games by system, and with something chosen "Move games" writes the package and opens the helper's page. [folders]
 * opens the folder browser, for a games folder to add or, given one, to change.
 */
@Composable
private fun LibraryPage(engine: Engine, session: SetupSession, step: Int?, back: () -> Unit, next: (() -> Unit)?, folders: (String?) -> Unit) {
    // The pages opened from the rows: a row's games by system, a folder's consoles, the helper's page.
    session.run?.let { return MoveHelperPage(engine, session, step) }
    session.choosing?.let { return ChoosePage(engine, session, step, it) }
    session.console?.let { return ConsolePage(engine, session, step, it) }
    BackHandler(enabled = step != null) { back() }
    val library by engine.library.flow.collectAsState()
    val server = engine.store.serverUrl
    val roots = remember(library) { engine.library.romsRoots.map { it.path } }
    val compared = library.read && server != null && library.comparedWith == server
    LaunchedEffect(Unit) {
        // Also when the games are being read this moment, as after another folder was chosen: the page waits for that, and shows it.
        if (LibraryStep.looksAgain(compared, roots, session.comparedFolders) || library.loading) session.compare()
        else if (session.comparedFolders == null) session.comparedFolders = roots
    }
    val inSetup = next != null
    val read = if (session.reading) null else library.hereRead
    // In setup a folder whose console is not known is asked about before the rows, and can be left as it is with "Next".
    val unknown = library.unknown
    val first = LibraryStep.phase(session.asked, read, roots.size, compared, session.tried, unknown = inSetup && unknown.isNotEmpty() && !session.passedUnknown)
    // The package could not be written, because the server did not say what it holds: said as it is when comparing.
    val phase = if (session.notWritten && first == LibraryStep.Phase.ROWS) LibraryStep.Phase.NOT_REACHED else first
    val numbers = remember(library.games) { LibraryStep.numbers(library.games) }
    val up = remember(library.games) { MoveChoice.lines(library.games, upload = true) }
    val down = remember(library.games) { MoveChoice.lines(library.games, upload = false) }
    // A system whose games have all moved is no longer chosen.
    val upTicks = MoveChoice.still(up, session.upload); val downTicks = MoveChoice.still(down, session.download)
    val moved = session.moved
    val chosen = upTicks.isNotEmpty() || downTicks.isNotEmpty()
    // Once games were moved, what was not chosen is not listed again as something to do.
    val mover = LibraryStep.mover != null && moved == null
    val at = LibraryStep.highlight(phase, numbers, chosen, mover, inSetup)
    val main = LibraryStep.main(phase, chosen, mover, inSetup)?.let { if (it.text == "Move games") it.copy(lit = !session.writing) else it }
    val disko = if (phase == LibraryStep.Phase.ROWS && moved != null) LibraryStep.moved(moved.first + moved.second) else LibraryStep.disko(phase, chosen)
    val unknownRows: @Composable () -> Unit = {
        for ((n, one) in unknown.withIndex()) SetupRow(
            PxIcon.Folder, LibraryStep.unknownName(one.first), LibraryStep.unknownLine(one.second), sign = Sign.NEEDS, button = LibraryStep.CHOOSE,
            focus = if (at == LibraryStep.At.UNKNOWN && n == 0) phase else null, onClick = { session.console = one.first },
        )
    }
    SetupPage(
        disko, Prop.BOOKS, LibraryStep.HEADING, LibraryStep.LINE, step,
        back, main, if (at == LibraryStep.At.MAIN && main?.lit == true) phase.name + chosen else null,
        onMain = {
            when {
                main?.text == "Move games" -> session.move()
                phase == LibraryStep.Phase.UNKNOWN -> session.passedUnknown = true
                else -> next?.invoke()
            }
        },
    ) {
        val strip = if (phase == LibraryStep.Phase.UNKNOWN) LibraryStep.found(numbers.here, unknown.size)
            else LibraryStep.strip(phase, numbers.here, if (session.reading) library.readSoFar?.takeIf { it > 0 } else read)
        SetupStrip(strip, focus = if (at == LibraryStep.At.RETRY) phase else null, onClick = { session.compare() })
        when (phase) {
            // The folder that is read is the row under the strip.
            LibraryStep.Phase.READING -> for (root in roots) SetupRow(PxIcon.Folder, LibraryStep.folderName(root), LibraryStep.place(root))
            LibraryStep.Phase.NO_FOLDER -> SetupRow(PxIcon.Folder, LibraryStep.FOLDER, LibraryStep.NOT_CHOSEN, sign = Sign.NEEDS, button = LibraryStep.CHOOSE, focus = phase, onClick = { folders(null) })
            LibraryStep.Phase.UNKNOWN -> {
                for (root in roots) {
                    val games = library.games.filter { it.here && it.local?.path?.startsWith("$root/") == true }
                    SetupRow(PxIcon.Folder, LibraryStep.folderName(root), LibraryStep.folderLine(root, games.size, games.map { it.system }.distinct().size), button = LibraryStep.CHANGE, onClick = { folders(root) })
                }
                unknownRows()
            }
            LibraryStep.Phase.ROWS -> {
                StageLabel(LibraryStep.HERE)
                for (root in roots) SetupRow(PxIcon.Folder, LibraryStep.folderName(root), LibraryStep.place(root), button = LibraryStep.CHANGE, onClick = { folders(root) })
                // A folder that was left as it is can still be answered here.
                unknownRows()
                StageLabel(LibraryStep.IN_ORDER)
                SetupRow(PxIcon.Link, LibraryStep.BOTH, LibraryStep.both(numbers.both), sign = Sign.SYNCED)
                if (moved != null) {
                    // What was asked for is done: each row has its number and its tick, and nothing to press.
                    StageLabel(LibraryStep.MOVED)
                    if (moved.first > 0) SetupRow(PxIcon.Upload, LibraryStep.UPLOADED, LibraryStep.games(moved.first), sign = Sign.SYNCED)
                    if (moved.second > 0) SetupRow(PxIcon.Download, LibraryStep.DOWNLOADED, LibraryStep.games(moved.second), sign = Sign.SYNCED)
                } else {
                    StageLabel(LibraryStep.TO_MOVE)
                    val upButton = LibraryStep.button(up.sumOf { it.games }, upTicks.isNotEmpty(), mover)
                    SetupRow(
                        PxIcon.Upload, LibraryStep.UPLOAD, if (upTicks.isEmpty()) LibraryStep.upload(numbers.upload) else LibraryStep.chosen(MoveChoice.games(up, upTicks), numbers.upload, upTicks.size),
                        button = upButton, focus = if (at == LibraryStep.At.UPLOAD) phase else null, onClick = if (upButton != null) ({ session.choosing = true }) else null,
                    )
                    val downButton = LibraryStep.button(down.sumOf { it.games }, downTicks.isNotEmpty(), mover)
                    SetupRow(
                        PxIcon.Download, LibraryStep.DOWNLOAD, if (downTicks.isEmpty()) LibraryStep.download(numbers.download) else LibraryStep.chosen(MoveChoice.games(down, downTicks), numbers.download, downTicks.size),
                        button = downButton, focus = if (at == LibraryStep.At.DOWNLOAD) phase else null, onClick = if (downButton != null) ({ session.choosing = false }) else null,
                    )
                }
            }
            else -> Unit
        }
    }
}

// ------------------------------------------------------------------------------------ 5. appearance

/** One choice of a control that holds a few side by side: the highlight stands on the choice itself, and the chosen one is marked. */
@Composable
private fun Choice(text: String, on: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        Modifier.highlight(focused, ChipCorner, onAccent = on).pixelPanel(if (on) Px.Accent else Px.PanelHi, border = if (on) Color.Transparent else Px.Rim, shadow = false, corner = ChipCorner)
            .clickable(interactionSource = source, indication = null, role = Role.RadioButton, onClick = onClick)
            .defaultMinSize(minWidth = 86.dp, minHeight = 36.dp).padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (on) Px.OnAccent else Px.Ink, fontFamily = HeadFont, fontSize = 16.sp, maxLines = 1) }
}

/** Appearance (PR-SETUP-1.10): the theme and the color. The page takes each at once; "Next" goes on, changed or not. */
@Composable
private fun LookPage(engine: Engine, back: () -> Unit, next: () -> Unit) {
    SetupPage(LookStep.DISKO, Prop.PALETTE, LookStep.HEADING, LookStep.LINE, SetupSteps.LOOK, back, LookStep.MAIN, Unit, next) {
        SetupRow(PxIcon.Moon, LookStep.THEME, "", trail = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Choice(LookStep.THEMES[0], Px.dark) { Px.choose(engine.store, light = false) }
                Choice(LookStep.THEMES[1], !Px.dark) { Px.choose(engine.store, light = true) }
            }
        })
        SetupRow(PxIcon.Palette, LookStep.COLOR, "", trail = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                for ((place, color) in Px.Accents.withIndex()) {
                    val source = remember { MutableInteractionSource() }
                    val focused by source.collectIsFocusedAsState()
                    val on = color == Px.Accent
                    Box(
                        Modifier.size(30.dp).highlight(focused, PillCorner).clip(androidx.compose.foundation.shape.CircleShape).drawBehind { drawCircle(color); if (on) drawCircle(Px.Ink, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx())) }
                            .semantics { contentDescription = LookStep.COLORS.getOrElse(place) { LookStep.COLOR } }
                            .clickable(interactionSource = source, indication = null, role = Role.RadioButton) { Px.choose(engine.store, color = color) },
                        contentAlignment = Alignment.Center,
                    ) { if (on) PixelIcon(PxIcon.Check, 14.dp, Px.OnAccent) }
                }
            }
        })
    }
}

// ------------------------------------------------------------------------------------ 6. your saves

/**
 * Your saves (PR-SETUP-1.11 to 1.13, PR-SETUP-3.14): the emulators the app found, as the cards Home has, and whether
 * their saves are synced. The page starts nothing by itself: the first sync begins when the player presses "Sync". A
 * save that needs a decision is not asked about here, and Unlock is offered once, for every locked emulator.
 */
@Composable
private fun SavesPage(engine: Engine, session: SetupSession, back: () -> Unit, unlock: () -> Unit, finish: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(3_000); tick++ } }
    val snapshot by engine.snapshot.collectAsState()
    val progress by engine.progress.collectAsState()
    LaunchedEffect(snapshot, progress, session.running, tick) { session.tiles = withContext(Dispatchers.IO) { engine.tiles() } }
    val tiles = session.tiles
    val installed = remember { engine.installedHere() }
    val icons = remember(installed) { installed.associate { it.emulator.id to it.icon } }
    val home = remember(tiles) { HomePage.cards(tiles.orEmpty(), Emulators.known.map { it.id }) }
    val synced = engine.store.text(SetupSession.SYNCED_WITH).let { it != null && it == engine.store.serverUrl }
    val phase = SavesStep.phase(session.running, session.notReached, synced)
    val cards = SavesStep.cards(home, phase, session.inHand, session.done)
    val saves = snapshot.statuses.count { it.state == GameState.IN_SYNC || it.state == GameState.SENT || it.state == GameState.RECEIVED }
    val needs = snapshot.statuses.count { engine.markOf(it) == Engine.Mark.NEEDS }
    val locked = home.count { it.sign == Sign.LOCKED }
    // While the first sync runs, B does nothing and Back is dim.
    BackHandler(enabled = !SavesStep.backLit(phase)) { }
    val known = tiles != null
    val main = SavesStep.main(phase, home.size).let { if (known) it else it.copy(lit = false) }
    val onUnlock = known && SavesStep.onUnlock(phase, home.size, locked)
    val strip = if (known) SavesStep.strip(phase, home.size, session.inHand, session.step, session.of, saves, locked, needs) else Strip("")
    SetupPage(
        SavesStep.disko(phase, if (known) home.size else 1, locked, needs), Prop.FLOPPY, SavesStep.HEADING, "", SetupSteps.SAVES,
        back, main, if (main.lit && !onUnlock) main.text + phase else null,
        onMain = { if (main.text == "Sync") session.sync() else finish() }, backLit = SavesStep.backLit(phase),
    ) {
        SetupStrip(strip, fraction = session.step?.let { at -> session.of?.let { of -> at.toFloat() / (of + 1) } }, focus = if (onUnlock) phase else null, onClick = unlock)
        // The same card as on Home: its logo, its name, its mark. None can be pressed, and the highlight never stands on one.
        // Five stand in a row on the wide screen, as on Home, and four on a nearly square one.
        val screen = androidx.compose.ui.platform.LocalConfiguration.current
        val across = HomePage.across(screen.screenWidthDp.toFloat(), screen.screenHeightDp.toFloat())
        CompositionLocalProvider(LocalMoving provides true) {
            for (line in cards.chunked(across)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (card in line) EmulatorCardStill(card.name, card.sign, icons[card.id], card.dim, Modifier.weight(1f).aspectRatio(1f / HomePage.UPRIGHT))
                repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The angle of something that turns while [on], and stands upright otherwise. */
@Composable
fun turnWhile(on: Boolean): Float {
    if (!on) return 0f
    val turn by androidx.compose.animation.core.rememberInfiniteTransition(label = "turning").animateFloat(
        0f, 360f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1_400, easing = androidx.compose.animation.core.LinearEasing)), label = "angle",
    )
    return turn
}

/** A small mark that turns while work is going on: on the thing that is being worked on, never apart from it (PR-SCREEN-2). */
@Composable
fun Working(size: Dp, modifier: Modifier = Modifier) {
    val turn by androidx.compose.animation.core.rememberInfiniteTransition(label = "working").animateFloat(
        0f, 360f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1_100, easing = androidx.compose.animation.core.LinearEasing)), label = "turn",
    )
    val color = Px.Accent; val rim = Px.Rim
    Canvas(modifier.size(size)) {
        val stroke = this.size.minDimension * 0.18f
        drawCircle(Color.Black.copy(alpha = 0.55f))
        drawArc(rim, 0f, 360f, false, topLeft = Offset(stroke, stroke), size = Size(this.size.width - stroke * 2, this.size.height - stroke * 2), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
        drawArc(color, turn, 110f, false, topLeft = Offset(stroke, stroke), size = Size(this.size.width - stroke * 2, this.size.height - stroke * 2), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
    }
}

// The pages that show this ask again every second or two. The folder is read through at most once in ten seconds.
private val countedAt = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Int>>()
private fun counted(folder: java.io.File): Int {
    val now = System.currentTimeMillis()
    countedAt[folder.path]?.takeIf { now - it.first in 0 until 10_000 }?.let { return it.second }
    return runCatching { SaveScanner.scan(folder).saves.map { it.stem.lowercase() }.distinct().size }.getOrDefault(0).also { countedAt[folder.path] = now to it }
}

/** How many saves the app has found for an emulator, as far as it can tell without a sync. */
fun savesFound(engine: Engine, snapshot: Snapshot, found: InstalledEmulator): Int {
    val id = found.emulator.id
    return when {
        id == Engine.RETROARCH -> engine.savesRoot?.let(::counted) ?: 0
        id in Engine.CARD_EMULATORS -> snapshot.statuses.count { Engine.onCard(it.platform) && it.key.endsWith("@$id") }
        else -> SaveSources.under(id).sumOf { source -> snapshot.statuses.count { it.source == source.id && it.path != null } }
    }
}

/** What a picked emulator still wants from the user before its saves can be looked after: the words, and the button. */
fun wantOf(link: Link, found: InstalledEmulator): Pair<String, String>? = when (SaveRows.want(link.core)) {
    "Unlock" -> "Saves are locked by Android" to "Unlock"
    "Connect" -> "No server connected" to "Connect"
    "Choose" -> "Its saves folder cannot be reached" to "Choose"
    else -> null
}
