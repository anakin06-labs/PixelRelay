package io.github.anakin06labs.pixelrelay.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
 * Home (PR-SCREEN-5): emulator folders only. The wide "Last played" card first, then one upright card for each emulator:
 * its logo, its name and its mark. No status line, no list of saves that moved and no list of games: how things stand is
 * on the cards' marks and in the bottom card, and games are inside their emulators.
 */
object HomePage {
    /** One emulator's card: nothing but its name and its mark beside its logo, so every card is the same. */
    data class Card(val id: String, val name: String, val sign: Sign, /** When it was last saved in. */ val at: Long = 0)

    /** The game played last, on the one card with box art. */
    data class Last(val key: String, val route: String, val title: String, val emulator: String, val line: String, /** None while its emulator's sync is off. */ val sign: Sign?)

    /** How many emulator cards stand in a row: five on a wide screen, four on a nearly square one. */
    fun across(width: Float, height: Float): Int = if (height > 0f && width / height < 1.5f) 4 else 5

    /** An emulator card is upright, in the proportion it is drawn in. */
    const val UPRIGHT = 150f / 123f

    /**
     * An emulator's mark on Home (PR-SCREEN-3), from how the last check left it. Gray: it waits for its first save, its
     * sync is off, or the server is not reached. Red: something needs the player. [choose] are the emulators whose save
     * folder is to be chosen. That a game is missing on the server is said on that game, never here.
     */
    fun sign(tile: Engine.Tile, choose: Set<String> = emptySet()): Sign = when {
        tile.words == "Off" || tile.words == "Paused" -> Sign.PAUSED
        tile.words == Engine.NEEDS_UNLOCK -> Sign.LOCKED
        tile.id in choose || tile.words == Engine.OUT_OF_REACH || tile.words == Engine.NEEDS_USAGE || tile.words == Engine.REFUSED -> Sign.NEEDS
        tile.words == "Save once to start" || tile.words == Engine.LAST_SAVE || tile.words == "No saves yet" -> Sign.WAITING
        tile.words == Engine.AWAY -> Sign.AWAY
        tile.mark == Engine.Mark.NEEDS -> Sign.NEEDS
        tile.mark == Engine.Mark.GOING -> Sign.CHECKING
        tile.mark == Engine.Mark.SYNCED -> Sign.SYNCED
        // Not read yet: it is being checked.
        tile.words.isEmpty() -> Sign.CHECKING
        // It could not be synced, and the app tries again by itself: nothing for the player to do.
        else -> Sign.AWAY
    }

    /**
     * The emulator cards, in the order of the list of supported emulators ([order], by id). A card never changes its
     * place: one that needs the player turns red where it stands.
     */
    fun cards(tiles: List<Engine.Tile>, order: List<String>, choose: Set<String> = emptySet()): List<Card> =
        tiles.withIndex().sortedWith(compareBy({ (_, tile) -> order.indexOf(Emulators.familyOf(tile.id)).let { if (it < 0) Int.MAX_VALUE else it } }, { it.index }))
            .map { (_, tile) -> Card(tile.id, tile.name, sign(tile, choose), tile.at) }

    /** When the game was last saved, and from which device when that is known. */
    fun lastLine(at: Long, device: String?, time: (Long) -> String): String = time(at) + if (device.isNullOrEmpty()) "" else " from $device"

    /** What the large card of the carousel adds: how many games were played in the emulator, and its last save. */
    fun played(games: Int): String = if (games == 1) "1 game played" else "$games games played"
    fun lastSave(at: Long, time: (Long) -> String): String = if (at <= 0) "" else "Last save " + time(at)

    /** The page an emulator's card opens: the emulator, on its Played tab. One whose sync is off opens the same, where the bottom card has "Turn on". */
    fun route(id: String): String = "emu|$id"

    /** The stop the carousel goes to from [at], one card to the left (-1) or the right (1). It stops at both ends. */
    fun step(at: Int, by: Int, count: Int): Int = if (count <= 0) 0 else (at + by).coerceIn(0, count - 1)

