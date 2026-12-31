package io.github.anakin06labs.pixelrelay.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
    /**
     * What a card can be about, most pressing first: the order they come up in, one at a time. A "Delete" that was refused and a
     * restore that failed are said first, for they go with the next press. "Game still open" comes before a download that failed.
     */
    enum class Kind { NOT_DELETED, NOT_RESTORED, TICKED, CHOICE, HELD, NEWER, NO_SERVER, /** The player has paused all of it. */ PAUSED, LOCKED, SAVE_FOLDER, /** A folder that is the right one is out of reach for a while. */ SAVES_WAIT, GAMES_FOLDER, BACKGROUND, STOPPED, NO_EMULATORS, GAME_OPEN, DOWNLOAD_FAILED, SERVER_AWAY, SYNC_FAILED, DOWNLOADING, MOVING, SYNC_OFF, SYNCED, /** The folder stood in, in the folder browser: the page hands it over. */ FOLDER, UPDATE, UPDATE_FAILED, UPDATING }

    /** The picture on the left: the game's cover, the emulator's logo, or a plain sign for what has no picture of its own. */
    enum class Picture { GAME, EMULATOR, EMULATORS, DEVICE, SERVER, GAMES, DOWNLOAD, APP }

    /** One of two saves to pick from: its time first, then "from" and the device, then its size. */
    data class SaveTile(val time: String, val from: String, val size: String, val choice: Choice)

    data class Card(
        val kind: Kind, val picture: Picture,
        /** Left: what it is about. The name, and under it the name of the save's file, or what is so of it. */
        val name: String, val file: String, val sign: Sign,
        /** Middle: two short lines, or one line and a bar. */
        val first: String, val second: String = "", val bar: Boolean = false,
        /** Right: the one button, or the two saves to pick from. Neither when there is nothing to press. */
        val button: String? = null, val saves: List<SaveTile> = emptyList(),
        /** The emulator it is about, by its id, or the game by its server id. */
        val emulator: String? = null, val romId: Long? = null,
        /** The save a choice is about. */
        val status: GameStatus? = null,
        /** How far the bar is, 0 to 1, for a move whose end is known: a download. Null for a bar that only shows work. */
        val fraction: Float? = null,
        /** The game it is about, by its key among the games: a download. */
        val game: String? = null,
        /** A save that is shown beside the button and is not pressed: the newer one that waits. */
        val shown: SaveTile? = null,
        /** A second, plain button beside the card's own, reached with the highlight: "Remove" in the folder browser. */
        val other: String? = null,
        /** The folder to choose is that of the emulator's save states. */
        val states: Boolean = false,
    ) {
        /** Something on it can be pressed. */
        val pressable: Boolean get() = button != null || saves.isNotEmpty()
        /** What stands under the name is the name of a save's file. */
        val namesFile: Boolean get() = kind in ABOUT_A_SAVE
    }

    /** A save that waits for the player's choice, with the two saves to pick from. [emulator] is whose save it is. */
    data class Decision(val status: GameStatus, val tiles: List<SaveTile>, val emulator: String? = null, /** What speaks against a save that is held, as its record has it. */ val doubt: io.github.anakin06labs.pixelrelay.core.Doubt? = null, val file: String = fileOf(status))

    /** The games ticked under "On server": how many, their size together, the room left, and where they go. */
    data class Ticked(val count: Int, val bytes: Long, val free: Long?, val goesTo: String)

    /** A game's file, for a card about a download or a "Delete": its key among the games, its name, its console and its size. */
    data class GameFile(val key: String, val title: String, val system: String, val bytes: Long, /** Why it was refused. */ val kept: Kept? = null, /** Why its download failed, and whether for want of room. */ val why: String = "", val noRoom: Boolean = false)

    /** A save of a game, for a card about a restore: the game's name, the save's file name, the save here, and why it failed. */
    data class GameSave(val title: String, val file: String, val status: GameStatus? = null, val why: NotRestored? = null)

    /**
     * The one game a game's page is about (PR-SCREEN-2): the cards there are kept to it and its [emulator]. [key] is the game's
     * among the games, [file] the name of its save, [saves] its saves here, [discs] its files in their order, [romIds] its ids on the server.
     */
    data class OneGame(val emulator: String, val key: String, val title: String, val file: String, val saves: Set<String>, val discs: List<String>, val romIds: Set<Long>)

    /** The download that is running: the game, its place in the queue, and how far it is. */
    data class Download(val game: GameFile, val place: Int, val of: Int, val fraction: Float)

    /** A newer save that waits for its emulator to be closed. [tile] is that save, when the server could be asked; [restart] whether the app can restart the emulator. */
    data class Newer(val status: GameStatus, val tile: SaveTile?, val emulator: String, val restart: Boolean, val file: String = fileOf(status))

    /** A save whose sync did not go through. */
    data class Failed(val status: GameStatus, val emulator: String, val file: String = fileOf(status))

    /** The name of a save's file where its path says it: a save on a memory card has none of its own, and a package of this app's is named by what is in it. */
    private fun fileOf(status: GameStatus): String = if (status.source == null && !Engine.onCard(status.platform)) status.path?.substringAfterLast('/').orEmpty() else ""

    /**
     * "Save · Zelda.srm": a save that moves, or just did, with the name of its file on this device, by what [files] has of it. One that
     * comes down is moved under the name the other device sent it by, and a package under a name of this app's: neither is ever said.
     */
    private fun moved(save: Engine.MovingSave, files: Map<String, String>): String =
        SaveWords.second(SaveWords.SAVE, save.file.takeIf { name -> save.up && PACKAGES.none(name::endsWith) }?.ifEmpty { null } ?: files[movedKey(save.emulator, save.romId)].orEmpty())
    private val PACKAGES = listOf(io.github.anakin06labs.pixelrelay.core.SaveRules.EXTENSION, io.github.anakin06labs.pixelrelay.core.PspStaging.EXTENSION)

    /** An emulator that needs something, by its id and the name it is installed under. [reason] is what is so of its saves. */
    data class Emulator(val id: String, val name: String, val reason: String = "", /** The folder to choose is that of its save states. */ val states: Boolean = false, /** Its folder cannot be got at now. */ val unreachable: Boolean = false, /** The folder is the right one, and is waited for: nothing is chosen. */ val waits: Boolean = false, /** What it waits for, where that is known. */ val then: String = "")

    /** What the last check left, as far as a card is made of it. */
    data class Facts(
        val decisions: List<Decision> = emptyList(),
        /** A server is connected, and it accepts this device. */
        val server: Boolean = true,
        /** The emulators whose saves Android locks: one Unlock opens all of them. */
        val locked: List<Emulator> = emptyList(),
        /** The emulators whose save folder is to be chosen. */
        val choose: List<Emulator> = emptyList(),
        /** The emulators whose folder waits for Wi-Fi after a restart, or for its SD card: nothing is to be chosen. */
        val held: List<Emulator> = emptyList(),
        val gamesFolder: Boolean = true,
        /** The app may run in the background. */
        val background: Boolean = true,
        /** The launcher here stops an app that is closed, and nothing keeps this one off its list yet (PR-SYNC-7.2). */
        val stops: Boolean = false,
        /** How many emulators were found on the handheld; null while that is not known. */
        val emulators: Int? = null,
        /** How the last look stood as a whole: whether the server said anything of the saves. */
        val standing: LookEnd = LookEnd.FINE,
        val moving: Engine.MovingSave? = null,
        /** The games ticked on the emulator's page that is shown. */
        val ticked: Ticked? = null,
        /** A "Delete" that was refused, until the next press. */
        val notDeleted: GameFile? = null,
        val newer: List<Newer> = emptyList(),
        /** The downloads that failed and wait for the player. */
        val failedDownloads: List<GameFile> = emptyList(),
        val failedSyncs: List<Failed> = emptyList(),
        val download: Download? = null,
        /** The emulators whose sync is switched off. */
        val off: List<Emulator> = emptyList(),
        /** A restore that could not start because the game is running: until the game is closed. */
        val gameOpen: GameSave? = null,
        /** A restore that failed, until the next press. */
        val notRestored: GameSave? = null,
        /** All syncing was paused by the player, in the notification. */
        val paused: Boolean = false,
        /** A newer version of the app, once it is due on the page shown, or on its way (PR-PROJECT-4). */
        val update: UpdateState = UpdateState.None,
        /** The names of the saves' files, by [movedKey], for a save that moves and for a game's page. */
        val files: Map<String, String> = emptyMap(),
    ) {
        /** Whether an emulator's saves cannot be got at now, behind the lock or in a folder that is not there: how its games stood says nothing (PR-SYNC-5.2). */
        fun unread(emulatorId: String): Boolean = locked.any { it.id == emulatorId } || choose.any { it.id == emulatorId && !it.states && it.unreachable }
    }

    /** "GBA · 8 MB": a game's console and its size, as the line under its name. */
    fun consoleAndSize(system: String, bytes: Long): String = listOf(io.github.anakin06labs.pixelrelay.core.Systems.name(system), size(bytes)).filter { it.isNotEmpty() }.joinToString(" · ")

    /** Why a download failed, in the card's few words. */
    fun downloadReason(why: String, noRoom: Boolean = false): String = if (noRoom) "Not enough storage" else why.trim().removeSuffix(".").ifEmpty { "The server did not send it" }

    /** Why a restore failed, in the card's few words: the one reason, without a full stop. */
    fun restoreReason(why: NotRestored?): String = why?.words.orEmpty().trim().substringBefore(". ").removeSuffix(".").ifEmpty { "The save could not be put back" }

    /** Restart closes the emulator the save waits for: said before it is pressed, as what was not saved in the game is gone then (PR-DISKO-1.5). */
    fun closesToLoad(emulator: String): String = "Closes ${shortTitle(emulator)} to load it"
    /** Where the app cannot restart it, there is no Restart: the save is put in place once the player has closed the emulator. */
    fun closeToLoad(emulator: String): String = "Close ${shortTitle(emulator)} to load it"

    const val NOT_SYNCED = "Not synced"
    const val LOCKED_BY_ANDROID = "Saves locked by Android"

    /** Why a save is held, in the two words the card begins with: one of six. */
    fun heldReason(doubt: io.github.anakin06labs.pixelrelay.core.Doubt?): String = when (doubt) {
        io.github.anakin06labs.pixelrelay.core.Doubt.BLANK -> "Blank save"
        io.github.anakin06labs.pixelrelay.core.Doubt.SMALLER -> "Smaller save"
        io.github.anakin06labs.pixelrelay.core.Doubt.MISSING -> "Missing files"
        io.github.anakin06labs.pixelrelay.core.Doubt.CHANGED -> "Major change"
        io.github.anakin06labs.pixelrelay.core.Doubt.FORMAT -> "Different format"
        io.github.anakin06labs.pixelrelay.core.Doubt.OLDER -> "Older save"
        // Nothing in its record says it: that the two differ is all that is known.
        null -> DiskoBubbles.TWO
    }

    /**
     * Every card there is to show now, the most pressing first (PR-SCREEN-2). On an emulator's page ([emulator], by its id) the
     * cards are kept to that emulator and its games; a download is shown on every page. "Sync off" comes up on the
     * emulator's own page only, and last. On a game's page ([game]) they are kept to that game and its emulator, and the
     * card shows the game and its save's file name where it would show the server.
     */
    fun all(facts: Facts, emulator: String? = null, game: OneGame? = null): List<Card> = listed(facts, emulator, game).let { cards ->
        // While everything is paused, what answers the player's own press and goes again comes before that it is: a restore, an update (PR-SYNC-1.4).
        // A download that failed stays until it is tried again: before "Paused" it would hide Resume for as long.
        val (own, rest) = cards.partition { facts.paused && it.kind in OWN }; val at = rest.indexOfFirst { it.kind == Kind.PAUSED }
        if (own.isEmpty()) cards else rest.take(at) + own + rest.drop(at)
    }
    private val ABOUT_A_SAVE = setOf(Kind.NOT_RESTORED, Kind.CHOICE, Kind.HELD, Kind.NEWER, Kind.GAME_OPEN, Kind.SERVER_AWAY, Kind.SYNC_FAILED, Kind.MOVING, Kind.SYNCED)
    private val OWN = setOf(Kind.GAME_OPEN, Kind.UPDATE_FAILED, Kind.UPDATING)

    private fun listed(facts: Facts, emulator: String?, game: OneGame?): List<Card> = buildList {
        val emulator = emulator ?: game?.emulator
        fun mine(id: String?) = emulator == null || id == null || id == emulator
        fun ofGame(status: GameStatus) = game == null || GamePage.saveId(status) in game.saves
        facts.notDeleted?.let { add(Card(Kind.NOT_DELETED, Picture.GAME, shortTitle(it.title), consoleAndSize(it.system, it.bytes), Sign.NOT_DELETED, "Not deleted", it.kept?.words.orEmpty(), game = it.key)) }
        facts.notRestored?.let { add(Card(Kind.NOT_RESTORED, Picture.GAME, shortTitle(it.title), it.file, Sign.NOT_RESTORED, "Not restored", restoreReason(it.why), status = it.status)) }
        if (emulator != null && game == null) facts.ticked?.takeIf { it.count > 0 }?.let {
            add(Card(
                Kind.TICKED, Picture.DOWNLOAD, if (it.count == 1) "1 game chosen" else "${it.count} games chosen",
                listOfNotNull(size(it.bytes).ifEmpty { null }, it.free?.let { free -> size(free) + " free" }).joinToString(" · "), Sign.SERVER,
                "Ready to download", if (it.goesTo.isEmpty()) "" else "To " + it.goesTo.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\'), button = "Download",
            ))
        }
        for (one in facts.decisions.filter { mine(it.emulator) && ofGame(it.status) }) {
            val held = one.status.state == GameState.HELD
            // Neither is lost: the one that is not played stays among the game's earlier saves (PR-SAFE-2.2).
            add(Card(
                if (held) Kind.HELD else Kind.CHOICE, Picture.GAME, shortTitle(one.status.title), one.file, Sign.NEEDS,
                if (held) heldReason(one.doubt) else "Two different saves", "Pick the one to play · Both are kept", saves = one.tiles, status = one.status,
            ))
        }
        // A newer save waits for its emulator to be closed and opened again: the save itself is shown, and Restart does both.
        for (one in facts.newer.filter { mine(it.emulator) && ofGame(it.status) }) add(Card(
            Kind.NEWER, Picture.GAME, shortTitle(one.status.title), one.file, Sign.NEWER, "Newer save found", if (one.restart) closesToLoad(Emulators.nameOf(one.emulator)) else closeToLoad(Emulators.nameOf(one.emulator)),
            button = "Restart".takeIf { one.restart }, emulator = one.emulator, status = one.status, shown = one.tile,
        ))
        if (!facts.server) add(Card(Kind.NO_SERVER, Picture.SERVER, "Server", "Not connected", Sign.NEEDS, NOT_SYNCED, "Connect your server", button = "Connect"))
        // One card for all emulators, the same on every page (PR-SYNC-1.4).
        if (facts.paused) add(Card(Kind.PAUSED, Picture.APP, APP, "", Sign.PAUSED, PAUSED, button = "Resume"))
        val locked = if (emulator == null) facts.locked else facts.locked.filter { it.id == emulator }
        if (locked.size == 1) locked.single().let { add(Card(Kind.LOCKED, Picture.EMULATOR, it.name, LOCKED_BY_ANDROID, Sign.LOCKED, NOT_SYNCED, "Unlock to sync its saves", button = "Unlock", emulator = it.id)) }
        if (locked.size > 1) add(Card(Kind.LOCKED, Picture.EMULATORS, "${locked.size} emulators", LOCKED_BY_ANDROID, Sign.LOCKED, NOT_SYNCED, "Unlock once, for all of them", button = "Unlock"))
        for (one in facts.choose.filter { mine(it.id) }) add(Card(Kind.SAVE_FOLDER, Picture.EMULATOR, one.name, one.reason, Sign.NEEDS, NOT_SYNCED, "Choose its save folder", button = "Choose", emulator = one.id, states = one.states))
        for (one in facts.held.filter { mine(it.id) }.sortedBy { it.then != EmulatorSettings.Need.RESTARTED.then }) add(Card(Kind.SAVES_WAIT, Picture.EMULATOR, one.name, one.reason, Sign.WAITING, NOT_SYNCED, one.then, emulator = one.id))
        if (!facts.gamesFolder) add(Card(Kind.GAMES_FOLDER, Picture.GAMES, "Games", "", Sign.NEEDS, "Games not found", button = "Choose"))
        if (!facts.background) add(Card(Kind.BACKGROUND, Picture.DEVICE, "This device", "", Sign.NEEDS, "Sync stops in games", button = "Allow"))
        // Where emulators are locked their card is up, and its Unlock settles this as well.
        if (facts.stops && facts.locked.isEmpty()) add(Card(Kind.STOPPED, Picture.DEVICE, "This device", "", Sign.NEEDS, "Sync stops when closed", "Unlock to keep it on", button = "Unlock"))
        if (facts.emulators == 0) add(Card(Kind.NO_EMULATORS, Picture.DEVICE, "This device", "", Sign.NONE, "No emulators found"))
        // A restore that cannot start because the game is running: nothing to press, and it goes when the game is closed (PR-SAFE-5).
        facts.gameOpen?.let { add(Card(Kind.GAME_OPEN, Picture.GAME, shortTitle(it.title), it.file, Sign.GAME_OPEN, "Game still open", "Close it to restore", status = it.status)) }
        // One that failed stays, says why, and is tried again when the player asks (PR-GAME-4).
        for (one in facts.failedDownloads) add(Card(Kind.DOWNLOAD_FAILED, Picture.GAME, shortTitle(one.title), consoleAndSize(one.system, one.bytes), Sign.NOT_DOWNLOADED, "Not downloaded", downloadReason(one.why, one.noRoom), button = "Retry", game = one.key))
        (facts.update as? UpdateState.Failed)?.let { add(Card(Kind.UPDATE_FAILED, Picture.APP, APP, "Version ${it.release.version}", Sign.NEEDS, "Not updated", it.why, button = "Retry".takeIf { _ -> it.again })) }
        // Nothing was held against the server in the last look: one card, with what stood in the way. A device that is refused has its own card.
        if (facts.standing in STOPS) (if (facts.standing.away) "Saves sync when it is back" else "Trying again by itself").let { then ->
            // On a game's page a stop shows the game and its save's file name on the left.
            if (game != null) add(Card(Kind.SERVER_AWAY, Picture.GAME, game.title, game.romIds.firstNotNullOfOrNull { facts.files[movedKey(game.emulator, it)] }.orEmpty(), Sign.AWAY, facts.standing.words, then, game = game.key))
            else if (facts.standing == LookEnd.FAILED) add(Card(Kind.SERVER_AWAY, Picture.DEVICE, "This device", "", Sign.AWAY, facts.standing.words, then))
            else add(Card(Kind.SERVER_AWAY, Picture.SERVER, "Server", "", Sign.AWAY, facts.standing.words, then))
        }
        for (one in facts.failedSyncs.filter { mine(it.emulator) && ofGame(it.status) }) add(Card(Kind.SYNC_FAILED, Picture.GAME, shortTitle(one.status.title), one.file, Sign.AWAY, "Sync failed", "Trying again by itself", emulator = one.emulator, status = one.status))
        // The game that is downloading, how far the queue is, and the bar. Its one button cancels that game (PR-GAME-4).
        facts.download?.let {
            // A disc of the game whose page this is: the game, the disc and its size, "Downloading" with the bar, and Cancel.
            val disc = game?.discs?.indexOf(it.game.key) ?: -1
            if (game != null && disc >= 0 && game.discs.size > 1) add(Card(
                Kind.DOWNLOADING, Picture.GAME, game.title, listOf("Disc ${disc + 1}", size(it.game.bytes)).filter { part -> part.isNotEmpty() }.joinToString(" · "), Sign.DOWN,
                "Downloading", bar = true, button = "Cancel", fraction = it.fraction.coerceIn(0f, 1f), game = it.game.key,
            ))
            else add(Card(
                Kind.DOWNLOADING, Picture.GAME, shortTitle(it.game.title), consoleAndSize(it.game.system, it.game.bytes), Sign.DOWN,
                "Downloading ${it.place} of ${it.of}", bar = true, button = "Cancel", fraction = it.fraction.coerceIn(0f, 1f), game = it.game.key,
            ))
        }
        when (val update = facts.update) {
            is UpdateState.Downloading -> add(Card(Kind.UPDATING, Picture.APP, APP, "Version ${update.release.version}", Sign.DOWN, "Downloading", bar = true, button = "Cancel", fraction = update.fraction.coerceIn(0f, 1f)))
            is UpdateState.Installing -> add(Card(Kind.UPDATING, Picture.APP, APP, "Version ${update.release.version}", Sign.DOWN, "Installing", bar = true))
            else -> Unit
        }
        facts.moving?.takeIf { mine(it.emulator) && (game == null || it.romId in game.romIds) }?.let { add(Card(Kind.MOVING, Picture.GAME, it.title, moved(it, facts.files), if (it.up) Sign.UP else Sign.DOWN, if (it.up) "Uploading" else "Downloading", bar = true, emulator = it.emulator, romId = it.romId)) }
        // The emulator's sync is switched off: said on its own page, last, for as long as it is off (PR-FIND-6).
        if (emulator != null && game == null) facts.off.firstOrNull { it.id == emulator }?.let { add(Card(Kind.SYNC_OFF, Picture.EMULATOR, it.name, "Saves stay on this device", Sign.PAUSED, "Sync off", "Turn on to sync its saves", button = "Turn on", emulator = it.id)) }
        // After everything else there is to say.
        (facts.update as? UpdateState.Ready)?.let { add(Card(Kind.UPDATE, Picture.APP, APP, "Version ${it.release.version}", Sign.DOWN, "Update ready", size(it.release.size), button = "Update")) }
    }

    const val APP = "PixelRelay"
    const val PAUSED = "Paused"
    /** What keeps a whole look from being held against the server, and is said by a card. */
    private val STOPS = setOf(LookEnd.NO_ANSWER, LookEnd.SERVER_ERROR, LookEnd.FAILED)

    /** The one card that is up: the most pressing. None when there is nothing to show; it never comes up to say that all is synced. */
    fun first(facts: Facts, emulator: String? = null, game: OneGame? = null, /** What the page says itself, with the same button. */ without: Set<Kind> = emptySet()): Card? = all(facts, emulator, game).firstOrNull { it.kind !in without }

    /** The card as a page shows it: none over a page that settles what it asks for, and none while the keyboard is open, so what is typed for stays in view. */
    fun up(card: Card?, route: String, keyboard: Boolean): Card? = card.takeIf { onPage(route) && !keyboard }

    /** The emulator whose page a route is, or null on every other page. */
    fun emulatorOf(route: String): String? = route.takeIf { it.startsWith("emu|") || it.startsWith("link|") }?.substringAfter('|')?.ifEmpty { null }

    /** What a press of the card's button does. */
    sealed interface Act {
        /** Opens the page where it is settled. */
        data class Go(val route: String) : Act
        /** Downloads the ticked games. */
        object Download : Act
        /** Cancels the game that is downloading; the next one waiting begins by itself. */
        data class Cancel(val game: String) : Act
        data class Retry(val game: String) : Act
        /** Closes the emulator, puts the newer save in place, and opens it again. */
        data class Restart(val emulator: String) : Act
        data class TurnOn(val emulator: String, val name: String) : Act
        /** Ends the pause of all syncing. */
        object Resume : Act
        /** Asks Android to let the app run in the background. */
        object Allow : Act
        /** With two saves to pick from: moves the highlight onto them. */
        object Saves : Act
        /** In the folder browser: takes the folder stood in. */
        object Select : Act
        /** Fetches the newer version of the app and hands it to Android. */
        object Update : Act
        object CancelUpdate : Act
    }

    fun act(card: Card): Act? = when {
        card.saves.isNotEmpty() -> Act.Saves
        card.button == null -> null
        card.kind == Kind.TICKED -> Act.Download
        card.kind == Kind.DOWNLOADING -> card.game?.let { Act.Cancel(it) }
        card.kind == Kind.DOWNLOAD_FAILED -> card.game?.let { Act.Retry(it) }
        card.kind == Kind.NEWER -> card.emulator?.let { Act.Restart(it) }
        card.kind == Kind.SYNC_OFF -> card.emulator?.let { Act.TurnOn(it, card.name) }
        card.kind == Kind.BACKGROUND -> Act.Allow
        card.kind == Kind.PAUSED -> Act.Resume
        card.kind == Kind.FOLDER -> Act.Select
        card.kind == Kind.UPDATE || card.kind == Kind.UPDATE_FAILED -> Act.Update
        card.kind == Kind.UPDATING -> Act.CancelUpdate
        else -> route(card)?.let { Act.Go(it) }
    }

    /** The card of a save whose move ended well, for a moment, before it goes: on Home, and on the pages of its emulator and of its game. */
    fun synced(ended: Engine.Ended, emulator: String? = null, game: OneGame? = null, files: Map<String, String> = emptyMap()): Card? = ended.save.takeIf { (emulator == null || Emulators.familyOf(it.emulator) == Emulators.familyOf(emulator)) && (game == null || it.romId in game.romIds) }
        ?.let { Card(Kind.SYNCED, Picture.GAME, it.title, moved(it, files), Sign.SYNCED, "Synced", "Just now", emulator = it.emulator, romId = it.romId) }

    /** How long "Synced" stays at the end of a move. */
    const val SYNCED_MILLIS = 2_500L

    /** The card on show: what is up [now], or for a moment the save that [justMoved]. It never stands over anything there is to say. */
    fun shown(now: Card?, justMoved: Card?): Card? = now ?: justMoved

    /** The page the card's button opens, where what it says is settled in one press. Null for a button that opens a screen of Android's. */
    fun route(card: Card): String? = when (card.kind) {
        Kind.NO_SERVER -> "server"
        Kind.LOCKED, Kind.STOPPED -> "pairing"
        Kind.SAVE_FOLDER -> "browse|" + card.emulator + if (card.states) "/states" else ""
        Kind.GAMES_FOLDER -> FolderBrowser.gamesRoute()
        else -> null
    }

    /** The pages that settle what a card asks for, or stand apart from the app's own: no card comes up over them. */
    private val WITHOUT = setOf("pairing", "server", "library", "mascots")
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
        Kind.STOPPED -> "I stop when you close me."
        else -> null
    }

    /** Disko's mood on the app's pages: how things stand, the same as the cards' marks and the bottom card (PR-DISKO-3). */
    fun mood(card: Card?, syncing: Boolean, carrying: Boolean): Mood = when {
        carrying || card?.kind == Kind.MOVING -> Mood.CARRY
        syncing -> Mood.WORKING
        card?.kind == Kind.SYNCED -> Mood.DONE
        card?.sign?.tone == SignTone.NEEDS -> Mood.ALERT
        card?.kind == Kind.SERVER_AWAY || card?.kind == Kind.PAUSED -> Mood.ASLEEP
        else -> Mood.HAPPY
    }
}

