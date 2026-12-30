package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.RemoteFile
import io.github.anakin06labs.pixelrelay.core.RemoteRom
import io.github.anakin06labs.pixelrelay.core.Systems
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/*
 * Moving games with PixelRelay Helper (PR-SETUP-3.8, PR-SETUP-3.9), apart from how its pages are drawn: what goes each
 * way, what the helper's page says while the games move, and how the games that went up are looked for on the server.
 * The talk with the helper is in HelperTalk.kt. How the helper is fetched is here too (PR-SETUP-4.4).
 */

/** What goes each way in one run (PR-SETUP-3.8, PR-PROJECT-2.7). */
object GamePackage {
    /** The folder in the handheld's internal shared storage a PC finds PixelRelay Helper in. */
    const val FOLDER = "PixelRelay"
    const val HELPER = "PixelRelay-Helper.exe"
    /** What an earlier version of the app put there in its place. */
    const val OLD_HELPER = "PixelRelay-Server-Setup.cmd"
    /** What a game still arriving is named with: it gets its own name only once whole, and is no game until then. */
    const val PARTIAL = ".pixelrelay-partial"

    data class Up(val path: String, val bytes: Long, val console: String)
    /** One game for this handheld. [key] is the library's; [parts] are its files when the server keeps it as a folder. */
    data class Down(val key: String, val system: String, val console: String, val rom: RemoteRom, val parts: List<RemoteFile> = emptyList()) {
        val bytes: Long get() = if (parts.isEmpty()) rom.sizeBytes else parts.sumOf { it.sizeBytes }
    }

    /** What goes each way, how many games are on [both] sides, and the names of those that stay since they are several files ([left]): the helper says both beside the two ways. */
    data class Content(val upload: List<Up>, val download: List<Down>, val both: Int = 0, val left: List<String> = emptyList()) {
        val upBytes: Long get() = upload.sumOf { it.bytes }
        val downBytes: Long get() = download.sumOf { it.bytes }
    }

    /** One run: what is to move, and the games the server listed before it. */
    class Run(val content: Content, val hadRoms: Set<Pair<String, String>> = emptySet())

    /**
     * Whether a game can move. To the server: on this handheld, missing there, and one file: a game that is several files
     * here is not taken. To this handheld: on the server only, under a file name.
     */
    fun offered(game: LibraryGame, upload: Boolean): Boolean =
        if (upload) game.here && !game.onServer && game.local!!.let { it.singleFile && it.members.isEmpty() && it.discs.isEmpty() && it.playlist == null }
        else !game.here && game.onServer && game.rom!!.fileName.isNotEmpty()

    /**
     * What can go: every game missing on the server, and every game this handheld lacks, unless it has no games folder to put
     * them in ([download]). [console] gives the server's folder name for a system, [parts] the files of a game the server keeps
     * as a folder: one without any is left out.
     */
    fun build(games: List<LibraryGame>, console: (String) -> String, parts: (RemoteRom) -> List<RemoteFile>, download: Boolean = true): Content {
        val left = games.filter { it.here && (!it.onServer && !offered(it, true) || it.partThere) }.map { it.local!!.fileName }.toMutableList()
        return Content(
        games.filter { offered(it, true) }.map { Up(it.local!!.path, it.local!!.sizeBytes, console(it.system)) }.sortedBy { it.path },
        games.filter { download && offered(it, false) }.mapNotNull { game ->
            val rom = game.rom!!
            if (rom.singleFile) Down(game.key, game.system, rom.platform, rom) else parts(rom).takeIf { it.isNotEmpty() }?.let { Down(game.key, game.system, rom.platform, rom, it) } ?: null.also { left += rom.fileName }
        }.sortedWith(compareBy({ it.console }, { it.rom.fileName })),
        both = games.count { it.here && it.onServer && !it.partThere }, left = left,
        )
    }

    private fun listed(roms: List<RemoteRom>): Set<Pair<String, String>> = roms.map { Systems.canon(it.platform) to it.fileName }.toSet()

    fun run(content: Content, roms: List<RemoteRom>): Run = Run(content, listed(roms))

