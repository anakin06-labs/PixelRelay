package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.RemoteRom
import io.github.anakin06labs.pixelrelay.core.Systems
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/*
 * Moving games over the cable (PR-SETUP-3.8, PR-SETUP-3.9, PR-SETUP-4.4), apart from how its pages are drawn: the one
 * package the app writes for the helper on the PC, what the helper's page says while the games move, how the games
 * arriving are counted, and how the helper itself is fetched. The app sends no game and moves none: it writes the
 * package, and counts.
 */

/** The one package (PR-SETUP-3.8, PR-PROJECT-2.7): what the helper on the PC reads, and nothing else passes between the two. */
object GamePackage {
    /** The folder in the handheld's internal shared storage that holds the package, the helper and the helper's result. */
    const val FOLDER = "PixelRelay"
    const val FILE = "package.json"
    const val RESULT = "helper-result.json"
    const val HELPER = "PixelRelay-Helper.cmd"
    /** What a game still arriving is named with: it gets its own name only once whole, and is no game until then. */
    const val PARTIAL = ".pixelrelay-partial"
    /** The number of the package's form. */
    const val FORM = 1

    data class Folder(val path: String, val storage: String)
    data class Up(val path: String, val bytes: Long, val console: String, val chosen: Boolean)
    data class Down(val file: String, val bytes: Long, val console: String, val to: String, val chosen: Boolean, val parts: List<String> = emptyList())

    data class Content(val made: Long, val handheld: String, val folders: List<Folder>, val onBoth: Int, val upload: List<Up>, val download: List<Down>) {
        /** How many games were chosen to upload, and to download. */
        val up: Int get() = upload.count { it.chosen }
        val down: Int get() = download.count { it.chosen }
    }

    /** What the helper wrote when its run ended: the package it was for, what it copied, and how many games it left as they are. */
    data class Result(val made: Long, val toServer: Int, val toHandheld: Int, val passedOver: Int, val left: Int)

    /** One written package, with what was already there before the helper ran: such a file says nothing of the helper's work. */
    class Run(val content: Content, val hadFiles: Set<String> = emptySet(), val hadRoms: Set<Pair<String, String>> = emptySet())

    /** Where a folder is, as the package says it. */
    fun storage(path: String): String = if (path.startsWith("/storage/emulated/") || path.startsWith("/sdcard")) "internal" else "sd"

    /**
     * Whether a game is offered to move. To upload: on this handheld, missing on the server, and one file: a game that
     * is several files here is not offered. To download: on the server only, under a file name.
     */
    fun offered(game: LibraryGame, upload: Boolean): Boolean =
        if (upload) game.here && !game.onServer && game.local!!.let { it.singleFile && it.members.isEmpty() && it.discs.isEmpty() && it.playlist == null }
        else !game.here && game.onServer && game.rom!!.fileName.isNotEmpty()

    /**
     * The package for what was chosen: every game missing on the server and every game the server alone has, each with
     * whether its system was ticked ([up], [down]). [console] gives the server's folder name for a system, [to] the
     * folder on this handheld a system's games go to, [parts] the files of a game the server keeps as a folder.
     */
    fun build(
        games: List<LibraryGame>, up: Set<String>, down: Set<String>, roots: List<String>, made: Long, handheld: String,
        console: (String) -> String, to: (String) -> String, parts: (RemoteRom) -> List<String>,
    ): Content = Content(
        made, handheld, roots.map { Folder(it, storage(it)) }, games.count { it.here && it.onServer },
        games.filter { it.here && !it.onServer }.map { game -> Up(game.local!!.path, game.local!!.sizeBytes, console(game.system), offered(game, true) && game.system in up) }.sortedBy { it.path },
        games.filter { offered(it, false) }.map { game ->
            val rom = game.rom!!; val chosen = game.system in down
            Down(rom.fileName, rom.sizeBytes, rom.platform, to(game.system), chosen, if (chosen && !rom.singleFile) parts(rom).also { check(it.isNotEmpty()) { "the server lists no files for ${rom.fileName}" } } else emptyList())
        }.sortedWith(compareBy({ it.console }, { it.file })),
    )

