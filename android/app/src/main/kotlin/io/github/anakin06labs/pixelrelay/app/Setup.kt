package io.github.anakin06labs.pixelrelay.app

import android.Manifest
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
import androidx.compose.foundation.background
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import io.github.anakin06labs.pixelrelay.core.SaveRows
import io.github.anakin06labs.pixelrelay.core.PairingStart
import io.github.anakin06labs.pixelrelay.core.PairingStatus
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.SaveScanner
import io.github.anakin06labs.pixelrelay.core.Systems
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The most steps setup has: welcome, the server, access, the games folder, the game library, the look, and the last one, where
 * the saves are found. The games folder is left out when one is known (PR-SETUP-1).
 */
const val SETUP_STEPS = 7

/**
 * The order of setup's pages, and what its counter says (PR-SETUP-1). The games folder is asked for only when none is known:
 * otherwise that page is passed over on the way forward and on the way back, and the counter has one step fewer, so that
 * what it says is always true.
 */
object SetupFlow {
    const val WELCOME = 0; const val SERVER = 1; const val ACCESS = 2; const val FOLDER = 3; const val LIBRARY = 4; const val LOOK = 5; const val READY = 6

    /** True when the games folder page is one of the steps: no folder is known, or the page has been shown and stays. */
    fun asksFolder(known: Boolean, shown: Boolean): Boolean = shown || !known
    fun count(folder: Boolean): Int = if (folder) SETUP_STEPS else SETUP_STEPS - 1
    /** The number the counter shows for a page. */
    fun number(page: Int, folder: Boolean): Int = if (!folder && page > FOLDER) page else page + 1
    fun after(page: Int, folder: Boolean): Int = (page + 1).let { if (it == FOLDER && !folder) LIBRARY else it }.coerceAtMost(READY)
    fun before(page: Int, folder: Boolean): Int = (page - 1).let { if (it == FOLDER && !folder) ACCESS else it }.coerceAtLeast(WELCOME)
}

/**
 * What setup's last page says (PR-SETUP-1, PR-SETUP-3), apart from how it is drawn. An emulator has one of four lines and no mark:
 * a save that waits for a decision, or a game the server lacks, is not this page's to tell. It has no button here, and the
 * home page shows it right after, with its buttons.
 */
object Ready {
    const val FOUND = "Saves found"
    const val FIRST = "Starts at its first save"
    const val LOCKED = Engine.NEEDS_UNLOCK
    const val LOST = "Not reachable"
    const val NONE = "No games yet"

    /** The line of an emulator, or null for one that is not listed: not read yet, or turned off. */
    fun line(tile: Engine.Tile): String? = when (tile.words) {
        "", "Off" -> null
        Engine.NEEDS_UNLOCK -> LOCKED
        // One with no save at all has none to call found.
        "Save once to start", "No saves yet" -> FIRST
        Engine.OUT_OF_REACH, Engine.NOT_SYNCED -> LOST
        else -> FOUND
    }

    fun games(n: Number): String = if (n.toLong() == 1L) "1 game" else "%,d games".format(n.toLong())

    /** How many games the server holds. [held] is null while it is not known, or when the server did not answer. */
    fun server(asked: Boolean, held: Long?): String = if (held == null) (if (asked) LOST else "…") else if (held == 0L) NONE else games(held)

    fun device(here: Int): String = if (here == 0) NONE else games(here)

    /**
     * The one sentence under this device's games, in the pieces it is written in, or nothing: what to do about games the
     * server lacks, or where games come from when there are none. Nothing is said of a server that did not answer.
     */
    fun note(held: Long?, here: Int, off: Int): List<String> = when {
        held == null -> emptyList()
        off == 1 -> listOf("Its saves stay on this device.", "Add the game to your server on the PC.")
        off > 1 -> listOf("Their saves stay on this device.", "Add the games to your server on the PC.")
        here == 0 && held == 0L -> listOf("Add games to your server on the PC,", "then download them in Games.")
        here == 0 -> listOf("Download games in Games.")
        else -> emptyList()
    }

