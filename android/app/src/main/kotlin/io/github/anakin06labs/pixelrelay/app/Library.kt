package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.LibraryBuilder
import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.Linked
import io.github.anakin06labs.pixelrelay.core.LocalGame
import io.github.anakin06labs.pixelrelay.core.Matcher
import io.github.anakin06labs.pixelrelay.core.RemotePlatform
import io.github.anakin06labs.pixelrelay.core.RomFolders
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.RommException
import io.github.anakin06labs.pixelrelay.core.Systems
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** A game on its way to the server or to this device. */
data class Transfer(
    val key: String,
    val title: String,
    val upload: Boolean,
    val doneBytes: Long = 0,
    val totalBytes: Long = 0,
    /** Null while waiting or moving; a few words once it has failed. */
    val error: String? = null,
    /** Why it failed, in a sentence a person can act on. */
    val why: String? = null,
    val done: Boolean = false,
    /** Every byte has been sent and RomM is taking the game in: it is not listed there yet. */
    val checking: Boolean = false,
) {
    val percent: Int get() = if (totalBytes <= 0) 0 else (doneBytes * 100 / totalBytes).toInt().coerceIn(0, 100)
}

/** The game library as every screen shows it. */
data class LibraryState(
    val games: List<LibraryGame> = emptyList(),
    val romsFolder: String? = null,
    val loading: Boolean = false,
    val transfers: List<Transfer> = emptyList(),
    /** A few words when the last transfer batch could not start or finish. */
    val message: String? = null,
) {
    val active: List<Transfer> get() = transfers.filter { !it.done && it.error == null }
    fun transfer(key: String): Transfer? = transfers.lastOrNull { it.key == key }
}

/** One line of a system's list: a game file, a save, or both. */
class Entry(val system: String, val title: String, val game: LibraryGame?, val status: GameStatus?) {
    val key: String get() = game?.key ?: ("save:" + status!!.key)
    /** The game file is on this device and not on the server: it can be uploaded. */
    val onlyHere: Boolean get() = game?.let { it.here && !it.onServer } ?: false

    /** A save whose game is nowhere to be found, on the device or the server. */
    val looseSave: Boolean get() = game == null && status?.state == GameState.NO_GAME
    // A save here does not make the game here: a game whose file is gone from this device can be fetched again.
    val onlyServer: Boolean get() = game != null && !game.here && game.onServer
}

/**
 * Finds the games on this device, compares them with the server's, and moves games between the two
 * when the user asks. Saves are synced by themselves; games only ever move on request.
 */
class Library(private val context: Context, private val engine: Engine) {
    private val store get() = engine.store
    private val state = MutableStateFlow(LibraryState(romsFolder = store.romsFolder))
    val flow: StateFlow<LibraryState> get() = state

    /** The games the user has ticked to send or fetch, by key. Kept while they move between systems. */
    val picked = MutableStateFlow<Set<String>>(emptySet())

    fun toggle(keys: Collection<String>, on: Boolean) { picked.value = if (on) picked.value + keys else picked.value - keys.toSet() }

    /** What this device's files have been tied to, kept from one look to the next. */
    val links = io.github.anakin06labs.pixelrelay.core.LinkLedger(File(context.filesDir, "links.json"))

    private val worker = Executors.newSingleThreadExecutor()
    private val mover = Executors.newSingleThreadExecutor()
    private val hashes = ConcurrentHashMap<String, String>()
    @Volatile private var lastRefresh = 0L
    @Volatile private var stop = false
    @Volatile private var platforms: List<RemotePlatform> = emptyList()

    @Volatile private var installedIds: Set<String>? = null

    val romsRoot: File? get() = store.romsFolder?.let(::File)?.takeIf { it.isDirectory }

    /** Every game folder the user has linked. */
    val romsRoots: List<File> get() = (listOfNotNull(store.romsFolder) + store.moreRoms.sorted()).distinct().map(::File).filter { it.isDirectory }

