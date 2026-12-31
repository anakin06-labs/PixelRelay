package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.StateOutcome
import io.github.anakin06labs.pixelrelay.core.Systems
import io.github.anakin06labs.pixelrelay.core.waitsForEmulator

/*
 * What Disko shows over an emulator (PR-DISKO-1): his look at rest, and the one bubble he opens when he is tapped. Which
 * bubble it is, what stands in it and in which order is worked out here from what the last check of the saves left;
 * OpenDisko only draws it. A bubble has one of two forms, status or action, one width, and one card size.
 */
object DiskoBubbles {
    /**
     * His looks at rest: gray with no badge, a turning mark once a save was found, an arrow while it moves, a tick once it
     * arrived, a gray mark over a game that is missing on the server, red when something needs the player. The strip at the edge has the same.
     */
    enum class Look {
        RESTING, FOUND, UP, DOWN, DONE, MISSING, NEEDS;
        /** He is at work on a save. */
        val works: Boolean get() = this == FOUND || this == UP || this == DOWN
    }

    /** How the save of the game in hand stands. */
    enum class Stand {
        SYNCED, CHECKING, FOUND, AWAY, FAILED, NO_SAVE, UP, DOWN, NOT_SYNCED, NEWER, TWO, HELD, MISSING, UNSUPPORTED;
        /** He is at work on it: the moving bar stands in the place of Sync. */
        val works: Boolean get() = this == CHECKING || this == FOUND || this == UP || this == DOWN
    }

    /** What stands in the way of an emulator's saves, where the player can do something about it. */
    enum class Matter { LOCKED, NO_NEW_SAVES, SEVERAL, UNREACHABLE }

    /** One game of the open emulator and how its save stands. */
    data class GameFacts(
        /** The game's key among the games. */
        val key: String, val name: String,
        /** The save's file name; empty for a game with no save yet. */
        val file: String, val stand: Stand,
        /** For a synced save: when it synced, as far as that is known. */
        val at: Long? = null,
        /** For a save held back: the words that name what looks wrong. */
        val matter: String = "",
        /** The saves to pick from, or the newer save that waits. */
        val tiles: List<BottomCards.SaveTile> = emptyList(),
        /** Whether the app can close the emulator and open it again by itself. */
        val restart: Boolean = true,
        /** The one reason after "Not synced", where there is one to give. */
        val why: String = "",
        val status: GameStatus? = null,
        /** For a game that is missing on the server: its console, and whether that plays discs. */
        val console: String = "", val disc: Boolean = false,
        /** The save was changed here, and the server does not have it: it waits for the server, or for the next try. */
        val waits: Boolean = false,
    ) {
        val needs: Boolean get() = stand == Stand.NEWER || stand == Stand.TWO || stand == Stand.HELD
    }

    /** A save or a save state synced in the open emulator. */
    data class Synced(val key: String, val name: String, val at: Long, val device: String?, val state: Boolean, /** When it was synced: the last one synced stands first, whatever its own time is. */ val order: Long = at, /** The name of its file; empty where it is not known. */ val file: String = "")

    data class Emulator(val id: String, val name: String, val matter: Matter? = null, /** The save folder, as it is said on a line. */ val folder: String = "", /** In how many folders its saves were found. */ val folders: Int = 0, /** The folder to choose is that of its save states. */ val states: Boolean = false)

    /** What the last check left of the open emulator, as far as a bubble is made of it. */
    data class Facts(
        val emulator: Emulator,
        /** The game being played, once it is known. Null while the emulator alone is spoken of. */
        val game: GameFacts? = null,
        /** The games of this emulator that need the player, the newest first. */
        val needs: List<GameFacts> = emptyList(),
        /** The saves synced in this emulator, the newest first. */
        val synced: List<Synced> = emptyList(),
        /** A save or a save state of this emulator is moving. */
        val moving: Boolean = false,
        /** A save was found and has not left yet, or Sync was pressed and the look is not over. */
        val found: Boolean = false,
        /** The emulator is not playing, as far as the app can tell. When it may be, and the game is not known, no other game is spoken of. */
        val menu: Boolean = true,
        /** What is said in the place of "No saves yet" where it is not known that there are none. */
        val unsure: String? = null,
    )

