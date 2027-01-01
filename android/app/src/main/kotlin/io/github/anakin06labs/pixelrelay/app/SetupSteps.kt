package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.Systems

/*
 * What setup's pages say and do (PR-SETUP-1, PR-SETUP-2), apart from how they are drawn: the six steps, and for each
 * one its rows, its strip, Disko's line, its main button and where the highlight stands. Setup.kt and Unlock.kt only
 * draw what is worked out here.
 */

/**
 * The one strip of a setup page (PR-SCREEN-2.5): where things stand, a count where there is one, the bar while work
 * goes on, a mark when it has ended, and at most one button.
 */
data class Strip(val text: String, val count: String = "", val bar: Boolean = false, val sign: Sign? = null, val button: String? = null, /** What belongs to it, on a line of its own. */ val line: String = "")

/** One numbered step on a page of the helper: what to do, and the one thing that has to be known for it. */
data class HelperStep(val title: String, val line: String = "")

/** A button at the foot of a setup page: what it is named for, whether it can be pressed, and whether it is what comes next, which has the accent. */
data class Main(val text: String, val lit: Boolean, val next: Boolean = true)

/** The six steps of setup, in their order, and what the counter says (PR-SETUP-1). */
object SetupSteps {
    const val WELCOME = 0
    const val ACCESS = 1
    const val SERVER = 2
    const val LIBRARY = 3
    const val LOOK = 4
    const val SAVES = 5
    const val COUNT = 6
    /** The first part of the fourth step: which folder the games are in (PR-SETUP-1.4). Its page has the counter of [LIBRARY]. */
    const val FOLDER = 6
    private val ORDER = listOf(WELCOME, ACCESS, SERVER, FOLDER, LIBRARY, LOOK, SAVES)
    val NAMES = listOf("Welcome", "Access", "Server", "Set up game library", "Appearance", "Your saves")

    /**
     * Whether the highlight goes to Back (PR-SCREEN-7.1): when nothing on the page has it ([held]) and Back can be pressed, as
     * while a page searches, reads or waits. Never on a page with a [field] the keyboard types into.
     */
    fun fallsToBack(held: Boolean, back: Boolean, lit: Boolean, field: Boolean): Boolean = !held && back && lit && !field

    /** The counter: the step as "N of 6". */
    fun counter(step: Int): String = "${step + 1} of $COUNT"

    enum class Dot { PASSED, IN_HAND, TO_COME }

    /** The six dots beside the counter: the steps passed, the step in hand, the steps to come. */
    fun dots(step: Int): List<Dot> = (0 until COUNT).map { if (it < step) Dot.PASSED else if (it == step) Dot.IN_HAND else Dot.TO_COME }

    fun after(step: Int): Int = ORDER.getOrElse(ORDER.indexOf(step) + 1) { SAVES }
    fun before(step: Int): Int = ORDER.getOrElse(ORDER.indexOf(step) - 1) { WELCOME }

    /**
     * The step setup opens at. It begins at Welcome: the first time, and opened again from Settings. An app that was
     * set up and has lost what it cannot work without opens at the step that gives it back.
     */
    fun opensAt(wasDone: Boolean, files: Boolean, background: Boolean, paired: Boolean): Int = when {
        !wasDone -> WELCOME
        !files || !background -> ACCESS
        !paired -> SERVER
        else -> WELCOME
    }

    /**
     * Whether B on Welcome leads back to Settings: setup was opened from there on a device that is set up. Not while the app cannot work
     * without it: Android took "Files" away, or another server was connected in it and waits for its "Sync".
     */
    fun again(opened: Boolean, done: Boolean, files: Boolean): Boolean = opened && done && files

    /** The words on the main buttons of setup: none is more than two words. */
    val BUTTONS = listOf("Start", "Next", "Skip", "Connect", "Continue", "Done", "Download", "Use helper", "Retry", "Sync", "Syncing")
}

/** Welcome (PR-SETUP-1): one state, one button. */
object WelcomeStep {
    const val NAME = "PIXELRELAY"
    const val LINE = "Your save follows you."
    const val DISKO = "I'm Disko."
    val LABELS = listOf("1" to "YOU SAVE", "2" to "IT'S KEPT SAFE", "3" to "READY WHEN YOU ARE")
    val MAIN = Main("Start", true)
}

/** Access (PR-SETUP-1.8): what Android has to allow, in two groups, and Disko's line for each row before and after. */
object AccessStep {
    const val HEADING = "ACCESS"
    const val ALLOW = "Allow"

    class Row(val name: String, val line: String, val needed: Boolean, val icon: PxIcon, val before: Pair<Mood, String>, val after: Pair<Mood, String>)

