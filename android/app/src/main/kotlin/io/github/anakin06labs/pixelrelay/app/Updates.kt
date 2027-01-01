package io.github.anakin06labs.pixelrelay.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/*
 * The app keeps itself up to date (PR-PROJECT-4). It asks the project's page for the newest released version, offers a newer one on
 * Home and in About, fetches it when the player presses Update, checks that it is genuine, and hands it to Android. Nothing about the
 * device is sent, and nothing is fetched or installed unasked.
 */

/** A released version, as the project's page names it: its file, how large that is, and its checksum. */
data class Release(val version: String, val size: Long, val sha256: String, val url: String) {
    companion object {
        const val PAGE = "https://api.github.com/repos/anakin06-labs/PixelRelay/releases/latest"
        /** The page of questions (PR-SCREEN-5.6). The browser opens it; the app asks nothing of it. */
        const val QUESTIONS = "https://github.com/anakin06-labs/PixelRelay/blob/main/docs/HELP.md"
        private const val FILES = "https://github.com/anakin06-labs/PixelRelay/releases/download/"
        private val SHA = Regex("sha256:([0-9a-fA-F]{64})")

        /** A version as numbers. Null for one that is not made of numbers alone, such as one that is still being tried. */
        fun numbers(version: String): List<Int>? = version.trim().removePrefix("v").split('.').map { part -> part.takeIf { it.length in 1..6 && it.all(Char::isDigit) }?.toInt() ?: return null }

        /** Whether one version is newer than another, by its numbers from the first to the last: 0.2.10 is newer than 0.2.9, and 0.3 is 0.3.0. */
        fun newer(one: String, than: String): Boolean {
            val a = numbers(one) ?: return false; val b = numbers(than) ?: return false
            return (0 until maxOf(a.size, b.size)).map { (a.getOrElse(it) { 0 }).compareTo(b.getOrElse(it) { 0 }) }.firstOrNull { it != 0 }.let { it != null && it > 0 }
        }

        /**
         * The version the page's answer names, when it is newer than the one [running]. Null for a draft or one still being tried, for one
         * without the app's file, and for one whose file has no checksum or lies elsewhere than with the project: it could not be checked.
         */
        fun read(answer: String, running: String, /** A development build's own page, on this device: its files lie there too. */ trial: String? = null): Release? = runCatching {
            val page = org.json.JSONObject(answer)
            val version = page.getString("tag_name").trim().removePrefix("v")
            if (page.optBoolean("draft") || page.optBoolean("prerelease") || !newer(version, running)) return null
            val files = page.getJSONArray("assets").let { all -> (0 until all.length()).map(all::getJSONObject) }
            val file = files.singleOrNull { it.getString("name").endsWith(".apk", ignoreCase = true) } ?: return null
            val url = file.getString("browser_download_url"); val size = file.getLong("size")
            if (size <= 0 || !url.startsWith(trial?.let { it.substringBeforeLast('/') + "/" } ?: FILES)) return null
            Release(version, size, SHA.matchEntire(file.getString("digest"))!!.groupValues[1].lowercase(), url)
        }.getOrNull()
    }
}

/** How an update stands. */
sealed interface UpdateState {
    /** No newer version is known. */
    data object None : UpdateState
    data class Ready(val release: Release) : UpdateState
    data class Downloading(val release: Release, val fraction: Float) : UpdateState
    /** It is whole and genuine, and Android has it. */
    data class Installing(val release: Release) : UpdateState
    /** The one reason, and whether trying again can help. */
    data class Failed(val release: Release, val why: String, val again: Boolean) : UpdateState

    val of: Release? get() = when (this) { None -> null; is Ready -> release; is Downloading -> release; is Installing -> release; is Failed -> release }
}

/** What Android says of an app's file, or of this app: whose it is, which version, and who signed it. */
data class Apk(val name: String, val code: Long, val signers: Set<String>)

