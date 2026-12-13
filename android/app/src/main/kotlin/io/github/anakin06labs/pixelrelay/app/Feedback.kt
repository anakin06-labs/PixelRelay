package io.github.anakin06labs.pixelrelay.app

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

/**
 * The brief word the app says when it has synced while the user is somewhere else, for example just
 * after closing a game. With "display over other apps" allowed it is a small pill at the top of the
 * screen for a couple of seconds; without it, an ordinary Android toast. It never takes focus, never
 * needs a tap, and is not shown while a game is on screen.
 */
object Feedback {
    private val main = Handler(Looper.getMainLooper())

    /** True while the app's own screens are showing; the pill would only repeat what they say. */
    @Volatile var appOnScreen = false

    fun canShowPill(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun show(context: Context, text: String, attention: Boolean = false, evenOverGame: Boolean = false) {
        if (appOnScreen) return
        val app = context.applicationContext
        main.post {
            if (canShowPill(app)) runCatching { pill(app, text, attention) }.onFailure { toast(app, text) }
            else toast(app, text)
        }
    }

    private fun toast(context: Context, text: String) {
        runCatching { Toast.makeText(context, "PixelRelay: $text", Toast.LENGTH_SHORT).show() }
    }

    private fun pill(context: Context, text: String, attention: Boolean) {
        val windows = context.getSystemService(WindowManager::class.java)
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val orange = 0xFFFF7A00.toInt()
        val view = TextView(context).apply {
            this.text = text.uppercase()
            typeface = context.resources.getFont(R.font.silkscreen_regular)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(if (attention) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
            setPadding(dp(14), dp(8), dp(14), dp(8))
            // Square corners and a solid border, to match the app.
            background = GradientDrawable().apply {
                setColor(if (attention) orange else 0xFF1A1A1A.toInt())
                setStroke(dp(3), if (attention) 0xFF000000.toInt() else orange)
            }
            alpha = 0f
            translationY = -dp(24).toFloat()
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(28)
        }
        windows.addView(view, params)
        view.animate().alpha(1f).translationY(0f).setDuration(180).start()
        main.postDelayed({
            view.animate().alpha(0f).translationY(-dp(24).toFloat()).setDuration(220)
                .withEndAction { runCatching { windows.removeView(view) } }.start()
        }, 2_400)
    }

    // ---- the mascot, peeking in from the edge of the screen ----

    private var peeking: android.view.View? = null
    private var peekingFor = 0
    /** The count the user waved away, so the mascot does not come straight back for the same thing. */
    private var wavedAway = -1

    /**
     * Shows the mascot tucked against the right edge of the screen, over whatever the user is doing,
     * for as long as [waiting] saves want a decision. This is for the user who is not in the app and is
     * not reading notifications: it is small, it never takes focus, a tap opens the app at what needs
     * them, and a long press sends it away until something else comes up. It needs "display over other
     * apps"; without that permission nothing is shown. It is not shown over a game.
     */
    fun peek(context: Context, waiting: Int, overGame: Boolean) {
        val app = context.applicationContext
        lastWaiting = waiting
        main.post {
            if (waiting != wavedAway) wavedAway = -1
            val wanted = waiting > 0 && !appOnScreen && !overGame && wavedAway == -1 && canShowPill(app)
            if (!wanted) { removePeek(app); return@post }
            if (peeking != null && peekingFor == waiting) return@post
            removePeek(app)
            runCatching { addPeek(app, waiting) }
        }
    }

    @Volatile private var lastWaiting = 0
    val waitingNow: Int get() = lastWaiting

    /** Looks again with what was last known: for when the app leaves the screen, or a game may have been opened. */
    fun peekAgain(context: Context, overGame: Boolean) = peek(context, lastWaiting, overGame)

    fun hidePeek(context: Context) { val app = context.applicationContext; main.post { removePeek(app) } }

    private fun removePeek(context: Context) {
        peeking?.let { view -> runCatching { context.getSystemService(WindowManager::class.java).removeView(view) } }
        peeking = null
    }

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
                val edge = 0xFF000000.toInt(); val orange = 0xFFFF7A00.toInt(); val grey = 0xFF9A9A9A.toInt(); val white = 0xFFFFFFFF.toInt(); val dark = 0xFF2A2A2A.toInt()
                // The same disk as in the app, in its "needs you" pose: a hop every other beat, and an orange "!" that blinks.
                val top = 2 + if (tick % 4 < 2) 0 else 1
                DISK.forEachIndexed { y, row -> row.forEachIndexed { x, c -> when (c) { 'X' -> dot(x + 1, y + top, edge); 'O' -> dot(x + 1, y + top, orange); 'G' -> dot(x + 1, y + top, grey); 'W' -> dot(x + 1, y + top, white) } } }
                dot(4, top + 5, dark); dot(4, top + 6, dark); dot(8, top + 5, dark); dot(8, top + 6, dark)
                dot(5, top + 8, dark); dot(6, top + 8, dark); dot(7, top + 8, dark); dot(5, top + 7, dark); dot(7, top + 7, dark)
                if (top == 2) for (x in listOf(3, 4, 7, 8)) dot(x, 12, grey)
                if (tick % 4 < 3) { dot(0, 0, orange); dot(0, 1, orange); dot(0, 2, orange); dot(0, 4, orange) }
            }
        }
        view.contentDescription = if (waiting == 1) "PixelRelay: 1 save needs you" else "PixelRelay: $waiting saves need you"
        view.setOnClickListener {
            removePeek(context)
            runCatching { context.startActivity(android.content.Intent(context, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        view.setOnLongClickListener { wavedAway = waiting; removePeek(context); true }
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
        peekingFor = waiting
    }
}
