package io.github.anakin06labs.pixelrelay.app

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onPlaced
import kotlinx.coroutines.launch
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.Systems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * An emulator's page (PR-SCREEN-5, PR-GAME-5): one emulator's games and nothing else, under three tabs. "Played" and
 * "On device" list what is here; "On server" lists what the server has for this emulator that is not here, and is the
 * one place a game is downloaded. Two views, list and grid, show the same games. What the page lists, in which order,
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

    /** The one order of a tab: "Played" by when each was last played, the other two by name. */
    fun order(tab: Tab): Order = if (tab == Tab.PLAYED) Order.PLAYED else Order.NAME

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
        /** Its saves in this emulator cannot be synced: the gray mark, and its name in gray (PR-FIND-8). It is pressed like any other game. */
        val unsupported: Boolean get() = sign == Sign.UNSUPPORTED
        /** The name as a person says it. */
        val name: String = shortTitle(title)
        /** The same for putting a list in order. Both are made once, with the item: a tab puts hundreds of them in order as it is gone to. */
        val sorted: String = name.lowercase()
    }

    private val byName = compareBy<Item>({ it.sorted }, { it.key })

    /**
     * What a tab lists, in its order (PR-SCREEN-5). "Played": the games played in this emulator, the one played last first; one
     * missing on the server is not among them. "On device": the games on this device that this emulator opens, by name; one
     * missing on the server stands in its place. "On server": those the server has for this emulator that are not here, by name.
     */
    fun listed(tab: Tab, items: List<Item>): List<Item> = when (tab) {
        Tab.PLAYED -> items.filter { it.played && !it.onServer && !it.missing }.sortedWith(compareBy<Item> { -it.at }.then(byName))
        Tab.DEVICE -> items.filter { !it.onServer }.sortedWith(byName)
        Tab.SERVER -> items.filter { it.onServer }.sortedWith(byName)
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
    fun twins(items: List<Item>): Set<String> = items.groupBy { it.name to it.system }.values.filter { same ->
        // The folder tells them apart only where it is another one.
        same.size > 1 && same.mapNotNull { it.place?.substringAfterLast('/') }.distinct().size > 1
    }.flatten().mapTo(mutableSetOf()) { it.name }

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

    /**
     * Where the highlight goes from [at] when the games right below or above it are [missing] on the server: the next game that can be stood
     * on in its column of [across], else the nearest in the next row that has one. Null when there is none any more in that direction.
     */
    fun over(missing: List<Boolean>, at: Int, across: Int, down: Boolean): Int? {
        val step = if (down) across else -across
        generateSequence(at + step) { it + step }.takeWhile { it in missing.indices }.firstOrNull { !missing[it] }?.let { return it }
        val rows = if (down) at / across + 1..missing.lastIndex / across else (0 until at / across).reversed()
        for (row in rows) (row * across until minOf((row + 1) * across, missing.size)).filter { !missing[it] }.minByOrNull { kotlin.math.abs(it % across - at % across) }?.let { return it }
        return null
    }

    /**
     * Where games are ticked: in the grid, under "On server" and in Search. A tick stands where it was made and nowhere else: left
     * for another tab, the list, Search or another page, all of them are gone, and so is their card (PR-GAME-5.4).
     */
    fun ticks(tab: Tab, list: Boolean, searching: Boolean): Boolean = !list && (tab == Tab.SERVER || searching)

    /** The games ticked that can still be downloaded: one that began to download meanwhile is no longer among them. */
    fun ticked(items: List<Item>, picked: Set<String>, moves: Map<String, Moving>): List<Item> = items.filter { it.onServer && it.key in picked && it.key !in moves }.distinctBy { it.key }

    /** What the bottom card says of the ticked games: the count, the size, the room left and where they go. None with nothing ticked. */
    fun chosen(ticked: List<Item>, free: Long?, goesTo: String): BottomCards.Ticked? =
        if (ticked.isEmpty()) null else BottomCards.Ticked(ticked.size, ticked.sumOf { it.bytes }, free, goesTo)

    /** Every letter at the right edge, always all of them, in the same places (PR-SCREEN-5): # for what begins with no letter, then A to Z. */
    val LETTERS: List<Char> = listOf('#') + ('A'..'Z')

    /** The letters that have a game to go to: the others are dimmed and cannot be chosen. A game missing on the server is none to go to. */
    fun letters(items: List<Item>): Set<Char> = items.filterNot { it.missing }.mapTo(linkedSetOf()) { letterOf(it.name) }

    /** The first game of a letter: choosing the letter brings it to the top, with the highlight on it. */
    fun firstOf(items: List<Item>, letter: Char): Int = items.indexOfFirst { !it.missing && letterOf(it.name) == letter }

    /** The letters stand there while the games are sorted by name, in the grid and in the list. Search has none. */
    fun hasLetters(order: Order, searching: Boolean): Boolean = order == Order.NAME && !searching

    const val NO_RESULTS = "No results"
    const val SEARCH_HINT = HomePage.SEARCH_HINT


    /**
     * The one line in the place of the games when there are none. Null while the games have not been read: the page then
     * says that it is reading. Under "On server" an empty list says that the server is not reached, when it is not.
     */
    fun empty(tab: Tab, searching: Boolean, typed: Boolean, read: Boolean, standing: LookEnd, /** The server took this device again, and is being asked. */ checking: Boolean = false): String? = when {
        searching && !typed -> SEARCH_HINT
        !read -> null
        searching -> NO_RESULTS
        tab == Tab.SERVER && standing != LookEnd.FINE -> if (checking) Engine.CHECKING else standing.words
        else -> if (tab == Tab.PLAYED) "No games played" else "No games found"
    }

    /** Where a game on the server goes on this device, and the newest save the server holds, left out when it holds none. */
    fun serverWays(goesTo: String?, newestSave: String?): List<GamePage.Way> =
        listOfNotNull(goesTo?.let { GamePage.way("Game", it) }, newestSave?.takeIf { it.isNotEmpty() }?.let { GamePage.Way("Saves", null, listOf(it)) })

    /** The room left on the device, beside "Download". */
    fun room(free: Long?): String = free?.let { size(it) + " free" }.orEmpty()

    /** What stands beside the mark of a game on the server. */
    fun serverWord(moving: Moving?): String = when (moving?.how) { null -> "On server"; Move.DOWNLOADING -> "Downloading"; Move.WAITING -> WAITING_WORD }

    /** The newest save the server holds of a game, by its time and device, such as "25 Dec, 10:40 PM from Nova". Null with none. */
    fun newestSave(at: Long, device: String?, time: (Long) -> String): String? = if (at <= 0) null else time(at) + if (device.isNullOrEmpty()) "" else " from $device"

    /** The first game the highlight can stand on: one that is missing on the server is passed over. */
    fun first(items: List<Item>): Item? = items.firstOrNull { !it.missing }
}