    /** How many of the games that went up the server reports, in the folder and under the name they were sent to (PR-PROJECT-2.12). */
    fun reported(run: Run, roms: List<RemoteRom>): Int {
        val there = listed(roms) - run.hadRoms
        return run.content.upload.count { (Systems.canon(it.console) to File(it.path).name) in there }
    }
}

/** How the talk with the helper stands, for every page that shows it: one for as long as the app runs (PR-SETUP-3.22). */
data class MoveState(
    val stage: Stage = Stage.NONE, val run: GamePackage.Run? = null,
    /** Of the games that move in this run, both ways together, how many have arrived whole. */
    val arrived: Int = 0, val total: Int = 0,
    /** The games that have arrived on this handheld, by system. */
    val here: Map<String, Int> = emptyMap(),
    /** What is still to come to this handheld, in bytes. */
    val coming: Long = 0,
    /** The games of this run that come to this handheld, by system. */
    val expected: Map<String, Int> = emptyMap(),
    /** How many bytes of this run have moved, of how many. */
    val bytes: Long = 0, val allBytes: Long = 0,
    /** How many games have come to the server from the PC since the page was opened, once no more are coming. */
    val newGames: Int? = null,
) {
    enum class Stage {
        NONE, WAITING,
        /** The helper is there, and this handheld is in its list. */
        CONNECTED,
        /** Another handheld is on. */
        BUSY,
        /** The helper is of another version, and the two do not talk. */
        OTHER,
        MOVING,
        /** The games are copied, and the server looks through its library. */
        READING,
        DONE,
        /** It went to its end, and some games were not copied: the helper says which. */
        SOME,
        /** It was stopped in the helper, or the connection broke. */
        STOPPED,
    }
    val moving: Boolean get() = stage == Stage.MOVING || stage == Stage.READING
    val ended: Boolean get() = stage == Stage.DONE || stage == Stage.SOME || stage == Stage.STOPPED
}

/** The helper's page: what it says at every stage. Titles are states, lines are values or the next thing to do; only Disko talks. */
object MovePage {
    const val HEADING = "PIXELRELAY HELPER"
    const val LINE = "Copies your games between PC, server and handheld"
    /** What is done on the PC, by the names that stand on the helper's own buttons. */
    val STEPS = listOf(
        HelperStep("Open PixelRelay Helper on your PC", "Get it: " + ServerGuideWords.ADDRESS),
        HelperStep("Select Transfer games"),
        HelperStep("Choose where your games are", "On the PC: Add to server\nOn this handheld: Sync with handheld"),
    )

    private fun copied(n: Int) = LibraryStep.games(n) + " copied"
    /** The games that are new on the server, and never how many it has in all. */
    private fun came(n: Int) = if (n == 1) "1 new game" else "%,d new games".format(n)
    /** Games that came to the server from the PC: said only while this handheld has nothing else to say. */
    private fun fromPc(now: MoveState) = now.newGames != null && (now.stage == MoveState.Stage.WAITING || now.stage == MoveState.Stage.BUSY || now.stage == MoveState.Stage.CONNECTED)

    /**
     * How it stands: [text], and [state] under it. Once the helper sees this handheld, what is to be pressed there: where, and the way by
     * the names that stand there, the last one in bold.
     */
    data class Said(val state: String, val text: String = "", val where: String = "", val path: String = "", val press: String = "", val bar: Boolean = false, val sign: Sign? = null, val address: Boolean = false) {
        val onPc: Boolean get() = where.isNotEmpty()
    }

    /** Null while the three steps are still to be done. */
    fun said(now: MoveState, name: String): Said? = "%,d of %,d games".format(now.arrived, now.total).let { count ->
        when (now.stage) {
            MoveState.Stage.MOVING -> Said("Copying", count, bar = true)
            MoveState.Stage.READING -> Said("Updating server library", copied(now.arrived), bar = true)
            MoveState.Stage.DONE -> Said("Complete", copied(now.arrived), sign = Sign.SYNCED)
            MoveState.Stage.SOME -> Said("%,d failed".format(now.total - now.arrived), "$count copied")
            MoveState.Stage.STOPPED -> Said("Stopped", "$count copied")
            else -> if (fromPc(now)) Said("Server library updated", came(now.newGames!!), sign = Sign.SYNCED) else when (now.stage) {
                MoveState.Stage.CONNECTED -> Said("Helper connected", where = HELPER, path = "$name › ", press = "Select", sign = Sign.SYNCED)
                MoveState.Stage.BUSY -> Said("Helper in use", "Another handheld connected", bar = true)
                MoveState.Stage.OTHER -> Said("Download the latest version", "Helper update required", address = true)
                else -> null
            }
        }
    }
    private const val HELPER = "In PixelRelay Helper on your PC:"

