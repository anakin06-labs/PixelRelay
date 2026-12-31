package io.github.anakin06labs.pixelrelay.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/*
 * Settings (PR-SCREEN-5, PR-SCREEN-6): what its pages hold, as plain rows. The first page has six rows, one for each
 * part; a part is a page of rows of its own. Every row is the same row: its icon, its name, how it stands now in a few
 * words, a mark only when something in it needs the player, and at the right one control. A page only draws them.
 */
object SettingsParts {
    const val SERVER = "Server"
    const val EMULATORS = "Emulators"
    const val GAMES = "Games"
    const val APPEARANCE = "Appearance"
    const val PERMISSIONS = "Permissions"
    /** The questions players have, and the logs to share when something went wrong (PR-SCREEN-5.6). */
    const val HELP = "Help"
    const val MORE = "More"

    /** A page of its own behind the row Disko of Emulators: how he looks and where he stands (PR-DISKO-1.8). */
    const val DISKO = "Disko"

    /** The seven parts, in the order of their rows. */
    val PARTS = listOf(SERVER, EMULATORS, GAMES, APPEARANCE, PERMISSIONS, HELP, MORE)

    /** The one control at the right of a row. */
    sealed interface Control {
        /** Nothing to press: the row only shows. */
        object None : Control
        /** One of the seven rows: it opens its part. */
        object Arrow : Control
        /** [red]: for an act that takes something away. */
        data class Button(val word: String, val red: Boolean = false) : Control
        /** A permission Android has given: a gray check and "Allowed", and nothing to press. */
        object Allowed : Control
        /** In the place of a button that was pressed, while its work goes on. */
        object Busy : Control
        /** The same as a turning circle, where a file is made. */
        object Turning : Control
        data class Switch(val on: Boolean) : Control
        /** Minus and plus. One that cannot go further is dimmed. */
        data class Steps(val less: Boolean, val more: Boolean, /** The number, where it stands between the two. */ val number: String = "") : Control
        /** A few words side by side; the chosen one is marked. */
        data class Choice(val words: List<String>, val on: Int) : Control
        /** A few pictures of Disko side by side, each with its word; the chosen one is marked. */
        data class Diskos(val of: Look, val words: List<String>, val on: Int) : Control { enum class Look { STARTS, SIZE, CLEAR } }
        /** The accent colors in a row; the chosen one is marked. */
        data class Colors(val on: Int) : Control
    }

    /** How a row stands, in a few words: the part that counts, and what follows it. [end] stands at the right of its line, and is never broken. */
    data class Said(val strong: String, val rest: String = "", val end: String = "")

    data class Row(val id: String, val icon: PxIcon, val name: String, val says: List<Said>, val control: Control, val mark: Sign? = null) {
        constructor(id: String, icon: PxIcon, name: String, said: Said?, control: Control, mark: Sign? = null) : this(id, icon, name, listOfNotNull(said), control, mark)
        /** A press, or A, does something on it. A row with minus and plus answers to left and right alone; one with choices or colors to both. */
        val pressable: Boolean get() = control is Control.Arrow || control is Control.Button || control is Control.Switch || choices != null
        /** How many choices it has and which one is on, where it has any. */
        val choices: Pair<Int, Int>? get() = when (control) { is Control.Choice -> control.words.size to control.on; is Control.Diskos -> control.words.size to control.on; is Control.Colors -> Px.Accents.size to control.on; else -> null }
    }

    /** The file of the logs, from the press of "Share" until Android's own page for sharing opens. */
    sealed interface Logs {
        object Ready : Logs
        object Preparing : Logs
        /** It could not be made; [full] for want of room. */
        data class NotMade(val full: Boolean) : Logs
    }

    /** One games folder: its name, whether it is on a card that can be taken out, and how many games are in it. */
    data class Folder(val name: String, val removable: Boolean, val games: Int)

