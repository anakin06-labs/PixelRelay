package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
import kotlinx.coroutines.withContext

/**
 * A game's name as a person would say it: without the bracketed region and version, and with an article
 * a file name put at the back ("Legend of Zelda, The - The Minish Cap") moved to the front again.
 */
fun shortTitle(title: String): String = plainTitle(title) + SameName.of(title)

/** What tells versions of one game apart in one list, by a game's full name. Learned from the games each time they were read. */
internal object SameName {
    /** One game: its full names here and on the server, its console, and the folder it is in, or null for one that is not here. */
    data class One(val names: List<String>, val system: String, val folder: String?)
    @Volatile private var parts: Map<String, String> = emptyMap()

    /** What stands after the short name of this game: nothing, unless another one beside it has the same short name. */
    fun of(title: String): String = parts[title]?.let { " $it" }.orEmpty()

    /** Every short name that has such a part after it, as it is shown, by itself: the part is what a line has to keep in sight. */
    @Volatile private var ends: Map<String, String> = emptyMap()

    /** The end of a line that has to stay in sight where the line is too long: what tells this game from another of its name. Empty for any other line. */
    fun endOf(shown: String): String = ends[shown].orEmpty()

    /** The least of that end which no other game of its name has, for a line too narrow for all of it: "(Virtual Console)" of "(USA) (Virtual Console)". */
    fun leastOf(shown: String): String {
        val end = endOf(shown); if (end.isEmpty()) return ""
        val name = shown.removeSuffix(end); val others = ends.keys.filter { it != shown && it.removeSuffix(ends.getValue(it)) == name }.map { ends.getValue(it) }
        return Bracketed.findAll(end).map { it.value.trim() }.toList().lastOrNull { one -> others.none { one in it } }?.let { " $it" } ?: end
    }

    fun learn(games: List<One>) { val told = told(games); parts = told; ends = told.entries.associate { (title, part) -> plainTitle(title) + " " + part to " $part" } }

    /**
     * Games of one short name and one console in the same folder are told apart by what stands in brackets in their names and is not
     * the same in all of them, such as "(Virtual Console)". Those in other folders are told apart by the folder, and a name that is
     * the only one stays as it is.
     */
    fun told(games: List<One>): Map<String, String> = buildMap {
        for (same in games.filter { it.names.isNotEmpty() }.groupBy { Triple(plainTitle(it.names[0]), it.system, it.folder) }.values) {
            if (same.map { it.names[0] }.distinct().size < 2) continue
            val brackets = same.map { one -> Bracketed.findAll(one.names[0]).map { it.value.trim() }.toList() }
            val everywhere = brackets.reduce { one, other -> one.filter { it in other } }.toSet()
            same.forEachIndexed { at, one -> brackets[at].filter { it !in everywhere }.joinToString(" ").takeIf { it.isNotEmpty() }?.let { part -> one.names.forEach { put(it, part) } } }
        }
    }
}

private fun plainTitle(title: String): String = title.replace(Bracketed, "").trim().ifEmpty { title }
    .replace(ArticleLast) { it.groupValues[2] + " " + it.groupValues[1] }

private val Bracketed = Regex("\\s*[(\\[][^)\\]]*[)\\]]")
private val ArticleLast = Regex("^(.+?), (The|A|An)(?= - |$)")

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

/** What is said of a game that another emulator on this device has saved as well: one line, which opens the game's page for that emulator. */
fun alsoIn(others: List<String>): String = "Also in " + GamePage.alsoIn(others)

/**
 * Everything a game's details show, for one game in one emulator (PR-SCREEN-5): read once, the same way, for the game's
 * page and for the right side of an emulator's list view. Everything in it is that emulator's: the saves and save
 * states, the mark, when it was last played. What another emulator has of the same game is one line away ([also]).
 */