    /** How full the bar is while games are copied, by their size; null while it only waits. */
    fun fraction(now: MoveState): Float? = if (now.stage != MoveState.Stage.MOVING) null else if (now.allBytes > 0) (now.bytes.toFloat() / now.allBytes).coerceIn(0f, 1f) else if (now.total > 0) now.arrived.toFloat() / now.total else null

    /** "Continue" leads back to the library: there once games have come, and not while the player is at the PC. */
    fun main(now: MoveState): Main? = Main("Continue", true).takeIf { now.ended && now.arrived > 0 || fromPc(now) }

    fun disko(now: MoveState): Pair<Mood, String> = when (now.stage) {
        MoveState.Stage.MOVING -> Mood.CARRY to "Bringing them over."
        MoveState.Stage.READING -> Mood.CARRY to "Almost there."
        MoveState.Stage.DONE -> Mood.DONE to "All copied."
        MoveState.Stage.SOME -> Mood.HAPPY to "%,d to check.".format(now.total - now.arrived)
        MoveState.Stage.STOPPED -> Mood.HAPPY to "It stopped early."
        else -> if (fromPc(now)) Mood.DONE to "New games!" else when (now.stage) {
            MoveState.Stage.CONNECTED -> Mood.DONE to "It sees me!"
            MoveState.Stage.BUSY -> Mood.HAPPY to "I'll wait my turn."
            MoveState.Stage.OTHER -> Mood.HAPPY to "It needs an update."
            else -> Mood.HAPPY to "One trip to your PC."
        }
    }
}

/**
 * The games that went up, as the server reports them (PR-PROJECT-2.12). The server lists a game only after it has looked
 * through its games again: at the end of a run it is asked to ([scan], which returns the job; [ended] says when it is
 * over), and its list is read after ([roms]).
 */
class UploadReport(private val run: GamePackage.Run, private val scan: () -> String, private val ended: (String) -> Boolean, private val roms: () -> List<RemoteRom>) {
    /** Waits for the server at most [tries] times [pause] apart. Returns how many games are reported; none when the server does not answer. */
    fun settle(tries: Int = 45, pause: () -> Unit = { Thread.sleep(2_000) }): Int = runCatching {
        val asked = scan()
        for (turn in 0 until tries) { if (ended(asked)) break; pause() }
        GamePackage.reported(run, roms())
    }.getOrDefault(0)
}

/**
 * Fetches the newest helper from the project's page into the handheld's storage (PR-SETUP-4.4). The app carries no
 * copy: with no internet, or with no such file on the page, it goes no further than "Retry" (PR-SETUP-4.5, PR-SETUP-4.6),
 * and says which of the two it is.
 * With no internet the one fetched before is used, when it is still there. A file that is the newest already is kept. [known] and [remember] keep what the page said of the file last fetched;
 * [visible] hands the file to Android's index, so that a PC sees it.
 */