/** A save's time on its tile: the time of day today, and the day with it before. Empty when it is not known. */
internal fun tileTime(at: Long?, now: Long = System.currentTimeMillis(), zone: java.time.ZoneId = java.time.ZoneId.systemDefault(), locale: java.util.Locale = java.util.Locale.getDefault()): String =
    if (at == null || at <= 0) "" else savedLong(at, now, zone, locale).removePrefix("Today, ")

/** The two saves of a conflict: this device's, then the other's, by what its record says of that one. [sender] is the device the server names, when it could be asked. */
internal fun conflictTiles(conflict: io.github.anakin06labs.pixelrelay.core.Conflict?, hereAt: Long?, hereBytes: Long?, sender: String?, sentAtMillis: Long?, now: Long = System.currentTimeMillis(), zone: java.time.ZoneId = java.time.ZoneId.systemDefault(), locale: java.util.Locale = java.util.Locale.getDefault()): List<BottomCards.SaveTile> = listOf(
    BottomCards.SaveTile(tileTime(hereAt, now, zone, locale), THIS_DEVICE, hereBytes?.let(::size).orEmpty(), Choice.MINE),
    BottomCards.SaveTile(tileTime(sentAtMillis ?: conflict?.sentAt, now, zone, locale), sender ?: SettingsParts.SERVER, conflict?.sizeThere?.let(::size).orEmpty(), Choice.THEIRS),
)

