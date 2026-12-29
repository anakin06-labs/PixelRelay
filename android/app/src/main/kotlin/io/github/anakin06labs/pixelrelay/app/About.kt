package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import io.github.anakin06labs.pixelrelay.core.RollingLog
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.delay

/**
 * What the app keeps for when something goes wrong (PR-PROJECT-1): the last crash, the errors, and what each look did. The way of each
 * save is a record of its own ([io.github.anakin06labs.pixelrelay.core.Recorder]). All of them are always on, each within a size of its own, so that the many lines of
 * an ordinary hour push out no error. They are files inside the app's own storage. Nothing here is ever sent anywhere by the app; the
 * user can share them. A server's address and the sign-in token are never written down, and what is shared is gone through once more.
 */
object Diag {
    private lateinit var folder: File
    /** Errors, crashes, and what is rare. */
    private lateinit var log: RollingLog
    /** What an ordinary hour is made of. */
    private lateinit var routine: RollingLog
    /** Lines of the routine that are not in the file yet: many come at once, and each write costs. */
    private val waiting = StringBuilder()
    private var store: Store? = null
    private var about: () -> String = { "" }

    val crashFile: File get() = File(folder, "crash.txt")

    /** Called once, as the app starts: from then on a crash is written down before the app goes. */
    fun init(context: Context, store: Store) {
        if (::folder.isInitialized) return
        val app = context.applicationContext
        keepIn(app, store)
        about = { describe(app) }
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                crashFile.writeText(about() + "\nWhen: " + stamp(System.currentTimeMillis()) + "\nThread: " + thread.name + "\n\n" + android.util.Log.getStackTraceString(error))
                note("CRASH " + error.javaClass.name + ": " + error.message); written()
            }
            // Android's own handling still runs: the app closes as it would have.
            before?.uncaughtException(thread, error)
        }
    }

    /** Where the files are, and whose server and token are never written into them. A test begins with its own. */
    internal fun keepIn(app: Context, store: Store) {
        folder = File(app.filesDir, "diag").apply { mkdirs() }
        log = RollingLog(File(folder, "tech.log"), 512L shl 10); routine = RollingLog(File(folder, "routine.log"), 1L shl 20)
        this.store = store
    }

    /** The app, the build and the device, as the first lines of anything that is shared. */
    private fun describe(context: Context): String {
        val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        val debug = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        return "PixelRelay ${info?.versionName} (${info?.longVersionCode})" + (if (debug) " test build" else "") +
            "\nDevice: ${Build.MANUFACTURER} ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    }

    private fun stamp(millis: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(millis))

    /** Something failed. Always written down, with where it came from. */
    fun error(where: String, error: Throwable) {
        if (!::log.isInitialized) return
        val trace = error.stackTrace.take(8).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName + ":" + it.lineNumber }
        note("ERROR $where: ${error.javaClass.simpleName}: ${error.message} [$trace]")
    }

    /** A line for the technical log that is always kept: rare, and worth having afterward. */
    fun note(text: String) { if (::log.isInitialized) runCatching { log.add("${System.currentTimeMillis()}\t${scrub(text, storage = false).replace('\t', ' ')}") } }

    /** Detailed logging lasts an hour and then stops by itself, so it is never left on by accident. */
    val detailed: Boolean get() = (store?.text("detailUntil")?.toLongOrNull() ?: 0) > System.currentTimeMillis()
    val detailedMinutesLeft: Int get() = (((store?.text("detailUntil")?.toLongOrNull() ?: 0) - System.currentTimeMillis()) / 60_000).toInt().coerceAtLeast(0)
    /** Test builds only: detailed notes for a whole session, so that a long test is recorded to its end. */
    fun setDetailedFor(hours: Int) { store?.setText("detailUntil", (System.currentTimeMillis() + hours.coerceIn(1, 24) * 3_600_000L).toString()); note("Detailed logging on for $hours hours.") }
    fun setDetailed(on: Boolean) {
        store?.setText("detailUntil", if (on) (System.currentTimeMillis() + 3_600_000).toString() else "0")
        note(if (on) "Detailed logging on for an hour." else "Detailed logging off.")
    }

    /** What a look did, and what was seen: always kept, apart from the errors, and written in one go now and then. */
    fun detail(text: String) {
        if (!::routine.isInitialized) return
        runCatching {
            val full = synchronized(waiting) { waiting.append(System.currentTimeMillis()).append('\t').append(text.replace('\n', ' ').replace('\t', ' ')).append('\n'); waiting.length >= WRITTEN_AT }
            if (full) written()
        }
    }

    /** The same, written down at once: what is known of the game in hand is what is asked for when Android stops the app in the middle of it. */
    fun now(text: String) { detail(text); if (::routine.isInitialized) kotlin.concurrent.thread(name = "pixelrelay-diag") { written() } }

    /** Writes down what waits of the routine. */
    fun written() {
        if (!::routine.isInitialized) return
        val text = synchronized(waiting) { waiting.toString().also { waiting.setLength(0) } }
        if (text.isNotEmpty()) runCatching { routine.addAll(scrub(text, storage = false).removeSuffix("\n").split('\n')) }
    }
    private const val WRITTEN_AT = 8_192

    /** How long a part of a look took: only while detailed logging is on, in a test build. */
    fun times(text: String) { if (detailed) detail(text) }

    fun lastCrash(): Pair<Long, String>? = crashFile.takeIf { it.isFile }?.let { it.lastModified() to it.readText() }
    fun clearCrash() { crashFile.delete() }

    /**
     * Takes out what should not travel: where the server is, the token it gave this device, the device's
     * own identifier, and the names Android gives this device's storage. Game and save names stay: they
     * are what makes a log worth reading.
     */
    fun scrub(text: String, /** The card's name as well, which the app itself goes by. */ storage: Boolean = true, /** Servers known from elsewhere, by their names in the network. */ hosts: Set<String> = emptySet()): String {
        var out = text
        store?.token?.takeIf { it.length >= 6 }?.let { out = out.replace(it, "<token>") }
        store?.deviceId?.takeIf { it.length >= 6 }?.let { out = out.replace(it, "<device>") }
        store?.serverUrl?.let { url -> out = out.replace(url, "<server>") }
        // Every address, whoever's it is, but for the page the app itself comes from.
        out = ADDRESS.replace(out) { if (it.groupValues[1].let { host -> host == "github.com" || host == "api.github.com" }) it.value else "<server>" }
        for (named in NAMED) out = named.replace(out) { it.groupValues[1] + "<server>" }
        for (host in hosts + listOfNotNull(hostOf(store?.serverUrl))) out = Regex("(?<![\\w.-])" + Regex.escape(host) + "(?![\\w-])(:\\d+)?", RegexOption.IGNORE_CASE).replace(out, "<server>")
        out = NUMBERS.replace(out, "<address>").replace(OWN_NAME, "pixelrelay-<device>")
        return if (storage) out.replace(CARD, "/storage/<card>") else out
    }
    private val ADDRESS = Regex("https?://\\[?([^/\\s:\"'\\]<>]+)[^\\s\"'<>]*", RegexOption.IGNORE_CASE)
    /** How the system names a server in the errors of a connection. */
    private val NAMED = listOf(Regex("(resolve host \")[^\"]+"), Regex("((?:Failed to connect to|connect to|connection to|Unable to connect to) )/?[^\\s,()]+", RegexOption.IGNORE_CASE), Regex("(Hostname )\\S+", RegexOption.IGNORE_CASE))
    /** A version of an installed app can look like an address of the network. It is known to be one here, and comes back once the addresses are taken out. */
    private const val DOT = '\u0001'
    private fun versionOf(context: Context, packageName: String): String? = runCatching { context.packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull()?.replace(DOT, ' ')?.replace('.', DOT)
    private val NUMBERS = Regex("\\b\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\b")
    private val CARD = Regex("/storage/[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")
    private val OWN_NAME = Regex("pixelrelay-[0-9a-f]{12,}")
    private fun hostOf(url: String?): String? = runCatching { Uri.parse(url).host }.getOrNull()?.takeIf { it.isNotEmpty() }

    /** The servers that lines of an earlier version name, and those connected before: their names are taken out of everything that is shared. */
    private fun hostsIn(texts: List<String>): Set<String> = (texts.flatMap { text -> CONNECTED.findAll(text).map { it.groupValues[1] }.toList() } + store?.textsStarting("server:")?.values.orEmpty())
        .mapNotNull { hostOf(if ("://" in it) it else "http://$it") }.toSet() - setOf("github.com", "api.github.com")
    private val CONNECTED = Regex("(?:Connected to|approved again on) (\\S+?)\\.?(?=\\s|$)", RegexOption.MULTILINE)

    /**
     * How the app stands at this moment, written out in full: what it is allowed to do, where it found
     * each emulator's saves, every save with its state and the reason for it, why Android last closed the
     * app, and the app's own recent lines in the system log. This is what answers "it does not see my
     * saves" and "it will not sync", which a crash report never could. Never called on the main thread:
     * it asks the server its version and may look into folders.
     */
    fun snapshot(context: Context, engine: Engine): String = buildString {
        fun part(title: String, body: () -> String) { append("\n== ").append(title).append(" ==\n").append(runCatching(body).getOrElse { "could not be read: " + it }).append('\n') }
        val store = engine.store
        val state = engine.snapshot.value
        val installed = Emulators.installed(context)
        part("PERMISSIONS") {
            val network = context.getSystemService(android.net.ConnectivityManager::class.java).let { c -> c.getNetworkCapabilities(c.activeNetwork) }
            listOf(
                "All files: " + Engine.hasAllFilesAccess(),
                "Notifications: " + (context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED),
                "Battery unrestricted: " + context.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
                "Usage access: " + Foreground.allowed(context),
                "Display over other apps: " + Feedback.canShowPill(context),
                "Unlock (protected saves) paired: " + ProtectedAccess.paired(context),
                "Network: " + when { network == null -> "none"; network.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"; network.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"; else -> "other" },
            ).joinToString("\n")
        }
        part("SETTINGS") {
            listOf(
                "Setup done: " + store.setupDone, "First sync done: " + store.firstSyncDone, "Paused: " + store.pausedAll, "Save states: " + engine.statesOn,
                "No new save flagged after: ${engine.flagAfter} openings, ${engine.flagHours} h apart",
                "Pass running: " + state.running + ", waiting for a save to settle: " + state.settling,
                "Problem shown: " + (state.problem ?: "none"), "Last problem: " + (store.lastProblem ?: "none"),
            ).joinToString("\n")
        }
        part("ROMM") {
            if (!store.paired) "Not connected" else {
                // RomM answers this without a sign-in; it is how the app tells which RomM it is talking to.
                val reply = runCatching {
                    (java.net.URL(store.serverUrl!!.trimEnd('/') + "/api/heartbeat").openConnection() as java.net.HttpURLConnection).run {
                        connectTimeout = 3_000; readTimeout = 3_000
                        responseCode.toString() + " " + runCatching { inputStream.bufferedReader().readText() }.getOrDefault("")
                    }
                }
                val text = reply.getOrNull()
                "Connected. Reached now: " + (text != null) + "\nVersion: " + (text?.let { Regex("\"VERSION\"\\s*:\\s*\"([^\"]+)\"").find(it)?.groupValues?.get(1) } ?: "unknown") +
                    (reply.exceptionOrNull()?.let { "\nError: " + it } ?: "") + "\nPlain http: " + store.serverUrl!!.startsWith("http://")
            }
        }
        part("FOLDERS") {
            val saves = store.savesFolder
            val lines = mutableListOf("RetroArch saves folder: " + saves, "Save states folder: " + store.text("src:states"), "Games folders: " + engine.library.romsRoots.joinToString { it.path })
            // The shape of the saves folder, not its contents: each folder in it and how many files of each kind it holds.
            saves?.let(::File)?.takeIf { it.isDirectory }?.let { root ->
                fun kinds(dir: File) = dir.listFiles().orEmpty().filter { it.isFile }.groupingBy { it.extension.lowercase().ifEmpty { "(none)" } }.eachCount().entries.joinToString(", ") { "${it.value} .${it.key}" }
                lines += "Saves folder, top level: " + kinds(root).ifEmpty { "no files" }
                root.listFiles().orEmpty().filter { it.isDirectory }.sortedBy { it.name }.take(60).forEach { lines += "  " + it.name + "/: " + kinds(it).ifEmpty { "no files" } + it.listFiles().orEmpty().count { c -> c.isDirectory }.let { n -> if (n > 0) ", $n folders" else "" } }
            }
            lines.joinToString("\n")
        }
        part("EMULATORS") {
            installed.joinToString("\n") { found ->
                val id = found.emulator.id
                val version = versionOf(context, found.packageName)
                val head = "${found.label} [$id] ${found.packageName} $version: " + (if (!Emulators.synced(id)) "Soon" else if (!engine.chosen(id)) "not picked" else "picked, link " + engine.linkOf(context, found).name)
                val cards = if (id in Engine.CARD_EMULATORS && engine.chosen(id)) engine.cardPaths(id).map { "    card: $it" } else emptyList()
                val sources = SaveSources.under(id).filter { engine.chosen(id) }.map { source ->
                    val tree = runCatching { engine.treeOf(source) }.getOrNull()
                    "    ${source.id}: " + (tree?.let { (it as? io.github.anakin06labs.pixelrelay.core.FileTree)?.path ?: it.javaClass.simpleName } ?: "not found") +
                        ", " + state.statuses.count { it.source == source.id } + " saves" + (store.text("src:$id")?.let { ", folder set by hand" } ?: "")
                }
                (listOf(head) + cards + sources).joinToString("\n")
            }
        }
        part("SAVES (${state.statuses.size})") {
            state.statuses.sortedWith(compareBy({ it.state.name }, { it.title })).joinToString("\n") { "${it.state.name} | ${it.source ?: it.platform ?: "-"} | ${it.title} | ${it.path ?: "not on device"} | ${it.detail}" }
        }
        part("WHY ANDROID LAST CLOSED THE APP") {
            val names = mapOf(1 to "exited itself", 2 to "signalled", 3 to "low memory", 4 to "crash", 5 to "native crash", 6 to "not responding (froze)", 7 to "failed to start", 8 to "permission change", 9 to "too many resources", 10 to "closed by the user", 11 to "user stopped", 12 to "dependency died", 13 to "other", 14 to "frozen by the system")
            context.getSystemService(android.app.ActivityManager::class.java).getHistoricalProcessExitReasons(context.packageName, 0, 8)
                .joinToString("\n") { stamp(it.timestamp) + "  " + (names[it.reason] ?: "reason ${it.reason}") + (it.description?.let { d -> " ($d)" } ?: "") }.ifEmpty { "nothing recorded" }
        }
        part("THE APP'S OWN RECENT LINES IN THE SYSTEM LOG") {
            val process = ProcessBuilder("logcat", "-d", "-t", "300", "--pid=" + android.os.Process.myPid()).redirectErrorStream(true).start()
            process.inputStream.bufferedReader().readText()
        }
    }

    /** The files of what is shared, each by its name, with what must not travel taken out of all of them (PR-PROJECT-1.6, PR-PROJECT-1.8). */
    fun parts(context: Context, engine: Engine): List<Pair<String, String>> {
        engine.noteFiles(); written()
        val states = engine.snapshot.value.statuses.groupingBy { it.state.name }.eachCount().entries.joinToString(", ") { "${it.value} ${it.key}" }
        val emulators = Emulators.installed(context).joinToString("\n") { found ->
            val version = versionOf(context, found.packageName)
            "  ${found.label} $version" + (if (engine.chosen(found.emulator.id)) " (looked after)" else "")
        }
        val state = snapshot(context, engine)
        // How each save stands by its last step, where that did not end its way: what happened, and no word on whether anything is wrong.
        val open = engine.record.open()
        val summary = about() + "\nShared: " + stamp(System.currentTimeMillis()) + "\nTheme: " + (if (Px.dark) "dark" else "light") +
            "\nRomM: " + (if (engine.store.paired) "connected" else "not connected") + (Regex("(?m)^Version: (.+)$").find(state)?.let { ", version " + it.groupValues[1] } ?: "") + "\nSaves: $states" +
            "\nLast crash: " + (crashFile.takeIf { it.isFile }?.let { stamp(it.lastModified()) } ?: "none") + "\nEmulators:\n$emulators\n" +
            "\n== SAVES WHOSE LAST STEP IS NOT AN ARRIVAL (${open.size}) ==\n" + open.joinToString("") { said(it) + "\n" }
        fun dated(lines: List<String>) = lines.joinToString("\n") { line ->
            val (at, what) = line.split('\t', limit = 2).let { (it[0].toLongOrNull() ?: 0L) to it.getOrElse(1) { "" } }
            stamp(at) + "  " + what
        }
        val all = listOf(
            "about.txt" to summary, "saves.txt" to engine.record.lines().joinToString("\n", transform = ::said), "state.txt" to state, "crash.txt" to crashFile.takeIf { it.isFile }?.readText().orEmpty(),
            "technical.txt" to dated(log.lines()), "routine.txt" to dated(routine.lines()), "activity.txt" to dated(File(context.filesDir, "activity.log").let { if (it.isFile) it.readLines() else emptyList() }),
        )
        val hosts = hostsIn(all.map { it.second })
        return all.filter { it.second.isNotEmpty() }.map { (name, text) -> name to scrub(text, hosts = hosts).replace(DOT, '.') }
    }

    /** One step of a save, as a line to be read. */
    private fun said(line: io.github.anakin06labs.pixelrelay.core.Recorder.Line): String =
        stamp(line.at) + "  " + line.emulator + " | " + line.title + " | " + line.step.said + (if (line.why.isEmpty()) "" else ": " + line.why) + (if (line.tie.isEmpty()) "" else "  [" + line.tie + "]")

    /** One zip of everything worth sending: a summary, the way of each save, how the app stands, the last crash, the errors, the routine and the activity. */
    fun bundle(context: Context, engine: Engine): File {
        val out = File(context.cacheDir, "share").apply { mkdirs() }.resolve("pixelrelay-logs.zip")
        ZipOutputStream(out.outputStream()).use { zip -> for ((name, text) in parts(context, engine)) { zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry() } }
        return out
    }

    /**
     * Puts the zip in the device's Download folder, for a handheld with nothing to share to: from there
     * it can be copied off over USB or picked up by any file manager. Gives back where it went.
     */
    fun save(context: Context, engine: Engine): File {
        val folder = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
        return bundle(context, engine).copyTo(File(folder, "pixelrelay-logs.zip"), overwrite = true)
    }

    /** Whether a file could not be written for want of room. */
    fun full(error: Throwable): Boolean = generateSequence(error) { it.cause }.any { "ENOSPC" in it.message.orEmpty() || "space left" in it.message.orEmpty() }

    /** What another app is given to read the file by. Android's own way does not know the paths of a PC, where a test puts its own in its place. */
    @Volatile internal var handedAs: (Context, File) -> Uri = { context, file -> androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".logs", file) }

    /** Hands the zip to Android's own share sheet. The user picks where it goes. */
    fun share(context: Context, file: File) {
        val uri = handedAs(context, file)
        val send = Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Share logs").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** A build made to be tested, which has the developer tools. For tests of what users get, [builtForUsers] says otherwise. */
internal fun developmentBuild(context: Context): Boolean = !builtForUsers && context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
@Volatile internal var builtForUsers = false

/**
 * About (PR-SCREEN-5), opened from "More": a page of rows like a part of Settings, with Back and "More" in the bar and its
 * name on the right. The app's name with its version, its license, and in a development build the developer tools.
 */
@Composable
fun AboutScreen(engine: Engine, open: (String) -> Unit, back: () -> Unit, runSetup: () -> Unit) {
    val context = LocalContext.current
    // The project's page is asked as About is opened (PR-PROJECT-4.1). Without an answer the version stands alone.
    val updater = remember { Updates.of(engine, context) }
    val update by updater.state.collectAsState()
    LaunchedEffect(Unit) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { updater.look(opened = true) } } }
    val going = update is UpdateState.Downloading || update is UpdateState.Installing
    // A file that is not genuine is not tried again: nothing is offered until the page is asked again.
    val newer = update.of?.takeIf { (update as? UpdateState.Failed)?.again != false }?.version
    val rows = SettingsParts.about(remember { Engine.appVersion(context) }, developmentBuild(context), newer, going)
    Box(Modifier.fillMaxSize()) {
        // The page opens with the highlight on its first row.
        RowsUnderBar("About/PixelRelay") {
            for (row in rows) SetRow("About/" + row.id, row, {
                when (row.id) {
                    // The same as "Update" on Home: the bottom card shows how far it is.
                    "PixelRelay" -> updater.update()
                    "Developer tools" -> open(SettingsParts.TOOLS_PAGE)
                    else -> Unit
                }
            })
        }
        PageBar(SettingsParts.MORE, back, right = { NamePiece("About") })
    }
}

