package io.github.anakin06labs.pixelrelay.app

import android.content.Context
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
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import io.github.anakin06labs.pixelrelay.app.Engine.Light

/**
 * Disko over an open emulator: the save's status light (DISKO-1). He is there while the emulator is, and changes
 * without a word: faded when the save is safe, with a moving arrow while it goes or comes, with three grey dots
 * when it waits, bright with a red mark when something needs the user. Pressed, he says how the save stands, with
 * one button when there is something to do. He is moved along either side by dragging; pushed to the edge, only a
 * sliver of him stays. He never takes the controller, and is never over anything but an emulator (DISKO-2).
 */
object OpenDisko {
    private val main = Handler(Looper.getMainLooper())

    private var window: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var shownIn: Context? = null

    /** The emulator he stands over, and what he shows of it. */
    private var over: InstalledEmulator? = null
    private var engine: Engine? = null
    private var light: Light? = null
    /** What the button does, where it is not the light's own: the question before a restart. */
    private var asking = false
    private var open = false
    /** A finger is on him. */
    private var touched = false

    /** An arrow is shown long enough to be seen, however quick the transfer was. */
    private var arrowIs: Light? = null
    private var later: Runnable? = null
    private var closing: Runnable? = null

    /** The app is closing an emulator and opening it again: he stays through it. */
    @Volatile private var restarting = false
    private var rehearsing = false
    /** Where the app may not appear over others: what was last said by Android's own message in this opening. */
    private var toasted: String? = null

    /** What he shows now, for checks: the kind, the title and the line, and whether the words are open. Null when he is not there. */
    @Volatile var said: String? = null
        private set
    /** The emulator he stands over. */
    val emulator: String? get() = over?.emulator?.id
    internal val shows: Light? get() = arrowIs ?: light
    internal val isOpen: Boolean get() = open

    private const val ARROW_MILLIS = 1_500L
    private const val CHECKING_MILLIS = 1_000L
    private const val WORDS_MILLIS = 8_000L
    /** After the emulator is left: the least he stays, the most, and how long his last words stand. */
    private const val STAY_LEAST_MILLIS = 1_200L
    private const val STAY_MOST_MILLIS = 20_000L
    private const val SAID_MILLIS = 3_000L
    private const val NEED = 0xFFE5372A.toInt()

    /** An emulator has come to the front at [at]. Asked off the main thread: it looks at the server. */
    fun opened(context: Context, engine: Engine, found: InstalledEmulator, at: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        main.post { if (!restarting) { leftAt = 0L; going?.let(main::removeCallbacks); going = null; over = found; this.engine = engine; toasted = null } }
        // Mostly the answer is there before this. Behind a look that is under way it is not, and he is not missing meanwhile.
        main.postDelayed({ if (!restarting && !rehearsing && over === found && light == null) put(app, engine.checking(found)) }, CHECKING_MILLIS)
        val now = engine.atOpen(found, at)
        main.post { if (!restarting && over?.packageName == found.packageName) put(app, now) }
    }

    /**
     * The emulator was left. With [stay] he remains until the look that follows has ended, says in words what came of the
     * save, and goes (DISKO-1): the player sees that the save is synced without opening anything. Otherwise he goes with it.
     */
    fun left(context: Context, stay: Boolean = true) {
        main.post {
            if (restarting || rehearsing) return@post
            if (!stay || window == null || light == null || engine == null) return@post leave()
            leftAt = android.os.SystemClock.elapsedRealtime()
            farewell()
        }
    }

    /** When the emulator he stands for was left; zero while it is on the screen. */
    private var leftAt = 0L
    private var going: Runnable? = null