    const val SEARCH_HINT = "Results appear here, played games first"
    const val NO_RESULTS = "No results"

    /** What Search found under one emulator's name. */
    data class Found<G>(val id: String, val name: String, val games: List<G>)

    /**
     * What Search on Home finds (PR-GAME-5): the games on this device whose name has the [words], under each emulator's
     * name, played games first. The emulators stand in the order of Home's cards; one with no result is not named.
     */
    fun <G> found(words: String, emulators: List<Card>, games: (String) -> List<G>, title: (G) -> String, played: (G) -> Boolean): List<Found<G>> {
        val asked = words.trim().lowercase()
        if (asked.isEmpty()) return emptyList()
        return emulators.mapNotNull { card ->
            val hits = games(card.id).filter { asked in title(it).lowercase() }.sortedWith(compareBy({ !played(it) }, { title(it).lowercase() }))
            if (hits.isEmpty()) null else Found(card.id, card.name, hits)
        }
    }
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
    val games by produceState(keptHome, entries, tick / 5, stateStatuses) { value = withContext(Dispatchers.IO) { engine.homeGames(entries) }.also { keptHome = it } }
    // The cards are worked out off the screen's own thread: it means looking at folders. Null until they are (PR-SCREEN-2).
    val tiles by produceState(keptTiles, snapshot, tick, installed.size, stateStatuses, library.games) { value = withContext(Dispatchers.IO) { engine.tiles(installed) }.also { keptTiles = it } }
    val choose = LocalCardFacts.current.choose.map { it.id }.toSet()
    val cards = remember(tiles, choose) { tiles?.let { HomePage.cards(it, Emulators.known.map { one -> one.id }, choose) } }
    val icons = remember(installed) { installed.associate { it.emulator.id to it.icon } }
    val last by produceState<HomePage.Last?>(null, games, snapshot) {
        value = withContext(Dispatchers.IO) {
            games.orEmpty().filter { it.at > 0 }.maxByOrNull { it.at }?.let { game ->
                val emulator = game.lastIn(engine.library)
                HomePage.Last(
                    game.key, gamePage(game.key, engine.library.pageOwner(game)), shortTitle(game.title), emulator?.let(Emulators::nameOf).orEmpty(),
                    HomePage.lastLine(game.at, engine.savedFrom(game), ::savedLong), if (emulator != null && engine.skipped(emulator)) null else engine.markOf(game)?.let(Sign::of),
                ) to game
            }
        }?.also { lastGame = it.second }?.first
    }
    // How many games were played in each emulator: what the carousel's large card adds.
    val counts by produceState(keptCounts, entries, cards?.map { it.id }, stateStatuses) {
        value = withContext(Dispatchers.IO) { cards.orEmpty().associate { card -> card.id to engine.games(entries, card.id, playedOnly = true).count { !it.orphan } } }.also { keptCounts = it }
    }