/** What Android does for an update. */
interface Installer {
    enum class End { DECLINED, NO_ROOM, REFUSED }
    val running: Apk
    fun inspect(file: File): Apk?
    /** Hands the file over. [asked] is told when Android has a question for the player first. With the update in place this app is ended by Android, so only another end is told, and none at all when its question is left open. */
    fun install(file: File, asked: () -> Unit, ended: (End) -> Unit)
}

class Updater(
    private val folder: File, private val runningVersion: String, private val installer: Installer,
    private val kept: () -> String?, private val keep: (String) -> Unit,
    private val askedAt: () -> Long, private val asked: (Long) -> Unit,
    /** An emulator is open: nothing is asked then, and nothing handed over. */ private val playing: () -> Boolean,
    /** No save is on its way. */ private val idle: () -> Boolean,
    private val trial: () -> String? = { null }, private val clock: () -> Long = System::currentTimeMillis,
    private val start: (() -> Unit) -> Unit = { work -> kotlin.concurrent.thread(name = "pixelrelay-update") { work() } },
    /** How long Android has, once the player is back, before a question it still has not answered counts as left. */ private val answer: Long = 10_000,
) {
    private val now = MutableStateFlow(remembered())
    val state: StateFlow<UpdateState> get() = now
    @Volatile private var stopped = false
    /** Which try this is: an answer to an earlier one is not taken for one to this. */
    @Volatile private var turn = 0
    /** Android has a question for the player, and has not said how it was answered. */
    @Volatile private var asking = false

    /** What the page said last, for as long as that version is newer than the one that runs. */
    private fun remembered(): UpdateState = kept()?.split('\n')?.takeIf { it.size == 4 && Release.newer(it[0], runningVersion) }?.let { (version, size, sha, url) ->
        size.toLongOrNull()?.let { UpdateState.Ready(Release(version, it, sha, url)) }
    } ?: UpdateState.None

    /**
     * Asks the project's page. Once a day at most, but for About, which asks as it is opened ([opened]); never while an emulator is open.
     * With no answer everything stays as it was, and nothing is said. Not for the main thread.
     */
    fun look(opened: Boolean = false) {
        left()
        if (now.value is UpdateState.Downloading || now.value is UpdateState.Installing || playing()) return
        if (!opened && clock() - askedAt() in 0 until 24 * 3_600_000L) return
        asked(clock())
        val from = trial(); val answer = runCatching { ask(from ?: Release.PAGE) }.getOrNull() ?: return
        val found = Release.read(answer, runningVersion, from)
        keep(found?.let { listOf(it.version, it.size, it.sha256, it.url).joinToString("\n") }.orEmpty())
        // One that failed is still said, unless another version is there by now.
        if ((now.value as? UpdateState.Failed)?.release != found || found == null) now.value = found?.let(UpdateState::Ready) ?: UpdateState.None
    }

    /**
     * The player is back, and Android's question may have been left with Home: then no answer ever comes. One that was answered a moment
     * ago has its time first. Without an answer by then the version is offered as before.
     */
    private fun left() {
        val mine = turn; if (!asking) return
        start { Thread.sleep(answer); synchronized(this) { if (asking && turn == mine) { asking = false; now.value.of?.let { now.value = UpdateState.Ready(it) } } } }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000; readTimeout = 20_000
        // Android's own word for the caller names the device: nothing about it is sent.
        setRequestProperty("User-Agent", "PixelRelay")
    }

    /** Null for a page that did not answer with a release: none is out yet, or the project cannot be seen. */
    private fun ask(url: String): String? = open(url).let { link ->
        link.setRequestProperty("Accept", "application/vnd.github+json")
        try { if (link.responseCode == 200) link.inputStream.use { it.readNBytes(1_000_000) }.decodeToString() else null } finally { link.disconnect() }
    }

    /** "Update", or "Retry": the version is fetched, checked, and handed to Android. */
    @Synchronized fun update() {
        val release = when (val at = now.value) { is UpdateState.Ready -> at.release; is UpdateState.Failed -> at.release.takeIf { at.again }; else -> null } ?: return
        stopped = false; asking = false; turn++; now.value = UpdateState.Downloading(release, 0f)
        start { run(release) }
    }

    /** "Cancel": what has come is thrown away, and the version is offered as before. */
    fun cancel() { stopped = true }

    /** The player went on: that a file was not genuine was said, and there is nothing to do about it here. */
    fun passed() { if ((now.value as? UpdateState.Failed)?.again == false) now.value = UpdateState.None }

    private fun run(release: Release) {
        val file = File(folder, "PixelRelay.apk")
        fun fail(why: String, again: Boolean = true) { file.delete(); now.value = UpdateState.Failed(release, why, again) }
        try {
            folder.deleteRecursively(); folder.mkdirs()
            if (folder.usableSpace.let { it > 0 && it < release.size * 2 + ROOM }) return fail(NO_ROOM)
            val sum = MessageDigest.getInstance("SHA-256"); var got = 0L
            val link = open(release.url)
            try {
                if (link.responseCode != 200) return fail(DOWNLOAD_FAILED)
                link.inputStream.use { from -> file.outputStream().use { to ->
                    val block = ByteArray(1 shl 16)
                    while (true) {
                        if (stopped) break
                        val read = from.read(block); if (read < 0) break
                        got += read; if (got > release.size) break
                        to.write(block, 0, read); sum.update(block, 0, read); now.value = UpdateState.Downloading(release, got.toFloat() / release.size)
                    }
                } }
            } finally { link.disconnect() }
            if (stopped) { file.delete(); now.value = UpdateState.Ready(release); return }
            if (got > release.size) return fail(NOT_GENUINE, again = false)
            // Cut off on the way: it can come whole the next time.
            if (got < release.size) return fail(DOWNLOAD_FAILED)
            if (sum.digest().joinToString("") { "%02x".format(it) } != release.sha256 || !genuine(file)) return fail(NOT_GENUINE, again = false)
            now.value = UpdateState.Installing(release)
            // Android ends the app for it, and nobody watches a save before it is back: not while an emulator is open, and not before a save
            // on its way has arrived, however long that takes.
            while (playing() || !idle()) Thread.sleep(200)
            val mine = turn
            installer.install(file, { if (turn == mine) asking = true }) { end -> synchronized(this) {
                if (turn != mine) return@synchronized
                asking = false; file.delete()
                now.value = when (end) {
                    Installer.End.DECLINED -> UpdateState.Ready(release)
                    Installer.End.NO_ROOM -> UpdateState.Failed(release, NO_ROOM, again = true)
                    Installer.End.REFUSED -> UpdateState.Failed(release, REFUSED, again = true)
                }
            } }
        } catch (error: Exception) {
            Diag.error("update", error)
            fail(if (error.message.orEmpty().let { "ENOSPC" in it || "No space" in it }) NO_ROOM else DOWNLOAD_FAILED)
        }
    }

    /** This app, a higher version of it, and signed by exactly those who signed the one that runs. */
    private fun genuine(file: File): Boolean {
        val mine = installer.running; val new = runCatching { installer.inspect(file) }.getOrNull() ?: return false
        return new.name == mine.name && new.code > mine.code && new.signers.isNotEmpty() && new.signers == mine.signers
    }

    companion object {
        const val NO_ROOM = "Not enough storage"
        const val DOWNLOAD_FAILED = "Download failed"
        const val NOT_GENUINE = "The file is not genuine"
        /** Android has the file, which is genuine, and does not install it: for example where installing apps is not allowed on this device. */
        const val REFUSED = "Android refused it"
        private const val ROOM = 32L shl 20
    }
}