    private fun quoted(text: String): String = buildString {
        append('"')
        for (c in text) when {
            c == '"' -> append("\\\"")
            c == '\\' -> append("\\\\")
            c < ' ' -> append("\\u%04x".format(c.code))
            else -> append(c)
        }
        append('"')
    }

    /** The package as its file holds it: JSON, in the form the helper reads. */
    fun json(content: Content): String = buildString {
        append("{\n")
        append("  \"package\": $FORM,\n  \"run\": \"games\",\n  \"made\": ${content.made},\n  \"handheld\": ${quoted(content.handheld)},\n")
        append("  \"folders\": [").append(content.folders.joinToString(", ") { "{ \"path\": ${quoted(it.path)}, \"storage\": ${quoted(it.storage)} }" }).append("],\n")
        append("  \"onBoth\": ${content.onBoth},\n")
        append("  \"upload\": [").append(content.upload.joinToString(",") { "\n    { \"path\": ${quoted(it.path)}, \"bytes\": ${it.bytes}, \"console\": ${quoted(it.console)}, \"chosen\": ${it.chosen} }" })
        append(if (content.upload.isEmpty()) "],\n" else "\n  ],\n")
        append("  \"download\": [").append(content.download.joinToString(",") {
            "\n    { \"file\": ${quoted(it.file)}, \"bytes\": ${it.bytes}, \"console\": ${quoted(it.console)}, \"to\": ${quoted(it.to)}, \"chosen\": ${it.chosen}, \"parts\": [${it.parts.joinToString(", ", transform = ::quoted)}] }"
        })
        append(if (content.download.isEmpty()) "]\n" else "\n  ]\n")
        append("}\n")
    }

    /**
     * Writes the package into [folder], in the place of an older one, and takes the app's own old result file away: it was
     * for another package. Returns the two files, for Android's index, so that a PC sees them as they are now.
     */
    fun write(folder: File, content: Content): List<File> {
        check(folder.isDirectory || folder.mkdirs()) { "the folder for the package could not be made" }
        val result = File(folder, RESULT)
        result.delete()
        val at = File(folder, FILE); val fresh = File(folder, "$FILE.new")
        fresh.writeText(json(content), Charsets.UTF_8)
        java.nio.file.Files.move(fresh.toPath(), at.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        return listOf(at, result)
    }

    /** What the helper wrote at its end, or null while there is no such file or it cannot be read. */
    fun result(folder: File): Result? = runCatching {
        val read = org.json.JSONObject(File(folder, RESULT).readText(Charsets.UTF_8).removePrefix("\uFEFF"))
        if (read.getInt("package") != FORM) null
        else Result(read.getLong("made"), read.optInt("toServer"), read.optInt("toHandheld"), read.optInt("passedOver"), read.optJSONArray("left")?.length() ?: 0)
    }.getOrNull()

    private fun place(game: Down): File = File(game.to, game.file)

    /** Whether a game chosen to download is on this handheld whole: under its own name, with every file of it. One still arriving is not. */
    fun here(game: Down): Boolean = place(game).let { at -> if (game.parts.isEmpty()) at.isFile else game.parts.all { File(at, it).isFile } }

    /** What a run starts from: the chosen games' files that are here already, and the games the server lists already. */
    fun run(content: Content, roms: List<RemoteRom>): Run =
        Run(content, content.download.filter { it.chosen && here(it) }.map { place(it).path }.toSet(), roms.map { Systems.canon(it.platform) to it.fileName }.toSet())

    /** How many of the chosen games have arrived on this handheld, counted in its own games folders (PR-SETUP-3.9). */
    fun arrived(run: Run): Int = run.content.download.count { it.chosen && place(it).path !in run.hadFiles && here(it) }

    /** How many of the chosen games the server reports, in the folder and under the name they were sent to (PR-SETUP-3.9). */
    fun reported(run: Run, roms: List<RemoteRom>): Int {
        val there = roms.map { Systems.canon(it.platform) to it.fileName }.toSet() - run.hadRoms
        return run.content.upload.count { it.chosen && (Systems.canon(it.console) to File(it.path).name) in there }
    }
}

/** Move games: the helper's page while games move (PR-SETUP-3.8, PR-SETUP-3.9). The card, the four steps and "Continue" are the Server step's own. */
object MovePage {
    const val LINE = "Moving games over the cable"
    const val USB_OFF = "USB debugging is off"
    const val OPEN = "Open"

