package io.github.anakin06labs.pixelrelay.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * The bottom card (PR-SCREEN-5, PR-SCREEN-2): the one card that comes up at the foot of a page when there is something
 * to show, and only then. Which card it is, and in which order, is worked out here from what the last check of the saves
 * left; a page only shows it. It is one size in every case, has three places that never move, and at most one button.
 */
object BottomCards {
    /** What a card can be about, most pressing first: the order they come up in, one at a time. */
    enum class Kind { CHOICE, HELD, NO_SERVER, LOCKED, SAVE_FOLDER, GAMES_FOLDER, BACKGROUND, NO_EMULATORS, SERVER_AWAY, MOVING, SYNCED }

    /** The picture on the left: the game's cover, the emulator's logo, or a plain sign for what has no picture of its own. */
    enum class Picture { GAME, EMULATOR, EMULATORS, DEVICE, SERVER, GAMES }

    /** One of two saves to pick from: its time first, then "from" and the device, then its size. */
    data class SaveTile(val time: String, val from: String, val size: String, val choice: Choice)

    data class Card(
        val kind: Kind, val picture: Picture,
        /** Left: what it is about. The name, and under it the file's name or what is so of it. */
        val name: String, val file: String, val sign: Sign,
        /** Middle: two short lines, or one line and a bar. */
        val first: String, val second: String = "", val bar: Boolean = false,
        /** Right: the one button, or the two saves to pick from. Neither when there is nothing to press. */
        val button: String? = null, val saves: List<SaveTile> = emptyList(),
        /** The emulator it is about, by its id, or the game by its server id. */
        val emulator: String? = null, val romId: Long? = null,
        /** The save a choice is about. */
        val status: GameStatus? = null,
    ) {
        /** Something on it can be pressed. */
        val pressable: Boolean get() = button != null || saves.isNotEmpty()
    }

    /** A save that waits for the player's choice, with the two saves to pick from. */
    data class Decision(val status: GameStatus, val tiles: List<SaveTile>)

    /** An emulator that needs something, by its id and the name it is installed under. [reason] is what is so of its saves. */
    data class Emulator(val id: String, val name: String, val reason: String = "")

    /** What the last check left, as far as a card is made of it. */
    data class Facts(
        val decisions: List<Decision> = emptyList(),
        /** A server is connected, and it accepts this device. */
        val server: Boolean = true,
        /** The emulators whose saves Android locks: one Unlock opens all of them. */
        val locked: List<Emulator> = emptyList(),
        /** The emulators whose save folder is to be chosen. */
        val choose: List<Emulator> = emptyList(),
        val gamesFolder: Boolean = true,
        /** The app may run in the background. */
        val background: Boolean = true,
        /** How many emulators were found on the handheld; null while that is not known. */
        val emulators: Int? = null,
        /** The server cannot be reached. */
        val away: Boolean = false,
        val moving: Engine.MovingSave? = null,
    )

    const val NOT_SYNCED = "Not synced"
    const val LOCKED_BY_ANDROID = "Saves locked by Android"

    /** Why a save is held, in the two words the card begins with: one of six. */
    fun heldReason(detail: String): String = when {
        "blank" in detail -> "Blank save"
        "shrank" in detail -> "Smaller save"
        "no longer there" in detail -> "Missing files"
        "changed in one step" in detail -> "Major change"
        "different format" in detail -> "Different format"
        else -> "Older save"
    }

    /** The name of a save's file, as its emulator wrote it. A package of this app's has none worth showing. */
    private fun fileOf(status: GameStatus): String = if (status.source == null && !Engine.onCard(status.platform)) status.path?.substringAfterLast('/').orEmpty() else ""