    private fun farewell() {
        going?.let(main::removeCallbacks); going = null
        val since = leftAt
        if (since == 0L) return
        val e = engine ?: return leave()
        val waited = android.os.SystemClock.elapsedRealtime() - since
        // The look after an emulator is left begins a moment later; a save still being written is looked at once more.
        // Once the save of the game that was played is on the server, he says so: the rest of the look is not waited for.
        val sent = over?.let { found -> runCatching { e.sentJustNow(found) }.getOrDefault(false) } == true
        // A save seen being written that no look has seen to yet: he waits for that look, and does not speak before it.
        val pending = over?.let { found -> runCatching { e.writePending(found.emulator.id) }.getOrDefault(false) } == true
        val busy = waited < STAY_LEAST_MILLIS || !sent && (pending || e.snapshot.value.running || e.unsettled() || arrowIs != null)
        when {
            waited >= STAY_MOST_MILLIS -> leave()
            busy -> going = Runnable { farewell() }.also { main.postDelayed(it, 250) }
            else -> kotlin.concurrent.thread(name = "pixelrelay-light") {
                val found = over
                val now = found?.let { runCatching { e.light(it) }.getOrNull() }
                main.post {
                    if (leftAt != since) return@post
                    if (now == null) return@post leave()
                    // Still on its way: he does not speak yet.
                    if (now.kind == Light.Kind.UP || now.kind == Light.Kind.DOWN) { going = Runnable { farewell() }.also { main.postDelayed(it, 250) }; return@post }
                    // The arrow has done its work: what he says now is how the save stands.
                    later?.let(main::removeCallbacks); later = null; arrowIs = null
                    light = now; draw(); show(true)
                    going = Runnable { if (leftAt == since) leave() }.also { main.postDelayed(it, SAID_MILLIS) }
                }
            }
        }
    }

    /** A look has ended, or another game is being played: he shows how things stand now. */
    fun refresh(context: Context, engine: Engine) {
        val app = context.applicationContext
        val found = over ?: return
        if (restarting || rehearsing) return
        kotlin.concurrent.thread(name = "pixelrelay-light") {
            val now = runCatching { engine.light(found) }.onFailure { Diag.error("Disko's light", it) }.getOrNull()
            main.post { if (!restarting && !rehearsing && over === found) put(app, now) }
        }
    }

    /** A save has started to move. Shown when it is the open emulator's, and the game being played or that is not known. */
    fun moving(emulatorId: String, up: Boolean, title: String) {
        main.post {
            val now = light ?: return@post
            if (Emulators.familyOf(emulatorId) != emulator?.let(Emulators::familyOf)) return@post
            if (restarting || rehearsing || (now.game != null && now.title != title)) return@post
            arrowIs = Light(if (up) Light.Kind.UP else Light.Kind.DOWN, if (now.game != null) now.title else title, if (up) "Uploading" else "Downloading", page = now.page, game = now.game)
            draw()
            later?.let(main::removeCallbacks)
            later = Runnable { settle() }.also { main.postDelayed(it, ARROW_MILLIS) }
        }
    }

    /** The arrow stays until the look that moved the save has ended and said what came of it: before that nothing is known to be synced. */
    private fun settle() {
        val e = engine; val app = shownIn
        if (e == null || app == null) { later = null; arrowIs = null; draw(); return }
        if (e.snapshot.value.running) { later = Runnable { settle() }.also { main.postDelayed(it, 500) }; return }
        later = null
        refresh(app, e)
    }

    private fun put(app: Context, now: Light?) {
        if (now == null) return leave()
        val arrived = arrowIs != null && later == null
        if (arrived) arrowIs = null
        val same = light == now
        light = now
        if (!Feedback.canShowPill(app)) {
            val words = now.title + ": " + now.line
            if (now.kind == Light.Kind.NEEDS && toasted != words) { toasted = words; Feedback.show(app, words) }
            said = null
            return
        }
        shownIn = app
        if (asking && now.press != Light.Press.LOAD) asking = false
        if (!same || arrived || window == null) draw()
    }

    private fun leave() {
        leftAt = 0L; going?.let(main::removeCallbacks); going = null
        remove()
        over = null; light = null; toasted = null
    }

