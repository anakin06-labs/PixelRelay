package io.github.anakin06labs.pixelrelay.app

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.Settings
import io.github.anakin06labs.pixelrelay.core.ActivityLog
import io.github.anakin06labs.pixelrelay.core.BackupLedger
import io.github.anakin06labs.pixelrelay.core.CardFile
import io.github.anakin06labs.pixelrelay.core.CardGame
import io.github.anakin06labs.pixelrelay.core.CardGameCache
import io.github.anakin06labs.pixelrelay.core.CardServer
import io.github.anakin06labs.pixelrelay.core.CardSyncRunner
import io.github.anakin06labs.pixelrelay.core.ChannelSave
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.RemoteRom
import io.github.anakin06labs.pixelrelay.core.RemoteSave
import io.github.anakin06labs.pixelrelay.core.RomCache
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.SaveScanner
import io.github.anakin06labs.pixelrelay.core.SaveServer
import io.github.anakin06labs.pixelrelay.core.SavesFolderUnavailable
import io.github.anakin06labs.pixelrelay.core.StatusCache
import io.github.anakin06labs.pixelrelay.core.SyncRunner
import io.github.anakin06labs.pixelrelay.core.UploadResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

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

    /** Where RetroArch's saves are on this device. */
    var savesFolder: String?
        get() = prefs.getString("saves", null)
        set(value) = prefs.edit().putString("saves", value).apply()

    var lastRunMillis: Long
        get() = prefs.getLong("lastRun", 0)
        set(value) = prefs.edit().putLong("lastRun", value).apply()

    /** True once the user has finished the first-run setup. */
    var setupDone: Boolean
        get() = prefs.getBoolean("setupDone", false)
        set(value) = prefs.edit().putBoolean("setupDone", value).apply()

    /** Something the user should know about the last pass, such as a missing folder or an unreachable server. */
    var lastProblem: String?
        get() = prefs.getString("lastProblem", null)
        set(value) = prefs.edit().putString("lastProblem", value).apply()

    /** Sync is paused for everything on this device. Changes are still recorded. */
    var pausedAll: Boolean
        get() = prefs.getBoolean("pausedAll", false)
        set(value) = prefs.edit().putBoolean("pausedAll", value).apply()

    /** Sync is paused for one emulator on this device. */
    fun paused(emulatorId: String): Boolean = prefs.getBoolean("paused:$emulatorId", false)

    fun setPaused(emulatorId: String, paused: Boolean) = prefs.edit().putBoolean("paused:$emulatorId", paused).apply()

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

/** What the app knows after its latest pass, for every screen to show. */
data class Snapshot(
    val statuses: List<GameStatus> = emptyList(),
    val running: Boolean = false,
    val lastRunMillis: Long = 0,
    val problem: String? = null,
) {
    val needUser: List<GameStatus> get() = statuses.filter { it.needsUser }
    fun count(vararg states: GameState): Int = statuses.count { it.state in states }
}

/** Everything a sync pass needs, built from the stored settings. One per process. */
class Engine private constructor(private val context: Context) {
    val store = Store(context)
    val ledger: BackupLedger by lazy { BackupLedger(File(context.filesDir, "ledger")) }
    val activity = ActivityLog(File(context.filesDir, "activity.log"))

    private val romCache = File(context.filesDir, "roms.json")
    private val cardGameCache = File(context.filesDir, "cardgames.json")
    private val statusFile = File(context.filesDir, "status.json")
    private val lock = Any()

    private val state = MutableStateFlow(Snapshot(StatusCache.read(statusFile), false, store.lastRunMillis, store.lastProblem))
    val snapshot: StateFlow<Snapshot> get() = state

    private fun client() = RommClient(requireNotNull(store.serverUrl), store.token)

    private fun server(): SaveServer {
        val romm = client()
        return object : SaveServer {
            override fun currentSaves(): Map<Long, RemoteSave> = romm.currentSaves()
            override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult =
                romm.uploadSave(rom.id, fileName, data, core, store.deviceId, overwrite)
            override fun download(save: RemoteSave): ByteArray = romm.downloadSave(save.id, store.deviceId)
            override fun deleteAll(romId: Long) = romm.deleteSavesOf(romId)
        }
    }