    /** Every card there is to show now, the most pressing first. */
    fun all(facts: Facts): List<Card> = buildList {
        for (one in facts.decisions) {
            val held = one.status.state == GameState.HELD
            add(Card(
                if (held) Kind.HELD else Kind.CHOICE, Picture.GAME, shortTitle(one.status.title), fileOf(one.status), Sign.NEEDS,
                if (held) heldReason(one.status.detail) else "Two different saves", "Pick the one to keep", saves = one.tiles, status = one.status,
            ))
        }
        if (!facts.server) add(Card(Kind.NO_SERVER, Picture.SERVER, "Server", "", Sign.NEEDS, NOT_SYNCED, "Connect your server", button = "Connect"))
        if (facts.locked.size == 1) facts.locked.single().let { add(Card(Kind.LOCKED, Picture.EMULATOR, it.name, LOCKED_BY_ANDROID, Sign.LOCKED, NOT_SYNCED, "Unlock to sync its saves", button = "Unlock", emulator = it.id)) }
        if (facts.locked.size > 1) add(Card(Kind.LOCKED, Picture.EMULATORS, "${facts.locked.size} emulators", LOCKED_BY_ANDROID, Sign.LOCKED, NOT_SYNCED, "Unlock once, for all of them", button = "Unlock"))
        for (one in facts.choose) add(Card(Kind.SAVE_FOLDER, Picture.EMULATOR, one.name, one.reason, Sign.NEEDS, NOT_SYNCED, "Choose its save folder", button = "Choose", emulator = one.id))
        if (!facts.gamesFolder) add(Card(Kind.GAMES_FOLDER, Picture.GAMES, "Games", "", Sign.NEEDS, "Games not found", button = "Choose"))
        if (!facts.background) add(Card(Kind.BACKGROUND, Picture.DEVICE, "This device", "", Sign.NEEDS, "Sync stops in games", button = "Allow"))
        if (facts.emulators == 0) add(Card(Kind.NO_EMULATORS, Picture.DEVICE, "This device", "", Sign.NONE, "No emulators found"))
        if (facts.away) add(Card(Kind.SERVER_AWAY, Picture.SERVER, "Server", "", Sign.AWAY, "Server not reached", "Saves sync when it is back"))
        facts.moving?.let { add(Card(Kind.MOVING, Picture.GAME, it.title, it.file, if (it.up) Sign.UP else Sign.DOWN, if (it.up) "Uploading" else "Downloading", bar = true, emulator = it.emulator, romId = it.romId)) }
    }

    /** The one card that is up: the most pressing. None when there is nothing to show; it never comes up to say that all is synced. */
    fun first(facts: Facts): Card? = all(facts).firstOrNull()

    /** What the card of a save that moved says at the end of its move, for a moment, before it goes. */
    fun synced(moved: Card): Card = moved.copy(kind = Kind.SYNCED, sign = Sign.SYNCED, first = "Synced", second = "Just now", bar = false)

    /** How long "Synced" stays at the end of a move. */
    const val SYNCED_MILLIS = 2_500L

    /** The card on show: what is up [now], or for a moment the save that [justMoved]. What the player can press is never kept waiting by it. */
    fun shown(now: Card?, justMoved: Card?): Card? = if (now?.pressable == true) now else justMoved ?: now

    /** The page the card's button opens, where what it says is settled in one press. Null for a button that opens a screen of Android's. */
    fun route(card: Card): String? = when (card.kind) {
        Kind.NO_SERVER -> "server"
        Kind.LOCKED -> "pairing"
        Kind.SAVE_FOLDER -> "browse|" + card.emulator
        Kind.GAMES_FOLDER -> "folders"
        else -> null
    }

    /** The pages that settle what a card asks for, or stand apart from the app's own: no card comes up over them. */
    private val WITHOUT = setOf("pairing", "server", "browse", "link", "folders", "queue", "crash", "mascots")
    fun onPage(route: String): Boolean = route.substringBefore('|') !in WITHOUT

    /** What Disko asks the player for, when the card is something to settle: said by himself, in the bar (PR-DISKO-3). */
    fun asks(card: Card?): String? = when (card?.kind) {
        Kind.CHOICE -> "I have two saves of ${card.name}."
        Kind.HELD -> "I held a save of ${card.name}."
        Kind.NO_SERVER -> "I need a server."
        Kind.LOCKED -> if (card.emulator != null) "I can't reach its saves." else "I can't reach their saves."
        Kind.SAVE_FOLDER -> "I can't find ${card.name}'s saves."
        Kind.GAMES_FOLDER -> "I can't find your games."
        Kind.BACKGROUND -> "I fall asleep when your game starts."
        else -> null
    }

    /** Disko's mood on the app's pages: how things stand, the same as the cards' marks and the bottom card (PR-DISKO-3). */
    fun mood(card: Card?, syncing: Boolean, carrying: Boolean): Mood = when {
        carrying || card?.kind == Kind.MOVING -> Mood.CARRY
        syncing -> Mood.WORKING
        card?.kind == Kind.SYNCED -> Mood.DONE
        card?.sign?.tone == SignTone.NEEDS -> Mood.ALERT
        card?.kind == Kind.SERVER_AWAY -> Mood.ASLEEP
        else -> Mood.HAPPY
    }
}

