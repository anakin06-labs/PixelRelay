package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.Because
import io.github.anakin06labs.pixelrelay.core.Calm
import io.github.anakin06labs.pixelrelay.core.Known
import io.github.anakin06labs.pixelrelay.core.Stand
import io.github.anakin06labs.pixelrelay.core.Standing
import io.github.anakin06labs.pixelrelay.core.Verdict
import io.github.anakin06labs.pixelrelay.core.waitsForEmulator
import io.github.anakin06labs.pixelrelay.core.plainly
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.Settings
import io.github.anakin06labs.pixelrelay.core.GamesHere
import io.github.anakin06labs.pixelrelay.core.LocalGame
import io.github.anakin06labs.pixelrelay.core.Played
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
import io.github.anakin06labs.pixelrelay.core.Step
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
        get() = prefs.getString("lastMoved", null)?.split('\t')?.takeIf { it.size in 4..6 }?.let { Moved(it[0], it[1].toIntOrNull() ?: 1, it[2] == "in", it[3].toLongOrNull() ?: 0, it.getOrNull(4)?.ifEmpty { null }, it.getOrNull(5)?.ifEmpty { null }) }
        set(value) = prefs.edit().putString("lastMoved", value?.let { listOf(it.title.replace('\t', ' '), it.count, if (it.arrived) "in" else "out", it.atMillis, it.device.orEmpty().replace('\t', ' '), it.route.orEmpty().replace('\t', ' ')).joinToString("\t") }).apply()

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

    /** Pausing one emulator is gone (PR-FIND-6): one that was paused before is turned off instead, once. Never synced unasked. */
    fun pausedBefore(): List<String> = prefs.all.filter { it.key.startsWith("paused:") }.also { old -> if (old.isNotEmpty()) prefs.edit().apply { old.keys.forEach { remove(it) } }.apply() }
        .filter { it.value == true }.map { it.key.removePrefix("paused:") }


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
    /** The same, in its file before this returns: Android may stop the app the moment after. Not for the screen's thread. */
    fun setTextNow(name: String, value: String) { prefs.edit().putString("ui:$name", value).commit() }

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

    fun flag(name: String): Boolean = prefs.getBoolean(name, false)

    /** A choice that stands at [from] until the player has made it. */
    fun flag(name: String, from: Boolean): Boolean = prefs.getBoolean(name, from)

    /** Clears every flag whose name starts with [prefix]. */
    fun clearFlags(prefix: String) { val edit = prefs.edit(); prefs.all.keys.filter { it.startsWith(prefix) }.forEach { edit.remove(it) }; edit.apply() }

    fun setFlag(name: String, value: Boolean) = prefs.edit().putBoolean(name, value).apply()

    /** Whether the user picked this emulator to be looked after. Null when they have not said. */
    fun chosen(emulatorId: String): Boolean? = if (prefs.contains("chosen:$emulatorId")) prefs.getBoolean("chosen:$emulatorId", false) else null

    fun setChosen(emulatorId: String, chosen: Boolean) = prefs.edit().putBoolean("chosen:$emulatorId", chosen).apply()

    /** Neither looked after nor turned off: the app looks for its saves again (PR-FIND-1). */
    fun undecide(emulatorId: String) = prefs.edit().remove("chosen:$emulatorId").apply()

    /** Every emulator the user has picked. */
    /** Every emulator the user has turned off. */
    fun skippedIds(): List<String> = prefs.all.filter { it.key.startsWith("skip:") && it.value == true }.map { it.key.removePrefix("skip:") }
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

    /** Tests only: the storages there are, this device's own first. */
    @Volatile internal var rootsForTest: List<File>? = null

    fun roots(): List<File> {
        rootsForTest?.let { return it }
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
data class Moved(
    val title: String, val count: Int, val arrived: Boolean, val atMillis: Long, /** The device a save that arrived came from, when the server says. */ val device: String? = null,
    /** The page of the game named, in the emulator whose save it was: where a press on the notification leads (PR-DISKO-2). Null when the game is not listed. */ val route: String? = null,
) {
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
    /** True when a save was written too recently to be read: the pass looked, but is not finished with it. */
    val settling: Boolean = false,
    /** This look moves a save, or the user asked for it: what is shown as syncing (PR-SYNC-6). */
    val syncing: Boolean = false,
    /** Whether what is shown was held against the server, and what stood in the way where it was not. */
    val standing: LookEnd = LookEnd.FINE,
    /** Goes up when something that is shown changes with time alone. */
    val drawn: Int = 0,
) {
    val needUser: List<GameStatus> get() = statuses.filter { it.needsUser }
    fun count(vararg states: GameState): Int = statuses.count { it.state in states }
}

/** What is known of an emulator's use (PR-FIND-7). Times are zero for never. [flagged] once that has happened often enough to say. [known] is false when Android does not let the app see what is opened. */
data class Use(val openedAt: Long, val savedAt: Long, val noNewSave: Boolean, val flagged: Boolean, val known: Boolean)

/** Everything a sync pass needs, built from the stored settings. One per process. */
class Engine private constructor(private val context: Context) {
    init { Storage.init(context); Emulators.load(context) }

    val store = Store(context)
    // The theme is read here, not by a screen: the mascot at the screen's edge is drawn with no screen open.
    init { Px.load(store); Diag.init(context, store); io.github.anakin06labs.pixelrelay.core.onUnknownError = { Diag.error("an error with no words of its own", it) } }
    init { for (id in store.pausedBefore()) { store.setFlag("skip:$id", true); store.setChosen(id, false) } }
    // Another version of the app may find what the last one could not: every emulator still waiting is looked for again (PR-FIND-1).
    init {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString() }.getOrNull()?.let { now ->
            if (store.text("lookedBy") != now) { store.clearFlags("looked:"); store.setText("lookedBy", now) }
        }
    }
    val ledger: BackupLedger by lazy { BackupLedger(File(context.filesDir, "ledger"), soonMillis = OPEN_QUIET_MILLIS, maxVersions = { versionsKept }).also { it.noticed = ::noticed } }

    /** The way of each save, one line for each step, always on (PR-PROJECT-1.5). */
    internal val record = io.github.anakin06labs.pixelrelay.core.Recorder(File(context.filesDir, "diag"))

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
        Snapshot(known(StatusCache.read(statusFile)), false, store.lastRunMillis, store.lastProblem, standing = if (store.flag("silent")) LookEnd.NO_ANSWER else LookEnd.FINE),
    )
    val snapshot: StateFlow<Snapshot> get() = state

    /** One look: what the server said during it, and its games. */
    private class Look(inner: io.github.anakin06labs.pixelrelay.core.HttpTransport) {
        val server = io.github.anakin06labs.pixelrelay.core.AskedOnce(inner)
        var roms: Pair<List<RemoteRom>, Boolean>? = null
    }
    private val look = ThreadLocal<Look?>()

    /** Everything done in [work], on this thread, is one look: the server is asked for each list once (PR-SYNC-6). */
    private fun <T> inOneLook(work: () -> T): T {
        if (look.get() != null) return work()
        look.set(Look(transport ?: io.github.anakin06labs.pixelrelay.core.UrlConnectionTransport()))
        return try { work() } finally { look.remove() }
    }

    fun client() = ((look.get()?.server ?: transport)?.let { RommClient(requireNotNull(store.serverUrl), store.token, it) } ?: RommClient(requireNotNull(store.serverUrl), store.token))
        .also { it.onMove = { state.update { now -> if (now.running) now.copy(syncing = true) else now } } }
        .also { it.onName = { id, name -> if (store.text("device:$id") != name) store.setText("device:$id", name) } }

    /** Every device that has sent a save, and when it last did (PR-SCREEN-5). Names once seen are remembered. Asks the server. */
    fun devicesSending(): List<io.github.anakin06labs.pixelrelay.core.SendingDevice> = client().devicesSending(store.textsStarting("device:"), store.deviceId)

    /** The user pressed Sync: the look that follows is shown as one, whatever it finds (PR-SYNC-6). */
    @Volatile var pressed = false

    /** The games on this device and on the server, and anything moving between them. */
    val library: Library by lazy { Library(context, this) }

    /**
     * Whether this emulator is one the user added. There is one way to add one: pointing at its saves
     * folder. Nothing is looked after until then, and one with no folder is not added, whatever else is so.
     */
    fun chosen(emulatorId: String): Boolean = store.chosen(emulatorId) == true && given(emulatorId) != null && Emulators.synced(emulatorId) && !(gone(emulatorId) && store.flag("settled:$emulatorId"))

    // ---- whether an emulator is on this device (PR-MATCH-5) ----

    /** Whether an emulator the app looks after is installed: it is, it is not and stands gray on Home, or the player has hidden it there. */
    enum class Presence { HERE, GONE, HIDDEN }

    /** The one place that says so. Everything that shows, counts, asks, opens or writes something of an emulator goes by this. */
    fun presence(emulatorId: String): Presence = if (!store.flag("gone:$emulatorId")) Presence.HERE else if (store.flag("hidden:$emulatorId")) Presence.HIDDEN else Presence.GONE
    fun gone(emulatorId: String): Boolean = store.flag("gone:$emulatorId")
    /** Whether one of these apps is an emulator that is not installed: nothing is ever written for it. */
    private fun goneApp(packages: Set<String>): Boolean = Emulators.known.any { one -> gone(one.id) && one.packages.any { it in packages } }

    /**
     * Where the last saves of an emulator that is gone are, as far as it is known: some have still to go up, which they do by themselves;
     * all are on the server; its sync was off, and they are on this device; or some may be nowhere else, or went with it.
     */
    enum class Left { GOING, SERVER, DEVICE, PART }
    fun left(emulatorId: String): Left = store.text("left:$emulatorId")?.let { was -> Left.entries.firstOrNull { it.name == was } } ?: Left.GOING

    /** Everything of an emulator that is gone is on the server. */
    fun safeThere(emulatorId: String): Boolean = gone(emulatorId) && left(emulatorId) == Left.SERVER
    /** Its card can be taken off Home: nothing of it is on its way to the server any more. */
    fun canHide(emulatorId: String): Boolean = gone(emulatorId) && left(emulatorId) != Left.GOING
    /** The emulators that are looked for on this device: those looked after, and those whose sync the player turned off. */
    private fun knownIds(): List<String> = (store.chosenIds() + store.skippedIds()).distinct()
    /** The games an emulator had saves of when it went. */
    fun gamesLeft(emulatorId: String): Int = store.text("goneGames:$emulatorId")?.toIntOrNull() ?: 0

    /** The player takes the gray card off Home. Nothing is deleted, here or on the server; installed again, the emulator is back by itself. */
    fun hide(emulatorId: String) { if (canHide(emulatorId)) store.setFlag("hidden:$emulatorId", true) }

    /** Tests only: what Android says of an app: installed, not, or no answer. */
    @Volatile internal var presentForTest: ((String) -> Boolean?)? = null
    /** Tests only: what happens before the games of an emulator's page are read, such as a slow card. */
    @Volatile internal var pageReadForTest: (() -> Unit)? = null
    /** Whether an emulator is installed, in any of the versions that share its saves. Null when that cannot be told: one that is not known to be gone is here. */
    private fun installedNow(emulatorId: String): Boolean? {
        val family = Emulators.familyOf(emulatorId)
        val apps = Emulators.known.filter { Emulators.familyOf(it.id) == family }.flatMap { it.packages }.distinct()
        val said = presentForTest?.let { apps.map(it) } ?: apps.map { Emulators.present(context, it) }
        return if (said.any { it == true }) true else if (said.isEmpty() || said.any { it == null }) null else false
    }

    /**
     * Looks which of the emulators looked after are still installed. One is gone only when Android has said so twice, some time apart:
     * an update takes an app away for a moment, and no answer is no answer. True when one went or came back.
     */
    fun whoIsHere(now: Long = System.currentTimeMillis()): Boolean {
        var changed = false
        for (id in knownIds()) when (installedNow(id)) {
            true -> {
                store.setText("missing:$id", "")
                if (gone(id)) { cameBack(id); changed = true }
                installedHere().firstOrNull { it.emulator.id == id }?.let { found ->
                    if (store.text("label:$id") != found.label) store.setText("label:$id", found.label)
                    if (store.text("app:$id") != found.packageName) store.setText("app:$id", found.packageName)
                }
            }
            null -> store.setText("missing:$id", "")
            // One whose sync is off is known by having been seen here: an old choice about an app that is long gone brings no card.
            false -> if (!gone(id) && seenHere(id)) {
                val since = store.text("missing:$id")?.toLongOrNull()
                if (since == null || since > now) store.setText("missing:$id", now.toString()) else if (now - since >= GONE_AFTER) { went(id); changed = true }
            }
        }
        return changed
    }

    private fun seenHere(id: String): Boolean = store.chosen(id) == true || !store.text("app:$id").isNullOrEmpty()

    /** Android has said that an app was taken off this device, and that no other version is taking its place. True when that was an emulator looked after. */
    fun removed(packageName: String): Boolean {
        val ids = knownIds().filter { id -> !gone(id) && seenHere(id) && Emulators.known.any { packageName in it.packages && Emulators.familyOf(it.id) == Emulators.familyOf(id) } && installedNow(id) == false }
        ids.forEach(::went); return ids.isNotEmpty()
    }

    /** From here on nothing of it is shown, counted or asked, and nothing is written for it. What was last saved in it still goes up. */
    private fun went(id: String) {
        Diag.note("$id is not installed any more")
        val saves = savesOf(id).filter { it.state != GameState.NO_GAME }
        // With its sync off none of its saves is listed: how many games there were is known from what was kept of them.
        val games = if (skipped(id)) ledger.records().keys.filter { recordOf(id, it) }.map { it.substringAfter(':').substringBefore('@') } else saves.map(::gameOf)
        store.setText("goneGames:$id", games.distinct().size.toString())
        // What had not reached the server as it went, so that nothing is said to be there that did not get there: "?" where that was not known.
        // What counts is what the last look could see: its folder may have been deleted with it a moment ago, and that look still holds.
        val unknown = away || store.flag("passed:$id") || writePending(id) || id == RETROARCH && retroArchHeld != null || needsUnlock(id) || waiting(id) || trouble.containsKey(id)
        store.setText("owed:$id", (saves.filter { it.state !in THERE && it.state != GameState.WAITING_FOR_EMULATOR }.map { it.key } + listOfNotNull("?".takeIf { unknown })).joinToString("\n"))
        // Whether every last save of it was read: a file seen to be written since, or one that could not be read, is not among what the app kept.
        store.setFlag("owedRead:$id", !(store.flag("passed:$id") || writePending(id) || id == RETROARCH && retroArchHeld != null || needsUnlock(id) || given(id)?.let { locked(it) && !reachable(it) } == true ||
            waiting(id) || trouble.containsKey(id) || saves.any { it.state == GameState.WRITING }))
        store.setText("owedSent:$id", "")
        store.setText("owedStates:$id", stateList.value.filter { stateOwner(it) == id && it.path != null && it.romId != null && it.outcome in STATE_OWED && !it.waitsForEmulator }.joinToString("\n") { "${it.romId}/${it.slot}" })
        store.setText("left:$id", ""); store.setText("leftSaves:$id", ""); store.setFlag("leftRead:$id", false)
        store.setFlag("settled:$id", false); store.setFlag("hidden:$id", false); store.setFlag("gone:$id", true)
        if (skipped(id)) leftOff(id)
        record.left("its emulator is not installed any more") { it.emulator == id }
        trouble.remove(id)
        if (id == RETROARCH) { retroArchHeld = null; retroArchWants = null }
        state.update { now -> now.copy(statuses = now.statuses.filterNot { gone(ownedBy(it)) }) }
        stateList.value = stateList.value.filterNot { gone(stateOwner(it)) }
        // An app started anew shows what was last kept: nothing of it is among that either.
        runCatching { StatusCache.write(statusFile, state.value.statuses) }
    }

    /** Installed again: it is looked after as before, with its history, and what is missing comes from the server. */
    private fun cameBack(id: String) {
        Diag.note("$id is installed again")
        for (flag in listOf("gone:", "hidden:", "settled:", "leftRead:", "owedRead:")) store.setFlag(flag + id, false)
        for (text in listOf("missing:", "left:", "leftSaves:", "owed:", "owedSent:", "owedStates:")) store.setText(text + id, "")
    }

    /** Its sync was off: nothing goes up (PR-MATCH-5.11). Whether its saves are still here is looked at; what cannot be seen is not said to be. */
    private fun leftOff(id: String) {
        val folder = given(id)
        val here = folder != null && (if (locked(folder)) thereOf(listOf(folder))?.isNotEmpty() == true else runCatching { File(folder).walkTopDown().any { it.isFile } }.getOrDefault(false))
        store.setText("left:$id", (if (here) Left.DEVICE else Left.PART).name)
    }

    /**
     * After a look at the saves of the emulators that are gone; [read] are those whose saves could be read. One that waits for a choice waits
     * until its emulator is back, and one that fails is tried again at every look: neither is said to be on the server, and neither
     * keeps the card for good.
     */
    internal fun lastSavesOf(statuses: List<GameStatus>, read: Set<String>, seen: (String) -> Boolean = { true }) {
        for (id in store.chosenIds()) if (gone(id) && !store.flag("settled:$id") && seen(id)) {
            val mine = statuses.filter { ownedBy(it) == id }
            val owed = store.text("owed:$id").orEmpty().split('\n').filter { it.isNotEmpty() }
            // What went from the copy kept here is there as well; and with every save read before it went, nothing else is owed.
            val sent = store.text("owedSent:$id").orEmpty().split('\n').filter { it.isNotEmpty() }.toSet()
            val named = owed - "?"; val allSent = named.isNotEmpty() && sent.containsAll(named) && store.flag("owedRead:$id")
            val arrived = owed.all { key -> key in sent || key == "?" && allSent || mine.any { (key == "?" || it.key == key) && it.state in THERE } }
            val now = if (mine.any { it.state in STILL_TO_GO }) Left.GOING else if (!arrived || mine.any { it.needsUser || it.state == GameState.FAILED }) Left.PART else Left.SERVER
            store.setText("leftSaves:$id", now.name); store.setFlag("leftRead:$id", id in read || allSent)
        }
    }

    /**
     * The saves that went with an emulator's own storage, and that the app had read before: the copy it kept goes to the server by itself
     * (PR-MATCH-5). Only what was owed as the emulator went, and only what this look did not find in its place. Nothing is written here.
     */
    private fun sendOwed(roms: List<RemoteRom>, statuses: List<GameStatus>) {
        for (id in store.chosenIds()) if (gone(id) && !skipped(id) && !store.flag("settled:$id")) {
            val sent = store.text("owedSent:$id").orEmpty().split('\n').filter { it.isNotEmpty() }
            val owed = store.text("owed:$id").orEmpty().split('\n').filter { it.isNotEmpty() && it != "?" && it !in sent }
            val still = owed.filter { key -> statuses.none { it.key == key && it.state != GameState.WAITING_FOR_EMULATOR } }
            val now = still.filter { key ->
                runCatching {
                    val source = SaveSources.of(key.substringBefore(':'))
                    when {
                        id in CARD_EMULATORS -> cardRunner(cardGames(), id).sendOwed(key)
                        source != null -> sourceRunner(source, roms, null).sendOwed(key, stagingDir(source))
                        else -> savesRoot?.let { retroArch(roms, it).sendOwed(key, it) } == true
                    }
                }.onFailure { Diag.error("a last save of $id", it) }.getOrDefault(false)
            }
            if (now.isNotEmpty()) store.setText("owedSent:$id", (sent + now).joinToString("\n"))
        }
    }

    /** The same after a look at the save states, which follow the saves. Once everything is on the server it is not looked at any more. */
    internal fun lastStatesOf(states: List<io.github.anakin06labs.pixelrelay.core.StateStatus>, seen: (String) -> Boolean) {
        for (id in store.chosenIds()) if (gone(id) && !store.flag("settled:$id") && seen(id)) {
            val saves = Left.entries.firstOrNull { it.name == store.text("leftSaves:$id") } ?: continue
            val mine = if (statesOn) states.filter { stateOwner(it) == id && it.path != null && it.romId != null } else emptyList()
            val held = id == RETROARCH && (statesHeld || statesLost)
            val going = !held && mine.any { it.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.WAITING && it.waits == io.github.anakin06labs.pixelrelay.core.StateWait.WRITING }
            val owed = if (statesOn) store.text("owedStates:$id").orEmpty().split('\n').filter { it.isNotEmpty() } else emptyList()
            val part = statesOn && store.flag("passedStates:$id") || mine.any { it.outcome in STATE_OWED && !it.waitsForEmulator } || owed.any { one -> mine.none { "${it.romId}/${it.slot}" == one && it.outcome !in STATE_OWED } }
            val now = if (going || saves == Left.GOING) Left.GOING else if (part || saves == Left.PART) Left.PART else Left.SERVER
            store.setText("left:$id", now.name)
            if (now == Left.SERVER && store.flag("leftRead:$id")) store.setFlag("settled:$id", true)
        }
    }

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

    /** Whether the server's game list was ever read: without it nothing is known to be missing there. */
    internal fun knowsRoms(): Boolean = romCache.isFile

    /** The server's game list, or the copy kept from the last time it could be reached. */
    fun roms(): Pair<List<RemoteRom>, Boolean> = look.get()?.roms ?: askedRoms().also { look.get()?.roms = it }

    /** What the server said when its games were last asked for. */
    @Volatile private var listSaid = LookEnd.FINE

    private fun askedRoms(): Pair<List<RemoteRom>, Boolean> = try {
        val romm = client()
        romm.platforms().flatMap(romm::roms).also { runCatching { RomCache.write(romCache, it) } }.also { listSaid = LookEnd.FINE } to true
    } catch (error: Exception) {
        listSaid = LookEnd.of(error)
        // Being refused is not the same as being out of reach: the user has to reconnect.
        if (listSaid == LookEnd.REFUSED) throw error
        (RomCache.read(romCache) ?: throw error) to false
    }

    private var deviceNames: Map<String, String> = emptyMap()

    /** What this device is called: the name it has on the server, else its model. */
    fun thisDeviceName(): String = store.deviceId?.let { deviceNames[it] } ?: android.os.Build.MODEL

    /**
     * The games on this device as one emulator's saves are told to belong to them (PR-MATCH-2, PR-MATCH-4). While a games folder
     * cannot be read, that a game is not seen says nothing.
     */
    private fun seen(by: GamesHere): GamesHere = if (library.readWhole) by else io.github.anakin06labs.pixelrelay.core.GamesInPart(by)

    /** For an emulator that names its saves after the game's file. Null [systems] for one that plays any. */
    private fun byName(systems: (String) -> Boolean, choose: (List<LocalGame>, io.github.anakin06labs.pixelrelay.core.LocalSave) -> LocalGame? = { _, _ -> null }, inside: (LocalGame) -> List<String> = { emptyList() }): GamesHere =
        seen(io.github.anakin06labs.pixelrelay.core.GamesByName(library.onDevice?.filter { systems(it.system) }, library.ties, inside = inside, choose = choose))

    /** RetroArch's: its own list of what was played says which of two games of one name a save is of, and what is played from inside an archive. */
    private fun retroArchGames(played: List<Played> = RetroArchRecord.played(context), withGames: Boolean = besideGames, systems: (String) -> Boolean = { true }): GamesHere {
        val archives by lazy { codesOn("inside", null, library.onDevice.orEmpty().filter { it.fileName.endsWith(".zip", ignoreCase = true) }, ::namesInside).mapKeys { it.key.path } }
        val tree = besideTree()
        val files = io.github.anakin06labs.pixelrelay.core.PlayedFiles(library.onDevice.orEmpty().map { it.path })
        return byName(systems,
            choose = io.github.anakin06labs.pixelrelay.core.RetroArchChoice(played, if (withGames) { game -> tree.nameOf(File(game.path))?.substringBeforeLast('/', "") } else null).let { choice -> { games, save -> choice(games, save) } },
            inside = { game -> played.filter { it.inside != null && (if (files.knows(it)) io.github.anakin06labs.pixelrelay.core.PlayedFiles.same(it, game.path) else it.fileName.equals(game.fileName, ignoreCase = true)) }.map { it.inside!! } + archives[game.path].orEmpty() },
        )
    }

    /** The names of the games inside a .zip, without their endings. */
    private fun namesInside(file: File): List<String> = java.util.zip.ZipFile(io.github.anakin06labs.pixelrelay.core.OwnReads.of(file)).use { zip ->
        zip.entries().asSequence().filter { !it.isDirectory }.take(MAX_INSIDE).map { it.name.replace('\\', '/').substringAfterLast('/').substringBeforeLast('.') }.filter { it.isNotBlank() }.toList()
    }

    /**
     * For an emulator whose saves carry a code of their game: [games] are the files here by that code, and [codeOf] is a save's.
     * Two files of one code are two games with one save between them: it belongs to both, and is filed under one (PR-MATCH-2.6).
     */
    private fun byCode(games: Map<String, List<LocalGame>>, mine: (String) -> Boolean, codeOf: (io.github.anakin06labs.pixelrelay.core.LocalSave) -> String?): GamesHere {
        val standing = games.mapValues { (_, files) ->
            if (files.size == 1) files.single() else {
                val recorded = ledger.records().filter { (key, record) -> mine(key) && record.game != null }.values.sortedByDescending { it.syncedAtMillis }
                io.github.anakin06labs.pixelrelay.core.GamesByCode.standing(files, recorded.map { it.game!! }, library.ties)
            }
        }
        val paths = games.values.flatten().map { it.path }.toSet()
        val stands = standing.values.map { it.path }.toSet()
        val shared = mutableMapOf<String, Set<String>>()
        for (files in games.values) if (files.size > 1) for (one in files) shared[one.path] = shared[one.path].orEmpty() + files.map { it.path } - one.path
        for (path in paths) if (shared[path].isNullOrEmpty()) sharers.remove(path) else sharers[path] = shared.getValue(path).toList()
        return seen(io.github.anakin06labs.pixelrelay.core.GamesByCode(library.ties, { save -> codeOf(save)?.let { standing[it] } }, readable = library.onDevice != null, stands = { it.path !in paths || it.path in stands }, allOf = { save -> codeOf(save)?.let(games::get).orEmpty() }))
    }

    /** The files here that carry another's code, by that other one's path: their emulator keeps one save for them all (PR-MATCH-2.6). */
    private val sharers = java.util.concurrent.ConcurrentHashMap<String, List<String>>()
    private fun shared(status: GameStatus): GameStatus = status.game?.let(sharers::get).orEmpty().let { if (it == status.also) status else status.copy(also = it) }

    /** What one line of saves goes by: the bundle a save is in says its game's key. */
    private fun gamesOf(source: SaveSource, stage: io.github.anakin06labs.pixelrelay.core.BundleStaging?): GamesHere {
        val systems = { system: String -> source.platforms == null || system in source.platforms }
        // Named after its game: the key is the name of the game's file.
        if (source.gameFiles == ANY_FILE) return named(byName(systems)) { stage?.keyOfBundle(it) }
        val first = firstTitles(source)
        val games = mutableMapOf<String, MutableList<LocalGame>>()
        for ((game, keys) in codesOn(source.id, source.platforms, library.onDevice.orEmpty(), source.gameKeys)) for (key in keys) games.getOrPut(first[key] ?: key) { mutableListOf() }.let { if (game !in it) it += game }
        return byCode(games, { it.startsWith("${source.id}:") }) { save -> stage?.keyOfBundle(save.relativePath) }
    }

    /** The same games, asked about a save under the name [name] gives for its file. */
    private fun named(games: GamesHere, name: (String) -> String?): GamesHere = object : GamesHere {
        private fun of(save: io.github.anakin06labs.pixelrelay.core.LocalSave) = name(save.relativePath)?.let { save.copy(stem = it) } ?: save
        override fun owner(save: io.github.anakin06labs.pixelrelay.core.LocalSave) = games.owner(of(save))
        override fun fileOf(save: io.github.anakin06labs.pixelrelay.core.LocalSave) = games.fileOf(of(save))
        override fun sharing(save: io.github.anakin06labs.pixelrelay.core.LocalSave) = games.sharing(of(save))
        override fun here(rom: RemoteRom) = games.here(rom)
        override fun opens(rom: RemoteRom, place: io.github.anakin06labs.pixelrelay.core.LocalSave) = games.opens(rom, of(place))
    }

    /** The server's games whose files are here, as far as that is known without asking: for a question that must be quick. */
    private fun knownHere(): Set<Long> = library.onDevice.orEmpty().flatMap { listOf(it) + it.discs }.mapNotNull { (library.ties.known(it) as? io.github.anakin06labs.pixelrelay.core.Tie.Same)?.rom?.id }.toSet()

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
        }
        return io.github.anakin06labs.pixelrelay.core.Beside(line, { gamesListed[it] }, mayWrite = { !mayHold(RETROARCH_PACKAGES) }, log = activity::add, owed = object : io.github.anakin06labs.pixelrelay.core.Beside.Owed {
            override var paths: Set<String>
                get() = store.text("beside:owed").orEmpty().split('\n').filter { it.isNotEmpty() }.toSet()
                set(value) = store.setText("beside:owed", value.joinToString("\n"))
            override var coming: Set<String>
                get() = store.text("beside:coming").orEmpty().split('\n').filter { it.isNotEmpty() }.toSet()
                set(value) = store.setText("beside:coming", value.joinToString("\n"))
        }).also { besideFor = store.serverUrl to it }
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
        val cores = SaveSources.keptByTheirCore
        val roms = all.filterNot { io.github.anakin06labs.pixelrelay.core.Systems.canon(it.platform) in cores }
        val played = RetroArchRecord.played(context)
        val games = retroArchGames(played, systems = { it !in cores })
        return SyncRunner(
            ledger, roms, watched(RETROARCH, retroArchSaves(client()), all, "rom:"), games,
            mayWrite = { !mayHold(RETROARCH_PACKAGES) }, running = { runNow(RETROARCH_PACKAGES) }, startedIn = ::startedIn, began = { began(RETROARCH_PACKAGES) },
            log = activity::add, unanswered = ::unanswered, moved = movedOf(RETROARCH) { "rom:$it" },
            playsFrom = io.github.anakin06labs.pixelrelay.core.RetroArchPlaces(root, played, RetroArchRecord.sorting(context, closedAt),
                library.onDevice.orEmpty().filter { it.system !in cores }.flatMap { game -> (listOf(game) + game.discs).map { it.stem to it.system } },
                beside = if (besideGames) besideWhere(games) else null,
                files = library.onDevice.orEmpty().filter { it.system !in cores }.flatMap { game -> (listOf(game) + game.discs).map { it.path to it.system } }.toMap()),
            pausedNow = { store.pausedAll },
            // A folder below RetroArch's that is known to be another emulator's is that one's: not read as RetroArch's, and not written in (PR-FIND-1).
            anothers = { folder -> ownerOf(folder.path).let { it != null && it != RETROARCH } },
            timed = { Diag.times("retroarch: $it") },
            // RetroArch's many saves are not gone through to the end while another emulator's save waits (PR-SYNC-2).
            // RetroArch's part of a look at everything makes room for a save just written, and for what a person pressed.
            // What a person pressed is let past by every look, a save just written by a look at everything alone.
            giveWay = { if (wholeLook) makesWay() else presses.get() > 0 },
            only = onlyGame,
        )
    }

    // ---- whose a folder is (PR-FIND-1) ----

    /** The folders the user gave an emulator in Android's own picker and that hold what it keeps its saves in: folder to emulator. Read at a whole look. */
    @Volatile private var granted: Map<String, String> = emptyMap()

    private fun readGrants() {
        runCatching { linkGamesFolders() }.onFailure { Diag.error("the emulators' games folders", it) }
        granted = runCatching {
            installedHere().filter { it.emulator.id != RETROARCH }.flatMap { found ->
                val first = FirstRun.of(found.emulator.id)?.takeIf { it.anywhere } ?: return@flatMap emptyList()
                // What it does not say now stays as it was.
                grantedNow(listOf(found.packageName))?.mapNotNull(first::madeIn)?.map { it to found.emulator.id } ?: granted.filterValues { it == found.emulator.id }.toList()
            }.toMap()
        }.getOrDefault(granted)
    }

    /**
     * The folders the user gave the emulators for their games, in Android's own picker (PR-GAME-1.1): one that no linked folder
     * holds and that has games in it is linked too, so that its games are listed and are known while they are played. Each is
     * linked once: one the user removes stays removed. The emulator says which system a folder is for where its name does not,
     * when it plays only one.
     */
    private fun linkGamesFolders() {
        // Setup asks for the games folder: nothing is added behind the player before it is over.
        if (!store.setupDone) return
        fun inside(path: String, base: String) = path.equals(base, ignoreCase = true) || path.startsWith(base.trimEnd('/') + "/", ignoreCase = true)
        val apart = mutableSetOf<String>()
        for (found in installedHere()) for (folder in givenTo(listOf(found.packageName)).map { it.trimEnd('/') }) {
            val linked = library.linkedRoots.map { it.invariantSeparatorsPath }
            val offered = store.text(GAMES_GIVEN).orEmpty().split('\n')
            if (locked(folder) || linked.any { inside(folder, it) }) continue
            if (folder in offered) { apart += found.emulator.id; continue }
            if (linked.any { inside(it, folder) }) continue
            // An emulator is given its saves and BIOS folders in the same picker: nothing inside such a folder is a games folder, whatever is in it.
            if (generateSequence(File(folder)) { it.parentFile }.any { io.github.anakin06labs.pixelrelay.core.RomFolders.notForGames(it.name) } || homesOf(found.emulator.id).any { inside(folder, it) || inside(it, folder) }) continue
            val plays = found.emulator.plays
            // Its name says no system, and the emulator plays one alone: its games are that one's.
            val only = plays.singleOrNull()?.takeIf { io.github.anakin06labs.pixelrelay.core.RomFolders.score(File(folder)) == 0 && io.github.anakin06labs.pixelrelay.core.Systems.of(File(folder).name) == null }
            val games = io.github.anakin06labs.pixelrelay.core.RomFolders.shown(File(folder), only?.let { mapOf(File(folder).path to it) }.orEmpty())
            if (games.none { plays.isEmpty() || it.system in plays }) continue
            store.setText(GAMES_GIVEN, (offered.filter { it.isNotEmpty() } + folder).joinToString("\n"))
            only?.let { library.chooseConsole(File(folder).path, it) }
            library.addFolder(folder)
        }
        playsElsewhere = apart
        if (store.paired && store.firstSyncDone) findGamesFolders()
    }

    /**
     * The other games folders on this device (PR-GAME-1): the player may play from one the app was not told of, and not know it.
     * Android's record names those that any app was given, a front end as well as an emulator, and a look through the storage finds
     * those that hold folders named after consoles, with games in them. Each is linked once and said in Activity; one the player takes
     * out stays out. Nothing in it is moved or changed.
     */
    internal fun findGamesFolders() {
        if (!store.setupDone) return
        fun inside(path: String, base: String) = path.equals(base, ignoreCase = true) || path.startsWith(base.trimEnd('/') + "/", ignoreCase = true)
        val given = grantsForTest?.invoke(emptyList()) ?: if (!ProtectedAccess.paired(context)) emptyList()
            else runCatching { ProtectedAccess.withDevice(context) { adb -> Grants.given(adb.shell("dumpsys activity permissions").output, null) } }.getOrNull().orEmpty()
        // The storage is gone through as the app starts, and seldom after that.
        val now = System.currentTimeMillis()
        val seen = if (now - lookedForFoldersAt < LOOK_FOR_FOLDERS) emptyList() else { lookedForFoldersAt = now; runCatching { io.github.anakin06labs.pixelrelay.core.RomFolders.everywhere(Storage.roots()) }.getOrDefault(emptyList()).map { it.invariantSeparatorsPath } }
        for (folder in (given + seen).map { it.trimEnd('/') }.distinct()) {
            val linked = library.linkedRoots.map { it.invariantSeparatorsPath }; val offered = store.text(GAMES_GIVEN).orEmpty().split('\n')
            if (folder in offered || locked(folder) || linked.any { inside(folder, it) } || !io.github.anakin06labs.pixelrelay.core.RomFolders.holdsGames(File(folder))) continue
            if (generateSequence(File(folder)) { it.parentFile }.any { io.github.anakin06labs.pixelrelay.core.RomFolders.notForGames(it.name) } || SaveSources.all.map { it.emulator }.distinct().any { id -> homesOf(id).any { inside(folder, it) || inside(it, folder) } }) continue
            store.setText(GAMES_GIVEN, (offered.filter { it.isNotEmpty() } + folder).joinToString("\n"))
            // The app was told of one console's folder in it, and not of the others: the whole of it stands for that one from now on.
            library.addFolder(folder); linked.filter { inside(it, folder) }.forEach(library::removeFolder); activity.add(ActivityRows.folderAdded(folder))
        }
    }
    @Volatile internal var lookedForFoldersAt = 0L
    /** The emulators that were given a games folder the user took out of the app: a game started from there is not seen. */
    @Volatile private var playsElsewhere: Set<String> = emptySet()

    /**
     * Whose a folder is, by evidence alone: never by where it sits or by what it is called (PR-FIND-1). The one place that says so.
     * In order: inside an emulator's own app storage; the folder an emulator's own settings name (RetroArch's); the folder the
     * user gave an emulator in Android's picker; a folder an emulator was seen to save in, or was pointed at. Where one such
     * folder is inside another, the inner one counts: an emulator's own folder inside RetroArch's saves folder is its own.
     * Null when nothing says whose it is.
     */
    internal fun ownerOf(folder: String): String? {
        val path = folder.replace('\\', '/').trimEnd('/')
        OWN_STORAGE.find(path)?.groupValues?.get(1)?.let { app -> Emulators.known.firstOrNull { app in it.packages }?.let { return it.id } }
        fun holds(base: String) = base.replace('\\', '/').trimEnd('/').let { path.equals(it, ignoreCase = true) || path.startsWith("$it/", ignoreCase = true) }
        val claims = ArrayList<Pair<String, String>>()
        if (!besideGames && store.chosen(RETROARCH) == true) given(RETROARCH)?.let { claims += it to RETROARCH }
        // A place only pointed at, whose saves were not found below it yet, is not its folder: that says where to look, not whose it is.
        for (id in store.chosenIds()) if (id != RETROARCH && store.chosen(id) == true && !looking(id)) (homesOf(id) + gameHomes(id).values).forEach { claims += it to id }
        granted.forEach { (base, id) -> claims += base to id }
        return claims.filter { holds(it.first) }.maxByOrNull { it.first.trimEnd('/').length }?.second
    }

    /** True when RetroArch's settings say that it keeps each save beside its game (PR-FIND-2). */
    val besideGames: Boolean get() = store.text("ra:beside") == "1"

    /** True when they say so of its save states: a setting of its own (PR-STATE-2.4). */
    val statesBeside: Boolean get() = store.text("ra:states:beside") == "1"

    private fun besideTree() = io.github.anakin06labs.pixelrelay.core.BesideTree(library.linkedRoots)

    /** The folder a game here is in, as [besideTree] names it. */
    private fun besideWhere(games: GamesHere): (RemoteRom) -> io.github.anakin06labs.pixelrelay.core.GameAt? {
        val tree = besideTree()
        return { rom -> (games.here(rom) as? io.github.anakin06labs.pixelrelay.core.Where.Here)?.game?.path?.let(::File)?.let { file ->
            tree.nameOf(file)?.let { io.github.anakin06labs.pixelrelay.core.GameAt(it.substringBeforeLast('/', ""), file.parentFile?.name.orEmpty()) }
        } }
    }

    /** How RetroArch sorts saves into folders, by its own settings. */
    internal fun retroArchSorting() = RetroArchRecord.sorting(context, closedAt)

    /** Whether a folder is one another emulator than RetroArch is known to save in: it is that one's, wherever it is. */
    internal fun anothers(folder: File): Boolean = ownerOf(folder.path).let { it != null && it != RETROARCH }

    /** Every folder RetroArch's saves are in. */
    fun retroArchFolders(): List<String> = if (besideGames) library.romsRoots.map { it.path } else listOfNotNull(given(RETROARCH))

    /** True while the server is known to be away: that is said once, by the pass as a whole (PR-SYNC-4). */
    val away: Boolean get() = heard.away

    /** What the server said last. Everything the app does goes by this, at once; what it shows goes by [standing]. */
    @Volatile private var heard = standing
    /** Something in the look under way had no answer: that look does not end a break. */
    @Volatile private var broken = false

    /** Keeps what is shown calm (PR-SYNC-4.1, PR-SYNC-5.4 to 5.6). */
    internal val calm = (calmForTest ?: Calm { android.os.SystemClock.elapsedRealtime() }).also { calmForTest = null }.also { if (store.flag("silent")) it.wasAway() }

    /** What every page, Disko and the cards say of the server and of the app as a whole. */
    val standing: LookEnd get() = state.value.standing

    /**
     * The server that is known does not take this device: to the player it is not connected. That is over as soon as the device was approved. What it
     * said of the saves is not: they stand as after any break, and none is called synced before a whole look had every answer (PR-SYNC-5.1).
     */
    val refused: Boolean get() = standing == LookEnd.REFUSED && !accepted
    @Volatile private var accepted = false
    /** It was approved again, and the look that says how the saves stand is not over: what the server said before is not said any more. */
    val readmitted: Boolean get() = standing == LookEnd.REFUSED && accepted

    /** The server was asked, or the app tried: [end] is what came of it. */
    private fun hears(end: LookEnd) {
        heard = end
        when (end) {
            LookEnd.FINE -> return
            // Only the player can mend these: they are said at once.
            LookEnd.REFUSED, LookEnd.NO_FILES -> { broken = true; if (end == LookEnd.REFUSED) accepted = false; shows(end) }
            else -> { broken = true; val first = calm.silent(); if (calm.away) shows(end) else if (first) silentNews(); planShown() }
        }
    }

    /** A whole look has had every answer: that ends a break, and nothing else does. */
    private fun hearsAll() { calm.answered(); shows(LookEnd.FINE) }

    private fun shows(end: LookEnd) {
        val was = standing; if (was == end) return
        state.update { it.copy(standing = end) }; store.setFlag("silent", end.away && end != LookEnd.REFUSED)
        if (end != LookEnd.FINE && was == LookEnd.FINE) { if (end == LookEnd.NO_ANSWER || end == LookEnd.SERVER_ERROR || end == LookEnd.REFUSED) activity.add(saidOf(end)); awayNews() }
    }

    /** Told when a break begins: the server is asked again soon, long before it is said to be away. */
    @Volatile var silentNews: () -> Unit = {}
    /** The screen went off, or came on. */
    fun screen(on: Boolean) { calm.screen(on); if (on) again() }
    /** Whether a break goes on that is not said yet. */
    /** Every question of the last whole look had its answer, and none since went without. */
    val reached: Boolean get() = heard == LookEnd.FINE && standing == LookEnd.FINE && !broken
    /** Asks the server one small question. True when it answers. Not for the main thread. */
    fun answers(): Boolean { io.github.anakin06labs.pixelrelay.core.Reach.forget(); return runCatching { client().platforms() }.isSuccess }
    val inBreak: Boolean get() = heard != LookEnd.FINE && standing == LookEnd.FINE

    private val timer = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { Thread(it, "calm").apply { isDaemon = true } }
    /** Something that is shown changes by itself after a while: a break that lasts, a move that is over sooner than it may be shown. */
    @Volatile private var planned = 0L
    private fun planShown() {
        val at = calm.next() ?: return
        if (planned in 1..at && planned > calm.now()) return
        planned = at
        timer.schedule({ planned = 0; again() }, (at - calm.now()).coerceAtLeast(1) + 5, java.util.concurrent.TimeUnit.MILLISECONDS)
    }
    /** Everything that is shown is worked out anew. */
    internal fun again() { calm.tick(); if (calm.away && heard != LookEnd.FINE) shows(heard); state.update { it.copy(drawn = it.drawn + 1) }; planShown() }

    private fun awayWords() = when (standing) { LookEnd.REFUSED -> if (readmitted) CHECKING else "Connect to the server again"; LookEnd.FAILED, LookEnd.NO_FILES -> standing.words; else -> AWAY }
    private fun awaySays() = if (readmitted) Light.Say.CHECKING else if (standing == LookEnd.REFUSED) Light.Say.REFUSED else Light.Say.AWAY

    // ---- how a save stands: decided in one place (PR-SYNC-5.3) ----

    /** The saves the player has just decided about, each with whether this device's goes up. Until the decision is carried out they are on their way (PR-SAFE-2). */
    private val picked = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    private fun pickOf(status: GameStatus) = status.source.orEmpty() + "|" + status.key
    /** Whether the player has decided about this save, and that is being carried out. */
    fun decided(status: GameStatus): Boolean = picked.containsKey(pickOf(status))
    /** A save as it is shown: one the player has decided about waits for them no longer. */
    fun shownAs(status: GameStatus): GameStatus = if (status.needsUser && decided(status)) status.copy(state = GameState.WAITING_FOR_SERVER) else status
    /** The saves that wait for the player's decision. */
    fun toDecide(): List<GameStatus> = state.value.needUser.filterNot(::decided)

    /** Carries out what the player decided about a save: shown on its way from now on, and as it stands once [work] is over, however it ends. */
    internal fun <T> deciding(status: GameStatus, up: Boolean, begun: () -> Unit, work: () -> T): T {
        val one = pickOf(status); picked[one] = up; calm.pressed(calmKey(status), Verdict(Stand.MOVING, if (up) Because.UPLOADING else Because.DOWNLOADING)); again()
        try { begun(); return work() } finally { picked.remove(one); again() }
    }

    /** How a save stands now, as every place shows it. Null for one that says nothing: no save yet, or of no game the server has. */
    fun standOf(status: GameStatus): Verdict? {
        val owner = ownedBy(status)
        picked[pickOf(status)]?.let { up -> return calm.show(calmKey(status), Verdict(Stand.MOVING, if (up) Because.UPLOADING else Because.DOWNLOADING)).also { planShown() } }
        // It went up in the look under way, and nothing was written since: the server has it, before the look is over.
        val there = !status.needsUser && justSent[Emulators.familyOf(owner) + "/" + romIdOf(status)]?.let { it >= (wroteIn[Emulators.familyOf(owner)] ?: 0L) } == true
        val now = if (there && status.state in STILL_GOING) status.copy(state = GameState.SENT)
            // Found while it was paused, which is over: it is being checked until the look that follows has reached it (PR-SYNC-1.4).
            else if (resumed(status)) status.copy(state = GameState.WRITING) else status
        val so = Standing.of(now, Known(library.flow.value.loading, !unplaced(owner), status.seen ?: trusted(owner), !trouble.containsKey(owner) && !outOfReach(owner) && standing != LookEnd.NO_FILES, standing != LookEnd.FINE, !there && written(status, owner), if (there) null else onItsWayNow(owner, romIdOf(status)))) ?: return null
        return calm.show(calmKey(status), so).also { planShown() }
    }

    private fun resumed(status: GameStatus): Boolean = status.state == GameState.PAUSED && !store.pausedAll && !skipped(ownedBy(status))
    private fun calmKey(status: GameStatus) = "save " + status.key + " " + status.source.orEmpty()
    private fun calmKey(one: io.github.anakin06labs.pixelrelay.core.StateStatus) = "state " + stateOwner(one) + " " + one.romId + "/" + one.slot

    /** The same for a save state. */
    fun standOf(one: io.github.anakin06labs.pixelrelay.core.StateStatus): Verdict? {
        val owner = stateOwner(one)
        val so = Standing.of(one, Known(false, !unplaced(owner), true, !statesLost(owner) && standing != LookEnd.NO_FILES, standing != LookEnd.FINE)) ?: return null
        return calm.show(calmKey(one), so).also { planShown() }
    }

    /** An emulator as a whole: the one of its saves and save states that matters most. Null with none that says anything. */
    fun standOf(emulatorId: String): Verdict? = Standing.together(everySaveOf(emulatorId).mapNotNull(::standOf) + (if (statesOn) stateList.value.filter { stateOwner(it) == emulatorId && it.romId != null }.mapNotNull(::standOf) else emptyList()))
        // Written, and nothing it is known for: its first save.
        ?: Verdict(Stand.MOVING, Because.WRITTEN).takeIf { writePending(emulatorId) } ?: Verdict(Stand.NOT_SYNCED, Because.UNPLACED).takeIf { unplaced(emulatorId) }

    /** When the app was last opened with emulators it is not told anything of: what was last found of them says nothing until they were looked at (PR-SYNC-5.1). */
    @Volatile private var unwatchedSince = 0L
    /**
     * The emulators whose saves Android tells the app nothing of, while it is not told either which app is in front: without Usage access
     * nothing says that one was played, and only the regular look comes to it.
     */
    internal fun unseenEmulators(): Set<String> = if (Foreground.frontForTest != null || Foreground.allowed(context)) emptySet() else store.chosenIds().filter { !skipped(it) && !needsUnlock(it) && unwatched(it).isNotEmpty() }.toSet()

    /** How often the files of such an emulator were asked for. For the notes and the tests. */
    @Volatile internal var unseenAsked = 0
    private val unseenTimes = java.util.concurrent.ConcurrentHashMap<String, Map<String, Long>>()
    /**
     * Those of them that have written a save or a save state since they were looked at, told by the times of their files alone (PR-SYNC-2).
     * One behind the unlock is asked only while the connection stands: nothing is switched on for it.
     */
    fun changedUnseen(): Set<String> {
        if (!store.setupDone || !store.paired || store.pausedAll) return emptySet()
        val stands by lazy { ProtectedAccess.standing(context) }
        return unseenEmulators().filter { id ->
            if (unwatched(id).any(::locked) && (saidAway || !stands)) return@filter false
            unseenAsked++
            val now = runCatching { behindUnlock(id) }.getOrNull() ?: return@filter false
            val before = unseenTimes.put(id, now); val seen = lookedAtFor[Emulators.familyOf(id)] ?: 0L
            now.any { (path, at) -> before?.get(path) != at && at + 1_000 > seen && !io.github.anakin06labs.pixelrelay.core.OwnWrites.has(path, at) }
        }.toSet()
    }

    /** The app was opened: those emulators are looked at now, and are not called synced before that look is over (PR-SYNC-2, PR-SYNC-5.1). */
    fun appOpened() {
        if (!store.setupDone || !store.paired || store.pausedAll) return
        val now = System.currentTimeMillis()
        // Gone to and fro between the app and Android's settings: looked at a moment ago.
        val unseen = unseenEmulators().filter { now - (lookedAtFor[Emulators.familyOf(it)] ?: 0L) > OPENED_AGAIN }.toSet().ifEmpty { return }
        unwatchedSince = now; writesNow.value++
        kotlin.concurrent.thread(name = "opened", isDaemon = true) { runCatching { sync("the app was opened", unseen) }.onFailure { Diag.error("the look as the app was opened", it) }
            // Whatever came of it: what it found, or why it could not look, is said now, and nothing is checked any more.
            if (unwatchedSince == now) { unwatchedSince = 0; writesNow.value++ }
        }
    }

    /** The save as it is here is not on the server: written since it was last read, or waiting to go up. One whose game is not known says nothing. */
    fun onlyHere(status: GameStatus): Boolean = written(status, ownedBy(status)) || status.state == GameState.WRITING || status.state == GameState.FAILED || status.state == GameState.WAITING_FOR_SERVER && !status.uncompared
    /** Whether this save was written since it was last read. Where nothing says which of an emulator's saves it was, none of them is called synced. */
    private fun written(status: GameStatus, owner: String): Boolean {
        if (unwatchedSince.let { it > 0 && it > (lookedAtFor[Emulators.familyOf(owner)] ?: 0L) } && owner in unseenEmulators()) return true
        if (!writePending(owner)) return false
        val family = Emulators.familyOf(owner); val seenTo = lookedAtFor[family] ?: 0L
        val names = writtenNow.entries.filter { it.key.first == family && it.value > seenTo }.map { it.key.second }
        val mine = everySaveOf(owner); val name = status.path?.substringAfterLast('/')
        if (names.isNotEmpty() && mine.any { it.path?.substringAfterLast('/') in names }) return name in names
        val game = playing(owner)?.let { key -> library.flow.value.games.firstOrNull { it.key == key }?.rom?.id }
        if (game != null && mine.any { romIdOf(it) == game }) return romIdOf(status) == game
        return true
    }
    /** Whether a save of this game goes up now, or comes down; null for neither. */
    private fun onItsWayNow(emulatorId: String, romId: Long?): Boolean? = movingSave.value?.takeIf { it.emulator == Emulators.familyOf(emulatorId) && it.romId == romId }?.up

    /** The server the record's numbers of games are of. */
    /** The server as the files name it, which may be shared: never by its address (PR-PROJECT-1.8). The address is kept apart, for Activity's row. */
    private fun named(): String = serverTag.let { tag -> store.setText("server:$tag", store.serverUrl.orEmpty()); NAMED + tag }

    private val serverTag: String get() = Integer.toHexString(store.serverUrl.orEmpty().hashCode())

    /** What an event of the record is about, by its identifiers (PR-SCREEN-2): the game by the server's number of it, and the emulator. */
    internal fun about(rom: Long?, emulator: String? = null, from: String = ""): String = ActivityRows.About(rom, emulator, if (rom == null) "" else serverTag, from).text()

    /** Notes the saves of one emulator that moved, each with its game. */
    private fun movedOf(emulatorId: String, /** The key of its game's save, where what is said to have come down is in its place by then. */ inPlace: ((Long) -> String)? = null): (String, Long) -> Unit = { said, rom ->
        if (inPlace != null && "save downloaded" in said) record.placed(inPlace(rom))
        // A save that came down says which device it was made on, where the server told.
        activity.add(said, about(rom, emulatorId, if ("save downloaded" in said) cameFrom[rom]?.takeIf { it != store.deviceId }?.let { id -> deviceNames[id] ?: store.text("device:$id") }.orEmpty() else ""))
    }

    /** The record, without what is about the games of another server than the one this device is connected to. */
    fun activityHere(): List<io.github.anakin06labs.pixelrelay.core.ActivityLog.Record> = serverTag.let { tag -> activity.records().filter { one -> ActivityRows.About.read(one.about)?.let { it.rom == null || it.server == tag } ?: true } }
        // The file has no server's address in it; the row has, as it is known here.
        .map { one -> SERVER_NAMED.find(one.said)?.let { store.text("server:" + it.groupValues[1]) }?.ifEmpty { null }?.let { url -> one.copy(said = one.said.replace(SERVER_NAMED, Regex.escapeReplacement(url))) } ?: one }

    /** One emulator's part of a look could not ask the server. That is said once, for all of them, and only when it lasts (PR-SYNC-4.1). */
    private fun unanswered(error: Throwable) { Diag.detail("the server's saves could not be listed: ${error.message}") }

    /** What the report says of a look that did not go through. */
    private fun saidOf(end: LookEnd): String = when (end) { LookEnd.NO_ANSWER, LookEnd.SERVER_ERROR, LookEnd.FINE -> OFFLINE; else -> end.words }

    private val savesCopy get() = File(context.filesDir, "mirror/saves")

    /**
     * RetroArch's saves folder as files this app can open: the folder itself, or, for one inside app
     * storage, the working copy that is brought up to date before each look and put back after it.
     */
    val savesRoot: File? get() = store.savesFolder?.takeIf { chosen(RETROARCH) }?.let { if (besideGames || locked(it)) savesCopy else File(it) }

    /** RetroArch's own save files, as far down as it sorts them: what the working copy of a locked folder holds. */
    private fun isSaveFile(path: String) = path.count { it == '/' } <= SaveScanner.MAX_DEPTH && (SaveScanner.SAVE_EXTENSIONS + io.github.anakin06labs.pixelrelay.core.Beside.ENDINGS).any { path.endsWith(it, ignoreCase = true) }

    /**
     * Does [work] on a folder of RetroArch's. One that is an ordinary folder is worked on as it is. One
     * inside app storage is reached through the unlock: its working copy is brought up to date first and,
     * when [write] is set, what changed in the copy is put back afterward.
     * @throws SavesFolderUnavailable when the folder is locked and cannot be reached right now.
     */
    private fun <T> inFolder(folder: String?, copy: File, wanted: (String) -> Boolean, write: Boolean, apart: io.github.anakin06labs.pixelrelay.core.SaveTree? = null, played: (List<String>) -> Unit = {}, work: () -> T): T {
        if (apart == null && (folder == null || !locked(folder))) return work()
        val tree = apart ?: treeAt(folder!!) ?: throw SavesFolderUnavailable("its folder is locked by Android")
        val mirror = io.github.anakin06labs.pixelrelay.core.MirrorFolder(tree, copy, wanted)
        try { mirror.pull() } catch (error: Exception) { throw SavesFolderUnavailable("its folder cannot be reached right now") }
        val early = mirror.left.toList()
        played(early)
        try { return work() } finally {
            // What could not be put back now is put back before the next look, see MirrorFolder.
            if (write) runCatching { mirror.push(); played(mirror.left.drop(early.size)) }.onFailure { activity.add("RetroArch: a save could not be returned to its folder (${plainly(it)}). It will be tried again.") }
        }
    }

    private fun <T> inSaves(write: Boolean, work: () -> T): T {
        retroArchPlayed = emptySet()
        return inFolder(store.savesFolder, savesCopy, ::isSaveFile, write, besideTree().takeIf { besideGames }, { places ->
            retroArchPlayed = places.toSet()
            playedMeanwhile(places) { it.startsWith("rom:") }
        }, work)
    }

    /** RetroArch's saves that it wrote itself while this app was putting one there, in the last look or decision. */
    private var retroArchPlayed: Set<String> = emptySet()

    /**
     * The emulator wrote these saves while a newer one was about to be put in their place: they were left as they are. What was
     * agreed about them before holds again, so the next look holds the two against each other (PR-SAFE-1, PR-SAFE-2).
     */
    private fun playedMeanwhile(places: Collection<String>, mine: (String) -> Boolean) {
        if (places.isEmpty()) return
        settling = true
        for ((key, record) in ledger.records()) if (!record.isCard && mine(key) && record.sourcePath in places) ledger.notPlaced(key)
    }

    private fun GameStatus.unless(played: Collection<String>) = if (path in played) copy(state = GameState.WRITING, detail = "The save is still being written.") else this

    /**
     * Whether a newer save file must wait for its emulator: only while that emulator is the app on screen,
     * where a game may be running with its save in memory. The moment it is not, the save is put in place,
     * so a save follows the player to this device without the emulator having to be shut down. If a game
     * left open in the background is then gone back to and saves its old progress over the new save, that
     * is caught as a clash and both are kept. Nothing is known without usage access, and nothing waits.
     * For an emulator that is not installed nothing is put in place at all (PR-MATCH-5.5).
     * The same for every emulator that keeps save files.
     */
    fun mayHold(packages: Set<String>): Boolean = Foreground.onScreen(context, packages) || goneApp(packages)

    /**
     * Whether a memory card must wait for its emulator. A card is one file a running emulator keeps open,
     * so replacing it under a live emulator would lose whatever that emulator saved next: it waits for as
     * long as the emulator's process is there. That is known exactly once the device is unlocked; until
     * then it is taken from what was last on screen, with ten minutes' allowance. Where neither can tell,
     * the emulator may be running, and the card is left alone (PR-CARD-3): see [cannotTell].
     */
    private fun cardHeld(packageName: String): Boolean {
        if (goneApp(setOf(packageName))) return true
        runningAnswer(packageName)?.let { return Running.hasScreen(packageName, it) }
        Foreground.frontForTest?.let { return it() == packageName }
        return !Foreground.allowed(context) || Foreground.mayBeRunning(context, setOf(packageName))
    }

    /** Whether nothing says if an emulator is running: no Unlock and no Usage access. No memory card is replaced then, and the user is told what is missing. */
    private fun cannotTell(): Boolean = Foreground.frontForTest == null && !ProtectedAccess.paired(context) && !Foreground.allowed(context)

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
    /** The emulator whose save a record is of, by the record's own key. */
    private fun ownerOfKey(key: String): String = if ('@' in key) key.substringAfterLast('@') else SaveSources.emulatorOf(key.substringBefore(':')) ?: RETROARCH

    /** A look read a save made here that it did not know. */
    private fun noticed(key: String, title: String?, data: ByteArray) {
        val id = ownerOfKey(key); noticedIn[Emulators.familyOf(id)] = System.currentTimeMillis()
        record.step(Step.NOTICED, id, key, title ?: key, io.github.anakin06labs.pixelrelay.core.Recorder.tie(RommClient.md5(data)), "${data.size} bytes")
    }
    private val noticedIn = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** The files seen to be written that no look has seen to yet, by emulator and name, with when: said once until then. */
    private val writtenNow = java.util.concurrent.ConcurrentHashMap<Pair<String, String>, Long>()
    private fun written(id: String, name: String, at: Long = System.currentTimeMillis()) { if (writtenNow.putIfAbsent(Emulators.familyOf(id) to name, at) == null) record.step(Step.WRITTEN, id, "file:$name", name) }

    /** A look that began at [began] has seen to these emulators: a file written before it in which it found no new save is said to be that. */
    private fun writtenSeen(families: Set<String>, began: Long) {
        for ((one, at) in writtenNow) if (one.first in families && at <= began) {
            writtenNow.remove(one)
            if ((noticedIn[one.first] ?: 0L) < at) record.step(Step.UNSEEN, one.first, "file:" + one.second, one.second)
        }
    }

    /** What goes to the server and comes from it, written down as it happens. [md5] is known before a save goes, and [told] says what the server made of it. */
    private fun <T> onRecord(up: Boolean, id: String, key: String, title: String, md5: String, told: (T) -> Pair<Step, String>, move: () -> T): T {
        fun step(step: Step, tie: String, why: String = "") = record.step(step, id, key, title, tie, why)
        if (up) step(Step.SENT, md5.take(8))
        val done = try { move() } catch (error: Exception) { step(Step.STOPPED, md5.take(8), Diag.scrub("${if (up) "sending" else "fetching"}: ${error.javaClass.simpleName}" + ((error as? RommException)?.let { " ${it.code}" } ?: "") + ": ${error.message}")); throw error }
        told(done).let { (step, tie) -> if (step == Step.STOPPED) step(step, md5.take(8), tie) else step(step, tie) }
        return done
    }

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
     * @param ask false when the app followed RetroArch by itself (PR-FIND-2): sync then goes on without a plan. A
     * save that differs is still asked about, as with nothing recorded neither side is taken for the newer.
     */
    private fun settleFolderChange(ask: Boolean = true) {
        val moved = store.moved
        if (moved.isEmpty()) return
        for (id in moved) { ledger.forgetServer(places = true) { key -> recordOf(id, key) }; record.left("its saves folder was changed") { it.emulator == id && !it.key.startsWith(STATE_KEY) } }
        if (RETROARCH in moved) savesCopy.deleteRecursively()
        // What was said of the saves in the old folder is not true of the new one.
        val left = moved.map { id -> { status: GameStatus -> library.saveOwner(Entry(status.platform.orEmpty(), status.title, null, status)) == id } }
        state.value = state.value.copy(statuses = state.value.statuses.filterNot { status -> left.any { it(status) } })
        store.moved = emptySet()
        // No plan (PR-FIND-2, PR-SYNC-1): with nothing recorded, a save that differs from the server's is a clash, and nothing is overwritten.
        if (ask && !saidMoves.containsAll(moved)) activity.add("A saves folder changed. Its saves are compared with your server again, and one that differs is asked about.")
        saidMoves.removeAll(moved)
    }

    // ---- RetroArch's folders, as its own settings name them (PR-FIND-2) ----

    /** Why RetroArch cannot be synced although a folder was given: the folder it saves to now cannot be used. Null when it can be. */
    @Volatile var retroArchHeld: String? = null
        private set
    /** The folder RetroArch's settings name that is not there. Null when there is none. */
    @Volatile var retroArchWants: String? = null
        private set
    @Volatile private var statesHeld = false
    /** RetroArch's save states alone are held: its settings do not say where they are, or the folder they name is not there (PR-STATE-2.3). */
    private var statesLost: Boolean
        get() = store.text("ra:states:lost") == "1" // Kept: a look at the states alone, the first after a restart, holds them too.
        set(value) { if (value != statesLost) store.setText("ra:states:lost", if (value) "1" else "") }
    /** Whether an emulator's save states wait for the player to say where they are. Its saves sync as ever. */
    fun statesLost(emulatorId: String): Boolean = emulatorId == RETROARCH && statesLost && statesOn && chosen(RETROARCH) && !skipped(RETROARCH) && retroArchHeld == null

    /** True when the folder is taken from RetroArch's own settings, so there is nothing to choose here. */
    fun followed(states: Boolean): Boolean = !store.text(if (states) "ra:states" else "ra:saves").isNullOrEmpty()

    /** The folder RetroArch's settings name, when it is there to be used. For showing it when RetroArch is being added. */
    fun retroArchFolder(states: Boolean): String? =
        RetroArchRecord.folders(context, closedAt)?.let { if (states) it.states else savesOf(it) }?.let(::tidyPath)?.takeIf(::there)

    /** The saves folder RetroArch's settings stand for: beside the games, the games folder. */
    private fun savesOf(said: io.github.anakin06labs.pixelrelay.core.SaveFolders): String? = if (said.besideGames) library.linkedRoots.firstOrNull()?.path else said.saves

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
        if (gone(RETROARCH)) return
        var held: String? = null; var wants: String? = null; var states = false; var statesAway = false; var turned = false
        if (chosen(RETROARCH)) {
            val said = RetroArchRecord.folders(context, closedAt)
            val installed = RetroArchRecord.installedAt(context)
            if (said == null) {
                // Never readable on this device: the folder the user gave is all there is to go by.
                if (installed != null && (followed(false) || followed(true))) held = "RetroArch cannot sync: its settings cannot be read"
            } else {
                val saves = savesOf(said)?.let(::tidyPath)
                val beside = said.besideGames && saves != null
                if (beside != besideGames) {
                    store.setText("ra:beside", if (beside) "1" else "")
                    // The same folder, looked at another way, holds other saves: it counts as moved.
                    if (saves != null && store.savesFolder?.let { sameFolder(it, saves) } == true) { store.moved = store.moved + RETROARCH; settleFolderChange(ask = false) }
                }
                if (!follow(false, saves, store.savesFolder)) { held = "RetroArch cannot sync: its saves folder cannot be reached"; wants = saves }
                val now = store.text("src:states")
                if (said.states != null) store.setText("ra:states:chosen", "")
                if (said.statesBeside != statesBeside) {
                    // No look at states goes by one half of the change: they are held until all of it is known.
                    turned = true; statesHeld = true
                    store.setText("ra:states:beside", if (said.statesBeside) "1" else "")
                }
                val reached = follow(true, (if (said.statesBeside) library.linkedRoots.firstOrNull()?.path else said.states)?.let(::tidyPath), now)
                // With the games, there is no folder to choose: they wait for the games folder.
                states = !reached && !said.statesBeside; statesAway = !reached
                // Not named by the settings: the folder of before is a guess, and only the one the player chose is not (PR-STATE-2.3).
                if (said.statesUnnamed && (now == null || store.text("ra:states:chosen") != now)) states = true
            }
        }
        retroArchWants = wants; statesHeld = states || statesAway || held != null; statesLost = states; retroArchHeld = held
        // What was recorded of the states in the former place says nothing of the new one: none is taken for deleted there.
        if (turned) { stateWorker.execute { runCatching { stateLedger.forgetServer() } }; syncStatesSoon(setOf(RETROARCH)) }
    }

    /** Moves to one folder RetroArch names. False when it names another than the app has and that one is not there. */
    private fun follow(states: Boolean, said: String?, now: String?): Boolean {
        val key = if (states) "ra:states" else "ra:saves"
        // Its save states are looked after as its saves are: from the first look, where its settings say (PR-STATE-2, PR-FIND-1).
        if (now == null) { if (states && said != null && there(said)) { store.setText(key, said); giveStates(said) }; return true }
        val before = store.text(key).orEmpty()
        if (said == null) { if (before.isNotEmpty()) store.setText(key, ""); return true }
        if (!sameFolder(now, said)) {
            if (!there(said)) return false
            if (states) giveStates(said) else {
                // Raised before the folder moves, as in [give]. A plan made for the old folder is let go of.
                store.moved = store.moved + RETROARCH
                store.savesFolder = said
                settleFolderChange(ask = false)
            }
            activity.add("RetroArch: " + (if (states) "save states" else "saves") + " folder is now $said, as its settings say (before: $now).", about(null, RETROARCH))
        }
        if (before != said) store.setText(key, said)
        return true
    }

    // ---- whether a save was seen from the last time an emulator was opened (PR-FIND-7) ----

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

    /** The player chose its save folder (PR-FIND-7): what was counted before that is not said of the folder chosen, the same one or another. */
    fun useChosen(id: String) { setUse("given", id, System.currentTimeMillis()); setUse("missing", id, 0); setUse("count", id, 0); setUse("counted", id, 0) }

    /** When the newest save in an emulator's folder was changed. Zero when there is none; null when the folder cannot be read now. */
    private fun newestSave(id: String): Long? = runCatching {
        when (id) {
            RETROARCH -> given(id)?.takeIf { !locked(it) }?.let(::File)?.takeIf { it.isDirectory }?.let { root -> SaveScanner.scan(root).saves.maxOfOrNull { it.file.lastModified() } ?: 0 }
            in CARD_EMULATORS -> cardEmulators().firstOrNull { it.emulator.id == id }?.let(::cardsOf)?.let { cards -> cards.mapNotNull { it.stat()?.second }.maxOrNull() ?: 0 }
            else -> SaveSources.under(id).mapNotNull { source -> source.tree(this)?.files()?.filterKeys { source.keyOf(it) != null }?.values?.maxOrNull() ?: 0 }.maxOrNull()
        }
    }.getOrNull()

    /**
     * Compares, for each added emulator, when it was last opened with its newest save. Nothing else is done about it. It can mean reading an
     * emulator's folder through the unlock: a look at some emulators alone asks this of those alone, for its result waits for it (PR-SYNC-2.2).
     */
    private fun lookAtUse(only: Set<String>? = null) {
        val seen = Foreground.openings(context)
        store.text("use:known").let { before -> val now = if (seen == null) "0" else "1"; if (before != now) store.setText("use:known", now) }
        for (id in (SaveSources.all.map { it.emulator } + CARD_EMULATORS + RETROARCH).distinct()) {
            if (!chosen(id) || only != null && Emulators.familyOf(id) !in only) continue
            if (id == RETROARCH && followed(states = false)) { setUse("missing", id, 0); continue }
            val apps = if (id == RETROARCH) RETROARCH_PACKAGES else Emulators.known.firstOrNull { it.id == id }?.packages.orEmpty().toSet()
            val times = seen?.at?.filterKeys { it in apps }?.values?.flatten().orEmpty()
            val opened = maxOf(use("opened", id), times.maxOrNull() ?: 0)
            setUse("opened", id, opened)
            // The folder is read only when there is something to find out: it can mean going through the unlock.
            if (seen == null || use("saved", id) == 0L || use("saved", id) < opened) setUse("saved", id, newestSave(id) ?: continue)
            setUse("missing", id, if (seen != null && io.github.anakin06labs.pixelrelay.core.LastSave.missing(opened, maxOf(use("saved", id), use("aside", id)), use("given", id), seen.front in apps)) 1 else 0)
            if (seen == null) continue
            val streak = io.github.anakin06labs.pixelrelay.core.LastSave.streak(streakOf(id), times, maxOf(use("saved", id), use("aside", id)), use("given", id), seen.front in apps, flagHours * 3_600_000L)
            setUse("count", id, streak.count.toLong()); setUse("counted", id, streak.lastAt)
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

    /** Tests only: whether this device is unlocked. */
    @Volatile internal var unlockedForTest: Boolean? = null
    private fun unlocked(): Boolean = unlockedForTest ?: ProtectedAccess.paired(context)

    /**
     * An emulator whose saves cannot be seen, however often one is made, before the user has done Unlock once (PR-SETUP-2): its
     * saves are in app storage, or it is RetroArch, whose settings are there and say where its saves are.
     */
    fun needsUnlock(emulatorId: String): Boolean = !unlocked() && Emulators.synced(emulatorId) && !skipped(emulatorId) && when {
        chosen(emulatorId) && !waiting(emulatorId) -> given(emulatorId)?.let(::locked) == true
        // Its place was pointed at by hand: that is where it is looked for.
        store.flag("pointed:$emulatorId") -> store.text("root:$emulatorId").orEmpty().split('\n').any(::locked)
        emulatorId == RETROARCH -> !RetroArchRecord.readable(context)
        // One that saves in either kind of folder was used, and nothing of it is in the ordinary ones: it saves where the lock is.
        else -> keepsInAppStorage(emulatorId) || store.flag("behind:$emulatorId")
    }

    @Volatile internal var pairedForTest: Boolean? = null

    /**
     * Whether a folder can be reached right now, wherever it is. App storage is within reach once Unlock was done, and only
     * while a connection to this device opens: after a restart it does not until Wi-Fi has been on once (PR-SYNC-5).
     */
    fun reachable(folder: String): Boolean = if (locked(folder)) (pairedForTest ?: ProtectedAccess.paired(context)) && !ProtectedAccess.shut else File(folder).isDirectory

    /**
     * Whether an emulator's saves cannot be got at right now: its folder is gone, or the card it is on was taken out. How they
     * stood at the last look says nothing any more, so nothing of it is called synced (PR-SCREEN-3, PR-SYNC-5).
     */
    fun outOfReach(emulatorId: String): Boolean = chosen(emulatorId) && !skipped(emulatorId) && !waiting(emulatorId) && !unplaced(emulatorId) &&
        ((emulatorId == RETROARCH && retroArchHeld != null) || given(emulatorId)?.let { !reachable(it) } == true)

    /**
     * The emulators whose saves the last look could not see to, each with what is said of it. How they stood before says
     * nothing any more, so nothing of them is called synced until a look goes well again (PR-SCREEN-3, PR-SYNC-5).
     */
    private val trouble = java.util.concurrent.ConcurrentHashMap<String, TileSay>()

    /** What went wrong with one emulator's saves. A server that does not answer is not its trouble: that is said for all of them at once. */
    private fun inTrouble(id: String, error: Throwable) {
        if (error is io.github.anakin06labs.pixelrelay.core.CardUnreadable) trouble[id] = TileSay.TROUBLE else if (error is SavesFolderUnavailable) trouble[id] = TileSay.UNREACHABLE else if (!away && error !is RommException && error !is java.io.IOException) trouble[id] = TileSay.TROUBLE
    }

    /** Turns an emulator off (PR-FIND-6): the app stops looking after it. Its folder and its saves are left exactly as they are. */
    fun remove(emulatorId: String, label: String) {
        store.setChosen(emulatorId, false); store.setFlag("skip:$emulatorId", true)
        if (emulatorId == RETROARCH) { store.setText("ra:saves", ""); store.setText("ra:states", "") }
        setUse("missing", emulatorId, 0)
        activity.add("$label is off.", about(null, emulatorId))
        record.left("its sync was switched off") { it.emulator == emulatorId }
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
     * Takes a folder for an emulator and adds it. [byHand] is a place the user pointed at (PR-FIND-1): its saves are
     * looked for below it, and it is trusted only once a save is seen written (PR-SYNC-5). Otherwise the app found the
     * emulator's saves in that folder itself (PR-FIND-1).
     */
    fun give(emulatorId: String, folder: String, label: String, byHand: Boolean = true) {
        val before = given(emulatorId)
        // Raised before the folder moves, so no pass can look at the new folder with the old records.
        if (before != null && before != folder) store.moved = store.moved + emulatorId
        if (emulatorId == RETROARCH) store.savesFolder = folder else store.setText("src:$emulatorId", folder)
        // What was seen of the old folder is not said of this one.
        if (before != folder || store.chosen(emulatorId) != true) { setUse("given", emulatorId, System.currentTimeMillis()); setUse("saved", emulatorId, 0); setUse("missing", emulatorId, 0) }
        if (store.chosen(emulatorId) != true) { store.setChosen(emulatorId, true); activity.add("$label added.") }
        // A folder the player chose is a row of Activity (PR-SCREEN-2).
        if (byHand && before != folder) activity.add(ActivityRows.chosen(label, folder), about(null, emulatorId))
        store.setFlag("skip:$emulatorId", false)
        // Where it saves is known now, by what was found or by the player.
        store.setFlag("again:$emulatorId", false)
        // Another folder has yet to be seen written to by its emulator, and what was found of the old one is not true of it.
        if (before != folder) { store.setFlag("live:$emulatorId", false); store.setFlag("alone:$emulatorId", false); store.setFlag("base:$emulatorId", false) }
        if (before != folder) forgetHomes(emulatorId)
        // Its save states lie beside its saves, and go with them, unless they were given a folder of their own.
        if (before != null && before != folder && emulatorId != RETROARCH && store.text("src:states:$emulatorId").isNullOrEmpty())
            StateLines.of(emulatorId)?.let { line -> stateWorker.execute { runCatching { io.github.anakin06labs.pixelrelay.core.StateLedger(stateBook(line)).moved() } } }
        // The place pointed at may be anywhere above the saves (PR-FIND-1): they are looked for below it, at the next look.
        if (emulatorId != RETROARCH) {
            store.setText("several:$emulatorId", "")
            if (byHand) {
                store.setText("root:$emulatorId", folder); store.setFlag("pointed:$emulatorId", true)
                store.setFlag("look:$emulatorId", layoutOf(emulatorId) != null); due(emulatorId, 0)
            } else { store.setFlag("pointed:$emulatorId", false); store.setFlag("look:$emulatorId", false) }
        }
    }

    // ---- emulators the app could look after and does not (PR-FIND-1) ----

    /** The user turned this emulator off, see [remove]: it is not looked for or synced. Turning it on again, or giving it a folder, takes that back. */
    fun skipped(emulatorId: String): Boolean = store.flag("skip:$emulatorId")

    /** Turns an emulator that was off on again: its saves are looked for at once (PR-FIND-1). */
    fun turnOn(emulatorId: String, label: String) {
        store.setFlag("skip:$emulatorId", false)
        // It goes on in the folder it had, while that is still there. One that never had one is looked for.
        if (given(emulatorId)?.let(::reachable) == true) store.setChosen(emulatorId, true) else { store.undecide(emulatorId); due(emulatorId, 0) }
        activity.add("$label is on.", about(null, emulatorId))
        kotlin.concurrent.thread(name = "pixelrelay-turn-on") { sync("turned on") }
    }

    // ---- how the save stands, over an open emulator (PR-DISKO-1) ----

    /** How the save of the game being played stands: what Disko shows over an emulator, and what he says when pressed. */
    data class Light(
        val kind: Kind, val title: String, val line: String,
        /** What [line] says, as a kind: what is shown and what a press does goes by it. */
        val say: Say,
        /** When this save last synced, where that is known. */
        val syncedAt: Long? = null,
        val press: Press? = null,
        /** The page [press] opens, or that a press on the words opens. */
        val page: String? = null,
        /** The game this is about; null while it is not known, and [title] is then the emulator's. */
        val game: String? = null,
        /** The game being played is missing on the server: nothing else is said of it (PR-DISKO-1.4). */
        val missing: Boolean = false,
        /** The saves of the game being played cannot be synced: nothing else is said of it either (PR-FIND-8). */
        val unsupported: Boolean = false,
    ) {
        /** Nothing of a save is said, shown or found while this game is played. */
        val silent: Boolean get() = missing || unsupported
        enum class Kind { SAFE, UP, DOWN, WAITING, NEEDS }
        enum class Say {
            SYNCED, /** There is no save yet. */ NO_SAVE, FOUND, CHECKING, MOVING, /** A newer save, or a newer save state, waits to be loaded. */ NEWER,
            /** When it was last saved is all that is known. */ LAST_SAVE, STATE_NOT_SYNCED, FAILED, /** Two saves, or one that is held. */ DECISION,
            OFF, PAUSED, /** The server says nothing. */ AWAY, REFUSED, MISSING, UNSUPPORTED, NOT_IN_GAMES, NOT_KNOWN,
            /** The server has a save, and where the emulator saves is not known yet. */ THERE_ALREADY, /** Anything else that keeps its saves from being synced. */ OTHER,
        }
        companion object {
            const val OFF = "Sync is off"
            /** The emulator has written a save, and it has not left yet (PR-DISKO-1.9). */
            const val FOUND = "Save found"
            const val MISSING = "Not on your server"
            const val UNSUPPORTED = "Not supported"
            /** The game being played is in a folder the player took out of the app. */
            const val NOT_IN_GAMES = "Not in your games folders"
            /** A game runs, and which one it is has not been told by anything yet. */
            const val UNKNOWN_GAME = "Unknown game"
            const val NO_SAVE_SEEN = "No save seen yet"
            const val LAST_SAVE = "Last save: "
            const val NOT_KNOWN = "Game not recognized"
        }
        enum class Press(val word: String) { LOAD("Restart"), REVIEW("Review"), OPEN("Open"), RESUME("Resume") }
    }

    /**
     * Whether the folder an emulator was given is the one it saves in: known only once the app has seen a save
     * there change after it had agreed with the server, which is the emulator's doing and nobody else's. A folder
     * that holds saves and is never written to is a copy. RetroArch's folder, followed from its own settings, is
     * its own by that.
     */
    fun live(emulatorId: String): Boolean = store.flag("live:$emulatorId") || (emulatorId == RETROARCH && followed(states = false))

    /**
     * Whether an emulator's folder is trusted (PR-SYNC-5): the app found its saves alone in it by looking, saw the
     * emulator write there, or, for RetroArch, its own settings name it. A place pointed at by hand is not,
     * until a save is seen there.
     */
    fun trusted(emulatorId: String): Boolean = live(emulatorId) || (store.flag("alone:$emulatorId") && !store.flag("pointed:$emulatorId"))

    /** Whether a save is called synced now. */
    fun calledSynced(status: GameStatus): Boolean = standOf(status)?.stand == Stand.SYNCED

    // ---- the folders an emulator was seen to save in (PR-FIND-2) ----

    /** Every folder an emulator was seen to save in: its own first. One that was removed is left out; one that only cannot be reached now is not. */
    fun homesOf(emulatorId: String): List<String> {
        val own = given(emulatorId) ?: return emptyList()
        val more = store.text("homes:$emulatorId").orEmpty().split('\n').filter { it.isNotEmpty() && !sameFolder(it, own) }
        return listOf(own) + more.filter { locked(it) || File(it).isDirectory || Storage.roots().none { root -> it.startsWith(root.path + "/") && root.isDirectory } }
    }

    /**
     * The folders that were picked, inside an emulator, for one game each: the game's save by its name on every device, and the
     * folder (PR-FIND-2). One that was removed is left out; one whose storage is only out of reach now is not.
     */
    fun gameHomes(emulatorId: String): Map<String, String> =
        store.text("gamehomes:$emulatorId").orEmpty().split('\n').mapNotNull { row -> row.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }
            .filter { (_, folder) -> locked(folder) || File(folder).isDirectory || Storage.roots().none { root -> folder.startsWith(root.path + "/") && root.isDirectory } }.toMap()

    private fun addGameHome(emulatorId: String, key: String, folder: String) =
        store.setText("gamehomes:$emulatorId", (gameHomes(emulatorId) + (key to folder)).entries.joinToString("\n") { it.key + "\t" + it.value })

    /**
     * A folder that the emulator wrote in while one game was being played, with the file beside it that this emulator keeps beside
     * every save folder: it is that game's save, picked inside the emulator, whatever the folder is called and wherever it is
     * (PR-FIND-2). Tied by what was seen, never by a name: no game known to be played, more than one such folder, or a game with
     * more than one save, and nothing is tied. True when a folder was taken.
     */
    private fun pickedFolder(id: String, label: String, written: Collection<String>): Boolean {
        val source = SaveSources.under(id).firstOrNull() ?: return false
        val ending = source.beside ?: return false
        val game = playing(id) ?: run { Diag.detail("$id: a folder with its mark was written in, and no game is known to have been played"); return false }
        val key = keysOf(source).filterValues { it.key == game }.keys.singleOrNull() ?: run { Diag.detail("$id: $game was played, and which save is its own is not known"); return false }
        val known = homesOf(id) + gameHomes(id).values
        val folders = written.mapNotNull { path ->
            generateSequence(File(path).parentFile) { it.parentFile }.take(4).firstOrNull { File(it.path + ending).exists() }?.invariantSeparatorsPath
        }.distinct().filter { folder ->
            // Its own mark beside the folder, and its game being played as it was written, say more than where the folder lies: one
            // inside the folder RetroArch names for its saves is still this emulator's. Another emulator's own storage never is.
            known.none { sameFolder(it, folder) || folder.startsWith("$it/") } && OWN_STORAGE.find(folder)?.groupValues?.get(1).let { app -> app == null || Emulators.known.firstOrNull { app in it.packages }?.let { Emulators.familyOf(it.id) == Emulators.familyOf(id) } != false }
        }
        // The emulator's own layout already knows a folder named after the game: only one under another name is tied here.
        val folder = folders.filter { source.finder(File(it).name + "/x") == null }.singleOrNull() ?: run { Diag.detail("$id: ${folders.size} folders with its mark were written in while $game was played: none taken"); return false }
        addGameHome(id, key, folder)
        homeBook(source.id).use(key, folder)
        val title = library.flow.value.games.firstOrNull { it.key == game }?.title ?: label
        activity.add("$label: the save of $title is in ${shortPlace(folder)}, where the game saved it. It is synced from there.")
        return true
    }

    /**
     * A folder that was picked for one game inside an emulator before this app came (PR-FIND-2.6), and whose game is not known: Android's own
     * record says that it was given to the emulator, the emulator keeps its mark beside it, and it holds a save. [mark]: since when, by that
     * mark. [left]: the game it was picked for saves in the emulator's own folder again.
     */
    internal data class Picked(val folder: String, val mark: Long, val left: Boolean = false)
    internal fun pickedOf(id: String): List<Picked> {
        val known = homesOf(id) + gameHomes(id).values
        return store.text("picked:$id").orEmpty().split('\n').mapNotNull { row -> row.split('\t').takeIf { it.size == 3 }?.let { Picked(it[0], it[1].toLongOrNull() ?: 0L, it[2] == "1") } }
            .filter { one -> known.none { sameFolder(it, one.folder) || one.folder.startsWith("$it/") } }
    }
    private fun notePicked(id: String, all: List<Picked>) = store.setText("picked:$id", all.joinToString("\n") { it.folder + "\t" + it.mark + "\t" + if (it.left) "1" else "0" })

    /** Looks which folders were picked for one game each. True when one is there that was not known. What Android does not say now stays as it was. */
    private fun lookForPicked(id: String, packages: List<String>): Boolean {
        val source = SaveSources.under(id).firstOrNull() ?: return false; val ending = source.beside ?: return false
        if (!chosen(id) || skipped(id) || waiting(id)) return false
        val given = grantedNow(packages) ?: return false
        val before = store.text("picked:$id").orEmpty(); val were = pickedOf(id).associateBy { it.folder }
        val now = given.map { it.trimEnd('/') }.distinct().filter { !locked(it) && source.finder(File(it).name + "/x") == null }.mapNotNull { folder ->
            val mark = File(folder + ending).takeIf { it.exists() }?.lastModified() ?: return@mapNotNull null
            if (File(folder).walkTopDown().maxDepth(4).none { it.isFile }) return@mapNotNull null
            were[folder]?.let { it.copy(mark = minOf(it.mark, mark)) } ?: Picked(folder, mark)
        }
        notePicked(id, now)
        return pickedOf(id).any { it.folder !in were } || before.isNotEmpty() && now.isEmpty()
    }

    /** The content of these folders as it was when no game was found for it: asked about again once it is another. */
    private val nobodys = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * Whose the picked folders are, by what is in them and nothing else (PR-FIND-2.6): the save there is one of the versions known of exactly
     * one game, here or on the server. From then on it is that game's folder, and a save that differs from the server's is asked about.
     */
    private fun tiePicked(source: SaveSource) {
        val id = source.emulator; if (source.beside == null || onlyGame != null) return
        val open = pickedOf(id).filterNot { it.left }.ifEmpty { return }
        // What its own files say of the games that were saved there since a folder was picked. Only in app storage nobody else writes.
        val own = given(id); val homes = source.tree(this) as? io.github.anakin06labs.pixelrelay.core.HomesTree ?: return
        if (own != null && locked(own)) homes.wroteAfter(open.minOf { it.mark }, own)
        val titles = firstTitles(source); val tied = gameHomes(id).keys
        val games = keysOf(source).filterKeys { (titles[it] ?: it) == it && it !in tied }
        val found = mutableMapOf<String, MutableList<Picked>>()
        for (one in open) {
            val tree = source.treeIn(this, one.folder) ?: continue; val files = runCatching { tree.files() }.getOrNull()?.ifEmpty { null } ?: continue
            val stamp = files.toSortedMap().toString() + games.keys.sorted(); if (nobodys[one.folder] == stamp) continue
            val data = runCatching { files.keys.associateWith(tree::read) }.getOrNull() ?: continue
            if (data.values.all { io.github.anakin06labs.pixelrelay.core.Suspicion.hasNoData(it) }) { nobodys[one.folder] = stamp; continue }
            val bundles = games.keys.associateWith { key -> io.github.anakin06labs.pixelrelay.core.SaveBundle.pack(data.mapKeys { "$key/${it.key}" }) }
            var asked = true
            val whose = bundles.filter { (key, bundle) ->
                // One answer missing, and nothing is tied now: the others are not asked for.
                if (!asked) return@filter false
                // As a look ties them: the list of games may not have been put together yet, at the first look of all.
                val tie = games.getValue(key).local?.let { library.ties.of(it) }; if (tie == null || tie == io.github.anakin06labs.pixelrelay.core.Tie.Unknown) asked = false
                val rom = (tie as? io.github.anakin06labs.pixelrelay.core.Tie.Same)?.rom?.id ?: return@filter false
                ledger.knows("${source.id}:$rom", bundle) || runCatching { client().allVersions(rom, deviceNames, store.deviceId) }.onFailure { asked = false }.getOrDefault(emptyList()).any { it.md5.equals(io.github.anakin06labs.pixelrelay.core.RommClient.md5(bundle), ignoreCase = true) }
            }.keys
            // Without every answer it is not known that no other game has it.
            if (!asked) continue
            whose.singleOrNull()?.let { found.getOrPut(it) { mutableListOf() } += one } ?: run { nobodys[one.folder] = stamp; Diag.detail("$id: a folder picked for one game holds a save of ${whose.size} known games") }
        }
        for ((key, folders) in found) {
            // Picked twice: which of the two it is now is not known before it saves.
            val one = folders.singleOrNull() ?: continue
            if (homes.sawAt(key) > maxOf(one.mark, newestIn(one.folder))) { notePicked(id, pickedOf(id).map { if (it.folder == one.folder) it.copy(left = true) else it }); continue }
            addGameHome(id, key, one.folder); homeBook(source.id).use(key, one.folder)
            // A save of its own, not the next version of the one in the emulator's folder: what differs is asked about.
            store.setText("apart:${source.id}", (store.text("apart:${source.id}").orEmpty().split('\n').filter { it.isNotEmpty() } + key).distinct().joinToString("\n"))
            activity.add("${Emulators.nameOf(id)}: the save of ${games.getValue(key).title} is in ${shortPlace(one.folder)}, where the game saved it. It is synced from there.")
        }
    }
    private fun newestIn(folder: String): Long = File(folder).walkTopDown().maxDepth(4).filter { it.isFile }.maxOfOrNull { it.lastModified() } ?: 0L

    /** Whether a game may be the one that a folder of an unknown game was picked for: it was not seen to be saved in the emulator's own since. */
    private fun mayBePicked(source: SaveSource, homes: io.github.anakin06labs.pixelrelay.core.HomesTree, key: String): Boolean =
        source.beside != null && key !in gameHomes(source.emulator) && pickedOf(source.emulator).any { !it.left && homes.sawAt(key) <= it.mark }

    private fun addHome(emulatorId: String, folder: String) = store.setText("homes:$emulatorId", (homesOf(emulatorId).drop(1) + folder).distinct().joinToString("\n"))

    private val homeBooks = java.util.concurrent.ConcurrentHashMap<String, io.github.anakin06labs.pixelrelay.core.HomeBook>()
    internal fun homeBook(sourceId: String) = homeBooks.getOrPut(sourceId) { io.github.anakin06labs.pixelrelay.core.HomeBook(File(context.filesDir, "homes-$sourceId.txt")) }
    private fun forgetHomes(emulatorId: String) { store.setText("homes:$emulatorId", ""); SaveSources.under(emulatorId).forEach { homeBook(it.id).clear() } }

    /** From when until when an emulator was last open, as it was noted: until 0 while it is. */
    private fun opened(emulatorId: String): Pair<Long, Long>? = store.text("open:$emulatorId")?.split('\t')?.mapNotNull { it.toLongOrNull() }?.takeIf { it.size == 2 }?.let { it[0] to it[1] }

    /** When an emulator was last open: until now, while it is. Null when that was not seen. It ends where another is opened: what is written from then on may be that one's. */
    private fun session(emulatorId: String): LongRange? = opened(emulatorId)
        // What it writes as it is left comes a moment after. A card keeps the time of a file to two seconds.
        ?.let { (from, to) -> from..minOf(if (to == 0L) Long.MAX_VALUE else to + 10_000, nextOpened(emulatorId)?.minus(2_000) ?: Long.MAX_VALUE) }

    /** An emulator that came to the front, or was left, at a moment. */
    private class Front(val at: Long, val id: String, val opened: Boolean)
    /** What was in front one after the other, the newest last. Kept over an end of this app. */
    private fun fronts(): List<Front> = store.text("fronts").orEmpty().split('\n').mapNotNull { line -> line.split('\t').takeIf { it.size == 3 }?.let { Front(it[0].toLongOrNull() ?: return@mapNotNull null, it[1], it[2] == "1") } }
    @Synchronized private fun noteFronts(vararg new: Front) = store.setText("fronts", (fronts() + new).takeLast(40).joinToString("\n") { "${it.at}\t${it.id}\t" + if (it.opened) "1" else "0" })
    /** An emulator that was open from [openedAt] has been left. Told a second time of the same use, it was left when it was told first. */
    private fun noteLeft(id: String, openedAt: Long, now: Long) {
        val last = fronts().lastOrNull { it.id == id }
        when { last?.opened == true -> noteFronts(Front(now, id, false)); last == null || last.at < openedAt -> noteFronts(Front(openedAt, id, true), Front(now, id, false)) }
    }
    /** When another emulator was opened after this one was. Null while none was. */
    private fun nextOpened(id: String): Long? = fronts().let { all -> all.indexOfLast { it.opened && it.id == id }.takeIf { it >= 0 }?.let { at -> all.drop(at + 1).firstOrNull { it.opened && it.id != id }?.at } }
    /** The emulator before this one, and when it was left. Null for none. */
    private fun leftBefore(id: String): Front? = fronts().let { all -> all.indexOfLast { it.opened && it.id == id }.takeIf { it >= 0 }?.let { at -> all.take(at).lastOrNull { !it.opened && it.id != id } } }
    /** Whether an emulator names its saves as this file is: it may have written it as it was finishing. */
    private fun namesSo(id: String, path: String): Boolean = if (id == RETROARCH) io.github.anakin06labs.pixelrelay.core.SaveScanner.SAVE_EXTENSIONS.any { path.endsWith(it, ignoreCase = true) }
        else layoutOf(id)?.let { count -> runCatching { io.github.anakin06labs.pixelrelay.core.SaveFinder.find(listOf(path.replace('\\', '/').trim('/')), count).isNotEmpty() }.getOrDefault(true) } ?: true

    /**
     * Of the files that were written, those an emulator wrote itself (PR-FIND-2, PR-SAFE-1): the one place that says so. A file counts while that
     * emulator was open and no other was, or still finishing; the moments after it was left count until the next one is opened. A file in which
     * another's save is followed is never this one's, whichever the two are and whenever it was written, unless the player pointed at the folder.
     */
    private fun ownWork(id: String, files: Map<String, Long>, dated: (String) -> Boolean = { true }): Map<String, Long> {
        val open = session(id); val last = leftBefore(id); val theirs = if (store.flag("pointed:$id")) { _ -> false } else followedByAnother(id)
        return files.filter { (path, at) -> (!dated(path) || (open == null || at in open) && !(last != null && at < last.at + 10_000 && namesSo(last.id, path))) && !theirs(path) }
    }

    /**
     * Tells of a file, by its whole path, whether another emulator's save is followed in it: by that one's records, and never by the
     * folder alone, as several emulators may save beside the games (PR-FIND-1).
     */
    internal fun followedByAnother(id: String): (String) -> Boolean {
        val retro by lazy { if (id == RETROARCH) emptySet() else retroArchs }
        val cards by lazy { ledger.records().filter { (key, record) -> record.isCard && !key.endsWith("@$id") }.mapNotNull { it.value.sourcePath?.let(::plainPath) }.toSet() }
        fun of(one: String) = SaveSources.under(one).map { it to homesOf(one).map(::plainPath) }
        val others by lazy { store.chosenIds().filter { it != id && it != RETROARCH && store.chosen(it) == true && !looking(it) }.flatMap(::of) }
        val own by lazy { of(id) }
        // RetroArch's are asked for only of a file that lies where its saves are.
        val base = if (besideGames) null else (given(RETROARCH) ?: savesRoot?.path)?.let(::plainPath)
        fun List<Pair<SaveSource, List<String>>>.have(path: String, plain: String) =
            any { (source, homes) -> homes.any { home -> plain.startsWith("$home/") && follows(source, home, path.replace('\\', '/').trim('/').drop(home.length + 1)) } }
        return { path -> plainPath(path).let { plain ->
            // One that both follow already, as an earlier version left them, stays with both: neither may lose it.
            (base == null || plain.startsWith("$base/")) && plain in retro || plain in cards || others.have(path, plain) && !own.have(path, plain)
        } }
    }

    /** Whether an emulator's save is followed in this file of one of its folders: one of a game that has a record, read from there. */
    private fun follows(source: SaveSource, home: String, below: String): Boolean {
        val key = nameOf(source, below) ?: return false
        if (homeBook(source.id).mainOf(key)?.let { plainPath(it) != home } == true) return false
        val game = runCatching { keysOf(source)[key]?.rom?.id }.getOrNull()
        return game != null && ledger.look("${source.id}:$game")?.sourcePath != null || recordsOf(source, key).any { it.substringAfter(':').toLongOrNull() != null }
    }
    /** What an emulator's save goes by, from its file as it lies in the folder. */
    private fun nameOf(source: SaveSource, below: String): String? = runCatching { source.named(listOf(below))(below)?.let(source.finder) ?: source.finder(below) }.getOrNull()
    /** The records of an emulator's saves that go by this name. */
    private fun recordsOf(source: SaveSource, name: String): List<String> =
        ledger.records().filter { (key, record) -> key.startsWith(source.id + ":") && record.sourcePath?.substringBeforeLast('.') == name }.keys.toList()

    private fun plainPath(path: String) = path.replace('\\', '/').trim('/').lowercase()
    /** The files RetroArch's saves are followed in, by its own records. */
    private val retroArchs: Set<String> get() {
        val beside = if (besideGames) besideTree() else null; val base = given(RETROARCH) ?: savesRoot?.path
        if (store.chosen(RETROARCH) != true || beside == null && base == null) return emptySet()
        return ledger.records().filter { (key, record) -> !record.isCard && (':' !in key || key.startsWith("rom:") && '@' !in key) }
            .mapNotNull { (_, record) -> record.sourcePath?.let { runCatching { beside?.at(it) ?: File(base!!, it) }.getOrNull() }?.takeIf { it.isFile }?.let { plainPath(it.path) } }.toSet()
    }

    /**
     * Whether an emulator's saves may be looked after in a folder: not in one RetroArch's saves are followed in, as all in it would be
     * taken from RetroArch. A folder of its own inside RetroArch's is its own. One the player pointed at is taken at their word.
     */
    private fun mayLiveIn(id: String, folder: String): Boolean = store.flag("pointed:$id") || !holdsRetroArchs(folder)
    // Beside the games, one folder has the saves of several emulators.
    private fun holdsRetroArchs(folder: String, theirs: Set<String> = retroArchs): Boolean = !besideGames && plainPath(folder).let { base -> theirs.any { it.startsWith("$base/") } }

    /**
     * A folder of RetroArch's that was taken for another emulator's is RetroArch's again, before anything is compared: nothing in it is
     * moved or written. Where it was the emulator's only one, its saves are looked for anew (PR-FIND-1).
     */
    private fun giveBack() {
        if (!besideGames) retroArchs.ifEmpty { null }?.let(::giveBack)
        for (id in store.chosenIds()) if (id != RETROARCH && store.chosen(id) == true) SaveSources.under(id).forEach(::letGoOfTheirs)
    }

    /** What an emulator's saves in these folders go by. Null when one of the folders cannot be read now: what is not known is not gone. */
    private fun namesIn(source: SaveSource, folders: List<String>): Set<String>? =
        folders.flatMap { folder -> (runCatching { treeAt(folder)?.files()?.keys }.getOrNull() ?: return null).mapNotNull { path -> nameOf(source, path) } }.toSet()

    /**
     * What was recorded of a save that was seen in a folder of RetroArch's alone is none of the emulator's saves: it is not missed, and not put
     * back anywhere. Told only once every folder of its own can be read, and until then nothing is let go of.
     */
    private fun letGoOfTheirs(source: SaveSource) {
        val seen = store.text("notits:${source.id}")?.split('\n')?.filter { it.isNotEmpty() }?.ifEmpty { null } ?: return
        val own = namesIn(source, homesOf(source.emulator).ifEmpty { return }) ?: return
        for (name in seen - own) for (key in recordsOf(source, name)) ledger.edit(key) { it.sourcePath = null; it.uploadedHash = null; it.syncedMd5 = null; it.pending = null; it.held = null; it.conflict = null }
        store.setText("notits:${source.id}", "")
    }

    private fun giveBack(theirs: Set<String>) {
        for (id in store.chosenIds()) {
            if (id == RETROARCH || store.chosen(id) != true || store.flag("pointed:$id")) continue
            val homes = homesOf(id); val wrong = homes.filter { holdsRetroArchs(it, theirs) }.ifEmpty { null } ?: continue
            Diag.now("$id: ${wrong.joinToString { shortPlace(it) }} is RetroArch's, and is let go of")
            val kept = homes.drop(1) - wrong.toSet()
            for (source in SaveSources.under(id)) {
                val seen = namesIn(source, wrong).orEmpty() + store.text("notits:${source.id}").orEmpty().split('\n')
                store.setText("notits:${source.id}", seen.filter { it.isNotEmpty() }.distinct().joinToString("\n"))
                wrong.forEach(homeBook(source.id)::leave)
            }
            if (homes.first() !in wrong) { store.setText("homes:$id", kept.joinToString("\n")); continue }
            store.moved = store.moved + id
            if (kept.isNotEmpty()) { store.setText("src:$id", kept.first()); store.setText("homes:$id", kept.drop(1).joinToString("\n")) }
            else { store.setText("src:$id", ""); store.setText("homes:$id", ""); store.undecide(id); due(id, 0) }
        }
    }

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

    internal fun ownedBy(status: GameStatus) = library.saveOwner(Entry(status.platform.orEmpty(), status.title, null, status))

    /**
     * Whether everything of one emulator is in sync (PR-DISKO-1): its folder is its own, every game it has a save for
     * is on the server and agrees with it, nothing is waiting, failed or wants a decision, and the same holds for
     * its save states where the app syncs them. One game short of that and it is not so.
     */
    fun allInSync(emulatorId: String): Boolean {
        if (!chosen(emulatorId) || !trusted(emulatorId) || looking(emulatorId) || severalPlaces(emulatorId).isNotEmpty()) return false
        if (standing != LookEnd.FINE || outOfReach(emulatorId) || statesLost(emulatorId) || trouble.containsKey(emulatorId)) return false
        return standOf(emulatorId).let { it == null || it.stand == Stand.SYNCED }
    }

    /** Whether a game of this emulator has several saves here of which none is known to be the one in use. */
    private fun untold(emulatorId: String) = standOf(emulatorId)?.because == Because.UNTOLD

    /** Which game is being played (PR-DISKO-1). */
    val play = io.github.anakin06labs.pixelrelay.core.GameInPlay()

    /** When the emulator in front was opened. A game read a moment before that was read for it. */
    @Volatile private var openedAt = 0L
    /** The emulator in front, and each one that was: what ran it, and the game it was playing (PR-DISKO-1). */
    @Volatile private var openIs: InstalledEmulator? = null
    /** An emulator is on the screen now, on whichever of them. Where Android does not say (no Usage access), only this app being looked at says that none is. */
    val emulatorOpen: Boolean get() = if (Foreground.frontForTest != null || Foreground.allowed(context)) Foreground.onScreen(context, EMULATOR_PACKAGES) else !Feedback.appOnScreen

    /**
     * A save is on its way, or may be: a look is going on, one is being written or sent, or an emulator was left so lately that what it
     * writes last is not looked at yet. One that waits for a server that is away is not on its way: nothing moves.
     */
    val saveMoves: Boolean get() = busy || movingSave.value != null || System.currentTimeMillis() - closedAt in 0 until AFTER_LEAVING || (!away && !store.pausedAll && state.value.statuses.any { it.state == GameState.WRITING })
    /** The emulators whose opening this run of the app has seen. */
    private val openedHere: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val wasPlaying = java.util.concurrent.ConcurrentHashMap<String, Pair<String, String>>()
    /** What tells one run of an app from the next. Null when that cannot be seen. A test gives its own. */
    @Volatile internal var runOfForTest: ((String) -> String?)? = null
    private fun runOf(packageName: String): String? = runOfForTest?.let { return it(packageName) } ?: runningAnswer(packageName)?.let { Running.run(packageName, it) }
    /** What the device says to [Running.command], as it stands there. A test gives its own. */
    @Volatile internal var runningForTest: ((String) -> String)? = null
    /** The same, or null where it cannot be asked: Unlock was not done, or no connection opens. */
    private fun runningAnswer(packageName: String): String? = runningForTest?.invoke(packageName) ?: if (!ProtectedAccess.paired(context)) null
        else runCatching { ProtectedAccess.withDevice(context) { adb -> adb.shell(Running.command(packageName)).output } }.getOrNull()
    /** Whether an emulator is still in the run it was seen in. An answer that does not say, or none where Unlock was done, is no other run and no end. */
    private fun runsOn(packageName: String, was: String): Boolean {
        runOfForTest?.let { return it(packageName) == was }
        val answer = runningAnswer(packageName) ?: return ProtectedAccess.paired(context)
        return Running.run(packageName, answer)?.let { it == was } ?: (Running.said(packageName, answer) != Running.Said.CLOSED)
    }
    /**
     * The run of an emulator going on now, on screen or behind it; null when it is not running (PR-SYNC-2). Without the unlock it is taken from what
     * was last on screen, and so it is where the unlock has no answer.
     */
    private fun runNow(packages: Set<String>): String? {
        runOfForTest?.let { return packages.firstNotNullOfOrNull(it) }
        if (runningForTest == null && !ProtectedAccess.paired(context)) return "open".takeIf { Foreground.mayBeRunning(context, packages) }
        val answers = packages.associateWith(::runningAnswer)
        return answers.firstNotNullOfOrNull { (app, answer) -> answer?.let { Running.run(app, it) } }
            ?: io.github.anakin06labs.pixelrelay.core.RUN_NOT_TOLD.takeIf { answers.any { (app, answer) -> if (answer == null) Foreground.mayBeRunning(context, setOf(app)) else Running.hasScreen(app, answer) } }
    }
    /** Whether a game was started here between two moments: its file was opened. It then loaded the save that was in place. */
    private fun startedIn(rom: RemoteRom, time: LongRange): Boolean = library.flow.value.games.any { it.rom?.id == rom.id && play.openedIn(it.key, time) }
    /** When the run of an emulator going on now began. Null when it is closed, and where that is not told. */
    private fun began(packages: Set<String>): Long? = packages.firstOrNull { runOf(it) != null }?.let(::ranFrom)
    /** The game files this app has open itself, as far as the watch was told. */
    private val openedByUs: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * The watch on the games' folders tells of a game's file: opened, or let go of. It is not told by whom. What this app looks into
     * itself is no game being started, and letting go of it says nothing either (PR-DISKO-1.7).
     */
    fun gameFile(game: String, file: String, opened: Boolean, at: Long = System.currentTimeMillis()) {
        val ours = if (opened) io.github.anakin06labs.pixelrelay.core.OwnReads.has(file, at).also { if (it) openedByUs += file } else openedByUs.remove(file) || io.github.anakin06labs.pixelrelay.core.OwnReads.has(file, at)
        fileNotes.take(game + if (ours) ", by this app," else "", opened, at)?.let(Diag::detail)
        if (!ours) if (opened) play.opened(game, at) else play.closed(game, at)
    }

    private val fileNotes = io.github.anakin06labs.pixelrelay.core.GameFileNotes()
    /** Writes down what was seen of the games' files and is not in the notes yet. */
    internal fun noteFiles() { fileNotes.rest()?.let(Diag::detail) }

    /** For the notes: what is known of the files in use, when no game is told from them. */
    fun toldFrom(emulatorId: String): String = "$emulatorId, opened ${System.currentTimeMillis() - openedAt} ms ago, told ${started(emulatorId)}, kept ${wasPlaying[emulatorId]?.second}${noted?.let { ", noted ${it.game}" }.orEmpty()}: " + play.describe(openedAt - 3_000)

    /**
     * The save files whose being opened says that a game was started, each with its game. melonDS plays a zipped game from a copy of
     * its own after the first time, so the game's file is not touched again; its save is opened as every game starts.
     */
    fun savesThatTell(): Map<String, String> = TOLD_BY_SAVE.flatMap { (id, system) ->
        val homes = homesOf(id).filter { !locked(it) }
        library.flow.value.games.filter { it.here && it.system == system }.flatMap { game -> homes.map { home -> File(home, File(game.local!!.path).nameWithoutExtension + ".sav").path to game.key } }
    }.toMap()

    /** Since when the games' folders are watched. Set by the service. */
    @Volatile var gamesWatchedFrom = 0L
    /** The emulators that were running before that: one of their games may have been started unseen. Each with that run of it. */
    private val startedUnseen = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** A test's own: when the run of an app going on now began. */
    @Volatile internal var ranFromForTest: ((String) -> Long?)? = null
    private fun ranFrom(packageName: String): Long? = ranFromForTest?.let { return it(packageName) } ?: if (!ProtectedAccess.paired(context)) null
        else runCatching { ProtectedAccess.withDevice(context) { adb -> adb.shell("stat -c %Y /proc/$(pidof $packageName)").output.trim().toLongOrNull()?.times(1000) } }.getOrNull()

    /**
     * Whether other games may be spoken of over an emulator (PR-DISKO-1.7): only while it is not playing. Not over a game that is
     * known, not over an emulator that was running before the app could see its games start, and not over one that plays from a
     * folder which is not linked.
     */
    fun atItsMenu(emulatorId: String): Boolean = onMenuScreen(emulatorId) || !onGameScreen(emulatorId) && playing(emulatorId) == null && started(emulatorId) == null && !startedUnseen.containsKey(emulatorId) && noted?.id != emulatorId && emulatorId !in playsElsewhere && !(emulatorId == RETROARCH && listElsewhere)

    /** Whether it shows a screen that is its menu and nothing else: the files it looks through there, or a game seen before, say nothing against that. */
    private fun onMenuScreen(emulatorId: String): Boolean = openIs?.takeIf { it.emulator.id == emulatorId }?.let { Foreground.plays(context, it.packageName) } == false

    /** Whether the open emulator shows the screen it plays games on: a game runs, also while it is not known which (PR-DISKO-1.7). */
    internal fun onGameScreen(emulatorId: String): Boolean = openIs?.takeIf { it.emulator.id == emulatorId }?.let { Foreground.plays(context, it.packageName) ?: (openedByAnother == emulatorId && !(emulatorId == RETROARCH && retroClosed > openedAt && retroArchIdle())) } == true

    /** How it stands with a game that runs and has not been named: none is known to run, it is still being told, or nothing told it. */
    enum class GameUnknown { NOT, ASKED, UNKNOWN }
    /**
     * A game is named some moments after its screen came up. Where the emulator has one screen for its menu and its games, or Android does not say
     * since when a screen is up, that is counted from its opening. Only later is the game said to be unknown (PR-DISKO-1.13).
     */
    internal fun unknownGame(emulatorId: String): GameUnknown {
        val open = openIs?.takeIf { it.emulator.id == emulatorId } ?: return GameUnknown.NOT
        if (!onGameScreen(emulatorId)) return GameUnknown.NOT
        val up = if (Foreground.plays(context, open.packageName) == true) Foreground.screenSince(context, open.packageName) else null
        return if (System.currentTimeMillis() - maxOf(openedAt, up ?: 0L) > TOLD_WITHIN) GameUnknown.UNKNOWN else GameUnknown.ASKED
    }

    /** The game RetroArch started last is in no linked folder: it may be the one that runs now, and Android tells the app nothing of it. */
    @Volatile private var listElsewhere = false
    @Volatile private var listRead = 0L

    /** A game that runs and is not among the games here: its name, whether its folder is being read, and when it was started. */
    private class Stray(val emulator: String, val name: String, val reading: Boolean, val at: Long)
    @Volatile private var stray: Stray? = null

    /**
     * What runs in the open emulator, asked where Android has told of no game's file (PR-DISKO-1.7). Two things name the file, wherever
     * it is: Android's record of how the emulator was opened, when a front end started the game with it, and RetroArch's own
     * list. Reads files: not to be called while a screen is drawn.
     */
    fun askWhatRuns() {
        val open = openIs ?: return; val id = open.emulator.id
        if (id == RETROARCH && System.currentTimeMillis() - closedRead > CLOSED_AGAIN) readClosed()
        noted?.let { if (System.currentTimeMillis() >= it.askAt) { recall(open); if (noted == null) maybeUnseen(open) } }
        if (started(id) != null && !supposed) return
        if (howAskedFor != openedAt) {
            howAskedFor = openedAt
            val how = (howForTest?.let { it(open.packageName) } ?: if (howForTest != null || !ProtectedAccess.paired(context)) null
                else runCatching { ProtectedAccess.withDevice(context) { adb -> Opened.how(adb.shell("dumpsys activity recents").output, open.packageName) } }.getOrNull())
            openedByAnother = id.takeIf { how?.byAnother == true && !openedHereBy(open) }
            Diag.detail("$id opened " + when { how == null -> "in a way that is not known"; how.byAnother && openedByAnother == null -> "by this app"; how.byAnother -> "by another app" + if (how.file != null) ", with a file" else ""; else -> "at its menu" })
            how?.file?.let { file -> itRuns(id, file, openedAt)?.let { frontGame = id to it } }
        }
        if (id == RETROARCH) askRetroArch()
        if (!onGameScreen(id)) { unknownSince = 0; return }
        if (started(id) != null || frontGame != null || playing(id) != null) return
        val now = System.currentTimeMillis()
        // Its list was still being drawn as the game was started: the screen that came up with it tells which file is the game's.
        Foreground.screenSince(context, open.packageName)?.let { at -> play.underScreen(now, maxOf(at, openedAt)) { key -> canPlay(id, key, LOOKED_THROUGH[id].orEmpty()) } }?.let {
            Diag.detail("$id: told by its game screen: $it"); play.saved(it, now); return
        }
        // A game runs and nothing names it: it may be in a folder that came here since the storage was last looked through. A game can be
        // started long after its emulator was opened, and a folder be ready later still: asked again, less and less often.
        if (unknownSince == 0L) { unknownSince = now; unknownTries = 0; unknownNext = maxOf(now, openedAt + 6_000) }
        if (now >= unknownNext) { unknownNext = now + (unknownPause shl minOf(unknownTries++, 5)); lookedForFoldersAt = 0; findGamesFolders() }
    }

    /** When RetroArch last closed a game, by its own notes, when that was last read, and when it is known to have started one. */
    @Volatile private var retroClosed = 0L
    @Volatile private var closedRead = 0L
    @Volatile private var retroStarted = 0L

    private fun readClosed() { closedRead = System.currentTimeMillis(); retroClosed = runCatching { RetroArchRecord.lastClosed() }.getOrNull() ?: 0 }

    /** The game last played in RetroArch was closed, and none was started since: it is at its menu, which is the same screen as its game (PR-DISKO-1.7). */
    private fun retroArchIdle(): Boolean = retroClosed.let { it > 0 && it > retroStarted + 1_000 && !play.playedAfter(it) }

    /** RetroArch's own list: it writes the file of the game at its top as the game starts. */
    internal fun askRetroArch() {
        if (openIs?.emulator?.id != RETROARCH || started(RETROARCH) != null && !supposed) return
        val (at, path) = RetroArchRecord.lastStarted() ?: return
        listElsewhere = library.linkedRoots.none { path.startsWith(it.invariantSeparatorsPath.trimEnd('/') + "/") }
        if (at < openedAt - 3_000) {
            // Written before RetroArch was opened. It is not written again for the game that is at its top already: opened by another app
            // with a game, and that long ago that any other game would stand there by now, it is that one. Said so until it is written.
            if (openedByAnother == RETROARCH && !supposed && System.currentTimeMillis() - openedAt > LIST_WRITTEN && RetroArchRecord.keepsList(context)) { supposed = true; retroStarted = maxOf(retroStarted, openedAt); itRuns(RETROARCH, path, openedAt) }
            return
        }
        if (at == listRead) return
        listRead = at; supposed = false; retroStarted = at
        itRuns(RETROARCH, path, at)
    }

    /**
     * The game of a file that an emulator was seen to start. It is the one with the same contents here (PR-MATCH-1). When none has,
     * its folder is a games folder this app was not told of: it is linked once, and one the player took out stays out. A game
     * that is still none of those here is spoken of by its name.
     */
    private fun itRuns(id: String, path: String, at: Long): String? {
        fun isAt(game: io.github.anakin06labs.pixelrelay.core.LibraryGame) = game.local?.let { File(it.path).invariantSeparatorsPath } == path
        val file = File(path); val here = library.flow.value.games.filter { it.here }
        val elsewhere = library.linkedRoots.none { path.startsWith(it.invariantSeparatorsPath.trimEnd('/') + "/") }
        val game = here.firstOrNull(::isAt) ?: here.firstOrNull { one ->
            val mine = one.local
            mine != null && mine.singleFile && mine.sizeBytes == file.length() && library.ties.signatureOf(mine.copy(path = path, fileName = file.name)).let { it != null && it == library.ties.signatureOf(mine) }
        }
        stray = null; var known = game?.key
        if (game != null) play.saved(game.key, maxOf(at, openedAt))
        else if (elsewhere && file.isFile) {
            // A console's folder is mostly one of several: the folder they are in is the games folder.
            val own = file.parentFile!!; val over = own.parentFile?.takeIf { up -> io.github.anakin06labs.pixelrelay.core.Systems.of(own.name) != null && Storage.roots().none { it == up } && io.github.anakin06labs.pixelrelay.core.RomFolders.holdsGames(up) }
            val folder = (over ?: own).invariantSeparatorsPath; val offered = store.text(GAMES_GIVEN).orEmpty().split('\n')
            val link = store.setupDone && folder !in offered && !locked(folder) && generateSequence(file.parentFile) { it.parentFile }.none { io.github.anakin06labs.pixelrelay.core.RomFolders.notForGames(it.name) }
            stray = Stray(id, shortTitle(file.nameWithoutExtension), link, at)
            if (link) {
                store.setText(GAMES_GIVEN, (offered.filter { it.isNotEmpty() } + folder).joinToString("\n"))
                library.addFolder(folder); activity.add(ActivityRows.folderAdded(folder)); library.refreshNow()
                library.flow.value.games.firstOrNull { it.here && isAt(it) }?.let { known = it.key; play.saved(it.key, maxOf(at, openedAt)) }
                stray = Stray(id, shortTitle(file.nameWithoutExtension), false, at)
            }
        }
        else if (file.isFile) {
            // It came into a games folder since that was last read.
            stray = Stray(id, shortTitle(file.nameWithoutExtension), true, at); library.refreshNow()
            library.flow.value.games.firstOrNull { it.here && isAt(it) }?.let { known = it.key; play.saved(it.key, maxOf(at, openedAt)) }
            stray = null
        }
        Diag.detail("$id runs a file " + (if (elsewhere) "of a folder that is not linked" else "of a linked folder") + ": " + if (game == null) "no game here has those contents" else "it is ${game.key}")
        return known
    }

    /** The name of the game being played while its folder is being read, for the emulator it runs in. */
    internal fun strayName(emulatorId: String): String? = stray?.takeIf { it.emulator == emulatorId && it.reading && it.at >= openedAt - 3_000 }?.name

    /** The emulator that another app opened with a game, for as long as it is that opening. */
    @Volatile private var openedByAnother: String? = null
    @Volatile private var howAskedFor = 0L
    /** The run of each emulator this app opened itself, at its menu: come back to, it is still that opening (PR-DISKO-1.7). */
    private val ownRuns = java.util.concurrent.ConcurrentHashMap<String, String>()
    private fun openedHereBy(one: InstalledEmulator): Boolean {
        if (Opened.wasUs(one.packageName)) { runOf(one.packageName)?.let { ownRuns[one.emulator.id] = it }; return true }
        return ownRuns[one.emulator.id]?.let { was -> runsOn(one.packageName, was).also { if (!it) ownRuns.remove(one.emulator.id) } } == true
    }
    /** Since when a game runs that nothing names, how often its folder was looked for, and when that is done next. Zero while there is none. */
    @Volatile private var unknownSince = 0L
    @Volatile private var unknownTries = 0
    @Volatile private var unknownNext = 0L
    internal var unknownPause = 30_000L
    /** The game is told from the top of RetroArch's list, which was not written anew. */
    @Volatile internal var supposed = false
        private set
    /** For tests: how an app was opened, in place of asking Android. */
    @Volatile internal var howForTest: ((String) -> Opened.How?)? = null

    /** Keeps which game the emulator in front is playing, for when it is come back to. */
    private fun keepPlaying() { openIs?.let { one -> playing(one.emulator.id)?.let { game -> runOf(one.packageName)?.let { wasPlaying[one.emulator.id] = it to game } } } }

    /**
     * Notes which game the emulator in front is playing, with the run of that emulator, where it outlives this app: Android may stop it
     * in the middle of a game and start it again (PR-DISKO-1.7). With no game played nothing is kept. Asks the device: not on the screen's thread.
     */
    fun noteRunning() {
        val one = openIs ?: return; val id = one.emulator.id
        val game = playing(id)
        // What was noted before this app was started anew stands until it is known whether it still holds.
        if (game == null && noted?.id == id) return
        if (game == null) store.setTextNow("playing:$id", "") else {
            // Written down at once, with when: asking for its run can take seconds, and this app may be stopped before it is told. Where it
            // is not known, what Android says of the time since tells whether it is the same one.
            val now = Noted(id, "", game, System.currentTimeMillis(), library.flow.value.games.firstOrNull { it.key == game } ?: keptGame?.takeIf { it.key == game })
            store.setTextNow("playing:$id", now.text())
            runOf(one.packageName)?.let { run ->
                if (store.text("playing:$id") == now.text()) store.setTextNow("playing:$id", now.text(run))
                if (wasPlaying[id] == "" to game) wasPlaying[id] = run to game
            }
        }
        // Played in a game whose saves cannot be synced: that no save came of it says nothing of the emulator's folder (PR-FIND-8.4, PR-FIND-7).
        library.flow.value.games.firstOrNull { it.key == game && it.here }?.let { if (unsupported(id, it, null)) setUse("aside", id, System.currentTimeMillis()) }
    }

    /** A game an emulator was playing, before this app was stopped or before another app came up: with the run it was seen in, and when that was noted. */
    private class Noted(val id: String, val run: String, val game: String, val at: Long, /** What it takes to name it and to know its save, before the games are read. */ val kept: io.github.anakin06labs.pixelrelay.core.LibraryGame? = null) {
        var tries = 0; var askAt = 0L
        fun text(run: String = this.run): String = (listOf(run, game, at.toString()) + (kept?.let { one -> listOf(one.title, one.local?.path.orEmpty(), (one.local?.sizeBytes ?: 0).toString(), one.rom?.id?.toString().orEmpty(), one.rom?.platform.orEmpty(), one.rom?.nameNoExtension.orEmpty(), one.mark) }.orEmpty())).joinToString("\n") { it.replace('\n', ' ') }

        companion object {
            fun read(id: String, text: String): Noted? = text.split('\n').takeIf { it.size > 1 && it[1].isNotEmpty() }?.let { part ->
                val system = part[1].substringBefore('/'); val kept = if (part.size < 10) null else io.github.anakin06labs.pixelrelay.core.LibraryGame(
                    system, part[3], part[4].ifEmpty { null }?.let { path -> io.github.anakin06labs.pixelrelay.core.LocalGame(system, path.substringAfterLast('/').substringAfterLast('\\'), path, part[5].toLongOrNull() ?: 0) },
                    part[6].toLongOrNull()?.let { RemoteRom(it, part[7], part[8]) }, mark = part[9],
                ).takeIf { it.key == part[1] }
                Noted(id, part[0], part[1], part.getOrNull(2)?.toLongOrNull() ?: 0, kept)
            }
        }
    }
    @Volatile private var noted: Noted? = null

    /** The game in hand as it was noted, for as long as the games on this device are not read: he names it without waiting for that (PR-DISKO-1.7). */
    @Volatile private var keptGame: io.github.anakin06labs.pixelrelay.core.LibraryGame? = null
    /** A game by its key, among those here; before they are read, the one in hand as it was noted. */
    internal fun gameBy(key: String): io.github.anakin06labs.pixelrelay.core.LibraryGame? = library.flow.value.let { now -> now.games.firstOrNull { it.key == key } ?: keptGame?.takeIf { it.key == key && !now.read } }

    /**
     * What was noted is believed for the same run of the emulator alone, and never supposed (PR-DISKO-1.7). Its process says so, or, while
     * that cannot be asked, that nothing came to the front since. The way to ask is not there in the first seconds after
     * this app was started anew: no answer is no other run, and it is asked again, less and less often.
     */
    private fun recall(found: InstalledEmulator) {
        val one = noted?.takeIf { it.id == found.emulator.id } ?: return
        val run = runOf(found.packageName)
        val same = if (run != null && one.run.isNotEmpty()) run == one.run
            else if (one.at > 0 && Foreground.stayed(context, found.packageName, one.at)) true
            else if (run != null || runOfForTest == null && runningForTest == null && !ProtectedAccess.paired(context)) false else null
        if (same == null) { one.askAt = System.currentTimeMillis() + minOf(2_000L shl minOf(one.tries++, 5), 60_000L); return }
        if (noted !== one) return
        // One of another run or another opening says nothing any more, now or later. A game noted since is left.
        if (!same && store.text("playing:${one.id}") == one.text()) store.setTextNow("playing:${one.id}", "")
        if (same) { keptGame = one.kept; wasPlaying[one.id] = (run ?: one.run) to one.game; if (one.id == RETROARCH) retroStarted = maxOf(retroStarted, one.at) }
        noted = null
        Diag.now("${one.id}: what was noted of it " + if (same) "holds, it runs on" else "is over")
    }

    /** One of its games may have been started before this app watched for that: told apart from an emulator at its menu. */
    private fun maybeUnseen(found: InstalledEmulator) { val id = found.emulator.id
        if (gamesWatchedFrom > 0 && wasPlaying[id] == null && noted == null && (ranFrom(found.packageName) ?: Long.MAX_VALUE) < gamesWatchedFrom) runOf(found.packageName)?.let { startedUnseen[id] = it }
    }

    /** Whether the server has a say in how an emulator's saves stand: not while it is off, paused, or has yet to save. */
    private fun asksAtOpen(id: String) = store.paired && store.firstSyncDone && Emulators.synced(id) && !store.pausedAll && !skipped(id) && !waiting(id)

    /** What is known of an emulator just opened while the server is still being asked: never that a save is synced. */
    fun checking(found: InstalledEmulator): Light? = if (store.flag("openOff") || !asksAtOpen(found.emulator.id)) light(found)
        else Light(Light.Kind.WAITING, found.label, "Checking the server", Light.Say.CHECKING, page = "emu|${found.emulator.id}")

    /**
     * An emulator has come to the front: the server is asked, and how its saves stand is the answer. One the app has
     * not met, that keeps its saves in its own app storage, is added at this moment (PR-FIND-1). Null when switched off.
     */
    fun atOpen(found: InstalledEmulator, at: Long = System.currentTimeMillis()): Light? {
        val id = found.emulator.id
        if (openIs?.emulator?.id != id) keepPlaying()
        noteInstall(id, found)
        openIs = found; openedAt = at; openedByAnother = null; unknownSince = 0; frontGame = null; frontGamePlayed = false; supposed = false
        // This app was started anew while it ran: what was noted of it before is read again, and holds for the same run alone.
        // The same run of it as before: what it was playing it is playing still. Started anew, it is not.
        if (id == RETROARCH) readClosed()
        noted = null; val before = wasPlaying[id]
        val was = store.text("playing:$id").orEmpty()
        if (before != null) { val run = runOf(found.packageName); if (run != before.first) { wasPlaying.remove(id); if (run == null) noted = Noted(id, before.first, before.second, 0) else if (store.text("playing:$id") == was) store.setTextNow("playing:$id", "") } }
        else if (id !in openedHere) noted = Noted.read(id, was)
        // Opened anew: what was noted of an earlier opening is put away, and not left for a later start of this app.
        else if (was.isNotEmpty() && store.text("playing:$id") == was) store.setTextNow("playing:$id", "")
        recall(found)
        if (startedUnseen[id]?.let { !runsOn(found.packageName, it) } == true) startedUnseen.remove(id)
        val first = openedHere.add(id); if (first) maybeUnseen(found)
        // Opened again before it was known whether it had saved: it is compared with how things were at first.
        val still = asOpened.containsKey(id) || first && wasPlaying[id] != null && opened(id)?.second == 0L
        store.setText("open:$id", "${(if (still) opened(id)?.first else null) ?: (at - 5_000)}\t0")
        noteFronts(Front(at, id, true))
        changedIn.remove(id)
        if (!asOpened.containsKey(id) && store.paired && Emulators.synced(id) && id != RETROARCH && !skipped(id)) runCatching { filesOf(id, found) }.onSuccess { asOpened[id] = it; noteAlike(id, it.keys) }
        // Disko's switch is about Disko alone: the emulator is looked at all the same, and the light is null (PR-SYNC-1).
        if (waiting(id) && store.paired && store.firstSyncDone && !store.pausedAll) askThereFor(id)
        // Another of its folders is in use since: its saves go there before a game is started.
        placeOwed += id
        if (store.paired && store.firstSyncDone && runCatching { livesNow(id, listOf(found.packageName), ask = true) }.getOrNull() != null) { sync("opened", setOf(id)); return light(found) }
        // A folder was picked for one of its games since: what is said of its saves is looked at anew.
        if (store.paired && store.firstSyncDone && runCatching { lookForPicked(id, listOf(found.packageName)) }.getOrDefault(false)) { sync("opened", setOf(id)); return light(found) }
        if (!asksAtOpen(id)) return light(found)
        val mark = runCatching { savesThere(client()) }.onFailure { hears(LookEnd.of(it)) }.getOrNull() ?: return light(found)
        // Nothing has changed on the server since the last whole look, and nothing of this emulator's is waiting: said at once.
        // The mark is kept for each emulator: the look at one says nothing of another's saves.
        if (mark == store.text("openMark:$id")?.ifEmpty { null } && !away && state.value.statuses.none { it.state == GameState.WAITING_FOR_EMULATOR && ownedBy(it) == id }) return light(found)
        // The emulator that was opened is the one whose saves matter now: it alone is looked at, and Disko has his answer in a moment (PR-DISKO-1, PR-SYNC-2).
        sync("opened", setOf(id))
        if (!away) store.setText("openMark:$id", mark)
        return light(found)
    }

    /** The game being played in the open emulator, by the library's key. Null while it is not known. */
    fun playing(emulatorId: String): String? {
        // At its menu no game is played in it, whatever files it looks through there. A front end's game is over once the menu follows it.
        when (openIs?.takeIf { it.emulator.id == emulatorId }?.let { Foreground.plays(context, it.packageName) }) {
            false -> { if (frontGamePlayed) frontGame = null; return null }
            true -> frontGame?.takeIf { it.first == emulatorId }?.let { frontGamePlayed = true; return it.second }
            null -> {}
        }
        return started(emulatorId, LOOKED_THROUGH[emulatorId].orEmpty()) ?: wasPlaying[emulatorId]?.second?.takeIf { emulatorId != RETROARCH || !retroArchIdle() }
    }

    /** The game a front end opened the emulator with, by its file, until the emulator shows its menu after it: emulator and game. */
    @Volatile private var frontGame: Pair<String, String>? = null
    @Volatile private var frontGamePlayed = false

    /** The game whose file says that it was started. Files of the systems [without] are passed by as if they had not been touched. */
    private fun started(emulatorId: String, without: Set<String> = emptySet()): String? {
        if (emulatorId == RETROARCH && retroArchIdle()) return null
        return play.current(System.currentTimeMillis(), openedAt - 3_000) { key -> canPlay(emulatorId, key, without) }
    }

    /** Whether an emulator can play a game, by its console. */
    private fun canPlay(emulatorId: String, key: String, without: Set<String>): Boolean {
        val plays = Emulators.known.firstOrNull { it.id == emulatorId }?.plays.orEmpty()
        return key.substringBefore('/').let { it !in without && (emulatorId == RETROARCH || plays.isEmpty() || it in plays) }
    }

    // ---- saves behind the unlock, while their emulator is open (PR-SYNC-5) ----

    /** Tests only: ordinary folders are asked about as those behind the unlock are, and cannot be. */
    @Volatile internal var alwaysPeek = false
    @Volatile internal var peekFails = false
    private var peeked: Pair<String, Map<String, Long>>? = null
    /** When a new save was noticed, when the last finished look began, and whether the folder could not be asked about. */
    @Volatile private var noticedAt = 0L
    /** When that save was written, by its file: it was noticed some seconds later. */
    @Volatile var noticedWrite = 0L
        private set
    /** What [peek] noticed last was a file written anew with the content the last look found in it. */
    @Volatile var noticedSame = false
        private set
    @Volatile private var lookedFrom = 0L
    @Volatile private var unseen = false

    /** The folders of an emulator Android cannot watch for the app, for its saves and its save states. */
    private fun unwatched(id: String): List<String> = (homesOf(id).filter { asked(id, it) } + listOfNotNull(statesFolderOf(id)?.takeIf { asked(id, it) })).distinct()

    /**
     * A saves folder that is asked about while its emulator is open: every one but RetroArch's in an ordinary place. Android tells of a
     * file only once it is closed, and of none that an emulator writes through Android's own file picker, as melonDS does.
     */
    private fun asked(id: String, home: String) = locked(home) || alwaysPeek || id != RETROARCH

    /** The saves and save states an emulator has behind the unlock, each with when it was written: other files say nothing. */
    private fun behindUnlock(id: String): Map<String, Long> {
        check(!peekFails) { "out of reach" }
        val card = Emulators.familyOf(id) in CARD_EMULATORS
        val saves = homesOf(id).filter { asked(id, it) }.flatMap { home ->
            if (card || id == RETROARCH) checkNotNull(treeAt(home)).files().filterKeys { path -> if (card) '/' !in path && path.endsWith(".ps2", ignoreCase = true) else io.github.anakin06labs.pixelrelay.core.SaveScanner.SAVE_EXTENSIONS.any { path.endsWith(it, ignoreCase = true) } }.map { "$home/${it.key}" to it.value }
            else SaveSources.under(id).flatMap { source -> checkNotNull(source.treeIn(this, home)).files().filterKeys { source.keyOf(it) != null }.map { "$home/${it.key}" to it.value } }
        }
        val folder = statesFolderOf(id)?.takeIf { asked(id, it) } ?: return saves.toMap()
        // An ordinary folder that is not there yet holds none; one behind the unlock that cannot be opened is out of reach.
        val states = try { (stateFolderAt(folder) ?: if (locked(folder)) error("out of reach") else null)?.files().orEmpty() } catch (_: NoFolderYet) { emptyMap() }
        return saves.toMap() + states.filterKeys { path -> isState(id, path) }.map { "$folder/${it.key}" to it.value.modifiedMillis }
    }

    /**
     * The server is away and that is said. A break that has not lasted yet does not count (PR-SYNC-4.1): a save made in it is noticed as ever, or
     * it would go on being called synced (PR-SYNC-5.5). As soon as the server answers it is over, though the pages say so after the look.
     */
    val saidAway: Boolean get() = away && standing.away

    /**
     * Whether an emulator behind the unlock is left alone now (PR-SYNC-4.4): the server is known to be away, so there is nowhere to send a save, and
     * its folder is not opened. What was last found of it stands, and it is looked at as the server answers again.
     */
    fun leftAlone(id: String): Boolean = saidAway && (homesOf(id) + gameHomes(id).values).any(::locked)
    /** The same for its save states, which may be in another place than its saves. */
    private fun statesLeftAlone(id: String): Boolean = (saidAway && statesFolderOf(id)?.let(::locked) == true).also { if (it) store.setFlag("passedStates:$id", true) }
    private fun statesSeen(id: String) { if (store.flag("passedStates:$id")) store.setFlag("passedStates:$id", false) }
    /** The emulators the last look left alone: it says nothing of them. Which were left alone since they were last looked at is kept over a restart ("passed:", "passedStates:"). */
    @Volatile private var passedBy: Set<String> = emptySet()
    private fun seenAgain(family: String) = store.chosenIds().filter { Emulators.familyOf(it) == family && store.flag("passed:$it") }.forEach { store.setFlag("passed:$it", false) }

    /** Whether an open emulator is one whose saves have to be asked about, as Android cannot tell the app of them. Not while the server is away, where that goes through the unlock. */
    fun peeks(id: String): Boolean = !leftAlone(id) && !(saidAway && (store.chosen(id) == null || store.flag("again:$id")) && ProtectedAccess.paired(context)) && store.paired && !skipped(id) && (store.chosen(id) == null || store.flag("again:$id") || chosen(id) && unwatched(id).isNotEmpty())

    /** Whether an open emulator has written a save or a save state since this was last asked. The app's own writing is not one. */
    fun peek(id: String): Boolean {
        if (unwatched(id).isEmpty()) return false
        val now = try { behindUnlock(id) } catch (error: Exception) { unseen = true; Diag.detail("$id cannot be asked about its saves: ${error.message}"); return false }
        unseen = false
        val before = peeked?.takeIf { it.first == id }?.second
        peeked = id to now
        if (before == null) return false
        // One that Android had told of already, and that a look has seen since, is no news.
        val seen = lookedAtFor[Emulators.familyOf(id)] ?: 0L
        val new = now.filter { (path, at) -> before[path] != at && (at + 1_000 > seen || alwaysPeek || locked(path)) && !io.github.anakin06labs.pixelrelay.core.OwnWrites.has(path, at) }
        if (new.isEmpty()) return false
        Diag.detail("written, asked about: ${new.keys.first().substringAfterLast('/')}" + if (new.size > 1) " and ${new.size - 1} more" else "")
        // Written anew with nothing changed in it is no save found (PR-DISKO-1.9). It is looked at all the same: it may have been read halfway.
        noticedSame = new.keys.all { asLastSeen(id, it) }
        if (noticedSame) return true
        for (path in new.keys) written(id, path.substringAfterLast('/'))
        noticedAt = System.currentTimeMillis()
        // A time in the file is a whole second: the middle of it is meant. One ahead of the clock says nothing, nor one from before the last look: it was put there since.
        noticedWrite = new.values.max().let { if (it <= noticedAt && it + 1_000 > seen) minOf(it + 500, noticedAt) else noticedAt }
        return true
    }

    /** The emulator was left: the next time it is open is compared with how it is then. */
    fun peekOver() { peeked = null; unseen = false }

    /** The games the server has a save of, for an emulator whose folder is not known here yet. */
    private val thereFor = java.util.concurrent.ConcurrentHashMap<String, Set<Long>>()
    private fun askThereFor(id: String) = runCatching {
        thereFor[id] = if (Emulators.familyOf(id) in CARD_EMULATORS) cardGames().let { games -> val there = client().forCards(id).channelSaves(games); games.filter { it.fileId in there }.map { it.rom.id }.toSet() }
            else SaveSources.under(id).flatMap { server(slotOf(it)).currentSaves().keys }.toSet()
    }

    /** How the save of the game being played stands: never safe while a save was written that no look has seen, or while that cannot be known. */
    fun light(found: InstalledEmulator): Light? = lastSeen(found)?.let { one ->
        val id = found.emulator.id
        val family = Emulators.familyOf(id)
        // A look at the game in hand alone has seen to its save, though not to its emulator's others.
        val seenTo = one.game?.let { lookedAtGame["$family $it"] } ?: 0L
        // A save was written: said from that moment on, also over what the last look had to say of an earlier one.
        val isFound = (foundIn[family] ?: 0L) > maxOf(lookedAtFor[family] ?: 0L, seenTo) || noticedWrite > maxOf(lookedFrom, seenTo)
        val givesWay = one.kind == Light.Kind.SAFE || one.say in GIVES_WAY || one.say == Light.Say.CHECKING && one.game != null && stillMoving(id, one.game)
        when {
            one.missing -> one
            // Its save went up a moment ago, in a look that is not over yet: the server has it. While its game is not known, whichever went up is the one waited for.
            standing == LookEnd.FINE && runCatching { sentJustNow(found) }.getOrDefault(false) && (one.game == null || !stillMoving(id, one.game)) -> if (one.game != null && one.kind != Light.Kind.NEEDS) one.copy(kind = Light.Kind.SAFE, line = "Synced", say = Light.Say.SYNCED, press = null) else one
            openIs?.emulator?.id == id && isFound && givesWay && standing == LookEnd.FINE -> one.copy(kind = Light.Kind.WAITING, line = Light.FOUND, say = Light.Say.FOUND, press = null)
            one.kind != Light.Kind.SAFE || openIs?.emulator?.id != id -> one
            // Something was written in its folder and no look has seen what: it is being checked. It is not called a save that was
            // found (PR-DISKO-1): an emulator touches its folder as a game starts, and no save has changed.
            (wroteIn[family] ?: 0L) > maxOf(lookedAtFor[family] ?: 0L, seenTo) -> one.copy(kind = Light.Kind.WAITING, line = CHECKING, say = Light.Say.CHECKING, press = null)
            unseen -> one.copy(kind = Light.Kind.WAITING, line = "Saves cannot be checked now", say = Light.Say.OTHER)
            else -> one
        }
    }

    /** Whether the save of this game is still shown on its way: what is shown stands for a moment, at every place alike. */
    private fun stillMoving(id: String, game: String): Boolean = library.flow.value.games.firstOrNull { it.key == game }?.rom?.id?.let { rom -> everySaveOf(id).filter { romIdOf(it) == rom }.any { standOf(it)?.stand == Stand.MOVING } } == true

    /** How the save of the game being played stands, from what the last look found. Asks nobody and moves nothing. Null when switched off. */
    private fun lastSeen(found: InstalledEmulator): Light? {
        val id = found.emulator.id
        val name = found.label
        val page = "emu|$id"
        fun waits(line: String, say: Light.Say, press: Light.Press? = Light.Press.OPEN) = Light(Light.Kind.WAITING, name, line, say, press = press, page = page)
        if (store.flag("openOff")) return null
        // Never silence: an emulator that is not looked after, for whatever reason, is said to be so.
        if (!store.paired || !store.firstSyncDone) return waits("Setup is not complete", Light.Say.OTHER)
        if (!Emulators.synced(id)) return waits("Not supported", Light.Say.OTHER, null)
        if (store.pausedAll) return waits("Sync is paused", Light.Say.PAUSED, Light.Press.RESUME)
        if (skipped(id)) return waits(Light.OFF, Light.Say.OFF)
        if (needsUnlock(id)) return waits(NEEDS_UNLOCK, Light.Say.OTHER)
        if (outOfReach(id) || statesLost(id)) return waits(OUT_OF_REACH, Light.Say.OTHER)
        if (!waiting(id) && !unplaced(id)) trouble[id]?.let { return waits(it.words, Light.Say.OTHER) }
        val mine = state.value.statuses.filter { ownedBy(it) == id }.map(::shownAs)
        val inHand = playing(id)?.let { entryOf(it, mine) }
        // A game that is not among the games here is spoken of by its name: he is never silent about the game being played.
        if (inHand == null) stray?.takeIf { it.emulator == id && it.at >= openedAt - 3_000 }?.let { return Light(Light.Kind.WAITING, it.name, if (it.reading) CHECKING else Light.NOT_IN_GAMES, if (it.reading) Light.Say.CHECKING else Light.Say.NOT_IN_GAMES, page = page) }
        // A game that is missing on the server is not looked after (PR-GAME-3): that is all Disko says of it (PR-DISKO-1.4).
        inHand?.game?.let { game -> if (library.missing(game)) return Light(Light.Kind.WAITING, shortTitle(inHand.gameName), Light.MISSING, Light.Say.MISSING, page = page, game = game.key, missing = true) }
        // One whose saves cannot be synced: that, and nothing of a save that never comes (PR-FIND-8, PR-DISKO-1.4).
        inHand?.game?.let { game -> if (unsupported(id, game, inHand.status)) return Light(Light.Kind.WAITING, shortTitle(inHand.gameName), Light.UNSUPPORTED, Light.Say.UNSUPPORTED, page = gamePage(game.key, id), game = game.key, unsupported = true) }
        // Not known yet where it saves: one save starts it, and the look after it finds that save (PR-FIND-2, PR-FIND-1).
        if (waiting(id)) {
            // The server has one for this game: it cannot be put in place before that is known (PR-FIND-1).
            val game = playing(id)?.let { key -> library.flow.value.games.firstOrNull { it.key == key } }
            if (game?.rom != null && game.rom!!.id in thereFor[id].orEmpty()) return Light(Light.Kind.NEEDS, shortTitle(game.title), "A save for it is on the server. Save once here to get it", Light.Say.THERE_ALREADY, page = gamePage(game.key, id), game = game.key)
            return waits("Save once to start syncing", Light.Say.OTHER, null)
        }
        // Not on the server as far as it was compared, and not known to be missing: it is not called synced.
        val entry = inHand?.takeIf { it.game?.onServer == true }
        // The game being played is known, and whether the server has it is not yet: he speaks of this game, never of another's save (PR-DISKO-1.7).
        if (entry == null) inHand?.game?.let { game -> return Light(Light.Kind.WAITING, shortTitle(inHand.gameName), if (standing != LookEnd.FINE) awayWords() else CHECKING, if (standing != LookEnd.FINE) awaySays() else Light.Say.CHECKING, page = gamePage(game.key, id), game = game.key) }
        val load = Light.Press.LOAD.takeIf { canRestart() }
        fun newer(title: String, many: Boolean, game: String?) = Light(
            Light.Kind.NEEDS, title, (if (many) "Newer saves on the server" else "Newer save on the server") + if (load == null) ". Close $name to load" else "", Light.Say.NEWER,
            press = load, page = game?.let { gamePage(it, id) } ?: page, game = game,
        )
        // A game is in hand and nothing more is known of it yet: it is named all the same, and nothing is said of another's save.
        if (entry == null && inHand == null) playing(id)?.let { key -> return Light(Light.Kind.WAITING, shortTitle(key.substringAfter('/').substringBeforeLast('.')), CHECKING, Light.Say.CHECKING, page = gamePage(key, id), game = key) }
        if (entry == null) {
            // Another game is named only while the emulator is not playing.
            val menu = atItsMenu(id)
            val newer = mine.filter { it.state == GameState.WAITING_FOR_EMULATOR }
            if (newer.isNotEmpty()) return newer(if (!menu) name else newer.singleOrNull()?.let { shortTitle(it.title) } ?: "${newer.size} games", newer.size > 1, null)
            // The same for save states that wait for the emulator to be closed.
            val states = this.states.value.filter { stateOwner(it) == id && it.waitsForEmulator }
            if (states.isNotEmpty()) return Light(Light.Kind.NEEDS, states.map { it.title }.distinct().singleOrNull()?.takeIf { menu }?.let(::shortTitle) ?: name, (if (states.size > 1) "Newer save states on the server" else "Newer save state on the server") + if (load == null) ". Close $name to load" else "", Light.Say.NEWER, press = load, page = page)
            // A game runs and nothing has said which: that is said, and never that the emulator is synced. The first moments are the watch's.
            when (unknownGame(id)) {
                GameUnknown.ASKED -> return waits(CHECKING, Light.Say.CHECKING, null)
                GameUnknown.UNKNOWN -> return Light(Light.Kind.WAITING, Light.UNKNOWN_GAME, Light.NOT_KNOWN, Light.Say.NOT_KNOWN, page = page)
                GameUnknown.NOT -> {}
            }
            if (standing != LookEnd.FINE) return waits(awayWords(), awaySays(), null)
            // One of its games waits for the player: the emulator is not called synced (PR-SYNC-5).
            if (menu) mine.firstOrNull { it.needsUser }?.let { return Light(Light.Kind.NEEDS, shortTitle(it.title), headline(it), Light.Say.DECISION, press = Light.Press.REVIEW, page = page) }
            // No counts, and nothing of games the server lacks: that is said for the game in hand only, once it is known (PR-DISKO-1).
            // As a whole, by the same decision as on its card.
            return when (standOf(id)?.because) {
                null -> waits("No saves", Light.Say.NO_SAVE)
                Because.PROVEN -> Light(Light.Kind.SAFE, name, "Synced", Light.Say.SYNCED, page = page)
                // Written this moment, and seen to be a save: found, as over its game.
                Because.WRITTEN, Because.UPLOADING, Because.DOWNLOADING -> if (openIs?.emulator?.id == id && (foundIn[Emulators.familyOf(id)] ?: 0L) > (lookedAtFor[Emulators.familyOf(id)] ?: 0L)) waits(Light.FOUND, Light.Say.FOUND, null) else waits(CHECKING, Light.Say.CHECKING)
                Because.FAILED -> waits(SYNC_FAILED, Light.Say.FAILED)
                Because.UNPLACED -> waits("Save once to start syncing", Light.Say.OTHER, null)
                Because.UNTOLD -> waits("This save file is not synced", Light.Say.OTHER)
                Because.TOO_LARGE, Because.HERE_ONLY -> waits(STATE_NOT_SYNCED, Light.Say.STATE_NOT_SYNCED)
                Because.NO_ANSWER -> waits(awayWords(), awaySays(), null)
                Because.NEWER, Because.TWO, Because.HELD, Because.UNREAD, Because.PAUSED, Because.UNSEEN -> (mine.maxOfOrNull(::savedAt) ?: 0L).let { waits(lastSave(it), sayLast(it)) }
            }
        }
        val game = entry.game!!
        val title = shortTitle(entry.gameName)
        val status = entry.status
        val at = status?.let { one -> runCatching { ledger.look(one.key)?.takeIf { it.uploadedHash != null } }.getOrNull()?.let { _ -> usedAt(one) } }
        fun of(kind: Light.Kind, line: String, say: Light.Say, press: Light.Press? = null) = Light(kind, title, line, say, at, press, gamePage(game.key, id), game.key)
        val states = states.value.filter { it.path != null && stateOwner(it) == id && it.of(game) }
        val badState = states.any { one -> standOf(one).let { it != null && it.stand != Stand.SYNCED } }
        val so = status?.let(::standOf)
        val saved = status != null && status.state != GameState.EMPTY
        val coming = this.states.value.any { stateOwner(it) == id && it.of(game) && it.waitsForEmulator }
        return when {
            status?.needsUser == true -> of(Light.Kind.NEEDS, headline(status), Light.Say.DECISION, Light.Press.REVIEW)
            // Written again while a decision on it is open: the decision stands, and nothing goes up before it is made.
            status?.state == GameState.WRITING && undecided(status) != null -> of(Light.Kind.NEEDS, headline(status.copy(state = undecided(status)!!)), Light.Say.DECISION, Light.Press.REVIEW)
            status?.state == GameState.WAITING_FOR_EMULATOR -> newer(title, false, game.key).copy(syncedAt = at)
            // A newer save state is on the server and waits for the emulator to be closed: the game is not called synced (PR-STATE-1, PR-DISKO-1).
            coming -> Light(Light.Kind.NEEDS, title, "Newer save state on the server" + if (load == null) ". Close $name to load" else "", Light.Say.NEWER, at, load, gamePage(game.key, id), game.key)
            // It is tried again by itself: he does not call for the player.
            so?.because == Because.UNPLACED -> of(Light.Kind.WAITING, "Save once to start syncing", Light.Say.NO_SAVE)
            so?.because == Because.FAILED -> of(Light.Kind.WAITING, SYNC_FAILED, Light.Say.FAILED, Light.Press.OPEN)
            // The game is writing its save: it goes up once it is whole. Until then it is found, and nothing is going up.
            status?.state == GameState.WRITING && standing == LookEnd.FINE -> of(Light.Kind.WAITING, Light.FOUND, Light.Say.FOUND)
            standing != LookEnd.FINE -> of(Light.Kind.WAITING, awayWords(), awaySays())
            so?.stand == Stand.MOVING && so.because == Because.WRITTEN -> of(Light.Kind.WAITING, CHECKING, Light.Say.CHECKING)
            // On its way, also in a short break of the connection and between two tries.
            so?.stand == Stand.MOVING && so.because == Because.DOWNLOADING -> of(Light.Kind.DOWN, "Downloading", Light.Say.MOVING)
            so?.stand == Stand.MOVING && so.because == Because.UPLOADING -> of(Light.Kind.UP, "Uploading", Light.Say.MOVING)
            status != null && resumed(status) -> of(Light.Kind.WAITING, CHECKING, Light.Say.CHECKING, null)
            status?.state == GameState.PAUSED -> of(Light.Kind.WAITING, Light.OFF, Light.Say.OFF, Light.Press.OPEN)
            status?.state == GameState.OTHER_COPY || status?.state == GameState.NO_GAME -> of(Light.Kind.WAITING, "This save file is not synced", Light.Say.OTHER, Light.Press.OPEN)
            badState -> of(Light.Kind.WAITING, STATE_NOT_SYNCED, Light.Say.STATE_NOT_SYNCED, Light.Press.OPEN)
            !saved && states.isEmpty() -> of(Light.Kind.SAFE, "No saves", Light.Say.NO_SAVE)
            status?.detail == SyncRunner.KEPT_HERE -> of(Light.Kind.WAITING, "This version is on this device only", Light.Say.OTHER, Light.Press.OPEN)
            // The file may be a copy: it is the one played once its emulator was seen to write it (PR-SYNC-5, PR-FIND-2). What is known is said.
            status != null && saved && !calledSynced(status) || !saved && !trusted(id) -> maxOf(status?.let(::savedAt) ?: 0, states.maxOfOrNull { it.atMillis } ?: 0).let { of(Light.Kind.WAITING, lastSave(it), sayLast(it)) }
            else -> of(Light.Kind.SAFE, "Synced", Light.Say.SYNCED)
        }
    }

    /** The decision a save still waits for, whatever its file is doing now. Null when there is none. */
    private fun undecided(status: GameStatus): GameState? = runCatching { ledger.look(status.key) }.getOrNull()?.let { if (it.conflict != null) GameState.CONFLICT else if (it.held != null) GameState.HELD else null }

    private val LAST_SAVE = Light.LAST_SAVE
    private val NO_SAVE_SEEN = Light.NO_SAVE_SEEN
    private val STATE_NOT_SYNCED = "Save state not synced"
    private val SYNC_FAILED = "Sync failed"

    /** When a save was last written, in the words Disko has for it. */
    /** When it last saved, or that it was not seen to save yet. */
    private fun sayLast(at: Long) = if (savedLong(at).isEmpty()) Light.Say.NO_SAVE else Light.Say.LAST_SAVE
    /** What a save that was found takes the place of. */
    private val GIVES_WAY = setOf(Light.Say.NO_SAVE, Light.Say.LAST_SAVE, Light.Say.STATE_NOT_SYNCED, Light.Say.FAILED)
    private fun lastSave(at: Long): String = savedLong(at).let { if (it.isEmpty()) NO_SAVE_SEEN else LAST_SAVE + it }

    /** When a save here was last written, as far as the app saw. Zero when it is not known. */
    fun savedAt(status: GameStatus): Long = runCatching { ledger.look(status.key)?.versions?.maxOfOrNull { it.seenAtMillis } }.getOrNull() ?: 0

    /** The line of one game in the library, with the save this emulator keeps for it: under its playlist's name, for a disc of one. */
    private fun entryOf(key: String, mine: List<GameStatus>): Entry? {
        val game = gameBy(key) ?: return null
        val games = library.flow.value.games.let { all -> if (all.any { it.key == key }) all else all + game }
        val all = library.entries(games.filter { it.system == game.system }, mine)
        val one = all.firstOrNull { it.game?.key == key }?.belongs ?: return null
        val same = all.filter { it.game != null && it.belongs == one }
        return same.firstOrNull { it.status?.needsUser == true } ?: same.firstOrNull { it.status != null && it.status.state != GameState.EMPTY } ?: same.firstOrNull { it.game!!.key == key }
    }

    /** The save one emulator keeps for a game, as the last look left it: what Disko's bubble about that game is made of (PR-DISKO-1). Null for a game with no save. */
    fun statusInPlay(emulatorId: String, key: String): GameStatus? = entryOf(key, state.value.statuses.filter { ownedBy(it) == emulatorId }.map(::shownAs))?.status

    /** So does a save state it has made since: it is of the game being played (PR-DISKO-1). One that has just come from the server is not one it made. */
    internal fun statesInPlay(all: List<io.github.anakin06labs.pixelrelay.core.StateStatus>) {
        val since = openedAt
        if (since == 0L || !Foreground.onScreen(context, EMULATOR_PACKAGES)) return
        val id = openIs?.emulator?.id ?: return
        val one = all.filter { it.path != null && it.outcome != io.github.anakin06labs.pixelrelay.core.StateOutcome.RECEIVED && stateOwner(it) == id && it.atMillis >= since }.maxByOrNull { it.atMillis } ?: return
        library.flow.value.games.firstOrNull { it.here && one.of(it) }?.let { play.saved(it.key, one.atMillis) }
    }

    /** The saves an open emulator has written since it was opened say which game is being played (PR-DISKO-1). */
    private fun savedInPlay(news: List<GameStatus>) {
        val since = openedAt
        if (since == 0L || !Foreground.onScreen(context, EMULATOR_PACKAGES)) return
        val id = openIs?.emulator?.id ?: return
        // Only the open emulator's own: another's may arrive meanwhile, and has the time of its arriving. Nor one fetched just now.
        val one = news.filter { it.state != GameState.RECEIVED && ownedBy(it) == id && !onCard(it.platform) }.mapNotNull { status -> fileOf(status)?.lastModified()?.takeIf { it >= since }?.let { status to it } }.maxByOrNull { it.second } ?: return
        library.entries(library.flow.value.games, listOf(one.first)).filter { it.status === one.first }.let { of -> of.firstOrNull { it.game?.local?.path == one.first.game } ?: of.firstOrNull() }?.game?.key?.let { play.saved(it, one.second) }
    }

    /** App storage is shut because the handheld was started again and has not been on Wi-Fi since. */
    internal fun shutByRestart(): Boolean = ProtectedAccess.shut && ProtectedAccess.restarted(context) && !onWifi(context)

    /** Whether the app can close an emulator and open it again by itself: it does that through the unlock, while a connection to this device opens. */
    fun canRestart(): Boolean = stopForTest != null || ProtectedAccess.paired(context) && !ProtectedAccess.shut
    /** Tests only: closes an emulator in place of the unlock. */
    @Volatile internal var stopForTest: ((String) -> Unit)? = null

    /**
     * Closes an emulator, lets a look put its newer saves in place, and opens it again: what "Restart" does when
     * a newer save was found as the emulator opened (PR-DISKO-1). The same for every emulator: an app is closed and
     * opened by its name. True when nothing of that emulator's is left waiting.
     */
    fun restartToLoad(found: InstalledEmulator, once: () -> Unit = {}): Boolean {
        val id = found.emulator.id
        val closed = runCatching { stopForTest?.let { it(found.packageName); true } ?: ProtectedAccess.withDevice(context) { adb -> adb.shell("am force-stop ${found.packageName}"); true } }.getOrNull() == true
        if (!closed) return false
        Foreground.closed(found.packageName)
        // Android says some seconds later that the emulator has left the screen.
        val until = System.currentTimeMillis() + 8_000
        while (mayHold(setOf(found.packageName)) && System.currentTimeMillis() < until) Thread.sleep(300)
        closedAt = System.currentTimeMillis()
        // What was picked is carried out now that nothing has the save open.
        runCatching(once).onFailure { Diag.error("the save that was picked", it) }
        val left = !loadFor(id)
        Opened.open(context, found.packageName)
        return !left
    }

    /**
     * Puts in place what is newer on the server for one emulator, its save states too, ahead of whatever else is being looked at:
     * the look is at that emulator alone, and one under way makes room for it, as for any press (PR-DISKO-1, PR-SYNC-6). True when nothing
     * of that emulator's is left waiting.
     */
    fun loadFor(emulatorId: String): Boolean {
        val family = Emulators.familyOf(emulatorId)
        atOnce { sync("restart", setOf(family)) }
        // Its save states follow the saves on a thread of their own: they are waited for, as the emulator opens again only once.
        val until = System.currentTimeMillis() + STATES_AWAITED_MILLIS
        Thread.sleep(50)
        while (statesGoing && System.currentTimeMillis() < until) Thread.sleep(50)
        return state.value.statuses.none { it.state == GameState.WAITING_FOR_EMULATOR && library.saveOwner(Entry(it.platform.orEmpty(), it.title, null, it)) == emulatorId } &&
            stateList.value.none { it.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.WAITING && Emulators.familyOf(it.source ?: RETROARCH) == family }
    }

    // ---- finding an emulator's saves below the place it was pointed at (PR-FIND-1) ----

    /**
     * How many saves an emulator's own layout sees in a folder, from the files below that folder: the same way of
     * telling its saves that they are synced by. Null for RetroArch, whose folder is the one in its own settings
     * (PR-FIND-2), and for an emulator whose saves cannot be told from other files by where and how they are named:
     * that one is taken at the folder given.
     */
    private fun layoutOf(emulatorId: String): ((List<String>) -> Int)? = when {
        emulatorId == RETROARCH -> null
        Emulators.familyOf(emulatorId) in CARD_EMULATORS -> { below -> below.count { '/' !in it && it.endsWith(".ps2", ignoreCase = true) } }
        else -> SaveSources.under(emulatorId).firstOrNull()?.takeIf { it.finder("any folder/any file") == null }?.let { source -> { below: List<String> -> source.count(below) } }
    }

    /** True while a place was pointed at for an emulator and its saves have not been found below it (PR-FIND-1). */
    fun looking(emulatorId: String): Boolean = store.flag("look:$emulatorId") && store.chosen(emulatorId) == true

    /** The folders an emulator's saves were found in, when that is more than one: the next save it writes says which (PR-FIND-1). Empty otherwise. */
    fun severalPlaces(emulatorId: String): List<String> = store.text("several:$emulatorId").orEmpty().split('\n').filter { it.isNotEmpty() }

    /** Installed again since it was last seen, and which folder it uses now is not known (PR-FIND-2.5): the one it had before is not said to be in use. */
    fun unplaced(emulatorId: String): Boolean = store.flag("again:$emulatorId") && store.chosen(emulatorId) == true && !skipped(emulatorId) && !gone(emulatorId)

    /** Whether the app is waiting for an emulator's first save before it knows where it saves (PR-FIND-1). */
    fun waiting(emulatorId: String): Boolean = Emulators.synced(emulatorId) && !skipped(emulatorId) &&
        (store.chosen(emulatorId) == null || looking(emulatorId) || severalPlaces(emulatorId).isNotEmpty())

    /** The installed emulators, as Android lists them. A test gives its own. */
    fun installedHere(): List<InstalledEmulator> = installedForTest?.invoke() ?: Emulators.installed(context)

    /** An emulator is owed a look (PR-FIND-1): [since] 0 looks at everything there; a moment looks only at what changed after it. */
    private fun due(emulatorId: String, since: Long) = store.setText("due:$emulatorId", since.toString())

    /** Kept for what an earlier version called it: an emulator that keeps its saves in app storage is looked for there at once. */
    fun addByLooking(found: InstalledEmulator) {
        if (store.chosen(found.emulator.id) == false) turnOn(found.emulator.id, found.label) else { due(found.emulator.id, 0); kotlin.concurrent.thread { sync("look") } }
    }

    /**
     * An emulator was on the screen from [openedAt] and has been left (PR-FIND-2, PR-FIND-1). Some finish writing only some seconds after:
     * true when no new save was seen yet, and it is to be asked once more, as the [last] time. One whose saves are not found
     * yet, or whose folder got no new save while it was open, is looked for: by what changed while it was open.
     */
    fun used(emulatorId: String, openedAt: Long, last: Boolean = true, now: Long = System.currentTimeMillis()): Boolean {
        if (openIs?.emulator?.id == emulatorId) keepPlaying()
        noteLeft(emulatorId, openedAt, now)
        if (!Emulators.synced(emulatorId) || skipped(emulatorId) || emulatorId == RETROARCH) return false
        placeOwed += emulatorId
        store.setText("open:$emulatorId", "${minOf(openedAt, opened(emulatorId)?.first ?: openedAt)}\t$now")
        noteChanges(emulatorId)
        val known = store.chosen(emulatorId) == true && !looking(emulatorId)
        // A save written in its folder while it was open: the emulator was seen saving there (PR-SYNC-5).
        val wrote = if (known) wroteSince(emulatorId, openedAt) else null
        Diag.detail("$emulatorId was left: " + when (wrote) { true -> "it saved where it is known to"; false -> "no new save where it is known to save"; null -> "not known whether it saved" })
        if (wrote == true) markLive(emulatorId)
        // It wrote no save where it is known to, but it made a save state where its states are: it is where it was, and is not
        // looked for anywhere else. The state goes without waiting for a search of the device (PR-STATE-1: as fast as saves).
        val madeState = wrote == false && runCatching {
            val kind = StateLines.of(emulatorId)?.kind ?: return@runCatching false
            statesFolderOf(emulatorId)?.let(::stateFolderAt)?.files()?.let { files -> io.github.anakin06labs.pixelrelay.core.StateScanner.scan(files, kind.parse, kind.sentAs).any { it.modifiedMillis >= openedAt } }
        }.getOrNull() == true
        if (madeState) Diag.detail("$emulatorId made a save state where its states are known to be")
        // The folder it had is gone, as with an earlier installation: where it saves now is known from nothing but what it wrote.
        val lost = unplaced(emulatorId) || given(emulatorId)?.let { !locked(it) && !File(it).isDirectory } == true
        if (!known || severalPlaces(emulatorId).isNotEmpty() || (wrote == null && lost) || (wrote == false && !madeState) || (wrote == true && !wroteGame(emulatorId, openedAt))) due(emulatorId, openedAt)
        val done = last || (wrote == true && wroteGame(emulatorId, openedAt))
        store.setFlag("wide:$emulatorId", last)
        if (done) asOpened.remove(emulatorId)
        return !done
    }

    /** How the files were where an emulator's saves are looked for, as it was opened; and those that had changed as it was left. */
    private val asOpened = java.util.concurrent.ConcurrentHashMap<String, Map<String, Long>>()
    private val changedIn = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()

    private fun filesOf(id: String, found: InstalledEmulator?): Map<String, Long> = (placesFor(id, found) + homesOf(id)).distinct()
        .flatMap { place -> runCatching { treeAt(place)?.files() }.getOrNull().orEmpty().map { "$place/${it.key}" to it.value } }.toMap()

    /** What changed while an emulator was open, whatever date it has: some date a save back. This app's own writes are left out. */
    private fun noteChanges(id: String) {
        val before = asOpened[id] ?: return
        // Another was opened since: what changed after that may be its doing, whatever date it has.
        if (changedIn.containsKey(id) && nextOpened(id) != null) return
        val until = nextOpened(id)?.minus(2_000) ?: Long.MAX_VALUE
        val now = runCatching { filesOf(id, installedHere().firstOrNull { it.emulator.id == id }) }.getOrNull() ?: return
        changedIn[id] = now.filter { (path, at) -> before[path] != at && at <= until && !io.github.anakin06labs.pixelrelay.core.OwnWrites.has(path, at) }.keys
    }

    /** The games whose save was, as an emulator was opened, one and the same in the folder it is followed in and in another: "folder, tab, game". */
    private val alike = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()

    /** Saves are copied to a new folder, and the emulator is then pointed at it: what it writes there goes on from the copy (PR-FIND-2). */
    private fun noteAlike(id: String, files: Set<String>) {
        alike.remove(id)
        val count = layoutOf(id)?.takeIf { Emulators.familyOf(id) !in CARD_EMULATORS } ?: return
        runCatching {
            val found = mutableSetOf<String>()
            for (source in SaveSources.under(id)) {
                val homes = source.tree(this) as? io.github.anakin06labs.pixelrelay.core.HomesTree ?: continue
                fun plain(path: String) = path.substringAfterLast('/').substringBeforeLast('.')
                val names = homes.files().keys.mapTo(HashSet(), ::plain)
                val elsewhere = files.filter { path -> plain(path) in names }
                for (place in placesFor(id, null)) for (hit in io.github.anakin06labs.pixelrelay.core.SaveFinder.find(elsewhere.filter { it.startsWith("$place/") }.map { it.removePrefix("$place/") }, count)) {
                    val folder = if (hit.folder.isEmpty()) place else "$place/${hit.folder}"
                    source.treeIn(this, folder)?.let { homes.alike(it) }?.forEach { found += "$folder\t$it" }
                }
                // The folders it was seen to save in, wherever they are, and those picked for one game.
                for (folder in homesOf(id)) source.treeIn(this, folder)?.let { homes.alike(it) }?.forEach { found += "$folder\t$it" }
                for ((key, folder) in gameHomes(id)) source.treeIn(this, folder)?.let { homes.alike(io.github.anakin06labs.pixelrelay.core.OneGameTree(key, it)) }?.forEach { found += "$folder\t$it" }
            }
            alike[id] = found
        }.onFailure { Diag.error("copies of saves looked for", it) }
    }

    /**
     * Whether a game's files in two folders were the same as its emulator was opened, and [other]'s was not written since. What an emulator saves goes
     * on from what lay in that very folder, whichever way the folder came into use: seen to be another save, or not seen, it is not the next version of [other]'s (PR-SAFE-2).
     */
    private fun wereSame(source: SaveSource, key: String, home: String, other: String): Boolean =
        alike[source.emulator].orEmpty().let { "$home\t$key" in it && "$other\t$key" in it } && !sawWritten(source, key, other)

    /** Whether a game's file in one of an emulator's folders was seen to change while it was last open. */
    private fun sawWritten(source: SaveSource, key: String, home: String): Boolean =
        firstTitles(source).let { titles -> changedIn[source.emulator].orEmpty().filter { it.startsWith("$home/") }.map { it.removePrefix("$home/") }.let { below -> below.mapNotNull(source.named(below)).any { path -> source.finder(path)?.let { titles[it] ?: it } == key } } }

    /** Whether an emulator wrote a save where its saves are known to be, since [since]. Null when that cannot be seen now. */
    private fun wroteSince(id: String, since: Long): Boolean? =
        if (id in CARD_EMULATORS) newestSave(id)?.let { it >= since } else runCatching { SaveSources.under(id).mapNotNull { it.tree(this) as? io.github.anakin06labs.pixelrelay.core.HomesTree }.ifEmpty { return null }.any { it.writtenSince(since).isNotEmpty() } ||
            changedIn[id].orEmpty().any { path -> homesOf(id).any { path.startsWith("$it/") && layoutOf(id)?.invoke(listOf(path.removePrefix("$it/"))) == 1 } } }.getOrNull()

    /** Whether what it wrote is a save of the game it was playing, as far as both are known: another game's says nothing of where this one's goes (PR-FIND-2). */
    private fun wroteGame(id: String, since: Long): Boolean = runCatching {
        val game = playing(id) ?: return true
        SaveSources.under(id).all { source ->
            val keys = keysOf(source).filterValues { it.key == game }.keys
            keys.isEmpty() || homesOf(id).any { home -> keys.any { sawWritten(source, it, home) } } || (source.tree(this) as? io.github.anakin06labs.pixelrelay.core.HomesTree)?.writtenSince(since)?.any { it in keys } != false
        }
    }.getOrDefault(true)

    /**
     * Where an emulator's saves are looked for (PR-FIND-1): its own app storage on every storage, and the folders the
     * games are kept in. A place pointed at by hand (PR-FIND-1) is looked below instead.
     */
    private fun placesFor(emulatorId: String, found: InstalledEmulator?): List<String> {
        if (store.flag("pointed:$emulatorId")) return store.text("root:$emulatorId").orEmpty().split('\n').filter { it.isNotEmpty() }
        val packages = listOfNotNull(found?.packageName).ifEmpty { Emulators.known.firstOrNull { it.id == emulatorId }?.packages.orEmpty() }
        val apps = Storage.roots().flatMap { root -> packages.map { "${root.path}/Android/data/$it" } }
        return (apps + library.romsRoots.map { it.path }).distinct()
    }

    /** Tests only: which of these folders are there, for what is behind the unlock. */
    @Volatile internal var foldersForTest: ((List<String>) -> List<String>)? = null

    /** Which of these folders inside app storage are there. Null when that cannot be seen now. */
    private fun thereOf(folders: List<String>): List<String>? = foldersForTest?.invoke(folders) ?: if (!ProtectedAccess.paired(context)) null
        else runCatching { ProtectedAccess.withDevice(context) { adb -> adb.shell(folders.joinToString("; ") { "[ -d ${ProtectedAccess.quoted(it)} ] && echo ${ProtectedAccess.quoted(it)}" } + "; true").output.lines().map { it.trim() }.filter { it.isNotEmpty() } } }.getOrNull()

    @Volatile internal var grantsForTest: ((List<String>) -> List<String>)? = null
    /** Tests only: Android's record of picked folders, as the text it is. */
    @Volatile internal var recordForTest: (() -> String)? = null

    /** The folders the user gave these apps to write in, in Android's own folder picker (PR-FIND-1). Null when that cannot be asked now, or its answer cannot be read. */
    private fun grantedNow(packages: List<String>): List<String>? = grantsForTest?.invoke(packages) ?: recordForTest?.let { Grants.written(it(), packages) } ?: if (!ProtectedAccess.paired(context)) null
        else runCatching { ProtectedAccess.withDevice(context) { adb -> Grants.written(adb.shell("dumpsys activity permissions").output, packages) } }.getOrNull()

    /** Every folder the user gave these apps in that picker, to write in or only to read: their games' too. */
    private fun givenTo(packages: List<String>): List<String> = grantsForTest?.invoke(packages) ?: if (!ProtectedAccess.paired(context)) emptyList()
        else runCatching { ProtectedAccess.withDevice(context) { adb -> Grants.given(adb.shell("dumpsys activity permissions").output, packages) } }.getOrNull().orEmpty()

    /**
     * Where an emulator will save, by what it made when it was first opened, or by where its games are (PR-FIND-1).
     * Null while that is not known, or could be more than one folder.
     */
    private fun firstRun(id: String, found: InstalledEmulator?): String? {
        if (Emulators.familyOf(id) in FirstRun.BESIDE_GAMES) {
            val plays = Emulators.known.firstOrNull { it.id == id }?.plays.orEmpty()
            return library.flow.value.games.filter { it.here && it.system in plays }.mapNotNull { File(it.local!!.path).parent }.distinct().singleOrNull()
        }
        val first = FirstRun.of(id) ?: return null
        val packages = listOfNotNull(found?.packageName).ifEmpty { Emulators.known.firstOrNull { it.id == id }?.packages.orEmpty() }
        val own = Storage.roots().flatMap { root -> packages.map { "${root.path}/Android/data/$it/${first.own}" } }
        val there = thereOf(own.flatMap { base -> listOf(base) + first.signs.map { "$base/$it" } }).orEmpty().toSet()
        val bases = own.filter { base -> base in there && first.signs.all { "$base/$it" in there } }.toMutableList()
        if (first.anywhere) grantedNow(packages)?.let { picked ->
            // Android's record comes first and alone: the folder that was picked for it, or its own storage. No folder that only looks like one is
            // taken beside it, and none at all where it names none (PR-FIND-1): that may be a copy the player keeps.
            val made = picked.mapNotNull(first::madeIn).distinct()
            return (made.singleOrNull()?.takeIf { bases.isEmpty() } ?: inUse(first, (made + bases).distinct()) ?: made.singleOrNull() ?: bases.singleOrNull()?.takeIf { made.isEmpty() })?.let(first::savesIn)
        }
        if (first.anywhere) bases += onCard(id, first)
        // A folder left from an earlier setup looks the same: the one in use is the one the emulator writes in as it is opened (PR-FIND-1).
        val used = bases.singleOrNull() ?: bases.takeIf { it.isNotEmpty() }?.map { base -> File(base).list().orEmpty().toSet() }?.reduce { one, other -> one intersect other }
            ?.let { common -> bases.filter { writtenSinceOpened(id, it, common) } }?.singleOrNull()
        return used?.let(first::savesIn)
    }

    /** The folders on this device's storage that look like the ones an emulator makes, whose folder the user picks. */
    private fun onCard(id: String, first: FirstRun): List<String> {
        // Where a folder sits says nothing about whose it is (PR-FIND-1): one inside the folder RetroArch saves in is looked at like any
        // other. Only what a core of RetroArch's own keeps there is RetroArch's, see [coreFolders].
        val cores = coreFolders(Emulators.familyOf(id)).map { it.lowercase() }.toSet()
        return (Storage.roots() + library.romsRoots).filter { it.isDirectory }.flatMap { root ->
            root.walkTopDown().maxDepth(FIRST_RUN_DEPTH).onEnter { it.name != "Android" }
                .filter { it.isDirectory && it.path.lowercase() !in cores && first.signs.all { sign -> File(it, sign).isDirectory } }
                // One known to be another emulator's own, by more than its place inside RetroArch's saves folder, is that one's.
                .filter { ownerOf(it.path).let { owner -> owner == null || owner == RETROARCH || Emulators.familyOf(owner) == Emulators.familyOf(id) } }.map { it.path }.toList()
        }.distinctBy { runCatching { File(it).canonicalPath }.getOrDefault(it) }
    }

    /**
     * Where a folder that was picked is now, when it was renamed or moved by hand: Android's record, where it can be asked, still has it under the name it had. It is known
     * by its saves: every one that was synced is in it just as it was. An older copy the player keeps is not it (PR-FIND-2).
     */
    private fun renamedTo(id: String, /** Null when the record cannot be asked. */ picked: List<String>?, was: String): String? {
        val first = FirstRun.of(id) ?: return null
        if (picked != null && picked.none { sameFolder(first.savesIn(first.homeIn(it)), was) }) return null
        val saves = savesOf(id).filter { it.path != null && it.state in SYNCED }.mapNotNull { one -> ledger.look(one.key)?.uploadedHash?.let { one.key to it } }.toMap().ifEmpty { return null }
        return onCard(id, first).map(first::savesIn).filter { folder ->
            runCatching {
                val there = SaveSources.under(id).flatMap { source ->
                    val tree = source.treeIn(this, folder) ?: return@flatMap emptyList(); val games = keysOf(source); val whole = source.wholeKeyOf(this)
                    tree.files().keys.groupBy(whole).mapNotNull { (key, files) -> games[key]?.rom?.id?.let { rom -> "${source.id}:$rom" to BackupLedger.sha256(io.github.anakin06labs.pixelrelay.core.SaveBundle.pack(files.associateWith(tree::read))) } }
                }.toMap()
                saves.all { (key, hash) -> there[key] == hash }
            }.getOrDefault(false)
        }.singleOrNull()
    }

    /** Whether RetroArch's own record of what it has played names this core (PR-FIND-1). False when the record cannot be read. */
    fun retroArchRan(core: String): Boolean = runCatching { RetroArchRecord.played(context).any { it.core.equals(core, ignoreCase = true) } }.getOrDefault(false)

    /**
     * The folders inside RetroArch's saves folder that a core of RetroArch's keeps as the emulator of this family keeps its own:
     * the one under the core's own name, which RetroArch itself makes, and the older place without that name only when
     * RetroArch's own record shows that the core was played. Nothing else there is RetroArch's, whatever it looks like.
     */
    private fun coreFolders(family: String): List<String> {
        val (core, own, older) = CORES_LIKE[family] ?: return emptyList()
        val saves = if (besideGames) emptyList() else listOfNotNull(given(RETROARCH), runCatching { retroArchFolder(states = false) }.getOrNull()).distinct()
        return saves.flatMap { base -> listOf(File(base, own).path) + if (retroArchRan(core)) listOf(File(base, older).path) else emptyList() }
    }

    /**
     * Whether an emulator, open now, has written anything in this folder of its own since it was opened: a log or its settings, as
     * much as a save. Looked for only [under] what every folder in question has, as one may be inside another, with the games.
     */
    private fun writtenSinceOpened(id: String, folder: String, under: Set<String>): Boolean {
        val since = openedAt.takeIf { it > 0 && openIs?.emulator?.id == id }?.minus(5_000) ?: return false
        if (locked(folder)) return false
        return under.asSequence().flatMap { File(folder, it).walkTopDown().maxDepth(2) }.any { it.isFile && it.lastModified() >= since && !io.github.anakin06labs.pixelrelay.core.OwnWrites.has(it.path, it.lastModified()) }
    }

    /** Tests only: when an app was installed, in place of asking Android. */
    @Volatile internal var installedAtForTest: ((String) -> Long?)? = null
    /** When an app was installed. An update keeps that time; an app that was taken off and installed again has a new one. Null when Android does not say. */
    private fun installedAt(packageName: String): Long? = installedAtForTest?.let { return it(packageName) } ?: runCatching { context.packageManager.getPackageInfo(packageName, 0).firstInstallTime }.getOrNull()?.takeIf { it > 0 }

    /**
     * An emulator whose folder the user picks, and that was installed again since it was last seen, knows nothing of the folder it had
     * before: which one it uses now is only known from Android, or from its next save (PR-FIND-2). Until then what lies in the
     * old folder is not called synced (PR-SYNC-5).
     */
    private fun noteInstall(id: String, found: InstalledEmulator) {
        if (id == RETROARCH || store.chosen(id) != true || FirstRun.of(id)?.anywhere != true) return
        val now = installedAt(found.packageName)?.let { found.packageName + "\t" + it } ?: return
        val before = store.text("installed:$id")?.ifEmpty { null }
        if (before == now) return
        store.setText("installed:$id", now)
        if (before == null) return
        Diag.detail("$id was installed again: its folder is asked for")
        store.setFlag("again:$id", true); store.setFlag("live:$id", false); store.setFlag("alone:$id", false)
    }

    /** Whether the folder this emulator had holds a save written after it was installed again, and not by this app. */
    private fun savedHereSince(id: String): Boolean {
        val since = store.text("installed:$id")?.substringAfter('\t')?.toLongOrNull() ?: return false; val own = given(id) ?: return false
        return runCatching { SaveSources.under(id).any { source -> treeAt(own)?.files().orEmpty().any { (path, at) -> at > since && source.keyOf(path) != null && !io.github.anakin06labs.pixelrelay.core.OwnWrites.has("$own/$path", at) } } }.getOrDefault(false)
    }

    /** The saves folder Android says an emulator that was installed again was given. Null while it was given none, or that cannot be asked. */
    private fun givenAfresh(id: String, found: InstalledEmulator?): String? {
        val first = FirstRun.of(id)?.takeIf { store.flag("again:$id") } ?: return null
        val packages = listOfNotNull(found?.packageName).ifEmpty { return null }
        return grantedNow(packages)?.mapNotNull(first::madeIn)?.distinct()?.singleOrNull()?.let(first::savesIn)
    }

    /**
     * An emulator that has just been opened for the first time makes its folders then. Asked while it is open and its place is
     * not known: true when it is known now, and a look is owed (PR-FIND-1).
     */
    fun madeItsFolders(emulatorId: String): Boolean {
        if (store.flag("again:$emulatorId") && !skipped(emulatorId)) return givenAfresh(emulatorId, installedHere().firstOrNull { it.emulator.id == emulatorId }) != null
        if (store.chosen(emulatorId) != null || skipped(emulatorId) || !Emulators.synced(emulatorId) || emulatorId == RETROARCH) return false
        firstRun(emulatorId, installedHere().firstOrNull { it.emulator.id == emulatorId }) ?: return false
        due(emulatorId, 0)
        return true
    }

    /** Takes the folder an emulator made for its saves, before there is one in it (PR-FIND-1). One that saves beside its games is trusted at its first save. */
    private fun takeFirstRun(id: String, label: String, folder: String) {
        store.setText("several:$id", "")
        give(id, folder, label, byHand = false)
        if (Emulators.familyOf(id) !in FirstRun.BESIDE_GAMES) store.setFlag("alone:$id", true)
        activity.add("$label: its saves folder is ${shortPlace(folder)}. Its saves are synced from now on.")
        newlyLive(id)
    }

    /**
     * Looks for every emulator that is owed a look, in the places it is looked for in, by its own way of keeping
     * saves (PR-FIND-1). A newly installed emulator is owed one. One folder found is its folder; several wait for its
     * next save; none waits. Never on a timer: only what [due] asked for. A folder is listed once for every emulator.
     */
    private fun lookForSaves() {
        val installed = installedHere()
        // Before the redesign, setup wrote every emulator it was not given as not picked. Off is now a choice the user
        // makes (PR-FIND-6), so one that was only not picked is undecided again, and looked for like any other (PR-FIND-1).
        if (!store.flag("undecided-once")) {
            for (id in Emulators.known.map { it.id } + installed.map { it.emulator.id }) if (store.chosen(id) == false && !store.flag("skip:$id")) store.undecide(id)
            store.setFlag("undecided-once", true)
        }
        // A folder taken earlier for a place an emulator saves in, which holds no save of any game here: copies it makes of its
        // saves, mostly. It is let go, with a line that says so (PR-FIND-2). Not while the games here are not read yet.
        if (library.flow.value.read) for (id in store.chosenIds()) if (id != RETROARCH && store.chosen(id) == true && !gone(id)) {
            val extra = homesOf(id).drop(1)
            val kept = extra.filter { locked(it) && !ProtectedAccess.paired(context) || savesAGame(id, it) }
            if (kept.size != extra.size) {
                store.setText("homes:$id", kept.joinToString("\n"))
                for (gone in extra - kept.toSet()) activity.add("${Emulators.nameOf(id)}: ${shortPlace(gone)} holds copies of saves, not the saves of its games. The app has stopped looking there.")
            }
        }
        // App storage opened since an emulator was last looked for: those that could not be looked in there are looked for again.
        if (ProtectedAccess.paired(context)) for (id in store.textsStarting("relook:").filterValues { it == "1" }.keys) { store.setText("relook:$id", "0"); due(id, 0) }
        for (found in installed) {
            val id = found.emulator.id
            // RetroArch's folder is the one its own settings name (PR-FIND-2): found there, it is added at once.
            // Until then they are asked again at every look: they may not be readable yet, or name no folder that is there.
            if (id == RETROARCH && store.chosen(id) == null && !skipped(id)) {
                retroArchFolder(states = false)?.let { folder ->
                    give(RETROARCH, folder, found.label, byHand = false)
                    activity.add("${found.label}: saves found in ${shortPlace(folder)}, as its own settings say. Its saves are synced from now on.")
                    newlyLive(RETROARCH)
                }
            }
            if (id != RETROARCH && store.chosen(id) == null && !skipped(id) && Emulators.synced(id) && !store.flag("looked:$id") && (store.text("due:$id")?.toLongOrNull() ?: -1) < 0) due(id, 0)
            // A folder given by hand before the app looked by itself: looked at once, to see whether it is the one found (PR-SYNC-5, PR-FIND-1).
            if (id != RETROARCH && store.chosen(id) == true && !unplaced(id) && !trusted(id) && !store.flag("pointed:$id") && !looking(id) && !store.flag("checked:$id")) {
                store.setFlag("checked:$id", true); store.setFlag("confirm:$id", true); due(id, 0)
            }
        }
        // One that was installed again uses the folder it was given since. The one it had before is left as it is, and nothing recorded of
        // it is held against the new one: what the server has goes there, and a different save there is asked about (PR-FIND-2.5).
        for (found in installed) {
            val id = found.emulator.id
            noteInstall(id, found)
            if (store.chosen(id) == true && !skipped(id) && !unplaced(id) && homesOf(id).size > 1) livesElsewhere(id)?.let { moveTo(id, found.label, it) }
            if (!store.flag("again:$id") || skipped(id) || store.chosen(id) != true) continue
            // It has saved since in the very folder it had: that settles it. A save seen anywhere else does not.
            if (live(id) && savedHereSince(id)) { store.setFlag("again:$id", false); continue }
            val now = givenAfresh(id, found) ?: continue
            store.setFlag("again:$id", false)
            if (given(id)?.let { sameFolder(it, now) } == true) { store.setFlag("alone:$id", true); continue }
            takeFirstRun(id, found.label, now)
        }
        // A folder that is no longer where it was has been moved or renamed: its emulator's saves are looked for again, where they
        // are now (PR-FIND-2). Where they were says nothing of whose they are. Not while the storage it was on is out: that is no move.
        for (found in installed) {
            val id = found.emulator.id
            // One that was installed again has no folder yet: it is known by the one that is picked for it, or by a save, and never by a guess (PR-FIND-2.5).
            if (id == RETROARCH || store.chosen(id) != true || FirstRun.of(id)?.anywhere != true || store.flag("again:$id")) continue
            val was = given(id)?.ifEmpty { null } ?: continue
            if (locked(was) || File(was).isDirectory || Storage.roots().none { was.startsWith(it.path) && it.isDirectory }) continue
            // Where Android cannot be asked, one that only looks like it is no proof: its saves have to be in it, or its next save says where it is.
            val picked = grantedNow(listOf(found.packageName))
            // With no save of it ever synced there is nothing to know it by: it is found as at the first setup.
            val had = ledger.records().any { (key, record) -> recordOf(id, key) && record.uploadedHash != null }
            val now = (if (picked != null || !had) firstRun(id, found)?.takeIf { !sameFolder(it, was) } else null) ?: renamedTo(id, picked, was) ?: continue
            activity.add("${found.label}: its saves folder was moved.")
            takeFirstRun(id, found.label, now)
        }
        // One that saves beside its games is known by where they are: asked again when that changes (PR-FIND-1).
        for (found in installed) {
            val id = found.emulator.id
            if (store.chosen(id) != null || skipped(id) || !Emulators.synced(id) || id == RETROARCH) continue
            val sign = if (Emulators.familyOf(id) in FirstRun.BESIDE_GAMES) firstRun(id, found).orEmpty() else "asked"
            if (sign != store.text("first:$id").orEmpty()) { store.setText("first:$id", sign); if (sign.isNotEmpty() && (store.text("due:$id")?.toLongOrNull() ?: -1) < 0) due(id, 0) }
        }
        val owed = store.textsStarting("due:").mapNotNull { (id, since) -> since.toLongOrNull()?.takeIf { it >= 0 }?.let { id to it } }
        if (owed.isEmpty()) return
        val listed = HashMap<String, Map<String, Long>?>()
        for ((id, since) in owed) {
            store.setText("due:$id", "-1")
            // Not installed: it is looked for once it is back.
            if (gone(id)) { store.setText("due:$id", since.toString()); continue }
            if (skipped(id) || !Emulators.synced(id) || id == RETROARCH) continue
            val count = layoutOf(id) ?: continue
            val found = installed.firstOrNull { it.emulator.id == id }
            var reached = false
            val searched = searchFound.remove(id)
            var hits = placesFor(id, found).flatMap { place ->
                val files = listed.getOrPut(place) { runCatching { treeAt(place)?.files() }.getOrNull() } ?: return@flatMap emptyList()
                reached = true
                // After a use, only what changed while it was open: a save written then is the emulator's own doing.
                val changed = changedIn[id].orEmpty()
                val paths = if (since > 0) ownWork(id, files.filter { (path, at) -> (at >= since || "$place/$path" in changed) && !io.github.anakin06labs.pixelrelay.core.OwnWrites.has("$place/$path", at) }.mapKeys { "$place/${it.key}" }) { it !in changed }.keys.map { it.removePrefix("$place/") }.toSet() else files.keys
                val saves = paths.filter { path -> besideASave(id, path) { it in files } }
                Diag.detail("$id: ${files.size} files in ${shortPlace(place)}, ${paths.size} " + if (since > 0) "changed" else "looked at")
                io.github.anakin06labs.pixelrelay.core.SaveFinder.find(saves, count).map { (if (it.folder.isEmpty()) place else "$place/${it.folder}") to it.saves }
            }.distinctBy { it.first }
            // What only looks like its saves is not taken (PR-FIND-1): a folder known to be another emulator's is that one's, and where
            // RetroArch keeps its saves beside the games, a save beside a game says nothing until this emulator is seen to write one. After a use
            // the files themselves say whose they are, see [ownWork]: two emulators may save in one folder.
            if (!store.flag("pointed:$id")) hits = hits.filterNot { (folder, _) -> since == 0L && ownerOf(folder).let { it != null && Emulators.familyOf(it) != Emulators.familyOf(id) } || since == 0L && besideGames && store.chosen(RETROARCH) == true && library.romsRoots.any { sameFolder(it.path, folder) || folder.startsWith(it.path.trimEnd('/') + "/") } }
            // Of the folders with saves of one whose folder is picked, only those Android names: any other may be a copy the player keeps (PR-FIND-1).
            if (since == 0L && !store.flag("pointed:$id")) FirstRun.of(id)?.takeIf { it.anywhere }?.let { first ->
                grantedNow(listOfNotNull(found?.packageName).ifEmpty { Emulators.known.firstOrNull { it.id == id }?.packages.orEmpty() })?.let { picked ->
                    val may = picked.map { first.savesIn(first.homeIn(it)) }; hits = hits.filter { (folder, _) -> locked(folder) || may.any { sameFolder(it, folder) } }
                }
            }
            // Not known yet where it saves: the folder it made when it was opened says so before there is a save in it (PR-FIND-1). Among
            // several folders with saves it is the one; an emulator whose own storage it is saves there unless seen elsewhere (PR-FIND-2).
            if (store.chosen(id) == null && !store.flag("pointed:$id")) firstRun(id, found)?.let { made ->
                val card = Emulators.familyOf(id) in CARD_EMULATORS
                val among = hits.firstOrNull { sameFolder(it.first, made) }
                if (hits.isEmpty() && (!card || severalPlaces(id).isEmpty()) || !card && (among != null && hits.size > 1 || among == null && locked(made) && since == 0L)) {
                    takeFirstRun(id, found?.label ?: Emulators.nameOf(id), made)
                    hits = emptyList()
                    reached = true
                }
            }
            // A place that cannot be read right now says nothing about what is in it: the look is owed again.
            if (!reached && since == 0L) { due(id, since); continue }
            // Its own storage is behind the unlock: once that is opened, it is looked in (PR-SETUP-2, PR-FIND-1).
            if (hits.isEmpty() && placesFor(id, found).any { locked(it) && listed[it] == null }) { store.setText("relook:$id", "1"); if (since > 0) store.setFlag("behind:$id", true) }
            if (since == 0L) store.setFlag("looked:$id", true)
            // Nothing written where its saves are looked for: the rest of the device, once, for what changed while it was open (PR-FIND-2).
            if (hits.isEmpty() && since > 0 && store.flag("wide:$id") && !store.flag("pointed:$id")) {
                // Not while the device is asleep: that takes many times as long, and it would be kept awake for it. Looked again once it is awake.
                if (asleep) { due(id, since); continue }
                // Searched once this look is over and nothing waits for it (PR-SYNC-6); what it finds is taken up by the next.
                if (searched == null) { searchOwed[id] = { searchDevice(id, since, found?.packageName, count, reached) }; continue }
                hits = searched
            }
            Diag.detail("$id looked for" + (if (since > 0) " by what changed" else "") + ": " + hits.joinToString { shortPlace(it.first) + " (" + it.second + ")" }.ifEmpty { "nothing" })
            settleFound(id, found?.label ?: Emulators.nameOf(id), hits, written = since > 0)
        }
    }

    /** Searches of the whole device that are owed, by emulator, and what each found. */
    private val searchOwed = java.util.concurrent.ConcurrentHashMap<String, () -> Boolean>()
    private val searchFound = java.util.concurrent.ConcurrentHashMap<String, List<Pair<String, Int>>>()

    /** Whether the rest of the device holds a save an emulator wrote while it was open. Found, a look is owed that takes it up. */
    private fun searchDevice(id: String, since: Long, packageName: String?, count: (List<String>) -> Int, reached: Boolean): Boolean {
        val written = ownWork(id, changedOnDevice(since, packageName).filter { (path, at) -> !io.github.anakin06labs.pixelrelay.core.OwnWrites.has(path, at) })
        val hits = io.github.anakin06labs.pixelrelay.core.SaveFinder.find(written.keys.filter { path -> besideASave(id, path) { File(it).exists() } }.map { it.removePrefix("/") }, count).map { "/" + it.folder to it.saves }
        Diag.detail("$id: ${written.size} files changed on the device, saves in ${hits.size} folders")
        // None in a folder the emulator's own layout knows: a folder picked for the game that was played, inside the emulator (PR-FIND-2).
        if (hits.isEmpty() && pickedFolder(id, Emulators.nameOf(id), written.keys)) { due(id, since); return true }
        if (hits.isNotEmpty()) searchFound[id] = hits
        // A place that could not be read says nothing about what is in it: the look is owed again.
        if (hits.isNotEmpty() || !reached) due(id, since)
        return hits.isNotEmpty()
    }

    /** False for a file in a folder that only looks like one of the emulator's saves: what it keeps beside a save is not there (PR-FIND-1). */
    private fun besideASave(id: String, path: String, exists: (String) -> Boolean): Boolean =
        SaveSources.under(id).firstOrNull()?.marker?.let { it(path)?.let(exists) } ?: true

    /** For tests: what changed on the device since a moment, in place of looking. */
    @Volatile internal var changedForTest: ((Long) -> Map<String, Long>)? = null

    /** Every file changed on the device since a moment, by its full path: other apps' own storage left out, as no emulator can write there. */
    private fun changedOnDevice(since: Long, packageName: String?): Map<String, Long> {
        changedForTest?.let { return it(since) }
        val roots = Storage.roots().filter { it.isDirectory }.map { it.path }
        // Ordinary storage is read by the app itself: through the unlock, everything else that needs it would wait meanwhile.
        val plain = roots.flatMap { root -> changedIn(root, since) }.toMap()
        if (packageName == null || !ProtectedAccess.paired(context)) return plain
        return plain + runCatching<Map<String, Long>?> {
            ProtectedAccess.withDevice(context) { adb ->
                adb.shell(changedCommand(roots, packageName, (System.currentTimeMillis() - since) / 60_000 + 1)).output.lines()
                    .mapNotNull { line -> line.substringBefore(' ').toLongOrNull()?.let { line.substringAfter(' ') to it * 1000 } }.filter { (_, at) -> at >= since - 1_000 }.toMap()
            }
        }.getOrNull().orEmpty()
    }

    /**
     * Whether a folder holds a save of a game that is on this device, by this emulator's way of naming saves. Where the games here
     * are not known, nothing can be said against the folder, and it counts.
     */
    private fun savesAGame(id: String, folder: String): Boolean = SaveSources.under(id).any { source ->
        // A game is known to this emulator by the code read from its file, or, where a save is named after its game, by the file's own name.
        val games = runCatching { keysOf(source).keys }.getOrDefault(emptySet()) +
            // A game of a console it does not play is none of its games, whatever the file is called.
            library.onDevice.orEmpty().filter { game -> (source.platforms ?: source.states?.systems).let { it == null || game.system in it || io.github.anakin06labs.pixelrelay.core.Systems.of(game.system) == null } }.flatMap { listOf(it) + it.discs }.map { File(it.path).nameWithoutExtension }
        if (games.isEmpty()) return@any true
        // Each file is asked about as it lies in the folder and as it lies below it: emulators name a save either way.
        val files = runCatching { treeAt(folder)?.files()?.keys }.getOrNull() ?: return@any true
        val name = File(folder).name
        val keys = (files + files.map { "$name/$it" }).mapNotNull { path -> runCatching { source.finder(path) }.getOrNull() }
        // Nothing in it that this emulator's way of naming can read: nothing can be said against the folder.
        keys.isEmpty() || keys.any { it in games }
    }

    /** What a look found for one emulator. [written] when it went by what changed while the emulator was open. */
    private fun settleFound(id: String, label: String, found: List<Pair<String, Int>>, written: Boolean) {
        val hits = found.filter { (folder, _) -> mayLiveIn(id, folder) }
        // Installed again: what lies on the storage says nothing of the folder it will use.
        if (!written && store.flag("again:$id")) return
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
        // Installed again, and seen to save: the folder it saves in now is where all its saves are, and the one it had is left as it is
        // (PR-FIND-2.5). In more than one, or in none that holds a game that is here, nothing is known yet. The same for one that was seen to save
        // in a folder with its own folders around it: it lives there now, whole (PR-FIND-2.2).
        if (written && !card) {
            val other = hits.map { it.first }.filter { folder -> homesOf(id).firstOrNull()?.let { sameFolder(it, folder) } != true }
            if (unplaced(id) && other.isEmpty()) return markLive(id)
            val now = other.singleOrNull()?.takeIf { hits.size == 1 && savesAGame(id, it) }
            if (now != null && (unplaced(id) || store.chosen(id) == true && !looking(id) && livesIn(id, now))) return moveTo(id, label, now)
            if (unplaced(id)) return
        }
        // An emulator whose saves are known, seen to save in another folder: that game is followed there, and the others stay (PR-FIND-2).
        if (written && !card && store.chosen(id) == true && !looking(id) && severalPlaces(id).isEmpty() && !movedWhole(id, hits)) {
            markLive(id)
            // Only a folder that holds the save of a game that is here (PR-MATCH-4): copies an emulator makes of its saves under
            // other names, in a folder of their own, are not a place it saves a game in, and nothing is ever put there.
            for ((folder, _) in hits.filter { (folder, _) -> homesOf(id).none { sameFolder(it, folder) } && savesAGame(id, folder) }) {
                addHome(id, folder)
                activity.add("$label: a save is now in ${shortPlace(folder)}, where it was saved last.", about(null, id))
            }
            return
        }
        if (hits.size > 1) {
            // Nobody is asked: the folder it writes in next is the one (PR-FIND-1).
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
        // A place pointed at stays the place the app looks below; it is trusted once a save is seen (PR-SYNC-5).
        if (pointed) store.setFlag("pointed:$id", true)
        if (written) markLive(id) else if (!pointed) store.setFlag("alone:$id", true)
        when {
            before != null -> activity.add("$label: saves are now in ${shortPlace(folder)}, where it saved last.", about(null, id))
            pointed -> activity.add("$label: ${what(saves)} found in ${shortPlace(folder)}.")
            else -> { activity.add("$label: ${what(saves)} found in ${shortPlace(folder)}. Its saves are synced from now on."); newlyLive(id) }
        }
    }

    /** The places an emulator can be living in, as Android's record had them when it was last asked: the folders it makes its own in. */
    private fun placesOf(id: String): List<String> = store.text("places:$id").orEmpty().split('\n').filter { it.isNotEmpty() }

    /** Where another folder's coming into use shows first, for the watch: beside the one that is followed. */
    fun watchedPlaces(id: String): List<String> {
        val first = FirstRun.of(id); val tells = first?.tells ?: return emptyList(); if (!chosen(id)) return emptyList()
        return placesOf(id).filter { base -> !locked(base) && given(id)?.let { sameFolder(it, first.savesIn(base)) } != true }.map { File(it, tells).parent }
    }

    /**
     * The saves folder an emulator uses now, when that is another than the one that is followed: known before anything is saved there (PR-FIND-2.2).
     * Only folders that were picked for it in Android's own picker count, its own storage, and the one that is followed: a copy the player made is
     * none, whatever its date. In use is the one where the file it keeps for itself is the newest. Null where that is not clear: a file that is
     * missing or cannot be read, two of one time, or a save it made since in the folder that is followed. [ask]: Android's record is read again.
     */
    private fun livesNow(id: String, packages: List<String>, ask: Boolean): String? {
        val first = FirstRun.of(id)?.takeIf { it.anywhere } ?: return null; if (first.tells == null) return null; val own = given(id) ?: return null
        if (store.chosen(id) != true || skipped(id) || gone(id) || unplaced(id) || looking(id) || severalPlaces(id).isNotEmpty()) return null
        if (ask) {
            val picked = grantedNow(packages) ?: return null
            val private = Storage.roots().flatMap { root -> packages.map { "${root.path}/Android/data/$it/${first.own}" } }
            val there = thereOf(private.flatMap { base -> first.signs.map { "$base/$it" } }).orEmpty().toSet()
            store.setText("places:$id", (picked.mapNotNull(first::madeIn) + private.filter { base -> first.signs.all { "$base/$it" in there } }).distinct().joinToString("\n"))
        }
        val here = if (first.saves.isEmpty()) own else File(own).takeIf { it.name.equals(first.saves, ignoreCase = true) }?.parent ?: return null
        val places = placesOf(id).filter { !sameFolder(it, here) } + here
        if (places.size < 2 || !ask && places.any(::locked)) return null
        val (now, at) = newestOf(first, places) ?: return null; if (sameFolder(now, here)) return null
        val saved = runCatching { SaveSources.under(id).any { (it.tree(this) as? io.github.anakin06labs.pixelrelay.core.HomesTree)?.writtenSince(at + 2_000)?.isNotEmpty() == true } }.getOrDefault(true)
        return first.savesIn(now).takeIf { !saved }
    }

    /** Of these places the one the emulator uses, by the file it keeps for itself (PR-FIND-2.2). Null where the files do not say. */
    private fun inUse(first: FirstRun, places: List<String>): String? = newestOf(first, places)?.first

    private fun newestOf(first: FirstRun, places: List<String>): Pair<String, Long>? {
        val tells = first.tells ?: return null; if (places.size < 2) return null
        fun writtenAt(base: String): Long? {
            val at = if (locked(base)) runCatching { treeAt(File(base, tells).parent.replace('\\', '/'))?.files()?.get(File(tells).name) }.getOrNull() else File(base, tells).lastModified()
            return at?.takeIf { it > 0 && !io.github.anakin06labs.pixelrelay.core.OwnWrites.has("$base/$tells", it) }
        }
        val dates = places.associateWith { writtenAt(it) ?: return null }.entries.sortedByDescending { it.value }
        // A card keeps the time of a file to two seconds.
        return dates.first().takeIf { it.value - dates[1].value > 2_000 }?.toPair()
    }

    /** Follows each of these emulators to the folder it uses now. True when one uses another than it did. */
    private fun followPlaces(only: Set<String>?) {
        for (found in installedHere()) {
            val id = found.emulator.id; if (only != null && Emulators.familyOf(id) !in only) continue
            val now = runCatching { livesNow(id, listOf(found.packageName), only == null || placeOwed.remove(id)) }.onFailure { Diag.error("the folder $id uses", it) }.getOrNull() ?: continue
            Diag.detail("$id uses another of its folders now: ${shortPlace(now)}")
            // Said by the line below: not a second time as a folder that was changed.
            saidMoves += id; takeFirstRun(id, found.label, now)
        }
    }
    /** Emulators that were opened or left since: Android's record is read again for them in the next look. */
    private val placeOwed: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    private fun livesIn(id: String, folder: String): Boolean = !locked(folder) && FirstRun.of(id)?.around(folder) != null

    /** All of an emulator's saves are looked after in the folder it was seen to save in; the one before is left as it is. */
    private fun moveTo(id: String, label: String, folder: String) {
        saidMoves += id; give(id, folder, label, byHand = false); markLive(id)
        activity.add("$label: saves are now in ${shortPlace(folder)}, where it saved last.", about(null, id))
    }

    /** Of the folders an emulator was seen to save in, the one it lives in now when that is not its own: noted by an earlier version for one game alone. */
    private fun livesElsewhere(id: String): String? {
        fun newest(folder: String) = runCatching { treeAt(folder)?.files().orEmpty().filter { (path, at) -> !io.github.anakin06labs.pixelrelay.core.OwnWrites.has("$folder/$path", at) && SaveSources.under(id).any { it.keyOf(path) != null } }.values.maxOrNull() }.getOrNull() ?: 0L
        val other = homesOf(id).drop(1).filter { livesIn(id, it) }.maxByOrNull(::newest) ?: return null
        return other.takeIf { newest(it) > (given(id)?.let(::newest) ?: 0L) }
    }

    /** Whether an emulator's folder holds no save any more, and it was seen to save in one other: everything of it is there now (PR-FIND-2). */
    private fun movedWhole(id: String, hits: List<Pair<String, Int>>): Boolean = hits.size == 1 && homesOf(id).size == 1 &&
        runCatching { SaveSources.under(id).all { source -> source.tree(this)?.files()?.keys.orEmpty().none { source.keyOf(it) != null } } }.getOrDefault(false)

    /** Folders the app moved an emulator to by itself, and has said so: the move is not said a second time. */
    private val saidMoves = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /** Emulators that started syncing and have not been said outside the app yet (PR-DISKO-2). */
    fun liveNews(): List<String> = store.text("news:live").orEmpty().split('\n').filter { it.isNotEmpty() }

    /** The news was said outside the app; Disko says it once more the next time the app is opened. */
    fun liveNewsSaid() { store.setText("news:said", (store.text("news:said").orEmpty().split('\n') + liveNews()).filter { it.isNotEmpty() }.distinct().joinToString("\n")); store.setText("news:live", "") }

    /** The emulators said outside the app and not yet in the app. Taken once. */
    fun takeLiveNewsForApp(): List<String> = store.text("news:said").orEmpty().split('\n').filter { it.isNotEmpty() }.also { store.setText("news:said", "") }

    // ---- the status page and an emulator's page (PR-SCREEN-3, PR-SCREEN-5) ----

    /**
     * The marks (PR-SCREEN-3): all synced, something needs the user, a save on its way. A game that is missing on the server
     * has no mark at all: it is not looked after (PR-GAME-3). OFF is the gray sign setup counts such games under.
     */
    enum class Mark { SYNCED, NEEDS, GOING }

    /** What the status page says of an emulator, as a kind and in words. */
    enum class TileSay(val words: String) {
        /** Not known yet: the games here have not been read. */ UNREAD(""), GONE(NOT_INSTALLED), OFF("Off"), PAUSED("Paused"), LOCKED(NEEDS_UNLOCK), SAVE_ONCE("Save once to start"),
        UNREACHABLE(OUT_OF_REACH), STATES_UNREACHABLE(OUT_OF_REACH), /** Out of reach until Wi-Fi was on after a restart, or its card is back. */ WAITS(OUT_OF_REACH), TROUBLE(NOT_SYNCED), DECISION(""),
        NO_ANSWER(AWAY), REFUSED("Connect to the server again"), FAILED(LookEnd.FAILED.words), NO_FILES(LookEnd.NO_FILES.words),
        USAGE(NEEDS_USAGE), SYNCING("Syncing"), /** The same, on its way down. */ COMING("Syncing"), CHECKING(Engine.CHECKING), NEWER(NEWER_WAITS), NO_SAVES("No saves yet"), SYNCED("All synced"), LAST_SAVE(Engine.LAST_SAVE),
        /** A game of it has several saves and none is known to be the one in use: that game does not sync. */ UNTOLD("This save file is not synced");

        companion object {
            fun of(standing: LookEnd): TileSay = when (standing) {
                LookEnd.REFUSED -> REFUSED; LookEnd.FAILED -> FAILED; LookEnd.NO_FILES -> NO_FILES
                LookEnd.NO_ANSWER, LookEnd.SERVER_ERROR, LookEnd.FINE -> NO_ANSWER
            }
        }
    }

    /** One emulator on the status page: its mark, or none when it is dimmed, and the few words beside it. */
    data class Tile(val id: String, val name: String, val mark: Mark?, val say: TileSay, val dimmed: Boolean, /** When it was last saved in, as far as the app saw. */ val at: Long = 0, /** What more the large card says of one that is not installed. */ val note: String = "", val words: String = say.words)

    /** A save's own mark: what an emulator's tile takes the worst of (PR-SCREEN-3). Null for one that says nothing yet. */
    fun markOf(status: GameStatus): Mark? = standOf(status)?.let(::markOf)

    /** The mark of a verdict: one that waits only for its emulator to be closed is no question. */
    fun markOf(so: Verdict): Mark? = when (so.stand) {
        Stand.SYNCED -> Mark.SYNCED
        Stand.MOVING -> Mark.GOING
        Stand.NEEDS -> if (so.because == Because.NEWER) Mark.GOING else Mark.NEEDS
        // A transfer that failed is tried again by itself: nothing for the player to do (PR-SCREEN-3.4).
        Stand.NOT_SYNCED -> null
    }

    /** Of an emulator that is not installed: how many games it had saves of, and where those saves are, as far as it is known. */
    private fun leftNote(id: String): String {
        val games = gamesLeft(id).let { if (it == 0) "" else (if (it == 1) "1 game" else "$it games") + " · " }
        return when (left(id)) {
            Left.GOING -> "Last saves not on server yet"
            Left.SERVER -> if (games.isEmpty()) "" else games + "saves on your server"
            Left.DEVICE -> if (games.isEmpty()) "" else games + "saves on this device"
            Left.PART -> "Some saves may not be on server"
        }
    }

    /** The icon of an emulator that is not installed, as it was last seen. Reads a file. */
    fun lastIconOf(id: String): androidx.compose.ui.graphics.ImageBitmap? = Emulators.known.firstOrNull { it.id == id }?.packages.orEmpty().let { apps -> listOfNotNull(store.text("app:$id")?.ifEmpty { null }) + apps }.firstNotNullOfOrNull { Emulators.lastIcon(context, it) }

    /** What an emulator is called, also after it was taken off this device. */
    fun nameHere(id: String): String = if (gone(id)) store.text("label:$id")?.ifEmpty { null } ?: Emulators.nameOf(id) else Emulators.nameOf(id)

    private fun everySaveOf(emulatorId: String) = state.value.statuses.filter { ownedBy(it) == emulatorId }

    /** The saves here as setup counts them: synced, needing a decision, and passed over; the last is null when an emulator failed before its saves were known. */
    data class SavesCounted(val synced: Int, val needs: Int, val passed: Int?, /** The games here that the server lacks. */ val missing: Int = 0, /** The emulators whose games here are all missing there, by their family. */ val lacking: Set<String> = emptySet())
    /** Nothing is counted of an emulator with no save yet (PR-SETUP-1). */
    fun savesCounted(): SavesCounted {
        // What was found before says nothing of an emulator the last look could not see to.
        val failed = store.chosenIds().filter { !skipped(it) && !needsUnlock(it) && (outOfReach(it) || trouble.containsKey(it)) }.map(Emulators::familyOf).toSet()
        var synced = 0; var needs = 0; var passed = 0; val seen = mutableSetOf<String>()
        for (status in state.value.statuses) {
            val family = Emulators.familyOf(ownedBy(status))
            val good = status.state == GameState.IN_SYNC || status.state == GameState.SENT || status.state == GameState.RECEIVED
            val waits = status.state == GameState.FAILED || status.state == GameState.WAITING_FOR_SERVER || status.state == GameState.WAITING_FOR_EMULATOR || status.state == GameState.WRITING
            if (markOf(status) == Mark.NEEDS) { needs++; seen += family }
            else if (good && family !in failed) synced++
            else if ((good || waits) && (status.uncompared || romIdOf(status) != null)) { passed++; seen += family }
        }
        // What the server lacks is known only of games that were compared with it: until then it is not said that nothing was left out.
        val games = library.flow.value; val compared = games.comparedWith != null && games.comparedWith == store.serverUrl
        val here = if (compared) games.games.filter { it.here } else emptyList(); val there = here.filter { it.onServer }.map { it.system }.toSet(); val lacks = here.map { it.system }.toSet()
        return SavesCounted(
            synced, needs, passed.takeIf { compared && (it > 0 || (failed - seen).isEmpty()) }, here.count { !it.onServer },
            Emulators.known.filter { one -> one.plays.any { it in lacks } && one.plays.none { it in there } }.map { Emulators.familyOf(it.id) }.toSet(),
        )
    }

    /** The saves of one emulator, as the last look left them. */
    fun savesOf(emulatorId: String): List<GameStatus> = state.value.statuses.filter { ownedBy(it) == emulatorId && it.state != GameState.OTHER_COPY }

    /**
     * The status page (PR-SCREEN-5): one tile per emulator the app can look after that is installed here or looked after,
     * with the worst mark of its games (PR-SCREEN-3). A card never changes its place: one that needs the player is marked where it stands.
     */
    fun tiles(installed: List<InstalledEmulator> = installedHere()): List<Tile> {
        val ids = (installed.map { it.emulator.id } + store.chosenIds() + store.skippedIds().filter(::gone)).distinct().filter { Emulators.synced(it) && presence(it) != Presence.HIDDEN }
        fun name(id: String) = installed.firstOrNull { it.emulator.id == id }?.label ?: nameHere(id)
        fun out(id: String, say: TileSay) = if ((say == TileSay.UNREACHABLE || say == TileSay.STATES_UNREACHABLE) && outWaits(id, say == TileSay.STATES_UNREACHABLE) != null) TileSay.WAITS else say
        // The games here have not been read yet: which emulators there are is known, and how they stand is not (PR-SCREEN-2).
        if (!library.flow.value.read && library.romsRoots.isNotEmpty()) return ids.map { Tile(it, name(it), null, TileSay.UNREAD, false) }
        val tiles = ids.map { id ->
            val saves = savesOf(id)
            // Counted in games, as everything else is: a game with two saves is one game.
            val needs = saves.filter { markOf(it) == Mark.NEEDS }.map(::gameOf).distinct().size
            when {
                // It keeps its place, gray, until the player hides it or it is installed again (PR-MATCH-5).
                gone(id) -> Tile(id, name(id), null, TileSay.GONE, true, note = leftNote(id))
                skipped(id) -> Tile(id, name(id), null, TileSay.OFF, true)
                store.pausedAll -> Tile(id, name(id), null, TileSay.PAUSED, true)
                needsUnlock(id) -> Tile(id, name(id), null, TileSay.LOCKED, true)
                waiting(id) || !chosen(id) || unplaced(id) && standOf(id)?.because == Because.UNPLACED -> Tile(id, name(id), null, TileSay.SAVE_ONCE, true)
                outOfReach(id) || statesLost(id) -> Tile(id, name(id), null, out(id, if (outOfReach(id)) TileSay.UNREACHABLE else TileSay.STATES_UNREACHABLE), true)
                trouble.containsKey(id) -> Tile(id, name(id), null, out(id, trouble.getValue(id)), true)
                needs > 0 -> Tile(id, name(id), Mark.NEEDS, TileSay.DECISION, false, words = if (needs == 1) "1 game needs your decision" else "$needs games need your decision")
                // How they stood before says nothing of what the server has now (PR-SYNC-5).
                standing != LookEnd.FINE -> Tile(id, name(id), null, TileSay.of(if (standing == LookEnd.REFUSED && !refused) LookEnd.NO_ANSWER else standing), true)
                id in CARD_EMULATORS && cannotTell() && saves.any { it.state == GameState.WAITING_FOR_EMULATOR } -> Tile(id, name(id), null, TileSay.USAGE, true)
                // Not known yet how it stands, and a look is under way: it is being checked, and is not shown as if something were wrong (PR-SCREEN-2).
                // After the player's own press, or before the first look has ended: a look in the background is not seen (PR-SYNC-5.4).
                busy && (state.value.syncing || store.lastRunMillis == 0L) && saves.any { markOf(it) == null } -> Tile(id, name(id), Mark.GOING, TileSay.CHECKING, false)
                // By the one decision: each reason has its own word here, and none is left over (PR-SYNC-5.3).
                else -> standOf(id).let { so -> when (so?.because) {
                    null -> Tile(id, name(id), Mark.SYNCED, TileSay.NO_SAVES, false)
                    Because.PROVEN -> Tile(id, name(id), Mark.SYNCED, TileSay.SYNCED, false)
                    // Written this moment, or on its way: a home page in view beside the emulator says so, and not what was true before.
                    Because.WRITTEN -> Tile(id, name(id), Mark.GOING, TileSay.CHECKING, false)
                    Because.UPLOADING -> Tile(id, name(id), Mark.GOING, TileSay.SYNCING, false)
                    Because.DOWNLOADING -> Tile(id, name(id), Mark.GOING, TileSay.COMING, false)
                    Because.NEWER -> Tile(id, name(id), Mark.GOING, TileSay.NEWER, false)
                    Because.TWO, Because.HELD -> Tile(id, name(id), Mark.NEEDS, TileSay.DECISION, false, words = "1 game needs your decision")
                    Because.UNREAD -> Tile(id, name(id), null, out(id, TileSay.UNREACHABLE), true)
                    Because.NO_ANSWER -> Tile(id, name(id), null, TileSay.NO_ANSWER, true)
                    Because.FAILED -> Tile(id, name(id), null, TileSay.FAILED, true)
                    Because.PAUSED -> Tile(id, name(id), null, TileSay.PAUSED, true)
                    Because.UNPLACED -> Tile(id, name(id), null, TileSay.SAVE_ONCE, true)
                    Because.UNTOLD -> Tile(id, name(id), null, TileSay.UNTOLD, true)
                    Because.TOO_LARGE, Because.HERE_ONLY -> Tile(id, name(id), null, TileSay.TROUBLE, true)
                    // Every save agrees with the server, but the folder has not been seen written to.
                    Because.UNSEEN -> Tile(id, name(id), null, TileSay.LAST_SAVE, true)
                } }
            }
        }
        val stated = states.value.filter { it.path != null }.groupBy(::stateOwner)
        return tiles.map { tile -> tile.copy(at = maxOf(savesOf(tile.id).maxOfOrNull { savedAt(Entry(it.platform.orEmpty(), it.title, null, it)) } ?: 0, stated[tile.id]?.maxOfOrNull { it.atMillis } ?: 0)) }
    }

    /** Which game a save counts for: the one on the server, else its file here. Two games of one name are two (PR-MATCH-2). Only a save whose game is nowhere goes by its own name. */
    private fun gameOf(status: GameStatus): String = romIdOf(status)?.toString() ?: status.game ?: (status.platform.orEmpty() + "/" + status.title.lowercase())

    /** An emulator's page (PR-SCREEN-5): what needs the user, then its saves, each with its own mark. */
    data class Parts(val needs: List<GameStatus>, val saves: List<GameStatus>)

    fun partsOf(emulatorId: String): Parts {
        val saves = savesOf(emulatorId)
        val marks = saves.associateWith { markOf(it) }
        return Parts(saves.filter { marks[it] == Mark.NEEDS }, saves.filter { marks[it] != Mark.NEEDS })
    }

    /** Said once per emulator, and only once setup is behind: what setup found is said at its end instead (PR-SETUP-1). */
    private fun newlyLive(id: String) {
        if (!store.setupDone || store.flag("said:$id")) return
        store.setFlag("said:$id", true)
        store.setText("news:live", (liveNews() + id).distinct().joinToString("\n"))
    }

    // ---- games on a shared memory card ----

    /** The installed PS2 emulators whose memory cards are looked after: each one the user pointed at a cards folder for. */
    fun cardEmulators(): List<InstalledEmulator> =
        installedHere().filter { it.emulator.id in CARD_EMULATORS && !gone(it.emulator.id) && chosen(it.emulator.id) } +
            // One that is gone, for as long as what was last saved in it has not gone up.
            CARD_EMULATORS.filter { gone(it) && chosen(it) }.mapNotNull { id -> Emulators.known.firstOrNull { it.id == id }?.let { InstalledEmulator(it, store.text("app:$id")?.ifEmpty { null } ?: it.packages.first(), nameHere(id), null) } }

    /** The emulator a memory-card save belongs to, which its key says: "rom:12@armsx2" is ARMSX2's. Null for any other key. */
    private fun cardEmulatorOf(key: String): InstalledEmulator? = cardEmulators().firstOrNull { key.endsWith("@" + it.emulator.id) }

    /**
     * The memory cards an emulator plays with (PR-FIND-2.8), in the folder the user pointed at for it, wherever that is: the ones
     * its settings have in its slots, else the standard ones. Empty when it holds none yet; null when it cannot be reached right now.
     */
    private fun cardsOf(emulator: InstalledEmulator): List<CardFile>? {
        val id = emulator.emulator.id
        val folder = given(id) ?: return null
        var there = true
        val (all, settings) = if (locked(folder)) (ProtectedCard.inFolder(context, emulator.packageName, folder) ?: return null).let { there = it.there; it.cards to it.settings }
        else (File(folder).takeIf { it.isDirectory }?.listFiles() ?: return null).filter { it.isFile && it.name.endsWith(".ps2", ignoreCase = true) }.sortedBy { it.path }
            .map { PlainCard(it, File(context.filesDir, "undo/${emulator.packageName}-${it.name}")) { cardHeld(emulator.packageName) } } to
            File(folder).parentFile?.listFiles { file -> file.name.startsWith("PCSX2") && file.name.endsWith(".ini") }?.firstOrNull()?.let { runCatching { it.readText() }.getOrNull() }
        slotsSeen[id] = Slots(io.github.anakin06labs.pixelrelay.core.CardsInUse.names(settings), settings != null, there)
        val named = all.associateBy { it.path.substringAfterLast('/').substringAfterLast('\\') }
        val used = io.github.anakin06labs.pixelrelay.core.CardsInUse.of(named.keys.toList(), settings).map(named::getValue)
        // A save followed on a card that is not in use any more: that card is left as it is, and what is on the one in use is
        // compared with the server afresh, as in another folder (PR-FIND-2.5). An older save on it is asked about, never sent as progress.
        val left = (all - used.toSet()).map { it.path }.toSet()
        if (left.isNotEmpty()) ledger.forgetServer(places = true) { key -> recordOf(id, key) && ledger.look(key)?.sourcePath in left }
        return used.map { if (it is ProtectedCard) io.github.anakin06labs.pixelrelay.core.CardOnce(it, cardsRead) else it }
    }
    private val cardsRead = java.util.concurrent.ConcurrentHashMap<String, io.github.anakin06labs.pixelrelay.core.CardOnce.Kept>()

    /** The slots of an emulator that are on, as last read: the name of the card in each, whether its settings said so, and whether the place of the cards was read. */
    private class Slots(val names: List<String>, val told: Boolean, val there: Boolean)
    private val slotsSeen = java.util.concurrent.ConcurrentHashMap<String, Slots>()

    /**
     * The cards of an emulator's slots, the first slot first: each that is there, and in the place of one that is missing the one the emulator
     * would make itself, whatever the other slot holds (PR-CARD-1.5). So a save goes back to the card it was on, and one that was on none to the
     * first slot. A card is missing only where its place was read, and the emulator's settings or a save that was on it say its name:
     * what is out of reach is not (PR-MATCH-5.9). For an emulator that never had a save here, the folder need not be there yet (PR-FIND-1).
     */
    private fun inSlots(emulator: InstalledEmulator, cards: List<CardFile>): List<CardFile> {
        val id = emulator.emulator.id
        val standard = FirstRun.of(id)?.card ?: return cards; val folder = given(id) ?: return cards; val slots = slotsSeen[id] ?: return cards
        if (gone(id)) return cards
        val records = ledger.records().filterKeys { it.endsWith("@$id") }.values; val had = records.any { it.uploadedHash != null }
        return slots.names.mapNotNull { slot ->
            cards.firstOrNull { File(it.path).name.equals(slot, ignoreCase = true) }?.let { return@mapNotNull it }
            // The standard ones as this emulator writes them.
            val name = listOf(standard, standard.replace("001", "002")).firstOrNull { it.equals(slot, ignoreCase = true) } ?: slot
            val card = if (locked(folder)) ProtectedCard(context, emulator.packageName, "$folder/$name") else PlainCard(File(folder, name), File(context.filesDir, "undo/${emulator.packageName}-$name")) { cardHeld(emulator.packageName) }
            if (had && !(slots.there && (slots.told || records.any { it.sourcePath == card.path }))) null else io.github.anakin06labs.pixelrelay.core.FirstCard(card, alone = cards.isEmpty())
        }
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
            // In a look every game's is asked for at once (PR-SYNC-6); for a decision about one game, its own.
            override fun current(game: CardGame) = (if (look.get() == null) romm.channelSave(game) else try { romm.channelSaves(games)[game.fileId] } catch (error: Exception) { hears(LookEnd.of(error)); throw error }).also { if (it != null) asked[it.saveId] = game.rom }
            /** Whose each save is that the server named. */
            private val asked = HashMap<Long, RemoteRom>()
            override fun push(game: CardGame, card: ByteArray, expected: ChannelSave?) = onItsWay(emulatorId, true, game.rom) {
                onRecord(true, emulatorId, SyncRunner.keyFor(game.rom) + "@$emulatorId", game.rom.nameNoExtension, "", { said: ChannelSave? ->
                    if (said == null) Step.STOPPED to "the server has another save by now, and did not take it" else Step.CONFIRMED to io.github.anakin06labs.pixelrelay.core.Recorder.tie(said.md5, said.saveId)
                }) { romm.pushCard(game, card, expected, store.deviceId) }
            }
            private fun <T> fetched(save: ChannelSave, move: () -> T): T = asked[save.saveId].let { rom ->
                if (rom == null) move() else onRecord(false, emulatorId, SyncRunner.keyFor(rom) + "@$emulatorId", rom.nameNoExtension, save.md5, { _: T -> Step.RECEIVED to io.github.anakin06labs.pixelrelay.core.Recorder.tie(save.md5, save.saveId) }, move)
            }
            override fun unit(save: ChannelSave) = fetched(save) { romm.downloadSave(save.saveId, null) }
            override fun merge(save: ChannelSave, card: ByteArray) = fetched(save) { romm.mergeIntoCard(save, card, store.deviceId) }
            override fun pin(save: ChannelSave) { romm.pinSnapshot(save.snapshotId); remember(io.github.anakin06labs.pixelrelay.core.Pin(save.channelId, save.snapshotId)) }
        }
        val here = byCode(ps2Files(), { it.endsWith("@$emulatorId") }) { it.stem.uppercase() }
        return CardSyncRunner(ledger, games, server, here, quietMillis = if (quick) QUICK_QUIET_MILLIS else 60_000, soonMillis = if (quick) QUICK_QUIET_MILLIS else OPEN_QUIET_MILLIS, log = activity::add, moved = movedOf(emulatorId) { "rom:$it@$emulatorId" }, afterRead = ::beginStates, keySuffix = "@$emulatorId", pausedNow = { store.pausedAll }, only = onlyGame)
    }

    /** One pass over every PS2 emulator's memory cards. Returns the games' statuses and a problem to show, if any. */
    private fun syncCard(wanted: (String) -> Boolean): Pair<List<GameStatus>, String?> {
        val emulators = cardEmulators()
        if (emulators.isEmpty()) return emptyList<GameStatus>() to null
        val began = System.currentTimeMillis()
        val games = cardGames()
        val listed = System.currentTimeMillis()
        var problem: String? = null
        val statuses = emulators.flatMap { emulator ->
            val id = emulator.emulator.id
            val before = state.value.statuses.filter { onCard(it.platform) && it.key.endsWith("@$id") }
            // Not asked about in this look: the other PS2 emulator's save does not wait for it (PR-SYNC-2).
            if (!wanted(id)) return@flatMap before
            val cards = cardsOf(emulator)
                ?: run { problem = problem ?: "${emulator.label} saves are waiting: its folder cannot be reached right now."; trouble[id] = TileSay.UNREACHABLE; return@flatMap before }
            store.setText("cards:$id", cards.joinToString("\n") { it.path })
            Diag.times("cards of $id: games asked for in ${listed - began}ms, cards found in ${System.currentTimeMillis() - listed}ms")
            // No memory card in the folder yet: the emulator makes one as its first game starts, which is too late for that game's save.
            val used = inSlots(emulator, cards).ifEmpty { return@flatMap emptyList() }
            try {
                cardRunner(games, id).run(used, store.pausedAll).map(::shared).let { ofGame(it, before) }.let { now ->
                    trouble.remove(id)
                    // A card being written this moment is not read: what was known of the other saves on it stands.
                    val all = if (now.any { it.state == GameState.WRITING } && now.none { it.state == GameState.NO_GAME }) now + before.filter { it.state == GameState.NO_GAME } else now
                    if (!cannotTell()) all else all.map { if (it.state == GameState.WAITING_FOR_EMULATOR && "Close the emulator" in it.detail) it.copy(detail = "A newer save is on the server. Allow Usage access in Settings to put it on the memory card.") else it }
                }
            } catch (error: SavesFolderUnavailable) {
                problem = problem ?: "${emulator.label}: ${error.message}"
                inTrouble(id, error)
                before
            } catch (error: Exception) {
                // One emulator's cards failing, whatever the reason, never stops the next emulator's.
                Diag.error("memory card sync, $id", error)
                inTrouble(id, error)
                activity.add("${emulator.label} saves could not be synced: ${plainly(error)}")
                before
            }
        }
        return statuses to problem
    }

    /** What came of a decision, with the game's file the save was known to be of: without it the save would stand apart from its game until the next look. */
    private fun ofItsGame(done: GameStatus): GameStatus = state.value.statuses.firstOrNull { it.key == done.key && it.source == done.source }?.let { was -> done.copy(game = done.game ?: was.game, also = done.also.ifEmpty { was.also }) } ?: done

    /** Applies one of the user's decisions about a memory-card game. */
    fun decideCard(key: String, action: (CardSyncRunner, CardFile) -> GameStatus?) = atOnce {
        // Carried out by the emulator whose save it is, on the card that game's saves are on.
        val emulator = cardEmulatorOf(key) ?: return@atOnce
        val cards = cardsOf(emulator)?.let { inSlots(emulator, it) }?.takeIf { it.isNotEmpty() } ?: return@atOnce
        state.value = state.value.copy(running = true)
        val runner = runCatching { library.readyFor(knownGames()); cardRunner(cardGames(), emulator.emulator.id) }.getOrNull() ?: run { state.value = state.value.copy(running = false); return@atOnce }
        val result = runCatching { action(runner, runner.cardOf(key, cards)) }.getOrNull()?.let(::ofItsGame)
        publish(state.value.statuses.map { if (result != null && it.key == result.key) result else it }, state.value.problem, PRESSED)
    }

    /**
     * One pass in both directions. Safe to call from anywhere, any number of times: passes never overlap.
     * Problems are recorded for the user to see, not thrown.
     */
    fun sync(reason: String = "", only: Set<String>? = null) {
        // A look at some emulators alone needs what a whole look found first: the games, and where each emulator saves.
        // Not while the server is out of reach: whether it is back is found out by a whole look.
        fun few(named: Set<String>?) = named?.map(Emulators::familyOf)?.toSet()?.takeIf { one -> gamesSeen != null && heard == LookEnd.FINE && store.paired && store.firstSyncDone && one.isNotEmpty() && one.all { chosen(it) || it in cardEmulators().map { card -> card.emulator.id } } }
        val few = few(only)
        lastOnly = few
        val cameAt = System.currentTimeMillis()
        var stepped = 0
        // Whether this look was cut short, noted before the next one may begin: that one starts with a mark of its own.
        var cut = false
        do {
            // What a person pressed is let past first. Not from inside it: there it would wait for itself.
            while (presses.get() > 0 && !Thread.holdsLock(lock)) Thread.sleep(20)
            // So is a look at some emulators alone that waits, by a whole one that made way for it.
            if (few == null && cut && stepped <= 3) while (fewWaiting.get() > 0 && !Thread.holdsLock(lock)) Thread.sleep(20)
            stepsAside = stepped < 3 && !overdue()
            val steppedBefore = stepped
            if (few != null) fewWaiting.incrementAndGet()
            var began = false
            try { inOneLook { synchronized(lock) { if (few != null) { began = true; fewWaiting.decrementAndGet() }; if (few != null && reason == ASKED && few.all { seenSince(it, cameAt) }) cut = false else { look(reason, few); cut = cutShort; if (few == null && cut && fewWaiting.get() > 0) stepped++ } } } } finally { if (few != null && !began) fewWaiting.decrementAndGet() }
            // A save written while everything was being looked at does not wait for the rest: its emulator is seen to now, and the
            // whole look begins again after it (PR-SYNC-2). A game that writes without end does not hold the whole look up for ever.
            // It is read once it was left alone for its moment: looked at sooner it would be passed by, and wait for everything after all.
            if (few == null && cut && presses.get() == 0 && stepsAside && !Thread.holdsLock(lock)) untilLeftAlone()
            if (few == null && cut && presses.get() == 0 && stepsAside) few(askedFor.toSet().also(askedFor::removeAll)).also { if (it == null && stepped == steppedBefore) stepped++ }?.let { named ->
                stepped++; lastOnly = named
                inOneLook { look("meanwhile", named) }
                lastOnly = null
                // Asked for by the service: the whole look is made again later, and this one ends here.
                if (mayPutOff) { if (putOffSince == 0L) putOffSince = System.currentTimeMillis(); wholeOwed.set(true); wholeLater = true; return }
            }
            val found = if (cut) false else searchOwed.keys.toList().mapNotNull(searchOwed::remove).map { it() }.any { it }
        } while (cut || found)
    }

    /** Since when a look at everything has been put off for saves just written; 0 while none is. */
    @Volatile private var putOffSince = 0L
    /** It was put off for long enough: an emulator that saves again and again does not keep the others, and what comes from the server, waiting for ever. */
    private fun overdue() = putOffSince.let { it != 0L && System.currentTimeMillis() - it > putOffMillis }

    /** Whether a look that began after [asked] has seen to an emulator, with an answer from the server: what was asked for is done, and those that wait are not kept by doing it twice. */
    private fun seenSince(family: String, asked: Long) = !away && (lookedAtFor[family] ?: 0L) > asked && !writePending(family)

    /** Waits until the emulators that were asked for have left their saves alone, for no longer than one write needs, and not past a press. */
    private fun untilLeftAlone() {
        val until = System.currentTimeMillis() + OPEN_QUIET_MILLIS
        while (presses.get() == 0 && System.currentTimeMillis() < until) {
            val needs = if (justClosed()) QUICK_QUIET_MILLIS else OPEN_QUIET_MILLIS; val now = System.currentTimeMillis()
            if (askedFor.none { now - (wroteIn[it] ?: 0L) in 0 until needs }) return
            Thread.sleep(50)
        }
    }

    /** Where a look at everything stands: the emulator in hand, which one it is of how many. Null when none is under way (PR-SCREEN-2). */
    data class Progress(val name: String, val step: Int, val of: Int, /** The emulator, by its family; empty for the save states of all of them. */ val id: String = "")
    private val progressNow = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> get() = progressNow
    private var progressOf: List<String> = emptyList()
    private fun inHand(emulatorId: String) {
        val at = progressOf.indexOf(Emulators.familyOf(emulatorId)); if (at < 0) return
        progressNow.value = Progress(Emulators.nameOf(emulatorId), at + 1, progressOf.size, Emulators.familyOf(emulatorId))
    }

    /** The emulators a look was asked to see to alone, since the last one (PR-SYNC-2). A whole look is owed at the start. */
    private val askedFor: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val wholeOwed = java.util.concurrent.atomic.AtomicBoolean(true)

    /** A look is wanted: at [emulatorId] alone, whose save was written, left or sent from another device; or, with null, at everything. */
    /** A look through everything was asked for and has not been made yet. */
    fun wholeOwed(): Boolean = wholeOwed.get() || wholeLater

    fun ask(emulatorId: String?) { if (emulatorId == null) wholeOwed.set(true) else askedFor.add(Emulators.familyOf(emulatorId)) }

    /** The look that was asked for: at the emulators named since the last one, or at everything when that was asked or nothing was named. */
    fun syncAsked() {
        val whole = wholeOwed.getAndSet(false)
        // A whole look that was put off waits while a save has just been asked for: that one first.
        val putOff = wholeLater && askedFor.isNotEmpty() && !overdue()
        if (whole && putOff) wholeOwed.set(true)
        val named = if (whole && !putOff) null else askedFor.toSet().also(askedFor::removeAll).takeIf { it.isNotEmpty() }
        // A whole look sees to everything that was named before it began.
        val first = if (named == null && gamesSeen != null) askedFor.toSet().takeIf { it.isNotEmpty() } else null
        if (named == null) { wholeLater = false; askedFor.clear() }
        mayPutOff = true
        try {
            // Everything was asked for as well as some alone: those first, and everything right after them (PR-SYNC-2).
            if (named == null && first != null) sync(ASKED, first)
            sync(ASKED, named)
        } finally { mayPutOff = false }
    }

    /** The emulators the last look was for alone; null when it was a whole one. A save still being written is looked at again the same way. */
    @Volatile var lastOnly: Set<String>? = null
        private set

    /** When each emulator was last seen to write in its saves, by the app's own watch on its folders. */
    private val wroteIn = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** An emulator was seen to write a save now. What Android says of a file's time can be a moment behind; this is not (PR-SYNC-2). */
    fun wrote(emulatorId: String, at: Long = System.currentTimeMillis()) { wroteIn[Emulators.familyOf(emulatorId)] = at; writesNow.value++ }
    private val writesNow = MutableStateFlow(0)
    /** Changes with every save an emulator was seen to write: a page in view shows at once that it is not synced any more. */
    val writes: StateFlow<Int> get() = writesNow
    /** Whether a save of this emulator was written and not looked at yet, or is on its way at this moment: it is not called synced (PR-SYNC-5). */
    fun stirring(emulatorId: String): Boolean = writePending(emulatorId) || onItsWayNow(emulatorId)
    private fun onItsWayNow(emulatorId: String) = movingSave.value?.emulator == Emulators.familyOf(emulatorId)

    /** When each emulator was last seen to write a save or a save state, and not just something in its folder (PR-DISKO-1.9). */
    private val foundIn = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /**
     * Whether a save's file holds what it held at the last look (PR-DISKO-1.9): Gopher64 writes a game's save anew each time the game
     * is started. False wherever that cannot be told, as for a memory card or a save state. Reads the file: not on the screen's thread.
     */
    fun asLastSeen(id: String, path: String): Boolean = runCatching {
        val file = File(path).invariantSeparatorsPath
        fun below(folder: String?) = folder?.let { File(it).invariantSeparatorsPath + "/" }?.takeIf { file.startsWith(it) }?.let(file::removePrefix)
        for (source in SaveSources.under(id)) for (home in homesOf(id)) {
            val tree = source.treeIn(this, home) ?: continue
            // A path as it is asked for begins with the folder; one that Android tells of, with where the saves are in it.
            for (inside in listOfNotNull(below(tree.path), below(home)).flatMap { listOfNotNull(it, source.named(listOf(it))(it)) }.distinct()) if (source.keyOf(inside) != null) return Line(null, tree, stagingDir(source), source, this) { false }.asPacked(inside)
        }
        val plain = below(savesRoot?.path?.takeIf { id == RETROARCH && !locked(it) }) ?: return false
        val last = ledger.records().values.firstOrNull { !it.isCard && it.sourcePath.equals(plain, ignoreCase = true) }?.versions?.maxByOrNull { it.seenAtMillis } ?: return false
        last.hash == io.github.anakin06labs.pixelrelay.core.BackupLedger.sha256(File(path).readBytes())
    }.getOrDefault(false)

    /** An emulator wrote a file in its folders now: whether it is a save or a save state, which is noted. */
    fun found(emulatorId: String, file: File, at: Long = System.currentTimeMillis()): Boolean =
        runCatching { isSave(emulatorId, file) }.getOrDefault(false).also { if (it) { foundIn[Emulators.familyOf(emulatorId)] = at; written(emulatorId, file.name, at) } }

    /** Whether a file is a save or a save state of an emulator's, by its place in the emulator's folders. */
    private fun isSave(id: String, file: File): Boolean {
        val path = file.invariantSeparatorsPath
        fun below(folder: String?) = folder?.let { File(it).invariantSeparatorsPath + "/" }?.takeIf { path.startsWith(it) }?.let(path::removePrefix)
        if (Emulators.familyOf(id) in CARD_EMULATORS) { if (path.endsWith(".ps2", ignoreCase = true)) return true }
        else if (id == RETROARCH && io.github.anakin06labs.pixelrelay.core.SaveScanner.SAVE_EXTENSIONS.any { path.endsWith(it, ignoreCase = true) }) return true
        // Its other saves by their place below the emulator's folder, and whatever is in a folder that was picked for one game (PR-FIND-2).
        if (SaveSources.under(id).any { source -> (homesOf(id).map { source.treeIn(this, it)?.path } + treeOf(source)?.path).distinct().any { root -> below(root)?.let { source.named(listOf(it))(it) }?.let(source.finder) != null } }) return true
        if (gameHomes(id).values.any { below(it) != null }) return true
        if (id == RETROARCH && statesBeside) return isState(id, path) && library.linkedRoots.any { below(it.path) != null }
        val state = below(statesFolderOf(id)) ?: return false
        return isState(id, state)
    }
    private fun isState(id: String, path: String): Boolean = StateLines.of(id)?.kind.let { kind -> if (kind == null) io.github.anakin06labs.pixelrelay.core.StateScanner.parse(path.substringAfterLast('/')) != null else kind.parse(kind.sentAs(path)) != null }

    /** When the last look at one game alone began, by its emulator and the game's key: its save has been seen to since. */
    private val lookedAtGame = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** When the last look that saw to an emulator began. */
    private val lookedAtFor = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Whether an emulator was seen to write a save that no look has seen to yet: nothing of its is called synced meanwhile (PR-SYNC-5). */
    fun writePending(emulatorId: String): Boolean = Emulators.familyOf(emulatorId).let { (wroteIn[it] ?: 0L) > (lookedAtFor[it] ?: 0L) }

    /** Whether an emulator wrote too short a while ago for its saves to be read: they may still be being written. */
    private fun stillWriting(emulatorId: String, now: Long = System.currentTimeMillis()): Boolean =
        now - (wroteIn[Emulators.familyOf(emulatorId)] ?: 0L) in 0 until (if (quick) QUICK_QUIET_MILLIS else OPEN_QUIET_MILLIS)

    /** The emulators the last look left alone because they had just written: they are looked at again, alone, in a moment. */
    @Volatile var leftWriting: Set<String> = emptySet()
        private set

    /** Whether a whole look under way makes room for a save that was just written. */
    @Volatile private var stepsAside = true
    /** Looks at some emulators alone that wait for the one under way: what they are for is off the list by then. */
    private val fewWaiting = java.util.concurrent.atomic.AtomicInteger()
    /** Whether a look at everything stops here, before it has come to the saves, for one that was asked for or for a press. The first of all goes to its end. */
    private fun stopsFor(only: Set<String>?): Boolean = (only == null && gamesSeen != null && makesWay()).also { if (it) { cutShort = true; Diag.detail(madeWay()) } }
    private fun madeWay() = if (presses.get() > 0) "look stopped for a press" else "look made way for a save"
    private fun makesWay() = presses.get() > 0 || stepsAside && (askedFor.isNotEmpty() || fewWaiting.get() > 0)
    @Volatile private var wholeLook = true

    /** A whole look made way and is owed again: the service makes it in a while, not at once, so the next save does not wait for it either. */
    @Volatile var wholeLater = false
        private set
    @Volatile private var mayPutOff = false

    /** The states are looked at after a look at one emulator alone: the games are those the last whole look listed (PR-SYNC-2). */
    @Volatile private var statesAfterFew = false
    /** The look at the save states that goes beside the one under way, until it has begun. */
    private var statesWaiting: (() -> Unit)? = null
    private fun beginStates() { statesWaiting?.let { statesWaiting = null; Diag.detail("read, the states follow"); it() } }

    /** The server's games as the last whole look had them: a look at one emulator does not ask for them again (PR-SYNC-2, PR-SYNC-6). */
    @Volatile private var gamesSeen: List<RemoteRom>? = null

    /** The games for one decision: those the last look had while the server answers, so that a press does not wait for the whole list. */
    private fun knownGames(): List<RemoteRom> = gamesSeen?.takeIf { heard == LookEnd.FINE } ?: roms().first

    /** How long Restart waits for its emulator's save states before it opens the emulator again. */
    private val STATES_AWAITED_MILLIS = 20_000L

    /** Presses waiting for a look to make way (PR-SYNC-6). */
    private val presses = java.util.concurrent.atomic.AtomicInteger()

    /** The last look stopped before its end to let a press past: it is owed again, whole. Only read and set by whoever is looking. */
    @Volatile private var cutShort = false

    /** Does what a person pressed: a look under way stops before its next emulator, and begins again afterward with fresh lists (PR-SYNC-6). */
    private fun <T> atOnce(work: () -> T): T {
        presses.incrementAndGet()
        var waiting = true
        try { return synchronized(lock) { waiting = false; presses.decrementAndGet(); work() } } finally { if (waiting) presses.decrementAndGet() }
    }

    /**
     * Another main games folder is picked: between two looks, never under one, and RetroArch's folder is followed before the next. A look with the names of
     * the folders as they were and the files as they are would take one game's save for another's, where RetroArch keeps them beside the games. Not for the screen's thread.
     */
    fun changeFolders(work: () -> Unit) = atOnce { work(); runCatching { followRetroArch() }.onFailure { Diag.error("RetroArch's folder after a change of the games folder", it) }; Unit }

    private fun look(reason: String, only: Set<String>? = null) = synchronized(lock) {
        val began = System.currentTimeMillis()
        // A look asked for one game is for that game alone only while it is a look at that game's emulator alone (PR-DISKO-1).
        onlyGame = gameAsked.get()?.takeIf { only?.singleOrNull() == it.first }?.second
        try { lookAll(reason, only) } finally { if (sawOpen(only)) lookedFrom = maxOf(lookedFrom, began); onlyGame = null }
    }

    /** Whether the look under way has seen to all of the open emulator's saves. */
    private fun sawOpen(only: Set<String>?): Boolean = openIs?.emulator?.id?.let(Emulators::familyOf).orEmpty().let { open ->
        // One that was still writing was passed by: nothing was seen of it.
        !cutShort && onlyGame == null && (only == null || open in only) && open !in leftWriting && open !in passedBy
    }

    /** The one game the look under way is for, by its number on the server; null for a look at whole emulators (PR-DISKO-1). */
    @Volatile private var onlyGame: Long? = null
    /** The game a look was asked for, with its emulator: known only to the thread that asked, so no other look is narrowed by it. */
    private val gameAsked = ThreadLocal<Pair<String, Long>?>()

    /** What a look at one game found, with what was last found of every other game: those stand as they were. */
    private fun ofGame(now: List<GameStatus>, before: List<GameStatus>): List<GameStatus> =
        onlyGame?.let { one -> before.filterNot { romIdOf(it) == one } + now.filter { romIdOf(it) == one } } ?: now

    /**
     * A look at one game's save and save states in one emulator, and at nothing else (PR-DISKO-1): what Disko's Sync does
     * while a game is played. Nothing is forced either way: what is newer here goes up, what is newer there comes down or is
     * asked about, as in every look. A write of another game stays owed a look, and nothing of this emulator is called synced
     * for it. While the server is out of reach, or before the games were listed once, the look is the one the app makes by itself.
     */
    fun syncGame(emulatorId: String, gameKey: String) {
        // A game the server lacks is not looked after (PR-GAME-3).
        val rom = library.flow.value.games.firstOrNull { it.key == gameKey }?.rom?.id ?: return
        gameAsked.set(Emulators.familyOf(emulatorId) to rom)
        val began = System.currentTimeMillis()
        try { sync("this game", setOf(emulatorId)) } finally { gameAsked.remove() }
        if (Emulators.familyOf(emulatorId) !in leftWriting && !away) lookedAtGame[Emulators.familyOf(emulatorId) + " " + gameKey] = began
    }

    /**
     * Disko's Sync (PR-DISKO-1.3), for one game or, with null, for everything of its emulator. A save written in this moment is still
     * not read half (PR-SYNC-2.5): the press waits until it has been left alone for its seconds and then sends it. A game that
     * writes without end is given up on after [PRESS_MILLIS], and stays owed a look.
     */
    fun syncPressed(emulatorId: String, gameKey: String?) {
        val until = System.currentTimeMillis() + PRESS_MILLIS
        val rom = gameKey?.let { key -> library.flow.value.games.firstOrNull { it.key == key }?.rom?.id ?: return }
        while (true) {
            while (stillWriting(emulatorId) && System.currentTimeMillis() < until) Thread.sleep(100)
            if (gameKey != null) syncGame(emulatorId, gameKey) else { ask(emulatorId); syncAsked() }
            val writing = Emulators.familyOf(emulatorId) in leftWriting || state.value.statuses.any { it.state == GameState.WRITING && ownedBy(it) == emulatorId && (rom == null || romIdOf(it) == rom) }
            if (!writing || System.currentTimeMillis() >= until) return
            Thread.sleep(500)
        }
    }

    /** With [only], the look is at those emulators alone: every other one keeps what was last found of it (PR-SYNC-2). */
    private fun lookAll(reason: String, only: Set<String>? = null) = synchronized(lock) {
        if (reason == FIRST_SYNC) firstSyncAsked = true
        if (waitsForFirstSync) { settling = false; return@synchronized }
        cutShort = false
        wholeLook = only == null
        val lookBegan = System.currentTimeMillis()
        val writing = mutableSetOf<String>()
        // One that wrote a moment ago is left for the look that follows in a moment: what was last found of it stands meanwhile.
        // Asked once for each emulator, so that the whole of a look goes by one answer.
        val asked = HashMap<String, Boolean>()
        fun wanted(emulatorId: String): Boolean = Emulators.familyOf(emulatorId).let { family ->
            asked.getOrPut(family) { (only == null || family in only) && !stillWriting(family).also { if (it) writing += family } }
        }
        // One behind the unlock is left alone while the server is away. Asked only once the server was, in this look: it may just be back.
        passedBy = emptySet()
        fun left(emulatorId: String): Boolean = leftAlone(emulatorId).also { if (it) { passedBy = passedBy + Emulators.familyOf(emulatorId); store.setFlag("passed:$emulatorId", true) } }
        // The save states of the emulators asked about are seen to at the same time as their saves, not after them: a state
        // is large, and a memory card takes a while to read (PR-STATE-1: as fast as saves).
        val statesBegun = only != null && store.paired && store.firstSyncDone
        if (statesBegun) {
            val game = onlyGame
            statesWaiting = { statesAfterFew = true; syncStatesSoon(only, game) }
            // One way leads to what is behind the unlock: the save goes first, on its way or into its place, and the states follow it. A memory card
            // lets them go as soon as it is read.
            if (only.orEmpty().none { it in CARD_EMULATORS || homesOf(it).any(::locked) }) beginStates()
        }
        // An emulator left the screen moments ago and none is in front now: nothing is writing, so a moment of quiet is enough.
        quick = justClosed()
        ledger.quietOverride = if (quick) QUICK_QUIET_MILLIS else null
        if (stopsFor(only)) return@synchronized
        if (only == null) Emulators.refresh(context, store)
        runCatching { whoIsHere(); if (only == null) store.skippedIds().filter(::gone).forEach(::leftOff) }.onFailure { Diag.error("what is installed", it) }
        // Emulators are looked for before anything else: with none found yet, this is what finds the first (PR-FIND-1).
        // What RetroArch's settings say is known before anything is searched for: where it keeps its saves decides what a look-alike may be (PR-FIND-1).
        if (store.paired && only == null && hasAllFilesAccess()) runCatching { followRetroArch() }
        if (store.paired && hasAllFilesAccess()) runCatching { giveBack() }.onFailure { Diag.error("folders that are RetroArch's", it) }
        if (stopsFor(only)) return@synchronized
        if (store.paired && only == null) { readGrants(); runCatching { lookForSaves() }.onFailure { Diag.error("finding saves", it) }
            runCatching { for (found in installedHere()) lookForPicked(found.emulator.id, listOf(found.packageName)) }.onFailure { Diag.error("folders picked for one game", it) } }
        // An emulator that was left without a save where it is known to save may have been pointed at another folder: it is
        // looked for now, by the look at it alone, not at the next look at everything (PR-FIND-2). Only what is owed is searched.
        else if (store.paired && only != null && store.textsStarting("due:").any { (id, since) -> (since.toLongOrNull() ?: -1) >= 0 && Emulators.familyOf(id) in only })
            runCatching { lookForSaves() }.onFailure { Diag.error("finding saves", it) }
        if (stopsFor(only)) return@synchronized
        if (store.paired && hasAllFilesAccess()) runCatching { followPlaces(only) }.onFailure { Diag.error("the folders the emulators use", it) }
        var root = savesRoot
        if (root == null && (!store.paired || (cardEmulators().isEmpty() && SaveSources.all.none { chosen(it.emulator) }))) {
            // No emulator's saves to look at yet. The game library can still be shown.
            run { hearsAll(); publish(emptyList(), null) }
            library.refreshSoon()
            // The games the user picked go all the same: they need no emulator (PR-GAME-4).
            moveGames()
            return@synchronized
        }
        if (stopsFor(only)) return@synchronized
        settleFolderChange()
        if (!hasAllFilesAccess()) {
            // Said out loud: a revoked permission must not look like "all synced".
            return@synchronized run { hears(LookEnd.NO_FILES); publish(state.value.statuses, "File access is off. Open PixelRelay to allow it.") }
        }
        if (ledger.recovered) {
            // The record of what was synced was damaged and started afresh: check everything with the user first.
            ledger.recoveryHandled()
            activity.add("PixelRelay's records were damaged and have been rebuilt. A save that differs from your server's is asked about.")
        }
        // Nothing syncs without a server: setup does not finish until one is connected.
        if (!store.paired) return@synchronized run { hearsAll(); publish(emptyList(), null) }
        // A look at everything says where it stands: which emulator, of how many (PR-SCREEN-2).
        progressOf = if (only != null) emptyList() else (listOf(RETROARCH).filter(::chosen) + SaveSources.all.map { it.emulator }.filter(::chosen) + cardEmulators().map { it.emulator.id }).map(Emulators::familyOf).distinct()
        inHand(RETROARCH)
        // Its own trouble, whatever it is, never ends the look: the other emulators are still looked after (PR-SAFE-6).
        if (wanted(RETROARCH)) runCatching { followRetroArch() }.onFailure { Diag.error("RetroArch's settings", it); retroArchHeld = RETROARCH_TROUBLE; statesHeld = true }
        root = savesRoot
        // A device that was waiting for a plan before there were none goes on from here (PR-SYNC-1).
        if (!store.firstSyncDone) store.firstSyncDone = true
        val asPressed = pressed
        state.value = state.value.copy(running = true, syncing = asPressed)
        pressed = false
        val paused = store.pausedAll
        Diag.detail("pass start" + (if (paused) " (paused)" else "") + (only?.let { " for " + it.joinToString() } ?: ""))
        var problem: String? = null
        var statuses = state.value.statuses
        val bundled = mutableMapOf<String, List<GameStatus>>()
        val readNow = mutableSetOf<String>(); var raFailed = false
        try {
            val asked = android.os.SystemClock.elapsedRealtime()
            val (roms, reached) = if (only != null) gamesSeen!! to !away else roms()
            if (only == null) {
                Diag.times("games listed in ${android.os.SystemClock.elapsedRealtime() - asked}ms")
                broken = false; hears(if (reached) LookEnd.FINE else listSaid)
                if (reached) gamesSeen = roms
                library.readyFor(roms)
            }
            // Said at once, not when the look through the emulators ends: the screens show it as soon as it is known.
            // A break is said once it lasts, and then everywhere at once: not by this look, and not at its end (PR-SYNC-4.1).
            // One emulator's folder being out of reach is said, and every other emulator is still looked after.
            val held = retroArchHeld
            var files: SyncRunner? = null
            var raTrouble = false
            val alone = wanted(RETROARCH) && left(RETROARCH)
            val mine = if (!wanted(RETROARCH) || alone) {
                if (held != null) problem = held
                state.value.statuses.filter { it.source == null && !onCard(it.platform) }
            } else if (held != null) {
                problem = held
                state.value.statuses.filter { it.source == null && !onCard(it.platform) }
            } else try {
                if (only == null && makesWay()) throw io.github.anakin06labs.pixelrelay.core.GaveWay()
                files = root?.let { retroArch(roms, it) }
                Diag.times("retroarch: ready by ${android.os.SystemClock.elapsedRealtime() - asked}ms")
                inSaves(write = true) {
                    (files?.run(root!!, paused) ?: emptyList()).also { done ->
                        // What a core keeps beside a save goes with it (PR-MATCH-3). Its trouble is its own: the saves have been seen to.
                        if (!paused && reached && !away) root?.let { at -> runCatching { beside(roms).follow(done, at) }.onFailure { Diag.error("beside a save", it) } }
                    }.let { ofGame(it, state.value.statuses.filter { one -> one.source == null && !onCard(one.platform) }) }
                }
            } catch (made: io.github.anakin06labs.pixelrelay.core.GaveWay) {
                files = null; cutShort = true
                state.value.statuses.filter { it.source == null && !onCard(it.platform) }
            } catch (error: SavesFolderUnavailable) {
                problem = "RetroArch cannot sync: ${error.message}. Check the SD card."
                inTrouble(RETROARCH, error); raTrouble = true
                state.value.statuses.filter { it.source == null && !onCard(it.platform) }
            } catch (error: RommException) {
                throw error
            } catch (error: Exception) {
                // Nothing to do with the server, which its part of a look asks in its own way: an error on this device.
                files = null
                problem = RETROARCH_TROUBLE
                inTrouble(RETROARCH, error); raTrouble = true
                activity.add("RetroArch saves could not be synced: ${plainly(error)}")
                Diag.error("sync retroarch", error)
                state.value.statuses.filter { it.source == null && !onCard(it.platform) }
            }
            raFailed = raTrouble
            if (!raTrouble && wanted(RETROARCH) && !alone) trouble.remove(RETROARCH)
            if (wanted(RETROARCH)) Diag.times("retroarch looked at by ${android.os.SystemClock.elapsedRealtime() - asked}ms")
            statuses = mine.map { if (it.source == null) it.unless(retroArchPlayed) else it }
                .also { if (wanted(RETROARCH) && onlyGame == null) keptOnly = files?.takeIf { held == null }?.keptOnly.orEmpty().toList(); settling = files?.stillWriting == true || !alone && it.any { status -> status.state == GameState.WRITING } }
                // Card games are synced by their own pass below, not as files.
                .filterNot { onCard(it.platform) } + state.value.statuses.filter { onCard(it.platform) }
            // Every other emulator the user picked: each game's save files are bundled and synced like any other save.
            for (source in SaveSources.all) {
                // What is kept inside RetroArch's folder waits with it: the last of it stands.
                if (held != null && source.emulator == RETROARCH) continue
                if (!wanted(source.emulator) || left(source.emulator)) continue
                if (presses.get() > 0 || only == null && makesWay()) { cutShort = true; break }
                inHand(source.emulator)
                val began = android.os.SystemClock.elapsedRealtime()
                runCatching { syncSource(source, roms) }
                    .onSuccess {
                        if (it != null) readNow += source.emulator
                        // Its folder is known and nothing could be read there: how its saves stand is not known.
                        val unread = it == null && chosen(source.emulator) && !skipped(source.emulator) && !waiting(source.emulator) && (source.emulator != RETROARCH || savesRoot != null)
                        if (source.emulator != RETROARCH) { if (unread) trouble[source.emulator] = TileSay.UNREACHABLE else trouble.remove(source.emulator) }
                        // A core of RetroArch's that keeps no folder in RetroArch's saves has no saves there: what was said of one before does not stand (PR-FIND-1).
                        else if (it == null && savesRoot != null && !locked(store.savesFolder.orEmpty())) bundled[source.id] = emptyList()
                    }
                    .also { if (it.getOrNull() != null) Diag.times("${source.id} looked at in ${android.os.SystemClock.elapsedRealtime() - began}ms") }
                    .onFailure {
                        // A folder its emulator has not made yet holds no saves: that is not a failure, and nothing is said.
                        if (it is NoFolderYet) bundled[source.id] = emptyList()
                        else { inTrouble(source.emulator, it); activity.add("${source.name} saves could not be synced: ${plainly(it)}"); Diag.error("sync " + source.id, it) }
                    }
                    .getOrNull()?.let { movesOver(it); bundled[source.id] = ofGame(it, state.value.statuses.filter { one -> one.source == source.id }) }
            }
            if (writing.isNotEmpty()) settling = true
            // A save of any emulator still being written means another look is owed soon.
            if (bundled.values.any { list -> list.any { it.state == GameState.WRITING } }) settling = true
            if (standing != LookEnd.FINE && problem == null && !paused) problem = saidOf(standing)
        } catch (error: SavesFolderUnavailable) {
            problem = "Saves cannot sync: ${error.message}. Check the SD card."
        } catch (error: RommException) {
            hears(LookEnd.of(error)); if (standing != LookEnd.FINE) problem = saidOf(standing)
            Diag.error("sync pass, server", error)
        } catch (error: Exception) {
            // What failed may be the app itself: the server is not blamed for that (PR-SYNC-4).
            hears(LookEnd.of(error)); if (heard == LookEnd.FAILED) problem = "Could not sync: ${plainly(error)}" else if (standing != LookEnd.FINE) problem = saidOf(standing)
            Diag.error("sync pass", error)
        }
        if (presses.get() > 0 || only == null && makesWay()) cutShort = true
        // The emulators not reached keep what was last known of them, cards as well.
        if (!cutShort && only == null) cardEmulators().firstOrNull()?.let { inHand(it.emulator.id) }
        if (!cutShort && (only == null || CARD_EMULATORS.any(::wanted))) runCatching { syncCard { wanted(it) && !left(it) } }.onSuccess { (cards, cardProblem) ->
            statuses = statuses.filterNot { onCard(it.platform) } + cards
            movesOver(cards)
            // A card still being written is owed another look soon, like any other save.
            // Seconds later, also when nobody was seen to write it.
            cards.filter { it.state == GameState.WRITING && Emulators.familyOf(it.key.substringAfterLast('@')) !in passedBy }.also { if (it.isNotEmpty()) settling = true }.map { it.key.substringAfterLast('@') }.distinct().forEach { afterWriteMillis(emulatorId = it) }
            if (problem == null) problem = cardProblem
        }.onFailure { activity.add("Memory card sync failed: ${plainly(it)}"); Diag.error("memory card sync", it) }
        beginStates()
        // A bundled emulator's statuses replace its last ones when its pass ran; when it could not run, the last ones stand.
        statuses = statuses.filter { it.source == null } + SaveSources.all.flatMap { source ->
            bundled[source.id] ?: if (chosen(source.emulator)) state.value.statuses.filter { it.source == source.id } else emptyList()
        }
        if (problem != null && problem != store.lastProblem && problem != saidOf(standing)) activity.add(problem)
        // What the player asked for has its answer once its own tries are over. A break ends when a whole look had every answer.
        if (!cutShort && broken && asPressed) { calm.silentForThePlayer(); shows(heard) } else if (!cutShort && !broken && only == null) hearsAll()
        runCatching { lookAtUse(only) }.onFailure { Diag.error("last use", it) }
        val before = state.value.statuses
        leftWriting = writing.toSet()
        if (writing.isNotEmpty()) settling = true
        Diag.detail("pass done: " + statuses.groupingBy { it.state.name }.eachCount().entries.joinToString(", ") { "${it.value} ${it.key}" } + (problem?.let { "; problem: $it" } ?: ""))
        // What was seen to in this look has been seen to as of its start: a write after that is still owed one.
        // A look at one game has not seen to its emulator's other saves: a write there is still owed one (PR-SYNC-5).
        if (!cutShort && onlyGame == null) asked.forEach { (family, seenTo) -> if (seenTo && family !in passedBy) { lookedAtFor[family] = lookBegan; seenAgain(family) } }
        if (!cutShort && onlyGame == null) writtenSeen(asked.filterValues { it }.keys - passedBy - statuses.filter { it.state == GameState.WRITING }.map { Emulators.familyOf(ownedBy(it)) }.toSet() - writing.map(Emulators::familyOf).toSet(), lookBegan)
        if (!cutShort && only == null && !away && !paused) gamesSeen?.let { sendOwed(it, statuses) }
        if (!cutShort && onlyGame == null && !away && !paused) lastSavesOf(statuses, readNow + CARD_EMULATORS.filter { !trouble.containsKey(it) } + listOfNotNull(RETROARCH.takeIf { root != null && !raFailed })) { id -> only == null || Emulators.familyOf(id) in only }
        // Before anything is told of it: Disko is drawn from this the moment the result is out.
        if (sawOpen(only)) lookedFrom = lookBegan
        publish(statuses, problem)
        justSent.clear(); onTheWay.clear()
        // One that is gone is forgotten: should it come back, its old failures say nothing of it.
        if (!cutShort && only == null) calm.keep((state.value.statuses.map(::calmKey) + stateList.value.map(::calmKey)).toSet())
        // One that could not go is tried again soon, and is on its way until the tries are over (PR-SYNC-5.6).
        if (!cutShort && statuses.filter { it.state == GameState.FAILED && Emulators.familyOf(ownedBy(it)) !in passedBy && (only == null || Emulators.familyOf(ownedBy(it)) in only) }.map { standOf(it); calm.failed(calmKey(it)) }.any { it }) state.update { it.copy(settling = true) }
        announce(statuses, before)
        // What follows a look waits for the whole one.
        if (cutShort) { if (asPressed) pressed = true; progressNow.value = null; Diag.detail(madeWay()); return@synchronized }
        if (only == null) putOffSince = 0L
        // The save states follow: they are the last step of a look at everything.
        if (only == null) progressNow.value = progressNow.value?.let { Progress("Save states", it.of, it.of) }
        if (store.paired) releasePins()
        // Save states follow the saves, off this thread: they are large, and nothing should wait on them.
        statesAfterFew = only != null
        if (!statesBegun) syncStatesSoon(only)
        // The rest belongs to a whole look: the games, what is on its way down, and what is said once.
        if (only != null) return@synchronized
        library.lookedThrough()
        library.refreshSoon()
        // Downloads that were cut off go on (PR-GAME-4). No game goes up (PR-GAME-3).
        if (!away) moveGames()
        // An emulator that started syncing is said outside the app, once (PR-DISKO-2).
        val news = liveNews()
        if (news.isNotEmpty()) runCatching {
            SyncService.startedSyncing(context, news)
            liveNewsSaid()
        }.onFailure { Diag.error("started syncing", it) }
    }

    // ---- downloads go on (PR-GAME-4) ----

    /** Goes on with the downloads that were cut off. Pause holds them all (PR-GAME-4). */
    private fun moveGames() {
        if (!store.paired || store.pausedAll) return
        runCatching { library.kickDownloads() }.onFailure { Diag.error("games on their way down", it) }
    }

    /** What the server was last seen to hold: its saves, those on memory cards, and its save states. */
    private class There(val saves: Map<String, RommClient.HeldThere>, val cards: String, val states: String) {
        fun same(other: There) = saves.keys == other.saves.keys && cards == other.cards && states == other.states
    }
    @Volatile private var serverMark: There? = null
    /** What this device sent itself: found on the server a moment later, that is no other device's save. */
    private val sentHere: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** Whether nothing changed there but by this device's own sending, which can also make the oldest copy of the same save go. */
    private fun ownDoing(before: There, now: There): Boolean {
        val new = (now.saves - before.saves.keys).values; val own = new.filter { it.mark in sentHere }.map { it.slot to it.romId }.toSet()
        return new.isNotEmpty() && new.all { it.mark in sentHere } && (before.saves - now.saves.keys).values.all { (it.slot to it.romId) in own } && before.cards == now.cards && before.states == now.states
    }

    /**
     * The emulators whose saves changed on the server when it was last asked; null when that is not known, or is more than a look at some
     * emulators can see to: then everything is looked at. A save from another device waits for no other emulator (PR-SYNC-2.2).
     */
    @Volatile var movedIn: Set<String>? = null
        private set

    private fun changedIn(before: There, now: There): Set<String>? {
        // Save states are looked at as a whole.
        if (before.states != now.states) return null
        val changed = (now.saves - before.saves.keys).values + (before.saves - now.saves.keys).values
        val known = gamesSeen.orEmpty().map { it.id }.toSet()
        val families = changed.flatMap { one ->
            // A game that came to the server since its games were listed is found by a look at everything, and so is a line nothing here is known to keep.
            if (one.romId !in known) return null
            SaveSources.all.filter { slotOf(it) == one.slot }.map { it.emulator }.ifEmpty { if (ofRetroArch(one.slot)) listOf(RETROARCH) else return null }
        } + if (before.cards != now.cards) cardEmulators().map { it.emulator.id } else emptyList()
        return families.map(Emulators::familyOf).toSet().filter { chosen(it) }.toSet().ifEmpty { null }
    }

    /**
     * Whether the server's list of saves, or of save states, has changed since this was last asked. One small question, for
     * noticing a save another device sent without saying so; a pass then does the rest. Never thrown from.
     */
    /** A mark of every save the server holds that could be for this device. Those on memory cards are a list of their own there. */
    private fun savesThere(romm: RommClient): String = romm.savesMark() + cardsThere(romm)
    private fun cardsThere(romm: RommClient): String = knownHere().let { here -> if (cardEmulators().isEmpty()) emptyList() else CardGameCache.read(cardGameCache).orEmpty().filter { it.rom.id in here } }.let { if (it.isEmpty()) "" else romm.cardsMark(it) }

    /** Told when the server stops answering between two looks: Disko says so. */
    @Volatile var awayNews: () -> Unit = {}

    fun serverMoved(): Boolean {
        if (!store.paired || !store.firstSyncDone || store.pausedAll) return false
        movedIn = null
        val asked = runCatching { markNow() }
        // No answer, or an error for one: nothing may be called synced until there is one, and it is looked at again as soon as there is.
        val mark = asked.getOrNull() ?: run { hears(LookEnd.of(asked.exceptionOrNull()!!)); return false }
        // It answers again: a whole look says how everything stands.
        if (heard != LookEnd.FINE) { serverMark = mark; return true }
        val before = serverMark
        serverMark = mark
        // Not known what was there before: something may have come since, and one look too many is better than a save not seen.
        val same = before != null && (before.same(mark) || ownDoing(before, mark))
        if (!same) { movedIn = before?.let { changedIn(it, mark) }; Diag.detail(if (before == null) "the server's list is asked for the first time" else "the server's list has changed" + movedIn?.let { ": " + it.joinToString() }.orEmpty()) }
        return !same
    }

    /** A mark of everything the server holds that could be for this device: another mark means something changed there. */
    private fun markNow(): There {
        val romm = client()
        // Save states are a list of their own there, asked for only where they are looked after.
        return There(romm.savesHeld().associateBy { it.mark }, cardsThere(romm), if (statesOn && (statesRoot() != null || StateLines.all.any { chosen(it.emulator) && statesFolderOf(it.emulator) != null })) romm.states().map { "${it.id} ${it.md5}" }.sorted().hashCode().toString() else "")
    }

    /**
     * Connects a server. Everything recorded about any earlier server is forgotten (the saves' own
     * versions are kept), and nothing is sent or fetched until the user starts the first sync.
     */
    /**
     * Whether the device is new to its server: setup is not finished, and its "Sync" was not pressed for this server yet. Until then nothing
     * goes either way (PR-SETUP-1). That setup is open again on a device that is set up is not that: everything goes on meanwhile.
     */
    val waitsForFirstSync: Boolean get() = !store.setupDone && !firstSyncAsked && store.text(SetupSession.SYNCED_WITH).let { it == null || it != store.serverUrl }
    @Volatile private var firstSyncAsked = false

    fun connect(serverUrl: String, token: String, deviceId: String, scopes: List<String> = emptyList(), /** In a step of setup, whose last page has "Sync". */ inSetup: Boolean = false) = atOnce {
        if (store.paired && store.serverUrl == serverUrl) {
            // The same server, approved again: nothing it knows is forgotten.
            store.token = token
            store.deviceId = deviceId
            store.scopes = scopes.toSet()
            accepted = true
            activity.add("This device was approved again on ${named()}.")
            again()
            return@atOnce
        }
        firstSyncAsked = false
        // Another server connected in setup makes the device new: nothing goes either way before "Sync", and the app opens in setup until
        // then. Before the server is known here, so that no look slips in between. One connected from Settings has no such page, and is
        // synced with at once.
        // That it was set up before stays known: its games folders are kept, whichever is picked now (PR-SETUP-1.4).
        if (inSetup && store.setupDone && store.text(SetupSession.SYNCED_WITH) != serverUrl) store.setFlag(Library.SET_UP_BEFORE, true)
        if (inSetup && store.text(SetupSession.SYNCED_WITH) != serverUrl) store.setupDone = false
        store.scopes = scopes.toSet()
        store.serverUrl = serverUrl
        store.token = token
        store.deviceId = deviceId
        askAgain()
        forgetServer()
        // A server connected is when every emulator is looked for (PR-FIND-1).
        store.clearFlags("looked:")
        accepted = true
        activity.add("Connected to ${named()}.")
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
        check(reached && runCatching { client().currentSaves(); true }.getOrDefault(false)) { "The server cannot be reached right now." }
        library.readyFor(list)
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
            sourceRunner(source, list, stage).plan(stagingDir(source)).map { it.copy(source = source.id, platform = it.platform ?: source.platforms?.firstOrNull()) }
        }
        files + cards + bundles
    }

    /** The server, or the folders, changed: with a server, saves move from the first look (PR-SYNC-1), and what differs is a clash. */
    fun askAgain() {
        if (store.paired) store.firstSyncDone = true
        state.value = state.value.let { Snapshot(known(it.statuses), it.running, it.lastRunMillis, it.problem, settling = it.settling, standing = it.standing, drawn = it.drawn) }
    }

    /**
     * What can be said of each save. Until the first sync has started nothing is known to be on the
     * server, whatever an earlier sync found: a save it called synced is one waiting to be looked at.
     */
    private fun known(statuses: List<GameStatus>): List<GameStatus> =
        if (!store.paired || store.firstSyncDone) statuses
        else statuses.map { if (it.state == GameState.IN_SYNC || it.state == GameState.SENT || it.state == GameState.RECEIVED) it.copy(state = GameState.WAITING_FOR_SERVER) else it }

    @Volatile private var keptOnly: List<String> = emptyList()
    @Volatile private var settling = false

    /** When an emulator was last seen leaving the screen. Set by the service, which watches for it when it is allowed to. */
    @Volatile var closedAt = 0L
    @Volatile private var quick = false

    /** The screen is off: an emulator left open is stopped by Android and plays nothing, so it is as good as left (PR-SYNC-3). Set by the service. */
    @Volatile var asleep = false

    /** A look is under way, for saves or for save states. */
    val busy: Boolean get() = state.value.running || statesGoing
    /** Save states are being looked at, which follows every look at the saves. */
    val statesGoing: Boolean get() = statesBusy.get()
    /** When the last look at the save states that is over began, by the clock that runs on in sleep. */
    @Volatile var statesSeen = 0L
        private set

    /** A save or a save state was too fresh to be read at the last look, and has to be looked at again. */
    fun unsettled(now: Long = System.currentTimeMillis()): Boolean =
        state.value.settling || stateList.value.any { it.path != null && it.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.WAITING && now - it.atMillis in 0 until 15_000 }

    /** An emulator was left a moment ago and none is open, or the device sleeps: what it wrote is finished, and is read without the long wait. */
    private fun justClosed(): Boolean = asleep || System.currentTimeMillis() - closedAt < 90_000 && !Foreground.isOpen(context, EMULATOR_PACKAGES)

    /**
     * When a save too fresh to be read is looked at again (PR-SYNC-2): in a few seconds. One that is written without a pause cannot
     * be read before it stops, and is asked about less often after a while.
     */
    fun lookAgainMillis(now: Long = System.currentTimeMillis()): Long = if (justClosed()) SOON_MILLIS else if (writingSince.values.any { now - it in LONG_WRITING until LONG_WRITING * 30 }) SELDOM_MILLIS else {
        // What was left alone because it had just been written waits from its writing, not from the end of the look that left it.
        val written = leftWriting.mapNotNull(wroteIn::get).maxOrNull()
        if (written == null) OPEN_QUIET_MILLIS + 300 else (written + OPEN_QUIET_MILLIS + 100 - now).coerceIn(0, OPEN_QUIET_MILLIS + 300)
    }

    /** For each emulator: when it began to write, and when it last did. A pause of [PAUSE] ends that. */
    private val writingSince = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val lastWrite = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** A file in a saves folder was written: how soon to look (PR-SYNC-2). In a few seconds, each time, also while its emulator is open. */
    fun afterWriteMillis(now: Long = System.currentTimeMillis(), emulatorId: String = "", written: Long = now): Long {
        val family = Emulators.familyOf(emulatorId)
        if (now - (lastWrite.put(family, now) ?: 0L) !in 0 until PAUSE) writingSince[family] = now
        // The few seconds count from the writing, not from its being noticed.
        return if (justClosed()) SOON_MILLIS else if (now - (writingSince[family] ?: now) < LONG_WRITING) (OPEN_QUIET_MILLIS + (if (written < now) 100 else 300) - (now - written).coerceAtLeast(0)).coerceAtLeast(0) else SELDOM_MILLIS
    }

    /** Tells other devices what this pass did, and keeps what moved for the notification. */
    private fun announce(statuses: List<GameStatus>, before: List<GameStatus>) {
        // An emulator that could not be looked at keeps what was last said of its saves: that is not news.
        val news = statuses.filter { one -> before.none { it === one } }
        val sent = news.filter { it.state == GameState.SENT }
        val received = news.filter { it.state == GameState.RECEIVED }
        // The other devices are told whose saves went, so that they look at those alone (PR-SYNC-2).
        // Said already for those told as they went up; the rest, memory cards among them, are said here.
        val said = toldOf.toSet().also(toldOf::removeAll)
        (sent.mapNotNull { one -> runCatching { ownedBy(one) }.getOrNull() }.map(Emulators::familyOf).toSet() - said).takeIf { it.isNotEmpty() }?.let { rest -> store.serverUrl?.let { Nudge.send(it, rest) } }
        // What moved last is kept for the notification: it is the proof on a device that was asleep when a save arrived.
        // What this look itself moved is not news from the server: its list is read afresh, without a look for it. At once, not
        // when it is next asked: a save another device sends in between would be taken for this look's own (PR-SYNC-2.9).
        if (sent.size + received.size > 0) {
            serverMark = null
            kotlin.concurrent.thread(name = "the server's list", isDaemon = true) { runCatching { markNow() }.getOrNull()?.let { if (serverMark == null) serverMark = it } }
        }
        if (sent.size + received.size > 0) {
            val one = received.firstOrNull() ?: sent.first()
            // A save that arrived is said with the device it came from (PR-DISKO-2), as the server named it when it was fetched.
            val from = received.firstOrNull()?.let(::romIdOf)?.let(cameFrom::get)?.takeIf { it != store.deviceId }?.let { id -> deviceNames[id] ?: store.text("device:$id") }
            cameFrom.clear()
            store.lastMoved = Moved(shortTitle(one.title), sent.size + received.size, received.isNotEmpty(), System.currentTimeMillis(), from, runCatching { pageOf(one) }.getOrNull())
        }
        runCatching { savedInPlay(news) }.onFailure { Diag.error("the game being played", it) }
    }

    /** The page of the game a save is of, in the emulator whose save it is: the page that settles what is said of it (PR-DISKO-2). Null when its game is not listed. */
    internal fun pageOf(status: GameStatus): String? {
        val games = library.flow.value.games
        val key = status.game?.let { path -> games.firstOrNull { it.local?.path == path } }?.key ?: romIdOf(status)?.let { rom -> games.firstOrNull { it.rom?.id == rom }?.key } ?: return null
        return gamePage(key, library.saveOwner(Entry(status.platform.orEmpty(), status.title, null, status)))
    }

    /** The saves that went up in the look under way, by emulator and game, with when: the server has them from that moment. */
    private val justSent = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /**
     * Whether the save of the game being played in this emulator has gone up in the look under way, and the emulator has not
     * written since: it is on the server now, and Disko need not wait for the rest of the look to say so (PR-DISKO-1, PR-SYNC-2).
     */
    fun sentJustNow(found: InstalledEmulator): Boolean {
        val family = Emulators.familyOf(found.emulator.id)
        val key = playing(found.emulator.id)
        // While the game is not known, any save of this emulator that went up is the one that was waited for.
        val at = (if (key == null) justSent.filterKeys { it.startsWith("$family/") }.values.maxOrNull()
            else library.flow.value.games.firstOrNull { it.key == key }?.rom?.id?.let { justSent["$family/$it"] }) ?: return false
        return (wroteIn[family] ?: 0L) <= at
    }

    /** The emulators whose save the other devices were told of as it went up, in the look under way. */
    private val toldOf: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Moves one save, which Disko shows while an emulator is open (PR-DISKO-1). */
    private fun <T> onItsWay(emulatorId: String, up: Boolean, rom: RemoteRom?, file: String = "", move: () -> T): T {
        if (rom != null) {
            OpenDisko.moving(emulatorId, up, shortTitle(rom.nameNoExtension), rom.id); movingNow.value = movingWords(up, shortTitle(rom.nameNoExtension))
            movingSaveNow.value = MovingSave(up, shortTitle(rom.nameNoExtension), file, Emulators.familyOf(emulatorId), rom.id)
        }
        if (rom != null) movingSaveNow.value?.let { onTheWay[it.emulator + "/" + rom.id] = it }
        return try { move() } finally { movingNow.value = null; movingSaveNow.value = null }
    }

    /** The saves that began to move, by emulator and game, until it is known how that ended. */
    private val onTheWay = java.util.concurrent.ConcurrentHashMap<String, MovingSave>()

    /** A save whose move ended well: the server confirmed it, or it is in its place here (PR-SYNC-5). */
    data class Ended(val save: MovingSave, val atMillis: Long)
    private val endedNow = MutableStateFlow<Ended?>(null)
    val ended: StateFlow<Ended?> get() = endedNow

    /** What became of the saves of one emulator that moved: only what the save itself says at its end counts, and never that the move is over. */
    private fun movesOver(list: List<GameStatus>) {
        for (status in list) {
            val save = romIdOf(status)?.let { onTheWay[Emulators.familyOf(ownedBy(status)) + "/" + it] } ?: continue
            if (status.state == (if (save.up) GameState.SENT else GameState.RECEIVED)) { onTheWay.remove(save.emulator + "/" + save.romId); endedNow.value = Ended(save, System.currentTimeMillis()) }
        }
    }

    /** The numbers on the server of the game of this key: its own, and those of the other discs of one playlist. */
    fun romsOf(gameKey: String?): Set<Long> {
        val games = library.flow.value.games; val one = games.firstOrNull { it.key == gameKey } ?: return emptySet()
        val list = one.local?.playlist
        return (listOf(one) + if (list == null) emptyList() else games.filter { it.local?.playlist == list && it.system == one.system && File(it.local!!.path).parent == File(one.local!!.path).parent }).mapNotNull { it.rom?.id }.toSet()
    }

    /** The save that is moving at this moment, as the bottom card shows it (PR-SYNC-5): which way, its game, its file's name. */
    data class MovingSave(val up: Boolean, val title: String, val file: String, val emulator: String, val romId: Long)
    private val movingSaveNow = MutableStateFlow<MovingSave?>(null)
    val movingSave: StateFlow<MovingSave?> get() = movingSaveNow

    /** The save that is moving at this moment, in the home page's words; null when none is (PR-SCREEN-2). */
    private val movingNow = MutableStateFlow<String?>(null)
    val moving: StateFlow<String?> get() = movingNow
    fun movingWords(up: Boolean, title: String) = (if (up) "Uploading " else "Downloading ") + title + "."

    /** A transfer in which the connection was lost is a question without an answer like any other. */
    private fun <T> heard(move: () -> T): T = try { move() } catch (error: Exception) { if (LookEnd.of(error) == LookEnd.NO_ANSWER) hears(LookEnd.NO_ANSWER); throw error }

    /** The server's saves, with each one that goes or comes shown on its way. */
    private fun watched(emulatorId: String, server: SaveServer, roms: List<RemoteRom>, /** What its records are filed under. */ prefix: String): SaveServer = object : SaveServer by server {
        // Out of reach in the middle of a look, after it had listed its games: it is away, and the look says so
        // in its one way when it ends (PR-SYNC-4). An answer that is wrong is another matter, and is said as it is.
        override fun currentSaves() = try { server.currentSaves() } catch (error: Exception) { hears(LookEnd.of(error)); throw error }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean) =
            onItsWay(emulatorId, true, rom, fileName) {
                val md5 = RommClient.md5(data); val began = System.currentTimeMillis()
                onRecord(true, emulatorId, prefix + rom.id, rom.nameNoExtension, md5, { said: UploadResult -> when (said) {
                    is UploadResult.Stored -> Step.CONFIRMED to io.github.anakin06labs.pixelrelay.core.Recorder.tie(md5, said.saveId)
                    is UploadResult.Conflict -> Step.STOPPED to "the server has another save by now, and did not take it"
                } }) { heard { server.upload(rom, fileName, data, core, overwrite) } }.also { if (it is UploadResult.Stored) sentHere += "${it.saveId} $md5" }.also { if (it is UploadResult.Stored) justSent[Emulators.familyOf(emulatorId) + "/" + rom.id] = began }
            }
                // The other devices are told the moment it is there, not when the look is over (PR-SYNC-2).
                .also { if (it is UploadResult.Stored) { toldOf += Emulators.familyOf(emulatorId); store.serverUrl?.let { url -> runCatching { Nudge.send(url, setOf(Emulators.familyOf(emulatorId))) } } } }
        override fun download(save: io.github.anakin06labs.pixelrelay.core.RemoteSave) =
            onItsWay(emulatorId, false, roms.firstOrNull { it.id == save.romId }, save.fileName) {
                onRecord(false, emulatorId, prefix + save.romId, roms.firstOrNull { it.id == save.romId }?.nameNoExtension ?: save.fileName, save.md5, { _: ByteArray -> Step.RECEIVED to io.github.anakin06labs.pixelrelay.core.Recorder.tie(save.md5, save.id) }) { heard { server.download(save) } }
            }.also { save.fromDeviceId?.let { from -> cameFrom[save.romId] = from } }
    }

    /** The device each save fetched in the look under way was sent from, by the game's number on the server. */
    private val cameFrom = java.util.concurrent.ConcurrentHashMap<Long, String>()

    // ---- emulators outside RetroArch: each game's save files, bundled ----

    private fun stagingDir(source: SaveSource) = File(context.filesDir, "staging/${source.id}")

    /** A folder inside an emulator's protected data, as a save tree, once the device has been unlocked. */
    /**
     * A folder as a save tree, wherever it is: inside an app's hidden data it is reached through the unlock,
     * anywhere else it is an ordinary folder.
     */
    /** Tests only: a stand-in for a folder in app storage; null for one that cannot be reached. */
    @Volatile internal var treeForTest: ((String) -> io.github.anakin06labs.pixelrelay.core.SaveTree?)? = null
    fun treeAt(path: String, within: List<String> = listOf(".")): io.github.anakin06labs.pixelrelay.core.SaveTree? =
        if ("/Android/data/" in path) { treeForTest?.let { return it(path) }; if (ProtectedAccess.paired(context)) ProtectedTree(context, path, within) else null }
        else File(path).takeIf { it.isDirectory }?.let { io.github.anakin06labs.pixelrelay.core.FileTree(it) }

    /** Where an emulator's saves are, for showing. Null when they cannot be found. */
    fun treeOf(source: SaveSource): io.github.anakin06labs.pixelrelay.core.SaveTree? = runCatching { source.tree(this) }.getOrNull()

    /** Each game file's own key for this emulator, read from the file once and remembered by its path and size. */
    internal fun keysOf(source: SaveSource): Map<String, io.github.anakin06labs.pixelrelay.core.LibraryGame> = codesOf(source.id, source.platforms, gameKeys = source.gameKeys)

    /** The PS2 games on this device by the code on their disc, `SLUS-21242`. */
    private fun ps2Codes(only: io.github.anakin06labs.pixelrelay.core.LibraryGame? = null) = codesOf(PS2_CODES, CARD_PLATFORMS, only?.let(::listOf)) { file -> listOfNotNull(io.github.anakin06labs.pixelrelay.core.PspDisc.ps2(file)) }

    /** The PS2 discs on this device, by that code. */
    private fun ps2Files(): Map<String, List<LocalGame>> = codesOn(PS2_CODES, CARD_PLATFORMS, library.onDevice.orEmpty()) { file -> listOfNotNull(io.github.anakin06labs.pixelrelay.core.PspDisc.ps2(file)) }
        .flatMap { (game, keys) -> keys.map { it.uppercase() to game } }.groupBy({ it.first }, { it.second })

    /** For a game file that holds several titles: each further title, and the first of that file (PR-GAME-1). */
    internal fun firstTitles(source: SaveSource): Map<String, String> =
        // Before the games have been read, what was learned of them last time: a save must not look smaller for it.
        (if (library.flow.value.games.isEmpty()) runCatching { codeBook(source.id).readLines() }.getOrDefault(emptyList()).map { it.substringAfterLast('\t').split('/') }
        else keysOf(source).entries.groupBy({ it.value.key }, { it.key }).values).filter { it.size > 1 }.flatMap { titles -> titles.drop(1).map { it to titles.first() } }.toMap()

    /**
     * Whether a game's saves in an emulator cannot be synced, as far as that is known now (PR-FIND-8): by the table in [SaveSources], or
     * because its file was read and says no game's code. It asks nothing about the saves that are there: who asks has looked at them
     * first. Made once for a list of games. Nothing is read of a game file, and nothing is kept.
     */
    internal fun limitsOf(id: String): (io.github.anakin06labs.pixelrelay.core.LibraryGame) -> Boolean {
        val lines by lazy { if (id == RETROARCH) RetroArchRecord.played(context) else emptyList() }
        val files by lazy { io.github.anakin06labs.pixelrelay.core.PlayedFiles(library.onDevice.orEmpty().map { it.path }) }
        val books = mutableMapOf<String, Map<String, String>>()
        fun core(game: io.github.anakin06labs.pixelrelay.core.LibraryGame): String? = game.local?.let { file ->
            // The line of the file itself; else one whose file is not here any more, by its name.
            (lines.firstOrNull { io.github.anakin06labs.pixelrelay.core.PlayedFiles.same(it, file.path) } ?: lines.firstOrNull { !files.knows(it) && it.fileName.equals(file.fileName, ignoreCase = true) })?.core
        }
        return { game ->
            val file = game.local?.firstDisc ?: game.rom?.fileName.orEmpty()
            SaveSources.limited(id, game.system, file.substringAfterLast('/').substringAfterLast('.', "")) { core(game) } || game.local?.let { local ->
                codedBy(id, game.system)?.let { name -> books.getOrPut(name) { knownCodes(name) }[codeMark(local)]?.isEmpty() }
            } == true
        }
    }

    /** The same for one game being played, whose file is read for it. A save of its own, or a save state, comes first: then it is a game like any other. */
    internal fun unsupported(id: String, game: io.github.anakin06labs.pixelrelay.core.LibraryGame, status: GameStatus?): Boolean =
        (status == null || status.state == GameState.EMPTY) && states.value.none { it.path != null && stateOwner(it) == id && it.of(game) } && (limitsOf(id)(game) || !tellsItsSaves(id, game))

    /** Which book of codes an emulator's games of a system are looked up in. Null where a save goes by the file's name. */
    private fun codedBy(id: String, system: String): String? = if (Emulators.familyOf(id) in CARD_EMULATORS) PS2_CODES.takeIf { system in CARD_PLATFORMS }
        else SaveSources.under(id).firstOrNull { it.gameFiles != ANY_FILE && (it.platforms == null || system in it.platforms) }?.id

    /** Whether this game's file says which of an emulator's saves are its own. True where saves go by the file's name. */
    private fun tellsItsSaves(emulatorId: String, game: io.github.anakin06labs.pixelrelay.core.LibraryGame): Boolean {
        if (emulatorId in CARD_EMULATORS) return ps2Codes(game).isNotEmpty()
        val by = SaveSources.under(emulatorId).firstOrNull { it.gameFiles != ANY_FILE && (it.platforms == null || game.system in it.platforms) } ?: return true
        return codesOf(by.id, by.platforms, listOf(game), by.gameKeys).isNotEmpty()
    }

    /** The first game here of each code. */
    private fun codesOf(id: String, platforms: Set<String>?, of: List<io.github.anakin06labs.pixelrelay.core.LibraryGame>? = null, gameKeys: (File) -> List<String>): Map<String, io.github.anakin06labs.pixelrelay.core.LibraryGame> {
        val games = (of ?: library.flow.value.games).filter { it.local != null }.associateBy { it.local!!.path }
        val result = mutableMapOf<String, io.github.anakin06labs.pixelrelay.core.LibraryGame>()
        for ((game, keys) in codesOn(id, platforms, games.values.map { it.local!! }, gameKeys)) for (key in keys) result.getOrPut(key) { games.getValue(game.path) }
        return result
    }

    /**
     * What each of these files says it is, read from the file once and remembered as long as it is that file: by its path, size and
     * time. One at a time: the looks at saves and at states both ask, and neither may read what the other has half written.
     */
    private fun codesOn(id: String, platforms: Set<String>?, of: List<LocalGame>, gameKeys: (File) -> List<String>): Map<LocalGame, List<String>> = synchronized(codeBooks) {
        for (old in listOf("ids-$id.txt", "codes-$id.txt", "codes3-$id.txt")) File(context.filesDir, old).delete()
        val book = codeBook(id)
        val known = knownCodes(id).toMutableMap()
        var learned = false
        val result = linkedMapOf<LocalGame, List<String>>()
        for (game in of) {
            if (platforms != null && game.system !in platforms) continue
            val disc = game.firstDisc
            val at = codeMark(game)
            val keys = known[at] ?: runCatching { gameKeys(File(disc)) }.getOrDefault(emptyList()).joinToString("/").also { known[at] = it; learned = true }
            result[game] = keys.split('/').filter { it.isNotEmpty() }
        }
        if (learned) runCatching {
            // Whole or not at all: an app stopped in the middle would leave a code cut short.
            val part = File(book.parentFile, book.name + ".part")
            part.writeText(known.entries.joinToString("\n") { it.key.substringBeforeLast('|') + "\t" + it.key.substringAfterLast('|') + "\t" + it.value })
            java.nio.file.Files.move(part.toPath(), book.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
        result
    }
    private val codeBooks = Any()
    /** A file as such a book knows it: by its path, size and time. */
    private fun codeMark(game: LocalGame) = game.firstDisc.let { it + "|" + game.sizeBytes + "-" + File(it).lastModified() }
    private fun knownCodes(id: String): Map<String, String> = runCatching { codeBook(id).readLines().mapNotNull { line -> line.split('\t').takeIf { it.size == 3 }?.let { (it[0] + "|" + it[1]) to it[2] } }.toMap() }.getOrDefault(emptyMap())

    /**
     * What was read of the game files, for one kind of code. A file that said nothing is noted too, so it goes by another name
     * each time the app learns to read more: then every file is asked once more (last: playlists, compressed discs).
     */
    private fun codeBook(id: String) = File(context.filesDir, "codes4-$id.txt")

    private fun sourceRunner(source: SaveSource, roms: List<RemoteRom>, /** Null for one whose files are gone. */ stage: io.github.anakin06labs.pixelrelay.core.BundleStaging?): SyncRunner {
        return SyncRunner(
            ledger, roms.filter { source.platforms == null || io.github.anakin06labs.pixelrelay.core.Systems.canon(it.platform) in source.platforms }, watched(source.emulator, server(slotOf(source)), roms, "${source.id}:"), gamesOf(source, stage),
            mayWrite = { !mayHold(source.packages) }, running = { runNow(source.packages) }, startedIn = ::startedIn, began = { began(source.packages) },
            log = activity::add, unanswered = ::unanswered, moved = movedOf(source.emulator),
            // Bundles are this app's own files, one folder, each named after its game.
            emptyLayout = io.github.anakin06labs.pixelrelay.core.SaveLayout.FLAT,
            // Its own records, apart from RetroArch's and from every other emulator's.
            keyPrefix = "${source.id}:",
            pausedNow = { store.pausedAll },
            only = onlyGame,
        )
    }

    /** The name of an emulator's own line of saves on the server. */
    internal fun slotOf(source: SaveSource) = "pixelrelay-${source.line}"

    /** The server's number for the game a save's record is about, whichever emulator keeps the save. */
    fun romIdOf(status: GameStatus): Long? = status.key.substringAfter(':').substringBefore('@').toLongOrNull()

    /** One emulator's saves for one pass: its folders, and the bundles they are kept in step with. */
    private class Line(val homes: io.github.anakin06labs.pixelrelay.core.HomesTree?, tree: io.github.anakin06labs.pixelrelay.core.SaveTree, staging: File, source: SaveSource, engine: Engine, mayWrite: () -> Boolean) :
        io.github.anakin06labs.pixelrelay.core.BundleStaging(tree, staging, source.extension, source.wholeKeyOf(engine), mayWrite, byGameName = source.gameFiles == ANY_FILE)

    private fun stageOf(source: SaveSource): Line? =
        if (!chosen(source.emulator) || (source.emulator == RETROARCH && savesRoot == null)) null else treeOf(source)?.let { Line(it as? io.github.anakin06labs.pixelrelay.core.HomesTree, it, stagingDir(source), source, this) { !mayHold(source.packages) } }

    /** Packs each game's save files into its bundle, under the game's name when the game file is here. */
    private fun packSource(source: SaveSource, stage: io.github.anakin06labs.pixelrelay.core.BundleStaging) {
        val games = keysOf(source)
        stage.pack { key -> games[key]?.local?.stem ?: key }
        // Said once for each save, not on every pass.
        for ((key, why) in stage.unpackable) if (saidUnpackable.add(source.id + "/" + key)) {
            activity.add("${source.name}: one save is not synced (${games[key]?.let { it.rom?.nameNoExtension ?: it.local?.stem } ?: key}): $why.")
        }
        playedMeanwhile(stage.left) { it.startsWith(source.id + ":") }
    }

    /** Puts what a look brought in place. The saves its emulator wrote in the meantime are left, and named. */
    private fun unpackSource(source: SaveSource, stage: io.github.anakin06labs.pixelrelay.core.BundleStaging): Pair<List<String>, List<String>> {
        val early = stage.left.size
        try { return stage.unpack() to stage.left.drop(early) } finally { playedMeanwhile(stage.left.drop(early)) { it.startsWith(source.id + ":") } }
    }

    private val saidUnpackable = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /** One pass over one emulator's saves. Null when it is not looked after or its saves cannot be found. */
    private fun syncSource(source: SaveSource, roms: List<RemoteRom>): List<GameStatus>? {
        if (chosen(source.emulator)) runCatching { tiePicked(source) }.onFailure { Diag.error("folders picked for one game", it) }
        val stage = stageOf(source) ?: return null
        // Which file each game uses is seen before anything is read (PR-FIND-2). One now in another file has a save of its own there.
        fun apart() = store.text("apart:${source.id}").orEmpty().split('\n').filter { it.isNotEmpty() }.toSet()
        stage.homes?.settle(session(source.emulator), { key, home -> sawWritten(source, key, home) }, { key, home, other -> wereSame(source, key, home, other) }) { keys -> store.setText("apart:${source.id}", (apart() + keys).joinToString("\n")) }
        packSource(source, stage)
        apart().takeIf { it.isNotEmpty() }?.let { keys -> letApart(source, stage, keys); store.setText("apart:${source.id}", "") }
        val seen = sourceRunner(source, roms, stage).run(stagingDir(source), store.pausedAll)
        val (unpacked, played) = unpackSource(source, stage)
        val statuses = seen.map { it.unless(played) }
        for (one in statuses) if (one.state == GameState.RECEIVED && one.path !in stage.waiting) record.placed(one.key)
        val name = source.name
        // The game's own line says that its save arrived.
        if (unpacked.isNotEmpty()) Diag.detail("$name: ${unpacked.size} put in place")
        level(source, stage, statuses)
        // Every status says which emulator the save is kept by: that is what its page, its decisions and its restores go by.
        return statuses.map { told(source, stage, it) }
    }

    /** These games' saves are in a file of their own now: a version of every file is kept, and nothing recorded of the server is held against the new one. */
    private fun letApart(source: SaveSource, stage: Line, keys: Set<String>) {
        for (key in keys) {
            val bundle = stage.bundleOf(key) ?: continue
            val record = ledger.records().keys.firstOrNull { it.startsWith("${source.id}:") && ledger.look(it)?.sourcePath == bundle } ?: continue
            stage.homes?.copies(key)?.forEach { ledger.addVersion(record, stage.asSent(key, it)) }
            ledger.forgetServer(places = true) { it == record }
        }
    }

    /** After a look: the games that agree with the server are kept the same in every folder they are saved in. */
    private fun level(source: SaveSource, stage: Line, statuses: List<GameStatus>) {
        val agreed = statuses.filter { it.state in setOf(GameState.IN_SYNC, GameState.SENT, GameState.RECEIVED) && it.path !in stage.waiting && it.seen != false }
            .mapNotNull { status -> status.path?.let(stage::keyOfBundle)?.let { it to status.key } }.toMap()
        runCatching {
            stage.homes?.keepLevel(agreed.keys, !mayHold(source.packages)) { key, bytes -> ledger.look(agreed.getValue(key))?.versions?.any { it.hash == BackupLedger.sha256(stage.asSent(key, bytes)) } == true }
        }.onFailure { Diag.error("keeping ${source.id} level", it) }
    }

    /** A save's status with what is known of its file. */
    private fun told(source: SaveSource, stage: Line, status: GameStatus): GameStatus {
        val one = shared(status).copy(source = source.id, platform = status.platform ?: source.platforms?.firstOrNull())
        val key = status.path?.let(stage::keyOfBundle) ?: return one
        // It has arrived, and is not in the emulator's folder yet.
        stage.waiting[status.path]?.let { ready ->
            return one.copy(state = GameState.WAITING_FOR_EMULATOR, detail = if (ready) "A newer save is on the server. Close ${source.name} to put it in place." else "${source.name} has to create this save first. Start the game once.")
        }
        val homes = stage.homes ?: return one
        return if (status.seen == false) one else one.copy(seen = if (mayBePicked(source, homes, key)) false else if (homes.seen(key)) true else if (homes.doubled(key)) false else null)
    }

    /** The file a save's status stands for, wherever its emulator keeps it. */
    /**
     * The folder a save lies in on this device, as far as it is known: a memory card's own folder, the folder below RetroArch's
     * saves, the folder picked for the game, else the emulator's folder. Null for a save that is not here (PR-SCREEN-3).
     */
    fun savePlace(status: GameStatus): String? {
        val path = status.path ?: return null
        if (onCard(status.platform)) return File(path).parent?.replace('\\', '/')
        if (status.source == null) return savesRoot?.let { File(it, path).parentFile?.invariantSeparatorsPath }
        val owner = ownedBy(status)
        return SaveSources.of(status.source)?.let { source -> runCatching { keysOf(source).entries.firstOrNull { it.value.local?.path == status.game }?.key?.let { gameHomes(owner)[it] ?: homeBook(source.id).mainOf(it) } }.getOrNull()
            // A core of RetroArch that is a whole emulator keeps its saves in folders of its own, below RetroArch's.
            ?: runCatching { source.tree(this)?.path?.let { File(it).invariantSeparatorsPath } }.getOrNull()?.takeIf { source.emulator == RETROARCH } } ?: given(owner)
    }

    /** The folder a save state on this device is in: beside its game, or below its emulator's states folder. Null for one that is not here. */
    fun statePlace(state: io.github.anakin06labs.pixelrelay.core.StateStatus): String? {
        val path = state.path ?: return null
        val folder = if (state.source == null && statesBeside) io.github.anakin06labs.pixelrelay.core.BesideStates(library.linkedRoots).folderOf(path)
            else (if (state.source == null) statesRoot() else statesFolderOf(stateOwner(state))?.let(::File))?.let { File(it, path).parentFile }
        return folder?.invariantSeparatorsPath
    }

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
    fun statesRoot(): File? = if (statesBeside) library.linkedRoots.firstOrNull()?.takeIf { chosen(RETROARCH) } else store.text("src:states")?.takeIf { chosen(RETROARCH) }?.let { File(it).takeIf { folder -> locked(it) || folder.isDirectory } }

    /**
     * The folders RetroArch's save states are written in while they are kept with the games: each game's own, and those a state
     * was found in. Known already, so no folder is walked for it.
     */
    fun statesWatched(): List<File> {
        if (!statesBeside || !chosen(RETROARCH)) return emptyList()
        val tree = library.linkedRoots.takeIf { it.isNotEmpty() }?.let { io.github.anakin06labs.pixelrelay.core.BesideStates(it) } ?: return emptyList()
        return (library.onDevice.orEmpty().mapNotNull { File(it.path).parentFile } + raStates.mapNotNull { it.path }.map(tree::folderOf)).distinct().filter { it.isDirectory }
    }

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

    fun syncStatesSoon(only: Set<String>? = null, game: Long? = null) {
        // One game's states alone, only while nothing else is waiting to be looked at: whatever is asked for besides is looked at whole (PR-DISKO-1).
        statesGame = game?.takeIf { only?.size == 1 && !statesOfAll && statesOf.isEmpty() }
        // Whose states are asked for adds up until a look takes them: a few emulators' alone, or everyone's (PR-STATE-1: as fast as saves).
        if (only == null) statesOfAll = true else statesOf.addAll(only)
        // Asked for while a look is under way: it is looked at once more after it, not forgotten.
        if (!statesBusy.compareAndSet(false, true)) { statesAgain = true; return }
        statesAgain = false
        // Anything that goes wrong with save states, running out of memory on a very large one included, ends
        // that look and is noted. It never takes the app down: saves do not depend on states.
        stateWorker.execute { val began = android.os.SystemClock.elapsedRealtime(); try { val all = statesOfAll; statesOfAll = false; val named = statesOf.toSet().also(statesOf::removeAll); if (all || named.isNotEmpty()) inOneLook { syncStates(if (all) null else named) }; Diag.times("states" + (if (all) "" else " of $named") + " looked at in ${android.os.SystemClock.elapsedRealtime() - began}ms") } catch (error: Throwable) { runCatching { Diag.error("save states", error) } } finally { statesSeen = began; statesBusy.set(false); if (statesAgain) syncStatesSoon(emptySet()) } }
    }

    /**
     * One pass over RetroArch's save states. With no server, or sync paused or switched off, the
     * states on this device are only listed: nothing moves.
     */
    private fun syncStates(only: Set<String>? = null) {
        if (waitsForFirstSync) return
        val moved = mutableListOf<io.github.anakin06labs.pixelrelay.core.StateStatus>()
        statesListed = null
        statesOnly = statesGame.takeIf { only?.size == 1 }; statesGame = null
        fun wanted(emulatorId: String) = only == null || Emulators.familyOf(emulatorId) in only
        if (wanted(RETROARCH) && !statesLeftAlone(RETROARCH)) { syncRetroArchStates(moved); if (!away && !statesHeld) statesSeen(RETROARCH) }
        // Every other emulator whose states are synced (PR-STATE-2). Its trouble is its own: RetroArch's states have been seen to.
        val others = StateLines.all.flatMap { line ->
            // Not asked about in this look: what the last one found of it stands.
            if (!wanted(line.emulator) || statesLeftAlone(line.emulator)) return@flatMap stateList.value.filter { it.source == line.emulator }
            val began = android.os.SystemClock.elapsedRealtime()
            runCatching { syncStatesOf(line, moved) }.also { Diag.times("${line.id} states in ${android.os.SystemClock.elapsedRealtime() - began}ms") }.onFailure { if (!away && it !is java.io.IOException) { activity.add("${line.name} save states could not be synced: ${plainly(it)}"); Diag.error("states of ${line.id}", it) } }
                // What the last look found stands while a folder or the server cannot be reached.
                .getOrElse { stateList.value.filter { it.source == line.emulator } }
        }
        val found = raStates + others
        if (!away && store.paired && !store.pausedAll) lastStatesOf(found) { id -> wanted(id) && statesOnly == null }
        val all = found.filterNot { gone(stateOwner(it)) }
        fun waits() = stateList.value.filter { it.waitsForEmulator }.map { it.romId to it.slot }.toSet()
        val waited = waits()
        stateList.value = all
        runCatching {
            record.look(all.map {
                val name = it.path?.substringAfterLast('/') ?: it.slot
                val stands = when (it.outcome) {
                    io.github.anakin06labs.pixelrelay.core.StateOutcome.IN_SYNC -> GameState.IN_SYNC
                    io.github.anakin06labs.pixelrelay.core.StateOutcome.SENT -> GameState.SENT
                    io.github.anakin06labs.pixelrelay.core.StateOutcome.RECEIVED -> GameState.RECEIVED
                    io.github.anakin06labs.pixelrelay.core.StateOutcome.WAITING -> GameState.WAITING_FOR_SERVER
                    io.github.anakin06labs.pixelrelay.core.StateOutcome.LOCAL_ONLY -> GameState.OTHER_COPY
                    io.github.anakin06labs.pixelrelay.core.StateOutcome.FAILED -> GameState.FAILED
                }
                io.github.anakin06labs.pixelrelay.core.Recorder.Stood(STATE_KEY + stateOwner(it) + ":" + (it.romId ?: it.title) + "/" + name, stateOwner(it), it.title + ", save state " + name, stands, it.outcome.name + ", " + it.detail)
            }, compared = !away)
        }.onFailure { Diag.error("the record of the save states", it) }
        runCatching { statesInPlay(all) }.onFailure { Diag.error("the game being played", it) }
        // The saves were looked at before this, and Disko was told of those: a state that waits, or waits no longer, is told now (PR-DISKO-1.5).
        if (waits() != waited) OpenDisko.refresh(context, this)
        if (all.isEmpty()) stateFile.delete() else runCatching { io.github.anakin06labs.pixelrelay.core.StateCache.write(stateFile, all) }
        val sent = moved.count { it.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.SENT }
        // The other devices are told whose states went, and look at those alone (PR-SYNC-2).
        if (sent > 0) lastStatesTold = moved.filter { it.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.SENT }.map { Emulators.familyOf(it.source ?: RETROARCH) }.toSet()
        if (sent > 0) store.serverUrl?.let { url -> Nudge.send(url, moved.filter { it.outcome == io.github.anakin06labs.pixelrelay.core.StateOutcome.SENT }.map { Emulators.familyOf(it.source ?: RETROARCH) }.toSet()) }
        statesListed = null
        if (only == null) progressNow.value = null
    }

    /** The one game the next look at states is for, and the one the look under way is for: null for every game of the emulators asked about (PR-DISKO-1). */
    @Volatile private var statesGame: Long? = null
    @Volatile private var statesOnly: Long? = null
    private fun statesOfGame(now: List<io.github.anakin06labs.pixelrelay.core.StateStatus>, before: List<io.github.anakin06labs.pixelrelay.core.StateStatus>) =
        statesOnly?.let { one -> before.filterNot { it.romId == one } + now.filter { it.romId == one } } ?: now

    /** The emulators whose states went up in the last look at states: what the other devices were told. */
    @Volatile var lastStatesTold: Set<String> = emptySet()
        private set
    /** Whose states the next look at states is for: everyone's, or the emulators named. */
    @Volatile private var statesOfAll = false
    private val statesOf: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** The server's list of states, asked for once in a look at states and not once for every emulator. */
    @Volatile private var statesListed: List<io.github.anakin06labs.pixelrelay.core.RemoteState>? = null

    /** RetroArch's states as last seen: kept between looks, so a pause does not make the marks forget what is on the server. */
    @Volatile private var raStates: List<io.github.anakin06labs.pixelrelay.core.StateStatus> =
        stateList.value.filter { stateOwner(it) == RETROARCH }

    /** Tests only: the save states as a look would have left them. */
    internal fun statesForTest(list: List<io.github.anakin06labs.pixelrelay.core.StateStatus>) { stateList.value = list }

    private fun stateServer(filedAs: String): io.github.anakin06labs.pixelrelay.core.StateServer {
        val romm = client()
        return object : io.github.anakin06labs.pixelrelay.core.StateServer {
            // A save state that goes or comes is shown moving, as a save is: over its emulator, for the game being played (PR-DISKO-1).
            val owner = StateLines.all.firstOrNull { it.filedAs == filedAs }?.emulator ?: RETROARCH
            override fun states() = statesListed ?: romm.states().also { statesListed = it }
            override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?): io.github.anakin06labs.pixelrelay.core.RemoteState {
                runCatching { OpenDisko.moving(owner, true, shortTitle(rom.nameNoExtension), rom.id) }
                val md5 = RommClient.md5(data)
                return onRecord(true, owner, STATE_KEY + "$owner:${rom.id}/$fileName", rom.nameNoExtension + ", save state $fileName", md5, { said: io.github.anakin06labs.pixelrelay.core.RemoteState -> Step.CONFIRMED to io.github.anakin06labs.pixelrelay.core.Recorder.tie(md5, said.id) }) {
                    romm.uploadState(rom.id, fileName, data, core, store.deviceId, filedAs)
                }.also { statesListed = null }
            }
            override fun download(state: io.github.anakin06labs.pixelrelay.core.RemoteState): ByteArray {
                runCatching { library.flow.value.games.firstOrNull { it.rom?.id == state.romId }?.let { OpenDisko.moving(owner, false, shortTitle(it.title), state.romId) } }
                return onRecord(false, owner, STATE_KEY + "$owner:${state.romId}/${state.fileName}", state.fileName, "", { data: ByteArray -> Step.RECEIVED to io.github.anakin06labs.pixelrelay.core.Recorder.tie(RommClient.md5(data), state.id) }) { romm.downloadState(state.id) }
            }
        }
    }

    /**
     * An emulator's save states folder (PR-STATE-2): the one beside its saves folder in its own layout, or the one the user
     * gave instead. Null when there is none to tell, and once the user has taken it away.
     */
    fun statesFolderOf(emulatorId: String): String? =
        if (emulatorId == RETROARCH) store.text("src:states")
        else (store.text("src:states:$emulatorId") ?: given(emulatorId)?.let { saves -> StateLines.of(emulatorId)?.kind?.beside?.invoke(saves) })?.ifEmpty { null }

    /** Points the app at an emulator's save states folder, exactly as given; null takes it away again. Nothing in the folder or on the server is touched. */
    fun giveStatesOf(emulatorId: String, folder: String?) {
        if (emulatorId == RETROARCH) {
            // Chosen by the player: that stands until RetroArch's own settings name one.
            if (folder != null) { store.setText("ra:states:chosen", folder); if (statesLost) { statesLost = false; statesHeld = retroArchHeld != null }; giveStates(folder) }
            return
        }
        val changed = folder != statesFolderOf(emulatorId)
        store.setText("src:states:$emulatorId", folder.orEmpty())
        // What was recorded of the states in the old folder goes too, in turn with the passes: a state that is
        // not in the new folder would otherwise be taken for deleted here and never brought down.
        if (changed) stateWorker.execute { StateLines.of(emulatorId)?.let { stateBook(it).delete() } }
        syncStatesSoon()
    }

    /** What was recorded of one emulator's states. */
    private fun stateBook(line: StateLine) = File(context.filesDir, "states-${line.id}.json")

    /** The game files here that an emulator's states can be of, by the code its states carry. */
    private fun filesOf(line: StateLine, codes: Set<String>): Map<String, List<LocalGame>> {
        line.kind.gameKey?.let { read -> return filesByCode(line, codes, read) }
        // A PS2 game's code: `SLUS-21242` starts its states, and `BASLUS-21242` its saves.
        val source = SaveSources.of(line.id) ?: return ps2Files()
        return codesOn(source.id, source.platforms, library.onDevice.orEmpty(), source.gameKeys).flatMap { (game, keys) -> keys.map { it to game } }.groupBy({ it.first }, { it.second })
    }

    /**
     * The games that carry the [codes] found on the states here, each game file read once and remembered. Reading a
     * whole file takes a while, so none is read while there is no state to place, and no more than it takes.
     */
    private fun filesByCode(line: StateLine, codes: Set<String>, read: (File) -> String?): Map<String, List<LocalGame>> {
        val book = File(context.filesDir, "ids4-${line.id}-states.txt")
        val known = runCatching { book.readLines().mapNotNull { row -> row.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap() }.getOrDefault(emptyMap()).toMutableMap()
        val before = known.size
        val games = library.onDevice.orEmpty().filter { line.platforms == null || it.system in line.platforms }
        fun at(game: LocalGame) = game.path + "|" + game.sizeBytes + "-" + File(game.path).lastModified()
        val found = mutableMapOf<String, MutableList<LocalGame>>()
        fun take(game: LocalGame) { known[at(game)]?.takeIf { it in codes }?.let { found.getOrPut(it) { mutableListOf() } += game } }
        games.filter { at(it) in known }.forEach(::take)
        // A game this emulator has a save of is the likeliest to have a state.
        val played = savesOf(line.emulator).mapNotNull { it.game }.toSet()
        for (game in games.filter { at(it) !in known && it.sizeBytes <= MAX_CHECKSUM }.sortedByDescending { it.path in played }) {
            if (found.keys.containsAll(codes)) break
            known[at(game)] = runCatching { read(File(game.firstDisc)) }.getOrNull().orEmpty()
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
        // The folder not made yet: the emulator makes it with its first state. States of other devices do not wait for that, and it
        // is made for them (PR-FIND-1). One that held states before and is gone is not known to be empty: nothing is concluded from it.
        val never = !stateBook(line).isFile
        val folder = stateFolderAt(path) ?: (if (never && !locked(path) && File(path).parentFile?.isDirectory == true) io.github.anakin06labs.pixelrelay.core.PlainStateFolder(File(path)) else return emptyList())
        val files = try { folder.files() } catch (_: NoFolderYet) { if (never) emptyMap() else return emptyList() }
        // Read, whoever was left alone before: what was not seen of them is seen now.
        if (!away) statesSeen(line.emulator)
        val local = io.github.anakin06labs.pixelrelay.core.StateScanner.scan(files, kind.parse, kind.sentAs)
        val byFileName = line.kind.byFileName
        val byCodeHere = if (byFileName) emptyMap() else filesOf(line, local.map { it.gameStem }.toSet())
        // A game that is not here is named by the server, where that says its code.
        val elsewhere = if (SaveSources.of(line.id) != null) emptyMap() else CardGameCache.read(cardGameCache).orEmpty().associate { it.saveTarget.drop(2).uppercase() to it.rom.nameNoExtension }
        fun titleOf(code: String): String? = byCodeHere[code]?.firstOrNull()?.stem ?: elsewhere[code]
        fun titled(status: io.github.anakin06labs.pixelrelay.core.StateStatus) =
            status.copy(source = line.emulator, title = if (status.romId != null) status.title else titleOf(status.title) ?: status.title, platform = status.platform ?: line.platforms?.singleOrNull())
        val here = if (byFileName) byName({ line.platforms == null || it in line.platforms }) else byCode(byCodeHere, { it.startsWith("${line.id}:") || it.endsWith("@${line.id}") }) { it.stem }
        if (!(store.paired && store.firstSyncDone && statesOn && !store.pausedAll)) return local.map { titled(io.github.anakin06labs.pixelrelay.core.foundHere(it, here.fileOf(it.asSave()))) }
        val known = gamesSeen?.takeIf { statesAfterFew } ?: roms().first
        library.readyFor(known)
        val runner = io.github.anakin06labs.pixelrelay.core.StateSyncRunner(
            io.github.anakin06labs.pixelrelay.core.StateLedger(stateBook(line)), known, stateServer(line.filedAs), File(context.filesDir, "states-kept/${line.id}"), here,
            mayWrite = { !mayHold(line.packages) },
            quietMillis = QUICK_QUIET_MILLIS,
            log = { activity.add(it) }, moved = movedOf(line.emulator),
            parse = kind.parse,
            named = kind.named,
            sentAs = kind.sentAs,
            theirsToo = { it.emulator == line.filedAs },
            pausedNow = { store.pausedAll },
            only = statesOnly,
        )
        return runner.run(folder).map(::titled).also { moved += it }.let { statesOfGame(it, stateList.value.filter { one -> one.source == line.emulator }) }
    }

    private fun syncRetroArchStates(moved: MutableList<io.github.anakin06labs.pixelrelay.core.StateStatus>) {
        val beside = statesBeside
        val kept = if (beside && statesRoot() != null) io.github.anakin06labs.pixelrelay.core.BesideStates(library.linkedRoots) else null
        val folder = kept ?: statesRoot()?.let { stateFolderAt(it.path) } ?: run { raStates = emptyList(); return }
        if (!hasAllFilesAccess() || statesHeld || statesLost) return
        fun listed() = retroArchGames(withGames = beside).let { here -> runCatching { io.github.anakin06labs.pixelrelay.core.StateScanner.scan(folder.files()) }.getOrDefault(emptyList()).map { io.github.anakin06labs.pixelrelay.core.foundHere(it, here.fileOf(it.asSave())) } }
        val moving = store.paired && store.firstSyncDone && statesOn && !store.pausedAll
        if (!moving) {
            // Kept as last known when they were synced before: a pause does not make the marks forget what is on RomM.
            if (raStates.isEmpty()) raStates = listed()
            return
        }
        try {
            val known = gamesSeen?.takeIf { statesAfterFew } ?: roms().first
            library.readyFor(known)
            // Other emulators' states are on the server too, some of them named as RetroArch's are.
            val others = StateLines.all.map { it.filedAs }.toSet()
            val played = RetroArchRecord.played(context)
            val games = retroArchGames(played, withGames = beside)
            // Settings that cannot be read now do not say how states are sorted: nothing moves until they can be.
            val places = kept?.let { io.github.anakin06labs.pixelrelay.core.StatePlaces(it, RetroArchRecord.stateSorting(context, closedAt) ?: return, played) }
            val result = io.github.anakin06labs.pixelrelay.core.StateSyncRunner(
                stateLedger, known, stateServer(RETROARCH), File(context.filesDir, "states-kept"), games,
                mayWrite = { !mayHold(RETROARCH_PACKAGES) },
                quietMillis = QUICK_QUIET_MILLIS,
                log = { activity.add(it) }, moved = movedOf(RETROARCH),
                theirsToo = { it.emulator !in others },
                pausedNow = { store.pausedAll },
                only = statesOnly,
                places = places,
                // A list that is no longer kept says what was played long ago.
                cores = RetroArchRecord.keepsList(context).let { kept -> io.github.anakin06labs.pixelrelay.core.StateCores(
                    if (kept) played else emptyList(), if (kept) RetroArchRecord.lastStarted()?.first else null, RetroArchRecord.stateSorting(context, closedAt), RetroArchRecord::logged, RetroArchRecord.listHolds(context),
                ) },
            ).run(folder)
            raStates = statesOfGame(result, raStates)
            moved += result
        } catch (error: Exception) {
            if (raStates.isEmpty()) raStates = listed()
            // A server out of reach is said once, by the look that finds it (PR-SYNC-4), and never by the states as well:
            // they may be the first to find out, before any look has said so.
            if (!away && error !is java.io.IOException && error !is NoFolderYet) activity.add("Save states could not be synced: ${plainly(error)}")
        }
    }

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
                val game = cardGames().firstOrNull { SyncRunner.keyFor(it.rom) + "@$id" == status.key } ?: return@runCatching emptyList()
                romm.forCards(id).cardVersions(game, ownDeviceId = store.deviceId)
            } else {
                val id = romIdOf(status) ?: return@runCatching emptyList()
                if (deviceNames.isEmpty()) deviceNames = romm.deviceNames()
                (SaveSources.of(status.source)?.let { romm.inSlot(slotOf(it)) } ?: romm.inSlot(retroArchSaves(romm).slotOf(id) ?: return@runCatching emptyList())).saveVersions(id, deviceNames, store.deviceId)
            }
        }.getOrNull()
    }

    /** What the server has of one game: every save on every line, every save state, and the versions of its saves on memory cards by their own keys (PR-SCREEN-5). */
    class ServerHistory(
        val saves: List<io.github.anakin06labs.pixelrelay.core.ServerVersion>, val states: List<io.github.anakin06labs.pixelrelay.core.RemoteState>,
        val cards: Map<String, List<io.github.anakin06labs.pixelrelay.core.ServerVersion>>,
        /** The devices that sent the save states, by their number on the server. */
        val devices: Map<String, String> = emptyMap(),
    )

    /** The server's history of each game, as last read, so its page can show it without waiting. */
    val historySeen = java.util.concurrent.ConcurrentHashMap<String, ServerHistory>()

    /** Reads a game's history, by its ids on the server and its saves here. Null when the server cannot be asked right now. */
    fun serverHistory(romIds: Collection<Long>, saves: List<GameStatus>): ServerHistory? = askHistory(romIds, saves).getOrNull()

    /** The same, or the error that says why the server did not tell. */
    fun askHistory(romIds: Collection<Long>, saves: List<GameStatus>): Result<ServerHistory> {
        return runCatching {
            val romm = client()
            if (deviceNames.isEmpty()) deviceNames = romm.deviceNames()
            val versions = romIds.distinct().flatMap { romm.allVersions(it, deviceNames, store.deviceId) }
            // A save of several files travels as one package, and only what is inside says what the emulator called it (PR-SCREEN-5).
            // Each is read once, by its contents; one that is no package is noted too, so it is not asked for again.
            for (one in versions.filter { it.slot?.startsWith("pixelrelay-") == true && it.md5 != null && it.sizeBytes <= 1_000_000 && store.text("called:" + it.md5) == null }.distinctBy { it.md5 }.take(12)) {
                val data = runCatching { romm.downloadSave(one.saveId, null) }.getOrNull() ?: continue
                store.setText("called:" + one.md5, packedName(data).orEmpty())
            }
            val states = romIds.distinct().flatMap { romm.statesOf(it) }
            // The server names a device with the saves it sent, and with a state only by number: the ones it named are remembered.
            for (one in versions) one.device?.takeIf { one.deviceId != null && it != "Another device" }?.let { store.setText("device:" + one.deviceId, it) }
            ServerHistory(
                versions, states,
                saves.filter { onCard(it.platform) }.associate { it.key to serverVersions(it).orEmpty() },
                states.mapNotNull { it.fromDeviceId }.distinct().associateWith { id -> if (id == store.deviceId) THIS_DEVICE else deviceNames[id] ?: store.text("device:$id") ?: "Another device" },
            )
        }
    }

    /** The save the server has now, with the device that sent it, for a choice between it and the one here. Null when that cannot be told. */
    fun senderOf(status: GameStatus): io.github.anakin06labs.pixelrelay.core.ServerVersion? = serverVersions(status)?.firstOrNull()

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
        return if (RETROARCH_PACKAGES.any { app -> runningAnswer(app)?.let { Running.hasScreen(app, it) } == true }) "Close RetroArch first" else null
    }

    /**
     * Puts one of the server's versions back as the save here and everywhere. The save it replaces is
     * kept first. Returns what went wrong, in a few words, or null when it was done.
     */
    fun restoreServerVersion(status: GameStatus, version: io.github.anakin06labs.pixelrelay.core.ServerVersion): NotRestored? {
        if (onCard(status.platform)) {
            val channel = version.channelId ?: return NotRestored.other("Not found on server")
            val snapshot = version.snapshotId ?: return NotRestored.other("Not found on server")
            val save = ChannelSave(channel, snapshot, version.saveId, version.md5.orEmpty(), version.device)
            var result: GameStatus? = null
            decideCard(status.key) { runner, file -> runner.takeVersion(status.key, file, save).also { result = it } }
            return cardNot(result)
        }
        val data = runCatching { client().downloadSave(version.saveId, null) }.getOrElse { return LookEnd.of(it).let { why -> if (why == LookEnd.NO_ANSWER) NotRestored.NO_ANSWER else NotRestored.other(plainly(it)) } }
        // What arrived must be what the server said it holds, and must hold something, or nothing is touched.
        if (version.md5 == null || io.github.anakin06labs.pixelrelay.core.RommClient.md5(data) != version.md5 || io.github.anakin06labs.pixelrelay.core.Suspicion.hasNoData(data)) {
            activity.add("${status.title}: the version downloaded from your server did not match its record, so nothing was changed")
            return NotRestored.other("The server's copy did not match its record")
        }
        // Whether it was put back is what the save itself says afterward, not that the attempt was made.
        return whyNot(decide(status.source, status.key) { runner, root -> runner.restoreData(status.key, data, root) })
    }

    /** Puts a version kept on this device back. Returns what went wrong, in a few words, or null when it was done. */
    fun restoreKeptVersion(status: GameStatus, hash: String): NotRestored? {
        if (onCard(status.platform)) {
            var result: GameStatus? = null
            decideCard(status.key) { runner, file -> runner.takeKept(status.key, file, hash).also { result = it } }
            return cardNot(result)
        }
        return whyNot(decide(status.source, status.key) { runner, root -> runner.restoreVersion(status.key, hash, root) })
    }

    /** What went wrong with a restore, by what the save itself says afterward. Null when it was done: one waiting for the server is in place here. */
    private fun whyNot(done: GameStatus?): NotRestored? = when (done?.state) {
        null -> if (retroArchHeld != null || savesRoot.let { it == null || it != savesCopy && !it.isDirectory }) NotRestored.FOLDER else NotRestored.other("The action could not be completed. Try again")
        GameState.FAILED, GameState.WAITING_FOR_EMULATOR -> NotRestored.of(done.stop, done.state == GameState.WAITING_FOR_EMULATOR, done.detail)
        else -> null
    }

    /** The same for a save on a memory card: put back, it is the server's as well. */
    private fun cardNot(done: GameStatus?): NotRestored? = when {
        done == null -> if (standing == LookEnd.NO_ANSWER) NotRestored.NO_ANSWER else NotRestored.CARD
        done.state == GameState.SENT -> null
        else -> NotRestored.of(done.stop, done.state == GameState.WAITING_FOR_EMULATOR, done.detail)
    }

    /** Applies one of the user's decisions and shows the result at once. Null when it could not be carried out at all. */
    fun decide(sourceId: String? = null, key: String, action: (SyncRunner, File) -> GameStatus?): GameStatus? = atOnce {
        val source = SaveSources.of(sourceId)
        // Nothing is put in a folder RetroArch no longer uses.
        if (retroArchHeld != null && (source == null || source.emulator == RETROARCH)) { Feedback.show(context, "RetroArch's saves folder cannot be reached"); return@atOnce null }
        if (source != null) {
            // A decision about a bundled save is made on its bundle, between a packing and an unpacking.
            val stage = stageOf(source) ?: return@atOnce null
            state.value = state.value.copy(running = true)
            val name = source.name
            var result = runCatching { packSource(source, stage); val known = knownGames(); library.readyFor(known); action(sourceRunner(source, known, stage), stagingDir(source)) }
                .onFailure { activity.add("$name: the action could not be completed (${plainly(it)})."); Diag.error("decision, $name", it) }.getOrNull()
            // What was decided is only real once it is in the emulator's own folder. If it could not be put
            // there, that is said, and the save is shown as failed rather than as done.
            runCatching { val (_, played) = unpackSource(source, stage); if (result?.path in played) result = result?.copy(state = GameState.FAILED, detail = JUST_SAVED) }.onFailure { error ->
                Diag.error("unpack, $name", error)
                activity.add("$name: the save could not be put in its folder (${plainly(error)}).")
                result = result?.copy(state = GameState.FAILED, detail = "The save could not be put in ${name}'s folder: ${plainly(error)}.")
            }
            result = result?.let { level(source, stage, listOf(it)); if (it.state == GameState.FAILED) it else told(source, stage, it) }
            if (result?.state == GameState.SENT) store.serverUrl?.let(Nudge::send)
            publish(state.value.statuses.map { one -> result?.takeIf { one.key == it.key && one.source == source.id }?.let(::ofItsGame) ?: one }, state.value.problem, PRESSED)
            return@atOnce result
        }
        val root = savesRoot ?: return@atOnce null
        // A folder that is not there now is never made again to put one save in it.
        if (!locked(root.path) && root != savesCopy && !root.isDirectory) { Feedback.show(context, "RetroArch's saves folder cannot be reached"); return@atOnce null }
        state.value = state.value.copy(running = true)
        val result = runCatching { inSaves(write = true) { val known = knownGames(); library.readyFor(known); action(retroArch(known, root), root) } }
            .map { done -> if (done?.path in retroArchPlayed) done?.copy(state = GameState.FAILED, detail = JUST_SAVED) else done }
            .onFailure {
                activity.add("The action could not be completed (${plainly(it)}).")
                Diag.error("decision", it)
                Feedback.show(context, "The action could not be completed. Try again")
            }.getOrNull()?.let(::ofItsGame)
        if (result?.state == GameState.SENT) store.serverUrl?.let(Nudge::send)
        val statuses = state.value.statuses.map { if (result != null && it.key == result.key) result else it }
        publish(statuses, state.value.problem, PRESSED)
        result
    }

    private fun publish(all: List<GameStatus>, problem: String?, /** What was asked for by the player, for the record. */ by: String = "") {
        if (problem != store.lastProblem) Diag.note("Look: " + (problem ?: "no problem"))
        runCatching { noteLive(state.value.statuses, all) }
        // An emulator's first look is behind it once its saves have been listed: from then on a new save is its own doing (PR-SYNC-5).
        runCatching { for (id in all.map(::ownedBy).distinct()) if (!store.flag("base:$id")) store.setFlag("base:$id", true) }
        store.lastRunMillis = System.currentTimeMillis()
        store.lastProblem = problem
        // One funnel: a save of an emulator that is not added is never shown, whoever handed it in.
        // Nothing of an emulator that is not installed is shown, counted or asked about, whatever a look has found of it (PR-MATCH-5.6).
        val statuses = known(all.filter { lookedAfter(it) && !gone(ownedBy(it)) })
        runCatching { StatusCache.write(statusFile, statuses) }
        runCatching {
            record.look(statuses.filter { it.detail != SyncRunner.NOT_ASKED }.map {
                val moved = it.state == GameState.SENT || it.state == GameState.RECEIVED
                io.github.anakin06labs.pixelrelay.core.Recorder.Stood(it.key, ownedBy(it), it.title, it.state, it.detail, if (moved) io.github.anakin06labs.pixelrelay.core.Recorder.tie(ledger.look(it.key)?.syncedMd5) else "")
            }, compared = !away, by = by)
        }.onFailure { Diag.error("the record of the saves", it) }
        // Saves that stand as they stood are handed on as the same list, for the same reason as the games (PR-SCREEN-5).
        state.update { was -> Snapshot(was.statuses.takeIf { it == statuses } ?: statuses, false, store.lastRunMillis, problem, settling = settling, standing = was.standing, drawn = was.drawn) }
    }

    /** Versions pinned on RomM for a restore are let go of while this device may still ask. */
    private fun letGoOfPins() {
        if (store.paired) runCatching { client().let { romm -> store.pins.forEach { text -> text.split('|').getOrNull(1)?.toLongOrNull()?.let { romm.pinSnapshot(it, false) } } } }
    }

    /**
     * Nothing that was true of the server before is held against the next one (PR-SETUP-5): what was agreed about every save and
     * every emulator's save states, and its lists of games, are forgotten. The versions kept on this device stay.
     */
    private fun forgetServer() {
        record.left("the server was changed") { true }
        ledger.forgetServer()
        // In turn with the looks at the states, or one under way would write the old records back.
        stateWorker.execute { runCatching { stateLedger.forgetServer(); context.filesDir.listFiles { file -> STATE_BOOK.matches(file.name) }?.forEach { io.github.anakin06labs.pixelrelay.core.StateLedger(it).forgetServer() } } }
        stateList.value = emptyList(); stateFile.delete()
        romCache.delete(); cardGameCache.delete()
        store.pins = emptySet(); deviceNames = emptyMap(); store.setText("beside:owed", ""); store.setText("beside:coming", ""); thereFor.clear(); gamesListed = emptyMap()
        library.anotherServer()
    }

    /** Forgets the server and everything recorded about it, for connecting to a different one. */
    fun disconnect() = atOnce {
        letGoOfPins()
        store.token = null
        store.deviceId = null
        store.serverUrl = null
        store.scopes = emptySet()
        forgetServer()
        activity.add("Disconnected from the server. Saves stay protected on this device.")
        run { hearsAll(); publish(emptyList(), null) }
    }

    /**
     * Signs out of RomM, forgets the emulators and folders that were picked, and leaves the app at the
     * first page of setup. Save files, games and the versions kept on this device are not touched.
     */
    fun startOver() = atOnce {
        letGoOfPins()
        store.token = null
        store.deviceId = null
        store.serverUrl = null
        store.scopes = emptySet()
        forgetServer()
        store.forgetSetup()
        store.setFlag("fromStart", true)
        activity.add("Setup reset. Signed out of the server; saves and their versions remain on this device.")
        run { hearsAll(); publish(emptyList(), null) }
    }

    /**
     * Starts over and also erases everything the app has stored: versions kept on this device, links
     * between games and saves, the activity list, pictures, and the unlock for hidden save folders.
     * Save files and games themselves are not touched. The app starts afresh, so that nothing it still has in mind is written again,
     * and shows the page the player was on.
     */
    fun eraseEverything() {
        forgetEverything()
        val again = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (again != null) context.startActivity(again)
        Runtime.getRuntime().exit(0)
    }

    /** All that the app keeps goes, and what it needs to open at "More" is written afterward. The process has to end right after: it still has the rest in mind. */
    internal fun forgetEverything() {
        synchronized(lock) {
            letGoOfPins()
            runCatching { ProtectedAccess.forget(context) }
            context.stopService(android.content.Intent(context, SyncService::class.java))
            runCatching { androidx.work.WorkManager.getInstance(context).cancelAllWork() }
            for (name in listOf("pixelrelay", "protected")) context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
            // Everything under the app's own folder except its code.
            context.dataDir.listFiles().orEmpty().filter { it.name != "lib" }.forEach { it.deleteRecursively() }
            context.externalCacheDir?.deleteRecursively()
            // Written afterward: the player is where the press was made, in "More". Setup is opened from there, or with "Connect", when it is wanted.
            context.getSharedPreferences("pixelrelay", Context.MODE_PRIVATE).edit().putBoolean("setupDone", true).putBoolean(OPEN_MORE, true).commit()
        }
    }

    companion object {
        /**
         * What changed on one storage since a moment, but for what apps keep in their own folders: no other emulator can
         * write there, and it can be tens of thousands of files.
         */
        internal fun changedIn(root: String, since: Long): List<Pair<String, Long>> =
            File(root).walkTopDown().onEnter { it.path != File(root, "Android").path }.filter { it.isFile }.map { it.path to it.lastModified() }.filter { it.second >= since }.toList()

        /** The search for what an emulator changed in its own app storage in the last minutes. */
        internal fun changedCommand(roots: List<String>, packageName: String, minutes: Long): String =
            "find ${roots.joinToString(" ") { ProtectedAccess.quoted("$it/Android/data/$packageName") }} -type f -mmin -$minutes -exec stat -c '%Y %n' {} + 2>/dev/null"
        /** No longer used: an emulator is looked for only after it was used (PR-FIND-1). Kept for the tests that set it. */
        @Volatile var lookEveryMillis = 30_000L

        /** For tests: the installed emulators, in place of asking Android. */
        @Volatile var installedForTest: (() -> List<InstalledEmulator>)? = null

        internal const val CHECKING = "Checking"
        const val NOT_INSTALLED = "Not installed"
        /** The look that setup's "Sync" asks for. */
        const val FIRST_SYNC = "setup"
        /** How long an emulator has to be missing before it is known to be gone. An update takes much less. */
        const val GONE_AFTER = 60_000L
        /** The saves that have not reached the server and go there by themselves. */
        private val STILL_GOING = setOf(GameState.WAITING_FOR_SERVER, GameState.WRITING, GameState.FAILED, GameState.EMPTY)
        private val STILL_TO_GO = setOf(GameState.WAITING_FOR_SERVER, GameState.WRITING, GameState.PAUSED)
        /** The server has this very save. */
        private val THERE = setOf(GameState.IN_SYNC, GameState.SENT, GameState.RECEIVED)
        /** A save state that has not reached the server, whether or not it ever will. */
        private val STATE_OWED = setOf(io.github.anakin06labs.pixelrelay.core.StateOutcome.WAITING, io.github.anakin06labs.pixelrelay.core.StateOutcome.FAILED)
        /** A newer save waits for the emulator to be closed: said the same way at every level (PR-FIND-7.2). */
        internal const val NEWER_WAITS = "Newer save found"
        const val RETROARCH = "retroarch"
        private const val NAMED = "server-"
        private val SERVER_NAMED = Regex("(?<= )server-([0-9a-f]{1,8})(?=\\.$)")
        /** In the record: a choice, a restore, or a repair, which the player pressed. */
        private const val PRESSED = "the player's press"
        /** What the record calls a save state by, before its emulator, its game and its slot. */
        private const val STATE_KEY = "state:"
        /**
         * Systems of which an emulator reads one file or another as its library opens, and whose saves are not synced for it: such
         * a file is not called the game being played, nor are other games' saves spoken of then (PR-DISKO-1.7).
         */
        private val LOOKED_THROUGH = mapOf("pokedaisy" to setOf("3ds"))
        /** The emulators whose games are told by their saves being opened, and the system they play. */
        private val TOLD_BY_SAVE = mapOf("melonds" to "nds")
        /** Settings opens at "More", once: the app has started afresh after "Erase everything". */
        const val OPEN_MORE = "openMore"
        /** The last look after an emulator was left comes half a minute later: until then a save of it may still come. */
        private const val AFTER_LEAVING = 40_000L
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
        /** How far below a storage's top a folder the user picked for an emulator is looked for: Emulation/data/azahar and one more. */
        private const val FIRST_RUN_DEPTH = 4
        /** A path inside an app's own storage, with the app's name. */
        private val OWN_STORAGE = Regex("/Android/(?:data|media|obb)/([^/]+)(?:/|$)")
        /** A core of RetroArch's that keeps saves as an emulator of its own does: the core's name, its folder below RetroArch's saves, and the older place. */
        private val CORES_LIKE = mapOf("ppsspp" to Triple("PPSSPP", "PPSSPP/PSP", "PSP"), "azahar" to Triple("Citra", "Citra", "Citra"))
        const val QUICK_QUIET_MILLIS = 1_000L
        /** How long a press of Sync waits for a save that is being written. */
        private const val PRESS_MILLIS = 10_000L
        /** The quiet a save needs while its emulator is still on the screen, the first time it changes after a rest (PR-SYNC-2). */
        const val OPEN_QUIET_MILLIS = 2_000L
        /** What was recorded of one emulator's save states: not `states-last.json`, which is only what the last look found. */
        private val STATE_BOOK = Regex("states-(?!last).+\\.json")
        private const val JUST_SAVED = "This game was saved a moment ago. Try again"
        const val NEEDS_UNLOCK = "Needs Unlock"
        const val OUT_OF_REACH = "Saves cannot be reached"
        const val AWAY = "Server cannot be reached"
        const val OFFLINE = "Offline. Will sync later."
        /** What is said of an emulator whose saves the last look could not see to, for a reason of its own. */
        const val NOT_SYNCED = "Could not be synced"
        /** A PS2 emulator has a newer save waiting, and nothing tells the app when that emulator is closed (PR-CARD-3). */
        const val NEEDS_USAGE = "Needs Usage access"
/** An emulator whose saves are on the server, and that was not seen to write them yet: when it last saved is what is known. */
        internal const val LAST_SAVE = "Last save"
        /** Written without a pause for this long, a save is asked about every [SELDOM_MILLIS]; a pause of [PAUSE] begins anew. */
        const val LONG_WRITING = 20_000L
        const val SELDOM_MILLIS = 10_000L
        const val PAUSE = 5_000L
        /** A look this long after a save was written finds it quiet. */
        const val SOON_MILLIS = QUICK_QUIET_MILLIS + 300
        /** The app opened again this soon after a look asks for no other. */
        private const val OPENED_AGAIN = 10_000L
        /** A look the service was asked for. */
        private const val ASKED = "asked for"
        /** How long a look at everything may be put off for saves just written. A test waits less. */
        @Volatile internal var putOffMillis = 30_000L

        /** Where the codes read from PS2 discs here are kept. */
        const val PS2_CODES = "ps2"

        /** Where the games folders taken over from the emulators are kept, so that each is linked once. */
        const val GAMES_GIVEN = "games:given"
        private const val LOOK_FOR_FOLDERS = 6 * 3_600_000L
        /** By then RetroArch has written the game it was opened with at the top of its list. */
        private const val LIST_WRITTEN = 8_000L
        /** After this nothing names a game any more but its save: a file tells it within one or two seconds, a list an emulator writes as it starts one within [LIST_WRITTEN]. */
        private const val TOLD_WITHIN = LIST_WRITTEN + 2_000
        /** How often it is asked whether RetroArch closed its game. */
        internal var CLOSED_AGAIN = 4_000L

        /** The largest game file read whole for its checksum: larger than any game of the systems that need it. */
        /** An archive of more files than this is a collection, and is not played as a game. */
        const val MAX_INSIDE = 64
        const val MAX_CHECKSUM = 600L * 1024 * 1024

        @Volatile private var instance: Engine? = null

        /** For tests: how the server is reached, in place of the network. Null in the app itself. */
        @Volatile var transport: io.github.anakin06labs.pixelrelay.core.HttpTransport? = null

        /** For tests: a new engine, which the rest of the app uses from then on. */
        /** What is shown is calm by the real numbers only where a test asks for it: every other test sees at once what is so. Null for the app's own. */
        fun forTest(context: Context, calm: Calm? = Calm(0, 0, 0) { System.nanoTime() / 1_000_000 }): Engine { calmForTest = calm; return Engine(context.applicationContext).also { instance = it } }
        private var calmForTest: Calm? = null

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

    /** The app that came to the front since [fronts] was last asked, or null when none did. Cheap enough to repeat every second. */
    fun news(context: Context, fronts: io.github.anakin06labs.pixelrelay.core.Fronts): String? {
        if (!allowed(context)) return null
        val now = System.currentTimeMillis()
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(now - io.github.anakin06labs.pixelrelay.core.Fronts.BACK_MILLIS, now)
        val event = UsageEvents.Event()
        return fronts.news(sequence { while (events.hasNextEvent()) { events.getNextEvent(event); shown(event)?.let { yield(it) } } }, Engine.EMULATOR_PACKAGES)
    }

    /** What an event says of an app's screen: it came up, or it went. Null for every other kind of event. */
    private fun shown(event: UsageEvents.Event): io.github.anakin06labs.pixelrelay.core.Shown? = when (event.eventType) {
        UsageEvents.Event.ACTIVITY_RESUMED -> io.github.anakin06labs.pixelrelay.core.Shown(event.packageName, event.className, event.timeStamp, true)
        UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> io.github.anakin06labs.pixelrelay.core.Shown(event.packageName, event.className, event.timeStamp, false)
        else -> null
    }

    /** Every app shown now, as far as the events of [since] say: on two screens that is more than one (PR-DISKO-1). */
    private fun screenSince(context: Context, since: Long, into: io.github.anakin06labs.pixelrelay.core.OnScreen = io.github.anakin06labs.pixelrelay.core.OnScreen()): io.github.anakin06labs.pixelrelay.core.OnScreen {
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(since, System.currentTimeMillis())
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) { events.getNextEvent(event); shown(event)?.let(into::take) }
        return into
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
        val screen = io.github.anakin06labs.pixelrelay.core.OnScreen()
        var lastSeen = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            shown(event)?.let(screen::take)
            if (event.packageName in packages) lastSeen = event.timeStamp
        }
        return screen.front(packages) in packages || now - lastSeen < 10 * 60 * 1000
    }

    /**
     * Whether one of these apps is the app on screen: the last one brought to the front, however long ago
     * that was, so a game left open through a long sleep still counts. False when nothing is known.
     */
    /** For tests: the app in front, in place of asking Android. */
    @Volatile var frontForTest: (() -> String?)? = null

    fun onScreen(context: Context, packages: Set<String>): Boolean = frontForTest?.let { it() in packages } ?: (allowed(context) && front(context) in packages)

    /** For tests: the screen an app shows, in place of asking Android. */
    @Volatile var screenForTest: ((String) -> String?)? = null

    /** Whether an emulator is on the screen it plays games on; null when that cannot be told. */
    fun plays(context: Context, packageName: String): Boolean? = io.github.anakin06labs.pixelrelay.core.GameScreen.plays(
        screenForTest?.let { it(packageName) } ?: if (screenForTest != null || !allowed(context)) null else synchronized(this) { front(context); screenNow.screenOf(packageName) })

    /** For tests: since when an app shows that screen. */
    @Volatile var screenSinceForTest: ((String) -> Long?)? = null

    /** Since when an app shows the screen it shows now; null when that cannot be told. */
    fun screenSince(context: Context, packageName: String): Long? = screenSinceForTest?.let { it(packageName) } ?: if (screenForTest != null || !allowed(context)) null else synchronized(this) { front(context); screenNow.screenSince(packageName) }

    private var knownAt = 0L
    private val screenNow = io.github.anakin06labs.pixelrelay.core.OnScreen()
    private val closedByUs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /** This app has closed another itself: it is off the screen from that moment. */
    fun closed(packageName: String) { closedByUs[packageName] = System.currentTimeMillis() }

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
        // An emulator still shown on one screen is the app in front, whatever came up on another screen after it (PR-SYNC-5).
        screenSince(context, from, screenNow)
        closedByUs.forEach(screenNow::gone)
        knownAt = now
        return screenNow.front(Engine.EMULATOR_PACKAGES)
    }

    /** For tests: whether an app stayed in front since a moment, in place of asking Android. */
    @Volatile var stayedForTest: ((String, Long) -> Boolean)? = null

    /** Whether an app that was in front at [since] is there still, without anything having come up since: not another app, and not itself anew. */
    fun stayed(context: Context, packageName: String, since: Long): Boolean {
        stayedForTest?.let { return it(packageName, since) }
        if (!allowed(context)) return false
        val now = System.currentTimeMillis(); if (since > now) return false
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(since - 7L * 24 * 60 * 60 * 1000, now); val event = UsageEvents.Event()
        return io.github.anakin06labs.pixelrelay.core.OnScreen.stayed(sequence { while (events.hasNextEvent()) { events.getNextEvent(event); shown(event)?.let { yield(it) } } }, packageName, since)
    }

    /** The package of the app most recently brought to the front, or null when that cannot be told. */
    fun current(context: Context): String? {
        frontForTest?.let { return it() }
        if (!allowed(context)) return null
        return screenSince(context, System.currentTimeMillis() - 6 * 60 * 60 * 1000).front(Engine.EMULATOR_PACKAGES)
    }

    fun isOpen(context: Context, packages: Set<String>): Boolean = current(context) in packages
}