    var carousel by remember { mutableStateOf(store.flag("home:carousel")) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    // The highlight is always on something: the first card as the page opens, or the Home tab when there is none.
    val place = LocalPlace.current
    val first = if (cards == null) null else if (last != null) "last" else cards.firstOrNull()?.let { "tile:" + it.id } ?: "section:HOME"
    val firstBelow = if (carousel && first != "section:HOME") "carousel" else first
    androidx.compose.runtime.SideEffect { place?.first = firstBelow?.takeIf { !inBar(it) } }
    fun stand() { place?.ask = firstBelow }
    fun closeSearch() { searchOpen = false; query = ""; stand() }
    // One control switches between the grid and the carousel, and the choice is remembered.
    fun switchView() { carousel = !carousel; store.setFlag("home:carousel", carousel); stand() }
    androidx.activity.compose.BackHandler(enabled = searchOpen && shownNow) { closeSearch() }
    // Y is Search and Select is View, here as inside an emulator (PR-SCREEN-7). While Search is open neither does anything.
    OnPad(PadKey.Y, enabled = !searchOpen) { searchOpen = true }
    OnPad(PadKey.SELECT, enabled = !searchOpen) { switchView() }
    val openCard: (HomePage.Card) -> Unit = { card ->
        // An emulator opens on its Played tab.
        sticky("emu:${card.id}:games", "played").value = "played"
        open(HomePage.route(card.id))
    }

    LaunchedEffect(first, shownNow) { if (shownNow && !searchOpen && first != null && place?.last?.value == null) stand() }

    Box(Modifier.fillMaxSize()) {
        val foot = LocalFoot.current
        if (searchOpen) HomeSearch(engine, entries, cards.orEmpty(), query, foot, open)
        else if (cards != null && carousel) HomeCarousel(engine, last, cards, icons, counts, foot, { last?.let { open(it.route) } }, openCard)
        else if (cards != null) HomeGrid(engine, last, cards, icons, foot, { last?.let { open(it.route) } }, openCard)
        TopBar(
            { Section.HOME },
            middle = if (searchOpen) ({ SearchPiece(query, { query = it }) { closeSearch() } }) else null,
        ) {
            BarPiece {
                PieceControl("Search", PxIcon.Search, PadKey.Y, on = searchOpen) { if (searchOpen) closeSearch() else searchOpen = true }
                // It shows the view it switches to.
                PieceControl("View", if (carousel) PxIcon.Grid else PxIcon.Carousel, PadKey.SELECT) { if (!searchOpen) switchView() }
            }
        }
    }
}

/** The game "Last played" stands for, kept for its cover. */
private var lastGame: Game? = null

/** The grid (PR-SCREEN-5): "Last played", as wide as two cards, then the emulators. It scrolls up and down, under the floating pieces and the bottom card. */
@Composable
private fun HomeGrid(engine: Engine, last: HomePage.Last?, cards: List<HomePage.Card>, icons: Map<String, ImageBitmap?>, foot: Dp, openLast: () -> Unit, openCard: (HomePage.Card) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val across = HomePage.across(maxWidth.value, maxHeight.value)
        val gap = 12.dp
        val height = (maxWidth - gap * (across - 1)) / across * HomePage.UPRIGHT
        UnderPieces(top = BarHeight + CardGap, bottom = foot) { padding ->
            LazyVerticalGrid(GridCells.Fixed(across), Modifier.fillMaxSize(), contentPadding = padding, horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
                if (last != null) item(key = "last", span = { GridItemSpan(2) }) { LastPlayedCard(engine, last, Modifier.place("last").height(height), openLast) }
                items(cards, key = { it.id }) { card -> EmulatorCard(card, icons[card.id], Modifier.place("tile:" + card.id).height(height)) { openCard(card) } }
            }
        }
    }
}

/** An emulator's logo: the installed app's own picture, rounded. */
@Composable
private fun Logo(icon: ImageBitmap?, modifier: Modifier) {
    Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(22)).drawBehind { if (icon == null) drawRect(Px.PanelHi) }, contentAlignment = Alignment.Center) {
        if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.fillMaxSize())
        else PixelIcon(PxIcon.Pad, 40.dp, Px.Accent)
    }
}

/** The smallest an emulator's name is drawn on a card that cannot be highlighted, so it is never cut. */
const val STILL_NAME_LEAST = 10

/** A name on one line: one that is too long scrolls sideways while its card is highlighted, and is never cut with dots. */
@Composable
private fun OneLine(text: String, focused: Boolean, modifier: Modifier = Modifier, size: Int = 22) {
    Text(text, color = Px.Ink, fontFamily = BodyFont, fontSize = size.sp, lineHeight = size.sp, maxLines = 1, softWrap = false, modifier = modifier.basicMarquee(iterations = if (focused) Int.MAX_VALUE else 0))
}

