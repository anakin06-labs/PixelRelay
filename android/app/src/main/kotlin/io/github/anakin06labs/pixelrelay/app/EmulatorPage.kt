package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.RomFolders
import io.github.anakin06labs.pixelrelay.core.Systems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * An emulator's page (PR-SCREEN-5, PR-GAME-5): one emulator's games and nothing else, under three tabs. "Played" and
 * "On device" list what is here; "On server" lists what the server has for this emulator that is not here, and is the
 * one place a game is downloaded. Two views, grid and list, show the same details. What the page lists, in which order,
 * and what each line says is worked out here in plain Kotlin; the Composables under it only draw that.
 */
object EmulatorPage {
    /** The three tabs, in the order LB and RB move through them. A tab carries its words and no count. */
    enum class Tab(val word: String, val id: String) {
        PLAYED("Played", "played"), DEVICE("On device", "device"), SERVER("On server", "server");

        companion object {
            /** The tab the page shows: the one kept, or "Played". A name that is no tab is "Played" too. */
            fun kept(id: String?): Tab = entries.firstOrNull { it.id == id } ?: PLAYED
        }
    }

    /** The two orders Sort switches between on a tab. The first is the one the tab opens in. */
    fun orders(tab: Tab): List<Order> = if (tab == Tab.PLAYED) listOf(Order.PLAYED, Order.NAME) else listOf(Order.NAME, Order.SIZE)

    /** The order a press on Sort switches to: the other one of the tab's two. */
    fun otherOrder(tab: Tab, now: Order): Order = orders(tab).let { it[(it.indexOf(now) + 1) % it.size] }

    /** One game as the page lists it. */
    data class Item(
        val key: String, val title: String, val system: String,
        /** The server has it and this device does not: it is under "On server", grayed, to be downloaded. */
        val onServer: Boolean = false,
        /** It is on this device and the server lacks it: grayed, with its badge, and nothing of it can be pressed (PR-GAME-3). */
        val missing: Boolean = false,
        /** It has a save or a save state of this emulator. */
        val played: Boolean = false,
        /** When it was last saved, and the size of its file. */
        val at: Long = 0, val bytes: Long = 0,
        /** Its one mark. None for a game never played, for one that is missing on the server, and while the emulator's sync is off. */
        val sign: Sign? = null,
        /** The folder its file is in, in full. */
        val place: String? = null,
    ) {
        /** The name as a person says it. */
        val name: String = shortTitle(title)
        /** The same for putting a list in order. Both are made once, with the item: a tab puts hundreds of them in order as it is gone to. */
        val sorted: String = name.lowercase()
    }

    private val byName = compareBy<Item>({ it.sorted }, { it.key })

    /** "Played": the games played in this emulator, the one played last first, or by name. A game missing on the server is not among them. */
    fun played(items: List<Item>, order: Order): List<Item> =
        items.filter { it.played && !it.onServer && !it.missing }.sortedWith(if (order == Order.NAME) byName else compareBy<Item> { -it.at }.then(byName))

    /** "On device": the games on this device that this emulator opens, by name or by size. One missing on the server stands in its place in the order. */
    fun onDevice(items: List<Item>, order: Order): List<Item> =
        items.filter { !it.onServer }.sortedWith(if (order == Order.SIZE) compareBy<Item> { -it.bytes }.then(byName) else byName)

    /** "On server": the games the server has for this emulator that are not on this device, by name or by size. */
    fun onServer(items: List<Item>, order: Order): List<Item> =
        items.filter { it.onServer }.sortedWith(if (order == Order.SIZE) compareBy<Item> { -it.bytes }.then(byName) else byName)

    /** What a tab lists, in an order. */
    fun listed(tab: Tab, items: List<Item>, order: Order): List<Item> = when (tab) {
        Tab.PLAYED -> played(items, order); Tab.DEVICE -> onDevice(items, order); Tab.SERVER -> onServer(items, order)
    }

    /** What Search finds (PR-GAME-5): this emulator's games on all three tabs whose name has the words, played games first. */
    fun found(words: String, items: List<Item>): List<Item> {
        val asked = words.trim().lowercase()
        if (asked.isEmpty()) return emptyList()
        return items.filter { asked in it.sorted || asked in it.title.lowercase() }.distinctBy { it.key }
            .sortedWith(compareBy<Item>({ !(it.played && !it.missing) }, { it.onServer }).then(byName))
    }

    /** A game on its way from the server: it is downloading, or it waits in the queue. */
    enum class Move { DOWNLOADING, WAITING }
    data class Moving(val how: Move, val fraction: Float = 0f)

    /** The games that are downloading or waiting, by key (PR-GAME-4): the one with bytes on their way downloads, the others wait. */
    fun moves(library: LibraryState): Map<String, Moving> {
        val now = library.current
        return library.transfers.filter { !it.done && (it.error == null || it.error == WAITING) }
            .associate { it.key to if (now != null && it.key == now.key && it.error == null) Moving(Move.DOWNLOADING, it.percent / 100f) else Moving(Move.WAITING) }
    }

    const val MISSING = "Missing on server"
    const val WAITING_WORD = "Waiting"

