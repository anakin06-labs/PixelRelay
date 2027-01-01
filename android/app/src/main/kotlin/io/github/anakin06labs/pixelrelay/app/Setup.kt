package io.github.anakin06labs.pixelrelay.app

import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.text.font.FontWeight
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.SaveRows
import io.github.anakin06labs.pixelrelay.core.PairingStart
import io.github.anakin06labs.pixelrelay.core.PairingStatus
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.SaveScanner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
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
    /** "I need a server" is open: the page of the server setup. */
    var helper by mutableStateOf(false)

    /** What the page Games folder lists. */
    val folders = FolderList(engine)

    // ---- Set up game library ----
    /** The page has asked for the games to be read and compared, and that is not over. */
    var asked by mutableStateOf(false)
    /** In that, the games are still being read; then they are compared. */
    var reading by mutableStateOf(false)
    /** The page has asked once, and it is over. */
    var tried by mutableStateOf(false)
    /** Which of the two sides is open: 0 is the server's consoles, 1 those only this handheld has. */
    var side by mutableIntStateOf(0)
    /** The games folders that were compared, to see whether another one was chosen since. */
    var comparedFolders: List<String>? = null

    /** Reads the games on this handheld and compares them with the server. Once at a time. */
    fun compare() {
        if (asked) return
        asked = true; reading = true; notPrepared = false; cameBack = false; readAfter = LibraryStep.helped
        scope.launch {
            val watch = launch { engine.library.flow.dropWhile { !(it.loading && it.hereRead == null) }.first { it.hereRead != null }; reading = false }
            // Beside it, and not before it: a server that does not answer holds nothing up.
            counted = null; launch(Dispatchers.IO) { counted = runCatching { engine.client().platforms().sumOf { it.romCount }.toInt() }.getOrNull() }
            withContext(Dispatchers.IO) { runCatching { engine.library.refreshNow() } }
            watch.cancel()
            val folders = engine.library.romsRoots.map { it.path }
            // Another games folder: nothing is ticked.
            if (comparedFolders != null && comparedFolders != folders) { ticked = emptySet(); passedUnknown = false }
            comparedFolders = folders
            reading = false; tried = true; asked = false
        }
    }

    /** How many games the server had when they were last compared with those here. Null while that is not known. */
    @Volatile private var counted: Int? = null

    /**
     * While the consoles are shown the server is asked to look through its folders, and again every so often: games copied there on the PC
     * come onto the page by themselves (PR-SETUP-3.29). The page stays as it is meanwhile, with what is ticked.
     */
    suspend fun lookAgain() {
        while (true) {
            val looked = withContext(Dispatchers.IO) {
                CableLink.listed(engine, { isActive }) { delay(it) }?.also { now -> if (now != counted) { engine.library.refreshNow(); counted = now } }
            }
            delay(if (looked == null) LibraryStep.LOOKS_SOON_MILLIS else LibraryStep.LOOKS_AGAIN_MILLIS)
        }
    }

    /** The consoles ticked. Nothing is ticked to start with. */
    var ticked by mutableStateOf(setOf<String>())
    /** The console whose games missing on the server are listed, or none. */
    var missing by mutableStateOf<String?>(null)
    /** The folder whose list of consoles is open, or none. */
    var console by mutableStateOf<String?>(null)
    /** The folders whose console is not known were left as they are, with "Next". */
    var passedUnknown by mutableStateOf(false)
    /** The consoles seen downloading, each with its number of games, and the number of the one that came whole last. */
    var watched = mapOf<String, Int>()
    var arrived by mutableStateOf<Int?>(null)
    /** Games were downloaded from here: the step was not skipped, and "Next" leads on. */
    var begun by mutableStateOf(false)

    /** "Download" (PR-SETUP-3.4): the games of these consoles go the way every download goes. */
    fun download(systems: Set<String>) {
        val games = engine.library.flow.value.games.filter { it.system in systems && GamePackage.offered(it, false) }
        ticked = ticked - systems; arrived = null; begun = true
        engine.library.download(games)
    }

    /** The downloads of one console are stopped, and no other's (PR-SETUP-3.18). */
    fun stop(system: String) {
        watched = watched - system
        val asked = engine.library.comingDown().keys + engine.library.flow.value.active.map { it.key }
        val games = engine.library.flow.value.games.filter { it.system == system && it.key in asked }
        // The last first: the one on its way is stopped when nothing of this console can come after it.
        scope.launch { withContext(Dispatchers.IO) { games.asReversed().forEach { engine.library.cancel(it.key) } } }
    }

    /** "Create" (PR-SETUP-3.20): a folder named ROMs on the SD card, or on internal storage when there is no card. The games are then read and compared again. */
    fun create() {
        scope.launch {
            if (withContext(Dispatchers.IO) { var made = false; engine.changeFolders { made = engine.library.newFolders().any(engine.library::createFolder) }; made }) compare()
        }
    }

    /** The helper's page is open. */
    var helping by mutableStateOf(false)
    /** What the helper is to move is being worked out. */
    var preparing by mutableStateOf(false)
    /** It could not be: the server did not say what it holds. */
    var notPrepared by mutableStateOf(false)

    /** "Use helper": its page opens, and nothing moves yet. While the helper is at work the page opens as the move stands. */
    fun useHelper() {
        val mover = LibraryStep.mover ?: return
        mover.state.value.let { now -> if (now.moving) { now.run?.let(mover::open); helped(); return } }
        if (preparing) return
        preparing = true; notPrepared = false
        scope.launch {
            val run = withContext(Dispatchers.IO) { mover.prepare() }
            preparing = false
            if (run == null) notPrepared = true else { mover.open(run); helped() }
        }
    }

    private fun helped() { LibraryStep.helped++; helping = true; cameBack = true }
    /** The helper's page was opened, and the games were not read and compared since. */
    var cameBack = false
        private set
    /** Up to which opening of the helper's page the games were read again: it brings them in ways the app is not told of, from the PC to the server and by cable. */
    var readAfter = 0
        private set

    // ---- Your saves ----
    var running by mutableStateOf(false)
    /** "Sync" was pressed here: when the server has answered to everything since, the step has its result. */
    var pressed by mutableStateOf(false)
    val games get() = engine.library.flow
    /** The games here that the server lacked since the last sync, by their files: at it, or as a step saw them after. */
    private var lacked by mutableStateOf<Set<String>?>(null)
    /** The games the server had at that sync, by their numbers there: one of them that is recognized later, by its contents, was seen to already. */
    private var had by mutableStateOf<Set<Long>?>(null)
    /** Notes them, once they were compared with the server. */
    fun note(anew: Boolean = false) { games.value.let { now -> if (now.comparedWith != null) {
        lacked = (if (anew) emptySet() else lacked.orEmpty()) + now.games.filter { it.here && !it.onServer }.mapNotNull { it.local?.path }.toSet()
        if (anew || had == null) had = now.games.mapNotNull { it.rom?.id }.toSet()
    } } }
    /** Whether the server has one of them now: its saves can go, and "Sync" is offered again (PR-SETUP-1.11). */
    fun more(now: List<io.github.anakin06labs.pixelrelay.core.LibraryGame>): Boolean = lacked?.let { was -> now.any { it.onServer && it.local?.path in was && it.rom?.id !in had.orEmpty() } } == true
    /** The emulator in hand, which one it is, and of how many. Two versions of one emulator are one to a look. */
    var inHand by mutableStateOf<Engine.Progress?>(null)
    var step by mutableStateOf<Int?>(null)
    var of by mutableStateOf<Int?>(null)
    /** The emulators that were looked through, by their family. */
    var done by mutableStateOf(setOf<String>())
    /** The cards as they were last worked out: shown at once when the step is opened again. */
    var tiles by mutableStateOf<List<Engine.Tile>?>(null)
    /** Whether Unlock was done when the Unlock page was opened from here. */
    var unlockedBefore = true

    /** The first sync, started by the player (PR-SETUP-1.13): the emulators are looked through one after the other. */
    fun sync() {
        if (running) return
        running = true; pressed = true; inHand = null; step = null; of = null
        scope.launch {
            val watch = launch {
                engine.progress.collect { now ->
                    if (now != null) { inHand?.let { if (it.id != now.id) done = done + it.id }; inHand = now; step = now.step; of = now.of }
                }
            }
            withContext(Dispatchers.IO) {
                // Done when what the page shows will not change by itself any more: the look at everything, its save states,
                // and one more look where the first one moved saves. Home then opens as it will stay (PR-SETUP-3.16).
                for (round in 0 until 3) {
                    if (round > 0 && engine.tiles().none { it.mark == Engine.Mark.GOING || it.say == Engine.TileSay.LAST_SAVE }) break
                    engine.pressed = true; runCatching { engine.sync(Engine.FIRST_SYNC) }
                    delay(200); val until = System.currentTimeMillis() + 90_000
                    while (engine.busy && System.currentTimeMillis() < until) delay(200)
                }
            }
            watch.cancel()
            val now = withContext(Dispatchers.IO) { engine.tiles() }
            tiles = now
            note(anew = true); inHand = null; through(); running = false
        }
    }

    /** Whether the server answered to everything: said by the engine alone, also when it was a look in the background that got through. */
    fun through() {
        if (!pressed || !engine.reached) return
        done = tiles.orEmpty().map { Emulators.familyOf(it.id) }.toSet(); engine.store.serverUrl?.let { engine.store.setText(SYNCED_WITH, it) }
    }

    companion object {
        /** The server the first sync of setup went through with: opened again, the last step shows its result at once. */
        const val SYNCED_WITH = "setupSynced"
    }
}

