package io.github.anakin06labs.pixelrelay.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.unit.dp
import io.github.anakin06labs.pixelrelay.core.RomFolders
import io.github.anakin06labs.pixelrelay.core.Systems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.concurrent.thread

/*
 * Games folder (PR-GAME-1.1, PR-SETUP-1.4): the page on which the player picks the one folder the games are in. It is the first part of
 * the fourth step of setup, and of setup alone: after it the app finds games wherever they lie. What it lists and says is worked out here in
 * plain Kotlin; the Composable only draws that.
 */

/** The rows of the page, kept for as long as setup is open: come back to, it has them as they were (UX-GFOL-46). */
class FolderList(private val engine: Engine) {
    private val library = engine.library
    /** The full paths the search found. Null until one has ended. */
    private var found by mutableStateOf<List<String>?>(null)
    /** The folder last picked with "Browse", or the several that lie in it. The next pick takes its place, so the rows do not grow (UX-GFOL-41). */
    private var browsed by mutableStateOf<List<String>>(emptyList())
    /** The full paths, in the order of the rows. Null until a search has ended. */
    val rows: List<String>? get() = found?.let { GamesFolderPage.with(it, browsed) }
    var searching by mutableStateOf(false)
        private set
    /** Several games folders lie in the one the player picked: none is ticked until he says which (PR-GAME-1.9). */
    var asks by mutableStateOf(false)
        private set
    /** The player has said that the one that is ticked is the one. */
    var said by mutableStateOf(false)
        private set
    /** Goes up when a search has ended or a folder was picked: the highlight is put again. */
    var turn by mutableIntStateOf(0)
        private set

    /** Searches this handheld, away from the screen. The rows and the pick stay meanwhile (PR-SCREEN-2.10). */
    fun search() {
        if (searching) return
        searching = true
        thread(name = "games-folders", isDaemon = true) { try {
            val now = GamesFolderPage.with(emptyList(), GamesFolderPage.found(library).map { it.invariantSeparatorsPath })
            // Of what was picked with "Browse" only the folder that is ticked keeps its row.
            val ticked = pending ?: engine.store.romsFolder; browsed = browsed.filter { ticked != null && !asks && GamesFolderPage.same(it, ticked) }; found = now
        } catch (error: Exception) { Diag.error("the look for games folders", error); if (found == null) found = emptyList() } finally { searching = false; turn++ } }
    }

    /** "Rescan": the look for folders, and the games in the one that is picked are read anew (PR-SETUP-1.4). */
    fun rescan() { if (!searching) { library.readAnew(); search() } }

    /** The folder just picked, which has the tick at once: it is the games folder as soon as the look that runs is over. */
    var pending by mutableStateOf<String?>(null)
        private set
    @Volatile private var change: Thread? = null

    /** The player picks a row: that folder is the games folder from now on. */
    fun pick(path: String) {
        if (change?.isAlive == true) return
        pending = path; asks = false; said = true; turn++
        change = thread(name = "games-folder-picked", isDaemon = true) { try { main(path) } finally { pending = null } }
    }

    /** The folder this visit to the page put in the first place, and that the app did not have before: picked and replaced, it does not stay in the app's list (PR-SETUP-1.4). */
    @Volatile private var passing: String? = null

    private fun main(path: String) = engine.changeFolders {
        // Picked once more, and still the main one: it is only read anew.
        if (passing?.let { GamesFolderPage.same(it, path) } == true && engine.store.romsFolder?.let { GamesFolderPage.same(it, path) } == true) { library.readAnew(); return@changeFolders }
        val had = library.linkedRoots.any { GamesFolderPage.same(it.path, path) }
        // Games on their way may land in it: it stays then.
        val calm = library.comingDown().isEmpty() && LibraryStep.mover?.state?.value?.moving != true
        library.mainFolder(path, passing.takeIf { calm }); passing = path.takeIf { !had && calm }
    }

    /** The player picked a folder in the folder browser: it has its row, or the one that was meant has (PR-GAME-1.9). Not for the main thread. */
    fun browsed(path: String) {
        val meant = GamesFolderPage.meant(File(path)).also { all -> all.singleOrNull()?.let { main(it.path) } }
        browsed = meant.map { it.invariantSeparatorsPath }; asks = meant.size > 1; said = !asks; turn++
    }

    /** "Next": the one just picked is taken, or the only one there is, is the one. Not for the screen's thread. */
    fun yes(path: String?) { change?.join(); if (path != null) main(path); said = true; passing = null }

    /** The page is left: opened again, it shows what is picked. */
    fun left() { asks = false; passing = null }
}

object GamesFolderPage {
    const val HEADING = "GAMES FOLDER"
    const val LINE = "Pick your games folder"
    const val SEARCHING = "Searching this handheld"
    const val NONE = "No games folder found"
    const val SELECT = "Select"
    const val BROWSE = "Browse"
    const val RESCAN = "Rescan"

    /** The folders on this handheld to pick from, those on a card first. With no games anywhere, the ones a front end made ahead for them. */
    internal fun found(library: Library): List<File> = library.lookForTest?.invoke() ?: Storage.roots().let { it.drop(1) + it.take(1) }.let { roots -> RomFolders.everywhere(roots).ifEmpty { RomFolders.detectAll(roots) } }