    /** A device that syncs with the server: its name, when it last sent a save, and whether it is this one. */
    data class Device(val name: String, val lastSave: String, val own: Boolean)

    /** A permission that can still be to allow, with what it is for. The same words as setup's Access step. */
    enum class Permission(val word: String, val use: String, val icon: PxIcon, /** Sync cannot do without it. */ val needed: Boolean = false) {
        FILES("Files", "Read saves and games", PxIcon.Folder, needed = true),
        BACKGROUND("Background", "Sync while you play", PxIcon.Battery, needed = true),
        NOTIFICATIONS("Notifications", "When a save needs you", PxIcon.Bell),
        OVER_APPS("Over other apps", "Disko, while an emulator is open", PxIcon.Save),
        USAGE("Usage access", "Sync as soon as you close a game", PxIcon.Clock),
    }

    /** What Settings is made of, as it stands now. */
    data class Facts(
        val paired: Boolean = true, val address: String? = null,
        /** The emulators found on this handheld that the app syncs. */
        val found: Int = 0,
        /** One of them keeps its saves in app storage, so Unlock means something here. */
        val appStorage: Boolean = false, val unlocked: Boolean = false, /** How many of those found wait for it. */ val lockedCount: Int = 0,
        val folders: List<Folder> = emptyList(),
        /** The folders linked now have been read: before that, that a folder has no games is not known. */
        val gamesKnown: Boolean = true,
        /** An emulator's games stand in a list, with the game beside it, or in a grid. */
        val dark: Boolean = true, val color: Int = 0,
        val toAllow: List<Permission> = emptyList(),
        val statesOn: Boolean = true, val diskoOn: Boolean = true, val kept: Int = 10,
        /** Disko: on the left side, whether he starts as the strip at the edge, and the places of his size and of how see-through he is among the choices. */
        val diskoLeft: Boolean = false, val diskoEdge: Boolean = false, val diskoSize: Int = 1, val diskoClear: Int = 1,
        /** The devices of the server; null while they are not known. */
        val devices: List<Device>? = null,
        /** The server was asked for them and did not answer. */
        val devicesSaid: LookEnd = LookEnd.FINE,
        /** No app on the handheld opened the page of questions. */
        val noBrowser: Boolean = false,
        val logs: Logs = Logs.Ready,
        val version: String = "",
        /** Whether the page Set up game library can be opened by itself. */
        val library: Boolean = false,
        /** The server that is known no longer takes this device: to the player it is not connected. */
        val refused: Boolean = false,
    ) {
        val connected: Boolean get() = paired && !refused && !address.isNullOrEmpty()
        val locked: Boolean get() = appStorage && !unlocked
    }

    /** True for a folder on a card that can be taken out; false for one on the device itself. */
    fun removable(path: String): Boolean = path.startsWith("/storage/") && !path.startsWith("/storage/emulated/")

    /** A server's address as a row shows it: without the way it is reached. */
    fun address(url: String?): String = url.orEmpty().removePrefix("http://").removePrefix("https://").trimEnd('/')

    private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else String.format(java.util.Locale.US, "%,d", n) + " $many"

