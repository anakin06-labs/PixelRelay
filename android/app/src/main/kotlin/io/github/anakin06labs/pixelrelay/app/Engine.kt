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
import io.github.anakin06labs.pixelrelay.core.LocalRunner
import io.github.anakin06labs.pixelrelay.core.RommException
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

    /**
     * False from the moment a server is connected until the user has seen what the first sync will
     * do and started it. Nothing is sent or fetched before that.
     */
    var firstSyncDone: Boolean
        get() = prefs.getBoolean("firstSyncDone", lastRunMillis > 0)
        set(value) = prefs.edit().putBoolean("firstSyncDone", value).apply()

    /** Sync is paused for everything on this device. Changes are still recorded. */
    var pausedAll: Boolean
        get() = prefs.getBoolean("pausedAll", false)
        set(value) = prefs.edit().putBoolean("pausedAll", value).apply()

    /** Sync is paused for one emulator on this device. */
    /** Set the moment the saves folder is changed, cleared once everything recorded about the old one is forgotten. */
    var folderChanged: Boolean
        get() = prefs.getBoolean("folderChanged", false)
        set(value) { prefs.edit().putBoolean("folderChanged", value).commit() }

    /** The folder in use before the user pressed Change, so choosing the same one again is not a change. */
    var previousFolder: String?
        get() = prefs.getString("previousFolder", null)
        set(value) = prefs.edit().putString("previousFolder", value).apply()

    /** A RomM seen at a new address while the known one is silent. Only a suggestion until the user confirms it. */
    var movedTo: String?
        get() = prefs.getString("movedTo", null)
        set(value) = prefs.edit().putString("movedTo", value).apply()

    /** The count a home-screen hint was showing when the user hid it. It comes back when the count changes. */
    fun dismissed(hint: String): Int = prefs.getInt("hidden:$hint", -1)

    fun dismiss(hint: String, count: Int) = prefs.edit().putInt("hidden:$hint", count).apply()

    fun paused(emulatorId: String): Boolean = prefs.getBoolean("paused:$emulatorId", false)

    fun setPaused(emulatorId: String, paused: Boolean) = prefs.edit().putBoolean("paused:$emulatorId", paused).apply()

    /** Where the games themselves are on this device, when the user has a games folder. */
    var romsFolder: String?
        get() = prefs.getString("roms", null)
        set(value) = prefs.edit().putString("roms", value).apply()

    /** More game folders the user linked, beyond the first: another card, or one emulator's own folder. */
    var moreRoms: Set<String>
        get() = prefs.getStringSet("romsMore", emptySet()).orEmpty()
        set(value) = prefs.edit().putStringSet("romsMore", value).apply()

    /** True once the user has been shown the games folder step, so it is not looked for again behind their back. */
    var romsAsked: Boolean
        get() = prefs.getBoolean("romsAsked", false)
        set(value) = prefs.edit().putBoolean("romsAsked", value).apply()

    /** What the server lets this device do, as it said when the device was approved. */
    var scopes: Set<String>
        get() = prefs.getStringSet("scopes", emptySet()).orEmpty()
        set(value) = prefs.edit().putStringSet("scopes", value).apply()

    fun text(name: String): String? = prefs.getString("ui:$name", null)

    fun setText(name: String, value: String) = prefs.edit().putString("ui:$name", value).apply()

    /**
     * Saves the user chose not to be shown, by key. Hiding changes nothing else: the file is left alone,
     * its versions are still kept on this device, and it is still not sent anywhere.
     */
    /** Versions this app pinned on the server after a restore, as "channel|snapshot", to be let go of later. */
    var pins: Set<String>
        get() = prefs.getStringSet("serverPins", emptySet()).orEmpty()
        set(value) = prefs.edit().putStringSet("serverPins", value).apply()

    var hidden: Set<String>
        get() = prefs.getStringSet("hiddenSaves", emptySet()).orEmpty()
        set(value) = prefs.edit().putStringSet("hiddenSaves", value).apply()

    fun flag(name: String): Boolean = prefs.getBoolean(name, false)

    fun setFlag(name: String, value: Boolean) = prefs.edit().putBoolean(name, value).apply()

    /** Whether the user picked this emulator to be looked after. Null when they have not said. */
    fun chosen(emulatorId: String): Boolean? = if (prefs.contains("chosen:$emulatorId")) prefs.getBoolean("chosen:$emulatorId", false) else null

    fun setChosen(emulatorId: String, chosen: Boolean) = prefs.edit().putBoolean("chosen:$emulatorId", chosen).apply()

    val paired: Boolean get() = serverUrl != null && token != null

    /**
     * Forgets everything setup decided: the emulators picked, the folders, every pause and hidden hint.
     * What the app has recorded about saves is kept.
     */
    fun forgetSetup() {
        val edit = prefs.edit()
        for (key in prefs.all.keys) {
            if (key.startsWith("chosen:") || key.startsWith("paused:") || key.startsWith("hidden:") || key.startsWith("cardSeen:") ||
                key in setOf("saves", "previousFolder", "folderChanged", "roms", "romsMore", "romsAsked", "setupDone", "firstSyncDone", "pausedAll", "movedTo", "lastProblem", "serverPins", "ui:src:saves")
            ) edit.remove(key)
        }
        edit.commit()
    }
}

/** The places files can be on this device: shared storage, then every card or drive Android has mounted. */
object Storage {
    @Volatile private var app: Context? = null

    fun init(context: Context) { app = context.applicationContext }

    fun roots(): List<File> {
        val home = Environment.getExternalStorageDirectory()
        // Android's own list of what is mounted, whatever a card happens to be called.
        val mounted = runCatching {
            app?.getSystemService(android.os.storage.StorageManager::class.java)?.storageVolumes.orEmpty()
                .filter { it.state == Environment.MEDIA_MOUNTED }.mapNotNull { it.directory }
        }.getOrDefault(emptyList())
        // And anything under /storage that looks like a card, for a device whose list leaves one out.
        val named = File("/storage").listFiles().orEmpty().filter { it.isDirectory && it.name.matches(Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")) }
        return (listOf(home) + mounted + named).distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.path) }
    }
}

object Folders {
    /** Places RetroArch commonly keeps save states, and the one of them holding the most. */
    fun detectStates(): File? = Storage.roots().flatMap { listOf(File(it, "RetroArch/states"), File(it, "states")) }
        .map { it to io.github.anakin06labs.pixelrelay.core.StateScanner.scan(it).size }.filter { it.second > 0 }.maxByOrNull { it.second }?.first