    /** The line under a game's name, after its mark and its storage icon: its words, and a bar in the place of the size while it downloads. */
    data class Line(val text: String, val bar: Float? = null)

    /**
     * The line under a game's name (PR-SCREEN-3). On this device: the console and the day it was last saved, such as
     * "PS2 · 25 Dec". On the server: the console and the size, such as "GBA · 8 MB"; a bar in the place of the size while
     * it downloads, and "Waiting" there while it waits. Where two cards of one list carry the same title ([twin]), each
     * shows the folder it is in, in the place of the console.
     */
    fun line(item: Item, twin: Boolean, moving: Moving?, day: (Long) -> String): Line {
        val console = if (twin && item.place != null) item.place.substringAfterLast('/') else Systems.name(item.system)
        return when {
            item.missing -> Line(MISSING)
            item.onServer && moving?.how == Move.DOWNLOADING -> Line(console, moving.fraction.coerceIn(0f, 1f))
            item.onServer && moving != null -> Line("$console · $WAITING_WORD")
            item.onServer -> Line(listOf(console, size(item.bytes)).filter { it.isNotEmpty() }.joinToString(" · "))
            else -> Line(listOf(console, if (item.played) day(item.at) else "").filter { it.isNotEmpty() }.joinToString(" · "))
        }
    }

    /** The titles that stand on more than one card of a list. */
    fun twins(items: List<Item>): Set<String> = items.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys

    /** The storage a game's file is on (PR-SCREEN-3): a card that can be taken out, or the device itself. None for a game that is not here. */
    fun storage(item: Item): PxIcon? = if (item.onServer || item.place == null) null else TilePlace.icon(item.place)

    /** A game on the server has a box to tick in the grid, unless it is downloading or waiting. */
    fun tickable(item: Item, moving: Moving?): Boolean = item.onServer && moving == null

    /** What A, or a tap, does on a game. */
    enum class Press { OPEN, TICK, DETAILS, NOTHING }

    /**
     * What a press on a game does (PR-SCREEN-7). In the grid a game here opens its page, and a game on the server is ticked or
     * its tick taken away. In the list a press moves the highlight to the game's details. A game missing on the server, and
     * one that is downloading or waiting, do nothing.
     */
    fun press(item: Item, list: Boolean, moving: Moving?): Press = when {
        item.missing -> Press.NOTHING
        item.onServer && moving != null -> Press.NOTHING
        list -> Press.DETAILS
        item.onServer -> Press.TICK
        else -> Press.OPEN
    }

    /** The games ticked that can still be downloaded: one that began to download meanwhile is no longer among them. */
    fun ticked(items: List<Item>, picked: Set<String>, moves: Map<String, Moving>): List<Item> = items.filter { it.onServer && it.key in picked && it.key !in moves }.distinctBy { it.key }

    /** What the bottom card says of the ticked games: the count, the size, the room left and where they go. None with nothing ticked. */
    fun chosen(ticked: List<Item>, free: Long?, goesTo: String): BottomCards.Ticked? =
        if (ticked.isEmpty()) null else BottomCards.Ticked(ticked.size, ticked.sumOf { it.bytes }, free, goesTo)

    /** The letters the index at the right edge of the grid shows: one for each letter a game's name begins with, in the order of the list. */
    fun letters(items: List<Item>): List<Char> = items.map { letterOf(it.name) }.distinct()

    /** How small the tabs may be drawn on a nearly square screen, so that the emulator's name beside Back stands whole. */
    const val TABS_LEAST = 0.75f

    /** A nearly square screen: Back's own things stand closer together as well. */
    fun narrow(width: Float): Boolean = width < 700f

    /** The most room one letter of the index has, and the largest its letter is drawn, in dp. */
    const val LETTER_SLOT = 26f
    const val LETTER_SIZE = 19f

    /**
     * The room one letter of the index has, of the [room] the index has from top to bottom (PR-SCREEN-5): the bottom card
     * takes some of it while it is up. Every letter has the same.
     */
    fun letterSlot(room: Float, count: Int): Float = if (count <= 0) LETTER_SLOT else (room / count).coerceIn(0f, LETTER_SLOT)

    /**
     * How large a letter is drawn in its [slot]: never taller than the slot, so the letter that is seen is the letter that is
     * pressed. Drawn larger, a letter lay over the room of the next one, and a tap on it chose the next letter.
     */
    fun letterSize(slot: Float): Float = slot.coerceAtMost(LETTER_SIZE)

    /** The first game of a letter: choosing the letter brings it to the top, with the highlight on it. */
    fun firstOf(items: List<Item>, letter: Char): Int = items.indexOfFirst { letterOf(it.name) == letter }

    /** The letter index stands in the grid while the games are sorted by name. The list view has none, and Search has none. */
    fun hasIndex(order: Order, list: Boolean, searching: Boolean): Boolean = order == Order.NAME && !list && !searching

    const val NO_RESULTS = "No results"
    const val SEARCH_HINT = HomePage.SEARCH_HINT