    /** The seven rows of the first page (PR-SCREEN-5): each says how its part stands, and carries a mark only when it needs the player. */
    fun first(facts: Facts): List<Row> = listOf(
        if (facts.connected) Row(SERVER, PxIcon.Server, SERVER, Said(address(facts.address)), Control.Arrow)
        else Row(SERVER, PxIcon.Server, SERVER, Said("Not connected"), Control.Arrow, Sign.NEEDS),
        when {
            facts.found == 0 -> Row(EMULATORS, PxIcon.Pad, EMULATORS, Said("No emulators found"), Control.Arrow)
            !facts.appStorage -> Row(EMULATORS, PxIcon.Pad, EMULATORS, Said("${facts.found} found"), Control.Arrow)
            facts.unlocked -> Row(EMULATORS, PxIcon.Pad, EMULATORS, Said("${facts.found} found", " · App storage unlocked"), Control.Arrow)
            else -> Row(EMULATORS, PxIcon.Pad, EMULATORS, Said("${facts.found} found", " · ${facts.lockedCount.coerceAtLeast(1)} locked"), Control.Arrow, Sign.LOCKED)
        },
        if (facts.folders.isEmpty()) Row(GAMES, PxIcon.Folder, GAMES, Said("No games folder"), Control.Arrow)
        else Row(GAMES, PxIcon.Folder, GAMES, Said(count(facts.folders.size, "folder", "folders"), " · " + games(facts, facts.folders.sumOf { it.games })), Control.Arrow),
        Row(APPEARANCE, PxIcon.Palette, APPEARANCE, Said(if (facts.dark) "Dark" else "Light"), Control.Arrow),
        if (facts.toAllow.isEmpty()) Row(PERMISSIONS, PxIcon.Key, PERMISSIONS, Said("All allowed"), Control.Arrow)
        else Row(PERMISSIONS, PxIcon.Key, PERMISSIONS, Said("${facts.toAllow.size} to allow"), Control.Arrow, Sign.NEEDS.takeIf { facts.toAllow.any { it.needed } }),
        Row(HELP, PxIcon.Question, HELP, Said("", "Questions, logs"), Control.Arrow),
        Row(MORE, PxIcon.Queue, MORE, Said("", "Setup, sign out, about"), Control.Arrow),
    )

    /** The numbers of earlier saves that can be kept for each game. */
    val KEPT = listOf(5, 10, 20, 50)

    /** The rows of one part. */
    fun part(part: String, facts: Facts): List<Row> = when (part) {
        SERVER -> server(facts)
        EMULATORS -> emulators(facts)
        DISKO -> disko(facts)
        GAMES -> games(facts)
        APPEARANCE -> listOf(
            Row("Theme", PxIcon.Moon, "Theme", null, Control.Choice(listOf("Dark", "Light"), if (facts.dark) 0 else 1)),
            Row("Color", PxIcon.Palette, "Color", null, Control.Colors(facts.color)),
            // One choice for the games of every emulator (PR-SCREEN-5).
        )
        PERMISSIONS ->
            // The same five always. Red is only what sync cannot do without (PR-SETUP-1.8).
            Permission.entries.map { if (it in facts.toAllow) Row(it.word, it.icon, it.word, Said("", it.use), Control.Button("Allow"), Sign.NEEDS.takeIf { _ -> it.needed }) else Row(it.word, it.icon, it.word, Said("", it.use), Control.Allowed) }
        HELP -> listOf(
            Row("Questions", PxIcon.Question, "Questions", if (facts.noBrowser) Said("No browser found") else Said("", "Opens in browser"), Control.Button("Open")),
            when (val logs = facts.logs) {
                Logs.Ready -> Row("Logs", PxIcon.Upload, "Logs", null, Control.Button("Share"))
                Logs.Preparing -> Row("Logs", PxIcon.Upload, "Logs", Said("Preparing file"), Control.Turning)
                is Logs.NotMade -> Row("Logs", PxIcon.Upload, "Logs", Said("File not created", if (logs.full) " · Storage full" else ""), Control.Button("Retry"))
            },
        )
        else -> listOf(
            Row("Setup", PxIcon.Gear, "Setup", Said("", "Run it again. Nothing is erased"), Control.Button("Open")),
            if (facts.paired && !facts.address.isNullOrEmpty()) Row("Sign out", PxIcon.SignOut, "Sign out", Said("", "Saves, games and earlier saves stay"), Control.Button("Sign out", red = true))
            else Row("Sign out", PxIcon.SignOut, "Sign out", Said("Not connected"), Control.Button("Connect")),
            Row("Reset app", PxIcon.Trash, "Reset app", Said("", "Forgets server, folders and Unlock"), Control.Button("Reset", red = true)),
            Row("About", PxIcon.Info, "About", Said("", "PixelRelay ${facts.version}"), Control.Button("Open")),
        )
    }

