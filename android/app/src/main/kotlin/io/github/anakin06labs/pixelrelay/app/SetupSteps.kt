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
data class Strip(val text: String, val count: String = "", val bar: Boolean = false, val sign: Sign? = null, val button: String? = null)

/** The main button at the foot of a setup page: what it is named for, and whether it can be pressed. */
data class Main(val text: String, val lit: Boolean)

/** The six steps of setup, in their order, and what the counter says (PR-SETUP-1). */
object SetupSteps {
    const val WELCOME = 0
    const val ACCESS = 1
    const val SERVER = 2
    const val LIBRARY = 3
    const val LOOK = 4
    const val SAVES = 5
    const val COUNT = 6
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

    fun after(step: Int): Int = (step + 1).coerceAtMost(SAVES)
    fun before(step: Int): Int = (step - 1).coerceAtLeast(WELCOME)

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

    /** Setup was finished on this device before, and is opened again from Settings: B on Welcome leads back there. */
    fun again(finishedOnce: Boolean, done: Boolean, paired: Boolean, files: Boolean): Boolean = finishedOnce && !done && paired && files

    /** The words on the main buttons of setup: none is more than two words. */
    val BUTTONS = listOf("Start", "Next", "Connect", "Continue", "Done", "Move games", "Retry", "Sync", "Syncing")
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
    const val OPEN = "Open"
    const val CODE_REFUSED = "Code refused"
    const val CODE_EXPIRED = "Code expired"
    const val AGAIN = "Try again"
    const val CONNECTED = "Connected"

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
    fun line(server: FoundServer): String = address(server.url) + " · RomM " + server.version

    /** A found server's button. One that has no account yet has none. */
    fun button(server: FoundServer): String? = if (server.fresh) null else CONNECT