private val SENT_AT = Regex("sent (\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}) UTC")
private val SIZES = Regex("Here: (\\d+) bytes\\. On the server: (\\d+) bytes")

/** A save's time on its tile: the time of day today, and the day with it before. Empty when it is not known. */
internal fun tileTime(at: Long?, now: Long = System.currentTimeMillis(), zone: java.time.ZoneId = java.time.ZoneId.systemDefault(), locale: java.util.Locale = java.util.Locale.getDefault()): String =
    if (at == null || at <= 0) "" else savedLong(at, now, zone, locale).removePrefix("Today, ")

/** The two saves of a conflict, as its detail tells them: this device's, then the other's. [sender] is the device the server names, when it could be asked. */
internal fun conflictTiles(detail: String, hereAt: Long?, hereBytes: Long?, sender: String?, sentAtMillis: Long?, now: Long = System.currentTimeMillis(), zone: java.time.ZoneId = java.time.ZoneId.systemDefault(), locale: java.util.Locale = java.util.Locale.getDefault()): List<BottomCards.SaveTile> {
    val sizes = SIZES.find(detail)?.let { it.groupValues[1].toLong() to it.groupValues[2].toLong() }
    val sent = sentAtMillis ?: SENT_AT.find(detail)?.groupValues?.get(1)?.let { runCatching { java.time.LocalDateTime.parse(it.replace(' ', 'T')).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }.getOrNull() }
    return listOf(
        BottomCards.SaveTile(tileTime(hereAt, now, zone, locale), "from this device", (sizes?.first ?: hereBytes)?.let(::size).orEmpty(), Choice.MINE),
        BottomCards.SaveTile(tileTime(sent, now, zone, locale), "from " + (sender ?: "the server"), sizes?.second?.let(::size).orEmpty(), Choice.THEIRS),
    )
}

/** The two saves a waiting choice is between (PR-SAFE-2, PR-SAFE-3). Asks the server who sent the other one: never called on the screen's thread. */
internal fun Engine.saveTiles(status: GameStatus): List<BottomCards.SaveTile> {
    val card = Engine.onCard(status.platform)
    val file = if (card) null else runCatching { fileOf(status) }.getOrNull()
    val hereAt = file?.lastModified()?.takeIf { it > 0 }
    val hereBytes = file?.length()?.takeIf { it > 0 }
    if (status.state == GameState.CONFLICT) {
        val sent = runCatching { senderOf(status) }.getOrNull()
        return conflictTiles(status.detail, hereAt, hereBytes, sent?.takeIf { !it.own }?.device, sent?.let { serverTime(it.storedAt) }?.takeIf { it > 0 })
    }
    // Held: the save here now, and the one last synced, by its day.
    val good = if (card) null else runCatching { ledger.look(status.key)?.let { record -> record.versions.toList().firstOrNull { it.hash == record.uploadedHash } } }.getOrNull()
    return listOf(
        BottomCards.SaveTile(tileTime(hereAt), "from this device", hereBytes?.let(::size).orEmpty(), Choice.SEND),
        BottomCards.SaveTile(good?.seenAtMillis?.let { savedShort(it) }.orEmpty(), "last synced", good?.sizeBytes?.let(::size).orEmpty(), Choice.PUT_BACK),
    )
}

/** What the last check left that takes a look at folders or the server to know: read off the screen's thread. */
internal fun Engine.cardFacts(context: android.content.Context, kept: Map<String, List<BottomCards.SaveTile>> = emptyMap()): BottomCards.Facts {
    val installed = installedHere()
    val snapshot = snapshot.value
    val locked = installed.filter { needsUnlock(it.emulator.id) }
    val choose = installed.filter { found -> chosen(found.emulator.id) && !skipped(found.emulator.id) && locked.none { it.packageName == found.packageName } }.mapNotNull { found ->
        val id = found.emulator.id
        when {
            runCatching { wantOf(linkOf(context, found), found)?.second }.getOrNull() == "Choose" -> BottomCards.Emulator(id, found.label, "Saves cannot be reached")
            // Opened again and again with no new save: its saves are somewhere else (PR-FIND-7).
            useOf(id).flagged -> BottomCards.Emulator(id, found.label)
            else -> null
        }
    }
    return BottomCards.Facts(
        decisions = snapshot.needUser.map { BottomCards.Decision(it, kept[tilesKey(it)] ?: saveTiles(it)) },
        server = store.paired && snapshot.problem?.contains("no longer accepts") != true,
        locked = locked.map { BottomCards.Emulator(it.emulator.id, it.label) },
        choose = choose,
        gamesFolder = library.romsRoots.isNotEmpty(),
        background = backgroundAllowed(context),
        emulators = (installed.map { it.emulator.id } + store.chosenIds()).distinct().count { Emulators.synced(it) },
        away = snapshot.problem?.startsWith("Offline") == true,
    )
}

