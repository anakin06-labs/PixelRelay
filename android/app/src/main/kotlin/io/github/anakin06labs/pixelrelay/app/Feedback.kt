package io.github.anakin06labs.pixelrelay.app

import androidx.compose.ui.graphics.toArgb
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast

/** What a pop-up shows beside a name, as a nine by nine picture. */
enum class Mark(vararg val rows: String) {
    UP("....#....", "...###...", "..#####..", ".#######.", "...###...", "...###...", "...###...", "...###...", "........."),
    DOWN("...###...", "...###...", "...###...", "...###...", ".#######.", "..#####..", "...###...", "....#....", "........."),
    DONE(".........", ".......##", "......###", ".##..###.", ".######..", "..####...", "...##....", ".........", "........."),
    PAUSED(".........", ".##...##.", ".##...##.", ".##...##.", ".##...##.", ".##...##.", ".##...##.", ".........", "........."),
    NOTE("...###...", "...###...", "...###...", "...###...", "...###...", ".........", "...###...", "...###...", "........."),
}

/**
 * What the app says while the user is somewhere else, for example just after closing a game. A save that
 * moved is a small pop-up at the top of the screen: an arrow the way it went, the game's name, and a
 * check mark once it is done. A save that needs a decision is the mascot at the screen's edge. Where the
 * app may not appear over others, each is Android's own plain message at the same moment (R77). Nothing
 * here takes focus, and none of it is shown over a game, but for the one thing the player has to do there.
 */
object Feedback {
    private val main = Handler(Looper.getMainLooper())

    /** How long the arrow moves before it turns into what came of it, how long that stays, and how long the mascot does. */
    private const val ARROW_MILLIS = 1_000L
    private const val HOLD_MILLIS = 1_800L
    private const val PEEK_MILLIS = 6_000L
    private const val REMIND_MILLIS = 60_000L

    /** True while the app's own screens are showing; a pop-up would only repeat what they say. */
    @Volatile var appOnScreen = false

    fun canShowPill(context: Context): Boolean = Settings.canDrawOverlays(context)

    // ---- a save on its way ----

    /** A transfer that is taking a while: its arrow comes up before it is done. */
    private var starting: Runnable? = null

    /** A save has started to move. Most are there in an instant; only one that takes longer is shown on its way. */
    fun going(context: Context, up: Boolean, name: String) {
        val app = context.applicationContext
        main.post {
            starting?.let(main::removeCallbacks)
            val arrow = Runnable {
                starting = null
                if (!appOnScreen && canShowPill(app) && pill == null) runCatching { popUp(app, if (up) Mark.UP else Mark.DOWN, name) }.onFailure { clearPill() }
            }
            starting = arrow
            main.postDelayed(arrow, ARROW_MILLIS)
        }
    }

    /** The transfer is over, whatever came of it. An arrow already on the screen waits for [moved] or [nothingMoved]. */
    fun arrived() { main.post { starting?.let(main::removeCallbacks); starting = null } }

    private fun arrowShown() = shown?.first == Mark.UP || shown?.first == Mark.DOWN

    /** What was on its way has come to nothing that is said here: its arrow, if there is one, goes. */
    fun nothingMoved() { main.post { if (arrowShown() && next == null) clearPill() } }

    /** A save went or came, and it is done; or, with [done] false, it is waiting for a connection. */
    fun moved(context: Context, up: Boolean, name: String, done: Boolean) {
        val app = context.applicationContext
        main.post {
            if (appOnScreen) { clearPill(); return@post }
            if (!canShowPill(app)) {
                toast(app, if (done) (if (up) "↑" else "↓") + " ✓ " + name else "$name, waiting for connection")
                return@post
            }
            runCatching {
                // An arrow already moving has been seen: it turns at once. Otherwise it moves first, so the way it went is seen.
                val moving = arrowShown()
                popUp(app, if (up) Mark.UP else Mark.DOWN, name)
                after(if (moving) 0 else ARROW_MILLIS) {
                    popUp(app, if (done) Mark.DONE else Mark.PAUSED, name)
                    after(HOLD_MILLIS, ::leavePill)
                }
            }.onFailure { clearPill() }
        }
    }

