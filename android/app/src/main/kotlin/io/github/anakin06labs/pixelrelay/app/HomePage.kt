package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.layout.offset
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * Home (PR-SCREEN-5): emulators only. The "Last played" card first, then one card for each emulator: its icon on a plate,
 * its name, and its mark with its words. No status line, no list of saves that moved and no list of games: how things stand is
 * on the cards' marks and in the bottom card, and games are inside their emulators.
 */
object HomePage {
    /** One emulator's card: its icon, its name and its mark with its words, so every card is the same. */
    data class Card(val id: String, val name: String, val sign: Sign, /** When it was last saved in. */ val at: Long = 0, /** Of one that is not installed: what the large card says under it. */ val note: String = "", /** What stands beside the mark. */ val said: String = sign.word) {
        /** The same for a screen reader: the mark's own words, unless the card says something else. */
        val spoken: String get() = if (said == sign.word) sign.spoken else said
        /** Its emulator is not installed: it stands gray, and asks to be hidden when it is pressed. */
        val gone: Boolean get() = sign == Sign.GONE
    }

    /** The game played last, on the one card with box art. */
    /** The game last played as it is kept on the device, so that its card stands on Home from the first moment. How its save stands is never kept: that is decided anew. */
    data class KeptLast(val key: String, val route: String, val title: String, val system: String, val at: Long, val emulator: String?) {
        fun text(): String = listOf(key, route, title, system, at.toString(), emulator.orEmpty()).joinToString("\t") { it.replace('\t', ' ') }

        companion object {
            fun read(text: String?): KeptLast? = text?.split('\t')?.takeIf { it.size == 6 }?.let { KeptLast(it[0], it[1], it[2], it[3], it[4].toLongOrNull() ?: return null, it[5].ifEmpty { null }) }
        }
    }

    data class Last(val key: String, val route: String, val title: String, val system: String, val line: String, /** None while its emulator's sync is off. */ val sign: Sign?)

    /** How many emulator cards stand in a row: four on a wide screen, three on a nearly square one. */
    fun across(width: Float, height: Float): Int = if (height > 0f && width / height < 1.5f) 3 else 4

    /** The height of a card in the grid, and of the plate its picture stands on: the same on every screen. */
    val CARD = 198.dp
    val PLATE = 133.dp

    /**
     * An emulator's mark on Home (PR-SCREEN-3), from how the last check left it. Gray: it waits for its first save, its
     * sync is off, or the server is not reached. Red: something needs the player. [choose] are the emulators whose save
     * folder is to be chosen. That a game is missing on the server is said on that game, never here.
     */
    fun sign(tile: Engine.Tile, choose: Set<String> = emptySet()): Sign = when {
        tile.say == Engine.TileSay.GONE -> Sign.GONE
        tile.say == Engine.TileSay.OFF || tile.say == Engine.TileSay.PAUSED -> Sign.PAUSED
        tile.say == Engine.TileSay.LOCKED -> Sign.LOCKED
        tile.id in choose || tile.say in setOf(Engine.TileSay.UNREACHABLE, Engine.TileSay.STATES_UNREACHABLE, Engine.TileSay.USAGE, Engine.TileSay.REFUSED) -> Sign.NEEDS
        tile.say in setOf(Engine.TileSay.SAVE_ONCE, Engine.TileSay.NO_SAVES, Engine.TileSay.WAITS) -> Sign.WAITING
        // It has saves, and whether they are the ones in use is not known before the next save in the game: gray, and nothing is asked (PR-SYNC-5.3).
        tile.say in setOf(Engine.TileSay.NO_ANSWER, Engine.TileSay.FAILED, Engine.TileSay.NO_FILES, Engine.TileSay.UNTOLD, Engine.TileSay.LAST_SAVE) -> Sign.AWAY
        tile.mark == Engine.Mark.NEEDS -> Sign.NEEDS
        tile.say == Engine.TileSay.NEWER -> Sign.NEWER
        tile.mark == Engine.Mark.GOING -> Sign.CHECKING
        tile.mark == Engine.Mark.SYNCED -> Sign.SYNCED
        // Not read yet: it is being checked.
        tile.say == Engine.TileSay.UNREAD -> Sign.CHECKING
        // It could not be synced, and the app tries again by itself: nothing for the player to do.
        else -> Sign.AWAY
    }

    /**
     * The emulator cards, in the order of the list of supported emulators ([order], by id). A card never changes its
     * place: one that needs the player turns red where it stands.
     */
    fun cards(tiles: List<Engine.Tile>, order: List<String>, choose: Set<String> = emptySet()): List<Card> =
        tiles.withIndex().sortedWith(compareBy({ (_, tile) -> order.indexOf(Emulators.familyOf(tile.id)).let { if (it < 0) Int.MAX_VALUE else it } }, { it.index }))
            .map { (_, tile) -> sign(tile, choose).let { sign -> Card(tile.id, tile.name, sign, tile.at, tile.note, said(tile, sign)) } }

