package io.github.anakin06labs.pixelrelay.app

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
    private val zone = java.time.ZoneId.of("UTC")
    private val day = 86_400_000L
    private fun source(name: String) = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/$name").readText().replace("\r\n", "\n")
    private fun told(said: String) = ActivityRows.of(1, said)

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
        assertEquals(Triple("Not downloaded", "Okami", "Not enough room"), row("Could not download Okami: Not enough storage space"))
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
    fun `a save that moved is told by its file's name and Save or Save state`() {
        val saves = mapOf("The Minish Cap (USA)" to "The Minish Cap (USA).srm")
        val states = mapOf(("Pokemon - LeafGreen Version (USA)" to "1") to "Pokemon - LeafGreen Version (USA).state1")
        fun line(said: String) = ActivityRows.line(told(said)!!, { saves[it] }, { game, slot -> states[game to slot] })
        assertEquals("The Minish Cap (USA).srm · Save", line("The Minish Cap (USA): uploaded")); assertEquals("The Minish Cap (USA).srm · Save", line("The Minish Cap (USA): earlier save restored"))
        assertEquals("Pokemon - LeafGreen Version (USA).state1 · Save state", line("Pokemon - LeafGreen Version (USA): state 1 uploaded"))
        // A file that is not known is not named: the type stands alone.
        assertEquals("Save", line("Other: newer save downloaded")); assertEquals("Save state", line("Other: state 2 downloaded"))
        // Every other row says what the log kept for it.
        assertEquals("It could not be reached", line("Offline. Will sync later.")); assertEquals("", line("ARMSX2 is off."))
    }

    @Test
    fun `Activity is by day, the newest first, and the same thing on end is one row with the time of the last`() {
        val now = 40 * day
        val log = listOf(now - 1 to "Game: uploaded", now - 2 to "Game: uploaded", now - 3 to "Game: uploaded", now - 4 to "Other: uploaded", now - 5 to "Game: uploaded", now - day - 10 to "Game: uploaded", now - 3 * day to "Setup finished.")
        val days = ActivityRows.days(log, ActivityRows.Show.ALL, now, zone)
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
        val days = ActivityRows.days(listOf(now - 29 * day to "Game: uploaded", now - 31 * day to "Game: uploaded"), ActivityRows.Show.ALL, now, zone)
        assertEquals(1, days.size, "a row older than thirty days is still there")
        assertEquals("10:40 PM", ActivityRows.time(22 * 3_600_000L + 40 * 60_000L, zone, java.util.Locale.US))
    }

    @Test
    fun `the four choices narrow the rows, and a row about an emulator or the server stands under All`() {
        assertEquals(listOf("All", "Saves", "Games", "Problems"), ActivityRows.Show.entries.map { it.word })
        val log = listOf(
            9L to "Game: uploaded", 8L to "Game: state 1 downloaded", 7L to "Game: earlier save restored", 6L to "Burnout: game downloaded (1.9 GB · ROMs/ps2).", 5L to "Burnout: game removed from this device.",
            4L to "Could not download Okami: Not enough storage space", 3L to "ARMSX2 is off.", 2L to "Connected to http://192.0.2.10:8080.", 1L to "Offline. Will sync later.",
        )
        fun words(show: ActivityRows.Show) = ActivityRows.days(log, show, 10, zone).flatMap { it.second }.map { it.told.kind.word }
        assertEquals(9, words(ActivityRows.Show.ALL).size)
        assertEquals(listOf("Uploaded", "Downloaded", "Restored"), words(ActivityRows.Show.SAVES))
        assertEquals(listOf("Game downloaded", "Game deleted", "Not downloaded"), words(ActivityRows.Show.GAMES))
        assertEquals(listOf("Not downloaded", "Not synced"), words(ActivityRows.Show.PROBLEMS))
        // A choice with no rows shows the one line, and the highlight then stands on the choices.
        assertEquals(emptyList(), ActivityRows.days(emptyList(), ActivityRows.Show.PROBLEMS, 10, zone)); assertEquals("show:Problems", ActivityRows.first(emptyList(), ActivityRows.Show.PROBLEMS))
        val page = source("Settings.kt").substringAfter("fun HistoryScreen(").substringBefore("\n}\n")
        assertTrue("Text(\"No activity\"" in page && "ShowChoices(show)" in page, "the choices are not always there, or the empty list says something else")
        // The choice is kept while the app stays open, and Activity opens on "All".
        assertTrue("sticky(\"activity:show\", ActivityRows.Show.ALL.name)" in page)
    }

    @Test
    fun `a row about a game or an emulator opens it, and no other row can be pressed`() {
        val here = mapOf("Game" to "game|@retroarch|gba/Game.gba"); val found = mapOf("ARMSX2" to "armsx2")
        fun route(said: String) = ActivityRows.route(told(said)!!, { here[it] }, { found[it] })
        assertEquals("game|@retroarch|gba/Game.gba", route("Game: uploaded")); assertEquals("emu|armsx2", route("ARMSX2 is off.")); assertEquals("emu|armsx2", route("ARMSX2 is on."))
        // A game that is no longer on the handheld, an emulator that is no longer found, the server.
        assertNull(route("Gone: uploaded")); assertNull(route("Burnout: game removed from this device.")); assertNull(route("PPSSPP is off.")); assertNull(route("Offline. Will sync later.")); assertNull(route("Connected to http://192.0.2.10:8080."))
        // No row has a button, and Activity has no Search and no View.
        val page = source("Settings.kt").substringAfter("private fun ActivityRow(").substringBefore("\nfun HistoryScreen(")
        assertFalse("PixelButton(" in page, "a row of Activity has a button")
        assertFalse("OnPad(" in source("Settings.kt").substringAfter("fun HistoryScreen(").substringBefore("\n}\n"), "Y or Select does something on Activity")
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
    fun `Settings opens on six rows, each with how it stands, and a mark only when it needs the player`() {
        val rows = SettingsParts.first(facts)
        assertEquals(listOf("Server", "Emulators", "Games", "Appearance", "Permissions", "More"), rows.map { it.name })
        assertEquals(listOf("192.0.2.10:8080", "10 found · App storage unlocked", "1 folder · 4,017 games", "Dark", "1 to allow", "Setup, sign out, about"), rows.map(::said))
        assertEquals(listOf(null, null, null, null, Sign.NEEDS, null), rows.map { it.mark }); assertTrue(rows.all { it.control == SettingsParts.Control.Arrow })
        // How each row stands when something is missing.
        val bare = SettingsParts.first(SettingsParts.Facts(paired = false, found = 0, dark = false)).associate { it.name to (said(it) to it.mark) }
        assertEquals("Not connected" to Sign.NEEDS, bare["Server"]); assertEquals("No emulators found" to null, bare["Emulators"]); assertEquals("No games folder" to null, bare["Games"])
        assertEquals("Light" to null, bare["Appearance"]); assertEquals("All allowed" to null, bare["Permissions"])
        val locked = SettingsParts.first(facts.copy(unlocked = false, folders = listOf(SettingsParts.Folder("ROMs", true, 4017), SettingsParts.Folder("Games", false, 212)), toAllow = SettingsParts.Permission.entries))
        assertEquals("10 found · App storage locked" to Sign.LOCKED, locked[1].let { said(it) to it.mark }); assertEquals("2 folders · 4,229 games", said(locked[2])); assertEquals("5 to allow", said(locked[4]))
        // With no emulator that keeps its saves in app storage, nothing is said of Unlock.
        assertEquals("3 found", said(SettingsParts.first(facts.copy(found = 3, appStorage = false))[1]))
        // A part opens with its first row highlighted, and B goes back to the row that was opened.
        val page = source("Settings.kt").substringAfter("fun SettingsScreen(").substringBefore("\n}\n")
        assertTrue("fun closePart() { place?.body = null; place?.ask = \"row:\$now\"; part = null }" in page && "BackHandler(enabled = now != null && shownNow) { closePart() }" in page)
        // Inside a part the bar has no tabs: Back with "Settings", and the part's name on the right.
        assertTrue("if (now == null) TopBar({ Section.SETTINGS }) else PageBar(\"Settings\", { closePart() }, right = { NamePiece(now) })" in page)
    }

    @Test
    fun `each part of Settings is its rows, each with its one control`() {
        fun rows(part: String, with: SettingsParts.Facts = facts) = SettingsParts.part(part, with)
        // Server: the address, the website, and the devices by name.
        val devices = listOf(SettingsParts.Device("Nova", "Today, 10:40 PM", false), SettingsParts.Device("Pocket Duo", "Today, 9:00 PM", true))
        val server = rows(SettingsParts.SERVER, facts.copy(devices = devices))
        assertEquals(listOf("Address" to "Change", "Website" to "Open", "Devices" to null), server.map { it.name to button(it) })
        assertEquals(listOf("192.0.2.10:8080", "Opens in the browser", "Nova · last save Today, 10:40 PM\nPocket Duo · this device"), server.map(::said))
        assertFalse(server[2].pressable); assertEquals("", said(rows(SettingsParts.SERVER)[2]), "devices are said before they are known")
        // With no server connected: one row, with the red mark and Connect.
        val none = rows(SettingsParts.SERVER, facts.copy(paired = false, address = null)).single()
        assertEquals(listOf("Address", "Not connected", "Connect"), listOf(none.name, said(none), button(none))); assertEquals(Sign.NEEDS, none.mark)
        // Emulators.
        val emulators = rows(SettingsParts.EMULATORS)
        assertEquals(listOf("App storage", "Save states", "Disko", "Earlier saves"), emulators.map { it.name })
        assertEquals(listOf("Unlocked", "On · all supported emulators", "On · while an emulator is open", "10 kept for each game"), emulators.map(::said))
        assertEquals(listOf(SettingsParts.Control.Button("Manage"), SettingsParts.Control.Switch(true), SettingsParts.Control.Switch(true), SettingsParts.Control.Steps(less = true, more = true)), emulators.map { it.control })
        val locked = rows(SettingsParts.EMULATORS, facts.copy(unlocked = false, statesOn = false, diskoOn = false))
        assertEquals(listOf("Locked by Android", "Unlock"), listOf(said(locked[0]), button(locked[0]))); assertEquals(Sign.LOCKED, locked[0].mark)
        assertEquals(listOf("Off", "Off"), locked.subList(1, 3).map(::said)); assertEquals(SettingsParts.Control.Switch(false), locked[1].control)
        // Games: a row for each folder, with where it is; then "Add folder". A folder is taken away in the folder browser, never by a row.
        val two = rows(SettingsParts.GAMES, facts.copy(folders = listOf(SettingsParts.Folder("ROMs", true, 4017), SettingsParts.Folder("Games", false, 212))))
        assertEquals(listOf("Games folder" to "Change", "Games folder" to "Change", "Add folder" to "Choose"), two.map { it.name to button(it) })
        assertEquals(listOf("ROMs · 4,017 games", "Games · 212 games", ""), two.map(::said)); assertEquals(listOf(PxIcon.Card, PxIcon.Handheld), two.take(2).map { it.says.single().storage })
        assertEquals(2, two.take(2).map { it.id }.toSet().size)
        val noFolder = rows(SettingsParts.GAMES, facts.copy(folders = emptyList())).single()
        assertEquals(listOf("Games folder", "No games folder", "Choose"), listOf(noFolder.name, said(noFolder), button(noFolder)))
        // "Set up game library" stands last, once the page it opens is there to be opened by itself: no row pretends.
        val library = rows(SettingsParts.GAMES, facts.copy(library = true)).last()
        assertEquals(listOf("Set up game library", "Move games over the cable", "Open"), listOf(library.name, said(library), button(library)))
        assertEquals(SettingsParts.libraryPage() != null, rows(SettingsParts.GAMES, facts.copy(library = SettingsParts.libraryPage() != null)).any { it.name == "Set up game library" })
        // Appearance: two choices side by side, and eight colors.
        val look = rows(SettingsParts.APPEARANCE, facts.copy(dark = false, color = 3))
        assertEquals(listOf(SettingsParts.Control.Choice(listOf("Dark", "Light"), 1), SettingsParts.Control.Colors(3)), look.map { it.control }); assertEquals(listOf("Theme", "Color"), look.map { it.name })
        assertEquals(8, Px.Accents.size)
        // More.
        val more = rows(SettingsParts.MORE)
        assertEquals(listOf("Setup" to "Open", "Sign out" to "Sign out", "Erase everything" to "Erase", "About" to "Open"), more.map { it.name to button(it) })
        assertEquals(listOf("Run it again. Nothing is erased", "Saves, games and earlier saves stay", "Saves and games stay", "PixelRelay 0.9 · logs, developer tools"), more.map(::said))
        // About: the name with the version, the license, the logs, the developer tools.
        val about = SettingsParts.about("0.9")
        assertEquals(listOf("PixelRelay" to null, "License" to null, "Logs" to "Share", "Developer tools" to "Open"), about.map { it.name to button(it) })
        assertEquals(listOf("Version 0.9", "GNU GPL version 3", "", ""), about.map(::said))
        // Every button is at most two words.
        val all = SettingsParts.PARTS.flatMap { rows(it) } + none + locked + two + library + about + SettingsParts.developer(SettingsParts.Tools(edge = true))
        for (word in all.mapNotNull(::button)) assertTrue(word.matches(Regex("[A-Z][a-z]+( [a-z]+)?")), word)
    }

    @Test
    fun `only what is still to allow is listed under Permissions, in the words of setup`() {
        val all = SettingsParts.part(SettingsParts.PERMISSIONS, facts.copy(toAllow = SettingsParts.Permission.entries.reversed()))
        assertEquals(
            listOf("Files" to "Read saves and games", "Background" to "Sync while you play", "Notifications" to "When a save needs you", "Over other apps" to "Disko, while an emulator is open", "Usage access" to "Sync as soon as you close a game"),
            all.map { it.name to said(it) },
        )
        assertTrue(all.all { it.mark == Sign.NEEDS && button(it) == "Allow" })
        assertEquals(listOf("Usage access"), SettingsParts.part(SettingsParts.PERMISSIONS, facts).map { it.name })
        val none = SettingsParts.part(SettingsParts.PERMISSIONS, facts.copy(toAllow = emptyList())).single()
        assertEquals("All allowed", none.name); assertNull(none.mark); assertFalse(none.pressable)
    }

    @Test
    fun `left is minus and right is plus, and a number stops at its end`() {
        // Earlier saves: one of four numbers.
        assertEquals(listOf(5, 10, 20, 50), SettingsParts.KEPT)
        assertEquals(listOf(10, 20, 50, 50), SettingsParts.KEPT.map { SettingsParts.keptAfter(it, up = true) }); assertEquals(listOf(5, 5, 10, 20), SettingsParts.KEPT.map { SettingsParts.keptAfter(it, up = false) })
        fun steps(kept: Int) = SettingsParts.part(SettingsParts.EMULATORS, facts.copy(kept = kept)).last().control
        assertEquals(SettingsParts.Control.Steps(less = false, more = true), steps(5)); assertEquals(SettingsParts.Control.Steps(less = true, more = false), steps(50))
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
    fun `Developer tools is a page of six rows, and one more in a test build`() {
        val rows = SettingsParts.developer(SettingsParts.Tools())
        assertEquals(listOf("Detailed logging", "No new save: openings", "No new save: hours apart", "Mascot", "Setup", "Test crash"), rows.map { it.name })
        assertEquals(listOf("Off · for an hour", "5 in a row", "12 hours", "Every state", "Run setup again. No data is erased", "Closes the app"), rows.map(::said))
        assertEquals(listOf(null, null, null, "Open", "Open", "Crash"), rows.map(::button)); assertEquals(SettingsParts.Control.Switch(false), rows[0].control)
        val other = SettingsParts.developer(SettingsParts.Tools(detailed = true, minutesLeft = 42, openings = 3, hours = 4))
        assertEquals(listOf("On · 42 min left", "3 in a row · usually 5", "4 hours · usually 12"), other.take(3).map(::said))
        assertEquals(listOf("Every opening · usually 12", "1 hour · usually 12"), listOf(0, 1).map { said(SettingsParts.developer(SettingsParts.Tools(hours = it))[2]) })
        assertEquals(SettingsParts.Control.Steps(less = false, more = true), SettingsParts.developer(SettingsParts.Tools(openings = 1, hours = 0))[1].control)
        assertEquals(SettingsParts.Control.Steps(less = true, more = false), SettingsParts.developer(SettingsParts.Tools(hours = 72))[2].control)
        // In a test build one more row stands first.
        val test = SettingsParts.developer(SettingsParts.Tools(edge = true))
        assertEquals(7, test.size); assertEquals(listOf("Disko at the edge", "Not shown", "Show"), test.first().let { listOf(it.name, said(it), button(it)) })
        // It is a page of its own, opened from About, and "Test crash" closes the app at the one press: it does not ask first.
        val page = source("About.kt").substringAfter("fun DeveloperScreen(").substringBefore("\n}\n")
        assertTrue("\"Test crash\" -> throw IllegalStateException(" in page && "Warnings.ask" !in page && "PageBar(\"Settings\", back, right = { NamePiece(\"Developer tools\") })" in page)
        assertTrue("\"developer\" -> DeveloperScreen(" in source("MainActivity.kt") && "\"Developer tools\" -> open(SettingsParts.TOOLS_PAGE)" in source("About.kt"))
        // The Mascot page shows Disko's seven looks in their order, five in a row on the wide screen and four on the nearly square one.
        assertEquals(listOf("Playing", "Syncing", "Carrying", "Done", "Decision needed", "Asleep", "Happy"), SettingsParts.LOOKS.map { it.second }); assertEquals(7, SettingsParts.LOOKS.map { it.first }.toSet().size)
        val mascot = source("About.kt").substringAfter("fun MascotsScreen(")
        assertTrue("HomePage.across(maxWidth.value, maxHeight.value)" in mascot && "PageBar(\"Developer tools\", back, right = { NamePiece(\"Mascot\") })" in mascot && "clickable" !in mascot)
    }

    @Test
    fun `signed out, the app stays where it is and says that no server is connected`() {
        // Sign out forgets the server and nothing else, and only at the player's press, through the warning.
        val settings = source("Settings.kt")
        assertTrue("\"Sign out\" -> Warnings.ask(SettingsParts.SIGN_OUT) { kotlin.concurrent.thread { engine.disconnect(); tick++ } }" in settings)
        assertTrue("\"Erase everything\" -> Warnings.ask(SettingsParts.ERASE) { kotlin.concurrent.thread { engine.eraseEverything() } }" in settings)
        // Nothing in the app signs out or erases by itself: every call stands behind the warning.
        val app = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app").listFiles()!!.filter { it.extension == "kt" }
        val calls = app.flatMap { file -> file.readLines().filter { line -> Regex("\\.(disconnect|startOver|eraseEverything)\\(\\)").containsMatchIn(line) && "link.disconnect()" !in line && "connection.disconnect()" !in line }.map { file.name to it.trim() } }
        assertEquals(2, calls.size, calls.toString()); assertTrue(calls.all { (name, line) -> name == "Settings.kt" && "Warnings.ask(" in line }, calls.toString())
        // Setup is not opened again for it: the app says "Not connected", and its one button connects a server.
        assertTrue("val needsSetup = remember(refresh) { !skipSetup && (!store.setupDone || !Engine.hasAllFilesAccess()) }" in source("MainActivity.kt"))
        assertEquals("server", BottomCards.route(BottomCards.first(BottomCards.Facts(server = false))!!)); assertEquals(SettingsParts.SERVER_PAGE, "server")
        // No password and no token is on a row.
        assertFalse(Regex("store\\.token|password", RegexOption.IGNORE_CASE).containsMatchIn(source("SettingsParts.kt") + settings.substringBefore("fun PairingScreen(")))
    }

    @Test
    fun `every row of Settings and of Activity keeps one chain of modifiers, and has its place for the controller`() {
        val settings = source("Settings.kt")
        for ((name, id) in listOf("internal fun SetRow(" to "Modifier.place(\"row:\$id\")", "private fun ActivityRow(" to "Modifier.place(row.id)", "private fun ShowChoices(" to "Modifier.place(ActivityRows.choiceId(one))")) {
            val body = settings.substringAfter(name).substringBefore("\n}\n")
            assertTrue(id in body, "$name has no place")
            assertFalse(".then(if" in body, "$name adds or drops a modifier with its state: the highlight is lost")
        }
        // No id is one of the bar's: the frame leads "down" from the bar to the page's first thing.
        for (id in listOf("row:Server", ActivityRows.choiceId(ActivityRows.Show.ALL), ActivityRows.Row(ActivityRows.Told(1, ActivityRows.Kind.UPLOADED, "Game"), 1).id)) assertFalse(inBar(id) || id.startsWith("tab:"), id)
        assertTrue("place?.first = first?.let { \"row:\$it\" }" in settings && "place?.first = first" in settings.substringAfter("fun HistoryScreen("))
        // The rows scroll under the floating pieces and keep room for the bottom card.
        assertTrue("UnderPieces(top = BarHeight + CardGap, bottom = foot)" in settings.substringAfter("internal fun RowsUnderBar(") && "UnderPieces(top = BarHeight + ChoiceHeight + CardGap, bottom = foot)" in settings)
        assertTrue(Sections.UNDER_CARD.containsAll(listOf("history", "settings")))
    }
}