internal class GameView(
    val key: String, val emulator: String, val entry: Entry,
    /** The name as a person says it, and the name its files go by. */
    val name: String, val title: String, val system: String,
    val sign: Sign?, /** When the save in use was made, or nothing. */ val at: String, /** The console, the size and the discs. */ val about: String, /** Where the game, its saves and its save states lie. */ val ways: List<GamePage.Way>,
    val delete: Boolean, val download: Boolean,
    /** The other emulators on this device that have saved the game, the one its line leads to first. */
    val also: List<String>,
    /** Its saves and save states in this emulator, the newest first. Null until they have been read. */
    val rows: List<HistoryRow>?,
    /** Whether the server could be asked for them. */
    /** What the server said when it was asked for this game's saves. */
    val standing: LookEnd,
    /** Its saves are still being asked for: that there are none is not known yet. */
    val asking: Boolean,
    val saves: List<GameStatus>,
    /** Its files: one, or one for each disc. */
    val discs: List<LibraryGame>,
    /** The server lacks the game: it has no page (PR-GAME-3). */
    val missing: Boolean,
    /** Its saves in this emulator cannot be synced, and there is none that is (PR-FIND-8). */
    val unsupported: Boolean = false,
    /** What settles it that its save is not synced, where one thing does: said in the place of its time. */
    val why: String = "",
    /** When it was last played in this emulator, or nothing: the same time as on Home and in the list. An earlier save put back does not change it. */
    val played: String,
) {
    /** What stands beside the mark: its words, and the time of the save in use. The time alone while the emulator's sync is off. */
    fun said(): String = listOf(sign?.word.orEmpty(), why.ifEmpty { at }).filter { it.isNotEmpty() }.joinToString(" · ")
    /** The same beside the list, where the game's row has the mark in view: a tick is not said twice, only what is not as it should be. */
    fun saidBeside(): String = if (sign == null || sign == Sign.SYNCED) (if (played.isEmpty()) "" else "Last played · $played") else said()
    /** What stands there where the line has no room for all of it: the words alone, whole. The details carry no mark, so the words are what says how the save stands; the time is on the game's row and on its save. */
    fun shortBeside(): String = if (sign == null || sign == Sign.SYNCED) saidBeside() else said().substringBefore(" · ")
}