    val rows = listOf(
        Row("Files", "Read saves and games", true, PxIcon.Folder, Mood.ALERT to "It's locked. I can't see your saves.", Mood.DONE to "Open. I can see your saves."),
        Row("Background", "Sync while you play", true, PxIcon.Battery, Mood.ASLEEP to "I fall asleep when your game starts.", Mood.CARRY to "I'll stay up."),
        Row("Notifications", "When a save needs you", false, PxIcon.Bell, Mood.ALERT to "I wave, and nobody sees.", Mood.HAPPY to "I'll send you a note."),
        Row("Over other apps", "Disko, while an emulator is open", false, PxIcon.Chat, Mood.ASLEEP to "I'm stuck behind your game.", Mood.HAPPY to "I'll peek over the edge."),
        Row("Usage access", "Sync as soon as you close a game", false, PxIcon.Pulse, Mood.ALERT to "You stop, and I can't tell.", Mood.CARRY to "You stop, and I'm off."),
    )

    /** The name of each of the two groups. */
    fun label(needed: Boolean): String = if (needed) "Required" else "Recommended"

    /** A row that Android has not allowed yet has the button; one that is allowed has its tick and nothing to press. */
    fun button(given: Boolean): String? = if (given) null else ALLOW

    /** "Next" lights up when both rows under "Required" are ticked. */
    fun main(given: List<Boolean>): Main = Main("Next", rows.indices.all { !rows[it].needed || given[it] })

    /** Where the highlight is when the page opens: the first row still open, from the top. Null: on "Next". */
    fun first(given: List<Boolean>): Int? = given.indexOfFirst { !it }.takeIf { it >= 0 }

    /** Where the highlight goes when row [ticked] ticks itself: the next row still open. Null: on "Next". */
    fun afterTick(given: List<Boolean>, ticked: Int): Int? = (ticked + 1 until given.size).firstOrNull { !given[it] } ?: first(given)

    /** Disko's line belongs to the row that is highlighted: one wording before it is allowed and one after. */
    fun says(row: Int, given: Boolean): Pair<Mood, String> = if (given) rows[row].after else rows[row].before
}

/** Server (PR-SETUP-1.2, PR-SETUP-1.7): the first page, typing an address, the code, connected. */
object ServerStep {
    const val HEADING = "ROMM SERVER"
    /** Opened from Settings, by itself. */
    const val ALONE = "SERVER"
    const val ANOTHER = "Use another"
    const val LINE = "Where your saves and games are kept"
    const val HAVE = "I HAVE A SERVER"
    const val HAVE_LINE = "Enter the server address"
    const val HAVE_BUTTON = "Type"
    const val NEED = "I NEED A SERVER"
    const val NEED_LINE = "On your Windows PC"
    const val NEED_BUTTON = "Set up"
    const val FOUND = "Found on your network"
    const val CONNECT = "Connect"
    const val NO_ACCOUNT = "Make your account on the PC"
    const val FIELD = "Server address"
    const val NOT_FOUND = "Server not found"
    const val SERVER = "Server"
    const val APPROVE = "Approve this code"
    const val OPEN = "Open here"
    const val CODE_REFUSED = "Code refused"
    const val CODE_EXPIRED = "Code expired"
    const val AGAIN = "Try again"
    const val CONNECTED = "Connected"
    const val WIFI_OFF = "Turn Wi-Fi on"

    /** The pages of the step. */
    enum class Page { FIRST, TYPING, CODE, CONNECTED, HELPER }

    /** The page that is shown. A connected server is shown at once, and is not changed from this step. */
    fun page(paired: Boolean, code: Boolean, lapsed: Boolean, typing: Boolean, helper: Boolean): Page = when {
        paired -> Page.CONNECTED
        code || lapsed -> Page.CODE
        helper -> Page.HELPER
        typing -> Page.TYPING
        else -> Page.FIRST
    }

    /** An address as a row shows it: without what stands before the host. */
    fun address(url: String): String = url.trim().trimEnd('/').substringAfter("://")

    /** What a found server's row says under its name: its address and its version. */
    fun line(server: FoundServer): String = address(server.url) + " · RomM\u00a0" + server.version

    /** A found server's button. One that has no account yet has none. */
    fun button(server: FoundServer): String? = if (server.fresh) null else CONNECT