    /**
     * The one line in the place of the games when there are none. Nothing while the games have not been read, and nothing
     * under "On server" while the server cannot be reached: then nothing is known to be missing.
     */
    fun empty(tab: Tab, searching: Boolean, typed: Boolean, read: Boolean, away: Boolean): String? = when {
        searching && !typed -> SEARCH_HINT
        !read -> null
        searching -> NO_RESULTS
        tab == Tab.SERVER && away -> null
        // Said only once the games have been read: before that, an empty list says nothing.
        else -> if (!read) null else if (tab == Tab.PLAYED) "No games played" else "No games found"
    }

    /** One line of a game's details: its word, what is so, and the storage it is on where that is said. */
    data class Detail(val label: String, val value: String, val storage: PxIcon? = null)

    /**
     * The details of a game on the server: "Console", "Game" with its size and where it goes, "Saves" with the newest save the
     * server holds (left out when it holds none), and the room left on the device as the last line.
     */
    fun serverDetails(item: Item, goesTo: String?, newestSave: String?, free: Long?): List<Detail> = listOfNotNull(
        Detail("Console", Systems.fullName(item.system)),
        Detail("Game", listOfNotNull(size(item.bytes).ifEmpty { null }, goesTo?.let { "goes to " + shortPlace(it) }).joinToString(" · "), goesTo?.let(TilePlace::icon)),
        newestSave?.takeIf { it.isNotEmpty() }?.let { Detail("Saves", it) },
        free?.let { Detail("Storage", size(it) + " free") },
    )

    /** The newest save the server holds of a game, by its time and device, such as "25 Dec, 10:40 PM from Nova". Null with none. */
    fun newestSave(at: Long, device: String?, time: (Long) -> String): String? = if (at <= 0) null else time(at) + if (device.isNullOrEmpty()) "" else " from $device"

    /** Whether the page has little room across, as on a nearly square screen: the pieces of its bar then stand closer together. */
    fun tight(width: Float): Boolean = width < 1000f

    /** The first game the highlight can stand on: one that is missing on the server is passed over. */
    fun first(items: List<Item>): Item? = items.firstOrNull { !it.missing }
}

/**
 * What a page hands to the bottom card, which the frame draws: the games ticked on an emulator's page and what Download does,
 * a "Delete" that was refused, a restore that failed or could not start, and the one game a game's page is about.
 */
object PageCards {
    var ticked by mutableStateOf<BottomCards.Ticked?>(null)
    var notDeleted by mutableStateOf<BottomCards.GameFile?>(null)
        private set
    var notRestored by mutableStateOf<BottomCards.GameSave?>(null)
        private set
    /** A restore that could not start because the game is running: the card stays until the game is closed, or the game's details are left. */
    var gameOpen by mutableStateOf<BottomCards.GameSave?>(null)
    /** The game whose page is shown. */
    var game by mutableStateOf<BottomCards.OneGame?>(null)
    private var saidAt = 0L
    @Volatile var download: (() -> Unit)? = null

    /** A "Delete" was refused: the card says so until the next press. */
    fun refused(game: BottomCards.GameFile, now: Long = System.currentTimeMillis()) { saidAt = now; notDeleted = game }

    /** A restore failed: the card says so until the next press. */
    fun failed(save: BottomCards.GameSave, now: Long = System.currentTimeMillis()) { saidAt = now; notRestored = save }

    /** Any press, by a button or a tap: the cards "Not deleted" and "Not restored" go. A press in the moment one came up is the one that asked for it. */
    fun pressed(now: Long = System.currentTimeMillis()) { if ((notDeleted != null || notRestored != null) && now - saidAt > 400) { notDeleted = null; notRestored = null } }
}

/** The games an emulator's page listed last, so it opens with them at once while they are looked at afresh. */
private val keptPage = java.util.concurrent.ConcurrentHashMap<String, EmulatorModel>()

/** Everything the page lists, with what each item stands for: the game here with its saves, or the game on the server. */
internal class EmulatorModel(val items: List<EmulatorPage.Item>, val games: Map<String, Game>, val files: Map<String, LibraryGame>) {
    fun entry(item: EmulatorPage.Item): Entry? = games[item.key]?.face ?: files[item.key]?.let { Entry(it.system, it.title, it, null) }
}

/** Reads what an emulator's page lists. It looks at folders, so never on the screen's own thread. */
internal fun Engine.emulatorModel(entries: List<Entry>, id: String, off: Boolean): EmulatorModel {
    val here = pageGames(entries, id)
    val there = entries.mapNotNull { it.game }.filter { it.canFetch && id in library.owners(it.system) }.distinctBy { it.key }
    val items = here.map { itemOf(it, off) } + there.map { EmulatorPage.Item(it.key, it.title, it.system, onServer = true, bytes = it.sizeBytes) }
    return EmulatorModel(items, here.associateBy { it.key }, there.associateBy { it.key })
}

