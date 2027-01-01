package io.github.anakin06labs.pixelrelay.app

import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Activity and Settings, as their pages say them: the rows, their words, their marks and what a press does. The pages
 * only draw what is worked out here, so what a page says can be checked without a screen. Each test is named for what
 * it proves; see docs/REQUIREMENTS.md.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ActivitySettingsTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    private val zone = java.time.ZoneId.of("UTC")
    private val day = 86_400_000L
    private fun source(name: String) = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/$name").readText().replace("\r\n", "\n")
    /** An event as the app notes it: with the identifiers of what it is about. */
    private fun rec(at: Long, said: String, about: ActivityRows.About = ActivityRows.About(roms[said.substringBefore(":").removePrefix("Could not download ")] ?: 9, emulators[said.substringBefore(":").substringBefore(" is o")] ?: "retroarch", "s")) =
        io.github.anakin06labs.pixelrelay.core.ActivityLog.Record(at, said, about.text())
    private val roms = mapOf("Game" to 1L, "Other" to 2L, "Burnout" to 3L, "Gone" to 4L)
    private val emulators = mapOf("ARMSX2" to "armsx2", "PPSSPP" to "ppsspp", "melonDS" to "melonds")
    private fun told(said: String) = ActivityRows.of(rec(1, said))

    // ---- Activity ----

    @Test
    fun `Activity has its kinds of row and no others, each with its one or two words`() {
        fun row(said: String) = told(said)!!.let { Triple(it.kind.word, it.name, it.line) }
        // A save or a save state that moved, and an earlier save that was put back.
        assertEquals(Triple("Uploaded", "The Minish Cap (USA)", ""), row("The Minish Cap (USA): uploaded"))
        assertEquals(Triple("Downloaded", "Game", ""), row("Game: newer save downloaded")); assertEquals(Triple("Downloaded", "Game", ""), row("Game: newer save downloaded to the memory card"))
        assertEquals(Triple("Restored", "Game", ""), row("Game: an earlier save was restored at your request")); assertEquals(Triple("Uploaded", "Game", ""), row("Game: a save kept on this device was uploaded"))
        assertEquals("1", told("Game: state 1 uploaded")!!.state); assertEquals(ActivityRows.Kind.DOWNLOADED, told("Game: state auto downloaded")!!.kind)
        // A game that was downloaded or deleted, with its size and its folder; a download that failed, with its one reason.
        assertEquals(Triple("Game downloaded", "Burnout Revenge", "1.9 GB · ROMs/ps2"), row(ActivityRows.gameMoved("Burnout Revenge", deleted = false, bytes = 2_040_109_466, folder = "/storage/emulated/0/ROMs/ps2")))
        assertEquals(Triple("Game deleted", "Burnout Revenge", "1.9 GB · ROMs/ps2"), row(ActivityRows.gameMoved("Burnout Revenge", deleted = true, bytes = 2_040_109_466, folder = "/storage/emulated/0/ROMs/ps2")))
        assertEquals(Triple("Not downloaded", "Okami", "Not enough storage"), row("Could not download Okami: Not enough storage"))
        // A save folder the player chose, and one the app followed by itself, with its reason.
        assertEquals(Triple("Folder chosen", "PPSSPP", "PSP/SAVEDATA"), row(ActivityRows.chosen("PPSSPP", "/storage/emulated/0/PSP/SAVEDATA")))
        assertEquals(Triple("Folder followed", "RetroArch", "Saves folder is now RetroArch/saves, as its settings say"), row("RetroArch: saves folder is now /storage/emulated/0/RetroArch/saves, as its settings say (before: /storage/emulated/0/old)."))
        assertEquals(Triple("Folder followed", "RetroArch", "Save states folder is now RetroArch/states, as its settings say"), row("RetroArch: save states folder is now /storage/emulated/0/RetroArch/states, as its settings say (before: )."))
        assertEquals(Triple("Folder followed", "melonDS", "Saves folder is now ROMs/nds, where it saved last"), row("melonDS: saves are now in ROMs/nds, where it saved last."))
        // An emulator turned off and on again: no second line.
        assertEquals(Triple("Sync off", "ARMSX2", ""), row("ARMSX2 is off.")); assertEquals(Triple("Sync on", "ARMSX2", ""), row("ARMSX2 is on."))
        // The server connected, and the server out of reach.
        assertEquals(Triple("Connected", "Server", "192.0.2.10:8080"), row("Connected to http://192.0.2.10:8080."))
        assertEquals(Triple("Not synced", "Server", "It could not be reached"), row("Offline. Will sync later.")); assertEquals(Triple("Not synced", "Server", "It could not be reached"), row("The server could not be reached: timeout"))
        // A button is at most two words, and so is what happened.
        for (kind in ActivityRows.Kind.entries) assertTrue(kind.word.split(' ').size <= 2, kind.word)
        // Nothing else makes a row: a save held back, Sign out, a change of the games folder, and what the logs alone keep.
        for (said in listOf(
            "Game: not uploaded, the save went back to an earlier version that was already backed up", "Disconnected from the server. Saves stay protected on this device.",
            "Setup finished.", "PPSSPP added.", "melonDS: 3 saves found in ROMs/nds.", "App storage unlocked.", "Sync paused on this device.", "Save states: 1 uploaded.", "Could not remove Okami: It is being transferred",
            "A saves folder changed. Its saves are compared with your server again, and one that differs is asked about.", "Game: Broken pipe",
        )) assertNull(told(said), said)
    }

    @Test
    fun `a save that moved is told by Save or Save state, the device it came from and the name of its file`() {
        fun line(said: String, from: String = "", file: String = "") = ActivityRows.line(told(said)!!.let { it.copy(about = it.about.copy(from = from)) }, file)
        assertEquals("Save · This device · The Minish Cap (USA).srm", line("The Minish Cap (USA): uploaded", file = "The Minish Cap (USA).srm")); assertEquals("Save state · Nova · Pokemon - LeafGreen Version (USA).state1", line("Pokemon - LeafGreen Version (USA): state 1 downloaded", "Nova", "Pokemon - LeafGreen Version (USA).state1"))
        assertEquals("Save · Other.srm", line("Other: earlier save restored", file = "Other.srm"))
        // Where the file is not known its name is left out.
        assertEquals("Save · This device", line("The Minish Cap (USA): uploaded")); assertEquals("Save state · This device", line("Pokemon - LeafGreen Version (USA): state 1 uploaded"))
        assertEquals("Save · Nova", line("Other: newer save downloaded", "Nova"))
        // Where nothing says which device it came from, the type stands alone.
        assertEquals("Save", line("Other: newer save downloaded")); assertEquals("Save state", line("Other: state 2 downloaded")); assertEquals("Save", line("The Minish Cap (USA): earlier save restored"))
        // The log keeps the device with the game's number; what was kept before that is read as well.
        val about = ActivityRows.About(5, "retroarch", "s", "Nova"); assertEquals(about, ActivityRows.About.read(about.text())); assertEquals(about.copy(from = ""), ActivityRows.About.read("5|retroarch|s"))
        // Every other row says what the log kept for it.
        assertEquals("It could not be reached", line("Offline. Will sync later.")); assertEquals("", line("ARMSX2 is off."))
    }

    @Test
    fun `Activity is by day, the newest first, and the same thing on end is one row with the time of the last`() {
        val now = 40 * day
        val log = listOf(now - 1 to "Game: uploaded", now - 2 to "Game: uploaded", now - 3 to "Game: uploaded", now - 4 to "Other: uploaded", now - 5 to "Game: uploaded", now - day - 10 to "Game: uploaded", now - 3 * day to "Setup finished.")
        val days = ActivityRows.days(log.map { rec(it.first, it.second) }, ActivityRows.Show.ALL, now, zone)
        assertEquals(listOf("1970-02-09", "1970-02-08"), days.map { it.first.toString() })
        assertEquals(listOf("Uploaded ×3", "Uploaded", "Uploaded"), days[0].second.map { it.word }); assertEquals(listOf("Game", "Other", "Game"), days[0].second.map { it.told.name })
        assertEquals(now - 1, days[0].second[0].told.at, "the time is not that of the last of them")
        // Each row can be told from every other.
        assertEquals(days.flatMap { it.second }.size, days.flatMap { it.second }.map { it.id }.toSet().size)
    }

    @Test
    fun `a day's heading is Today, Yesterday or its weekday and date, and the record goes back thirty days`() {
        val today = java.time.LocalDate.of(2026, 12, 23)
        assertEquals("Today", ActivityRows.heading(today, today)); assertEquals("Yesterday", ActivityRows.heading(today.minusDays(1), today))
        assertEquals("Monday, December 21", ActivityRows.heading(today.minusDays(2), today))
        val now = 100 * day
        val days = ActivityRows.days(listOf(rec(now - 29 * day, "Game: uploaded"), rec(now - 31 * day, "Game: uploaded")), ActivityRows.Show.ALL, now, zone)
        assertEquals(1, days.size, "a row older than thirty days is still there")
        assertEquals("10:40 PM", ActivityRows.time(22 * 3_600_000L + 40 * 60_000L, zone, java.util.Locale.US))
    }

    @Test
    fun `the three choices narrow the rows, what went wrong stands with what it is about, and a row about an emulator or a connection stands under All`() {
        assertEquals(listOf("All", "Saves", "Games"), ActivityRows.Show.entries.map { it.word })
        val log = listOf(
            9L to "Game: uploaded", 8L to "Game: state 1 downloaded", 7L to "Game: earlier save restored", 6L to "Burnout: game downloaded (1.9 GB · ROMs/ps2).", 5L to "Burnout: game removed from this device.",
            4L to "Could not download Okami: Not enough storage", 3L to "ARMSX2 is off.", 2L to "Connected to http://192.0.2.10:8080.", 1L to "Offline. Will sync later.",
        )
        fun words(show: ActivityRows.Show) = ActivityRows.days(log.map { rec(it.first, it.second) }, show, 10, zone).flatMap { it.second }.map { it.told.kind.word }
        assertEquals(9, words(ActivityRows.Show.ALL).size)
        assertEquals(listOf("Uploaded", "Downloaded", "Restored", "Not synced"), words(ActivityRows.Show.SAVES))
        assertEquals(listOf("Game downloaded", "Game deleted", "Not downloaded"), words(ActivityRows.Show.GAMES))
        // Nothing that went wrong is under "All" alone.
        assertTrue(ActivityRows.Kind.entries.filter { it.problem }.all { it.show != null })
        // A choice with no rows shows the one line, and there is nothing for the highlight to stand on.
        assertEquals(emptyList(), ActivityRows.days(emptyList(), ActivityRows.Show.GAMES, 10, zone)); assertNull(ActivityRows.first(emptyList()))
        val page = source("Settings.kt").substringAfter("fun HistoryScreen(").substringBefore("\n}\n")
        assertTrue("Text(\"No activity\"" in page && "FilterPiece(show" in page, "the filter is not always there, or the empty list says something else")
        // The button names the choice while it leaves rows out, and the menu stops at both ends.
        assertEquals(listOf("Filter", "Saves", "Games"), ActivityRows.Show.entries.map(ActivityRows::filterWord))
        assertEquals(ActivityRows.Show.ALL, ActivityRows.beside(ActivityRows.Show.ALL, false)); assertEquals(ActivityRows.Show.SAVES, ActivityRows.beside(ActivityRows.Show.ALL, true)); assertEquals(ActivityRows.Show.GAMES, ActivityRows.beside(ActivityRows.Show.GAMES, true))
        // The choice is kept while the app stays open, and Activity opens on "All".
        assertTrue("sticky(\"activity:show\", ActivityRows.Show.ALL.name)" in page)
    }

    @Test
    fun `a row opens what it is about by its identifiers, and one that does not say what it is about is no row`() {
        val here = mapOf(1L to "game|@retroarch|gba/Game.gba")
        fun route(said: String, about: ActivityRows.About? = null) = ActivityRows.route((if (about == null) told(said) else ActivityRows.of(rec(1, said, about)))!!, { rom, emulator -> here[rom] ?: "emu|$emulator" }, { it == "armsx2" })
        assertEquals("game|@retroarch|gba/Game.gba", route("Game: uploaded")); assertEquals("emu|armsx2", route("ARMSX2 is off.")); assertEquals("settings", route("Offline. Will sync later.")); assertEquals("settings", route("Connected to http://192.0.2.10:8080."))
        // A game that is no longer here leads to its emulator, and an emulator that is gone leads nowhere.
        assertEquals("emu|retroarch", route("Gone: uploaded")); assertNull(route("PPSSPP is off."))
        // The name says nothing: two games of one name are two games, and one game under two names is one.
        assertEquals("emu|pokedaisy", route("Game: uploaded", ActivityRows.About(8, "pokedaisy", "s"))); assertEquals("game|@retroarch|gba/Game.gba", route("Any name: uploaded", ActivityRows.About(1, "retroarch", "s")))
        assertEquals(2, ActivityRows.days(listOf(rec(3, "Game: uploaded"), rec(2, "Game: uploaded", ActivityRows.About(8, "pokedaisy", "s"))), ActivityRows.Show.ALL, 10, zone).single().second.size, "two games of one name became one row")
        // What an earlier version wrote, with a name alone.
        for (said in listOf("Game: uploaded", "ARMSX2 is off.", "Burnout: game removed from this device.", "Game: state 1 uploaded")) assertNull(ActivityRows.of(io.github.anakin06labs.pixelrelay.core.ActivityLog.Record(1, said)), said)
        assertEquals(ActivityRows.About(5, "retroarch", "ab"), ActivityRows.About.read(ActivityRows.About(5, "retroarch", "ab").text())); assertEquals(ActivityRows.About(null, "ppsspp"), ActivityRows.About.read(ActivityRows.About(null, "ppsspp").text()))
        // No row has a button, and Activity has no Search and no View.
        val page = source("Settings.kt").substringAfter("private fun ActivityRow(").substringBefore("\nfun HistoryScreen(")
        assertFalse("PixelButton(" in page, "a row of Activity has a button")
        assertEquals(listOf("PadKey.Y"), Regex("OnPad\\((PadKey\\.\\w+)").findAll(source("Settings.kt").substringAfter("fun HistoryScreen(").substringBefore("\n}\n")).map { it.groupValues[1] }.toList(), "another button than Y, the filter's, does something on Activity")
    }

    @Test
    fun `a game that arrived or went is logged with its size and its folder, and a chosen folder with its place`() {
        assertEquals("Mine (USA): game downloaded (8 MB · ROMs/gba).", ActivityRows.gameMoved("Mine (USA)", deleted = false, bytes = 8L shl 20, folder = "/storage/emulated/0/ROMs/gba"))
        assertEquals("Mine: game removed from this device (SD card/ROMs/gba).", ActivityRows.gameMoved("Mine", deleted = true, bytes = 0, folder = "/storage/1234-5678/ROMs/gba"))
        assertEquals("PPSSPP: saves folder is now PSP/SAVEDATA, as chosen.", ActivityRows.chosen("PPSSPP", "/storage/emulated/0/PSP/SAVEDATA"))
        // The log's own reading of them stays what it was: a game, and no problem.
        for (said in listOf(ActivityRows.gameMoved("Mine (USA)", false, 8L shl 20, "/storage/emulated/0/ROMs/gba"), ActivityRows.gameMoved("Mine", true, 0, "/storage/1234-5678/ROMs/gba")))
            io.github.anakin06labs.pixelrelay.core.ActivityLine.of(1, said).let { assertEquals(io.github.anakin06labs.pixelrelay.core.About.GAME, it.about, said); assertFalse(it.problem, said) }
        assertFalse(io.github.anakin06labs.pixelrelay.core.ActivityLine.of(1, ActivityRows.chosen("PPSSPP", "/storage/emulated/0/PSP/SAVEDATA")).problem)
    }

    // ---- Settings ----

    private val facts = SettingsParts.Facts(
        paired = true, address = "http://192.0.2.10:8080", found = 10, appStorage = true, unlocked = true,
        folders = listOf(SettingsParts.Folder("ROMs", true, 4017)), dark = true, color = 0, toAllow = listOf(SettingsParts.Permission.USAGE), kept = 10, version = "0.9",
    )
    private fun said(row: SettingsParts.Row) = row.says.joinToString("\n") { it.strong + it.rest }
    private fun button(row: SettingsParts.Row) = (row.control as? SettingsParts.Control.Button)?.word

    @Test
    fun `Settings opens on seven rows, each with how it stands, and a mark only when it needs the player`() {
        val rows = SettingsParts.first(facts)
        assertEquals(listOf("Server", "Emulators", "Games", "Appearance", "Permissions", "Help", "More"), rows.map { it.name })
        assertEquals(listOf("192.0.2.10:8080", "10 found · App storage unlocked", "1 folder · 4,017 games", "Dark", "1 to allow", "Questions, logs", "Setup, sign out, about"), rows.map(::said))
        assertTrue(rows.all { it.mark == null }, "red, though sync can do without what is left to allow"); assertEquals(Sign.NEEDS, SettingsParts.first(facts.copy(toAllow = listOf(SettingsParts.Permission.BACKGROUND)))[4].mark); assertTrue(rows.all { it.control == SettingsParts.Control.Arrow })
        // How each row stands when something is missing.
        val bare = SettingsParts.first(SettingsParts.Facts(paired = false, found = 0, dark = false)).associate { it.name to (said(it) to it.mark) }
        assertEquals("Not connected" to Sign.NEEDS, bare["Server"]); assertEquals("No emulators found" to null, bare["Emulators"]); assertEquals("No games folder" to null, bare["Games"])
        assertEquals("Light" to null, bare["Appearance"]); assertEquals("All allowed" to null, bare["Permissions"])
        val locked = SettingsParts.first(facts.copy(unlocked = false, lockedCount = 2, folders = listOf(SettingsParts.Folder("ROMs", true, 4017), SettingsParts.Folder("Games", false, 212)), toAllow = SettingsParts.Permission.entries))
        assertEquals("10 found · 2 locked" to Sign.LOCKED, locked[1].let { said(it) to it.mark }); assertEquals("2 folders · 4,229 games", said(locked[2])); assertEquals("5 to allow", said(locked[4]))
        // With no emulator that keeps its saves in app storage, nothing is said of Unlock.
        assertEquals("3 found", said(SettingsParts.first(facts.copy(found = 3, appStorage = false))[1]))
        // A part opens with its first row highlighted, and B goes back to the row that was opened.
        val page = source("Settings.kt").substringAfter("fun SettingsScreen(").substringBefore("\n}\n")
        assertTrue("BackHandler(enabled = now != null && shownNow) { closePart() }" in page)
        // Inside a part the bar has no tabs: Back with "Settings", and the part's name on the right.
        assertTrue("if (now == null) TopBar({ Section.SETTINGS }) else PageBar(" in page && "{ closePart() }, emulator = false, right = { NamePiece(now) })" in page)
    }

    @Test
    fun `the row of the logs says that the file is made, and why it was not where that is known`() {
        fun logs(now: SettingsParts.Logs) = SettingsParts.part(SettingsParts.HELP, facts.copy(logs = now)).last()
        assertEquals("" to "Share", logs(SettingsParts.Logs.Ready).let { said(it) to button(it) })
        logs(SettingsParts.Logs.Preparing).let { assertEquals("Preparing file", said(it)); assertEquals(SettingsParts.Control.Turning, it.control); assertFalse(it.pressable) }
        assertEquals("File not created · Storage full" to "Retry", logs(SettingsParts.Logs.NotMade(true)).let { said(it) to button(it) }); assertEquals("File not created", said(logs(SettingsParts.Logs.NotMade(false))))
        assertTrue(Diag.full(java.io.IOException("write failed", RuntimeException("ENOSPC (No space left on device)")))); assertFalse(Diag.full(java.io.IOException("read-only")))
        // About has no logs, and its row in More names the version alone.
        assertEquals(listOf("PixelRelay", "License"), SettingsParts.about("0.2.1").map { it.name }); assertEquals("PixelRelay ${facts.version}", said(SettingsParts.part(SettingsParts.MORE, facts).last()))
    }

    @Test
    fun `Permissions always has the five permissions in the words of setup, and marks only what sync cannot do without`() {
        val all = SettingsParts.part(SettingsParts.PERMISSIONS, facts.copy(toAllow = SettingsParts.Permission.entries.reversed()))
        assertEquals(
            listOf("Files" to "Read saves and games", "Background" to "Sync while you play", "Notifications" to "When a save needs you", "Over other apps" to "Disko, while an emulator is open", "Usage access" to "Sync as soon as you close a game"),
            all.map { it.name to said(it) },
        )
        assertTrue(all.all { button(it) == "Allow" }); assertEquals(listOf("Files", "Background"), all.filter { it.mark == Sign.NEEDS }.map { it.name }); assertTrue(all.drop(2).all { it.mark == null })
        val one = SettingsParts.part(SettingsParts.PERMISSIONS, facts); assertEquals(all.map { it.name }, one.map { it.name }); assertEquals(listOf("Usage access"), one.filter { button(it) == "Allow" }.map { it.name })
        val none = SettingsParts.part(SettingsParts.PERMISSIONS, facts.copy(toAllow = emptyList())); assertTrue(none.size == 5 && none.all { it.control == SettingsParts.Control.Allowed && it.mark == null && !it.pressable })
    }

    @Test
    fun `left is minus and right is plus, and a number stops at its end`() {
        // Earlier saves: one of four numbers.
        assertEquals(listOf(5, 10, 20, 50), SettingsParts.KEPT)
        assertEquals(listOf(10, 20, 50, 50), SettingsParts.KEPT.map { SettingsParts.keptAfter(it, up = true) }); assertEquals(listOf(5, 5, 10, 20), SettingsParts.KEPT.map { SettingsParts.keptAfter(it, up = false) })
        fun steps(kept: Int) = SettingsParts.part(SettingsParts.EMULATORS, facts.copy(kept = kept)).last().control
        assertEquals(SettingsParts.Control.Steps(less = false, more = true, number = "5"), steps(5)); assertEquals(SettingsParts.Control.Steps(less = true, more = false, number = "50"), steps(50))
        // Theme and Color: left and right move the choice, and stop at either end.
        assertEquals(1, SettingsParts.beside(0, right = true, count = 2)); assertNull(SettingsParts.beside(1, right = true, count = 2)); assertNull(SettingsParts.beside(0, right = false, count = 8)); assertEquals(6, SettingsParts.beside(7, right = false, count = 8))
        // The row answers to left and right itself, and the highlight does not leave it.
        val row = source("Settings.kt").substringAfter("private fun sideways(").substringBefore("\n}\n")
        assertTrue("Key.DirectionRight -> true; Key.DirectionLeft -> false" in row && "is SettingsParts.Control.Steps -> if (down && (if (right) control.more else control.less)) step(right)" in row)
        // The two numbers of the check for no new save.
        assertEquals(listOf(1, 2, 20, 20), listOf(1 to false, 1 to true, 19 to true, 20 to true).map { (now, up) -> SettingsParts.openingsAfter(now, up) })
        assertEquals(listOf(0, 1, 2, 4, 6, 8, 12, 16, 20, 24, 36, 48, 72), SettingsParts.HOURS)
        assertEquals(listOf(0, 0, 16, 72, 8), listOf(0 to false, 1 to false, 12 to true, 72 to true, 12 to false).map { (now, up) -> SettingsParts.hoursAfter(now, up) })
    }

    @Test
    fun `signed out, the app stays where it is and says that no server is connected`() {
        // Sign out forgets the server and nothing else, and only at the player's press, through the warning.
        val settings = source("Settings.kt")
        assertTrue("\"Sign out\" -> if (!store.paired) open(SettingsParts.SERVER_PAGE) else Warnings.ask(SettingsParts.SIGN_OUT) { kotlin.concurrent.thread { engine.disconnect(); tick++ } }" in settings)
        assertTrue("\"Reset app\" -> Warnings.ask(SettingsParts.RESET) { kotlin.concurrent.thread { engine.eraseEverything() } }" in settings)
        // Nothing in the app signs out or erases by itself: every call stands behind the warning.
        val app = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app").listFiles()!!.filter { it.extension == "kt" }
        val calls = app.flatMap { file -> file.readLines().filter { line -> Regex("\\.(disconnect|startOver|eraseEverything)\\(\\)").containsMatchIn(line) && "link.disconnect()" !in line && "connection.disconnect()" !in line }.map { file.name to it.trim() } }
        assertEquals(4, calls.size, calls.toString()); assertTrue(calls.all { (name, line) -> name in setOf("Settings.kt", "Setup.kt") && "Warnings.ask(" in line }, calls.toString())
        // Setup is not opened again for it: the app says "Not connected", and its one button connects a server.
        assertTrue("val needsSetup = remember(refresh) { !skipSetup && (!store.setupDone || !Engine.hasAllFilesAccess()) }" in source("MainActivity.kt"))
        assertEquals("server", BottomCards.route(BottomCards.first(BottomCards.Facts(server = false))!!)); assertEquals(SettingsParts.SERVER_PAGE, "server")
        // No password and no token is on a row.
        assertFalse(Regex("store\\.token|password", RegexOption.IGNORE_CASE).containsMatchIn(source("SettingsParts.kt") + settings.substringBefore("fun PairingScreen(")))
    }
}