    private fun parts(version: String): List<Int> = version.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }

    /** Each server found has a row of its own, the newest first. */
    fun ordered(found: List<FoundServer>): List<FoundServer> = found.sortedWith { a, b ->
        val x = parts(a.version); val y = parts(b.version)
        (0 until maxOf(x.size, y.size)).map { (y.getOrElse(it) { 0 }).compareTo(x.getOrElse(it) { 0 }) }.firstOrNull { it != 0 } ?: a.url.compareTo(b.url)
    }

    /** The strip under the two cards: the search, which goes on for as long as nothing is found, and then how many there are. */
    fun strip(searching: Boolean, found: Int, /** The handheld is on no network. */ offline: Boolean = false): Strip = when {
        offline && found == 0 -> Strip(WIFI_OFF)
        searching || found == 0 -> Strip("Searching the network", bar = true)
        found == 1 -> Strip("Found 1 server")
        else -> Strip("Found $found servers")
    }

    /** Where the highlight starts on the first page: the first server that can be connected (its place among [servers]), or null for "I HAVE A SERVER". */
    fun highlight(servers: List<FoundServer>): Int? = servers.indexOfFirst { !it.fresh }.takeIf { it >= 0 }

    /** What stands under the field when nothing came of the typed address. */
    fun typed(connecting: Boolean, said: String?): String = if (connecting) "" else said.orEmpty()

    /** How a code ended without being approved, as its row says it. */
    fun ended(refused: Boolean): String = if (refused) CODE_REFUSED else CODE_EXPIRED

    fun main(page: Page, typed: String = "", busy: Boolean = false): Main = when (page) {
        Page.TYPING -> Main(CONNECT, typed.isNotBlank() && !busy)
        Page.CONNECTED -> Main("Next", true)
        // The step is left forward by "Next" alone, and setup does not go on without a server.
        else -> Main("Next", false)
    }

    fun disko(page: Page, found: Int = 0, lapsed: String? = null): Pair<Mood, String> = when (page) {
        Page.CONNECTED -> Mood.DONE to "Connected."
        Page.CODE -> when (lapsed) { null -> Mood.ALERT to "Approve this code."; CODE_REFUSED -> Mood.ALERT to "Refused. Try again?"; else -> Mood.ALERT to "Too late. Try again?" }
        Page.TYPING -> Mood.WORKING to "Where's your server?"
        else -> if (found > 0) Mood.HAPPY to "Found it." else Mood.WORKING to "Where's your server?"
    }
}

/**
 * "I need a server" (PR-SETUP-4): PixelRelay Helper is got on the PC, and sets the server up there. The page waits for the server to
 * appear on the network, and follows nothing else. Titles are names or states, lines are values or the next thing to do; only Disko talks.
 */
object HelperPage {
    const val LINE = "Setup on a Windows PC"
    val STEPS = listOf(
        HelperStep("Open PixelRelay Helper on your Windows PC", "Get it: " + ServerGuideWords.ADDRESS),
        HelperStep("Select Set up server", "The app finds the server by itself"),
    )

    /** What the network shows. A server whose first account is not made yet cannot be connected. */
    enum class Server { NONE, NO_ACCOUNT, THERE }

    fun server(found: List<FoundServer>): Server = if (found.any { !it.fresh }) Server.THERE else if (found.isNotEmpty()) Server.NO_ACCOUNT else Server.NONE

    /** How it stands, under the steps. */
    fun strip(server: Server, offline: Boolean = false): Strip = if (offline && server == Server.NONE) Strip(ServerStep.WIFI_OFF) else when (server) {
        Server.THERE -> Strip("Server found", sign = Sign.SYNCED)
        Server.NO_ACCOUNT -> Strip("Account required", bar = true, line = "Create in PixelRelay Helper on PC")
        Server.NONE -> Strip("Waiting for server", bar = true, line = "PC and handheld on the same network")
    }

    /** "Continue" goes on to connect the server: dim until there is one, and while it is being asked. */
    fun main(server: Server, asked: Boolean = false): Main = Main("Continue", server == Server.THERE && !asked)

    /** The server beside him gets its lights as it comes. */
    fun prop(server: Server): Prop = when (server) { Server.NONE -> Prop.SERVER_DARK; Server.NO_ACCOUNT -> Prop.SERVER_STARTING; Server.THERE -> Prop.SERVER_ON }

    fun disko(server: Server): Pair<Mood, String> = when (server) {
        Server.THERE -> Mood.DONE to "There it is!"
        Server.NO_ACCOUNT -> Mood.HAPPY to "Almost there."
        Server.NONE -> Mood.HAPPY to "Let's set one up."
    }
}

/** Set up game library (PR-SETUP-3): the games on this handheld against the server, by console. */
object LibraryStep {
    const val HEADING = "SET UP GAME LIBRARY"
    /** The two sides: what the server has for this handheld, and what this handheld has for the server. Each with the line under the heading that says so. */
    const val DOWN = "Download"
    const val UP = "Upload"
    const val DOWN_LINE = "Download games from your current server"
    const val UP_LINE = "Upload games to your current server"
    const val MISSING_SAYS = "These aren't on your server."
    const val NOT_SYNCED = "Saves of these games are not synced"
    /** On the row of a console of which a game that was asked for here did not arrive. */
    const val NOT_DOWNLOADED = "Not downloaded · Try again"
    const val NONE = "None"
    const val EMPTY_SERVER = "No games on your server yet"
    const val CREATE = "Create folder"
    const val CHOOSE = "Choose"
    const val CHANGE = "Change"
    const val RETRY = "Retry"
    const val DOWNLOAD = "Download"
    const val HELPER = "Use helper"
    const val SKIP = "Skip"
    const val NEXT = "Next"
    const val PREPARING = "Preparing game list"
    const val HELPER_SAYS = "Missing games? My helper copies them."
    const val EMPTY_SAYS = "Games on your PC? My helper copies them."

    /** What moves games with the helper: given when the app starts. */
    @Volatile var mover: GameMover? = null
    /** How often the helper's page was opened since the app started. */
    @Volatile var helped = 0