/** A game on this device as an emulator's page lists it, and as Search on Home shows it: the same card everywhere. */
internal fun Engine.itemOf(game: Game, off: Boolean): EmulatorPage.Item {
    val discs = game.entries.mapNotNull { it.game }.distinctBy { it.key }
    return EmulatorPage.Item(
        game.key, game.title, game.system, missing = game.missing, played = game.played && !game.missing, at = game.at,
        bytes = discs.sumOf { it.sizeBytes }.takeIf { it > 0 } ?: game.rom?.sizeBytes ?: 0,
        // The same mark as on the game's page (PR-SCREEN-3): gray for a game with no save yet; none while the emulator's sync is
        // off (PR-FIND-6), and none for a game the server lacks.
        sign = if (game.missing) null else GamePage.sign(off, game.played, markOf(game), downloading = false),
        place = game.rom?.local?.path?.let { java.io.File(it).parentFile?.invariantSeparatorsPath },
    )
}

/**
 * An emulator's page, drawn. The bar holds Disko, Back with the emulator's logo and name, the three tabs (or Search in
 * their place), and on the right Search, Sort, View and the gear. Under it the games, as a grid or as a list with the
 * details of the game the highlight is on. They scroll under the floating pieces and under the bottom card.
 */
@Composable
fun EmulatorScreen(engine: Engine, id: String, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val library by engine.library.flow.collectAsState()
    val entries = rememberEntries(engine)
    val picked by engine.library.picked.collectAsState()
    val stateStatuses by engine.states.collectAsState()
    val facts = LocalCardFacts.current
    val found = remember { Emulators.installed(context).firstOrNull { it.emulator.id == id } }
    // Sync switched off: the games are listed as usual and carry no mark. The gear carries no dot for it (PR-FIND-6).
    val off = facts.off.any { it.id == id }
    // Locked, or a save folder to choose: the gear carries a red dot, and the bottom card has the one thing to do (PR-FIND-7).
    val needs = !off && (facts.locked.any { it.id == id } || facts.choose.any { it.id == id })
    LaunchedEffect(LocalVisit.current) { engine.library.refreshSoon() }
    val read = library.read
    val model by produceState(keptPage[id], entries, stateStatuses, read, off) {
        if (read) value = withContext(Dispatchers.IO) { engine.emulatorModel(entries, id, off) }.also { keptPage[id] = it }
    }
    val items = model?.items.orEmpty()
    val moves = remember(library.transfers) { EmulatorPage.moves(library) }

    val tabKept = remember(id) { sticky("emu:$id:games", EmulatorPage.Tab.PLAYED.id) }
    var tab by remember { mutableStateOf(EmulatorPage.Tab.kept(tabKept.value)) }
    LaunchedEffect(tab) { tabKept.value = tab.id }
    // Each tab opens in its own order, and keeps the one Sort switched it to while the page is open.
    var orderOf by rememberSaveable { mutableStateOf(EmulatorPage.Tab.entries.joinToString(",") { EmulatorPage.orders(it).first().name }) }
    val order = orderOf.split(',').getOrNull(tab.ordinal)?.let { name -> Order.entries.firstOrNull { it.name == name } } ?: EmulatorPage.orders(tab).first()
    // The view is one choice for all emulators, and it is remembered.
    var list by remember { mutableStateOf(engine.store.flag("emu:list")) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val typed = query.isNotBlank()
    val shown = remember(items, tab, order, searchOpen, query) { if (searchOpen) EmulatorPage.found(query, items) else EmulatorPage.listed(tab, items, order) }
    val twins = remember(shown) { EmulatorPage.twins(shown) }
    // The game the highlight is on in the list view: the right side follows it.
    var selected by rememberSaveable { mutableStateOf<String?>(null) }

    val place = LocalPlace.current
    val first = EmulatorPage.first(shown)?.key
    var stood by remember { mutableStateOf(false) }
    // The highlight is always on something: the first game as the page opens and as a tab is gone to. Come back to, it stands where it stood.
    LaunchedEffect(tab, list, searchOpen, first != null) {
        place?.first = first?.let { "game:$it" }
        if (first == null) return@LaunchedEffect
        val cameBack = !stood && place?.owed != null
        stood = true
        if (!cameBack && !searchOpen) place?.ask = "game:$first"
    }
    fun closeSearch() { searchOpen = false; query = "" }
    fun switchView() { list = !list; engine.store.setFlag("emu:list", list) }
    androidx.activity.compose.BackHandler(enabled = searchOpen) { closeSearch() }
    // Y is Search, Select is View and Start is the gear, here as on every page that has them (PR-SCREEN-7).
    OnPad(PadKey.Y, enabled = !searchOpen) { searchOpen = true }
    OnPad(PadKey.SELECT, enabled = !searchOpen) { switchView() }
    OnPad(PadKey.START) { open("link|$id") }

    // The room left where games are downloaded to, and where they go.
    val free by produceState<Long?>(null, library.games) { value = withContext(Dispatchers.IO) { engine.library.freeBytes() } }
    val roots = remember(library.games, library.romsFolder) { engine.library.romsRoots }
    // The games ticked under "On server": the bottom card has their count, their size and Download.
    val ticked = remember(items, picked, moves) { EmulatorPage.ticked(items, picked, moves) }
    val download: (List<EmulatorPage.Item>) -> Unit = { which ->
        val games = which.mapNotNull { model?.files?.get(it.key) }
        engine.library.toggle(which.map { it.key }, false)
        if (games.isNotEmpty()) engine.library.download(games)
    }
    LaunchedEffect(ticked, free, roots) {
        // Without a games folder nothing can be downloaded: the card that asks for one comes up in its place.
        PageCards.ticked = if (roots.isEmpty()) null else EmulatorPage.chosen(ticked, free, shortPlace(roots.first().path))
        PageCards.download = { download(ticked) }
    }
    DisposableEffect(Unit) { onDispose { PageCards.ticked = null; PageCards.download = null } }

    val openGame: (EmulatorPage.Item) -> Unit = { item -> open(gamePage(item.key, id)) }
    val tick: (EmulatorPage.Item) -> Unit = { item -> engine.library.toggle(listOf(item.key), item.key !in picked) }
    // The day it was last saved, such as "25 Dec".
    val day: (Long) -> String = remember { { at: Long -> savedDay(at) } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The bar holds more here than on any other page: on a nearly square screen its pieces stand closer together, and the tabs are drawn smaller if they still do not fit.
        val tight = EmulatorPage.tight(maxWidth.value)
        val foot = LocalFoot.current
        val line = EmulatorPage.empty(tab, searchOpen, typed, model != null, facts.away)
        if (shown.isEmpty()) { if (line != null) Text(line, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, modifier = Modifier.align(Alignment.Center)) }
        else if (list) androidx.compose.runtime.key(tab, searchOpen) {
            GamesList(engine, id, model!!, shown, twins, moves, selected, foot, free, roots, day, { selected = it }, download, open)
        }
        else androidx.compose.runtime.key(tab, searchOpen) {
            GamesGrid(engine, model!!, shown, twins, moves, picked, EmulatorPage.hasIndex(order, list, searchOpen), foot, day) { item ->
                when (EmulatorPage.press(item, false, moves[item.key])) { EmulatorPage.Press.OPEN -> openGame(item); EmulatorPage.Press.TICK -> tick(item); else -> Unit }
            }
        }
        PageBar(
            shortTitle(found?.label ?: Emulators.nameOf(id)), back, found?.icon,
            right = {
                // How many games "Played" lists, said for a screen reader and for the check on a handheld that reads the page. Nothing is drawn.
                Box(Modifier.size(1.dp).semantics { contentDescription = "Games listed: " + items.count { it.played && !it.missing && !it.onServer } })
                BarPiece(compact = tight) {
                    PieceControl("Search", PxIcon.Search, PadKey.Y, on = searchOpen, compact = tight) { if (searchOpen) closeSearch() else searchOpen = true }
                    // Sort has no button of its own: it is reached with the highlight, and A switches to the other order.
                    PieceControl("Sort", PxIcon.Sort, null, compact = tight) {
                        val next = EmulatorPage.otherOrder(tab, order)
                        orderOf = EmulatorPage.Tab.entries.joinToString(",") { one -> if (one == tab) next.name else orderOf.split(',').getOrNull(one.ordinal) ?: EmulatorPage.orders(one).first().name }
                    }
                    // It shows the view it switches to.
                    // It switches the view while Search is open as well: what is shown as a control can be pressed (PR-SCREEN-7).
                    PieceControl("View", if (list) PxIcon.Grid else PxIcon.Queue, PadKey.SELECT, compact = tight) { switchView() }
                    PieceControl("Settings", PxIcon.Gear, PadKey.START, dot = needs, compact = tight) { open("link|$id") }
                }
            },
            middle = {
                if (searchOpen) SearchPiece(query, { query = it }) { closeSearch() }
                else ShrinkToFit { Tabs(EmulatorPage.Tab.entries.map { Tab(it.word) }, tab.ordinal, keys = true, compact = tight) { tab = EmulatorPage.Tab.entries[it] } }
            },
            // The tabs are drawn a little smaller before the emulator's name is cut. Search has its own width.
            least = if (searchOpen) 1f else EmulatorPage.TABS_LEAST, compact = EmulatorPage.narrow(maxWidth.value),
        )
    }
}

/** A game's cover: the one the server has for it. A game the server has no cover for is shown without one (PR-GAME-5). */
@Composable
internal fun GameCover(engine: Engine, entry: Entry?, system: String, dimmed: Boolean, modifier: Modifier, corners: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {}) {
    val picture by produceState(entry?.let { engine.library.coverHere(it) }, entry?.key) { value = if (entry == null) null else engine.library.coverHere(entry) ?: withContext(Dispatchers.IO) { runCatching { engine.library.cover(entry) }.getOrNull() } }
    Box(modifier.clip(RoundedCornerShape(9.dp)).drawBehind { drawRect(Px.PanelHi) }, contentAlignment = Alignment.Center) {
        val shown = picture
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (dimmed) 0.5f else 1f }, contentAlignment = Alignment.Center) {
            if (shown != null) Image(shown, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            else PixelIcon(if (Systems.of(system)?.disc == true) PxIcon.Disc else PxIcon.Cart, 44.dp, Px.Dim)
        }
        corners()
    }
}