/**
 * Developer tools (PR-SCREEN-5), opened from About: the rows that are used to test the app. They are no part of the pages
 * a player uses. "Test crash" closes the app at the one press, as a crash does: nothing is lost by it.
 */
@Composable
fun DeveloperScreen(engine: Engine, open: (String) -> Unit, back: () -> Unit, runSetup: () -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(5_000); tick++ } }
    var shown by remember { mutableStateOf("Not shown") }
    val tools = remember(tick, shown) {
        SettingsParts.Tools(shown, Diag.detailed, Diag.detailedMinutesLeft, engine.flagAfter, engine.flagHours)
    }
    val rows = SettingsParts.developer(tools)
    Box(Modifier.fillMaxSize()) {
        RowsUnderBar("Developer tools/" + rows.first().id) {
            for (row in rows) androidx.compose.runtime.key(row.id) {
                SetRow("Developer tools/" + row.id, row, press = {
                    when (row.id) {
                        // One answer for each press, over whatever is on the screen. Nothing is changed by it.
                        "Disko at the edge" -> shown = OpenDisko.rehearse(context)
                        "Detailed logging" -> { Diag.setDetailed(!Diag.detailed); tick++ }
                        "Mascot" -> open(SettingsParts.MASCOT_PAGE)
                        "Setup" -> { MainActivity.setupOpen.value = true; runSetup() }
                        // It does not ask first: the saves, the games and the settings stay.
                        "Test crash" -> throw IllegalStateException("Test crash from Developer tools")
                        else -> Unit
                    }
                }, step = { up ->
                    // When an emulator without a new save is "Not synced" (PR-FIND-7). The usual numbers stand beside any other.
                    if (row.id == "No new save: openings") engine.flagAfter = SettingsParts.openingsAfter(engine.flagAfter, up)
                    else if (row.id == "No new save: hours apart") engine.flagHours = SettingsParts.hoursAfter(engine.flagHours, up)
                    tick++
                })
            }
        }
        PageBar("Settings", back, right = { NamePiece("Developer tools") })
    }
}

