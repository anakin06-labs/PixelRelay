package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anakin06labs.pixelrelay.core.RomFolders
import io.github.anakin06labs.pixelrelay.core.Systems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/*
 * The game library over the cable, drawn (PR-SETUP-3.5 to 3.9): a row's games by system, a folder's list of consoles,
 * and the helper's page while games move. What each says is worked out in
 * SetupSteps.kt and GameMove.kt. The pages draw no PC, no cable and no server, show no time, and send no game.
 */

/** What ties the pages to the handheld itself: where the package lies, what Android says of the cable, and its index of files. */
object CableLink {
    /** The folder in internal shared storage that a PC shows: the package, the helper and the helper's result lie in it. */
    fun folder(): File = File(android.os.Environment.getExternalStorageDirectory(), GamePackage.FOLDER)

    /** Whether USB debugging is on, as Android reports it. */
    fun debugging(context: Context): Boolean = runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1 }.getOrDefault(false)

    /** Whether a cable to a PC is in, as Android last said; null when it does not say. */
    fun cable(context: Context): Boolean? = runCatching { context.registerReceiver(null, IntentFilter("android.hardware.usb.action.USB_STATE"))?.getBooleanExtra("connected", false) }.getOrNull()

    /** Hands files to Android's index at once, written or taken away, so that a PC sees the folder as it is. */
    fun show(context: Context, files: List<File>) {
        runCatching { android.media.MediaScannerConnection.scanFile(context.applicationContext, files.map { it.path }.toTypedArray(), null, null) }
    }

    /** Android's developer options, at the line "USB debugging". */
    fun openDebugging(context: Context) {
        runCatching { context.startActivity(settingsAt(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "enable_adb")) }
            .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    /** Given once, as the app starts: what fetches the helper, and what writes the package. */
    fun install(context: Context, engine: Engine) {
        val app = context.applicationContext
        if (HelperPage.fetch == null) HelperPage.fetch = HelperFetcher(
            HelperFetcher.trial(engine.store.text(TRIAL), app.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0)
                ?: HelperFetcher.address(ServerGuideWords.ADDRESS),
            folder(), File(app.cacheDir, GamePackage.HELPER),
            known = { engine.store.text(FETCHED) }, remember = { engine.store.setText(FETCHED, it) }, visible = { show(app, listOf(it)) },
        )
        if (LibraryStep.mover == null) LibraryStep.mover = CableMover(engine, ::folder, android.os.Build.MODEL.orEmpty()) { show(app, it) }
    }

    /** The server is asked to look through the folders the chosen games went to, or through all of them when one is new to it. */
    fun scan(engine: Engine, run: GamePackage.Run): String {
        val client = engine.client()
        val platforms = client.platforms()
        val ids = run.content.upload.filter { it.chosen }.map { it.console }.distinct().map { console -> platforms.firstOrNull { it.folder == console }?.id }
        return client.startScan(if (ids.any { it == null }) emptyList() else ids.filterNotNull())
    }

    private const val FETCHED = "helper:fetched"
    /** A debug build's own address for the helper, for trying the fetch. */
    const val TRIAL = "helper:trial"
}

/**
 * Writes the package for what was chosen (PR-SETUP-3.8). It asks the server for its folders' names and for the files
 * of each chosen game that is a folder there, and reads the games as they were last compared. It moves no game.
 */
class CableMover(private val engine: Engine, private val folder: () -> File, private val handheld: String, private val visible: (List<File>) -> Unit) : GameMover {
    override fun move(upload: Set<String>, download: Set<String>): GamePackage.Run? = runCatching {
        val library = engine.library
        val games = library.flow.value.games
        val roots = library.romsRoots
        val client = engine.client()
        // The server's own folder for each system: the one with the most games, where it has several.
        val folders = client.platforms().sortedBy { it.romCount }.associate { Systems.canon(it.folder) to it.folder }
        val content = GamePackage.build(
            games, upload, download, roots.map { it.path }, System.currentTimeMillis(), handheld,
            console = { folders[it] ?: it },
            to = { RomFolders.folderFor(roots, it).path },
            parts = { rom -> client.romFiles(rom.id).map { it.path } },
        )
        val run = GamePackage.run(content, games.mapNotNull { it.rom })
        visible(GamePackage.write(folder(), content))
        run
    }.onFailure { Diag.error("package for the helper", it) }.getOrNull()
}

/** A tick box at the head of a line. It is ticked with its line. */
@Composable
private fun TickBox(on: Boolean) {
    Box(Modifier.size(18.dp).pixelPanel(if (on) Px.Accent else Px.PanelLow, shadow = false, borderWidth = 2.dp), contentAlignment = Alignment.Center) {
        if (on) PixelIcon(PxIcon.Check, 10.5.dp, Px.OnAccent)
    }
}

/**
 * A row's games, by system (PR-SETUP-3.5, PR-SETUP-3.6): nothing is ticked to start with, a press ticks a system and
 * another unticks it, and the strip at the foot says what is ticked. "Done" keeps it; B drops what was changed here.
 */
