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
    fun `the app reads no emulator's own settings file`() {
        wrong(app.flatMap { file ->
            file.readLines().flatMapIndexed { at, line -> quoted(line).filter { Regex("\\.(cfg|ini|toml)\\b").containsMatchIn(it) }.map { "${file.name}:${at + 1} \"${it.take(60)}\"" } }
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
    fun `the Saves page says a folder changed in an emulator has to be changed here too`() {
        val setup = app.first { it.name == "Setup.kt" }.readText()
        val note = Regex("const val FOLDER_NOTE = \"([^\"]+)\"").find(setup)?.groupValues?.get(1)
        assertTrue(note != null && "change it here too" in note, "the note is gone from the Saves page")
        assertTrue(Regex("Text\\(FOLDER_NOTE").containsMatchIn(setup), "the note is written but not shown")
        assertTrue("change it in PixelRelay too" in File(root, "README.md").readText(), "the README no longer says it")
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
