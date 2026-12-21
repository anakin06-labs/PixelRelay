package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.LastSave
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.anakin06labs.pixelrelay.core.ActivityLog
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.delay

/**
 * What the app keeps for when something goes wrong: the last crash, and a technical log of errors and,
 * when asked, of what each pass did. Both are files inside the app's own storage. Nothing here is ever
 * sent anywhere by the app; the user can share them, and what is shared has the server's address, the
 * sign-in token and the names of this device's storage taken out first.
 */
object Diag {
    private lateinit var folder: File
    private lateinit var log: ActivityLog
    private var store: Store? = null
    private var about: () -> String = { "" }

    val crashFile: File get() = File(folder, "crash.txt")

    /** Called once, as the app starts: from then on a crash is written down before the app goes. */
    fun init(context: Context, store: Store) {
        if (::folder.isInitialized) return
        val app = context.applicationContext
        folder = File(app.filesDir, "diag").apply { mkdirs() }
        log = ActivityLog(File(folder, "tech.log"), maxLines = 1_500)
        this.store = store
        about = { describe(app) }
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                crashFile.writeText(about() + "\nWhen: " + stamp(System.currentTimeMillis()) + "\nThread: " + thread.name + "\n\n" + android.util.Log.getStackTraceString(error))
                log.add("CRASH " + error.javaClass.name + ": " + error.message)
            }
            // Android's own handling still runs: the app closes as it would have.
            before?.uncaughtException(thread, error)
        }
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
        runCatching { log.add("ERROR $where: ${error.javaClass.simpleName}: ${error.message} [$trace]") }
    }

    /** A line for the technical log that is always kept: rare, and worth having afterwards. */
    fun note(text: String) { if (::log.isInitialized) runCatching { log.add(text) } }

    /** Detailed logging lasts an hour and then stops by itself, so it is never left on by accident. */
    val detailed: Boolean get() = (store?.text("detailUntil")?.toLongOrNull() ?: 0) > System.currentTimeMillis()
    val detailedMinutesLeft: Int get() = (((store?.text("detailUntil")?.toLongOrNull() ?: 0) - System.currentTimeMillis()) / 60_000).toInt().coerceAtLeast(0)
    fun setDetailed(on: Boolean) {
        store?.setText("detailUntil", if (on) (System.currentTimeMillis() + 3_600_000).toString() else "0")
        note(if (on) "Detailed logging on for an hour." else "Detailed logging off.")
    }

    /** A line written only while detailed logging is on. */
    fun detail(text: String) { if (detailed) note(text) }

    fun lastCrash(): Pair<Long, String>? = crashFile.takeIf { it.isFile }?.let { it.lastModified() to it.readText() }
    fun clearCrash() { crashFile.delete() }

    /**
     * Takes out what should not travel: where the server is, the token it gave this device, the device's
     * own identifier, and the names Android gives this device's storage. Game and save names stay: they
     * are what makes a log worth reading.
     */
    fun scrub(text: String): String {
        var out = text
        store?.token?.takeIf { it.length >= 6 }?.let { out = out.replace(it, "<token>") }
        store?.serverUrl?.let { url ->
            out = out.replace(url, "<server>")
            runCatching { Uri.parse(url).host }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { out = out.replace(it, "<server>") }
        }
        return out
            .replace(Regex("\\b\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\b"), "<address>")
            .replace(Regex("/storage/[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}"), "/storage/<card>")
            .replace(Regex("pixelrelay-[0-9a-f]{12,}"), "pixelrelay-<device>")
    }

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
                "No new save flagged after: ${engine.flagAfter} openings, ${engine.flagHours} h apart", "Emulator list refresh: " + !store.flag("listOff"), "May add games to your server: " + engine.canUpload,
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
                val version = runCatching { context.packageManager.getPackageInfo(found.packageName, 0).versionName }.getOrNull()
                val head = "${found.label} [$id] ${found.packageName} $version: " + (if (!Emulators.synced(id)) "Soon" else if (!engine.chosen(id)) "not picked" else "picked, link " + engine.linkOf(context, found).name) + (if (store.paused(id)) ", paused" else "")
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

    /** One zip of everything worth sending: what the app and device are, the last crash, the technical log and the activity log. */
    fun bundle(context: Context, engine: Engine): File {
        val out = File(context.cacheDir, "share").apply { mkdirs() }.resolve("pixelrelay-logs.zip")
        val states = engine.snapshot.value.statuses.groupingBy { it.state.name }.eachCount().entries.joinToString(", ") { "${it.value} ${it.key}" }
        val emulators = Emulators.installed(context).joinToString("\n") { found ->
            val version = runCatching { context.packageManager.getPackageInfo(found.packageName, 0).versionName }.getOrNull()
            "  ${found.label} $version" + (if (engine.chosen(found.emulator.id)) " (looked after)" else "")
        }
        val summary = about() + "\nShared: " + stamp(System.currentTimeMillis()) + "\nTheme: " + (if (Px.dark) "dark" else "light") +
            "\nRomM: " + (if (engine.store.paired) "connected" else "not connected") + "\nSaves: $states\nEmulators:\n$emulators\n"
        fun dated(file: File) = if (!file.isFile) "" else file.readLines().joinToString("\n") { line ->
            val (at, what) = line.split('\t', limit = 2).let { (it[0].toLongOrNull() ?: 0L) to it.getOrElse(1) { "" } }
            stamp(at) + "  " + what
        }
        ZipOutputStream(out.outputStream()).use { zip ->
            fun put(name: String, text: String) { if (text.isNotEmpty()) { zip.putNextEntry(ZipEntry(name)); zip.write(scrub(text).toByteArray()); zip.closeEntry() } }
            put("about.txt", summary)
            put("state.txt", snapshot(context, engine))
            put("crash.txt", crashFile.takeIf { it.isFile }?.readText().orEmpty())
            put("technical.txt", dated(File(folder, "tech.log")))
            put("activity.txt", dated(File(context.filesDir, "activity.log")))
        }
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

    /** Hands the zip to Android's own share sheet. The user picks where it goes. */
    fun share(context: Context, engine: Engine) {
        val file = bundle(context, engine)
        val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".logs", file)
        val send = Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Share logs").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
private fun AboutLine(icon: PxIcon, name: String, value: String = "", action: String? = null, primary: Boolean = false, onClick: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel, shadow = false, borderWidth = 2.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(icon, 20.dp, Px.Ink)
        Column(Modifier.weight(1f)) {
            Text(name.uppercase(), style = MaterialTheme.typography.titleMedium, color = Px.Ink)
            if (value.isNotEmpty()) Text(value, style = MaterialTheme.typography.bodySmall, color = Px.Dim)
        }
        if (action != null) PixelButton(action, onClick, primary = primary)
    }
}