/**
 * What a page hands to the bottom card, which the frame draws: the games ticked on an emulator's page and what Download does,
 * a "Delete" that was refused, a restore that failed or could not start, and the one game a game's page is about.
 */
object PageCards {
    var ticked by mutableStateOf<BottomCards.Ticked?>(null)
        private set
    /** The page whose ticked games they are: several emulators' pages can lie on each other, and only the one that is shown has a card. */
    private var ticksOf: Any? = null
    fun ticks(page: Any, games: BottomCards.Ticked?, get: () -> Unit) { ticksOf = page; ticked = games; download = get }
    /** [page] is hidden or gone: its card goes with it, and never another page's. */
    fun left(page: Any) { if (ticksOf === page) { ticksOf = null; ticked = null; download = null } }
    var notDeleted by mutableStateOf<BottomCards.GameFile?>(null)
        private set
    var notRestored by mutableStateOf<BottomCards.GameSave?>(null)
        private set
    /** A restore that could not start because the game is running: the card stays until the game is closed, or the game's details are left. */
    var gameOpen by mutableStateOf<BottomCards.GameSave?>(null)
    /** The game whose page is shown. */
    var game by mutableStateOf<BottomCards.OneGame?>(null)
    /** How often one of two saves was picked on the bottom card: the page then shows the one in use. */
    var picks by androidx.compose.runtime.mutableIntStateOf(0)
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
internal fun Engine.emulatorModel(entries: List<Entry>, id: String, off: Boolean, unread: Boolean = false): EmulatorModel {
    pageReadForTest?.invoke()
    val here = pageGames(entries, id)
    val there = entries.mapNotNull { it.game }.filter { it.canFetch && id in library.owners(it.system) }.distinctBy { it.key }
    val limited = limitsOf(id)
    val items = here.map { itemOf(it, off, unread) } + there.map { EmulatorPage.Item(it.key, it.title, it.system, onServer = true, bytes = it.sizeBytes, sign = Sign.UNSUPPORTED.takeIf { _ -> limited(it) }) }
    return EmulatorModel(items, here.associateBy { it.key }, there.associateBy { it.key })
}

/** A game on this device as an emulator's page lists it, and as Search on Home shows it: the same card everywhere. */
internal fun Engine.itemOf(game: Game, off: Boolean, unread: Boolean = false): EmulatorPage.Item {
    val discs = game.entries.mapNotNull { it.game }.distinctBy { it.key }
    return EmulatorPage.Item(
        game.key, game.title, game.system, missing = game.missing, played = game.played && !game.missing, at = game.at,
        // The same file in two folders is one game: it counts once.
        bytes = discs.distinctBy { one -> one.rom?.let { it.id to one.sizeBytes } ?: one.key }.sumOf { it.sizeBytes }.takeIf { it > 0 } ?: game.rom?.sizeBytes ?: 0,
        // The same mark as on the game's page (PR-SCREEN-3): gray for a game with no save yet; none while the emulator's sync is
        // off (PR-FIND-6), and none for a game the server lacks.
        sign = if (game.missing) null else if (game.unsupported) Sign.UNSUPPORTED else GamePage.sign(off, game.played, signOf(game), downloading = false, unread = unread),
        place = game.rom?.local?.path?.let { java.io.File(it).parentFile?.invariantSeparatorsPath },
    )
}

/**
 * An emulator's page, drawn. The bar holds Disko, Back with the emulator's icon, the three tabs (or Search in their
 * place), and on the right Search, Sort, View and the gear. Under it the games, as a list with the game the highlight is
 * on beside it, or as a grid. At the right edge the letters, in both.
 */
@Composable
fun EmulatorScreen(engine: Engine, id: String, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val library by engine.library.flow.collectAsState()
    val entries = rememberEntries(engine)
    val stateStatuses by engine.states.collectAsState()
    val facts = LocalCardFacts.current
    val found = remember { Emulators.installed(context).firstOrNull { it.emulator.id == id } }
    // Sync switched off: the games are listed as usual and carry no mark. The gear carries no dot for it (PR-FIND-6).
    val off = facts.off.any { it.id == id }
    // Locked, or a save folder to choose: the gear carries a red dot, and the bottom card has the one thing to do (PR-FIND-7).
    val needs = !off && (facts.locked.any { it.id == id } || facts.choose.any { it.id == id })
    LaunchedEffect(LocalVisit.current) { engine.library.refreshSoon() }
    val read = library.read
    val unread = facts.unread(id)
    val model by produceState(keptPage[id], entries, stateStatuses, read, off, unread) {
        if (read) value = withContext(Dispatchers.IO) { engine.emulatorModel(entries, id, off, unread) }.also { keptPage[id] = it }
    }
    val items = model?.items.orEmpty()
    val moves = remember(library.transfers) { EmulatorPage.moves(library) }

    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    // The games ticked, and the list they were ticked in. They are the page's own: it keeps them under a page opened on top, and they go with it.
    var picks by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var picksOf by rememberSaveable { mutableStateOf("") }
    val tabKept = remember(id) { sticky("emu:$id:games", EmulatorPage.Tab.PLAYED.id) }
    var tab by remember { mutableStateOf(EmulatorPage.Tab.kept(tabKept.value)) }
    LaunchedEffect(tab) { tabKept.value = tab.id }
    // The game the highlight is on in the list view: the right side follows it.
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    // Led to by "Also in", or by a result of Home's Search: the page begins on that game, whatever it showed before. Taken once.
    var arrival by remember { mutableStateOf<Arrival?>(null) }
    var toPlace by remember { mutableStateOf<AlsoIn.Which?>(null) }
    AlsoIn.wanted?.takeIf { it.first == id }?.let { (_, game) ->
        if (toPlace != game) { arrival = Arrival(game.key); toPlace = game; tab = if (game.fetch) EmulatorPage.Tab.SERVER else EmulatorPage.Tab.DEVICE; selected = game.key; searchOpen = false; query = "" }
        androidx.compose.runtime.SideEffect { AlsoIn.taken() }
    }
    // Where it stands on this page, once its games are known: the same file, or the same game of the server's from another folder.
    if (toPlace != null && model != null) {
        val game = toPlace!!
        fun isIt(entry: Entry?): Boolean = entry != null && (game.rom != null && (entry.game?.rom?.id ?: entry.status?.let(engine::romIdOf)) == game.rom || game.file != null && (entry.game?.local?.path ?: entry.status?.game) == game.file)
        val here = items.filter { !it.missing && it.onServer == game.fetch }
        val one = here.firstOrNull { it.key == game.key } ?: here.firstOrNull { isIt(model!!.entry(it)) }
        if (one != null) { selected = one.key; if (!game.fetch && EmulatorPage.listed(EmulatorPage.Tab.DEVICE, items).none { it.key == one.key }) tab = EmulatorPage.Tab.PLAYED; if (arrival?.game != one.key) arrival = Arrival(one.key) } else arrival = null
        toPlace = null
    }
    val order = EmulatorPage.order(tab)
    // The view is one choice for all emulators.
    var list by remember(LocalVisit.current) { mutableStateOf(engine.store.flag("emu:list", true)) }
    fun switchView() { list = !list; engine.store.setFlag("emu:list", list) }
    val typed = query.isNotBlank()
    val shown = remember(items, tab, order, searchOpen, query) { if (searchOpen) EmulatorPage.found(query, items) else EmulatorPage.listed(tab, items) }
    val twins = remember(shown) { EmulatorPage.twins(shown) }

    val place = LocalPlace.current
    val first = EmulatorPage.first(shown)?.key
    var stood by remember { mutableStateOf(false) }
    var led by remember(arrival) { mutableStateOf(false) }
    // A game to go to, such as a chosen letter's first, is told to the list or the grid that is shown.
    val jump = remember { mutableStateOf<String?>(null) }
    // The highlight is always on something: the first game as the page opens and as a tab is gone to. Come back to, it stands where it stood.
    androidx.compose.runtime.SideEffect { place?.first = first?.let { "game:$it" } }
    LaunchedEffect(tab, list, searchOpen, first != null, arrival) {
        if (first == null) return@LaunchedEffect
        val to = arrival?.game?.takeIf { game -> shown.any { it.key == game } }
        if (to != null && !led) { led = true; stood = true; place?.owed = null; place?.first = "game:$to"; if (list) place?.ask = "game:$to" else jump.value = to; return@LaunchedEffect }
        val cameBack = !stood && place?.owed != null
        stood = true
        if (!cameBack && !searchOpen) place?.ask = "game:$first"
    }
    fun closeSearch() { searchOpen = false; query = "" }
    androidx.activity.compose.BackHandler(enabled = searchOpen && LocalShown.current) { closeSearch() }
    // Y is Search, Select is View and Start is the gear, here as on every page that has them (PR-SCREEN-7).
    OnPad(PadKey.Y, enabled = !searchOpen) { searchOpen = true }
    OnPad(PadKey.SELECT, enabled = !searchOpen) { switchView() }
    OnPad(PadKey.START) { open("link|$id") }

    // The room left where games are downloaded to, and where they go.
    val free by produceState<Long?>(null, library.games) { value = withContext(Dispatchers.IO) { engine.library.freeBytes() } }
    val roots = remember(library.games, library.romsFolder) { listOfNotNull(engine.library.romsRoot) }
    val shownNow = LocalShown.current
    // The games ticked under "On server": the bottom card has their count, their size and Download. Out of sight there are none.
    val inView = listOf(tab.id, list, searchOpen).joinToString()
    LaunchedEffect(inView) { if (picksOf != inView) { picks = emptyList(); picksOf = inView } }
    val picked = remember(picks, picksOf, inView) { if (picksOf == inView && EmulatorPage.ticks(tab, list, searchOpen)) picks.toSet() else emptySet() }
    val ticked = remember(items, picked, moves) { EmulatorPage.ticked(items, picked, moves) }
    val download: (List<EmulatorPage.Item>) -> Unit = { which ->
        val games = which.mapNotNull { model?.files?.get(it.key) }
        picks = picks - which.map { it.key }.toSet()
        if (games.isNotEmpty()) engine.library.download(games)
    }
    val page = remember { Any() }
    LaunchedEffect(ticked, free, roots, shownNow) {
        // A page opened from this one is on top: the bottom card is that page's.
        if (!shownNow) return@LaunchedEffect PageCards.left(page)
        // Without a games folder nothing can be downloaded: the card that asks for one comes up in its place.
        PageCards.ticks(page, if (roots.isEmpty()) null else EmulatorPage.chosen(ticked, free, shortPlace(roots.first().path))) { download(ticked) }
    }
    DisposableEffect(Unit) { onDispose { PageCards.left(page) } }

    val openGame: (EmulatorPage.Item) -> Unit = { item -> open(gamePage(item.key, id)) }
    val tick: (EmulatorPage.Item) -> Unit = { item -> picks = if (item.key in picks) picks - item.key else picks + item.key }
    // The day it was last saved, such as "25 Dec".
    val day: (Long) -> String = remember { { at: Long -> savedDay(at) } }

    // The game the highlight is on, for the letter that is marked. Read by the letters alone.
    val standing = remember(tab, list, searchOpen) { mutableStateOf<String?>(null) }
    // What is being restored of a game, or was: kept however often its details are drawn anew.
    val restorings = remember { HashMap<String, Restoring>() }
    val letters = EmulatorPage.hasLetters(order, searchOpen)
    val toLetter: () -> Boolean = {
        val on = (standing.value ?: selected)?.let { key -> shown.firstOrNull { it.key == key } } ?: EmulatorPage.first(shown)
        if (letters && on != null) { place?.ask = letterId(letterOf(on.name)); true } else false
    }
    // Another tab, or another view of it, is another page to the highlight: it does not fly across.
    androidx.compose.runtime.CompositionLocalProvider(LocalHighlightPage provides listOf(id, tab, searchOpen, list, order, arrival)) {
    Box(Modifier.fillMaxSize()) {
        val foot = LocalFoot.current
        val line = EmulatorPage.empty(tab, searchOpen, typed, model != null && library.known, facts.standing, engine.readmitted)
        if (shown.isEmpty()) { if (line != null) Words(line, Look.Body, Modifier.align(Alignment.Center), Px.Dim) else Reading("Reading your games", Modifier.align(Alignment.Center)) }
        else BoxWithConstraints(Modifier.fillMaxSize().padding(start = 2.dp, end = LettersRoom)) {
            val high = maxHeight
            androidx.compose.runtime.key(tab, searchOpen, list, order, arrival) {
                if (list) GamesList(engine, id, model!!, shown, twins, moves, selected, arrival, high, foot, free, roots, day, jump, toLetter, { selected = it; standing.value = it }, download, restorings, open)
                else GamesGrid(engine, model!!, shown, twins, moves, picked, foot, day, jump, toLetter, { standing.value = it }) { item ->
                    when (EmulatorPage.press(item, false, moves[item.key])) { EmulatorPage.Press.OPEN -> openGame(item); EmulatorPage.Press.TICK -> tick(item); else -> Unit }
                }
            }
        }
        if (letters && shown.isNotEmpty()) Letters(shown, { (standing.value ?: selected)?.let { key -> shown.firstOrNull { it.key == key } } ?: EmulatorPage.first(shown) }, Modifier.align(Alignment.TopEnd), back = {
            (standing.value ?: selected ?: first)?.let { place?.ask = if (shown.any { one -> one.key == it }) "game:$it" else "game:$first" }
        }) { letter -> shown.getOrNull(EmulatorPage.firstOf(shown, letter))?.let { jump.value = it.key } }
        // How many games "Played" lists, said for a screen reader and for the check on a handheld that reads the page. Nothing is drawn.
        Box(Modifier.size(1.dp).semantics { contentDescription = "Games listed: " + items.count { it.played && !it.missing && !it.onServer } })
        PageBar(
            null, back, found?.icon, spoken = shortTitle(found?.label ?: Emulators.nameOf(id)), letter = !searchOpen,
            right = {
                BarPiece {
                    PieceControl("Search", PxIcon.Search, PadKey.Y, on = searchOpen, close = true) { if (searchOpen) closeSearch() else searchOpen = true }
                    // It shows what a press leads to.
                    PieceControl("View", if (list) PxIcon.Grid else PxIcon.Queue, PadKey.SELECT, close = true) { if (!searchOpen) switchView() }
                    PieceControl("Settings", PxIcon.Gear, PadKey.START, dot = needs, close = true) { open("link|$id") }
                }
            },
            middle = {
                if (searchOpen) SearchPiece(query, { query = it }, down = { first?.let { place?.ask = "game:$it" } }) { closeSearch() }
                else Tabs(EmulatorPage.Tab.entries.map { Tab(it.word) }, tab.ordinal, keys = true, close = true) { tab = EmulatorPage.Tab.entries[it] }
            },
        )
    }
    }
}

/**
 * "Also in" pressed in the list view: the same game on another emulator's page, in the same view (PR-SCREEN-5). And a game that is only
 * on the server, found by Search on Home: that game under "On server", where it is downloaded (PR-GAME-5). The page takes it
 * from here as it is gone to, and it is gone then: opened in any other way, or come back to, a page stands as always.
 */
internal object AlsoIn {
    /** The game: its key on the page left, its number on the server and its file here. On another emulator's page it may go by another key. */
    data class Which(val key: String, val rom: Long?, val file: String?, /** It is not here yet: it stands under "On server". */ val fetch: Boolean = false)
    private val to = mutableStateOf<Pair<String, Which>?>(null)
    /** The emulator gone to, and the game. */
    val wanted: Pair<String, Which>? get() = to.value
    fun go(emulator: String, game: Which, open: (String) -> Unit) { to.value = emulator to game; open(HomePage.route(emulator)) }
    fun taken() { to.value = null }

