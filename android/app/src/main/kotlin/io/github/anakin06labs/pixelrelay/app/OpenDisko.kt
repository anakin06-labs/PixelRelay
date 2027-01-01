package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import io.github.anakin06labs.pixelrelay.app.DiskoBubbles.Look
import io.github.anakin06labs.pixelrelay.app.Engine.Light

/**
 * Disko over an open emulator: the save's status light (PR-DISKO-1). He is there while the emulator is, gray and
 * see-through, with one small badge at most: a turning mark once a save was found, an arrow while it moves, a tick once it
 * arrived, red when something needs the player, and a gray mark over a game that is missing on the server. He never opens by himself. Tapped, he opens one bubble, which is his speech: how the save of the game in
 * hand stands, or the last saves synced in the emulator, with what needs the player on top. A tap anywhere else closes it
 * and is not passed to the emulator. He is moved along either side by dragging; pushed to the edge, a see-through strip
 * stays. He is opened, answered and closed by touch only, never takes the controller, and is never over anything but an
 * emulator (PR-DISKO-2). What he shows is worked out in [DiskoBubbles]; here it is only drawn. He stands over a running game,
 * so nothing is drawn while nothing changes, and what moves while he works moves in steps, all of it in the same one ([Beat]).
 */
object OpenDisko {
    private val main = Handler(Looper.getMainLooper())

    /** His window, and in it the row of his bubble and himself. */
    private var window: FrameLayout? = null
    private var line: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var shownIn: Context? = null

    /** The emulator he stands over, and what he shows of it. */
    private var over: InstalledEmulator? = null
    private var engine: Engine? = null
    private var light: Light? = null
    @Volatile private var facts: DiskoBubbles.Facts? = null
    private var open = false
    /** The game whose card was tapped in the list: its choice stands open under it. */
    private var choiceOf: String? = null
    /** A finger is on him. */
    private var touched = false

    /** An arrow is shown long enough to be seen, however quick the transfer was. */
    private var arrowIs: Light? = null
    /** When a save last began to move. */
    private var arrowAt = 0L
    private var later: Runnable? = null
    /** The save arrived: the tick is shown for three seconds. */
    private var done = false
    private var doneOver: Runnable? = null
    /** The emulator, by its package, a look was asked for with "Sync" and is not over: he is at work, and another tap starts nothing more. */
    @Volatile private var asked: String? = null
    private val syncing: Boolean get() = asked != null && asked == over?.packageName

    /** The app is closing an emulator and opening it again: he stays through it. */
    @Volatile private var restarting = false
    private var rehearsing = false

    /** What he shows now, for checks: the kind, the title and the line, and whether the bubble is open. Null when he is not there. */
    @Volatile var said: String? = null
        private set
    /** The emulator he stands over. */
    val emulator: String? get() = over?.emulator?.id
    /** The emulator he is shown over at this moment; null when he is not on the screen, and once that emulator was left. */
    @Volatile var shownOver: String? = null
        private set
    internal val shows: Light? get() = arrowIs ?: light?.let { if (syncing && it.say != Light.Say.FOUND) Light(Light.Kind.WAITING, it.title, "Checking", Light.Say.CHECKING, game = it.game) else it }
    internal val isOpen: Boolean get() = open
    /** For checks: his look at rest, and the bubble a tap opens. */
    internal val look: Look? get() = factsNow()?.let { DiskoBubbles.look(it, goesUp(), done) }
    internal val bubble: DiskoBubbles.Bubble? get() = factsNow()?.let { DiskoBubbles.bubble(it, choiceOf) }

    private const val ARROW_MILLIS = 1_500L
    private const val CHECKING_MILLIS = 1_000L
    private const val NEED = 0xFFE24B4A.toInt()
    /** At rest he is there, and not in the way of the game: how much of him is seen, by the player's choice (PR-DISKO-1.8). */
    internal val CLEAR = listOf(0.8f, 0.5f, 0.25f)
    /** How large he is, by the player's choice. */
    private val SIZES = listOf(2.75f, 3.5f, 4.5f)
    /** The player's choices for him, as they are kept. */
    internal const val LEFT = "diskoLeft"
    internal const val STARTS_AT_EDGE = "diskoTucked"
    internal const val SIZE = "diskoSize"
    internal const val CLEARNESS = "diskoClear"
    internal fun choice(store: Store, which: String): Int = store.text(which)?.toIntOrNull()?.coerceIn(0, 2) ?: 1
    private const val FAINT = 0x46FFFFFF
    /** The gray of a game that is missing on the server, over any game and in both themes. */
    private val MISSING_MARK = 0xFFC8C8C8.toInt() to 0xFF505050.toInt()
    /** Every bubble has the one width, and every card in it the one cover size. */
    internal const val BUBBLE_WIDE = 320
    private const val COVER_WIDE = 34
    private const val COVER_HIGH = 46
    /** The sizes of text, the same few as on the app's pages: a name and his line, a line under a name, a button. */
    private const val NAME = 16f
    private const val LINE = 13.5f
    /** What is kept free above and below the words of a card in a list at the least. */
    private const val LISTED = 3
    private const val LABEL = 13.5f
    /** The foot of a status bubble is as high whatever stands in it: Sync, the moving bar or his line. */
    private const val FOOT = DiskoBubbles.FOOT - 1

    /** An emulator has come to the front at [at]. Asked off the main thread: it looks at the server. */
    fun opened(context: Context, engine: Engine, found: InstalledEmulator, at: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        main.post {
            if (restarting) return@post
            going?.let(main::removeCallbacks); going = null
            // Another emulator than the one he stood over: nothing of that one is kept.
            if (over != null && over?.packageName != found.packageName) { light = null; facts = null; choiceOf = null; open = false; arrowIs = null }
            over = found; this.engine = engine
        }
        // Mostly the answer is there before this. Behind a look that is under way it is not, and he is not missing meanwhile.
        // Nothing is asked of the server for it: what is known is shown.
        main.postDelayed({ if (!restarting && !rehearsing && over === found && light == null) kotlin.concurrent.thread(name = "pixelrelay-light") {
            val now = runCatching { engine.checking(found) }.getOrNull()
            val known = now?.let { factsOf(engine, found, it, ask = false) }
            main.post { if (!restarting && !rehearsing && over === found && light == null && known != null) put(app, now, known) }
        } }, CHECKING_MILLIS)
        val now = engine.atOpen(found, at)
        val known = now?.let { factsOf(engine, found, it) }
        // Turned off in Settings he is not shown: an emulator that needs the player is a notification instead (PR-DISKO-2).
        if (now == null) runCatching { Notes.needs(app, engine.diskoFacts(found, null, ask = false).emulator, diskoShows = false) }
        main.post { if (!restarting && over?.packageName == found.packageName) put(app, now, known) }
    }

    /**
     * The emulator was left. He stays for five seconds, in which most saves written at that moment are found, and as long as a save is
     * on its way and the tick is shown, and then he goes, whatever else is being looked at; his bubble closes at once. He never stays
     * over PixelRelay itself, nor while the screen is off ([stay] false). The device going to sleep ([asleep]) is no leaving: he is where
     * he was put when it wakes.
     */
    fun left(context: Context, stay: Boolean = true, asleep: Boolean = false) {
        main.post {
            if (restarting || rehearsing) return@post
            if (!stay || window == null) return@post leave(asleep)
            if (going != null) return@post
            if (open) show(false)
            // What still needs the player is a notification from now on (PR-DISKO-2).
            shownOver = null; tell()
            goAfter(DiskoBubbles.STAYS_MILLIS, android.os.SystemClock.uptimeMillis() + DiskoBubbles.STAYS_AT_MOST_MILLIS)
        }
    }

    /** He goes when his time is over and nothing is on its way any more: a save written as the emulator was left goes up in front of the player. */
    private fun goAfter(millis: Long, atMost: Long) {
        going = Runnable {
            if ((atWork() || done) && android.os.SystemClock.uptimeMillis() < atMost) goAfter(300, atMost) else { going = null; leave() }
        }.also { main.postDelayed(it, millis) }
    }

