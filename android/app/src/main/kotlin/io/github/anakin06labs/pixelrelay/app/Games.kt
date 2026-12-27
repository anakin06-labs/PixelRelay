package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.background
import androidx.compose.runtime.remember
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.Systems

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

/**
 * One game in one emulator: the unit of the app (PR-SCREEN-5). The page is opened for an [emulator], and everything on it is that
 * emulator's: the icon, the saves and save states, their counts, the save in use and the decision. What another emulator has of
 * the same game is on that emulator's page, one line away. On the left the game itself: its picture, how it stands, when it was last
 * saved, how many saves and save states it has, and what can be done with its file. On the right, one history of
 * every save and save state, with a decision above it when there is one to make.
 */
@Composable
fun GameScreen(engine: Engine, key: String, emulator: String?, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val snapshot by engine.snapshot.collectAsState()
    val library by engine.library.flow.collectAsState()
    val all = remember(snapshot.statuses, library.games) { engine.library.entries(library.games, snapshot.statuses) }
    // The page stays with the game it was opened for, whatever its file is called once it is fetched or removed.
    val opened = remember(key) { arrayOfNulls<Entry>(1) }
    val entry = all.sameAs(key, opened[0])?.also { opened[0] = it }
    // Everything of the game: its file, or one for each disc, and each of its saves, in however many emulators.
    val parts = remember(all, key) { if (entry == null) emptyList() else all.filter { it.belongs == entry.belongs } }
    val discs = remember(parts) { parts.mapNotNull { it.game }.distinctBy { it.key }.sortedBy { it.title.lowercase() } }
    val saves = remember(parts) { parts.mapNotNull { it.status }.filter { it.state != GameState.EMPTY } }
    val allStates by engine.states.collectAsState()
    val states = remember(allStates, discs) {
        allStates.filter { state -> discs.any(state::of) }
    }
    // Whose page it is: the emulator it was opened for. Opened with none named, the emulator of the newest save, else the one that plays its system.
    val owner = remember(emulator, parts.isEmpty()) { emulator ?: engine.games(parts, null).firstOrNull()?.let { engine.library.pageOwner(it) } ?: entry?.let { engine.library.owner(it.system) }.orEmpty() }
    // The decision, the mark and when it was last played are that emulator's, as its saves are.
    val asking = saves.filter { it.needsUser && engine.library.saveOwner(Entry(it.platform.orEmpty(), it.title, null, it)) == owner }
    val game = remember(parts, allStates, owner) { engine.games(parts, owner).firstOrNull() }
    val mark = game?.takeIf { it.played }?.let(engine::markOf)
    // Where this emulator's save of the game and the game's file are on this device (PR-SCREEN-3).
    val places: List<Pair<String, String>> = remember(saves, parts, owner) {
        listOfNotNull(
            saves.filter { engine.library.saveOwner(Entry(it.platform.orEmpty(), it.title, null, it)) == owner }.firstNotNullOfOrNull { runCatching { engine.savePlace(it) }.getOrNull() }?.let { "Save" to it },
            parts.firstNotNullOfOrNull { part -> part.game?.local?.path }?.let { path: String -> "Game" to path.replace('\\', '/').substringBeforeLast('/') },
        )
    }
    val icon = remember(owner) { Emulators.installed(context).firstOrNull { it.emulator.id == owner }?.icon }

    // The page says what is so now (PR-SCREEN-2): files and the server's games are read again as it opens, unless that was just done.
    var looked by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) { withContext(Dispatchers.IO) { runCatching { engine.library.upToDate() } }; looked = true }

    // What is on this device and what the server said last are shown at once; then the server is asked.
    var reached by remember(key) { mutableStateOf(true) }
    val history by produceState<GameHistory?>(null, saves, states, discs.map { it.rom?.id }, snapshot.lastRunMillis, owner) {
        val seen = engine.historySeen[key]
        value = withContext(Dispatchers.IO) { historyFor(engine, owner, saves, states, seen) }
        val ids = discs.mapNotNull { it.rom?.id } + saves.mapNotNull { engine.romIdOf(it) }
        if (ids.isEmpty() && saves.none { Engine.onCard(it.platform) }) return@produceState
        val read = withContext(Dispatchers.IO) { engine.serverHistory(ids, saves) }
        reached = read != null
        if (read != null) {
            engine.historySeen[key] = read
            value = withContext(Dispatchers.IO) { historyFor(engine, owner, saves, states, read) }
        }
    }
    val rows = history?.rows
    val also = history?.also.orEmpty()
    val openIn: (String) -> Unit = { other -> open(gamePage(key, other)) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(CardGap)) {
        PageBar(
            shortTitle((if (discs.size > 1) entry?.gameName else entry?.title).orEmpty()), back, icon,
            // Whose page it is, by the emulator's icon and its name beside the game's.
            note = if (entry == null || owner.isEmpty() || owner == Library.OTHER) "" else Emulators.nameOf(owner),
            mood = if (asking.isEmpty()) LocalDisko.current.mood else Mood.ALERT,
        )
        if (entry == null) { Empty(if (library.loading || !looked) "LOADING" else "GAME NOT FOUND"); return@Column }
        val about: @Composable (Modifier, androidx.compose.ui.unit.Dp) -> Unit = { modifier, picture ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(picture).graphicsLayer { alpha = if (mark == Engine.Mark.OFF) 0.4f else 1f }) { Cover(engine, entry, picture, fit = true, top = true) }
                // Each mark stands by what it is about (PR-SCREEN-5): synced or on its way by the save in use, "Not on server" by the game's
                // file, and what needs a decision by the decision itself. The system's name has none.
                run {
                    Text(if (entry.system == Library.OTHER_SAVES) "Other" else Systems.fullName(entry.system), color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
                }
                game?.at?.let(::savedLong)?.ifEmpty { null }?.let {
                    Text("Last played: $it", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
                }
                if (saves.any { it.state == GameState.FAILED }) Text("Sync failed. Retrying automatically.", color = Px.Need, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
                val known = rows.orEmpty()
                CountLine(PxIcon.Save, Px.Ink, known.count { !it.state }, "save")
                CountLine(PxIcon.State, MarkLook.GOING.color(), known.count { it.state }, "save state")
                GameFile(engine, discs, library, open)
                if (mark == Engine.Mark.OFF) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MarkIcon(mark, 20.dp)
                    Text(MarkLook.OFF.spoken, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
                }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 560.dp
            val side = (maxWidth * 0.29f).coerceIn(200.dp, 300.dp)
            if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                about(Modifier.width(side).fillMaxHeight().verticalScroll(rememberScrollState()), side)
                HistoryList(engine, asking, rows, also, openIn, reached, mark, Modifier.weight(1f).fillMaxHeight(), places)
            }
            else HistoryList(engine, asking, rows, also, openIn, reached, mark, Modifier.fillMaxSize(), places) { about(Modifier.fillMaxWidth(), 170.dp) }
        }
    }
}