    /** The strip on top: what moves. */
    fun head(up: Int, down: Int): String = listOfNotNull("%,d to upload".format(up).takeIf { up > 0 }, "%,d to download".format(down).takeIf { down > 0 }).joinToString(" · ")

    /** Moving games needs USB debugging: while it is off, step 1 carries this line and this button, and neither when it is on. */
    fun usb(on: Boolean): Pair<String, String>? = if (on) null else USB_OFF to OPEN

    /** How far the move is: of the games chosen to download, how many arrived; of those chosen to upload, how many the server reports. */
    data class Progress(val down: Int, val arrived: Int, val up: Int, val reported: Int) {
        /** The one count the strip shows: the games arriving here, and after them, or with only Upload chosen, those the server reports. */
        val count: Pair<Int, Int> get() = if (down > 0 && (arrived < down || up == 0)) arrived to down else reported to up
        val whole: Boolean get() = arrived >= down && reported >= up
        val begun: Boolean get() = arrived + reported > 0
    }

    enum class End { NONE, DONE, STOPPED }

    /**
     * How the helper's run stands. It is done when every chosen game has arrived and the server reports every uploaded
     * one, or when the helper's own result names this package and left nothing. It has stopped when that result left
     * games as they are, or when the cable was pulled after games had begun to move. [cable]: null when Android does not say.
     */
    fun end(progress: Progress, made: Long, result: GamePackage.Result?, cable: Boolean?): End = when {
        progress.whole -> End.DONE
        result != null && result.made == made -> if (result.left == 0) End.DONE else End.STOPPED
        progress.begun && cable == false -> End.STOPPED
        else -> End.NONE
    }

    /** The waiting strip, once the helper is in the handheld's storage or games have begun to move. */
    fun strip(state: HelperFetch.State?, progress: Progress, end: End): Strip? = when {
        end == End.DONE -> Strip("Done", sign = Sign.SYNCED)
        end == End.STOPPED -> progress.count.let { (n, of) -> Strip("Stopped · %,d of %,d".format(n, of)) }
        progress.begun -> progress.count.let { (n, of) -> Strip("Arriving", count = "%,d of %,d".format(n, of), bar = true) }
        state != HelperFetch.State.Fetched -> null
        else -> Strip("Waiting for the helper", bar = true)
    }

    /** How full the bar is while games arrive; null while it only waits. */
    fun fraction(progress: Progress): Float? = progress.count.let { (n, of) -> if (!progress.begun || of == 0) null else n.toFloat() / of }

    /** "Continue" is dim until the helper is done, or has stopped. */
    fun main(end: End): Main = Main("Continue", end != End.NONE)

    /** Back is lit until games have begun to move, and again when the helper is done or has stopped. */
    fun backLit(progress: Progress, end: End): Boolean = end != End.NONE || !progress.begun