/** The badge of a game the server lacks, in the place of its mark line (PR-GAME-3). */
@Composable
private fun MissingBadge() {
    Row(
        Modifier.pixelPanel(androidx.compose.ui.graphics.Color.Transparent, border = Px.Dim, shadow = false, borderWidth = 1.dp, corner = ChipCorner).padding(horizontal = 7.dp, vertical = 1.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(PxIcon.Off, 14.dp, Px.Dim)
        Text(EmulatorPage.MISSING, color = Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 17.sp, maxLines = 1, softWrap = false)
    }
}

/** The line under a game's name: its mark, the storage icon, and its words; a bar in the place of the size while it downloads. */
@Composable
private fun MarkLine(item: EmulatorPage.Item, line: EmulatorPage.Line, mark: Boolean, modifier: Modifier = Modifier) {
    if (item.missing) { MissingBadge(); return }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (mark && item.sign != null) SignMark(item.sign, 20.dp)
        EmulatorPage.storage(item)?.let { PixelIcon(it, 15.dp, Px.Dim) }
        Text(if (line.bar != null) line.text + " ·" else line.text, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 18.sp, maxLines = 1, softWrap = false)
        if (line.bar != null) PixelBar(line.bar, Modifier.width(72.dp))
    }
}

private fun spoken(item: EmulatorPage.Item, line: EmulatorPage.Line): String =
    listOfNotNull(item.name, item.sign?.spoken, line.text.ifEmpty { null }, if (line.bar != null) "Downloading" else null).joinToString(": ")