    enum class Phase { READING, COMPARING, NOT_REACHED, TILES, UNKNOWN }

    /**
     * Where the page stands. [asked]: the page itself has asked for the games to be read and compared, and that is not
     * over; [read]: how many games were read so far in that, or null while they are being read; [compared]: what is
     * known was compared with the server that is connected; [tried]: the page has asked once and it is over.
     */
    /** How often the server is asked while it is not reached. */
    const val ASKED_AGAIN_MILLIS = 5_000L
    /** How long after one look of the server through its folders the next is asked for, while the page is open. */
    const val LOOKS_AGAIN_MILLIS = 120_000L
    /** And after one it did not begin, since it was looking already or did not answer. */
    const val LOOKS_SOON_MILLIS = 15_000L

    fun phase(asked: Boolean, read: Int?, compared: Boolean, tried: Boolean, unknown: Boolean = false): Phase = when {
        asked -> if (read == null) Phase.READING else Phase.COMPARING
        // A folder whose console is not known is asked about before the tiles, in setup, and can be left as it is.
        unknown && (compared || tried) -> Phase.UNKNOWN
        compared -> Phase.TILES
        tried -> Phase.NOT_REACHED
        else -> Phase.READING
    }

    /** Whether the page has to read and compare as it opens: only what has changed since is looked at again (PR-SETUP-1.15). */
    fun looksAgain(compared: Boolean, folders: List<String>, comparedFolders: List<String>?): Boolean = !compared || (comparedFolders != null && comparedFolders != folders)

    fun games(n: Int): String = if (n == 1) "1 game" else "%,d games".format(n)

    /** The strip while the page reads, compares or cannot. The tiles have none. */
    fun strip(phase: Phase, here: Int, read: Int?): Strip? = when (phase) {
        Phase.READING -> Strip("Reading", count = read?.let(::games).orEmpty(), bar = true)
        Phase.COMPARING -> Strip(games(read ?: here) + " on this handheld", bar = true)
        Phase.NOT_REACHED -> Strip("Server not reached", button = RETRY)
        Phase.UNKNOWN -> Strip(games(here) + " found")
        Phase.TILES -> null
    }

    /** The strip while a folder's console is not known: how many games were found, and how many folders need their console. */
    fun found(games: Int, folders: Int): Strip = Strip(games(games) + " found · " + (if (folders == 1) "1 folder needs its console" else "$folders folders need their console"))

    /** The games folder's row while a folder is asked about: where it is, how many games, of how many consoles. */
    fun folderLine(path: String, games: Int, consoles: Int): String = place(path) + " · " + games(games) + ", " + (if (consoles == 1) "1 console" else "$consoles consoles")

    /** A folder whose console is not known, by its name under its games folder, as in "ROMs/misc". */
    fun unknownName(folder: String): String = folder.trimEnd('/').split('/').takeLast(2).joinToString("/")

    fun unknownLine(games: Int): String = games(games) + " · console not known"

    /** The consoles a folder can be said to be for: every system the app knows, by its name written out. */
    fun consoles(): List<Pair<String, String>> = Systems.ids.map { it to Systems.fullName(it) }.sortedBy { it.second.lowercase() }

    const val WHICH_CONSOLE = "Which console are these for?"

    /** A folder by its name. */
    fun folderName(path: String): String = path.trimEnd('/').substringAfterLast('/')

    /** Where a folder is: on a card that can be taken out, or on the device. */
    fun place(path: String): String = when {
        path.startsWith("/storage/emulated/0/") -> "Internal storage/" + path.removePrefix("/storage/emulated/0/")
        path.startsWith("/storage/") -> "SD card/" + path.removePrefix("/storage/").substringAfter('/', "")
        else -> path
    }

    /** The storage a games folder is on, without the folder. */
    fun storage(path: String): String = if (path.startsWith("/storage/") && !path.startsWith("/storage/emulated/")) "SD card" else "Internal storage"

    /** The two buttons across from Back: what comes next, and the plain one beside it. */
    data class Foot(val main: Main? = null, val second: Main? = null)

    /**
     * The step is skipped, or done with the helper or with "Download" (PR-SETUP-3.17). What comes next has the accent: "Download"
     * with consoles ticked on the first tab, dim while they do not fit, else "Use helper". Once games are on their way or were downloaded
     * from here ([begun]) there is nothing to skip: "Next" comes next, with "Use helper" plain beside it. With every game in place it
     * stands alone. Opened from Settings the page has neither "Skip" nor "Next": Back leaves it.
     */
    fun foot(phase: Phase, page: LibraryTiles.Page?, side: Int, begun: Boolean, helper: Boolean, inSetup: Boolean): Foot {
        // While it reads and compares there is nothing to do or to skip yet. A folder whose console is not known is left as it is with "Next", and the tiles follow.
        if (phase != Phase.TILES || page == null) return Foot(Main(NEXT, phase != Phase.READING && phase != Phase.COMPARING).takeIf { inSetup })
        val settled = begun || page.goingDown || page.move.moving || page.allHere
        val on = Main(if (settled) NEXT else SKIP, true, next = false).takeIf { inSetup }
        return when {
            side == 0 && page.ticked.isNotEmpty() -> Foot(Main(DOWNLOAD, page.fits), on)
            settled && inSetup -> Foot(Main(NEXT, true), Main(HELPER, helper, next = false).takeIf { !page.allHere })
            // Without a games folder "Create folder" comes first.
            else -> Foot(Main(HELPER, helper, next = page.folder), on)
        }
    }