    /** What an emulator's card says beside its mark: the mark's word, or what is so of it where that word would say something else. */
    fun said(tile: Engine.Tile, sign: Sign): String = when (tile.say) {
        // Everything is paused, and this emulator's sync was not switched off.
        Engine.TileSay.PAUSED -> BottomCards.PAUSED
        // It has saves, and was not seen to save where they are: one save in the game settles it (PR-SYNC-5.7).
        Engine.TileSay.LAST_SAVE -> DiskoBubbles.SAVE_ONCE
        // It has saves, and waits for its storage.
        Engine.TileSay.WAITS -> BottomCards.NOT_SYNCED
        else -> sign.word
    }

    /** The line of "Last played": the time of day for today, else the day. */
    fun lastLine(at: Long, long: (Long) -> String, day: (Long) -> String): String = "Last played · " + if (day(at) == "Today") long(at).removePrefix("Today, ") else day(at)

    /** What the large card of the carousel adds: how many games were played in the emulator, and its last save. */
    fun played(games: Int, at: Long, time: (Long) -> String): String = listOf(if (games == 0) "" else if (games == 1) "1 game" else "$games games", if (at > 0) time(at) else "").filter { it.isNotEmpty() }.joinToString(" · ")

    /** The page an emulator's card opens: the emulator, on its Played tab. One whose sync is off opens the same, where the bottom card has "Turn on". */
    fun route(id: String): String = "emu|$id"

    /** The stop the carousel goes to from [at], one card to the left (-1) or the right (1). It stops at both ends. */
    fun step(at: Int, by: Int, count: Int): Int = if (count <= 0) 0 else (at + by).coerceIn(0, count - 1)

    const val SEARCH_HINT = "Results appear here, played games first"
    const val NO_RESULTS = "No results"

    /** What Search found under one emulator's name. */
    data class Found(val id: String, val name: String, val games: List<EmulatorPage.Item>)

    /**
     * What Search on Home finds (PR-GAME-5): under each emulator's name what Search on that emulator's page finds, the games that
     * are only on the server among them. The emulators stand in the order of Home's cards; one with no result is not named.
     */
    fun found(words: String, emulators: List<Card>, games: (String) -> List<EmulatorPage.Item>): List<Found> =
        emulators.mapNotNull { card -> EmulatorPage.found(words, games(card.id)).takeIf { it.isNotEmpty() }?.let { Found(card.id, card.name, it) } }
}

/** The device the save in use was made on, as far as this device has noted it; null when nothing says (PR-SCREEN-2). */
internal fun Engine.savedFrom(game: Game): String? = game.saves.firstOrNull()?.first?.status?.let { status ->
    runCatching {
        val content = ledger.look(status.key)?.syncedMd5 ?: return@runCatching null
        when (store.text("from:${status.key}:$content")) {
            "1" -> thisDeviceName()
            "0" -> store.text("by:${status.key}:$content")
            else -> null
        }
    }.getOrNull()
}

/** The games last shown, and the cards as last worked out, so the page opens with them at once while they are looked at afresh. */
private var keptHome: List<Game>? = null
private var keptTiles: List<Engine.Tile>? = null
private var keptCounts: Map<String, Int> = emptyMap()

/**
 * Home, drawn. The bar holds Disko, the three tabs, and Search and View. Under it the cards, as a grid that scrolls under
 * the floating pieces, or as a carousel. Nothing else is on the page; the bottom card is the frame's.
 */