/**
 * The grid view (PR-SCREEN-6): one card for each game. Five stand in a row on the wide screen and four on the nearly square
 * one, as on Home. While the games are sorted by name, a letter index stands at the right edge, reached with right.
 */
@Composable
private fun GamesGrid(
    engine: Engine, model: EmulatorModel, shown: List<EmulatorPage.Item>, twins: Set<String>, moves: Map<String, EmulatorPage.Moving>, picked: Set<String>,
    index: Boolean, foot: Dp, day: (Long) -> String, press: (EmulatorPage.Item) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val place = LocalPlace.current
    // Kept while a page opened from this one is on top: come back to, the grid is where it was left.
    val state = rememberLazyGridState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val across = HomePage.across(maxWidth.value, maxHeight.value)
        val rail = if (index) 38.dp else 0.dp
        UnderPieces(top = BarHeight + CardGap, bottom = foot) { padding ->
            LazyVerticalGrid(GridCells.Fixed(across), Modifier.fillMaxSize().padding(end = rail), state = state, contentPadding = padding, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(shown, key = { it.key }) { item ->
                    val moving = moves[item.key]
                    GameCard(engine, model.entry(item), item, EmulatorPage.line(item, item.name in twins, moving, day), if (EmulatorPage.tickable(item, moving)) item.key in picked else null) { press(item) }
                }
            }
        }
        if (index) {
            val letters = remember(shown) { EmulatorPage.letters(shown) }
            val top = shown.getOrNull(state.firstVisibleItemIndex)?.let { letterOf(it.name) }
            // Each letter is as tall as its room at most: with the bottom card up there is less of it.
            val slot = EmulatorPage.letterSlot((maxHeight - BarHeight - CardGap - foot - 6.dp).value, letters.size)
            val letterSp = with(androidx.compose.ui.platform.LocalDensity.current) { EmulatorPage.letterSize(slot).dp.toSp() }
            Column(Modifier.align(Alignment.TopEnd).width(30.dp).fillMaxHeight().padding(top = BarHeight + CardGap, bottom = foot + 6.dp).focusGroup(), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally) {
                for (letter in letters) {
                    val source = remember { MutableInteractionSource() }
                    val focused by source.collectIsFocusedAsState()
                    Box(
                        Modifier.size(26.dp, slot.dp).highlight(focused, 7.dp).semantics { contentDescription = "Letter $letter" }
                            .clickable(interactionSource = source, indication = null, role = Role.Button) {
                                val at = EmulatorPage.firstOf(shown, letter)
                                // The first game of that letter comes to the top, and the highlight is put on it.
                                if (at >= 0) scope.launch { state.scrollToItem(at); EmulatorPage.first(shown.drop(at))?.let { place?.ask = "game:" + it.key } }
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text(letter.toString(), color = if (letter == top) Px.Accent else Px.Dim, fontFamily = BodyFont, fontSize = letterSp, lineHeight = letterSp, maxLines = 1) }
                }
            }
        }
    }
}

/**
 * One game's card in the grid: its cover, its name, and one line with its mark, a storage icon, the console and the day
 * it was last saved. A game on the server has a dimmed cover and a box to tick ([ticked], null for none). A game missing
 * on the server is grayed and carries its badge: the highlight passes over it, and a tap on it does nothing.
 */
@Composable
internal fun GameCard(engine: Engine, entry: Entry?, item: EmulatorPage.Item, line: EmulatorPage.Line, ticked: Boolean?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column(
        Modifier.fillMaxWidth().graphicsLayer { alpha = if (item.missing) 0.55f else 1f }
            .then(if (item.missing) Modifier else Modifier.place("game:" + item.key).highlight(focused))
            .pixelPanel(Px.Card).semantics(mergeDescendants = true) { contentDescription = spoken(item, line) }
            .then(if (item.missing) Modifier else Modifier.clickable(interactionSource = source, indication = null, role = if (ticked != null) Role.Checkbox else Role.Button, onClick = onClick))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        GameCover(engine, entry, item.system, dimmed = item.onServer, modifier = Modifier.fillMaxWidth().aspectRatio(0.92f)) { if (ticked != null) TickBox(ticked) }
        // The name wraps onto a second line, and the cards of a row stay one height.
        Text(item.name, color = Px.Ink, fontFamily = BodyFont, fontSize = 22.sp, lineHeight = 20.sp, minLines = 2, maxLines = 2)
        MarkLine(item, line, mark = true)
    }
}