    /** What the highlight starts on, and goes to when the page changes under it. */
    enum class At { CREATE, RETRY, MAIN, BACK, UNKNOWN }

    fun highlight(phase: Phase, page: LibraryTiles.Page?, side: Int = 0, inSetup: Boolean = true): At = when (phase) {
        Phase.NOT_REACHED -> if (inSetup) At.MAIN else At.RETRY
        Phase.READING, Phase.COMPARING -> At.BACK
        Phase.UNKNOWN -> At.UNKNOWN
        Phase.TILES -> if (page == null) At.BACK else if (!page.folder && side == 0) At.CREATE else At.MAIN
    }

    /** [onTile]: the highlight is on one of the consoles. */
    fun disko(phase: Phase, page: LibraryTiles.Page? = null, side: Int = 0, arrived: Int? = null, onTile: Boolean = false, inSetup: Boolean = true): Pair<Mood, String> = when (phase) {
        Phase.READING -> Mood.WORKING to "Reading your games."
        Phase.COMPARING -> Mood.WORKING to "Comparing with your server."
        Phase.NOT_REACHED -> Mood.ALERT to "I can't reach your server."
        Phase.UNKNOWN -> Mood.ALERT to WHICH_CONSOLE
        Phase.TILES -> when {
            page == null -> Mood.WORKING to "Reading your games."
            !page.folder -> Mood.ALERT to "Where should games go?"
            side == 1 && page.missing.isNotEmpty() -> Mood.HAPPY to MISSING_SAYS
            page.ticked.isNotEmpty() -> if (!page.fits) Mood.ALERT to "That won't fit." else Mood.HAPPY to if (page.ticked.size == 1) "Good pick." else "Good picks."
            arrived != null -> Mood.DONE to games(arrived) + " in. Nice."
            page.goingDown -> Mood.CARRY to "They come while we go on."
            page.allHere -> Mood.DONE to "All in place."
            page.tiles.isEmpty() -> Mood.HAPPY to EMPTY_SAYS
            page.open.isEmpty() -> Mood.HAPPY to "Your server needs these."
            !inSetup -> Mood.HAPPY to "Your server has more games."
            else -> Mood.HAPPY to if (onTile) "Pick what you want here." else HELPER_SAYS
        }
    }
}

/** The tiles of the page (drawings 4.5 to 4.18): each console the server has games for, and each that has games the server lacks. */
object LibraryTiles {
    enum class Kind {
        /** It has games this handheld lacks, and can be ticked. */
        OPEN,
        /** Every game of it is here. */
        HERE,
        /** Its games are being downloaded. */
        DOWNLOADING,
        /** The helper is bringing its games: they are stopped in the helper's window alone. */
        HELPER,
    }

    /** [games]: this handheld lacks for [Kind.OPEN], are here for [Kind.HERE], and come in all while they are on their way, [arrived] of them already. [share]: how much of them has arrived, for the bar. */
    data class Tile(
        val system: String, val name: String, val kind: Kind, val games: Int, val bytes: Long = 0, val arrived: Int = 0, val waiting: Boolean = false,
        val share: Float = if (games == 0) 0f else arrived.toFloat() / games,
    ) {
        val pressable: Boolean get() = kind == Kind.OPEN || kind == Kind.DOWNLOADING
        val line: String get() = when (kind) {
            Kind.OPEN -> LibraryStep.games(games) + " · " + MoveChoice.size(bytes)
            Kind.HERE -> LibraryStep.games(games)
            else -> if (waiting) "Waiting" else "%,d of %,d games".format(arrived, games)
        }
    }

    /** The games on their way down of one console, as the queue has them. */
    data class Going(val games: Int, val arrived: Int, val begun: Boolean, val left: Long, /** How much has arrived: a game that is whole counts as one, the one on its way by its bytes. */ val share: Float = if (games == 0) 0f else arrived.toFloat() / games)

    /** The bar moves in steps of this many to its whole length: the tiles are worked out anew for each, and bytes arrive many times a second. */
    private const val STEPS = 200
    private fun share(ones: List<Transfer?>): Float =
        (ones.sumOf { one -> if (one == null) 0.0 else if (one.done) 1.0 else if (one.totalBytes <= 0) 0.0 else (one.doneBytes.toDouble() / one.totalBytes).coerceIn(0.0, 1.0) } / ones.size * STEPS).toInt() / STEPS.toFloat()

