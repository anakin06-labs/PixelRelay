package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb

/**
 * Disko's answer when an emulator opens (R45), at the screen's edge, over the emulator. He is one figure: Disko
 * with the mark on his corner, and his words opening beside him. Once he has answered, his words close, and he
 * shrinks to the edge and fades; he stays there until he is sent away, by dragging him onto the X that appears at
 * the bottom, or until the emulator is left. He can be dragged anywhere. While something needs the user, his
 * words stay open with their one button. A newer save is "Load", then "Restart": the app closes the emulator,
 * puts the save in place, opens it again, and he says the saves are loaded. He never takes the controller.
 * An emulator that starts syncing is said by him for a few seconds, and he leaves by himself (R104).
 */
object OpenDisko {
    private val main = Handler(Looper.getMainLooper())
    private var view: android.view.View? = null
    private var shownIn: Context? = null
    private var leaving: Runnable? = null

    /** The emulator he has just restarted: its opening again is his doing, and is not answered a second time. */
    @Volatile private var quietFor: String? = null
    @Volatile private var quietUntil = 0L

    /** What he last said, for checks: the words, or the mark's name when there were none. Null when nothing is shown. */
    @Volatile var said: String? = null
        private set

    private const val ASKING_MILLIS = 12_000L
    /** How long his words stay open before he shrinks to the edge, when nothing needs the user. */
    private const val WORDS_MILLIS = 4_500L
    /** How long he says that an emulator started syncing, before he leaves by himself (R104). */
    private const val NEWS_MILLIS = 5_000L
    /** For what stays until it is sent away. */
    private const val STAYS = 0L

    /** An emulator has come to the front. Asked off the main thread: it looks at the server. */
    fun opened(context: Context, engine: Engine, found: InstalledEmulator) {
        if (found.packageName == quietFor && System.currentTimeMillis() < quietUntil) return
        val answer = engine.atOpen(found) ?: return
        val app = context.applicationContext
        main.post { say(app, engine, found, answer) }
    }

    /** The emulator was left: he has nothing more to say about it. */
    fun left(context: Context) { val app = context.applicationContext; main.post { if (said != LOADING && !rehearsing) remove(app) } }
    private var rehearsing = false

    private const val LOADING = "Loading your save"

    private fun say(app: Context, engine: Engine, found: InstalledEmulator, answer: Engine.OpenAnswer) {
        if (!Feedback.canShowPill(app)) {
            // Where the app may not appear over others, the same answer is Android's own message (R77). Up to date is not worth one.
            when (answer) {
                is Engine.OpenAnswer.Newer -> android.widget.Toast.makeText(app, "Newer save for ${named(answer.games)}. Close ${found.label} to load it.", android.widget.Toast.LENGTH_LONG).show()
                Engine.OpenAnswer.Away -> android.widget.Toast.makeText(app, "Your server cannot be reached. Your saves may not be the latest.", android.widget.Toast.LENGTH_LONG).show()
                Engine.OpenAnswer.NotAll -> android.widget.Toast.makeText(app, "Not everything of ${found.label} is synced. Open PixelRelay.", android.widget.Toast.LENGTH_LONG).show()
                Engine.OpenAnswer.FirstSave -> android.widget.Toast.makeText(app, "Save once in ${found.label}, and PixelRelay syncs its saves from then on.", android.widget.Toast.LENGTH_LONG).show()
                Engine.OpenAnswer.UpToDate -> Unit
            }
            return
        }
        when (answer) {
            Engine.OpenAnswer.UpToDate -> show(app, Mark.DONE, "Saves up to date", null, STAYS, found.emulator.id)
            // Not known yet where it saves: one save starts it. No mark: nothing is wrong, and nothing is synced yet (R71).
            Engine.OpenAnswer.FirstSave -> show(app, null, "Save once\nand I've got it", null, STAYS, found.emulator.id)
            // He is one figure that is there whenever an emulator is open, with whatever he has to say. He stays until he is
            // sent away or the emulator is left: nobody is waiting for him to appear, so he must not be gone before he is seen.
            Engine.OpenAnswer.Away -> show(app, Mark.PAUSED, "Server out of reach", null, STAYS, found.emulator.id)
            // Not everything is in sync: the yellow mark. Why is in the app, which he opens when pressed.
            Engine.OpenAnswer.NotAll -> show(app, Mark.NOTE, "Not all synced", null, STAYS, found.emulator.id)
            is Engine.OpenAnswer.Newer ->
                // However many games it is, he never lists them, and there is one thing to press: he says the game, or how
                // many, and "Load" deals with them all. Pressing Disko himself opens the app at that emulator, where a list belongs.
                if (engine.canRestart()) show(app, null, newer(answer.games), "Load" to { confirm(app, engine, found) }, STAYS, found.emulator.id)
                else show(app, Mark.NOTE, newer(answer.games) + "\nClose ${found.label} to load", null, STAYS, found.emulator.id)
        }
    }