/** How long the highlight stands on a game in the list before its details are read. */
private const val RESTED_MILLIS = 130L

/**
 * The list view: on the left the games, each with its mark, its name, and under it the storage icon, the console and the
 * day it was last saved; on the right the cover and the details of the game the highlight is on. Right, or A, moves the
 * highlight from a game to its details, and left moves it back. The two sides scroll apart.
 */
@Composable
private fun GamesList(
    engine: Engine, id: String, model: EmulatorModel, shown: List<EmulatorPage.Item>, twins: Set<String>, moves: Map<String, EmulatorPage.Moving>,
    selected: String?, foot: Dp, free: Long?, roots: List<java.io.File>, day: (Long) -> String,
    select: (String) -> Unit, download: (List<EmulatorPage.Item>) -> Unit, open: (String) -> Unit,
) {
    val place = LocalPlace.current
    val state = rememberLazyListState()
    val current = shown.firstOrNull { it.key == selected && !it.missing } ?: EmulatorPage.first(shown)
    // What the highlight goes to in the details: "Delete" or "Download", else the first save. Null when they hold nothing to press.
    var entry by remember { mutableStateOf<String?>(null) }
    // Whether "Delete" and "Download" stand side by side there: only between those two does left or right stay in the details.
    var pair by remember { mutableStateOf(false) }
    val row = remember { FocusRequester() }
    // The game whose details are on the right: the one the highlight has come to rest on. While it only passes, nothing is
    // read or built there, and the details of the game before stay.
    var rested by remember { mutableStateOf(current?.key) }
    LaunchedEffect(current?.key) { if (rested != null) delay(RESTED_MILLIS); if (rested != current?.key) { entry = null; pair = false; rested = current?.key } }
    val told = shown.firstOrNull { it.key == rested && !it.missing } ?: current
    // Right, or A, before the details are the highlighted game's: they are brought at once, and the highlight goes there as they come.
    var going by remember { mutableStateOf(false) }
    LaunchedEffect(current?.key) { going = false }
    LaunchedEffect(going, entry, rested) { if (going && rested == current?.key) entry?.let { going = false; place?.ask = it } }
    fun enter() {
        if (rested == current?.key) entry?.let { place?.ask = it } else { entry = null; pair = false; rested = current?.key; going = true }
    }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(0.36f).fillMaxHeight().onPreviewKeyEvent { event ->
            // Never into the details of the game before.
            if (event.key != Key.DirectionRight || rested == current?.key) false else { if (event.type == KeyEventType.KeyDown) enter(); true }
        }) {
            UnderPieces(top = BarHeight + CardGap, bottom = foot) { padding ->
                LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(shown, key = { it.key }) { item ->
                        val moving = moves[item.key]
                        ListRow(item, EmulatorPage.line(item, item.name in twins, moving, day), here = item.key == current?.key, requester = if (item.key == current?.key) row else remember(item.key) { FocusRequester() }, onFocus = { select(item.key) }) {
                            select(item.key)
                            // A on a game does the same as right. A game that is downloading or waiting holds nothing to press.
                            if (EmulatorPage.press(item, true, moving) == EmulatorPage.Press.DETAILS && item.key == current?.key) enter()
                        }
                    }
                }
            }
        }
        Box(Modifier.weight(0.64f).fillMaxHeight().padding(top = BarHeight + CardGap, bottom = foot + 4.dp)) {
            if (told != null) Column(
                Modifier.fillMaxSize().pixelPanel(Px.Card)
                    // Left moves the highlight from the details back to the game.
                    .onPreviewKeyEvent { event ->
                        val right = when (event.key) { Key.DirectionRight -> true; Key.DirectionLeft -> false; else -> return@onPreviewKeyEvent false }
                        // "Download" stands to the right of "Delete": between those two the highlight moves inside the details.
                        if (GamePage.sideways(place?.last?.value, right, pair, pair) == GamePage.Sideways.INSIDE) false
                        else {
                            // Left moves the highlight back to the game. Nothing stands to the right of the details: the highlight stays.
                            if (!right && event.type == KeyEventType.KeyDown) runCatching { row.requestFocus() }
                            true
                        }
                    }
                    .focusGroup().verticalScroll(rememberScrollState()).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                androidx.compose.runtime.key(told.key) {
                    if (told.onServer) ServerDetails(engine, model, told, moves[told.key], free, roots, { entry = it; pair = false }) {
                        download(listOf(told))
                        // "Download" goes, and the highlight stands on the game's row again.
                        place?.ask = "game:" + told.key
                    }
                    else DeviceDetails(engine, id, told.key, open) { to, both -> entry = to; pair = both }
                }
            }
        }
    }
}