    private fun server(facts: Facts): List<Row> =
        // With no server connected there is one row, and it connects one.
        if (!facts.connected && !facts.refused) listOf(Row("Address", PxIcon.Server, "Address", Said("Not connected"), Control.Button("Connect"), Sign.NEEDS))
        else listOfNotNull(
            // A server that refuses this device is known all the same: it is connected again here, and all that is of it stays.
            Row("Connect", PxIcon.Server, SERVER, Said("Not connected"), Control.Button("Connect"), Sign.NEEDS).takeIf { facts.refused },
            Row("Address", PxIcon.Server, "Address", Said(address(facts.address)), Control.Button("Change")),
            Row("Server website", PxIcon.Web, "Server website", null, Control.Button("Open")),
            // Each device by its name: another one with its last save, this one as itself. While they are asked for, the row says so.
            Row("Devices", PxIcon.Handheld, "Devices", if (facts.devicesSaid != LookEnd.FINE) listOf(Said("", facts.devicesSaid.words)) else facts.devices?.map { Said(it.name, end = if (it.own) "this device" else if (it.lastSave.isEmpty()) "" else "last save " + it.lastSave) } ?: listOf(Said("", "Reading")), Control.None),
        )

    private fun emulators(facts: Facts): List<Row> = listOfNotNull(
        when {
            // Always the first row, also with nothing that needs it (PR-SETUP-2).
            !facts.appStorage -> Row("App storage", PxIcon.LockOpen, "App storage", Said("Not needed"), Control.None)
            facts.unlocked -> Row("App storage", PxIcon.LockOpen, "App storage", Said("Unlocked"), Control.None)
            else -> Row("App storage", PxIcon.Lock, "App storage", Said("Locked by Android"), Control.Button("Unlock"), Sign.LOCKED)
        },
        Row("Save states", PxIcon.State, "Save states", if (facts.statesOn) Said("On", " · all supported emulators") else Said("Off"), Control.Switch(facts.statesOn)),
        Row("Disko", PxIcon.Save, "Disko", if (facts.diskoOn) Said("On", " · while an emulator is open") else Said("Off", " · saves still sync"), Control.Button("Open")),
        Row("Earlier saves", PxIcon.Restore, "Earlier saves", Said("", "kept for each game"), Control.Steps(facts.kept > KEPT.first(), facts.kept < KEPT.last(), facts.kept.toString())),
    )

    val DISKO_SIZES = listOf("Small", "Medium", "Large")
    val DISKO_CLEAR = listOf("Low", "Medium", "High")
    val DISKO_STARTS = listOf("Disko", "Edge strip")

    /** Disko's own page. What he shows is no choice here: a save that needs the player is always shown on him. */
    private fun disko(facts: Facts): List<Row> = listOf(
        Row("Show Disko", PxIcon.Eye, "Show Disko", Said(if (facts.diskoOn) "On" else "Off"), Control.Switch(facts.diskoOn)),
        Row("Side", PxIcon.Sides, "Side", null, Control.Choice(listOf("Left", "Right"), if (facts.diskoLeft) 0 else 1)),
        (if (facts.diskoEdge) 1 else 0).let { Row("Starts as", PxIcon.Play, "Starts as", Said(DISKO_STARTS[it]), Control.Diskos(Control.Diskos.Look.STARTS, DISKO_STARTS, it)) },
        Row("Size", PxIcon.Grow, "Size", Said(DISKO_SIZES[facts.diskoSize]), Control.Diskos(Control.Diskos.Look.SIZE, DISKO_SIZES, facts.diskoSize)),
        Row("Transparency", PxIcon.Half, "Transparency", Said(DISKO_CLEAR[facts.diskoClear]), Control.Diskos(Control.Diskos.Look.CLEAR, DISKO_CLEAR, facts.diskoClear)),
    )