    fun disko(state: HelperFetch.State?, progress: Progress, end: End): Pair<Mood, String> = when {
        end == End.DONE -> Mood.DONE to "All moved. You can unplug me."
        end == End.STOPPED -> Mood.ALERT to "It stopped early."
        progress.begun -> Mood.CARRY to "Bringing them over."
        state == HelperFetch.State.Fetching -> Mood.WORKING to "One moment. Fetching my helper."
        state == HelperFetch.State.NoInternet -> Mood.ALERT to "I can't reach the internet."
        state is HelperFetch.State.Failed -> Mood.ALERT to HelperPage.NOT_FETCHED
        else -> Mood.HAPPY to "One trip to your PC."
    }
}

/**
 * The games that were uploaded, as the server reports them (PR-SETUP-3.9). The server lists a game only after it has
 * looked through its games again, so it is asked to ([scan], which returns the job; [ended] says when it is over), and
 * its list is read after ([roms]). One look at a time, and never sooner than [apart] after the last one was asked for.
 */
class UploadReport(private val run: GamePackage.Run, private val scan: () -> String, private val ended: (String) -> Boolean, private val roms: () -> List<RemoteRom>, private val apart: Long = 20_000) {
    private var job: String? = null
    private var askedAt = 0L
    var reported = 0
        private set

    /** One step, at the time [now]. Returns how many are reported. A server that does not answer leaves the count as it was. */
    fun step(now: Long): Int {
        if (reported >= run.content.up) return reported
        runCatching {
            val waiting = job
            if (waiting != null) { if (!ended(waiting)) return reported; job = null; reported = GamePackage.reported(run, roms()) }
            if (reported < run.content.up && now - askedAt >= apart) { askedAt = now; job = scan() }
        }
        return reported
    }

    /**
     * At the helper's end: the server is asked once more to look through its games, and waited for, at most [tries]
     * times [pause] apart, so that what went up is listed when the games are compared again. Returns how many are reported.
     */
    fun settle(tries: Int = 45, pause: () -> Unit = { Thread.sleep(2_000) }): Int {
        if (reported >= run.content.up) return reported
        runCatching {
            val asked = job ?: scan()
            job = asked
            for (turn in 0 until tries) { if (ended(asked)) break; pause() }
            job = null; reported = GamePackage.reported(run, roms())
        }
        return reported
    }
}

/**
 * Fetches the newest helper from the project's page into the handheld's storage (PR-SETUP-4.4). The app carries no
 * copy: with no internet, or with no such file on the page, it goes no further than "Retry" (PR-SETUP-4.5, PR-SETUP-4.6),
 * and says which of the two it is.
 * A file that is the newest already is kept. [known] and [remember] keep what the page said of the file last fetched;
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

    override fun fetch() {
        synchronized(this) { if (going) return; going = true }
        now.value = HelperFetch.State.Fetching
        start { try { now.value = fetchNow() } finally { going = false } }
    }

    /** One fetch, from start to end. Not for the main thread. */
    fun fetchNow(): HelperFetch.State {
        val file = File(folder, GamePackage.HELPER)
        val link = try {
            (java.net.URL(address).openConnection() as java.net.HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 20_000; instanceFollowRedirects = true; setRequestProperty("Accept-Encoding", "identity") }
                .also { connection -> connection.connect(); val answer = connection.responseCode; if (answer != 200) { connection.disconnect(); return HelperFetch.State.Failed(refused(answer)) } }
        } catch (error: Exception) { return HelperFetch.State.NoInternet }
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
        const val NO_ROOM = "No room on this handheld"
        const val FAILED = "Download failed"
        const val NOT_FOUND = "Helper not found"
        /**
         * The reason when the project's page answered, and not with the file (PR-SETUP-4.5): the internet is there, so "No
         * internet" would not be true. The page has no such file: the helper is not found. Any other answer: the download failed.
         */
        fun refused(answer: Int): String = if (answer == 404 || answer == 410) NOT_FOUND else FAILED
        /**
         * For trying the fetch before a release carries the helper: an address given to a debug build, and only one on this
         * handheld itself (a port passed on over the cable). Any other build, and any other address, gets the project's page.
         */
        fun trial(given: String?, debuggable: Boolean): String? = given?.takeIf { debuggable && Regex("http://127\\.0\\.0\\.1:\\d{2,5}/[A-Za-z0-9._-]+").matches(it) }
        /** Where the newest helper is: the latest release on the project's page. */
        fun address(project: String): String = "https://$project/releases/latest/download/${GamePackage.HELPER}"
    }
}