    fun addFolder(path: String) {
        if (store.romsFolder == null) store.romsFolder = path else if (path != store.romsFolder) store.moreRoms = store.moreRoms + path
        store.romsAsked = true
        refresh()
    }

    fun removeFolder(path: String) {
        if (store.romsFolder == path) { store.romsFolder = store.moreRoms.sorted().firstOrNull(); store.moreRoms = store.moreRoms - store.romsFolder.orEmpty() }
        else store.moreRoms = store.moreRoms - path
        refresh()
    }

    /** Which emulator a front end launches each system with, by system id, as its own game lists say. */
    @Volatile private var frontEnd: Map<String, String> = emptyMap()

    private fun readFrontEnd(): Map<String, String> {
        val found = mutableMapOf<String, String>()
        for (root in roots()) for (lists in listOf("ES-DE/gamelists", ".emulationstation/gamelists")) {
            for (folder in File(root, lists).listFiles().orEmpty().filter { it.isDirectory }) {
                val system = Systems.of(folder.name)?.id ?: continue
                val head = runCatching { File(folder, "gamelist.xml").inputStream().use { String(it.readNBytes(16_384)) } }.getOrNull() ?: continue
                val label = RomFolders.esDeEmulator(head)?.lowercase() ?: continue
                // "ARMSX2 (Standalone)" names an app; anything else is a RetroArch core.
                val app = Emulators.known.firstOrNull { it.id != Engine.RETROARCH && label.replace("-", "").contains(it.name.lowercase().replace(" ", "").replace("-", "").take(8)) }
                found[system] = if ("standalone" in label && app != null) app.id else if ("standalone" in label) continue else Engine.RETROARCH
            }
        }
        return found
    }

    /** Where RetroArch's own settings say it keeps saves and save states, when those settings can be read. */
    @Volatile var retroArchSaves: String? = null
        private set
    @Volatile var retroArchStates: String? = null
        private set

    /** How RetroArch lays out its saves folder, when its settings say so plainly. Used while the folder is still empty. */
    @Volatile var retroArchLayout: io.github.anakin06labs.pixelrelay.core.SaveLayout? = null
        private set

    private fun readRetroArch() {
        if (!ProtectedAccess.paired(context)) return
        val name = Emulators.installed(context).firstOrNull { it.emulator.id == Engine.RETROARCH }?.packageName ?: return
        val cfg = runCatching {
            ProtectedAccess.withDevice(context) { adb -> adb.shell("cat /storage/emulated/0/Android/data/$name/files/retroarch.cfg").output }
        }.getOrNull() ?: return
        retroArchSaves = RomFolders.retroArchSetting(cfg, "savefile_directory")
        retroArchStates = RomFolders.retroArchSetting(cfg, "savestate_directory")
        // How RetroArch sorts saves into folders, by its own word. Only the plain case is taken from here:
        // every save in the one folder. Sorted by core, the core's folder still has to be seen first.
        val sorted = RomFolders.retroArchSetting(cfg, "sort_savefiles_enable")
        val byContent = RomFolders.retroArchSetting(cfg, "sort_savefiles_by_content_enable")
        retroArchLayout = if (sorted == "false" && byContent == "false") io.github.anakin06labs.pixelrelay.core.SaveLayout.FLAT else null
    }

    /** How the saves folder in use was arrived at: read from the emulator, found by looking, or picked by the user. */
    fun savesSource(): String = when {
        store.text("src:saves") == "picked" && store.savesFolder != retroArchSaves -> "Picked"
        store.savesFolder != null && store.savesFolder == retroArchSaves -> "Read"
        else -> "Found"
    }

    /** Storage roots: shared storage, then each SD card. */
    private fun roots(): List<File> = Storage.roots()