/** The two saves a waiting choice is between (PR-SAFE-2, PR-SAFE-3). Asks the server who sent the other one: never called on the screen's thread. */
internal fun Engine.saveTiles(status: GameStatus): List<BottomCards.SaveTile> {
    val card = Engine.onCard(status.platform)
    val file = if (card) null else runCatching { fileOf(status) }.getOrNull()
    // A save on a memory card has no file of its own: the copy kept of it says when it was made. Its size is the card's, the same for each, and is left out.
    val onCard = if (!card) null else runCatching { ledger.look(status.key)?.let { record -> val hash = record.conflict?.localHash ?: record.held?.hash; record.versions.firstOrNull { it.hash == hash } } }.getOrNull()
    val hereAt = file?.lastModified()?.takeIf { it > 0 } ?: onCard?.seenAtMillis
    val hereBytes = file?.length()?.takeIf { it > 0 }
    if (status.state == GameState.CONFLICT) {
        val sent = runCatching { senderOf(status) }.getOrNull()
        return conflictTiles(runCatching { ledger.look(status.key)?.conflict }.getOrNull(), hereAt, hereBytes, sent?.takeIf { !it.own }?.device, sent?.let { serverTime(it.storedAt) }?.takeIf { it > 0 })
    }
    // Held: the save here now, and the one last synced. Both may be of one day: each has its time.
    val good = runCatching { ledger.look(status.key)?.let { record -> record.versions.toList().firstOrNull { it.hash == record.uploadedHash } } }.getOrNull()
    return listOf(
        BottomCards.SaveTile(tileTime(hereAt), THIS_DEVICE, hereBytes?.let(::size).orEmpty(), Choice.SEND),
        BottomCards.SaveTile(tileTime(good?.seenAtMillis), "Last synced", good?.sizeBytes?.takeIf { !card }?.let(::size).orEmpty(), Choice.PUT_BACK),
    )
}