/** The emulator card (PR-SCREEN-6): upright, its logo in the middle, its name and its mark under it. No box art. */
@Composable
private fun EmulatorCard(card: HomePage.Card, icon: ImageBitmap?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column(
        modifier.fillMaxWidth().highlight(focused).pixelPanel(Px.Card)
            .semantics { contentDescription = card.name + ": " + card.sign.spoken }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick).padding(12.dp),
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Logo(icon, Modifier.fillMaxWidth(0.52f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OneLine(card.name, focused, Modifier.weight(1f))
            SignMark(card.sign, 26.dp)
        }
    }
}

/**
 * The same card where nothing on it is pressed: on setup's last step (PR-SETUP-3.14). It has no mark until its emulator
 * was checked, and is dimmed while it waits its turn. The highlight never stands on it.
 */
@Composable
fun EmulatorCardStill(name: String, sign: Sign?, icon: ImageBitmap?, dim: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().graphicsLayer { alpha = if (dim) 0.45f else 1f }.pixelPanel(Px.Card).semantics { contentDescription = name + (sign?.let { ": " + it.spoken } ?: "") }.padding(12.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Logo(icon, Modifier.fillMaxWidth(0.52f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // Nothing here is ever highlighted, so a long name cannot scroll: it is drawn as large as the card has room for, and is whole (PR-SCREEN-6).
            Text(
                name, color = Px.Ink, fontFamily = BodyFont, lineHeight = 22.sp, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f),
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = STILL_NAME_LEAST.sp, maxFontSize = 22.sp, stepSize = 1.sp),
            )
            if (sign != null) SignMark(sign, 26.dp) else androidx.compose.foundation.layout.Spacer(Modifier.size(26.dp))
        }
    }
}

/** "Last played" (PR-SCREEN-5): the one wide card, and the one card with box art. The game's cover, its name, its emulator, when it was last saved and from which device, and its mark. */
@Composable
private fun LastPlayedCard(engine: Engine, last: HomePage.Last, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val cover by produceState<ImageBitmap?>(null, last.key) { value = withContext(Dispatchers.IO) { runCatching { lastGame?.takeIf { it.key == last.key }?.let { engine.library.cover(it.face) } }.getOrNull() } }
    Row(
        modifier.fillMaxWidth().highlight(focused).pixelPanel(Px.Card)
            .semantics(mergeDescendants = true) { contentDescription = "Last played: " + last.title + (last.sign?.let { ": " + it.spoken } ?: "") }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.fillMaxHeight().aspectRatio(0.72f).clip(RoundedCornerShape(9.dp)).drawBehind { drawRect(Px.PanelHi) }, contentAlignment = Alignment.Center) {
            val shown = cover
            if (shown != null) Image(shown, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            else PixelIcon(PxIcon.Cart, 44.dp, Px.Dim)
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Last played", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp, maxLines = 1)
                Text(last.title, color = Px.Ink, fontFamily = BodyFont, fontSize = 24.sp, lineHeight = 22.sp, maxLines = 4)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (last.emulator.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    PixelIcon(PxIcon.Pad, 16.dp, Px.Dim)
                    Text(last.emulator, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 19.sp, maxLines = 1)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    Text(last.line, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
                    if (last.sign != null) SignMark(last.sign, 26.dp)
                }
            }
        }
    }
}

/**
 * The carousel (PR-SCREEN-5): the same cards, one at a time. The first stop is "Last played", then the emulators. The
 * card in the middle is large and adds how many games were played in it and its last save. Left and right move one
 * card; dots under the cards show the place. This is the one place in the app where content moves sideways.
 */