    /** Places RetroArch commonly keeps saves: shared storage, then each SD card. */
    fun candidates(): List<File> = Storage.roots().flatMap { listOf(File(it, "RetroArch/saves"), File(it, "saves")) }

    /**
     * The candidate holding the most save files. When none holds any, RetroArch's own saves folder if
     * it is there: a RetroArch that has not saved a game yet still has it.
     */
    fun detect(): File? = candidates()
        .map { it to SaveScanner.scan(it).saves.size }
        .filter { it.second > 0 }
        .maxByOrNull { it.second }
        ?.first
        ?: candidates().firstOrNull { it.isDirectory && it.parentFile?.name == "RetroArch" }
}

/** What the app knows after its latest pass, for every screen to show. */
data class Snapshot(
    val statuses: List<GameStatus> = emptyList(),
    val running: Boolean = false,
    val lastRunMillis: Long = 0,
    val problem: String? = null,
    /** True when no server is connected and saves are protected on this device only. */
    val localOnly: Boolean = false,
    /** True when a server is connected but the first sync is waiting for the user to look at its plan. */
    val awaitingFirstSync: Boolean = false,
    /** True when a save was written too recently to be read: the pass looked, but is not finished with it. */
    val settling: Boolean = false,
) {
    val needUser: List<GameStatus> get() = statuses.filter { it.needsUser }
    fun count(vararg states: GameState): Int = statuses.count { it.state in states }
}

/** Everything a sync pass needs, built from the stored settings. One per process. */
class Engine private constructor(private val context: Context) {
    init { Storage.init(context); Emulators.load(context) }

    val store = Store(context)
    // The theme is read here, not by a screen: the mascot at the screen's edge is drawn with no screen open.
    init { Px.load(store); Diag.init(context, store) }
    val ledger: BackupLedger by lazy { BackupLedger(File(context.filesDir, "ledger")) }
    val activity = ActivityLog(File(context.filesDir, "activity.log"))

    private val romCache = File(context.filesDir, "roms.json")
    private val cardGameCache = File(context.filesDir, "cardgames.json")
    private val statusFile = File(context.filesDir, "status.json")
    private val lock = Any()

    private val state = MutableStateFlow(
        Snapshot(StatusCache.read(statusFile), false, store.lastRunMillis, store.lastProblem, localOnly = !store.paired, awaitingFirstSync = store.paired && !store.firstSyncDone),
    )
    val snapshot: StateFlow<Snapshot> get() = state

    fun client() = RommClient(requireNotNull(store.serverUrl), store.token)

    /** The games on this device and on the server, and anything moving between them. */
    val library: Library by lazy { Library(context, this) }

    /**
     * Whether this emulator is one the user wants looked after. Until they say, RetroArch counts once
     * its saves folder is known and a PS2 emulator once it has been unlocked, as before there was a choice.
     */
    fun chosen(emulatorId: String): Boolean = store.chosen(emulatorId) ?: when (emulatorId) {
        RETROARCH -> store.savesFolder != null
        in CARD_EMULATORS -> ProtectedAccess.paired(context)
        // PPSSPP is looked after once the user picks it: its saves are in ordinary storage and need no unlock.
        else -> false
    }

    /** True when sending games to the server is allowed for this device. */
    val canUpload: Boolean get() = store.paired && store.scopes.containsAll(RommClient.LIBRARY_SCOPES.take(1))

    private fun remember(pin: io.github.anakin06labs.pixelrelay.core.Pin) { store.pins = store.pins + "${pin.channelId}|${pin.snapshotId}" }

    /** Lets go of the pins restores made on the server, once each is no longer a duplicate there. */
    private fun releasePins() {
        val mine = store.pins.mapNotNull { text -> text.split('|').takeIf { it.size == 2 }?.let { io.github.anakin06labs.pixelrelay.core.Pin(it[0], it[1].toLongOrNull() ?: return@mapNotNull null) } }
        if (mine.isEmpty()) return
        runCatching { client().releasePins(mine) }.onSuccess { kept -> store.pins = kept.map { "${it.channelId}|${it.snapshotId}" }.toSet() }
    }

    private fun server(slot: String? = null): SaveServer {
        val romm = if (slot == null) client() else client().inSlot(slot)
        return object : SaveServer {
            override fun currentSaves(): Map<Long, RemoteSave> = romm.currentSaves()
            override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult =
                romm.uploadSave(rom.id, fileName, data, core, store.deviceId, overwrite)
            override fun download(save: RemoteSave): ByteArray = romm.downloadSave(save.id, store.deviceId)
            override fun deleteAll(romId: Long) = romm.deleteSavesOf(romId)
            override fun pin(romId: Long, saveId: Long) { remember(romm.pinSave(romId, saveId) ?: error("its place in the history was not found")) }
            override fun holds(save: RemoteSave) { store.deviceId?.let { romm.confirmHolds(save.id, it, save.md5) } }
        }
    }

    /** The server's game list, or the copy kept from the last time it could be reached. */
    fun roms(): Pair<List<RemoteRom>, Boolean> = try {
        val romm = client()
        romm.platforms().flatMap(romm::roms).also { runCatching { RomCache.write(romCache, it) } } to true
    } catch (error: RommException) {
        // Being refused is not the same as being out of reach: the user has to reconnect.
        if (error.code == 401 || error.code == 403) throw error
        (RomCache.read(romCache) ?: throw error) to false
    } catch (error: Exception) {
        (RomCache.read(romCache) ?: throw error) to false
    }

    private var deviceNames: Map<String, String> = emptyMap()

    /** What this device is called: the name it has on the server, else its model. */
    fun thisDeviceName(): String = store.deviceId?.let { deviceNames[it] } ?: android.os.Build.MODEL

    /**
     * The games whose files are on this device, by the server's id for each. Null when that cannot be
     * told (no games folder is linked, or it could not be read), and every arriving save is then taken.
     */
    private fun gamesHere(): Set<Long>? {
        if (library.romsRoots.isEmpty()) return null
        // The first pass after the app starts comes before the library has been read: it is read first.
        if (library.flow.value.games.isEmpty()) runCatching { library.refreshNow() }
        val games = library.flow.value.games.takeIf { it.isNotEmpty() } ?: return null
        return games.filter { it.here }.mapNotNull { it.rom?.id }.toSet()
    }

