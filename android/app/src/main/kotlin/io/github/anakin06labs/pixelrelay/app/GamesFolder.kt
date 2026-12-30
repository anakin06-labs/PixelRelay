package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.concurrent.thread

/*
 * Games folder (PR-GAME-1.1, PR-SETUP-1.4): the page on which the player picks the one folder the games are in. It is the first part of
 * the fourth step of setup, and Settings and the card "Games not found" open the same page. What it lists and says is worked out here in
 * plain Kotlin; the Composable only draws that.
 */

/** The rows of the page, kept for as long as the app runs: come back to, it has them as they were (UX-GFOL-46). */
class FolderList(private val library: Library) {
    /** The full paths, in the order of the rows. Null until a search has ended. */
    var rows by mutableStateOf<List<String>?>(null)
        private set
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
        thread(name = "games-folders", isDaemon = true) { try { rows = library.foundFolders().map { it.invariantSeparatorsPath } } catch (error: Exception) { Diag.error("the look for games folders", error); if (rows == null) rows = emptyList() } finally { searching = false; turn++ } }
    }

    /** The player picks a row: that folder is the games folder from now on. */
    fun pick(path: String) { thread(name = "games-folder-picked", isDaemon = true) { library.useFolder(path); asks = false; said = true; turn++ } }

    /** The player picked a folder in the folder browser: it has its row, or the one that was meant has (PR-GAME-1.9). Not for the main thread. */
    fun browsed(path: String) {
        val meant = library.pick(path)
        rows = GamesFolderPage.with(rows.orEmpty(), meant.map { it.invariantSeparatorsPath }); asks = meant.size > 1; said = !asks; turn++
    }

    /** "Next": the only one there is, is the one. */
    fun yes(path: String) { library.useFolder(path); said = true }

    /** Tests only: as the app starts. */
    internal fun forgetForTest() { rows = null; said = false; asks = false }

    /** The page is left: opened again, it shows what is picked. */
    fun left() { asks = false }
}

object GamesFolderPage {
    const val HEADING = "GAMES FOLDER"
    const val LINE = "Pick the folder your games are in"
    const val SEARCHING = "Searching this handheld"
    const val NONE = "No games folder found"
    const val SELECT = "Select"
    const val BROWSE = "Browse"
    const val RESCAN = "Rescan"
    /** The page by itself, as Settings and the card open it. */
    const val ROUTE = "folders"

    /** One folder has one row, however its name is spelled (UX-GFOL-40). */
    private fun same(a: String, b: String) = File(a).invariantSeparatorsPath.trimEnd('/').equals(File(b).invariantSeparatorsPath.trimEnd('/'), ignoreCase = true)

    /** The rows with [more] among them, those on a card first. */
    fun with(rows: List<String>, more: List<String>): List<String> =
        (rows + more.filter { one -> rows.none { same(it, one) } }).sortedBy { if (TilePlace.icon(it) == PxIcon.Card) 0 else 1 }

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
        shown.none -> Mood.ALERT to "Where are your games?"
        shown.ticked == null -> Mood.HAPPY to "Which folder has your games?"
        shown.alone -> Mood.HAPPY to "Is this the right folder?"
        else -> Mood.HAPPY to "Got it."
    }

    /** The button across from Back, in setup alone. */
    fun main(shown: Shown): Main = if (shown.none) Main("Skip", true, next = false) else Main("Next", shown.ticked != null)

    /** Where the highlight goes as the page opens, and when what it shows changes. */
    enum class At { BROWSE, ROW, MAIN, BACK }
    fun highlight(shown: Shown, inSetup: Boolean): At = when {
        shown.none -> At.BROWSE
        shown.rows.isEmpty() -> At.BACK
        inSetup && shown.ticked != null -> At.MAIN
        else -> At.ROW
    }
}

/** [next] is null when the page was opened by itself: it has no counter then, and a press on a row is all there is to do (PR-SETUP-3.12). */
@Composable
internal fun GamesFolderPage(engine: Engine, step: Int?, back: () -> Unit, next: (() -> Unit)?, browse: () -> Unit) {
    val list = engine.library.folderList
    val picked = engine.library.flow.collectAsState().value.romsFolder
    LaunchedEffect(Unit) { if (list.rows == null) list.search() }
    val shown = GamesFolderPage.shown(list.rows, picked, list.searching, list.asks, list.said)
    // Opened by itself there is no "Next" to say yes with: the only one that was found is ticked, and is the games folder.
    val only = shown.rows.singleOrNull()?.takeIf { next == null && picked == null && shown.ticked != null && !shown.searching }
    LaunchedEffect(only) { if (only != null) engine.library.useFolder(only) }

    val to = GamesFolderPage.highlight(shown, next != null)
    val key = to.name + list.turn + shown.searching
    val first = remember { FocusRequester() }
    SetupPage(
        GamesFolderPage.disko(shown), Prop.BOOKS, GamesFolderPage.HEADING, GamesFolderPage.line(shown), step,
        { list.left(); back() }, if (next == null) null else GamesFolderPage.main(shown), key.takeIf { to == GamesFolderPage.At.MAIN },
        onMain = { shown.ticked?.let { list.yes(shown.rows[it]) }; next?.invoke() },
        busy = shown.searching,
        aside = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FootButton(GamesFolderPage.BROWSE, browse, enabled = !shown.searching, main = shown.none, focus = key.takeIf { to == GamesFolderPage.At.BROWSE }, compact = true, requester = first)
                FootButton(GamesFolderPage.RESCAN, { list.search() }, enabled = !shown.searching, main = false, compact = true)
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