/**
 * Setup (PR-SETUP-1): six steps, led by Disko, the same on a first device and an added one. Welcome, what Android has
 * to allow, the server, the game library, the look, and the saves of every emulator found. Nothing is asked about an
 * emulator and no saves folder is picked. No page moves on by itself: a button lights up, and the player presses it.
 */
@Composable
fun Onboarding(engine: Engine, refresh: Int, /** Opened again from Settings: a page, and no state of the app. */ opened: Boolean = false, startPage: Int? = null, changed: () -> Unit) {
    val context = LocalContext.current
    val store = engine.store
    val scope = rememberCoroutineScope()
    val session = remember { SetupSession(engine, context, scope) }
    // Opened again from Settings, B on Welcome leads back there. A device that has no server is not that.
    val again = SetupSteps.again(opened, store.setupDone, Engine.hasAllFilesAccess())
    var index by rememberSaveable {
        mutableIntStateOf(startPage?.coerceIn(SetupSteps.WELCOME, SetupSteps.FOLDER) ?: SetupSteps.SERVER.takeIf { !store.paired && Engine.hasAllFilesAccess() && PendingCode.kept(store) != null } ?: SetupSteps.opensAt(store.setupDone && !opened, Engine.hasAllFilesAccess(), backgroundAllowed(context), store.paired))
    }
    // Games that were on their way when the app was closed go on (PR-SETUP-3.18).
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { GamesService.goOn(context.applicationContext, engine) } } }
    // A page opened from a step: the Unlock page, or the folder browser.
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    val finish = {
        // An emulator not found yet is left undecided: it is picked up at its first save (PR-FIND-1).
        store.setupDone = true; MainActivity.setupOpen.value = false
        store.setFlag("fromStart", false)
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
        FitToScreen { Box(Modifier.fillMaxSize().padding(PagePadding).padding(top = 6.dp, bottom = 12.dp)) {
            when (page) {
                "unlock" -> UnlockPage(engine, leave)
                // The folder browser, for the games folder.
                else -> SetupBrowser(engine, page.substringAfter('|'), session.folders::browsed, leave)
            }
        } }
        return
    }
    val forward = { index = SetupSteps.after(index) }
    val backward = { index = SetupSteps.before(index) }
    // On the game library step B belongs to the page that is open in it: a list, the helper's page, or the rows.
    BackHandler(enabled = index > SetupSteps.WELCOME && index != SetupSteps.LIBRARY) { backward() }

    FitToScreen { Box(Modifier.fillMaxSize().padding(PagePadding).padding(top = 6.dp, bottom = 12.dp)) {
        when (index) {
            SetupSteps.WELCOME -> Welcome(again, forward) { MainActivity.setupOpen.value = false; MainActivity.wanted.value = "settings"; changed() }
            SetupSteps.ACCESS -> AccessPage(refresh, backward, changed, forward)
            SetupSteps.SERVER -> ServerPage(engine, session, refresh, SetupSteps.SERVER, backward, changed, forward)
            SetupSteps.FOLDER -> GamesFolderPage(engine, session.folders, SetupSteps.LIBRARY, backward, forward) { sub = FolderBrowser.gamesRoute() }
            SetupSteps.LIBRARY -> LibraryPage(engine, session, SetupSteps.LIBRARY, backward, forward) { backward() }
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

/**
 * The app's own button (PR-SCREEN-6) at the foot of a setup page. It takes the highlight when [focus] is given or changes. Back carries
 * its letter; what the highlight is on is pressed with A, and that is not said (PR-SCREEN-7.2).
 */
@Composable
internal fun FootButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, main: Boolean = true, back: Boolean = false, focus: Any? = null, /** Lower, beside a heading. */ compact: Boolean = false, requester: FocusRequester = remember { FocusRequester() }) {
    PixelButton(text, onClick, modifier.focusRequester(requester), enabled = enabled, primary = main, compact = compact, icon = PxIcon.Left.takeIf { back }, key = PadKey.B.takeIf { back && enabled })
    // After the button has begun to listen: given to it any sooner, the highlight would be on it and not be seen.
    if (focus != null) LaunchedEffect(focus) { runCatching { requester.requestFocus() } }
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
    /** The page has a field the keyboard types into: the highlight is never taken from it. */
    field: Boolean = false,
    /** A plain button beside the main one: the other thing that can be done, as "Skip". */
    second: Main? = null, onSecond: () -> Unit = {},
    /** Kept in view above a list that scrolls. */
    pinned: (@Composable () -> Unit)? = null,
    /** At the right of the heading: what can be done with the whole page. */
    aside: (@Composable () -> Unit)? = null, /** The bar moves beside the line under the heading. */ busy: Boolean = false,
    /** In the line of the heading, at its right end. */
    beside: (@Composable () -> Unit)? = null,
    /** At the foot, before the buttons at the right: what they are about. */
    about: (@Composable () -> Unit)? = null, /** A list that goes on under the foot fades out there. */ fades: Boolean = false,
    scroll: androidx.compose.foundation.ScrollState = androidx.compose.foundation.rememberScrollState(),
    /** Hears a key before what the highlight is on does, and says whether that was all of it. */
    onKey: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = { false },
    /** Back takes the highlight whenever this is another one: where what had it is out of sight, and the main button cannot be pressed. */
    backFocus: Any? = null,
    /** Down from the last row leads to the main button, whatever stands nearer: to Back while that one cannot be pressed. */
    downToMain: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    // The highlight is always on one thing (PR-SCREEN-7.1): where no row and no main button has it, as while a page searches,
    // reads or waits and only Back can be pressed, it stands on Back.
    var held by remember { mutableStateOf(false) }
    var toBack by remember { mutableStateOf<Any?>(null) }
    LaunchedEffect(heading, main?.lit, mainFocus, backLit, held, field) {
        // After the page's own rows and its main button have asked for it.
        repeat(3) { androidx.compose.runtime.withFrameNanos { } }
        if (SetupSteps.fallsToBack(held, back != null, backLit, field)) toBack = Any()
    }
    LaunchedEffect(backFocus) { if (backFocus != null) toBack = backFocus }
    val first = remember { FocusRequester() }; val next = remember { FocusRequester() }; val lit = main?.lit == true
    // Opened by itself from Settings it stands as far from the edges as in setup.
    // A step of setup is a page of its own.
    androidx.compose.runtime.CompositionLocalProvider(LocalHighlightPage provides (LocalHighlightPage.current to heading)) {
    Box(Modifier.fillMaxSize().then(if (LocalFramed.current) Modifier.padding(top = 6.dp, bottom = 12.dp) else Modifier).onFocusChanged { held = it.hasFocus }.onPreviewKeyEvent(onKey)) {
        StagePage(
            disko.first, disko.second, prop, heading, line, step = step?.plus(1), of = SetupSteps.COUNT, setup = true, pinned = pinned, under = under, aside = aside, busy = busy, beside = beside, fades = fades, scroll = scroll,
            footer = {
                val buttons: @Composable RowScope.() -> Unit = {
                    if (back != null) FootButton("Back", back, enabled = backLit, main = false, back = true, focus = toBack, requester = first) else Spacer(Modifier.width(1.dp))
                    Row(if (about == null) Modifier else Modifier.weight(1f).padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (about != null) Box(Modifier.weight(1f).padding(end = 4.dp), contentAlignment = Alignment.CenterEnd) { about() }
                        if (second != null) FootButton(second.text, onSecond, enabled = second.lit, main = false)
                        if (main != null) FootButton(main.text, onMain, enabled = main.lit, main = main.next, focus = mainFocus, requester = next) else if (second == null) Spacer(Modifier.width(1.dp))
                    }
                }
                if (!downToMain) buttons() else Row(
                    Modifier.weight(1f).focusProperties { onEnter = { if (requestedFocusDirection == androidx.compose.ui.focus.FocusDirection.Down) { if (lit) next.requestFocus() else if (back != null) first.requestFocus() } } }.focusGroup(),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, content = buttons,
                )
            },
            content = content,
        )
    }
    }
}

/** How a button looks inside a row or a strip. It is pressed with its row: the highlight is on the row. [next]: it is what comes next on its page. */
@Composable
internal fun ButtonLook(text: String, next: Boolean = false) = RowButton(text, next = next)

/**
 * A row of a setup page (PR-SCREEN-1): its icon or number, its name, what it is for, and at its right end a mark or a
 * button. A row with a button is pressed as a whole, by A or by a tap. A row with nothing to press is passed over by
 * the highlight, unless [reach] says it can stand on it.
 */
@Composable
internal fun SetupRow(
    icon: PxIcon?, name: String, line: String, modifier: Modifier = Modifier, nameWidth: Dp = if (LocalTight.current) 112.dp else 143.dp,
    lead: (@Composable () -> Unit)? = null, note: String? = null, small: String? = null,
    sign: Sign? = null, bar: Boolean = false, button: String? = null,
    focus: Any? = null, reach: Boolean = false, onFocus: (() -> Unit)? = null,
    /** A lower row, for a page with many of them. */
    low: Boolean = false,
    /** What it says stands under its name, not beside it: where the row is too narrow for both. */
    under: Boolean = false,
    lineInk: Color = Px.Dim, /** Its button has the accent while the highlight is on the row. */ accent: Boolean = false,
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
        modifier.fillMaxWidth().takesHighlight(focus).onFocusChanged { if (it.isFocused) onFocus?.invoke() }.rowCard(focused).then(press)
            .heightIn(min = if (low) 34.dp else 39.dp).padding(horizontal = 9.dp, vertical = if (!low) 5.5.dp else if (under) 1.dp else 2.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (lead != null) lead() else if (icon != null) PixelIcon(icon, 16.5.dp, Px.Dim)
        val named: @Composable (Modifier) -> Unit = { Text(name, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = if (under) 16.sp else 17.sp, modifier = it) }
        if (!under) named(Modifier.width(nameWidth))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (under) 0.dp else 2.dp)) {
            if (under) named(Modifier)
            if (line.isNotEmpty()) { if (PORT.containsMatchIn(line)) AddressLine(line, lineInk) else Text(line, color = lineInk, fontFamily = AppFont, fontSize = 12.5.sp, lineHeight = if (under) 15.sp else 16.sp) }
            if (small != null) Text(small, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = Look.Small, maxLines = 1)
            if (note != null) Text(note, color = Px.Need, fontFamily = AppFont, fontSize = 12.5.sp, lineHeight = 16.sp)
        }
        trail?.invoke()
        if (bar) WorkingBar(Modifier.width(83.dp))
        if (sign != null) SignMark(sign, 19.5.dp)
        if (button != null) ButtonLook(button, next = accent && focused)
    }
}

