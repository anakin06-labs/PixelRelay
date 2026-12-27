package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.LibraryGame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A game's name as a person would say it: without the bracketed region and version, and with an article
 * a file name put at the back ("Legend of Zelda, The - The Minish Cap") moved to the front again.
 */
fun shortTitle(title: String): String = title.replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), "").trim().ifEmpty { title }
    .replace(Regex("^(.+?), (The|A|An)(?= - |$)")) { it.groupValues[2] + " " + it.groupValues[1] }

/** The route of a game's page as one emulator's (PR-SCREEN-5): from an emulator's page or its search, that emulator. */
fun gamePage(key: String, emulator: String?): String = if (emulator.isNullOrEmpty()) "game|$key" else "game|@$emulator|$key"

/** The emulator and the game of a route to a game's page. No emulator is named by a route made before pages were an emulator's. */
fun gameRoute(route: String): Pair<String?, String> = route.substringAfter('|').let { rest ->
    if (rest.startsWith("@") && '|' in rest) rest.substring(1).substringBefore('|') to rest.substringAfter('|') else null to rest
}

/** Whose page a game opens as from a place that is no emulator's (PR-SCREEN-5): the emulator of its save, else the one that plays its system. */
fun Library.pageOwner(entry: Entry): String = if (entry.status != null) saveOwner(entry) else owner(entry.system)

/** The same for a game with all its saves: the emulator it was last played in, else the one that plays its system. */
fun Library.pageOwner(game: Game): String = game.lastIn(this) ?: owner(game.system)

/** What is asked when a game was played on two devices (PR-SCREEN-4). */
const val CONTINUE_FROM = "Which save do you want to continue from?"

/** What is said of a game that another emulator on this device has saved as well: one line, which opens the game's page for that emulator. */
fun alsoSavedIn(emulator: String): String = "Also saved in " + Emulators.nameOf(emulator)

/**
 * Everything a game's details show, for one game in one emulator (PR-SCREEN-5): read once, the same way, for the game's
 * page and for the right side of an emulator's list view. Everything in it is that emulator's: the saves and save
 * states, the mark, when it was last played. What another emulator has of the same game is one line away ([also]).
 */
internal class GameView(
    val key: String, val emulator: String, val entry: Entry,
    /** The name as a person says it, and the name its files go by. */
    val name: String, val title: String, val system: String,
    val sign: Sign?, val lines: List<EmulatorPage.Detail>,
    val delete: Boolean, val download: Boolean,
    /** The other emulators on this device that have saved the game. */
    val also: List<String>,
    /** Its saves and save states in this emulator, the newest first. Null until they have been read. */
    val rows: List<HistoryRow>?,
    /** Whether the server could be asked for them. */
    val reached: Boolean,
    val saves: List<GameStatus>,
    /** Its files: one, or one for each disc. */
    val discs: List<LibraryGame>,
    /** The server lacks the game: it has no page (PR-GAME-3). */
    val missing: Boolean,
)

/** Which save of a game is being restored, and which was restored since its details were opened. */
internal class Restoring {
    var running by mutableStateOf<String?>(null)
    var done by mutableStateOf<String?>(null)
}

/**
 * Reads a game's details for one [emulator]. Opened with none named, the emulator of the newest save, else the one that
 * plays its system. Null while the game is not found among the games and saves. What is on this device and what the
 * server said last are shown at once; then the server is asked.
 */