@Composable
fun HomeScreen(engine: Engine, open: (String) -> Unit) {
    val context = LocalContext.current
    val snapshot by engine.snapshot.collectAsState()
    val library by engine.library.flow.collectAsState()
    val entries = rememberEntries(engine)
    val store = engine.store
    var tick by remember { mutableIntStateOf(0) }
    val installed = remember(tick) { Emulators.installed(context) }
    // At each coming to the page; and read again every few seconds only while it is the page shown.
    val shownNow = LocalShown.current
    LaunchedEffect(LocalVisit.current) { SyncService.ensureRunning(context); engine.library.refreshSoon() }
    LaunchedEffect(shownNow) { while (shownNow) { delay(6_000); tick++ } }
    val stateStatuses by engine.states.collectAsState()
    // Null until the games have been read once: an app that has only just opened has not found "nothing".
    val games by produceState(keptHome, entries, tick / 5, stateStatuses, library.read) { if (library.read || engine.library.romsRoots.isEmpty()) value = withContext(Dispatchers.IO) { engine.homeGames(entries) }.also { keptHome = it } }
    // The cards are worked out off the screen's own thread: it means looking at folders. Null until they are (PR-SCREEN-2).
    // A save that was written this moment, and one on its way: with two screens this page is in view beside the emulator.
    val writes by engine.writes.collectAsState()
    val moving by engine.movingSave.collectAsState()
    val tiles by produceState(keptTiles, snapshot, tick, installed.size, stateStatuses, library.games, writes, moving) { value = withContext(Dispatchers.IO) { engine.tiles(installed) }.also { keptTiles = it } }
    val choose = LocalCardFacts.current.choose.map { it.id }.toSet()
    val cards = remember(tiles, choose) { tiles?.let { HomePage.cards(it, Emulators.known.map { one -> one.id }, choose) } }
    val icons = remember(installed) { installed.associate { it.emulator.id to it.icon } }
    // The icons of those that are not installed any more, as they were last seen.
    val left = cards.orEmpty().filter { it.gone }.map { it.id }
    val grayIcons by produceState(emptyMap<String, ImageBitmap?>(), left) { value = withContext(Dispatchers.IO) { left.associateWith(engine::lastIconOf) } }
    val cardFacts = LocalCardFacts.current
    // The one shown last is known from the first moment: nothing is put before the cards once they stand there. Its save is being checked until the games are read.
    val before = remember { keptLast ?: HomePage.KeptLast.read(store.text(LAST_KEPT))?.let { HomePage.Last(it.key, it.route, it.title, it.system, HomePage.lastLine(it.at, ::savedLong, ::savedDay), if (it.emulator != null && engine.skipped(it.emulator)) null else Sign.CHECKING) } }
    val last by produceState(before, games, snapshot, cardFacts.locked, cardFacts.choose, writes to moving) {
        // Read again only once the games are known: until then the card shown last stays.
        if (games != null) value = withContext(Dispatchers.IO) {
            val newest = games.orEmpty().filter { it.at > 0 }.maxByOrNull { it.at }
            val kept = newest?.let { HomePage.KeptLast(it.key, gamePage(it.key, engine.library.pageOwner(it)), shortTitle(it.title), it.system, it.at, it.lastIn(engine.library)).text() }.orEmpty()
            if (store.text(LAST_KEPT).orEmpty() != kept) store.setText(LAST_KEPT, kept)
            newest?.let { game ->
                val emulator = game.lastIn(engine.library)
                HomePage.Last(
                    game.key, gamePage(game.key, engine.library.pageOwner(game)), shortTitle(game.title), game.system,
                    HomePage.lastLine(game.at, ::savedLong, ::savedDay), if (emulator != null && engine.skipped(emulator)) null else engine.signOf(game)?.let { if (emulator != null && cardFacts.unread(emulator)) Sign.NEEDS else it },
                ) to game
            }
        }?.also { lastGame = it.second }?.first.also { keptLast = it }
    }
    // How many games were played in each emulator: what the carousel's large card adds.
    val counts by produceState(keptCounts, entries, cards?.map { it.id }, stateStatuses) {
        value = withContext(Dispatchers.IO) { cards.orEmpty().associate { card -> card.id to engine.games(entries, card.id, playedOnly = true).count { !it.orphan } } }.also { keptCounts = it }
    }

    var carousel by remember { mutableStateOf(store.flag("home:carousel", true)) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    // The highlight is always on something: the first card as the page opens, and on nothing while there is none.
    val place = LocalPlace.current
    val first = if (cards == null) null else if (last != null) "last" else cards.firstOrNull()?.let { "tile:" + it.id }
    // While Search is open its first result is the page's first thing.
    var firstFound by remember { mutableStateOf<String?>(null) }
    val firstBelow = if (searchOpen) firstFound else if (carousel && first != null) "carousel" else first
    androidx.compose.runtime.SideEffect { place?.first = firstBelow }
    // The card the highlight was put on as the page opened, while the player has not moved it.
    var cameOn by remember { mutableStateOf<String?>(null) }
    fun stand() { place?.ask = if (carousel && first != null) "carousel" else first }
    fun closeSearch() { searchOpen = false; query = ""; firstFound = null; stand() }
    // One control switches between the grid and the carousel, and the choice is remembered.
    fun switchView() { carousel = !carousel; store.setFlag("home:carousel", carousel); stand() }
    androidx.activity.compose.BackHandler(enabled = searchOpen && shownNow) { closeSearch() }
    // Y is Search and Select is View, here as inside an emulator (PR-SCREEN-7). While Search is open neither does anything.
    OnPad(PadKey.Y, enabled = !searchOpen) { searchOpen = true }
    OnPad(PadKey.SELECT, enabled = !searchOpen) { switchView() }
    val openCard: (HomePage.Card) -> Unit = { card ->
        // Not installed: no page of it opens. It can be taken off Home, once nothing of it is on its way to the server any more.
        if (card.gone) {
            if (engine.canHide(card.id)) Warnings.ask(Warning.hide(card.name, engine.left(card.id))) { engine.hide(card.id); place?.last?.value = null; tick++ }
            else Warnings.ask(Warning.notInstalled(card.name, engine.left(card.id))) { }
        } else {
        // An emulator opens on its Played tab.
        sticky("emu:${card.id}:games", "played").value = "played"
        open(HomePage.route(card.id))
        }
    }

    LaunchedEffect(first, shownNow) {
        // Read a moment after the emulators, the last game takes the first place, and the highlight that the page itself put on the first card goes with it.
        val opened = place?.last?.value.let { it == null || it == cameOn }
        if (shownNow && !searchOpen && first != null && opened) { cameOn = if (cameOn == null) first else ""; stand() }
    }

    Box(Modifier.fillMaxSize()) {
        val foot = LocalFoot.current
        if (searchOpen) HomeSearch(engine, entries, cards.orEmpty(), query, foot, { firstFound = it }, open)
        else if (cards != null && carousel) HomeCarousel(engine, last, cards, icons + grayIcons, counts, foot, { last?.let { open(it.route) } }, openCard)
        else if (cards != null) HomeGrid(engine, last, cards, icons + grayIcons, foot, { last?.let { open(it.route) } }, openCard)
        TopBar(
            { Section.HOME },
            middle = if (searchOpen) ({ SearchPiece(query, { query = it }, down = { firstFound?.let { place?.ask = it } }, width = if (LocalTight.current) 226.dp else 262.dp) { closeSearch() } }) else null,
        ) {
            SidePiece {
                PieceControl("Search", PxIcon.Search, PadKey.Y, on = searchOpen) { if (searchOpen) closeSearch() else searchOpen = true }
                // It shows the view it switches to.
                PieceControl("View", if (carousel) PxIcon.Grid else PxIcon.Carousel, PadKey.SELECT) { if (!searchOpen) switchView() }
            }
        }
    }
}

/** The game "Last played" stands for, kept for its cover. */
private var lastGame: Game? = null
private var keptLast: HomePage.Last? = null
private const val LAST_KEPT = "home:last"

/** The grid (PR-SCREEN-5): "Last played", as wide as two cards, then the emulators. It scrolls up and down, below the bar and under the bottom card. */
@Composable
private fun HomeGrid(engine: Engine, last: HomePage.Last?, cards: List<HomePage.Card>, icons: Map<String, ImageBitmap?>, foot: Dp, openLast: () -> Unit, openCard: (HomePage.Card) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 2.dp)) {
        val across = HomePage.across(maxWidth.value, maxHeight.value)
        val gap = 12.dp
        UnderPieces(top = ContentTop, bottom = foot) { padding ->
            LazyVerticalGrid(GridCells.Fixed(across), Modifier.fillMaxSize(), contentPadding = padding, horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
                if (last != null) item(key = "last", span = { GridItemSpan(2) }) { LastPlayedCard(engine, last, Modifier.place("last"), openLast) }
                items(cards, key = { it.id }) { card -> EmulatorCard(card, icons[card.id], Modifier.place("tile:" + card.id)) { openCard(card) } }
            }
        }
    }
}