/** A line with a number on it, and a button each way. */
@Composable
internal fun StepLine(icon: PxIcon, name: String, value: String, less: Boolean, more: Boolean, step: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel, shadow = false, borderWidth = 2.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(icon, 20.dp, Px.Ink)
        Column(Modifier.weight(1f)) {
            Text(name.uppercase(), style = MaterialTheme.typography.titleMedium, color = Px.Ink)
            Text(value, style = MaterialTheme.typography.bodySmall, color = Px.Dim)
        }
        PixelButton("Less", { step(false) }, primary = false, enabled = less)
        PixelButton("More", { step(true) }, primary = false, enabled = more)
    }
}

/**
 * What the app is, what it has written down for when something goes wrong, and, for those who want
 * them, the tools used to build and test it. It is the last line of Settings, out of the way.
 */
@Composable
fun AboutScreen(engine: Engine, open: (String) -> Unit, back: () -> Unit, runSetup: () -> Unit) {
    val context = LocalContext.current
    val store = engine.store
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(5_000); tick++ } }
    val info = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull() }
    val debug = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
    val crash = remember(tick) { Diag.lastCrash() }
    var developer by remember { mutableStateOf(store.flag("developer")) }
    var detailed by remember(tick) { mutableStateOf(Diag.detailed) }
    Page("About", back) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Heading("PixelRelay")
            AboutLine(PxIcon.Save, "Version", "${info?.versionName} (build ${info?.longVersionCode})" + if (debug) " · test build" else "")
            AboutLine(PxIcon.Check, "Licence", "GNU GPL version 3. Fonts: SIL Open Font License")
            AboutLine(PxIcon.Server, "Unofficial", "Not affiliated with RomM or any emulator")
            AboutLine(PxIcon.Home, "Source", "github.com/anakin06-labs/PixelRelay", "Open") {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/anakin06-labs/PixelRelay"))) }
            }

            Heading("Logs")
            Text("Kept on this device, without your server or sign-in", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
            if (crash == null) AboutLine(PxIcon.Check, "Last crash", "None")
            else AboutLine(PxIcon.Alert, "Last crash", ago(crash.first), "View") { open("crash") }
            // Test builds only: Disko at the edge of the screen, as he answers when an emulator opens (R45), one answer for
            // each press, over whatever is on the screen: press Home to see him over the home screen. Nothing is changed.
            if (debug && Feedback.canShowPill(context)) {
                var shown by remember { mutableStateOf("Not shown yet") }
                AboutLine(PxIcon.Pad, "Disko at the edge", shown, "Show") {
                    shown = OpenDisko.rehearse(context)
                }
            }
            // Gathering the file asks the server a question and looks into folders, so it is done off the screen's own thread.
            var saved by remember { mutableStateOf<String?>(null) }
            AboutLine(PxIcon.Download, "Save logs", saved ?: "To the Download folder", "Save", primary = true) {
                saved = "Gathering…"
                kotlin.concurrent.thread { saved = runCatching { "Saved as Download/" + Diag.save(context, engine).name }.getOrElse { Diag.error("save logs", it); "Could not be saved: ${it.message}" } }
            }
            AboutLine(PxIcon.Upload, "Share logs", "", "Share") {
                kotlin.concurrent.thread { runCatching { Diag.share(context, engine) }.onFailure { Diag.error("share logs", it) } }
            }

            Heading("Developer")
            AboutLine(PxIcon.Gear, "Developer tools", "For testing", if (developer) "On" else "Off") {
                developer = !developer; store.setFlag("developer", developer)
            }
            if (developer) {
                AboutLine(PxIcon.Clock, "Detailed logging", if (detailed) "${Diag.detailedMinutesLeft} min left" else "For an hour", if (detailed) "On" else "Off") {
                    Diag.setDetailed(!detailed); detailed = !detailed
                }
                // When an emulator without a new save is flagged (R18). The usual numbers stand beside any other.
                var after by remember { mutableIntStateOf(engine.flagAfter) }
                var hours by remember { mutableIntStateOf(engine.flagHours) }
                StepLine(PxIcon.Alert, "No new save: openings", "$after in a row" + if (after != LastSave.ENOUGH) " · usually ${LastSave.ENOUGH}" else "", after > 1, after < 20) { up ->
                    engine.flagAfter = after + if (up) 1 else -1; after = engine.flagAfter
                }
                val steps = listOf(0, 1, 2, 4, 6, 8, 12, 16, 20, 24, 36, 48, 72)
                val usual = (LastSave.APART_MILLIS / 3_600_000L).toInt()
                StepLine(PxIcon.Clock, "No new save: hours apart", (if (hours == 0) "Every opening" else if (hours == 1) "1 hour" else "$hours hours") + if (hours != usual) " · usually $usual" else "", hours > 0, hours < 72) { up ->
                    engine.flagHours = if (up) steps.first { it > hours } else steps.last { it < hours }; hours = engine.flagHours
                }
                AboutLine(PxIcon.Pad, "Mascot", "Every state", "Open") { open("mascots") }
                // Games with a save go up by themselves (R92). On a test device this can be held, so nothing is sent unasked.
                var held by remember { mutableStateOf(store.flag("autoSendOff")) }
                AboutLine(PxIcon.Upload, "Games go up by themselves", if (held) "Held on this device" else "Over Wi-Fi", if (held) "Off" else "On") {
                    held = !held; store.setFlag("autoSendOff", held)
                    engine.activity.add(if (held) "Games no longer go up by themselves on this device." else "Games go up by themselves again on this device.")
                }
                AboutLine(PxIcon.Left, "Setup", "Nothing is erased", "Open") { store.setupDone = false; runSetup() }
                var sure by remember { mutableStateOf(false) }
                LaunchedEffect(sure) { if (sure) { delay(5_000); sure = false } }
                AboutLine(PxIcon.Alert, "Test crash", "Closes the app", if (sure) "Confirm" else "Crash") {
                    if (!sure) sure = true else throw IllegalStateException("Test crash from the About page")
                }
            }
        }
    }
}