/** The one updater of the app, and when its card is up on Home. */
object Updates {
    /** A development build's own page to ask, on this device. */
    const val TRIAL = "update:trial"
    private const val SHOWN = "update:shown"

    @Volatile private var one: Updater? = null
    /** For tests: another updater in its place, or none. */
    @Volatile internal var forTest: Updater? = null
    /** For tests: no page outside this PC is asked. */
    @Volatile internal var quietForTest = false

    fun of(engine: Engine, context: Context): Updater = forTest ?: one ?: synchronized(this) {
        val app = context.applicationContext; val store = engine.store
        one ?: Updater(
            File(app.cacheDir, "update"), Engine.appVersion(app), AndroidInstaller(app),
            kept = { store.text("update:found") }, keep = { store.setText("update:found", it) },
            askedAt = { store.text("update:asked")?.toLongOrNull() ?: 0 }, asked = { store.setText("update:asked", it.toString()) },
            playing = { quietForTest || engine.emulatorOpen }, idle = { !engine.saveMoves },
            trial = { trial(store.text(TRIAL), developmentBuild(app)) },
        ).also { one = it }
    }

    /**
     * For trying an update before it is published: an address given to a debug build, and only one on this handheld itself (a port passed
     * on over the cable). Any other build, and any other address, gets the project's page.
     */
    fun trial(given: String?, debuggable: Boolean): String? = given?.takeIf { debuggable && Regex("http://127\\.0\\.0\\.1:\\d{2,5}/[A-Za-z0-9._-]+").matches(it) }