    /**
     * The pages after going to [page]: one that is open already is gone back to, and those opened after it are closed. So however
     * often the player goes from one emulator to the next, no more pages stand on each other than there are emulators.
     */
    fun stack(now: List<String>, page: String): List<String> = now.indexOf(page).let { if (it < 0) now + page else now.take(it + 1) }
}

/**
 * The moment after "Also in" has led to a game's row: the row is filled with the accent and everything else steps back, so that
 * the eye finds it, and then the page is as always. Once for each jump. How strong it is is read where things are drawn and
 * nowhere else: no row is made anew for it.
 */
internal class Arrival(val game: String) {
    var strength by androidx.compose.runtime.mutableFloatStateOf(1f)
        private set
    /** It has been seen: it does not come a second time. */
    var begun = false
    fun at(millis: Long) { strength = of(millis) }
    fun end() { strength = 0f }

    companion object {
        const val HOLDS = 200L
        const val LASTS = 600L
        /** How much of its strength the other rows and the details lose at the full. */
        const val ROWS = 0.72f
        const val DETAILS = 0.35f
        fun of(millis: Long): Float = if (millis <= HOLDS) 1f else if (millis >= LASTS) 0f else (1f - (millis - HOLDS).toFloat() / (LASTS - HOLDS)).let { it * kotlin.math.sqrt(it) }
    }
}

/** The room the letters stand in at the right edge: it stays free while they are not shown, so nothing moves when the order changes. */
private val LettersRoom = 27.dp
private fun letterId(letter: Char): String = "letter:$letter"

/**
 * The letters at the right edge (PR-SCREEN-5): all of them, always, in the same places and of one size. One without a game is
 * dimmed and cannot be chosen; that of the game the highlight is on ([on]) is marked. Left goes [back] to the games.
 */
@Composable
private fun Letters(shown: List<EmulatorPage.Item>, on: () -> EmulatorPage.Item?, modifier: Modifier, back: () -> Unit, choose: (Char) -> Unit) {
    val have = remember(shown) { EmulatorPage.letters(shown) }
    val current by androidx.compose.runtime.rememberUpdatedState(on)
    val marked by remember(shown) { androidx.compose.runtime.derivedStateOf { current()?.let { letterOf(it.name) } } }
    Column(
        modifier.offset(x = 7.dp).width(26.dp).fillMaxHeight().padding(top = ContentTop + 2.dp, bottom = 12.dp)
            .onPreviewKeyEvent { event -> if (event.key == Key.DirectionLeft) { if (event.type == KeyEventType.KeyDown) back(); true } else event.key == Key.DirectionRight }
            .focusGroup(),
    ) {
        for (letter in EmulatorPage.LETTERS) {
            val here = letter in have
            val source = remember { MutableInteractionSource() }
            val focused by source.collectIsFocusedAsState()
            val lit = letter == marked
            Box(
                Modifier.weight(1f).fillMaxWidth()
                    .then(if (here) Modifier.place(letterId(letter)) else Modifier).padding(horizontal = 5.dp).highlight(focused, Look.Little)
                    .drawBehind { if (lit) drawRoundRect(Px.Accent, cornerRadius = androidx.compose.ui.geometry.CornerRadius(Look.Little.toPx())) }
                    .semantics { contentDescription = "Letter $letter" }
                    .then(if (here) Modifier.clickable(interactionSource = source, indication = null, role = Role.Button) { choose(letter) } else Modifier),
                contentAlignment = Alignment.Center,
            ) { Text(letter.toString(), color = if (lit) Px.OnAccent else Px.Quiet.copy(alpha = if (here) 1f else 0.4f), fontFamily = AppFont, fontWeight = if (lit) FontWeight.Bold else FontWeight.Normal, fontSize = Look.Small, lineHeight = 12.sp, maxLines = 1, softWrap = false) }
        }
    }
}

/** The line under a game's name: its mark, the storage icon, and its words; a bar in the place of the size while it downloads. */
@Composable
private fun MarkLine(item: EmulatorPage.Item, line: EmulatorPage.Line, mark: Boolean, modifier: Modifier = Modifier) {
    Row(modifier.height(16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (mark && item.sign != null && !item.missing) SignMark(item.sign, 14.dp, spoken = null)
        if (mark && !item.missing) EmulatorPage.storage(item)?.let { PixelIcon(it, 12.dp, Px.Quiet) }
        Words(if (line.bar != null) line.text + " ·" else line.text, Look.Small, color = Px.Dim, lines = 1)
        if (line.bar != null) PixelBar(line.bar, Modifier.width(44.dp))
    }
}

private fun spoken(item: EmulatorPage.Item, line: EmulatorPage.Line): String =
    listOfNotNull(item.name, item.sign?.spoken, line.text.ifEmpty { null }, if (line.bar != null) "Downloading" else null).joinToString(": ")

/** The cards of the grid that are made now, by game: what the highlight goes to by place. */
private class Made(private val grid: androidx.compose.foundation.lazy.grid.LazyGridState) {
    class Card { val focus = androidx.compose.ui.focus.FocusRequester(); var lies: androidx.compose.ui.layout.LayoutCoordinates? = null }
    val cards = HashMap<String, Card>()

    private fun take(key: String): Boolean = cards[key]?.takeIf { it.lies?.isAttached == true }?.let { runCatching { it.focus.requestFocus() }.isSuccess } == true

    /**
     * Puts the highlight on the card at [index] before this returns. For one that is not made yet the grid is moved there and back between
     * two pictures, so that it is made: nothing of that is seen. What has the highlight stays made, and the grid then scrolls to it by itself.
     */
    fun goTo(key: String, index: Int): Boolean {
        if (grid.layoutInfo.visibleItemsInfo.any { it.index == index } && take(key)) return true
        var moved = 0f
        try {
            for (n in 1..MOST) {
                val seen = grid.layoutInfo.visibleItemsInfo; val first = seen.firstOrNull() ?: return false; val last = seen.last()
                if (index in first.index..last.index) return take(key)
                // Rows are all of one height: how far it is follows from their number.
                val across = seen.count { it.row == first.row }.coerceAtLeast(1); val pitch = first.size.height + grid.layoutInfo.mainAxisItemSpacing
                val rows = if (index > last.index) index / across - last.index / across else index / across - first.index / across
                val gone = grid.dispatchRawDelta(rows * pitch.toFloat()); moved += gone
                if (gone == 0f) return take(key)
            }
            return false
        } finally { if (moved != 0f) grid.dispatchRawDelta(-moved) }
    }
    private companion object { const val MOST = 6 }
}

/**
 * The grid view (PR-SCREEN-6): one card for each game. Five stand in a row on the wide screen and four on the nearly square
 * one, as on Home. Right from the last card of a row leads to the letters.
 */
@Composable
private fun GamesGrid(
    engine: Engine, model: EmulatorModel, shown: List<EmulatorPage.Item>, twins: Set<String>, moves: Map<String, EmulatorPage.Moving>, picked: Set<String>,
    foot: Dp, day: (Long) -> String, jump: androidx.compose.runtime.MutableState<String?>, toLetter: () -> Boolean, stand: (String) -> Unit, press: (EmulatorPage.Item) -> Unit,
) {
    val place = LocalPlace.current
    // Kept while a page opened from this one is on top: come back to, the grid is where it was left.
    val state = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val made = remember(state) { Made(state) }
    val to = jump.value
    LaunchedEffect(to) { if (to != null) { shown.indexOfFirst { it.key == to }.let { if (it >= 0) state.scrollToItem(it) }; place?.ask = "game:$to"; jump.value = null } }
    // Moved by a finger there is no highlight: the letter goes with the first game that is shown (PR-SCREEN-5).
    val byFinger = androidx.compose.ui.platform.LocalInputModeManager.current.inputMode == androidx.compose.ui.input.InputMode.Touch
    val upTo = with(androidx.compose.ui.platform.LocalDensity.current) { ContentTop.roundToPx() }
    LaunchedEffect(byFinger, shown) {
        if (byFinger) androidx.compose.runtime.snapshotFlow { if (!state.isScrollInProgress) null else state.layoutInfo.visibleItemsInfo.firstOrNull { it.offset.y + it.size.height / 2 > upTo - state.layoutInfo.beforeContentPadding }?.index }
            .collect { at -> at?.let(shown::getOrNull)?.let { stand(it.key) } }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val across = HomePage.across(maxWidth.value, maxHeight.value)
        UnderPieces(top = ContentTop, bottom = foot) { padding ->
            LazyVerticalGrid(
                GridCells.Fixed(across),
                Modifier.fillMaxSize().onPreviewKeyEvent { event ->
                    if (event.key == Key.DirectionDown || event.key == Key.DirectionUp) {
                        // The card right above or below is gone to by its place in the list, made or not, and at once: however fast it is pressed, the
                        // highlight stays in its column and is never left behind by the list. It goes over games missing on the server (PR-SCREEN-5).
                        val down = event.key == Key.DirectionDown; val at = shown.indexOfFirst { "game:" + it.key == place?.last?.value }
                        if (at < 0) return@onPreviewKeyEvent false
                        val over = EmulatorPage.over(shown.map { it.missing }, at, across, down)
                            // No game further on: it stays. So it does while the list is still on its way here, as nothing lies in its place before that.
                            ?: return@onPreviewKeyEvent state.isScrollInProgress || shown.getOrNull(if (down) at + across else at - across)?.missing == true
                        return@onPreviewKeyEvent event.type != KeyEventType.KeyDown || made.goTo(shown[over].key, over)
                    }
                    if (event.key != Key.DirectionRight) return@onPreviewKeyEvent false
                    // The last of its row that can be stood on: what is to the right of it are the letters.
                    val at = shown.indexOfFirst { "game:" + it.key == place?.last?.value }
                    val end = at >= 0 && (at + 1..minOf(at - at % across + across - 1, shown.lastIndex)).all { shown[it].missing }
                    if (!end) false else { if (event.type == KeyEventType.KeyDown) toLetter(); true }
                },
                state = state, contentPadding = padding, horizontalArrangement = Arrangement.spacedBy(CardGap), verticalArrangement = Arrangement.spacedBy(CardGap),
            ) {
                items(shown, key = { it.key }) { item ->
                    val moving = moves[item.key]
                    val card = remember(item.key) { Made.Card() }.also { made.cards[item.key] = it }
                    androidx.compose.runtime.DisposableEffect(card) { onDispose { made.cards.remove(item.key, card) } }
                    GameCard(engine, model.entry(item), item, EmulatorPage.line(item, item.name in twins, moving, day), if (EmulatorPage.tickable(item, moving)) item.key in picked else null, made = Modifier.focusRequester(card.focus).onPlaced { card.lies = it }, stand = { stand(item.key) }) { press(item) }
                }
            }
        }
    }
}

/**
 * One game's card in the grid: its whole cover on a plate in a soft tint of the cover's own color, its name, and one line
 * with its mark, a storage icon, the console and the day it was last saved. A game on the server has a dimmed cover on a
 * gray plate and a box to tick ([ticked], null for none). A game missing on the server is grayed and says so in the place
 * of that line: the highlight passes over it, and a tap on it does nothing.
 */
@Composable
internal fun GameCard(engine: Engine, entry: Entry?, item: EmulatorPage.Item, line: EmulatorPage.Line, ticked: Boolean?, id: String = "game:" + item.key, made: Modifier = Modifier, stand: () -> Unit = {}, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val picture = rememberPicture(engine, entry, item.system)
    val gray = Look.coverPlate(null)
    // Quieter for a game that is not here yet, and gray for one that is missing on the server.
    val plate = if (item.missing) gray else if (item.onServer) androidx.compose.ui.graphics.lerp(picture.plate(), gray, 0.5f) else picture.plate()
    val corner = 14.dp
    Column(
        Modifier.fillMaxWidth().height(200.dp).then(if (item.missing) Modifier.graphicsLayer { alpha = 0.5f } else Modifier)
            .then(if (item.missing) Modifier else made.place(id).onFocusChanged { if (it.isFocused) stand() }.highlight(focused, corner))
            .pixelPanel(if (ticked == true) androidx.compose.ui.graphics.lerp(Px.Card, Px.Accent, if (Px.dark) 0.18f else 0.13f) else Px.Card, corner = corner)
            .semantics(mergeDescendants = true) { contentDescription = spoken(item, line) }
            .then(if (item.missing) Modifier else Modifier.clickable(interactionSource = source, indication = null, role = if (ticked != null) Role.Checkbox else Role.Button, onClick = onClick))
            .padding(start = 6.dp, end = 6.dp, top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(124.dp).drawBehind { drawRoundRect(plate, cornerRadius = androidx.compose.ui.geometry.CornerRadius(Look.Button.toPx())) }, contentAlignment = Alignment.Center) {
            GamePicture(picture, 110.dp, 110.dp, dimmed = item.onServer)
            if (ticked != null) TickBox(ticked, Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp))
        }
        TwoLines(item.name, focused, Modifier.padding(top = 3.dp).height(39.dp).fillMaxWidth(), color = if (item.unsupported) Px.Dim else Px.Ink)
        MarkLine(item, line, mark = true)
    }
}

/** How long the highlight stands on a game in the list before its details are read. */
private const val RESTED_MILLIS = 130L

/** How long the right side takes to go over from one game to the next, in place. */
private const val OVER_MILLIS = 180

/** The height of the game at the top of the right side: the same for every game, so its button and its saves never move. */
private val DetailsHeight = 166.dp

/** What the right side shows: the game it shows now, and the views it has read. A game's view is put in only once it is whole. */
private class RightSide {
    var key by mutableStateOf<String?>(null)
    val views = androidx.compose.runtime.mutableStateMapOf<String, GameView>()
    val server = androidx.compose.runtime.mutableStateMapOf<String, ServerFacts>()
}

/** What the server says of a game that is not here, for its details. */
private class ServerFacts(val item: EmulatorPage.Item, val goesTo: String?, val newest: String?, val known: Boolean)

/**
 * The list view: on the left the games; on the right the game the highlight is on, top down: its details with their button,
 * which stay, and its saves under them, which scroll. The right side keeps what it shows until the next game is whole, and
 * then goes over to it in place. Right, or A, moves the highlight from a game to its details, and left moves it back.
 */
@Composable
private fun GamesList(
    engine: Engine, id: String, model: EmulatorModel, shown: List<EmulatorPage.Item>, twins: Set<String>, moves: Map<String, EmulatorPage.Moving>,
    selected: String?, arrival: Arrival?, high: Dp, foot: Dp, free: Long?, roots: List<java.io.File>, day: (Long) -> String,
    jump: androidx.compose.runtime.MutableState<String?>, toLetter: () -> Boolean,
    select: (String) -> Unit, download: (List<EmulatorPage.Item>) -> Unit, restorings: HashMap<String, Restoring>, open: (String) -> Unit,
) {
    val place = LocalPlace.current
    val scope = rememberCoroutineScope()
    // Led to by "Also in" the list begins with that game in its middle: it is not seen going there.
    val begins = remember { arrival?.let { to -> shown.indexOfFirst { it.key == to.game } } ?: -1 }
    val state = if (begins < 0) rememberLazyListState() else rememberLazyListState(begins, with(androidx.compose.ui.platform.LocalDensity.current) { -((high - foot - ContentTop - Look.RowHeight) / 2).roundToPx() })
    val shownNow = LocalShown.current
    if (arrival != null) LaunchedEffect(arrival, shownNow) {
        // Not shown yet, or not any more: another page is over it.
        if (!shownNow) { if (arrival.begun) arrival.end(); return@LaunchedEffect }
        if (arrival.begun) return@LaunchedEffect
        arrival.begun = true
        val from = androidx.compose.runtime.withFrameMillis { it }
        while (arrival.strength > 0f) androidx.compose.runtime.withFrameMillis { now -> if (arrival.strength > 0f) arrival.at(now - from) }
    }
    val highlight = LocalHighlight.current
    if (arrival != null && highlight != null) DisposableEffect(arrival, highlight) { highlight.wider = { arrival.strength }; onDispose { highlight.wider = null } }
    val current = shown.firstOrNull { it.key == selected && !it.missing } ?: EmulatorPage.first(shown)
    val to = jump.value
    LaunchedEffect(to) { if (to != null) { shown.indexOfFirst { it.key == to }.let { if (it >= 0) state.scrollToItem(it) }; place?.ask = "game:$to"; jump.value = null } }
    // The game went from this list, as after "Delete": the highlight goes to the one that stands in its place, never to that game's own "Delete".
    val stoodAt = remember { intArrayOf(0) }
    val gone = selected != null && shown.none { it.key == selected }
    androidx.compose.runtime.SideEffect { if (!gone) stoodAt[0] = shown.indexOfFirst { it.key == selected }.coerceAtLeast(0) }
    LaunchedEffect(gone) {
        if (gone) (shown.drop(stoodAt[0]).firstOrNull { !it.missing } ?: shown.lastOrNull { !it.missing })?.let { select(it.key); place?.ask = "game:" + it.key }
    }
    // The game whose details are read: the one the highlight has come to rest on. While it only passes, nothing is read or
    // built, and what the right side shows stays.
    var rested by remember { mutableStateOf(current?.key) }
    LaunchedEffect(current?.key) { if (rested != null) delay(RESTED_MILLIS); rested = current?.key }
    val side = remember { RightSide() }
    val told = shown.firstOrNull { it.key == rested && !it.missing }
    if (told != null) androidx.compose.runtime.key(told.key) {
        if (told.onServer) ReadServer(engine, model, told, roots, side) else ReadGame(engine, id, told.key, side)
    }
    // Right, or A, before the details are the highlighted game's: they are brought at once, and the highlight goes there as they come.
    var going by remember { mutableStateOf(false) }
    LaunchedEffect(current?.key) { going = false }
    val entry = side.key?.let { key ->
        val item = shown.firstOrNull { it.key == key }
        if (item?.onServer == true) GamePage.DOWNLOAD.takeIf { moves[key] == null } else side.views[key]?.let { GamePage.entry(it.delete, it.download, it.rows.orEmpty(), it.also) }
    }
    val ready = side.key != null && side.key == current?.key
    LaunchedEffect(going, entry, ready) { if (going && ready) { going = false; entry?.let { place?.ask = it } } }
    fun enter() { if (ready) entry?.let { place?.ask = it } else { rested = current?.key; going = true } }
    fun backToGame() { current?.let { place?.ask = "game:" + it.key } }
    // Any press ends the moment of arrival, and does what it always does.
    Row(Modifier.fillMaxSize().then(if (arrival == null) Modifier else Modifier.onPreviewKeyEvent { if (it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount == 0) arrival.end(); false }), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(214f).fillMaxHeight().onPreviewKeyEvent { event ->
            // Always to this game's details, never into those of the game before.
            if (event.key != Key.DirectionRight) false else { if (event.type == KeyEventType.KeyDown) enter(); true }
        }) {
            UnderPieces(top = ContentTop, bottom = foot) { padding ->
                LazyColumn(Modifier.fillMaxSize().onPreviewKeyEvent { event ->
                    // As in the grid: over the games missing on the server, however many, to the next one that can be stood on.
                    if (event.key != Key.DirectionDown && event.key != Key.DirectionUp) return@onPreviewKeyEvent false
                    val down = event.key == Key.DirectionDown; val at = shown.indexOfFirst { "game:" + it.key == place?.last?.value }
                    if (at < 0 || shown.getOrNull(if (down) at + 1 else at - 1)?.missing != true) return@onPreviewKeyEvent false
                    val over = EmulatorPage.over(shown.map { it.missing }, at, 1, down)
                    if (over != null && event.type == KeyEventType.KeyDown) scope.launch {
                        if (state.layoutInfo.visibleItemsInfo.none { it.index == over }) state.animateScrollToItem(over)
                        place?.ask = "game:" + shown[over].key
                    }
                    true
                }, state = state, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(Look.RowGap)) {
                    items(shown, key = { it.key }) { item ->
                        val moving = moves[item.key]
                        ListRow(item, EmulatorPage.line(item, item.name in twins, moving, day), here = item.key == current?.key, arrival, onFocus = { select(item.key) }) {
                            select(item.key)
                            // A on a game does the same as right. A game that is downloading or waiting holds nothing to press.
                            if (EmulatorPage.press(item, true, moving) == EmulatorPage.Press.DETAILS && item.key == current?.key) enter()
                        }
                    }
                }
            }
        }
        val buttons = side.views[side.key]?.let(::buttonsOf).orEmpty()
        Box(
            Modifier.weight(350f).fillMaxHeight().then(if (arrival == null) Modifier else Modifier.graphicsLayer { alpha = 1f - Arrival.DETAILS * arrival.strength }).padding(top = ContentTop).onPreviewKeyEvent { event ->
                val right = when (event.key) { Key.DirectionRight -> true; Key.DirectionLeft -> false; else -> return@onPreviewKeyEvent false }
                if (event.type == KeyEventType.KeyDown) {
                    // Between two buttons that stand side by side the highlight stays inside. Else left goes back to the game, and right to the letters.
                    val beside = GamePage.beside(place?.last?.value, right, buttons)
                    if (beside != null) place?.ask = beside else if (right) toLetter() else backToGame()
                }
                true
            }.focusGroup(),
        ) {
            // The card stands still. What is in it, and the saves under it, go over from one game to the next in place.
            Box(Modifier.fillMaxWidth().height(DetailsHeight).pixelPanel(Px.Card, corner = Look.Card))
            androidx.compose.animation.AnimatedContent(
                side.key, Modifier.fillMaxSize(), label = "game",
                transitionSpec = {
                    androidx.compose.animation.fadeIn(tween(OVER_MILLIS)) togetherWith androidx.compose.animation.fadeOut(tween(OVER_MILLIS, easing = androidx.compose.animation.core.FastOutLinearInEasing)) using null
                },
            ) { key ->
                val live = transition.targetState == androidx.compose.animation.EnterExitState.Visible
                // What goes can no longer be stood on.
                CompositionLocalProvider(LocalPlace provides if (live) place else null) {
                    Box(Modifier.fillMaxSize().focusProperties { if (!live) onEnter = { cancelFocusChange() } }.focusGroup()) {
                        val view = side.views[key]; val facts = side.server[key]
                        if (facts != null) ServerDetails(engine, model, facts, moves[key], free) {
                            download(listOf(facts.item))
                            // "Download" goes, and the highlight stands on the game's row again.
                            place?.ask = "game:" + facts.item.key
                        }
                        else if (view != null) DeviceDetails(engine, view, restorings.getOrPut(view.key) { Restoring() }, foot, open)
                    }
                }
            }
        }
    }
}