/** What speaks against a save that is held (PR-SAFE-3): what its record says, whatever its file is doing now. */
internal fun Engine.doubtOf(status: GameStatus): io.github.anakin06labs.pixelrelay.core.Doubt? = runCatching { ledger.look(status.key)?.held?.doubt }.getOrNull()

/** What the last check left that takes a look at folders or the server to know: read off the screen's thread. */
internal fun Engine.cardFacts(context: android.content.Context, kept: Map<String, List<BottomCards.SaveTile>> = emptyMap()): BottomCards.Facts {
    val installed = installedHere()
    val snapshot = snapshot.value
    val locked = installed.filter { needsUnlock(it.emulator.id) }
    // The one reason, the same as on the row of its settings (PR-FIND-7): found in several folders, out of reach, or no new save.
    val stopped = installed.filter { found -> locked.none { it.packageName == found.packageName } }.mapNotNull { found ->
        needOf(found.emulator.id)?.takeIf { it.need != EmulatorSettings.Need.LOCKED }?.let { BottomCards.Emulator(found.emulator.id, found.label, it.card, it.states, it.need == EmulatorSettings.Need.UNREACHABLE, it.need.waits, it.need.then) }
    }
    fun ownerOf(status: GameStatus) = library.saveOwner(Entry(status.platform.orEmpty(), status.title, null, status))
    val away = snapshot.standing.away
    return BottomCards.Facts(
        decisions = snapshot.needUser.filterNot(::decided).map { BottomCards.Decision(it, kept[tilesKey(it)] ?: saveTiles(it), ownerOf(it), doubtOf(it), saveFileOf(it)) },
        // The save that waits is asked for once, and not while the server is out of reach.
        newer = snapshot.statuses.filter { it.state == GameState.WAITING_FOR_EMULATOR }.map { BottomCards.Newer(it, (kept[tilesKey(it)] ?: if (away) emptyList() else listOfNotNull(newerTile(it))).firstOrNull(), ownerOf(it), canRestart(), saveFileOf(it)) },
        failedSyncs = snapshot.statuses.filter { standOf(it)?.because == io.github.anakin06labs.pixelrelay.core.Because.FAILED }.map { BottomCards.Failed(it, ownerOf(it), saveFileOf(it)) },
        off = installed.filter { skipped(it.emulator.id) && Emulators.synced(it.emulator.id) }.map { BottomCards.Emulator(it.emulator.id, it.label) },
        server = store.paired && !refused,
        locked = locked.map { BottomCards.Emulator(it.emulator.id, it.label) },
        choose = stopped.filter { !it.waits }, held = stopped.filter { it.waits },
        gamesFolder = library.romsRoots.isNotEmpty(),
        background = backgroundAllowed(context),
        stops = runCatching { StayRunning.stopsWhenClosed(context) }.getOrDefault(false),
        emulators = (installed.map { it.emulator.id } + store.chosenIds()).distinct().count { Emulators.synced(it) && !gone(it) },
        files = saveFiles(),
        // While everything is paused by the player, nothing goes on by itself.
        standing = if (store.pausedAll) LookEnd.FINE else snapshot.standing,
    )
}