    /** What is being done, in the page's own words: the emulator in hand, by its name. */
    fun working(name: String?): String = if (name == null) "Reading your games" else "Checking $name"

    /** How far the work is: which emulator of how many. Nothing while that is not known yet. */
    fun howFar(step: Int?, of: Int?): String = if (step == null || of == null || of == 0) "" else if (step >= of) "Last step" else "Emulator $step of $of"

    /** What came of it, said once and as a sentence. No save is called synced where none was found. */
    fun result(synced: Int, off: Int, found: Boolean): String = when {
        !found && synced == 0 -> "Syncing starts at your first save."
        else -> (if (synced == 1) "1 save is synced." else "%,d saves are synced.".format(synced)) + when (off) { 0 -> ""; 1 -> " 1 game is not on your server."; else -> " %,d games are not on your server.".format(off) }
    }

    /** What Disko says: never that saves sync when no emulator's saves were found. */
    fun say(looked: Boolean, lines: List<String>): Pair<Mood, String> = when {
        !looked -> Mood.WORKING to "Looking for your saves."
        lines.isEmpty() -> Mood.ASLEEP to "I found no emulator yet."
        LOCKED in lines -> Mood.ALERT to "Android locks some saves. Unlock them?"
        FOUND in lines -> Mood.DONE to "All set. Saves sync by themselves now."
        else -> Mood.HAPPY to "All set. I start at your first save."
    }
}


fun backgroundAllowed(context: Context): Boolean = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

/**
 * First-run setup, led by the mascot, the same on a first device and an added one (PR-SETUP-1): what the app is,
 * the server the saves are kept on, what Android has to allow, where the games are when the app found no folder,
 * and then the app looks for every emulator's saves and says what is ready. Nothing is asked about an emulator, and
 * no saves folder is picked: an emulator whose saves are not found waits for its first save, and is picked up then.
 */
@Composable
fun Onboarding(engine: Engine, refresh: Int, startPage: Int? = null, changed: () -> Unit) {
    val context = LocalContext.current
    val store = engine.store
    val files = remember(refresh) { Engine.hasAllFilesAccess() }
    val background = remember(refresh) { backgroundAllowed(context) }
    val paired = remember(refresh) { store.paired }
    var index by rememberSaveable {
        mutableIntStateOf(
            startPage?.coerceIn(SetupFlow.WELCOME, SetupFlow.READY) ?: when {
                store.flag("fromStart") || (!paired && !files && store.savesFolder == null) -> SetupFlow.WELCOME
                !paired -> SetupFlow.SERVER
                !files || !background -> SetupFlow.ACCESS
                engine.library.romsRoots.isEmpty() -> SetupFlow.FOLDER
                else -> SetupFlow.READY
            },
        )
    }
    // The games folder page, once shown, stays a step: a folder added on it does not take the page away from under the user.
    var folderShown by rememberSaveable { mutableStateOf(index == SetupFlow.FOLDER) }
    if (index == SetupFlow.FOLDER) folderShown = true
    val folder = SetupFlow.asksFolder(remember(refresh, index) { engine.library.romsRoots.isNotEmpty() }, folderShown)
    val of = SetupFlow.count(folder)
    // A page opened from a step: the guide to a server, an emulator's links, its unlock, a folder to pick.
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    val finish = {
        // An emulator not found yet is left undecided: it is picked up at its first save (PR-FIND-1).
        store.setupDone = true
        store.setFlag("fromStart", false)
        engine.activity.add("Setup finished.")
        SyncService.ensureRunning(context)
        engine.library.refresh()
        changed()
    }
    val leave = { sub = null; changed() }
    sub?.let { page ->
        BackHandler { leave() }
        FitToScreen { Box(Modifier.fillMaxSize().padding(PagePadding)) {
            val id = page.substringAfter(':', "")
            when (page.substringBefore(':')) {
                "guide" -> ServerGuide(of = of, back = leave)
                "unlock" -> PairingScreen(engine, id.ifEmpty { null }, leave)
                "folders" -> FoldersScreen(engine, leave)
                "browse" -> BrowsePage(engine, id, leave)
                "server" -> ServerScreen(engine, leave)
                else -> EmulatorLinkPage(engine, id, { sub = it }, leave)
            }
        } }
        return
    }
    val forward = { index = SetupFlow.after(index, SetupFlow.asksFolder(engine.library.romsRoots.isNotEmpty(), folderShown)) }
    val backward = { index = SetupFlow.before(index, SetupFlow.asksFolder(engine.library.romsRoots.isNotEmpty(), folderShown)) }
    BackHandler(enabled = index > 0) { backward() }
    val back: @Composable () -> Unit = { if (index > 0) PixelButton("Back", backward, primary = false, icon = PxIcon.Left) else Spacer(Modifier.width(1.dp)) }

    FitToScreen { Box(Modifier.fillMaxSize().padding(PagePadding)) {
        when (index) {
            SetupFlow.WELCOME -> Welcome(of, forward)
            SetupFlow.SERVER -> ServerStep(engine, refresh, of, back, { sub = "guide" }, changed, forward)
            SetupFlow.ACCESS -> AccessStep(engine, refresh, of, back, changed, forward)
            SetupFlow.FOLDER -> FoldersScreen(engine, {}, step = SetupFlow.number(index, folder), of = of, backButton = back, next = forward)
            SetupFlow.LIBRARY -> LibraryStep(engine, SetupFlow.number(index, folder), of, back, forward)
            SetupFlow.LOOK -> LookStep(engine, SetupFlow.number(index, folder), of, back, forward)
            else -> ReadyPage(engine, SetupFlow.number(SetupFlow.READY, folder), of, back, { sub = "unlock:" }, finish)
        }
    } }
}