internal fun tilesKey(status: GameStatus): String = listOf(status.key, status.source.orEmpty(), status.state.name, status.detail).joinToString("\u0000")

private var keptFacts = BottomCards.Facts()

/** What the last check left, for a page that marks its cards by it: all pages work from the same facts (PR-SCREEN-2). */
val LocalCardFacts = androidx.compose.runtime.compositionLocalOf { BottomCards.Facts() }

/** The facts a card is made of, as the last check left them. Read again when a check ends, when the app is come back to, and every few seconds. */
@Composable
fun cardFacts(engine: Engine, refresh: Int): BottomCards.Facts {
    val context = LocalContext.current
    val snapshot by engine.snapshot.collectAsState()
    val library by engine.library.flow.collectAsState()
    val moving by engine.movingSave.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(6_000); tick++ } }
    val slow by produceState(keptFacts, snapshot, tick, refresh, library.read) {
        val had = value.decisions.associate { tilesKey(it.status) to it.tiles }
        value = withContext(Dispatchers.IO) { runCatching { engine.cardFacts(context, had) }.getOrDefault(value) }.also { keptFacts = it }
    }
    return if (slow.moving == moving) slow else slow.copy(moving = moving)
}

/** How tall the bottom card is, in every case, and the room a list keeps at its foot while the card is up. */
val BottomCardHeight = 104.dp
/** The room at the foot of the page that the card on show takes: a list keeps as much, so its last row can be brought clear of it. */
val LocalFoot = androidx.compose.runtime.compositionLocalOf { 0.dp }

private val SlotWidth = 150.dp
private val SlotHeight = 68.dp

/** The game a card is about, among the games and saves the app knows. */
private fun Engine.entryOf(card: BottomCards.Card): Entry? {
    val entries = library.entries(library.flow.value.games, snapshot.value.statuses)
    return card.status?.let { status -> entries.firstOrNull { it.status?.key == status.key && it.status.source == status.source } }
        ?: card.romId?.let { id -> entries.firstOrNull { it.game?.rom?.id == id } }
}

/** The picture on the left of a card: the game's cover, the emulator's logo, or a plain sign. */
@Composable
private fun CardPicture(engine: Engine, card: BottomCards.Card) {
    val context = LocalContext.current
    val picture by produceState<ImageBitmap?>(null, card.picture, card.status?.key, card.romId, card.emulator) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                when (card.picture) {
                    BottomCards.Picture.GAME -> engine.entryOf(card)?.let { engine.library.cover(it) }
                    BottomCards.Picture.EMULATOR -> Emulators.installed(context).firstOrNull { it.emulator.id == card.emulator }?.icon
                    else -> null
                }
            }.getOrNull()
        }
    }
    Box(Modifier.size(width = 64.dp, height = 80.dp).clip(RoundedCornerShape(9.dp)).drawBehind { drawRect(Px.PanelHi) }, contentAlignment = Alignment.Center) {
        val shown = picture
        if (shown != null && card.picture == BottomCards.Picture.GAME) Image(shown, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        else if (shown != null) Image(shown, contentDescription = null, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(11.dp)))
        else PixelIcon(
            when (card.picture) { BottomCards.Picture.GAME -> PxIcon.Cart; BottomCards.Picture.EMULATOR, BottomCards.Picture.EMULATORS -> PxIcon.Pad; BottomCards.Picture.DEVICE -> PxIcon.Handheld; BottomCards.Picture.SERVER -> PxIcon.Server; BottomCards.Picture.GAMES -> PxIcon.Folder },
            30.dp, Px.Dim,
        )
    }
}