    /** Whether a save of the emulator he stands for is found or moving, or was written and not seen to yet. A look alone does not keep him. */
    private fun atWork(): Boolean = arrowIs != null || syncing || light?.say == Light.Say.FOUND || over?.let { engine?.writePending(it.emulator.id) } == true

    /** He goes in a moment: the emulator he stands for was left. */
    private var going: Runnable? = null

    private var foundAt = 0L
    /** The open emulator has just written a save: he shows it now, before any look (PR-DISKO-1.9). A game that writes without end does not have him ask without end. */
    fun found(context: Context, engine: Engine, emulatorId: String) {
        main.post {
            val now = android.os.SystemClock.uptimeMillis()
            if (emulator?.let(Emulators::familyOf) != Emulators.familyOf(emulatorId) || light?.say == Light.Say.FOUND || light?.silent == true || now - foundAt < 1_000) return@post
            foundAt = now
            refresh(context, engine, ask = false)
        }
    }

    /** A look has ended, or another game is being played: he shows how things stand now. */
    fun refresh(context: Context, engine: Engine, ask: Boolean = true) {
        val app = context.applicationContext
        val found = over ?: return
        if (restarting || rehearsing) return
        kotlin.concurrent.thread(name = "pixelrelay-light") {
            val now = runCatching { engine.light(found) }.onFailure { Diag.error("Disko's light", it) }.getOrNull()
            val known = now?.let { factsOf(engine, found, it, ask) }
            main.post { if (!restarting && !rehearsing && over === found) put(app, now, known) }
        }
    }

    /** A save has started to move. Shown when it is the open emulator's, and of the game being played, by its number on the server, or while that is not known. */
    fun moving(emulatorId: String, up: Boolean, title: String, romId: Long) {
        main.post {
            val now = light ?: return@post
            if (Emulators.familyOf(emulatorId) != emulator?.let(Emulators::familyOf)) return@post
            if (restarting || rehearsing || now.silent || (now.game != null && engine?.romsOf(now.game)?.contains(romId) != true)) return@post
            val was = arrowIs
            arrowIs = Light(if (up) Light.Kind.UP else Light.Kind.DOWN, if (now.game != null || facts?.menu == false) now.title else title, if (up) "Uploading" else "Downloading", Light.Say.MOVING, page = now.page, game = now.game)
            done = false
            if (arrowIs != was) draw()
            later?.let(main::removeCallbacks)
            arrowAt = System.currentTimeMillis()
            later = Runnable { settle() }.also { main.postDelayed(it, ARROW_MILLIS) }
        }
    }

    /** The arrow stays until the look that moved the save has ended and said what came of it: before that nothing is known to be synced. */
    private fun settle() {
        val e = engine; val app = shownIn
        if (e == null || app == null) { later = null; arrowIs = null; draw(); return }
        // The server has it already: the rest of the look is nothing the player waits for.
        val there = over?.let { runCatching { e.sentJustNow(it) }.getOrDefault(false) } == true
        // So is another look that began after the one that moved it.
        val ended = e.snapshot.value.lastRunMillis >= arrowAt
        if (e.snapshot.value.running && !there && !ended) { later = Runnable { settle() }.also { main.postDelayed(it, 500) }; return }
        later = null
        refresh(app, e)
    }

    /** What the last check left of the open emulator, with the pictures its cards show. Read off the main thread. */
    internal fun factsOf(engine: Engine, found: InstalledEmulator, light: Light, ask: Boolean = true): DiskoBubbles.Facts? = runCatching {
        val kept = facts?.takeIf { it.emulator.id == found.emulator.id }?.let { (listOfNotNull(it.game) + it.needs).filter { one -> one.status != null && one.tiles.isNotEmpty() }.associate { one -> tilesKey(one.status!!) to one.tiles } }.orEmpty()
        // The emulator's logo is on this device: it is there from the first moment, whatever the server takes.
        logo(found)
        engine.diskoFacts(found, light, kept, ask).also { pictures(engine, found, it, hereOnly = !ask) }
    }.onFailure { Diag.error("Disko's bubble", it) }.getOrNull()

    /** The covers of the games a bubble shows, and the emulator's logo, by the game's key or the emulator's id. The server's cover; none is made up. */
    private val covers = java.util.concurrent.ConcurrentHashMap<String, Bitmap>()
    /** How many pictures have come, and how many had when he was last drawn: one that comes later is drawn when it is there. */
    @Volatile private var pictured = 0
    private var drawnWith = 0
    private fun logo(found: InstalledEmulator) { found.icon?.let { icon -> runCatching { covers.getOrPut("emulator:" + found.emulator.id) { icon.asAndroidBitmap() } } } }
    /** For tests: whether a picture is there to be drawn. */
    internal fun has(key: String): Boolean = covers.containsKey(key)
    private fun pictures(engine: Engine, found: InstalledEmulator, facts: DiskoBubbles.Facts, hereOnly: Boolean = false) {
        if (covers.size > 40) { covers.clear(); logo(found) }
        val games = engine.library.flow.value.games
        for (key in (listOfNotNull(facts.game?.key) + facts.needs.take(DiskoBubbles.CARDS).map { it.key } + facts.synced.take(DiskoBubbles.CARDS).map { it.key }).distinct()) {
            if (covers.containsKey(key)) continue
            val game = games.firstOrNull { it.key == key } ?: continue
            runCatching { engine.library.cover(Entry(game.system, game.title, game, null), hereOnly)?.asAndroidBitmap() }.getOrNull()?.let { covers[key] = it; pictured++ }
        }
    }

    /**
     * Once the emulator is left he goes on speaking of what he spoke of: the emulator is not there any more, and neither its menu nor
     * another game comes up over the next app. Only what became of the save he had in hand is taken from an answer about anything else.
     */
    private fun held(now: Light, known: DiskoBubbles.Facts, answered: Boolean): Pair<Light, DiskoBubbles.Facts> {
        val was = light; val had = facts
        if (going == null || was == null || had == null || now.game == was.game && now.title == was.title) return now to known
        val atWork = arrowIs != null || was.say == Light.Say.FOUND || answered
        val stand = when {
            now.say == Light.Say.FOUND -> DiskoBubbles.Stand.FOUND
            !atWork -> return was to had
            now.kind == Light.Kind.SAFE && now.say == Light.Say.SYNCED -> DiskoBubbles.Stand.SYNCED
            else -> DiskoBubbles.Stand.CHECKING
        }
        val line = when (stand) { DiskoBubbles.Stand.FOUND -> Light.FOUND; DiskoBubbles.Stand.SYNCED -> "Synced"; else -> Engine.CHECKING }
        return was.copy(kind = if (stand == DiskoBubbles.Stand.SYNCED) Light.Kind.SAFE else Light.Kind.WAITING, line = line, say = when (stand) { DiskoBubbles.Stand.FOUND -> Light.Say.FOUND; DiskoBubbles.Stand.SYNCED -> Light.Say.SYNCED; else -> Light.Say.CHECKING }, press = null) to
            had.copy(game = had.game?.let { if (it.needs) it else it.copy(stand = stand) }, found = stand == DiskoBubbles.Stand.FOUND, moving = false)
    }

