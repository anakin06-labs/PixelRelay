package io.github.anakin06labs.pixelrelay.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Rules about the app's own words and files, checked by reading its source. They cost nothing to run
 * and catch what no behaviour test can: a button that grew a second word, a word the user was promised
 * not to see, a private detail in a file that is published. See docs/RULES.md.
 */
class AppRulesTest {
    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "docs/RULES.md").isFile }
    private val app = File(root, "android/app/src/main/kotlin").walkTopDown().filter { it.extension == "kt" }.toList()

    private fun wrong(found: List<String>, what: String) = assertTrue(found.isEmpty(), "$what:\n" + found.take(12).joinToString("\n"))

    /** Every piece of text written between quotes on a line of code, with comments left out. */
    private fun quoted(line: String): List<String> =
        if (line.trim().startsWith("//") || line.trim().startsWith("*")) emptyList() else Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(line).map { it.groupValues[1] }.toList()

    @Test
    fun `every button in the app is one word`() {
        val word = Regex("[A-Z][a-z]+")
        wrong(app.flatMap { file ->
            file.readLines().flatMapIndexed { at, line ->
                Regex("(?:PixelButton|Notification\\.Action\\.Builder)\\((?:null, )?\"([^\"]*)\"").findAll(line)
                    .map { it.groupValues[1] }.filter { !it.matches(word) }.map { "${file.name}:${at + 1} \"$it\"" }.toList()
            }
        }, "buttons with more than one word")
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
        // Moving a thing up is Upload and down is Download; choosing between two saves is Keep; opening what needs a
        // decision is Review. The words these replaced, which each meant several things, are on no button.
        val retired = setOf("Send", "Get", "Fetch", "Pick", "Receive", "Update")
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
    fun `no screen has a sentence longer than a glance, and a decision has none`() {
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
        val card = app.first { it.name == "Home.kt" }.readText().substringAfter("fun AttentionCard(").substringBefore("\n}")
        wrong(card.lines().flatMap { line -> quoted(line).filter { "Text(" in line && it.count { c -> c == ' ' } > 5 } }, "a sentence on a decision")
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
        assertTrue(settings.any { "\"Server page\"" in it } && settings.dropWhile { "\"Server page\"" !in it }.take(3).any { "ACTION_VIEW" in it && "serverUrl" in it }, "Settings has no Server page that opens the browser")
    }

    /** The body of one composable function in [file]: from its signature to the first line that closes it. */
    private fun body(file: String, signature: String): String =
        app.first { it.name == file }.readText().substringAfter(signature, "").substringBefore("\n}")

    @Test
    fun `synced is a plain check, and every other mark is the same cloud with its own shape in it`() {
        val cloud = body("Frame.kt", "enum class Cloud(")
        // Drawn on the grid: the clouds have one outline, and the check shares less than half of its cells with it.
        val marks = Regex("""([A-Z]+)\(((?:"[.#o]+"(?:, )?)+)\)""").findAll(cloud).associate { m -> m.groupValues[1] to Regex("[.#o]+").findAll(m.groupValues[2]).joinToString("") { it.value } }
        val outline = marks.getValue("ARROW").map { it != '.' }
        fun differs(name: String) = marks.getValue(name).map { it != '.' }.zip(outline).count { (a, b) -> a != b }
        // The stroke through the cloud may stand out of it by a cell at each end.
        for (name in listOf("NEEDS", "OFF", "AWAY")) assertTrue(differs(name) <= 3, "$name is not the same cloud")
        assertTrue(differs("CHECK") > outline.count { it } / 2, "the check looks like a cloud")
        wrong(listOf("ARROW(", "CHECK(", "NEEDS(", "OFF(").filter { it !in cloud }, "the cloud lacks")
        val badge = body("LibraryScreens.kt", "fun MarkBadge(")
        assertTrue("CloudMark(" in badge && "CircleShape" !in badge && "rotate(" !in badge, "a mark is not the cloud")
        assertTrue("MarkBadge(" in body("Frame.kt", "fun ArtCard("), "a card does not carry the cloud")
    }

    @Test
    fun `emulators and games are drawn by the same card`() {
        for (name in listOf("fun EmulatorTile(", "fun RecentCover(", "fun GameTile(")) assertTrue("ArtCard(" in body("LibraryScreens.kt", name), "$name draws a card of its own")
        assertTrue("aspectRatio(1f)" in body("Frame.kt", "fun ArtCard("), "a card's picture is not a square")
    }

    @Test
    fun `the status page is one slim bar with the five sections, and pages of cards under it`() {
        val sections = body("Frame.kt", "enum class Section(")
        wrong(listOf("\"Emulators\"", "\"Recent\"", "\"Games\"", "\"Activity\"", "\"Settings\"").filter { it !in sections }, "the sections lack")
        val home = body("LibraryScreens.kt", "fun HomeScreen(")
        assertTrue(home.split("CardPages(").size == 3, "emulators and games are not pages of the same grid")
        wrong(listOf("TopBar(", "\"Sync\"", "\"Search\"").filter { it !in home }, "the status page lacks")
        assertTrue("MascotAtHome(" !in app.first { it.name == "LibraryScreens.kt" }.readText(), "Disko takes a row of his own")
        // The same bar on every section, not a page title and Back.
        assertTrue("TopBar(" in body("LibraryScreens.kt", "fun RommScreen("), "Games has a bar of its own")
        for (page in listOf("fun SettingsScreen(", "fun HistoryScreen(")) assertTrue("TopBar(" in body("Settings.kt", page), "$page has a bar of its own")
    }

    @Test
    fun `every inner page has the one bar, with no list down the side and no second row of controls`() {
        // Back is in the bar. Only setup, which has no bar, has a button for it.
        wrong(app.filter { it.name !in setOf("Setup.kt", "Onboarding.kt", "Stage.kt") }.flatMap { file ->
            file.readLines().mapIndexedNotNull { at, line -> if ("PixelButton(\"Back\"" in line) "${file.name}:${at + 1}" else null } }, "a way back of its own")
        for ((file, page) in listOf("LibraryScreens.kt" to "fun EmulatorScreen(", "Games.kt" to "fun GameScreen(", "Settings.kt" to "fun Page(", "Stage.kt" to "fun StagePage(")) assertTrue("PageBar(" in body(file, page), "$page has no bar")
        // What is under the bar is pages of the one card.
        for (page in listOf("fun EmulatorScreen(", "fun RommScreen(")) body("LibraryScreens.kt", page).let { text ->
            assertTrue("CardPages(" in text, "$page is not pages of cards")
            assertTrue("LazyColumn(" !in text && "Heading(" !in text, "$page has a list or a heading beside its cards")
        }
        wrong(listOf("SideLine(", "SideHead(", "RailLine(", "BigTab(", "PlaceToggle(").filter { old -> app.any { old in it.readText() } }, "the old side lists and tabs are still there")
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
    fun `the page behind everything is a plain colour and its glow, with no lines across it`() {
        val back = body("Glass.kt", "fun Backdrop(")
        assertTrue("radialGradient" in back, "the page has no glow")
        assertTrue("while (" !in back && "for (" !in back && "drawLine" !in back, "the page draws a pattern")
    }

    @Test
    fun `panels have no outline except around what the controller is on`() {
        val pixel = app.first { it.name == "Pixel.kt" }.readLines()
        val rim = pixel.firstOrNull { "val Rim get()" in it }.orEmpty()
        assertTrue("Color.Transparent" in rim && "0x" !in rim, "a panel's resting outline is drawn: $rim")
        // A transparent outline is not drawn at all: nothing of it may show at an edge.
        val panel = body("Pixel.kt", "fun Modifier.pixelPanel(")
        assertTrue("border.alpha" in panel, "pixelPanel draws an outline it should skip")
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
    fun `the word core is never shown`() {
        // A name the app uses for itself (ppsspp-core) is not something shown.
        val ownName = Regex("[a-z0-9-]+")
        wrong(app.flatMap { file ->
            file.readLines().flatMapIndexed { at, line ->
                quoted(line).filter { Regex("\\b[Cc]ores?\\b").containsMatchIn(it) && !it.matches(ownName) && "${'$'}{source.id}" !in it }.map { "${file.name}:${at + 1} \"${it.take(60)}\"" }
            }
        }, "the word \"core\" in text the app shows")
    }

    @Test
    fun `the app reads no settings file but RetroArch's`() {
        wrong(app.flatMap { file ->
            file.readLines().flatMapIndexed { at, line -> quoted(line).filter { Regex("\\.(cfg|ini|toml|xml)\\b").containsMatchIn(it) && it != "retroarch.cfg" }.map { "${file.name}:${at + 1} \"${it.take(60)}\"" } }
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
    fun `a decision stands directly under the game, above everything else on its page`() {
        val page = app.first { it.name == "Games.kt" }.readText().substringAfter("fun GameScreen(")
        val parts = listOf("AttentionCard(engine", "Heading(\"States\"", "Earlier saves").map { page.indexOf(it) }
        assertTrue(parts.all { it >= 0 }, "a part of the page is gone: $parts")
        assertTrue(parts == parts.sorted(), "the decision, the save states and the earlier saves are not in that order: $parts")
    }

    @Test
    fun `a game's page has the same parts for every game`() {
        val page = app.first { it.name == "Games.kt" }.readText()
        val all = app.joinToString("\n") { it.readText() }
        // Nothing says how sure the app is of a game, and nothing asks which game a file is.
        assertTrue("Matched by" !in all, "a page still says how a game was matched")
        assertTrue("MatchScreen" !in all && "\"match|\"" !in all, "a page still asks which game a file is")
        wrong(Regex("PixelButton\\(\"(Change|Match)\"").findAll(page).map { it.value }.toList(), "buttons only some games have")
        // The emulator is named on a save however many saves the game has, and the states are always listed.
        assertTrue("if (saves.size > 1)" !in page, "the emulator is named only when a game has several saves")
        assertTrue("if (gameStates.isNotEmpty())" !in page, "save states are left off the page when there are none")
    }

    @Test
    fun `the server helper brings the server back after a restart`() {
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
    fun `nothing private is in the files that are published`() {
        // Exactly the files git would publish: what is committed, and what is new and not ignored.
        val listed = ProcessBuilder("git", "ls-files", "-co", "--exclude-standard").directory(root).redirectErrorStream(true).start()
            .inputStream.bufferedReader().readLines().map { File(root, it) }
        val text = setOf("kt", "kts", "md", "json", "xml", "sh", "py", "cmd", "ps1", "toml", "properties", "yml", "yaml")
        val published = listed.filter { it.isFile && it.extension in text }
        assertTrue(published.size > 50, "git did not list the project's files")
        val userFolder = Regex("""[A-Za-z]:\\Users\\\w+|/Users/\w+/|/home/\w+/""")
        // One address is written out on purpose, as the example the app shows when asking for the server's.
        val address = Regex("""\b(?:192\.168|10\.\d{1,3}|172\.(?:1[6-9]|2\d|3[01]))\.\d{1,3}\.\d{1,3}\b""")
        val example = "192.168.1.20"
        val email = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[a-z]{2,}""")
        val publicMail = Regex("""noreply|@anthropic\.com|@example\.""")
        wrong(published.flatMap { file ->
            file.readLines().flatMapIndexed { at, line ->
                listOfNotNull(
                    userFolder.find(line)?.value,
                    address.findAll(line).map { it.value }.firstOrNull { it != example },
                    email.findAll(line).map { it.value }.firstOrNull { !publicMail.containsMatchIn(it) },
                ).map { "${file.relativeTo(root).invariantSeparatorsPath}:${at + 1} $it" }
            }
        }, "private details in published files")
    }
}