    private fun today(version: String) = version + "|" + java.time.LocalDate.now()
    /** Whether the card is due: once a day for a version, until it is installed (PR-PROJECT-4.2). */
    fun due(store: Store, version: String): Boolean = store.text(SHOWN) != today(version)
    fun shown(store: Store, version: String) { if (due(store, version)) store.setText(SHOWN, today(version)) }

    /** Who is told what Android says of a file handed over, by the number Android gave that handing over. */
    internal class Told(val asked: () -> Unit, val ended: (Int) -> Unit)
    internal val told = java.util.concurrent.ConcurrentHashMap<Int, Told>()
}

/** Android's own way to install an app's file, for this app alone. */
private class AndroidInstaller(private val context: Context) : Installer {
    private val packages = context.packageManager

    private fun apk(info: android.content.pm.PackageInfo): Apk? = info.signingInfo?.let { signing ->
        val sums = signing.apkContentsSigners.orEmpty().map { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { byte -> "%02x".format(byte) } }
        Apk(info.packageName, info.longVersionCode, sums.toSet())
    }

    override val running: Apk get() = apk(packages.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())))!!
    override fun inspect(file: File): Apk? = packages.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))?.let(::apk)

    override fun install(file: File, asked: () -> Unit, ended: (Installer.End) -> Unit) {
        val installer = packages.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName); setSize(file.length())
            // Android installs it without a question where it allows that, and asks its own where it does not.
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        Updates.told[id] = Updates.Told(asked) { status ->
            Updates.told.remove(id)
            ended(when (status) { PackageInstaller.STATUS_FAILURE_ABORTED -> Installer.End.DECLINED; PackageInstaller.STATUS_FAILURE_STORAGE -> Installer.End.NO_ROOM; else -> Installer.End.REFUSED })
        }
        try {
            installer.openSession(id).use { session ->
                session.openWrite("PixelRelay", 0, file.length()).use { to -> file.inputStream().use { it.copyTo(to) }; session.fsync(to) }
                session.commit(PendingIntent.getBroadcast(context, id, Intent(context, UpdateReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE).intentSender)
            }
        } catch (error: Exception) { Updates.told.remove(id); runCatching { installer.abandonSession(id) }; throw error }
    }
}

/** What Android says of an update handed to it: that it asks the player first, or how it ended. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val told = Updates.told[intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)]
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            // Android's own window: the player answers there, and the first time it is where installing is allowed for this app.
            PackageInstaller.STATUS_PENDING_USER_ACTION -> intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)?.let { question ->
                told?.asked?.invoke()
                runCatching { context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { told?.ended?.invoke(PackageInstaller.STATUS_FAILURE) }
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> { Diag.note("The update was not installed: $status " + intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()); told?.ended?.invoke(status) }
        }
    }
}