@Composable
internal fun gameView(engine: Engine, key: String, emulator: String?): GameView? {
    val snapshot by engine.snapshot.collectAsState()
    val library by engine.library.flow.collectAsState()
    val all = rememberEntries(engine)
    // The details stay with the game they were opened for, whatever its file is called once it is fetched or deleted.
    val opened = remember(key) { arrayOfNulls<Entry>(1) }
    val entry = all.sameAs(key, opened[0])?.also { opened[0] = it }
    // Everything of the game: its file, or one for each disc, and each of its saves, in however many emulators.
    val parts = remember(all, key) { if (entry == null) emptyList() else all.filter { it.belongs == entry.belongs } }
    val discs = remember(parts) { parts.mapNotNull { it.game }.distinctBy { it.key }.sortedBy { it.title.lowercase() } }
    val saves = remember(parts) { parts.mapNotNull { it.status }.filter { it.state != GameState.EMPTY } }
    val allStates by engine.states.collectAsState()
    val states = remember(allStates, discs) { allStates.filter { state -> discs.any(state::of) } }
    val owner = remember(emulator, parts.isEmpty()) { emulator ?: engine.games(parts, null).firstOrNull()?.let { engine.library.pageOwner(it) } ?: entry?.let { engine.library.owner(it.system) }.orEmpty() }
    // The mark and when it was last played are that emulator's, as its saves are.
    val game = remember(parts, allStates, owner) { engine.games(parts, owner).firstOrNull() }
    val mine = remember(saves, owner) { saves.filter { engine.library.saveOwner(Entry(it.platform.orEmpty(), it.title, null, it)) == owner } }
    val mark = remember(game) { game?.takeIf { it.played }?.let(engine::markOf) }
    // Where this emulator's saves of the game lie on this device: the folder of its save, else the emulator's own (PR-SCREEN-3).
    val savesFolder by produceState<String?>(null, mine, owner) {
        value = withContext(Dispatchers.IO) { mine.firstNotNullOfOrNull { runCatching { engine.savePlace(it) }.getOrNull() } ?: runCatching { engine.given(owner) }.getOrNull() }
    }
    var reached by remember(key) { mutableStateOf(true) }
    val history by produceState<GameHistory?>(null, saves, states, discs.map { it.rom?.id }, snapshot.lastRunMillis, owner) {
        if (entry == null) return@produceState
        value = withContext(Dispatchers.IO) { runCatching { historyFor(engine, owner, saves, states, engine.historySeen[key]) }.getOrNull() }
        val ids = discs.mapNotNull { it.rom?.id } + saves.mapNotNull { engine.romIdOf(it) }
        if (ids.isEmpty() && saves.none { Engine.onCard(it.platform) }) return@produceState
        // Asked once the highlight has rested on the game: in the list view it passes over many.
        delay(250)
        val read = withContext(Dispatchers.IO) { engine.serverHistory(ids, saves) }
        reached = read != null
        if (read != null) {
            engine.historySeen[key] = read
            value = withContext(Dispatchers.IO) { runCatching { historyFor(engine, owner, saves, states, read) }.getOrNull() } ?: value
        }
    }
    // A restore that could not start because the game is running: its card goes when the game is closed, and when these details are left.
    val open = PageCards.gameOpen
    LaunchedEffect(open) {
        val status = open?.status ?: return@LaunchedEffect
        while (true) {
            delay(2_000)
            if (withContext(Dispatchers.IO) { runCatching { engine.restoreBlocked(status) }.getOrNull() } == null) { PageCards.gameOpen = null; break }
        }
    }
    DisposableEffect(key) { onDispose { PageCards.gameOpen = null } }
    if (entry == null) return null
    // While the emulator's sync is off the game carries no mark (PR-FIND-6).
    val off = LocalCardFacts.current.off.any { it.id == owner }
    val downloading = discs.any { disc -> library.transfer(disc.key)?.let { !it.done && (it.error == null || it.error == WAITING) } == true }
    val here = discs.filter { it.here }
    val several = discs.size > 1
    val title = if (several) entry.gameName else entry.title
    return GameView(
        key, owner, entry, shortTitle(title), title, entry.system,
        GamePage.sign(off, game?.played == true, mark, downloading),
        GamePage.details(
            entry.system, game?.takeIf { it.played }?.at?.let { savedLong(it) }.orEmpty(), (here.ifEmpty { discs }).sumOf { it.sizeBytes },
            (here.firstOrNull() ?: discs.firstOrNull())?.local?.path?.let { java.io.File(it).parentFile?.invariantSeparatorsPath }, here.size, discs.size, savesFolder,
        ),
        GamePage.delete(here.size), GamePage.download(discs.size, discs.count { it.canFetch }, downloading),
        history?.also.orEmpty(), history?.rows?.distinctBy(GamePage::rowId), reached, mine, discs,
        missing = discs.isNotEmpty() && discs.none { it.onServer },
    )
}