    /** What stands at the left of a card. A game that is missing on the server has no cover: its console's kind of game, in gray. */
    enum class Picture { GAME, EMULATOR, DISC, CARTRIDGE }

    /** One line of a card. [bold] stands before the rest in the heavier ink: what a save is. [file]: it is the name of the save's file, whose end stays in sight. */
    data class Line(val text: String, val bold: String = "", val file: Boolean = false)

    /** A card of a bubble: the cover or logo, the name, up to three lines, and the mark. One size for all. */
    data class Card(
        val picture: Picture, val name: String, val lines: List<Line>, val sign: Sign,
        /** It needs the player: it stands apart, highlighted. */
        val needs: Boolean = false,
        /** The game whose choice a tap on it opens in the same bubble. Null for a card that cannot be pressed. */
        val opens: String? = null,
        /** The game whose cover it shows. */
        val game: String? = null,
    )

    /** A save as a tile: its time, the device it came from and its size, the name of its file, and "Restart" on the one that waits. */
    data class Tile(val time: String, val second: String, val button: String? = null, val choice: Choice? = null, val file: String = "")

    /** The one button of the emulator's own bubble, and the page it opens. */
    data class Button(val word: String, val route: String)

    /** The Sync button at the foot, as wide as the bubble. [game] is the one game it is for; null for the whole emulator. */
    data class Foot(val game: String?, val button: String = SYNC)

    data class Bubble(
        /** The emulator's name over a list, with its logo or Back. Null where the bubble is about one game or the emulator itself. */
        val header: String? = null, val back: Boolean = false,
        val cards: List<Card> = emptyList(),
        /** A line stands between the cards that need the player and the synced ones. */
        val rule: Boolean = false,
        /** His one line that explains and asks. */
        val say: String? = null,
        val tiles: List<Tile> = emptyList(),
        val button: Button? = null,
        /** What stands in the place of the cards when there are none. */
        val note: String? = null,
        val foot: Foot? = null,
        /** He is at work: the moving bar stands in the place of Sync. */
        val bar: Boolean = false,
        /** The save a choice is about. */
        val status: GameStatus? = null,
    ) {
        /** Status: nothing but Sync can be pressed. Action: his line, and what is to be pressed. */
        val action: Boolean get() = say != null
    }

    const val SYNC = "Sync"
    const val NO_SAVE = "No save yet"
    const val NO_SAVES = "No saves yet"
    const val NEWER = "Newer save found"
    const val TWO = "Two different saves"
    /** Of two different saves, and of one that is held back. */
    const val SAY_PICK = "Pick the one to play. Both are kept."
    /** Restart closes the emulator. Where the app cannot restart it, there is none, and the player closes it. */
    fun sayNewer(emulator: String, restart: Boolean): String = "Found a newer save. " + (if (restart) "Restart closes ${shortTitle(emulator)} to load it" else BottomCards.closeToLoad(emulator)) + "."
    /** Said after what he asks wherever the press closes the emulator: what was not saved in the game is gone then (PR-DISKO-1.5). */
    fun closes(emulator: String): String = " $THIS_CLOSES ${shortTitle(emulator)}."
    const val THIS_CLOSES = "This closes"
    const val SAY_MISSING = Engine.Light.MISSING + ". Saves won't sync."
    const val SAY_UNSUPPORTED = Engine.Light.UNSUPPORTED + ". Saves won't sync."
    const val SAVE_ONCE = "Save once in the game"
    const val SAY_NOT_KNOWN = "I can't tell which game this is."
    const val SAY_NOT_IN_GAMES = Engine.Light.NOT_IN_GAMES + ". Saves won't sync."
    /** How many cards a list holds. */
    const val CARDS = 3

    /** How high the cards of a list are, in dp, and in how many lines a game's name may stand on them. [most] is how high the screen lets them be, for one whose words need it. */
    data class Fit(val card: Int, val names: Int, val most: Int)