    /** The games folder found by looking: one a front end names, or the folder with the most system folders in it. */
    fun detectFolder(): File? {
        val home = Environment.getExternalStorageDirectory()
        val hints = roots().flatMap { root -> listOf(File(root, "ES-DE/settings/es_settings.xml"), File(root, ".emulationstation/es_settings.xml")) }
            .filter { it.isFile }.mapNotNull { runCatching { RomFolders.fromEsDe(it.readText(), home.path) }.getOrNull() }
        return RomFolders.detect(roots(), hints)
    }

    /** The games folder on each storage that has one, the fullest first. */
    fun detectFolders(): List<File> {
        val home = Environment.getExternalStorageDirectory()
        val hints = roots().flatMap { root -> listOf(File(root, "ES-DE/settings/es_settings.xml"), File(root, ".emulationstation/es_settings.xml")) }
            .filter { it.isFile }.mapNotNull { runCatching { RomFolders.fromEsDe(it.readText(), home.path) }.getOrNull() }
        return RomFolders.detectAll(roots(), hints)
    }

    fun useFolder(path: String?) {
        store.romsFolder = path
        store.romsAsked = true
        refresh()
    }

    /** Looks again, unless it did within the last few minutes. Called after every sync pass. */
    fun refreshSoon() {
        if (System.currentTimeMillis() - lastRefresh > 5 * 60_000 || state.value.games.isEmpty()) refresh()
    }

    /** Reads the library again and waits until that is done. Not for the main thread. */
    fun refreshNow() {
        refresh()
        runCatching { worker.submit {}.get(90, java.util.concurrent.TimeUnit.SECONDS) }
    }

    fun refresh() {
        lastRefresh = System.currentTimeMillis()
        worker.execute {
            // The first time, the games folder is found by looking; the user can change it or say there is none.
            if (store.romsFolder == null && !store.romsAsked && Engine.hasAllFilesAccess()) {
                // Games kept on internal storage and on a card are both linked: the fullest folder first.
                val found = runCatching { detectFolders() }.getOrDefault(emptyList())
                store.romsFolder = found.firstOrNull()?.path
                if (found.size > 1) store.moreRoms = store.moreRoms + found.drop(1).map { it.path }
                store.romsAsked = true
            }
            state.value = state.value.copy(loading = true, romsFolder = store.romsFolder)
            frontEnd = runCatching { readFrontEnd() }.getOrDefault(frontEnd)
            runCatching { readRetroArch() }
            // RetroArch's own word on where it saves is used when nothing else has been set.
            retroArchSaves?.let { told -> if (store.savesFolder == null && File(told).isDirectory && engine.chosen(Engine.RETROARCH)) engine.useSavesFolder(told) }
            val local = romsRoots.flatMap { runCatching { RomFolders.scanAny(it) }.getOrDefault(emptyList()) }.distinctBy { it.path }
            val remote = if (store.paired) runCatching { engine.roms().first }.getOrDefault(emptyList()) else emptyList()
            // A link made on an earlier look is read back; only files never seen before are matched by name or contents.
            links.useServer(store.serverUrl)
            val games = LibraryBuilder.build(local, remote, kept = { links.rom(it.path, it.sizeBytes)?.romId }, md5Of = ::md5Of)
                // A link kept from an earlier look still says how it was first made: by name, by contents or by hand.
                .map { game -> if (game.how == "kept") game.copy(how = game.local?.let { links.rom(it.path, it.sizeBytes)?.how } ?: Linked.NAME) else game }
            for (game in games) {
                val file = game.local ?: continue
                val rom = game.rom
                if (rom != null && game.how != null && game.how != "kept") links.linkRom(file.path, file.sizeBytes, rom.id, game.how!!)
            }
            // Links are dropped only while the server can be asked what it has; an offline look forgets nothing.
            if (remote.isNotEmpty()) links.prune(local.map { it.path }.toSet(), remote.map { it.id }.toSet())
            runCatching { links.persist() }
            state.value = state.value.copy(games = games, loading = false, romsFolder = store.romsFolder)
        }
    }