/** The mark with its words, in the middle of a card. */
@Composable
private fun MarkWords(sign: Sign?, words: String, size: androidx.compose.ui.unit.TextUnit = 12.sp, mark: Dp = 16.dp, modifier: Modifier = Modifier) {
    Row(modifier.height(18.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (sign != null) SignMark(sign, mark, spoken = null)
        Words(words, size, color = Px.Dim, lines = 1)
    }
}

/** What every card of the grid is made of: a picture on its plate, a name, and one line under it, all in the middle. */
@Composable
private fun CardParts(plate: Color, name: String, moving: Boolean, modifier: Modifier, picture: @Composable () -> Unit, low: Boolean = false, line: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().height(if (low) 132.dp else HomePage.CARD).pixelPanel(Px.Card).padding(start = 7.dp, end = 7.dp, top = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(if (low) 74.dp else HomePage.PLATE).drawBehind { drawRoundRect(plate, cornerRadius = androidx.compose.ui.geometry.CornerRadius(Look.Plate.toPx())) }, contentAlignment = Alignment.Center) { picture() }
        OneLine(name, moving, Modifier.padding(top = if (low) 5.dp else 8.dp, start = 3.dp, end = 3.dp), Look.Name)
        Box(Modifier.padding(top = 3.dp)) { line() }
    }
}