    private fun newer(games: List<String>) = if (games.size == 1) "Newer save\n" + shortTitle(games.single()) else "Newer saves\n${games.size} games"
    private fun named(games: List<String>) = if (games.size == 1) shortTitle(games.single()) else "${games.size} games"

    private fun confirm(app: Context, engine: Engine, found: InstalledEmulator) =
        show(app, null, "Restart ${found.label}?", "Restart" to { restart(app, engine, found) }, STAYS, found.emulator.id)

    private fun restart(app: Context, engine: Engine, found: InstalledEmulator) {
        show(app, Mark.DOWN, LOADING, null, 90_000)
        quietFor = found.packageName; quietUntil = System.currentTimeMillis() + 120_000
        kotlin.concurrent.thread(name = "pixelrelay-restart") {
            val loaded = runCatching { engine.restartToLoad(found) }.getOrDefault(false)
            quietUntil = System.currentTimeMillis() + 20_000
            main.post {
                if (loaded) show(app, Mark.DONE, "Saves loaded", null, STAYS, found.emulator.id)
                else show(app, Mark.NOTE, "Not loaded\nClose ${found.label} and it will load", null, STAYS, found.emulator.id)
            }
        }
    }

    /** An emulator started syncing: said for a few seconds, and then he leaves by himself (R104). */
    fun wentLive(context: Context, names: List<String>) {
        if (names.isEmpty()) return
        val app = context.applicationContext
        if (!Feedback.canShowPill(app)) return
        val who = if (names.size == 1) names.single() else "${names.size} emulators"
        main.post { if (view == null) show(app, Mark.DONE, "Got $who!\nIts saves sync now", null, NEWS_MILLIS) }
    }

    /** What a rehearsal shows, in turn: every answer he can give. */
    val REHEARSALS = listOf("Up to date", "Not everything is synced", "One newer save", "Many newer saves", "Server out of reach", "Save once", "Started syncing")
    private var rehearsed = -1

    /**
     * Test builds only: shows the next of his answers over whatever is on the screen, as he would look when an
     * emulator opens, so it can be looked at without arranging a newer save. The buttons go through their steps and
     * change nothing: no emulator is closed, and no save is moved. Returns what was shown.
     */
    fun rehearse(context: Context): String {
        val app = context.applicationContext
        rehearsed = (rehearsed + 1) % REHEARSALS.size
        val kind = REHEARSALS[rehearsed]
        fun load(emulator: String) = show(app, null, "Restart $emulator?", "Restart" to {
            show(app, Mark.DOWN, LOADING, null, 4_000)
            main.postDelayed({ rehearsing = true; show(app, Mark.DONE, "Saves loaded", null, STAYS, emulator.lowercase()) }, 2_500)
        }, STAYS)
        main.post {
            when (rehearsed) {
                0 -> show(app, Mark.DONE, "Saves up to date", null, STAYS, "retroarch")
                1 -> show(app, Mark.NOTE, "Not all synced", null, STAYS, "retroarch")
                2 -> show(app, null, newer(listOf("Burnout Revenge")), "Load" to { load("ARMSX2") }, STAYS, "armsx2")
                3 -> show(app, null, newer(List(500) { "Game" }), "Load" to { load("RetroArch") }, STAYS, "retroarch")
                4 -> show(app, Mark.PAUSED, "Server out of reach", null, STAYS, "retroarch")
                5 -> show(app, null, "Save once\nand I've got it", null, STAYS, "ppsspp")
                else -> show(app, Mark.DONE, "Got PPSSPP!\nIts saves sync now", null, NEWS_MILLIS)
            }
            rehearsing = true
        }
        return kind
    }