    /**
     * A list is whole on every screen: its header, three cards and Sync, with nothing to scroll (PR-DISKO-1.10). Every card has the one
     * height. Where the screen is low the cards are lower, and a long name is cut to one line. [screen] is the height Android's bars leave free, in dp, and
     * [needs] says how many of the cards need the player: those stand apart, with room around them.
     */
    fun fit(screen: Int, needs: Int): Fit {
        val room = screen - HEAD - FOOT - EDGES - (if (needs > 0) (needs + 1) * APART else 0)
        val card = (room / CARDS).coerceIn(LOW_CARD, HIGH_CARD)
        return Fit(card, if (card >= TWO_NAMES) 2 else 1, maxOf(card, room / CARDS))
    }
    /** The parts of a list, in dp: its header, Sync at its foot, what is kept free above and below it, and around a card that needs the player. */
    const val HEAD = 45
    const val FOOT = 49
    /** Kept free above his bubble and below it. */
    const val CLEAR = 8
    private const val EDGES = 2 * CLEAR
    const val APART = 8
    private const val HIGH_CARD = 84
    private const val LOW_CARD = 58
    /** What a name in two lines and the two lines under it take, with the room above and below. */
    private const val TWO_NAMES = 84

    /** "Synced · 10:40 PM": the state, and the time where it is known. */
    fun syncedLine(at: Long?, time: (Long) -> String): String = listOfNotNull("Synced", at?.takeIf { it > 0 }?.let(time)?.ifEmpty { null }).joinToString(" · ")

    /** How the save of the game in hand stands, as its one line. */
    fun line(game: GameFacts, time: (Long) -> String): String = when (game.stand) {
        Stand.SYNCED -> syncedLine(game.at, time)
        Stand.CHECKING -> "Checking"
        Stand.FOUND -> Engine.Light.FOUND
        Stand.AWAY -> BottomCards.NOT_SYNCED + " · " + game.why.ifEmpty { LookEnd.NO_ANSWER.words }
        Stand.FAILED -> BottomCards.NOT_SYNCED + " · Sync failed"
        Stand.NO_SAVE -> NO_SAVE
        Stand.NOT_SYNCED -> BottomCards.NOT_SYNCED + if (game.why.isEmpty()) "" else " · " + game.why
        Stand.UP -> "Uploading"
        Stand.DOWN -> "Downloading"
        Stand.MISSING, Stand.UNSUPPORTED -> game.console
        Stand.NEWER -> NEWER
        Stand.TWO -> TWO
        Stand.HELD -> game.matter
    }

    /** The mark of each stand (PR-SCREEN-3). Only what needs the player is red. */
    fun sign(stand: Stand): Sign = when (stand) {
        Stand.SYNCED -> Sign.SYNCED
        Stand.CHECKING, Stand.FOUND -> Sign.CHECKING
        Stand.AWAY, Stand.FAILED, Stand.NOT_SYNCED, Stand.MISSING -> Sign.AWAY
        Stand.UNSUPPORTED -> Sign.UNSUPPORTED
        Stand.NO_SAVE -> Sign.WAITING
        Stand.UP -> Sign.UP
        Stand.DOWN -> Sign.DOWN
        Stand.NEWER -> Sign.NEWER
        Stand.TWO, Stand.HELD -> Sign.NEEDS
    }

    /** The card of a game: its cover, its name, how the save stands, and the mark. Where the player is needed the name of the save's file stands too. */
    fun card(game: GameFacts, time: (Long) -> String, opens: Boolean = false): Card = Card(
        if (game.stand != Stand.MISSING) Picture.GAME else if (game.disc) Picture.DISC else Picture.CARTRIDGE, game.name,
        listOfNotNull(game.file.takeIf { game.needs }?.let(::fileLine), Line(line(game, time))),
        sign(game.stand), needs = game.needs && opens, opens = game.key.takeIf { opens && game.needs }, game = game.key,
    )

    private fun fileLine(name: String): Line? = name.ifEmpty { null }?.let { Line(it, file = true) }

    /** A save's time on a tile, with its day: "Today, 11:10 AM" for one of today, as "25 Dec, 9:30 PM" for one before. */
    fun day(time: String): String = if (time.isEmpty() || ", " in time || time.firstOrNull()?.isDigit() != true || ':' !in time) time else "Today, $time"