    /** Something that needs words. With [attention] it is yellow, as everything is that wants the user. */
    fun show(context: Context, text: String, attention: Boolean = false) {
        if (appOnScreen) return
        val app = context.applicationContext
        main.post {
            if (canShowPill(app)) runCatching { popUp(app, if (attention) Mark.NOTE else null, text, attention); after(2_400, ::leavePill) }.onFailure { clearPill(); toast(app, text) }
            else toast(app, text)
        }
    }

    private fun toast(context: Context, text: String) {
        // Android names the app beside the message by itself from version 12.
        val named = if (android.os.Build.VERSION.SDK_INT >= 31) text else "PixelRelay: $text"
        runCatching { Toast.makeText(context, named, Toast.LENGTH_SHORT).show() }
    }

    private var pill: android.widget.LinearLayout? = null
    private var pillIn: Context? = null
    private var next: Runnable? = null
    /** The pop-up on the screen now: its mark and its words. Null when there is none, or it has no mark. */
    var shown: Pair<Mark, String>? = null
        private set

    private fun after(millis: Long, what: () -> Unit) {
        next?.let(main::removeCallbacks)
        next = Runnable { next = null; runCatching(what).onFailure { clearPill() } }.also { main.postDelayed(it, millis) }
    }

    private fun clearPill() {
        next?.let(main::removeCallbacks)
        next = null
        pill?.let { view -> runCatching { pillIn?.getSystemService(WindowManager::class.java)?.removeViewImmediate(view) } }
        pill = null
        shown = null
    }

    private fun leavePill() {
        val view = pill ?: return
        val app = pillIn ?: return
        view.animate().alpha(0f).translationY(-24 * app.resources.displayMetrics.density).setDuration(220).start()
        // One thing at a time: the mascot, if he is wanted as well, comes when this has gone.
        after(240) { clearPill(); surface(app, overGame = false) }
    }