/** Which save of a game is being restored, and which was restored since its details were opened. */
internal class Restoring {
    var running by mutableStateOf<String?>(null)
    var done by mutableStateOf<String?>(null)
    /** The save that was in use as it began. */
    var was: String? = null
    /** The highlight still has to be brought to the save that was restored. */
    var follow = false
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
    val limited by produceState(false, parts, allStates, owner) { value = withContext(Dispatchers.IO) { runCatching { engine.games(parts, owner, limits = true).firstOrNull()?.unsupported }.getOrNull() == true } }
    // The mark and when it was last played are that emulator's, as its saves are.
    val game = remember(parts, allStates, owner) { engine.games(parts, owner).firstOrNull() }
    val mine = remember(saves, owner) { saves.filter { engine.library.saveOwner(Entry(it.platform.orEmpty(), it.title, null, it)) == owner } }
    // Asked anew each time the page is drawn: how a save stands changes with the time it is shown for, while the game stays as it is (PR-SYNC-5.4).
    val mark = game?.takeIf { it.played }?.let(engine::signOf)
    // Where this emulator's saves of the game lie on this device: the folder of its save, else the emulator's own (PR-SCREEN-3).
    val savesFolder by produceState<String?>(null, mine, owner) {
        value = if (engine.unplaced(owner)) null else withContext(Dispatchers.IO) { mine.firstNotNullOfOrNull { runCatching { engine.savePlace(it) }.getOrNull() } ?: runCatching { engine.given(owner) }.getOrNull() }
    }
    // And where its save states lie, for a game that has some in this emulator.
    val statesFolder by produceState<String?>(null, states, owner) {
        value = if (engine.unplaced(owner)) null else withContext(Dispatchers.IO) { states.filter { it.path != null && stateOwner(it) == owner }.maxByOrNull { it.atMillis }?.let { runCatching { engine.statePlace(it) }.getOrNull() } }
    }
    var asked by remember(key) { mutableStateOf(LookEnd.FINE) }
    var asking by remember(key) { mutableStateOf(true) }
    val history by produceState<GameHistory?>(null, saves, states, discs.map { it.rom?.id }, snapshot.lastRunMillis, owner) {
        if (entry == null) return@produceState
        value = withContext(Dispatchers.IO) { runCatching { historyFor(engine, owner, saves, states, engine.historySeen[key]) }.getOrNull() }
        val ids = discs.mapNotNull { it.rom?.id } + saves.mapNotNull { engine.romIdOf(it) }
        if (ids.isEmpty() && saves.none { Engine.onCard(it.platform) }) { asking = false; return@produceState }
        // Asked once the highlight has rested on the game: in the list view it passes over many.
        delay(250)
        val answer = withContext(Dispatchers.IO) { engine.askHistory(ids, saves) }; val read = answer.getOrNull()
        asked = answer.exceptionOrNull()?.let(LookEnd::of) ?: LookEnd.FINE
        if (read != null) {
            engine.historySeen[key] = read
            value = withContext(Dispatchers.IO) { runCatching { historyFor(engine, owner, saves, states, read) }.getOrNull() } ?: value
        }
        asking = false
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
    // A save of it on the server is one that can be put in place: what is there comes first.
    val unsupported = limited && game?.played != true && history?.rows.isNullOrEmpty()
    return GameView(
        key, owner, entry, shortTitle(title), title, entry.system,
        if (unsupported && !downloading) Sign.UNSUPPORTED else GamePage.sign(off, game?.played == true, mark, downloading, LocalCardFacts.current.unread(owner), unsaid = asking || asked != LookEnd.FINE || !history?.rows.isNullOrEmpty()), game?.takeIf { it.played }?.let { savedLong(GamePage.timeOf(history?.rows.orEmpty(), entry.status?.let(engine::usedAt), it.at)) }.orEmpty(),
        GamePage.about(entry.system, (here.ifEmpty { discs }).sumOf { it.sizeBytes }, here.size, discs.size),
        GamePage.ways((here.firstOrNull() ?: discs.firstOrNull())?.local?.path?.let { java.io.File(it).parentFile?.invariantSeparatorsPath }, savesFolder.takeIf { !unsupported }, statesFolder.takeIf { !unsupported }),
        GamePage.delete(here.size), GamePage.download(discs.size, discs.count { it.canFetch }, downloading),
        GamePage.others(owner, history?.also.orEmpty()), history?.rows?.distinctBy(GamePage::rowId), asked, asking, mine, discs,
        missing = discs.isNotEmpty() && discs.none { it.onServer }, unsupported = unsupported, why = if (mark == Sign.AWAY && !off && game?.let(engine::standOf)?.because == io.github.anakin06labs.pixelrelay.core.Because.UNSEEN) DiskoBubbles.SAVE_ONCE else "", played = game?.takeIf { it.played }?.at?.let { savedLong(it) }.orEmpty(),
    )
}

/**
 * Restores a save from a game's details (PR-SAFE-5). It does not ask first: the save it replaces is kept and can be
 * restored in turn. The row shows a bar, then "Restored". A restore that cannot start because the game is running, and
 * one that failed, are said in the bottom card, and the row shows "Restore" again.
 */
internal fun restoreNow(engine: Engine, scope: CoroutineScope, restoring: Restoring, view: GameView, row: HistoryRow) {
    val id = GamePage.rowId(row)
    restoring.running = id; restoring.was = view.rows.orEmpty().firstOrNull { it.current }?.let(GamePage::rowId)
    scope.background {
        val began = System.currentTimeMillis()
        val end = runCatching { engine.restoreEnd(row) }.getOrElse { RestoreEnd.Failed(NotRestored.other("")) }
        // Long enough to be seen: the work itself often takes under a second.
        Thread.sleep((1_200L - (System.currentTimeMillis() - began)).coerceIn(0, 1_200))
        val save = BottomCards.GameSave(view.title, row.status?.let(engine::saveFileOf).orEmpty(), row.status)
        when (end) {
            RestoreEnd.Done -> { restoring.follow = true; restoring.done = id }
            RestoreEnd.GameOpen -> PageCards.gameOpen = save
            is RestoreEnd.Failed -> PageCards.failed(save.copy(why = end.why))
        }
        restoring.running = null
    }
}

/** A mark with its words beside it, under a game's name. Without a mark the words stand alone. */
@Composable
internal fun SaidLine(sign: Sign?, said: String) {
    // Read out once, whole, also where only the mark and the time have room.
    Row(Modifier.padding(top = 2.dp).height(18.dp).semantics(mergeDescendants = true) { }, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (sign != null) SignMark(sign, 16.dp, spoken = null)
        // Where the line has no room for both, the mark says the state by itself and the time stands whole.
        FitWords(said, if (sign == null) said else said.substringAfter(" · "), Look.Small, Modifier.weight(1f))
    }
}

/** Asks before a game is deleted from this device, and does it (PR-GAME-6). A "Delete" that is refused is said in the bottom card. */
private fun askDelete(engine: Engine, view: GameView, gone: () -> Unit) {
    val here = view.discs.filter { it.here }
    val bytes = here.sumOf { it.sizeBytes }
    if (here.isNotEmpty()) Warnings.ask(Warning.delete(view.name, bytes)) {
        engine.library.removeHere(here) { went, stayed ->
            stayed.firstOrNull()?.let { (_, why) -> PageCards.refused(BottomCards.GameFile(here.first().key, view.title, view.system, bytes, why)) }
            if (went > 0 && stayed.isEmpty()) gone()
        }
    }
}

/**
 * What can be pressed in a game's details (PR-SCREEN-5): "Delete"; "Download" while discs are missing; and "Also in" with
 * the other emulator's name. In the list view ([small]) "Delete" is always first, at one small size, and "Also in" at the far side; on the
 * game's page "Download" stands to the left of "Delete", which keeps its place.
 */
@Composable
internal fun androidx.compose.foundation.layout.RowScope.GameButtons(engine: Engine, view: GameView, small: Boolean, open: (String) -> Unit, gone: () -> Unit = {}) {
    val place = LocalPlace.current
    val delete: @Composable () -> Unit = { if (view.delete) PixelButton("Delete", { askDelete(engine, view, gone) }, Modifier.place(GamePage.DELETE), primary = false, compact = true, small = small) }
    // The missing discs are downloaded one after another; the bottom card carries the bar and "Cancel" (PR-GAME-4).
    val download: @Composable () -> Unit = {
        if (view.download) PixelButton("Download", {
            engine.library.download(view.discs.filter { it.canFetch })
            // "Download" is not shown while it runs: the highlight goes to "Delete", which keeps its place.
            place?.ask = GamePage.entry(view.delete, false, view.rows.orEmpty(), view.also)
        }, Modifier.place(GamePage.DOWNLOAD), compact = true, small = small)
    }
    if (small) { delete(); download(); androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)); if (view.also.isNotEmpty()) AlsoButton(view.also) { AlsoIn.go(view.also[0], AlsoIn.Which(view.key, view.discs.firstNotNullOfOrNull { it.rom?.id }, view.discs.firstNotNullOfOrNull { it.local?.path }), open) } }
    else { download(); delete() }
}