    /** A save as a tile: its time, then the device it came from and its size, then the name of its file. That it is a save is said before the time where it is drawn. */
    fun tile(save: BottomCards.SaveTile, button: String? = null, pick: Boolean = true, file: String = ""): Tile =
        Tile(day(save.time), SaveWords.second(save.from, save.size), button, save.choice.takeIf { pick }, file)

    private fun say(game: GameFacts, emulator: Emulator): String = if (game.stand == Stand.NEWER) sayNewer(emulator.name, game.restart) else SAY_PICK + if (game.restart) closes(emulator.name) else ""

    /** A newer save is one tile with "Restart", and only the button is pressed. Two saves are two tiles with no button: a tap on a tile picks it. */
    private fun tiles(game: GameFacts): List<Tile> =
        if (game.stand == Stand.NEWER) game.tiles.take(1).map { tile(it, "Restart".takeIf { game.restart }, pick = false, file = game.file) }.ifEmpty { if (game.restart) listOf(Tile("", "", "Restart")) else emptyList() }
        else game.tiles.map { tile(it, file = game.file) }

    /** A synced save as a card: "Save" or "Save state" and when, the device it came from, the name of its file, and the tick. It cannot be pressed. */
    fun card(save: Synced, time: (Long) -> String): Card = Card(
        Picture.GAME, save.name,
        listOfNotNull(SaveWords.first(save.state, time(save.at)), SaveWords.second(save.device).ifEmpty { null }?.let { Line(it) }, fileLine(save.file)),
        Sign.SYNCED, game = save.key,
    )

    private fun card(emulator: Emulator): Card = Card(
        Picture.EMULATOR, emulator.name,
        listOf(Line(when (emulator.matter) {
            Matter.LOCKED -> BottomCards.LOCKED_BY_ANDROID
            Matter.SEVERAL -> "Found in ${emulator.folders} folders"
            Matter.UNREACHABLE -> "Cannot be reached"
            else -> emulator.folder
        }), Line(BottomCards.NOT_SYNCED)),
        if (emulator.matter == Matter.LOCKED) Sign.LOCKED else Sign.NEEDS,
    )

    /**
     * The bubble a tap on Disko opens. The emulator's own, alone, while the emulator needs the player; the game's while a game is
     * known; else the list: what needs the player first, then the newest synced saves, three cards in all. [opened] is the game
     * whose card was tapped in the list: its choice stands under it, and the header's icon is Back.
     */
    fun bubble(facts: Facts, opened: String? = null, time: (Long) -> String = ::savedLong, clock: (Long) -> String = { tileTime(it) }): Bubble {
        val emulator = facts.emulator
        if (emulator.matter != null) return Bubble(
            cards = listOf(card(emulator)),
            say = when (emulator.matter) {
                Matter.LOCKED -> "I can't reach its saves."
                Matter.NO_NEW_SAVES -> "No new saves are coming from this folder."
                Matter.SEVERAL -> "Its saves are in more than one folder."
                Matter.UNREACHABLE -> "I can't reach this folder."
            },
            button = if (emulator.matter == Matter.LOCKED) Button("Unlock", "pairing|" + emulator.id) else Button("Choose", "browse|" + emulator.id + if (emulator.states) "/states" else ""),
        )
        facts.game?.let { game ->
            return if (game.needs) Bubble(cards = listOf(card(game, clock)), say = say(game, emulator), tiles = tiles(game), status = game.status)
            // Nothing of its save, no other game, and nothing to press: his line stands in the place of Sync.
            else if (game.stand == Stand.MISSING) Bubble(cards = listOf(card(game, clock)), note = game.matter.ifEmpty { SAY_MISSING })
            else if (game.stand == Stand.UNSUPPORTED) Bubble(cards = listOf(card(game, clock)), note = SAY_UNSUPPORTED)
            else Bubble(cards = listOf(card(game, clock)), foot = Foot(game.key).takeIf { !game.stand.works }, bar = game.stand.works)
        }
        facts.needs.firstOrNull { it.key == opened }?.let { game ->
            return Bubble(header = emulator.name, back = true, cards = listOf(card(game, clock).copy(needs = true)), say = say(game, emulator), tiles = tiles(game), status = game.status)
        }
        val needs = facts.needs.take(CARDS)
        val synced = facts.synced.take(CARDS - needs.size)
        return Bubble(
            header = emulator.name,
            cards = needs.map { card(it, clock, opens = true) } + synced.map { card(it, time) },
            rule = needs.isNotEmpty() && synced.isNotEmpty(),
            note = (facts.unsure ?: NO_SAVES).takeIf { facts.menu && needs.isEmpty() && synced.isEmpty() },
            foot = Foot(null).takeIf { !facts.moving && !facts.found }, bar = facts.moving || facts.found,
        )
    }

