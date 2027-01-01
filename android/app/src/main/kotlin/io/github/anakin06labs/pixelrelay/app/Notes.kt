package io.github.anakin06labs.pixelrelay.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus

/*
 * What the app shows outside itself and outside an emulator (PR-DISKO-2): notifications, and nothing else. Every one has
 * the same form: the app's small icon and name, a title line and a text line. All are silent. What each says, and when
 * there is one, is worked out here; Android only shows it.
 */
object Notes {
    /** One notification: its two lines, its one button where it has one, and the page a press on it opens. */
    data class Note(val title: String, val text: String, val button: String? = null, val route: String? = null)

    const val APP = "PixelRelay"
    const val UPLOADED = "Save uploaded"
    const val DOWNLOADED = "Newer save downloaded"
    const val NONE_YET = "No saves synced yet"
    const val PAUSED = "Paused"
    const val SYNCS_NOW = "Saves sync from now on"

    /**
     * The one line that is always there while the app runs: the last save that moved, by its game. Before any save has
     * moved it says so, and while everything is paused it says that, with "Resume" in the place of "Pause". A press on it
     * opens the page of the game it names; while it names none, the app as it was left.
     */
    fun last(paused: Boolean, moved: Moved?): Note = when {
        paused -> Note(APP, PAUSED, "Resume")
        moved == null -> Note(APP, NONE_YET, "Pause")
        // "Save uploaded" is said of a save the server has taken, and of no other (PR-SYNC-5).
        moved.arrived -> Note(moved.title, DOWNLOADED + if (moved.device.isNullOrEmpty()) "" else ", from " + moved.device, "Pause", moved.route)
        else -> Note(moved.title, UPLOADED, "Pause", moved.route)
    }

    /** A save that needs a decision: the game's name and what the matter is. A press opens the game's page; it has no button. */
    fun decision(status: GameStatus, emulator: String?, key: String?, doubt: io.github.anakin06labs.pixelrelay.core.Doubt? = null): Note = Note(
        shortTitle(status.title), if (status.state == GameState.HELD) BottomCards.heldReason(doubt) else DiskoBubbles.TWO,
        route = if (key != null) gamePage(key, emulator) else emulator?.let { "emu|$it" },
    )

    /** An emulator that the app now syncs: said once for each. A press opens the emulator's page. */
    fun syncsNow(id: String, name: String): Note = Note(name, SYNCS_NOW, route = "emu|$id")

    /** An emulator that needs the player, where Disko cannot show it: its name and what stands in the way. A press opens the emulator's page. */
    fun needs(emulator: DiskoBubbles.Emulator): Note? = when (emulator.matter) {
        null -> null
        DiskoBubbles.Matter.LOCKED -> BottomCards.LOCKED_BY_ANDROID
        DiskoBubbles.Matter.SEVERAL -> "Found in ${emulator.folders} folders"
        DiskoBubbles.Matter.UNREACHABLE -> "Cannot be reached"
        DiskoBubbles.Matter.NO_NEW_SAVES -> BottomCards.NOT_SYNCED
    }?.let { Note(emulator.name, it, route = "emu|" + emulator.id) }

    /**
     * The saves whose decision is a notification now: every one that waits, but those of the emulator Disko is shown over.
     * There he has it, red, and it is not said twice; it becomes a notification when that emulator is left unanswered.
     */
    fun <T> decisions(waiting: List<T>, diskoOver: String?, owner: (T) -> String?): List<T> =
        if (diskoOver == null) waiting else waiting.filter { one -> owner(one)?.let(Emulators::familyOf) != Emulators.familyOf(diskoOver) }

    // ---- shown by Android ----

    private const val STATUS_CHANNEL = "sync"
    private const val DECISION_CHANNEL = "attention"
    private const val NEWS_CHANNEL = "news"
    private const val DECISION = 5
    private const val NEWS = 4
    private const val NEEDS = 6

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    /** Every channel is quiet: the app makes no sound and does not vibrate. */
    private fun channels(context: Context) = manager(context).run {
        fun quiet(id: String, name: String, badge: Boolean) = createNotificationChannel(NotificationChannel(id, name, NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(badge); enableVibration(false); setSound(null, null) })
        quiet(STATUS_CHANNEL, "Sync status", false); quiet(DECISION_CHANNEL, "Saves that need a decision", true); quiet(NEWS_CHANNEL, "Emulators that start syncing", false)
    }