class HelperFetcher(
    private val address: String, private val folder: File, private val scratch: File,
    private val known: () -> String?, private val remember: (String) -> Unit, private val visible: (File) -> Unit,
    private val start: (() -> Unit) -> Unit = { work -> kotlin.concurrent.thread(name = "pixelrelay-helper") { work() } },
) : HelperFetch {
    private val now = MutableStateFlow<HelperFetch.State>(HelperFetch.State.Fetching)
    override val state: StateFlow<HelperFetch.State> get() = now
    @Volatile private var going = false

    override fun fetch() = begin(quiet = false)
    override fun again() = begin(quiet = true)

    private fun begin(quiet: Boolean) {
        synchronized(this) { if (going) return; going = true }
        if (!quiet) now.value = HelperFetch.State.Fetching
        start { try { now.value = fetchNow() } finally { going = false } }
    }

    /** One fetch, from start to end. Not for the main thread. */
    fun fetchNow(): HelperFetch.State = fetchFile().also {
        // Once the helper is there whole the script of an earlier version goes, by its very name: two files for the PC side by side would only be asked about.
        if (it == HelperFetch.State.Fetched) File(folder, GamePackage.OLD_HELPER).let { old -> if (old.isFile && old.delete()) visible(old) }
    }

    private fun fetchFile(): HelperFetch.State {
        val file = File(folder, GamePackage.HELPER)
        val link = try {
            (java.net.URL(address).openConnection() as java.net.HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 20_000; instanceFollowRedirects = true; setRequestProperty("Accept-Encoding", "identity"); setRequestProperty("User-Agent", "PixelRelay") }
                .also { connection -> connection.connect(); val answer = connection.responseCode; if (answer != 200) { connection.disconnect(); return HelperFetch.State.Failed(refused(answer)) } }
        } catch (error: Exception) {
            // The one fetched before does as well, when it is whole: its size is the last part of what was kept of it.
            val whole = file.isFile && known()?.substringAfterLast('|')?.toLongOrNull().let { it != null && it > 0 && it == file.length() }
            if (whole) visible(file)
            return if (whole) HelperFetch.State.Fetched else HelperFetch.State.NoInternet
        }
        try {
            val length = link.contentLengthLong
            // What the page says of its file: the same as last time, with that file still here, and nothing is fetched again.
            val mark = (link.getHeaderField("ETag") ?: link.getHeaderField("Last-Modified")).orEmpty() + "|" + length
            if (mark.length > 3 && mark == known() && file.isFile && (length < 0 || file.length() == length)) { visible(file); return HelperFetch.State.Fetched }
            scratch.parentFile?.mkdirs()
            if (length > 0 && (folder.takeIf { it.isDirectory } ?: folder.parentFile)?.usableSpace?.let { it in 1 until length + (1L shl 20) } == true) return HelperFetch.State.Failed(NO_ROOM)
            link.inputStream.use { from -> scratch.outputStream().use { from.copyTo(it) } }
            if (scratch.length() == 0L || (length >= 0 && scratch.length() != length)) return HelperFetch.State.Failed(FAILED)
            if (!(folder.isDirectory || folder.mkdirs())) return HelperFetch.State.Failed(FAILED)
            val part = File(folder, GamePackage.HELPER + GamePackage.PARTIAL)
            scratch.copyTo(part, overwrite = true)
            java.nio.file.Files.move(part.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            remember(mark); visible(file)
            return HelperFetch.State.Fetched
        } catch (error: Exception) {
            return HelperFetch.State.Failed(if (error.message.orEmpty().contains("ENOSPC") || error.message.orEmpty().contains("No space")) NO_ROOM else FAILED)
        } finally { runCatching { link.disconnect() }; scratch.delete() }
    }

    companion object {
        const val NO_ROOM = "Not enough storage"
        const val FAILED = "Download failed"
        const val NOT_FOUND = "File not found"
        /**
         * The reason when the project's page answered, and not with the file (PR-SETUP-4.5): the internet is there, so "No
         * internet" would not be true. The page has no such file: the file is not found. Any other answer: the download failed.
         */
        fun refused(answer: Int): String = if (answer == 404 || answer == 410) NOT_FOUND else FAILED
        /**
         * For trying the fetch before a release carries the server setup: an address given to a debug build, and only one on this
         * handheld itself (a port passed on over the cable). Any other build, and any other address, gets the project's page.
         */
        fun trial(given: String?, debuggable: Boolean): String? = given?.takeIf { debuggable && Regex("http://127\\.0\\.0\\.1:\\d{2,5}/[A-Za-z0-9._-]+").matches(it) }
        /** Where the newest server setup is: the latest release on the project's page. */
        fun address(project: String): String = "https://$project/releases/latest/download/${GamePackage.HELPER}"
    }
}