    private fun md5Of(game: LocalGame): String? {
        val file = File(game.path)
        val id = "${game.path}|${file.length()}|${file.lastModified()}"
        return hashes[id] ?: runCatching { RommClient.md5(file.readBytes()) }.getOrNull()?.also { hashes[id] = it }
    }

    // ---- what the screens list ----

    private fun relax(name: String) = name.lowercase().filter { it.isLetterOrDigit() }

    /** Every game and every save, joined where they are the same game, by system. */
    fun entries(games: List<LibraryGame>, statuses: List<GameStatus>): List<Entry> {
        // A second save file for a game that already has one synced is kept in the list: it shows under the same game.
        val left = statuses.sortedBy { it.state == GameState.OTHER_COPY }.toMutableList()
        val result = mutableListOf<Entry>()
        // A save tied to a ROM on an earlier look goes back to that ROM before any name is compared.
        val keptFor = games.associate { game -> game.key to left.firstOrNull { links.saveRom(it.key) == game.key } }
        left -= keptFor.values.filterNotNull().toSet()
        for (game in games) {
            // A game that is a playlist of discs also answers to each disc's name: a save is named after the disc it was started from.
            val names = setOf(relax(game.title)) + game.local?.discs.orEmpty().map { relax(it.stem) }
            val kept = keptFor[game.key]
            val status = kept ?: left.firstOrNull { it.platform != null && Systems.canon(it.platform!!) == game.system && relax(it.title) in names }
                ?: left.firstOrNull { it.platform == null && relax(it.title) in names && game.system in guess(it) }
            if (status != null) {
                left -= status
                // Remembered when the game's file is on this device: that is the ROM the save belongs to.
                if (kept == null && game.here) links.linkSave(status.key, game.key)
            }
            result += Entry(game.system, game.title, game, status)
        }
        worker.execute { runCatching { links.persist() } }
        for (status in left) {
            val system = status.platform?.let(Systems::canon) ?: guess(status).singleOrNull() ?: OTHER_SAVES
            result += Entry(system, status.title, null, status)
        }
        return result
    }

    /** The systems a save with no game on the server could belong to, from the core folder it sits in. */
    private fun guess(status: GameStatus): Set<String> {
        val folders = status.path?.split('/')?.dropLast(1).orEmpty()
        val core = folders.lastOrNull { Matcher.platformsOf(it) != null } ?: return ALL
        return Matcher.platformsOf(core).orEmpty().map(Systems::canon).toSet()
    }

    /**
     * The user says which game on RomM a game file is: a game's id, [LinkLedger.NONE] for none of them,
     * or null to go back to matching by name and contents.
     */
    fun matchRom(game: LibraryGame, romId: Long?) {
        val file = game.local ?: return
        if (romId == null) links.unlinkRom(file.path) else links.linkRom(file.path, file.sizeBytes, romId, Linked.HAND)
        links.persist()
        refresh()
    }

    /** The emulator a system's games are shown under: a chosen one that plays it, else RetroArch, else [OTHER]. */
    fun owner(system: String): String {
        store.text("owner:$system")?.let { return it }
        val installed = installedIds ?: Emulators.installed(context).map { it.emulator.id }.toSet().also { installedIds = it }
        // The front end's own choice comes first: it is what actually launches the game.
        frontEnd[system]?.takeIf { it in installed }?.let { return it }
        Emulators.known.firstOrNull { system in it.plays && engine.chosen(it.id) }?.let { return it.id }
        Emulators.known.firstOrNull { system in it.plays && it.id in installed }?.let { return it.id }
        // RetroArch only for a system one of its cores runs; anything else waits under "other" for its own emulator.
        return if (Engine.RETROARCH in installed && system in retroArchSystems) Engine.RETROARCH else OTHER
    }

    private val retroArchSystems: Set<String> = Matcher.DEFAULT_CORE_PLATFORMS.values.flatten().map(Systems::canon).toSet() + OTHER_SAVES

