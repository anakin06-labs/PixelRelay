package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.StateOutcome
import io.github.anakin06labs.pixelrelay.core.waitsForEmulator

/*
 * What Disko shows over an emulator (PR-DISKO-1): his look at rest, and the one bubble he opens when he is tapped. Which
 * bubble it is, what stands in it and in which order is worked out here from what the last check of the saves left;
 * OpenDisko only draws it. A bubble has one of two forms, status or action, one width, and one card size.
 */
object DiskoBubbles {
    /** His looks at rest: gray with no badge, an arrow while a save moves, a tick once it arrived, red when something needs the player. */
    enum class Look { RESTING, UP, DOWN, DONE, NEEDS }

    /** How the save of the game in hand stands. */
    enum class Stand { SYNCED, CHECKING, AWAY, FAILED, NO_SAVE, UP, DOWN, NOT_SYNCED, NEWER, TWO, HELD }

    /** What stands in the way of an emulator's saves, where the player can do something about it. */
    enum class Matter { LOCKED, NO_NEW_SAVES, SEVERAL, UNREACHABLE }

    /** One game of the open emulator and how its save stands. */
    data class GameFacts(
        /** The game's key among the games. */
        val key: String, val name: String,
        /** The save's file name; empty for a game with no save yet. */
        val file: String, val stand: Stand,
        /** For a synced save: the device it came from and when it synced, as far as they are known. */
        val device: String? = null, val at: Long? = null,
        /** For a save held back: the words that name what looks wrong. */
        val matter: String = "",
        /** The saves to pick from, or the newer save that waits. */
        val tiles: List<BottomCards.SaveTile> = emptyList(),
        /** Whether the app can close the emulator and open it again by itself. */
        val restart: Boolean = true,
        /** The one reason after "Not synced", where there is one to give. */
        val why: String = "",
        val status: GameStatus? = null,
    ) {
        val needs: Boolean get() = stand == Stand.NEWER || stand == Stand.TWO || stand == Stand.HELD
    }

    /** A save or a save state synced in the open emulator. */
    data class Synced(val key: String, val name: String, val at: Long, val device: String?, val file: String, val state: Boolean)

    data class Emulator(val id: String, val name: String, val matter: Matter? = null, /** The save folder, as it is said on a line. */ val folder: String = "", /** In how many folders its saves were found. */ val folders: Int = 0, /** The folder to choose is that of its save states. */ val states: Boolean = false)

    /** What the last check left of the open emulator, as far as a bubble is made of it. */
    data class Facts(
        val emulator: Emulator,
        /** The game being played, once it is known and the server has it. Null while the emulator alone is spoken of. */
        val game: GameFacts? = null,
        /** The games of this emulator that need the player, the newest first. */
        val needs: List<GameFacts> = emptyList(),
        /** The saves synced in this emulator, the newest first. */
        val synced: List<Synced> = emptyList(),
        /** A save or a save state of this emulator is moving. */
        val moving: Boolean = false,
    )

    enum class Picture { GAME, EMULATOR }

    /** One line of a card. [bold] stands before the rest in the heavier ink: a save's time. */
    data class Line(val text: String, val bold: String = "")

    /** A card of a bubble: the cover or logo, the name, one or two lines or the bar, and the mark. One size for all. */
    data class Card(
        val picture: Picture, val name: String, val lines: List<Line>, val sign: Sign,
        val bar: Boolean = false,
        /** It needs the player: it stands apart, highlighted. */
        val needs: Boolean = false,
        /** The game whose choice a tap on it opens in the same bubble. Null for a card that cannot be pressed. */
        val opens: String? = null,
        /** The game whose cover it shows. */
        val game: String? = null,
    )

    /** A save as a tile: its time, then "from" and the device and its size, and "Restart" on the one that waits. */
    data class Tile(val time: String, val second: String, val button: String? = null, val choice: Choice? = null)

    /** The one button of the emulator's own bubble, and the page it opens. */
    data class Button(val word: String, val route: String)