@Composable
private fun HomeCarousel(
    engine: Engine, last: HomePage.Last?, cards: List<HomePage.Card>, icons: Map<String, ImageBitmap?>, counts: Map<String, Int>, foot: Dp,
    openLast: () -> Unit, openCard: (HomePage.Card) -> Unit,
) {
    val stops = (if (last != null) 1 else 0) + cards.size
    if (stops == 0) return
    var at by rememberSaveable { mutableIntStateOf(0) }
    val here = at.coerceIn(0, stops - 1)
    val slid by animateFloatAsState(here.toFloat(), tween(180), label = "carousel")
    fun open() { if (last != null && here == 0) openLast() else openCard(cards[here - if (last != null) 1 else 0]) }
    BoxWithConstraints(Modifier.fillMaxSize().padding(top = BarHeight + CardGap, bottom = foot)) {
        val dots = 30.dp
        val tall = (maxHeight - dots).coerceAtMost(390.dp)
        val wide = tall * (190f / 232f)
        // A card to the side is the size of a card of the grid, as against the large one: 150 to 232.
        val small = 150f / 232f
        val apart = wide * (0.5f + small / 2) + 26.dp
        Box(
            Modifier.fillMaxWidth().height(maxHeight - dots).pointerInput(stops) {
                var dragged = 0f
                detectHorizontalDragGestures(onDragStart = { dragged = 0f }, onDragEnd = { if (dragged < -40f) at = HomePage.step(at, 1, stops) else if (dragged > 40f) at = HomePage.step(at, -1, stops) }) { _, by -> dragged += by }
            },
            contentAlignment = Alignment.Center,
        ) {
            for (stop in (here - 2).coerceAtLeast(0)..(here + 2).coerceAtMost(stops - 1)) androidx.compose.runtime.key(stop) {
                val far = stop - slid
                val near = (1f - kotlin.math.abs(far)).coerceIn(0f, 1f)
                Box(
                    Modifier.size(wide, tall).graphicsLayer {
                        translationX = far * apart.toPx()
                        val grown = small + (1f - small) * near
                        scaleX = grown; scaleY = grown
                        alpha = 0.55f + 0.45f * near
                    }.pixelPanel(Px.Card, corner = 16.dp)
                        // A card to the side is tapped to come to the middle.
                        .then(if (stop == here) Modifier else Modifier.pointerInput(stop) { detectTapGestures { at = stop } })
                        .padding(16.dp),
                ) {
                    if (last != null && stop == 0) CarouselLast(engine, last)
                    else cards[stop - if (last != null) 1 else 0].let { card -> CarouselEmulator(card, icons[card.id], HomePage.played(counts[card.id] ?: 0), HomePage.lastSave(card.at, ::savedLong), near) }
                }
            }
            // What the controller is on: the card in the middle. Left and right move one card, A opens it.
            val source = remember { MutableInteractionSource() }
            val focused by source.collectIsFocusedAsState()
            Box(
                Modifier.place("carousel").size(wide, tall).highlight(focused, 16.dp)
                    .onPreviewKeyEvent { event ->
                        val by = when (event.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> return@onPreviewKeyEvent false }
                        if (event.type == KeyEventType.KeyDown) at = HomePage.step(here, by, stops)
                        true
                    }
                    .semantics { contentDescription = "Card ${here + 1} of $stops" }
                    .clickable(interactionSource = source, indication = null, role = Role.Button) { open() },
            )
        }
        Row(Modifier.align(Alignment.BottomCenter).height(dots), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(stops) { stop -> Box(Modifier.size(8.dp).drawBehind { drawCircle(if (stop == here) Px.Accent else Px.PanelHi) }) }
        }
    }
}

@Composable
private fun CarouselEmulator(card: HomePage.Card, icon: ImageBitmap?, played: String, lastSave: String, near: Float) {
    Column(Modifier.fillMaxSize().semantics(mergeDescendants = true) { contentDescription = card.name + ": " + card.sign.spoken }) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Logo(icon, Modifier.fillMaxWidth(0.56f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OneLine(card.name, near > 0.9f, Modifier.weight(1f), 28)
            SignMark(card.sign, 30.dp)
        }
        // Only the one in the middle says more.
        Column(Modifier.graphicsLayer { alpha = near }) {
            Text(played, color = Px.Dim, fontFamily = BodyFont, fontSize = 22.sp, lineHeight = 22.sp, maxLines = 1)
            Text(lastSave, color = Px.Dim, fontFamily = BodyFont, fontSize = 22.sp, lineHeight = 22.sp, maxLines = 1)
        }
    }
}

