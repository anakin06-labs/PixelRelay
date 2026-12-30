package io.github.anakin06labs.pixelrelay.core

import org.junit.jupiter.api.condition.EnabledOnOs
import org.junit.jupiter.api.condition.OS
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * PixelRelay Helper's own tests (PR-PROJECT-2), which are written in C# beside the program, in server/windows/tests. They run
 * once for all of these, and each test here stands or falls with the cases named in it. It is a Windows program, so
 * elsewhere there is nothing to run.
 */
@EnabledOnOs(OS.WINDOWS)
class PcHelperTest {
    @Test fun `PixelRelay Helper sorts a mixed pile by what is in the files`() = proved("A mixed pile is sorted by what is in the files")
    @Test fun `PixelRelay Helper is not misled by a file's name`() = proved("A file's name does not mislead")
    @Test fun `PixelRelay Helper keeps the files of one game together`() = proved("The files of one game stay together")
    @Test fun `PixelRelay Helper asks what it cannot tell, and passes over what is there`() = proved("What cannot be told is asked, and what is there is passed over", "An answer can be changed and taken back")
    @Test fun `PixelRelay Helper knows a game that is there by its files, never by its name`() = proved("A game that is there is known by its files, never by its name")
    @Test fun `PixelRelay Helper tells what it found by console, however many games there are`() = proved("Thousands of files are told apart quickly", "From a folder on the PC to the server")
    @Test fun `PixelRelay Helper says what is wrong with a file, and the file stays`() = proved("What is wrong with a file is said, and it stays")
    @Test fun `PixelRelay Helper keeps a 3DS game's updates and DLC with it`() = proved("A 3DS game has its updates and DLC with it")
    @Test fun `PixelRelay Helper copies nothing before its button is pressed, and leaves the player's files as they were`() = proved("From a folder on the PC to the server")
    @Test fun `PixelRelay Helper goes on after a copy that was cut off`() = proved("What an earlier run left half is begun again", "Stop leaves whole games and nothing half, and the rest goes on")
    @Test fun `PixelRelay Helper looks through every folder that was chosen`() = proved("Every folder that was chosen is looked through, and once")
    @Test fun `PixelRelay Helper knows a game that RomM has with its update, and one it has only some of`() = proved("A game the server has with its update, and one it has only some of")
    @Test fun `PixelRelay Helper is used with the keyboard alone`() = proved("The keyboard does all of it")
    @Test fun `PixelRelay Helper copies whole consoles to a handheld without PixelRelay, and none is ticked to start with`() = proved("By cable: its games folder is found, both sides are compared, and games go up and then down")
    @Test fun `PixelRelay Helper uses the folder a console has under any of its names, and gives a new one the right name`() = proved("Every console of the app's own table has one folder, whatever it is called")
    @Test fun `PixelRelay Helper goes on when a game cannot be copied, and says why`() = proved("A game that came up meanwhile is not replaced, and a failure is its own", "Looking is said with its count, and one game that cannot be read is no reason for the others to stay")
    @Test fun `PixelRelay Helper never cuts a handheld's name`() = proved("A handheld's name is never cut")
    @Test fun `PixelRelay Helper - All is asked before anything is changed, and Docker's terms are not ticked beforehand`() = proved("The whole way, from the first page to the games", "The options say what they mean, and are kept", "The whole way, from a PC with nothing to a server with an account, through the restart",
        "Install again while Windows still asks: the old question is never used with other choices", "The part with administrator rights does nothing that is not wanted any more", "Docker does not start: what a restart does is said first, and it waits for its own press")
    @Test fun `PixelRelay Helper - A folder the server cannot use is refused with its one reason`() = proved("The folder: what is wrong with it stands under it", "Where the server goes")
    @Test fun `PixelRelay Helper - A server that is there is used or left as it is`() = proved("A server that is there already", "A server that is there is started and left as it is", "What is on it already",
        "A server for this PC alone, picked with Change, stays so", "A server for this PC alone, picked with Change, stays so, also one made by hand", "A server for this PC alone is opened when the player turns the switch on",
        "A server that runs is opened to handhelds from its own page, and closed again", "A new server beside a closed one begins with the usual access",
        "Docker closed: a server in a folder of the player's own is not missed", "A server Docker has and has not started is not missed either", "A new server beside one that is there is the player's own choice, and is asked for once",
        "What was asked is not gone on with by itself", "A server that came up while the PC restarted is asked about, and not passed over", "The server's folder was moved, and Docker is open", "The server's folder was moved, and Docker is closed",
        "A server made by hand whose file is gone is old data too", "With nothing there nothing is asked, and Windows is asked once")
    @Test fun `PixelRelay Helper - Every known problem has its page, and trying again begins at the step where it stopped`() = proved("Every known problem has its page and its way on", "Something nobody thought of", "What Docker says when RomM does not come")
    @Test fun `PixelRelay Helper - A public network is changed only after Allow`() = proved("Handhelds cannot reach it yet", "With Windows, and the network at the end")
    @Test fun `PixelRelay Helper - The address is shown at the end and each time Set up server is chosen`() = proved("The whole way, from the first page to the games", "A server that is there already")
    @Test fun `PixelRelay Helper - Stop asks first and says what stays`() = proved("Stop asks first, and says what stays",
        "After Cancel a Yes in Windows' question changes nothing", "After Stop a Yes in Windows' question changes nothing", "After the program closed a Yes in Windows' question changes nothing",
        "Stop while the administrator part is at work: what it has begun it ends, and it does no more")
    @Test fun `PixelRelay Helper - What is found fills a field or a list and opens nothing`() = proved("Where the games come from: three places, each with what it wants, and a drive that appears by itself", "Which handheld: one way is chosen, only that one is on the page, and the player picks")