/**
 * Setup's last step (PR-SETUP-1, PR-SETUP-3): the app looks for every emulator's saves, in each one's own storage and where the
 * games are, and says what is ready: the server's games, this device's, and each emulator in one of four lines. Nothing is
 * asked, and nothing is shown that cannot be settled here. Unlock alone has a button, because it can be done at once.
 */
@Composable
private fun ReadyPage(engine: Engine, step: Int, of: Int, back: @Composable () -> Unit, unlock: () -> Unit, finish: () -> Unit) {
    var looked by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching { engine.library.refreshNow() }
            // The page is done when what it shows will not change by itself any more: the look at everything, its save states,
            // and one more look where the first one moved saves (PR-SETUP-3). The home page then opens as it will stay.
            repeat(3) { round ->
                if (round > 0 && engine.tiles().none { it.mark == Engine.Mark.GOING || it.words == Engine.LAST_SAVE }) return@repeat
                runCatching { engine.sync("setup") }
                delay(200); val until = System.currentTimeMillis() + 90_000
                while (engine.busy && System.currentTimeMillis() < until) delay(200)
            }
        }
        looked = true
        while (true) { delay(3_000); tick++ }
    }
    val progress by engine.progress.collectAsState()
    val snapshot by engine.snapshot.collectAsState()
    val tiles by androidx.compose.runtime.produceState(emptyList<Engine.Tile>(), tick, looked, progress) { value = withContext(Dispatchers.IO) { engine.tiles() } }
    val library by engine.library.flow.collectAsState()
    // The server is asked at once, after the look, and now and then while the page is open.
    val server by androidx.compose.runtime.produceState(false to null as Long?, looked, tick / 5) { value = true to withContext(Dispatchers.IO) { engine.library.serverGames() } }
    val held = server.second
    val here = library.games.count { it.here }
    val off = if (held == null) 0 else library.games.count { it.here && !it.onServer }
    val rows = tiles.mapNotNull { tile -> Ready.line(tile)?.let { tile to it } }
    val (mood, say) = Ready.say(looked, rows.map { it.second })
    val icons = remember(tiles) { engine.installedHere().associate { it.emulator.id to it.icon } }
    val note = Ready.note(held, here, off)
    val synced = snapshot.statuses.count { it.state == io.github.anakin06labs.pixelrelay.core.GameState.IN_SYNC || it.state == io.github.anakin06labs.pixelrelay.core.GameState.SENT || it.state == io.github.anakin06labs.pixelrelay.core.GameState.RECEIVED }
    val locked = rows.count { it.second == Ready.LOCKED }
    StagePage(
        mood, say, if (Ready.FOUND in rows.map { it.second }) Prop.SHELF else Prop.SHELF_EMPTY, if (looked) "Ready" else "Finding your saves", "", step = step, of = of,
        footer = {
            back()
            // Not there until the work is over: a button that cannot be pressed yet says nothing of why (PR-SETUP-3).
            if (looked) PixelButton("Done", finish, icon = PxIcon.Check, iconAfter = true, autoFocus = true)
        },
    ) {
        // One line, always in this place: what is being done and how far, and then, once, what came of it.
        StageCard(Modifier.fillMaxWidth()) {
            if (!looked) {
                val now = progress
                StageRow(Ready.working(now?.name), Ready.howFar(now?.step, now?.of), lead = { Working(28.dp) })
                Box(Modifier.fillMaxWidth().height(10.dp).background(Px.Rim)) {
                    Box(Modifier.fillMaxWidth(if (now == null || now.of == 0) 0.04f else now.step.toFloat() / (now.of + 1)).height(10.dp).background(Px.Accent))
                }
            } else StageRow("Your saves", Ready.result(synced, off, rows.any { it.second == Ready.FOUND }), lead = { Badge(PxIcon.Check, Tone.FINE, 30.dp) })
        }
        // The emulators, by their own icons: plain before its turn, at work in its turn, and with its result after.
        if (rows.isNotEmpty() || progress != null) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            for (tile in tiles) {
                val line = Ready.line(tile)
                val inHand = !looked && progress?.name == tile.name
                // All of them in one row, on a narrow screen too: each takes its share, and none is larger than it needs to be.
                Box(Modifier.weight(1f, fill = false).widthIn(max = 54.dp).aspectRatio(1f)) {
                    icons[tile.id]?.let { Image(it, contentDescription = tile.name + (line?.let { said -> ", $said" } ?: ""), modifier = Modifier.fillMaxSize().alpha(if (line == null && !inHand) 0.45f else 1f)) }
                    Box(Modifier.align(Alignment.BottomEnd)) {
                        when {
                            inHand -> Working(22.dp)
                            line == Ready.FOUND -> Badge(PxIcon.Check, Tone.FINE, 22.dp)
                            line == Ready.LOCKED -> Badge(PxIcon.Key, Tone.NEEDS, 22.dp)
                            else -> Unit
                        }
                    }
                }
            }
        }
        if (looked && locked > 0) StageCard(Modifier.fillMaxWidth()) {
            StageRow(if (locked == 1) "1 emulator needs Unlock" else "$locked emulators need Unlock", "Android locks their saves", lead = { Badge(PxIcon.Key, Tone.NEEDS, 30.dp) }) {
                PixelButton("Unlock", unlock, primary = false, icon = PxIcon.Key, compact = true)
            }
        }
        StageLabel("Games")
        StageCard(Modifier.fillMaxWidth()) {
            StageRow("Server", Ready.server(server.first, held))
            StageRule()
            StageRow("This device", if (library.read || here > 0) Ready.device(here) else "…")
            // In the gray of the mark for it, never as a warning: nothing is wrong, and there is nothing to press (PR-GAME-3).
            if (off > 0) { StageRule(); StageRow(MarkLook.OFF.spoken, Ready.games(off), lead = { MarkIcon(Engine.Mark.OFF, 24.dp) }) }
        }
        if (note.isNotEmpty() && (library.read || here > 0)) Text(note.joinToString(" "), color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
        if (looked) Text("Disko appears when you open an emulator.", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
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

// --------------------------------------------------------------------------- the game library, and the look

/** What the game library page says, apart from how it is drawn (PR-SETUP-3): the one fact the app can see, and where games come from. */
object LibraryWords {
    /** How many of this device's games the server knows. Nothing while the server's games are not known. */
    fun known(both: Int, here: Int, server: Long?): String = when {
        server == null -> ""
        here == 0 -> "No games were found on this device."
        both == here -> "Your server has all ${Ready.games(here).removeSuffix(" games").removeSuffix(" game")} games on this device.".replace("all 1 games", "the 1 game")
        else -> "Your server has %,d of the %,d games on this device.".format(both, here)
    }
    const val WHY = "Saves sync for games that are on your server."
    const val HOW = "Games are added to the server on the PC."
    const val TOOL = "The Game Organizer sorts a collection for it."
    const val ADDRESS = ServerGuideWords.ADDRESS
}

/**
 * Setup's page on the game library (PR-SETUP-3): it states how many of this device's games the server knows, which the app can
 * see by itself, and says where games are added and with what. Nothing is asked and nothing has to be done here: Next goes on.
 */
@Composable
private fun LibraryStep(engine: Engine, step: Int, of: Int, back: @Composable () -> Unit, next: () -> Unit) {
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { engine.library.refreshNow() } } }
    val library by engine.library.flow.collectAsState()
    val server by androidx.compose.runtime.produceState<Long?>(null, library.read) { value = withContext(Dispatchers.IO) { engine.library.serverGames() } }
    val here = library.games.count { it.here }
    val both = library.games.count { it.here && it.onServer }
    StagePage(
        Mood.HAPPY, "Games live on your server.", if (both > 0) Prop.SHELF else Prop.SHELF_EMPTY, "Your game library", "", step = step, of = of,
        footer = { back(); PixelButton("Next", next, icon = PxIcon.Right, iconAfter = true, autoFocus = true) },
    ) {
        StageCard(Modifier.fillMaxWidth()) {
            StageRow("Server", Ready.server(library.read, server))
            StageRule()
            StageRow("This device", if (library.read || here > 0) Ready.device(here) else "…")
        }
        LibraryWords.known(both, here, server).takeIf { it.isNotEmpty() && library.read }?.let { Text(it, color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp) }
        StageLabel("Adding games")
        StageCard(Modifier.fillMaxWidth()) {
            for (line in listOf(LibraryWords.WHY, LibraryWords.HOW, LibraryWords.TOOL)) Text(line, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp))
            Text(LibraryWords.ADDRESS, color = Px.Ink, fontFamily = ArcadeFont, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
        }
    }
}

