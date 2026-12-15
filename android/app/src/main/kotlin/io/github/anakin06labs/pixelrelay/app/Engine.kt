package io.github.anakin06labs.pixelrelay.app

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.Settings
import io.github.anakin06labs.pixelrelay.core.LineServer
import io.github.anakin06labs.pixelrelay.core.LineSync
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
    /** The emulators whose saves folder was changed, until everything recorded about the old folder is forgotten. */
    var moved: Set<String>
        get() = prefs.getStringSet("moved", emptySet()).orEmpty()
        set(value) { prefs.edit().putStringSet("moved", value).commit() }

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
            if (key.startsWith("chosen:") || key.startsWith("paused:") || key.startsWith("hidden:") ||
                key.startsWith("ui:src:") || key.startsWith("ui:cards:") ||
                key in setOf("saves", "moved", "roms", "romsMore", "romsAsked", "setupDone", "firstSyncDone", "pausedAll", "lastProblem", "serverPins")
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

/** What the app knows after its latest pass, for every screen to show. */
data class Snapshot(
    val statuses: List<GameStatus> = emptyList(),
    val running: Boolean = false,
    val lastRunMillis: Long = 0,
    val problem: String? = null,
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
        Snapshot(StatusCache.read(statusFile), false, store.lastRunMillis, store.lastProblem, awaitingFirstSync = store.paired && !store.firstSyncDone),
    )
    val snapshot: StateFlow<Snapshot> get() = state

    fun client() = transport?.let { RommClient(requireNotNull(store.serverUrl), store.token, it) } ?: RommClient(requireNotNull(store.serverUrl), store.token)

    /** The games on this device and on the server, and anything moving between them. */
    val library: Library by lazy { Library(context, this) }

    /**
     * Whether this emulator is one the user added. There is one way to add one: pointing at its saves
     * folder. Nothing is looked after until then, and one with no folder is not added, whatever else is so.
     */
    fun chosen(emulatorId: String): Boolean = store.chosen(emulatorId) == true && given(emulatorId) != null

    /** True when sending games to the server is allowed for this device. */
    val canUpload: Boolean get() = store.paired && store.scopes.containsAll(RommClient.LIBRARY_SCOPES.take(1))

    private fun remember(pin: io.github.anakin06labs.pixelrelay.core.Pin) { store.pins = store.pins + "${pin.channelId}|${pin.snapshotId}" }

    /** Lets go of the pins restores made on the server, once each is no longer a duplicate there. */
    private fun releasePins() {
        val mine = store.pins.mapNotNull { text -> text.split('|').takeIf { it.size == 2 }?.let { io.github.anakin06labs.pixelrelay.core.Pin(it[0], it[1].toLongOrNull() ?: return@mapNotNull null) } }
        if (mine.isEmpty()) return
        runCatching { client().releasePins(mine) }.onSuccess { kept -> store.pins = kept.map { "${it.channelId}|${it.snapshotId}" }.toSet() }
    }

    private fun server(slot: String): SaveServer = io.github.anakin06labs.pixelrelay.core.RommSaves(client().inSlot(slot), store.deviceId, ::remember)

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

    /** The name of each game's own file on this device, without its ending, by the game's number on the server. */
    private fun namesHere(): Map<Long, String> = library.flow.value.games
        .mapNotNull { game -> val id = game.rom?.id; val file = game.local?.fileName; if (id == null || file == null) null else id to file.substringBeforeLast('.') }.toMap()

    /** The name on the server of the line of saves for one folder below RetroArch's saves folder. */
    private fun slotOfLine(line: String) = io.github.anakin06labs.pixelrelay.core.RommLines.slotOf(line)

    /**
     * RetroArch's saves as they are kept: a save is a game and the folder it sits in, and each folder is a
     * line of its own, here and on the server. Nothing is worked out about which folder RetroArch will
     * use for a game; a save is sent from, and put back into, the folder it is in.
     */
    private fun lineSync(all: List<RemoteRom>): LineSync {
        // A system one of RetroArch's whole-emulator cores plays has no save files of RetroArch's usual kind:
        // those are kept as that emulator keeps them, by the core's own line. Every other game is looked for
        // in every folder, whatever else on this device plays its system.
        val cores = SaveSources.under(RETROARCH).flatMap { it.platforms.orEmpty() }.toSet()
        val roms = all.filterNot { io.github.anakin06labs.pixelrelay.core.Systems.canon(it.platform) in cores }
        if (deviceNames.isEmpty()) deviceNames = runCatching { client().deviceNames() }.getOrDefault(emptyMap())
        val here = gamesHere()
        val names = namesHere()
        val lines: LineServer = io.github.anakin06labs.pixelrelay.core.RommLines(client(), store.deviceId, ::remember)
        // Said once a pass, however many folders there are.
        var unreachable = false
        val log = { line: String -> if (!line.startsWith("The server could not be reached")) activity.add(line) else if (!unreachable) { unreachable = true; activity.add(line) } }
        return LineSync(ledger, lines, log) { line, lineServer ->
            SyncRunner(
                ledger, roms, lineServer,
                mayWrite = { !mayHold(RETROARCH_PACKAGES) },
                log = log,
                deviceName = { id -> if (id == store.deviceId) "this device" else deviceNames[id] },
                wanted = here?.let { known -> { rom: RemoteRom -> rom.id in known } } ?: { true },
                nameHere = { rom: RemoteRom -> names[rom.id] },
                line = line,
            )
        }
    }

    private val savesCopy get() = File(context.filesDir, "mirror/saves")
    private val statesCopy get() = File(context.filesDir, "mirror/states")

    /**
     * RetroArch's saves folder as files this app can open: the folder itself, or, for one inside app
     * storage, the working copy that is brought up to date before each look and put back after it.
     */
    val savesRoot: File? get() = store.savesFolder?.takeIf { chosen(RETROARCH) }?.let { if (locked(it)) savesCopy else File(it) }

    /** RetroArch's own save files, as far down as it sorts them: what the working copy of a locked folder holds. */
    private fun isSaveFile(path: String) = path.count { it == '/' } <= 3 && SaveScanner.SAVE_EXTENSIONS.any { path.endsWith(it, ignoreCase = true) }

    /**
     * Does [work] on a folder of RetroArch's. One that is an ordinary folder is worked on as it is. One
     * inside app storage is reached through the unlock: its working copy is brought up to date first and,
     * when [write] is set, what changed in the copy is put back afterwards.
     * @throws SavesFolderUnavailable when the folder is locked and cannot be reached right now.
     */
    private fun <T> inFolder(folder: String?, copy: File, wanted: (String) -> Boolean, write: Boolean, work: () -> T): T {
        if (folder == null || !locked(folder)) return work()
        val tree = treeAt(folder) ?: throw SavesFolderUnavailable("its folder is locked by Android")
        val mirror = io.github.anakin06labs.pixelrelay.core.MirrorFolder(tree, copy, wanted)
        try { mirror.pull() } catch (error: Exception) { throw SavesFolderUnavailable("its folder cannot be reached right now") }
        try { return work() } finally {
            // What could not be put back now is put back before the next look, see MirrorFolder.
            if (write) runCatching { mirror.push() }.onFailure { activity.add("RetroArch: a save could not be put back in its folder yet (${it.message ?: it.javaClass.simpleName}). It will be tried again.") }
        }
    }

    private fun <T> inSaves(write: Boolean, work: () -> T): T = inFolder(store.savesFolder, savesCopy, ::isSaveFile, write, work)

    /**
     * Whether a newer save file must wait for its emulator: only while that emulator is the app on screen,
     * where a game may be running with its save in memory. The moment it is not, the save is put in place,
     * so a save follows the player to this device without the emulator having to be shut down. If a game
     * left open in the background is then gone back to and saves its old progress over the new save, that
     * is caught as a clash and both are kept. Nothing is known without usage access, and nothing waits.
     * The same for every emulator that keeps save files.
     */
    fun mayHold(packages: Set<String>): Boolean = Foreground.onScreen(context, packages)

    /**
     * Whether a memory card must wait for its emulator. A card is one file a running emulator keeps open,
     * so replacing it under a live emulator would lose whatever that emulator saved next: it waits for as
     * long as the emulator's process is there. That is known exactly once the device is unlocked; until
     * then it is taken from what was last on screen, with ten minutes' allowance.
     */
    private fun cardHeld(packageName: String): Boolean {
        if (ProtectedAccess.paired(context)) runCatching { ProtectedAccess.withDevice(context) { adb -> adb.shell("pidof $packageName").output.isNotBlank() } }.getOrNull()?.let { return it }
        return Foreground.mayBeRunning(context, setOf(packageName))
    }

    /** Whether a save that is waiting on these apps would still have to wait now. */
    fun stillHeld(packages: Set<String>): Boolean =
        if (packages.any { it in CARD_PACKAGES }) packages.any(::cardHeld) else mayHold(packages)

    /** The emulators a newer save is waiting on right now, each as the apps it may be installed as. */
    fun heldBy(): List<Set<String>> = state.value.statuses.filter { it.state == GameState.WAITING_FOR_EMULATOR && it.path != null }.map { status ->
        when {
            onCard(status.platform) -> setOfNotNull(cardEmulatorOf(status.key)?.packageName)
            status.source != null -> SaveSources.of(status.source)?.packages.orEmpty()
            else -> RETROARCH_PACKAGES
        }
    }.filter { it.isNotEmpty() }.distinct()

    /** True for a record of one emulator's saves: RetroArch's by folder, a memory card's by its emulator, any other by its line. */
    private fun recordOf(emulatorId: String, key: String): Boolean = when {
        emulatorId in CARD_EMULATORS -> key.endsWith("@$emulatorId") && ledger.record(key)?.isCard == true
        emulatorId == RETROARCH -> (!key.contains(':') || key.startsWith("rom:")) && ledger.record(key)?.isCard != true ||
            SaveSources.under(RETROARCH).any { key.startsWith(it.id + ":") }
        else -> SaveSources.under(emulatorId).any { key.startsWith(it.id + ":") }
    }

    /**
     * Finishes a folder change under the lock, before any pass or plan looks at the new folder. A different
     * folder may hold other copies of the same games, so for that emulator nothing recorded about the
     * server or about where its saves were is trusted any more, and the first-sync plan is shown again
     * before anything moves. The same for every emulator; no other emulator's records are touched.
     */
    private fun settleFolderChange() {
        val moved = store.moved
        if (moved.isEmpty()) return
        for (id in moved) ledger.forgetServer(places = true) { key -> recordOf(id, key) }
        if (RETROARCH in moved) savesCopy.deleteRecursively()
        if (store.paired) askAgain()
        store.moved = emptySet()
        activity.add("Saves folder changed. Everything in it will be checked again before syncing.")
    }

    // ---- where each emulator's saves are: the folder the user pointed at ----

    /** The saves folder the user pointed at for an emulator. Null until they have. Never looked for. */
    fun given(emulatorId: String): String? = if (emulatorId == RETROARCH) store.savesFolder else store.text("src:$emulatorId")

    /**
     * True when an emulator's saves are in app storage, which Android locks: by the folder the user pointed
     * at when there is one, else by where the emulator keeps its saves when left as it comes.
     */
    fun appStorage(emulatorId: String): Boolean = given(emulatorId)?.let(::locked) ?: keepsInAppStorage(emulatorId)

    /** True for an emulator that keeps its saves in its own app storage when left as it comes. */
    fun keepsInAppStorage(emulatorId: String): Boolean = emulatorId in CARD_EMULATORS || SaveSources.of(emulatorId)?.protected == true

    /** True for a folder inside an app's own storage, which is reached only through the unlock. */
    fun locked(folder: String): Boolean = "/Android/data/" in folder

    /** Whether a folder can be reached right now, wherever it is. */
    fun reachable(folder: String): Boolean = if (locked(folder)) ProtectedAccess.paired(context) else File(folder).isDirectory

    /** Takes an emulator out again. Its folder and its saves are left exactly as they are. */
    fun remove(emulatorId: String, label: String) {
        store.setChosen(emulatorId, false)
        activity.add("$label removed.")
        // Its saves leave every list as soon as no pass is running; a pass that is, leaves them out itself.
        kotlin.concurrent.thread { synchronized(lock) { publish(state.value.statuses, state.value.problem) } }
    }

    /** True for a save of an emulator the user has added. Nothing is shown, counted or decided for any other. */
    private fun lookedAfter(status: GameStatus): Boolean = when {
        onCard(status.platform) -> cardEmulatorOf(status.key) != null
        status.source != null -> SaveSources.emulatorOf(status.source)?.let(::chosen) == true
        else -> chosen(RETROARCH)
    }

    /** Takes the folder the user pointed at for an emulator, exactly as given, and adds the emulator. */
    fun give(emulatorId: String, folder: String, label: String) {
        val before = given(emulatorId)
        // Raised before the folder moves, so no pass can look at the new folder with the old records.
        if (before != null && before != folder) store.moved = store.moved + emulatorId
        if (emulatorId == RETROARCH) store.savesFolder = folder else store.setText("src:$emulatorId", folder)
        if (store.chosen(emulatorId) != true) { store.setChosen(emulatorId, true); activity.add("$label picked.") }
    }

    // ---- games on a shared memory card ----

    /** The installed PS2 emulators whose memory cards are looked after: each one the user pointed at a cards folder for. */
    fun cardEmulators(): List<InstalledEmulator> =
        Emulators.installed(context).filter { it.emulator.id in CARD_EMULATORS && chosen(it.emulator.id) }

    /** The emulator a memory-card save belongs to, which its key says: "rom:12@armsx2" is ARMSX2's. Null for any other key. */
    private fun cardEmulatorOf(key: String): InstalledEmulator? = cardEmulators().firstOrNull { key.endsWith("@" + it.emulator.id) }

    /**
     * The memory cards in the folder the user pointed at for an emulator: every card file directly in it,
     * by name, wherever the folder is. Empty when it holds no card yet; null when it cannot be reached right now.
     */
    private fun cardsOf(emulator: InstalledEmulator): List<CardFile>? {
        val folder = given(emulator.emulator.id) ?: return null
        if (locked(folder)) return ProtectedCard.inFolder(context, emulator.packageName, folder)
        val files = File(folder).takeIf { it.isDirectory }?.listFiles() ?: return null
        return files.filter { it.isFile && it.name.endsWith(".ps2", ignoreCase = true) }.sortedBy { it.path }
            .map { PlainCard(it, File(context.filesDir, "undo/${emulator.packageName}-${it.name}")) { cardHeld(emulator.packageName) } }
    }

    /** The memory cards last seen in this emulator's folder. */
    fun cardPaths(emulatorId: String): List<String> = store.text("cards:$emulatorId").orEmpty().lines().filter { it.isNotBlank() }

    private fun cardGames(): List<CardGame> = try {
        val romm = client()
        romm.platforms().filter { it.folder in CARD_PLATFORMS }.flatMap(romm::cardGames).also { runCatching { CardGameCache.write(cardGameCache, it) } }
    } catch (error: Exception) {
        CardGameCache.read(cardGameCache).orEmpty()
    }

    /**
     * The runner for one emulator's memory cards. A save is a game and the place it sits in, so each
     * emulator's cards are a line of their own: their own records here, their own history on the server.
     */
    private fun cardRunner(games: List<CardGame>, emulatorId: String): CardSyncRunner {
        val romm = client().forCards(emulatorId)
        val server = object : CardServer {
            override fun current(game: CardGame) = romm.channelSave(game)
            override fun push(game: CardGame, card: ByteArray, expected: ChannelSave?) = romm.pushCard(game, card, expected, store.deviceId)
            override fun unit(save: ChannelSave) = romm.downloadSave(save.saveId, null)
            override fun merge(save: ChannelSave, card: ByteArray) = romm.mergeIntoCard(save, card, store.deviceId)
            override fun pin(save: ChannelSave) { romm.pinSnapshot(save.snapshotId); remember(io.github.anakin06labs.pixelrelay.core.Pin(save.channelId, save.snapshotId)) }
        }
        val here = gamesHere()
        return CardSyncRunner(ledger, games, server, quietMillis = if (quick) QUICK_QUIET_MILLIS else 60_000, log = activity::add, wanted = { game -> here == null || game.rom.id in here }, keySuffix = "@$emulatorId")
    }

    /** One pass over every PS2 emulator's memory cards. Returns the games' statuses and a problem to show, if any. */
    private fun syncCard(): Pair<List<GameStatus>, String?> {
        val emulators = cardEmulators()
        if (emulators.isEmpty()) return emptyList<GameStatus>() to null
        val games = cardGames()
        if (games.isEmpty()) return emptyList<GameStatus>() to null
        var problem: String? = null
        val statuses = emulators.flatMap { emulator ->
            val id = emulator.emulator.id
            val before = state.value.statuses.filter { onCard(it.platform) && it.key.endsWith("@$id") }
            val cards = cardsOf(emulator)
                ?: run { problem = problem ?: "${emulator.label} saves are waiting: its folder cannot be reached right now."; return@flatMap before }
            store.setText("cards:$id", cards.joinToString("\n") { it.path })
            // No memory card in the folder yet: the emulator makes one the first time a game is started.
            if (cards.isEmpty()) return@flatMap emptyList()
            try {
                cardRunner(games, id).run(cards, store.pausedAll || store.paused(id))
            } catch (error: SavesFolderUnavailable) {
                problem = problem ?: "${emulator.label}: ${error.message}"
                before
            }
        }
        return statuses to problem
    }

    /** Applies one of the user's decisions about a memory-card game. */
    fun decideCard(key: String, action: (CardSyncRunner, CardFile) -> GameStatus?) = synchronized(lock) {
        // Carried out by the emulator whose save it is, on the card that game's saves are on.
        val emulator = cardEmulatorOf(key) ?: return@synchronized
        val cards = cardsOf(emulator)?.takeIf { it.isNotEmpty() } ?: return@synchronized
        state.value = state.value.copy(running = true)
        val runner = cardRunner(cardGames(), emulator.emulator.id)
        val result = runCatching { action(runner, runner.cardOf(key, cards)) }.getOrNull()
        publish(state.value.statuses.map { if (result != null && it.key == result.key) result else it }, state.value.problem)
    }

    /**
     * One pass in both directions. Safe to call from anywhere, any number of times: passes never overlap.
     * Problems are recorded for the user to see, not thrown.
     */
    fun sync(reason: String = "") = synchronized(lock) {
        // An emulator left the screen moments ago and none is in front now: nothing is writing, so a few seconds of quiet are enough.
        quick = System.currentTimeMillis() - closedAt < 90_000 && !Foreground.isOpen(context, EMULATOR_PACKAGES)
        ledger.quietOverride = if (quick) QUICK_QUIET_MILLIS else null
        Emulators.refresh(context, store)
        val root = savesRoot
        if (root == null && (!store.paired || (cardEmulators().isEmpty() && SaveSources.all.none { chosen(it.emulator) }))) {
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
            if (store.paired) askAgain()
            activity.add("PixelRelay's records were damaged and have been rebuilt. Look over the plan before syncing again.")
        }
        // Nothing syncs without a server: setup does not finish until one is connected.
        if (!store.paired) return@synchronized publish(emptyList(), null)
        if (!store.firstSyncDone) return@synchronized publish(state.value.statuses, state.value.problem)
        state.value = state.value.copy(running = true)
        val paused = store.pausedAll || store.paused(RETROARCH)
        Diag.detail("pass start" + if (paused) " (paused)" else "")
        var problem: String? = null
        var statuses = state.value.statuses
        val bundled = mutableMapOf<String, List<GameStatus>>()
        try {
            val (roms, reached) = roms()
            if (!reached && !paused) problem = "Offline. Will sync later."
            val files = if (root == null) null else lineSync(roms)
            // One emulator's folder being out of reach is said, and every other emulator is still looked after.
            val mine = try {
                inSaves(write = true) { files?.run(root!!, paused) ?: emptyList() }
            } catch (error: SavesFolderUnavailable) {
                problem = "RetroArch is paused because ${error.message}. Is the SD card in?"
                state.value.statuses.filter { it.source == null && !onCard(it.platform) }
            }
            statuses = mine
                .also { keptOnly = files?.keptOnly.orEmpty().toList(); settling = files?.stillWriting == true || it.any { status -> status.state == GameState.WRITING } }
                // Card games are synced by their own pass below, not as files.
                .filterNot { onCard(it.platform) } + state.value.statuses.filter { onCard(it.platform) }
            // Every other emulator the user picked: each game's save files are bundled and synced like any other save.
            for (source in SaveSources.all) {
                runCatching { syncSource(source, roms) }
                    .onFailure {
                        // A folder its emulator has not made yet holds no saves: that is not a failure, and nothing is said.
                        if (it is NoFolderYet) bundled[source.id] = emptyList()
                        else { activity.add("${source.name} saves could not be synced: ${it.message ?: it.javaClass.simpleName}"); Diag.error("sync " + source.id, it) }
                    }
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
            // A card still being written is owed another look soon, like any other save.
            if (cards.any { it.state == GameState.WRITING }) settling = true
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
        askAgain()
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
        val files = if (root == null) emptyList() else inSaves(write = false) { lineSync(list).plan(root) }.filterNot { onCard(it.platform) }
        // The plan is whole or it is not a plan: an emulator that cannot be looked at now fails it, so the
        // first sync is never started on the strength of a part.
        val games = cardGames()
        val cards = cardEmulators().flatMap { emulator ->
            val found = checkNotNull(cardsOf(emulator)) { "${emulator.label}'s folder cannot be reached right now." }
            if (games.isEmpty() || found.isEmpty()) emptyList() else cardRunner(games, emulator.emulator.id).plan(found)
        }
        // Every other emulator the user picked is looked at the same way the real pass will: its saves are gathered
        // and compared, and nothing is sent, fetched or put in place. Without this the plan showed RetroArch and
        // PS2 cards only, and a save of any other emulator arrived on the device without having been shown.
        val bundles = SaveSources.all.flatMap { source ->
            if (!chosen(source.emulator)) return@flatMap emptyList()
            given(source.emulator)?.let { folder -> check(reachable(folder)) { "${source.name}'s folder cannot be reached right now." } }
            // A line kept inside another emulator's folder that is not there yet has nothing to plan.
            val stage = stageOf(source) ?: return@flatMap emptyList()
            try { packSource(source, stage) } catch (none: NoFolderYet) { return@flatMap emptyList() }
            sourceRunner(source, list).plan(stagingDir(source)).map { it.copy(source = source.id, platform = it.platform ?: source.platforms?.firstOrNull()) }
        }
        files + cards + bundles
    }

    /** What the first sync would do, once it has been worked out: the plan, or why it could not be made. Null until then. */
    val firstPlan = MutableStateFlow<Result<List<GameStatus>>?>(null)
    private val planning = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Nothing moves again until the user has seen a fresh plan. The one kept is let go of. */
    fun askAgain() { store.firstSyncDone = false; firstPlan.value = null }

    /**
     * Works the first-sync plan out, once. It is kept until the first sync starts or something changes what
     * it would do, so it is the same plan wherever it is shown and however often the page is opened. When
     * nothing would arrive on this device and nothing differs there is nothing to look over, and the sync
     * starts by itself. [again] works it out afresh, after a failure.
     */
    fun compare(again: Boolean = false) {
        // A folder changed a moment ago owes a plan, whether or not a pass has run since to say so.
        if (store.moved.isNotEmpty()) synchronized(lock) { settleFolderChange() }
        if (!store.paired || store.firstSyncDone) { firstPlan.value = null; return }
        if ((firstPlan.value != null && !again) || !planning.compareAndSet(false, true)) return
        if (again) firstPlan.value = null
        kotlin.concurrent.thread(name = "pixelrelay-plan") {
            try {
                val made = runCatching { plan() }.onFailure { Diag.error("first-sync plan", it) }
                if (made.getOrNull()?.none { it.state == GameState.RECEIVED || it.state == GameState.CONFLICT } == true) startFirstSync()
                else if (!store.firstSyncDone) firstPlan.value = made
            } finally { planning.set(false) }
        }
    }

    /** The user has seen the plan: sync for real from now on. */
    fun startFirstSync() {
        firstPlan.value = null
        store.firstSyncDone = true
        activity.add("First sync started.")
        sync()
    }

    @Volatile private var keptOnly: List<String> = emptyList()
    @Volatile private var settling = false

    /** When an emulator was last seen leaving the screen. Set by the service, which watches for it when it is allowed to. */
    @Volatile var closedAt = 0L
    @Volatile private var quick = false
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
            keptOnly.size == 1 -> Feedback.show(context, "${shortTitle(keptOnly.single())} saved here only. Not on your server")
            keptOnly.size in 2..3 -> Feedback.show(context, "${keptOnly.size} saves kept here only. Not on your server")
        }
    }

    // ---- emulators outside RetroArch: each game's save files, bundled ----

    private fun stagingDir(source: SaveSource) = File(context.filesDir, "staging/${source.id}")

    /** A folder inside an emulator's protected data, as a save tree, once the device has been unlocked. */
    /**
     * A folder as a save tree, wherever it is: inside an app's hidden data it is reached through the unlock,
     * anywhere else it is an ordinary folder.
     */
    fun treeAt(path: String, within: List<String> = listOf(".")): io.github.anakin06labs.pixelrelay.core.SaveTree? =
        if ("/Android/data/" in path) { if (ProtectedAccess.paired(context)) ProtectedTree(context, path, within) else null }
        else File(path).takeIf { it.isDirectory }?.let { io.github.anakin06labs.pixelrelay.core.FileTree(it) }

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
            mayWrite = { !mayHold(source.packages) },
            log = activity::add,
            deviceName = { id -> if (id == store.deviceId) "this device" else deviceNames[id] },
            wanted = { rom -> here == null || rom.id in here },
            // Bundles are this app's own files, one folder, each named after its game.
            emptyLayout = io.github.anakin06labs.pixelrelay.core.SaveLayout.FLAT,
            // Its own records, apart from RetroArch's and from every other emulator's.
            keyPrefix = "${source.id}:",
        )
    }

    /** The name of an emulator's own line of saves on the server. */
    private fun slotOf(source: SaveSource) = "pixelrelay-${source.id}"

    /** The server's number for the game a save's record is about, whichever emulator keeps the save. */
    fun romIdOf(status: GameStatus): Long? = status.key.substringAfter(':').substringBefore('@').toLongOrNull()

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
        packSource(source, stage)
        val statuses = sourceRunner(source, roms).run(stagingDir(source), store.pausedAll || store.paused(source.emulator))
        val unpacked = stage.unpack()
        val name = source.name
        if (unpacked.isNotEmpty()) activity.add("$name: " + (if (unpacked.size == 1) "1 save" else "${unpacked.size} saves") + " put in place.")
        // Every status says which emulator the save is kept by: that is what its page, its decisions and its restores go by.
        return statuses.map { it.copy(source = source.id, platform = it.platform ?: source.platforms?.firstOrNull()) }
    }

    /** The file a save's status stands for, wherever its emulator keeps it. */
    fun fileOf(status: GameStatus): File? = status.path?.let { path ->
        SaveSources.of(status.source)?.let { File(stagingDir(it), path) } ?: savesRoot?.let { File(it, path) }
    }

    // ---- save states ----

    /** How every save state stands, as of the last look. */
    private val stateList = MutableStateFlow<List<io.github.anakin06labs.pixelrelay.core.StateStatus>>(emptyList())
    val states: StateFlow<List<io.github.anakin06labs.pixelrelay.core.StateStatus>> get() = stateList

    private val stateLedger by lazy { io.github.anakin06labs.pixelrelay.core.StateLedger(File(context.filesDir, "states.json")) }
    private val stateWorker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val statesBusy = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Where RetroArch keeps its save states: where its own settings say, else where they are found. */
    fun statesRoot(): File? = store.text("src:states")?.takeIf { chosen(RETROARCH) }?.let { if (locked(it)) statesCopy else File(it).takeIf(File::isDirectory) }

    /** Points the app at RetroArch's save states folder, exactly as given. */
    fun giveStates(folder: String) {
        if (folder != store.text("src:states")) statesCopy.deleteRecursively()
        store.setText("src:states", folder)
        syncStatesSoon()
    }

    /** True when the user has save states switched on. They are on unless switched off. */
    var statesOn: Boolean
        get() = !store.flag("statesOff")
        set(value) { store.setFlag("statesOff", !value); if (value) syncStatesSoon() }

    fun syncStatesSoon() {
        if (!statesBusy.compareAndSet(false, true)) return
        stateWorker.execute { try { syncStates() } finally { statesBusy.set(false) } }
    }

    /**
     * One pass over RetroArch's save states. With no server, or sync paused or switched off, the
     * states on this device are only listed: nothing moves.
     */
    private fun syncStates() {
        val root = statesRoot() ?: run { stateList.value = emptyList(); return }
        if (!hasAllFilesAccess()) return
        fun listed() = io.github.anakin06labs.pixelrelay.core.StateScanner.scan(root).map {
            io.github.anakin06labs.pixelrelay.core.StateStatus(null, it.gameStem, null, it.slot, it.relativePath, io.github.anakin06labs.pixelrelay.core.StateOutcome.LOCAL_ONLY, "On this device.", it.file.length(), it.file.lastModified(), false)
        }
        val moving = store.paired && store.firstSyncDone && statesOn && !store.pausedAll && !store.paused(RETROARCH)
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
                mayWrite = { !mayHold(RETROARCH_PACKAGES) },
                wanted = { rom -> here == null || rom.id in here },
                // Each state that moved is counted below; only what went wrong is said in full, so it can be found.
                log = { line -> if (STATE_TROUBLE.containsMatchIn(line)) activity.add(line) },
            ).let { runner -> inFolder(store.text("src:states"), statesCopy, { path -> io.github.anakin06labs.pixelrelay.core.StateScanner.parse(path.substringAfterLast('/')) != null }, write = true) { runner.run(root) } }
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
                val id = cardEmulatorOf(status.key)?.emulator?.id ?: return@runCatching emptyList()
                val game = cardGames().firstOrNull { io.github.anakin06labs.pixelrelay.core.BackupRunner.keyFor(it.rom) + "@$id" == status.key } ?: return@runCatching emptyList()
                romm.forCards(id).cardVersions(game, ownDeviceId = store.deviceId)
            } else {
                val id = romIdOf(status) ?: return@runCatching emptyList()
                if (deviceNames.isEmpty()) deviceNames = romm.deviceNames()
                // A RetroArch save's versions are those of its own folder's line.
                (SaveSources.of(status.source)?.let { romm.inSlot(slotOf(it)) } ?: romm.inSlot(slotOfLine(LineSync.lineOf(status.key)))).saveVersions(id, deviceNames, store.deviceId)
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
            val channel = version.channelId ?: return "Not found on your server"
            val snapshot = version.snapshotId ?: return "Not found on your server"
            val save = ChannelSave(channel, snapshot, version.saveId, version.md5.orEmpty(), version.device)
            var result: GameStatus? = null
            decideCard(status.key) { runner, file -> runner.takeVersion(status.key, file, save).also { result = it } }
            val done = result ?: return "The memory card could not be opened"
            return if (done.state == GameState.SENT) null else done.detail
        }
        val data = runCatching { client().downloadSave(version.saveId, null) }.getOrNull() ?: return "Your server could not be reached"
        // What arrived must be what the server said it holds, and must hold something, or nothing is touched.
        if (version.md5 == null || io.github.anakin06labs.pixelrelay.core.RommClient.md5(data) != version.md5 || io.github.anakin06labs.pixelrelay.core.Suspicion.hasNoData(data)) {
            activity.add("${status.title}: the version fetched from your server did not match its record, so nothing was changed")
            return "The server's copy did not match its record"
        }
        decide(status.source, status.key) { runner, root -> runner.restoreData(status.key, data, root) }
        return null
    }

    /** Applies one of the user's decisions and shows the result at once. */
    fun decide(sourceId: String? = null, key: String, action: (SyncRunner, File) -> GameStatus?) = synchronized(lock) {
        val source = SaveSources.of(sourceId)
        if (source != null) {
            // A decision about a bundled save is made on its bundle, between a packing and an unpacking.
            val stage = stageOf(source) ?: return@synchronized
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
        // Carried out by the line the save is in: its own folder, its own history on the server.
        val result = runCatching { inSaves(write = true) { action(lineSync(roms().first).runnerFor(key), root) } }.getOrNull()
        val statuses = state.value.statuses.map { if (result != null && it.key == result.key) result else it }
        publish(statuses, state.value.problem)
    }

    private fun publish(all: List<GameStatus>, problem: String?) {
        store.lastRunMillis = System.currentTimeMillis()
        store.lastProblem = problem
        // One funnel: a save of an emulator that is not added is never shown, whoever handed it in.
        val statuses = all.filter(::lookedAfter)
        runCatching { StatusCache.write(statusFile, statuses) }
        state.value = Snapshot(statuses, false, store.lastRunMillis, problem, awaitingFirstSync = store.paired && !store.firstSyncDone, settling = settling)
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
        activity.add("Started over. Signed out of your server; saves and their versions stay on this device.")
        publish(emptyList(), null)
    }

    /**
     * Starts over and also erases everything the app has stored: versions kept on this device, links
     * between games and saves, the activity list, pictures, and the unlock for hidden save folders.
     * Save files and games themselves are not touched. The app then restarts as if newly installed.
     *
     * @param keepServer stay signed in and unlocked: the server's address, this device's sign-in to it and
     * the unlock for hidden save folders are carried over, so setup can be gone through again without
     * approving the device or pairing with Wireless debugging a second time.
     */
    fun eraseEverything(keepServer: Boolean = false) {
        synchronized(lock) {
            val server = store.serverUrl
            val token = store.token
            val device = store.deviceId
            val scopes = store.scopes.toSet()
            if (store.paired) runCatching { client().let { romm -> store.pins.forEach { text -> text.split('|').getOrNull(1)?.toLongOrNull()?.let { romm.pinSnapshot(it, false) } } } }
            if (!keepServer) runCatching { ProtectedAccess.forget(context) }
            context.stopService(android.content.Intent(context, SyncService::class.java))
            runCatching { androidx.work.WorkManager.getInstance(context).cancelAllWork() }
            for (name in listOf("pixelrelay", "protected")) if (!(keepServer && name == "protected")) context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
            // Everything under the app's own folder except its code; and, when the unlock is kept, its key
            // and its own few settings.
            val unlock = context.noBackupFilesDir
            context.dataDir.listFiles().orEmpty().filter { it.name != "lib" }.forEach { top ->
                when {
                    keepServer && top == unlock -> top.listFiles().orEmpty().filter { it.name != "bridge-key.pem" }.forEach { it.deleteRecursively() }
                    keepServer && top.name == "shared_prefs" -> top.listFiles().orEmpty().filter { it.name != "protected.xml" }.forEach { it.delete() }
                    else -> top.deleteRecursively()
                }
            }
            context.externalCacheDir?.deleteRecursively()
            // The one thing written afterwards: setup opens at its first page.
            val edit = context.getSharedPreferences("pixelrelay", Context.MODE_PRIVATE).edit().putBoolean("fromStart", true)
            if (keepServer && server != null && token != null) {
                edit.putString("server", server).putString("token", token).putStringSet("scopes", scopes)
                if (device != null) edit.putString("device", device)
            }
            edit.commit()
        }
        val again = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (again != null) context.startActivity(again)
        Runtime.getRuntime().exit(0)
    }

    companion object {
        private val STATE_TROUBLE = Regex(" state [^:]+: ")
        const val RETROARCH = "retroarch"

        val CARD_EMULATORS = setOf("armsx2", "nethersx2")

        /** Systems whose games share a memory card file. The one place that says so. */
        val CARD_PLATFORMS = setOf("ps2")

        fun onCard(platform: String?): Boolean = platform in CARD_PLATFORMS
        val RETROARCH_PACKAGES = setOf("com.retroarch", "com.retroarch.aarch64", "com.retroarch.ra32")
        /** Every app a PS2 emulator this app looks after may be installed as. */
        val CARD_PACKAGES: Set<String> get() = Emulators.known.filter { it.id in CARD_EMULATORS }.flatMap { it.packages }.toSet()

        /** Every emulator this app looks after, as the apps they may be installed as. */
        val EMULATOR_PACKAGES: Set<String> get() = RETROARCH_PACKAGES + CARD_PACKAGES + SaveSources.all.flatMap { it.packages }
        /** The quiet a save needs once its emulator has left the screen. */
        const val QUICK_QUIET_MILLIS = 4_000L

        @Volatile private var instance: Engine? = null

        /** For tests: how the server is reached, in place of the network. Null in the app itself. */
        @Volatile var transport: io.github.anakin06labs.pixelrelay.core.HttpTransport? = null

        /** For tests: an engine of its own, apart from the one the app keeps. */
        fun forTest(context: Context): Engine = Engine(context.applicationContext)

        fun get(context: Context): Engine = instance ?: synchronized(this) {
            instance ?: Engine(context.applicationContext).also { instance = it }
        }

        /** For tests: whether file access counts as allowed, in place of asking Android. Null in the app itself. */
        @Volatile var filesAllowed: Boolean? = null

        fun hasAllFilesAccess(): Boolean =
            filesAllowed ?: (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager())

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
    /**
     * The app brought to the front since [since], or null when nothing came to the front in that time.
     * A short look, cheap enough to repeat every few seconds.
     */
    fun frontSince(context: Context, since: Long): String? {
        if (!allowed(context)) return null
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(since, System.currentTimeMillis())
        val event = UsageEvents.Event()
        var front: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) front = event.packageName
        }
        return front
    }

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

    /**
     * Whether one of these apps is the app on screen: the last one brought to the front, however long ago
     * that was, so a game left open through a long sleep still counts. False when nothing is known.
     */
    fun onScreen(context: Context, packages: Set<String>): Boolean {
        if (!allowed(context)) return false
        val now = System.currentTimeMillis()
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(now - 7L * 24 * 60 * 60 * 1000, now)
        val event = UsageEvents.Event()
        var front: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) front = event.packageName
        }
        return front in packages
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