    /** [answered] is the end of the look that was asked for with "Sync". */
    private fun put(app: Context, told: Light?, facts: DiskoBubbles.Facts?, answered: Boolean = false) {
        if (told == null || facts == null) return leave()
        val (now, known) = held(told, facts, answered)
        val arrived = arrowIs != null && later == null
        if (arrived) arrowIs = null
        val wasFound = light?.let { it.say == Light.Say.FOUND && it.game == now.game } == true
        // The tick ends what he was seen to be at work on: a save that arrived, one that was found, a press on Sync. While an arrow is
        // shown, or the look that was asked for goes on, he is not done.
        val ticks = arrowIs == null && !syncing && now.kind == Light.Kind.SAFE && (arrived || now.say == Light.Say.SYNCED && (wasFound || answered))
        if (ticks) tick()
        if (now.kind != Light.Kind.SAFE) done = false
        val same = light == now && this.facts == known && drawnWith == pictured && !answered
        light = now; this.facts = known
        if (choiceOf != null && known.needs.none { it.key == choiceOf }) choiceOf = null
        if (!Feedback.canShowPill(app)) {
            // Where the app may not appear over others, what needs the player is a notification (PR-DISKO-2).
            said = null; shownOver = null
            runCatching { Notes.needs(app, known.emulator, diskoShows = false) }
            if (!same) tell(app)
            return
        }
        shownIn = app
        if (!same || arrived || ticks || window == null) draw()
    }

    /** The tick is shown once, for three seconds; then he is resting again. */
    private fun tick() {
        done = true
        doneOver?.let(main::removeCallbacks)
        doneOver = Runnable { doneOver = null; done = false; draw() }.also { main.postDelayed(it, DiskoBubbles.DONE_MILLIS) }
    }

    private fun leave(asleep: Boolean = false) {
        if (!asleep) pushed = null
        going?.let(main::removeCallbacks); going = null
        remove()
        over = null; light = null; facts = null; choiceOf = null
        tell()
    }

    private fun remove() {
        listOfNotNull(later, doneOver).forEach(main::removeCallbacks)
        later = null; doneOver = null; done = false; arrowIs = null; open = false; rehearsing = false; touched = false
        window?.let { old -> runCatching { shownIn!!.getSystemService(WindowManager::class.java).removeViewImmediate(old) } }
        window = null; line = null; params = null; said = null; shownOver = null
    }

    /** A decision he shows is no notification as well; one he does not show is (PR-DISKO-2). Said when he comes and when he goes. */
    private fun tell(context: Context? = shownIn) {
        val app = context ?: return; val e = engine ?: return
        if (rehearsing) return
        kotlin.concurrent.thread(name = "pixelrelay-notes") { runCatching { Notes.decisions(app, e, e.toDecide(), shownOver) } }
    }

    /** Which way a save moves at this moment, or null. */
    private fun goesUp(): Boolean? = if (restarting) false else arrowIs?.let { it.kind == Light.Kind.UP }

    /** What he shows now: with a save moving, or a look asked for with Sync, he is at work, and the bar stands in the place of Sync. */
    private fun factsNow(): DiskoBubbles.Facts? {
        val known = facts ?: return null
        // The player has pressed: what it was about is being carried out, and calls for them no more. The arrow stands until it is over.
        if (restarting) return known.copy(game = known.game?.copy(stand = DiskoBubbles.Stand.DOWN), needs = emptyList(), moving = true)
        val arrow = arrowIs ?: return if (!syncing) known
            else known.copy(game = known.game?.let { if (it.needs || it.stand == DiskoBubbles.Stand.FOUND) it else it.copy(stand = DiskoBubbles.Stand.CHECKING) }, found = true)
        val stand = if (arrow.kind == Light.Kind.UP) DiskoBubbles.Stand.UP else DiskoBubbles.Stand.DOWN
        return known.copy(game = known.game?.let { if (it.needs) it else it.copy(stand = stand) }, moving = true)
    }

    // ---- where he stands: kept from one time to the next ----

    private fun store() = shownIn?.let { Engine.get(it).store }
    private var onLeft: Boolean
        get() = store()?.flag(LEFT) == true
        set(value) { store()?.setFlag(LEFT, value) }
    /** Whether he was pushed to the edge, or pulled from it, over the emulator he stands on, by its package: that holds until it is left. */
    private var pushed: Pair<String?, Boolean>? = null
    /** At the edge: where the player put him, else as the player chose that he starts (PR-DISKO-1.8). */
    private var tucked: Boolean
        get() = pushed?.takeIf { it.first == over?.packageName }?.second ?: (store()?.flag(STARTS_AT_EDGE) == true)
        set(value) { pushed = over?.packageName to value }
    private var height: Int
        get() = store()?.text("diskoAt")?.toIntOrNull() ?: 0
        set(value) { store()?.setText("diskoAt", value.toString()) }

    // ---- how he looks ----

    private fun dp(value: Int) = (value * shownIn!!.resources.displayMetrics.density).toInt()

    /** Draws him as things stand. The window stays; what is in it is made anew. */
    private fun draw() {
        val app = shownIn ?: return
        val known = factsNow() ?: return
        val now = shows ?: return
        // Never under a finger: taking a view out while it is touched has Android cancel the touch in the middle of this. Drawn when it is let go.
        if (touched) return
        if (!Feedback.canShowPill(app)) return
        val look = DiskoBubbles.look(known, goesUp(), done)
        drawnWith = pictured
        val frame = window ?: Room(app)
        val row = line ?: LinearLayout(app).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val away = tucked && !open
        val figure = if (away) sliver(app, look) else figure(app, look)
        figure.setOnTouchListener(Drag(app))
        row.removeAllViews()
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val words = if (open) bubbleView(app, DiskoBubbles.bubble(known, choiceOf)) else null
        if (words != null && !onLeft) row.addView(words, LinearLayout.LayoutParams(dp(BUBBLE_WIDE), wrap).apply { marginEnd = dp(8) })
        row.addView(figure)
        if (words != null && onLeft) row.addView(words, LinearLayout.LayoutParams(dp(BUBBLE_WIDE), wrap).apply { marginStart = dp(8) })
        row.contentDescription = "PixelRelay: ${now.title}, ${now.line}"
        val side = if (onLeft) Gravity.LEFT else Gravity.RIGHT
        // Open, his window is the whole screen: a tap anywhere else closes the bubble, and is not passed to the emulator.
        val inside = FrameLayout.LayoutParams(wrap, wrap, side or Gravity.CENTER_VERTICAL).apply { if (open) { if (onLeft) leftMargin = dp(6) else rightMargin = dp(6) } }
        if (row.parent == null) frame.addView(row, inside) else row.layoutParams = inside
        if (!open) row.translationY = 0f
        if (open) frame.setOnClickListener { show(false) } else { frame.setOnClickListener(null); frame.isClickable = false }
        val fresh = window == null
        val at = params ?: WindowManager.LayoutParams(
            wrap, wrap, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT,
        )
        at.width = if (open) WindowManager.LayoutParams.MATCH_PARENT else wrap
        at.height = if (open) WindowManager.LayoutParams.MATCH_PARENT else wrap
        at.gravity = side or Gravity.CENTER_VERTICAL
        at.x = if (away || open) 0 else dp(6)
        at.y = if (open) 0 else if (away) DiskoEdge.place(height, app.resources.displayMetrics.heightPixels, dp(DiskoEdge.HIGH)) else height
        runCatching {
            val windows = app.getSystemService(WindowManager::class.java)
            if (fresh) windows.addView(frame, at) else windows.updateViewLayout(frame, at)
            window = frame; line = row; params = at
            val what = "${now.kind}|${now.title}|${now.line}" + (if (open) "|open" else "") + (if (away) "|edge" else "")
            if (what != said) Diag.now("Disko shows $what")
            said = what
            // He is shown: what he has is not a notification as well (PR-DISKO-2).
            if (going == null && !rehearsing && shownOver != emulator) { shownOver = emulator; tell(); runCatching { Notes.needs(app, known.emulator, diskoShows = true) } }
        }.onFailure { Diag.error("Disko over an emulator", it) }
    }