/** The port at the end of a server's address. */
private val PORT = Regex(":(?=\\d{2,5}(\\D|$))")

/** A line that begins with a server's address: that is whole on its line, a little smaller where it has to be. One too long even so goes on before its port, and never inside it. */
@Composable
private fun AddressLine(line: String, ink: Color) {
    val measure = androidx.compose.ui.text.rememberTextMeasurer(); val address = line.substringBefore(' ')
    androidx.compose.foundation.layout.BoxWithConstraints {
        val size = remember(address, constraints.maxWidth) { listOf(12.5f, 12f, 11.5f, 11f).firstOrNull { measure.measure(address, androidx.compose.ui.text.TextStyle(fontFamily = AppFont, fontSize = it.sp), softWrap = false, maxLines = 1).size.width <= constraints.maxWidth } }
        // A place where the line may end, which is not seen.
        Text(if (size != null) line else line.replaceFirst(PORT, "\u200B:"), color = ink, fontFamily = AppFont, fontSize = (size ?: 12.5f).sp, lineHeight = 16.sp)
    }
}

/**
 * The one strip of a page (PR-SCREEN-2.5): where things stand, a count where there is one, the bar while work goes on,
 * a mark when it has ended. With a button it is pressed as a whole, like a row.
 */
@Composable
internal fun SetupStrip(strip: Strip, fraction: Float? = null, focus: Any? = null, /** Its button is what comes next on the page. */ next: Boolean = false, onClick: (() -> Unit)? = null) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val press = if (strip.button != null && onClick != null) Modifier.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick) else Modifier
    Row(
        Modifier.fillMaxWidth().takesHighlight(focus).rowCard(focused, quiet = true).then(press).heightIn(min = 39.dp).padding(horizontal = 9.dp, vertical = 5.5.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(strip.text, color = Px.Ink, fontFamily = AppFont, fontSize = Look.Line, lineHeight = 17.sp, modifier = Modifier.weight(1f))
        if (strip.count.isNotEmpty()) Text(strip.count, color = Px.Dim, fontFamily = AppFont, fontSize = Look.Line, lineHeight = 17.sp, maxLines = 1)
        if (strip.bar) { if (fraction != null) PixelBar(fraction, Modifier.width(83.dp)) else WorkingBar(Modifier.width(83.dp)) }
        strip.sign?.let { SignMark(it, 19.5.dp) }
        strip.button?.let { ButtonLook(it, next) }
    }
}