/** What stands side by side in a game's details in the list view, from the left. */
private fun buttonsOf(view: GameView): List<String> = listOfNotNull(GamePage.DELETE.takeIf { view.delete }, GamePage.DOWNLOAD.takeIf { view.download }) + view.also.take(1).map(GamePage::alsoId)

/** Reads the details of a game on this device, and puts them on the right side once they are whole. It draws nothing. */
@Composable
private fun ReadGame(engine: Engine, id: String, key: String, side: RightSide) {
    val view = gameView(engine, key, id) ?: return
    if (view.rows == null) return
    androidx.compose.runtime.SideEffect {
        side.views[key] = view; side.server.remove(key)
        if (side.key != key) { val before = side.key; side.key = key; side.views.keys.filter { it != key && it != before }.forEach(side.views::remove); side.server.keys.filter { it != key && it != before }.forEach(side.server::remove) }
    }
}

/** The same for a game on the server: where it goes at once, and the newest save the server holds of it once the highlight has rested. */
@Composable
private fun ReadServer(engine: Engine, model: EmulatorModel, item: EmulatorPage.Item, roots: List<java.io.File>, side: RightSide) {
    val facts by produceState<ServerFacts?>(null, item, roots) {
        val goesTo = withContext(Dispatchers.IO) { if (roots.isEmpty()) null else runCatching { engine.library.placeOf(item.system)?.invariantSeparatorsPath }.getOrNull() }
        value = ServerFacts(item, goesTo, null, false)
        val rom = model.files[item.key]?.rom?.id ?: return@produceState
        delay(350)
        val newest = withContext(Dispatchers.IO) { engine.serverHistory(listOf(rom), emptyList())?.saves?.maxByOrNull { serverTime(it.storedAt) }?.let { EmulatorPage.newestSave(serverTime(it.storedAt), it.device, ::savedLong) } }
        value = ServerFacts(item, goesTo, newest, true)
    }
    val now = facts ?: return
    androidx.compose.runtime.SideEffect {
        side.server[item.key] = now; side.views.remove(item.key)
        if (side.key != item.key) { val before = side.key; side.key = item.key; side.server.keys.filter { it != item.key && it != before }.forEach(side.server::remove); side.views.keys.filter { it != before }.forEach(side.views::remove) }
    }
}