    /** The Sync button at the foot, with how far it reaches. [game] is the one game it is for; null for the whole emulator. */
    data class Foot(val scope: String, val game: String?, val button: String = SYNC)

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
        /** The save a choice is about. */
        val status: GameStatus? = null,
    ) {
        /** Status: nothing but Sync can be pressed. Action: his line, and what is to be pressed. */
        val action: Boolean get() = say != null
    }

    const val SYNC = "Sync"
    const val THIS_GAME = "This game only"
    const val NO_SAVE = "No save yet"
    const val NO_SAVES = "No saves yet"
    const val NEWER = "Newer save found"
    const val TWO = "Two different saves"
    const val SAY_NEWER = "Found a newer save. Restart to load it."
    const val SAY_TWO = "Saved on two devices. Pick one to keep."
    const val SAY_HELD = "Pick one to keep."
    /** How many cards a list holds. */
    const val CARDS = 3

    fun allOf(emulator: String) = "All of $emulator"

    /** "Synced · Nova · 10:40 PM": the state, the device and the time, as far as they are known. */
    fun syncedLine(device: String?, at: Long?, time: (Long) -> String): String = listOfNotNull("Synced", device?.ifEmpty { null }, at?.takeIf { it > 0 }?.let(time)?.ifEmpty { null }).joinToString(" · ")

    /** How the save of the game in hand stands, as its one line. Null while the bar stands in its place. */
    fun line(game: GameFacts, time: (Long) -> String): String? = when (game.stand) {
        Stand.SYNCED -> syncedLine(game.device, game.at, time)
        Stand.CHECKING -> "Checking"
        Stand.AWAY -> BottomCards.NOT_SYNCED + " · Server not reached"
        Stand.FAILED -> BottomCards.NOT_SYNCED + " · Sync failed"
        Stand.NO_SAVE -> NO_SAVE
        Stand.NOT_SYNCED -> BottomCards.NOT_SYNCED + if (game.why.isEmpty()) "" else " · " + game.why
        Stand.UP, Stand.DOWN -> null
        Stand.NEWER -> NEWER
        Stand.TWO -> TWO
        Stand.HELD -> game.matter
    }

    /** The mark of each stand (PR-SCREEN-3). Only what needs the player is red. */
    fun sign(stand: Stand): Sign = when (stand) {
        Stand.SYNCED -> Sign.SYNCED
        Stand.CHECKING -> Sign.CHECKING
        Stand.AWAY, Stand.FAILED, Stand.NOT_SYNCED -> Sign.AWAY
        Stand.NO_SAVE -> Sign.WAITING
        Stand.UP -> Sign.UP
        Stand.DOWN -> Sign.DOWN
        Stand.NEWER -> Sign.NEWER
        Stand.TWO, Stand.HELD -> Sign.NEEDS
    }

    /** The card of a game: its cover, its name, the save's file name, how the save stands, and the mark. */
    fun card(game: GameFacts, time: (Long) -> String, fileName: Boolean = true, opens: Boolean = false): Card = Card(
        Picture.GAME, game.name,
        listOfNotNull(game.file.takeIf { fileName && it.isNotEmpty() && game.stand != Stand.NO_SAVE }?.let(::Line), line(game, time)?.let(::Line)),
        sign(game.stand), bar = game.stand == Stand.UP || game.stand == Stand.DOWN, needs = game.needs && opens, opens = game.key.takeIf { opens && game.needs }, game = game.key,
    )

    /** A save's time on a tile, with its day: "Today, 11:10 AM" for one of today, as "25 Dec, 9:30 PM" for one before. */
    fun day(time: String): String = if (time.isEmpty() || ", " in time || time.firstOrNull()?.isDigit() != true || ':' !in time) time else "Today, $time"

    /** A save as a tile: its time first, then "from" and the device, then its size. The file name is not on it. */
    fun tile(save: BottomCards.SaveTile, button: String? = null, pick: Boolean = true): Tile =
        Tile(day(save.time), listOf(save.from, save.size).filter { it.isNotEmpty() }.joinToString(" · "), button, save.choice.takeIf { pick })

    private fun say(game: GameFacts): String = when (game.stand) { Stand.NEWER -> SAY_NEWER; Stand.TWO -> SAY_TWO; else -> SAY_HELD }

    /** A newer save is one tile with "Restart", and only the button is pressed. Two saves are two tiles with no button: a tap on a tile picks it. */
    private fun tiles(game: GameFacts): List<Tile> =
        if (game.stand == Stand.NEWER) game.tiles.take(1).map { tile(it, "Restart".takeIf { game.restart }, pick = false) }.ifEmpty { if (game.restart) listOf(Tile("", "", "Restart")) else emptyList() }
        else game.tiles.map { tile(it) }

    /** A synced save as a thin card: when and from which device, its file name with "Save" or "Save state", and the tick. It cannot be pressed. */
    fun card(save: Synced, time: (Long) -> String): Card = Card(
        Picture.GAME, save.name,
        listOf(Line(if (save.device.isNullOrEmpty()) "" else " from " + save.device, time(save.at)), Line(save.file + " · " + if (save.state) "Save state" else "Save")),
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
            return if (game.needs) Bubble(cards = listOf(card(game, clock)), say = say(game), tiles = tiles(game), status = game.status)
            else Bubble(cards = listOf(card(game, clock)), foot = Foot(THIS_GAME, game.key).takeIf { game.stand != Stand.UP && game.stand != Stand.DOWN })
        }
        facts.needs.firstOrNull { it.key == opened }?.let { game ->
            return Bubble(header = emulator.name, back = true, cards = listOf(card(game, clock, fileName = false).copy(needs = true)), say = say(game), tiles = tiles(game), status = game.status)
        }
        val needs = facts.needs.take(CARDS)
        val synced = facts.synced.take(CARDS - needs.size)
        return Bubble(
            header = emulator.name,
            cards = needs.map { card(it, clock, fileName = false, opens = true) } + synced.map { card(it, time) },
            rule = needs.isNotEmpty() && synced.isNotEmpty(),
            note = NO_SAVES.takeIf { needs.isEmpty() && synced.isEmpty() },
            foot = Foot(allOf(emulator.name), null).takeIf { !facts.moving },
        )
    }

    /**
     * His look at rest. Red while the bubble he opens has something for the player to press, also while a save moves: he
     * carries one badge at most. An arrow while a save of this emulator moves, the tick for a moment once it arrived. The
     * server out of reach and a sync that failed are nothing the player can do something about: he rests.
     */
    fun look(facts: Facts, moving: Boolean? = null, arrived: Boolean = false): Look = when {
        facts.emulator.matter != null -> Look.NEEDS
        facts.game?.needs ?: facts.needs.isNotEmpty() -> Look.NEEDS
        moving == true || facts.game?.stand == Stand.UP -> Look.UP
        moving == false || facts.game?.stand == Stand.DOWN -> Look.DOWN
        arrived -> Look.DONE
        else -> Look.RESTING
    }

    /** At the edge he is a see-through strip, and a red one when something needs the player. Moving and done are not shown there. */
    fun atEdge(look: Look): Look = if (look == Look.NEEDS) Look.NEEDS else Look.RESTING

    /** How long the tick is shown, and how long he stays once the emulator is left. */
    const val DONE_MILLIS = 3_000L
    const val STAYS_MILLIS = 3_000L

    /** How the save of the game in hand stands, from what the engine says of it. */
    fun stand(light: Engine.Light, state: GameState?, conflict: Boolean, away: Boolean): Pair<Stand, String> = when (light.kind) {
        Engine.Light.Kind.UP -> Stand.UP to ""
        Engine.Light.Kind.DOWN -> Stand.DOWN to ""
        Engine.Light.Kind.SAFE -> (if (light.line == "Synced") Stand.SYNCED else Stand.NO_SAVE) to ""
        Engine.Light.Kind.NEEDS -> when {
            state == GameState.CONFLICT || (state == GameState.WRITING && conflict) -> Stand.TWO to ""
            state == GameState.HELD || state == GameState.WRITING -> Stand.HELD to ""
            state == GameState.FAILED -> Stand.FAILED to ""
            light.line.startsWith("Newer save") || light.line.startsWith("Not loaded") || light.press == Engine.Light.Press.LOAD -> Stand.NEWER to ""
            else -> Stand.NO_SAVE to ""
        }
        Engine.Light.Kind.WAITING -> when {
            light.line.startsWith("Checking") -> Stand.CHECKING to ""
            away -> Stand.AWAY to ""
            light.press == Engine.Light.Press.RESUME -> Stand.NOT_SYNCED to "Paused"
            light.line == Engine.Light.OFF -> Stand.NOT_SYNCED to "Sync off"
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

/** The name of a save's file, as its emulator wrote it. A package of this app's has none worth showing. */
private fun fileNameOf(status: GameStatus): String = if (status.source == null && !Engine.onCard(status.platform)) status.path?.substringAfterLast('/').orEmpty() else ""

private val SYNCED_STATES = setOf(StateOutcome.IN_SYNC, StateOutcome.SENT, StateOutcome.RECEIVED)

/**
 * What the last check left of an open emulator, for Disko's bubble (PR-DISKO-1). Only this emulator's own games are in it,
 * and none that is missing on the server. With [ask] it asks the server who sent a save that waits for a choice, and is then
 * never called on the screen's thread. [light] is how the engine says the save of the game in hand stands.
 */
internal fun Engine.diskoFacts(found: InstalledEmulator, light: Engine.Light?, kept: Map<String, List<BottomCards.SaveTile>> = emptyMap(), ask: Boolean = true): DiskoBubbles.Facts {
    val id = found.emulator.id
    val snapshot = snapshot.value
    val away = snapshot.problem?.startsWith("Offline") == true
    val games = library.flow.value.games
    fun ownerOf(status: GameStatus) = library.saveOwner(Entry(status.platform.orEmpty(), status.title, null, status))
    val mine = snapshot.statuses.filter { ownerOf(it) == id }
    fun gameOf(status: GameStatus) = status.game?.let { path -> games.firstOrNull { it.local?.path == path } } ?: romIdOf(status)?.let { rom -> games.firstOrNull { it.rom?.id == rom && it.here } }
    val looked = chosen(id) && !skipped(id)
    val matter = when {
        needsUnlock(id) -> DiskoBubbles.Matter.LOCKED
        looked && severalPlaces(id).isNotEmpty() -> DiskoBubbles.Matter.SEVERAL
        looked && (outOfReach(id) || statesLost(id)) -> DiskoBubbles.Matter.UNREACHABLE
        // Opened again and again with no new save: its saves are somewhere else (PR-FIND-7).
        looked && useOf(id).flagged -> DiskoBubbles.Matter.NO_NEW_SAVES
        else -> null
    }
    val emulator = DiskoBubbles.Emulator(id, found.label, matter, given(id)?.let(::shortPlace).orEmpty(), severalPlaces(id).size, states = !outOfReach(id) && statesLost(id))
    fun tilesOf(status: GameStatus) = kept[tilesKey(status)] ?: if (!ask) emptyList() else if (status.state == GameState.WAITING_FOR_EMULATOR) (if (away) emptyList() else listOfNotNull(newerTile(status))) else saveTiles(status)
    fun needing(status: GameStatus, key: String, name: String): DiskoBubbles.GameFacts? = when {
        status.needsUser -> DiskoBubbles.GameFacts(
            key, name, fileNameOf(status), if (status.state == GameState.HELD) DiskoBubbles.Stand.HELD else DiskoBubbles.Stand.TWO,
            matter = if (status.state == GameState.HELD) BottomCards.heldReason(status.detail) else "", tiles = tilesOf(status), status = status,
        )
        status.state == GameState.WAITING_FOR_EMULATOR -> DiskoBubbles.GameFacts(key, name, fileNameOf(status), DiskoBubbles.Stand.NEWER, tiles = tilesOf(status), restart = canRestart(), status = status)
        else -> null
    }
    // The game in hand, once it is known: the engine says nothing of one the server lacks.
    val inHand = light?.game?.let { key -> games.firstOrNull { it.key == key } }?.let { game ->
        val status = statusInPlay(id, game.key)
        val name = light.title
        val conflict = status?.let { runCatching { ledger.look(it.key)?.conflict != null }.getOrDefault(false) } == true
        val (stand, why) = DiskoBubbles.stand(light, status?.state, conflict, away)
        val asked = status?.takeIf { stand == DiskoBubbles.Stand.TWO || stand == DiskoBubbles.Stand.HELD }?.let { if (it.needsUser) it else it.copy(state = if (conflict) GameState.CONFLICT else GameState.HELD) }
        when {
            asked != null -> needing(asked, game.key, name)
            stand == DiskoBubbles.Stand.NEWER -> DiskoBubbles.GameFacts(
                game.key, name, status?.let(::fileNameOf).orEmpty(), stand,
                tiles = status?.takeIf { it.state == GameState.WAITING_FOR_EMULATOR }?.let(::tilesOf).orEmpty(), restart = canRestart(), status = status,
            )
            else -> DiskoBubbles.GameFacts(
                game.key, name, status?.takeIf { it.state != GameState.EMPTY }?.let(::fileNameOf).orEmpty(), stand,
                device = status?.let(::deviceOf), at = light.syncedAt, why = why, status = status,
            )
        }
    }
    val needs = mine.mapNotNull { status -> gameOf(status)?.takeIf { it.onServer }?.let { needing(status, it.key, shortTitle(status.title)) } }
        .sortedByDescending { it.status?.let(::savedAt) ?: 0 }
    val saves = mine.filter(::calledSynced).mapNotNull { status ->
        val game = gameOf(status)?.takeIf { it.onServer } ?: return@mapNotNull null
        val at = runCatching { ledger.look(status.key)?.syncedAtMillis }.getOrNull() ?: savedAt(status)
        DiskoBubbles.Synced(game.key, shortTitle(status.title), at, deviceOf(status), fileNameOf(status).ifEmpty { status.title }, state = false)
    }
    val states = if (away) emptyList() else states.value.filter { stateOwner(it) == id && it.path != null && it.onServer && it.outcome in SYNCED_STATES && !it.waitsForEmulator }.mapNotNull { state ->
        val game = games.firstOrNull { state.of(it) }?.takeIf { it.onServer } ?: return@mapNotNull null
        DiskoBubbles.Synced(game.key, shortTitle(state.title), state.atMillis, if (state.outcome == StateOutcome.SENT) thisDeviceName() else null, state.path!!.substringAfterLast('/'), state = true)
    }
    return DiskoBubbles.Facts(emulator, inHand, needs, (saves + states).sortedByDescending { it.at }, moving = movingSave.value?.emulator == Emulators.familyOf(id))
}
