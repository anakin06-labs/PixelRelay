package io.github.anakin06labs.pixelrelay.app

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.FileObserver
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Keeps saves in step while the app is not on screen. It runs quietly with one
 * silent, ongoing notification and syncs:
 * - shortly after a save file stops changing;
 * - when the screen turns on, so a save from another device is in place before a game is opened;
 * - when the screen goes off, so a save made just before is sent before the device sleeps;
 * - when a network appears;
 * - when another device says it sent a save, or the server's list is seen to have changed;
 * - on a slow timer, as a fallback.
 */
class SyncService : Service() {
    private val scope = CoroutineScope(Dispatchers.Default + Job())
    private val worker = HandlerThread("pixelrelay-sync").apply { start() }
    private val handler by lazy { Handler(worker.looper) }
    // Which app is in front is watched on a thread of its own: a look that is under way must not hold up the answer
    // an emulator is owed the moment it opens (PR-DISKO-1).
    private val watcher = HandlerThread("pixelrelay-watch").apply { start() }
    private val watching by lazy { Handler(watcher.looper) }
    private val engine by lazy { Engine.get(this) }
    private val watch = FolderWatch()
    private var observedRoot: String? = null
    private var nudges: Nudge.Listener? = null

    /** Without Usage access nobody says that an emulator Android tells nothing of was played: the times of its files are asked for, and it is looked at when one changed (PR-SYNC-2). */
    private fun askUnseen(awake: Boolean) {
        // The player saved and pressed the power button: kept awake for the question, and for the look by the look's own means.
        val lock = if (awake) getSystemService(android.os.PowerManager::class.java).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "PixelRelay:unseen").apply { acquire(UNSEEN_AWAKE_MILLIS) } else null
        scope.launch(Dispatchers.IO) {
            try {
                val changed = runCatching { engine.changedUnseen() }.onFailure { Diag.error("emulators nothing tells of", it) }.getOrDefault(emptySet())
                if (changed.isNotEmpty()) { Diag.detail("written, asked about: " + changed.joinToString()); sleep.wrote(); request(0, changed) }
            } finally { runCatching { if (lock?.isHeld == true) lock.release() } }
        }
    }

    private val syncNow = Runnable {
        dueAt = 0L; sleep.look { engine.syncAsked() }; watchFolder()
        // A whole look that made way for a save is made again in a while.
        if (engine.wholeLater) request(WHOLE_LATER_MILLIS, emptySet())
    }

    private val wake = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) { slept = true; engine.screen(on = false); sleep.off(); return askUnseen(awake = true) }
            woke = true; engine.screen(on = true)
            sleep.on()
            lookIfNews("screen on")
        }
    }

    /**
     * The screen came on, or the network came back: nothing is gone through for that alone (PR-SYNC-2). The server is asked
     * the one short question whether its saves changed, and a look follows only when they did, when the server had been
     * away, or when a save here still waits to be read. With no network yet, the network's return asks again.
     */
    private fun lookIfNews(why: String) {
        scope.launch(Dispatchers.IO) {
            if (getSystemService(ConnectivityManager::class.java).activeNetwork == null) return@launch Diag.detail("$why: no network yet, no look")
            engine.store.serverUrl?.let(Nudge::greet)
            val news = runCatching { WakeLook.untilAnswered({ WakeLook.afresh(engine::serverMoved) }, { engine.away }) { kotlinx.coroutines.delay(it) }.let { moved -> WakeLook.needed(engine.unsettled(), engine.wholeOwed()) { moved } } }.getOrDefault(true)
            Diag.detail("$why: " + if (news) "something changed, a look" else "nothing changed, no look")
            // Something else is owed as well, or nothing but another device's save: that one is seen to alone (PR-SYNC-2.2).
            if (news) request(0, if (engine.unsettled() || engine.wholeOwed()) null else engine.movedIn)
            // The look may find the network not ready yet, and the server may need a moment more: asked on, until everything had its answer.
            if (news || !engine.reached) askOn()
        }
    }
    /** Asks the server again and again for a while after it was silent, whether that is said already or not. One at a time, and not while the screen is off (PR-SYNC-4.1). */
    private fun askOn() = synchronized(this) {
        asking?.cancel()
        asking = scope.launch(Dispatchers.IO) {
            val power = getSystemService(android.os.PowerManager::class.java)
            WakeLook.askOn({ engine.reached }, { power.isInteractive }, { engine.snapshot.value.running }, { WakeLook.afresh(engine::serverMoved) }, { request(0) }) { kotlinx.coroutines.delay(it) }
        }
    }
    private var asking: kotlinx.coroutines.Job? = null

    /**
     * App storage that no connection reaches is tried for again. Where that changes what is to be said, a look follows (PR-SETUP-2.5). Not while
     * the player is at Unlock: a try switches Wireless debugging on and off, and their code would go with it. Nor while an emulator is on the
     * screen: Android may ask about the network then, over the game. Nor while the server is away (PR-SYNC-4.4). It is made up for as the
     * emulator is left and the server answers.
     */
    private fun askUnlock(now: Boolean = false) {
        if (engine.store.pausedAll || !ProtectedAccess.outOfReach(this)) return
        if (PairingService.stage.value.let { it !is PairingService.Stage.Idle && it !is PairingService.Stage.Done && it !is PairingService.Stage.Failed }) return
        if (engine.saidAway || Foreground.onScreen(this, Engine.EMULATOR_PACKAGES)) { unlockOwed = now || unlockOwed == true; return }
        if (runCatching { ProtectedAccess.again(this, now) }.getOrDefault(false)) request(0)
    }
    /** A try that was left out, and whether it was one for a network that came back. Null for none. */
    @Volatile private var unlockOwed: Boolean? = null

    /** An app was installed or taken off this device. One that is only updated is neither. */
    private val apps = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val name = intent.data?.schemeSpecificPart ?: return
            if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
            Emulators.changed()
            if (intent.action == Intent.ACTION_PACKAGE_REMOVED) scope.launch(Dispatchers.IO) { if (runCatching { engine.removed(name) }.getOrDefault(false)) request(0) }
            else if (Emulators.known.any { name in it.packages }) request(0)
        }
    }

    /** The screen went off, and it came on again: an emulator that is open is left by the one and opened by the other (PR-DISKO-1). */
    @Volatile private var slept = false
    /** Which app is in front has to be asked: Android tells only of what is opened from now on. So too as this service starts, in the middle of a game. */
    @Volatile private var woke = true
    // A look it asks for is the one already owed: at the emulator that just saved, where one was named.
    private val sleep by lazy { Asleep(this, engine, watching, { dueAt != 0L }) { request(it, engine.lastOnly?.takeIf { dueAt == 0L } ?: emptySet()) } }

    @Volatile private var atStart: Network? = null
    private val network = object : ConnectivityManager.NetworkCallback() {
        // Android names the network that is already there as soon as it is asked: that is not one coming back, and the
        // look at the start is enough (PR-SYNC-6).
        override fun onAvailable(network: Network) { if (network == atStart) atStart = null else { lookIfNews("network back"); scope.launch(Dispatchers.IO) { kotlinx.coroutines.delay(NETWORK_MILLIS); askUnlock(now = true) } } }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        try {
            startForeground(NOTIFICATION, notification(this, engine.snapshot.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } catch (error: Exception) {
            // Android refuses this when the app is restarted in the background. The periodic worker and
            // the next time the app is opened start the service again.
            worker.quitSafely(); watcher.quitSafely()
            stopSelf()
            return
        }
        started = true
        ProtectedAccess.tidy(this)
        scope.launch(Dispatchers.IO) { runCatching { StayRunning.ensure(this@SyncService) }.onFailure { Diag.error("stay running", it) } }
        registerReceiver(apps, IntentFilter().apply { addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_ADDED); addDataScheme("package") })
        registerReceiver(wake, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT) })
        getSystemService(ConnectivityManager::class.java).run { atStart = activeNetwork; registerDefaultNetworkCallback(network) }
        // A look as the service starts, whatever the network: with none, Android never says one is there, and a save
        // changed away from the server would wait for the slow timer before it is even recorded (PR-SYNC-1, PR-SYNC-4).
        request(0)
        scope.launch {
            engine.snapshot.collectLatest { snapshot ->
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(this@SyncService, snapshot))
                // A save that needs a decision is a notification, unless Disko has it over its emulator (PR-DISKO-2).
                Notes.decisions(this@SyncService, engine, snapshot.needUser.filterNot(engine::decided), OpenDisko.shownOver)
                Notes.files(this@SyncService, snapshot.standing == LookEnd.NO_FILES)
                // A save was still being written: look again once it has been left alone, without waiting for the next regular look.
                if (snapshot.settling && !snapshot.running) request(engine.lookAgainMillis(), engine.leftWriting.ifEmpty { null } ?: engine.lastOnly)
                if (!snapshot.running) OpenDisko.refresh(this@SyncService, engine)
            }
        }
        // The games are listed a moment after the service starts, and again when they change: the watch on them follows the list.
        scope.launch(Dispatchers.IO) {
            var last: Any? = null
            // Read now and not when a look comes to it: a game started meanwhile would not be seen, and the one in hand is told by them (PR-DISKO-1.7).
            engine.library.refreshSoon()
            engine.library.flow.collect { library -> if (library.games !== last) { last = library.games; runCatching { watchGames() }.onFailure { Diag.error("watching the games", it) }; OpenDisko.refresh(this@SyncService, engine) } }
        }
        handler.postDelayed(object : Runnable {
            override fun run() { request(0); handler.postDelayed(this, FALLBACK_MILLIS) }
        }, FALLBACK_MILLIS)
        // Another device says so when it has sent a save, but not across networks, and the message can be lost. So
        // the server's list is looked at too, while the screen is on. In a game as well: Disko may not say
        // that its save is synced when another device has saved since (PR-DISKO-1), and without him it is looked for all the same.
        scope.launch(Dispatchers.IO) {
            val power = getSystemService(android.os.PowerManager::class.java)
            while (true) {
                kotlinx.coroutines.delay(listMillis)
                if (power.isInteractive && engine.serverMoved()) request(0, engine.movedIn)
            }
        }
        scope.launch(Dispatchers.IO) {
            val power = getSystemService(android.os.PowerManager::class.java)
            while (true) { kotlinx.coroutines.delay(unseenMillis); if (power.isInteractive) askUnseen(awake = false) }
        }
        scope.launch(Dispatchers.IO) {
            val power = getSystemService(android.os.PowerManager::class.java)
            while (true) { kotlinx.coroutines.delay(unlockMillis); if (power.isInteractive) askUnlock() }
        }
        engine.awayNews = { OpenDisko.refresh(this, engine) }
        // A question had no answer: it is asked again soon, and nothing is said before the break has lasted (PR-SYNC-4.1).
        engine.silentNews = ::askOn
        // Told whose save went, the look is at that emulator alone, and at once (PR-SYNC-2).
        nudges = Nudge.listen(this, { engine.store.serverUrl }) { named -> if (named.isEmpty()) request(1_500) else request(HEARD_MILLIS, named) }
        // With usage access the app can see an emulator leave the screen: the save is then read and sent at once,
        // for every emulator, instead of a minute after the file was last written. Without it, the minute stands.
        watching.postDelayed(object : Runnable {
            private val fronts = io.github.anakin06labs.pixelrelay.core.Fronts(System.currentTimeMillis() - 1_000)
            private var inGame = false
            private var wasFree = emptySet<String>()
            private var opened: String? = null
            private var openedAt = 0L
            private var playing: String? = null
            private var peekedAt = 0L
            private val peeking = java.util.concurrent.atomic.AtomicBoolean(false)
            private var keeping = false
            private var peekedAny = false
            private var ranAt = 0L
            private var notedAt = 0L
            @Volatile private var askingList = false
            private var gameScreen = Engine.GameUnknown.NOT

            /** Android cannot tell the app of a save behind the unlock: the open emulator, and no other, is asked about every few seconds (PR-SYNC-5). */
            private fun peek(now: Long) {
                val open = opened
                // With the server away there is nowhere to send a save: nothing is kept open for it through the game (PR-SYNC-4.4).
                if (keeping && (open == null || engine.saidAway)) { keeping = false; scope.launch(Dispatchers.IO) { ProtectedAccess.keep(this@SyncService, false) } }
                if (open == null) { if (peekedAny) { peekedAny = false; engine.peekOver() }; return }
                if (now - peekedAt < PEEK_MILLIS || !peeking.compareAndSet(false, true)) return
                peekedAt = now
                peekedAny = true
                if (!keeping && !engine.saidAway) { keeping = true; ProtectedAccess.keep(this@SyncService, true) }
                scope.launch(Dispatchers.IO) {
                    try {
                        val id = Emulators.installed(this@SyncService).firstOrNull { it.packageName == open }?.emulator?.id ?: return@launch
                        if (!engine.peeks(id)) return@launch
                        if (engine.madeItsFolders(id)) request(0)
                        else if (engine.peek(id)) { if (!engine.noticedSame) engine.wrote(id, engine.noticedWrite); sleep.wrote(); OpenDisko.refresh(this@SyncService, engine); request(engine.afterWriteMillis(emulatorId = id, written = engine.noticedWrite), setOf(id)) }
                    } catch (error: Exception) { Diag.error("an open emulator's saves", error) } finally { peeking.set(false) }
                }
            }

            override fun run() {
                val now = System.currentTimeMillis()
                var front = runCatching { Foreground.news(this@SyncService, fronts) }.getOrNull()
                if (slept) {
                    slept = false
                    opened?.let { left -> val since = openedAt; opened = null; OpenDisko.left(this@SyncService, stay = false, asleep = true); scope.launch(Dispatchers.IO) { usedApp(left, since) } }
                }
                // Not every device says that what was open is open again.
                if (woke) { woke = false; if (front == null && opened == null) front = runCatching { Foreground.current(this@SyncService) }.getOrNull()?.takeIf { it in Engine.EMULATOR_PACKAGES } }
                if (front != null) {
                    val game = front in Engine.EMULATOR_PACKAGES
                    if (inGame && !game) {
                        // The look follows from the emulator that was left, below. With none known to have been open, everything is looked at.
                        engine.closedAt = now; if (opened == null) request(CLOSED_MILLIS)
                    }
                    inGame = game
                    // An emulator has come to the front: the server is asked and Disko answers, once for each opening (PR-DISKO-1).
                    if (game && front != opened) {
                        // Another emulator straight after one: the one left was used, all the same.
                        opened?.let { left -> val since = openedAt; scope.launch(Dispatchers.IO) { usedApp(left, since) } }
                        opened = front; openedAt = now
                        scope.launch(Dispatchers.IO) { runCatching { Emulators.installed(this@SyncService).firstOrNull { it.packageName == front }?.let { OpenDisko.opened(this@SyncService, engine, it, now) } }.onFailure { Diag.error("answer at open", it) } }
                    } else if (!game) {
                        if (opened != null) {
                            // He stays to say what came of the save, but never over PixelRelay itself (PR-DISKO-1).
                            OpenDisko.left(this@SyncService, stay = front != packageName)
                            // What it wrote while it was open is looked for, where its saves are not known yet (PR-FIND-2, PR-FIND-1).
                            val left = opened!!; val since = openedAt
                            scope.launch(Dispatchers.IO) { usedApp(left, since) }
                        }
                        opened = null
                    }
                }
                peek(now)
                // For the notes: this look every second was held up, or no game is told while an emulator is open.
                if (ranAt > 0 && now - ranAt > 4_000) Diag.detail("the watch on the open app was held up for ${now - ranAt} ms")
                ranAt = now
                if (opened != null && playing == null && now - openedAt > 12_000 && now - notedAt > NO_GAME_NOTED) { notedAt = now; Diag.detail("no game told: $opened, Disko over ${OpenDisko.emulator}; " + OpenDisko.emulator?.let(engine::toldFrom)) }
                // RetroArch closes its game without leaving the screen it was played on, and notes that.
                // A game of a folder Android tells nothing of: how the emulator was opened, or RetroArch's own list, names it.
                if (opened != null && (playing == null || engine.supposed || OpenDisko.emulator == Engine.RETROARCH) && !askingList && now - openedAt > 1_500) { askingList = true; scope.launch(Dispatchers.IO) { runCatching { engine.askWhatRuns() }.onFailure { Diag.error("what runs", it) }; askingList = false } }
                // The emulator went to its game screen or back to its menu, and no game is told: what he says is another then (PR-DISKO-1.7).
                if (opened != null && playing == null) {
                    val on = OpenDisko.emulator?.let(engine::unknownGame) ?: Engine.GameUnknown.NOT
                    if (on != gameScreen) { gameScreen = on; OpenDisko.refresh(this@SyncService, engine) }
                } else gameScreen = Engine.GameUnknown.NOT
                // Another game in the same emulator, or the first one: Disko shows how that one stands (PR-DISKO-1).
                if (opened != null) OpenDisko.emulator?.let(engine::playing).let { if (it != playing) { playing = it; engine.noteFiles(); Diag.now("game being played: $it"); OpenDisko.refresh(this@SyncService, engine); scope.launch(Dispatchers.IO) { runCatching { engine.noteRunning() }.onFailure { Diag.error("the running game", it) } } } }
                // A newer save is waiting for its emulator to be closed: it is put in place the moment that
                // emulator is no longer running, not at the next regular look.
                val held = runCatching { engine.heldBy() }.getOrDefault(emptyList())
                val gone = runCatching { held.filter { !engine.stillHeld(it) }.flatten().toSet() }.getOrDefault(emptySet())
                val left = gone - wasFree
                if (left.isNotEmpty()) {
                    Diag.detail("waiting saves: their emulator was left")
                    // That emulator alone is looked at: its save is in place in a moment, and the others are not gone through (PR-SYNC-2.2).
                    request(500, runCatching { Emulators.installed(this@SyncService).filter { it.packageName in left }.map { it.emulator.id }.toSet() }.getOrNull()?.ifEmpty { null })
                }
                wasFree = gone
                unlockOwed?.let { owed -> if (!engine.saidAway && !Foreground.onScreen(this@SyncService, Engine.EMULATOR_PACKAGES)) { unlockOwed = null; scope.launch(Dispatchers.IO) { askUnlock(owed) } } }
                watching.postDelayed(this, 1_000)
            }
        }, 1_000)
        watchFolder()

    }

    /** An emulator app was on the screen from [since] and has been left: the engine is told, before the look that follows. */
    private fun usedApp(packageName: String, since: Long) {
        val id = runCatching { Emulators.installed(this).firstOrNull { it.packageName == packageName }?.emulator?.id }.getOrNull()
        fun tell(last: Boolean) = id != null && runCatching { engine.used(id, since - 5_000, last) }.onFailure { Diag.error("an emulator used", it) }.getOrDefault(false)
        // An emulator whose saves are known is looked at alone, and its save is on its way within the second (PR-SYNC-2).
        val known = id?.takeIf { runCatching { engine.chosen(it) }.getOrDefault(false) }?.let(::setOf)
        val again = tell(last = false)
        request(if (known == null) 0 else LEFT_MILLIS, known)
        // Some write their save out only some seconds after they are left. Not while it is open again: that is told when it is left.
        if (again) scope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(AGAIN_MILLIS)
            if (Foreground.onScreen(this@SyncService, setOf(packageName)) && !engine.asleep) return@launch
            tell(last = true); request(0, known)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SYNC -> { engine.pressed = true; request(0) }
            ACTION_PAUSE -> { engine.store.pausedAll = true; engine.again(); engine.activity.add("Sync paused on this device."); request(0) }
            ACTION_RESUME -> { engine.pressed = true; engine.store.pausedAll = false; engine.again(); engine.activity.add("Sync resumed on this device."); request(0) }
        }
        return START_STICKY
    }

    private var started = false

    override fun onDestroy() {
        scope.cancel()
        engine.awayNews = {}; engine.silentNews = {}
        if (!started) return super.onDestroy()
        runCatching { unregisterReceiver(wake) }; runCatching { unregisterReceiver(apps) }
        sleep.release()
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(network) }
        watch.close()
        nudges?.stop()
        // The watch on the app in front ends with the service: it does not go on beside the next one.
        worker.quitSafely(); watcher.quitSafely()
        super.onDestroy()
    }

    /** Asks for a pass after [delayMillis]. Requests that pile up collapse into one. */
    private fun request(delayMillis: Long, only: Set<String>? = null) {
        // Null: everything. Named: those emulators alone. Empty: whatever is owed already.
        if (only == null) engine.ask(null) else only.forEach(engine::ask)
        // The soonest one asked for stands: a slower request never pushes back a quicker one already waiting.
        val due = android.os.SystemClock.uptimeMillis() + delayMillis
        if (dueAt != 0L && dueAt <= due && handler.hasCallbacks(syncNow)) { Diag.detail("look asked for in ${delayMillis}ms: a sooner one is already waiting"); return }
        Diag.detail("look asked for in ${delayMillis}ms")
        dueAt = due
        handler.removeCallbacks(syncNow)
        handler.postDelayed(syncNow, delayMillis)
    }
    @Volatile private var dueAt = 0L

    private var gameWatchOf: List<Any>? = null

    /**
     * Watches the folders the games are in, to know which one is being played (PR-DISKO-1): its file is opened as it starts, and some emulators keep it open until it ends. One
     * watch for each folder, as Android gives only the file's name. Set up again when the games on the device change.
     */
    private fun watchGames() {
        val games = engine.library.flow.value.games.filter { it.here }
        val told = engine.savesThatTell()
        val signature = games.map { it.local!!.path } + told.keys.sorted()
        if (signature == gameWatchOf) return
        gameWatchOf = signature
        // Every file of a game stands for it, by its folder and name.
        val keys = HashMap<String, String>()
        for (game in games) { val main = File(game.local!!.path); for (file in listOf(main) + game.local!!.members.map { File(main.parentFile, it) }) keys.putIfAbsent(file.path, game.key) }
        for ((file, game) in told) keys.putIfAbsent(file, game)
        val endings = keys.keys.map { it.substringAfterLast('.').lowercase() }.toSet() - "sav"
        val all = keys.keys.mapNotNull { File(it).parentFile }.distinct(); val folders = all.take(MOST_FOLDERS)
        // One that is copied in is whole once it is closed after the writing.
        val moved = FileObserver.MOVED_FROM or FileObserver.MOVED_TO or FileObserver.DELETE or FileObserver.CLOSE_WRITE
        watch.ask("games", folders.map { folder ->
            FolderWatch.Want(folder, FileObserver.OPEN or FileObserver.CLOSE_NOWRITE or moved) hear@{ event, path ->
                // A game was copied in, renamed, moved or deleted by hand: the games are read again, so that its save is where it will be looked for (PR-MATCH-1).
                if (event and moved != 0) { if (path != null && path.substringAfterLast('.').lowercase() in endings) gamesChanged(); return@hear }
                val file = File(folder, path ?: return@hear).path
                engine.gameFile(keys[file] ?: return@hear, file, opened = event and FileObserver.OPEN != 0)
            }
        })
        if (engine.gamesWatchedFrom == 0L && folders.isNotEmpty()) engine.gamesWatchedFrom = System.currentTimeMillis()
        Diag.detail("watching ${folders.size} games folders" + if (all.size > folders.size) ", and ${all.size - folders.size} more are not watched: a game started from there is told by its save" else "")
    }

    private val readGames = Runnable { scope.launch(Dispatchers.IO) { Diag.detail("a game file was copied, renamed, moved or deleted"); runCatching { engine.library.upToDate() }.onFailure { Diag.error("the games read again", it) } } }
    /** Once for many: a few seconds after the last of them. */
    private fun gamesChanged() { watching.removeCallbacks(readGames); watching.postDelayed(readGames, GAMES_CHANGED_MILLIS) }

    /** Watches the saves folder and every folder in it, so a pass follows soon after a game saves. */
    private fun watchFolder() {
        // RetroArch's saves folder, and the saves folder of every other emulator whose saves are in reach
        // as plain files. A folder Android hides cannot be watched; those are caught by the regular look.
        // Any emulator's saves folder that is an ordinary one, wherever it was found or moved to.
        fun below(paths: List<String>, depth: Int) = paths.distinct().filter { !engine.locked(it) }.map { java.io.File(it) }.filter { it.isDirectory }
            .flatMap { it.walkTopDown().maxDepth(depth).filter { folder -> folder.isDirectory }.take(600).toList() }
        // Each emulator's folders apart: a save written says whose it is, and that emulator alone is looked at (PR-SYNC-2).
        val byEmulator = LinkedHashMap<String, List<File>>()
        fun add(id: String, folders: List<File>) { if (folders.isNotEmpty()) byEmulator[id] = (byEmulator[id].orEmpty() + folders).distinct() }
        if (engine.chosen(Engine.RETROARCH)) {
            add(Engine.RETROARCH, below(engine.retroArchFolders(), 3).filterNot(engine::anothers))
            if (engine.statesOn) add(Engine.RETROARCH, if (engine.statesBeside) engine.statesWatched().take(600) else below(listOfNotNull(engine.store.text("src:states")), 9))
        }
        // Some keep a save many folders down (a 3DS save is eleven below its folder): all of them are watched.
        for (source in SaveSources.all) add(source.emulator, below(listOfNotNull(engine.treeOf(source)?.path), 14))
        // A folder picked for one game inside its emulator is watched as the emulator's own is (PR-FIND-2).
        for (id in SaveSources.all.map { it.emulator }.distinct()) add(id, below(engine.gameHomes(id).values.toList(), 6))
        // Another folder that was picked for an emulator: what it keeps for itself there is written as that one comes into use (PR-FIND-2.2).
        for (id in SaveSources.all.map { it.emulator }.distinct()) add(id, below(engine.watchedPlaces(id), 1))
        for (card in engine.cardEmulators()) add(card.emulator.id, below(listOfNotNull(engine.given(card.emulator.id)), 9))
        // Every other emulator's save states folder, where it is an ordinary one: a state made goes as a save does (PR-STATE-1).
        if (engine.statesOn) for (line in StateLines.all) if (engine.chosen(line.emulator)) add(line.emulator, below(listOfNotNull(engine.statesFolderOf(line.emulator)), 4))
        // Nothing to watch (the SD card is out): the old watch is dead, and is set up afresh when the folder is back.
        if (byEmulator.isEmpty()) { watch.ask("saves", emptyList()); observedRoot = null; return }
        val signature = byEmulator.entries.joinToString("|") { (id, folders) -> id + ":" + folders.joinToString(",") { it.path } }
        // The same folders: only one whose watch was lost, as with a card that is back, is watched anew.
        if (signature == observedRoot) return watch.mend()
        observedRoot = signature
        // One watch for each folder: what is written is then known by its whole path, and a save is told from another file (PR-DISKO-1.9).
        watch.ask("saves", byEmulator.flatMap { (id, folders) -> folders.map { id to it } }.map { (id, folder) ->
            FolderWatch.Want(folder, FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO or FileObserver.CREATE or FileObserver.DELETE) hear@{ event, path ->
                // A look in seconds, whether or not the emulator is still open (PR-SYNC-2).
                // A save the app itself has just put in place is not news: looking at it again would only repeat the look.
                if (path != null && io.github.anakin06labs.pixelrelay.core.OwnWrites.named(path)) return@hear
                // melonDS opens each game's save for writing as the game starts, and writes nothing: a file as old as before is no save made now.
                if (path != null && event and FileObserver.CLOSE_WRITE != 0 && File(folder, path).let { it.isFile && System.currentTimeMillis() - it.lastModified() !in -60_000..15_000 }) return@hear
                // Written anew with nothing changed in it is no save found (PR-DISKO-1.9). A look follows all the same.
                if (path != null && event and (FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO) != 0 && engine.asLastSeen(id, File(folder, path).path)) { Diag.detail("written by $id without a change: $path"); request(engine.afterWriteMillis(emulatorId = id), setOf(id)); return@hear }
                // Disko says that a save was found the moment it is written, and the look comes after.
                if (path != null && event and (FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO) != 0 && engine.found(id, File(folder, path))) OpenDisko.found(this@SyncService, engine, id)
                Diag.detail("written by $id: $path ($event)"); engine.wrote(id); sleep.wrote(); request(engine.afterWriteMillis(emulatorId = id), setOf(id))
            }
        })
    }

    companion object {
        /** The games folders watched at most. Android gives an app tens of thousands of watches; each costs a moment as it is set. */
        private const val MOST_FOLDERS = 4_000
        private const val NOTIFICATION = 1
        /** How soon after an emulator leaves the screen its saves are looked at. */
        private const val AGAIN_MILLIS = 30_000L
        /** How often an open emulator behind the unlock is asked whether it has saved. */
        private const val PEEK_MILLIS = 2_000L
        /** How often it is noted that no game is told while an emulator is open. */
        private const val NO_GAME_NOTED = 60_000L
        private const val CLOSED_MILLIS = 6_000L
        /** Longer than the while after a reading in which the games are not read again. */
        private const val GAMES_CHANGED_MILLIS = 5_500L
        /** How soon the emulator that was left is looked at: Android says a moment late that it has gone. */
        private const val LEFT_MILLIS = 300L
        /** How long after it made way a whole look is made again. */
        private const val WHOLE_LATER_MILLIS = 8_000L
        /** How soon a save another device says it sent is fetched. */
        private const val HEARD_MILLIS = 200L
        /** Android names a network a moment before anything can be asked of it. */
        private const val NETWORK_MILLIS = 2_000L
        private const val FALLBACK_MILLIS = 15 * 60_000L
        /** How often the server's list is asked about while the screen is on. A test asks sooner. */
        @Volatile internal var listMillis = 30_000L
        /** How often the emulators nothing tells of are asked about while the screen is on. A test asks sooner. */
        @Volatile internal var unseenMillis = 120_000L
        /** How often app storage that is out of reach is tried for again while the screen is on. A test asks sooner. */
        @Volatile internal var unlockMillis = 120_000L
        private const val UNSEEN_AWAKE_MILLIS = 20_000L
        const val ACTION_SYNC = "io.github.anakin06labs.pixelrelay.SYNC"
        const val ACTION_PAUSE = "io.github.anakin06labs.pixelrelay.PAUSE"
        const val ACTION_RESUME = "io.github.anakin06labs.pixelrelay.RESUME"

        /** Asks the running service for a look now. */
        fun look(context: Context) { runCatching { context.startService(Intent(context, SyncService::class.java).setAction(ACTION_SYNC)) } }

        /** Starts the service if setup is complete. Safe to call often. */
        fun ensureRunning(context: Context) {
            val engine = Engine.get(context)
            if (!engine.store.setupDone) return
            runCatching { context.startForegroundService(Intent(context, SyncService::class.java)) }
            val request = PeriodicWorkRequestBuilder<KeepAliveWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("keep-alive", ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun send(context: Context, action: String) {
            runCatching { context.startForegroundService(Intent(context, SyncService::class.java).setAction(action)) }
        }

        private fun service(context: Context, action: String, code: Int): PendingIntent = PendingIntent.getForegroundService(
            context, code, Intent(context, SyncService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE,
        )

        /** An emulator started syncing (PR-DISKO-2): said once for each, by its name. A press opens its page. */
        fun startedSyncing(context: Context, ids: List<String>) { Notes.syncsNow(context, ids) }

        /** Disko has come over an emulator, or has gone: a decision he does not show is a notification, and one he shows is not (PR-DISKO-2). */
        fun notes(context: Context) { val engine = Engine.get(context); Notes.decisions(context, engine, engine.toDecide(), OpenDisko.shownOver) }

        /** The one ongoing notification: silent, names the last save that moved, and offers Pause, or Resume while everything is paused. */
        fun notification(context: Context, snapshot: Snapshot): Notification =
            Notes.ongoing(context, Engine.get(context).store) { word -> if (word == "Resume") service(context, ACTION_RESUME, 2) else service(context, ACTION_PAUSE, 3) }
    }
}

/** Restarts the service after the device restarts or the app is updated. */
class StartupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = SyncService.ensureRunning(context)
}

/** A slow timer that brings the service back if Android stopped it, and syncs once in case it cannot start. */
class KeepAliveWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        SyncService.ensureRunning(applicationContext)
        Engine.get(applicationContext).sync()
        return Result.success()
    }
}