    /** How many games there are, or that they are being read: never "0 games" before it is known. */
    private fun games(facts: Facts, games: Int): String = if (games == 0 && !facts.gamesKnown) "reading" else count(games, "game", "games")

    private fun games(facts: Facts): List<Row> =
        (if (facts.folders.isEmpty()) listOf(Row("folder:0", PxIcon.Folder, "Games folder", Said("No games folder"), Control.Button("Choose")))
        else facts.folders.mapIndexed { at, folder ->
            // Named by the folder; its icon says which storage it is on.
            Row("folder:$at", if (folder.removable) PxIcon.Card else PxIcon.Handheld, folder.name, Said("", games(facts, folder.games)), Control.Button("Change"))
        }) +
            // A folder is added here and taken away in the folder browser: no row has a button that removes.
            (if (facts.folders.isEmpty()) emptyList() else listOf(Row("Add folder", PxIcon.Plus, "Add folder", null, Control.Button("Choose")))) +
            (if (facts.library) listOf(Row("Set up game library", PxIcon.Download, "Set up game library", Said("", "Your games, by console"), Control.Button("Open"))) else emptyList())

    /** The next number of earlier saves kept, one step down or up; the same number at either end. */
    fun keptAfter(now: Int, up: Boolean): Int = if (up) KEPT.firstOrNull { it > now } ?: now else KEPT.lastOrNull { it < now } ?: now

    /** The choice a press of left or right moves to on a row of choices or colors, or null at either end. */
    fun beside(on: Int, right: Boolean, count: Int): Int? = (on + if (right) 1 else -1).takeIf { it in 0 until count }

    // ---- About, and the tools behind it ----

    /** About: the app's name with its version, and its license. The developer tools are in a development build alone (PR-PROJECT-1.4). */
    fun about(version: String, development: Boolean = false, /** The newer version there is, and whether it is on its way. */ newer: String? = null, going: Boolean = false): List<Row> = listOfNotNull(
        Row("PixelRelay", PxIcon.Info, "PixelRelay", Said("Version $version", if (newer == null) "" else " · $newer is ready"), if (newer == null) Control.None else if (going) Control.Busy else Control.Button("Update")),
        Row("License", PxIcon.State, "License", Said("GNU GPL version 3"), Control.None),
        Row("Developer tools", PxIcon.Terminal, "Developer tools", null, Control.Button("Open")).takeIf { development },
    )

    /** The usual numbers of the check for no new save, and the hours that can lie between two openings. */
    const val OPENINGS_USUAL = io.github.anakin06labs.pixelrelay.core.LastSave.ENOUGH
    val HOURS_USUAL = (io.github.anakin06labs.pixelrelay.core.LastSave.APART_MILLIS / 3_600_000L).toInt()
    val HOURS = listOf(0, 1, 2, 4, 6, 8, 12, 16, 20, 24, 36, 48, 72)
    const val OPENINGS_MOST = 20

    data class Tools(
        val edgeShown: String = "Not shown",
        val detailed: Boolean = false, val minutesLeft: Int = 0, val openings: Int = OPENINGS_USUAL, val hours: Int = HOURS_USUAL,
    )

    fun openingsAfter(now: Int, up: Boolean): Int = (now + if (up) 1 else -1).coerceIn(1, OPENINGS_MOST)
    fun hoursAfter(now: Int, up: Boolean): Int = if (up) HOURS.firstOrNull { it > now } ?: now else HOURS.lastOrNull { it < now } ?: now