    private fun runner(roms: List<RemoteRom>): SyncRunner {
        if (deviceNames.isEmpty()) deviceNames = runCatching { client().deviceNames() }.getOrDefault(emptyMap())
        return SyncRunner(
            ledger, roms, server(),
            mayWrite = { !Foreground.mayBeRunning(context, RETROARCH_PACKAGES) },
            log = activity::add,
            deviceName = { id -> if (id == store.deviceId) "this device" else deviceNames[id] },
            wanted = gamesHere()?.let { here -> { rom: RemoteRom -> rom.id in here } } ?: { true },
            emptyLayout = library.retroArchLayout,
        )
    }

    val savesRoot: File? get() = store.savesFolder?.takeIf { chosen(RETROARCH) }?.let(::File)

    /**
     * Points the app at a saves folder. A different folder may hold older copies of the same games, so
     * nothing recorded about the server is trusted any more and the first-sync plan is shown again
     * before anything moves.
     */
    fun useSavesFolder(path: String?) {
        val before = store.savesFolder
        if (path == null) {
            if (before != null) store.previousFolder = before
            store.savesFolder = null
            return
        }
        // Raised before the folder moves, so no pass can look at the new folder with the old records.
        val last = before ?: store.previousFolder
        if (last != null && path != last) store.folderChanged = true
        store.savesFolder = path
    }

    /** Finishes a folder change under the lock, before any pass or plan looks at the new folder. */
    private fun settleFolderChange() {
        if (!store.folderChanged) return
        if (store.paired) store.firstSyncDone = false
        ledger.forgetServer()
        store.folderChanged = false
        activity.add("Saves folder changed. Everything will be checked again before syncing.")
    }

    // ---- games on a shared memory card, in a protected emulator folder ----

    /** The installed PS2 emulator whose card is synced, when the one-time pairing has been done. */
    fun cardEmulator(): InstalledEmulator? =
        if (!ProtectedAccess.paired(context)) null
        else Emulators.installed(context).firstOrNull { it.emulator.id in CARD_EMULATORS && chosen(it.emulator.id) }

    /** The memory cards last seen in this emulator's slots, slot 1 first. */
    fun cardPaths(emulatorId: String): List<String> = store.text("cards:$emulatorId").orEmpty().lines().filter { it.isNotBlank() }