    /**
     * His look at rest, and that of his strip at the edge. Red while the bubble he opens has something for the player to press, also
     * while a save moves: he carries one badge at most. The turning mark from the moment a save is found until it leaves, an arrow while a
     * save of this emulator moves, the tick for a moment once it arrived. The server out of reach and a sync that failed are
     * nothing the player can do something about: he rests, but for a save just made that waits for it, which has the gray mark until it is on
     * the server: whoever saves sees that it was noticed, and that it is not there yet. A check nobody asked for, with no save found, is nothing to show either.
     */
    fun look(facts: Facts, moving: Boolean? = null, arrived: Boolean = false): Look = when {
        facts.emulator.matter != null -> Look.NEEDS
        facts.game?.needs ?: facts.needs.isNotEmpty() -> Look.NEEDS
        facts.game?.stand == Stand.MISSING || facts.game?.stand == Stand.UNSUPPORTED -> Look.MISSING
        moving == true || facts.game?.stand == Stand.UP -> Look.UP
        moving == false || facts.game?.stand == Stand.DOWN -> Look.DOWN
        facts.found || facts.game?.stand == Stand.FOUND -> Look.FOUND
        facts.game?.waits == true -> Look.MISSING
        arrived -> Look.DONE
        else -> Look.RESTING
    }

    /** What is not said of a game while its emulator's folder is out of reach: that is said instead. */
    val WAITS = setOf(Stand.SYNCED, Stand.NO_SAVE, Stand.NOT_SYNCED, Stand.AWAY, Stand.FAILED, Stand.CHECKING, Stand.FOUND)

    /** How long the tick is shown, and how long he stays once the emulator is left. */
    const val DONE_MILLIS = 3_000L
    const val STAYS_MILLIS = 5_000L
    /** With a save on its way he stays until it is there. With a server that does not answer nothing comes of it: he does not stay for ever. */
    const val STAYS_AT_MOST_MILLIS = 20_000L

    /** How the save of the game in hand stands, from what the engine says of it. */
    fun stand(light: Engine.Light, state: GameState?, conflict: Boolean, standing: LookEnd): Pair<Stand, String> = when (light.kind) {
        Engine.Light.Kind.UP -> Stand.UP to ""
        Engine.Light.Kind.DOWN -> Stand.DOWN to ""
        Engine.Light.Kind.SAFE -> (if (light.say == Engine.Light.Say.SYNCED) Stand.SYNCED else Stand.NO_SAVE) to ""
        Engine.Light.Kind.NEEDS -> when {
            state == GameState.CONFLICT || (state == GameState.WRITING && conflict) -> Stand.TWO to ""
            state == GameState.HELD || state == GameState.WRITING -> Stand.HELD to ""
            light.say == Engine.Light.Say.NEWER || light.press == Engine.Light.Press.LOAD -> Stand.NEWER to ""
            // The server has a save of it, and where the emulator saves is not known before its first save (PR-FIND-1).
            light.say == Engine.Light.Say.THERE_ALREADY -> Stand.NOT_SYNCED to SAVE_ONCE
            else -> Stand.NOT_SYNCED to ""
        }
        Engine.Light.Kind.WAITING -> when {
            light.say == Engine.Light.Say.FOUND -> Stand.FOUND to ""
            light.say == Engine.Light.Say.CHECKING -> Stand.CHECKING to ""
            light.say == Engine.Light.Say.FAILED -> Stand.FAILED to ""
            standing == LookEnd.NO_ANSWER || standing == LookEnd.SERVER_ERROR -> Stand.AWAY to standing.words
            standing == LookEnd.FAILED -> Stand.FAILED to ""
            standing == LookEnd.NO_FILES -> Stand.NOT_SYNCED to standing.words
            // Its save is the server's, and the emulator was not seen to write it: one save in the game settles it (PR-SYNC-5).
            light.say == Engine.Light.Say.LAST_SAVE && state in setOf(GameState.IN_SYNC, GameState.SENT, GameState.RECEIVED) -> Stand.NOT_SYNCED to SAVE_ONCE
            // A game that was not saved in yet, in an emulator that was not seen to save yet: that is all there is to say.
            light.say == Engine.Light.Say.NO_SAVE -> if (state == null || state == GameState.EMPTY) Stand.NO_SAVE to "" else Stand.NOT_SYNCED to SAVE_ONCE
            light.press == Engine.Light.Press.RESUME -> Stand.NOT_SYNCED to "Paused"
            light.say == Engine.Light.Say.OFF -> Stand.NOT_SYNCED to "Sync off"
            else -> Stand.NOT_SYNCED to ""
        }
    }
}

