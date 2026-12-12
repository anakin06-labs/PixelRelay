package io.github.anakin06labs.pixelrelay.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.util.Log
import android.os.Environment
import android.provider.Settings
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.anakin06labs.pixelrelay.core.BackupLedger
import io.github.anakin06labs.pixelrelay.core.BackupRunner
import io.github.anakin06labs.pixelrelay.core.LocalSave
import io.github.anakin06labs.pixelrelay.core.Matcher
import io.github.anakin06labs.pixelrelay.core.RemoteRom
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.SaveOutcome
import io.github.anakin06labs.pixelrelay.core.SaveScanner
import java.io.File
import java.util.concurrent.TimeUnit

/** The app's few settings. The token is the only secret; the RomM password is never seen. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("pixelrelay", Context.MODE_PRIVATE)

    var serverUrl: String?
        get() = prefs.getString("server", null)
        set(value) = prefs.edit().putString("server", value).apply()

    var token: String?
        get() = prefs.getString("token", null)
        set(value) = prefs.edit().putString("token", value).apply()

    var deviceId: String?
        get() = prefs.getString("device", null)
        set(value) = prefs.edit().putString("device", value).apply()

    var savesFolder: String?
        get() = prefs.getString("saves", null)
        set(value) = prefs.edit().putString("saves", value).apply()

    var lastRunMillis: Long
        get() = prefs.getLong("lastRun", 0)
        set(value) = prefs.edit().putLong("lastRun", value).apply()

    var lastRunSummary: String?
        get() = prefs.getString("lastSummary", null)
        set(value) = prefs.edit().putString("lastSummary", value).apply()

    /** True once the user has finished the first-run setup. */
    var setupDone: Boolean
        get() = prefs.getBoolean("setupDone", false)
        set(value) = prefs.edit().putBoolean("setupDone", value).apply()

    /** Counts from the last backup run, for the home screen: safe on the server, held, no game on the server, not sent. */
    var lastCounts: List<Int>
        get() = (prefs.getString("lastCounts", null) ?: "").split(',').mapNotNull(String::toIntOrNull)
            .takeIf { it.size == 4 } ?: listOf(0, 0, 0, 0)
        set(value) = prefs.edit().putString("lastCounts", value.joinToString(",")).apply()

    val paired: Boolean get() = serverUrl != null && token != null
    val ready: Boolean get() = paired && savesFolder != null
}

object Folders {
    /** Places RetroArch commonly keeps saves: shared storage, then each SD card. */
    fun candidates(): List<File> {
        val roots = mutableListOf(Environment.getExternalStorageDirectory())
        File("/storage").listFiles()?.filter { it.isDirectory && it.name.matches(Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")) }
            ?.let(roots::addAll)
        return roots.flatMap { listOf(File(it, "RetroArch/saves"), File(it, "saves")) }
    }

    /** The candidate holding the most save files, if any holds one. */
    fun detect(): File? = candidates()
        .map { it to SaveScanner.scan(it).saves.size }
        .filter { it.second > 0 }
        .maxByOrNull { it.second }
        ?.first
}

/** Everything one backup pass needs, built from the stored settings. */
class Engine(private val context: Context) {
    val store = Store(context)
    val ledger: BackupLedger by lazy { BackupLedger(File(context.filesDir, "ledger")) }

    private fun client() = RommClient(requireNotNull(store.serverUrl), store.token)

    fun fetchRoms(): List<RemoteRom> = client().let { romm -> romm.platforms().flatMap(romm::roms) }

    private fun runner(roms: List<RemoteRom>): BackupRunner {
        val romm = client()
        return BackupRunner(ledger, Matcher(roms)) { rom, save, data ->
            romm.uploadSave(rom.id, save.file.name, data, save.folder, store.deviceId)
        }
    }

    /** Looks at every save and says what a backup would do, without uploading or recording anything. */
    fun preview(roms: List<RemoteRom>): List<Pair<LocalSave, io.github.anakin06labs.pixelrelay.core.MatchResult>> {
        val matcher = Matcher(roms)
        return SaveScanner.scan(File(requireNotNull(store.savesFolder))).saves.map { it to matcher.match(it) }
    }

    fun backUp(): List<SaveOutcome> {
        val outcomes = runner(fetchRoms()).run(File(requireNotNull(store.savesFolder)))
        outcomes.forEach {
            when (it) {
                is SaveOutcome.Failed -> Log.w("PixelRelay", "not sent: ${it.save.relativePath}: ${it.message}")
                is SaveOutcome.ServerChanged -> Log.w("PixelRelay", "server differs: ${it.save.relativePath}: ${it.detail}")
                else -> Unit
            }
        }
        store.lastRunMillis = System.currentTimeMillis()
        store.lastRunSummary = summarise(outcomes)
        store.lastCounts = listOf(
            outcomes.count { it is SaveOutcome.Uploaded || it is SaveOutcome.AlreadyBackedUp },
            outcomes.count { it is SaveOutcome.Held },
            outcomes.count { it is SaveOutcome.NoRom },
            outcomes.count { it is SaveOutcome.Failed || it is SaveOutcome.ServerChanged },
        )
        return outcomes
    }

    fun approve(save: LocalSave, seenHash: String): SaveOutcome = runner(fetchRoms()).uploadApproved(save, seenHash)

    fun decline(save: LocalSave, seenHash: String): Boolean = ledger.declineHeld(save.relativePath, seenHash)

    companion object {
        fun summarise(outcomes: List<SaveOutcome>): String {
            val uploaded = outcomes.count { it is SaveOutcome.Uploaded }
            val held = outcomes.count { it is SaveOutcome.Held }
            val failed = outcomes.count { it is SaveOutcome.Failed || it is SaveOutcome.ServerChanged }
            val backedUp = outcomes.count { it is SaveOutcome.AlreadyBackedUp }
            val noRom = outcomes.count { it is SaveOutcome.NoRom }
            return buildList {
                add("$uploaded backed up now")
                add("$backedUp already safe")
                if (held > 0) add("$held need your decision")
                if (failed > 0) add("$failed could not be sent")
                if (noRom > 0) add("$noRom have no game on the server")
            }.joinToString(", ")
        }

        fun hasAllFilesAccess(): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()

        /** The version set in app/build.gradle.kts, the one place it is written down. */
        fun appVersion(context: Context): String =
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"

        fun deviceIdentifier(context: Context): String =
            "pixelrelay-" + Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
    }
}

/** A quiet background pass. It tells the user only what changed, and never raises a prompt. */
class BackupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val engine = Engine(applicationContext)
        if (!engine.store.ready || !Engine.hasAllFilesAccess()) return Result.success()
        return try {
            val outcomes = engine.backUp()
            notify(applicationContext, outcomes)
            Result.success()
        } catch (error: Exception) {
            engine.store.lastRunSummary = "Could not reach the server: ${error.message}"
            Result.retry()
        }
    }

    companion object {
        private const val CHANNEL = "backup"
        private const val WORK = "periodic-backup"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<BackupWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun notify(context: Context, outcomes: List<SaveOutcome>) {
            val uploaded = outcomes.count { it is SaveOutcome.Uploaded }
            val held = outcomes.count { it is SaveOutcome.Held }
            if (uploaded == 0 && held == 0) return
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Save backups", NotificationManager.IMPORTANCE_LOW),
            )
            val text = if (held > 0) "$held saves need your decision" else "$uploaded saves backed up"
            val notification = android.app.Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("PixelRelay")
                .setContentText(text)
                .build()
            runCatching { manager.notify(1, notification) }
        }
    }
}