/** One game in the list: its mark, its name, and under it the storage icon, the console and the day it was last saved. */
@Composable
private fun ListRow(item: EmulatorPage.Item, line: EmulatorPage.Line, here: Boolean, arrival: Arrival?, onFocus: () -> Unit, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    // The game "Also in" has just led to.
    val landed = arrival?.game == item.key
    // The game the right side is about, while the highlight is in it.
    val fill = if (here && !focused) androidx.compose.ui.graphics.lerp(Px.Card, Px.Accent, if (Px.dark) 0.18f else 0.13f) else Px.Card
    Row(
        Modifier.fillMaxWidth().height(Look.RowHeight)
            .then(if (arrival != null && !landed) Modifier.graphicsLayer { alpha = (if (item.missing) 0.5f else 1f) * (1f - Arrival.ROWS * arrival.strength) } else if (item.missing) Modifier.graphicsLayer { alpha = 0.5f } else Modifier)
            .then(if (item.missing) Modifier else Modifier.place("game:" + item.key).onFocusChanged { if (it.isFocused) onFocus() }.highlight(focused, Look.RowCorner))
            .pixelPanel(fill, shadow = false, corner = Look.RowCorner)
            .then(if (landed) Modifier.drawBehind { arrival!!.strength.let { if (it > 0f) drawRoundRect(Px.Accent.copy(alpha = it), cornerRadius = androidx.compose.ui.geometry.CornerRadius(Look.RowCorner.toPx())) } } else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = spoken(item, line) }
            .then(if (item.missing) Modifier else Modifier.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick))
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        // A game on the server carries the download mark, an arrow pointing down.
        if (item.onServer && !item.unsupported) SignMark(Sign.DOWN, 16.dp, spoken = Sign.SERVER.spoken)
        else if (item.sign != null) SignMark(item.sign, 16.dp, spoken = null)
        else Box(Modifier.size(16.dp))
        // On the accent the words take the color that is read on it, and their own as soon as that is read better.
        val onAccent = if (landed) Modifier.graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent { drawContent(); arrival!!.strength.let { if (it > 0.6f) drawRect(Px.OnAccent, blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop) } } else Modifier
        Column(Modifier.weight(1f).then(onAccent), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            OneLine(item.name, focused, size = Look.Name, color = if (item.unsupported) Px.Dim else Px.Ink)
            MarkLine(item, line, mark = false)
        }
    }
}