    /** Puts a pop-up on the screen, or changes the one that is there. There is only ever one. */
    private fun popUp(context: Context, mark: Mark?, text: String, attention: Boolean = false) {
        val fresh = pill == null
        val windows = context.getSystemService(WindowManager::class.java)
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val words = TextView(context).apply {
            this.text = text.uppercase()
            typeface = context.resources.getFont(R.font.silkscreen_regular)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(if (attention) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
            // One line, whatever the game is called: a name too long for the screen gives up its middle.
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
            maxWidth = (context.resources.displayMetrics.widthPixels * 0.7f).toInt()
        }
        val view = pill ?: android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(14), dp(8))
            alpha = 0f
            translationY = -dp(24).toFloat()
        }
        view.removeAllViews()
        if (mark != null) view.addView(
            MarkView(
                context, mark,
                if (attention) 0xFF000000.toInt() else when (mark) { Mark.DONE -> 0xFFFFFFFF.toInt(); Mark.PAUSED -> 0xFFB4B4C0.toInt(); else -> Px.Accent.toArgb() },
            ),
        )
        val wrap = android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        view.addView(words, android.widget.LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = if (mark != null) dp(10) else 0 })
        // Square corners and a solid border, to match the app. Yellow for what wants the user; grey for what is waiting.
        view.background = GradientDrawable().apply {
            setColor(if (attention) Px.NeedFill.toArgb() else 0xFF101010.toInt())
            setStroke(dp(3), if (attention) 0xFF000000.toInt() else if (mark == Mark.PAUSED) 0xFF77777F.toInt() else Px.Accent.toArgb())
        }
        // Its own width: Android would otherwise hold a window like this to a narrow one and cut the name short.
        view.measure(android.view.View.MeasureSpec.UNSPECIFIED, android.view.View.MeasureSpec.UNSPECIFIED)
        val params = WindowManager.LayoutParams(
            view.measuredWidth, wrap,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(28)
        }
        if (fresh) windows.addView(view, params) else windows.updateViewLayout(view, params)
        pill = view
        pillIn = context
        shown = mark?.let { it to text }
        view.animate().alpha(1f).translationY(0f).setDuration(if (fresh) 180 else 0).start()
    }

    /** A mark in square dots. An arrow travels the way it points, round and round; the others stand still. */
    internal class MarkView(context: Context, private val mark: Mark, colour: Int) : android.view.View(context) {
        private val cell = 2 * context.resources.displayMetrics.density
        private val paint = android.graphics.Paint().apply { color = colour }
        private var tick = 0
        private val way = when (mark) { Mark.UP -> 1; Mark.DOWN -> -1; else -> 0 }
        private val step = object : Runnable { override fun run() { tick++; invalidate(); postDelayed(this, 90) } }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); if (way != 0 && android.animation.ValueAnimator.areAnimatorsEnabled()) postDelayed(step, 90) }
        override fun onDetachedFromWindow() { removeCallbacks(step); super.onDetachedFromWindow() }
        override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((cell * 9).toInt(), (cell * 9).toInt())
        override fun onDraw(canvas: android.graphics.Canvas) {
            // Two empty rows follow the picture round, so one arrow has left before the next comes.
            for (y in 0 until 9) mark.rows.getOrNull(Math.floorMod(y + way * tick, 11))?.forEachIndexed { x, dot ->
                if (dot == '#') canvas.drawRect(x * cell, y * cell, (x + 1) * cell + 0.5f, (y + 1) * cell + 0.5f, paint)
            }
        }
    }

    // ---- a save that needs the user ----

    private var peeking: android.view.View? = null
    /** Whether the mascot is at the screen's edge now. */
    val peekShown: Boolean get() = peeking != null
    private val leave = Runnable { peeking?.let { removePeek(it.context.applicationContext) } }

    /** The games whose saves want a decision. */
    private var names: List<String> = emptyList()
    /** It has to be said, and has not been yet: a game was on the screen, or another pop-up was. */
    private var owed = false
    /** The user sent the mascot away: nothing more is said until something new comes up. */
    private var wavedAway = false
    private var saidAt = 0L

    /** Which saves want a decision now. With none left, nothing more is said and the mascot goes. */
    fun waiting(context: Context, names: List<String>) {
        val app = context.applicationContext
        main.post { this.names = names; if (names.isEmpty()) { owed = false; removePeek(app) } }
    }

    /** A save has just come to need a decision. */
    fun decision(context: Context, names: List<String>, overGame: Boolean) {
        val app = context.applicationContext
        main.post { this.names = names; wavedAway = false; owed = true; surface(app, overGame) }
    }

    /** A game was closed, or the device woken: a decision still waiting is said again. */
    fun remind(context: Context, overGame: Boolean) {
        val app = context.applicationContext
        main.post {
            if (names.isEmpty() || wavedAway || (saidAt != 0L && android.os.SystemClock.elapsedRealtime() - saidAt < REMIND_MILLIS)) return@post
            owed = true
            surface(app, overGame)
        }
    }

    /** Says what could not be said before, if there is anything. */
    fun sayOwed(context: Context, overGame: Boolean) { val app = context.applicationContext; main.post { surface(app, overGame) } }

    private fun surface(app: Context, overGame: Boolean) {
        if (!owed || names.isEmpty() || overGame || pill != null) return
        owed = false
        // In the app it is already in front of the user.
        if (appOnScreen) return
        saidAt = android.os.SystemClock.elapsedRealtime()
        val text = if (names.size == 1) "${names.single()} needs your decision" else "${names.size} saves need your decision"
        if (!canShowPill(app)) return toast(app, text)
        removePeek(app)
        runCatching { addPeek(app, names.size) }.onFailure { toast(app, text) }
    }

    fun hidePeek(context: Context) { val app = context.applicationContext; main.post { removePeek(app) } }

    private fun removePeek(context: Context) {
        main.removeCallbacks(leave)
        peeking?.let { view -> runCatching { context.getSystemService(WindowManager::class.java).removeViewImmediate(view) } }
        peeking = null
    }

    /** For checks: as if nothing had been said yet. */
    internal fun reset() {
        next = null; starting = null; pill = null; shown = null; peeking = null
        names = emptyList(); owed = false; wavedAway = false; saidAt = 0L; appOnScreen = false
    }

    /**
     * The mascot tucked against the right edge of the screen, over whatever the user is doing. He is small
     * and never takes focus; pressing him opens the app, and a long press sends him away until something new.
     */
    private fun addPeek(context: Context, waiting: Int) {
        val windows = context.getSystemService(WindowManager::class.java)
        val density = context.resources.displayMetrics.density
        val cell = (5 * density)
        val view = object : android.view.View(context) {
            private var tick = 0
            private val paint = android.graphics.Paint()
            private val step = object : Runnable { override fun run() { tick++; invalidate(); postDelayed(this, 320) } }
            override fun onAttachedToWindow() { super.onAttachedToWindow(); post(step) }
            override fun onDetachedFromWindow() { removeCallbacks(step); super.onDetachedFromWindow() }
            override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((cell * 12).toInt(), (cell * 14).toInt())
            override fun onDraw(canvas: android.graphics.Canvas) {
                fun dot(x: Int, y: Int, color: Int) { paint.color = color; canvas.drawRect(x * cell, y * cell, (x + 1) * cell + 0.5f, (y + 1) * cell + 0.5f, paint) }
                val edge = 0xFF000000.toInt(); val body = Px.Accent.toArgb(); val grey = 0xFF9A9A9A.toInt(); val white = 0xFFFFFFFF.toInt(); val dark = 0xFF2A2A2A.toInt()
                // The same disk as in the app. Wanted: a hop every other beat under a yellow "!" that blinks.
                val hop = if (tick % 4 < 2) 0 else 1
                val top = 2 + hop
                DISK.forEachIndexed { y, row -> row.forEachIndexed { x, c -> when (c) { 'X' -> dot(x + 1, y + top, edge); 'O' -> dot(x + 1, y + top, body); 'G' -> dot(x + 1, y + top, grey); 'W' -> dot(x + 1, y + top, white) } } }
                dot(4, top + 5, dark); dot(4, top + 6, dark); dot(8, top + 5, dark); dot(8, top + 6, dark)
                dot(5, top + 8, dark); dot(6, top + 8, dark); dot(7, top + 8, dark); dot(5, top + 7, dark); dot(7, top + 7, dark)
                if (top == 2) for (x in listOf(3, 4, 7, 8)) dot(x, 12, grey)
                val need = Px.NeedFill.toArgb()
                if (tick % 4 < 3) { dot(0, 0, need); dot(0, 1, need); dot(0, 2, need); dot(0, 4, need) }
            }
        }
        view.contentDescription = if (waiting == 1) "PixelRelay: 1 save needs you" else "PixelRelay: $waiting saves need you"
        view.setOnClickListener {
            removePeek(context)
            runCatching { context.startActivity(android.content.Intent(context, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        view.setOnLongClickListener { wavedAway = true; removePeek(context); true }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            // Tucked a little off the edge, face still showing: there to be seen, not in the way.
            x = -(cell * 2).toInt()
        }
        view.translationX = cell * 12
        windows.addView(view, params)
        view.animate().translationX(0f).setDuration(260).start()
        peeking = view
        // A few seconds, and then he goes: he is back at the next reminder, until it is settled.
        main.postDelayed(leave, PEEK_MILLIS)
    }
}