/**
 * Restores a save from a game's details (PR-SAFE-5). It does not ask first: the save it replaces is kept and can be
 * restored in turn. The row shows a bar, then "Restored". A restore that cannot start because the game is running, and
 * one that failed, are said in the bottom card, and the row shows "Restore" again.
 */
internal fun restoreNow(engine: Engine, scope: CoroutineScope, restoring: Restoring, view: GameView, row: HistoryRow) {
    val id = GamePage.rowId(row)
    restoring.running = id
    scope.background {
        val began = System.currentTimeMillis()
        val end = runCatching { engine.restoreEnd(row) }.getOrElse { RestoreEnd.Failed("The save could not be put back") }
        // Long enough to be seen: the work itself often takes under a second.
        Thread.sleep((1_200L - (System.currentTimeMillis() - began)).coerceIn(0, 1_200))
        val save = BottomCards.GameSave(view.title, row.name, row.status)
        when (end) {
            RestoreEnd.Done -> restoring.done = id
            RestoreEnd.GameOpen -> PageCards.gameOpen = save
            is RestoreEnd.Failed -> PageCards.failed(save.copy(why = end.why))
        }
        restoring.running = null
    }
}

/**
 * The game itself, as its details show it (PR-SCREEN-5): the cover, the name with the game's one mark, the lines
 * "Console", "Last played", "Game", "Discs" and "Saves", then "Delete" with "Download" to its right while discs are
 * missing, and one line "Also saved in" for each other emulator that has a save of it. [beside] puts the buttons under
 * the lines, beside the cover, as the list view has them. [gone] is told when "Delete" has taken the game from this device.
 */
@Composable
internal fun GameAbout(engine: Engine, view: GameView, cover: Dp, beside: Boolean, open: (String) -> Unit, gone: () -> Unit = {}) {
    val place = LocalPlace.current
    val buttons: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // "Delete" brings up the warning first; a "Delete" that is refused is said in the bottom card (PR-GAME-6).
            if (view.delete) PixelButton("Delete", {
                val here = view.discs.filter { it.here }
                val bytes = here.sumOf { it.sizeBytes }
                if (here.isNotEmpty()) Warnings.ask(Warning.delete(view.name, bytes)) {
                    engine.library.removeHere(here) { went, stayed ->
                        stayed.firstOrNull()?.let { (_, why) -> PageCards.refused(BottomCards.GameFile(here.first().key, view.title, view.system, bytes, why)) }
                        if (went > 0 && stayed.isEmpty()) gone()
                    }
                }
            }, Modifier.place(GamePage.DELETE), primary = false, compact = true)
            // The missing discs are downloaded one after another; the bottom card carries the bar and "Cancel" (PR-GAME-4).
            if (view.download) PixelButton("Download", {
                engine.library.download(view.discs.filter { it.canFetch })
                // "Download" is not shown while it runs: the highlight goes to "Delete", which keeps its place.
                place?.ask = GamePage.entry(view.delete, false, view.rows.orEmpty(), view.also)
            }, Modifier.place(GamePage.DOWNLOAD), compact = true)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GameCover(engine, view.entry, view.system, dimmed = false, modifier = Modifier.width(cover).aspectRatio(92f / 124f))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                    Text(view.name, color = Px.Ink, fontFamily = BodyFont, fontSize = 24.sp, lineHeight = 25.sp, modifier = Modifier.weight(1f))
                    if (view.sign != null) SignMark(view.sign, 24.dp)
                }
                DetailLines(view.lines)
                if (beside) buttons()
            }
        }
        if (!beside) buttons()
        for (other in view.also) AlsoLine(other) { open(gamePage(view.key, other)) }
    }
}

/** "Also saved in" with the other emulator's name and an arrow: one press opens the same game's page in that emulator. */
@Composable
private fun AlsoLine(emulator: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        Modifier.fillMaxWidth().place(GamePage.alsoId(emulator)).highlight(focused, ChipCorner)
            // A thin line parts it from what is above.
            .drawBehind { drawRect(Px.Rim, Offset.Zero, Size(size.width, Hairline.toPx())) }
            .semantics(mergeDescendants = true) { contentDescription = alsoSavedIn(emulator) }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick).padding(horizontal = 6.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildAnnotatedString { append("Also saved in "); withStyle(SpanStyle(color = Px.Ink)) { append(Emulators.nameOf(emulator)) } },
            color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f),
        )
        PixelIcon(PxIcon.Right, 16.dp, Px.Dim)
    }
}