/** What went wrong, under the rows, in the color of what needs the player. */
@Composable
internal fun Trouble(text: String?) {
    if (!text.isNullOrEmpty()) Text(text, color = Px.Need, fontFamily = AppFont, fontSize = 12.5.sp, lineHeight = 16.sp)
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
        drawRect(Kit.shadow, Offset(b, b), Size(w, h))
        drawRect(Kit.edge, size = size)
        drawRect(Kit.body, Offset(b, b), Size(w - b * 2, h - b * 2))
        drawRect(Kit.slot, Offset(w * 0.28f, h * 0.14f), Size(w * 0.44f, h * 0.72f))
        if (lit) {
            drawRect(accent.copy(alpha = 0.9f), Offset(w * 0.3f, h * 0.18f), Size(w * 0.4f, h * 0.64f))
            drawRect(Kit.slot, Offset(w * 0.42f, h * 0.42f), Size(w * 0.07f, h * 0.2f))
            drawRect(Color.White, Offset(w * 0.56f, h * 0.3f), Size(w * 0.05f, h * 0.1f))
        }
        // The pad on the left, two buttons on the right.
        val k = w * 0.035f
        drawRect(Kit.slot, Offset(w * 0.11f, h * 0.44f), Size(k * 3, k))
        drawRect(Kit.slot, Offset(w * 0.11f + k, h * 0.44f - k), Size(k, k * 3))
        drawRect(if (lit) accent else Kit.off, Offset(w * 0.8f, h * 0.54f), Size(k * 1.2f, k * 1.2f))
        drawRect(if (lit) accent else Kit.off, Offset(w * 0.87f, h * 0.38f), Size(k * 1.2f, k * 1.2f))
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
        Row(Modifier.padding(top = 7.5.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            WordMark(34.sp)
            Box(Modifier.size(width = 13.5.dp, height = 28.5.dp).drawBehind { drawRect(Px.Accent) })
        }
        Text(WelcomeStep.LINE, color = Px.Dim, fontFamily = AppFont, fontSize = 18.sp, modifier = Modifier.padding(top = 7.5.dp))
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
            // Three columns of one width: each picture stands in the middle of its own, and its label right under it.
            Row(
                Modifier.fillMaxWidth().height(128.dp).drawBehind {
                    floor(if (Px.dark) Color(0x8C000000) else Px.Rim, 2.5.dp.toPx())
                },
                verticalAlignment = Alignment.Bottom,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.BottomCenter) { Handheld(true, Modifier.padding(bottom = 3.dp).size(width = 135.5.dp, height = 72.5.dp)) }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                    // As wide as Disko: what he says goes beyond him, and moves nothing.
                    Column(Modifier.width(54.dp)) {
                        StageSpeech(WelcomeStep.DISKO, Modifier.wrapContentWidth(Alignment.Start, unbounded = true), oneLine = true)
                        Mascot(Mood.HAPPY, 54.dp, Modifier.padding(bottom = 1.dp))
                    }
                    StageProp(Prop.SERVER_ON, Modifier.padding(bottom = 2.5.dp).size(width = 89.dp, height = 93.5.dp))
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.BottomCenter) { Handheld(false, Modifier.padding(bottom = 3.dp).size(width = 135.5.dp, height = 72.5.dp)) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                for ((number, words) in WelcomeStep.LABELS) Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(7.5.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    Text(number, color = Px.Accent, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(words, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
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

/**
 * Finding and connecting to the server, as state the page reads. It searches the network until it has found one and keeps it,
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
    /** The code being approved. Kept by the app until it ends: Android may close the app while the player is in the browser approving it (PR-SETUP-1.15). */
    var pairing: PairingStart?
        get() = code
        set(value) { code = value; PendingCode.keep(engine.store, value, chosen) }
    private var code by mutableStateOf<PairingStart?>(null)
    var chosen by mutableStateOf("")
    init { PendingCode.kept(engine.store)?.let { (url, one) -> chosen = url; code = one } }
    var busy by mutableStateOf(false)
    /** The server that is being asked, while [busy]: its row shows that something goes on. */
    var asked by mutableStateOf<String?>(null)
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
     * gets its button. With none known the network is searched again and again: a server that is switched on, or set up,
     * while the player looks at the page appears on it (PR-SETUP-1.2).
     */
    suspend fun watch() {
        while (true) {
            delay(3_000)
            if (pairing != null || busy || searching) continue
            val known = found
            if (known.isNotEmpty()) {
                val now = withContext(Dispatchers.IO) { known.map { Discovery.look(it.url, 1_500) ?: it } }
                if (found == known) found = now
            // A round asks every address of the network: the next comes after a pause.
            } else { delay(PAUSE_MILLIS); if (pairing == null && !busy) search() }
        }
    }

    private companion object { const val PAUSE_MILLIS = 7_000L }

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
        asked = url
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
            asked = null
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
    suspend fun awaitApproval(current: PairingStart, /** Asked for by a step of setup, which has "Sync" at its end. */ inSetup: Boolean = false): Boolean {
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
                    withContext(Dispatchers.IO) { engine.connect(chosen, status.token, status.deviceId, status.scopes, inSetup) }
                    pairing = null
                    return true
                }
            }
        }
    }
}

/** The code being approved, as it is kept while it can still be approved, and the server it is for. */
internal object PendingCode {
    private const val KEY = "setup:code"

    fun keep(store: Store, code: PairingStart?, url: String, now: Long = System.currentTimeMillis()) = store.setText(
        KEY, if (code == null) "" else listOf(url, code.deviceCode, code.userCode, code.approvalUrl, now + code.expiresInSeconds * 1000, code.pollEverySeconds).joinToString("\n"),
    )

    /** Null when there is none, or when it has run out. */
    fun kept(store: Store, now: Long = System.currentTimeMillis()): Pair<String, PairingStart>? = store.text(KEY)?.split('\n')?.takeIf { it.size == 6 }?.let { (url, device, user, page, until) ->
        val left = ((until.toLongOrNull() ?: 0) - now) / 1000
        if (left <= 0) null else url to PairingStart(device, user, page, left, 5)
    }
}

/** Where the installer for a server is fetched, as the page says it. The address is the project's own page, which does not change. */
object ServerGuideWords {
    const val ADDRESS = "github.com/anakin06-labs/PixelRelay"
}

@Composable
fun NumberMark(number: String) {
    Box(Modifier.size(22.5.dp).pixelPanel(Px.Accent, shadow = false, borderWidth = 2.dp), contentAlignment = Alignment.Center) {
        Text(number, color = Px.OnAccent, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

/** One of the two ways on, as a card: what it is, one line, and its button. The card is pressed as a whole. */
@Composable
private fun WayCard(name: String, line: String, button: String, modifier: Modifier, focus: Any?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column(
        modifier.takesHighlight(focus).highlight(focused).pixelPanel(Px.Panel, shadow = false, corner = Look.RowCorner).clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick).padding(horizontal = 10.5.dp, vertical = 7.5.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(name, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text(line, color = Px.Dim, fontFamily = AppFont, fontSize = 12.5.sp, lineHeight = 16.sp)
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
    val snapshot by engine.snapshot.collectAsState()
    // A server that no longer takes this device is not connected (PR-SETUP-5.5).
    val paired = remember(refresh, snapshot) { store.paired && !engine.refused }
    val link = session.link
    val current = link.pairing
    val signOut = rememberCoroutineScope()
    val page = ServerStep.page(paired, current != null, link.lapsed != null, link.typing, session.helper)
    // The search starts by itself when the page opens, goes on until a server is known, and is not made again after that (PR-SETUP-1.15).
    // The helper's page waits for the server to appear on the network, and follows nothing else (PR-SETUP-4.7).
    val looks = page == ServerStep.Page.FIRST || page == ServerStep.Page.HELPER
    // Only while the page is in front: nothing is searched for behind a game or the browser.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(looks, lifecycle) { if (looks) lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) { if (link.found.isEmpty()) link.search(); link.watch() } }
    // On no network at all nothing can be found: that is said, and not that it is being searched.
    var offline by remember { mutableStateOf(offline(context)) }
    LaunchedEffect(looks) { while (looks) { offline = offline(context); delay(1_000) } }
    LaunchedEffect(current?.deviceCode) { if (current != null && link.awaitApproval(current, inSetup = step != null)) { session.helper = false; changed() } }
    // B goes back one page: from the field or the helper's page to the first page of the step, from the code to the page that asked for it, and from the first page to Access.
    val within = page == ServerStep.Page.TYPING || page == ServerStep.Page.CODE || page == ServerStep.Page.HELPER
    val up: () -> Unit = {
        when (page) {
            ServerStep.Page.TYPING -> { link.typing = false; link.message = null }
            ServerStep.Page.CODE -> { link.pairing = null; link.lapsed = null; link.message = null; link.typing = false }
            ServerStep.Page.HELPER -> { session.helper = false; link.message = null }
            else -> back()
        }
    }
    BackHandler(enabled = within) { up() }
    val servers = ServerStep.ordered(link.found)
    val seen = HelperPage.server(servers); val found = seen == HelperPage.Server.THERE
    val main = when {
        page == ServerStep.Page.HELPER -> HelperPage.main(seen, link.busy)
        page == ServerStep.Page.TYPING -> ServerStep.main(page, link.address, link.busy)
        next == null -> null
        else -> ServerStep.main(page)
    }
    // While the keyboard is open the field has the highlight, and "Connect" is given it as the keyboard closes on an address.
    var typed by remember(page) { mutableStateOf<Any?>(null) }
    val disko = if (page == ServerStep.Page.HELPER) HelperPage.disko(if (link.message == null) seen else HelperPage.Server.NO_ACCOUNT) else ServerStep.disko(page, servers.size, link.lapsed)
    SetupPage(
        disko, if (page == ServerStep.Page.HELPER) HelperPage.prop(seen) else Prop.SERVER_ON, if (step == null) ServerStep.ALONE else ServerStep.HEADING, if (page == ServerStep.Page.HELPER) HelperPage.LINE else ServerStep.LINE, step,
        up, main, if (page == ServerStep.Page.TYPING) typed.takeIf { main?.lit == true } else if (main?.lit == true) page.name + found else null, field = page == ServerStep.Page.TYPING,
        onMain = {
            when (page) {
                // On to the code of the server that is there. Where the network has several, the player says which.
                ServerStep.Page.HELPER -> servers.singleOrNull()?.takeIf { !it.fresh }?.let { link.connect(it.url) } ?: run { session.helper = false }
                ServerStep.Page.TYPING -> link.connect(link.address)
                else -> next?.invoke()
            }
        },
    ) {
        when (page) {
            // In setup a connected server is not changed. Opened from Settings another one can take its place: the app signs out first, and asks before it does (PR-SETUP-5.4).
            ServerStep.Page.CONNECTED -> if (step != null) SetupRow(PxIcon.Server, ServerStep.CONNECTED, ServerStep.address(store.serverUrl.orEmpty()), sign = Sign.SYNCED)
            else SetupRow(PxIcon.Server, ServerStep.CONNECTED, ServerStep.address(store.serverUrl.orEmpty()), sign = Sign.SYNCED, button = ServerStep.ANOTHER, focus = Unit) {
                Warnings.ask(SettingsParts.SIGN_OUT) { signOut.launch { withContext(Dispatchers.IO) { engine.disconnect() }; changed() } }
            }
            ServerStep.Page.CODE -> {
                if (current != null) {
                    SetupRow(null, ServerStep.SERVER, ServerStep.address(link.chosen), nameWidth = 50.dp)
                    // The server's own page opens in the browser, never inside the app (PR-SETUP-3.13).
                    ApprovalCard(current) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(current.approvalUrl))) } }
                    SetupStrip(ApprovalWords.WAITING)
                } else {
                    SetupRow(PxIcon.Server, ServerStep.SERVER, ServerStep.address(link.chosen))
                    // Refused, or run out: said, with no code, and the one button that asks for a new one. None is asked for by itself.
                    SetupRow(PxIcon.Key, link.lapsed.orEmpty(), "", sign = Sign.NEEDS, bar = link.busy, button = ServerStep.AGAIN, focus = link.lapsed, onClick = if (link.busy) null else ({ link.again() }))
                }
                Trouble(link.message)
            }
            ServerStep.Page.TYPING -> {
                // Closed, the keyboard leaves what was typed in its field, and "Connect" comes next. With nothing typed the page goes back to the two cards.
                var shown by remember { mutableStateOf(false) }
                val keyboard = WindowInsets.isImeVisible
                LaunchedEffect(keyboard) { if (keyboard) { shown = true; typed = null } else if (shown) { if (link.address.isBlank()) link.typing = false else typed = Any() } }
                val connect: () -> Unit = { if (link.address.isNotBlank() && !link.busy) link.connect(link.address) }
                SetupRow(PxIcon.Server, ServerStep.FIELD, "", trail = {
                    // With the keyboard closed it is a thing of the page like any other: the highlight reaches it, and a press opens the keyboard again.
                    PixelField(link.address, { link.address = it; link.message = null }, "", Modifier.width(248.5.dp), address = true, open = true, onDone = connect)
                })
                // The server is being asked: said at once, with its address.
                if (link.busy) SetupStrip(Strip(ServerStep.address(link.address), bar = true))
                Trouble(ServerStep.typed(link.busy, link.message))
            }
            ServerStep.Page.HELPER -> {
                // Words only: the app does not see what is done on the PC, and none is ticked.
                for ((at, one) in HelperPage.STEPS.withIndex()) HelperStepCard(at + 1, one)
                // A server that could not be connected is not called found: why stands in its place.
                if (link.message == null) HelperPage.strip(seen, offline).let { HelperStrip(if (link.busy) it.copy(bar = true, sign = null) else it) }
                Trouble(link.message)
            }
            ServerStep.Page.FIRST -> {
                val target = ServerStep.highlight(servers)
                for ((at, server) in servers.withIndex()) SetupRow(
                    PxIcon.Server, ServerStep.FOUND, ServerStep.line(server), note = ServerStep.NO_ACCOUNT.takeIf { server.fresh }, bar = link.busy && link.asked == server.url, button = ServerStep.button(server),
                    focus = if (target == at) server.url else null, onClick = if (server.fresh || link.busy) null else ({ link.connect(server.url) }),
                )
                // The two ways on are on the page from the first moment. The search goes on behind them, and a server that is found appears above.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    WayCard(ServerStep.HAVE, ServerStep.HAVE_LINE, ServerStep.HAVE_BUTTON, Modifier.weight(1f), if (target == null) Unit else null) { link.message = null; link.typing = true }
                    WayCard(ServerStep.NEED, ServerStep.NEED_LINE, ServerStep.NEED_BUTTON, Modifier.weight(1f), null) { link.message = null; session.helper = true }
                }
                SetupStrip(ServerStep.strip(link.searching, servers.size, offline))
                Trouble(link.message)
            }
        }
    }
}

// --------------------------------------------------------------------------- 4. set up game library

/** While [on], and while the app is in front, the server is asked to look through its folders (PR-SETUP-3.29). Never behind a game. */
@Composable
private fun LooksWhile(on: Boolean, session: SetupSession) {
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(on, lifecycle) { if (on) lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) { session.lookAgain() } }
}