/** The emulator card (PR-SCREEN-6): its icon on a plate in a soft tint of the icon's own color, its name, and its mark with its words. No box art. */
@Composable
private fun EmulatorCard(card: HomePage.Card, icon: ImageBitmap?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    OnMinus(focused && card.gone)
    Box {
    CardParts(
        if (card.gone) Px.PanelHi else Look.plate(rememberTint("icon:" + card.id, icon)), card.name, focused,
        modifier.highlight(focused).semantics(mergeDescendants = true) { contentDescription = card.name + ": " + card.spoken }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
        { EmulatorIcon(icon, 66.dp, gray = card.gone) },
    ) { MarkWords(card.sign, card.said) }
    // There as long as the card is: a finger puts the highlight away as it comes down, and its press must not go with it.
    if (card.gone) MinusTouch(card.name, Modifier.align(Alignment.TopEnd).offset(x = Minus.Touch / 2 - Minus.In, y = Minus.In - Minus.Touch / 2), onClick)
    }
}

/** While the highlight is on a card that can be taken off Home, the minus stands on its corner. */
@Composable
private fun OnMinus(shown: Boolean) {
    val highlight = LocalHighlight.current
    if (shown && highlight != null) androidx.compose.runtime.DisposableEffect(highlight) { highlight.minus = true; onDispose { highlight.minus = false } }
}

/** What takes a finger where the minus stands: more than what is drawn, and it asks the same as the card. */
@Composable
private fun MinusTouch(name: String, modifier: Modifier, press: () -> Unit) {
    Box(modifier.size(Minus.Touch).focusProperties { canFocus = false }.semantics { contentDescription = "Hide $name" }
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = press))
}

/**
 * The same card where nothing on it is pressed: on setup's last step (PR-SETUP-3.14). It has no mark until its emulator
 * was checked, and is dimmed while it waits its turn. It is lower than there, so that two rows stand on the page. The highlight never stands on it.
 */
@Composable
fun EmulatorCardStill(name: String, sign: Sign?, icon: ImageBitmap?, dim: Boolean, modifier: Modifier = Modifier) {
    CardParts(
        Look.plate(rememberTint("icon:$name", icon)), name, false,
        modifier.graphicsLayer { alpha = if (dim) 0.45f else 1f }.semantics(mergeDescendants = true) { contentDescription = name + (sign?.let { ": " + it.spoken } ?: "") },
        { EmulatorIcon(icon, 48.dp) }, low = true,
    ) { if (sign != null) MarkWords(sign, sign.word) else androidx.compose.foundation.layout.Spacer(Modifier.height(18.dp)) }
}

/** "Last played" (PR-SCREEN-5): as wide as two cards, and the one card with box art: the game's cover, its name, its mark, and when it was played. */
@Composable
private fun LastPlayedCard(engine: Engine, last: HomePage.Last, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val picture = rememberPicture(engine, lastGame?.takeIf { it.key == last.key }?.face, last.system)
    CardParts(
        picture.plate(), last.title, focused,
        modifier.highlight(focused).semantics(mergeDescendants = true) { contentDescription = "Last played: " + last.title + (last.sign?.let { ": " + it.spoken } ?: "") }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
        { GamePicture(picture, 100.dp, 117.dp) },
    ) { MarkWords(last.sign, last.line) }
}

/** The sizes of the carousel: a card at the side, the large one in the middle, and how far apart they stand. */
internal object Turn {
    val Wide = 200.dp; val High = 276.dp
    val SideWide = 160.dp; val SideHigh = 204.dp
    /** "Last played" is a game among emulators: its card lies wide, as in the grid, large and at the side. */
    val LastWide = 340.dp; val LastSideWide = 250.dp
    /** Between the large card and the one at its side, and between two at the side. */
    private const val BESIDE = 11f
    private const val APART = 10f
    /** How much lower the middle of a card at the side is than that of the large one. */
    val Rise = 5.dp
    /** What stands below the cards: the dots, or the bottom card. */
    val Below = 76.dp

    fun large(wide: Boolean) = if (wide) LastWide else Wide
    fun small(wide: Boolean) = if (wide) LastSideWide else SideWide