/** "Also in" with the other emulator's name, or how many there are, and an arrow: one press opens the same game's page in the first of [others]. */
@Composable
internal fun AlsoButton(others: List<String>, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        modifier.place(GamePage.alsoId(others[0])).height(Look.SmallButton).highlight(focused, ChipCorner)
            .semantics(mergeDescendants = true) { contentDescription = alsoIn(others) }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick).padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildAnnotatedString { append("Also in "); withStyle(SpanStyle(color = Px.Ink, fontWeight = FontWeight.SemiBold)) { append(GamePage.alsoIn(others)) } },
            color = Px.Dim, fontFamily = AppFont, fontSize = Look.Small, lineHeight = 15.sp, maxLines = 1, softWrap = false,
        )
        PixelIcon(PxIcon.Right, 11.dp, Px.Dim)
    }
}

/**
 * A game's saves and save states, the newest first: the one part of its details that scrolls. For another game it begins at
 * its top.
 */
/** How long the save in use is followed after a pick. */
private const val FOLLOWED_MILLIS = 6_000L

@Composable
internal fun SavesList(engine: Engine, scope: CoroutineScope, restoring: Restoring, view: GameView, rows: List<HistoryRow>, foot: Dp, small: Boolean, modifier: Modifier = Modifier) {
    val list = androidx.compose.runtime.key(view.key) { rememberLazyListState() }
    val ids = remember(rows) { rows.map(GamePage::rowId).toSet() }
    // One of two saves was just picked on the bottom card: the row of the one in use is brought into view, with the highlight
    // on it, wherever the list was scrolled to. It may change its place as the server answers, and is followed for that long.
    val now by androidx.compose.runtime.rememberUpdatedState(rows); val place = LocalPlace.current; val picks = PageCards.picks; val first = remember(view.key) { picks }
    LaunchedEffect(view.key, picks) {
        if (picks == first) return@LaunchedEffect
        var asked: String? = null
        kotlinx.coroutines.withTimeoutOrNull(FOLLOWED_MILLIS) {
            androidx.compose.runtime.snapshotFlow { now.indexOfFirst { it.current } to now.size }.collect { (at, _) ->
                if (at < 0 || asked != null && place?.last?.value != asked) return@collect
                val room = list.layoutInfo; val there = room.visibleItemsInfo.firstOrNull { it.index == at }
                if (there == null || there.offset < 0 || there.offset + there.size > room.viewportEndOffset - room.afterContentPadding) list.scrollToItem(at)
                GamePage.rowId(now[at]).let { asked = it; place?.ask = it }
            }
        }
    }
    // One was just restored: the highlight stays on it, and it is brought whole into view. In use it may be known by another name, and stand elsewhere.
    LaunchedEffect(view.key, restoring.done) {
        val done = restoring.done?.takeIf { restoring.follow } ?: return@LaunchedEffect; var asked: String = done; var brought = false
        kotlinx.coroutines.withTimeoutOrNull(FOLLOWED_MILLIS) {
            androidx.compose.runtime.snapshotFlow { now.map { GamePage.rowId(it) to it.current } }.collect { all ->
                val at = all.indexOfFirst { it.first == done }.takeIf { it >= 0 } ?: all.indexOfFirst { it.second && it.first != restoring.was }
                // Moved on by the player: left alone. Off the saves altogether it was not left by them: its row went as the list was drawn anew.
                val stands = place?.last?.value
                if (at < 0 || stands != asked && stands != null && (brought || stands.startsWith("save:")) && all.any { it.first == asked }) return@collect
                val room = list.layoutInfo; val there = room.visibleItemsInfo.firstOrNull { it.index == at }
                if (there == null || there.offset < 0 || there.offset + there.size > room.viewportEndOffset - room.afterContentPadding) list.scrollToItem(at)
                all[at].first.let { asked = it; brought = true; place?.ask = it }
            }
        }
        restoring.follow = false
    }
    Box(modifier.fillMaxWidth().padding(top = 2.dp)) {
        UnderPieces(top = CardGap - 2.dp, bottom = foot) { padding ->
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(Look.RowGap)) {
                items(rows, key = { GamePage.rowId(it) }) { row ->
                    val right = GamePage.right(row, restoring.running, restoring.done, ids, view.standing == LookEnd.FINE)
                    SaveRow(row, right, small) { if (right == GamePage.Right.RESTORE) restoreNow(engine, scope, restoring, view, row) }
                }
            }
        }
    }
}