@Composable
private fun CarouselLast(engine: Engine, last: HomePage.Last) {
    val cover by produceState<ImageBitmap?>(null, last.key) { value = withContext(Dispatchers.IO) { runCatching { lastGame?.takeIf { it.key == last.key }?.let { engine.library.cover(it.face) } }.getOrNull() } }
    Column(Modifier.fillMaxSize().semantics(mergeDescendants = true) { contentDescription = "Last played: " + last.title }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(9.dp)).drawBehind { drawRect(Px.PanelHi) }, contentAlignment = Alignment.Center) {
            val shown = cover
            if (shown != null) Image(shown, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            else PixelIcon(PxIcon.Cart, 56.dp, Px.Dim)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OneLine(last.title, true, Modifier.weight(1f), 28)
            if (last.sign != null) SignMark(last.sign, 30.dp)
        }
        Text("Last played", color = Px.Dim, fontFamily = BodyFont, fontSize = 22.sp, lineHeight = 22.sp, maxLines = 1)
    }
}

/** Every emulator's games, by the emulator, for Search: read once as Search opens. */
private var keptSearch: Pair<List<Entry>, Map<String, List<Game>>>? = null

/**
 * Search on Home (PR-GAME-5): the results stand under the bar as game cards, under each emulator's name, played games
 * first. A result is the game's card of its emulator's grid, drawn by the same code, and opens that game's page in that
 * emulator. A game that is missing on the server is grayed, and nothing of it can be pressed.
 */
@Composable
private fun HomeSearch(engine: Engine, entries: List<Entry>, cards: List<HomePage.Card>, query: String, foot: Dp, open: (String) -> Unit) {
    val ids = cards.map { it.id }
    val all by produceState(keptSearch?.takeIf { it.first === entries }?.second, entries, ids) {
        value = withContext(Dispatchers.IO) { ids.associateWith { engine.pageGames(entries, it) } }.also { keptSearch = entries to it }
    }
    val found = remember(query, all, cards) { all?.let { games -> HomePage.found(query, cards, { games[it].orEmpty() }, { it.title }, { it.played }) } }
    // While an emulator's sync is off its games carry no mark, here as on its page.
    val off = LocalCardFacts.current.off.map { it.id }.toSet()
    val groups = remember(found, off) { found?.map { group -> group to group.games.take(120).map { it to engine.itemOf(it, group.id in off) } } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val across = HomePage.across(maxWidth.value, maxHeight.value)
        if (query.isBlank()) Text(HomePage.SEARCH_HINT, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, modifier = Modifier.align(Alignment.Center))
        // Said only once the games have been read.
        else if (groups != null && groups.isEmpty()) Text(HomePage.NO_RESULTS, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, modifier = Modifier.align(Alignment.Center))
        else if (groups != null) UnderPieces(top = BarHeight + CardGap, bottom = foot) { padding ->
            LazyVerticalGrid(GridCells.Fixed(across), Modifier.fillMaxSize(), contentPadding = padding, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((group, games) in groups) {
                    val twins = EmulatorPage.twins(games.map { it.second })
                    item(key = "name:" + group.id, span = { GridItemSpan(maxLineSpan) }) { Text(group.name, color = Px.Dim, fontFamily = HeadFont, fontSize = 16.sp, maxLines = 1, modifier = Modifier.padding(top = 6.dp)) }
                    items(games, key = { group.id + ":" + it.first.key }) { (game, item) ->
                        GameCard(engine, game.face, item, EmulatorPage.line(item, item.name in twins, null, ::savedDay), null) { open(gamePage(game.key, group.id)) }
                    }
                }
            }
        }
    }
}
