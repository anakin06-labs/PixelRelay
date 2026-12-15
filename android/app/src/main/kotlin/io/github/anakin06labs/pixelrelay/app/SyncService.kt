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
 * - on a slow timer, as a fallback.
 */
class SyncService : Service() {
    private val scope = CoroutineScope(Dispatchers.Default + Job())
    private val worker = HandlerThread("pixelrelay-sync").apply { start() }
    private val handler by lazy { Handler(worker.looper) }
    private val engine by lazy { Engine.get(this) }
    private var observer: FileObserver? = null
    private var observedRoot: String? = null
    private var nudges: Nudge.Listener? = null

    private val syncNow = Runnable { engine.sync(); watchFolder() }

    private val wake = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = request(0)
    }

    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = request(2_000)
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
        registerReceiver(wake, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT) })
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(network)
        scope.launch {
            engine.snapshot.collectLatest { snapshot ->
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(this@SyncService, snapshot))
                // For the user who is not in the app: the mascot peeks in from the edge while a save wants a decision.
                // A save was still being written: look again once it has been left alone, without waiting for the next regular look.
                if (snapshot.settling && !snapshot.running) request(QUIET_MILLIS)
                Feedback.peek(this@SyncService, snapshot.needUser.size, overGame = Foreground.isOpen(this@SyncService, Engine.RETROARCH_PACKAGES + Engine.CARD_PACKAGES + SaveSources.all.flatMap { it.packages }))
            }
        }
        // Games being sent or fetched take minutes, and the user will have gone elsewhere: the mascot comes to the edge with its bar.
        scope.launch {
            engine.library.flow.collectLatest { library ->
                val now = library.active.firstOrNull()
                val fraction = if (now != null && !now.checking) (library.transfers.count { it.done } + now.percent / 100f) / library.transfers.size.coerceAtLeast(1) else null
                Feedback.work(this@SyncService, now != null, fraction, overGame = Foreground.isOpen(this@SyncService, Engine.RETROARCH_PACKAGES + Engine.CARD_PACKAGES + SaveSources.all.flatMap { it.packages }))
            }
        }
        handler.postDelayed(object : Runnable {
            override fun run() { request(0); handler.postDelayed(this, FALLBACK_MILLIS) }
        }, FALLBACK_MILLIS)
        // While something waits for the user, look every half minute at whether a game has come on screen: the mascot steps aside for it.
        handler.postDelayed(object : Runnable {
            override fun run() {
                if (Feedback.waitingNow > 0) Feedback.peekAgain(this@SyncService, overGame = Foreground.isOpen(this@SyncService, Engine.RETROARCH_PACKAGES + Engine.CARD_PACKAGES + SaveSources.all.flatMap { it.packages }))
                handler.postDelayed(this, 30_000)
            }
        }, 30_000)
        nudges = Nudge.listen(this, { engine.store.serverUrl }) { request(1_500) }
        // With usage access the app can see an emulator leave the screen: the save is then read and sent at once,
        // for every emulator, instead of a minute after the file was last written. Without it, the minute stands.
        handler.postDelayed(object : Runnable {
            private var looked = System.currentTimeMillis()
            private var inGame = false
            private var wasFree = false
            override fun run() {
                val now = System.currentTimeMillis()
                val front = runCatching { Foreground.frontSince(this@SyncService, looked - 1_000) }.getOrNull()
                looked = now
                if (front != null) {
                    val game = front in Engine.EMULATOR_PACKAGES
                    if (inGame && !game) { engine.closedAt = now; request(CLOSED_MILLIS) }
                    inGame = game
                }
                // A newer save is waiting for its emulator to be closed: it is put in place the moment that
                // emulator is no longer running, not at the next regular look.
                val held = runCatching { engine.heldBy() }.getOrDefault(emptyList())
                val free = held.isNotEmpty() && held.any { !engine.stillHeld(it) }
                if (free && !wasFree) request(500)
                wasFree = free
                handler.postDelayed(this, 4_000)
            }
        }, 4_000)
        watchFolder()
        request(0)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SYNC -> request(0)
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
        handler.removeCallbacks(syncNow)
        handler.postDelayed(syncNow, delayMillis)
    }

    /** Watches the saves folder and every folder in it, so a pass follows soon after a game saves. */
    private fun watchFolder() {
        // RetroArch's saves folder, and the saves folder of every other emulator whose saves are in reach
        // as plain files. A folder Android hides cannot be watched; those are caught by the regular look.
        // Any emulator's saves folder that is an ordinary one, wherever it was found or moved to.
        val others = (SaveSources.all.mapNotNull { source -> engine.treeOf(source)?.path } + engine.cardEmulators().mapNotNull { engine.given(it.emulator.id) })
            .distinct().filter { !engine.locked(it) }.map { java.io.File(it) }
            .filter { it.isDirectory }.flatMap { it.walkTopDown().maxDepth(9).filter { folder -> folder.isDirectory }.take(600).toList() }
        val folders = engine.given(Engine.RETROARCH)?.takeIf { engine.chosen(Engine.RETROARCH) && !engine.locked(it) }?.let(::File)?.takeIf { it.isDirectory }?.let { root -> root.walkTopDown().maxDepth(3).filter { it.isDirectory }.toList() }.orEmpty() + others
        if (folders.isEmpty()) return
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

        /** The one ongoing notification: silent, says how things stand, and offers Sync and Pause. */
        fun notification(context: Context, snapshot: Snapshot): Notification {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Sync status", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
            manager.createNotificationChannel(NotificationChannel(ATTENTION_CHANNEL, "Saves that need you", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(true) })
            val store = Engine.get(context).store
            val waiting = snapshot.needUser.size
            val text = when {
                snapshot.awaitingFirstSync -> "Open PixelRelay to start the first sync"
                store.pausedAll -> "Paused on this device"
                snapshot.running -> "Syncing…"
                waiting > 0 -> if (waiting == 1) "1 save needs your decision" else "$waiting saves need your decision"
                snapshot.problem != null -> snapshot.problem
                else -> "${snapshot.count(GameState.IN_SYNC, GameState.SENT, GameState.RECEIVED)} saves in sync"
            }
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            return Notification.Builder(context, if (waiting > 0 && !store.pausedAll) ATTENTION_CHANNEL else CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_pixelrelay)
                .setContentTitle("PixelRelay")
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setNumber(waiting)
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
