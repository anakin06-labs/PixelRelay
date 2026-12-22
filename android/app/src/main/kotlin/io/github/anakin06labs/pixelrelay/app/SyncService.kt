package io.github.anakin06labs.pixelrelay.app

import android.app.Notification
import android.app.NotificationChannel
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
import io.github.anakin06labs.pixelrelay.core.GameState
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
 * - when a network appears;
 * - when another device says it sent a save, or the server's list is seen to have changed;
 * - on a slow timer, as a fallback.
 */
class SyncService : Service() {
    private val scope = CoroutineScope(Dispatchers.Default + Job())
    private val worker = HandlerThread("pixelrelay-sync").apply { start() }
    private val handler by lazy { Handler(worker.looper) }
    // Which app is in front is watched on a thread of its own: a look that is under way must not hold up the answer
    // an emulator is owed the moment it opens (R45).
    private val watcher = HandlerThread("pixelrelay-watch").apply { start() }
    private val watching by lazy { Handler(watcher.looper) }
    private val engine by lazy { Engine.get(this) }
    private var observer: FileObserver? = null
    private var observedRoot: String? = null
    private var nudges: Nudge.Listener? = null

    private val syncNow = Runnable { dueAt = 0L; engine.sync(); watchFolder() }

    private val wake = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            request(0)
            // Behind a lock screen nothing would be seen: Android says so again when it is opened.
            if (!getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked)
                scope.launch { runCatching { Feedback.remind(this@SyncService, overGame = Foreground.onScreen(this@SyncService, Engine.EMULATOR_PACKAGES)) } }
        }
    }

    @Volatile private var atStart: Network? = null
    private val network = object : ConnectivityManager.NetworkCallback() {
        // Android names the network that is already there as soon as it is asked: that is not one coming back, and the
        // look at the start is enough (R103).
        override fun onAvailable(network: Network) { if (network == atStart) atStart = null else request(2_000) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        try {
            startForeground(NOTIFICATION, notification(this, engine.snapshot.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } catch (error: Exception) {
            // Android refuses this when the app is restarted in the background. The periodic worker and
            // the next time the app is opened start the service again.
            worker.quitSafely()
            stopSelf()
            return
        }
        started = true
        ProtectedAccess.tidy(this)
        scope.launch(Dispatchers.IO) { runCatching { StayRunning.ensure(this@SyncService) }.onFailure { Diag.error("stay running", it) } }
        registerReceiver(wake, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT) })
        getSystemService(ConnectivityManager::class.java).run { atStart = activeNetwork; registerDefaultNetworkCallback(network) }
        // A look as the service starts, whatever the network: with none, Android never says one is there, and a save
        // changed away from the server would wait for the slow timer before it is even recorded (R04, R44).
        request(0)
        scope.launch {
            engine.snapshot.collectLatest { snapshot ->
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(this@SyncService, snapshot))
                // A save was still being written: look again once it has been left alone, without waiting for the next regular look.
                if (snapshot.settling && !snapshot.running) request(QUIET_MILLIS)
                Feedback.waiting(this@SyncService, snapshot.needUser.map { shortTitle(it.title) })
            }
        }
        // Games being sent or fetched take minutes, and the user will have gone elsewhere: how far along is in the
        // notification, as it is for any download. Once a second is as often as Android will take it.
        scope.launch {
            var shown = false
            engine.library.flow.collect { library ->
                val now = library.active.isNotEmpty()
                if (now || shown) {
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(this@SyncService, engine.snapshot.value))
                    kotlinx.coroutines.delay(1_000)
                }
                shown = now
            }
        }
        handler.postDelayed(object : Runnable {
            override fun run() { request(0); handler.postDelayed(this, FALLBACK_MILLIS) }
        }, FALLBACK_MILLIS)
        // Something that could not be said while a game was on the screen is said once it has left.
        handler.postDelayed(object : Runnable {
            override fun run() {
                runCatching { Feedback.sayOwed(this@SyncService, overGame = Foreground.onScreen(this@SyncService, Engine.EMULATOR_PACKAGES)) }
                handler.postDelayed(this, 30_000)
            }
        }, 30_000)
        // Another device says so when it has sent a save, but not across networks, and the message can be lost. So
        // the server's list is looked at too, while someone may be about to play: with the screen on, and not in a
        // game, where a newer save would have to wait in any case.
        scope.launch(Dispatchers.IO) {
            val power = getSystemService(android.os.PowerManager::class.java)
            while (true) {
                kotlinx.coroutines.delay(LIST_MILLIS)
                if (power.isInteractive && !Foreground.onScreen(this@SyncService, Engine.EMULATOR_PACKAGES) && engine.serverMoved()) request(0)
            }
        }
        nudges = Nudge.listen(this, { engine.store.serverUrl }) { request(1_500) }
        // With usage access the app can see an emulator leave the screen: the save is then read and sent at once,
        // for every emulator, instead of a minute after the file was last written. Without it, the minute stands.
        watching.postDelayed(object : Runnable {
            private var looked = System.currentTimeMillis()
            private var inGame = false
            private var wasFree = false
            private var opened: String? = null
            private var openedAt = 0L
            override fun run() {
                val now = System.currentTimeMillis()
                val front = runCatching { Foreground.frontSince(this@SyncService, looked - 1_000) }.getOrNull()
                looked = now
                if (front != null) {
                    val game = front in Engine.EMULATOR_PACKAGES
                    if (inGame && !game) {
                        engine.closedAt = now; request(CLOSED_MILLIS)
                        // After the look that follows, so a save that has just gone is said first.
                        handler.postDelayed({ Feedback.remind(this@SyncService, overGame = inGame) }, CLOSED_MILLIS + 6_000)
                    }
                    inGame = game
                    // An emulator has come to the front: the server is asked and Disko answers, once for each opening (R45).
                    if (game && front != opened) {
                        // Another emulator straight after one: the one left was used, all the same.
                        opened?.let { left -> val since = openedAt; scope.launch(Dispatchers.IO) { usedApp(left, since) } }
                        opened = front; openedAt = now
                        scope.launch(Dispatchers.IO) { runCatching { Emulators.installed(this@SyncService).firstOrNull { it.packageName == front }?.let { OpenDisko.opened(this@SyncService, engine, it) } }.onFailure { Diag.error("answer at open", it) } }
                    } else if (!game) {
                        if (opened != null) {
                            OpenDisko.left(this@SyncService)
                            // What it wrote while it was open is looked for, where its saves are not known yet (R16, R19).
                            val left = opened!!; val since = openedAt
                            scope.launch(Dispatchers.IO) { usedApp(left, since) }
                        }
                        opened = null
                    }
                }
                // A newer save is waiting for its emulator to be closed: it is put in place the moment that
                // emulator is no longer running, not at the next regular look.
                val held = runCatching { engine.heldBy() }.getOrDefault(emptyList())
                val free = held.isNotEmpty() && runCatching { held.any { !engine.stillHeld(it) } }.getOrDefault(false)
                if (free != wasFree) Diag.detail("waiting saves: " + if (free) "their emulator was left" else "their emulator is on screen")
                if (free && !wasFree) request(500)
                wasFree = free
                watching.postDelayed(this, 1_000)
            }
        }, 1_000)
        watchFolder()

    }

    /** An emulator app was on the screen from [since] and has been left: the engine is told, before the look that follows. */
    private fun usedApp(packageName: String, since: Long) {
        runCatching { Emulators.installed(this).firstOrNull { it.packageName == packageName }?.let { engine.used(it.emulator.id, since - 5_000) } }
            .onFailure { Diag.error("an emulator used", it) }
        request(0)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SYNC -> { engine.pressed = true; request(0) }
            ACTION_PAUSE -> { engine.store.pausedAll = true; engine.activity.add("Sync paused on this device."); request(0) }
            ACTION_RESUME -> { engine.store.pausedAll = false; engine.activity.add("Sync resumed on this device."); request(0) }
        }
        return START_STICKY
    }

    private var started = false

    override fun onDestroy() {
        scope.cancel()
        if (!started) return super.onDestroy()
        runCatching { unregisterReceiver(wake) }
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(network) }
        observer?.stopWatching()
        nudges?.stop()
        worker.quitSafely()
        super.onDestroy()
    }

    /** Asks for a pass after [delayMillis]. Requests that pile up collapse into one. */
    private fun request(delayMillis: Long) {
        // The soonest one asked for stands: a slower request never pushes back a quicker one already waiting.
        val due = android.os.SystemClock.uptimeMillis() + delayMillis
        if (dueAt != 0L && dueAt <= due && handler.hasCallbacks(syncNow)) { Diag.detail("look asked for in ${delayMillis}ms: a sooner one is already waiting"); return }
        Diag.detail("look asked for in ${delayMillis}ms")
        dueAt = due
        handler.removeCallbacks(syncNow)
        handler.postDelayed(syncNow, delayMillis)
    }
    @Volatile private var dueAt = 0L

    /** Watches the saves folder and every folder in it, so a pass follows soon after a game saves. */
    private fun watchFolder() {
        // RetroArch's saves folder, and the saves folder of every other emulator whose saves are in reach
        // as plain files. A folder Android hides cannot be watched; those are caught by the regular look.
        // Any emulator's saves folder that is an ordinary one, wherever it was found or moved to.
        val others = (SaveSources.all.mapNotNull { source -> engine.treeOf(source)?.path } + engine.cardEmulators().mapNotNull { engine.given(it.emulator.id) } + listOfNotNull(engine.store.text("src:states")?.takeIf { engine.chosen(Engine.RETROARCH) && engine.statesOn }))
            .distinct().filter { !engine.locked(it) }.map { java.io.File(it) }
            .filter { it.isDirectory }.flatMap { it.walkTopDown().maxDepth(9).filter { folder -> folder.isDirectory }.take(600).toList() }
        val folders = engine.given(Engine.RETROARCH)?.takeIf { engine.chosen(Engine.RETROARCH) && !engine.locked(it) }?.let(::File)?.takeIf { it.isDirectory }?.let { root -> root.walkTopDown().maxDepth(3).filter { it.isDirectory }.toList() }.orEmpty() + others
        // Nothing to watch (the SD card is out): the old watch is dead, and is set up afresh when the folder is back.
        if (folders.isEmpty()) { observer?.stopWatching(); observer = null; observedRoot = null; return }
        val signature = folders.joinToString("|") { it.path }
        if (signature == observedRoot) return
        observer?.stopWatching()
        observedRoot = signature
        observer = object : FileObserver(folders, CLOSE_WRITE or MOVED_TO or CREATE or DELETE) {
            // The save must be left alone for a minute before it is read, so the pass comes just after that.
            override fun onEvent(event: Int, path: String?) = request(QUIET_MILLIS)
        }.also { it.startWatching() }
    }

    companion object {
        private const val CHANNEL = "sync"
        private const val ATTENTION_CHANNEL = "attention"
        private const val NOTIFICATION = 1
        private const val QUIET_MILLIS = 65_000L
        /** How soon after an emulator leaves the screen its saves are looked at. */
        private const val CLOSED_MILLIS = 6_000L
        private const val FALLBACK_MILLIS = 5 * 60_000L
        private const val LIST_MILLIS = 30_000L
        const val ACTION_SYNC = "io.github.anakin06labs.pixelrelay.SYNC"
        const val ACTION_PAUSE = "io.github.anakin06labs.pixelrelay.PAUSE"
        const val ACTION_RESUME = "io.github.anakin06labs.pixelrelay.RESUME"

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

        private const val NEWS_CHANNEL = "news"
        private const val NEWS = 4

        /** An emulator started syncing (R104): a notification that stays, besides Disko for a moment. Opens the app. */
        fun startedSyncing(context: Context, names: List<String>) {
            if (names.isEmpty()) return
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(NEWS_CHANNEL, "Emulators that start syncing", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
            val open = PendingIntent.getActivity(context, 4, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val text = if (names.size == 1) "${names.single()}: its saves sync from now on" else names.joinToString(", ") + ": their saves sync from now on"
            runCatching {
                manager.notify(NEWS, Notification.Builder(context, NEWS_CHANNEL).setSmallIcon(R.drawable.ic_stat_pixelrelay)
                    .setContentTitle("PixelRelay").setContentText(text).setContentIntent(open).setAutoCancel(true).build())
            }
        }

        /** The one ongoing notification: silent, says how things stand, and offers Sync and Pause. */
        fun notification(context: Context, snapshot: Snapshot): Notification {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Sync status", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
            manager.createNotificationChannel(NotificationChannel(ATTENTION_CHANNEL, "Saves that need a decision", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(true) })
            val store = Engine.get(context).store
            val waiting = snapshot.needUser.size
            val library = Engine.get(context).library.flow.value
            val moving = library.current
            val text = when {
                moving != null -> "Transferring games: ${library.place} of ${library.transfers.size}"
                snapshot.awaitingFirstSync -> "First sync is ready"
                store.pausedAll -> "Paused"
                snapshot.syncing -> "Syncing…"
                waiting > 0 -> if (waiting == 1) "1 save needs your decision" else "$waiting saves need your decision"
                snapshot.problem != null -> snapshot.problem
                // The last save that moved, by name: the proof, on a device picked up later, that its save followed.
                else -> store.lastMoved?.line() ?: "Your saves are in sync"
            }
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            return Notification.Builder(context, if (waiting > 0 && !store.pausedAll) ATTENTION_CHANNEL else CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_pixelrelay)
                .setContentTitle(if (moving != null) text else "PixelRelay")
                .setContentText(text.takeIf { moving == null })
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                // When that was is shown by Android itself, so it is never a stale "2 minutes ago".
                .setShowWhen(text == store.lastMoved?.line())
                .setWhen(store.lastMoved?.atMillis?.takeIf { text == store.lastMoved?.line() } ?: System.currentTimeMillis())
                .setNumber(waiting)
                .apply { if (moving != null) setProgress(100, moving.percent, moving.checking) }
                .addAction(Notification.Action.Builder(null, "Sync", service(context, ACTION_SYNC, 1)).build())
                .addAction(
                    if (store.pausedAll) Notification.Action.Builder(null, "Resume", service(context, ACTION_RESUME, 2)).build()
                    else Notification.Action.Builder(null, "Pause", service(context, ACTION_PAUSE, 3)).build(),
                )
                .build()
        }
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