    /** What is on its way, by console. [asked]: the games the queue keeps over a restart; [transfers]: those of the batch at work. */
    fun going(games: Map<String, LibraryGame>, transfers: List<Transfer>, asked: Set<String>): Map<String, Going> {
        val batch = transfers.filter { it.error == null || it.error == WAITING }.associateBy { it.key }
        return (batch.keys + asked).mapNotNull(games::get).groupBy { it.system }.mapValues { (_, all) ->
            val ones = all.map { it to batch[it.key] }
            Going(all.size, ones.count { it.second?.done == true }, ones.any { (_, one) -> one != null && (one.done || one.doneBytes > 0) }, ones.sumOf { (game, one) -> if (one?.done == true) 0L else (game.rom?.sizeBytes ?: 0L) - (one?.doneBytes ?: 0L) }, share(ones.map { it.second }))
        }.filterValues { it.arrived < it.games }
    }

    /** By console alone: whether an emulator here plays it makes no difference (PR-SETUP-3.19). */
    fun tiles(games: List<LibraryGame>, going: Map<String, Going>, move: MoveState): List<Tile> = games.filter { it.onServer }.groupBy { it.system }.map { (system, all) ->
        val name = Systems.fullName(system)
        val lacks = all.filter { GamePackage.offered(it, false) }
        val down = going[system]; val helped = move.takeIf { it.moving }?.expected?.get(system) ?: 0
        when {
            helped > 0 -> Tile(system, name, Kind.HELPER, helped, arrived = move.here[system] ?: 0, waiting = (move.here[system] ?: 0) == 0)
            down != null -> Tile(system, name, Kind.DOWNLOADING, down.games, arrived = down.arrived, waiting = !down.begun, share = down.share)
            lacks.isEmpty() -> Tile(system, name, Kind.HERE, all.count { it.here })
            else -> Tile(system, name, Kind.OPEN, lacks.size, lacks.sumOf { it.rom?.sizeBytes ?: 0L })
        }
    }.sortedBy { it.name.lowercase() }

    /** The consoles with games the server lacks: every such game counts, also one the helper cannot take. */
    fun missing(games: List<LibraryGame>): List<MoveChoice.Line> = MoveChoice.lines(games.filter { it.here && !it.onServer })

    /** Everything the page shows, worked out at once. [free]: the room now, null when it is not known; [left]: what is still to come of what is on its way. */
    data class Page(val tiles: List<Tile>, val missing: List<MoveChoice.Line>, val folder: Boolean, val picked: Set<String>, val free: Long?, val left: Long, val move: MoveState) {
        val open: List<Tile> get() = tiles.filter { it.kind == Kind.OPEN }
        /**
         * The rows, in two groups, each in the order of the names: the consoles with games still to get or on their way, and below them the complete ones.
         * One that was among the first since the page was opened ([seen]) stays in its place as it becomes complete: nothing moves under the hand (PR-SCREEN-5.7).
         */
        fun rows(seen: Set<String>): Pair<List<Tile>, List<Tile>> = tiles.partition { it.kind != Kind.HERE || it.system in seen }
        /** A console that came whole, or is on its way, is ticked no longer. */
        val ticked: Set<String> = if (!folder) emptySet() else open.map { it.system }.toSet().intersect(picked)
        val bytes: Long = open.filter { it.system in ticked }.sumOf { it.bytes }
        /** What is already on its way needs its room too. Unknown room is not called too little. */
        val fits: Boolean = free == null || bytes <= free - left
        val goingDown: Boolean get() = tiles.any { it.kind == Kind.DOWNLOADING || it.kind == Kind.HELPER }
        val allHere: Boolean get() = tiles.isNotEmpty() && missing.isEmpty() && tiles.all { it.kind == Kind.HERE }

        /** Neither the server nor this handheld has a game. */
        val nothing: Boolean get() = tiles.isEmpty() && missing.isEmpty()

        /** Where downloads go and the room there, or that it is too little for what is ticked. */
        fun room(storage: String): String = if (!fits) "Not enough storage" else if (free == null) storage else storage + " · " + roomShort(storage)
        /** The same without the storage's name: what is free, or with consoles ticked what they take of it, as in "12.9 of 149 GB". */
        fun roomShort(storage: String): String = when {
            free == null -> storage
            ticked.isEmpty() -> MoveChoice.size(free) + " free"
            else -> MoveChoice.size(free).let { all -> MoveChoice.size(bytes).removeSuffix(" " + all.substringAfterLast(' ')) + " of " + all }
        }
    }

    /** As many games as a list shows by name; the last line says how many more there are. */
    const val NAMED = 5
}

/** Games counted by console, and a size as every page and the helper's window say it. */
object MoveChoice {
    /** One console: its name, its number of games and their size. */
    data class Line(val system: String, val name: String, val games: Int, val bytes: Long)

    fun lines(games: List<LibraryGame>): List<Line> = games.groupBy { it.system }
        .map { (system, all) -> Line(system, Systems.fullName(system), all.size, all.sumOf { it.sizeBytes }) }
        .sortedBy { it.name.lowercase() }