    /** Where the card [stop] stands while the card [middle] is the large one, in dp from the middle of the page. The first is wide when it is [last]. */
    private fun stands(stop: Int, middle: Int, last: Boolean): Float {
        if (stop == middle) return 0f
        var x = large(last && middle == 0).value / 2 + BESIDE
        val way = if (stop > middle) 1 else -1
        var one = middle + way
        while (one != stop) { x += small(last && one == 0).value + APART; one += way }
        return (x + small(last && stop == 0).value / 2) * way
    }
    /** The same while the cards are on their way from one to the next: [at] is which card is in the middle, in parts of a step. */
    fun x(stop: Int, at: Float, last: Boolean): Float { val from = kotlin.math.floor(at).toInt(); val part = at - from; return stands(stop, from, last).let { if (part == 0f) it else between(it, stands(stop, from + 1, last), part) } }
    fun between(side: Float, middle: Float, near: Float) = side + (middle - side) * near
}

/**
 * The carousel (PR-SCREEN-5): the same cards, one at a time. The first stop is "Last played", then the emulators. The
 * card in the middle is large and adds how many games were played in it and its last save. Left and right move one
 * card; dots under the cards show the place. This is the one place in the app where content moves sideways. Every card is
 * made once; a move only draws them elsewhere.
 */
@Composable
private fun HomeCarousel(
    engine: Engine, last: HomePage.Last?, cards: List<HomePage.Card>, icons: Map<String, ImageBitmap?>, counts: Map<String, Int>, foot: Dp,
    openLast: () -> Unit, openCard: (HomePage.Card) -> Unit,
) {
    val stops = (if (last != null) 1 else 0) + cards.size
    if (stops == 0) return
    var at by rememberSaveable { mutableIntStateOf(0) }
    // "Last played" came before the others, or went: the card in the middle stays the one it was.
    var led by rememberSaveable { mutableStateOf(last != null) }
    if (led != (last != null)) { if (at > 0) at += if (last != null) 1 else -1; led = last != null }
    val here = at.coerceIn(0, stops - 1)
    // The highlight's own spring: a press that comes while the cards are on their way bends the movement and never starts it anew.
    val slid = androidx.compose.runtime.key(last != null) { animateFloatAsState(here.toFloat(), androidx.compose.animation.core.spring(stiffness = GLIDE_STIFFNESS, visibilityThreshold = 0.001f), label = "carousel") }
    fun open() { if (last != null && here == 0) openLast() else openCard(cards[here - if (last != null) 1 else 0]) }
    Box(Modifier.fillMaxSize().padding(top = ContentTop)) {
        Box(
            // Where a taller bottom card leaves less room than the large card has, all of them are drawn a little smaller.
            Modifier.fillMaxSize().padding(bottom = maxOf(Turn.Below, foot)).graphicsLayer { scaleX = (size.height / (Turn.High + 4.dp).toPx()).coerceAtMost(1f); scaleY = scaleX }.pointerInput(stops) {
                var dragged = 0f
                detectHorizontalDragGestures(onDragStart = { dragged = 0f }, onDragEnd = { if (dragged < -40f) at = HomePage.step(at, 1, stops) else if (dragged > 40f) at = HomePage.step(at, -1, stops) }) { _, by -> dragged += by }
            },
            contentAlignment = Alignment.Center,
        ) {
            for (stop in 0 until stops) androidx.compose.runtime.key(if (last != null && stop == 0) "last" else cards[stop - if (last != null) 1 else 0].id) {
                val far = { stop - slid.value }
                // A card to the side is tapped to come to the middle.
                val tap = if (stop == here) Modifier else Modifier.pointerInput(stop) { detectTapGestures { at = stop } }
                if (last != null && stop == 0) {
                    val picture = rememberPicture(engine, lastGame?.takeIf { it.key == last.key }?.face, last.system)
                    TurnCard(far, { Turn.x(stop, slid.value, true) }, true, tap, picture.plate(), last.title, stop == here, last.sign, last.line, "", "Last played: " + last.title) { GamePicture(picture, 126.dp, 160.dp) }
                } else cards[stop - if (last != null) 1 else 0].let { card ->
                    val icon = icons[card.id]
                    TurnCard(far, { Turn.x(stop, slid.value, last != null) }, false, tap, if (card.gone) Px.PanelHi else Look.plate(rememberTint("icon:" + card.id, icon)), card.name, stop == here, card.sign, card.said, if (card.gone) card.note else HomePage.played(counts[card.id] ?: 0, card.at, ::savedLong), card.name + ": " + card.spoken) { EmulatorIcon(icon, 116.dp, gray = card.gone) }
                }
            }
            // What the controller is on: the card in the middle. Left and right move one card, A opens it.
            val source = remember { MutableInteractionSource() }
            val focused by source.collectIsFocusedAsState()
            val gray = cards.getOrNull(here - if (last != null) 1 else 0)?.gone == true
            OnMinus(focused && gray)
            Box(
                // As wide as the card in the middle is at the moment, so that the highlight lies round it all the way.
                Modifier.layout { what, _ ->
                    val near = if (last == null) 0f else (1f - kotlin.math.abs(slid.value)).coerceIn(0f, 1f)
                    val wide = Turn.between(Turn.Wide.toPx(), Turn.LastWide.toPx(), near).toInt(); val high = Turn.High.roundToPx()
                    val placed = what.measure(androidx.compose.ui.unit.Constraints.fixed(wide, high)); layout(wide, high) { placed.place(0, 0) }
                }.place("carousel").highlight(focused, 20.dp)
                    .onPreviewKeyEvent { event ->
                        val by = when (event.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> return@onPreviewKeyEvent false }
                        if (event.type == KeyEventType.KeyDown) at = HomePage.step(at.coerceIn(0, stops - 1), by, stops)
                        true
                    }
                    .semantics { contentDescription = "Card ${here + 1} of $stops" }
                    .clickable(interactionSource = source, indication = null, role = Role.Button) { open() },
            )
            if (gray) MinusTouch(cards[here - if (last != null) 1 else 0].name, Modifier.offset(x = Turn.Wide / 2 - Minus.In, y = Minus.In - Turn.High / 2)) { open() }
        }
        // The bottom card stands where the dots do, so they are not shown while it is up.
        if (foot == 0.dp) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp).height(7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(stops) { stop -> Box(Modifier.size(if (stop == here) 18.dp else 7.dp, 7.dp).drawBehind { drawRoundRect(if (stop == here) Px.Accent else if (Px.dark) Color(0xFF4A453F) else Color(0xFFCFCCC4), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)) }) }
        }
    }
}