private val RestoreWidth = 76.dp

/**
 * A finger presses this only where it goes down and up on the last [width] of it, over its whole height. Nothing is taken on the way, so that a
 * list scrolls from anywhere on it: only the lifting is, and a press that is not lifted is none. Buttons and keys are as ever.
 */
private fun Modifier.touchAtEnd(width: Dp): Modifier = pointerInput(width) {
    awaitEachGesture {
        val from = size.width - width.toPx()
        var change = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); val began = change.position.x >= from
        while (change.pressed) change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == change.id } ?: return@awaitEachGesture
        if (!began || change.position.x < from) change.consume()
    }
}

/**
 * One save or save state of a game: an icon that tells the two apart; what it is and when; under it the device it came
 * from and its size; and last the file's real name with what made it. Its right side holds one of four things and nothing else: "In
 * use", "Restore", a bar while it is being restored, or "Restored". The row is what the highlight stands on, and A or a
 * tap on "Restore" restores it: a finger that touches the row anywhere else, as while scrolling, does nothing. In an emulator's list view ([small]) the file's name is left to the page.
 */
@Composable
internal fun SaveRow(row: HistoryRow, right: GamePage.Right, small: Boolean = false, press: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val time = GamePage.rowTime(row, ::savedLong)
    val file = GamePage.rowFile(row)
    Row(
        Modifier.fillMaxWidth().height(if (small) Look.RowHeight else Look.SaveHeight).place(GamePage.rowId(row)).highlight(focused, Look.RowCorner).pixelPanel(Px.Card, shadow = false, corner = Look.RowCorner)
            .semantics(mergeDescendants = true) { contentDescription = listOf(time, GamePage.rowFrom(row), file, right.word).filter { it.isNotEmpty() }.joinToString(". ") }
            .touchAtEnd(RestoreWidth + 25.dp).clickable(interactionSource = source, indication = null, role = Role.Button, onClick = press).padding(horizontal = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(if (row.state) PxIcon.State else PxIcon.Save, 18.dp, Px.Dim)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            val kind = SaveWords.kind(row.state)
            Text(
                buildAnnotatedString { withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(kind) }; append(time.removePrefix(kind)) },
                color = Px.Ink, fontFamily = AppFont, fontSize = Look.Line, lineHeight = 17.sp, maxLines = 1, softWrap = false,
            )
            OneLine(GamePage.rowFrom(row), focused, size = Look.Small, color = Px.Quiet, bold = false, keeps = SaveWords.end(size(row.sizeBytes)))
            if (!small) OneLine(file, focused, size = Look.Small, color = Px.Quiet, bold = false)
        }
        when (right) {
            GamePage.Right.IN_USE, GamePage.Right.RESTORED -> Text(right.word, color = MarkLook.SYNCED.color(), fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = Look.Line, maxLines = 1, softWrap = false)
            // The work shows where the button was, so nothing on the row moves.
            GamePage.Right.BAR -> Box(Modifier.width(RestoreWidth)) { WorkingBar() }
            GamePage.Right.RESTORE -> Box(Modifier.width(RestoreWidth).height(30.dp).pixelPanel(Px.Card, border = Px.Border, shadow = false, corner = ChipCorner), contentAlignment = Alignment.Center) {
                Text(right.word, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = Look.Body, maxLines = 1, softWrap = false)
            }
            GamePage.Right.NOTHING -> Unit
        }
    }
}

