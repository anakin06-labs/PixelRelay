package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import android.os.Handler
import android.os.PowerManager
import android.os.SystemClock

/**
 * The device being put to sleep with a save not yet sent (PR-SYNC-3). Android stops the processor moments after the screen
 * goes off, and every wait stops with it: a save made just before would go only on waking, and until then another device
 * would not have it. So the device is kept awake for the seconds it takes to look and to send, and then let go. When
 * nothing can be waiting it is not kept awake at all.
 */
class Asleep(context: Context, private val engine: Engine, private val handler: Handler, private val pending: () -> Boolean, private val ask: (Long) -> Unit) {
    private val app = context.applicationContext
    private val lock = app.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PixelRelay:save").apply { setReferenceCounted(false) }
    private var until = 0L
    /** The last thing that needs a look: the screen going off, or a file written. A look that began after it has seen it. */
    @Volatile private var needed = 0L
    @Volatile private var seen = 0L
    private val watch = Runnable { watch() }
    private val letGo = Runnable { release() }

    /** The screen went off. Called while Android still keeps the device awake to say so. */
    fun off() {
        engine.asleep = true; needed = SystemClock.elapsedRealtime()
        // Held first, and let go again when there turns out to be nothing to wait for.
        hold()
        handler.post { val worth = worthALook(); Diag.detail("screen off: " + if (worth) "kept awake for a look" else "nothing to wait for"); if (worth) ask(Engine.SOON_MILLIS) else release() }
    }

    fun on() { engine.asleep = false; release() }

    /** A file in a saves folder was written. Some emulators write as the screen goes off. */
    fun wrote() { needed = SystemClock.elapsedRealtime(); if (engine.asleep) hold() }

    /** Makes a look, and keeps when it began. */
    fun look(look: () -> Unit) { val began = SystemClock.elapsedRealtime(); look(); seen = began }

    /** An emulator is open, or something is already waiting to be looked at or on its way. */
    private fun worthALook() = pending() || engine.busy || engine.unsettled() || Foreground.onScreen(app, Engine.EMULATOR_PACKAGES)

    @Synchronized
    private fun hold() {
        until = SystemClock.elapsedRealtime() + MOST_MILLIS
        // Android lets go by itself at the end, whatever happens here.
        lock.acquire(MOST_MILLIS)
        handler.removeCallbacks(watch); handler.removeCallbacks(letGo); handler.postDelayed(watch, STEP_MILLIS)
    }

    /**
     * Kept until a look that began after the last write is over and nothing is still being written. Other looks asked
     * for meanwhile are not waited for: another device answering, or this one hearing itself, would keep it awake.
     */
    private fun watch() {
        when {
            !engine.asleep || SystemClock.elapsedRealtime() >= until -> release()
            seen < needed -> { if (!pending() && !engine.busy) ask(Engine.SOON_MILLIS); handler.postDelayed(watch, STEP_MILLIS) }
            engine.statesGoing && engine.statesSeen < needed -> handler.postDelayed(watch, STEP_MILLIS)
            engine.unsettled() -> { Diag.detail("still being written: looked at again"); needed = SystemClock.elapsedRealtime(); ask(Engine.SOON_MILLIS); handler.postDelayed(watch, STEP_MILLIS) }
            // A moment more: the other devices on the network are told on a thread of its own.
            else -> handler.postDelayed(letGo, LAST_MILLIS)
        }
    }

    @Synchronized
    fun release() { handler.removeCallbacks(watch); handler.removeCallbacks(letGo); if (lock.isHeld) { lock.release(); Diag.detail("let go") } }

    companion object {
        const val STEP_MILLIS = 500L
        /** Long enough for a large save state over a slow network, and never longer. */
        const val MOST_MILLIS = 2 * 60_000L
        const val LAST_MILLIS = 2_000L
    }
}