    /** A press opens the app at the page that settles it; with no page, at the app as it was left. */
    private fun opens(context: Context, route: String?, code: Int): PendingIntent = PendingIntent.getActivity(
        context, code, Intent(context, MainActivity::class.java).apply { if (route != null) addFlags(OpenDisko.PAGE_FLAGS).putExtra("open", route) },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun built(context: Context, channel: String, note: Note, code: Int): Notification.Builder = Notification.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_pixelrelay).setContentTitle(note.title).setContentText(note.text).setContentIntent(opens(context, note.route, code)).setOnlyAlertOnce(true)

    /** The one that is always there, as Android shows it: silent, ongoing, with its one button. */
    fun ongoing(context: Context, store: Store, action: (String) -> PendingIntent): Notification {
        channels(context)
        val moved = store.lastMoved
        val note = last(store.pausedAll, moved)
        val named = !store.pausedAll && moved != null
        return built(context, STATUS_CHANNEL, note, 0).setOngoing(true)
            // When that was is shown by Android itself, so it is never a stale "2 minutes ago".
            .setShowWhen(named).setWhen(moved?.atMillis?.takeIf { named } ?: System.currentTimeMillis())
            .addAction(Notification.Action.Builder(null, note.button, action(note.button!!)).build())
            .build()
    }

    /** While games are on their way (PR-SETUP-3.18, PR-SETUP-3.22), as Android asks of an app that goes on in the background. */
    fun games(context: Context): Notification {
        channels(context)
        return built(context, STATUS_CHANNEL, Note("PixelRelay", "Copying games"), 0).setOngoing(true).build()
    }

    /** The saves whose decision is shown now, by the name each notification goes under. */
    private val shown: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Shows a notification for each save that waits for a decision and that Disko does not show, and takes away those that are answered. */
    fun decisions(context: Context, engine: Engine, waiting: List<GameStatus>, diskoOver: String?) {
        fun ownerOf(status: GameStatus) = engine.library.saveOwner(Entry(status.platform.orEmpty(), status.title, null, status))
        val games = engine.library.flow.value.games
        val now = decisions(waiting, diskoOver, ::ownerOf).associateBy { "save:" + it.key + "@" + it.source.orEmpty() }
        runCatching {
            channels(context)
            // One left from before the app was started again is taken away as well.
            val there = shown + manager(context).activeNotifications.mapNotNull { it.tag }.filter { it.startsWith("save:") }
            for (tag in there - now.keys) { manager(context).cancel(tag, DECISION); shown -= tag }
            for ((tag, status) in now) {
                val key = status.game?.let { path -> games.firstOrNull { it.local?.path == path } }?.key ?: engine.romIdOf(status)?.let { rom -> games.firstOrNull { it.rom?.id == rom }?.key }
                manager(context).notify(tag, DECISION, built(context, DECISION_CHANNEL, decision(status, ownerOf(status), key, engine.doubtOf(status)), tag.hashCode()).build())
                shown += tag
            }
        }.onFailure { Diag.error("notifications of decisions", it) }
    }

    /** An emulator started syncing: one notification for each, that goes when it is pressed. */
    fun syncsNow(context: Context, ids: List<String>) = runCatching {
        channels(context)
        for (id in ids) manager(context).notify("syncs:$id", NEWS, built(context, NEWS_CHANNEL, syncsNow(id, Emulators.nameOf(id)), ("syncs:$id").hashCode()).setAutoCancel(true).build())
    }

    /** Where Disko cannot show that an emulator needs the player, a notification says it; it goes once nothing stands in the way. */
    fun needs(context: Context, emulator: DiskoBubbles.Emulator, diskoShows: Boolean) = runCatching {
        channels(context)
        val tag = "needs:" + emulator.id
        val note = needs(emulator)?.takeIf { !diskoShows }
        if (note == null) manager(context).cancel(tag, NEEDS) else manager(context).notify(tag, NEEDS, built(context, DECISION_CHANNEL, note, tag.hashCode()).setAutoCancel(true).build())
    }

    const val NO_FILES = "File access is off"

    /** Android gives the app no files: no save is read, wherever it lies. It goes once access is back. A press opens the app, at the step that gives it. */
    fun noFiles(): Note = Note(NO_FILES, "Open PixelRelay to allow it")

    fun files(context: Context, off: Boolean) = runCatching {
        channels(context)
        if (off) manager(context).notify("files", NEEDS, built(context, DECISION_CHANNEL, noFiles(), "files".hashCode()).build()) else manager(context).cancel("files", NEEDS)
    }

    /** For checks: as if nothing had been shown. */
    internal fun reset() = shown.clear()
}
