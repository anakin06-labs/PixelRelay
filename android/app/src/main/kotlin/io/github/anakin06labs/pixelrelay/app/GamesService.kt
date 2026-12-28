package io.github.anakin06labs.pixelrelay.app

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder

/**
 * Keeps the app running while games are on their way and nothing else would (PR-SETUP-3.18, PR-SETUP-3.22): during setup,
 * when the sync service does not run yet, and while PixelRelay Helper moves games. It syncs nothing, and ends by itself.
 */
class GamesService : Service() {
    @Volatile private var running = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION, Notes.games(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        if (running) return START_NOT_STICKY
        running = true
        val engine = Engine.get(this)
        kotlin.concurrent.thread(name = "pixelrelay-games") {
            var turn = 0
            while (running && needed(engine)) {
                Thread.sleep(3_000)
                // A game that was cut off goes on here, as it does with the sync service once setup is over (PR-GAME-4).
                if (++turn % 10 == 0 && !engine.store.setupDone) runCatching { engine.library.kickDownloads() }
            }
            running = false
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() { running = false; super.onDestroy() }

    companion object {
        private const val NOTIFICATION = 7

        internal fun needed(engine: Engine): Boolean =
            LibraryStep.mover?.state?.value?.moving == true || (!engine.store.setupDone && engine.library.comingDown().isNotEmpty())

        fun start(context: Context) { runCatching { context.startForegroundService(Intent(context, GamesService::class.java)) } }

        /** Setup is opened: games that were on their way when the app was closed go on. Not for the main thread. */
        fun goOn(context: Context, engine: Engine) {
            if (engine.store.setupDone || engine.library.comingDown().isEmpty()) return
            if (engine.library.flow.value.games.none { it.onServer }) engine.library.refreshNow()
            engine.library.kickDownloads()
            start(context)
        }
    }
}