    private fun parts(version: String): List<Int> = version.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }

    /** Each server found has a row of its own, the newest first. */
    fun ordered(found: List<FoundServer>): List<FoundServer> = found.sortedWith { a, b ->
        val x = parts(a.version); val y = parts(b.version)
        (0 until maxOf(x.size, y.size)).map { (y.getOrElse(it) { 0 }).compareTo(x.getOrElse(it) { 0 }) }.firstOrNull { it != 0 } ?: a.url.compareTo(b.url)
    }

    /** The strip under the two cards: the search while it runs, and how many were found when it has ended. */
    fun strip(searching: Boolean, found: Int): Strip = when {
        searching -> Strip("Searching the network", bar = true)
        found == 0 -> Strip("No server found")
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
 * What fetches the PC helper onto this handheld (PR-SETUP-4.4): the newest one from the project's page, put where the PC
 * shows it under "Internal shared storage". The helper's page shows what it reports and starts it again on "Retry".
 */
interface HelperFetch {
    sealed interface State {
        data object Fetching : State
        data object NoInternet : State
        /** Any other reason, as the card says it: "No room on this handheld", "Download failed", "Helper not found". */
        data class Failed(val reason: String) : State
        data object Fetched : State
    }
    val state: kotlinx.coroutines.flow.StateFlow<State>
    /** Fetches the newest helper, or keeps the file in storage when it is the newest. */
    fun fetch()
}

/** "I need a server": the helper's page (PR-SETUP-4). It waits for the server to appear on the network, and follows nothing else. */
object HelperPage {
    const val LINE = "Set up on your own Windows PC"
    const val CARD = "PixelRelay Helper"
    const val FETCHING = "Downloading"
    const val NO_INTERNET = "No internet"
    const val PLACE = "Internal shared storage"
    const val RETRY = "Retry"
    /** What Disko says when the helper could not be fetched and the internet is not the reason. */
    const val NOT_FETCHED = "I couldn't fetch my helper."
    val STEPS = listOf(
        "Connect this handheld to your PC",
        "On the PC, open this handheld in File Explorer",
        "Copy PixelRelay-Helper from Internal shared storage to the desktop",
        "Run PixelRelay-Helper",
    )

    /** What fetches the helper: given when the app starts. Without one the card says where the installer is fetched on the PC. */
    @Volatile var fetch: HelperFetch? = null

    /** The helper's card: the line under its name, and what stands at its right end. */
    data class Card(val line: String, val bar: Boolean = false, val sign: Sign? = null, val button: String? = null, val address: String? = null)

    fun card(state: HelperFetch.State?): Card = when (state) {
        null -> Card(ServerGuideWords.GET, address = ServerGuideWords.ADDRESS)
        HelperFetch.State.Fetching -> Card(FETCHING, bar = true)
        HelperFetch.State.NoInternet -> Card(NO_INTERNET, button = RETRY)
        is HelperFetch.State.Failed -> Card(state.reason, button = RETRY)
        HelperFetch.State.Fetched -> Card(PLACE, sign = Sign.SYNCED)
    }

    /** The four numbered steps appear when the helper is in the handheld's storage: before that they would not be true. */
    fun steps(state: HelperFetch.State?): List<String> = if (state == HelperFetch.State.Fetched) STEPS else emptyList()

    /** The waiting strip: shown once there is something to wait for, and changed when the app sees the new server. */
    fun strip(state: HelperFetch.State?, found: Boolean): Strip? = when {
        state != null && state != HelperFetch.State.Fetched -> null
        found -> Strip("Server found", sign = Sign.SYNCED)
        else -> Strip("Waiting for your server", bar = true)
    }

    /** "Continue" is dim until the server is found. */
    fun main(found: Boolean): Main = Main("Continue", found)

    fun disko(state: HelperFetch.State?, found: Boolean): Pair<Mood, String> = when {
        found -> Mood.DONE to "There it is. You can unplug me."
        state == HelperFetch.State.Fetching -> Mood.WORKING to "One moment. Fetching my helper."
        state == HelperFetch.State.NoInternet -> Mood.ALERT to "I can't reach the internet."
        // Any other reason: the internet is not what is missing, so he does not say it is.
        state is HelperFetch.State.Failed -> Mood.ALERT to NOT_FETCHED
        else -> Mood.HAPPY to "I'll set one up with you."
    }
}

/**
 * What moves the chosen games over the cable (PR-SETUP-3.8): it writes the one package, which the helper on the PC reads.
 * While the app has none, the rows under "To move" state their numbers and have nothing to press.
 */
interface GameMover {
    /**
     * Writes everything into one package: what is on the handheld, on the server, on both, and what was chosen, by
     * system. Null when it could not be written: the server did not say what it holds. Not for the main thread.
     */
    fun move(upload: Set<String>, download: Set<String>): GamePackage.Run?
}

/** Set up game library (PR-SETUP-3): the games on this handheld against the server, and the two things that can be moved. */
object LibraryStep {
    const val HEADING = "SET UP GAME LIBRARY"
    const val LINE = "This handheld's games, against your server"
    const val HERE = "On this handheld"
    const val IN_ORDER = "In order"
    const val TO_MOVE = "To move"
    const val BOTH = "On both"
    const val UPLOAD = "Upload"
    const val DOWNLOAD = "Download"
    const val FOLDER = "Games folder"
    const val NOT_CHOSEN = "Not chosen"
    const val CHOOSE = "Choose"
    const val CHANGE = "Change"
    const val RETRY = "Retry"
    const val MOVED = "Moved"
    const val UPLOADED = "Uploaded"
    const val DOWNLOADED = "Downloaded"

    /** What moves games: given when the app starts. */
    @Volatile var mover: GameMover? = null

    enum class Phase { READING, NO_FOLDER, COMPARING, NOT_REACHED, ROWS, UNKNOWN }

    /**
     * Where the page stands. [asked]: the page itself has asked for the games to be read and compared, and that is not
     * over; [read]: how many games were read so far in that, or null while they are being read; [compared]: what is
     * known was compared with the server that is connected; [tried]: the page has asked once and it is over.
     */
    fun phase(asked: Boolean, read: Int?, folders: Int, compared: Boolean, tried: Boolean, unknown: Boolean = false): Phase = when {
        asked -> if (read == null) Phase.READING else Phase.COMPARING
        folders == 0 && (tried || compared) -> Phase.NO_FOLDER
        // A folder whose console is not known is asked about before the rows, in setup, and can be left as it is.
        unknown && (compared || tried) -> Phase.UNKNOWN
        compared -> Phase.ROWS
        tried -> Phase.NOT_REACHED
        else -> Phase.READING
    }

    /** Whether the page has to read and compare as it opens: only what has changed since is looked at again (PR-SETUP-1.15). */
    fun looksAgain(compared: Boolean, folders: List<String>, comparedFolders: List<String>?): Boolean = !compared || (comparedFolders != null && comparedFolders != folders)

    class Numbers(val here: Int, val both: Int, val upload: Int, val download: Int)

    /** The three numbers (PR-SETUP-3.2): the games on both, the games missing on the server, the games on the server only. */
    fun numbers(games: List<LibraryGame>): Numbers = Numbers(games.count { it.here }, games.count { it.here && it.onServer }, games.count { it.here && !it.onServer }, games.count { !it.here && it.onServer })

    fun games(n: Int): String = if (n == 1) "1 game" else "%,d games".format(n)

    fun strip(phase: Phase, here: Int, read: Int?): Strip = when (phase) {
        Phase.READING -> Strip("Reading", count = read?.let(::games).orEmpty(), bar = true)
        Phase.NO_FOLDER -> Strip("No games folder found")
        Phase.COMPARING -> Strip(games(read ?: here) + " on this handheld", bar = true)
        Phase.NOT_REACHED -> Strip("Server not reached", button = RETRY)
        Phase.ROWS -> Strip(games(here) + " on this handheld")
        Phase.UNKNOWN -> Strip(games(here) + " found")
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

    /** What Disko says once games were moved, as in "396 games moved. Nice." */
    fun moved(games: Int): Pair<Mood, String> = Mood.DONE to games(games) + " moved. Nice."

    /** A folder by its name. */
    fun folderName(path: String): String = path.trimEnd('/').substringAfterLast('/')

    /** Where a folder is: on a card that can be taken out, or on the device. */
    fun place(path: String): String = when {
        path.startsWith("/storage/emulated/0/") -> "Internal storage/" + path.removePrefix("/storage/emulated/0/")
        path.startsWith("/storage/") -> "SD card/" + path.removePrefix("/storage/").substringAfter('/', "")
        else -> path
    }

    fun both(n: Int): String = games(n)
    fun upload(n: Int): String = if (n == 0) "Nothing to upload" else "%,d missing on server".format(n)
    fun download(n: Int): String = if (n == 0) "Nothing to download" else "%,d on server only".format(n)

    /** What a row under "To move" says once something of it is chosen. */
    fun chosen(games: Int, of: Int, systems: Int): String = "%,d of %,d · ".format(games, of) + if (systems == 1) "1 system" else "$systems systems"

    /** The button of a row under "To move": none where there is nothing to move, and none while nothing can move games. */
    fun button(count: Int, chosen: Boolean, mover: Boolean): String? = if (count == 0 || !mover) null else if (chosen) CHANGE else CHOOSE

    /**
     * The main button. In setup it is "Next", dim while the page reads and compares; with something chosen it is
     * "Move games". Opened from Settings the page has no "Next": with nothing chosen it has no main button.
     */
    fun main(phase: Phase, chosen: Boolean, mover: Boolean, inSetup: Boolean): Main? = when {
        phase == Phase.ROWS && chosen && mover -> Main("Move games", true)
        !inSetup -> null
        else -> Main("Next", phase != Phase.READING && phase != Phase.COMPARING)
    }

    /** What the highlight is on. */
    enum class At { FOLDER, UPLOAD, DOWNLOAD, RETRY, MAIN, BACK, UNKNOWN }

    fun highlight(phase: Phase, numbers: Numbers?, chosen: Boolean, mover: Boolean, inSetup: Boolean): At = when (phase) {
        Phase.NO_FOLDER -> At.FOLDER
        Phase.NOT_REACHED -> if (inSetup) At.MAIN else At.RETRY
        Phase.READING, Phase.COMPARING -> At.BACK
        Phase.UNKNOWN -> At.UNKNOWN
        Phase.ROWS -> when {
            chosen && mover -> At.MAIN
            mover && (numbers?.upload ?: 0) > 0 -> At.UPLOAD
            mover && (numbers?.download ?: 0) > 0 -> At.DOWNLOAD
            inSetup -> At.MAIN
            else -> At.BACK
        }
    }

    fun disko(phase: Phase, chosen: Boolean = false): Pair<Mood, String> = when (phase) {
        Phase.READING -> Mood.WORKING to "Reading your games."
        Phase.NO_FOLDER -> Mood.ALERT to "Where are your games?"
        Phase.COMPARING -> Mood.WORKING to "Comparing with your server."
        Phase.NOT_REACHED -> Mood.ALERT to "I can't reach your server."
        Phase.ROWS -> if (chosen) Mood.CARRY to "Ready when you are." else Mood.HAPPY to "Here's where your games stand."
        Phase.UNKNOWN -> Mood.ALERT to WHICH_CONSOLE
    }
}

/** Choosing what moves, by whole systems (PR-SETUP-3.5, PR-SETUP-3.6): the lines of a list, and what is chosen by count and size. */
object MoveChoice {
    /** One system on a list: its name, its number of games and their size. */
    data class Line(val system: String, val name: String, val games: Int, val bytes: Long)

    /** The systems of one row: of the games the server lacks ([upload]), or of the games the server alone has. By name. */
    fun lines(games: List<LibraryGame>, upload: Boolean): List<Line> = games.filter { GamePackage.offered(it, upload) }
        .groupBy { it.system }
        .map { (system, all) -> Line(system, Systems.fullName(system), all.size, all.sumOf { (if (upload) it.local?.sizeBytes else it.rom?.sizeBytes) ?: 0L }) }
        .sortedBy { it.name.lowercase() }

    /** The strip on top of a list names the row and its number. */
    fun head(upload: Boolean, games: Int): String = if (upload) "Upload · " + LibraryStep.games(games) + " missing on server" else "Download · " + LibraryStep.games(games) + " on server only"

    /** A size as a list says it. */
    fun size(bytes: Long): String = when {
        bytes >= 10L shl 30 -> "${bytes shr 30} GB"
        bytes >= 1L shl 30 -> "%.1f GB".format(java.util.Locale.US, bytes / (1L shl 30).toDouble())
        bytes >= 1L shl 20 -> "${bytes shr 20} MB"
        bytes > 0 -> "${maxOf(1, bytes shr 10)} KB"
        else -> "0 MB"
    }

    fun games(lines: List<Line>, ticked: Set<String>): Int = lines.filter { it.system in ticked }.sumOf { it.games }
    fun bytes(lines: List<Line>, ticked: Set<String>): Long = lines.filter { it.system in ticked }.sumOf { it.bytes }

    /** For Download: whether what is ticked has room on this handheld. Unknown room is not called too little. */
    fun fits(lines: List<Line>, ticked: Set<String>, free: Long?): Boolean = free == null || bytes(lines, ticked) <= free

    /** The strip at the foot of a list: what is chosen by count and size, and for Download the free space beside it. No time is promised. */
    fun foot(lines: List<Line>, ticked: Set<String>, free: Long?): String =
        LibraryStep.games(games(lines, ticked)) + " · " + size(bytes(lines, ticked)) + (free?.let { " · " + size(it) + " free" } ?: "")

    const val NO_ROOM = "Not enough room"
    val DISKO = Mood.HAPPY to "Which systems?"

    /** The strip at the foot of a list, whole: what is ticked, and before it "Not enough room" when a Download does not fit. */
    fun footStrip(lines: List<Line>, ticked: Set<String>, free: Long?): Strip =
        if (fits(lines, ticked, free)) Strip(foot(lines, ticked, free)) else Strip(NO_ROOM, count = foot(lines, ticked, free), sign = Sign.NEEDS)

    /** The systems still ticked that have games to move: a system whose games have all moved is no longer chosen. */
    fun still(lines: List<Line>, ticked: Set<String>): Set<String> = ticked.intersect(lines.map { it.system }.toSet())

    /** "Done" is lit, but for a Download that has no room. */
    fun main(lines: List<Line>, ticked: Set<String>, free: Long?): Main = Main("Done", fits(lines, ticked, free))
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
    const val UNLOCK = "Unlock"

    enum class Phase { OPEN, SYNCING, NOT_REACHED, ENDED }

    /** The page starts nothing by itself: it syncs from the press of "Sync" on, and is ended once that sync has been through. */
    fun phase(running: Boolean, notReached: Boolean, synced: Boolean): Phase = when {
        running -> Phase.SYNCING
        notReached -> Phase.NOT_REACHED
        synced -> Phase.ENDED
        else -> Phase.OPEN
    }

    /** The server did not answer during the sync: what the emulators' cards say of it, as Home would. */
    fun unreached(tiles: List<Engine.Tile>): Boolean = tiles.any { it.words == Engine.AWAY || it.words == Engine.REFUSED }

    /** One emulator's card: the same card as on Home, with no mark until it was checked, dimmed while it is not reached yet. */
    data class Card(val id: String, val name: String, val sign: Sign?, val dim: Boolean)

    /**
     * The cards. [cards] are Home's own, so Home shows nothing that this step did not (PR-SETUP-3.16). While the sync
     * runs, the emulator [inHand] shows the turning mark, those [done] have their mark, and the others wait, dimmed.
     */
    fun cards(cards: List<HomePage.Card>, phase: Phase, inHand: String?, done: Set<String>): List<Card> = cards.map { card ->
        when (phase) {
            Phase.OPEN -> Card(card.id, card.name, null, false)
            Phase.ENDED -> Card(card.id, card.name, card.sign, false)
            Phase.SYNCING -> if (card.name == inHand) Card(card.id, card.name, Sign.CHECKING, false) else if (card.name in done) Card(card.id, card.name, card.sign, false) else Card(card.id, card.name, null, true)
            Phase.NOT_REACHED -> if (card.name in done && card.name != inHand) Card(card.id, card.name, card.sign, false) else Card(card.id, card.name, null, true)
        }
    }

    fun emulators(n: Int): String = if (n == 0) "No emulators found" else if (n == 1) "1 emulator found" else "$n emulators found"
    fun saves(n: Int): String = if (n == 1) "1 save synced" else "%,d saves synced".format(n)
    fun locked(n: Int): String = if (n == 1) "1 emulator locked by Android" else "$n emulators locked by Android"
    fun waiting(n: Int): String = if (n == 1) "1 save not synced" else "%,d saves not synced".format(n)

    /**
     * The strip. [emulators]: how many were found; [synced]: the saves that are synced; [locked]: the emulators Android
     * locks; [needs]: the saves that need a decision, which is asked about on Home, right after.
     */
    fun strip(phase: Phase, emulators: Int, inHand: String?, step: Int?, of: Int?, synced: Int, locked: Int, needs: Int): Strip = when {
        emulators == 0 -> Strip(emulators(0))
        phase == Phase.OPEN -> Strip(emulators(emulators))
        phase == Phase.SYNCING -> if (inHand == null || step == null || of == null) Strip(emulators(emulators), bar = true) else Strip(inHand, count = "$step of $of", bar = true)
        phase == Phase.NOT_REACHED -> Strip("Server not reached")
        locked > 0 -> Strip(saves(synced) + " · " + locked(locked), button = UNLOCK)
        needs > 0 -> Strip(saves(synced) + " · " + waiting(needs), sign = Sign.NEEDS)
        else -> Strip(saves(synced), sign = Sign.SYNCED)
    }

    fun main(phase: Phase, emulators: Int): Main = when {
        emulators == 0 -> Main("Done", true)
        phase == Phase.OPEN || phase == Phase.NOT_REACHED -> Main("Sync", true)
        phase == Phase.SYNCING -> Main("Syncing", false)
        else -> Main("Done", true)
    }

    /** The highlight is on "Unlock" when emulators are locked, and on the main button otherwise. It never stands on a card. */
    fun onUnlock(phase: Phase, emulators: Int, locked: Int): Boolean = emulators > 0 && phase == Phase.ENDED && locked > 0

    /** While the first sync runs, B does nothing and Back is dim. */
    fun backLit(phase: Phase): Boolean = phase != Phase.SYNCING

    fun disko(phase: Phase, emulators: Int, locked: Int, needs: Int): Pair<Mood, String> = when {
        emulators == 0 -> Mood.ASLEEP to "No emulators here yet."
        phase == Phase.OPEN -> Mood.CARRY to "Ready when you are."
        phase == Phase.SYNCING -> Mood.WORKING to "Finding your saves."
        phase == Phase.NOT_REACHED -> Mood.ALERT to "I can't reach your server."
        locked > 0 -> Mood.ALERT to "Android locks some saves. Unlock them?"
        needs == 1 -> Mood.ALERT to "One save needs you. I'll show you on Home."
        needs > 1 -> Mood.ALERT to "$needs saves need you. I'll show you on Home."
        else -> Mood.DONE to "All set. Saves sync by themselves now."
    }
}

/** The Unlock page (PR-SETUP-2): five numbered rows, each ticked as Android reports it, and what Unlock is used for. */
object UnlockRows {
    const val HEADING = "UNLOCK"
    const val LINE = "Done once, for every emulator"
    const val USES = "Unlock is used for"
    val USED_FOR = listOf("Reading and writing the emulators' saves", "Seeing which emulator runs, and restarting it", "Keeping PixelRelay running once closed")
    val MAIN = Main("Done", true)

    data class Row(val number: Int, val name: String, val line: String, val button: String?, val ticked: Boolean)

    /**
     * The rows. [unlocked]: Unlock is done, and every row is ticked. Until then the first three tick as Android reports
     * each; the fourth keeps its button until the fifth is ticked, so that Android's page can always be opened again;
     * the fifth is done on that page and has no button.
     */
    fun rows(unlocked: Boolean, developer: Boolean, wireless: Boolean, wifi: Boolean, notifications: Boolean): List<Row> {
        fun row(number: Int, name: String, line: String, button: String?, done: Boolean) = (unlocked || done).let { ticked -> Row(number, name, if (ticked) "" else line, button.takeIf { !ticked }, ticked) }
        return listOf(
            row(1, "Developer options", "Tap \"Build number\" 7 times", "Open", developer),
            row(2, "Wireless debugging", if (wifi) "Needs Wi-Fi" else "Turn Wi-Fi on", "Open".takeIf { wifi }, wireless),
            row(3, "Notifications", "For the pairing code", "Allow", notifications),
            row(4, PairingService.OPEN_STEP, "After steps 1 to 3", "Open", false),
            row(5, PairingService.PAIR_STEP, PairingService.PAIR_LINE, null, false),
        )
    }

    fun done(rows: List<Row>): Boolean = rows.all { it.ticked }

    /** The highlight is on the step to do next: the first row still open that has a button. Null: on "Done", or on Back while a row waits. */
    fun highlight(rows: List<Row>): Int? = rows.firstOrNull { !it.ticked && it.button != null }?.number

    /** Whether row 4 may start the wait for the pairing code: its notification needs the three rows before it. */
    fun mayPair(rows: List<Row>): Boolean = rows.take(3).all { it.ticked }

    fun disko(rows: List<Row>): Pair<Mood, String> = if (done(rows)) Mood.DONE to "Unlocked." else Mood.ALERT to "It's locked. I can't see its saves."
}