    /**
     * His window. His bubble opens where he stands, and is kept whole in it, wherever that is. The window lies between Android's bars while they are
     * on the screen, and takes all of it over a game: how high it is, it knows only itself, as it is laid out.
     */
    private class Room(app: Context) : FrameLayout(app) {
        override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
            super.onLayout(changed, left, top, right, bottom)
            val row = line?.takeIf { open && it.parent === this } ?: return
            val most = ((bottom - top - row.height) / 2 - dp(DiskoBubbles.CLEAR)).coerceAtLeast(0)
            row.translationY = OpenDisko.height.coerceIn(-most, most).toFloat()
        }
    }

    /** The height that is free also while Android's bars are on the screen: a bubble is made for that, so that it is the same with and without them. */
    private fun free(app: Context): Int {
        val whole = app.resources.displayMetrics.heightPixels
        barsForTest?.let { return whole - it }
        return runCatching {
            val screen = app.getSystemService(WindowManager::class.java).maximumWindowMetrics
            val bars = screen.windowInsets.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.systemBars())
            // An answer with no screen in it is none.
            (screen.bounds.height() - bars.top - bars.bottom).takeIf { it > 0 }?.coerceAtMost(whole)
        }.getOrNull() ?: whole
    }

    /**
     * Disko with the one badge of his [look] on his corner. Resting, he has none. He is gray and see-through whatever the badge says,
     * and the badge is not; his color is there while his bubble is open (PR-DISKO-1).
     */
    private fun figure(app: Context, look: Look): View = FrameLayout(app).apply {
        val room = dp(8)
        setPadding(if (onLeft) room else 0, room, if (onLeft) 0 else room, 0)
        val kept = Engine.get(app).store
        addView(Face(app, SIZES[choice(kept, SIZE)], gray = !open).apply { if (!open) { alpha = CLEAR[choice(kept, CLEARNESS)]; setLayerType(View.LAYER_TYPE_HARDWARE, null) } })
        val sign = badge(look) ?: return@apply
        addView(SignView(app, sign, dp(18), if (look == Look.MISSING) MISSING_MARK else null), FrameLayout.LayoutParams(dp(18), dp(18), Gravity.TOP or if (onLeft) Gravity.LEFT else Gravity.RIGHT))
    }

    private fun badge(look: Look): Sign? = when (look) {
        Look.RESTING -> null; Look.FOUND -> Sign.CHECKING; Look.UP -> Sign.UP; Look.DOWN -> Sign.DOWN; Look.DONE -> Sign.SYNCED; Look.MISSING -> Sign.AWAY; Look.NEEDS -> Sign.NEEDS
    }

    /**
     * What stays of him at the edge: a see-through strip with no outline, which does not draw the eye, in a strip large enough to
     * be touched at the first try and to be pulled (PR-DISKO-1). A light runs along it while he works, and it is green for as long as
     * the tick. It is broken into pieces over a game that is missing on the server, and solid red, and slightly wider, when something needs the player.
     */
    private fun sliver(app: Context, look: Look): View = FrameLayout(app).apply {
        addView(Strip(app, look, onLeft), FrameLayout.LayoutParams(dp(if (look == Look.NEEDS) 9 else 7), dp(44), Gravity.CENTER_VERTICAL or if (onLeft) Gravity.LEFT else Gravity.RIGHT))
        contentDescription = if (look == Look.FOUND) Light.FOUND else badge(look)?.spoken
        layoutParams = LinearLayout.LayoutParams(dp(DiskoEdge.WIDE), dp(DiskoEdge.HIGH))
    }

    // ---- his bubble ----

    private fun ink() = Px.Ink.toArgb()
    private fun dim() = Px.Dim.toArgb()
    private fun rim() = if (Px.dark) 0x33FFFFFF else 0x33000000
    private fun paper() = Px.Card.toArgb() or 0xFF000000.toInt()

    private fun text(app: Context, words: CharSequence, size: Float, color: Int, head: Boolean = false) = TextView(app).apply {
        text = words; typeface = if (head) android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 600, false) else android.graphics.Typeface.DEFAULT
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, size); setTextColor(color); includeFontPadding = false
    }

    /** Never more than so many lines: what is longer ends in dots. */
    private fun TextView.cut(lines: Int) = apply { maxLines = lines; ellipsize = android.text.TextUtils.TruncateAt.END }
    /** The name of a file, on one line: where it is too long its middle gives way, and its end, which says what kind of file it is, stays. */
    private fun TextView.kept() = apply { isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }

    private fun rule(app: Context, strong: Boolean = false) = View(app).apply { setBackgroundColor(if (strong) rim() else rim() and 0x00FFFFFF or 0x1F000000) }
    private fun LinearLayout.ruled(strong: Boolean = false) = addView(rule(context, strong), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, maxOf(1, dp(1) / 2)))

    /** A picture in its box: the game's cover or the emulator's logo, and a plain sign where there is none. */
    private fun picture(app: Context, key: String?, wide: Int, high: Int, none: PxIcon): View = FrameLayout(app).apply {
        background = GradientDrawable().apply { setColor(Px.PanelHi.toArgb()); cornerRadius = dp(5).toFloat() }
        clipToOutline = true
        val found = key?.let(covers::get)
        if (found != null) addView(ImageView(app).apply { setImageBitmap(found); scaleType = ImageView.ScaleType.CENTER_CROP }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        // Most games have no cover: the console's own face stands there, as on the app's pages.
        else if (none == PxIcon.Cart && key != null && '/' in key) addView(object : View(app) { override fun onDraw(canvas: android.graphics.Canvas) = drawConsoleFace(canvas, key.substringBefore('/'), width, height) }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        else addView(IconView(app, none, dim()), FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER))
        layoutParams = LinearLayout.LayoutParams(dp(wide), dp(high))
    }

    /** In the place of a cover, for a game that is missing on the server: a gray disc or cartridge in a dashed frame. */
    private fun noPicture(app: Context, art: List<String>): View = FrameLayout(app).apply {
        background = GradientDrawable().apply { setColor(0); cornerRadius = dp(5).toFloat(); setStroke(maxOf(1, dp(3) / 2), 0xFFA5A5A5.toInt(), dp(3).toFloat(), dp(2).toFloat()) }
        addView(ArtView(app, art), FrameLayout.LayoutParams(dp(24), dp(24) * art.size / 10, Gravity.CENTER))
        layoutParams = LinearLayout.LayoutParams(dp(COVER_WIDE), dp(COVER_HIGH))
    }

    /** One card: the picture, the name and its lines, and the mark, each in the same place on every card. */
    private fun cardView(app: Context, card: DiskoBubbles.Card, emulator: String?, names: Int = 2, /** One of a list, which is given its height with the others. */ listed: Boolean = false): View = LinearLayout(app).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        (if (listed) dp(LISTED) else dp(7)).let { setPadding(dp(8), it, dp(8), it) }
        val missing = card.picture == DiskoBubbles.Picture.DISC || card.picture == DiskoBubbles.Picture.CARTRIDGE
        addView(when (card.picture) {
            DiskoBubbles.Picture.DISC -> noPicture(app, DISC); DiskoBubbles.Picture.CARTRIDGE -> noPicture(app, CARTRIDGE)
            DiskoBubbles.Picture.EMULATOR -> picture(app, emulator?.let { "emulator:$it" }, COVER_WIDE, COVER_HIGH, PxIcon.Pad)
            DiskoBubbles.Picture.GAME -> picture(app, card.game, COVER_WIDE, COVER_HIGH, PxIcon.Cart)
        })
        addView(LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            // What tells two versions of a game apart is never what is cut away: where the name is too long for its lines, that has one of them.
            val end = SameName.endOf(card.name); val whole = text(app, card.name, NAME, ink(), head = true)
            if (end.isEmpty() || whole.paint.measureText(card.name) < dp(BUBBLE_WIDE - COVER_WIDE - 76) * names * 0.85f) addView(whole.cut(names))
            else { addView(text(app, card.name.removeSuffix(end), NAME, ink(), head = true).cut(1)); addView(text(app, end.trim(), NAME, ink(), head = true).cut(1)) }
            for (one in card.lines) addView(text(app, android.text.SpannableStringBuilder(one.bold + one.text).apply {
                if (one.bold.isNotEmpty()) setSpan(android.text.style.ForegroundColorSpan(ink()), 0, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }, LINE, dim()).let { if (one.file) it.kept() else it.cut(1) })
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10); marginEnd = dp(10) })
        addView(SignView(app, card.sign, dp(20), if (missing) MISSING_MARK else null), LinearLayout.LayoutParams(dp(20), dp(20)))
        contentDescription = card.name + ", " + card.lines.joinToString(", ") { it.bold + it.text }
        if (card.needs) background = GradientDrawable().apply { setColor(if (Px.dark) 0xFF4A211B.toInt() else 0xFFFCEBEB.toInt()); cornerRadius = dp(10).toFloat(); setStroke(dp(2), Px.Accent.toArgb()) }
        // Only a card that needs the player can be pressed: it opens that game's choice in the same bubble.
        card.opens?.let { key -> setOnClickListener { choiceOf = key; draw() } }
    }

    /** A save as a tile: "Save" and its time, then the device it came from and its size, then the name of its file. A tap on a tile picks it; one with "Restart" is not pressed, only its button. */
    private fun tileView(app: Context, tile: DiskoBubbles.Tile, first: Boolean, status: io.github.anakin06labs.pixelrelay.core.GameStatus?): View = LinearLayout(app).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8), dp(6), dp(8), dp(6))
        background = GradientDrawable().apply { setColor(0); cornerRadius = dp(8).toFloat(); if (first) setStroke(dp(2), Px.Accent.toArgb()) else setStroke(dp(1), rim()) }
        addView(FrameLayout(app).apply {
            background = GradientDrawable().apply { setColor(Px.PanelHi.toArgb()); cornerRadius = dp(6).toFloat() }
            addView(IconView(app, PxIcon.Save, dim()), FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER))
        }, LinearLayout.LayoutParams(dp(28), dp(28)))
        addView(LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            if (tile.time.isNotEmpty()) addView(text(app, SaveWords.first(false, tile.time).let { it.bold + it.text }, LINE, ink(), head = true).cut(1))
            if (tile.second.isNotEmpty()) addView(text(app, tile.second, LINE, dim()).cut(1))
            if (tile.file.isNotEmpty()) addView(text(app, tile.file, LINE, dim()).kept())
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8); marginEnd = dp(8) })
        tile.button?.let { word -> addView(button(app, word, filled = true) { restart(app) }) }
        contentDescription = listOf(tile.time, tile.second, tile.file).filter { it.isNotEmpty() }.joinToString(", ")
        val choice = tile.choice
        if (choice != null && status != null) setOnClickListener { pick(app, status, choice) }
    }

    /** A button of the bubble: one or two words, and no letter of the controller on it. */
    private fun button(app: Context, word: String, filled: Boolean, icon: PxIcon? = null, press: () -> Unit): View = LinearLayout(app).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
        setPadding(dp(12), dp(6), dp(12), dp(6))
        background = GradientDrawable().apply { cornerRadius = dp(9).toFloat(); if (filled) setColor(ink()) else { setColor(0); setStroke(dp(1), rim()) } }
        val color = if (filled) Px.Edge.toArgb() else ink()
        if (icon != null) addView(IconView(app, icon, color), LinearLayout.LayoutParams(dp(13), dp(13)).apply { marginEnd = dp(5) })
        addView(text(app, word, LABEL, color, head = true))
        contentDescription = word
        setOnClickListener { press() }
    }

    /** His bubble: the whole of it is his speech. He stands beside it and is never drawn inside it. */
    private fun bubbleView(app: Context, bubble: DiskoBubbles.Bubble): View = LinearLayout(app).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(paper()); setStroke(maxOf(1, dp(1) / 2), rim()) }
        // A tap on the bubble itself is not a tap anywhere else.
        isClickable = true
        val match = LinearLayout.LayoutParams.MATCH_PARENT; val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val id = emulator
        bubble.header?.let { name ->
            addView(LinearLayout(app).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(8), dp(8), dp(8))
                // In the choice the header's icon is Back, which returns to the list.
                if (bubble.back) addView(FrameLayout(app).apply {
                    background = GradientDrawable().apply { setColor(Px.PanelHi.toArgb()); cornerRadius = dp(6).toFloat() }
                    addView(IconView(app, PxIcon.Left, ink()), FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER))
                    contentDescription = "Back"
                    setOnClickListener { choiceOf = null; draw() }
                }, LinearLayout.LayoutParams(dp(28), dp(28)))
                else addView(picture(app, id?.let { "emulator:$it" }, 28, 28, PxIcon.Pad))
                addView(text(app, name, NAME, ink(), head = true), LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = dp(10) })
            })
            ruled()
        }
        var plain = false
        // The cards of a list are all as high as each other, and as high as leaves the whole list on the screen.
        val fit = if (bubble.header != null && !bubble.back) DiskoBubbles.fit((free(app) / app.resources.displayMetrics.density).toInt(), bubble.cards.count { it.needs }) else null
        fun aside(card: DiskoBubbles.Card) = if (card.needs) dp(8) else 0
        fun high(view: View, card: DiskoBubbles.Card): Int = view.run { measure(View.MeasureSpec.makeMeasureSpec(dp(BUBBLE_WIDE) - 2 * aside(card), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); measuredHeight }
        // Only where a card's words need it are they higher than usual. Where the screen has no room for that, the card does without the file's name.
        val cards = bubble.cards.map { card ->
            val whole = cardView(app, card, id, fit?.names ?: 2, listed = fit != null)
            if (fit == null || high(whole, card) <= dp(fit.most)) whole else cardView(app, card.copy(lines = card.lines.filterNot { it.file }), id, fit.names, listed = true)
        }
        val height = fit?.let { maxOf(dp(it.card), minOf(bubble.cards.indices.maxOfOrNull { at -> high(cards[at], bubble.cards[at]) + dp(2 * (7 - LISTED)) } ?: 0, dp(it.most))) } ?: wrap
        bubble.cards.forEachIndexed { at, card ->
            if (bubble.rule && !card.needs && bubble.cards.getOrNull(at - 1)?.needs == true) ruled(strong = true) else if (plain && !card.needs) ruled()
            addView(cards[at], LinearLayout.LayoutParams(match, height).apply { if (card.needs) setMargins(aside(card), dp(8), aside(card), if (bubble.cards.getOrNull(at + 1)?.needs == true) 0 else dp(8)) })
            plain = !card.needs
        }
        // What is asked: his one line, and under it the saves, or beside it the one button.
        val missing = bubble.note != null && bubble.cards.isNotEmpty()
        if (missing) { ruled(); addView(foot(app, text(app, bubble.note!!, LINE, ink()), wrap)) }
        else if (bubble.say != null || bubble.note != null) {
            if (bubble.cards.isNotEmpty()) ruled()
            // What a press closes stands out in what he asks.
            val line = android.text.SpannableString(bubble.say ?: bubble.note!!).apply { indexOf(DiskoBubbles.THIS_CLOSES).let { if (it >= 0) setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), it, length, 0) } }
            val says = text(app, line, NAME, ink(), head = true)
            if (bubble.button != null || bubble.note != null) addView(LinearLayout(app).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(8), dp(8), dp(8))
                addView(says, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginEnd = dp(8) })
                bubble.button?.let { one -> addView(button(app, one.word, filled = true) { openApp(app, one.route) }) }
            }) else addView(LinearLayout(app).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(8), dp(8), dp(8), dp(8))
                addView(says)
                bubble.tiles.forEachIndexed { at, tile -> addView(tileView(app, tile, at == 0, bubble.status), LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) }) }
            })
        }
        // At the foot Sync, as wide as the bubble, and the moving bar in its place while he is at work. Neither where a choice is asked.
        if (bubble.bar) { ruled(); addView(foot(app, Bar(app), dp(6))) }
        else bubble.foot?.let { one -> ruled(); addView(foot(app, button(app, one.button, filled = false, icon = PxIcon.Sync) { syncNow(app, one.game) }, dp(36))) }
    }

    private fun foot(app: Context, what: View, high: Int): View = FrameLayout(app).apply {
        setPadding(dp(8), 0, dp(8), 0); minimumHeight = dp(FOOT)
        addView(what, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, high, Gravity.CENTER_VERTICAL))
    }

    /** Opens or closes his bubble. It stays open until it is tapped away, and closes with the list, not in a choice. */
    private fun show(words: Boolean) {
        open = words
        if (!words) choiceOf = null
        draw()
    }

    /** A touch that did not move him: at the edge he comes out, and stays out; otherwise his bubble opens, or closes at the second tap. */
    private fun tapped() { if (tucked) { tucked = false; draw() } else show(!open) }

    /** For checks: a tap on him, as a finger does it. */
    internal fun press() = tapped()
    /** For checks: a tap anywhere else on the screen while his bubble is open. */
    internal fun pressElsewhere() { window?.takeIf { open }?.performClick() }
    /** For checks: the row of his bubble and himself, to be touched. */
    internal val row: LinearLayout? get() = line
    /** For checks: his window, as large as it is. */
    internal val windowParams: WindowManager.LayoutParams? get() = params
    /** For checks: pushed to the edge, or pulled from it. */
    internal fun tuck(on: Boolean) { tucked = on; draw() }
    /** For checks: every piece of text his bubble shows, from the top. */
    internal fun lines(): List<TextView> {
        val found = mutableListOf<TextView>()
        fun walk(view: View) { if (view is TextView) found += view else if (view is android.view.ViewGroup) for (at in 0 until view.childCount) walk(view.getChildAt(at)) }
        line?.let { row -> (0 until row.childCount).map(row::getChildAt).filterIsInstance<LinearLayout>().firstOrNull()?.let(::walk) }
        return found
    }
    /** For checks: a tap on what is called [word] in his bubble: a button, a tile by its time, a card by its game. True when there was such a thing to tap. */
    internal fun tap(word: String): Boolean {
        fun find(view: View): View? = if (view.hasOnClickListeners() && view.contentDescription?.toString().orEmpty().let { it == word || it.startsWith("$word, ") }) view
            else (view as? android.view.ViewGroup)?.let { group -> (0 until group.childCount).firstNotNullOfOrNull { find(group.getChildAt(it)) } }
        return line?.let(::find)?.performClick() == true
    }

    /** The word on his button at the foot: a look at this game alone, or at everything of this emulator, now. */
    internal const val SYNC = DiskoBubbles.SYNC

    /**
     * The player says that a save was just made, without waiting for the app to notice by itself (PR-DISKO-1). In a game, that
     * game's save and save states alone are looked at; with no game, everything of this emulator. What is newer here goes up,
     * what is newer there comes down or is asked about as always; nothing is forced either way. The bubble stays, and says
     * that the save is being checked; a tap while it is starts nothing more.
     */
    private fun syncNow(app: Context, game: String?) {
        val found = over ?: return
        val e = engine ?: return
        if (syncing || restarting || rehearsing) return
        asked = found.packageName; done = false
        draw()
        kotlin.concurrent.thread(name = "pixelrelay-sync-now") {
            runCatching { e.syncPressed(found.emulator.id, game) }.onFailure { Diag.error("Disko's Sync", it) }
            // Its save states follow on their own thread: he shows how things stand once they are over.
            val until = System.currentTimeMillis() + 15_000
            Thread.sleep(100); while (e.statesGoing && System.currentTimeMillis() < until) Thread.sleep(100)
            val now = runCatching { e.light(found) }.getOrNull()
            val known = now?.let { factsOf(e, found, it) }
            main.post {
                val here = syncing
                if (asked == found.packageName) asked = null
                if (here) put(app, now, known, answered = true)
            }
        }
    }

    /**
     * A save was picked. The bubble closes. A picked save of this device goes up; one that is not the one on this device has to
     * be put in place, and the emulator closes and opens again for that, where the app can do it. Nothing is overwritten before the pick.
     */
    private fun pick(app: Context, status: io.github.anakin06labs.pixelrelay.core.GameStatus, choice: Choice) {
        val found = over ?: return
        val e = engine ?: return
        if (rehearsing) { show(false); return }
        show(false)
        val theirs = choice == Choice.THEIRS || choice == Choice.PUT_BACK
        kotlin.concurrent.thread(name = "pixelrelay-pick") {
            // One that takes the place of the save here is carried out with the emulator closed: while it is open nothing is put under it.
            if (theirs && e.canRestart()) main.post { restart(app) { e.choose(status, choice) } }
            else { runCatching { e.choose(status, choice) { refresh(app, e) } }.onFailure { Diag.error("Disko's choice", it) }; refresh(app, e) }
        }
    }

    /** "Restart": the emulator closes and opens again, so that the newer save is loaded. It is never restarted unasked. */
    private fun restart(app: Context, once: () -> Unit = {}) {
        val found = over ?: return
        val e = engine ?: return
        if (rehearsing) { show(false); return }
        restarting = true
        light = Light(Light.Kind.DOWN, light?.title ?: found.label, "Restarting", Light.Say.MOVING, game = light?.game)
        show(false)
        kotlin.concurrent.thread(name = "pixelrelay-restart") {
            val loaded = runCatching { e.restartToLoad(found, once) }.getOrDefault(false)
            val now = runCatching { e.light(found) }.getOrNull()
            val known = now?.let { factsOf(e, found, it) }
            main.post {
                restarting = false
                put(app, if (loaded) now else Light(Light.Kind.NEEDS, light?.title ?: found.label, "Not loaded. Close ${found.label} to load", Light.Say.NEWER, game = light?.game), known)
            }
        }
    }

    /** An app already running is only brought to the front by NEW_TASK alone, and is never told which page: it has to be handed the request. */
    internal const val PAGE_FLAGS = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP

    /** Opens PixelRelay at the page where what he asks for is settled: the Unlock page, or the emulator's save folder. */
    private fun openApp(app: Context, page: String) {
        show(false)
        if (rehearsing) return
        runCatching { app.startActivity(android.content.Intent(app, MainActivity::class.java).addFlags(PAGE_FLAGS).putExtra("open", page)) }
    }

    /** Dragging moves him along the side, or to the other one; pushed against the edge he is the strip there; a tap opens his bubble. */
    private class Drag(private val app: Context) : View.OnTouchListener {
        private var downX = 0f; private var downY = 0f; private var fromX = 0; private var fromY = 0; private var dragged = false; private var fromEdge = false; private var pulled = 0f
        override fun onTouch(view: View, event: MotionEvent): Boolean {
            val at = params ?: return false
            val frame = window ?: return false
            val screen = app.resources.displayMetrics
            val inward = if (onLeft) event.rawX - downX else downX - event.rawX
            // Read now: the event is used again for another touch once this returns.
            val pressed = event.actionMasked == MotionEvent.ACTION_UP
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = event.rawX; downY = event.rawY; fromX = at.x; fromY = at.y; dragged = false; touched = true; fromEdge = tucked && !open; pulled = 0f }
                MotionEvent.ACTION_MOVE -> {
                    pulled = inward
                    // With his bubble open he is not moved: a touch on him then only closes it.
                    if (!dragged && !open && kotlin.math.hypot(event.rawX - downX, event.rawY - downY) > dp(10)) dragged = true
                    if (dragged) {
                        at.x = (fromX + inward).toInt(); at.y = (fromY + event.rawY - downY).toInt()
                        runCatching { app.getSystemService(WindowManager::class.java).updateViewLayout(frame, at) }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (touched) main.post { touched = false; when {
                    // At the edge a touch brings him out, also one that slid. Only a slide along the edge moves the strip there. A pull that
                    // Android takes for a gesture of its own is that gesture, and brings him out all the same.
                    fromEdge -> {
                        val along = at.y - fromY
                        if (pressed && DiskoEdge.moves(pulled, along.toFloat(), dp(1).toFloat())) height = at.y
                        else if (pressed || pulled > dp(4)) { if (pulled > screen.widthPixels / 2f) onLeft = !onLeft; tucked = false }
                        draw()
                    }
                    dragged -> {
                        val most = screen.heightPixels / 2 - dp(40)
                        height = at.y.coerceIn(-most, most)
                        // Pushed at the edge he goes there; carried past the middle he changes sides.
                        if (inward < -dp(14)) tucked = true
                        else if (inward > screen.widthPixels / 2f) onLeft = !onLeft
                        draw()
                    }
                    pressed -> tapped()
                    else -> draw()
                } }
            }
            return true
        }
    }

    // ---- for looking at him ----

    private val REHEARSAL = DiskoBubbles.Emulator("retroarch", "RetroArch")
    private fun rehearsed(stand: DiskoBubbles.Stand, tiles: List<BottomCards.SaveTile> = emptyList(), matter: String = "") =
        DiskoBubbles.GameFacts("gba/The Minish Cap.gba", "The Minish Cap", "The Minish Cap (USA).srm", stand, System.currentTimeMillis(), matter, tiles)
    private val HERE = BottomCards.SaveTile("11:10 AM", THIS_DEVICE, "8 KB", Choice.MINE)
    private val THERE = BottomCards.SaveTile("11:02 AM", "Nova", "8 KB", Choice.THEIRS)

    /** What a rehearsal shows, in turn: every way he can be. */
    private val REHEARSALS: List<Triple<String, Light, DiskoBubbles.Facts>> = listOf(
        Triple("Safe", Light(Light.Kind.SAFE, "The Minish Cap", "Synced", Light.Say.SYNCED, System.currentTimeMillis()), DiskoBubbles.Facts(REHEARSAL, rehearsed(DiskoBubbles.Stand.SYNCED))),
        Triple("Save found", Light(Light.Kind.WAITING, "The Minish Cap", Light.FOUND, Light.Say.FOUND), DiskoBubbles.Facts(REHEARSAL, rehearsed(DiskoBubbles.Stand.FOUND), found = true)),
        Triple("Uploading", Light(Light.Kind.UP, "The Minish Cap", "Uploading", Light.Say.MOVING), DiskoBubbles.Facts(REHEARSAL, rehearsed(DiskoBubbles.Stand.UP), moving = true)),
        Triple("Newer save", Light(Light.Kind.NEEDS, "The Minish Cap", "Newer save on the server", Light.Say.NEWER, System.currentTimeMillis(), Light.Press.LOAD), DiskoBubbles.Facts(REHEARSAL, rehearsed(DiskoBubbles.Stand.NEWER, listOf(THERE)))),
        Triple("Conflict", Light(Light.Kind.NEEDS, "The Minish Cap", "Save conflict", Light.Say.DECISION, System.currentTimeMillis(), Light.Press.REVIEW), DiskoBubbles.Facts(REHEARSAL, rehearsed(DiskoBubbles.Stand.TWO, listOf(HERE, THERE)))),
        Triple("Server out of reach", Light(Light.Kind.WAITING, "The Minish Cap", "Server cannot be reached", Light.Say.AWAY, System.currentTimeMillis()), DiskoBubbles.Facts(REHEARSAL, rehearsed(DiskoBubbles.Stand.AWAY))),
        Triple("Not on the server", Light(Light.Kind.WAITING, "The Minish Cap", Light.MISSING, Light.Say.MISSING, missing = true), DiskoBubbles.Facts(REHEARSAL, rehearsed(DiskoBubbles.Stand.MISSING).copy(console = "Game Boy Advance"))),
        Triple("No game", Light(Light.Kind.SAFE, "RetroArch", "Synced", Light.Say.SYNCED), DiskoBubbles.Facts(REHEARSAL, null, listOf(rehearsed(DiskoBubbles.Stand.HELD, listOf(HERE, THERE.copy(from = "Last synced")), "Blank save")),
            listOf(DiskoBubbles.Synced("gba/The Minish Cap.gba", "The Minish Cap", System.currentTimeMillis(), "Nova", false, file = "The Minish Cap (USA).srm"), DiskoBubbles.Synced("gba/Metroid Fusion.gba", "Metroid Fusion", System.currentTimeMillis() - 90_000_000, "Nova", true, file = "Metroid Fusion (USA).state1")))),
        Triple("Locked", Light(Light.Kind.WAITING, "RetroArch", Engine.NEEDS_UNLOCK, Light.Say.OTHER), DiskoBubbles.Facts(REHEARSAL.copy(matter = DiskoBubbles.Matter.LOCKED))),
    )
    private var rehearsedAt = -1

    /** Test builds only: shows the next way he can be, over whatever is on the screen. Nothing is changed by its buttons. Returns what was shown. */
    fun rehearse(context: Context): String {
        rehearsedAt = (rehearsedAt + 1) % REHEARSALS.size
        val (name, one, known) = REHEARSALS[rehearsedAt]
        main.post { remove(); shownIn = context.applicationContext; light = one; facts = known; rehearsing = true; draw(); main.postDelayed({ if (rehearsing) { remove(); light = null; facts = null } }, 20_000) }
        return name
    }

    /** For checks: he stands over the screen with [known], as over an emulator. */
    internal fun over(context: Context, known: DiskoBubbles.Facts) { remove(); shownIn = context.applicationContext; light = REHEARSALS[0].second; facts = known; rehearsing = true; draw() }
    /** For checks: how much of the screen's height Android's bars take, in pixels, in place of asking Android. */
    @Volatile internal var barsForTest: Int? = null

    /** For checks: as if no emulator had been open yet. */
    internal fun reset() {
        going = null; window = null; line = null; params = null; shownIn = null; over = null; engine = null; light = null; facts = null; arrowIs = null; later = null; doneOver = null; done = false
        open = false; choiceOf = null; restarting = false; rehearsing = false; asked = null; foundAt = 0; pushed = null; pictured = 0; drawnWith = 0; Beat.clear(); said = null; shownOver = null; touched = false; rehearsedAt = -1; covers.clear()
    }

    /** For checks: a look at rest and at the edge, and a bubble, as they are drawn over a game, with nothing put over the screen. */
    internal fun drawn(context: Context, facts: DiskoBubbles.Facts, moving: Boolean?, arrived: Boolean): Triple<View, View, View> {
        shownIn = context
        val look = DiskoBubbles.look(facts, moving, arrived)
        return Triple(figure(context, look), sliver(context, look), bubbleView(context, DiskoBubbles.bubble(facts, null)))
    }

    /** The disk with his face, as in the app, standing still. [gray] is how he stands at rest. */
    private class Face(context: Context, size: Float, private val gray: Boolean) : View(context) {
        private val cell = size * context.resources.displayMetrics.density
        private val paint = android.graphics.Paint()
        override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((cell * 12).toInt(), (cell * 13).toInt())
        override fun onDraw(canvas: android.graphics.Canvas) {
            fun dot(x: Int, y: Int, color: Int) { paint.color = color; canvas.drawRect(x * cell, y * cell, (x + 1) * cell + 0.5f, (y + 1) * cell + 0.5f, paint) }
            // His accent as bright a gray as it is a color.
            val accent = Px.Accent.toArgb()
            val body = if (!gray) accent else (android.graphics.Color.red(accent) * 213 + android.graphics.Color.green(accent) * 715 + android.graphics.Color.blue(accent) * 72).div(1000).let { android.graphics.Color.rgb(it, it, it) }
            val edge = 0xFF000000.toInt(); val metal = 0xFF9A9A9A.toInt(); val white = 0xFFFFFFFF.toInt(); val dark = 0xFF2A2A2A.toInt()
            DISK.forEachIndexed { y, line -> line.forEachIndexed { x, c -> when (c) { 'X' -> dot(x + 1, y + 1, edge); 'O' -> dot(x + 1, y + 1, body); 'G' -> dot(x + 1, y + 1, metal); 'W' -> dot(x + 1, y + 1, white) } } }
            dot(4, 6, dark); dot(4, 7, dark); dot(8, 6, dark); dot(8, 7, dark)
            dot(5, 9, dark); dot(6, 9, dark); dot(7, 9, dark)
            for (x in listOf(3, 4, 7, 8)) dot(x, 11, metal)
        }
    }

    private val DISC = listOf("   ####   ", " ##oooo## ", " #ooooow# ", "#ooo##owo#", "#oo#ww#oo#", "#oo#ww#oo#", "#owo##ooo#", " #wooooo# ", " ##oooo## ", "   ####   ")
    private val CARTRIDGE = listOf(" ######## ", "#oooooooo#", "#o######o#", "#o#wwww#o#", "#o#wwww#o#", "#o#wwww#o#", "#o######o#", "#oooooooo#", "#oooooooo#", " #o#o#o## ", " ######## ")

    /** A picture of a few gray pixels, ten across. */
    private class ArtView(context: Context, private val art: List<String>) : View(context) {
        private val paint = android.graphics.Paint()
        override fun onDraw(canvas: android.graphics.Canvas) {
            val cell = width / 10f
            art.forEachIndexed { y, line -> line.forEachIndexed { x, c ->
                if (c != ' ') { paint.color = when (c) { '#' -> 0xFF6F6F6F.toInt(); 'o' -> 0xFFC9C9C9.toInt(); else -> 0xFFFFFFFF.toInt() }; canvas.drawRect(x * cell, y * cell, (x + 1) * cell + 0.5f, (y + 1) * cell + 0.5f, paint) }
            } }
        }
    }

    /**
     * The one beat everything that moves goes by: ten steps a second, all in the same drawing, and only while something that moves is
     * on the screen. A turning mark, an arrow, the bar and the light at the edge each move one step; nothing else is drawn for it.
     */
    private object Beat : Runnable {
        const val MILLIS = 100L
        private val moving = mutableListOf<Pair<View, (Int) -> Unit>>()
        private var count = 0
        fun start(view: View, step: (Int) -> Unit) {
            // Where the player has switched Android's animations off, nothing moves: the marks stand still.
            if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return
            moving += view to step
            if (moving.size == 1) { count = 0; main.postDelayed(this, MILLIS) }
        }
        fun stop(view: View) { moving.removeAll { it.first === view }; if (moving.isEmpty()) main.removeCallbacks(this) }
        /** For checks: nothing of an earlier one is left to move. */
        fun clear() { moving.clear(); main.removeCallbacks(this) }
        override fun run() { count++; for ((_, step) in moving.toList()) step(count); if (moving.isNotEmpty()) main.postDelayed(this, MILLIS) }
    }

    /** The strip at the edge, in the look it has: see [sliver]. */
    private class Strip(context: Context, private val look: Look, private val left: Boolean) : View(context) {
        private val dp = context.resources.displayMetrics.density
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private val shape = android.graphics.Path()
        private var step = 5
        override fun onAttachedToWindow() { super.onAttachedToWindow(); if (look.works) Beat.start(this) { step = it + 5; invalidate() } }
        override fun onDetachedFromWindow() { Beat.stop(this); super.onDetachedFromWindow() }
        override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
            // Round on the side that faces the screen.
            val r = 4 * dp
            shape.reset(); shape.addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), if (left) floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f) else floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r), android.graphics.Path.Direction.CW)
        }
        override fun onDraw(canvas: android.graphics.Canvas) {
            canvas.save(); canvas.clipPath(shape)
            paint.color = when (look) { Look.NEEDS -> NEED; Look.DONE -> 0xFF4CA03C.toInt(); else -> FAINT }
            if (look == Look.MISSING) { val part = height / 5.0f; for (at in 0 until 5) canvas.drawRect(0f, at * part + part * 0.18f, width.toFloat(), (at + 1) * part - part * 0.18f, paint) }
            else canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            if (look.works) {
                val long = 14 * dp; val way = height + long
                val at = (step * 3 * dp) % way
                paint.color = Px.Accent.toArgb()
                val top = if (look == Look.UP) height - at else at - long
                canvas.drawRect(0f, top, width.toFloat(), top + long, paint)
            }
            canvas.restore()
        }
    }

    /** One of the app's own icons in one color, as large as its view. What an icon cuts out is drawn in [under], the color it lies on. */
    private class IconView(context: Context, private val icon: PxIcon, private val color: Int, private val under: Int? = null) : View(context) {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: android.graphics.Canvas) {
            val scale = minOf(width, height) / 24f
            canvas.save(); canvas.scale(scale, scale)
            for (piece in icon.pieces) {
                if (piece.cut && under == null) continue
                paint.color = if (piece.cut) under!! else color
                val width = piece.line
                if (width == null) paint.style = android.graphics.Paint.Style.FILL
                else { paint.style = android.graphics.Paint.Style.STROKE; paint.strokeWidth = width; paint.strokeCap = android.graphics.Paint.Cap.ROUND; paint.strokeJoin = android.graphics.Paint.Join.ROUND }
                canvas.drawPath(piece.shape.asAndroidPath(), paint)
            }
            canvas.restore()
        }
    }

    /**
     * The one mark (PR-SCREEN-3), as it is on the app's pages: its shape on a circle of its color, or in [own]. While he works it moves:
     * the mark of a save that was found or is checked turns, and an arrow goes its way (PR-DISKO-1.9).
     */
    private class SignView(context: Context, private val sign: Sign, private val size: Int, own: Pair<Int, Int>? = null) : FrameLayout(context) {
        private val icon: View
        init {
            val (circle, shape) = own ?: sign.tone.colors().let { it.first.toArgb() to it.second.toArgb() }
            background = GradientDrawable().apply { this.shape = GradientDrawable.OVAL; setColor(circle) }
            val inner = (size * 0.62f).toInt()
            icon = IconView(context, sign.icon, shape, circle)
            addView(icon, LayoutParams(inner, inner, Gravity.CENTER))
            contentDescription = sign.spoken
        }
        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            val way = size * 0.08f
            when (sign) {
                Sign.CHECKING -> Beat.start(this) { icon.rotation = -360f * (it * Beat.MILLIS % Sign.TURN_MILLIS) / Sign.TURN_MILLIS }
                Sign.UP -> Beat.start(this) { icon.translationY = way * (1 - it / 2 % 3) }
                Sign.DOWN -> Beat.start(this) { icon.translationY = way * (it / 2 % 3 - 1) }
                else -> {}
            }
        }
        override fun onDetachedFromWindow() { Beat.stop(this); super.onDetachedFromWindow() }
        override fun onMeasure(w: Int, h: Int) = super.onMeasure(MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY))
    }

    /** The bar of a save he is at work on: it shows work, and no time the app cannot know. A part of it travels from one end to the other. */
    private class Bar(context: Context) : View(context) {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private var step = 6
        override fun onAttachedToWindow() { super.onAttachedToWindow(); Beat.start(this) { step = it + 6; invalidate() } }
        override fun onDetachedFromWindow() { Beat.stop(this); super.onDetachedFromWindow() }
        override fun onDraw(canvas: android.graphics.Canvas) {
            val round = height / 2f
            paint.color = Px.PanelHi.toArgb(); canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), round, round, paint)
            val part = width * 0.26f; val way = width + part; val from = way * (step % 20) / 20f - part
            paint.color = Px.Accent.toArgb(); canvas.drawRoundRect(maxOf(0f, from), 0f, minOf(width.toFloat(), from + part), height.toFloat(), round, round, paint)
        }
    }
}