/** One game in the list: its mark, its name, and under it the storage icon, the console and the day it was last saved. */
@Composable
private fun ListRow(item: EmulatorPage.Item, line: EmulatorPage.Line, here: Boolean, requester: FocusRequester, onFocus: () -> Unit, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        Modifier.fillMaxWidth().graphicsLayer { alpha = if (item.missing) 0.55f else 1f }
            .then(if (item.missing) Modifier else Modifier.place("game:" + item.key).focusRequester(requester).onFocusChanged { if (it.isFocused) onFocus() }.highlight(focused))
            .pixelPanel(if (here && !focused) Px.PanelHi else Px.Card, shadow = false).semantics(mergeDescendants = true) { contentDescription = spoken(item, line) }
            .then(if (item.missing) Modifier else Modifier.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick))
            .padding(horizontal = 11.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        // A game on the server carries the download mark, an arrow pointing down.
        if (item.onServer) SignMark(Sign.DOWN, 24.dp, spoken = Sign.SERVER.spoken)
        else if (item.sign != null) SignMark(item.sign, 24.dp)
        else Box(Modifier.size(24.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.name, color = Px.Ink, fontFamily = BodyFont, fontSize = 22.sp, lineHeight = 21.sp)
            MarkLine(item, line, mark = false)
        }
    }
}

/** The lines of a game's details: each word, and what is so beside it. The text wraps. */
@Composable
internal fun DetailLines(lines: List<EmulatorPage.Detail>) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (one in lines) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(one.label, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.width(104.dp))
            if (one.storage != null) PixelIcon(one.storage, 15.dp, Px.Dim, Modifier.padding(top = 3.dp))
            Text(one.value, color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
        }
    }
}

/**
 * The details of a game on the server: its dimmed cover, its name, "Console", "Game" with the size and where it goes,
 * "Saves" with the newest save the server holds, the room left, and the one button "Download". While the game downloads
 * or waits, nothing stands where "Download" stood.
 */
@Composable
private fun ServerDetails(engine: Engine, model: EmulatorModel, item: EmulatorPage.Item, moving: EmulatorPage.Moving?, free: Long?, roots: List<java.io.File>, told: (String?) -> Unit, download: () -> Unit) {
    val game = model.files[item.key]
    // While the game downloads or waits, its details hold nothing to press.
    androidx.compose.runtime.SideEffect { told(if (moving == null && game != null) GamePage.DOWNLOAD else null) }
    val goesTo by produceState<String?>(null, item.system, roots) { value = withContext(Dispatchers.IO) { if (roots.isEmpty()) null else runCatching { RomFolders.folderFor(roots, item.system).invariantSeparatorsPath }.getOrNull() } }
    // The newest save the server holds of it: asked once the highlight has rested on the game.
    val newest by produceState<String?>(null, item.key) {
        val rom = game?.rom?.id ?: return@produceState
        delay(350)
        value = withContext(Dispatchers.IO) {
            engine.serverHistory(listOf(rom), emptyList())?.saves?.maxByOrNull { serverTime(it.storedAt) }?.let { EmulatorPage.newestSave(serverTime(it.storedAt), it.device, ::savedLong) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        GameCover(engine, model.entry(item), item.system, dimmed = true, modifier = Modifier.width(170.dp).aspectRatio(0.8f))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(item.name, color = Px.Ink, fontFamily = BodyFont, fontSize = 24.sp, lineHeight = 25.sp)
            DetailLines(EmulatorPage.serverDetails(item, goesTo, newest, free))
            if (moving == null && game != null) PixelButton("Download", download, Modifier.place(GamePage.DOWNLOAD), compact = true)
        }
    }
}

/**
 * The details of a game on this device: the same as the game's page, and drawn by the same code (PR-SCREEN-5). Its cover,
 * its name with its mark, "Console", "Last played", "Game", "Discs" and "Saves", "Delete" with "Download" beside it while
 * discs are missing, "Also saved in", and under them its saves and save states in this emulator, the newest first. A
 * choice between two saves, and a restore that cannot start or failed, are in the bottom card. [told] is told what the
 * highlight goes to first, and whether two buttons stand side by side.
 */
@Composable
private fun DeviceDetails(engine: Engine, id: String, key: String, open: (String) -> Unit, told: (String?, Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val view = gameView(engine, key, id)
    val restoring = remember(key) { Restoring() }
    val rows = view?.rows.orEmpty()
    androidx.compose.runtime.SideEffect { told(view?.let { GamePage.entry(it.delete, it.download, rows, it.also) }, view != null && view.delete && view.download) }
    if (view == null) return
    GameAbout(engine, view, cover = 170.dp, beside = true, open = open)
    if (view.rows != null && rows.isEmpty()) Text(GamePage.NO_SAVES, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
    val listed = remember(rows) { rows.map(GamePage::rowId).toSet() }
    for (one in rows) androidx.compose.runtime.key(GamePage.rowId(one)) {
        val right = GamePage.right(one, restoring.running, restoring.done, listed, view.reached)
        SaveRow(one, right) { if (right == GamePage.Right.RESTORE) restoreNow(engine, scope, restoring, view, one) }
    }
}