/** The newer save the server has, as a tile: its time, the device it came from, its size. Null when the server cannot be asked. */
internal fun Engine.newerTile(status: GameStatus): BottomCards.SaveTile? = runCatching { senderOf(status) }.getOrNull()?.let { sent ->
    BottomCards.SaveTile(tileTime(serverTime(sent.storedAt).takeIf { it > 0 }), sent.device ?: SettingsParts.SERVER, size(sent.sizeBytes), Choice.THEIRS)
}

/** The download that is running and the ones that failed, as the cards have them (PR-GAME-4). Read from what is known: nothing is asked. */
internal fun downloadFacts(library: LibraryState): Pair<BottomCards.Download?, List<BottomCards.GameFile>> {
    val games = library.games.associateBy { it.key }
    fun file(move: Transfer) = BottomCards.GameFile(move.key, move.title, games[move.key]?.system.orEmpty(), move.totalBytes, why = move.why.orEmpty(), noRoom = move.error == NO_ROOM)
    val now = library.current?.let { BottomCards.Download(file(it), library.place, library.batch.size.coerceAtLeast(library.place), it.percent / 100f) }
    return now to library.failed.map(::file)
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
        val had = value.decisions.associate { tilesKey(it.status) to it.tiles } + value.newer.filter { it.tile != null }.associate { tilesKey(it.status) to listOf(it.tile!!) }
        value = withContext(Dispatchers.IO) { runCatching { engine.cardFacts(context, had) }.getOrDefault(value) }.also { keptFacts = it }
    }
    // What is moving is read as it changes: the save, and the download with how far it is.
    val (download, failed) = remember(library.transfers, library.games) { downloadFacts(library) }
    return slow.copy(moving = moving, download = download, failedDownloads = failed, paused = engine.store.pausedAll)
}