/** Setup's page on the look (PR-SCREEN-6): the theme and the accent color. The page takes each at once; Next goes on, changed or not. */
@Composable
private fun LookStep(engine: Engine, step: Int, of: Int, back: @Composable () -> Unit, next: () -> Unit) {
    StagePage(
        Mood.PLAY, "Pick my colors.", Prop.SHELF, "Appearance", "", step = step, of = of,
        footer = { back(); PixelButton("Next", next, icon = PxIcon.Right, iconAfter = true, autoFocus = true) },
    ) {
        StageCard(Modifier.fillMaxWidth()) {
            SettingLine(PxIcon.Pad, "Theme", "", null, if (Px.dark) "Dark" else "Light") { Px.choose(engine.store, light = Px.dark) }
            StageRule()
            AccentRow(engine.store)
        }
        Text("Both can be changed later in Settings.", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
    }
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
 * The first page: the app's name, what it does in four words, and the mascot acting it out. A save
 * leaves one handheld, is kept on the server, and is ready on the next. The server has no name on it.
 */
@Composable
private fun Welcome(of: Int, start: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("PIXELRELAY", color = Px.Ink, fontFamily = ArcadeFont, fontSize = 38.sp, maxLines = 1)
            Box(Modifier.size(width = 18.dp, height = 38.dp).pixelPanel(Px.Accent, shadow = false, borderWidth = 0.dp))
        }
        Text("Your save follows you.", color = Px.Dim, fontFamily = BodyFont, fontSize = 28.sp, modifier = Modifier.padding(top = 10.dp))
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
                        StageSpeech("I'm Disko.", Modifier.wrapContentWidth(Alignment.Start, unbounded = true), oneLine = true)
                        Mascot(Mood.HAPPY, 72.dp, Modifier.padding(start = 8.dp, bottom = 1.dp))
                    }
                }
                StageProp(Prop.SERVER_ON, Modifier.padding(bottom = 3.dp).size(width = 118.dp, height = 124.dp))
                Box(Modifier.weight(1f))
                Box(Modifier.padding(bottom = 4.dp)) { Handheld(false, Modifier.size(width = 180.dp, height = 96.dp)) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, start = 30.dp, end = 30.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                for ((number, words) in listOf("1" to "You save", "2" to "It's kept safe", "3" to "Ready when you are")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(number, color = Px.Accent, fontFamily = ArcadeFont, fontSize = 13.sp)
                        Text(words, color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp, maxLines = 1)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            StageSteps(1, of)
            PixelButton("Start", start, icon = PxIcon.Right, iconAfter = true, autoFocus = Unit)
        }
    }
}