    /**
     * What the player means with the [folder] he picked (PR-GAME-1.9). In one console's own folder he is a folder too deep: the one it lies in is
     * meant, unless that is a whole storage. Over the games folder he is too high, and the one inside is meant; with several inside he has to say which.
     */
    fun meant(folder: File): List<File> = when {
        RomFolders.score(folder) > 0 -> listOf(folder)
        Systems.of(folder.name) != null -> listOf(folder.parentFile?.takeIf { up -> up.isDirectory && Storage.roots().none { it == up } } ?: folder)
        else -> RomFolders.everywhere(listOf(folder)).ifEmpty { listOf(folder) }
    }

    /** One folder has one row, however its name is spelled (UX-GFOL-40). */
    internal fun same(a: String, b: String) = File(a).invariantSeparatorsPath.trimEnd('/').equals(File(b).invariantSeparatorsPath.trimEnd('/'), ignoreCase = true)

    /** The rows with [more] among them, those on a card first. */
    fun with(rows: List<String>, more: List<String>): List<String> =
        more.fold(rows) { all, one -> if (all.any { same(it, one) }) all else all + one }.sortedBy { if (TilePlace.icon(it) == PxIcon.Card) 0 else 1 }

    /** A storage as a row names it. */
    fun storage(path: String): String = if (TilePlace.icon(path) == PxIcon.Card) "SD card" else "Internal"

    /** What the page shows. [ticked]: which of the rows is picked. */
    data class Shown(val rows: List<String>, val ticked: Int?, val searching: Boolean, /** Only this one was found, and nobody has said yet that it is the one. */ val alone: Boolean) {
        val none: Boolean get() = rows.isEmpty() && !searching
    }

    /** [found]: null until the first search has ended. [picked]: the games folder, which has its row also while its card is out. */
    fun shown(found: List<String>?, picked: String?, searching: Boolean, asks: Boolean, said: Boolean): Shown {
        val rows = with(found.orEmpty(), listOfNotNull(picked.takeIf { !asks }))
        val at = if (asks) null else if (picked != null) rows.indexOfFirst { same(it, picked) } else 0.takeIf { rows.size == 1 }
        return Shown(rows, at, searching || found == null, alone = rows.size == 1 && !said)
    }

    fun line(shown: Shown): String = if (shown.searching) SEARCHING else if (shown.none) NONE else LINE

    fun disko(shown: Shown): Pair<Mood, String> = when {
        shown.searching -> Mood.WORKING to "Looking for games."
        shown.none -> Mood.ALERT to "Where is your games folder?"
        shown.ticked == null -> Mood.HAPPY to "Which is your games folder?"
        shown.alone -> Mood.HAPPY to "Is this the right folder?"
        else -> Mood.HAPPY to "Got it."
    }

    /** The button across from Back. */
    fun main(shown: Shown): Main = if (shown.none) Main("Skip", true, next = false) else Main("Next", shown.ticked != null)

    /** Where the highlight goes as the page opens, and when what it shows changes. */
    enum class At { BROWSE, ROW, MAIN, BACK }
    fun highlight(shown: Shown): At = when {
        shown.none -> At.BROWSE
        shown.rows.isEmpty() -> At.BACK
        shown.ticked != null -> At.MAIN
        else -> At.ROW
    }
}

@Composable
internal fun GamesFolderPage(engine: Engine, list: FolderList, step: Int, back: () -> Unit, next: () -> Unit, browse: () -> Unit) {
    val library by engine.library.flow.collectAsState()
    val picked = list.pending ?: remember(library.romsFolder, list.turn) { engine.store.romsFolder }
    val scope = rememberCoroutineScope()
    var going by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (list.rows == null) list.search() }
    // The button B is Back, and does the same.
    BackHandler { list.left(); back() }
    val shown = GamesFolderPage.shown(list.rows, picked, list.searching, list.asks, list.said)

    val to = GamesFolderPage.highlight(shown)
    val key = to.name + list.turn + shown.searching
    val first = remember { FocusRequester() }
    SetupPage(
        GamesFolderPage.disko(shown), Prop.BOOKS, GamesFolderPage.HEADING, GamesFolderPage.line(shown), step,
        { list.left(); back() }, GamesFolderPage.main(shown), key.takeIf { to == GamesFolderPage.At.MAIN },
        onMain = {
            if (!going) { going = true; scope.launch { if (shown.ticked != null) withContext(Dispatchers.IO) { list.yes(shown.rows[shown.ticked].takeIf { picked == null }) } else list.left(); next() } }
        },
        busy = shown.searching,
        aside = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FootButton(GamesFolderPage.BROWSE, browse, enabled = !shown.searching, main = shown.none, focus = key.takeIf { to == GamesFolderPage.At.BROWSE }, compact = true, requester = first)
                FootButton(GamesFolderPage.RESCAN, { list.rescan() }, enabled = !shown.searching, main = false, compact = true)
            }
        },
    ) {
        for ((n, path) in shown.rows.withIndex()) SetupRow(
            TilePlace.icon(path), GamesFolderPage.storage(path), path, if (n == 0) Modifier.focusProperties { up = first } else Modifier, nameWidth = if (LocalTight.current) 52.dp else 64.dp, lineInk = Px.Ink,
            sign = Sign.FOUND.takeIf { n == shown.ticked }, button = GamesFolderPage.SELECT.takeIf { n != shown.ticked }, accent = shown.ticked == null,
            focus = key.takeIf { to == GamesFolderPage.At.ROW && n == (shown.ticked ?: 0) }, onClick = { list.pick(path) },
        )
    }
}