@Composable
internal fun ChoosePage(engine: Engine, session: SetupSession, step: Int?, upload: Boolean) {
    val library by engine.library.flow.collectAsState()
    val lines = remember(library.games, upload) { MoveChoice.lines(library.games, upload) }
    val numbers = remember(library.games) { LibraryStep.numbers(library.games) }
    var ticked by remember { mutableStateOf(MoveChoice.still(lines, if (upload) session.upload else session.download)) }
    // For Download, the free space on this handheld stands beside what is ticked.
    val free = remember(upload) { if (upload) null else engine.library.freeBytes() }
    val leave = { session.choosing = null }
    BackHandler { leave() }
    SetupPage(
        MoveChoice.DISKO, Prop.BOOKS, LibraryStep.HEADING, LibraryStep.LINE, step,
        leave, MoveChoice.main(lines, ticked, free), null,
        onMain = { if (upload) session.upload = ticked else session.download = ticked; leave() },
        under = { SetupStrip(MoveChoice.footStrip(lines, ticked, free)) },
    ) {
        SetupStrip(Strip(MoveChoice.head(upload, if (upload) numbers.upload else numbers.download)))
        for ((at, line) in lines.withIndex()) {
            val on = line.system in ticked
            SetupRow(
                null, line.name, LibraryStep.games(line.games), Modifier.semantics { selected = on }, nameWidth = 158.dp,
                lead = { TickBox(on) }, focus = if (at == 0) Unit else null,
                trail = { Text(MoveChoice.size(line.bytes), color = Px.Dim, fontFamily = AppFont, fontSize = 12.5.sp, maxLines = 1) },
                onClick = { ticked = if (on) ticked - line.system else ticked + line.system },
            )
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

/**
 * Move games: the helper's page (PR-SETUP-3.8, PR-SETUP-3.9). The same card, steps and "Continue" as in the Server
 * step. While the helper works the strip counts the games arriving, by looking in the handheld's own games folders,
 * and the games uploaded as the server reports them. Nothing else on the page changes, and it never leaves by itself.
 */
@Composable
internal fun MoveHelperPage(engine: Engine, session: SetupSession, step: Int?) {
    val run = session.run ?: return
    val context = LocalContext.current
    val fetch = HelperPage.fetch
    val fetched = fetch?.state?.collectAsState()?.value
    var debugging by remember { mutableStateOf(CableLink.debugging(context)) }
    LaunchedEffect(Unit) { fetch?.fetch() }
    LaunchedEffect(run) {
        val folder = CableLink.folder()
        val report = UploadReport(run, scan = { CableLink.scan(engine, run) }, ended = { engine.client().taskEnded(it) }, roms = { engine.roms().let { (all, reached) -> check(reached) { "the server did not answer" }; all } })
        val made = run.content.made; val up = run.content.up; val down = run.content.down
        while (true) {
            val arrived = withContext(Dispatchers.IO) { GamePackage.arrived(run) }
            val result = withContext(Dispatchers.IO) { GamePackage.result(folder) }
            val cable = CableLink.cable(context)
            debugging = CableLink.debugging(context)
            var reported = session.progress.reported
            // The server is asked once games can have gone up: games have arrived here, the helper has ended, or only Upload was chosen and the cable is in.
            val asks = up > 0 && session.ended == MovePage.End.NONE && (arrived > 0 || (result != null && result.made == made) || (down == 0 && cable != false))
            if (asks) reported = withContext(Dispatchers.IO) { report.step(System.currentTimeMillis()) }
            val progress = MovePage.Progress(down, arrived, up, reported)
            val end = MovePage.end(progress, made, result, cable)
            session.progress = progress
            if (end == MovePage.End.NONE) session.ended = end
            else if (session.ended != end) {
                // Before the page says so, the games are read and compared again: "Continue" then leads to rows that are right already.
                val settled = withContext(Dispatchers.IO) { val now = if (up > 0) report.settle() else reported; runCatching { engine.library.refreshNow() }; now }
                session.progress = progress.copy(reported = settled)
                session.ended = end
            }
            delay(2_000)
        }
    }
    val progress = session.progress
    val end = session.ended
    val main = MovePage.main(end)
    val backLit = MovePage.backLit(progress, end)
    // Back, and "Continue" after a stop: to the rows, where what did not move is still chosen.
    val leave = { session.run = null }
    val onward = {
        if (end == MovePage.End.DONE) { session.moved = run.content.up to run.content.down; session.upload = emptySet(); session.download = emptySet() }
        session.run = null
    }
    BackHandler { if (backLit) leave() }
    val card = HelperPage.card(fetched)
    val steps = HelperPage.steps(fetched)
    val usb = MovePage.usb(debugging).takeIf { steps.isNotEmpty() && end == MovePage.End.NONE }
    SetupPage(
        MovePage.disko(fetched, progress, end), Prop.BOOKS, LibraryStep.HEADING, MovePage.LINE, step,
        leave, main, if (main.lit) end else null, onMain = onward, backLit = backLit,
    ) {
        SetupStrip(Strip(MovePage.head(run.content.up, run.content.down)))
        SetupRow(
            PxIcon.Terminal, HelperPage.CARD, card.line, small = card.address, sign = card.sign, bar = card.bar, button = card.button,
            focus = card.button, onClick = if (card.button != null) ({ fetch?.fetch(); Unit }) else null,
        )
        HelperSteps(steps, usb?.first, usb?.second, focus = if (usb != null) Unit else null) { CableLink.openDebugging(context) }
        MovePage.strip(fetched, progress, end)?.let { SetupStrip(it, fraction = MovePage.fraction(progress)) }
    }
}