// --------------------------------------------------------------------------------------- 2. server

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
 * Finding and connecting to the server, as state the page reads. It keeps looking by itself for as
 * long as the page is open, notices a server that has only just been set up and still waits for its
 * first account, and shows the code to approve. The app never sees the server password.
 */
internal class ServerLink(private val engine: Engine, private val context: Context, private val scope: CoroutineScope) {
    var looked by mutableStateOf(false)
    var found by mutableStateOf<List<FoundServer>>(emptyList())
    var typing by mutableStateOf(false)
    var address by mutableStateOf("http://")
    var pairing by mutableStateOf<PairingStart?>(null)
    var chosen by mutableStateOf("")
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    /** How the last code ended without being approved, or null. A new one is asked for only when the user presses for it (PR-SETUP-4). */
    var lapsed by mutableStateOf<String?>(null)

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
        lapsed = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val server = Discovery.look(clean) ?: return@withContext "No RomM answered at that address."
                if (Discovery.tooOld(server.version)) return@withContext "That is RomM ${server.version}. PixelRelay needs 5.5 or newer."
                if (server.fresh) return@withContext "Make an account on the PC first"
                runCatching { RommClient(clean).startPairing(Engine.deviceIdentifier(context), android.os.Build.MODEL, Engine.appVersion(context)) }
                    .fold({ it }, { Diag.error("pairing", it); "The server did not start the approval. Try again." })
            }
            busy = false
            if (result is PairingStart) { chosen = clean; pairing = result } else message = result as String
        }
    }

    /** A code that was refused or ran out: it is taken off the page and that is said. No new one is asked for here. */
    fun ended(status: PairingStatus) {
        lapsed = if (status == PairingStatus.Denied) CODE_REFUSED else CODE_RAN_OUT
        message = null
        pairing = null
    }

    /** A new code from the server the last one was for. */
    fun again() = connect(chosen)

    companion object {
        const val CODE_REFUSED = "Code not approved"
        const val CODE_RAN_OUT = "Code ran out"
    }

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