    /** The emulator a save belongs to. This is known, not guessed: it is where the save was found. */
    fun saveOwner(entry: Entry): String =
        if (Engine.onCard(entry.status?.platform)) Emulators.installed(context).firstOrNull { it.emulator.id in Engine.CARD_EMULATORS && engine.chosen(it.emulator.id) }?.emulator?.id ?: "armsx2"
        else SaveSources.emulatorOf(entry.status?.source) ?: Engine.RETROARCH

    // ---- moving games ----

    fun onWifi(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) || caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun update(key: String, change: (Transfer) -> Transfer) {
        state.value = state.value.copy(transfers = state.value.transfers.map { if (it.key == key && !it.done && it.error == null) change(it) else it })
    }

    /** Why a game could not be moved, said so the user knows what to do about it. */
    private fun reason(error: Throwable): String {
        val said = error.message.orEmpty()
        return when {
            error is java.net.SocketTimeoutException || "timeout" in said.lowercase() -> "RomM took too long to answer"
            error is java.net.ConnectException || error is java.net.UnknownHostException || error is java.net.NoRouteToHostException -> "RomM could not be reached"
            error is RommException && (error.code == 401 || error.code == 403) -> "RomM did not allow it"
            error is RommException && error.code == 507 || "space" in said.lowercase() -> "there is no space left"
            error is RommException -> "RomM said no (${error.code})"
            else -> said.ifEmpty { error.javaClass.simpleName }
        }
    }

    private fun queue(games: List<LibraryGame>, upload: Boolean): Boolean {
        if (!onWifi()) { state.value = state.value.copy(message = "Games move on Wi-Fi only."); return false }
        val waiting = state.value.active.map { it.key }.toSet()
        val added = games.filter { it.key !in waiting }.map { Transfer(it.key, it.title, upload, 0, it.sizeBytes) }
        // Finished and failed lines from an earlier batch are cleared when a new one starts.
        val kept = if (state.value.active.isEmpty()) emptyList() else state.value.transfers
        state.value = state.value.copy(transfers = kept.filter { old -> added.none { it.key == old.key } } + added, message = null)
        stop = false
        return true
    }