/** How tall the bottom card is, unless what it says goes on in a further line: it grows for that. */
val BottomCardHeight = 62.dp

/** How much taller the card on show is than that: the page keeps as much more room at its foot. */
internal object CardRoom { var more by mutableStateOf(0.dp) }
/** The room below the card, and what a list keeps at its foot for both, so its last row can be brought clear of it. */
private val CardBelow = 14.dp
val BottomCardFoot = BottomCardHeight + CardBelow
/** The room at the foot of the page that the card on show takes: a list keeps as much, so its last row can be brought clear of it. */
val LocalFoot = androidx.compose.runtime.compositionLocalOf { 0.dp }

/** The room at each side of it. */
private val CardAside = 30.dp

/** So much of the room beside the picture what is said can take at the most: the name keeps the rest. */
private const val LARGEST_SHARE = 2.2f

private val SlotWidth = 138.dp
private val SlotHeight = 42.dp
private val ButtonHeight = 36.dp

/** The game a card is about, among the games and saves the app knows. */
private fun Engine.entryOf(card: BottomCards.Card): Entry? {
    val entries = library.entries(library.flow.value.games, snapshot.value.statuses)
    return card.game?.let { key -> entries.firstOrNull { it.game?.key == key } }
        ?: card.status?.let { status -> entries.firstOrNull { it.status?.key == status.key && it.status.source == status.source } }
        ?: card.romId?.let { id -> entries.firstOrNull { it.game?.rom?.id == id } }
}