/** Whether a look through everything is worth making as the device wakes or its network returns (PR-SYNC-2): only for news. */
object WakeLook {
    /** The pauses between two questions while the server does not answer: Android names a network before anything can be reached through it. */
    val PAUSES = longArrayOf(700, 1_000, 1_500, 2_000, 3_000, 5_000)

    /** How long after a question without an answer it is asked again, each counted from the one before. After the last the regular question goes on. */
    val AGAIN = longArrayOf(2_000, 5_000, 10_000, 20_000)

    /**
     * Asks again until everything is [well]: the server answered, and the look that followed had all its answers too. A look that is [looking] is
     * left to end. It ends with the last of [AGAIN], or when the screen is not [awake] any more.
     */
    suspend fun askOn(well: () -> Boolean, awake: () -> Boolean, looking: () -> Boolean, ask: () -> Boolean, look: () -> Unit, wait: suspend (Long) -> Unit) {
        for (pause in AGAIN) { wait(pause); if (!awake() || well()) return; if (!looking() && ask()) look() }
    }

    /** Asks the server itself: that it was away a moment ago says nothing once a network is back, or the handheld awake. */
    fun afresh(moved: () -> Boolean): Boolean { io.github.anakin06labs.pixelrelay.core.Reach.forget(); return moved() }

    /** Asks whether the server's saves changed, and again while it does not answer, so that a save that waited for it goes at once (PR-SYNC-4). */
    suspend fun untilAnswered(moved: () -> Boolean, away: () -> Boolean, wait: suspend (Long) -> Unit): Boolean {
        for (pause in PAUSES) { if (moved()) return true; if (!away()) return false; wait(pause) }
        return moved()
    }

    fun needed(unsettled: Boolean, owed: Boolean, serverMoved: () -> Boolean): Boolean = unsettled || owed || serverMoved()
}