    /** Sends games on this device to the server, one after another, then has the server list them. */
    fun upload(games: List<LibraryGame>) {
        val sendable = games.filter { it.here && !it.onServer && it.local!!.singleFile }
        if (sendable.isEmpty() || !queue(sendable, upload = true)) return
        mover.execute {
            val client = engine.client()
            val touched = mutableSetOf<Long>()
            // What was sent, by the system it went to: the wait afterwards is for these to show up there.
            val arrived = mutableListOf<Pair<RemotePlatform, String>>()
            var sent = 0
            for (game in sendable) {
                if (stop) break
                var system: RemotePlatform? = null
                try {
                    val platform = platformFor(client, game.system).also { system = it }
                    // Every byte gone is not the end: RomM still has to put the file together, so the bar turns to "Checking".
                    client.uploadRom(platform.id, File(game.local!!.path), { done -> update(game.key) { it.copy(doneBytes = done, checking = done >= it.totalBytes) } }, { stop })
                    touched += platform.id
                    arrived += platform to game.local!!.fileName
                    sent++
                    // Sent, but not done: RomM lists a new file only after it has looked at its folder again.
                    update(game.key) { it.copy(doneBytes = it.totalBytes, checking = true) }
                } catch (error: Exception) {
                    val refused = error is RommException && (error.code == 401 || error.code == 403)
                    val there = error is RommException && (error.code == 400 || error.code == 409) && "already" in (error.message ?: "")
                    if (there) {
                        // RomM already has the file but does not list it: an earlier try got that far. It only
                        // needs RomM to look at its folder again, the same as a file just sent.
                        system?.let { touched += it.id; arrived += it to game.local!!.fileName }
                        sent++
                        update(game.key) { it.copy(doneBytes = it.totalBytes, checking = true) }
                        continue
                    }
                    update(game.key) { it.copy(error = if (stop) "Stopped" else if (refused) "Not allowed" else "Failed", why = if (stop) null else reason(error), checking = false) }
                    engine.activity.add("Could not send ${game.title}: ${error.message ?: error.javaClass.simpleName}")
                    if (refused) {
                        // The server said no: the rest would fail the same way.
                        store.scopes = store.scopes - RommClient.LIBRARY_SCOPES.toSet()
                        state.value = state.value.copy(message = "RomM did not allow it. Approve this device again in Settings.")
                        break
                    }
                }
            }
            if (sent > 0) {
                engine.activity.add(if (sent == 1) "Sent 1 game to RomM." else "Sent $sent games to RomM.")
                // The server lists a new file only after it has looked at the folder again. What is waited for
                // is the game appearing in its list, which takes seconds. The whole job is not waited for: it
                // goes on to look every game up online, and can run for minutes after the list is right.
                val task = runCatching { client.startScan(touched.toList()) }
                    .onFailure { engine.activity.add("RomM has the files but did not rescan: ${it.message}. Run a scan in RomM.") }.getOrNull()
                val until = System.currentTimeMillis() + 90_000
                while (task != null && System.currentTimeMillis() < until) {
                    Thread.sleep(2_500)
                    val listed = runCatching {
                        arrived.groupBy({ it.first }, { it.second }).all { (platform, names) -> client.roms(platform).map { it.fileName }.containsAll(names) }
                    }.getOrDefault(false)
                    if (listed || runCatching { client.taskEnded(task) }.getOrDefault(false)) break
                }
            }
            // The library is read again first, so a game shows as on RomM in the same moment its transfer ends.
            runCatching { refreshNow() }
            state.value = state.value.copy(transfers = state.value.transfers.map { if (it.checking) it.copy(checking = false, done = true) else it })
            // New games on the server mean their saves have somewhere to go.
            if (sent > 0) engine.sync()
        }
    }

    private fun platformFor(client: RommClient, system: String): RemotePlatform {
        if (platforms.none { Systems.canon(it.folder) == system }) platforms = client.platforms()
        return platforms.firstOrNull { Systems.canon(it.folder) == system }
            ?: client.createPlatform(system).also { platforms = platforms + it }
    }

    /** Fetches games from the server into the games folder, in the system's own folder. */
    fun download(games: List<LibraryGame>) {
        val root = romsRoot ?: run { state.value = state.value.copy(message = "Choose a games folder first."); return }
        val wanted = games.filter { !it.here && it.onServer && it.rom!!.singleFile && it.rom!!.fileName.isNotEmpty() }
        if (wanted.isEmpty() || !queue(wanted, upload = false)) return
        mover.execute {
            val client = engine.client()
            var got = 0
            for (game in wanted) {
                if (stop) break
                val rom = game.rom!!
                // The folder this device already uses for the system, whatever it is called and whichever linked folder it is in.
                val folder = romsRoots.flatMap { linked -> if (Systems.of(linked.name) != null) listOf(linked) else linked.listFiles().orEmpty().filter { it.isDirectory } }
                    .firstOrNull { Systems.canon(it.name) == game.system } ?: File(root, game.system)
                val target = File(folder, rom.fileName)
                val part = File(folder, rom.fileName + ".part")
                try {
                    folder.mkdirs()
                    check(root.usableSpace > rom.sizeBytes + 64L * 1024 * 1024) { "not enough space" }
                    part.outputStream().use { out -> client.downloadRom(rom, out) { done -> if (stop) throw RommException(0, "stopped"); update(game.key) { it.copy(doneBytes = done) } } }
                    check(rom.sizeBytes == 0L || part.length() == rom.sizeBytes) { "the file arrived incomplete" }
                    check(!target.exists()) { "a file of this name is already here" }
                    check(part.renameTo(target)) { "the file could not be put in place" }
                    got++
                    update(game.key) { it.copy(done = true, doneBytes = it.totalBytes) }
                } catch (error: Exception) {
                    part.delete()
                    update(game.key) { it.copy(error = if (stop) "Stopped" else if ("space" in (error.message ?: "")) "No space" else "Failed", why = if (stop) null else reason(error)) }
                    engine.activity.add("Could not fetch ${game.title}: ${error.message ?: error.javaClass.simpleName}")
                }
            }
            if (got > 0) engine.activity.add(if (got == 1) "Fetched 1 game from RomM." else "Fetched $got games from RomM.")
            // A game now on this device may have a save waiting for it on RomM: the library is read, then a pass fetches it.
            if (got > 0) { runCatching { refreshNow() }; engine.sync() }
            finish()
        }
    }