/** The picture on the left of a card: the game's cover, the emulator's logo, or a plain sign. */
@Composable
private fun CardPicture(engine: Engine, card: BottomCards.Card) {
    val context = LocalContext.current
    val entry by produceState<Entry?>(null, card.picture, card.status?.key, card.romId, card.game) { value = if (card.picture == BottomCards.Picture.GAME) withContext(Dispatchers.IO) { runCatching { engine.entryOf(card) }.getOrNull() } else null }
    val picture by produceState<ImageBitmap?>(null, card.picture, card.emulator) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                when (card.picture) {
                    BottomCards.Picture.EMULATOR -> Emulators.installed(context).firstOrNull { it.emulator.id == card.emulator }?.icon
                    else -> null
                }
            }.getOrNull()
        }
    }
    Box(Modifier.size(width = 34.dp, height = 45.dp), contentAlignment = Alignment.Center) {
        val shown = picture
        if (card.picture == BottomCards.Picture.GAME) entry?.let { GamePicture(rememberPicture(engine, it, it.system), 34.dp, 45.dp) }
        else if (shown != null) EmulatorIcon(shown, 34.dp)
        // The app itself, as its icon is.
        else if (card.picture == BottomCards.Picture.APP) Box(Modifier.size(34.dp).pixelPanel(Px.PanelLow, shadow = false, corner = Look.Button), contentAlignment = Alignment.Center) { PixelLogo(24.dp) }
        else PixelIcon(
            when (card.picture) { BottomCards.Picture.GAME -> PxIcon.Cart; BottomCards.Picture.EMULATOR, BottomCards.Picture.EMULATORS -> PxIcon.Pad; BottomCards.Picture.DEVICE -> PxIcon.Handheld; BottomCards.Picture.SERVER -> PxIcon.Server; BottomCards.Picture.GAMES -> PxIcon.Folder; BottomCards.Picture.DOWNLOAD -> PxIcon.Download },
            22.5.dp, Px.Dim,
        )
    }
}

/**
 * The bottom card, drawn (PR-SCREEN-5): one size, a little narrower than the page, three places that never move. Left: the picture,
 * the name, the file's name, and the mark. Middle: two short lines, or one line and a bar. Right: two places of a fixed
 * size, empty unless there is something to press. Its button carries X, and is pressed by X or a tap, never by the
 * highlight; the two saves of a choice are what the highlight goes to.
 */
@Composable
fun BottomCardView(engine: Engine, card: BottomCards.Card, saves: FocusRequester, modifier: Modifier = Modifier, press: () -> Unit, other: () -> Unit = {}, pick: (Choice) -> Unit) {
    val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 700
    // With a save beside it on a narrow screen, one that is shown or two to pick from, what is said stands under the name.
    // With nothing at the right the name has that room as well: what is said beside it then is short (PR-SCREEN-5).
    val bare = card.button == null && card.other == null && card.shown == null && card.saves.isEmpty()
    val stacked = narrow && (card.saves.isNotEmpty() || card.shown != null)
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { CardRoom.more = 0.dp } }
    Row(
        modifier.fillMaxWidth().heightIn(min = BottomCardHeight).onSizeChanged { CardRoom.more = (with(density) { it.height.toDp() } - BottomCardHeight).coerceAtLeast(0.dp) }.shadow(8.dp, RoundedCornerShape(Look.Card)).pixelPanel(Px.Card, shadow = false, corner = Look.Card)
            .semantics(mergeDescendants = true) { contentDescription = listOf(card.name, card.file, card.first, card.second).filter { it.isNotEmpty() }.joinToString(". ") }
            .padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(if (stacked) 8.dp else 12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        CardPicture(engine, card)
        // What is said is never cut: it first takes room from the name, and then goes on in a further line (UX-ALL-43).
        if (stacked) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            OneLine(card.name, false, size = Look.Name)
            CardFile(card, Look.Small)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) { SignMark(card.sign, 14.dp, spoken = null); Words(card.first, 12.sp, bold = true) }
            if (card.second.isNotEmpty()) Words(card.second, Look.Small, color = Px.Dim)
        } else androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f)) {
            val usual = if (bare) 0.75f else if (narrow && card.other != null) 1.75f else if (narrow) 1.35f else 1.05f
            val measure = androidx.compose.ui.text.rememberTextMeasurer(); val room = constraints.maxWidth
            val share = remember(card.first, card.second, usual, room) {
                fun wide(words: String, size: androidx.compose.ui.unit.TextUnit, bold: Boolean) = if (words.isEmpty()) 0 else measure.measure(words, androidx.compose.ui.text.TextStyle(fontFamily = AppFont, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontSize = size), softWrap = false, maxLines = 1).size.width
                // The mark and the two gaps stand beside the words.
                val needs = maxOf(wide(card.first, Look.Line, true), wide(card.second, 12.sp, false)) + with(density) { (18 + 8 + 12 + 2).dp.toPx() }
                val left = room - needs
                if (needs <= room * usual / (1 + usual) || left <= 0) usual else (needs / left).coerceAtMost(LARGEST_SHARE)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                OneLine(card.name, false, size = Look.Name)
                CardFile(card, 12.sp)
            }
            // Its mark, and what is said of it.
            Row(Modifier.weight(share), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SignMark(card.sign, 18.dp, spoken = null)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Words(card.first, Look.Line, bold = true)
                    if (card.bar && card.fraction != null) PixelBar(card.fraction, Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 5.dp))
                    else if (card.bar) WorkingBar(Modifier.fillMaxWidth().padding(vertical = 3.dp))
                    else if (card.second.isNotEmpty()) Words(card.second, 12.sp, color = Px.Dim)
                }
            }
            }
        }
        // What there is to press, at the right: one button, a button with a plain one beside it, or the two saves of a choice.
        val left = card.saves.getOrNull(0); val right = card.saves.getOrNull(1)
        if (left != null) SaveSlot(left, Modifier.focusRequester(saves)) { pick(left.choice) }
        // A save that is only shown: the newer one that waits. Nothing is pressed on it.
        else if (card.shown != null) SaveSlot(card.shown, Modifier, SlotWidth + 16.dp, null)
        else if (card.other != null) OtherButton(card.other, other)
        if (right != null) SaveSlot(right, Modifier) { pick(right.choice) }
        else if (card.button != null) CardButton(card.button, press)
    }
}