/**
 * Mascot (PR-SCREEN-5), opened from Developer tools: Disko in each of his seven looks, each on a card with its name, for
 * looking at them without staging a held save or a lost server. Nothing on the page can be pressed.
 */
@Composable
fun MascotsScreen(engine: Engine, back: () -> Unit) {
    var fraction by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) { while (true) { delay(400); fraction = if (fraction >= 1f) 0f else fraction + 0.1f } }
    val cover by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses).take(60).firstNotNullOfOrNull { engine.library.cover(it) } }.getOrNull() }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Five cards in a row on the wide screen, four on the nearly square one.
        val across = HomePage.across(maxWidth.value, maxHeight.value)
        val gap = 9.dp
        val wide = (maxWidth - gap * (across - 1)) / across
        Column(Modifier.fillMaxSize().padding(top = ContentTop).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(gap)) {
            for (line in SettingsParts.LOOKS.chunked(across)) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                for ((mood, name) in line) Column(Modifier.width(wide).pixelPanel(Px.Card).padding(start = 7.5.dp, end = 7.5.dp, top = 18.dp, bottom = 7.5.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    // His scene is drawn at its own size, and made smaller as a whole where a card is narrower than it.
                    val by = ((wide - 15.dp) / 147.5.dp).coerceAtMost(1f)
                    Box(Modifier.size(147.5.dp * by, 84.5.dp * by), contentAlignment = Alignment.Center) {
                        MascotAtHome(mood, cover, if (mood == Mood.CARRY) fraction else null, Modifier.requiredSize(147.5.dp, 84.5.dp).graphicsLayer { scaleX = by; scaleY = by })
                    }
                    Text(name, color = Px.Ink, fontFamily = AppFont, fontSize = 12.5.sp, lineHeight = 16.sp)
                }
            }
        }
        PageBar("Developer tools", back, right = { NamePiece("Mascot") })
    }
}