    private fun finish() {
        refresh()
    }

    /** Stops after the game that is moving now; nothing half-sent is kept on either side. */
/** Lets go of a batch that has finished with nothing wrong, so its "done" is not left standing on screen. */
    fun clearFinished() {
        val now = state.value
        if (now.active.isEmpty() && now.transfers.none { it.error != null }) state.value = now.copy(transfers = emptyList())
    }

    fun stopTransfers() {
        stop = true
        state.value = state.value.copy(transfers = state.value.transfers.map { if (!it.done && it.error == null && it.doneBytes == 0L) it.copy(error = "Stopped") else it })
    }

    // ---- pictures ----

    private val covers = ConcurrentHashMap<String, ImageBitmap>()
    private val noCover = ConcurrentHashMap.newKeySet<String>()

    /**
     * A game's cover, when one exists: the server's for a game it has, or the picture a front end
     * already downloaded next to the games. Null when there is none; nothing is shown in its place.
     */
    fun cover(entry: Entry): ImageBitmap? {
        val key = entry.key
        covers[key]?.let { return it }
        if (key in noCover) return null
        val bytes = runCatching { frontEndCover(entry) ?: serverCover(entry) }.getOrNull()
        val picture = bytes?.let {
            runCatching {
                // Decoded no larger than a tile needs: a library of full-size scans would not fit in memory.
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(it, 0, it.size, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 400) sample *= 2
                BitmapFactory.decodeByteArray(it, 0, it.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()
        }
        // Pictures are kept for the screens in view, not for a whole library.
        if (covers.size > 160) covers.clear()
        if (picture == null) noCover += key else covers[key] = picture
        return picture
    }

    private fun serverCover(entry: Entry): ByteArray? {
        val rom = entry.game?.rom?.takeIf { it.cover != null } ?: return null
        val file = File(context.cacheDir, "covers/${rom.id}")
        if (file.isFile) return file.readBytes()
        if (!store.paired) return null
        return engine.client().cover(rom)?.also { file.parentFile?.mkdirs(); file.writeBytes(it) }
    }

    private fun frontEndCover(entry: Entry): ByteArray? {
        val local = entry.game?.local ?: return null
        val folder = File(local.path).parentFile?.name ?: return null
        for (root in roots()) for (media in listOf("ES-DE/downloaded_media", ".emulationstation/downloaded_media")) for (kind in listOf("covers", "miximages", "screenshots")) {
            for (ext in listOf("png", "jpg")) {
                val file = File(root, "$media/$folder/$kind/${local.stem}.$ext")
                if (file.isFile) return file.readBytes()
            }
        }
        return null
    }

    companion object {
        /** Shown as an emulator on the home screen: games no chosen emulator plays. */
        const val OTHER = "other"

        /** Shown as an emulator on the home screen: games on the server that are not on this device. */
        const val ROMM = "romm"

        /** The "system" of a save whose game could not be placed. */
        const val OTHER_SAVES = "saves"

        private val ALL = Systems.all.map { it.id }.toSet()
    }
}
