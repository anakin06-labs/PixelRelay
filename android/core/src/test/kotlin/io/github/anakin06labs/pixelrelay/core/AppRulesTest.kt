package io.github.anakin06labs.pixelrelay.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * What is checked by reading the project's files: no private detail in a file that is published, a list of emulators the
 * app can read, and promises that no test of a page or of a real run holds yet. See docs/REQUIREMENTS.md.
 */
class AppRulesTest {
    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "docs/REQUIREMENTS.md").isFile }
    private val app = File(root, "android/app/src/main/kotlin").walkTopDown().filter { it.extension == "kt" }.toList()

    private fun wrong(found: List<String>, what: String) = assertTrue(found.isEmpty(), "$what:\n" + found.take(12).joinToString("\n"))

    @Test
    fun `a page says it has no games only once the games have been read`() {
        val said = app.flatMap { file -> file.readText().lines().filter { Regex("\"no games (played|found)\"", RegexOption.IGNORE_CASE).containsMatchIn(it) }.map { file.name + ": " + it.trim() } }
        // The one page that lists games is an emulator's: the old Games folders page, which said it too, is gone.
        assertTrue(said.isNotEmpty(), "the check no longer finds the page: $said")
        // Where it is said, that the games have not been read is answered first. What the page says then is checked in the app's own tests.
        wrong(app.filter { file -> Regex("\"no games (played|found)\"", RegexOption.IGNORE_CASE).containsMatchIn(file.readText()) }.filter { file ->
            val text = file.readText(); val at = Regex("\"no games (played|found)\"", RegexOption.IGNORE_CASE).find(text)!!.range.first
            "!read -> null" !in text.substring(text.lastIndexOf("fun ", at), at)
        }.map { it.name }, "a page that says there are none before it has looked")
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
    fun `the server's own pages open in the browser, never inside the app`() {
        wrong(app.filter { "WebView" in it.readText() }.map { it.name }, "the server's pages shown inside the app")
        val settings = app.first { it.name == "Settings.kt" }.readLines()
        assertTrue(settings.any { "\"Server website\"" in it } && settings.dropWhile { "\"Server website\"" !in it }.take(3).any { "ACTION_VIEW" in it && "serverUrl" in it }, "Settings has no row Server website that opens the browser")
    }

    /** The body of one composable function in [file]: from its signature to the first line that closes it. */
    private fun body(file: String, signature: String): String =
        app.first { it.name == file }.readText().substringAfter(signature, "").substringBefore("\n}")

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