    private fun remove() {
        listOfNotNull(later, closing).forEach(main::removeCallbacks)
        later = null; closing = null; arrowIs = null; open = false; asking = false; rehearsing = false; touched = false
        window?.let { old -> runCatching { shownIn!!.getSystemService(WindowManager::class.java).removeViewImmediate(old) } }
        window = null; params = null; said = null
    }

    // ---- where he stands: kept from one time to the next ----

    private fun store() = shownIn?.let { Engine.get(it).store }
    private var onLeft: Boolean
        get() = store()?.flag("diskoLeft") == true
        set(value) { store()?.setFlag("diskoLeft", value) }
    private var tucked: Boolean
        get() = store()?.flag("diskoTucked") == true
        set(value) { store()?.setFlag("diskoTucked", value) }
    private var height: Int
        get() = store()?.text("diskoAt")?.toIntOrNull() ?: 0
        set(value) { store()?.setText("diskoAt", value.toString()) }

    // ---- how he looks ----

    private fun dp(value: Int) = (value * shownIn!!.resources.displayMetrics.density).toInt()

    /** Draws him as things stand. The window stays; what is in it is made anew. */
    private fun draw() {
        val app = shownIn ?: return
        val now = shows ?: return
        // Never under a finger: taking a view out while it is touched has Android cancel the touch in the middle of this. Drawn when it is let go.
        if (touched) return
        if (!Feedback.canShowPill(app)) return
        val row = window ?: LinearLayout(app).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val away = tucked && !open
        // Safe: small and faint. Asking: whole and bright. Everything else is between the two.
        val (cell, fade) = when {
            open -> 4.5f to 1f
            now.kind == Light.Kind.NEEDS -> 4.5f to 1f
            now.kind == Light.Kind.UP || now.kind == Light.Kind.DOWN -> 3.5f to 0.9f
            now.kind == Light.Kind.WAITING -> 3.5f to 0.6f
            else -> 3.5f to 0.35f
        }
        val figure = if (away) sliver(app, now.kind) else figure(app, now.kind, cell, now.paused)
        figure.setOnTouchListener(Drag(app))
        row.removeAllViews()
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val words = if (open) words(app, now) else null
        if (words != null && !onLeft) row.addView(words, LinearLayout.LayoutParams(wrap, wrap).apply { marginEnd = dp(8) })
        row.addView(figure)
        if (words != null && onLeft) row.addView(words, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = dp(8) })
        row.contentDescription = "PixelRelay: ${now.title}, ${now.line}"
        val fresh = window == null
        val at = params ?: WindowManager.LayoutParams(
            wrap, wrap, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT,
        )
        at.gravity = (if (onLeft) Gravity.LEFT else Gravity.RIGHT) or Gravity.CENTER_VERTICAL
        at.x = if (away) 0 else dp(6)
        at.y = height
        runCatching {
            val windows = app.getSystemService(WindowManager::class.java)
            if (fresh) windows.addView(row, at) else windows.updateViewLayout(row, at)
            window = row; params = at
            row.animate().alpha(if (away && now.kind == Light.Kind.SAFE) 0.45f else fade).setDuration(200).start()
            val what = "${now.kind}|${now.title}|${now.line}" + (if (open) "|open" else "") + (if (away) "|edge" else "")
            if (what != said) Diag.detail("Disko shows $what")
            said = what
        }.onFailure { Diag.error("Disko over an emulator", it) }
    }

    /** Disko with the mark of [kind] on his corner: one figure. Safe has none. */
    private fun figure(app: Context, kind: Light.Kind, cell: Float, paused: Boolean = false): View = FrameLayout(app).apply {
        val room = dp(10)
        setPadding(if (onLeft) room else 0, room, if (onLeft) 0 else room, 0)
        addView(Face(app, cell))
        val (mark, colour) = when (kind) {
            Light.Kind.UP -> Mark.UP to Px.Accent.toArgb()
            Light.Kind.DOWN -> Mark.DOWN to Px.Accent.toArgb()
            Light.Kind.WAITING -> (if (paused) Mark.PAUSED else Mark.WAIT) to 0xFFB4B4C0.toInt()
            Light.Kind.NEEDS -> Mark.NOTE to 0xFFFFFFFF.toInt()
            Light.Kind.SAFE -> return@apply
        }
        val wrap = FrameLayout.LayoutParams.WRAP_CONTENT
        addView(Feedback.MarkView(app, mark, colour).apply {
            // Red for what needs the user: his own orange would not be told from him.
            background = GradientDrawable().apply { setColor(if (kind == Light.Kind.NEEDS) NEED else 0xFF101010.toInt()); cornerRadius = dp(if (kind == Light.Kind.NEEDS) 12 else 4).toFloat() }
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }, FrameLayout.LayoutParams(wrap, wrap, Gravity.TOP or if (onLeft) Gravity.LEFT else Gravity.RIGHT))
    }

    /** What stays of him at the edge: a thin upright bar in the colour of how things stand, in a strip wide enough to be pulled. */
    private fun sliver(app: Context, kind: Light.Kind): View = FrameLayout(app).apply {
        val bar = View(app).apply {
            background = GradientDrawable().apply {
                setColor(when (kind) { Light.Kind.NEEDS -> NEED; Light.Kind.WAITING -> 0xFFB4B4C0.toInt(); else -> Px.Accent.toArgb() })
                setStroke(dp(1), 0xFF000000.toInt())
            }
        }
        addView(bar, FrameLayout.LayoutParams(dp(6), dp(44), Gravity.CENTER_VERTICAL or if (onLeft) Gravity.LEFT else Gravity.RIGHT))
        layoutParams = LinearLayout.LayoutParams(dp(22), dp(56))
    }

    /** What he says when pressed: the game, how its save stands, when it last synced, and one button when there is something to do. */
    private fun words(app: Context, now: Light): View = LinearLayout(app).apply {
        orientation = LinearLayout.VERTICAL
        val head = app.resources.getFont(R.font.silkscreen_regular); val body = app.resources.getFont(R.font.vt323)
        val wide = (app.resources.displayMetrics.widthPixels * 0.45f).toInt()
        setPadding(dp(14), dp(10), dp(14), dp(12))
        background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(0xFFF2EBE4.toInt()); setStroke(dp(3), 0xFF000000.toInt()) }
        fun line(words: String, font: android.graphics.Typeface, size: Float, colour: Long, lines: Int) = addView(TextView(app).apply {
            text = words; typeface = font; setTextSize(TypedValue.COMPLEX_UNIT_DIP, size); setTextColor(colour.toInt()); maxWidth = wide
            maxLines = lines; ellipsize = android.text.TextUtils.TruncateAt.END
            // As wide as its words: a column would otherwise hold them to the width of the button below.
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val title = if (asking) "Restart ${over?.label.orEmpty()}?" else now.title
        line(title.uppercase(), head, 13f, 0xFF111111, 2)
        line(if (asking) "Unsaved progress will be lost" else now.line, body, 18f, 0xFF111111, 2)
        if (!asking && now.syncedAt != null) line((if (now.kind == Light.Kind.SAFE) "" else "Last synced: ") + savedLong(now.syncedAt), body, 18f, 0xFF5C534B, 1)
        val press = if (asking) "Restart" else now.press?.word
        if (press != null) addView(TextView(app).apply {
            text = press.uppercase(); typeface = head; setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f); setTextColor(0xFF000000.toInt())
            setPadding(dp(16), dp(9), dp(16), dp(9)); gravity = Gravity.CENTER
            background = GradientDrawable().apply { setColor(Px.Accent.toArgb()); cornerRadius = dp(8).toFloat() }
            contentDescription = press
            setOnClickListener { pressed(app, now) }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        // With something to do, the words themselves lead to the page they are about.
        if (now.page != null && now.press != null && !asking) setOnClickListener { openApp(app, now.page) }
    }

    /** Opens or closes his words. They close by themselves, except a question that was begun. */
    private fun show(words: Boolean) {
        closing?.let(main::removeCallbacks); closing = null
        open = words
        if (!words) asking = false
        draw()
        if (words && !asking) closing = Runnable { closing = null; show(false) }.also { main.postDelayed(it, WORDS_MILLIS) }
    }

    /** For checks: a press on him, as a finger does it. */
    internal fun press() = show(!open)
    /** For checks: his window, to be touched. */
    internal val row: LinearLayout? get() = window
    /** For checks: a press on his button. */
    internal fun pressButton() { val app = shownIn ?: return; shows?.let { pressed(app, it) } }
    /** For checks: pushed to the edge, or pulled from it. */
    internal fun tuck(on: Boolean) { tucked = on; draw() }
    /** For checks: the words he shows, and how wide each may be. */
    internal fun lines(): List<TextView> = (window?.let { row -> (0 until row.childCount).map(row::getChildAt) }.orEmpty().filterIsInstance<LinearLayout>().firstOrNull())
        ?.let { box -> (0 until box.childCount).map(box::getChildAt).filterIsInstance<TextView>() }.orEmpty()

    private fun pressed(app: Context, now: Light) {
        if (rehearsing) { if (now.press == Light.Press.LOAD && !asking) { asking = true; show(true) } else show(false); return }
        when {
            asking -> restart(app)
            now.press == Light.Press.LOAD -> { asking = true; show(true) }
            now.press == Light.Press.RESUME -> { engine?.let { it.store.pausedAll = false; it.activity.add("Sync resumed on this device."); SyncService.look(app) }; show(false) }
            now.page != null -> openApp(app, now.page)
        }
    }

    private fun restart(app: Context) {
        val found = over ?: return
        val e = engine ?: return
        restarting = true
        asking = false
        light = Light(Light.Kind.DOWN, light?.title ?: found.label, "Loading", game = light?.game)
        show(false)
        kotlin.concurrent.thread(name = "pixelrelay-restart") {
            val loaded = runCatching { e.restartToLoad(found) }.getOrDefault(false)
            val now = runCatching { e.light(found) }.getOrNull()
            main.post {
                restarting = false
                put(app, if (loaded) now else Light(Light.Kind.NEEDS, light?.title ?: found.label, "Not loaded. Close ${found.label} to load", game = light?.game))
            }
        }
    }

    /** An app already running is only brought to the front by NEW_TASK alone, and is never told which page: it has to be handed the request. */
    internal const val PAGE_FLAGS = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP

    /** Opens the app at the page of what he shows. */
    private fun openApp(app: Context, page: String) {
        show(false)
        runCatching { app.startActivity(android.content.Intent(app, MainActivity::class.java).addFlags(PAGE_FLAGS).putExtra("open", page)) }
    }

    /** Dragging moves him along the side, or to the other one; pushed off the edge he is tucked away; a press opens his words. */
    private class Drag(private val app: Context) : View.OnTouchListener {
        private var downX = 0f; private var downY = 0f; private var fromX = 0; private var fromY = 0; private var dragged = false
        override fun onTouch(view: View, event: MotionEvent): Boolean {
            val at = params ?: return false
            val row = window ?: return false
            val screen = app.resources.displayMetrics
            val inward = if (onLeft) event.rawX - downX else downX - event.rawX
            // Read now: the event is used again for another touch once this returns.
            val pressed = event.actionMasked == MotionEvent.ACTION_UP
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = event.rawX; downY = event.rawY; fromX = at.x; fromY = at.y; dragged = false; touched = true }
                MotionEvent.ACTION_MOVE -> {
                    if (!dragged && kotlin.math.hypot(event.rawX - downX, event.rawY - downY) > dp(10)) dragged = true
                    if (dragged) {
                        at.x = (fromX + inward).toInt(); at.y = (fromY + event.rawY - downY).toInt()
                        row.alpha = 1f
                        runCatching { app.getSystemService(WindowManager::class.java).updateViewLayout(row, at) }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (touched) main.post { touched = false; when {
                    dragged -> {
                        val most = screen.heightPixels / 2 - dp(40)
                        height = at.y.coerceIn(-most, most)
                        val was = tucked
                        // Pulled from the edge he is back; pushed at it he goes there; carried past the middle he changes sides.
                        if (was) tucked = inward < dp(16) else if (inward < -dp(14)) tucked = true
                        else if (inward > screen.widthPixels / 2f) onLeft = !onLeft
                        draw()
                    }
                    pressed -> show(!open)
                    else -> draw()
                } }
            }
            return true
        }
    }

    // ---- for looking at him ----

    /** What a rehearsal shows, in turn: every way he can be. */
    private val REHEARSALS = listOf(
        "Safe" to Light(Light.Kind.SAFE, "The Minish Cap", "Synced", System.currentTimeMillis()),
        "Uploading" to Light(Light.Kind.UP, "The Minish Cap", "Uploading"),
        "Newer save" to Light(Light.Kind.NEEDS, "The Minish Cap", "Newer save on the server", System.currentTimeMillis(), Light.Press.LOAD),
        "Conflict" to Light(Light.Kind.NEEDS, "The Minish Cap", "Save conflict", System.currentTimeMillis(), Light.Press.REVIEW),
        "Server out of reach" to Light(Light.Kind.WAITING, "The Minish Cap", "Server cannot be reached", System.currentTimeMillis()),
        "Not on server" to Light(Light.Kind.WAITING, "The Minish Cap", Engine.NOT_ON_SERVER, null, Light.Press.OPEN),
    )
    private var rehearsed = -1

    /** Test builds only: shows the next way he can be, over whatever is on the screen. Nothing is changed by its buttons. Returns what was shown. */
    fun rehearse(context: Context): String {
        rehearsed = (rehearsed + 1) % REHEARSALS.size
        val (name, one) = REHEARSALS[rehearsed]
        main.post { remove(); shownIn = context.applicationContext; light = one; rehearsing = true; draw(); main.postDelayed({ if (rehearsing) { remove(); light = null } }, 20_000) }
        return name
    }

    /** For checks: as if no emulator had been open yet. */
    internal fun reset() { leftAt = 0L; going = null; window = null; params = null; shownIn = null; over = null; engine = null; light = null; arrowIs = null; later = null; closing = null; open = false; asking = false; restarting = false; rehearsing = false; toasted = null; said = null; touched = false }

    /** The disk with his face, as in the app, standing still. */
    private class Face(context: Context, size: Float) : View(context) {
        private val cell = size * context.resources.displayMetrics.density
        private val paint = android.graphics.Paint()
        override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((cell * 12).toInt(), (cell * 13).toInt())
        override fun onDraw(canvas: android.graphics.Canvas) {
            fun dot(x: Int, y: Int, color: Int) { paint.color = color; canvas.drawRect(x * cell, y * cell, (x + 1) * cell + 0.5f, (y + 1) * cell + 0.5f, paint) }
            val edge = 0xFF000000.toInt(); val body = Px.Accent.toArgb(); val grey = 0xFF9A9A9A.toInt(); val white = 0xFFFFFFFF.toInt(); val dark = 0xFF2A2A2A.toInt()
            DISK.forEachIndexed { y, line -> line.forEachIndexed { x, c -> when (c) { 'X' -> dot(x + 1, y + 1, edge); 'O' -> dot(x + 1, y + 1, body); 'G' -> dot(x + 1, y + 1, grey); 'W' -> dot(x + 1, y + 1, white) } } }
            dot(4, 6, dark); dot(4, 7, dark); dot(8, 6, dark); dot(8, 7, dark)
            dot(5, 9, dark); dot(6, 9, dark); dot(7, 9, dark)
            for (x in listOf(3, 4, 7, 8)) dot(x, 11, grey)
        }
    }
}
