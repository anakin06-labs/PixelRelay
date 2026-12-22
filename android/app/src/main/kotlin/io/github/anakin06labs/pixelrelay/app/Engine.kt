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
import kotlinx.coroutines.flow.update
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

    /** The last time saves moved, for the notification: what, which way, from where, and when. Null until one has. */
    var lastMoved: Moved?
        get() = prefs.getString("lastMoved", null)?.split('\t')?.takeIf { it.size == 4 }?.let { Moved(it[0], it[1].toIntOrNull() ?: 1, it[2] == "in", it[3].toLongOrNull() ?: 0) }
        set(value) = prefs.edit().putString("lastMoved", value?.let { listOf(it.title.replace('\t', ' '), it.count, if (it.arrived) "in" else "out", it.atMillis).joinToString("\t") }).apply()

    /**
     * False from the moment a server is connected until the user has seen what the first sync will
     * do and started it. Nothing is sent or fetched before that.
     */
    var firstSyncDone: Boolean
        get() = prefs.getBoolean("firstSyncDone", false)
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

    /** Every text whose name starts with [prefix], by the rest of its name. */
    fun textsStarting(prefix: String): Map<String, String> =
        prefs.all.filterKeys { it.startsWith("ui:$prefix") }.mapKeys { it.key.removePrefix("ui:$prefix") }.mapValues { it.value.toString() }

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

    /** Clears every flag whose name starts with [prefix]. */
    fun clearFlags(prefix: String) { val edit = prefs.edit(); prefs.all.keys.filter { it.startsWith(prefix) }.forEach { edit.remove(it) }; edit.apply() }

    fun setFlag(name: String, value: Boolean) = prefs.edit().putBoolean(name, value).apply()

    /** Whether the user picked this emulator to be looked after. Null when they have not said. */
    fun chosen(emulatorId: String): Boolean? = if (prefs.contains("chosen:$emulatorId")) prefs.getBoolean("chosen:$emulatorId", false) else null

    fun setChosen(emulatorId: String, chosen: Boolean) = prefs.edit().putBoolean("chosen:$emulatorId", chosen).apply()

    /** Neither looked after nor turned off: the app looks for its saves again (R10). */
    fun undecide(emulatorId: String) = prefs.edit().remove("chosen:$emulatorId").apply()

    /** Every emulator the user has picked. */
    fun chosenIds(): List<String> = prefs.all.filter { it.key.startsWith("chosen:") && it.value == true }.map { it.key.removePrefix("chosen:") }

    val paired: Boolean get() = serverUrl != null && token != null

    /**
     * Forgets everything setup decided: the emulators picked, the folders, every pause and hidden hint.
     * What the app has recorded about saves is kept.
     */
    fun forgetSetup() {
        val edit = prefs.edit()
        for (key in prefs.all.keys) {
            if (key.startsWith("chosen:") || key.startsWith("paused:") || key.startsWith("hidden:") ||
                key.startsWith("ui:src:") || key.startsWith("ui:cards:") || key.startsWith("ui:ra:") || key.startsWith("ui:use:") ||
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
/** The last time saves moved: one game's name (the first, when there were several), how many, whether they arrived, from which device, and when. */
data class Moved(val title: String, val count: Int, val arrived: Boolean, val atMillis: Long) {
    /** How the notification says it. Formal, and short enough for one line. */
    fun line(): String = when {
        count > 1 -> "$count saves synced"
        arrived -> "$title downloaded"
        else -> "$title uploaded"
    }
}

data class Snapshot(
    val statuses: List<GameStatus> = emptyList(),
    /** A look is under way. Not shown: most looks find nothing to do. */
    val running: Boolean = false,
    val lastRunMillis: Long = 0,
    val problem: String? = null,
    /** True when a server is connected but the first sync is waiting for the user to look at its plan. */
    val awaitingFirstSync: Boolean = false,
    /** True when a save was written too recently to be read: the pass looked, but is not finished with it. */
    val settling: Boolean = false,
    /** This look moves a save, or the user asked for it: what is shown as syncing (R103). */
    val syncing: Boolean = false,
) {
    val needUser: List<GameStatus> get() = statuses.filter { it.needsUser }
    fun count(vararg states: GameState): Int = statuses.count { it.state in states }
}

/** Why a folder of RetroArch's is another one than before, as far as can be told. */
enum class MovedWhy {
    /** The folder given here was never the one RetroArch used. */
    CHOSEN,
    /** RetroArch's own settings name another folder than they did. */
    CHANGED,
    /** The same, and RetroArch has been installed anew since. */
    REINSTALLED,
}

/** A folder of RetroArch's the app moved to by itself, until the user has seen it said. */
data class MovedFolder(val states: Boolean, val why: MovedWhy, val from: String, val to: String)

/** What is known of an emulator's use (R18). Times are zero for never. [flagged] once that has happened often enough to say. [known] is false when Android does not let the app see what is opened. */
data class Use(val openedAt: Long, val savedAt: Long, val noNewSave: Boolean, val flagged: Boolean, val known: Boolean)

/** Everything a sync pass needs, built from the stored settings. One per process. */
class Engine private constructor(private val context: Context) {
    init { Storage.init(context); Emulators.load(context) }

    val store = Store(context)
    // The theme is read here, not by a screen: the mascot at the screen's edge is drawn with no screen open.
    init { Px.load(store); Diag.init(context, store) }
    val ledger: BackupLedger by lazy { BackupLedger(File(context.filesDir, "ledger"), maxVersions = { versionsKept }) }

    /** How many versions of each save are kept on this device. The user may keep more than the usual five, never fewer. */
    var versionsKept: Int
        get() = (store.text("versions")?.toIntOrNull() ?: 0).coerceAtLeast(io.github.anakin06labs.pixelrelay.core.FEWEST_VERSIONS)
        set(value) = store.setText("versions", value.toString())
    val activity = ActivityLog(File(context.filesDir, "activity.log"))

    private val romCache = File(context.filesDir, "roms.json")
    private val cardGameCache = File(context.filesDir, "cardgames.json")
    private val statusFile = File(context.filesDir, "status.json")
    private val lock = Any()

    private val state = MutableStateFlow(
        Snapshot(known(StatusCache.read(statusFile)), false, store.lastRunMillis, store.lastProblem, awaitingFirstSync = store.paired && !store.firstSyncDone),
    )
    val snapshot: StateFlow<Snapshot> get() = state

    fun client() = (transport?.let { RommClient(requireNotNull(store.serverUrl), store.token, it) } ?: RommClient(requireNotNull(store.serverUrl), store.token))
        .also { it.onMove = { state.update { now -> if (now.running) now.copy(syncing = true) else now } } }

    /** The user pressed Sync: the look that follows is shown as one, whatever it finds (R103). */
    @Volatile var pressed = false

    /** The games on this device and on the server, and anything moving between them. */
    val library: Library by lazy { Library(context, this) }

    /**
     * Whether this emulator is one the user added. There is one way to add one: pointing at its saves
     * folder. Nothing is looked after until then, and one with no folder is not added, whatever else is so.
     */
    fun chosen(emulatorId: String): Boolean = store.chosen(emulatorId) == true && given(emulatorId) != null && Emulators.synced(emulatorId)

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

    /** The server's game list as it was the last time it could be reached. Null when it never was. */
    fun rememberedRoms(): List<RemoteRom>? = RomCache.read(romCache)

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

    @Volatile private var gamesListed: Map<Long, RemoteRom> = emptyMap()
    private var besideFor: Pair<String?, io.github.anakin06labs.pixelrelay.core.Beside>? = null

    /** What is kept beside RetroArch's saves, for the server this device is connected to now. It remembers what it saw of that server. */
    private fun beside(roms: List<RemoteRom>): io.github.anakin06labs.pixelrelay.core.Beside {
        gamesListed = roms.associateBy { it.id }
        besideFor?.takeIf { it.first == store.serverUrl }?.let { return it.second }
        val line = object : SaveServer {
            override fun currentSaves() = server(io.github.anakin06labs.pixelrelay.core.Beside.SLOT).currentSaves()
            override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean) = server(io.github.anakin06labs.pixelrelay.core.Beside.SLOT).upload(rom, fileName, data, core, overwrite)
            override fun download(save: io.github.anakin06labs.pixelrelay.core.RemoteSave) = server(io.github.anakin06labs.pixelrelay.core.Beside.SLOT).download(save)
            override fun deleteAll(romId: Long) = server(io.github.anakin06labs.pixelrelay.core.Beside.SLOT).deleteAll(romId)
        }
        return io.github.anakin06labs.pixelrelay.core.Beside(line, { gamesListed[it] }, mayWrite = { !mayHold(RETROARCH_PACKAGES) }, log = ::note).also { besideFor = store.serverUrl to it }
    }

    private fun retroArchSaves(romm: RommClient) = io.github.anakin06labs.pixelrelay.core.RetroArchSaves(romm, store.deviceId, ::remember)

    /**
     * RetroArch's saves: one for each game, whichever core plays it. Which folder a game's save is in, and
     * goes in, is what RetroArch's own list of played games says, see [RetroArchPlaces].
     */
    private fun retroArch(all: List<RemoteRom>, root: File): SyncRunner {
        // A system one of RetroArch's whole-emulator cores plays has no save files of RetroArch's usual kind:
        // those are kept as that emulator keeps them, by the core's own line. Every other game is looked for
        // in every folder, whatever else on this device plays its system.
        val cores = SaveSources.under(RETROARCH).flatMap { it.platforms.orEmpty() }.toSet()
        val roms = all.filterNot { io.github.anakin06labs.pixelrelay.core.Systems.canon(it.platform) in cores }
        val here = gamesHere()
        val names = namesHere()
        return SyncRunner(
            ledger, roms, watched(retroArchSaves(client()), all),
            mayWrite = { !mayHold(RETROARCH_PACKAGES) },
            log = ::note,
            wanted = here?.let { known -> { rom: RemoteRom -> rom.id in known } } ?: { true },
            nameHere = { rom: RemoteRom -> names[rom.id] },
            playsFrom = io.github.anakin06labs.pixelrelay.core.RetroArchPlaces(root, RetroArchRecord.played(context), RetroArchRecord.sorting(context, closedAt), roms),
        )
    }

    /** True while the server is known to be away: that is said once, by the pass as a whole (R44). */
    @Volatile private var away = false
    private val unreached = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /** Notes what one emulator's part of a look says. That the server could not be asked is the same news from each of them. */
    private fun note(line: String) {
        if (!line.startsWith("The server could not be reached")) return activity.add(line)
        if (!away && unreached.add(line)) activity.add(line)
    }

    private val savesCopy get() = File(context.filesDir, "mirror/saves")

    /**
     * RetroArch's saves folder as files this app can open: the folder itself, or, for one inside app
     * storage, the working copy that is brought up to date before each look and put back after it.
     */
    val savesRoot: File? get() = store.savesFolder?.takeIf { chosen(RETROARCH) }?.let { if (locked(it)) savesCopy else File(it) }

    /** RetroArch's own save files, as far down as it sorts them: what the working copy of a locked folder holds. */
    private fun isSaveFile(path: String) = path.count { it == '/' } <= 3 && (SaveScanner.SAVE_EXTENSIONS + io.github.anakin06labs.pixelrelay.core.Beside.ENDINGS).any { path.endsWith(it, ignoreCase = true) }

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
        emulatorId in CARD_EMULATORS -> key.endsWith("@$emulatorId") && ledger.look(key)?.isCard == true
        emulatorId == RETROARCH -> (!key.contains(':') || key.startsWith("rom:")) && ledger.look(key)?.isCard != true ||
            SaveSources.under(RETROARCH).any { key.startsWith(it.id + ":") }
        else -> SaveSources.under(emulatorId).any { key.startsWith(it.id + ":") }
    }

    /**
     * Finishes a folder change under the lock, before any pass or plan looks at the new folder. A different
     * folder may hold other copies of the same games, so for that emulator nothing recorded about the
     * server or about where its saves were is trusted any more, and the first-sync plan is shown again
     * before anything moves. The same for every emulator; no other emulator's records are touched.
     *
     * @param ask false when the app followed RetroArch by itself (R17): sync then goes on without a plan. A
     * save that differs is still asked about, as with nothing recorded neither side is taken for the newer.
     */
    private fun settleFolderChange(ask: Boolean = true) {
        val moved = store.moved
        if (moved.isEmpty()) return
        for (id in moved) ledger.forgetServer(places = true) { key -> recordOf(id, key) }
        if (RETROARCH in moved) savesCopy.deleteRecursively()
        // What was said of the saves in the old folder is not true of the new one.
        val left = moved.map { id -> { status: GameStatus -> library.saveOwner(Entry(status.platform.orEmpty(), status.title, null, status)) == id } }
        state.value = state.value.copy(statuses = state.value.statuses.filterNot { status -> left.any { it(status) } })
        store.moved = emptySet()
        // No plan (R15, R34): with nothing recorded, a save that differs from the server's is a clash, and nothing is overwritten.
        if (ask && !saidMoves.containsAll(moved)) activity.add("A saves folder changed. Its saves are compared with your server again, and one that differs is asked about.")
        saidMoves.removeAll(moved)
    }

    // ---- RetroArch's folders, as its own settings name them (R17) ----

    /** Why RetroArch cannot be synced although a folder was given: the folder it saves to now cannot be used. Null when it can be. */
    @Volatile var retroArchHeld: String? = null
        private set
    /** The folder RetroArch's settings name that is not there. Null when there is none. */
    @Volatile var retroArchWants: String? = null
        private set
    @Volatile private var statesHeld = false

    /** True when the folder is taken from RetroArch's own settings, so there is nothing to choose here. */
    fun followed(states: Boolean): Boolean = !store.text(if (states) "ra:states" else "ra:saves").isNullOrEmpty()

    /** The folder RetroArch's settings name, when it is there to be used. For showing it when RetroArch is being added. */
    fun retroArchFolder(states: Boolean): String? =
        RetroArchRecord.folders(context, closedAt)?.let { if (states) it.states else it.saves }?.let(::tidyPath)?.takeIf(::there)

    /** The folders the app moved to by itself and has not been seen to say. */
    fun movedFolders(): List<MovedFolder> = listOf(false, true).mapNotNull { states ->
        store.text(movedKey(states))?.split('\t')?.takeIf { it.size == 3 }?.let { (why, from, to) -> MovedWhy.entries.firstOrNull { it.name == why }?.let { MovedFolder(states, it, from, to) } }
    }

    fun movedFoldersSeen() { for (states in listOf(false, true)) store.setText(movedKey(states), "") }

    private fun movedKey(states: Boolean) = if (states) "ra:moved:states" else "ra:moved:saves"

    /** One spelling for one folder: "/sdcard/x" is "/storage/emulated/0/x". */
    private fun tidyPath(path: String): String? = File(path).takeIf { it.isAbsolute }?.let { runCatching { it.canonicalPath }.getOrDefault(it.path) }

    private fun sameFolder(a: String, b: String) = a == b || tidyPath(a)?.equals(tidyPath(b), ignoreCase = true) == true

    private fun there(folder: String): Boolean = if (!locked(folder)) File(folder).isDirectory else
        ProtectedAccess.paired(context) && runCatching { ProtectedAccess.withDevice(context) { adb -> adb.shell("[ -d ${ProtectedAccess.quoted(folder)} ] && echo yes").output.trim() == "yes" } }.getOrNull() == true

    /**
     * Looks at which folders RetroArch saves to, by its own settings, and moves to them when they are others
     * than the app has. Called under the lock, before the folder is used. Nothing is tried in place of a
     * folder that is not there: RetroArch waits, and the app keeps the one it had.
     */
    private fun followRetroArch() {
        var held: String? = null; var wants: String? = null; var states = false
        if (chosen(RETROARCH)) {
            val said = RetroArchRecord.folders(context, closedAt)
            val installed = RetroArchRecord.installedAt(context)
            if (said == null) {
                // Never readable on this device: the folder the user gave is all there is to go by.
                if (installed != null && (followed(false) || followed(true))) held = "RetroArch cannot sync: its settings cannot be read"
            } else {
                val known = store.text("ra:installed")?.toLongOrNull()
                val anew = known != null && installed != null && installed > known
                val saves = said.saves?.let(::tidyPath)
                if (!follow(false, saves, store.savesFolder, anew)) { held = "RetroArch cannot sync: its saves folder cannot be reached"; wants = saves }
                states = !follow(true, said.states?.let(::tidyPath), store.text("src:states"), anew)
                if (installed != null && installed != known) store.setText("ra:installed", installed.toString())
            }
        }
        retroArchWants = wants; statesHeld = states || held != null; retroArchHeld = held
    }

    /** Moves to one folder RetroArch names. False when it names another than the app has and that one is not there. */
    private fun follow(states: Boolean, said: String?, now: String?, anew: Boolean): Boolean {
        val key = if (states) "ra:states" else "ra:saves"
        // Save states are looked after only once the user added them.
        if (now == null) return true
        val before = store.text(key).orEmpty()
        if (said == null) { if (before.isNotEmpty()) store.setText(key, ""); return true }
        if (!sameFolder(now, said)) {
            if (!there(said)) return false
            val why = when { before.isEmpty() || sameFolder(before, said) -> MovedWhy.CHOSEN; anew -> MovedWhy.REINSTALLED; else -> MovedWhy.CHANGED }
            if (states) giveStates(said) else {
                // Raised before the folder moves, as in [give]. A plan made for the old folder is let go of.
                store.moved = store.moved + RETROARCH
                store.savesFolder = said
                if (!store.firstSyncDone) firstPlan.value = null
                settleFolderChange(ask = false)
            }
            store.setText(movedKey(states), listOf(why.name, now, said).joinToString("\t"))
            activity.add("RetroArch: " + (if (states) "save states" else "saves") + " folder is now $said, as its settings say (before: $now).")
        }
        if (before != said) store.setText(key, said)
        return true
    }

    // ---- whether a save was seen from the last time an emulator was opened (R18) ----

    private fun use(what: String, id: String): Long = store.text("use:$what:$id")?.toLongOrNull() ?: 0
    private fun setUse(what: String, id: String, value: Long) { if (use(what, id) != value) store.setText("use:$what:$id", value.toString()) }

    /** How many openings in a row without a new save are flagged. Changed only under Developer tools. */
    var flagAfter: Int
        get() = store.text("use:after")?.toIntOrNull() ?: io.github.anakin06labs.pixelrelay.core.LastSave.ENOUGH
        set(value) = store.setText("use:after", value.coerceIn(1, 20).toString())

    /** The hours from one counted opening to the next. What was counted by other hours is counted again, as far back as Android remembers. */
    var flagHours: Int
        get() = store.text("use:hours")?.toIntOrNull() ?: (io.github.anakin06labs.pixelrelay.core.LastSave.APART_MILLIS / 3_600_000L).toInt()
        set(value) {
            store.setText("use:hours", value.coerceIn(0, 72).toString())
            for (id in SaveSources.all.map { it.emulator } + CARD_EMULATORS + RETROARCH) { setUse("count", id, 0); setUse("counted", id, 0) }
        }

    /** How an emulator's last use stands, as of the last look. */
    private fun streakOf(id: String) = io.github.anakin06labs.pixelrelay.core.Streak(use("count", id).toInt(), use("counted", id))

    fun useOf(id: String): Use = Use(use("opened", id), use("saved", id), use("missing", id) == 1L, use("missing", id) == 1L && streakOf(id).flagged(flagAfter), store.text("use:known") != "0")

    /** The emulators flagged and not looked at since: said once, until a save has come and it happens again. */
    fun unsaidUses(): List<String> = (SaveSources.all.map { it.emulator } + CARD_EMULATORS + RETROARCH).distinct()
        .filter { chosen(it) && useOf(it).flagged && use("seen", it) == 0L }

    /** Its page was looked at, where the two facts are shown. */
    fun useSeen(id: String) = setUse("seen", id, 1)

    /** When the newest save in an emulator's folder was changed. Zero when there is none; null when the folder cannot be read now. */
    private fun newestSave(id: String): Long? = runCatching {
        when (id) {
            RETROARCH -> given(id)?.takeIf { !locked(it) }?.let(::File)?.takeIf { it.isDirectory }?.let { root -> SaveScanner.scan(root).saves.maxOfOrNull { it.file.lastModified() } ?: 0 }
            in CARD_EMULATORS -> cardEmulators().firstOrNull { it.emulator.id == id }?.let(::cardsOf)?.let { cards -> cards.mapNotNull { it.stat()?.second }.maxOrNull() ?: 0 }
            else -> SaveSources.under(id).mapNotNull { source -> source.tree(this)?.files()?.filterKeys { source.keyOf(it) != null }?.values?.maxOrNull() ?: 0 }.maxOrNull()
        }
    }.getOrNull()

    /** Compares, for each added emulator, when it was last opened with its newest save. Nothing else is done about it. */
    private fun lookAtUse() {
        val seen = Foreground.openings(context)
        store.text("use:known").let { before -> val now = if (seen == null) "0" else "1"; if (before != now) store.setText("use:known", now) }
        for (id in (SaveSources.all.map { it.emulator } + CARD_EMULATORS + RETROARCH).distinct()) {
            if (!chosen(id)) continue
            if (id == RETROARCH && followed(states = false)) { setUse("missing", id, 0); continue }
            val apps = if (id == RETROARCH) RETROARCH_PACKAGES else Emulators.known.firstOrNull { it.id == id }?.packages.orEmpty().toSet()
            val times = seen?.at?.filterKeys { it in apps }?.values?.flatten().orEmpty()
            val opened = maxOf(use("opened", id), times.maxOrNull() ?: 0)
            setUse("opened", id, opened)
            // The folder is read only when there is something to find out: it can mean going through the unlock.
            if (seen == null || use("saved", id) == 0L || use("saved", id) < opened) setUse("saved", id, newestSave(id) ?: continue)
            setUse("missing", id, if (seen != null && io.github.anakin06labs.pixelrelay.core.LastSave.missing(opened, use("saved", id), use("given", id), seen.front in apps)) 1 else 0)
            if (seen == null) continue
            val streak = io.github.anakin06labs.pixelrelay.core.LastSave.streak(streakOf(id), times, use("saved", id), use("given", id), seen.front in apps, flagHours * 3_600_000L)
            setUse("count", id, streak.count.toLong()); setUse("counted", id, streak.lastAt)
            if (!streak.flagged(flagAfter)) setUse("seen", id, 0)
        }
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

    /** Turns an emulator off (R14): the app stops looking after it. Its folder and its saves are left exactly as they are. */
    fun remove(emulatorId: String, label: String) {
        store.setChosen(emulatorId, false); store.setFlag("skip:$emulatorId", true)
        if (emulatorId == RETROARCH) { store.setText("ra:saves", ""); store.setText("ra:states", ""); movedFoldersSeen() }
        setUse("missing", emulatorId, 0)
        activity.add("$label is off.")
        // Its saves leave every list as soon as no pass is running; a pass that is, leaves them out itself.
        kotlin.concurrent.thread { synchronized(lock) { publish(state.value.statuses, state.value.problem) } }
    }

    /** True for a save of an emulator the user has added. Nothing is shown, counted or decided for any other. */
    private fun lookedAfter(status: GameStatus): Boolean = when {
        onCard(status.platform) -> cardEmulatorOf(status.key) != null
        status.source != null -> SaveSources.emulatorOf(status.source)?.let(::chosen) == true
        else -> chosen(RETROARCH)
    }

    /**
     * Takes a folder for an emulator and adds it. [byHand] is a place the user pointed at (R11): its saves are
     * looked for below it, and it is trusted only once a save is seen written (R08). Otherwise the app found the
     * emulator's saves in that folder itself (R19).
     */
    fun give(emulatorId: String, folder: String, label: String, byHand: Boolean = true) {
        val before = given(emulatorId)
        // Raised before the folder moves, so no pass can look at the new folder with the old records.
        if (before != null && before != folder) store.moved = store.moved + emulatorId
        if (emulatorId == RETROARCH) store.savesFolder = folder else store.setText("src:$emulatorId", folder)
        // What was seen of the old folder is not said of this one.
        if (before != folder || store.chosen(emulatorId) != true) { setUse("given", emulatorId, System.currentTimeMillis()); setUse("saved", emulatorId, 0); setUse("missing", emulatorId, 0) }
        if (store.chosen(emulatorId) != true) { store.setChosen(emulatorId, true); activity.add("$label added.") }
        store.setFlag("skip:$emulatorId", false)
        // Another folder has yet to be seen written to by its emulator, and what was found of the old one is not true of it.
        if (before != folder) { store.setFlag("live:$emulatorId", false); store.setFlag("alone:$emulatorId", false); store.setFlag("base:$emulatorId", false) }
        // A plan made before this folder was given does not show it: it is let go of, and made again.
        if (!store.firstSyncDone) firstPlan.value = null
        // The place pointed at may be anywhere above the saves (R11): they are looked for below it, at the next look.
        if (emulatorId != RETROARCH) {
            store.setText("several:$emulatorId", "")
            if (byHand) {
                store.setText("root:$emulatorId", folder); store.setFlag("pointed:$emulatorId", true)
                store.setFlag("look:$emulatorId", layoutOf(emulatorId) != null); due(emulatorId, 0)
            } else { store.setFlag("pointed:$emulatorId", false); store.setFlag("look:$emulatorId", false) }
        }
    }

    // ---- emulators the app could look after and does not (R46) ----

    /**
     * The emulators found on this device that the app can look after and has not been given: each is something
     * the user has to do, and is said as one, because left alone its saves do not sync and that looks like a fault.
     * One the user said not to sync is not among them.
     */
    @Suppress("UNUSED_PARAMETER")
    fun notSetUp(installed: List<InstalledEmulator>): List<InstalledEmulator> = emptyList()

    /** The user turned this emulator off: it is not looked for or synced. Turning it on again, or giving it a folder, takes that back. */
    fun doNotSync(emulatorId: String, label: String) { store.setFlag("skip:$emulatorId", true); store.setChosen(emulatorId, false); activity.add("$label is off.") }

    fun skipped(emulatorId: String): Boolean = store.flag("skip:$emulatorId")

    /** Turns an emulator that was off on again: its saves are looked for at once (R10). */
    fun turnOn(emulatorId: String, label: String) {
        store.setFlag("skip:$emulatorId", false); store.undecide(emulatorId); due(emulatorId, 0)
        activity.add("$label is on.")
        kotlin.concurrent.thread(name = "pixelrelay-turn-on") { sync("turned on") }
    }

    // ---- the answer when an emulator opens (R45) ----

    /** What there is to say of an emulator's saves at the moment it opens. */
    sealed interface OpenAnswer {
        /** The latest saves are in place. */
        object UpToDate : OpenAnswer
        /** The server holds a newer save for these games than the one here, and it cannot go in under the open emulator. */
        data class Newer(val games: List<String>) : OpenAnswer
        /** The server cannot be reached: whether the saves here are the latest is not known. */
        object Away : OpenAnswer
        /** Not everything of this emulator is in sync, or the app cannot say that it is. Why is said in the app, never here. */
        object NotAll : OpenAnswer
        /** The app does not know yet where this emulator saves: one save in it starts it (R45, R46). */
        object FirstSave : OpenAnswer
    }

    /**
     * Whether the folder an emulator was given is the one it saves in: known only once the app has seen a save
     * there change after it had agreed with the server, which is the emulator's doing and nobody else's. A folder
     * that holds saves and is never written to is a copy. RetroArch's folder, followed from its own settings, is
     * its own by that.
     */
    fun live(emulatorId: String): Boolean = store.flag("live:$emulatorId") || (emulatorId == RETROARCH && followed(states = false))

    /**
     * Whether an emulator's folder is trusted (R08): the app found its saves alone in it by looking, saw the
     * emulator write there, or, for RetroArch, its own settings name it. A place pointed at by hand is not,
     * until a save is seen there.
     */
    fun trusted(emulatorId: String): Boolean = live(emulatorId) || (store.flag("alone:$emulatorId") && !store.flag("pointed:$emulatorId"))

    /** Whether a save may be called synced (R08): it agrees with the server, and its emulator's folder is trusted. */
    fun calledSynced(status: GameStatus): Boolean =
        status.state in setOf(GameState.IN_SYNC, GameState.SENT, GameState.RECEIVED) && trusted(ownedBy(status))

    private fun markLive(emulatorId: String) { if (!store.flag("live:$emulatorId")) store.setFlag("live:$emulatorId", true) }

    /**
     * Notes the emulators seen to have saved. Once an emulator's first look is behind it, a save that is sent, or
     * that turns up for a game the server lacks, was changed or made here: by the emulator, and nobody else.
     */
    private fun noteLive(before: List<GameStatus>, now: List<GameStatus>) {
        val agreed = before.filter { it.state == GameState.IN_SYNC || it.state == GameState.SENT || it.state == GameState.RECEIVED }.map { it.key }.toSet()
        val known = before.map { it.key }.toSet()
        for (status in now) {
            val owner = ownedBy(status)
            val wrote = (status.state == GameState.SENT && (status.key in agreed || (status.key !in known && store.flag("base:$owner")))) ||
                (status.state == GameState.NO_GAME && status.key !in known && store.flag("base:$owner"))
            if (wrote) markLive(owner)
        }
    }

    private fun ownedBy(status: GameStatus) = library.saveOwner(Entry(status.platform.orEmpty(), status.title, null, status))

    /**
     * Whether everything of one emulator is in sync (R45): its folder is its own, every game it has a save for
     * is on the server and agrees with it, nothing is waiting, failed or wants a decision, and the same holds for
     * its save states where the app syncs them. One game short of that and it is not so.
     */
    fun allInSync(emulatorId: String): Boolean {
        if (!chosen(emulatorId) || !trusted(emulatorId) || looking(emulatorId) || severalPlaces(emulatorId).isNotEmpty()) return false
        val fine = setOf(GameState.IN_SYNC, GameState.SENT, GameState.RECEIVED, GameState.EMPTY, GameState.OTHER_COPY)
        if (state.value.problem != null && emulatorId == RETROARCH && retroArchHeld != null) return false
        if (state.value.statuses.any { ownedBy(it) == emulatorId && it.state !in fine }) return false
        if (statesWithoutServer(emulatorId).isNotEmpty()) return false
        val bad = setOf(io.github.anakin06labs.pixelrelay.core.StateOutcome.FAILED, io.github.anakin06labs.pixelrelay.core.StateOutcome.WAITING)
        return states.value.none { stateOwner(it) == emulatorId && it.outcome in bad }
    }

    /** The server's saves as they stood when an emulator's opening was last answered with a whole look. */
    private var openMark: String?
        get() = store.text("openMark")?.ifEmpty { null }
        set(value) = store.setText("openMark", value.orEmpty())

    /**
     * An emulator has come to the front: the server is asked, and what there is to say of that emulator's saves
     * is the answer. One the app has not met, that keeps its saves in its own app storage, is added at this
     * moment (R19). Null when there is nothing to say: no server, sync paused, the answer switched off, or an
     * emulator the app does not look after.
     */
    fun atOpen(found: InstalledEmulator): OpenAnswer? {
        val id = found.emulator.id
        if (store.flag("openOff")) return null
        // Never silence: an emulator that is not looked after, for whatever reason, is not in sync, and that is said.
        if (!store.paired || !store.firstSyncDone || !Emulators.synced(id) || store.pausedAll || store.paused(id)) return OpenAnswer.NotAll
        if (skipped(id)) return OpenAnswer.NotAll
        // Not known yet where it saves: one save starts it, and the look after it is left finds that save (R16, R19).
        if (!chosen(id) || looking(id) || severalPlaces(id).isNotEmpty()) return OpenAnswer.FirstSave
        fun waiting() = state.value.statuses.filter { it.state == GameState.WAITING_FOR_EMULATOR && ownedBy(it) == id }.map { it.title }
        val mark = runCatching { client().savesMark() }.getOrNull() ?: return OpenAnswer.Away
        // Nothing has changed on the server since the last whole look, and nothing of this emulator's is waiting: said at once.
        if (mark == openMark && waiting().isEmpty() && !looking(id)) return if (allInSync(id)) OpenAnswer.UpToDate else OpenAnswer.NotAll
        sync("opened")
        if (away || state.value.problem?.startsWith("Offline") == true) return OpenAnswer.Away
        openMark = mark
        return waiting().let { if (it.isNotEmpty()) OpenAnswer.Newer(it) else if (allInSync(id)) OpenAnswer.UpToDate else OpenAnswer.NotAll }
    }

    /** Whether the app can close an emulator and open it again by itself: it does that through the unlock. */
    fun canRestart(): Boolean = ProtectedAccess.paired(context)

    /**
     * Closes an emulator, lets a look put its newer saves in place, and opens it again: what "Restart" does when
     * a newer save was found as the emulator opened (R45). The same for every emulator: an app is closed and
     * opened by its name. True when nothing of that emulator's is left waiting.
     */
    fun restartToLoad(found: InstalledEmulator): Boolean {
        val id = found.emulator.id
        val closed = runCatching { ProtectedAccess.withDevice(context) { adb -> adb.shell("am force-stop ${found.packageName}"); true } }.getOrNull() == true
        if (!closed) return false
        // Android says a moment later that the emulator has left the screen.
        val until = System.currentTimeMillis() + 8_000
        while (mayHold(setOf(found.packageName)) && System.currentTimeMillis() < until) Thread.sleep(300)
        closedAt = System.currentTimeMillis()
        sync("restart")
        val left = state.value.statuses.any { it.state == GameState.WAITING_FOR_EMULATOR && library.saveOwner(Entry(it.platform.orEmpty(), it.title, null, it)) == id }
        runCatching { context.packageManager.getLaunchIntentForPackage(found.packageName)?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)?.let(context::startActivity) }
        return !left
    }

    // ---- finding an emulator's saves below the place it was pointed at (R19) ----

    /**
     * How many saves an emulator's own layout sees in a folder, from the files below that folder: the same way of
     * telling its saves that they are synced by. Null for RetroArch, whose folder is the one in its own settings
     * (R17), and for an emulator whose saves cannot be told from other files by where and how they are named:
     * that one is taken at the folder given.
     */
    private fun layoutOf(emulatorId: String): ((List<String>) -> Int)? = when {
        emulatorId == RETROARCH -> null
        Emulators.familyOf(emulatorId) in CARD_EMULATORS -> { below -> below.count { '/' !in it && it.endsWith(".ps2", ignoreCase = true) } }
        else -> SaveSources.under(emulatorId).firstOrNull()?.takeIf { it.keyOf("any folder/any file") == null }?.let { source -> { below: List<String> -> source.count(below) } }
    }

    /** True while a place was pointed at for an emulator and its saves have not been found below it (R11). */
    fun looking(emulatorId: String): Boolean = store.flag("look:$emulatorId") && store.chosen(emulatorId) == true

    /** The folders an emulator's saves were found in, when that is more than one: the next save it writes says which (R19). Empty otherwise. */
    fun severalPlaces(emulatorId: String): List<String> = store.text("several:$emulatorId").orEmpty().split('\n').filter { it.isNotEmpty() }

    /** Whether the app is waiting for an emulator's first save before it knows where it saves (R46). */
    fun waiting(emulatorId: String): Boolean = Emulators.synced(emulatorId) && !skipped(emulatorId) &&
        (store.chosen(emulatorId) == null || looking(emulatorId) || severalPlaces(emulatorId).isNotEmpty())

    /** The installed emulators, as Android lists them. A test gives its own. */
    fun installedHere(): List<InstalledEmulator> = installedForTest?.invoke() ?: Emulators.installed(context)

    /** An emulator is owed a look (R19): [since] 0 looks at everything there; a moment looks only at what changed after it. */
    private fun due(emulatorId: String, since: Long) = store.setText("due:$emulatorId", since.toString())

    /** Kept for what an earlier version called it: an emulator that keeps its saves in app storage is looked for there at once. */
    fun addByLooking(found: InstalledEmulator) {
        if (store.chosen(found.emulator.id) == false) turnOn(found.emulator.id, found.label) else { due(found.emulator.id, 0); kotlin.concurrent.thread { sync("look") } }
    }

    /**
     * An emulator was on the screen from [openedAt] and has been left (R16, R19). One whose saves are not found
     * yet, or whose folder got no new save while it was open, is looked for: by what changed while it was open.
     */
    fun used(emulatorId: String, openedAt: Long) {
        if (!Emulators.synced(emulatorId) || skipped(emulatorId) || emulatorId == RETROARCH) return
        val newest = if (store.chosen(emulatorId) == true && !looking(emulatorId)) newestSave(emulatorId) else null
        // A save written in its folder while it was open: the emulator was seen saving there (R08).
        if (newest != null && newest >= openedAt) markLive(emulatorId)
        if (store.chosen(emulatorId) != true || looking(emulatorId) || severalPlaces(emulatorId).isNotEmpty() || (newest != null && newest < openedAt)) due(emulatorId, openedAt)
    }

    /**
     * Where an emulator's saves are looked for (R19): its own app storage on every storage, and the folders the
     * games are kept in. A place pointed at by hand (R11) is looked below instead.
     */
    private fun placesFor(emulatorId: String, found: InstalledEmulator?): List<String> {
        if (store.flag("pointed:$emulatorId")) return store.text("root:$emulatorId").orEmpty().split('\n').filter { it.isNotEmpty() }
        val packages = listOfNotNull(found?.packageName).ifEmpty { Emulators.known.firstOrNull { it.id == emulatorId }?.packages.orEmpty() }
        val apps = Storage.roots().flatMap { root -> packages.map { "${root.path}/Android/data/$it" } }
        return (apps + library.romsRoots.map { it.path }).distinct()
    }

    /**
     * Looks for every emulator that is owed a look, in the places it is looked for in, by its own way of keeping
     * saves (R10, R19). A newly installed emulator is owed one. One folder found is its folder; several wait for its
     * next save; none waits. Never on a timer: only what [due] asked for. A folder is listed once for every emulator.
     */
    private fun lookForSaves() {
        val installed = installedHere()
        // Before the redesign, setup wrote every emulator it was not given as not picked. Off is now a choice the user
        // makes (R14), so one that was only not picked is undecided again, and looked for like any other (R10).
        if (!store.flag("undecided-once")) {
            for (id in Emulators.known.map { it.id } + installed.map { it.emulator.id }) if (store.chosen(id) == false && !store.flag("skip:$id")) store.undecide(id)
            store.setFlag("undecided-once", true)
        }
        // App storage opened since an emulator was last looked for: those that could not be looked in there are looked for again.
        if (ProtectedAccess.paired(context)) for (id in store.textsStarting("relook:").filterValues { it == "1" }.keys) { store.setText("relook:$id", "0"); due(id, 0) }
        for (found in installed) {
            val id = found.emulator.id
            // RetroArch's folder is the one its own settings name (R17): found there, it is added at once.
            if (id == RETROARCH && store.chosen(id) == null && !skipped(id) && !store.flag("looked:$id")) {
                store.setFlag("looked:$id", true)
                retroArchFolder(states = false)?.let { folder ->
                    give(RETROARCH, folder, found.label, byHand = false)
                    activity.add("${found.label}: saves found in ${shortPlace(folder)}, as its own settings say. Its saves are synced from now on.")
                    newlyLive(RETROARCH)
                }
            }
            if (id != RETROARCH && store.chosen(id) == null && !skipped(id) && Emulators.synced(id) && !store.flag("looked:$id") && (store.text("due:$id")?.toLongOrNull() ?: -1) < 0) due(id, 0)
            // A folder given by hand before the app looked by itself: looked at once, to see whether it is the one found (R08, R19).
            if (id != RETROARCH && store.chosen(id) == true && !trusted(id) && !store.flag("pointed:$id") && !looking(id) && !store.flag("checked:$id")) {
                store.setFlag("checked:$id", true); store.setFlag("confirm:$id", true); due(id, 0)
            }
        }
        val owed = store.textsStarting("due:").mapNotNull { (id, since) -> since.toLongOrNull()?.takeIf { it >= 0 }?.let { id to it } }
        if (owed.isEmpty()) return
        val listed = HashMap<String, Map<String, Long>?>()
        for ((id, since) in owed) {
            store.setText("due:$id", "-1")
            if (skipped(id) || !Emulators.synced(id) || id == RETROARCH) continue
            val count = layoutOf(id) ?: continue
            val found = installed.firstOrNull { it.emulator.id == id }
            var reached = false
            val hits = placesFor(id, found).flatMap { place ->
                val files = listed.getOrPut(place) { runCatching { treeAt(place)?.files() }.getOrNull() } ?: return@flatMap emptyList()
                reached = true
                // After a use, only what changed while it was open: a save written then is the emulator's own doing.
                val paths = if (since > 0) files.filterValues { it >= since }.keys else files.keys
                io.github.anakin06labs.pixelrelay.core.SaveFinder.find(paths, count).map { (if (it.folder.isEmpty()) place else "$place/${it.folder}") to it.saves }
            }.distinctBy { it.first }
            // A place that cannot be read right now says nothing about what is in it: the look is owed again.
            if (!reached) { due(id, since); continue }
            // Its own storage is behind the unlock: once that is opened, it is looked in (R12, R19).
            if (hits.isEmpty() && placesFor(id, found).any { locked(it) && listed[it] == null }) store.setText("relook:$id", "1")
            if (since == 0L) store.setFlag("looked:$id", true)
            settleFound(id, found?.label ?: Emulators.nameOf(id), hits, written = since > 0)
        }
    }

    /** What a look found for one emulator. [written] when it went by what changed while the emulator was open. */
    private fun settleFound(id: String, label: String, hits: List<Pair<String, Int>>, written: Boolean) {
        // A folder given before the app looked by itself: trusted when the look finds its saves there alone, and never moved by it.
        if (store.flag("confirm:$id") && !written) {
            store.setFlag("confirm:$id", false)
            val given = given(id)
            if (hits.size == 1 && given != null && sameFolder(given, hits.single().first)) store.setFlag("alone:$id", true)
            return
        }
        val card = Emulators.familyOf(id) in CARD_EMULATORS
        fun what(n: Int) = if (card) (if (n == 1) "1 memory card" else "$n memory cards") else (if (n == 1) "1 save" else "$n saves")
        if (hits.isEmpty()) return
        if (hits.size > 1) {
            // Nobody is asked: the folder it writes in next is the one (R19).
            if (!written) store.setText("several:$id", hits.joinToString("\n") { it.first })
            return
        }
        val (folder, saves) = hits.single()
        store.setText("several:$id", "")
        // A place pointed at whose saves were not found yet: nothing was recorded of it, so the folder below is simply taken.
        val before = given(id)?.takeIf { store.chosen(id) == true && !looking(id) }
        if (before != null && sameFolder(before, folder)) {
            if (written) markLive(id)
            return
        }
        val pointed = store.flag("pointed:$id")
        if (store.chosen(id) == true && looking(id)) { store.setText("src:$id", folder); store.setFlag("look:$id", false); store.setFlag("live:$id", false) }
        else { if (before != null) saidMoves += id; give(id, folder, label, byHand = false) }
        // A place pointed at stays the place the app looks below; it is trusted once a save is seen (R08).
        if (pointed) store.setFlag("pointed:$id", true)
        if (written) markLive(id) else if (!pointed) store.setFlag("alone:$id", true)
        when {
            before != null -> activity.add("$label: saves are now in ${shortPlace(folder)}, where it saved last.")
            pointed -> activity.add("$label: ${what(saves)} found in ${shortPlace(folder)}.")
            else -> { activity.add("$label: ${what(saves)} found in ${shortPlace(folder)}. Its saves are synced from now on."); newlyLive(id) }
        }
    }

    /** Folders the app moved an emulator to by itself, and has said so: the move is not said a second time. */
    private val saidMoves = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /** Emulators that started syncing and have not been said outside the app yet (R104). */
    fun liveNews(): List<String> = store.text("news:live").orEmpty().split('\n').filter { it.isNotEmpty() }

    /** The news was said outside the app; Disko says it once more the next time the app is opened. */
    fun liveNewsSaid() { store.setText("news:said", (store.text("news:said").orEmpty().split('\n') + liveNews()).filter { it.isNotEmpty() }.distinct().joinToString("\n")); store.setText("news:live", "") }

    /** The emulators said outside the app and not yet in the app. Taken once. */
    fun takeLiveNewsForApp(): List<String> = store.text("news:said").orEmpty().split('\n').filter { it.isNotEmpty() }.also { store.setText("news:said", "") }

    // ---- the status page and an emulator's page (R71, R100, R101) ----

    /**
     * The four marks (R71): all synced, something needs the user, something on its way (a save syncing, or its game
     * uploading), and off: its game is not on the server and will not go there by itself. That last is a fact, not a question.
     */
    enum class Mark { SYNCED, NEEDS, GOING, OFF }

    /** One emulator on the status page: its mark, or none when it is dimmed, and the few words beside it. */
    data class Tile(val id: String, val name: String, val mark: Mark?, val words: String, val dimmed: Boolean)

    /** A save's own mark: what an emulator's tile takes the worst of (R71). Null for one that says nothing yet. */
    fun markOf(status: GameStatus, sendable: Set<String> = sendableKeys()): Mark? = when {
        status.needsUser || status.state == GameState.FAILED -> Mark.NEEDS
        // A save whose game the server lacks goes up with its game, when that game's file is here to upload (R92).
        // When the game cannot go up by itself (automatic upload off, or the server takes no games from this device),
        // the save stays on this device. Nothing went wrong and nothing is asked: it is said, not raised (R92).
        status.state == GameState.NO_GAME -> if (status.key !in sendable) null else if (uploadsByItself()) Mark.GOING else Mark.OFF
        status.state == GameState.WAITING_FOR_SERVER || status.state == GameState.WAITING_FOR_EMULATOR -> Mark.GOING
        calledSynced(status) -> Mark.SYNCED
        else -> null
    }

    /** The saves whose game the server lacks and whose game file is here to send, by key. */
    fun sendableKeys(): Set<String> {
        val statuses = state.value.statuses.filter { it.state == GameState.NO_GAME }
        if (statuses.isEmpty()) return emptySet()
        // As the app opens, the games here have not been read yet: what was true when it closed stands until they are.
        if (library.flow.value.games.isEmpty() && library.romsRoots.isNotEmpty()) return store.text("sendable").orEmpty().lines().filter { it.isNotEmpty() }.toSet()
        return library.entries(library.flow.value.games, statuses).filter { it.status?.state == GameState.NO_GAME && it.game?.canSend == true }.mapNotNull { it.status?.key }.toSet()
            .also { keys -> keys.sorted().joinToString("\n").let { if (it != store.text("sendable").orEmpty()) store.setText("sendable", it) } }
    }

    /**
     * The games here that an emulator has only save states of, and the server does not have (R61). A state alone does not
     * send its game: the games are large and the state may be old. It is said, and the user may upload it.
     */
    fun statesWithoutServer(emulatorId: String): List<io.github.anakin06labs.pixelrelay.core.LibraryGame> {
        val loose = states.value.filter { it.romId == null && it.path != null && stateOwner(it) == emulatorId }.ifEmpty { return emptyList() }
        val byTitle = library.flow.value.games.filter { it.canSend && !it.onServer }.groupBy { it.title.lowercase() }
        return loose.mapNotNull { state -> byTitle[state.title.lowercase()]?.firstOrNull { state.platform == null || it.system == state.platform } }.distinctBy { it.key }
    }

    /** Whether games with a save go up by themselves right now: allowed, on Wi-Fi, and not held (R92). */
    fun sendingNow(): Boolean = uploadsByItself() && !store.pausedAll && onWifi()

    /** Whether a game with a save can go up without the user: automatic upload is on and the server takes games from this device. */
    fun uploadsByItself(): Boolean = autoUpload && store.paired && canUpload

    /** Automatic game upload: off until the user turns it on (R92). */
    var autoUpload: Boolean
        get() = store.flag("autoSend")
        set(on) { store.setFlag("autoSend", on); activity.add("Automatic game upload turned ${if (on) "on" else "off"} for this device.") }

    /** The saves of one emulator, as the last look left them. */
    fun savesOf(emulatorId: String): List<GameStatus> = state.value.statuses.filter { ownedBy(it) == emulatorId && it.state != GameState.OTHER_COPY }

    /**
     * The status page (R100): one tile per emulator the app can look after that is installed here or looked after,
     * with the worst mark of its games (R71). Those that need the user first, then those sending games, then the rest.
     */
    fun tiles(installed: List<InstalledEmulator> = installedHere()): List<Tile> {
        val ids = (installed.map { it.emulator.id } + store.chosenIds()).distinct().filter { Emulators.synced(it) }
        fun name(id: String) = installed.firstOrNull { it.emulator.id == id }?.label ?: Emulators.nameOf(id)
        fun games(n: Int) = if (n == 1) "1 game" else "$n games"
        val sendable = sendableKeys()
        val now = sendingNow()
        val tiles = ids.map { id ->
            val saves = savesOf(id)
            val marks = saves.map { markOf(it, sendable) }
            val needs = saves.filter { markOf(it, sendable) == Mark.NEEDS }.map { it.title }.distinct().size
            // Counted in games, as everything else is: a game with two saves is one game.
            val going = saves.filter { markOf(it, sendable) == Mark.GOING }
            // A game on its way up is an upload; a save on its way is a sync. The two are never called by one word (R74).
            val off = (saves.filter { markOf(it, sendable) == Mark.OFF }.map { it.title.lowercase() } + statesWithoutServer(id).map { it.title.lowercase() }).distinct().size
            val uploading = going.filter { it.state == GameState.NO_GAME }.map { it.title }.distinct().size
            when {
                skipped(id) -> Tile(id, name(id), null, "Off", true)
                store.pausedAll || store.paused(id) -> Tile(id, name(id), null, "Paused", true)
                waiting(id) || !chosen(id) -> Tile(id, name(id), null, "Save once to start", true)
                needs > 0 -> Tile(id, name(id), Mark.NEEDS, games(needs) + (if (needs == 1) " needs you" else " need you"), false)
                uploading > 0 -> Tile(id, name(id), Mark.GOING, if (now) "Uploading " + games(uploading) else "Waiting for Wi-Fi", false)
                going.isNotEmpty() -> Tile(id, name(id), Mark.GOING, "Syncing", false)
                off > 0 -> Tile(id, name(id), Mark.OFF, games(off) + " not on server", false)
                allInSync(id) -> Tile(id, name(id), Mark.SYNCED, if (saves.isEmpty()) "No saves yet" else "All synced", false)
                // Every save agrees with the server, but the folder has not been seen written to (R08).
                else -> Tile(id, name(id), null, "Save once to confirm", true)
            }
        }
        return tiles.sortedBy { when { it.mark == Mark.NEEDS -> 0; it.mark == Mark.GOING -> 1; it.mark == Mark.OFF -> 2; it.mark == Mark.SYNCED -> 3; else -> 4 } }
    }

    /** An emulator's page (R101): what needs the user, then its saves, each with its own mark. */
    data class Parts(val needs: List<GameStatus>, val saves: List<GameStatus>)

    fun partsOf(emulatorId: String): Parts {
        val saves = savesOf(emulatorId)
        val sendable = sendableKeys()
        val marks = saves.associateWith { markOf(it, sendable) }
        return Parts(saves.filter { marks[it] == Mark.NEEDS }, saves.filter { marks[it] != Mark.NEEDS })
    }

    /** Said once per emulator, and only once setup is behind: what setup found is said at its end instead (R105). */
    private fun newlyLive(id: String) {
        if (!store.setupDone || store.flag("said:$id")) return
        store.setFlag("said:$id", true)
        store.setText("news:live", (liveNews() + id).distinct().joinToString("\n"))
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
            override fun push(game: CardGame, card: ByteArray, expected: ChannelSave?) = onItsWay(true, game.rom) { romm.pushCard(game, card, expected, store.deviceId) }
            override fun unit(save: ChannelSave) = romm.downloadSave(save.saveId, null)
            override fun merge(save: ChannelSave, card: ByteArray) = romm.mergeIntoCard(save, card, store.deviceId)
            override fun delete(save: ChannelSave) = romm.deleteChannel(save.channelId)
            override fun pin(save: ChannelSave) { romm.pinSnapshot(save.snapshotId); remember(io.github.anakin06labs.pixelrelay.core.Pin(save.channelId, save.snapshotId)) }
        }
        val here = gamesHere()
        return CardSyncRunner(ledger, games, server, quietMillis = if (quick) QUICK_QUIET_MILLIS else 60_000, log = ::note, wanted = { game -> here == null || game.rom.id in here }, keySuffix = "@$emulatorId")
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
            } catch (error: Exception) {
                // One emulator's cards failing, whatever the reason, never stops the next emulator's.
                Diag.error("memory card sync, $id", error)
                activity.add("${emulator.label} saves could not be synced: ${error.message ?: error.javaClass.simpleName}")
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
        // Emulators are looked for before anything else: with none found yet, this is what finds the first (R10, R19).
        if (store.paired) runCatching { lookForSaves() }.onFailure { Diag.error("finding saves", it) }
        var root = savesRoot
        if (root == null && (!store.paired || (cardEmulators().isEmpty() && SaveSources.all.none { chosen(it.emulator) }))) {
            // No emulator's saves to look at yet. The game library can still be shown.
            publish(emptyList(), null)
            library.refreshSoon()
            // Games picked to go later go all the same: they need no emulator (R98).
            runCatching { if (store.paired && charging() && onWifi()) library.kickLater() }.onFailure { Diag.error("games for later", it) }
            return@synchronized
        }
        settleFolderChange()
        if (!hasAllFilesAccess()) {
            // Said out loud: a revoked permission must not look like "all synced".
            return@synchronized publish(state.value.statuses, "File access is off. Open PixelRelay to allow it.")
        }
        if (ledger.recovered) {
            // The record of what was synced was damaged and started afresh: check everything with the user first.
            ledger.recoveryHandled()
            activity.add("PixelRelay's records were damaged and have been rebuilt. A save that differs from your server's is asked about.")
        }
        // Nothing syncs without a server: setup does not finish until one is connected.
        if (!store.paired) return@synchronized publish(emptyList(), null)
        // Its own trouble, whatever it is, never ends the look: the other emulators are still looked after (R35).
        runCatching { followRetroArch() }.onFailure { Diag.error("RetroArch's settings", it); retroArchHeld = RETROARCH_TROUBLE; statesHeld = true }
        root = savesRoot
        // A device that was waiting for a plan before there were none goes on from here (R34).
        if (!store.firstSyncDone) store.firstSyncDone = true
        state.value = state.value.copy(running = true, syncing = pressed)
        pressed = false
        val paused = store.pausedAll || store.paused(RETROARCH)
        Diag.detail("pass start" + if (paused) " (paused)" else "")
        var problem: String? = null
        var statuses = state.value.statuses
        val bundled = mutableMapOf<String, List<GameStatus>>()
        try {
            val (roms, reached) = roms()
            away = !reached; unreached.clear()
            if (!reached && !paused) problem = "Offline. Will sync later."
            // One emulator's folder being out of reach is said, and every other emulator is still looked after.
            val held = retroArchHeld
            var files: SyncRunner? = null
            val mine = if (held != null) {
                problem = held
                state.value.statuses.filter { it.source == null && !onCard(it.platform) }
            } else try {
                files = root?.let { retroArch(roms, it) }
                inSaves(write = true) {
                    (files?.run(root!!, paused) ?: emptyList()).also { done ->
                        // What a core keeps beside a save goes with it (R28). Its trouble is its own: the saves have been seen to.
                        if (!paused && reached && !away) runCatching { beside(roms).follow(done, root!!) }.onFailure { Diag.error("beside a save", it) }
                    }
                }
            } catch (error: SavesFolderUnavailable) {
                problem = "RetroArch cannot sync: ${error.message}. Is the SD card in?"
                state.value.statuses.filter { it.source == null && !onCard(it.platform) }
            } catch (error: RommException) {
                throw error
            } catch (error: Exception) {
                // Nothing to do with the server, which its part of a look asks in its own way: an error on this device.
                files = null
                problem = RETROARCH_TROUBLE
                activity.add("RetroArch saves could not be synced: ${error.message ?: error.javaClass.simpleName}")
                Diag.error("sync retroarch", error)
                state.value.statuses.filter { it.source == null && !onCard(it.platform) }
            }
            statuses = mine
                .also { keptOnly = files?.takeIf { held == null }?.keptOnly.orEmpty().toList(); settling = files?.stillWriting == true || it.any { status -> status.state == GameState.WRITING } }
                // Card games are synced by their own pass below, not as files.
                .filterNot { onCard(it.platform) } + state.value.statuses.filter { onCard(it.platform) }
            // Every other emulator the user picked: each game's save files are bundled and synced like any other save.
            for (source in SaveSources.all) {
                // What is kept inside RetroArch's folder waits with it: the last of it stands.
                if (held != null && source.emulator == RETROARCH) continue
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
            if (away && problem == null && !paused) problem = "Offline. Will sync later."
        } catch (error: SavesFolderUnavailable) {
            problem = "Saves cannot sync: ${error.message}. Is the SD card in?"
        } catch (error: RommException) {
            problem = if (error.code == 401 || error.code == 403) "Your server no longer accepts this device"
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
        runCatching { lookAtUse() }.onFailure { Diag.error("last use", it) }
        val before = state.value.statuses
        Diag.detail("pass done: " + statuses.groupingBy { it.state.name }.eachCount().entries.joinToString(", ") { "${it.value} ${it.key}" } + (problem?.let { "; problem: $it" } ?: ""))
        publish(statuses, problem)
        announce(statuses, before)
        if (store.paired) releasePins()
        // Save states follow the saves, off this thread: they are large, and nothing should wait on them.
        syncStatesSoon()
        library.refreshSoon()
        // A game with a save that the server lacks goes up by itself, its save after it, when the user has turned that on (R92).
        // A game the user picked and that was cut off goes on, whatever automatic upload is set to (R96).
        runCatching { if (canUpload && !store.pausedAll && !away && onWifi()) library.kickPicked() }.onFailure { Diag.error("games picked", it) }
        runCatching { sendGamesWithSaves() }.onFailure { Diag.error("games with saves", it) }
        // What was picked to go later goes while the device charges on Wi-Fi (R98).
        runCatching { if (store.paired && charging() && onWifi()) library.kickLater() }.onFailure { Diag.error("games for later", it) }
        // An emulator that started syncing is said outside the app, once (R104).
        val news = liveNews()
        if (news.isNotEmpty()) runCatching {
            val names = news.map(Emulators::nameOf)
            OpenDisko.wentLive(context, names); SyncService.startedSyncing(context, names)
            liveNewsSaid()
        }.onFailure { Diag.error("started syncing", it) }
    }

    // ---- a game with a save goes to the server (R92, R96) ----

    /** Whether games may go up by themselves now: over Wi-Fi only, never over mobile data. A test says its own. */
    fun onWifi(): Boolean = wifiForTest?.invoke() ?: runCatching {
        val net = context.getSystemService(android.net.ConnectivityManager::class.java)
        net.getNetworkCapabilities(net.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
    }.getOrDefault(false)

    /** Whether the device is charging now. A test says its own. */
    fun charging(): Boolean = chargingForTest?.invoke() ?: runCatching {
        context.getSystemService(android.os.BatteryManager::class.java).isCharging
    }.getOrDefault(false)

    /** The games on this device with a save and nothing on the server to file it under: each one that can be sent. */
    fun gamesWithSaves(): List<io.github.anakin06labs.pixelrelay.core.LibraryGame> {
        val statuses = state.value.statuses.filter { it.state == GameState.NO_GAME }
        if (statuses.isEmpty()) return emptyList()
        return library.entries(library.flow.value.games, statuses).filter { it.status?.state == GameState.NO_GAME }.mapNotNull { it.game?.takeIf { game -> game.canSend } }
    }

    /** Puts every game with a save that the server lacks in the queue, when it may go now. */
    private fun sendGamesWithSaves() {
        // Only when the user has turned it on, in Settings (R92).
        if (!autoUpload) return
        if (!store.paired || !canUpload || store.pausedAll) return
        val games = gamesWithSaves()
        if (games.isEmpty() || !onWifi()) return
        library.sendByItself(games)
    }

    @Volatile private var serverMark: String? = null

    /**
     * Whether the server's list of saves, or of save states, has changed since this was last asked. One small question, for
     * noticing a save another device sent without saying so; a pass then does the rest. Never thrown from.
     */
    fun serverMoved(): Boolean {
        if (!store.paired || !store.firstSyncDone || store.pausedAll) return false
        val mark = runCatching {
            val romm = client()
            // Save states are a list of their own there, asked for only where they are looked after.
            romm.savesMark() + if (statesOn && (statesRoot() != null || StateLines.all.any { chosen(it.emulator) && statesFolderOf(it.emulator) != null })) romm.states().map { "${it.id} ${it.md5}" }.sorted().hashCode() else ""
        }.getOrNull() ?: return false
        val before = serverMark
        serverMark = mark
        return before != null && before != mark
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
        // A server connected is when every emulator is looked for (R19).
        store.clearFlags("looked:")
        activity.add("Connected to $serverUrl.")
        publish(emptyList(), null)
    }

    /**
     * What the first sync would do, without doing it. SENT and RECEIVED in the result mean "would be
     * sent" and "would be fetched".
     * @throws Exception when the server or the saves folder cannot be reached.
     */
    fun plan(): List<GameStatus> = synchronized(lock) {
        settleFolderChange()
        followRetroArch()
        retroArchHeld?.let { error("$it.") }
        val root = savesRoot
        val (list, reached) = roms()
        check(reached && runCatching { client().currentSaves(); true }.getOrDefault(false)) { "Your server cannot be reached right now." }
        val files = if (root == null) emptyList() else inSaves(write = false) { retroArch(list, root).plan(root) }.filterNot { onCard(it.platform) }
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
    fun askAgain() {
        // There is no plan any more (R34): with a server, saves move from the first look, and what differs is a clash.
        firstPlan.value = null
        if (store.paired) store.firstSyncDone = true
        state.value = state.value.let { Snapshot(known(it.statuses), it.running, it.lastRunMillis, it.problem, awaitingFirstSync = false, settling = it.settling) }
    }

    /**
     * What can be said of each save. Until the first sync has started nothing is known to be on the
     * server, whatever an earlier sync found: a save it called synced is one waiting to be looked at.
     */
    private fun known(statuses: List<GameStatus>): List<GameStatus> =
        if (!store.paired || store.firstSyncDone) statuses
        else statuses.map { if (it.state == GameState.IN_SYNC || it.state == GameState.SENT || it.state == GameState.RECEIVED) it.copy(state = GameState.WAITING_FOR_SERVER) else it }

    /**
     * Works the first-sync plan out, once. It is kept until the first sync starts or something changes what
     * it would do, so it is the same plan wherever it is shown and however often the page is opened. When
     * nothing would arrive on this device and nothing differs there is nothing to look over, and the sync
     * starts by itself. [again] works it out afresh, after a failure.
     */
    @Suppress("UNUSED_PARAMETER")
    fun compare(again: Boolean = false) {
        // There is no plan any more (R34): asking for one starts a look, off the caller's thread.
        firstPlan.value = null
        if (!store.paired) return
        if (!store.firstSyncDone) store.firstSyncDone = true
        if (planning.compareAndSet(false, true)) kotlin.concurrent.thread(name = "pixelrelay-look") { try { sync("asked") } finally { planning.set(false) } }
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
    private fun announce(statuses: List<GameStatus>, before: List<GameStatus>) {
        val waitingBefore = before.filter { it.needsUser }.map { it.key }.toSet()
        // An emulator that could not be looked at keeps what was last said of its saves: that is not news.
        val news = statuses.filter { one -> before.none { it === one } }
        val sent = news.filter { it.state == GameState.SENT }
        val received = news.filter { it.state == GameState.RECEIVED }
        val offlineBefore = before.filter { it.state == GameState.WAITING_FOR_SERVER }.map { it.key }.toSet()
        val stuck = news.filter { it.state == GameState.WAITING_FOR_SERVER && it.key !in offlineBefore }
        val newlyWaiting = statuses.filter { it.needsUser && it.key !in waitingBefore }
        if (sent.isNotEmpty()) store.serverUrl?.let(Nudge::send)
        // What moved last is kept for the notification: it is the proof on a device that was asleep when a save arrived.
        if (sent.size + received.size > 0) {
            val one = received.firstOrNull() ?: sent.first()
            store.lastMoved = Moved(shortTitle(one.title), sent.size + received.size, received.isNotEmpty(), System.currentTimeMillis())
        }
        // A newer save is waiting but its emulator is open: say so once, so the game can be closed first.
        val blocked = statuses.filter { it.state == GameState.WAITING_FOR_EMULATOR && it.path != null }.map { it.key }.toSet()
        val newlyBlocked = statuses.filter { it.key in blocked && it.key !in warnedBlocked }
        warnedBlocked = blocked
        if (newlyBlocked.isNotEmpty()) {
            Feedback.show(context, "Newer ${shortTitle(newlyBlocked.first().title)} save. Close the game", attention = true)
            return
        }
        // What moved is said when no game is on the screen. What moved during one is said once it has been left:
        // that is the moment the player wants to know.
        for (one in sent) { unsaid[shortTitle(one.title)] = true; unsaidStuck.remove(shortTitle(one.title)) }
        for (one in received) { unsaid[shortTitle(one.title)] = false; unsaidStuck.remove(shortTitle(one.title)) }
        for (one in stuck) { unsaidStuck += shortTitle(one.title); unsaid.remove(shortTitle(one.title)) }
        val inGame = Foreground.onScreen(context, EMULATOR_PACKAGES)
        fun named(names: Collection<String>) = names.singleOrNull() ?: "${names.size} games"
        if (inGame) Feedback.nothingMoved()
        else {
            when {
                unsaid.isNotEmpty() -> Feedback.moved(context, up = true in unsaid.values, name = named(unsaid.keys), done = true)
                unsaidStuck.isNotEmpty() -> Feedback.moved(context, up = true, name = named(unsaidStuck), done = false)
                else -> {
                    Feedback.nothingMoved()
                    // Nothing was sent, but a save did change: say where it stands, so silence is never mistaken for a sync.
                    if (newlyWaiting.isEmpty() && keptOnly.size == 1) Feedback.show(context, "${shortTitle(keptOnly.single())}: not on server")
                    else if (newlyWaiting.isEmpty() && keptOnly.size in 2..3) Feedback.show(context, "${keptOnly.size} saves: games not on server")
                }
            }
            unsaid.clear(); unsaidStuck.clear()
        }
        if (newlyWaiting.isNotEmpty()) Feedback.decision(context, statuses.filter { it.needsUser }.map { shortTitle(it.title) }, inGame)
        else Feedback.sayOwed(context, inGame)
    }

    /** Games whose saves moved, and which way (true for sent), and those waiting for a connection, not said yet because a game was on the screen. */
    private val unsaid = linkedMapOf<String, Boolean>()
    private val unsaidStuck = linkedSetOf<String>()

    /** Moves one save. One that takes more than a moment is shown on its way, unless a game is on the screen. */
    private fun <T> onItsWay(up: Boolean, rom: RemoteRom?, move: () -> T): T {
        if (rom != null && !Foreground.onScreen(context, EMULATOR_PACKAGES)) Feedback.going(context, up, shortTitle(rom.nameNoExtension))
        try { return move() } finally { Feedback.arrived() }
    }

    /** The server's saves, with each one that goes or comes shown on its way. */
    private fun watched(server: SaveServer, roms: List<RemoteRom>): SaveServer = object : SaveServer by server {
        // Out of reach in the middle of a look, after it had listed its games: it is away, and the look says so
        // in its one way when it ends (R44). An answer that is wrong is another matter, and is said as it is.
        override fun currentSaves() = try { server.currentSaves() } catch (error: java.io.IOException) { away = true; throw error }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean) =
            onItsWay(true, rom) { server.upload(rom, fileName, data, core, overwrite) }
        override fun download(save: io.github.anakin06labs.pixelrelay.core.RemoteSave) =
            onItsWay(false, roms.firstOrNull { it.id == save.romId }) { server.download(save) }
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
    private fun keysOf(source: SaveSource): Map<String, io.github.anakin06labs.pixelrelay.core.LibraryGame> = codesOf(source.id, source.platforms, source.gameKey)

    private fun codesOf(id: String, platforms: Set<String>?, gameKey: (io.github.anakin06labs.pixelrelay.core.LibraryGame) -> String?): Map<String, io.github.anakin06labs.pixelrelay.core.LibraryGame> {
        val book = File(context.filesDir, "ids-$id.txt")
        val known = runCatching { book.readLines().mapNotNull { line -> line.split('\t').takeIf { it.size == 3 }?.let { (it[0] + "|" + it[1]) to it[2] } }.toMap() }.getOrDefault(emptyMap()).toMutableMap()
        var learnt = false
        val result = mutableMapOf<String, io.github.anakin06labs.pixelrelay.core.LibraryGame>()
        for (game in library.flow.value.games) {
            val file = game.local ?: continue
            if (platforms != null && game.system !in platforms) continue
            val at = file.path + "|" + file.sizeBytes
            val key = known[at] ?: (runCatching { gameKey(game) }.getOrNull() ?: "").also { known[at] = it; learnt = true }
            if (key.isNotEmpty()) result.getOrPut(key) { game }
        }
        if (learnt) runCatching { book.writeText(known.entries.joinToString("\n") { it.key.replace("|", "\t") + "\t" + it.value }) }
        return result
    }

    private fun sourceRunner(source: SaveSource, roms: List<RemoteRom>): SyncRunner {
        val here = gamesHere()
        return SyncRunner(
            ledger, roms.filter { source.platforms == null || io.github.anakin06labs.pixelrelay.core.Systems.canon(it.platform) in source.platforms }, watched(server(slotOf(source)), roms),
            mayWrite = { !mayHold(source.packages) },
            log = ::note,
            wanted = { rom -> here == null || rom.id in here },
            // Bundles are this app's own files, one folder, each named after its game.
            emptyLayout = io.github.anakin06labs.pixelrelay.core.SaveLayout.FLAT,
            // Its own records, apart from RetroArch's and from every other emulator's.
            keyPrefix = "${source.id}:",
        )
    }

    /** The name of an emulator's own line of saves on the server. */
    private fun slotOf(source: SaveSource) = "pixelrelay-${source.line}"

    /** The server's number for the game a save's record is about, whichever emulator keeps the save. */
    fun romIdOf(status: GameStatus): Long? = status.key.substringAfter(':').substringBefore('@').toLongOrNull()

    private fun stageOf(source: SaveSource): io.github.anakin06labs.pixelrelay.core.BundleStaging? =
        if (!chosen(source.emulator) || (source.emulator == RETROARCH && savesRoot == null)) null else treeOf(source)?.let { io.github.anakin06labs.pixelrelay.core.BundleStaging(it, stagingDir(source), source.extension, source.keyOf) }

    /** Packs each game's save files into its bundle, under the game's name when the game file is here. */
    private fun packSource(source: SaveSource, stage: io.github.anakin06labs.pixelrelay.core.BundleStaging) {
        val games = keysOf(source)
        stage.pack { key -> games[key]?.let { it.rom?.nameNoExtension ?: it.local?.stem } ?: key }
        // Said once for each save, not on every pass.
        for ((key, why) in stage.unpackable) if (saidUnpackable.add(source.id + "/" + key)) {
            activity.add("${source.name}: one save is not synced (${games[key]?.let { it.rom?.nameNoExtension ?: it.local?.stem } ?: key}): $why.")
        }
    }

    private val saidUnpackable = java.util.Collections.synchronizedSet(mutableSetOf<String>())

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
    private val stateFile = File(context.filesDir, "states-last.json")
    // What the last look found, so a page counts the same games the moment the app opens as it does after a look.
    private val stateList = MutableStateFlow(io.github.anakin06labs.pixelrelay.core.StateCache.read(stateFile))
    val states: StateFlow<List<io.github.anakin06labs.pixelrelay.core.StateStatus>> get() = stateList

    private val stateLedger by lazy { io.github.anakin06labs.pixelrelay.core.StateLedger(File(context.filesDir, "states.json")) }
    private val stateWorker = java.util.concurrent.Executors.newSingleThreadExecutor()
    @Volatile private var statesAgain = false
    private val statesBusy = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Where RetroArch keeps its save states: where its own settings say, else where they are found. */
    fun statesRoot(): File? = store.text("src:states")?.takeIf { chosen(RETROARCH) }?.let { File(it).takeIf { folder -> locked(it) || folder.isDirectory } }

    /** The folder of states at a path: read through the unlock inside app storage, as plain files anywhere else. Null when it is not there. */
    private fun stateFolderAt(path: String): io.github.anakin06labs.pixelrelay.core.StateFolder? =
        if (locked(path)) (if (ProtectedAccess.paired(context)) ProtectedStateFolder(context, path) else null)
        else File(path).takeIf(File::isDirectory)?.let { io.github.anakin06labs.pixelrelay.core.PlainStateFolder(it) }

    /** Points the app at RetroArch's save states folder, exactly as given. */
    fun giveStates(folder: String) {
        val changed = folder != store.text("src:states")
        store.setText("src:states", folder)
        // What was recorded of the states in the old folder goes, in turn with the passes, or a state that is not in the new one
        // would be taken for deleted and never brought down.
        if (changed) stateWorker.execute { runCatching { stateLedger.forgetServer() } }
        syncStatesSoon()
    }

    /** True when the user has save states switched on. They are on unless switched off. */
    var statesOn: Boolean
        get() = !store.flag("statesOff")
        set(value) { store.setFlag("statesOff", !value); if (value) syncStatesSoon() }

    fun syncStatesSoon() {
        // Asked for while a look is under way: it is looked at once more after it, not forgotten.
        if (!statesBusy.compareAndSet(false, true)) { statesAgain = true; return }
        statesAgain = false
        // Anything that goes wrong with save states, running out of memory on a very large one included, ends
        // that look and is noted. It never takes the app down: saves do not depend on states.
        stateWorker.execute { try { syncStates() } catch (error: Throwable) { runCatching { Diag.error("save states", error) } } finally { statesBusy.set(false); if (statesAgain) syncStatesSoon() } }
    }

    /**
     * One pass over RetroArch's save states. With no server, or sync paused or switched off, the
     * states on this device are only listed: nothing moves.
     */
    private fun syncStates() {
        val moved = mutableListOf<io.github.anakin06labs.pixelrelay.core.StateStatus>()
        syncRetroArchStates(moved)
        // Every other emulator whose states are synced (R61). Its trouble is its own: RetroArch's states have been seen to.
        val others = StateLines.all.flatMap { line ->
            runCatching { syncStatesOf(line, moved) }.onFailure { if (!away && it !is java.io.IOException) activity.add("${line.name} save states could not be synced: ${it.message ?: it.javaClass.simpleName}") }
                // What the last look found stands while a folder or the server cannot be reached.
                .getOrElse { stateList.value.filter { it.source == line.emulator } }
        }
        val all = raStates + others
        stateList.value = all
        if (all.isEmpty()) stateFile.delete() else runCatching { io.github.anakin06labs.pixelrelay.core.StateCache.write(stateFile, all) }
        val sent = moved.count { it.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.SENT }
        val got = moved.count { it.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.RECEIVED }
        val failed = moved.count { it.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.FAILED }
        if (sent > 0) store.serverUrl?.let(Nudge::send)
        if (sent + got + failed > 0) activity.add(listOfNotNull(
            "Save states:",
            "$sent uploaded".takeIf { sent > 0 }, "$got downloaded".takeIf { got > 0 }, "$failed failed".takeIf { failed > 0 },
        ).joinToString(" ").replace(": ", ": ").replace(" uploaded ", " uploaded, ").replace(" downloaded ", " downloaded, ") + ".")
    }

    /** RetroArch's states as last seen: kept between looks, so a pause does not make the marks forget what is on the server. */
    @Volatile private var raStates: List<io.github.anakin06labs.pixelrelay.core.StateStatus> =
        stateList.value.filter { it.path == null || io.github.anakin06labs.pixelrelay.core.StateScanner.parse(it.path!!.substringAfterLast('/')) != null }

    /** Tests only: the save states as a look would have left them. */
    internal fun statesForTest(list: List<io.github.anakin06labs.pixelrelay.core.StateStatus>) { stateList.value = list }

    private fun stateServer(filedAs: String): io.github.anakin06labs.pixelrelay.core.StateServer {
        val romm = client()
        return object : io.github.anakin06labs.pixelrelay.core.StateServer {
            override fun states() = romm.states()
            override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?) = romm.uploadState(rom.id, fileName, data, core, store.deviceId, filedAs)
            override fun download(state: io.github.anakin06labs.pixelrelay.core.RemoteState) = romm.downloadState(state.id)
        }
    }

    /**
     * An emulator's save states folder (R61): the one beside its saves folder in its own layout, or the one the user
     * gave instead. Null when there is none to tell, and once the user has taken it away.
     */
    fun statesFolderOf(emulatorId: String): String? =
        if (emulatorId == RETROARCH) store.text("src:states")
        else (store.text("src:states:$emulatorId") ?: given(emulatorId)?.let { saves -> StateLines.of(emulatorId)?.kind?.beside?.invoke(saves) })?.ifEmpty { null }

    /** Points the app at an emulator's save states folder, exactly as given; null takes it away again. Nothing in the folder or on the server is touched. */
    fun giveStatesOf(emulatorId: String, folder: String?) {
        if (emulatorId == RETROARCH) { if (folder != null) giveStates(folder); return }
        val changed = folder != statesFolderOf(emulatorId)
        store.setText("src:states:$emulatorId", folder.orEmpty())
        // What was recorded of the states in the old folder goes too, in turn with the passes: a state that is
        // not in the new folder would otherwise be taken for deleted here and never brought down.
        if (changed) stateWorker.execute { StateLines.of(emulatorId)?.let { stateBook(it).delete() } }
        syncStatesSoon()
    }

    /** What was recorded of one emulator's states. */
    private fun stateBook(line: StateLine) = File(context.filesDir, "states-${line.id}.json")

    /** The games an emulator's states can be of, by the code its states carry: its title, and its game on the server when it is there. */
    private fun gamesOf(line: StateLine, codes: Set<String>): Map<String, Pair<String, RemoteRom?>> {
        line.kind.gameKey?.let { read -> return gamesByCode(line, codes, read) }
        val source = SaveSources.of(line.id)
        // A PS2 game's code is read by the server, for whatever kind of file it has: `BASLUS-21242` starts its saves,
        // `SLUS-21242` its states. A disc here that the server lacks says its own, so its states have a name.
        if (source == null) return codesOf(PS2_CODES, line.platforms) { game -> game.local?.path?.let { io.github.anakin06labs.pixelrelay.core.PspDisc.ps2(File(it)) } }.mapValues { (_, game) -> game.title to game.rom } +
            CardGameCache.read(cardGameCache).orEmpty().let { games ->
                val here = gamesHere()
                // The same disc twice on the server: the copy this device has is the one played.
                games.sortedBy { here != null && it.rom.id in here }.associate { it.saveTarget.drop(2).uppercase() to (it.rom.nameNoExtension to it.rom) }
            }
        if (line.kind.byFileName) return library.flow.value.games.filter { line.platforms == null || it.system in line.platforms }
            .mapNotNull { game -> game.local?.fileName?.substringBeforeLast('.')?.let { it to (game.title to game.rom) } }.toMap()
        return keysOf(source).mapValues { (_, game) -> game.title to game.rom }
    }

    /**
     * The games that carry the [codes] found on the states here, each game file read once and remembered. Reading a
     * whole file takes a while, so none is read while there is no state to place, and no more than it takes.
     */
    private fun gamesByCode(line: StateLine, codes: Set<String>, read: (File) -> String?): Map<String, Pair<String, RemoteRom?>> {
        val book = File(context.filesDir, "ids-${line.id}-states.txt")
        val known = runCatching { book.readLines().mapNotNull { row -> row.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap() }.getOrDefault(emptyMap()).toMutableMap()
        val before = known.size
        val games = library.flow.value.games.filter { it.local != null && (line.platforms == null || it.system in line.platforms) }
        fun at(game: io.github.anakin06labs.pixelrelay.core.LibraryGame) = game.local!!.path + "|" + game.local!!.sizeBytes
        val found = mutableMapOf<String, Pair<String, RemoteRom?>>()
        fun take(game: io.github.anakin06labs.pixelrelay.core.LibraryGame) { known[at(game)]?.takeIf { it in codes }?.let { found.getOrPut(it) { game.title to game.rom } } }
        games.filter { at(it) in known }.forEach(::take)
        // A game this emulator has a save of is the likeliest to have a state.
        val played = savesOf(line.emulator).map { it.title }.toSet()
        for (game in games.filter { at(it) !in known && it.local!!.sizeBytes <= MAX_CHECKSUM }.sortedByDescending { it.title in played }) {
            if (found.keys.containsAll(codes)) break
            known[at(game)] = runCatching { read(File(game.local!!.path)) }.getOrNull().orEmpty()
            take(game)
        }
        if (known.size != before) runCatching { book.writeText(known.entries.joinToString("\n") { it.key + "\t" + it.value }) }
        return found
    }

    /** One pass over one emulator's save states. Empty when it has no states folder. */
    private fun syncStatesOf(line: StateLine, moved: MutableList<io.github.anakin06labs.pixelrelay.core.StateStatus>): List<io.github.anakin06labs.pixelrelay.core.StateStatus> {
        val kind = line.kind
        val path = statesFolderOf(line.emulator)?.takeIf { chosen(line.emulator) } ?: return emptyList()
        if (!hasAllFilesAccess()) return emptyList()
        val folder = stateFolderAt(path) ?: return emptyList()
        // The folder not made yet: there is nothing to look after, and nothing is wrong.
        val files = try { folder.files() } catch (_: NoFolderYet) { return emptyList() }
        val local = io.github.anakin06labs.pixelrelay.core.StateScanner.scan(files, kind.parse, kind.sentAs)
        val games = gamesOf(line, local.map { it.gameStem }.toSet())
        fun titled(status: io.github.anakin06labs.pixelrelay.core.StateStatus) =
            status.copy(source = line.emulator, title = if (status.romId != null) status.title else games[status.title]?.first ?: status.title, platform = status.platform ?: line.platforms?.singleOrNull())
        if (!(store.paired && store.firstSyncDone && statesOn && !store.pausedAll && !store.paused(line.emulator))) return local.map {
            titled(io.github.anakin06labs.pixelrelay.core.StateStatus(null, it.gameStem, null, it.slot, it.relativePath, io.github.anakin06labs.pixelrelay.core.StateOutcome.LOCAL_ONLY, "On this device.", it.sizeBytes, it.modifiedMillis, false))
        }
        val names = namesHere()
        val here = gamesHere()
        val runner = io.github.anakin06labs.pixelrelay.core.StateSyncRunner(
            io.github.anakin06labs.pixelrelay.core.StateLedger(stateBook(line)), roms().first, stateServer(line.filedAs), File(context.filesDir, "states-kept/${line.id}"),
            mayWrite = { !mayHold(line.packages) },
            wanted = { rom -> here == null || rom.id in here },
            quietMillis = if (quick) QUICK_QUIET_MILLIS else 60_000,
            log = { said -> if (STATE_TROUBLE.containsMatchIn(said)) activity.add(said) },
            parse = kind.parse,
            // A state belongs to the game its code is the code of: the same as that emulator's saves.
            romFor = { state -> games[state.gameStem]?.second },
            nameHere = { rom, slot, sent -> kind.named(names[rom.id], slot, sent) },
            sentAs = kind.sentAs,
            // Filed under "retroarch" by an earlier version, whatever emulator made it: its name still says whose it is.
            theirsToo = { it.emulator == line.filedAs || it.emulator == "retroarch" },
        )
        return runner.run(folder).map(::titled).also { moved += it }
    }

    private fun syncRetroArchStates(moved: MutableList<io.github.anakin06labs.pixelrelay.core.StateStatus>) {
        val folder = statesRoot()?.let { stateFolderAt(it.path) } ?: run { raStates = emptyList(); return }
        if (!hasAllFilesAccess() || statesHeld) return
        fun listed() = runCatching { io.github.anakin06labs.pixelrelay.core.StateScanner.scan(folder.files()) }.getOrDefault(emptyList()).map {
            io.github.anakin06labs.pixelrelay.core.StateStatus(null, it.gameStem, null, it.slot, it.relativePath, io.github.anakin06labs.pixelrelay.core.StateOutcome.LOCAL_ONLY, "On this device.", it.sizeBytes, it.modifiedMillis, false)
        }
        val moving = store.paired && store.firstSyncDone && statesOn && !store.pausedAll && !store.paused(RETROARCH)
        if (!moving) {
            // Kept as last known when they were synced before: a pause does not make the marks forget what is on RomM.
            if (raStates.isEmpty()) raStates = listed()
            return
        }
        try {
            val here = gamesHere()
            // Other emulators' states are on the server too, some of them named as RetroArch's are.
            val others = StateLines.all.map { it.filedAs }.toSet()
            val result = io.github.anakin06labs.pixelrelay.core.StateSyncRunner(
                stateLedger, roms().first, stateServer(RETROARCH), File(context.filesDir, "states-kept"),
                mayWrite = { !mayHold(RETROARCH_PACKAGES) },
                wanted = { rom -> here == null || rom.id in here },
                quietMillis = if (quick) QUICK_QUIET_MILLIS else 60_000,
                // Each state that moved is counted below; only what went wrong is said in full, so it can be found.
                log = { line -> if (STATE_TROUBLE.containsMatchIn(line)) activity.add(line) },
                theirsToo = { it.emulator !in others },
            ).run(folder)
            raStates = result
            moved += result
        } catch (error: Exception) {
            if (raStates.isEmpty()) raStates = listed()
            // A server out of reach is said once, by the look that finds it (R44), and never by the states as well:
            // they may be the first to find out, before any look has said so.
            if (!away && error !is java.io.IOException && error !is NoFolderYet) activity.add("Save states could not be synced: ${error.message ?: error.javaClass.simpleName}")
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
                (SaveSources.of(status.source)?.let { romm.inSlot(slotOf(it)) } ?: romm.inSlot(retroArchSaves(romm).slotOf(id) ?: return@runCatching emptyList())).saveVersions(id, deviceNames, store.deviceId)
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
            val channel = version.channelId ?: return "Not found on server"
            val snapshot = version.snapshotId ?: return "Not found on server"
            val save = ChannelSave(channel, snapshot, version.saveId, version.md5.orEmpty(), version.device)
            var result: GameStatus? = null
            decideCard(status.key) { runner, file -> runner.takeVersion(status.key, file, save).also { result = it } }
            val done = result ?: return "The memory card could not be opened"
            return if (done.state == GameState.SENT) null else done.detail
        }
        val data = runCatching { client().downloadSave(version.saveId, null) }.getOrNull() ?: return "Your server could not be reached"
        // What arrived must be what the server said it holds, and must hold something, or nothing is touched.
        if (version.md5 == null || io.github.anakin06labs.pixelrelay.core.RommClient.md5(data) != version.md5 || io.github.anakin06labs.pixelrelay.core.Suspicion.hasNoData(data)) {
            activity.add("${status.title}: the version downloaded from your server did not match its record, so nothing was changed")
            return "The server's copy did not match its record"
        }
        // Whether it was put back is what the save itself says afterwards, not that the attempt was made.
        return whyNot(decide(status.source, status.key) { runner, root -> runner.restoreData(status.key, data, root) })
    }

    /** Puts a version kept on this device back. Returns what went wrong, in a few words, or null when it was done. */
    fun restoreKeptVersion(status: GameStatus, hash: String): String? {
        return whyNot(decide(status.source, status.key) { runner, root -> runner.restoreVersion(status.key, hash, root) })
    }

    /** What went wrong with a restore, by what the save itself says afterwards. Null when it was done: one waiting for the server is in place here. */
    private fun whyNot(done: GameStatus?): String? = when (done?.state) {
        null -> "That could not be done. Try again"
        GameState.FAILED, GameState.WAITING_FOR_EMULATOR -> done.detail
        else -> null
    }

    /** Applies one of the user's decisions and shows the result at once. Null when it could not be carried out at all. */
    fun decide(sourceId: String? = null, key: String, action: (SyncRunner, File) -> GameStatus?): GameStatus? = synchronized(lock) {
        val source = SaveSources.of(sourceId)
        // Nothing is put in a folder RetroArch no longer uses.
        if (retroArchHeld != null && (source == null || source.emulator == RETROARCH)) { Feedback.show(context, "RetroArch's saves folder cannot be reached", attention = true); return@synchronized null }
        if (source != null) {
            // A decision about a bundled save is made on its bundle, between a packing and an unpacking.
            val stage = stageOf(source) ?: return@synchronized null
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
            if (result?.state == GameState.SENT) store.serverUrl?.let(Nudge::send)
            publish(state.value.statuses.map { if (result != null && it.key == result.key && it.source == source.id) result.copy(source = source.id, platform = result.platform ?: source.platforms?.firstOrNull()) else it }, state.value.problem)
            return@synchronized result
        }
        val root = savesRoot ?: return@synchronized null
        // A folder that is not there now is never made again to put one save in it.
        if (!locked(root.path) && root != savesCopy && !root.isDirectory) { Feedback.show(context, "RetroArch's saves folder cannot be reached", attention = true); return@synchronized null }
        state.value = state.value.copy(running = true)
        val result = runCatching { inSaves(write = true) { action(retroArch(roms().first, root), root) } }
            .onFailure {
                activity.add("That could not be done (${it.message ?: it.javaClass.simpleName}).")
                Diag.error("decision", it)
                Feedback.show(context, "That could not be done. Try again", attention = true)
            }.getOrNull()
        if (result?.state == GameState.SENT) store.serverUrl?.let(Nudge::send)
        val statuses = state.value.statuses.map { if (result != null && it.key == result.key) result else it }
        publish(statuses, state.value.problem)
        result
    }

    private fun publish(all: List<GameStatus>, problem: String?) {
        runCatching { noteLive(state.value.statuses, all) }
        // An emulator's first look is behind it once its saves have been listed: from then on a new save is its own doing (R08).
        runCatching { for (id in all.map(::ownedBy).distinct()) if (!store.flag("base:$id")) store.setFlag("base:$id", true) }
        store.lastRunMillis = System.currentTimeMillis()
        store.lastProblem = problem
        // One funnel: a save of an emulator that is not added is never shown, whoever handed it in.
        val statuses = known(all.filter(::lookedAfter))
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
        stateFile.delete()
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
        stateFile.delete()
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
                    keepServer && top.name == "shared_prefs" -> top.listFiles().orEmpty().filter { it.nameWithoutExtension != "protected" }.forEach { it.delete() }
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
        /** No longer used: an emulator is looked for only after it was used (R19). Kept for the tests that set it. */
        @Volatile var lookEveryMillis = 30_000L

        /** For tests: the installed emulators, in place of asking Android. */
        @Volatile var installedForTest: (() -> List<InstalledEmulator>)? = null

        /** For tests: whether the device is on Wi-Fi, in place of asking Android. */
        @Volatile var wifiForTest: (() -> Boolean)? = null

        /** For tests: whether the device is charging, in place of asking Android. */
        @Volatile var chargingForTest: (() -> Boolean)? = null
        private val STATE_TROUBLE = Regex(" state [^:]+: ")
        const val RETROARCH = "retroarch"
        const val RETROARCH_TROUBLE = "RetroArch could not be synced. Will try again."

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

        /** Where the codes read from PS2 discs here are kept. */
        const val PS2_CODES = "ps2"

        /** The largest game file read whole for its checksum: larger than any game of the systems that need it. */
        const val MAX_CHECKSUM = 600L * 1024 * 1024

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
    /** For tests: what was opened, in place of asking Android. Null in the app itself. */
    @Volatile var openingsForTest: (() -> io.github.anakin06labs.pixelrelay.core.Openings?)? = null

    /** When each app was last opened, as far back as Android keeps it (some days). Null when that is not allowed. */
    fun openings(context: Context): io.github.anakin06labs.pixelrelay.core.Openings? {
        openingsForTest?.let { return it() }
        if (!allowed(context)) return null
        val now = System.currentTimeMillis()
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(now - 7L * 24 * 60 * 60 * 1000, now)
        val event = UsageEvents.Event()
        return io.github.anakin06labs.pixelrelay.core.LastSave.openings(sequence {
            while (events.hasNextEvent()) { events.getNextEvent(event); if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) yield(event.packageName to event.timeStamp) }
        })
    }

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
    /** For tests: the app in front, in place of asking Android. */
    @Volatile var frontForTest: (() -> String?)? = null

    fun onScreen(context: Context, packages: Set<String>): Boolean = frontForTest?.let { it() in packages } ?: (allowed(context) && front(context) in packages)

    private var knownFront: String? = null
    private var knownAt = 0L

    /**
     * The app last brought to the front. The week is read once; after that only what has happened since
     * the last look is read, so asking every few seconds through a long play session costs next to nothing.
     */
    @Synchronized
    private fun front(context: Context): String? {
        val now = System.currentTimeMillis()
        // Android hands an event over some seconds after it happened, so each look goes back over the last
        // few minutes again. A look that went back only to the one before it missed the emulator being left.
        val from = if (knownAt == 0L || now < knownAt) now - 7L * 24 * 60 * 60 * 1000 else knownAt - 5 * 60_000
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(from, now)
        val event = UsageEvents.Event()
        var seen: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) seen = event.packageName
        }
        if (seen != null) knownFront = seen
        knownAt = now
        return knownFront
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