/** What of a file's name always stays in sight, wherever it stands on one line: the last letters of the name itself, and its ending. */
internal fun fileEnd(file: String): String = file.takeLast(5 + file.substringAfterLast('.', "").let { if (it.isEmpty()) 0 else it.length + 1 }.coerceAtMost(8))

/** What stands under the name. The name of a save's file has one line, so that a long one makes no card higher: its middle gives way, as at Disko, and its end stays in sight. */
@Composable
private fun CardFile(card: BottomCards.Card, size: androidx.compose.ui.unit.TextUnit) {
    if (card.file.isEmpty()) return
    if (card.namesFile) OneLine(card.file, false, size = size, color = Px.Dim, bold = false, keeps = fileEnd(card.file))
    else Words(card.file, size, color = Px.Dim)
}

/** One of the two saves to pick from: "Save" and its time, the device it came from and its size. Pressing it keeps that save. */
@Composable
private fun SaveSlot(tile: BottomCards.SaveTile, modifier: Modifier, width: androidx.compose.ui.unit.Dp = SlotWidth, pick: (() -> Unit)?) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column(
        modifier.size(width, SlotHeight).highlight(focused, ChipCorner).pixelPanel(Px.Card, border = Px.Border, shadow = false, corner = ChipCorner)
            .semantics(mergeDescendants = true) { contentDescription = listOf(tile.time, tile.from, tile.size).filter { it.isNotEmpty() }.joinToString(", ") }
            .then(if (pick == null) Modifier else Modifier.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = pick)).padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        OneLine(SaveWords.first(false, DiskoBubbles.day(tile.time)).let { it.bold + it.text }, focused, size = 12.sp)
        OneLine(SaveWords.second(tile.from, tile.size), focused, size = Look.Small, color = Px.Dim, bold = false, keeps = SaveWords.end(tile.size))
    }
}

/** The card's one button: its word, and the letter X that presses it from anywhere on the page (PR-SCREEN-7). */
@Composable
private fun CardButton(word: String, press: () -> Unit) {
    Row(
        Modifier.height(ButtonHeight).pixelPanel(Px.Accent, border = androidx.compose.ui.graphics.Color.Transparent, shadow = false, corner = 10.dp)
            .semantics { contentDescription = word }
            // Pressed by X or by a tap. The highlight stays where it is.
            .focusProperties { canFocus = false }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = press).padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        KeyCap(PadKey.X, onAccent = true)
        Text(word, color = Px.OnAccent, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
    }
}

/** The plain button beside the card's own: the highlight goes to it, and A presses it. */
@Composable
private fun OtherButton(word: String, press: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        Modifier.height(ButtonHeight).focusRequester(FolderCards.other).highlight(focused, 10.dp).pixelPanel(Px.Card, border = Px.Border, shadow = false, corner = 10.dp)
            .semantics { contentDescription = word }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = press).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(word, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1) }
}

/**
 * The card at the foot of the page (PR-SCREEN-5): it comes up when there is something to show and goes when there is
 * not. It floats over the content, takes no row, and moves nothing.
 */
@Composable
fun BottomCardHost(engine: Engine, card: BottomCards.Card?, saves: FocusRequester, modifier: Modifier = Modifier, press: () -> Unit, other: () -> Unit = {}, pick: (Choice) -> Unit) {
    // While it goes, it still shows what it showed.
    var last by remember { mutableStateOf(card) }
    if (card != null) last = card
    // It ends before the letters at the right edge begin, so they never move for it.
    AnimatedVisibility(card != null, modifier.padding(start = CardAside, end = CardAside, bottom = CardBelow), enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
        last?.let { BottomCardView(engine, it, saves, press = press, other = other, pick = pick) }
    }
}

/**
 * The folder browser as setup opens it, for a games folder (PR-SETUP-1.4). Setup has no frame, so the browser is given
 * here what the frame gives it elsewhere: the folder's card at the foot, with "Select", and X for the card.
 */
@Composable
internal fun SetupBrowser(engine: Engine, which: String, pick: (String) -> Unit, back: () -> Unit) {
    val stood = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val place = remember { Place(stood) }
    val saves = remember { FocusRequester() }
    val card = FolderCards.card
    OnPad(PadKey.X, enabled = card?.pressable == true) { FolderCards.select?.invoke() }
    androidx.compose.runtime.CompositionLocalProvider(LocalPlace provides place, LocalFramed provides true, LocalFoot provides (if (card != null) BottomCardFoot + CardRoom.more else 0.dp)) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
            BrowsePage(engine, which, "Games folder", pick, back)
            BottomCardHost(engine, card, saves, Modifier.align(androidx.compose.ui.Alignment.BottomCenter), press = { FolderCards.select?.invoke() }, other = { FolderCards.remove?.invoke() }) { }
        }
    }
}