    /** Developer tools: the rows that are used to test the app. They are no part of the pages a player uses. */
    fun developer(tools: Tools): List<Row> = listOf(
        Row("Disko at the edge", PxIcon.Save, "Disko at the edge", Said("", tools.edgeShown), Control.Button("Show")),
        Row("Detailed logging", PxIcon.Clock, "Detailed logging", if (tools.detailed) Said("On", " · ${tools.minutesLeft} min left") else Said("Off", " · for an hour"), Control.Switch(tools.detailed)),
        Row("No new save: openings", PxIcon.Warn, "No new save: openings", Said("${tools.openings} in a row", if (tools.openings != OPENINGS_USUAL) " · usually $OPENINGS_USUAL" else ""), Control.Steps(tools.openings > 1, tools.openings < OPENINGS_MOST)),
        Row(
            "No new save: hours apart", PxIcon.Clock, "No new save: hours apart",
            Said(when (tools.hours) { 0 -> "Every opening"; 1 -> "1 hour"; else -> "${tools.hours} hours" }, if (tools.hours != HOURS_USUAL) " · usually $HOURS_USUAL" else ""),
            Control.Steps(tools.hours > HOURS.first(), tools.hours < HOURS.last()),
        ),
        Row("Mascot", PxIcon.Pad, "Mascot", Said("", "Every state"), Control.Button("Open")),
        Row("Setup", PxIcon.Gear, "Setup", Said("", "Run setup again. No data is erased"), Control.Button("Open")),
        Row("Test crash", PxIcon.Warn, "Test crash", Said("", "Closes the app"), Control.Button("Crash")),
    )

    /** Disko's seven looks, in the order the Mascot page shows them, each with its name. */
    val LOOKS = listOf(Mood.PLAY to "Playing", Mood.WORKING to "Syncing", Mood.CARRY to "Carrying", Mood.DONE to "Done", Mood.ALERT to "Decision needed", Mood.ASLEEP to "Asleep", Mood.HAPPY to "Happy")

    // ---- what asks first (PR-SCREEN-4): each in the one warning, with Cancel and the act ----

    val SIGN_OUT = Warning("Sign out?", "The app forgets the server. Your saves, games and earlier saves stay.", "Sign out")
    val RESET = Warning("Reset app?", "The app forgets the server, the folders, Unlock and the earlier saves it kept. Your saves and games stay.", "Reset")
    fun keepFewer(to: Int) = Warning("Keep $to?", "Earlier saves beyond $to for each game are cleared from this device. Your saves stay.", "Keep fewer")

    // ---- the bottom card ----

    /** The part that is open and shown, or null: what the bottom card goes by. */
    var shown by androidx.compose.runtime.mutableStateOf<String?>(null)

    /** The cards a part leaves out: those whose button stands on a row of its own (PR-SCREEN-2.8). */
    fun carries(part: String?, /** A server that refuses this device is still known: "Sign out" is what More has then, and no "Connect". */ known: Boolean = false): Set<BottomCards.Kind> = when (part) {
        SERVER -> setOf(BottomCards.Kind.NO_SERVER)
        MORE -> if (known) emptySet() else setOf(BottomCards.Kind.NO_SERVER)
        EMULATORS -> setOf(BottomCards.Kind.LOCKED)
        GAMES -> setOf(BottomCards.Kind.GAMES_FOLDER)
        PERMISSIONS -> setOf(BottomCards.Kind.BACKGROUND)
        else -> emptySet()
    }

    // ---- where a row's button leads ----

    /** The folder browser, for the games folder of a row of "Games": that folder to change, or one to add or to choose. */
    fun folderPage(row: String, folders: List<String>): String = FolderBrowser.gamesRoute(row.removePrefix("folder:").toIntOrNull()?.let(folders::getOrNull))
    /** The server step of setup, by itself. */
    const val SERVER_PAGE = "server"
    /** The Unlock page. */
    const val UNLOCK_PAGE = "pairing"
    const val ABOUT_PAGE = "about"
    const val TOOLS_PAGE = "developer"
    const val MASCOT_PAGE = "mascots"

    const val LIBRARY_PAGE = "library"

    /** Set up game library, opened by itself. Null if the app had no such page: the row would then not be shown. */
    fun libraryPage(): String? = LIBRARY_PAGE
}