    /** Opens the app at one emulator's games. */
    private fun openApp(app: Context, emulatorId: String) {
        runCatching { app.startActivity(android.content.Intent(app, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("open", "emu|$emulatorId")) }
    }

    private fun remove(app: Context) {
        leaving?.let(main::removeCallbacks); leaving = null
        shrinking?.let(main::removeCallbacks); shrinking = null
        val windows = (shownIn ?: app).getSystemService(WindowManager::class.java)
        view?.let { old -> runCatching { windows.removeViewImmediate(old) } }
        target?.let { old -> runCatching { windows.removeViewImmediate(old) } }
        view = null; target = null; said = null; rehearsing = false
    }

    private var shrinking: Runnable? = null
    /** The X he is dropped on to send him away: shown only while he is being dragged. */
    private var target: android.view.View? = null

    /**
     * Puts him at the edge: Disko with [mark] on his corner, [words] opening beside him, and a button when there is
     * something to press. There is only ever one of him. With nothing to press, his words close after a moment and
     * he shrinks to the edge and fades, still there. [millis] above zero: he leaves by himself after that long.
     */
    private fun show(app: Context, mark: Mark?, words: String?, button: Pair<String, () -> Unit>?, millis: Long, opens: String? = null) {
        remove(app)
        val windows = app.getSystemService(WindowManager::class.java)
        val density = app.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val font = runCatching { app.resources.getFont(R.font.silkscreen_regular) }.getOrNull()
        val wrap = android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        val row = LinearLayout(app).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        // His words, in one pill that opens from him: no box of its own beside him.
        val pill = if (words == null && button == null) null else LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(14), dp(9), dp(14), dp(9))
            background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(0xFFF2EBE4.toInt()); setStroke(dp(3), 0xFF000000.toInt()) }
            if (words != null) addView(TextView(app).apply {
                text = words.uppercase(); typeface = font; setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setTextColor(0xFF111111.toInt())
                gravity = Gravity.CENTER_HORIZONTAL; maxWidth = (app.resources.displayMetrics.widthPixels * 0.42f).toInt()
            })
            if (button != null) addView(
                TextView(app).apply {
                    text = button.first.uppercase(); typeface = font; setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setTextColor(0xFF000000.toInt())
                    setPadding(dp(14), dp(8), dp(14), dp(8))
                    background = GradientDrawable().apply { setColor(Px.Accent.toArgb()); setStroke(dp(3), 0xFF000000.toInt()) }
                    contentDescription = button.first
                    setOnClickListener { button.second() }
                },
                LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = if (words != null) dp(8) else 0 },
            )
        }
        if (pill != null) row.addView(pill, LinearLayout.LayoutParams(wrap, wrap).apply { marginEnd = dp(8) })
        // Disko, with the mark on his corner: one figure.
        val face = Face(app)
        val figure = android.widget.FrameLayout(app).apply {
            setPadding(0, dp(14), dp(14), 0)
            addView(face)
            if (mark != null) addView(
                Feedback.MarkView(app, mark, when (mark) { Mark.DONE -> 0xFFFFFFFF.toInt(); Mark.PAUSED -> 0xFFB4B4C0.toInt(); Mark.NOTE -> Px.NeedFill.toArgb(); else -> Px.Accent.toArgb() }).apply {
                    background = GradientDrawable().apply { setColor(0xFF101010.toInt()); setStroke(dp(2), 0xFF000000.toInt()) }
                    setPadding(dp(4), dp(4), dp(4), dp(4))
                },
                // In the corner the figure leaves for it: drawn whole, over the corner of his face.
                android.widget.FrameLayout.LayoutParams(wrap, wrap, Gravity.TOP or Gravity.END),
            )
        }
        row.addView(figure)
        row.contentDescription = "PixelRelay: " + (words?.replace('\n', ' ') ?: when (mark) { Mark.DONE -> "your saves are up to date"; Mark.NOTE -> "not everything is synced"; else -> "your server cannot be reached" })
        val params = WindowManager.LayoutParams(
            wrap, wrap, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL; x = dp(8) }

        // Dragged anywhere by Disko; dropped on the X at the bottom, he is sent away. A press without a drag opens the app.
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var dragged = false
        val screen = app.resources.displayMetrics
        fun overTarget(x: Float, y: Float) = y > screen.heightPixels - dp(130) && kotlin.math.abs(x - screen.widthPixels / 2f) < dp(90)
        figure.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = event.rawX; downY = event.rawY; startX = params.x; startY = params.y; dragged = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX; val dy = event.rawY - downY
                    if (!dragged && kotlin.math.hypot(dx, dy) > dp(10)) { dragged = true; wake(row); showTarget(app, windows, font, dp(72), dp(28)) }
                    if (dragged) {
                        params.x = (startX - dx).toInt(); params.y = (startY + dy).toInt()
                        runCatching { windows.updateViewLayout(row, params) }
                        target?.alpha = if (overTarget(event.rawX, event.rawY)) 1f else 0.6f
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragged) {
                        target?.let { old -> runCatching { windows.removeViewImmediate(old) }; target = null }
                        if (overTarget(event.rawX, event.rawY)) remove(app)
                    } else if (opens != null && event.actionMasked == MotionEvent.ACTION_UP) { remove(app); openApp(app, opens) }
                    else wake(row)
                    true
                }
                else -> false
            }
        }
        runCatching {
            windows.addView(row, params)
            row.translationX = dp(120).toFloat(); row.animate().translationX(0f).setDuration(220).start()
            view = row; shownIn = app; said = words ?: mark?.name
            if (millis > 0) leaving = Runnable { remove(app) }.also { main.postDelayed(it, millis) }
            // Nothing to press: his words close after a moment, and he shrinks to the edge and fades, still there.
            else if (button == null) shrinkSoon(row)
        }
    }

    /** His words close, and he shrinks to the edge and fades. Pressed or dragged, he comes back to full size. */
    private fun shrinkSoon(row: android.view.ViewGroup) {
        shrinking?.let(main::removeCallbacks)
        shrinking = Runnable {
            if (row.childCount > 1) row.getChildAt(0).visibility = android.view.View.GONE
            // Smaller and fainter where he stands, at the edge: still there, whole, and out of the way.
            row.post {
                row.pivotX = row.width.toFloat(); row.pivotY = row.height / 2f
                row.animate().scaleX(0.7f).scaleY(0.7f).alpha(0.5f).translationX(0f).setDuration(300).start()
            }
        }.also { main.postDelayed(it, WORDS_MILLIS) }
    }

    private fun wake(row: android.view.ViewGroup) {
        shrinking?.let(main::removeCallbacks); shrinking = null
        row.animate().scaleX(1f).scaleY(1f).alpha(1f).translationX(0f).setDuration(150).start()
    }

    private fun showTarget(app: Context, windows: WindowManager, font: android.graphics.Typeface?, size: Int, lift: Int) {
        if (target != null) return
        val x = TextView(app).apply {
            text = "X"; typeface = font; setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f); setTextColor(0xFFFFFFFF.toInt()); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xCC000000.toInt()); setStroke(lift / 7, 0xFFFFFFFF.toInt()) }
            alpha = 0.6f; contentDescription = "Send Disko away"
        }
        val params = WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; y = lift }
        runCatching { windows.addView(x, params); target = x }
    }

    /** The disk with his face, as in the app, standing still. */
    private class Face(context: Context) : android.view.View(context) {
        private val cell = 5 * context.resources.displayMetrics.density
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