    /** The server's game list, or the copy kept from the last time it could be reached. */
    private fun roms(): Pair<List<RemoteRom>, Boolean> = try {
        val romm = client()
        romm.platforms().flatMap(romm::roms).also { runCatching { RomCache.write(romCache, it) } } to true
    } catch (error: Exception) {
        (RomCache.read(romCache) ?: throw error) to false
    }

    private var deviceNames: Map<String, String> = emptyMap()

    private fun runner(roms: List<RemoteRom>): SyncRunner {
        if (deviceNames.isEmpty()) deviceNames = runCatching { client().deviceNames() }.getOrDefault(emptyMap())
        return SyncRunner(
            ledger, roms, server(),
            mayWrite = { !Foreground.isOpen(context, RETROARCH_PACKAGES) },
            log = activity::add,
            deviceName = { id -> if (id == store.deviceId) "this device" else deviceNames[id] },
        )
    }

    val savesRoot: File? get() = store.savesFolder?.let(::File)

    // ---- games on a shared memory card, in a protected emulator folder ----

    /** The installed PS2 emulator whose card is synced, when the one-time pairing has been done. */
    fun cardEmulator(): InstalledEmulator? =
        if (!ProtectedAccess.paired(context)) null
        else Emulators.installed(context).firstOrNull { it.emulator.id in CARD_EMULATORS }

    private fun cardGames(): List<CardGame> = try {
        val romm = client()
        romm.platforms().filter { it.folder == "ps2" }.flatMap(romm::cardGames).also { runCatching { CardGameCache.write(cardGameCache, it) } }
    } catch (error: Exception) {
        CardGameCache.read(cardGameCache).orEmpty()
    }

    private fun cardRunner(games: List<CardGame>): CardSyncRunner {
        val romm = client()
        val server = object : CardServer {
            override fun current(game: CardGame) = romm.channelSave(game)
            override fun push(game: CardGame, card: ByteArray, expected: ChannelSave?) = romm.pushCard(game, card, expected, store.deviceId)
            override fun unit(save: ChannelSave) = romm.downloadSave(save.saveId, null)
            override fun merge(save: ChannelSave, card: ByteArray) = romm.mergeIntoCard(save, card, store.deviceId)
        }
        return CardSyncRunner(ledger, games, server, log = activity::add)
    }

    /** One pass over the PS2 memory card. Returns the games' statuses and a problem to show, if any. */
    private fun syncCard(): Pair<List<GameStatus>, String?> {
        val emulator = cardEmulator() ?: return emptyList<GameStatus>() to null
        val games = cardGames()
        if (games.isEmpty()) return emptyList<GameStatus>() to null
        val card = ProtectedCard(context, emulator.packageName)
        if (!card.reachable) {
            return state.value.statuses.filter { it.platform == "ps2" } to
                "${emulator.label} saves are waiting: its folder cannot be reached until this device has been on Wi-Fi once since it restarted."
        }
        val paused = store.pausedAll || store.paused(emulator.emulator.id)
        return try {
            cardRunner(games).run(card, paused) to null
        } catch (error: SavesFolderUnavailable) {
            state.value.statuses.filter { it.platform == "ps2" } to "${emulator.label}: ${error.message}"
        }
    }

    /** Applies one of the user's decisions about a memory-card game. */
    fun decideCard(action: (CardSyncRunner, CardFile) -> GameStatus?) = synchronized(lock) {
        val emulator = cardEmulator() ?: return@synchronized
        state.value = state.value.copy(running = true)
        val result = runCatching { action(cardRunner(cardGames()), ProtectedCard(context, emulator.packageName)) }.getOrNull()
        publish(state.value.statuses.map { if (result != null && it.key == result.key) result else it }, state.value.problem)
    }

    /**
     * One pass in both directions. Safe to call from anywhere, any number of times: passes never overlap.
     * Problems are recorded for the user to see, not thrown.
     */
    fun sync(reason: String = "") = synchronized(lock) {
        val root = savesRoot
        if (!store.paired || root == null || !hasAllFilesAccess()) return@synchronized
        state.value = state.value.copy(running = true)
        val paused = store.pausedAll || store.paused(RETROARCH)
        var problem: String? = null
        var statuses = state.value.statuses
        try {
            val (roms, reached) = roms()
            if (!reached && !paused) problem = "The server could not be reached. New saves are kept on this device and sent later."
            statuses = runner(roms).run(root, paused)
                // Card games are synced by their own pass below, not as files.
                .filterNot { it.platform == "ps2" } + state.value.statuses.filter { it.platform == "ps2" }
        } catch (error: SavesFolderUnavailable) {
            problem = "Sync is paused because ${error.message}. Is the SD card in?"
        } catch (error: Exception) {
            problem = "The server could not be reached and no game list is saved yet: ${error.message}"
        }
        runCatching { syncCard() }.onSuccess { (cards, cardProblem) ->
            statuses = statuses.filterNot { it.platform == "ps2" } + cards
            if (problem == null) problem = cardProblem
        }.onFailure { activity.add("Memory card sync failed: ${it.message ?: it.javaClass.simpleName}") }
        if (problem != null && problem != store.lastProblem) activity.add(problem)
        val waitingBefore = state.value.needUser.map { it.key }.toSet()
        publish(statuses, problem)
        announce(statuses, waitingBefore)
    }