/**
 * One card of the carousel. It is laid out once, as the large card, and drawn anywhere between that and a card at the side
 * by how [far] it is from the middle: its edge, its plate, its picture and its words each go from one place to the other.
 */
@Composable
private fun TurnCard(far: () -> Float, /** Where it stands, in dp from the middle. */ x: () -> Float, /** A game's card, not an emulator's. */ wide: Boolean, tap: Modifier, plate: Color, name: String, middle: Boolean, sign: Sign?, words: String, more: String, spoken: String, picture: @Composable () -> Unit) {
    fun near() = (1f - kotlin.math.abs(far())).coerceIn(0f, 1f)
    /** How far below the middle of the large card something stands: [side] from the top of a card at the side, [large] from the top of the large one. */
    fun down(side: Float, large: Float, near: Float) = Turn.between(side - Turn.SideHigh.value / 2, large - Turn.High.value / 2, near)
    fun Modifier.part(side: Float, large: Float, small: Float): Modifier = graphicsLayer {
        val near = near(); translationY = down(side, large, near) * density
        scaleX = Turn.between(small, 1f, near); scaleY = scaleX
    }
    Box(
        Modifier.requiredSize(Turn.large(wide), Turn.High).graphicsLayer {
            val near = near()
            translationX = x() * density; translationY = -Turn.Rise.toPx() * (1f - near)
        }.drawBehind {
            val near = near()
            val w = Turn.between(Turn.small(wide).toPx(), size.width, near); val h = Turn.between(Turn.SideHigh.toPx(), size.height, near)
            val round = Turn.between(16.dp.toPx(), 20.dp.toPx(), near); val pad = 7.dp.toPx(); val plateHigh = Turn.between(138.dp.toPx(), 176.dp.toPx(), near)
            translate((size.width - w) / 2, (size.height - h) / 2) {
                inset(0f, 0f, size.width - w, size.height - h) {
                    softShadow(round); drawRoundRect(Px.Card, cornerRadius = androidx.compose.ui.geometry.CornerRadius(round))
                    val line = Hairline.toPx()
                    drawRoundRect(Px.Rim, androidx.compose.ui.geometry.Offset(line / 2, line / 2), androidx.compose.ui.geometry.Size(size.width - line, size.height - line), androidx.compose.ui.geometry.CornerRadius(round), androidx.compose.ui.graphics.drawscope.Stroke(line))
                    drawRoundRect(plate, androidx.compose.ui.geometry.Offset(pad, pad), androidx.compose.ui.geometry.Size(size.width - pad * 2, plateHigh), androidx.compose.ui.geometry.CornerRadius(Turn.between(11.dp.toPx(), 14.dp.toPx(), near)))
                }
            }
        }.drawWithContent {
            drawContent()
            // A card at the side stands back: a veil of the page's own color over it. No layer has to be blended for it.
            val near = near()
            if (near < 1f) {
                val w = Turn.between(Turn.small(wide).toPx(), size.width, near); val h = Turn.between(Turn.SideHigh.toPx(), size.height, near)
                drawRoundRect(Px.Bg.copy(alpha = 0.22f * (1f - near)), androidx.compose.ui.geometry.Offset((size.width - w) / 2, (size.height - h) / 2), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()))
            }
        }.then(tap).semantics(mergeDescendants = true) { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.part(76f, 95f, 0.62f)) { picture() }
        OneLine(name, middle, Modifier.widthIn(max = Turn.large(wide) - 22.dp).part(162f, if (more.isEmpty()) 215f else 206f, 0.74f), Look.Large)
        MarkWords(sign, words, 14.sp, 18.dp, Modifier.part(183f, if (more.isEmpty()) 242f else 231f, 0.857f))
        // Only the one in the middle says more.
        if (more.isNotEmpty()) Words(more, 12.sp, Modifier.graphicsLayer { translationY = down(200f, 253f, near()) * density; alpha = ((near() - 0.5f) * 2).coerceIn(0f, 1f) }, color = Px.Quiet, lines = 1)
    }
}