/**
 * Set up game library (PR-SETUP-3): it reads the games on this handheld by itself, compares them with the server, and
 * shows a row for each console: those the server has games for, to tick and download, and those with games the server
 * lacks. Opened again it shows what is known at once, and reads and compares only when a games folder or the server has
 * changed. The step can be skipped (PR-SETUP-3.17). [folders] opens the folder browser for the one
 * given, and in setup leads back to the page Games folder.
 */
@Composable
private fun LibraryPage(engine: Engine, session: SetupSession, step: Int?, back: () -> Unit, next: (() -> Unit)?, folders: (String?) -> Unit) {
    // The pages opened from this one: the helper's, and a folder's consoles.
    if (session.helping) return MoveHelperPage(session, step)
    session.console?.let { return ConsolePage(engine, session, step, it) }
    val library by engine.library.flow.collectAsState()
    val move = LibraryStep.mover?.state?.collectAsState()?.value ?: MoveState()
    val server = engine.store.serverUrl
    val roots = remember(library) { engine.library.romsRoots.map { it.path } }
    // Where games go: the main one alone (PR-GAME-1.4).
    val main = remember(library) { engine.library.romsRoot?.path }
    val compared = library.read && server != null && library.comparedWith == server
    // Compared once, that it is not any more means that the server has not answered since: it is said, and not that the games are being read.
    LaunchedEffect(compared) { if (compared) { session.tried = true; session.note() } }
    // Also when the games are being read this moment, as after another folder was chosen: the page waits for that, and shows it.
    // While games move their rows are shown as they come, and the library is read at the end of the run.
    var opens by remember { mutableStateOf(LibraryStep.looksAgain(compared, roots, session.comparedFolders) || library.loading || library.folderNew || (session.readAfter != LibraryStep.helped && !move.moving)) }
    LaunchedEffect(Unit) { if (opens) { session.compare(); opens = false } else if (session.comparedFolders == null) session.comparedFolders = roots }
    val inSetup = next != null
    val read = if (session.reading || opens) null else library.hereRead
    // In setup a folder whose console is not known is asked about before the rows, and can be left as it is with "Next".
    val unknown = library.unknown
    val first = LibraryStep.phase(session.asked || opens, read, compared, session.tried, unknown = inSetup && unknown.isNotEmpty() && !session.passedUnknown)
    // The server did not say what the helper is to move: said as it is when comparing.
    val phase = if (session.notPrepared && first == LibraryStep.Phase.TILES) LibraryStep.Phase.NOT_REACHED else first

    // The server is asked now and then while it is not reached, and the page goes on by itself once it answers.
    LaunchedEffect(phase == LibraryStep.Phase.NOT_REACHED) {
        while (phase == LibraryStep.Phase.NOT_REACHED) { delay(LibraryStep.ASKED_AGAIN_MILLIS); if (!session.asked && withContext(Dispatchers.IO) { engine.answers() }) { session.compare(); return@LaunchedEffect } }
    }

    // Worked out once for a list of games, which can be thousands; what is on its way changes many times a second.
    val byKey = remember(library.games) { library.games.associateBy { it.key } }
    val missing = remember(library.games) { LibraryTiles.missing(library.games) }
    val asked = remember(library.games, library.active.size, library.transfers.size) { engine.library.comingDown().keys }
    val going = remember(library.transfers, asked, byKey) { LibraryTiles.going(byKey, library.transfers, asked) }
    val counts = going.mapValues { (_, one) -> one.copy(left = 0) }
    val tiles = remember(library.games, counts, move.moving, move.expected, move.here) { LibraryTiles.tiles(library.games, counts, move) }
    val free = remember(library.games, main, going.values.sumOf { it.arrived }, move.arrived) { engine.library.freeBytes() }
    val page = LibraryTiles.Page(tiles, missing, main != null, session.ticked, free, going.values.sumOf { it.left } + (if (move.moving) move.coming else 0), move)

    // The downloads that failed while the page is open are said on their consoles' rows. Not those from before, and none once its row is ticked again.
    var known by remember { mutableStateOf(library.failed.map { it.key }.toSet()) }
    val failed = remember(library.transfers, known, byKey) { library.failed.filter { it.key !in known }.mapNotNull { byKey[it.key] } }
    val notDown = remember(failed, tiles) { val all = failed.map { it.system }.toSet(); tiles.filter { it.kind == LibraryTiles.Kind.OPEN && it.system in all }.map { it.system }.toSet() }

    // A console that came whole while the page is open is said once, until something else is ticked.
    LaunchedEffect(tiles) {
        for (tile in tiles) when (tile.kind) {
            LibraryTiles.Kind.DOWNLOADING -> session.watched = session.watched + (tile.system to tile.games)
            LibraryTiles.Kind.HERE -> session.watched[tile.system]?.let { session.arrived = it; session.watched = session.watched - tile.system }
            else -> session.watched = session.watched - tile.system
        }
    }
    // Not while games are on their way: what is compared then is not over yet.
    val rests = phase == LibraryStep.Phase.TILES && !page.goingDown && !move.moving
    LooksWhile(rests, session)
    val helper = LibraryStep.mover != null
    session.missing?.takeIf { system -> phase == LibraryStep.Phase.TILES && missing.any { it.system == system } }?.let { return MissingPage(engine, session, step, it, helper) { session.useHelper() } }
    BackHandler(enabled = step != null) { back() }

    val side = if (phase == LibraryStep.Phase.TILES && !page.nothing) session.side else 0
    val at = LibraryStep.highlight(phase, page, side, inSetup)
    val foot = LibraryStep.foot(phase, page, side, session.begun, helper, inSetup)
    // The console the highlight is on: it stays on that one when others come onto the page beside it.
    var on by remember { mutableStateOf<String?>(null) }
    // The highlight goes where [at] says as the page or a side opens, when "Create" has made the folder, and when a download begins. While rows are ticked it stays with the player.
    var began by remember { mutableIntStateOf(0) }
    val key = phase.name + page.folder + began + side
    val start = remember(key) { at }
    val scroll = androidx.compose.foundation.rememberScrollState()
    val scope = rememberCoroutineScope()
    // The consoles that had games to get since the rows are shown: what was known before the games were read and compared does not count.
    val seen = remember(phase == LibraryStep.Phase.TILES) { mutableSetOf<String>() }
    val (pending, complete) = page.rows(seen)
    val last = pending.lastOrNull { it.pressable && page.folder }?.system
    // Under the last row that can be pressed lie the complete ones, which take no highlight. Down goes on through the list, and once the row the highlight
    // is on leaves the sight the highlight goes to the button with the accent: it is always on something that is seen (PR-SCREEN-7.1). Up goes the same way back.
    // [before]: where the list stood when down went on from that row.
    var before by remember { mutableStateOf<Int?>(null) }
    val sight = remember { mutableMapOf<String, Boolean>() }
    var aside by remember { mutableStateOf<Any?>(null) }
    val listed = phase == LibraryStep.Phase.TILES && side == 0 && unknown.isEmpty()
    fun turn(pages: Float, least: Int = 0) { scope.launch { scroll.animateScrollTo((scroll.value + scroll.viewportSize * 0.8f * pages).toInt().coerceIn(least, scroll.maxValue)) } }
    fun turns(key: Key, does: Boolean): Boolean = when {
        !listed -> false
        key == Key.DirectionDown && scroll.canScrollForward && (if (on != null) pending.indexOfFirst { it.system == on } >= pending.indexOfFirst { it.system == last } else before != null || last == null) -> { if (does) { if (before == null) before = scroll.value; turn(1f) }; true }
        // With none that can be pressed, up goes back to the top of the list.
        key == Key.DirectionUp && on == null && last == null && scroll.value > 0 -> { if (does) turn(-1f); true }
        key == Key.DirectionUp && on == null && sight[last] == false && before.let { it != null && scroll.value > it } -> { if (does) turn(-1f, before ?: 0); true }
        else -> false
    }
    if (phase == LibraryStep.Phase.TILES) androidx.compose.runtime.SideEffect { page.tiles.forEach { if (it.kind != LibraryTiles.Kind.HERE) seen += it.system } }
    SetupPage(
        LibraryStep.disko(phase, page, side, session.arrived, onTile = on != null, inSetup = inSetup), Prop.BOOKS, LibraryStep.HEADING, if (side == 1) LibraryStep.UP_LINE else LibraryStep.DOWN_LINE, step,
        back, foot.main, if (start == LibraryStep.At.MAIN) key else null,
        onMain = {
            when {
                foot.main?.text == LibraryStep.DOWNLOAD -> { val asks = page.ticked; session.download(asks); known = known.filterNot { byKey[it]?.system in asks }.toSet(); began++ }
                foot.main?.text == LibraryStep.HELPER -> session.useHelper()
                phase == LibraryStep.Phase.UNKNOWN -> session.passedUnknown = true
                else -> next?.invoke()
            }
        },
        // "Skip" and "Next" go on, "Use helper" opens its page, also while it is at work.
        second = foot.second, onSecond = { if (foot.second?.text == LibraryStep.HELPER) session.useHelper() else next?.invoke() },
        beside = if (phase != LibraryStep.Phase.TILES || page.nothing) null else ({ SideSwitch(listOf(LibraryStep.DOWN, LibraryStep.UP), side) { session.side = it } }),
        // Where downloads go stands beside the buttons it is about, on the side of the downloads alone.
        about = if (phase != LibraryStep.Phase.TILES || side == 1) null else ({
            val root = main
            if (root == null) StorageButton(LibraryStep.CREATE, LibraryStep.CREATE, PxIcon.Folder, over = false, next = true, focus = if (start == LibraryStep.At.CREATE) key else null, /** Its two words stand under each other beside three buttons. */ whole = LocalTight.current) { session.create() }
            // In setup it is plain text: the folder is picked on the page before (PR-SETUP-3.6). By itself, from Settings, a press chooses another.
            else if (inSetup) StorageLine(page.room(LibraryStep.storage(root)), page.roomShort(LibraryStep.storage(root)), over = !page.fits)
            else StorageButton(page.room(LibraryStep.storage(root)), page.roomShort(LibraryStep.storage(root)), TilePlace.icon(root), over = !page.fits, next = false, focus = null, whole = page.ticked.isNotEmpty()) { folders(root) }
        }),
        fades = phase == LibraryStep.Phase.TILES, scroll = scroll, onKey = { turns(it.key, it.type == KeyEventType.KeyDown) }, backFocus = aside, downToMain = true,
    ) {
        val here = remember(library.games) { library.games.count { it.here } }
        val strip = if (phase == LibraryStep.Phase.UNKNOWN) LibraryStep.found(here, unknown.size)
            else LibraryStep.strip(phase, here, if (session.reading) library.readSoFar?.takeIf { it > 0 } else read)
        // "Use helper" was pressed: what there is to move is worked out, and then its page opens.
        if (session.preparing) SetupStrip(Strip(LibraryStep.PREPARING, bar = true))
        if (strip != null) SetupStrip(strip, focus = if (at == LibraryStep.At.RETRY) phase else null, onClick = { session.compare() })
        val unknownRows: @Composable () -> Unit = {
            for ((n, one) in unknown.withIndex()) SetupRow(
                PxIcon.Folder, LibraryStep.unknownName(one.first), LibraryStep.unknownLine(one.second), sign = Sign.NEEDS, button = LibraryStep.CHOOSE,
                focus = if (at == LibraryStep.At.UNKNOWN && n == 0) phase else null, onClick = { session.console = one.first },
            )
        }
        when (phase) {
            // The folder that is read is the row under the strip.
            LibraryStep.Phase.READING -> for (root in roots) SetupRow(PxIcon.Folder, LibraryStep.folderName(root), LibraryStep.place(root))
            LibraryStep.Phase.UNKNOWN -> {
                for (root in roots) {
                    val games = library.games.filter { it.here && it.local?.path?.startsWith("$root/") == true }
                    SetupRow(PxIcon.Folder, LibraryStep.folderName(root), LibraryStep.folderLine(root, games.size, games.map { it.system }.distinct().size), button = LibraryStep.CHANGE, onClick = { folders(root) })
                }
                unknownRows()
            }
            LibraryStep.Phase.TILES -> {
                if (side == 1) { if (missing.isEmpty()) OutlinedLine(LibraryStep.NONE) else { ConsoleRows { for (line in missing) androidx.compose.runtime.key(line.system) { MissingConsole(line) { session.missing = line.system } } }; Row(Modifier.padding(start = 2.dp, top = 2.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) { MissingMark(false) } } }
                else if (tiles.isEmpty()) OutlinedLine(LibraryStep.EMPTY_SERVER)
                else {
                    if (pending.isNotEmpty()) ConsoleRows {
                        for ((n, tile) in pending.withIndex()) androidx.compose.runtime.key(tile.system) {
                            ConsoleRow(tile, tile.system in page.ticked, dim = !page.folder, failed = tile.system in notDown, focus = if (on == tile.system) n else null, onFocus = { has -> if (has) { on = tile.system; before = null } else if (on == tile.system) on = null }, onSight = { seenNow ->
                                sight[tile.system] = seenNow; if (!seenNow && before != null && on == tile.system) { if (foot.main?.lit == true) began++ else aside = Any() }
                            }) {
                                session.arrived = null
                                if (tile.kind == LibraryTiles.Kind.DOWNLOADING) session.stop(tile.system)
                                else { known = known + failed.filter { it.system == tile.system }.map { it.key }; session.ticked = if (tile.system in session.ticked) session.ticked - tile.system else session.ticked + tile.system }
                            }
                        }
                    }
                    if (complete.isNotEmpty()) ConsoleRows { for (tile in complete) androidx.compose.runtime.key(tile.system) { ConsoleRow(tile, ticked = false, dim = false, focus = null, onFocus = { }) { } } }
                }
                // A folder that was left as it is can still be answered here: its games are on this handheld.
                unknownRows()
            }
            else -> Unit
        }
    }
}

// ------------------------------------------------------------------------------------ 5. appearance

/** Appearance (PR-SETUP-1.10): the theme and the color. The page takes each at once; "Next" goes on, changed or not. */
@Composable
private fun LookPage(engine: Engine, back: () -> Unit, next: () -> Unit) {
    SetupPage(LookStep.DISKO, Prop.PALETTE, LookStep.HEADING, LookStep.LINE, SetupSteps.LOOK, back, LookStep.MAIN, Unit, next) {
        SetupRow(PxIcon.Moon, LookStep.THEME, "", nameWidth = 64.dp, trail = {
            Segments {
                for ((at, word) in LookStep.THEMES.withIndex()) {
                    val source = remember { MutableInteractionSource() }
                    val focused by source.collectIsFocusedAsState()
                    val on = (at == 0) == Px.dark
                    Segment(word, on, Modifier.highlight(focused, PillCorner, onAccent = on).clickable(interactionSource = source, indication = null, role = Role.RadioButton) { Px.choose(engine.store, light = at == 1) })
                }
            }
        })
        SetupRow(PxIcon.Palette, LookStep.COLOR, "", nameWidth = 64.dp, trail = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                for ((place, color) in Px.Accents.withIndex()) {
                    val source = remember { MutableInteractionSource() }
                    val focused by source.collectIsFocusedAsState()
                    Box(
                        Modifier.swatch(color, color == Px.Accent).semantics { contentDescription = LookStep.COLORS.getOrElse(place) { LookStep.COLOR } }
                            .clickable(interactionSource = source, indication = null, role = Role.RadioButton) { Px.choose(engine.store, color = color) },
                        contentAlignment = Alignment.Center,
                    ) { Box(Modifier.size(25.dp).highlight(focused, PillCorner)) }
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
    if (session.helping) return MoveHelperPage(session, SetupSteps.SAVES)
    // Back from there the games are read and compared, and the page shows what has come of it.
    LaunchedEffect(Unit) { if (session.cameBack) session.compare() }
    val games = session.games.collectAsState().value.games
    LaunchedEffect(games) { session.note() }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(3_000); tick++ } }
    val snapshot by engine.snapshot.collectAsState()
    val progress by engine.progress.collectAsState()
    LaunchedEffect(snapshot, progress, session.running, tick) { session.tiles = withContext(Dispatchers.IO) { engine.tiles() } }
    val tiles = session.tiles
    val installed = remember { engine.installedHere() }
    val icons = remember(installed) { installed.associate { it.emulator.id to it.icon } }
    val home = remember(tiles) { HomePage.cards(tiles.orEmpty(), Emulators.known.map { it.id }) }
    androidx.compose.runtime.SideEffect { if (!session.running) session.through() }
    val before = engine.store.text(SetupSession.SYNCED_WITH).let { it != null && it == engine.store.serverUrl }
    val synced = before && !session.more(games)
    // Once it was synced here, or "Sync" was pressed, the line, Disko and the cards all go by how the server stands now.
    val phase = SavesStep.phase(session.running, (session.pressed || synced) && snapshot.standing != LookEnd.FINE, synced)
    // The service that asks the server again runs only once setup is done: until then this page does, and goes on by itself (PR-SETUP-3.28).
    LaunchedEffect(phase) {
        while (phase == SavesStep.Phase.NOT_REACHED) {
            delay(4_000)
            if (session.running || !withContext(Dispatchers.IO) { runCatching { WakeLook.afresh(engine::serverMoved) }.getOrDefault(false) }) continue
            if (session.pressed) session.sync() else withContext(Dispatchers.IO) { runCatching { engine.sync() } }
        }
    }
    val (saves, needs, passed, missing, lacking) = remember(snapshot, tiles, games) { engine.savesCounted() }
    // Games copied on the PC meanwhile are noticed here too, and "Sync" is offered again.
    LooksWhile(phase == SavesStep.Phase.ENDED && missing > 0, session)
    val cards = SavesStep.cards(home, phase, session.inHand?.id, session.done, lacking)
    val locked = home.count { it.sign == Sign.LOCKED }
    // While the first sync runs, B does nothing and Back is dim.
    BackHandler(enabled = !SavesStep.backLit(phase)) { }
    val known = tiles != null
    val main = SavesStep.main(phase, home.size, before).let { if (known) it else it.copy(lit = false) }
    val strip = if (known) SavesStep.strip(phase, home.size, session.inHand?.name, session.step, session.of, saves, locked, needs, passed, missing).let { if (session.notPrepared && it.button == LibraryStep.HELPER) it.copy(text = SavesStep.NOT_REACHED) else it } else Strip("")
    // What the strip asks for has the highlight. While games are missing on the server it comes next and has the accent: "Done" is plain beside it.
    val asks = strip.button == LibraryStep.HELPER
    val go = { if (main.text == "Sync") session.sync() else finish() }
    SetupPage(
        SavesStep.disko(phase, if (known) home.size else 1, locked, needs, passed, missing), Prop.FLOPPY, SavesStep.HEADING, SavesStep.LINE, SetupSteps.SAVES,
        back, main.takeIf { !asks }, if (main.lit && strip.button == null) main.text + phase else null, onMain = go, backLit = SavesStep.backLit(phase), second = main.takeIf { asks }, onSecond = go,
    ) {
        SetupStrip(
            if (session.preparing) Strip(LibraryStep.PREPARING, bar = true) else strip, fraction = session.step?.let { at -> session.of?.let { of -> at.toFloat() / (of + 1) } },
            focus = strip.button?.let { it + phase }, next = asks, onClick = if (strip.button == SavesStep.UNLOCK) unlock else ({ session.useHelper() }),
        )
        // The same card as on Home: its logo, its name, its mark. None can be pressed, and the highlight never stands on one.
        // As many stand in a row as on Home.
        val screen = androidx.compose.ui.platform.LocalConfiguration.current
        val across = HomePage.across(screen.screenWidthDp.toFloat(), screen.screenHeightDp.toFloat())
        CompositionLocalProvider(LocalMoving provides true) {
            for (line in cards.chunked(across)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Look.RowGap)) {
                for (card in line) EmulatorCardStill(card.name, card.sign, icons[card.id], card.dim, Modifier.weight(1f))
                repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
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
    return runCatching { SaveScanner.games(SaveScanner.scan(folder).saves.map { it.stem to it.folders }) }.getOrDefault(0).also { countedAt[folder.path] = now to it }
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