/**
 * A game's page, drawn (PR-SCREEN-5). It is one emulator's: the bar holds Disko, Back, and that emulator's icon and name, on Back
 * where it leads to the emulator and else at the right, and nothing else. One layout for every game, top down: the game with its details, which
 * stays, and under it its saves and save states, which scroll. A choice, a running download and every stop are shown by the
 * bottom card, which the frame draws.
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
    val shownNow = LocalShown.current
    val about = view?.let { GamePage.scope(it.emulator, it.discs.firstOrNull()?.key ?: it.key, it.title, it.saves, rows.orEmpty(), it.discs) }
    val mine = remember(key) { arrayOfNulls<BottomCards.OneGame>(1) }
    LaunchedEffect(about, shownNow) { if (shownNow) { mine[0] = about; PageCards.game = about } }
    DisposableEffect(key) { onDispose { if (PageCards.game === mine[0]) PageCards.game = null } }

    // A game that is missing on the server has no page, and neither has one that is nowhere to be found (PR-GAME-3).
    var deleted by remember(key) { mutableStateOf(false) }
    val leave = deleted || view?.missing == true || view == null && looked && !library.loading && library.read
    LaunchedEffect(leave) { if (leave) back() }

    // The highlight is always on something: the save in use as the page opens. Come back to, it stands where it stood.
    val place = LocalPlace.current
    val main = if (view == null || rows == null) null else GamePage.main(view.delete, view.download, rows, view.also)
    var stood by remember { mutableStateOf(false) }
    LaunchedEffect(main, ids) {
        place?.first = main
        if (main == null) return@LaunchedEffect
        val cameBack = !stood && place?.owed != null
        val first = !stood
        stood = true
        val last = place?.last?.value
        // A row the highlight stood on that is no longer listed: the highlight is not left on nothing.
        if (first && !cameBack || last != null && last.startsWith("save:") && last !in ids) { place?.ask = main }
    }

    Box(Modifier.fillMaxSize()) {
        val foot = LocalFoot.current
        if (view != null && !leave) Column(Modifier.fillMaxSize().padding(top = ContentTop, start = 2.dp, end = 2.dp)) {
            GameTop(engine, view, open) { deleted = true }
            if (rows.isNullOrEmpty()) Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = foot), contentAlignment = Alignment.Center) { NoSaves(view, view.standing == LookEnd.REFUSED && !engine.refused) }
            // While the bottom card is up, the list has room at its foot for it.
            else SavesList(engine, scope, restoring, view, rows.orEmpty(), foot, small = false, Modifier.weight(1f))
        }
        // No tabs, no Search, no View and no gear: Disko and Back only. The game's name is not in the bar.
        // Opened from anywhere but its emulator, Back is the arrow alone, and whose saves these are stands at the right.
        val name = shortTitle(found?.label ?: Emulators.nameOf(owner)); val toIt = backToEmulator(owner)
        PageBar(name.takeIf { toIt }, back, found?.icon.takeIf { toIt }, emulator = toIt, right = { if (!toIt && owner.isNotEmpty()) BarPiece { Whose(name, found?.icon) } })
    }
}

/** The game at the top of its page: its cover, its name, its mark with the time of its last save, and its lines; at the right "Also in" and, below it, "Delete". */
@Composable
private fun GameTop(engine: Engine, view: GameView, open: (String) -> Unit, gone: () -> Unit) {
    var inside by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(156.dp).onFocusChanged { inside = it.hasFocus }.pixelPanel(Px.Card, corner = Look.Card).padding(13.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        GameFace(engine, view.entry, view.system, 96.dp, 128.dp)
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Column {
                // What is too long for its line goes by while the highlight is on this card, and is still otherwise.
                OneLine(view.name, inside, Modifier.fillMaxWidth(), Look.Title)
                SaidLine(view.sign, view.said())
                Words(view.about, Look.Small, color = Px.Dim, lines = 1)
                Box(Modifier.padding(top = 6.dp, end = if (view.download) 190.dp else 100.dp)) { Ways(view.ways, Look.Body, 17.dp, 44.dp) }
            }
            // Beside the line with the mark, where there is room for it.
            Column(Modifier.align(Alignment.TopEnd).padding(top = 20.dp), horizontalAlignment = Alignment.End) {
                if (view.also.isNotEmpty()) AlsoButton(view.also) { open(gamePage(view.key, view.also[0])) }
            }
            Row(Modifier.align(Alignment.BottomEnd), horizontalArrangement = Arrangement.spacedBy(8.dp)) { GameButtons(engine, view, small = false, open = open, gone = gone) }
        }
    }
}