/** What is asked when a game was played on two devices (PR-SCREEN-4). */
const val CONTINUE_FROM = "Which save do you want to continue from?"

/** "10 saves", with the icon the history has for them. */
@Composable
private fun CountLine(icon: PxIcon, color: Color, count: Int, word: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        PixelIcon(icon, 20.dp, if (count == 0) Px.Dim else color)
        Text((if (count == 0) "No" else count.toString()) + " " + word + if (count == 1) "" else "s", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
    }
}

/** What is said of a game that another emulator on this device has saved as well: one line, which opens the game's page for that emulator. */
/** The line that says where a save or a game is on this device: what it is, and its folder as the app names places. */
object WhereLine {
    fun of(what: String, place: String): String = what + ": " + shortPlace(place)
}

fun alsoSavedIn(emulator: String): String = "Also saved in " + Emulators.nameOf(emulator)

/**
 * A game's history in one emulator (PR-SCREEN-5): the decisions to make, then every save and save state of that emulator, and under them
 * one quiet line for each other emulator in [also] that has saved the game. [head] is what stands above it on a narrow screen.
 */
@Composable
private fun HistoryList(engine: Engine, asking: List<GameStatus>, rows: List<HistoryRow>?, also: List<String>, openIn: (String) -> Unit, reached: Boolean, mark: Engine.Mark?, modifier: Modifier, places: List<Pair<String, String>> = emptyList(), head: (@Composable () -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    // The row being put back, from the press until it has been done.
    var restoring by remember { mutableStateOf<String?>(null) }
    var refused by remember { mutableStateOf<String?>(null) }
    // True for a few seconds after, so the save that became current can be seen to have changed.
    var landed by remember { mutableStateOf(false) }
    LaunchedEffect(landed) { if (landed) { delay(5_000); landed = false } }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (head != null) item(key = "head") { head() }
        items(asking, key = { "ask:" + it.source + it.key }) { AttentionCard(engine, it, busy = false, rows = rows.orEmpty()) }
        if (!reached && engine.store.paired) item(key = "offline") { Text("Server cannot be reached", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp) }
        refused?.let { why -> item(key = "refused") { Text(why, color = Px.Need, fontFamily = BodyFont, fontSize = 19.sp) } }
        item(key = "history") { Text("SAVE HISTORY", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp, modifier = Modifier.padding(top = if (asking.isEmpty()) 0.dp else 10.dp, bottom = 2.dp)) }
        if (rows != null && rows.isEmpty()) item(key = "none") { Text("No saves", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp) }
        items(rows.orEmpty(), key = { it.id }) { row ->
            val status = row.status
            val onCard = Engine.onCard(status?.platform)
            val able = !row.current && status != null && !status.needsUser && when {
                // A card is put together again on the server, and only once what is on it now is safely there.
                onCard -> status.state in SYNCED && reached
                else -> row.localHash != null || row.server != null
            }
            HistoryLine(row, Modifier.animateItem()) {
                when {
                    // How the save in use stands is said by the mark beside it. One in a conflict has none: the decision has it.
                    row.current -> Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (landed) "Restored" else "Current", color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp)
                        if (status?.needsUser != true && (mark == Engine.Mark.SYNCED || mark == Engine.Mark.GOING)) MarkIcon(mark, 20.dp)
                    }
                    // The work shows where the button was, so nothing on the page moves.
                    restoring == row.id -> Box(Modifier.width(112.dp)) { WorkingBar() }
                    able && restoring == null -> PixelButton("Restore", {
                        restoring = row.id
                        refused = null
                        scope.background {
                            val began = System.currentTimeMillis()
                            // A game still open would write its own save back over the restored one.
                            var why: String? = engine.restoreBlocked(status!!)
                            if (why == null) why = when {
                                // A copy on this device is used when there is one: it needs no server.
                                row.localHash != null && (!onCard || row.server == null) -> engine.restoreKeptVersion(status, row.localHash)
                                else -> engine.restoreServerVersion(status, row.server!!)
                            }
                            // Long enough to be seen: the work itself often takes under a second.
                            Thread.sleep((1_200L - (System.currentTimeMillis() - began)).coerceIn(0, 1_200))
                            refused = why
                            landed = why == null
                            restoring = null
                        }
                    }, primary = false, icon = PxIcon.Restore, compact = true)
                }
            }
        }
        // Where the save and the game are on this device: the storage by its icon, and the folder in full. There can be a copy of
        // either in another place, and this is how the one shown is told from it (PR-SCREEN-3).
        if (places.isNotEmpty()) item(key = "where") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for ((what, place) in places) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    PixelIcon(TilePlace.icon(place), 16.dp, Px.Dim)
                    Text(WhereLine.of(what, place), color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
        // Another emulator's saves of this game: named, dim and without a mark, and nothing of them is put back or in use from here.
        items(also, key = { "also:$it" }) { other ->
            val source = remember { MutableInteractionSource() }
            val focused by source.collectIsFocusedAsState()
            Text(
                alsoSavedIn(other), color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, maxLines = 1,
                modifier = Modifier.fillMaxWidth().background(if (focused) Px.PanelHi else Color.Transparent)
                    .clickable(interactionSource = source, indication = null, role = androidx.compose.ui.semantics.Role.Button) { openIn(other) }.padding(horizontal = 9.dp, vertical = 6.dp),
            )
        }
    }
}