/** The device a synced save came from, as far as this device has noted it: its own name for one made here. Null when nothing says. */
internal fun Engine.deviceOf(status: GameStatus): String? = runCatching {
    val content = ledger.look(status.key)?.syncedMd5
    when (content?.let { store.text("from:${status.key}:$it") }) {
        "1" -> thisDeviceName()
        "0" -> store.text("by:${status.key}:$content")
        // Sent in the last look: it was made here.
        else -> thisDeviceName().takeIf { status.state == GameState.SENT }
    }
}.getOrNull()

/**
 * What the last check left of an open emulator, for Disko's bubble (PR-DISKO-1). Only this emulator's own games are in it,
 * and none that is missing on the server. With [ask] it asks the server who sent a save that waits for a choice, and is then
 * never called on the screen's thread. [light] is how the engine says the save of the game in hand stands.
 */
internal fun Engine.diskoFacts(found: InstalledEmulator, light: Engine.Light?, kept: Map<String, List<BottomCards.SaveTile>> = emptyMap(), ask: Boolean = true): DiskoBubbles.Facts {
    val id = found.emulator.id
    val snapshot = snapshot.value
    val away = snapshot.standing.away
    val games = library.flow.value.games
    fun ownerOf(status: GameStatus) = library.saveOwner(Entry(status.platform.orEmpty(), status.title, null, status))
    val mine = snapshot.statuses.filter { ownerOf(it) == id }.map(::shownAs)
    fun gameOf(status: GameStatus) = status.game?.let { path -> games.firstOrNull { it.local?.path == path } } ?: romIdOf(status)?.let { rom -> games.firstOrNull { it.rom?.id == rom && it.here } }
    val looked = chosen(id) && !skipped(id)
    // The folder is the right one, and waits for Wi-Fi or for its card: he stays gray, and says for what.
    val held = if (looked && !needsUnlock(id) && severalPlaces(id).isEmpty() && (outOfReach(id) || statesLost(id))) outWaits(id, states = !outOfReach(id)) else null
    val matter = when {
        needsUnlock(id) -> DiskoBubbles.Matter.LOCKED
        looked && severalPlaces(id).isNotEmpty() -> DiskoBubbles.Matter.SEVERAL
        held == null && looked && (outOfReach(id) || statesLost(id)) -> DiskoBubbles.Matter.UNREACHABLE
        // Opened again and again with no new save: its saves are somewhere else (PR-FIND-7).
        held == null && looked && useOf(id).flagged -> DiskoBubbles.Matter.NO_NEW_SAVES
        else -> null
    }
    val emulator = DiskoBubbles.Emulator(id, found.label, matter, given(id)?.let(::shortPlace).orEmpty(), severalPlaces(id).size, states = !outOfReach(id) && statesLost(id))
    fun tilesOf(status: GameStatus) = kept[tilesKey(status)] ?: if (!ask) emptyList() else if (status.state == GameState.WAITING_FOR_EMULATOR) (if (away) emptyList() else listOfNotNull(newerTile(status))) else saveTiles(status)
    fun needing(status: GameStatus, key: String, name: String): DiskoBubbles.GameFacts? = when {
        status.needsUser -> DiskoBubbles.GameFacts(
            key, name, saveFileOf(status), if (status.state == GameState.HELD) DiskoBubbles.Stand.HELD else DiskoBubbles.Stand.TWO,
            matter = if (status.state == GameState.HELD) BottomCards.heldReason(doubtOf(status)) else "", tiles = tilesOf(status), restart = canRestart(), status = status,
        )
        status.state == GameState.WAITING_FOR_EMULATOR -> DiskoBubbles.GameFacts(key, name, saveFileOf(status), DiskoBubbles.Stand.NEWER, tiles = tilesOf(status), restart = canRestart(), status = status)
        else -> null
    }
    // The game in hand, once it is known. Of one the server lacks nothing is known but that.
    // One that is not among the games here is spoken of all the same, by its name.
    val stray = light?.takeIf { it.game == null && (it.say == Engine.Light.Say.NOT_IN_GAMES || it.say == Engine.Light.Say.NOT_KNOWN) }
        ?.let { DiskoBubbles.GameFacts("", it.title, "", DiskoBubbles.Stand.MISSING, matter = if (it.say == Engine.Light.Say.NOT_KNOWN) DiskoBubbles.SAY_NOT_KNOWN else DiskoBubbles.SAY_NOT_IN_GAMES) }
    // While its folder is being read it is named too.
    val coming = light?.takeIf { it.game == null }?.let { strayName(id) }?.let { DiskoBubbles.GameFacts("", it, "", DiskoBubbles.Stand.CHECKING) }
    val inHand = stray ?: coming ?: light?.game?.let(::gameBy)?.let { game ->
        if (light.missing) return@let DiskoBubbles.GameFacts(game.key, light.title, "", DiskoBubbles.Stand.MISSING, console = Systems.fullName(game.system), disc = Systems.of(game.system)?.disc == true)
        if (light.unsupported) return@let DiskoBubbles.GameFacts(game.key, light.title, "", DiskoBubbles.Stand.UNSUPPORTED, console = Systems.fullName(game.system))
        val status = statusInPlay(id, game.key)
        val name = light.title
        val conflict = status?.let { runCatching { ledger.look(it.key)?.conflict != null && !decided(it) }.getOrDefault(false) } == true
        val (stand, why) = DiskoBubbles.stand(light, status?.state, conflict, snapshot.standing).let { so -> if (held != null && so.first in DiskoBubbles.WAITS) DiskoBubbles.Stand.NOT_SYNCED to held.then else so }
        val asked = status?.takeIf { stand == DiskoBubbles.Stand.TWO || stand == DiskoBubbles.Stand.HELD }?.let { if (it.needsUser) it else it.copy(state = if (conflict) GameState.CONFLICT else GameState.HELD) }
        when {
            asked != null -> needing(asked, game.key, name)
            stand == DiskoBubbles.Stand.NEWER -> DiskoBubbles.GameFacts(
                game.key, name, status?.let(::saveFileOf).orEmpty(), stand,
                tiles = status?.takeIf { it.state == GameState.WAITING_FOR_EMULATOR }?.let(::tilesOf).orEmpty(), restart = canRestart(), status = status,
            )
            else -> DiskoBubbles.GameFacts(
                game.key, name, status?.takeIf { it.state != GameState.EMPTY }?.let(::saveFileOf).orEmpty(), stand,
                at = light.syncedAt, why = why, status = status,
                waits = (stand == DiskoBubbles.Stand.AWAY || stand == DiskoBubbles.Stand.FAILED) && status != null && onlyHere(status),
            )
        }
    } ?: light?.game?.let { key -> DiskoBubbles.GameFacts(key, light.title, "", DiskoBubbles.Stand.CHECKING) }
    val needs = mine.mapNotNull { status -> gameOf(status)?.takeIf { it.onServer }?.let { needing(status, it.key, shortTitle(status.title)) } }
        .sortedByDescending { it.status?.let(::savedAt) ?: 0 }
    val saves = mine.filter(::calledSynced).mapNotNull { status ->
        val game = gameOf(status)?.takeIf { it.onServer } ?: return@mapNotNull null
        val at = usedAt(status) ?: savedAt(status); val order = runCatching { ledger.look(status.key)?.syncedAtMillis }.getOrNull() ?: at
        DiskoBubbles.Synced(game.key, shortTitle(status.title), at, deviceOf(status)?.let { if (it == thisDeviceName()) THIS_DEVICE else it }, state = false, order = order, file = saveFileOf(status))
    }
    val states = if (snapshot.standing != LookEnd.FINE) emptyList() else states.value.filter { stateOwner(it) == id && it.onServer && standOf(it)?.stand == io.github.anakin06labs.pixelrelay.core.Stand.SYNCED }.mapNotNull { state ->
        val game = games.firstOrNull { state.of(it) }?.takeIf { it.onServer } ?: return@mapNotNull null
        DiskoBubbles.Synced(game.key, shortTitle(state.title), state.atMillis, THIS_DEVICE.takeIf { state.outcome == StateOutcome.SENT }, state = true, file = state.path?.substringAfterLast('/').orEmpty())
    }
    // In a game never another game's save (PR-DISKO-1.7): the others are listed only while the emulator is not playing.
    val others = atItsMenu(id)
    // That there are no saves is said only where that is known: not while the server is away or sync is off, nor of saves that are here and not synced.
    val here = mine.filter { it.state != GameState.EMPTY && (it.uncompared || romIdOf(it) != null) }
    val why = when {
        skipped(id) -> "Sync off"
        store.pausedAll -> "Paused"
        held != null -> held.then
        readmitted -> ""
        snapshot.standing != LookEnd.FINE -> snapshot.standing.words
        here.any { it.state == GameState.IN_SYNC || it.state == GameState.SENT || it.state == GameState.RECEIVED } -> DiskoBubbles.SAVE_ONCE
        here.isNotEmpty() -> ""
        else -> null
    }
    val unsure = why?.let { BottomCards.NOT_SYNCED + if (it.isEmpty()) "" else " · $it" }
    return DiskoBubbles.Facts(emulator, inHand, needs.takeIf { others }.orEmpty(), (saves + states).takeIf { others }.orEmpty().sortedByDescending { it.order }, menu = others, moving = movingSave.value?.emulator == Emulators.familyOf(id) && light?.silent != true, found = light?.say == Engine.Light.Say.FOUND, unsure = unsure)
}