/** Every emulator's games, by the emulator, for Search: read once as Search opens. */
private var keptSearch: Pair<List<Entry>, Map<String, EmulatorModel>>? = null

/**
 * Search on Home (PR-GAME-5): the results stand under the bar as game cards, under each emulator's name, played games
 * first. A result is the game's card of its emulator's grid, drawn by the same code, and opens that game's page in that
 * emulator. One that is only on the server leads to that game under the emulator's "On server", where it is downloaded. A game
 * that is missing on the server is grayed, and nothing of it can be pressed.
 */
@Composable
private fun HomeSearch(engine: Engine, entries: List<Entry>, cards: List<HomePage.Card>, query: String, foot: Dp, first: (String?) -> Unit, open: (String) -> Unit) {
    val ids = cards.map { it.id }
    // While an emulator's sync is off its games carry no mark, here as on its page.
    val facts = LocalCardFacts.current
    val off = facts.off.map { it.id }.toSet()
    val all by produceState(keptSearch?.takeIf { it.first === entries }?.second, entries, ids, off, facts.locked, facts.choose) {
        value = withContext(Dispatchers.IO) { ids.associateWith { engine.emulatorModel(entries, it, it in off, facts.unread(it)) } }.also { keptSearch = entries to it }
    }
    val library by engine.library.flow.collectAsState()
    val moves = remember(library.transfers) { EmulatorPage.moves(library) }
    val models = all
    val groups = remember(query, models, cards) { models?.let { HomePage.found(query, cards) { id -> models[id]?.items.orEmpty() } } }
    // Where down from the field leads: the first result that can be pressed.
    val firstId = groups?.firstNotNullOfOrNull { group -> group.games.firstOrNull { !it.missing }?.let { foundId(group.id, it.key) } }
    androidx.compose.runtime.SideEffect { first(firstId) }
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 2.dp)) {
        val across = HomePage.across(maxWidth.value, maxHeight.value)
        if (query.isBlank()) Words(HomePage.SEARCH_HINT, Look.Body, Modifier.align(Alignment.Center), Px.Dim)
        // That nothing is found is said only once the games have been read.
        else if (groups.isNullOrEmpty() && !(groups != null && library.known)) Reading("Reading your games", Modifier.align(Alignment.Center))
        else if (groups != null && groups.isEmpty()) Words(HomePage.NO_RESULTS, Look.Body, Modifier.align(Alignment.Center), Px.Dim)
        else if (groups != null) UnderPieces(top = ContentTop, bottom = foot) { padding ->
            LazyVerticalGrid(GridCells.Fixed(across), Modifier.fillMaxSize(), contentPadding = padding, horizontalArrangement = Arrangement.spacedBy(CardGap), verticalArrangement = Arrangement.spacedBy(CardGap)) {
                for (group in groups) {
                    val games = group.games.take(120); val twins = EmulatorPage.twins(games); val model = models!!.getValue(group.id)
                    item(key = "name:" + group.id, span = { GridItemSpan(maxLineSpan) }) { Words(group.name, Look.Name, Modifier.padding(start = 2.dp, top = 4.dp), Px.Dim, bold = true, lines = 1) }
                    items(games, key = { group.id + ":" + it.key }) { item ->
                        GameCard(engine, model.entry(item), item, EmulatorPage.line(item, item.name in twins, moves[item.key], ::savedDay), null, id = foundId(group.id, item.key)) {
                            if (item.onServer) AlsoIn.go(group.id, AlsoIn.Which(item.key, model.files[item.key]?.rom?.id, null, fetch = true), open) else open(gamePage(item.key, group.id))
                        }
                    }
                }
            }
        }
    }
}

/** What a result is known by: one game can be found under two emulators. */
private fun foundId(emulator: String, game: String): String = "found:$emulator:$game"