/**
 * The bottom card, drawn (PR-SCREEN-5): one size, as wide as the page, three places that never move. Left: the picture,
 * the name, the file's name, and the mark. Middle: two short lines, or one line and a bar. Right: two places of a fixed
 * size, empty unless there is something to press. Its button carries X, and is pressed by X or a tap, never by the
 * highlight; the two saves of a choice are what the highlight goes to.
 */
@Composable
fun BottomCardView(engine: Engine, card: BottomCards.Card, saves: FocusRequester, modifier: Modifier = Modifier, press: () -> Unit, pick: (Choice) -> Unit) {
    Row(
        modifier.fillMaxWidth().height(BottomCardHeight).shadow(12.dp, RoundedCornerShape(16.dp)).pixelPanel(Px.Card, corner = 16.dp)
            .semantics(mergeDescendants = true) { contentDescription = listOf(card.name, card.file, card.first, card.second).filter { it.isNotEmpty() }.joinToString(". ") }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        CardPicture(engine, card)
        Column(Modifier.weight(1.15f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(card.name, color = Px.Ink, fontFamily = BodyFont, fontSize = 22.sp, lineHeight = 21.sp, maxLines = 2)
            if (card.file.isNotEmpty()) Text(card.file, color = Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 16.sp, maxLines = 2)
        }
        SignMark(card.sign, 28.dp)
        // A thin line parts what it is about from what is said of it.
        Column(
            Modifier.weight(1f).fillMaxHeight().drawBehind { drawRect(Px.Rim, Offset.Zero, Size(Hairline.toPx(), size.height)) }.padding(start = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Text(card.first, color = Px.Ink, fontFamily = BodyFont, fontSize = 22.sp, lineHeight = 21.sp, maxLines = 2)
            if (card.bar) WorkingBar(Modifier.fillMaxWidth().padding(top = 4.dp))
            else if (card.second.isNotEmpty()) Text(card.second, color = Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 16.sp, maxLines = 2)
        }
        // Two places of one size, whatever is in them.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            for (slot in 0..1) Box(Modifier.size(SlotWidth, SlotHeight)) {
                val tile = card.saves.getOrNull(slot)
                if (tile != null) SaveSlot(tile, if (slot == 0) Modifier.focusRequester(saves) else Modifier) { pick(tile.choice) }
                else if (slot == 1 && card.button != null) CardButton(card.button, press)
            }
        }
    }
}

/** One of the two saves to pick from: its time, "from" its device, its size. Pressing it keeps that save. */
@Composable
private fun SaveSlot(tile: BottomCards.SaveTile, modifier: Modifier, pick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column(
        modifier.fillMaxSize().highlight(focused, ChipCorner).pixelPanel(Px.Card, corner = ChipCorner)
            .semantics(mergeDescendants = true) { contentDescription = listOf(tile.time, tile.from, tile.size).filter { it.isNotEmpty() }.joinToString(", ") }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = pick).padding(horizontal = 10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        if (tile.time.isNotEmpty()) Text(tile.time, color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 18.sp, maxLines = 1)
        Text(tile.from, color = Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 16.sp, maxLines = 1)
        if (tile.size.isNotEmpty()) Text(tile.size, color = Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 16.sp, maxLines = 1)
    }
}

/** The card's one button: its word, and the letter X that presses it from anywhere on the page (PR-SCREEN-7). */
@Composable
private fun CardButton(word: String, press: () -> Unit) {
    Row(
        Modifier.fillMaxSize().pixelPanel(Px.Accent, border = androidx.compose.ui.graphics.Color.Transparent, corner = ChipCorner)
            .semantics { contentDescription = word }
            // Pressed by X or by a tap. The highlight stays where it is.
            .focusProperties { canFocus = false }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = press),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        KeyCap(PadKey.X, onAccent = true)
        Text(word, color = Px.OnAccent, fontFamily = HeadFont, fontSize = 16.sp, maxLines = 1)
    }
}

/**
 * The card at the foot of the page (PR-SCREEN-5): it comes up when there is something to show and goes when there is
 * not. It floats over the content, takes no row, and moves nothing.
 */
@Composable
fun BottomCardHost(engine: Engine, card: BottomCards.Card?, saves: FocusRequester, modifier: Modifier = Modifier, press: () -> Unit, pick: (Choice) -> Unit) {
    // While it goes, it still shows what it showed.
    var last by remember { mutableStateOf(card) }
    if (card != null) last = card
    AnimatedVisibility(card != null, modifier, enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
        last?.let { BottomCardView(engine, it, saves, press = press, pick = pick) }
    }
}