/** The last crash, as it was written down. */
@Composable
fun CrashScreen(back: () -> Unit) {
    val crash = remember { Diag.lastCrash() }
    Page("Last crash", back) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (crash == null) Text("None.", style = MaterialTheme.typography.bodyMedium, color = Px.Dim)
            else {
                PixelButton("Clear", { Diag.clearCrash(); back() }, primary = false)
                // In pieces a controller can step through: one long block would scroll only to its first line.
                for (piece in Diag.scrub(crash.second).lines().chunked(10)) Text(piece.joinToString("\n"), style = TechText, color = Px.Ink, modifier = Modifier.fillMaxWidth().reachable())
            }
        }
    }
}

/** Every state the mascot can be in, side by side: for looking at them without staging a wiped save or a lost server. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MascotsScreen(engine: Engine, back: () -> Unit) {
    var fraction by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) { while (true) { delay(400); fraction = if (fraction >= 1f) 0f else fraction + 0.1f } }
    val cover by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses).take(60).firstNotNullOfOrNull { engine.library.cover(it) } }.getOrNull() }
    }
    Page("Mascot", back) {
        FlowRow(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((mood, name) in listOf(Mood.PLAY to "Playing", Mood.WORKING to "Syncing", Mood.CARRY to "Carrying", Mood.DONE to "Done", Mood.ALERT to "Needs you", Mood.ASLEEP to "Asleep", Mood.HAPPY to "Happy")) {
                Column(Modifier.pixelPanel(Px.Panel, shadow = false, borderWidth = 2.dp).padding(start = 12.dp, end = 12.dp, top = 26.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MascotAtHome(mood, cover, if (mood == Mood.CARRY) fraction else null)
                    Text(name.uppercase(), style = MaterialTheme.typography.titleMedium, color = Px.Ink)
                }
            }
        }
    }
}