/**
 * One save or save state of a game: an icon that tells the two apart; its time first, then "from" and the device; under
 * it the file's real name, what made it, and its size. Its right side holds one of four things and nothing else: "In
 * use", "Restore", a bar while it is being restored, or "Restored". The row is what the highlight stands on, and A or a
 * tap on a row that shows "Restore" restores it.
 */
@Composable
internal fun SaveRow(row: HistoryRow, right: GamePage.Right, modifier: Modifier = Modifier, press: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val time = GamePage.rowTime(row, ::savedLong)
    val file = GamePage.rowFile(row)
    Row(
        modifier.fillMaxWidth().place(GamePage.rowId(row)).highlight(focused, ChipCorner).pixelPanel(Px.Card, shadow = false, corner = ChipCorner)
            .semantics(mergeDescendants = true) { contentDescription = listOf(if (row.state) "Save state" else "Save", time, file, right.word).filter { it.isNotEmpty() }.joinToString(". ") }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = press).padding(horizontal = 11.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(if (row.state) PxIcon.State else PxIcon.Save, 22.dp, Px.Dim)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val at = savedLong(row.at)
            Text(
                buildAnnotatedString { withStyle(SpanStyle(color = Px.Ink)) { append(at) }; append(time.removePrefix(at)) },
                color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 19.sp,
            )
            Text(file, color = Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 16.sp)
        }
        when (right) {
            GamePage.Right.IN_USE, GamePage.Right.RESTORED -> Text(right.word, color = MarkLook.SYNCED.color(), fontFamily = BodyFont, fontSize = 19.sp, maxLines = 1, softWrap = false)
            // The work shows where the button was, so nothing on the row moves.
            GamePage.Right.BAR -> Box(Modifier.width(96.dp)) { WorkingBar() }
            GamePage.Right.RESTORE -> Box(Modifier.pixelPanel(Px.PanelHi, shadow = false, corner = ChipCorner).padding(horizontal = 12.dp, vertical = 7.dp)) {
                Text(right.word, color = Px.Ink, fontFamily = HeadFont, fontSize = 13.sp, maxLines = 1, softWrap = false)
            }
            GamePage.Right.NOTHING -> Unit
        }
    }
}

/**
 * A game's page, drawn (PR-SCREEN-5). It is one emulator's, the one it was opened from: the bar holds Disko and Back with
 * that emulator's logo and name, and nothing else. One layout for every game: the game on the left, its saves and save
 * states on the right, the newest first. Only the list scrolls, under the floating pieces and the bottom card. A choice,
 * a running download and every stop are shown by the bottom card, which the frame draws; no block stands above the list.
 */