/** One save or save state: the file's own name, and under it what it is, what made it, when, which device, and its size. */
@Composable
private fun HistoryLine(row: HistoryRow, modifier: Modifier, trailing: @Composable () -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        // A row without a button is still stopped at, so a controller can go down the whole list.
        modifier.fillMaxWidth().pixelPanel(Px.Card, border = if (focused) Px.Focus else Px.Rim, shadow = false, borderWidth = 3.dp)
            .then(if (row.current || row.status == null || row.state) Modifier.focusable(interactionSource = source) else Modifier)
            .heightIn(min = 54.dp).padding(horizontal = 9.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).pixelPanel(Px.PanelHi, shadow = false, borderWidth = 0.dp, corner = ChipCorner), contentAlignment = Alignment.Center) {
            PixelIcon(if (row.state) PxIcon.State else PxIcon.Save, 20.dp, if (row.state) MarkLook.GOING.color() else Px.Ink)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // Too long for its line, it is cut in the middle: how it ends says which kind of save it is.
            Text(row.name, color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    pushStyle(androidx.compose.ui.text.SpanStyle(color = if (row.state) MarkLook.GOING.color() else Px.Ink))
                    append(if (row.state) "Save state" else "Save"); pop()
                    append(listOfNotNull(row.by, savedLong(row.at), row.device, size(row.sizeBytes)).filter { it.isNotEmpty() }
                        // The line may break between two of them, never inside one.
                        .joinToString("") { " · " + it.replace(' ', '\u00A0') })
                },
                color = Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

/**
 * What can be done with the game's file, or its files for a game on several discs: Download when this device lacks it,
 * Remove when both have it. One the server lacks has nothing to press (PR-GAME-3). While it moves, how far it is.
 */
@Composable
private fun GameFile(engine: Engine, discs: List<io.github.anakin06labs.pixelrelay.core.LibraryGame>, library: LibraryState, open: (String) -> Unit) {
    if (discs.isEmpty()) return
    // What is said of removing it: what will happen while it is asked, or why it did not.
    var said by remember(discs.map { it.key }) { mutableStateOf("") }
    val toSend = discs.filter { it.onlyHere }
    val toGet = discs.filter { it.canFetch }
    val moves = discs.mapNotNull { library.transfer(it.key) }
    val moving = moves.firstOrNull { !it.done && it.error == null }
    // The last try did not work: said here, on the game's own page, until it is tried again.
    val failed = moves.firstOrNull { it.error != null && it.why != null }
    @Composable fun note(text: String, color: Color = Px.Dim) = Text(text, color = color, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 17.sp)
    // What the button under it is about: the game's own file, and not its saves.
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        PixelIcon(if (Systems.of(discs.first().system)?.disc == true) PxIcon.Disc else PxIcon.Cart, 20.dp, Px.Dim)
        Text((if (discs.size == 1) "Game file" else "Game files") + " · " + size(discs.sumOf { it.sizeBytes }), color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
    }
    if (discs.size > 1) note(if (toSend.isEmpty() && toGet.isEmpty()) "${discs.size} discs" else if (toSend.isNotEmpty()) "${discs.count { it.onServer }} of ${discs.size} discs on server" else "${discs.count { it.here }} of ${discs.size} discs on this device")
    if (failed != null) note("Download failed: " + failed.why + ".", Px.Need)
    when {
        moving != null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(PxIcon.Download, 18.dp, MarkLook.GOING.color())
            PixelBar(moving.percent / 100f, Modifier.width(110.dp))
            Text("${moving.percent}%", color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp)
        }
        toGet.isNotEmpty() && engine.library.romsRoots.isEmpty() -> PixelButton("Choose", { open("folders") }, icon = PxIcon.Folder, compact = true)
        toGet.isNotEmpty() -> {
            PixelButton("Download", { engine.library.download(toGet) }, icon = PxIcon.Download, compact = true)
        }
        discs.all { it.canRemove } -> RemoveButton(engine, discs) { said = it }
    }
    // Below the button, which so stays where it was pressed.
    if (said.isNotEmpty()) note(said, Px.Need)
}

/** Removes games from this device, pressed twice (PR-GAME-6). [say] is told what will happen in between, and why any stayed. */
@Composable
fun RemoveButton(engine: Engine, games: List<io.github.anakin06labs.pixelrelay.core.LibraryGame>, compact: Boolean = true, removed: () -> Unit = {}, say: (String) -> Unit) {
    var sure by remember(games.map { it.key }) { mutableStateOf(false) }
    LaunchedEffect(sure) { if (sure) { delay(5_000); sure = false; say("") } }
    PixelButton(if (sure) "Confirm" else "Remove", {
        if (!sure) { sure = true; say("Removes the game from this device only. Saves remain.") }
        else {
            sure = false; say("")
            engine.library.removeHere(games) { _, stayed -> stayed.firstOrNull()?.let { (_, why) -> say("Not removed. $why.") } }
            removed()
        }
    }, primary = sure, enabled = games.isNotEmpty(), icon = PxIcon.Trash, compact = compact)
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