    fun size(bytes: Long): String = when {
        bytes >= 100L shl 30 -> "${bytes shr 30} GB"
        bytes >= 10L shl 30 -> "%.1f GB".format(java.util.Locale.US, bytes / (1L shl 30).toDouble()).replace(".0 GB", " GB")
        bytes >= 1L shl 30 -> "%.1f GB".format(java.util.Locale.US, bytes / (1L shl 30).toDouble())
        bytes >= 1L shl 20 -> "${bytes shr 20} MB"
        bytes > 0 -> "${maxOf(1, bytes shr 10)} KB"
        else -> "0 MB"
    }
}

/** Appearance (PR-SETUP-1.10): the theme and the color. The step asks for nothing. */
object LookStep {
    const val HEADING = "APPEARANCE"
    const val LINE = "Both can be changed later in Settings"
    const val THEME = "Theme"
    const val COLOR = "Color"
    val THEMES = listOf("Dark", "Light")
    val MAIN = Main("Next", true)
    val DISKO = Mood.PLAY to "Pick my colors."
    /** The names of the eight colors, for a screen reader. */
    val COLORS = listOf("Orange", "Pink", "Yellow", "Green", "Blue", "Indigo", "Purple", "White")
}

/** Your saves (PR-SETUP-1.11 to 1.13, PR-SETUP-3.14): the emulators found, and whether their saves are synced. */
object SavesStep {
    const val HEADING = "YOUR SAVES"
    /** Under the heading: what "Sync" does. */
    const val LINE = "Uploads saves from this handheld and downloads newer ones from the server"
    const val UNLOCK = "Unlock"
    const val NOT_REACHED = "Server not reached"

    enum class Phase { OPEN, SYNCING, NOT_REACHED, ENDED }

    /** The page starts nothing by itself: it syncs from the press of "Sync" on, and is ended once that sync has been through. */
    fun phase(running: Boolean, notReached: Boolean, synced: Boolean): Phase = when {
        running -> Phase.SYNCING
        notReached -> Phase.NOT_REACHED
        synced -> Phase.ENDED
        else -> Phase.OPEN
    }

    /** One emulator's card: the same card as on Home, with no mark until it was checked, dimmed while it is not reached yet. */
    data class Card(val id: String, val name: String, val sign: Sign?, val dim: Boolean)

    /**
     * The cards. [cards] are Home's own, so Home shows nothing that this step did not (PR-SETUP-3.16). While the sync
     * runs, the emulator [inHand] shows the turning mark, those [done] have their mark, and the others wait, dimmed. Both are
     * told by the emulator and never by a name two of them may have. An emulator that is [lacking] games on the server, and has no
     * other save, has no mark: that it has no save yet would not be true.
     */
    fun cards(cards: List<HomePage.Card>, phase: Phase, inHand: String?, done: Set<String>, lacking: Set<String> = emptySet()): List<Card> = cards.map { card ->
        val id = Emulators.familyOf(card.id)
        when (phase) {
            Phase.OPEN -> Card(card.id, card.name, null, false)
            // Its mark is Home's: what the strip says of the server and what the cards say come from one place.
            Phase.ENDED, Phase.NOT_REACHED -> Card(card.id, card.name, card.sign.takeIf { it != Sign.WAITING || id !in lacking }, false)
            Phase.SYNCING -> if (id == inHand) Card(card.id, card.name, Sign.CHECKING, false) else if (id in done) Card(card.id, card.name, card.sign, false) else Card(card.id, card.name, null, true)
        }
    }

    fun emulators(n: Int): String = if (n == 0) "No emulators found" else if (n == 1) "1 emulator found" else "$n emulators found"
    fun saves(n: Int): String = if (n == 1) "1 save synced" else "%,d saves synced".format(n)
    fun locked(n: Int): String = if (n == 1) "1 emulator locked by Android" else "$n emulators locked by Android"
    fun waiting(n: Int): String = if (n == 1) "1 save not synced" else "%,d saves not synced".format(n)
    fun missing(n: Int, synced: Int): String = if (synced == 0) LibraryStep.games(n) + " · Missing on server" else saves(synced) + " · " + LibraryStep.games(n) + " missing on server"