/**
 * The strip that stays of Disko at the edge (PR-DISKO-1.8): what of it takes a touch, where it may stand, and what a touch on it means.
 * Many handhelds have a menu of their own that is pulled in from the middle of the edge, over whatever stands there. It is left alone, and
 * so is Android's own gesture: he stands clear of the middle.
 */
internal object DiskoEdge {
    /** In dp: a finger's width and more, though what is drawn in it is thin. */
    const val WIDE = 56
    const val HIGH = 100
    /** Half of the part of the edge that is kept free: a quarter of the screen's height, and a little more. */
    private const val MIDDLE = 0.13f

    /** Where he stands, measured from the middle of the screen: as he was put, and just above the middle, or below it, when that is on it. [area] is as high as what takes the touch. */
    fun place(at: Int, screen: Int, area: Int): Int {
        val most = ((screen - area) / 2).coerceAtLeast(0)
        val clear = ((screen * MIDDLE).toInt() + area / 2).coerceAtMost(most)
        return if (kotlin.math.abs(at) >= clear) at.coerceIn(-most, most) else if (at > 0) clear else -clear
    }

    /** Whether a slide moves him along the edge. Any other touch, however unsteady, brings him out. [dp] is one dp in pixels. */
    fun moves(inward: Float, along: Float, dp: Float): Boolean = kotlin.math.abs(along) > 24 * dp && kotlin.math.abs(along) > 2 * kotlin.math.abs(inward)
}