@Composable
fun GameScreen(engine: Engine, key: String, emulator: String?, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val library by engine.library.flow.collectAsState()
    // The page finds what changed on the device and on the server as it opens (PR-SCREEN-2).
    var looked by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) { withContext(Dispatchers.IO) { runCatching { engine.library.upToDate() } }; looked = true }
    val view = gameView(engine, key, emulator)
    val owner = view?.emulator ?: emulator.orEmpty()
    val found = remember(owner) { Emulators.installed(context).firstOrNull { it.emulator.id == owner } }
    val restoring = remember(key) { Restoring() }
    val rows = view?.rows
    val ids = remember(rows) { rows.orEmpty().map(GamePage::rowId) }

    // The bottom card is kept to this game and its emulator while its page is shown.
    val about = view?.let { GamePage.scope(it.emulator, it.discs.firstOrNull()?.key ?: it.key, it.title, it.saves, rows.orEmpty(), it.discs) }
    LaunchedEffect(about) { PageCards.game = about }
    DisposableEffect(key) { onDispose { PageCards.game = null } }

    // A game that is missing on the server has no page, and neither has one that is nowhere to be found (PR-GAME-3).
    var deleted by remember(key) { mutableStateOf(false) }
    val leave = deleted || view?.missing == true || view == null && looked && !library.loading && library.read
    LaunchedEffect(leave) { if (leave) back() }

    // The highlight is always on something: the save in use as the page opens. Come back to, it stands where it stood.
    val place = LocalPlace.current
    val main = if (view == null || rows == null) null else GamePage.main(view.delete, view.download, rows, view.also)
    val left = view?.let { GamePage.left(it.delete, it.download, it.also) }
    var stood by remember { mutableStateOf(false) }
    LaunchedEffect(main, ids) {
        place?.first = main
        if (main == null) return@LaunchedEffect
        val cameBack = !stood && place?.owed != null
        val first = !stood
        stood = true
        val last = place?.last?.value
        // A row the highlight stood on that is no longer listed: the highlight is not left on nothing.
        if (first && !cameBack || last != null && last.startsWith("save:") && last !in ids) { place?.body = null; place?.ask = main }
    }
    val list = rememberLazyListState()
    // The save the highlight stood on last: where right from the left side goes back to.
    var lastRow by remember { mutableStateOf<String?>(null) }
    val on = place?.last?.value
    SideEffect { if (on != null && on.startsWith("save:")) lastRow = on }
    fun toRow() {
        val to = lastRow?.takeIf { it in ids } ?: ids.firstOrNull() ?: return
        scope.launch {
            if (list.layoutInfo.visibleItemsInfo.none { it.key == to }) list.scrollToItem(ids.indexOf(to).coerceAtLeast(0))
            place?.ask = to
        }
    }

    Box(Modifier.fillMaxSize()) {
        val foot = LocalFoot.current
        if (view != null && !leave) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // The left side stays where it is. On a nearly square screen the two sides keep their proportions, and their text wraps.
            Column(
                Modifier.weight(0.46f).padding(top = BarHeight + CardGap).pixelPanel(Px.Card)
                    .onPreviewKeyEvent { event ->
                        val right = when (event.key) { Key.DirectionRight -> true; Key.DirectionLeft -> false; else -> return@onPreviewKeyEvent false }
                        if (GamePage.sideways(place?.last?.value, right, view.delete, view.download) == GamePage.Sideways.INSIDE) false
                        else {
                            // Right leads to the saves. Nothing stands to the left: the highlight stays.
                            if (right && event.type == KeyEventType.KeyDown) toRow()
                            true
                        }
                    }
                    .focusGroup().padding(14.dp),
            ) { GameAbout(engine, view, cover = 132.dp, beside = false, open = open) { deleted = true } }
            Box(
                Modifier.weight(0.54f).fillMaxHeight()
                    .onPreviewKeyEvent { event ->
                        when (event.key) {
                            // Left leads to the game's side. Nothing stands to the right of the saves: the highlight stays.
                            Key.DirectionLeft -> { if (event.type == KeyEventType.KeyDown && left != null) place?.ask = left; true }
                            Key.DirectionRight -> true
                            else -> false
                        }
                    }
                    .focusGroup(),
            ) {
                if (rows != null && rows.isEmpty()) Text(GamePage.NO_SAVES, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, modifier = Modifier.align(Alignment.Center))
                // While the bottom card is up, the list has room at its foot for it.
                else UnderPieces(top = BarHeight + CardGap, bottom = foot) { padding ->
                    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(rows.orEmpty(), key = { GamePage.rowId(it) }) { row ->
                            val right = GamePage.right(row, restoring.running, restoring.done, ids.toSet(), view.reached)
                            SaveRow(row, right) { if (right == GamePage.Right.RESTORE) restoreNow(engine, scope, restoring, view, row) }
                        }
                    }
                }
            }
        }
        // No tabs, no Search, no View and no gear: Disko and Back only. The game's name is not in the bar.
        PageBar(shortTitle(found?.label ?: Emulators.nameOf(owner)), back, found?.icon)
    }
}

/** Work going on somewhere else, with no known end: a block that keeps crossing a track, one cell at a time. */
@Composable
fun WorkingBar(modifier: Modifier = Modifier.fillMaxWidth()) {
    val cells = 10
    var at by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(90); at = (at + 1) % (cells + 4) } }
    Row(modifier.height(10.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (cell in 0 until cells) {
            Box(Modifier.weight(1f).fillMaxHeight().background(if (cell in (at - 4) until at) Px.Accent else Px.PanelHi))
        }
    }
}