    /**
     * The strip. [emulators]: how many were found; [synced]: the saves that are synced; [locked]: the emulators Android
     * locks; [needs]: the saves that need a decision, which is asked about on Home, right after; [passed]: the other saves that
     * are not synced, null when saves were passed over and it is not known how many; [missing]: the games here that the server lacks,
     * which the helper brings there. Unlock comes before them, and they come before what is settled on Home or goes by itself.
     */
    fun strip(phase: Phase, emulators: Int, inHand: String?, step: Int?, of: Int?, synced: Int, locked: Int, needs: Int, passed: Int? = 0, missing: Int = 0): Strip = when {
        emulators == 0 -> Strip(emulators(0))
        phase == Phase.OPEN -> Strip(emulators(emulators))
        phase == Phase.SYNCING -> if (inHand == null || step == null || of == null) Strip(emulators(emulators), bar = true) else Strip(inHand, count = "$step of $of", bar = true)
        phase == Phase.NOT_REACHED -> Strip(NOT_REACHED)
        locked > 0 -> Strip(saves(synced) + " · " + locked(locked), button = UNLOCK)
        missing > 0 -> Strip(missing(missing, synced), sign = Sign.AWAY, button = LibraryStep.HELPER)
        needs > 0 -> Strip(saves(synced) + " · " + waiting(needs + (passed ?: 0)), sign = Sign.NEEDS)
        // The app tries these again by itself: gray, and nothing is asked.
        passed == null -> Strip(saves(synced), sign = Sign.AWAY)
        passed > 0 -> Strip(saves(synced) + " · " + waiting(passed), sign = Sign.AWAY)
        else -> Strip(saves(synced), sign = Sign.SYNCED)
    }

    /** [synced]: the first sync went through before. A server that is away then holds nobody in setup. */
    fun main(phase: Phase, emulators: Int, synced: Boolean = false): Main = when {
        emulators == 0 || phase == Phase.NOT_REACHED && synced -> Main("Done", true)
        phase == Phase.OPEN || phase == Phase.NOT_REACHED -> Main("Sync", true)
        phase == Phase.SYNCING -> Main("Syncing", false)
        else -> Main("Done", true)
    }

    /** While the first sync runs, B does nothing and Back is dim. */
    fun backLit(phase: Phase): Boolean = phase != Phase.SYNCING

    fun disko(phase: Phase, emulators: Int, locked: Int, needs: Int, passed: Int? = 0, missing: Int = 0): Pair<Mood, String> = when {
        emulators == 0 -> Mood.ASLEEP to "No emulators here yet."
        phase == Phase.OPEN -> Mood.CARRY to "Ready when you are."
        phase == Phase.SYNCING -> Mood.WORKING to "Finding your saves."
        phase == Phase.NOT_REACHED -> Mood.ALERT to "I can't reach your server."
        locked > 0 -> Mood.ALERT to "Android locks some saves. Unlock them?"
        needs == 1 -> Mood.ALERT to "One save needs you. I'll show you on Home."
        needs > 1 -> Mood.ALERT to "$needs saves need you. I'll show you on Home."
        missing > 0 -> Mood.ALERT to "Your server needs these games."
        passed != 0 -> Mood.DONE to "Saves sync by themselves now."
        else -> Mood.DONE to "All set. Saves sync by themselves now."
    }
}

/** The Unlock page (PR-SETUP-2): four numbered rows, each ticked as Android reports it, and what Unlock is used for. */
object UnlockRows {
    const val HEADING = "UNLOCK"
    const val LINE = "Done once, for every emulator"
    const val USES = "Unlock is used for"
    val USED_FOR = listOf("Reading and writing the emulators' saves", "Seeing which emulator runs, and restarting it", "Keeping PixelRelay running once closed")
    val MAIN = Main("Done", true)

    data class Row(val number: Int, val name: String, val line: String, val button: String?, val ticked: Boolean, /** Its line says what went wrong. */ val wrong: Boolean = false)

    /**
     * The rows, each named for what to do. [unlocked]: Unlock is done, and every row is ticked. Until then the first three tick as
     * Android reports each. The fourth is the pairing, whole: it opens Android's page once the three before it are done, and keeps
     * its button until the code was taken, so that the page can always be opened again.
     * [said]: what came of the code that was typed, in the place of the row's words, until it is typed once more.
     */
    fun rows(unlocked: Boolean, developer: Boolean, wireless: Boolean, wifi: Boolean, notifications: Boolean, said: String? = null): List<Row> {
        fun row(number: Int, name: String, line: String, button: String?, done: Boolean) = (unlocked || done).let { ticked -> Row(number, name, if (ticked) "" else line, button.takeIf { !ticked }, ticked) }
        return listOf(
            row(1, "Enable Developer options", "Tap \"Build number\" 7 times", "Open", developer),
            row(2, "Allow notifications", "To type the pairing code", "Allow", notifications),
            row(3, "Enable Wireless debugging", if (wifi) "Needs Wi-Fi" else ServerStep.WIFI_OFF, "Open".takeIf { wifi }, wireless),
            row(4, PairingService.PAIR_STEP, said ?: PairingService.PAIR_LINE, "Open".takeIf { developer && notifications && wireless }, false).let { it.copy(wrong = said != null && !it.ticked) },
        )
    }

    fun done(rows: List<Row>): Boolean = rows.all { it.ticked }

    /** The highlight is on the step to do next: the first row still open that has a button. Null: on "Done", or on Back while a row waits. */
    fun highlight(rows: List<Row>): Int? = rows.firstOrNull { !it.ticked && it.button != null }?.number

    fun disko(rows: List<Row>): Pair<Mood, String> = if (done(rows)) Mood.DONE to "Unlocked." else Mood.ALERT to "It's locked. I can't see its saves."
}