/**
 * The one sign of a page that is still reading (PR-SCREEN-2): what is read, and a bar that moves. It comes up only after a
 * moment, so that a page read quickly does not flicker, and it stands where the line would stand that nothing is there.
 */
@Composable
internal fun Reading(what: String, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(SOON); shown = true }
    if (shown) Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Words(what, Look.Body, color = Px.Dim)
        WorkingBar(Modifier.width(110.dp))
    }
}

/**
 * Where a game, its saves and its save states lie, one under the other (PR-SCREEN-3): the word, the icon of the storage, and every
 * folder on it, with a quiet chevron between two, each line [line] high. A way too long for its line goes on below, and no
 * folder's name is cut, but for one longer than a whole line. The words stand in a column [labels] wide.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun Ways(ways: List<GamePage.Way>, size: androidx.compose.ui.unit.TextUnit, line: Dp, labels: Dp, /** Beside the list: the game on one line, its saves and its save states on two at most. */ tight: Boolean = false) {
    Column {
        for (way in ways) Row(Modifier.semantics(mergeDescendants = true) { contentDescription = way.spoken() }) {
            Box(Modifier.width(labels).height(line), contentAlignment = Alignment.CenterStart) { LineWords(way.label, Px.Dim, size) }
            if (way.storage != null) Box(Modifier.padding(end = 4.dp).height(line), contentAlignment = Alignment.Center) { PixelIcon(way.storage, 11.5.dp, Px.Dim) }
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val steps = if (tight) GamePage.short(way.steps, if (way.label == "Game") 23 else 44) else way.steps
                steps.forEachIndexed { at, step ->
                    // The chevron stays with the folder before it.
                    Row(Modifier.height(line), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        // A folder whose name alone is longer than the line fades at its end.
                        LineWords(step, Px.Ink, size, Modifier.weight(1f, fill = false))
                        if (at < steps.lastIndex) PixelIcon(PxIcon.Right, 7.dp, Px.Quiet)
                    }
                }
            }
        }
    }
}

