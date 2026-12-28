package io.github.anakin06labs.pixelrelay.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Rules about the app's own words and files, checked by reading its source. They cost nothing to run
 * and catch what no behavior test can: a button that grew a second word, a word the user was promised
 * not to see, a private detail in a file that is published. See docs/REQUIREMENTS.md.
 */
class AppRulesTest {
    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "docs/REQUIREMENTS.md").isFile }
    private val app = File(root, "android/app/src/main/kotlin").walkTopDown().filter { it.extension == "kt" }.toList()

    private fun wrong(found: List<String>, what: String) = assertTrue(found.isEmpty(), "$what:\n" + found.take(12).joinToString("\n"))

    /** Every piece of text written between quotes on a line of code, with comments left out. */
    private val inserted = Regex("\\$\\{[^}]*\\}")
    private fun quoted(line: String): List<String> =
        if (line.trim().startsWith("//") || line.trim().startsWith("*")) emptyList() else Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(line).map { it.groupValues[1] }.toList()

    @Test
    fun `a page says it has no games only once the games have been read`() {
        val said = app.flatMap { file -> file.readText().lines().filter { Regex("\"no games (played|found)\"", RegexOption.IGNORE_CASE).containsMatchIn(it) }.map { file.name + ": " + it.trim() } }
        // The one page that lists games is an emulator's: the old Games folders page, which said it too, is gone.
        assertTrue(said.isNotEmpty(), "the check no longer finds the page: $said")
        wrong(said.filter { !Regex("\\bread\\b").containsMatchIn(it) }, "a page that says there are none before it has looked")
    }

    @Test
    fun `every test says which requirement it protects, and every requirement has its checks`() {
        val listed = File(root, "docs/TEST-PLAN.md").readLines(); val asked = File(root, "docs/REQUIREMENTS.md").readLines().mapNotNull { Regex("#### (PR-[A-Z]+-\\d+) ").find(it)?.groupValues?.get(1) }
        assertEquals(asked, listed.mapNotNull { Regex("### (PR-[A-Z]+-\\d+) ").find(it)?.groupValues?.get(1) }, "docs/TEST-PLAN.md has other requirements than docs/REQUIREMENTS.md, or in another order")
        assertTrue(asked.size > 40, "the check no longer finds the requirements")
        for ((tier, module) in listOf("pc" to "core", "app" to "app")) {
            val tests = File(root, "android/$module/src/test").walkTopDown().filter { it.extension == "kt" }.flatMap { Regex("@Test\\b[^`{]*fun `([^`]+)`").findAll(it.readText()).map { hit -> hit.groupValues[1] } }.toList()
            // What a real server is needed for goes by a line of its own.
            val named = listed.mapNotNull { Regex("^\\| TC-[A-Z-]+-\\d+ \\| (\\w+) \\| [^|]* \\| (.+) \\|$").find(it) }.filter { it.groupValues[1] == tier || tier == "pc" && it.groupValues[1] == "server" }.map { it.groupValues[2] }
            assertTrue(tests.size > 100, "the check no longer finds the tests of $module")
            wrong(tests.filter { test -> named.none { it in test } }, "a test that no requirement names, in docs/TEST-PLAN.md")
            wrong(named.filter { name -> tests.none { name in it } }, "a check named in docs/TEST-PLAN.md that does not exist")
        }
    }

    @Test
    fun `every button in the app is at most two words`() {
        val word = Regex("[A-Z][a-z]+( [a-z]+)?")
        wrong(app.flatMap { file ->
            file.readLines().flatMapIndexed { at, line ->
                Regex("(?:PixelButton|Notification\\.Action\\.Builder|Control\\.Button)\\((?:null, )?\"([^\"]*)\"").findAll(line)
                    .map { it.groupValues[1] }.filter { !it.matches(word) }.map { "${file.name}:${at + 1} \"$it\"" }.toList()
            }
        }, "buttons with more than two words")
    }

    @Test
    fun `no screen offers to delete a save`() {
        // The app has no option to delete saves (PR-SAFE-4): a device that was off would send the save again. A game may be deleted from this
        // device (PR-GAME-6): the one button "Delete" there is stands with a game's details, and only there. "Erase", in Settings, is of
        // what the app itself keeps: the saves and the games stay (PR-SETUP-5).
        val word = Regex("(?i)^(delete|erase|wipe|discard|forget)$")
        val ofGame = setOf("Games.kt")
        wrong(app.flatMap { file ->
            file.readLines().flatMapIndexed { at, line ->
                Regex("(?:PixelButton|Notification\\.Action\\.Builder|SettingLine|Control\\.Button)\\(.*?\"([A-Za-z ]+)\"").findAll(line)
                    .flatMap { found -> Regex("\"([A-Za-z ]+)\"").findAll(found.value).map { it.groupValues[1] } }
                    .filter { it.matches(word) && !(it == "Delete" && file.name in ofGame) && !(it == "Erase" && file.name == "SettingsParts.kt") || Regex("(?i)delete (the |this |its )?saves?").containsMatchIn(it) }.map { "${file.name}:${at + 1} \"$it\"" }.toList()
            }
        }, "buttons that delete a save")
        // That "Delete" asks first, and then takes the game's own files from this device and nothing else: no save, and nothing of what is kept of one.
        for (name in ofGame) app.first { it.name == name }.readText().let { text -> assertTrue("Warnings.ask(Warning.delete(" in text && "engine.library.removeHere(" in text, "$name deletes a game without the warning") }
        val removes = body("Library.kt", "fun removeHere(")
        assertTrue("val files = filesOf(game.local!!)" in removes && "keepsBecause(game)" in removes, "a game is deleted without the server being asked")
        wrong(listOf("ledger", "savesRoot", "saveFolder", "states").filter { it in removes }, "deleting a game touches")
        // No way to it in the engine either: nothing asks the server to delete a save.
        val calls = (app + File(root, "android/core/src/main/kotlin").walkTopDown().filter { it.extension == "kt" }).flatMap { file ->
            file.readLines().mapIndexedNotNull { at, line -> "${file.name}:${at + 1}".takeIf { Regex("\"DELETE\"[^\n]*saves|deleteSave\\(|saves/delete").containsMatchIn(line) } }
        }
        wrong(calls, "places that ask the server to delete a save")
    }

    @Test
    fun `no screen and no part of the engine keeps one save out of sync`() {
        val engine = File(root, "android/core/src/main/kotlin").walkTopDown().filter { it.extension == "kt" }.toList()
        val split = Regex("leftOff|leaveOff|LEFT_OFF|Choice\\.OFF|Choice\\.RESUME")
        wrong((app + engine).flatMap { file ->
            file.readLines().mapIndexedNotNull { at, line -> if (split.containsMatchIn(line)) "${file.name}:${at + 1} ${line.trim().take(70)}" else null }
        }, "a way to keep one save out of sync")
        wrong(app.flatMap { file ->
            file.readLines().flatMapIndexed { at, line ->
                Regex("PixelButton\\(\"(Skip|Forget)\"").findAll(line).map { "${file.name}:${at + 1} ${it.groupValues[1]}" }.toList()
            }
        }, "buttons that set one save apart")
    }

    @Test
    fun `one action has one word on every button`() {
        // Moving a thing up is Upload and down is Download; choosing between two saves is Continue; opening what needs a
        // decision is Review. The words these replaced, which each meant several things, are on no button.
        val retired = setOf("Send", "Get", "Fetch", "Pick", "Receive", "Update", "Keep")
        val button = Regex("(?:PixelButton|BigTab|PlaceToggle|Pending|Action\\.Builder)\\([^\\n]*?\"([A-Z][a-z]+)\"")
        val core = File(root, "android/core/src/main/kotlin").walkTopDown().filter { it.name == "SaveRows.kt" }.toList()
        wrong((app + core).flatMap { file ->
            file.readLines().flatMapIndexed { at, line -> quoted(line).filter { it in retired }.map { "${file.name}:${at + 1} \"$it\"" } }
        }, "a word that means more than one thing")
        // Restore is for an earlier save, and for nothing else: a save that is only on the server is downloaded.
        wrong(app.flatMap { file ->
            file.readLines().flatMapIndexed { at, line -> button.findAll(line).filter { it.groupValues[1] == "Restore" && "BRING_BACK" in line }.map { "${file.name}:${at + 1}" }.toList() }
        }, "Restore on a save that is downloaded")
    }

    @Test
    fun `no screen has a sentence longer than a glance`() {
        val screens = setOf("Home.kt", "LibraryScreens.kt", "Games.kt", "LinkPages.kt", "Setup.kt", "Settings.kt", "Server.kt", "Frame.kt")
        // What goes into the log, and what is said by a screen reader, is not read on a page.
        val unseen = Regex("activity\\.add|Diag\\.|contentDescription|Regex\\(|http|putExtra|shell\\(|Intent\\(")
        fun length(text: String) = text.replace(Regex("\\$\\{[^}]*\\}|\\$\\w+"), "######").replace("\\\"", "\"").length
        wrong(app.filter { it.name in screens }.flatMap { file ->
            file.readLines().flatMapIndexed { at, line ->
                if (unseen.containsMatchIn(line)) emptyList()
                else quoted(line).filter { it.count { c -> c == ' ' } >= 4 && length(it) > 60 }.map { "${file.name}:${at + 1} \"$it\"" }
            }
        }, "longer than a glance")
    }

    @Test
    fun `nothing outside Disko's speech is worded as talk`() {
        // Phrases that have been on a page, a notification or in Activity and read as someone talking, or leaned on something said elsewhere.
        // Disko's own lines are said with "to", after his mood, or in his bubble over an emulator.
        val talk = Regex("(?i)the other one|needs? you\\b|on its way|any more\\b|in here\\b|that could not be done|started over|lost contact|is the sd card in|goes in\\b|they go in|what you do|nothing yet|not .* yet\\b")
        val his = Regex("Mood\\.\\w+ to |->.*\\b(I|I'm|I'll|me)\\b|^\\s*//")
        // What a permission is for is said in the words of setup's Access step, the same in Settings (PR-SETUP-1.8).
        val named = setOf("When a save needs you")
        wrong(app.filter { it.name != "OpenDisko.kt" }.flatMap { file ->
            file.readLines().flatMapIndexed { at, line -> if (his.containsMatchIn(line)) emptyList() else quoted(line).filter { talk.containsMatchIn(it) && it !in named }.map { "${file.name}:${at + 1} \"$it\"" } }
        }, "worded as talk")
    }

    @Test
    fun `a page's name is never replaced by what Disko says`() {
        val bar = body("Frame.kt", "fun PageBar(")
        val title = bar.lines().single { "Text(title" in it }
        assertTrue(title.trim().startsWith("Text(title"), "the name is there only sometimes: ${title.trim()}")
        assertTrue(bar.indexOf("Text(title") < bar.indexOf("SmallSpeech("), "what he says stands before the name")
    }

    @Test
    fun `a game is uploaded or downloaded, never sent, and no label says your server`() {
        // Labels, headings, states and buttons: the pieces of text that name something. Disko and Activity speak in sentences; these do not.
        val labels = Regex("Heading\\(|StageLabel\\(|StageRow\\(|PlaceLine\\(|PixelButton\\(|PlaceToggle\\(|\\(PxIcon\\.|Tile\\(id")
        val words = Regex("(?i)\\b(send|sending|sent|to send)\\b|your server")
        wrong(app.flatMap { file ->
            file.readLines().flatMapIndexed { at, line ->
                if (!labels.containsMatchIn(line)) emptyList() else quoted(line).filter { words.containsMatchIn(it) }.map { "${file.name}:${at + 1} \"$it\"" }
            }
        }, "a game said as sent, or a label that says your server")
    }

    @Test
    fun `the server's own pages open in the browser, never inside the app`() {
        wrong(app.filter { "WebView" in it.readText() }.map { it.name }, "the server's pages shown inside the app")
        val settings = app.first { it.name == "Settings.kt" }.readLines()
        assertTrue(settings.any { "\"Website\"" in it } && settings.dropWhile { "\"Website\"" !in it }.take(3).any { "ACTION_VIEW" in it && "serverUrl" in it }, "Settings has no Website row that opens the browser")
    }

    /** The body of one composable function in [file]: from its signature to the first line that closes it. */
    private fun body(file: String, signature: String): String =
        app.first { it.name == file }.readText().substringAfter(signature, "").substringBefore("\n}")

    @Test
    fun `a mark stands before the line under the name, never on the picture`() {
        val card = body("Frame.kt", "fun ArtCard(")
        val picture = card.substringBefore("Text(name"); val under = card.substringAfter("Text(name")
        assertTrue("MarkIcon(" !in picture, "a mark is on the picture")
        assertTrue("MarkIcon(" in under && under.indexOf("MarkIcon(") < under.indexOf("CardLine(line"), "the mark is not before the line")
        // One set of icons, and the marks and badges of before are gone.
        wrong(listOf("CloudMark(", "MarkBadge(", "enum class Cloud").filter { old -> app.any { old in it.readText() } }, "the old marks are still there")
        val icons = app.first { it.name == "Icons.kt" }.readText()
        assertTrue("Synced(" in icons && "State(" in icons, "the set lacks an icon")
        // How it stands is the mark's to say, not a word's beside it.
        val tile = body("EmulatorPage.kt", "internal fun GameCard(")
        wrong(listOf("\"Synced\"", "\"Waiting\"", "\"Not on server\"", "\"Decision needed\"").filter { it in tile }, "said twice on a card")
    }

    @Test
    fun `Disko is in the bar of every page, and nowhere else on it`() {
        for (bar in listOf("fun TopBar(", "fun PageBar(")) assertTrue("DiskoInBar(" in body("Frame.kt", bar), "$bar has no Disko")
        // Every page the app can go to draws one of the two bars, itself or through the page it is built on.
        val routes = body("MainActivity.kt", "private fun App(").substringAfter("when (parts[0])")
        val pages = Regex("-> (\\w+(?:Screen|Page))\\(").findAll(routes).map { it.groupValues[1] }.toSet() - "MascotsScreen"
        assertTrue(pages.size >= 11, "the pages were not found: $pages")
        val barred = listOf("TopBar(", "PageBar(", "StagePage(", " Page(")
        // A page of setup that Settings opens by itself (the server step, the game library) keeps setup's own page, which is built on the same one.
        assertTrue("StagePage(" in body("Setup.kt", "internal fun SetupPage("), "setup's page is not built on the page with Disko")
        fun drawn(name: String): String = app.firstNotNullOf { file -> file.readText().takeIf { "fun $name(" in it }?.let { body(file.name, "fun $name(") } }
        wrong(pages.filter { page -> drawn(page).let { text -> barred.none { it in text } && app.none { file -> Regex("(\\w+Page)\\(").findAll(text).any { "fun ${it.groupValues[1]}(" in file.readText() && drawn(it.groupValues[1]).let { below -> "StagePage(" in below || "SetupPage(" in below } } } } }, "a page without the bar")
        // Drawn by the two bars, by setup's scene, and by the page that shows all his faces: not by any page again.
        val scene = setOf("Pixel.kt", "Stage.kt", "Setup.kt", "Onboarding.kt", "Glass.kt", "About.kt")
        wrong(app.filter { it.name !in scene }.flatMap { file -> file.readLines().mapIndexedNotNull { at, line -> if (Regex("\\bMascot\\(").containsMatchIn(line) && "LocalFramed" !in line && !(file.name == "Frame.kt" && "46.dp" in line)) "${file.name}:${at + 1}" else null } }, "Disko a second time")
    }

    @Test
    fun `a game is drawn by the one card everywhere, and an emulator by its own upright card with no box art`() {
        // A game is one card: its cover, its name, and the one line with its mark. An emulator's grid and Search on Home draw it with the same code.
        wrong(app.filter { file -> file.readText().let { "fun GameTile(" in it || "fun MissingTile(" in it } }.map { it.name }, "a second card for a game")
        assertTrue("GameCard(engine, game.face, item" in body("HomePage.kt", "private fun HomeSearch(") && "ArtCard(" !in body("HomePage.kt", "private fun HomeSearch("), "Search on Home draws a card of its own")
        val game = body("EmulatorPage.kt", "internal fun GameCard(")
        wrong(listOf("GameCover(", "Text(item.name", "MarkLine(item, line, mark = true)", ".pixelPanel(Px.Card)", ".highlight(focused)").filter { it !in game }, "a game's card in an emulator's grid lacks")
        assertTrue("SignMark(item.sign" in body("EmulatorPage.kt", "private fun MarkLine("), "a game's card has another mark than the one")
        assertTrue("aspectRatio(1f)" in body("Frame.kt", "fun ArtCard("), "a card's picture is not a square")
        // An emulator's card is its logo, its name and its mark: what cannot be on every card is on none.
        val card = body("HomePage.kt", "private fun EmulatorCard(")
        wrong(listOf("Logo(", "OneLine(card.name", "SignMark(card.sign").filter { it !in card }, "an emulator's card lacks")
        wrong(listOf("cover", "GameArt(", "ArtCard(").filter { it in card }, "an emulator's card has box art")
        // "Last played" is the one card with box art on Home, and it is as wide as two.
        assertTrue("span = { GridItemSpan(2) }) { LastPlayedCard(" in body("HomePage.kt", "private fun HomeGrid("), "Last played is not the wide card")
        // Every card has the same look: round corners and the thin border of the one panel, and the one mark.
        for ((file, name) in listOf("Frame.kt" to "fun ArtCard(", "HomePage.kt" to "private fun EmulatorCard(", "HomePage.kt" to "private fun LastPlayedCard(")) assertTrue(".highlight(focused).pixelPanel(" in body(file, name), "$name has a look of its own")
    }

    @Test
    fun `Home, Activity and Settings carry the one bar with the three tabs, and nothing is fixed at the bottom`() {
        val sections = body("Frame.kt", "enum class Section(")
        wrong(listOf("\"Home\"", "\"Activity\"", "\"Settings\"").filter { it !in sections }, "the tabs lack")
        wrong(listOf("\"Emulators\"", "\"Recent\"", "\"Games\"").filter { it in sections }, "a tab that is no tab any more")
        // All three are the same size, and the chosen one differs by its color only.
        val tabs = body("Frame.kt", "fun Tabs(")
        assertTrue("IntrinsicSize.Max" in tabs && ".weight(1f)" in tabs, "the tabs are not one size")
        // The same bar on every tab: Disko, the tabs, and Search and View only on the page that lists emulators.
        val home = body("HomePage.kt", "fun HomeScreen(")
        wrong(listOf("TopBar(", "\"Search\"", "\"View\"").filter { it !in home }, "Home lacks")
        for (page in listOf("fun SettingsScreen(", "fun HistoryScreen(")) body("Settings.kt", page).let { text ->
            assertTrue("TopBar(" in text, "$page has a bar of its own")
            wrong(listOf("\"Search\"", "\"View\"").filter { it in text }, "$page lists no games, and has")
        }
        wrong(app.filter { file -> file.readText().let { "StatusLine(" in it || "PixelNav(" in it || "LatestMoves(" in it || file.name !in setOf("Glass.kt", "About.kt") && "MascotAtHome(" in it } }.map { it.name }, "a status line, a rail or Disko takes a row of its own")
        // Nothing is fixed at the bottom but the bottom card, which the frame draws once, and only while there is something to show.
        val main = app.first { it.name == "MainActivity.kt" }.readText()
        assertTrue("BottomCardHost(engine, card, saveTiles, Modifier.align(androidx.compose.ui.Alignment.BottomCenter)" in main, "the bottom card is not the frame's")
        wrong(app.filter { it.name != "MainActivity.kt" && it.name != "BottomCard.kt" && "BottomCardHost(" in it.readText() }.map { it.name }, "a page that draws a bottom card of its own")
    }

    @Test
    fun `every inner page has the one bar, with no list down the side and no second row of controls`() {
        // Back is in the bar. Only setup, which has no bar, has a button for it.
        wrong(app.filter { it.name !in setOf("Setup.kt", "Onboarding.kt", "Stage.kt") }.flatMap { file ->
            file.readLines().mapIndexedNotNull { at, line -> if ("PixelButton(\"Back\"" in line) "${file.name}:${at + 1}" else null } }, "a way back of its own")
        for ((file, page) in listOf("EmulatorPage.kt" to "fun EmulatorScreen(", "Games.kt" to "fun GameScreen(", "Settings.kt" to "fun Page(", "Stage.kt" to "fun StagePage(")) assertTrue("PageBar(" in body(file, page), "$page has no bar")
        // What is under an emulator's bar is its games, as a grid or as a list, and they scroll up and down: no pages with dots, and no heading.
        val emulator = app.first { it.name == "EmulatorPage.kt" }.readText()
        assertTrue("LazyVerticalGrid(GridCells.Fixed(across)" in body("EmulatorPage.kt", "private fun GamesGrid(") && "LazyColumn(" in body("EmulatorPage.kt", "private fun GamesList("), "an emulator's games do not scroll up and down")
        wrong(listOf("HorizontalPager(", "CardPages(", "Heading(").filter { it in emulator } + listOf("fun CardPages(").filter { old -> app.any { old in it.readText() } }, "an emulator's page has pages or a heading")
        wrong(listOf("SideLine(", "SideHead(", "RailLine(", "BigTab(", "PlaceToggle(").filter { old -> app.any { old in it.readText() } }, "the old side lists and tabs are still there")
    }

    @Test
    fun `LB and RB move between the tabs of an emulator's page, and are shown beside them`() {
        assertTrue("keys = true" in body("EmulatorPage.kt", "fun EmulatorScreen("), "an emulator's tabs do not answer LB and RB")
        val tabs = body("Frame.kt", "fun Tabs(")
        wrong(listOf("OnPad(PadKey.LB)", "OnPad(PadKey.RB)", "KeyCap(PadKey.LB)", "KeyCap(PadKey.RB)").filter { it !in tabs }, "the tabs lack")
        assertTrue("Pad.press(key)" in app.first { it.name == "MainActivity.kt" }.readText(), "LB and RB never reach the tabs")
    }

    @Test
    fun `Android's own bars are hidden while the app is open`() {
        val main = app.first { it.name == "MainActivity.kt" }.readText()
        assertTrue("hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())" in main && "onWindowFocusChanged" in main, "Android's bars stay on screen")
    }

    @Test
    fun `every page is drawn at the one scale, in the same few sizes of text`() {
        // The scale is set in one place, and every page is inside it.
        wrong(app.filter { it.name != "Pixel.kt" && Regex("LocalDensity provides").containsMatchIn(it.readText()) }.map { it.name }, "a scale of its own")
        wrong(listOf("MainActivity.kt", "Setup.kt").filter { name -> app.first { it.name == name }.readText().let { "FitToScreen" !in it || "PagePadding" !in it } }, "pages outside the scale")
        // Taken from the whole screen: the keyboard coming up leaves less room and changes no size.
        assertTrue("wholeHeight(" in body("Pixel.kt", "fun FitToScreen(") && "wholeHeight(" in app.first { it.name == "MainActivity.kt" }.readText(), "the keyboard shrinks the page")
        // Capitals and sentences come in these sizes; the arcade face is the app's name and the pairing code.
        val sizes = setOf(13, 16, 19, 22, 24, 28)
        wrong(app.flatMap { file -> file.readLines().flatMapIndexed { at, line ->
            if ("ArcadeFont" in line) emptyList() else Regex("fontSize = ([0-9.]+)\\.sp").findAll(line).filter { it.groupValues[1].toFloat() !in sizes.map { s -> s.toFloat() } }.map { "${file.name}:${at + 1} ${it.value}" }.toList()
        } }, "a size of text used nowhere else")
        // A button is as tall as a button in the bar.
        assertTrue("minHeight = if (compact) 36.dp else ChipSize" in body("Pixel.kt", "fun PixelButton("), "a button has a height of its own")
    }

    @Test
    fun `the page behind everything is a plain color and its glow, with no lines across it`() {
        val back = body("Glass.kt", "fun Backdrop(")
        assertTrue("radialGradient" in back, "the page has no glow")
        assertTrue("while (" !in back && "for (" !in back && "drawLine" !in back, "the page draws a pattern")
    }

    @Test
    fun `every page stands on the same background, setup too, with no light of its own`() {
        val back = body("Glass.kt", "fun Backdrop(")
        assertTrue("stage" !in back && "horizontalGradient" !in back, "some pages are given another background")
        for (page in listOf("Setup.kt", "Stage.kt")) {
            val lit = app.first { it.name == page }.readLines().filter { "Gradient(" in it || "glow(" in it }
            assertTrue(lit.isEmpty(), "$page draws a light of its own: $lit")
        }
    }

    @Test
    fun `a panel is rounded with a thin border, and only the one highlight marks what the controller is on`() {
        val pixel = app.first { it.name == "Pixel.kt" }.readLines()
        // The border at rest is a faint line of the theme, in the dark theme and in the light one.
        val rim = pixel.firstOrNull { "val Rim get()" in it }.orEmpty()
        assertTrue(Regex("0x[0-3][0-9A-F]{7}").findAll(rim).count() == 2, "a panel's resting border is not a faint line in both themes: $rim")
        val panel = body("Pixel.kt", "fun Modifier.pixelPanel(")
        // Rounded, a card's corner unless another is asked for; the resting border is the hairline; no hard shadow.
        assertTrue("corner: Dp = CardCorner" in app.first { it.name == "Pixel.kt" }.readText() && "drawRoundRect(fill" in panel && "Hairline.toPx()" in panel, "a panel is not a rounded shape with a thin border")
        assertTrue("drawRect(" !in panel, "a panel draws a square or a hard shadow")
        // A border that cannot be seen is not drawn at all: nothing of it may show at an edge.
        assertTrue("border.alpha" in panel, "pixelPanel draws an outline it should skip")
        // What the controller is on is marked by the one highlight, not by an outline of the piece's own.
        for (name in listOf("fun PixelButton(", "fun PixelSwitch(", "fun PixelField(")) assertTrue(".highlight(focused" in body("Pixel.kt", name), "$name marks the controller's place by itself")
        for (name in listOf("fun Chip(", "fun ArtCard(", "fun Choices(")) assertTrue(".highlight(focused" in body("Frame.kt", name), "$name marks the controller's place by itself")
        // What stands in the bar is pressed by its button or by touch: the highlight never goes there.
        for (name in listOf("fun Tabs(", "private fun BackPiece(", "fun PieceControl(")) assertTrue(".byButton()" in body("Frame.kt", name), "$name can take the highlight into the bar")
    }

    @Test
    fun `every button is flat with round corners`() {
        val button = body("Pixel.kt", "fun PixelButton(")
        assertTrue("corner = ChipCorner" in button && "shadow = false" in button, "a button is drawn as a square slab")
        assertTrue("corner = ChipCorner" in body("Frame.kt", "fun Chip("), "a button in the bar is square")
        // A card is rounded more than a button, and a pill is fully round: one size of each, said once.
        val sizes = (app.first { it.name == "Pixel.kt" }.readText() + app.first { it.name == "Frame.kt" }.readText())
        fun dp(name: String) = Regex("val $name = (\\d+)\\.dp").find(sizes)!!.groupValues[1].toInt()
        assertTrue(dp("CardCorner") > dp("ChipCorner") && dp("PillCorner") > 100, "a card is not rounded more than a button")
        assertEquals(1, Regex("val CardCorner = ").findAll(sizes).count()); assertEquals(1, Regex("val ChipCorner = ").findAll(sizes).count())
    }

    @Test
    fun `a button stands out from the panel under it, in the dark theme and the light one`() {
        val pixel = app.first { it.name == "Pixel.kt" }.readLines()
        // The dark color and the light one, as they are written: how much of it covers what is under it, and the color itself.
        fun colors(name: String) = Regex("0x([0-9A-F]{2})([0-9A-F]{6})").findAll(pixel.first { "val $name get()" in it }).map { it.groupValues[1].toInt(16) / 255.0 to it.groupValues[2].chunked(2).map { part -> part.toInt(16) / 255.0 } }.toList()
        fun light(color: List<Double>) = color.map { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }.let { 0.2126 * it[0] + 0.7152 * it[1] + 0.0722 * it[2] }
        // A plain button has the color of a card, and its border tells it from what it stands on.
        for (under in listOf("Card", "PanelLow", "Bg")) for ((theme, border) in colors("Border").withIndex()) {
            val back = colors(under)[theme].second; val (cover, line) = border
            val a = light(line.zip(back) { top, below -> top * cover + below * (1 - cover) }); val b = light(back)
            val apart = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
            assertTrue(apart >= 1.15, "a button on $under cannot be told from it in the ${if (theme == 0) "dark" else "light"} theme: $apart")
        }
    }

    @Test
    fun `no label or button is slang`() {
        // Words that have been on a label or a button and were not plain, standard words. A whole piece of text that is one of them is refused.
        val slang = setOf("Gone", "Clash", "Wiped", "Shrunk", "Sure?", "Yep", "Nope", "Oops", "Okay", "OK", "Nuke", "Forget")
        wrong(app.flatMap { file ->
            file.readLines().flatMapIndexed { at, line -> quoted(line).filter { it in slang }.map { "${file.name}:${at + 1} \"$it\"" } }
        }, "slang on a label or a button")
    }

    @Test
    fun `the word core is shown only on the row of a core of RetroArch's in an emulator's settings`() {
        // A name the app uses for itself (ppsspp-core) is not something shown. A core of RetroArch's that keeps its own folder has
        // a row in RetroArch's settings, named by the core with "core" after it, and nowhere else is the word shown.
        val ownName = Regex("[a-z0-9-]+")
        val rowName = app.first { it.name == "EmulatorSettings.kt" }.readLines().count { "core.name + \" core\"" in it }
        assertEquals(1, rowName, "the row of a core is not named in one place")
        wrong(app.flatMap { file ->
            file.readLines().flatMapIndexed { at, line ->
                quoted(line).filter { Regex("\\b[Cc]ores?\\b").containsMatchIn(it.replace(inserted, "#")) && !it.matches(ownName) && "${'$'}{source.id}" !in it && !(file.name == "EmulatorSettings.kt" && it == " core") }.map { "${file.name}:${at + 1} \"${it.take(60)}\"" }
            }
        }, "the word \"core\" in text the app shows")
    }

    @Test
    fun `the app reads no settings file but RetroArch's, and the memory cards' names in a PS2 emulator's`() {
        wrong(app.flatMap { file ->
            file.readLines().flatMapIndexed { at, line -> quoted(line).filter { Regex("\\.(cfg|ini|toml|xml)\\b").containsMatchIn(it) && it != "retroarch.cfg" && "PCSX2" !in line }.map { "${file.name}:${at + 1} \"${it.take(60)}\"" } }
        }, "settings files named in the app")
    }

    @Test
    fun `the list of emulators is well formed, and no app is listed twice`() {
        val text = File(root, "android/app/src/main/resources/emulators.json").readText()
        val ids = Regex("\"id\": \"([^\"]*)\"").findAll(text).map { it.groupValues[1] }.toList()
        val packages = Regex("\"packages\": \\[([^\\]]*)\\]").findAll(text).flatMap { Regex("\"([^\"]*)\"").findAll(it.groupValues[1]).map { name -> name.groupValues[1] } }.toList()
        assertTrue(ids.size > 20 && packages.size >= ids.size, "the list could not be read")
        wrong(ids.filter { !it.matches(Regex("[a-z0-9-]{1,24}")) }, "names the app would refuse")
        wrong(packages.filter { !it.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+){1,9}")) }, "app names the app would refuse")
        wrong(ids.groupingBy { it }.eachCount().filter { it.value > 1 }.keys.toList(), "emulators listed twice")
        wrong(packages.groupingBy { it }.eachCount().filter { it.value > 1 }.keys.toList(), "apps listed under two emulators")
    }

    @Test
    fun `an emulator taken out on purpose is not in the list, and is not added again`() {
        val script = File(root, "android/qa/emulator-list.py").readText()
        val out = Regex("\"([^\"]+)\"").findAll(Regex("LEFT_OUT = \\{([^}]*)\\}").find(script)!!.groupValues[1]).map { it.groupValues[1] }.toList()
        assertTrue(out.isNotEmpty() && "in LEFT_OUT" in script, "the names could not be read")
        val list = File(root, "android/app/src/main/resources/emulators.json").readText() + File(root, "android/app/src/main/AndroidManifest.xml").readText()
        wrong(out.filter { it in list }, "emulators taken out that are still there")
    }

    @Test
    fun `a choice between two saves is in the bottom card, and no block stands above the saves of a game`() {
        val page = app.first { it.name == "Games.kt" }.readText()
        // No page is built around a decision: the frame's bottom card holds the choice, wherever it comes up.
        wrong(listOf("AttentionCard(", "ConflictSides(", "HeldSides(", "\"SAVE HISTORY\"").filter { it in page }, "a game's page has a block of its own for")
        val screen = body("Games.kt", "fun GameScreen(")
        assertTrue("PageCards.game = about" in screen && "BottomCardHost(" !in page, "a game's page does not hand its game to the frame's bottom card")
        // The top of the page holds Disko and Back only: no tabs, no Search, no View and no gear.
        wrong(listOf("Tabs(", "PieceControl(", "SearchPiece(", "OnPad(").filter { it in screen }, "a game's page has")
    }

    @Test
    fun `a game's page has the same parts for every game`() {
        val page = app.first { it.name == "Games.kt" }.readText()
        val all = app.joinToString("\n") { it.readText() }
        // Nothing says how sure the app is of a game, and nothing asks which game a file is.
        assertTrue("Matched by" !in all, "a page still says how a game was matched")
        assertTrue("MatchScreen" !in all && "\"match|\"" !in all, "a page still asks which game a file is")
        wrong(Regex("PixelButton\\(\"(Change|Match|Restore|Choose)\"").findAll(page).map { it.value }.toList(), "buttons only some games have")
        // One list, each row of it the same: its time, then "from" and the device; under it the file's real name, what made it, and its size.
        val row = body("Games.kt", "internal fun SaveRow(")
        wrong(listOf("GamePage.rowTime(row, ::savedLong)", "GamePage.rowFile(row)", "if (row.state) PxIcon.State else PxIcon.Save", "when (right)").filter { it !in row }, "a row lacks")
        // The game's page and the list view of its emulator draw the game's details with the same code.
        for ((file, name) in listOf("Games.kt" to "fun GameScreen(", "EmulatorPage.kt" to "private fun DeviceDetails(")) wrong(listOf("gameView(engine, key, ", "GameAbout(engine, view", "SaveRow(", "restoreNow(engine, scope, restoring, view, ").filter { it !in body(file, name) }, "$name draws a game's details with its own code and lacks")
        // No counts of saves and of save states.
        wrong(listOf("CountLine(", "\"save state\"", "known.count").filter { it in page }, "a game's page counts")
    }

    @Test
    fun `the server setup brings the server back after a restart`() {
        val helper = File(root, "server/windows/PixelRelay-Server-Setup.cmd").readText()
        fun part(name: String) = helper.substringAfter("function $name", "").substringBefore("\nfunction ")
        // It registers itself to run at sign-in, under its own name, and asks first.
        assertTrue("CurrentVersion\\Run' -Name 'PixelRelayServer'" in part("Set-StartAtSignIn"), "nothing starts the server at sign-in")
        assertTrue("Start RomM when you sign in to Windows?" in helper, "starting at sign-in is not asked about")
        // Run that way it only starts: no administrator rights, no questions, nothing installed.
        assertTrue("'^-Start$'" in helper && part("Start-Server").isNotEmpty(), "there is no way to only start the server")
        assertTrue("Ask-Yes" !in part("Start-Server") && "Test-Admin" !in part("Start-Server"), "starting alone asks for something")
        // Docker Desktop is found wherever it was installed, for every user or for one.
        assertTrue("Programs\\DockerDesktop" in part("Find-DockerDesktop"), "Docker Desktop installed for one user is not found")
        assertTrue("which starts when you sign in to Windows" !in helper, "the notes still promise what Docker's own setting may not do")
    }

    @Test
    fun `the server setup leaves the console folders and the games to RomM`() {
        val helper = File(root, "server/windows/PixelRelay-Server-Setup.cmd").readText()
        // The one place it makes folders: RomM's own three, and nothing inside the games folder.
        val made = helper.lines().filter { "-ItemType Directory" in it && "library" in it }
        assertTrue(made.size == 1 && "@('library\\roms', 'assets', 'config')" in made.single(), "it makes other folders: $made")
        assertTrue("-ItemType Directory" !in helper.lines().filter { "\$games" in it }.joinToString("\n"), "it makes folders among the games")
        // The README points to RomM's own guide for the layout.
        assertTrue("https://docs.romm.app/latest/getting-started/folder-structure/" in File(root, "README.md").readText(), "the README does not point to RomM's guide")
    }

    @Test
    fun `the server setup ends with the same steps as the README`() {
        val helper = File(root, "server/windows/PixelRelay-Server-Setup.cmd").readText()
        val end = helper.substringAfter("Step 'RomM is running'", "")
        val readme = File(root, "README.md").readText().substringAfter("### After the setup finishes", "").substringBefore("\n#")
        val steps = listOf("Make your RomM account", "Connect your handheld")
        for ((name, text) in listOf("helper" to end, "README" to readme)) {
            val at = steps.map { text.indexOf(it) }
            assertTrue(at.all { it >= 0 } && at == at.sorted(), "the $name does not have the steps in order: $at")
        }
    }

    @Test
    fun `nothing private is in the files that are published`() {
        // Exactly the files git would publish: what is committed, and what is new and not ignored.
        val listed = ProcessBuilder("git", "ls-files", "-co", "--exclude-standard").directory(root).redirectErrorStream(true).start()
            .inputStream.bufferedReader().readLines().map { File(root, it) }
        // Every file that can be read as text, whatever its ending: the ones that cannot are pictures and fonts.
        val published = listed.filter { file -> file.isFile && file.inputStream().use { it.readNBytes(8_000) }.none { it == 0.toByte() } }
        assertTrue(published.size > 50, "git did not list the project's files")
        val userFolder = Regex("""[A-Za-z]:\\Users\\\w+|/Users/\w+/|/home/\w+/""")
        // One address is written out on purpose, as the example the app shows when asking for the server's.
        val address = Regex("""\b(?:192\.168|10\.\d{1,3}|172\.(?:1[6-9]|2\d|3[01]))\.\d{1,3}\.\d{1,3}\b""")
        val example = "192.168.1.20"
        val email = Regex("""(?<![A-Za-z0-9._%+-])(?!this@)[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[a-z]{2,}""")
        val publicMail = Regex("""noreply|@anthropic\.com|@example\.""")
        // Keys and tokens, by the shapes they are given out in; and a signing password that is written out.
        val secret = Regex("""-----BEGIN [A-Z ]*PRIVATE KEY|\bgh[pousr]_[A-Za-z0-9]{20,}|\bgithub_pat_\w{20,}|\bsk-[A-Za-z0-9_-]{20,}|\bAKIA[0-9A-Z]{16}\b|\bAIza[\w-]{30,}|\bxox[abpr]-[\w-]{10,}|\beyJ[\w-]{10,}\.eyJ[\w-]{10,}|\brmm_[A-Za-z0-9]{16,}|(?i:bearer|token)\s+[A-Za-z0-9_\-.]{32,}|(?i:store|key)Password\s*=\s*(?!keystore\.getProperty)[^\s"$(]\S+""")
        // This computer's user name, and what the owner listed as never to be published, such as serial numbers. Not there on another computer.
        val own = File(root, "private/qa/never-publish.txt").takeIf { it.isFile }?.readLines().orEmpty().map { it.trim() }.filter { it.length > 3 && !it.startsWith("#") } +
            listOfNotNull(System.getProperty("user.name")?.takeIf { it.length > 3 && System.getenv("CI") == null })
        val mine = own.map { Regex("(?<![A-Za-z0-9])" + Regex.escape(it) + "(?![A-Za-z0-9])", RegexOption.IGNORE_CASE) }
        wrong(published.flatMap { file ->
            file.readLines().flatMapIndexed { at, line ->
                listOfNotNull(
                    secret.find(line)?.let { "a key or a token" },
                    "a private value".takeIf { _ -> mine.any { it.containsMatchIn(line) } },
                    userFolder.find(line)?.value,
                    address.findAll(line).map { it.value }.firstOrNull { it != example },
                    email.findAll(line).map { it.value }.firstOrNull { !publicMail.containsMatchIn(it) && file.parentFile.name != "licenses" },
                ).map { "${file.relativeTo(root).invariantSeparatorsPath}:${at + 1} $it" }
            }
        }, "private details in published files")
    }
}
