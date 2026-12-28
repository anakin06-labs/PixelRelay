package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.LocalGame
import io.github.anakin06labs.pixelrelay.core.RemoteRom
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
 * Setup's six steps and the Unlock page (PR-SETUP-1, PR-SETUP-2), as what each page says and does: its rows, its strip,
 * Disko's line, its main button and where the highlight stands. The pages only draw what is checked here. Each test is
 * named for what it proves; see docs/REQUIREMENTS.md and the UXR guide's chapters on setup.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SetupRulesTest {
    private fun source(name: String) = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/$name").readText().replace("\r\n", "\n")
    private fun part(file: String, signature: String) = source(file).substringAfter(signature).substringBefore("\n}\n")

    /** Every piece of text written between quotes in a file, with the comments left out. */
    private fun quoted(file: String): List<String> = source(file).lines().filter { it.trim().let { line -> !line.startsWith("//") && !line.startsWith("*") && !line.startsWith("/*") } }
        .flatMap { line -> Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(line).map { it.groupValues[1] }.toList() }

    /** Everything that runs by itself on a page: what each LaunchedEffect holds between its braces. */
    private fun effects(text: String): List<String> = Regex("LaunchedEffect\\(").findAll(text).map { hit ->
        var at = hit.range.last + 1; var depth = 1
        while (depth > 0) { when (text[at]) { '(' -> depth++; ')' -> depth-- }; at++ }
        val open = text.indexOf('{', at); var end = open + 1; depth = 1
        while (depth > 0) { when (text[end]) { '{' -> depth++; '}' -> depth-- }; end++ }
        text.substring(open, end)
    }.toList()

    private fun here(system: String, name: String, bytes: Long = 1L shl 20) = LibraryGame(system, name, LocalGame(system, "$name.bin", "/storage/emulated/0/ROMs/$system/$name.bin", bytes), null)
    private fun both(system: String, name: String) = LibraryGame(system, name, LocalGame(system, "$name.bin", "/storage/emulated/0/ROMs/$system/$name.bin", 1L shl 20), RemoteRom(name.hashCode().toLong(), system, name, "$name.bin", 1L shl 20))
    private fun there(system: String, name: String, bytes: Long = 1L shl 20) = LibraryGame(system, name, null, RemoteRom(name.hashCode().toLong(), system, name, "$name.bin", bytes))

    // ---- PR-SETUP-1, the six steps ----

    @Test
    fun `setup has six steps in one order, and its counter says the step of six`() {
        assertEquals(listOf("Welcome", "Access", "Server", "Set up game library", "Appearance", "Your saves"), SetupSteps.NAMES)
        assertEquals(listOf(0, 1, 2, 3, 4, 5), listOf(SetupSteps.WELCOME, SetupSteps.ACCESS, SetupSteps.SERVER, SetupSteps.LIBRARY, SetupSteps.LOOK, SetupSteps.SAVES))
        assertEquals(6, SetupSteps.COUNT); assertEquals(6, SETUP_STEPS)
        assertEquals(listOf("1 of 6", "2 of 6", "3 of 6", "4 of 6", "5 of 6", "6 of 6"), (0..5).map(SetupSteps::counter))
        // Six dots beside it: the steps passed, the step in hand, the steps to come.
        assertEquals(listOf(SetupSteps.Dot.PASSED, SetupSteps.Dot.PASSED, SetupSteps.Dot.IN_HAND, SetupSteps.Dot.TO_COME, SetupSteps.Dot.TO_COME, SetupSteps.Dot.TO_COME), SetupSteps.dots(SetupSteps.SERVER))
        // Forward and back go one step, and nothing goes past the ends: no step is passed over, whatever is known already.
        assertEquals(listOf(1, 2, 3, 4, 5, 5), (0..5).map(SetupSteps::after)); assertEquals(listOf(0, 0, 1, 2, 3, 4), (0..5).map(SetupSteps::before))
        // The page draws them in that order, and the counter is written as the step "of" six.
        val setup = part("Setup.kt", "fun Onboarding(")
        val order = listOf("SetupSteps.WELCOME -> Welcome(", "SetupSteps.ACCESS -> AccessPage(", "SetupSteps.SERVER -> ServerPage(", "SetupSteps.LIBRARY -> LibraryPage(", "SetupSteps.LOOK -> LookPage(", "else -> SavesPage(").map { setup.indexOf(it) }
        assertTrue(order.all { it >= 0 } && order == order.sorted(), "the six steps are not drawn in their order: $order")
        assertTrue("Text(\"\$step of \$of\"" in source("Stage.kt"))
        // The headings, in capitals, and the line under each.
        assertEquals(listOf("ACCESS", "ROMM SERVER", "SET UP GAME LIBRARY", "APPEARANCE", "YOUR SAVES"), listOf(AccessStep.HEADING, ServerStep.HEADING, LibraryStep.HEADING, LookStep.HEADING, SavesStep.HEADING))
        assertEquals(listOf("Where your saves and games are kept", "This handheld's games, against your server", "Both can be changed later in Settings"), listOf(ServerStep.LINE, LibraryStep.LINE, LookStep.LINE))
    }

    @Test
    fun `setup begins at Welcome, and an app that lost its file access or its server opens at the step that gives it back`() {
        // The first time, and opened again from Settings, which marks setup as not done.
        assertEquals(SetupSteps.WELCOME, SetupSteps.opensAt(wasDone = false, files = false, background = false, paired = false))
        assertEquals(SetupSteps.WELCOME, SetupSteps.opensAt(wasDone = false, files = true, background = true, paired = true))
        // Set up before, and something the app cannot work without is gone.
        assertEquals(SetupSteps.ACCESS, SetupSteps.opensAt(wasDone = true, files = false, background = true, paired = true))
        assertEquals(SetupSteps.SERVER, SetupSteps.opensAt(wasDone = true, files = true, background = true, paired = false))
        // Opened again from Settings, B on Welcome leads back there. The first time, and with no server, it does nothing.
        assertTrue(SetupSteps.again(finishedOnce = true, done = false, paired = true, files = true))
        assertFalse(SetupSteps.again(finishedOnce = false, done = false, paired = true, files = true)); assertFalse(SetupSteps.again(finishedOnce = true, done = false, paired = false, files = true))
        val welcome = part("Setup.kt", "private fun Welcome(")
        assertTrue("BackHandler { if (again) toSettings() }" in welcome, "B on Welcome leaves the app, or does something the first time")
        assertFalse("\"Back\"" in welcome, "Welcome has a Back button")
        // Welcome has one state: its words, and "Start" lit with the highlight on it from the moment the page opens.
        assertEquals("PIXELRELAY", WelcomeStep.NAME); assertEquals("Your save follows you.", WelcomeStep.LINE); assertEquals("I'm Disko.", WelcomeStep.DISKO)
        assertEquals(listOf("1" to "YOU SAVE", "2" to "IT'S KEPT SAFE", "3" to "READY WHEN YOU ARE"), WelcomeStep.LABELS); assertEquals(Main("Start", true), WelcomeStep.MAIN)
        assertTrue("FootButton(WelcomeStep.MAIN.text, start, focus = Unit)" in welcome)
    }

    // ---- PR-SETUP-1.8, Access ----

    @Test
    fun `Access has two required rows and three recommended ones, each with what it is for and Disko's line before and after`() {
        assertEquals(listOf("Files" to "Read saves and games", "Background" to "Sync while you play"), AccessStep.rows.filter { it.needed }.map { it.name to it.line })
        assertEquals(listOf("Notifications" to "When a save needs you", "Over other apps" to "Disko, while an emulator is open", "Usage access" to "Sync as soon as you close a game"), AccessStep.rows.filter { !it.needed }.map { it.name to it.line })
        assertEquals("Required", AccessStep.label(true)); assertEquals("Recommended", AccessStep.label(false))
        // Each row has its own icon.
        assertEquals(5, AccessStep.rows.map { it.icon }.toSet().size)
        // One wording before the row is allowed and one after, so each permission is explained as the player reaches it.
        val lines = AccessStep.rows.indices.map { AccessStep.says(it, false).second to AccessStep.says(it, true).second }
        assertEquals(listOf(
            "It's locked. I can't see your saves." to "Open. I can see your saves.",
            "I fall asleep when your game starts." to "I'll stay up.",
            "I wave, and nobody sees." to "I'll send you a note.",
            "I'm stuck behind your game." to "I'll peek over the edge.",
            "You stop, and I can't tell." to "You stop, and I'm off.",
        ), lines)
        // A row that is not allowed yet has "Allow"; one that is allowed has its tick and no button.
        assertEquals("Allow", AccessStep.button(false)); assertNull(AccessStep.button(true))
        // Unlock is not on this page, nor USB debugging, and no folder is chosen on it.
        val page = part("Setup.kt", "private fun AccessPage(")
        for (other in listOf("Unlock", "unlock", "USB", "folder", "SetupStrip(")) assertFalse(other in page, "$other is on the Access page")
    }

    @Test
    fun `on Access the highlight starts on the first open row, moves on as a row ticks itself, and Next lights up with the two required rows`() {
        val none = listOf(false, false, false, false, false)
        assertEquals(0, AccessStep.first(none)); assertEquals(1, AccessStep.first(listOf(true, false, false, false, false)))
        // The rows under "Recommended" are open rows too: the first of them, once the required two are ticked.
        assertEquals(2, AccessStep.first(listOf(true, true, false, false, false)))
        // With every row ticked the highlight is on "Next".
        assertNull(AccessStep.first(listOf(true, true, true, true, true)))
        // A row ticks itself: the highlight moves to the next row still open, and to "Next" when none is.
        assertEquals(1, AccessStep.afterTick(listOf(true, false, false, false, false), 0))
        assertEquals(3, AccessStep.afterTick(listOf(true, true, true, false, false), 2))
        assertEquals(2, AccessStep.afterTick(listOf(true, true, false, true, true), 4)); assertNull(AccessStep.afterTick(listOf(true, true, true, true, true), 4))
        // "Next" is dim while a required row is open, and lit with both ticked, whatever the recommended ones are.
        assertEquals(Main("Next", false), AccessStep.main(none)); assertEquals(Main("Next", false), AccessStep.main(listOf(true, false, true, true, true)))
        assertEquals(Main("Next", true), AccessStep.main(listOf(true, true, false, false, false)))
        // The page asks for the highlight where the logic says, and Disko's line follows the row it is on.
        val page = part("Setup.kt", "private fun AccessPage(")
        assertTrue("AccessStep.first(given)" in page && "AccessStep.afterTick(given, ticked)" in page && "onFocus = { at = i }" in page && "AccessStep.says(shown, given[shown])" in page)
    }

    // ---- PR-SETUP-1.2, PR-SETUP-1.7, the server ----

    @Test
    fun `the server step says how its search stands, lists the servers found newest first, and its Next is dim until a server is connected`() {
        assertEquals(Strip("Searching the network", bar = true), ServerStep.strip(searching = true, found = 0))
        // While the search still runs the strip stays, also with a server already listed.
        assertEquals(Strip("Searching the network", bar = true), ServerStep.strip(searching = true, found = 1))
        assertEquals(Strip("No server found"), ServerStep.strip(false, 0)); assertEquals(Strip("Found 1 server"), ServerStep.strip(false, 1)); assertEquals(Strip("Found 2 servers"), ServerStep.strip(false, 2))
        // A found server's row: its address and version, and "Connect". The newest first.
        val old = FoundServer("http://192.0.2.24:8080", "5.4.0"); val new = FoundServer("http://192.0.2.10:8080", "5.5.2"); val fresh = FoundServer("http://192.0.2.30:8080", "5.10.0", fresh = true)
        assertEquals("192.0.2.10:8080 · RomM 5.5.2", ServerStep.line(new)); assertEquals("Connect", ServerStep.button(new))
        assertEquals(listOf(new, old), ServerStep.ordered(listOf(old, new))); assertEquals(listOf(fresh, new, old), ServerStep.ordered(listOf(old, fresh, new)))
        // One that has no account yet keeps its address and version, says so, and has no button. The highlight does not stand on it.
        assertNull(ServerStep.button(fresh)); assertEquals("Make your account on the PC", ServerStep.NO_ACCOUNT)
        assertNull(ServerStep.highlight(listOf(fresh))); assertNull(ServerStep.highlight(emptyList())); assertEquals(1, ServerStep.highlight(listOf(fresh, new))); assertEquals(0, ServerStep.highlight(listOf(new, old)))
        // The two cards, with their words.
        assertEquals(listOf("I HAVE A SERVER", "Enter the server address", "Type", "I NEED A SERVER", "On your Windows PC", "Set up"), listOf(ServerStep.HAVE, ServerStep.HAVE_LINE, ServerStep.HAVE_BUTTON, ServerStep.NEED, ServerStep.NEED_LINE, ServerStep.NEED_BUTTON))
        // The step is left forward by "Next" alone, and "Next" is dim on every page but the one that says "Connected".
        for (page in listOf(ServerStep.Page.FIRST, ServerStep.Page.CODE)) assertEquals(Main("Next", false), ServerStep.main(page))
        assertEquals(Main("Next", true), ServerStep.main(ServerStep.Page.CONNECTED))
        // Typing: the main button is "Connect", dim while the field is empty.
        assertEquals(Main("Connect", false), ServerStep.main(ServerStep.Page.TYPING, "")); assertEquals(Main("Connect", true), ServerStep.main(ServerStep.Page.TYPING, "192.0.2.10:8080"))
        assertEquals("Server address", ServerStep.FIELD); assertEquals("Server not found", ServerStep.NOT_FOUND)
        // What Disko says.
        assertEquals("Where's your server?", ServerStep.disko(ServerStep.Page.FIRST, 0).second); assertEquals("Found it.", ServerStep.disko(ServerStep.Page.FIRST, 1).second)
        assertEquals("Where's your server?", ServerStep.disko(ServerStep.Page.TYPING, 1).second); assertEquals("Connected.", ServerStep.disko(ServerStep.Page.CONNECTED).second)
        // A connected server is shown at once and is not changed from this step: its row has no button.
        assertEquals(ServerStep.Page.CONNECTED, ServerStep.page(paired = true, code = true, lapsed = false, typing = true, helper = true))
        val connected = part("Setup.kt", "private fun ServerPage(").lines().single { "ServerStep.Page.CONNECTED -> SetupRow(" in it }
        assertTrue("sign = Sign.SYNCED" in connected && "button" !in connected && "onClick" !in connected)
    }

    @Test
    fun `the code is approved in the browser, and a code that was refused or ran out has its own row with Try again`() {
        assertEquals("Approve this code", ServerStep.APPROVE); assertEquals("Open", ServerStep.OPEN); assertEquals("Server", ServerStep.SERVER)
        assertEquals("Code refused", ServerStep.ended(refused = true)); assertEquals("Code expired", ServerStep.ended(refused = false)); assertEquals("Try again", ServerStep.AGAIN)
        assertEquals("Approve this code.", ServerStep.disko(ServerStep.Page.CODE).second)
        assertEquals("Refused. Try again?", ServerStep.disko(ServerStep.Page.CODE, lapsed = "Code refused").second); assertEquals("Too late. Try again?", ServerStep.disko(ServerStep.Page.CODE, lapsed = "Code expired").second)
        // The code's page stays while the code has lapsed, and B leads back to the first page of the step.
        assertEquals(ServerStep.Page.CODE, ServerStep.page(paired = false, code = false, lapsed = true, typing = false, helper = false))
        val page = part("Setup.kt", "private fun ServerPage(")
        // "Open" opens the server's own page in the browser. The app asks for no user name and no password, and shows no page of the server.
        assertTrue("Intent(Intent.ACTION_VIEW, Uri.parse(current.approvalUrl))" in page)
        for (never in listOf("password", "Password", "WebView", "QrCode(")) assertFalse(never in page, "$never is on the code's page")
        // The row of a lapsed code carries the red mark and shows no code.
        val lapsed = page.lines().single { "button = ServerStep.AGAIN" in it }
        assertTrue("sign = Sign.NEEDS" in lapsed && "code =" !in lapsed)
        // Approved: the page does not go on by itself. It is drawn again, and "Next" lights up for the player to press.
        assertTrue("if (current != null && link.awaitApproval(current)) changed()" in page)
        assertFalse(Regex("awaitApproval\\(current\\)\\) (next|forward)").containsMatchIn(page))
    }

    // ---- PR-SETUP-4, I need a server ----

    @Test
    fun `the helper's page waits for the server to appear, and Continue lights up only when it is found`() {
        assertEquals("Set up on your own Windows PC", HelperPage.LINE); assertEquals("PixelRelay Helper", HelperPage.CARD)
        // The card's three states, and any other reason with "Retry".
        assertEquals(HelperPage.Card("Downloading", bar = true), HelperPage.card(HelperFetch.State.Fetching))
        assertEquals(HelperPage.Card("No internet", button = "Retry"), HelperPage.card(HelperFetch.State.NoInternet))
        assertEquals(HelperPage.Card("Internal shared storage", sign = Sign.SYNCED), HelperPage.card(HelperFetch.State.Fetched))
        assertEquals(HelperPage.Card("No room on this handheld", button = "Retry"), HelperPage.card(HelperFetch.State.Failed("No room on this handheld")))
        // The four numbered steps appear when the helper is in the handheld's storage, and not before: until then they would not be true.
        assertEquals(listOf("Connect this handheld to your PC", "On the PC, open this handheld in File Explorer", "Copy PixelRelay-Helper from Internal shared storage to the desktop", "Run PixelRelay-Helper"), HelperPage.steps(HelperFetch.State.Fetched))
        for (state in listOf(null, HelperFetch.State.Fetching, HelperFetch.State.NoInternet)) assertEquals(emptyList(), HelperPage.steps(state))
        // One strip waits for the server. When the app sees it, the strip changes and "Continue" lights up: two things, and no more.
        assertEquals(Strip("Waiting for your server", bar = true), HelperPage.strip(HelperFetch.State.Fetched, found = false))
        assertEquals(Strip("Server found", sign = Sign.SYNCED), HelperPage.strip(HelperFetch.State.Fetched, found = true))
        assertNull(HelperPage.strip(HelperFetch.State.Fetching, false)); assertNull(HelperPage.strip(HelperFetch.State.NoInternet, false))
        assertEquals(Main("Continue", false), HelperPage.main(false)); assertEquals(Main("Continue", true), HelperPage.main(true))
        // What Disko says.
        assertEquals("One moment. Fetching my helper.", HelperPage.disko(HelperFetch.State.Fetching, false).second); assertEquals("I can't reach the internet.", HelperPage.disko(HelperFetch.State.NoInternet, false).second)
        assertEquals("I'll set one up with you.", HelperPage.disko(HelperFetch.State.Fetched, false).second); assertEquals("There it is. You can unplug me.", HelperPage.disko(HelperFetch.State.Fetched, true).second)
        // The app carries no copy of the helper. What fetches it is given as the app starts; without it the card says where the
        // installer is fetched on the PC, claims nothing about the handheld's storage, and the page still waits for the server.
        assertTrue("if (HelperPage.fetch == null) HelperPage.fetch = HelperFetcher(" in source("GameLibrary.kt") && "CableLink.install(this, engine)" in source("MainActivity.kt"))
        assertEquals(HelperPage.Card(ServerGuideWords.GET, address = ServerGuideWords.ADDRESS), HelperPage.card(null))
        assertEquals(Strip("Waiting for your server", bar = true), HelperPage.strip(null, false)); assertEquals("I'll set one up with you.", HelperPage.disko(null, false).second)
        // "Continue" goes back to the first page of the step, where the new server is already found. It does not connect by itself.
        val page = part("Setup.kt", "private fun ServerPage(")
        assertTrue("ServerStep.Page.HELPER -> session.helper = false" in page)
        // USB debugging is not asked for on this page.
        assertFalse("usbDebugging" in page || "USB" in page)
    }

    // ---- PR-SETUP-3, set up game library ----

    @Test
    fun `the game library step reads, compares and states three numbers, and can be passed with nothing moved`() {
        val games = listOf(both("gba", "A"), both("gba", "B"), here("gba", "C"), there("nds", "D"), there("nds", "E"), there("psx", "F"))
        val numbers = LibraryStep.numbers(games)
        assertEquals(listOf(3, 2, 1, 3), listOf(numbers.here, numbers.both, numbers.upload, numbers.download))
        // The strip: reading, comparing, and then the number of games on this handheld.
        assertEquals(Strip("Reading", bar = true), LibraryStep.strip(LibraryStep.Phase.READING, 0, null))
        assertEquals(Strip("Reading", count = "1,218 games", bar = true), LibraryStep.strip(LibraryStep.Phase.READING, 0, 1218))
        assertEquals(Strip("2,214 games on this handheld", bar = true), LibraryStep.strip(LibraryStep.Phase.COMPARING, 0, 2214))
        assertEquals(Strip("2,214 games on this handheld"), LibraryStep.strip(LibraryStep.Phase.ROWS, 2214, null)); assertEquals(Strip("1 game on this handheld"), LibraryStep.strip(LibraryStep.Phase.ROWS, 1, null))
        assertEquals(Strip("No games folder found"), LibraryStep.strip(LibraryStep.Phase.NO_FOLDER, 0, null))
        assertEquals(Strip("Server not reached", button = "Retry"), LibraryStep.strip(LibraryStep.Phase.NOT_REACHED, 0, null))
        // The rows, in three groups.
        assertEquals(listOf("On this handheld", "In order", "To move"), listOf(LibraryStep.HERE, LibraryStep.IN_ORDER, LibraryStep.TO_MOVE))
        assertEquals("ROMs", LibraryStep.folderName("/storage/1A2B-3C4D/ROMs")); assertEquals("SD card/ROMs", LibraryStep.place("/storage/1A2B-3C4D/ROMs")); assertEquals("Internal storage/ROMs", LibraryStep.place("/storage/emulated/0/ROMs"))
        assertEquals("On both", LibraryStep.BOTH); assertEquals("1,939 games", LibraryStep.both(1939))
        assertEquals("275 missing on server", LibraryStep.upload(275)); assertEquals("1,133 on server only", LibraryStep.download(1133))
        // A row that has nothing to move stays in its place and says so.
        assertEquals("Nothing to upload", LibraryStep.upload(0)); assertEquals("Nothing to download", LibraryStep.download(0))
        // "Next" is dim while the page reads and compares, and lit on every other page: the step can be passed with nothing moved.
        for (phase in listOf(LibraryStep.Phase.READING, LibraryStep.Phase.COMPARING)) assertEquals(Main("Next", false), LibraryStep.main(phase, chosen = false, mover = false, inSetup = true))
        for (phase in listOf(LibraryStep.Phase.NO_FOLDER, LibraryStep.Phase.NOT_REACHED, LibraryStep.Phase.ROWS)) assertEquals(Main("Next", true), LibraryStep.main(phase, chosen = false, mover = false, inSetup = true))
        // No games folder: the one row to settle is highlighted, with "Choose". Server not reached: the highlight is on "Next".
        assertEquals(listOf("Games folder", "Not chosen", "Choose"), listOf(LibraryStep.FOLDER, LibraryStep.NOT_CHOSEN, LibraryStep.CHOOSE))
        assertEquals(LibraryStep.At.FOLDER, LibraryStep.highlight(LibraryStep.Phase.NO_FOLDER, null, false, false, true)); assertEquals(LibraryStep.At.MAIN, LibraryStep.highlight(LibraryStep.Phase.NOT_REACHED, null, false, false, true))
        // What Disko says.
        assertEquals(listOf("Reading your games.", "Where are your games?", "Comparing with your server.", "I can't reach your server.", "Here's where your games stand.", "Which console are these for?"), LibraryStep.Phase.entries.map { LibraryStep.disko(it).second })
        // Opened from Settings the page has no "Next": with nothing chosen it has no main button, and Back is the one button at the foot.
        assertNull(LibraryStep.main(LibraryStep.Phase.ROWS, chosen = false, mover = false, inSetup = false))
        // No page before it asks for a games folder, and the page uploads and downloads nothing itself.
        val page = part("Setup.kt", "private fun LibraryPage(")
        for (never in listOf("library.download(", "upload(games", "moveGames")) assertFalse(never in page, "$never on the game library page")
        assertFalse("FoldersScreen(" in part("Setup.kt", "fun Onboarding(").substringAfter("when (index)"), "a step asks for the games folder")
    }

    @Test
    fun `the rows under To move have Choose, then Change and Move games, and nothing to press where nothing can move games`() {
        // What writes the package is given as the app starts. Without it a row has nothing to press, and "Move games" is not offered.
        assertTrue("if (LibraryStep.mover == null) LibraryStep.mover = CableMover(" in source("GameLibrary.kt"))
        for (count in listOf(0, 275)) for (chosen in listOf(false, true)) assertNull(LibraryStep.button(count, chosen, mover = false))
        assertEquals(Main("Next", true), LibraryStep.main(LibraryStep.Phase.ROWS, chosen = true, mover = false, inSetup = true))
        val numbers = LibraryStep.Numbers(2214, 1939, 275, 1133)
        // With nothing to press on the rows, the highlight is on "Next".
        assertEquals(LibraryStep.At.MAIN, LibraryStep.highlight(LibraryStep.Phase.ROWS, numbers, false, mover = false, inSetup = true))
        // Once games were moved, what was not chosen is not offered again on that visit.
        assertTrue("val mover = LibraryStep.mover != null && moved == null" in part("Setup.kt", "private fun LibraryPage("))
        // With something that moves games: "Choose" on a row that has games, none on one that has not, "Change" once something is chosen, and then "Move games".
        assertEquals("Choose", LibraryStep.button(275, false, mover = true)); assertNull(LibraryStep.button(0, false, mover = true)); assertEquals("Change", LibraryStep.button(275, true, mover = true))
        assertEquals(Main("Move games", true), LibraryStep.main(LibraryStep.Phase.ROWS, chosen = true, mover = true, inSetup = true))
        assertEquals(Main("Move games", true), LibraryStep.main(LibraryStep.Phase.ROWS, chosen = true, mover = true, inSetup = false))
        assertEquals(LibraryStep.At.UPLOAD, LibraryStep.highlight(LibraryStep.Phase.ROWS, numbers, false, mover = true, inSetup = true))
        assertEquals(LibraryStep.At.DOWNLOAD, LibraryStep.highlight(LibraryStep.Phase.ROWS, LibraryStep.Numbers(2214, 2214, 0, 858), false, mover = true, inSetup = true))
        assertEquals(LibraryStep.At.MAIN, LibraryStep.highlight(LibraryStep.Phase.ROWS, numbers, true, mover = true, inSetup = true)); assertEquals("Ready when you are.", LibraryStep.disko(LibraryStep.Phase.ROWS, chosen = true).second)
        assertEquals("184 of 275 · 2 systems", LibraryStep.chosen(184, 275, 2)); assertEquals("212 of 1,133 · 1 system", LibraryStep.chosen(212, 1133, 1))
    }

    @Test
    fun `games are chosen by whole systems, with their count and size, and Download against the free space`() {
        val gb = 1L shl 30
        val games = listOf(here("gba", "A", gb / 2), here("gba", "B", gb / 2), here("nds", "C", 5 * gb), both("gba", "D"), there("ps2", "E", 61 * gb), there("gba", "F", 3 * gb), there("gba", "G", gb / 10))
        val up = MoveChoice.lines(games, upload = true); val down = MoveChoice.lines(games, upload = false)
        // Each system is one line: its name, its number of games and their size. The list has no single games.
        assertEquals(listOf(MoveChoice.Line("gba", "Game Boy Advance", 2, gb), MoveChoice.Line("nds", "Nintendo DS", 1, 5 * gb)), up)
        assertEquals(listOf("Game Boy Advance" to 2, "PlayStation 2" to 1), down.map { it.name to it.games })
        assertEquals("Upload · 275 games missing on server", MoveChoice.head(true, 275)); assertEquals("Download · 1,133 games on server only", MoveChoice.head(false, 1133))
        // Nothing is ticked to start with; what is ticked is said by count and size, and for Download with the free space.
        assertEquals("0 games · 0 MB", MoveChoice.foot(up, emptySet(), null))
        assertEquals("3 games · 6.0 GB", MoveChoice.foot(up, setOf("gba", "nds"), null))
        assertEquals("2 games · 3.1 GB · 203 GB free", MoveChoice.foot(down, setOf("gba"), 203 * gb))
        // More ticked than the handheld has room for: said, and "Done" is dim until the rest fits.
        assertFalse(MoveChoice.fits(down, setOf("gba", "ps2"), 60 * gb)); assertEquals(Main("Done", false), MoveChoice.main(down, setOf("gba", "ps2"), 60 * gb)); assertEquals("Not enough room", MoveChoice.NO_ROOM)
        assertTrue(MoveChoice.fits(down, setOf("gba"), 60 * gb)); assertEquals(Main("Done", true), MoveChoice.main(down, setOf("gba"), 60 * gb)); assertEquals(Main("Done", true), MoveChoice.main(up, setOf("gba"), null))
        // No time is promised for what is chosen.
        for (ticked in listOf(emptySet(), setOf("gba"), setOf("gba", "ps2"))) assertFalse(Regex("(?i)minute|second|hour|left").containsMatchIn(MoveChoice.foot(down, ticked, gb)))
    }

    // ---- PR-SETUP-1.15, memory ----

    @Test
    fun `the game library step shows what is known at once, and reads and compares again only when a folder or the server has changed`() {
        val roms = listOf("/storage/emulated/0/ROMs")
        // Compared with the connected server, and the same folders: nothing is read again.
        assertFalse(LibraryStep.looksAgain(compared = true, folders = roms, comparedFolders = null)); assertFalse(LibraryStep.looksAgain(true, roms, roms))
        // Another folder was chosen, or what is known was not compared with this server: the page reads and compares, as from the start.
        assertTrue(LibraryStep.looksAgain(true, roms + "/storage/1A2B-3C4D/ROMs", roms)); assertTrue(LibraryStep.looksAgain(false, roms, roms))
        // What is known is shown as the rows whatever else the app is doing; only what the page itself asked for is shown as reading and comparing.
        assertEquals(LibraryStep.Phase.ROWS, LibraryStep.phase(asked = false, read = null, folders = 1, compared = true, tried = false))
        assertEquals(LibraryStep.Phase.READING, LibraryStep.phase(asked = true, read = null, folders = 1, compared = true, tried = false))
        assertEquals(LibraryStep.Phase.COMPARING, LibraryStep.phase(asked = true, read = 2214, folders = 1, compared = false, tried = false))
        // It is over, and the server did not answer: said, and not taken for an empty server.
        assertEquals(LibraryStep.Phase.NOT_REACHED, LibraryStep.phase(asked = false, read = 2214, folders = 1, compared = false, tried = true))
        assertEquals(LibraryStep.Phase.NO_FOLDER, LibraryStep.phase(asked = false, read = 0, folders = 0, compared = true, tried = true))
        // The library says which server it was compared with only when that server answered.
        val library = source("Library.kt")
        assertTrue("comparedWith = store.serverUrl.takeIf { reached }" in library && "state.update { it.copy(hereRead = local.size, readSoFar = null, unknown = unknown) }" in library)
        val page = part("Setup.kt", "private fun LibraryPage(")
        assertTrue("if (LibraryStep.looksAgain(compared, roots, session.comparedFolders) || library.loading) session.compare()" in page)
        assertFalse("refreshNow()" in page || "library.refresh()" in page, "the page reads the games every time it is opened")
    }

    @Test
    fun `setup remembers - what a step found or settled is kept above the steps, and no step searches or syncs again on the way back`() {
        val setup = source("Setup.kt"); val start = part("Setup.kt", "fun Onboarding(")
        // One memory for the whole of setup, made once and handed to the steps.
        assertTrue("val session = remember { SetupSession(engine, context, scope) }" in start)
        for (step in listOf("ServerPage(engine, session,", "LibraryPage(engine, session,", "SavesPage(engine, session,")) assertTrue(step in start, "$step has a memory of its own")
        // The server: found servers stay found, and the network is searched again only while none is known. A connected one is shown at once.
        val server = part("Setup.kt", "private fun ServerPage(")
        assertEquals(2, Regex("if \\(link\\.found\\.isEmpty\\(\\)\\) link\\.search\\(\\)").findAll(server).count()); assertEquals(2, Regex("link\\.search\\(\\)").findAll(server).count())
        assertFalse("keepLooking()" in server)
        // The saves: whether the first sync has been through is kept with the server it went through with, and nothing but a press starts it.
        assertTrue("engine.store.text(SetupSession.SYNCED_WITH).let { it != null && it == engine.store.serverUrl }" in part("Setup.kt", "private fun SavesPage("))
        // Access reads what Android says and asks the library for nothing; Appearance shows what was picked.
        assertFalse("library" in part("Setup.kt", "private fun AccessPage("))
        // Finishing does not read the games again either.
        assertFalse("engine.library.refresh()" in start || "refreshNow" in start)
        assertTrue("class SetupSession(" in setup)
    }

    // ---- PR-SETUP-1.10, appearance ----

    @Test
    fun `Appearance asks for nothing - two themes, eight colors, and Next lit with the highlight on it from the start`() {
        assertEquals(listOf("Theme", "Color"), listOf(LookStep.THEME, LookStep.COLOR)); assertEquals(listOf("Dark", "Light"), LookStep.THEMES)
        assertEquals(8, Px.Accents.size); assertEquals(8, LookStep.COLORS.size)
        assertEquals(Main("Next", true), LookStep.MAIN); assertEquals("Pick my colors.", LookStep.DISKO.second)
        val page = part("Setup.kt", "private fun LookPage(")
        // The highlight starts on "Next", and the page takes the picked theme and color at once.
        assertTrue("LookStep.MAIN, Unit, next)" in page)
        assertTrue("Px.choose(engine.store, light = false)" in page && "Px.choose(engine.store, light = true)" in page && "Px.choose(engine.store, color = color)" in page)
        // It has no strip and no other setting on it.
        assertFalse("SetupStrip(" in page); assertEquals(2, Regex("SetupRow\\(").findAll(page).count())
    }

    // ---- PR-SETUP-1.13, PR-SETUP-3.14, your saves ----

    private fun card(name: String, sign: Sign) = HomePage.Card(name.lowercase(), name, sign)

    @Test
    fun `the last step starts nothing by itself - it shows the emulators found with no marks, and Sync is pressed by the player`() {
        val home = listOf(card("RetroArch", Sign.SYNCED), card("PPSSPP", Sign.LOCKED), card("Azahar", Sign.WAITING))
        assertEquals(SavesStep.Phase.OPEN, SavesStep.phase(running = false, notReached = false, synced = false))
        // No card has a mark yet, because nothing has been checked.
        assertEquals(listOf(null, null, null), SavesStep.cards(home, SavesStep.Phase.OPEN, null, emptySet()).map { it.sign })
        assertTrue(SavesStep.cards(home, SavesStep.Phase.OPEN, null, emptySet()).none { it.dim })
        assertEquals(Strip("10 emulators found"), SavesStep.strip(SavesStep.Phase.OPEN, 10, null, null, null, 0, 0, 0)); assertEquals(Strip("1 emulator found"), SavesStep.strip(SavesStep.Phase.OPEN, 1, null, null, null, 0, 0, 0))
        assertEquals(Main("Sync", true), SavesStep.main(SavesStep.Phase.OPEN, 10)); assertFalse(SavesStep.onUnlock(SavesStep.Phase.OPEN, 10, 4))
        assertEquals("Ready when you are.", SavesStep.disko(SavesStep.Phase.OPEN, 10, 0, 0).second)
        // No emulator found: said, with no cards, and "Done".
        assertEquals(Strip("No emulators found"), SavesStep.strip(SavesStep.Phase.OPEN, 0, null, null, null, 0, 0, 0)); assertEquals(Main("Done", true), SavesStep.main(SavesStep.Phase.OPEN, 0))
        assertEquals("No emulators here yet.", SavesStep.disko(SavesStep.Phase.OPEN, 0, 0, 0).second)
        // Nothing on the page starts the sync but the press of "Sync"; the one other start is the return from the Unlock page with Unlock done.
        val page = part("Setup.kt", "private fun SavesPage(")
        assertEquals(1, Regex("session\\.sync\\(\\)").findAll(page).count())
        assertTrue("onMain = { if (main.text == \"Sync\") session.sync() else finish() }" in page)
        assertFalse("engine.sync(" in page, "the page syncs by itself")
        val setup = source("Setup.kt")
        assertEquals(1, Regex("engine\\.sync\\(").findAll(setup).count(), "something else in setup starts a sync")
        assertEquals(2, Regex("session\\.sync\\(\\)").findAll(setup).count())
        assertTrue("if (was == \"unlock\" && !session.unlockedBefore && ProtectedAccess.paired(context)) session.sync()" in setup)
        // No card can be pressed, and the highlight never stands on one: the card of this page is not a button.
        val still = part("HomePage.kt", "fun EmulatorCardStill(")
        assertFalse("clickable" in still || "focusable" in still || "highlight(" in still)
        assertTrue("EmulatorCardStill(card.name, card.sign, icons[card.id], card.dim" in page)
        // The page lists no game and no save file, and no folder is chosen on it.
        for (never in listOf("library", "folder", "Folder", "serverGames")) assertFalse(never in page, "$never on the last step")
    }

    @Test
    fun `while the first sync runs each card gains its mark in turn, the button reads Syncing, and B does nothing`() {
        val home = listOf(card("RetroArch", Sign.SYNCED), card("PPSSPP", Sign.LOCKED), card("Azahar", Sign.SYNCED), card("melonDS", Sign.WAITING))
        assertEquals(SavesStep.Phase.SYNCING, SavesStep.phase(running = true, notReached = false, synced = false))
        val now = SavesStep.cards(home, SavesStep.Phase.SYNCING, inHand = "Azahar", done = setOf("RetroArch", "PPSSPP"))
        // Done: their marks. In hand: the turning mark. Not reached yet: dimmed, with no mark.
        assertEquals(listOf(Sign.SYNCED, Sign.LOCKED, Sign.CHECKING, null), now.map { it.sign }); assertEquals(listOf(false, false, false, true), now.map { it.dim })
        assertEquals(Main("Syncing", false), SavesStep.main(SavesStep.Phase.SYNCING, 4)); assertFalse(SavesStep.backLit(SavesStep.Phase.SYNCING))
        assertEquals("Finding your saves.", SavesStep.disko(SavesStep.Phase.SYNCING, 4, 0, 0).second)
        for (phase in listOf(SavesStep.Phase.OPEN, SavesStep.Phase.NOT_REACHED, SavesStep.Phase.ENDED)) assertTrue(SavesStep.backLit(phase))
        val page = part("Setup.kt", "private fun SavesPage(")
        assertTrue("BackHandler(enabled = !SavesStep.backLit(phase)) { }" in page && "backLit = SavesStep.backLit(phase)" in page)
        // The server is not reached during the sync: said, with no bar, and the main button is "Sync" again. The cards keep the marks
        // they have, and the emulator that was in hand is dimmed with the ones not reached.
        assertEquals(SavesStep.Phase.NOT_REACHED, SavesStep.phase(running = false, notReached = true, synced = false))
        assertEquals(Strip("Server not reached"), SavesStep.strip(SavesStep.Phase.NOT_REACHED, 4, "Azahar", 3, 4, 2, 1, 0)); assertEquals(Main("Sync", true), SavesStep.main(SavesStep.Phase.NOT_REACHED, 4))
        val stopped = SavesStep.cards(home, SavesStep.Phase.NOT_REACHED, inHand = "Azahar", done = setOf("RetroArch", "PPSSPP"))
        assertEquals(listOf(Sign.SYNCED, Sign.LOCKED, null, null), stopped.map { it.sign }); assertEquals(listOf(false, false, true, true), stopped.map { it.dim })
        assertEquals("I can't reach your server.", SavesStep.disko(SavesStep.Phase.NOT_REACHED, 4, 0, 0).second)
        assertTrue(SavesStep.unreached(listOf(Engine.Tile("x", "X", null, Engine.AWAY, true)))); assertFalse(SavesStep.unreached(listOf(Engine.Tile("x", "X", Engine.Mark.SYNCED, "All synced", false))))
    }

    @Test
    fun `the last step ends with what is true - saves synced, emulators locked with one Unlock for all, or a save that waits for Home`() {
        assertEquals(SavesStep.Phase.ENDED, SavesStep.phase(running = false, notReached = false, synced = true))
        // Nothing locked: the result, with a green tick, and "Done" with the highlight on it.
        assertEquals(Strip("85 saves synced", sign = Sign.SYNCED), SavesStep.strip(SavesStep.Phase.ENDED, 10, null, null, null, 85, 0, 0)); assertEquals(Strip("1 save synced", sign = Sign.SYNCED), SavesStep.strip(SavesStep.Phase.ENDED, 10, null, null, null, 1, 0, 0))
        assertEquals(Main("Done", true), SavesStep.main(SavesStep.Phase.ENDED, 10)); assertFalse(SavesStep.onUnlock(SavesStep.Phase.ENDED, 10, 0))
        assertEquals("All set. Saves sync by themselves now.", SavesStep.disko(SavesStep.Phase.ENDED, 10, 0, 0).second)
        // Emulators locked: said once, in the strip, with one button for all of them. The highlight is on it, and "Done" works without it.
        assertEquals(Strip("41 saves synced · 4 emulators locked by Android", button = "Unlock"), SavesStep.strip(SavesStep.Phase.ENDED, 10, null, null, null, 41, 4, 0))
        assertEquals(Strip("3 saves synced · 1 emulator locked by Android", button = "Unlock"), SavesStep.strip(SavesStep.Phase.ENDED, 10, null, null, null, 3, 1, 0))
        assertTrue(SavesStep.onUnlock(SavesStep.Phase.ENDED, 10, 4)); assertEquals(Main("Done", true), SavesStep.main(SavesStep.Phase.ENDED, 10))
        assertEquals("Android locks some saves. Unlock them?", SavesStep.disko(SavesStep.Phase.ENDED, 10, 4, 0).second)
        // A save that needs a decision is not asked about here: the strip says how it ended, with the red mark, and the button is "Done".
        assertEquals(Strip("84 saves synced · 1 save not synced", sign = Sign.NEEDS), SavesStep.strip(SavesStep.Phase.ENDED, 10, null, null, null, 84, 0, 1))
        assertEquals("One save needs you. I'll show you on Home.", SavesStep.disko(SavesStep.Phase.ENDED, 10, 0, 1).second)
        val page = part("Setup.kt", "private fun SavesPage(")
        for (never in listOf("engine.choose(", "BottomCard", "\"Continue\"")) assertFalse(never in page, "$never on the last step")
        // Every card has its mark, the one Home gives it: the locked ones their red lock, one with no save yet the gray mark.
        val home = listOf(card("RetroArch", Sign.SYNCED), card("PPSSPP", Sign.LOCKED), card("Gopher64", Sign.WAITING), card("Dolphin", Sign.NEEDS))
        val ended = SavesStep.cards(home, SavesStep.Phase.ENDED, null, emptySet())
        assertEquals(home.map { it.sign }, ended.map { it.sign }); assertTrue(ended.none { it.dim })
        assertTrue("HomePage.cards(tiles.orEmpty(), Emulators.known.map { it.id })" in page)
        // "Unlock" opens the Unlock page; "Done" ends setup. Unlock is asked once, for all, in the strip and nowhere on a card.
        assertTrue("SetupStrip(strip, " in page && "onClick = unlock)" in page); assertEquals(1, Regex("unlock").findAll(page.substringAfter("SetupPage(")).count())
    }

    // ---- PR-SCREEN-2.6, PR-SCREEN-2.7: no page moves by itself, and no time is shown ----

    @Test
    fun `no setup page shows a time or a price, and none moves on by itself`() {
        val time = Regex("(?i)\\b(minutes?|seconds?|hours?|about \\d+|free)\\b")
        for (file in listOf("SetupSteps.kt", "Setup.kt", "Unlock.kt")) {
            val said = quoted(file).filter { time.containsMatchIn(it) && it != " free" }
            assertEquals(emptyList(), said, "$file shows a time, or a price")
        }
        // The one "free" there is counts the room on the handheld, beside what is chosen.
        assertTrue(" free" in quoted("SetupSteps.kt"))
        // Going forward is asked for by a press alone: by the main button of a step, never from something that runs by itself.
        val setup = source("Setup.kt")
        val effects = effects(setup)
        assertTrue(effects.size >= 8, "the check no longer finds what runs by itself")
        for (effect in effects) for (move in listOf("forward()", "next()", "next?.invoke()", "finish()", "index =", "back()")) assertFalse(move in effect, "a page moves by itself: $effect")
        // The Unlock page too: with every row ticked it shows "Done", and leaves when that is pressed.
        val unlock = part("Unlock.kt", "fun UnlockPage(")
        for (effect in effects(unlock)) assertFalse("back()" in effect, "the Unlock page leaves by itself: $effect")
        // Nothing floats over a setup page: no bottom card, none of the frame's pieces, no pop-up.
        for (file in listOf("Setup.kt", "Unlock.kt")) for (floating in listOf("BottomCardHost(", "TopBar(", "PageBar(", "Warnings.ask(", "Dialog(", "Popup(")) assertFalse(floating in source(file), "$floating in $file")
        assertTrue("setup = true" in part("Setup.kt", "internal fun SetupPage(") && "if (scroll.canScrollForward && !setup)" in source("Stage.kt"))
    }

    // ---- PR-SCREEN-7, the controller in setup ----

    @Test
    fun `on every setup page the highlight starts on what is still to do, or on the main button, and each button is named in at most two words`() {
        // The words of every main button there is.
        val mains = listOf(WelcomeStep.MAIN, AccessStep.main(listOf(true, true, true, true, true)), ServerStep.main(ServerStep.Page.FIRST), ServerStep.main(ServerStep.Page.TYPING, "x"), HelperPage.main(true),
            LibraryStep.main(LibraryStep.Phase.ROWS, false, false, true)!!, LibraryStep.main(LibraryStep.Phase.ROWS, true, true, true)!!, LookStep.MAIN, UnlockRows.MAIN) +
            SavesStep.Phase.entries.map { SavesStep.main(it, 3) } + MoveChoice.main(emptyList(), emptySet(), null)
        assertEquals(SetupSteps.BUTTONS.toSet() - "Retry", mains.map { it.text }.toSet())
        val word = Regex("[A-Z][a-z]+( [a-z]+)?")
        val buttons = SetupSteps.BUTTONS + listOf(AccessStep.ALLOW, ServerStep.HAVE_BUTTON, ServerStep.NEED_BUTTON, ServerStep.CONNECT, ServerStep.OPEN, ServerStep.AGAIN, HelperPage.RETRY, LibraryStep.CHOOSE, LibraryStep.CHANGE, LibraryStep.RETRY, SavesStep.UNLOCK) +
            UnlockRows.rows(false, false, false, true, false).mapNotNull { it.button }
        for (button in buttons) assertTrue(button.matches(word), "\"$button\" is more than two words")
        // The page's own button takes the highlight when nothing is left to do: on the last page too, where it once started on Back.
        val foot = part("Setup.kt", "internal fun SetupPage(")
        assertTrue(foot.indexOf("FootButton(\"Back\"") in 0 until foot.indexOf("FootButton(main.text"), "Back is not before the main button")
        // Back takes it only where nothing else on the page has it (UX-ALL-12), never as a page with something to do opens.
        assertTrue("focus = toBack" in foot.lines().single { "FootButton(\"Back\"" in it } && Regex("toBack = ").findAll(foot).count() == 1 && "if (SetupSteps.fallsToBack(held, back != null, backLit, field)) toBack = Any()" in foot, "Back takes the highlight as a page opens")
        assertTrue("focus = mainFocus" in foot)
        // Back carries the letter B; the main button shows the letter A while the highlight is on it, and a dim one shows none.
        val button = part("Setup.kt", "private fun FootButton(")
        assertTrue("if (enabled) KeyCap(PadKey.B)" in button && "if (main && enabled && focused) LetterCap(\"A\"" in button)
        // The last page: on "Sync" as it opens, on "Unlock" when emulators are locked, on "Done" otherwise.
        val saves = part("Setup.kt", "private fun SavesPage(")
        assertTrue("if (main.lit && !onUnlock) main.text + phase else null" in saves && "focus = if (onUnlock) phase else null" in saves)
    }

    @Test
    fun `LB, RB, X, Y, Select and Start do nothing in setup`() {
        val main = source("MainActivity.kt")
        val keys = main.substringAfter("override fun dispatchKeyEvent(").substringBefore("\n    }\n")
        // Taken before Android reads one of them as A or B, and with nothing done while the app's frame is not shown.
        assertTrue("val key = Pad.of(event.keyCode) ?: return false" in keys && "if (!Pad.framed) return true" in keys)
        assertTrue(keys.indexOf("if (!Pad.framed) return true") < keys.indexOf("Pad.press(key)"))
        assertTrue("Pad.frame(me, !needsSetup)" in main)
        for (code in listOf(android.view.KeyEvent.KEYCODE_BUTTON_L1, android.view.KeyEvent.KEYCODE_BUTTON_R1, android.view.KeyEvent.KEYCODE_BUTTON_X, android.view.KeyEvent.KEYCODE_BUTTON_Y, android.view.KeyEvent.KEYCODE_BUTTON_SELECT, android.view.KeyEvent.KEYCODE_BUTTON_START)) assertTrue(Pad.of(code) != null)
        // A and B, and the D-pad, stay Android's own.
        for (code in listOf(android.view.KeyEvent.KEYCODE_BUTTON_A, android.view.KeyEvent.KEYCODE_BUTTON_B, android.view.KeyEvent.KEYCODE_DPAD_DOWN)) assertNull(Pad.of(code))
    }

    // ---- PR-SETUP-2, the Unlock page ----

    @Test
    fun `the Unlock page has five numbered rows that tick as Android reports them, and Done stands beside Back only when all are ticked`() {
        assertEquals("UNLOCK", UnlockRows.HEADING); assertEquals("Done once, for every emulator", UnlockRows.LINE)
        val rows = UnlockRows.rows(unlocked = false, developer = false, wireless = false, wifi = true, notifications = false)
        assertEquals(listOf(1, 2, 3, 4, 5), rows.map { it.number })
        assertEquals(listOf("Developer options", "Wireless debugging", "Notifications", "Open Wireless debugging", "Pair device with pairing code"), rows.map { it.name })
        assertEquals(listOf("Tap \"Build number\" 7 times", "Needs Wi-Fi", "For the pairing code", "After steps 1 to 3", "Tap it there, then type the code in the PixelRelay notification"), rows.map { it.line })
        // The fifth is done on Android's page and has no button.
        assertEquals(listOf("Open", "Open", "Allow", "Open", null), rows.map { it.button })
        assertTrue(rows.none { it.ticked }); assertFalse(UnlockRows.done(rows)); assertEquals(1, UnlockRows.highlight(rows))
        // A row ticks itself: the tick stands in place of its number, and its button and the words beside its name are gone. It keeps its name.
        val begun = UnlockRows.rows(unlocked = false, developer = true, wireless = false, wifi = true, notifications = false)
        assertEquals(UnlockRows.Row(1, "Developer options", "", null, true), begun[0]); assertEquals(2, UnlockRows.highlight(begun))
        // The fourth keeps its button until the fifth is ticked, so Android's page can always be opened again; it starts the wait
        // for the code only with the three rows before it done.
        val ready = UnlockRows.rows(unlocked = false, developer = true, wireless = true, wifi = true, notifications = true)
        assertEquals(listOf(true, true, true, false, false), ready.map { it.ticked }); assertEquals("Open", ready[3].button); assertEquals(4, UnlockRows.highlight(ready))
        assertTrue(UnlockRows.mayPair(ready)); assertFalse(UnlockRows.mayPair(begun))
        assertEquals("It's locked. I can't see its saves.", UnlockRows.disko(ready).second); assertEquals("It's locked. I can't see its saves.", UnlockRows.disko(rows).second)
        // Unlock done: every row is ticked, whatever Android says of Wireless debugging now, and Disko says so.
        val done = UnlockRows.rows(unlocked = true, developer = true, wireless = false, wifi = false, notifications = true)
        assertTrue(done.all { it.ticked && it.button == null && it.line.isEmpty() }); assertTrue(UnlockRows.done(done)); assertNull(UnlockRows.highlight(done))
        assertEquals("Unlocked.", UnlockRows.disko(done).second); assertEquals(Main("Done", true), UnlockRows.MAIN)
        // The page: no step counter, Back, and "Done" only when every row is ticked, with the highlight on it. It goes back to where Unlock was opened from.
        val page = part("Unlock.kt", "fun UnlockPage(")
        assertTrue("UnlockRows.HEADING, UnlockRows.LINE, null, back, UnlockRows.MAIN.takeIf { done }, if (done) Unit else null, back)" in page)
        // The press of the fourth row opens Android's page for Wireless debugging; the code is typed in the notification, not on this page.
        assertTrue("4 -> { if (UnlockRows.mayPair(rows)) PairingService.start(context); wireless() }" in page)
        for (never in listOf("NativeTextBox(", "PixelField(", "userCode", "\"Cancel\"", "ProtectedAccess.forget(")) assertFalse(never in page, "$never on the Unlock page")
        // It opens from "Unlock" on Your saves and from the app's own pages, the same page.
        assertTrue("\"unlock\" -> UnlockPage(engine, leave)" in source("Setup.kt") && "\"pairing\" -> UnlockPage(engine) { up() }" in source("MainActivity.kt"))
        assertFalse("fun PairingScreen(" in source("Settings.kt"), "the page of before is still in the app")
    }

    @Test
    fun `without Wi-Fi the second row of Unlock has no button, and the highlight is on the next row that has one`() {
        val rows = UnlockRows.rows(unlocked = false, developer = true, wireless = false, wifi = false, notifications = false)
        assertEquals(UnlockRows.Row(2, "Wireless debugging", "Turn Wi-Fi on", null, false), rows[1])
        assertEquals(3, UnlockRows.highlight(rows))
        // With notifications allowed too, it is the fourth row: Android's page can be opened, where Wi-Fi is asked for.
        assertEquals(4, UnlockRows.highlight(UnlockRows.rows(false, true, false, false, true)))
        // Wi-Fi on again: the row has "Needs Wi-Fi" and "Open" again, and the highlight is back on it.
        val on = UnlockRows.rows(unlocked = false, developer = true, wireless = false, wifi = true, notifications = false)
        assertEquals(UnlockRows.Row(2, "Wireless debugging", "Needs Wi-Fi", "Open", false), on[1]); assertEquals(2, UnlockRows.highlight(on))
    }

    @Test
    fun `the Unlock page says everything Unlock is used for, and lists no emulator`() {
        assertEquals("Unlock is used for", UnlockRows.USES)
        assertEquals(listOf("Reading and writing the emulators' saves", "Seeing which emulator runs, and restarting it", "Keeping PixelRelay running once closed"), UnlockRows.USED_FOR)
        val page = part("Unlock.kt", "fun UnlockPage(")
        // The strip is the last thing on the page, under the five rows. Nothing in it can be pressed.
        val strip = page.substringAfter("Text(UnlockRows.USES")
        assertTrue(page.indexOf("for (row in rows) SetupRow(") in 0 until page.indexOf("Text(UnlockRows.USES"))
        assertFalse("clickable" in strip || "SetupRow(" in strip || "PixelButton(" in strip)
        assertTrue("for (use in UnlockRows.USED_FOR)" in strip)
        // Which emulators are locked is shown by their cards where Unlock is offered, not here.
        for (never in listOf("Emulators.installed(", "installedHere(", "emulatorId", ".label")) assertFalse(never in page, "$never on the Unlock page")
        // The padlock beside Disko, and the same two columns as a setup step.
        assertTrue("SetupPage(UnlockRows.disko(rows), Prop.PADLOCK," in page)
    }

    @Test
    fun `Disko's scene shows one object for each step, and it does not change within the step`() {
        val setup = source("Setup.kt")
        fun props(page: String) = Regex("Prop\\.[A-Z_]+").findAll(part("Setup.kt", page).substringAfter("SetupPage(")).map { it.value }.toSet()
        assertEquals(setOf("Prop.BATTERY"), props("private fun AccessPage(")); assertEquals(setOf("Prop.SERVER_ON"), props("private fun ServerPage("))
        assertEquals(setOf("Prop.BOOKS"), props("private fun LibraryPage(")); assertEquals(setOf("Prop.PALETTE"), props("private fun LookPage(")); assertEquals(setOf("Prop.FLOPPY"), props("private fun SavesPage("))
        for (prop in listOf("BATTERY", "BOOKS", "PALETTE", "FLOPPY")) assertTrue("Prop.$prop -> {" in source("Stage.kt"), "$prop is not drawn")
        // Pressing Disko does nothing in setup: he is not a button there.
        val stage = source("Stage.kt").substringAfter("fun Stage(").substringBefore("\n}\n")
        assertFalse("clickable" in stage || "focusable" in stage)
        assertTrue("class SetupSession(" in setup)
    }
    @Test
    fun `where only Back can be pressed on a setup page, the highlight stands on Back`() {
        // Nothing on the page has the highlight, and Back can be pressed: it goes to Back.
        assertTrue(SetupSteps.fallsToBack(held = false, back = true, lit = true, field = false))
        // A row or the main button has it: it stays there. A page without Back, or with Back dim while the helper works, has nothing to give it to.
        assertFalse(SetupSteps.fallsToBack(held = true, back = true, lit = true, field = false))
        assertFalse(SetupSteps.fallsToBack(held = false, back = false, lit = true, field = false)); assertFalse(SetupSteps.fallsToBack(held = false, back = true, lit = false, field = false))
        // While an address is typed the keyboard has the field: the highlight is not taken from it.
        assertFalse(SetupSteps.fallsToBack(held = false, back = true, lit = true, field = true))
        val page = part("Setup.kt", "internal fun SetupPage(")
        assertTrue("if (SetupSteps.fallsToBack(held, back != null, backLit, field)) toBack = Any()" in page && "FootButton(\"Back\", back, enabled = backLit, main = false, focus = toBack)" in page)
        assertTrue("onFocusChanged { held = it.hasFocus }" in page)
        assertTrue("field = page == ServerStep.Page.TYPING" in part("Setup.kt", "private fun ServerPage("))
    }

}