/**
 * Words on a line of a set height, in its middle. The line is lower than the font asks for: the words keep their own height
 * and reach a hair beyond it, so that no letter loses its tail.
 */
@Composable
internal fun LineWords(text: String, color: androidx.compose.ui.graphics.Color, size: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier) {
    var cut by remember(text) { mutableStateOf(false) }
    Text(
        text, modifier.wrapContentHeight(Alignment.CenterVertically, unbounded = true).then(if (cut) Modifier.fadeAtEnd() else Modifier), color = color, fontFamily = AppFont, fontSize = size,
        lineHeight = size * 1.25f, maxLines = 1, softWrap = false, onTextLayout = { cut = it.didOverflowWidth },
    )
}

/** The place of a game's saves while none are listed: still reading, the server away, or none there. */
@Composable
internal fun NoSaves(view: GameView, /** The server took this device again after it refused it, and is being asked. */ checking: Boolean = false) {
    val line = if (view.unsupported) GamePage.STAY else GamePage.none(view.rows != null && !view.asking, view.standing, checking)
    if (line == null) Reading("Reading the saves") else Words(line, Look.Body, color = Px.Dim)
}

/** Work going on somewhere else, with no known end: a block that keeps crossing a track, one cell at a time. */
@Composable
fun WorkingBar(modifier: Modifier = Modifier.fillMaxWidth()) {
    var at by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { while (true) { delay(33); at = (at + 0.022f) % 1f } }
    val track = Px.PanelHi; val lit = Px.Accent
    androidx.compose.foundation.Canvas(modifier.height(4.5.dp)) {
        val round = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = round)
        // It comes in at the left and goes out at the right, as long as it is not known how much is left.
        val long = size.width * 0.35f; val from = at * (size.width + long) - long
        val left = from.coerceAtLeast(0f); val right = (from + long).coerceAtMost(size.width)
        if (right > left) drawRoundRect(lit, androidx.compose.ui.geometry.Offset(left, 0f), androidx.compose.ui.geometry.Size(right - left, size.height), round)
    }
}