    private fun cardGames(): List<CardGame> = try {
        val romm = client()
        romm.platforms().filter { it.folder in CARD_PLATFORMS }.flatMap(romm::cardGames).also { runCatching { CardGameCache.write(cardGameCache, it) } }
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
            override fun pin(save: ChannelSave) { romm.pinSnapshot(save.snapshotId); remember(io.github.anakin06labs.pixelrelay.core.Pin(save.channelId, save.snapshotId)) }
        }
        val here = gamesHere()
        return CardSyncRunner(ledger, games, server, log = activity::add, wanted = { game -> here == null || game.rom.id in here })
    }

    /** One pass over the PS2 memory card. Returns the games' statuses and a problem to show, if any. */
    private fun syncCard(): Pair<List<GameStatus>, String?> {
        val emulator = cardEmulator() ?: return emptyList<GameStatus>() to null
        val games = cardGames()
        if (games.isEmpty()) return emptyList<GameStatus>() to null
        val cards = ProtectedCard.list(context, emulator.packageName)
            ?: return state.value.statuses.filter { onCard(it.platform) } to
                "${emulator.label} saves are waiting: its folder cannot be reached until this device has been on Wi-Fi once since it restarted."
        // No card yet: the emulator has not been opened and used.
        if (cards.isEmpty()) return emptyList<GameStatus>() to null
        store.setFlag("cardSeen:${emulator.emulator.id}", true)
        store.setText("cards:${emulator.emulator.id}", cards.joinToString("\n") { it.path })
        val paused = store.pausedAll || store.paused(emulator.emulator.id)
        return try {
            cardRunner(games).run(cards, paused) to null
        } catch (error: SavesFolderUnavailable) {
            state.value.statuses.filter { onCard(it.platform) } to "${emulator.label}: ${error.message}"
        }
    }

    /** Applies one of the user's decisions about a memory-card game. */
    fun decideCard(key: String? = null, action: (CardSyncRunner, CardFile) -> GameStatus?) = synchronized(lock) {
        val emulator = cardEmulator() ?: return@synchronized
        val cards = ProtectedCard.list(context, emulator.packageName)?.takeIf { it.isNotEmpty() } ?: return@synchronized
        state.value = state.value.copy(running = true)
        val runner = cardRunner(cardGames())
        // A decision about one game is carried out on the card that game's saves are on.
        val result = runCatching { action(runner, if (key == null) cards.first() else runner.cardOf(key, cards)) }.getOrNull()
        publish(state.value.statuses.map { if (result != null && it.key == result.key) result else it }, state.value.problem)
    }

    /**
     * One pass in both directions. Safe to call from anywhere, any number of times: passes never overlap.
     * Problems are recorded for the user to see, not thrown.
     */
    fun sync(reason: String = "") = synchronized(lock) {
        Emulators.refresh(context, store)
        // RetroArch was picked before it had made its saves folder: look again, now that it may have.
        if (store.savesFolder == null && store.chosen(RETROARCH) == true && hasAllFilesAccess()) Folders.detect()?.let { useSavesFolder(it.path); activity.add("Found RetroArch's saves in ${it.path}.") }
        // A folder taken while it was empty was only a guess. While it still holds nothing and has never
        // held anything, another place that does hold saves is the one RetroArch really uses.
        store.savesFolder?.let { now ->
            if (store.text("src:saves") != "picked" && hasAllFilesAccess() && !ledger.hasRecords() && SaveScanner.scan(File(now)).saves.isEmpty()) {
                Folders.detect()?.takeIf { it.path != now && SaveScanner.scan(it).saves.isNotEmpty() }
                    ?.let { useSavesFolder(it.path); activity.add("Found RetroArch's saves in ${it.path}.") }
            }
        }
        val root = savesRoot
        if (root == null && (!store.paired || (cardEmulator() == null && SaveSources.all.none { chosen(it.emulator) }))) {
            // No emulator's saves to look at yet. The game library can still be shown.
            publish(emptyList(), null)
            library.refreshSoon()
            return@synchronized
        }
        settleFolderChange()
        if (!hasAllFilesAccess()) {
            // Said out loud: a revoked permission must not look like "all synced".
            return@synchronized publish(state.value.statuses, "PixelRelay can no longer read your saves. Open it to allow file access again.")
        }
        if (ledger.recovered) {
            // The record of what was synced was damaged and started afresh: check everything with the user first.
            ledger.recoveryHandled()
            if (store.paired) store.firstSyncDone = false
            activity.add("PixelRelay's records were damaged and have been rebuilt. Look over the plan before syncing again.")
        }
        if (!store.paired) return@synchronized syncAlone(root!!)
        if (!store.firstSyncDone) return@synchronized publish(state.value.statuses, state.value.problem)
        state.value = state.value.copy(running = true)
        val paused = store.pausedAll || store.paused(RETROARCH)
        Diag.detail("pass start" + if (paused) " (paused)" else "")
        var problem: String? = null
        var statuses = state.value.statuses
        val bundled = mutableMapOf<String, List<GameStatus>>()
        try {
            var (roms, reached) = roms()
            // Out of reach: look for it at a new address, at most once every ten minutes.
            if (!reached && System.currentTimeMillis() - lastRescueMillis > 3_600_000) {
                lastRescueMillis = System.currentTimeMillis()
                if (findMovedServer()) roms().let { roms = it.first; reached = it.second }
            }
            if (reached) store.movedTo = null
            if (!reached && !paused) problem = if (store.movedTo != null) "Server moved? Check Settings." else "Offline. Will sync later."
            // Records filed under RetroArch's keys by an earlier build for a save another emulator keeps are dropped:
            // each emulator's saves are now recorded under its own keys.
            for ((key, record) in ledger.records()) {
                if (key.startsWith("rom:") && record.sourcePath?.let { path -> SaveSources.all.any { path.endsWith(it.extension) } } == true) ledger.remove(key)
            }
            // A system another emulator the user picked is the one to play is left to that emulator: RetroArch
            // would otherwise fetch that emulator's saves into its own folder.
            val others = SaveSources.all.filter { it.emulator != RETROARCH && chosen(it.emulator) }.flatMap { it.platforms.orEmpty() }.toSet()
            // A system one of RetroArch's whole-emulator cores plays has no save files of RetroArch's usual kind at all.
            val cores = SaveSources.under(RETROARCH).flatMap { it.platforms.orEmpty() }.toSet()
            val files = if (root == null) null else runner(roms.filterNot { rom ->
                val system = io.github.anakin06labs.pixelrelay.core.Systems.canon(rom.platform)
                system in cores || (system in others && library.owner(system) != RETROARCH)
            })
            statuses = (files?.run(root!!, paused) ?: emptyList())
                .also { keptOnly = files?.keptOnly.orEmpty().toList(); settling = files?.stillWriting == true || it.any { status -> status.state == GameState.WRITING } }
                // Card games are synced by their own pass below, not as files.
                .filterNot { onCard(it.platform) } + state.value.statuses.filter { onCard(it.platform) }
            // Every other emulator the user picked: each game's save files are bundled and synced like any other save.
            for (source in SaveSources.all) {
                runCatching { syncSource(source, roms) }
                    .onFailure { activity.add("${source.name} saves could not be synced: ${it.message ?: it.javaClass.simpleName}"); Diag.error("sync " + source.id, it) }
                    .getOrNull()?.let { bundled[source.id] = it }
            }
            // A save of any emulator still being written means another look is owed soon.
            if (bundled.values.any { list -> list.any { it.state == GameState.WRITING } }) settling = true
        } catch (error: SavesFolderUnavailable) {
            problem = "Sync is paused because ${error.message}. Is the SD card in?"
        } catch (error: RommException) {
            problem = if (error.code == 401 || error.code == 403) "Your server no longer accepts this device. Reconnect it in Settings."
            else "Offline. Will sync later."
            activity.add("Server error: ${error.message}")
            Diag.error("sync pass, server", error)
        } catch (error: Exception) {
            problem = "Offline. Will sync later."
            activity.add("Could not sync: ${error.message ?: error.javaClass.simpleName}")
            Diag.error("sync pass", error)
        }
        runCatching { syncCard() }.onSuccess { (cards, cardProblem) ->
            statuses = statuses.filterNot { onCard(it.platform) } + cards
            if (problem == null) problem = cardProblem
        }.onFailure { activity.add("Memory card sync failed: ${it.message ?: it.javaClass.simpleName}"); Diag.error("memory card sync", it) }
        // A bundled emulator's statuses replace its last ones when its pass ran; when it could not run, the last ones stand.
        statuses = statuses.filter { it.source == null } + SaveSources.all.flatMap { source ->
            bundled[source.id] ?: if (chosen(source.emulator)) state.value.statuses.filter { it.source == source.id } else emptyList()
        }
        if (problem != null && problem != store.lastProblem) activity.add(problem)
        val waitingBefore = state.value.needUser.map { it.key }.toSet()
        Diag.detail("pass done: " + statuses.groupingBy { it.state.name }.eachCount().entries.joinToString(", ") { "${it.value} ${it.key}" } + (problem?.let { "; problem: $it" } ?: ""))
        publish(statuses, problem)
        announce(statuses, waitingBefore)
        if (store.paired) releasePins()
        // Save states follow the saves, off this thread: they are large, and nothing should wait on them.
        syncStatesSoon()
        library.refreshSoon()
    }

    /** With no server: watch the saves and keep their versions on this device. */
    private fun syncAlone(root: File) {
        state.value = state.value.copy(running = true)
        var problem: String? = null
        var statuses = state.value.statuses
        try {
            statuses = LocalRunner(ledger, mayWrite = { !Foreground.mayBeRunning(context, RETROARCH_PACKAGES) }, log = activity::add).run(root)
        } catch (error: SavesFolderUnavailable) {
            problem = "Saves cannot be reached: ${error.message}. Is the SD card in?"
        }
        if (problem != null && problem != store.lastProblem) activity.add(problem)
        val waitingBefore = state.value.needUser.map { it.key }.toSet()
        publish(statuses, problem)
        val newlyWaiting = statuses.filter { it.needsUser && it.key !in waitingBefore }
        if (newlyWaiting.isNotEmpty() && !Foreground.isOpen(context, RETROARCH_PACKAGES)) {
            Feedback.show(context, if (newlyWaiting.size == 1) "${shortTitle(newlyWaiting.single().title)} needs you" else "${newlyWaiting.size} saves need you", attention = true)
        }
    }

    /** Applies one of the user's decisions while no server is connected. */
    fun decideAlone(action: (LocalRunner, File) -> GameStatus?) = synchronized(lock) {
        val root = savesRoot ?: return@synchronized
        val runner = LocalRunner(ledger, mayWrite = { !Foreground.mayBeRunning(context, RETROARCH_PACKAGES) }, log = activity::add)
        val result = runCatching { action(runner, root) }.getOrNull()
        publish(state.value.statuses.map { if (result != null && it.key == result.key) result else it }, state.value.problem)
    }

    /**
     * Connects a server. Everything recorded about any earlier server is forgotten (the saves' own
     * versions are kept), and nothing is sent or fetched until the user starts the first sync.
     */
    fun connect(serverUrl: String, token: String, deviceId: String, scopes: List<String> = emptyList()) = synchronized(lock) {
        if (store.paired && store.serverUrl == serverUrl) {
            // The same server, approved again (to allow sending games): nothing it knows is forgotten.
            store.token = token
            store.deviceId = deviceId
            store.scopes = scopes.toSet()
            activity.add("This device was approved again on $serverUrl.")
            return@synchronized
        }
        store.scopes = scopes.toSet()
        store.serverUrl = serverUrl
        store.token = token
        store.deviceId = deviceId
        store.firstSyncDone = false
        ledger.forgetServer()
        activity.add("Connected to $serverUrl.")
        publish(emptyList(), null)
    }

    /**
     * What the first sync would do, without doing it. SENT and RECEIVED in the result mean "would be
     * sent" and "would be fetched".
     * @throws Exception when the server or the saves folder cannot be reached.
     */
    fun plan(): List<GameStatus> = synchronized(lock) {
        val root = savesRoot
        settleFolderChange()
        val (list, reached) = roms()
        check(reached && runCatching { client().currentSaves(); true }.getOrDefault(false)) { "Your server cannot be reached right now." }
        val files = if (root == null) emptyList() else runner(list).plan(root).filterNot { onCard(it.platform) }
        val cards = runCatching {
            val emulator = cardEmulator() ?: return@runCatching emptyList()
            val games = cardGames()
            val cards = ProtectedCard.list(context, emulator.packageName).orEmpty()
            if (games.isEmpty() || cards.isEmpty()) emptyList() else cardRunner(games).plan(cards)
        }.getOrDefault(emptyList())
        files + cards
    }

    /** The user has seen the plan: sync for real from now on. */
    fun startFirstSync() {
        store.firstSyncDone = true
        activity.add("First sync started.")
        sync()
    }

    /**
     * The server stopped answering at its address. Home servers get a new address when a router hands
     * them one, so the network is searched for a RomM that accepts this device's token; if one is
     * found the address is updated and sync carries on.
     */
    private fun findMovedServer(): Boolean {
        val old = store.serverUrl ?: return false
        if (Discovery.probe(old) != null) return false
        // Only on the network the server was on: the token is never offered to a machine anywhere else.
        val home = Discovery.network(old) ?: return false
        if (home !in Discovery.ownNetworks()) return false
        // A RomM at a new address is only suggested. The token goes nowhere until the user says it is theirs.
        val found = Discovery.find().firstOrNull { it.url != old && Discovery.network(it.url) == home }
        if (found != null && store.movedTo != found.url) {
            store.movedTo = found.url
            activity.add("RomM found at ${found.url}. If your server moved, confirm it in Settings.")
        }
        return false
    }

    private var lastRescueMillis = 0L
    @Volatile private var keptOnly: List<String> = emptyList()
    @Volatile private var settling = false
    private var warnedBlocked: Set<String> = emptySet()

    /** Tells other devices and the user what this pass did, briefly, and only when something happened. */
    private fun announce(statuses: List<GameStatus>, waitingBefore: Set<String>) {
        val sent = statuses.filter { it.state == GameState.SENT }
        val received = statuses.filter { it.state == GameState.RECEIVED }
        val newlyWaiting = statuses.filter { it.needsUser && it.key !in waitingBefore }
        if (sent.isNotEmpty()) store.serverUrl?.let(Nudge::send)
        // A newer save is waiting but its emulator is open: say so once, so the game can be closed first.
        val blocked = statuses.filter { it.state == GameState.WAITING_FOR_EMULATOR && it.path != null }.map { it.key }.toSet()
        val newlyBlocked = statuses.filter { it.key in blocked && it.key !in warnedBlocked }
        warnedBlocked = blocked
        if (newlyBlocked.isNotEmpty()) {
            Feedback.show(context, "Newer ${shortTitle(newlyBlocked.first().title)} save waiting. Close the game to get it", attention = true, evenOverGame = true)
            return
        }
        // Anything else is never shown over a game: it waits in the notification instead.
        if (Foreground.isOpen(context, RETROARCH_PACKAGES)) return
        when {
            newlyWaiting.size == 1 -> Feedback.show(context, "${shortTitle(newlyWaiting.single().title)} needs you", attention = true)
            newlyWaiting.size > 1 -> Feedback.show(context, "${newlyWaiting.size} saves need you", attention = true)
            sent.size + received.size == 1 -> {
                val one = (sent + received).single()
                Feedback.show(context, if (one.state == GameState.SENT) "${shortTitle(one.title)} synced" else "${shortTitle(one.title)} updated")
            }
            sent.size + received.size > 1 -> Feedback.show(context, "${sent.size + received.size} saves synced")
            // Nothing was sent, but a save did change: say where it stands, so silence is never mistaken for a sync.
            keptOnly.size == 1 -> Feedback.show(context, "${shortTitle(keptOnly.single())} saved here only. Not on RomM")
            keptOnly.size in 2..3 -> Feedback.show(context, "${keptOnly.size} saves kept here only. Not on RomM")
        }
    }

    // ---- emulators outside RetroArch: each game's save files, bundled ----

    private fun stagingDir(source: SaveSource) = File(context.filesDir, "staging/${source.id}")

    /** A folder inside an emulator's protected data, as a save tree, once the device has been unlocked. */
    fun protectedTree(packageName: String, below: String, folders: List<String>): io.github.anakin06labs.pixelrelay.core.SaveTree? {
        if (!ProtectedAccess.paired(context)) return null
        val installed = Emulators.installed(context).firstOrNull { packageName in it.emulator.packages }?.packageName ?: return null
        return ProtectedTree(context, "/storage/emulated/0/Android/data/$installed/$below", folders)
    }

    /**
     * A folder as a save tree, wherever it is: inside an app's hidden data it is reached through the unlock,
     * anywhere else it is an ordinary folder.
     */
    fun treeAt(path: String): io.github.anakin06labs.pixelrelay.core.SaveTree? =
        if ("/Android/data/" in path) { if (ProtectedAccess.paired(context)) ProtectedTree(context, path, listOf(".")) else null }
        else io.github.anakin06labs.pixelrelay.core.FileTree(File(path))

    /** Where an emulator's saves are, for showing. Null when they cannot be found. */
    fun treeOf(source: SaveSource): io.github.anakin06labs.pixelrelay.core.SaveTree? = runCatching { source.tree(this) }.getOrNull()

    /** Each game file's own key for this emulator, read from the file once and remembered by its path and size. */
    private fun keysOf(source: SaveSource): Map<String, io.github.anakin06labs.pixelrelay.core.LibraryGame> {
        val book = File(context.filesDir, "ids-${source.id}.txt")
        val known = runCatching { book.readLines().mapNotNull { line -> line.split('\t').takeIf { it.size == 3 }?.let { (it[0] + "|" + it[1]) to it[2] } }.toMap() }.getOrDefault(emptyMap()).toMutableMap()
        var learnt = false
        val result = mutableMapOf<String, io.github.anakin06labs.pixelrelay.core.LibraryGame>()
        for (game in library.flow.value.games) {
            val file = game.local ?: continue
            if (source.platforms != null && game.system !in source.platforms) continue
            val at = file.path + "|" + file.sizeBytes
            val key = known[at] ?: (runCatching { source.gameKey(game) }.getOrNull() ?: "").also { known[at] = it; learnt = true }
            if (key.isNotEmpty()) result.getOrPut(key) { game }
        }
        if (learnt) runCatching { book.writeText(known.entries.joinToString("\n") { it.key.replace("|", "\t") + "\t" + it.value }) }
        return result
    }

    private fun sourceRunner(source: SaveSource, roms: List<RemoteRom>): SyncRunner {
        if (deviceNames.isEmpty()) deviceNames = runCatching { client().deviceNames() }.getOrDefault(emptyMap())
        val here = gamesHere()
        return SyncRunner(
            ledger, roms.filter { source.platforms == null || io.github.anakin06labs.pixelrelay.core.Systems.canon(it.platform) in source.platforms }, server(slotOf(source)),
            mayWrite = { !Foreground.mayBeRunning(context, source.packages) },
            log = activity::add,
            deviceName = { id -> if (id == store.deviceId) "this device" else deviceNames[id] },
            // A RetroArch core's saves are fetched only where RetroArch is what plays the system: where another
            // emulator does, the saves already here are still looked after, and no more are brought in.
            wanted = { rom -> (here == null || rom.id in here) && (source.emulator != RETROARCH || library.owner(io.github.anakin06labs.pixelrelay.core.Systems.canon(rom.platform)) == RETROARCH) },
            // Bundles are this app's own files, one folder, each named after its game.
            emptyLayout = io.github.anakin06labs.pixelrelay.core.SaveLayout.FLAT,
            // Its own records, apart from RetroArch's and from every other emulator's.
            keyPrefix = "${source.id}:",
        )
    }

    /** The name of an emulator's own line of saves on the server. */
    private fun slotOf(source: SaveSource) = "pixelrelay-${source.id}"

    /** The server's number for the game a save's record is about, whichever emulator keeps the save. */
    fun romIdOf(status: GameStatus): Long? = status.key.substringAfter(':').toLongOrNull()

    private fun stageOf(source: SaveSource): io.github.anakin06labs.pixelrelay.core.BundleStaging? =
        if (!chosen(source.emulator) || (source.emulator == RETROARCH && savesRoot == null)) null else treeOf(source)?.let { io.github.anakin06labs.pixelrelay.core.BundleStaging(it, stagingDir(source), source.extension, source.keyOf) }

    /** Packs each game's save files into its bundle, under the game's name when the game file is here. */
    private fun packSource(source: SaveSource, stage: io.github.anakin06labs.pixelrelay.core.BundleStaging) {
        val games = keysOf(source)
        stage.pack { key -> games[key]?.let { it.rom?.nameNoExtension ?: it.local?.stem } ?: key }
    }

    /** One pass over one emulator's saves. Null when it is not looked after or its saves cannot be found. */
    private fun syncSource(source: SaveSource, roms: List<RemoteRom>): List<GameStatus>? {
        val stage = stageOf(source) ?: return null
        if (lostTrack(source, stage)) return null
        packSource(source, stage)
        val statuses = sourceRunner(source, roms).run(stagingDir(source), store.pausedAll || store.paused(source.emulator))
        val unpacked = stage.unpack()
        val name = source.name
        if (unpacked.isNotEmpty()) activity.add("$name: " + (if (unpacked.size == 1) "1 save" else "${unpacked.size} saves") + " put in place.")
        // Every status says which emulator the save is kept by: that is what its page, its decisions and its restores go by.
        return statuses.map { it.copy(source = source.id, platform = it.platform ?: source.platforms?.firstOrNull()) }
    }

    /** The version of the emulator a line of saves belongs to, as installed now. */
    private fun versionOf(source: SaveSource): String? = source.packages.firstNotNullOfOrNull { name ->
        runCatching { context.packageManager.getPackageInfo(name, 0).let { if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode.toLong() }.toString() }.getOrNull()
    }

    /**
     * True when an emulator has changed how it keeps its saves. The sign is exact: saves were recognised
     * before, the emulator has been updated since, and now none are. Its saves are then left completely
     * alone, here and on the server, until a save is recognised again: nothing is sent, nothing is put
     * back, and nothing is taken to have been deleted.
     */
    private fun lostTrack(source: SaveSource, stage: io.github.anakin06labs.pixelrelay.core.BundleStaging): Boolean {
        val found = stage.games().size
        val version = versionOf(source) ?: return false
        if (found > 0) {
            store.setText("seen:${source.id}", "$found|$version")
            if (stopped(source)) { store.setText("stopped:${source.id}", ""); activity.add("${source.name}: its saves are recognised again.") }
            return false
        }
        val before = store.text("seen:${source.id}")?.split('|')?.takeIf { it.size == 2 } ?: return false
        if ((before[0].toIntOrNull() ?: 0) == 0 || before[1] == version) return stopped(source)
        if (!stopped(source)) {
            store.setText("stopped:${source.id}", version)
            activity.add("${source.name} was updated and no longer keeps its saves where it did. They are left alone until PixelRelay is updated. Nothing was removed.")
        }
        return true
    }

    /** True while an emulator's saves are left alone because it changed how it keeps them. */
    fun stopped(source: SaveSource): Boolean = !store.text("stopped:${source.id}").isNullOrEmpty()

    /** The file a save's status stands for, wherever its emulator keeps it. */
    fun fileOf(status: GameStatus): File? = status.path?.let { path ->
        SaveSources.of(status.source)?.let { File(stagingDir(it), path) } ?: store.savesFolder?.let { File(it, path) }
    }

    // ---- save states ----

    /** How every save state stands, as of the last look. */
    private val stateList = MutableStateFlow<List<io.github.anakin06labs.pixelrelay.core.StateStatus>>(emptyList())
    val states: StateFlow<List<io.github.anakin06labs.pixelrelay.core.StateStatus>> get() = stateList

    private val stateLedger by lazy { io.github.anakin06labs.pixelrelay.core.StateLedger(File(context.filesDir, "states.json")) }
    private val stateWorker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val statesBusy = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Where RetroArch keeps its save states: where its own settings say, else where they are found. */
    fun statesRoot(): File? = (library.retroArchStates?.let(::File)?.takeIf { it.isDirectory } ?: Folders.detectStates())?.takeIf { chosen(RETROARCH) }

    /** True when the user has save states switched on. They are on unless switched off. */
    var statesOn: Boolean
        get() = !store.flag("statesOff")
        set(value) { store.setFlag("statesOff", !value); if (value) syncStatesSoon() }

    fun syncStatesSoon() {
        if (!statesBusy.compareAndSet(false, true)) return
        stateWorker.execute { try { syncStates() } finally { statesBusy.set(false) } }
    }

    /**
     * One pass over RetroArch's save states. With no server, or sync paused, switched off, or on a
     * metered network, the states on this device are only listed: nothing moves.
     */
    private fun syncStates() {
        val root = statesRoot() ?: run { stateList.value = emptyList(); return }
        if (!hasAllFilesAccess()) return
        fun listed() = io.github.anakin06labs.pixelrelay.core.StateScanner.scan(root).map {
            io.github.anakin06labs.pixelrelay.core.StateStatus(null, it.gameStem, null, it.slot, it.relativePath, io.github.anakin06labs.pixelrelay.core.StateOutcome.LOCAL_ONLY, "On this device.", it.file.length(), it.file.lastModified(), false)
        }
        val moving = store.paired && store.firstSyncDone && statesOn && !store.pausedAll && !store.paused(RETROARCH) && library.onWifi()
        if (!moving) {
            // Kept as last known when they were synced before: a pause does not make the marks forget what is on RomM.
            if (stateList.value.isEmpty()) stateList.value = listed()
            return
        }
        try {
            val romm = client()
            val server = object : io.github.anakin06labs.pixelrelay.core.StateServer {
                override fun states() = romm.states()
                override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?) = romm.uploadState(rom.id, fileName, data, core, store.deviceId)
                override fun download(state: io.github.anakin06labs.pixelrelay.core.RemoteState) = romm.downloadState(state.id)
            }
            val here = gamesHere()
            val result = io.github.anakin06labs.pixelrelay.core.StateSyncRunner(
                stateLedger, roms().first, server, File(context.filesDir, "states-kept"),
                mayWrite = { !Foreground.mayBeRunning(context, RETROARCH_PACKAGES) },
                wanted = { rom -> here == null || rom.id in here },
            ).run(root)
            stateList.value = result
            val sent = result.count { it.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.SENT }
            val got = result.count { it.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.RECEIVED }
            val failed = result.count { it.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.FAILED }
            if (sent + got + failed > 0) activity.add(listOfNotNull(
                "Save states:",
                "$sent sent".takeIf { sent > 0 }, "$got fetched".takeIf { got > 0 }, "$failed failed".takeIf { failed > 0 },
            ).joinToString(" ").replace(": ", ": ").replace(" sent ", " sent, ").replace(" fetched ", " fetched, ") + ".")
        } catch (error: Exception) {
            if (stateList.value.isEmpty()) stateList.value = listed()
            activity.add("Save states could not be synced: ${error.message ?: error.javaClass.simpleName}")
        }
    }

    /** The server's list of versions for each save, as last read, so a game's page can show it without waiting. */
    val versionsSeen = java.util.concurrent.ConcurrentHashMap<String, List<io.github.anakin06labs.pixelrelay.core.ServerVersion>>()

    /**
     * The versions the server keeps of one save, newest first. Null when the server cannot be asked
     * right now, which is not the same as it keeping none.
     */
    fun serverVersions(status: GameStatus): List<io.github.anakin06labs.pixelrelay.core.ServerVersion>? {
        if (!store.paired) return null
        return runCatching {
            val romm = client()
            if (onCard(status.platform)) {
                val game = cardGames().firstOrNull { CardSyncRunner.keyFor(it) == status.key } ?: return@runCatching emptyList()
                romm.cardVersions(game, ownDeviceId = store.deviceId)
            } else {
                val id = romIdOf(status) ?: return@runCatching emptyList()
                if (deviceNames.isEmpty()) deviceNames = romm.deviceNames()
                (SaveSources.of(status.source)?.let { romm.inSlot(slotOf(it)) } ?: romm).saveVersions(id, deviceNames, store.deviceId)
            }
        }.getOrNull()
    }

    /**
     * Why a save cannot be put back right now: its emulator still has it open, and would write its own
     * copy back over the restored one. Null when it can be, and when nothing can be told either way.
     * Memory cards make this check themselves.
     */
    fun restoreBlocked(status: GameStatus): String? {
        if (onCard(status.platform)) return null
        SaveSources.of(status.source)?.let { source -> return if (Foreground.allowed(context) && Foreground.isOpen(context, source.packages)) "Close the game first" else null }
        if (Foreground.allowed(context)) return if (Foreground.isOpen(context, RETROARCH_PACKAGES)) "Close the game first" else null
        // Without usage access, the unlock can still say whether the emulator is running at all.
        if (!ProtectedAccess.paired(context)) return null
        val running = runCatching { ProtectedAccess.withDevice(context) { adb -> RETROARCH_PACKAGES.any { adb.shell("pidof $it").output.isNotBlank() } } }.getOrNull() ?: return null
        return if (running) "Close RetroArch first" else null
    }

    /**
     * Puts one of the server's versions back as the save here and everywhere. The save it replaces is
     * kept first. Returns what went wrong, in a few words, or null when it was done.
     */
    fun restoreServerVersion(status: GameStatus, version: io.github.anakin06labs.pixelrelay.core.ServerVersion): String? {
        if (onCard(status.platform)) {
            val channel = version.channelId ?: return "Not found on RomM"
            val snapshot = version.snapshotId ?: return "Not found on RomM"
            val save = ChannelSave(channel, snapshot, version.saveId, version.md5.orEmpty(), version.device)
            var result: GameStatus? = null
            decideCard(status.key) { runner, file -> runner.takeVersion(status.key, file, save).also { result = it } }
            val done = result ?: return "The memory card could not be opened"
            return if (done.state == GameState.SENT) null else done.detail
        }
        val data = runCatching { client().downloadSave(version.saveId, null) }.getOrNull() ?: return "RomM could not be reached"
        // What arrived must be what the server said it holds, and must hold something, or nothing is touched.
        if (version.md5 == null || io.github.anakin06labs.pixelrelay.core.RommClient.md5(data) != version.md5 || io.github.anakin06labs.pixelrelay.core.Suspicion.hasNoData(data)) {
            activity.add("${status.title}: the version fetched from RomM did not match its record, so nothing was changed")
            return "RomM's copy did not match its record"
        }
        decide(status.source) { runner, root -> runner.restoreData(status.key, data, root) }
        return null
    }

    /** Applies one of the user's decisions and shows the result at once. */
    fun decide(sourceId: String? = null, action: (SyncRunner, File) -> GameStatus?) = synchronized(lock) {
        val source = SaveSources.of(sourceId)
        if (source != null) {
            // A decision about a bundled save is made on its bundle, between a packing and an unpacking.
            val stage = stageOf(source) ?: return@synchronized
            if (stopped(source)) { activity.add("${source.name}: nothing was changed. It keeps its saves differently since its last update, and PixelRelay needs updating first."); return@synchronized }
            state.value = state.value.copy(running = true)
            val name = source.name
            var result = runCatching { packSource(source, stage); action(sourceRunner(source, roms().first), stagingDir(source)) }
                .onFailure { activity.add("$name: that could not be done (${it.message ?: it.javaClass.simpleName}).") }.getOrNull()
            // What was decided is only real once it is in the emulator's own folder. If it could not be put
            // there, that is said, and the save is shown as failed rather than as done.
            runCatching { stage.unpack() }.onFailure { error ->
                activity.add("$name: the save could not be put in its folder (${error.message ?: error.javaClass.simpleName}).")
                result = result?.copy(state = GameState.FAILED, detail = "The save could not be put in ${name}'s folder: ${error.message ?: error.javaClass.simpleName}.")
            }
            publish(state.value.statuses.map { if (result != null && it.key == result.key && it.source == source.id) result.copy(source = source.id, platform = result.platform ?: source.platforms?.firstOrNull()) else it }, state.value.problem)
            return@synchronized
        }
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
        state.value = Snapshot(statuses, false, store.lastRunMillis, problem, localOnly = !store.paired, awaitingFirstSync = store.paired && !store.firstSyncDone, settling = settling)
    }

    /** The user confirms the server now lives at the address that was found. */
    fun followServer() = synchronized(lock) {
        val to = store.movedTo ?: return@synchronized
        store.serverUrl = to
        store.movedTo = null
        activity.add("Server address changed to $to.")
    }

    /** Forgets the server and everything recorded about it, for connecting to a different one. */
    fun disconnect() = synchronized(lock) {
        store.token = null
        store.deviceId = null
        store.serverUrl = null
        store.scopes = emptySet()
        ledger.forgetServer()
        runCatching { stateLedger.forgetServer() }
        stateList.value = emptyList()
        activity.add("Disconnected from the server. Saves stay protected on this device.")
        publish(emptyList(), null)
    }

    /**
     * Signs out of RomM, forgets the emulators and folders that were picked, and leaves the app at the
     * first page of setup. Save files, games and the versions kept on this device are not touched.
     */
    fun startOver() = synchronized(lock) {
        // Versions pinned on RomM for a restore are let go of while this device may still ask.
        if (store.paired) runCatching { client().let { romm -> store.pins.forEach { text -> text.split('|').getOrNull(1)?.toLongOrNull()?.let { romm.pinSnapshot(it, false) } } } }
        store.token = null
        store.deviceId = null
        store.serverUrl = null
        store.scopes = emptySet()
        ledger.forgetServer()
        runCatching { stateLedger.forgetServer() }
        stateList.value = emptyList()
        store.forgetSetup()
        store.setFlag("fromStart", true)
        // What was remembered of the server's lists belongs to the account just signed out of.
        romCache.delete(); cardGameCache.delete()
        activity.add("Started over. Signed out of RomM; saves and their versions stay on this device.")
        publish(emptyList(), null)
    }

    /**
     * Starts over and also erases everything the app has stored: versions kept on this device, links
     * between games and saves, the activity list, pictures, and the unlock for hidden save folders.
     * Save files and games themselves are not touched. The app then restarts as if newly installed.
     */
    fun eraseEverything() {
        synchronized(lock) {
            if (store.paired) runCatching { client().let { romm -> store.pins.forEach { text -> text.split('|').getOrNull(1)?.toLongOrNull()?.let { romm.pinSnapshot(it, false) } } } }
            runCatching { ProtectedAccess.forget(context) }
            context.stopService(android.content.Intent(context, SyncService::class.java))
            runCatching { androidx.work.WorkManager.getInstance(context).cancelAllWork() }
            for (name in listOf("pixelrelay", "protected")) context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
            // Everything under the app's own folder except its code.
            context.dataDir.listFiles().orEmpty().filter { it.name != "lib" }.forEach { it.deleteRecursively() }
            context.externalCacheDir?.deleteRecursively()
            // The one thing written afterwards: setup opens at its first page.
            context.getSharedPreferences("pixelrelay", Context.MODE_PRIVATE).edit().putBoolean("fromStart", true).commit()
        }
        val again = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (again != null) context.startActivity(again)
        Runtime.getRuntime().exit(0)
    }

    companion object {
        const val RETROARCH = "retroarch"
        val CARD_EMULATORS = setOf("armsx2", "aethersx2")

        /** Systems whose games share a memory card file. The one place that says so. */
        val CARD_PLATFORMS = setOf("ps2")

        fun onCard(platform: String?): Boolean = platform in CARD_PLATFORMS
        val RETROARCH_PACKAGES = setOf("com.retroarch", "com.retroarch.aarch64", "com.retroarch.ra32")
        /** Every app a PS2 emulator this app looks after may be installed as. */
        val CARD_PACKAGES: Set<String> get() = Emulators.known.filter { it.id in CARD_EMULATORS }.flatMap { it.packages }.toSet()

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

    /**
     * Whether one of these apps may still be holding a save in memory: on screen, or left in the
     * background within the last ten minutes. False when nothing is known.
     */
    fun mayBeRunning(context: Context, packages: Set<String>): Boolean {
        if (!allowed(context)) return false
        val manager = context.getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        // A week back, so a game left open through a long sleep still counts as the app in front.
        val events = manager.queryEvents(now - 7L * 24 * 60 * 60 * 1000, now)
        val event = UsageEvents.Event()
        var front: String? = null
        var lastSeen = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) front = event.packageName
            if (event.packageName in packages) lastSeen = event.timeStamp
        }
        return front in packages || now - lastSeen < 10 * 60 * 1000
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