    /** Tells other devices and the user what this pass did, briefly, and only when something happened. */
    private fun announce(statuses: List<GameStatus>, waitingBefore: Set<String>) {
        val sent = statuses.filter { it.state == GameState.SENT }
        val received = statuses.filter { it.state == GameState.RECEIVED }
        val newlyWaiting = statuses.filter { it.needsUser && it.key !in waitingBefore }
        if (sent.isNotEmpty()) store.serverUrl?.let(Nudge::send)
        // Never over a game: the note waits in the notification instead.
        if (Foreground.isOpen(context, RETROARCH_PACKAGES)) return
        when {
            newlyWaiting.size == 1 -> Feedback.show(context, "${newlyWaiting.single().title} needs you", attention = true)
            newlyWaiting.size > 1 -> Feedback.show(context, "${newlyWaiting.size} saves need you", attention = true)
            sent.size + received.size == 1 -> {
                val one = (sent + received).single()
                Feedback.show(context, if (one.state == GameState.SENT) "${one.title} synced" else "${one.title} updated from another device")
            }
            sent.size + received.size > 1 -> Feedback.show(context, "${sent.size + received.size} saves synced")
        }
    }

    /** Applies one of the user's decisions and shows the result at once. */
    fun decide(action: (SyncRunner, File) -> GameStatus?) = synchronized(lock) {
        val root = savesRoot ?: return@synchronized
        state.value = state.value.copy(running = true)
        val result = runCatching { action(runner(roms().first), root) }.getOrNull()
        val statuses = state.value.statuses.map { if (result != null && it.key == result.key) result else it }
        publish(statuses, state.value.problem)
    }

    private fun publish(statuses: List<GameStatus>, problem: String?) {
        store.lastRunMillis = System.currentTimeMillis()
        store.lastProblem = problem
        runCatching { StatusCache.write(statusFile, statuses) }
        state.value = Snapshot(statuses, false, store.lastRunMillis, problem)
    }

    /** Forgets the server and everything recorded about it, for connecting to a different one. */
    fun disconnect() = synchronized(lock) {
        store.token = null
        store.deviceId = null
        store.setupDone = false
        publish(emptyList(), null)
    }

    companion object {
        const val RETROARCH = "retroarch"
        val CARD_EMULATORS = setOf("armsx2", "aethersx2")
        val RETROARCH_PACKAGES = setOf("com.retroarch", "com.retroarch.aarch64", "com.retroarch.ra32")

        @Volatile private var instance: Engine? = null

        fun get(context: Context): Engine = instance ?: synchronized(this) {
            instance ?: Engine(context.applicationContext).also { instance = it }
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

/**
 * Whether an app is on screen right now, when the user has allowed "usage access". An emulator on
 * screen may still hold a save in memory, so a newer save is not written under it. Without the
 * permission nothing is known and writing goes ahead; a save the emulator then overwrites is caught
 * as a step backwards and held.
 */
object Foreground {
    fun allowed(context: Context): Boolean {
        val ops = context.getSystemService(android.app.AppOpsManager::class.java)
        return ops.unsafeCheckOpNoThrow(
            android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName,
        ) == android.app.AppOpsManager.MODE_ALLOWED
    }

    /** The package of the app most recently brought to the front, or null when that cannot be told. */
    fun current(context: Context): String? {
        if (!allowed(context)) return null
        val manager = context.getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val events = manager.queryEvents(now - 6 * 60 * 60 * 1000, now)
        val event = UsageEvents.Event()
        var front: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) front = event.packageName
        }
        return front
    }

    fun isOpen(context: Context, packages: Set<String>): Boolean = current(context) in packages
}