/** The distance from one line of a game's details to the next, the same for all of them. */
private val DetailLine = 13.25.dp

private val DetailWords = 10.25.sp

/** What is said of a game, with the time of its save behind it where its line has room for both: where it has not, the [short] form stands, the words alone, so that nothing is cut. */
@Composable
private fun SaidWords(said: String, short: String) {
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(contentAlignment = Alignment.CenterStart) {
        val room = constraints.maxWidth
        val fits = remember(said, room) { measure.measure(said, androidx.compose.ui.text.TextStyle(fontFamily = AppFont, fontSize = DetailWords), softWrap = false, maxLines = 1).size.width <= room }
        LineWords(if (fits) said else short, Px.Dim, DetailWords)
    }
}

/** The game at the top of the right side: its cover, its name, its mark with its words, its lines, and under them its button. */
@Composable
private fun SideDetails(engine: Engine, entry: Entry?, system: String, dimmed: Boolean, name: String, said: String, about: String, ways: List<GamePage.Way>, /** Beside its words, only for a game that is not supported: any other mark is on its row. */ mark: Sign? = null, /** What is said where the line has no room for all of it. */ short: String = said, buttons: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    var moving by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().height(DetailsHeight).onFocusChanged { moving = it.hasFocus }.padding(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 9.dp)) {
        Row(Modifier.height(112.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GameFace(engine, entry, system, 84.dp, 112.dp, dimmed)
            // All of it beside the cover. Every line has its own height, at one distance from the next, so going from game to game
            // only the words change. The folders are the last: a long one goes on below, with room for two of them.
            Column(Modifier.weight(1f).height(112.dp)) {
                Box(Modifier.height(19.dp), contentAlignment = Alignment.CenterStart) { OneLine(name, moving, Modifier.wrapContentHeight(Alignment.CenterVertically, unbounded = true), size = 15.sp) }
                // No mark: the game's row beside it has it. Only that a game is not supported is said here in full.
                for (one in listOf(said, about)) Row(Modifier.height(DetailLine), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (mark != null && one == said) SignMark(mark, 11.5.dp, spoken = null)
                    if (one == said && short != said) SaidWords(said, short) else LineWords(one, Px.Dim, DetailWords)
                }
                Ways(ways, DetailWords, DetailLine, 36.dp, tight = true)
            }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, content = buttons)
    }
}