    /** The cases that no test above names: the talk over Wi-Fi, the cable, what is asked of Windows and Docker, and the rest. */
    @Test fun `every other case of PixelRelay Helper holds as well`() {
        assertEquals(emptyList(), run.cases.flatMap { (case, checks) -> checks.filterNot { it.first }.map { "$case: ${it.second}" } }, run.said)
        assertEquals(0, run.code, run.said)
    }

    private fun proved(vararg cases: String) {
        for (case in cases) {
            val checks = run.cases[case] ?: fail("no case \"$case\" was run:\n${run.said}")
            assertTrue(checks.isNotEmpty(), "\"$case\" checked nothing")
            assertEquals(emptyList(), checks.filterNot { it.first }.map { it.second }, case)
        }
    }

    /** What the tests said: for each case its checks, and whether each held. */
    private class Run(val code: Int, val said: String) {
        val cases: Map<String, List<Pair<Boolean, String>>> = buildMap {
            var now: MutableList<Pair<Boolean, String>>? = null
            for (line in said.lines()) when {
                line.startsWith("  ok    ") || line.startsWith("  FAIL  ") -> now?.add(line.startsWith("  ok") to line.substring(8))
                line.isNotBlank() && !line.startsWith(" ") -> now = mutableListOf<Pair<Boolean, String>>().also { put(line.trim().replace(NUMBERS, ""), it) }
            }
        }
    }

    private companion object {
        /** The numbers of the situations a case stands for, behind its name. */
        val NUMBERS = Regex(""" \([ABCD]\d+( [ABCD]\d+)*\)$""")
        val run: Run by lazy {
            val script = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "docs/REQUIREMENTS.md").exists() }.resolve("server/windows/tests/Run-Helper-Tests.ps1")
            val process = ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", script.path).directory(script.parentFile).redirectErrorStream(true).start()
            process.outputStream.close()
            // What it says is read beside the waiting, so that one that hangs is ended all the same.
            var said = ""; val reader = kotlin.concurrent.thread { said = process.inputStream.bufferedReader().readText() }
            if (!process.waitFor(10, TimeUnit.MINUTES)) process.destroyForcibly().waitFor()
            reader.join(10_000)
            Run(process.exitValue(), said)
        }
    }
}