@Composable
private fun ServerStep(engine: Engine, refresh: Int, of: Int, back: @Composable () -> Unit, guide: () -> Unit, changed: () -> Unit, next: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = engine.store
    val paired = remember(refresh) { store.paired }
    val link = remember { ServerLink(engine, context, scope) }
    LaunchedEffect(paired) { if (!paired) link.keepLooking() }
    val current = link.pairing
    LaunchedEffect(current?.deviceCode) { if (current != null && link.awaitApproval(current)) changed() }
    val fresh = link.found.filter { it.fresh }
    val ready = link.found.filter { !it.fresh }

    val (mood, say, prop) = when {
        paired -> Triple(Mood.DONE, "Plugged in.", Prop.SERVER_ON)
        current != null -> Triple(Mood.ALERT, "Approve this code.", Prop.SERVER_OFF)
        ready.isNotEmpty() -> Triple(Mood.HAPPY, "Found it.", Prop.SERVER_OFF)
        fresh.isNotEmpty() -> Triple(Mood.HAPPY, "Nearly there.", Prop.SERVER_ON)
        !link.looked -> Triple(Mood.WORKING, "Where's your server?", Prop.SERVER_OFF)
        else -> Triple(Mood.ALERT, "I can't see one yet.", Prop.SERVER_OFF)
    }
    StagePage(
        mood, say, prop, "RomM server", "Where your saves and games are kept", step = 2, of = of,
        footer = { back(); PixelButton("Next", next, enabled = paired, icon = PxIcon.Right, iconAfter = true, autoFocus = paired) },
    ) {
        if (paired) PixelCard(Modifier.fillMaxWidth()) {
            StageRow("Connected", store.serverUrl.orEmpty(), lead = { Badge(PxIcon.Check, Tone.FINE, 26.dp) }, lineColor = Px.Ink)
        } else ConnectCards(link, guide)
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
                StageRow(link.lapsed.orEmpty(), "A new code is needed", lead = { NeedMark() }, lineColor = Px.Ink) { PixelButton("Retry", { link.again() }, icon = PxIcon.Server, autoFocus = Unit) }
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
                        Text("Windows PC, about 15 minutes", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.height(44.dp))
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
fun ServerGuide(step: Int? = 2, of: Int = SETUP_STEPS, back: () -> Unit) {
    StagePage(
        Mood.HAPPY, "I'll set one up with you.", Prop.SERVER_OFF,
        "Set up a server", "Free, on your own PC, about 15 minutes",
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

// --------------------------------------------------------------------------------------- 3. access

/** One permission: what it is called, what it gives, and the mascot's scene before and after it is given. */
private class Access(
    val name: String, val line: String, val needed: Boolean,
    val before: Triple<Mood, String, Prop>, val after: Triple<Mood, String, Prop>,
    val given: () -> Boolean, val ask: () -> Unit,
    /** The line while it is not given yet, where Android's own question needs announcing before it appears. */
    val asked: String = line,
)

/**
 * What setup asks Android for (PR-SETUP-1): the name of each, whether setup waits for it, its line once given and its line before.
 * Unlock is not one of them: it is offered where an emulator's saves are locked, on setup's last page and in Settings (PR-SETUP-2).
 */
object AccessList {
    class Row(val name: String, val needed: Boolean, val line: String, val asked: String = line)
    val rows = listOf(
        Row("Files", true, "Read saves and games"),
        Row("Background", true, "Sync while you play", "Android asks once to let PixelRelay run in the background"),
        Row("Notifications", false, "When a save needs a decision"),
        Row("Display over other apps", false, "Status overlay"),
        Row("Usage access", false, "Sync as soon as you close a game"),
    )
    /** The heading of each of the two groups. */
    fun label(needed: Boolean): String = if (needed) "Required" else "Recommended"
    /** The row whose button the controller starts on: the first that setup waits for and that is not given. Null when Next is the thing to press. */
    fun focus(given: List<Boolean>): Int? = rows.indices.firstOrNull { rows[it].needed && !given[it] }
}

@Composable
private fun AccessStep(engine: Engine, refresh: Int, of: Int, back: @Composable () -> Unit, changed: () -> Unit, next: () -> Unit) {
    val context = LocalContext.current
    val app = Uri.parse("package:${context.packageName}")
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1_000); tick++ } }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Refused before: Android no longer asks, so the app's own notification settings are opened.
        if (!granted) runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
        changed()
    }
    // What each one is called and says is in AccessList; here is how each is asked for, and Disko's scene before and after.
    val list = remember {
        val scenes = listOf(
            Triple(Mood.ALERT, "It's locked. I can't see your saves.", Prop.DRAWER_LOCKED) to Triple(Mood.DONE, "Open. I can see your saves.", Prop.DRAWER_OPEN),
            Triple(Mood.ASLEEP, "I fall asleep when your game starts.", Prop.SCREEN) to Triple(Mood.CARRY, "I'll stay up.", Prop.SCREEN),
            Triple(Mood.ALERT, "I wave, and nobody sees.", Prop.NONE) to Triple(Mood.HAPPY, "I'll send you a note.", Prop.NOTE),
            Triple(Mood.ASLEEP, "I'm stuck behind your game.", Prop.SCREEN) to Triple(Mood.HAPPY, "I'll peek over the edge.", Prop.SCREEN),
            Triple(Mood.ALERT, "You stop, and I can't tell.", Prop.CLOCK) to Triple(Mood.CARRY, "You stop, and I'm off.", Prop.SCREEN_OFF),
        )
        val given: List<() -> Boolean> = listOf(
            { Engine.hasAllFilesAccess() },
            { backgroundAllowed(context) },
            { context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED },
            { Settings.canDrawOverlays(context) },
            { Foreground.allowed(context) },
        )
        val ask: List<() -> Unit> = listOf(
            { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, app)) } },
            { runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app)) } },
            { askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) },
            { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app)) } },
            { runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } },
        )
        AccessList.rows.mapIndexed { i, row -> Access(row.name, row.line, row.needed, scenes[i].first, scenes[i].second, given[i], ask[i], row.asked) }
    }
    val given = remember(refresh, tick) { list.map { it.given() } }
    val ready = list.indices.all { !list[it].needed || given[it] }
    // The games folder is looked for as soon as files can be read, so the step for it is asked only when none is found (PR-SETUP-1).
    LaunchedEffect(given[0]) { if (given[0]) engine.library.refresh() }
    val focus = AccessList.focus(given)
    // The scene is for the row the user is on; on arrival, the first one that still wants them.
    var at by rememberSaveable { mutableIntStateOf(-1) }
    val shown = if (at >= 0) at else given.indexOfFirst { !it }.takeIf { it >= 0 } ?: 0
    val scene = if (given[shown]) list[shown].after else list[shown].before

    StagePage(
        scene.first, scene.second, scene.third, "Access", "", step = 3, of = of,
        footer = { back(); PixelButton("Next", next, enabled = ready, icon = PxIcon.Right, iconAfter = true, autoFocus = ready) },
    ) {
        for (needed in listOf(true, false)) {
            StageLabel(AccessList.label(needed))
            StageCard(Modifier.fillMaxWidth()) {
                val rows = list.indices.filter { list[it].needed == needed }
                for (i in rows) {
                    val one = list[i]
                    if (i != rows.first()) StageRule()
                    val source = remember { MutableInteractionSource() }
                    StageRow(
                        one.name, if (given[i]) one.line else one.asked,
                        Modifier.onFocusChanged { if (it.hasFocus) at = i }.clickable(interactionSource = source, indication = null) { at = i },
                        lead = if (shown == i) ({ Box(Modifier.size(width = 6.dp, height = 34.dp).pixelPanel(Px.Accent, shadow = false, borderWidth = 0.dp)) }) else ({ Box(Modifier.size(width = 6.dp, height = 34.dp)) }),
                    ) {
                        if (given[i]) Badge(PxIcon.Check, Tone.FINE, 26.dp)
                        else PixelButton("Allow", { at = i; one.ask() }, primary = needed, compact = true, autoFocus = if (i == focus) i else null)
                    }
                }
            }
        }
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