/**
 * The details of a game on the server: its dimmed cover, its name, its console and size, "Game" with where it goes,
 * "Saves" with the newest save the server holds, and under them "Download" and the room left. While the game downloads
 * or waits, nothing stands where "Download" stood.
 */
@Composable
private fun ServerDetails(engine: Engine, model: EmulatorModel, facts: ServerFacts, moving: EmulatorPage.Moving?, free: Long?, download: () -> Unit) {
    val item = facts.item
    SideDetails(engine, model.entry(item), item.system, true, item.name, if (item.unsupported && moving == null) Sign.UNSUPPORTED.word else EmulatorPage.serverWord(moving), GamePage.about(item.system, item.bytes, 1, 1), EmulatorPage.serverWays(facts.goesTo, facts.newest.takeIf { !item.unsupported }), Sign.UNSUPPORTED.takeIf { item.unsupported && moving == null }) {
        if (moving == null && model.files[item.key] != null) PixelButton("Download", download, Modifier.place(GamePage.DOWNLOAD), compact = true, small = true)
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        Text(EmulatorPage.room(free), color = Px.Dim, fontFamily = AppFont, fontSize = Look.Small, maxLines = 1, softWrap = false)
    }
}

/**
 * A game on this device, on the right side of the list view: the same as the game's page (PR-SCREEN-5). Its details with
 * "Delete", "Download" beside it while discs are missing, and "Also in"; under them its saves and save states in this
 * emulator, the newest first, which scroll. A choice between two saves, and a restore that cannot start or failed, are in
 * the bottom card.
 */
@Composable
private fun DeviceDetails(engine: Engine, view: GameView, restoring: Restoring, foot: Dp, open: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val rows = view.rows.orEmpty()
    Column(Modifier.fillMaxSize()) {
        SideDetails(engine, view.entry, view.system, false, view.name, view.saidBeside(), view.about, view.ways, Sign.UNSUPPORTED.takeIf { view.unsupported }, view.shortBeside()) {
            GameButtons(engine, view, small = true, open = open)
        }
        if (rows.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = foot), contentAlignment = Alignment.Center) { NoSaves(view, view.standing == LookEnd.REFUSED && !engine.refused) }
        else SavesList(engine, scope, restoring, view, rows, foot, small = true, Modifier.weight(1f))
    }
}
