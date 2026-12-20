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
 * Disko's answer when an emulator opens (R45): at the screen's edge, over the emulator, once. He is one figure
 * with whatever he has to say, and he stays until he is sent away or the emulator is left. Up to date is
 * Disko and a check mark with no words; not everything in sync is Disko and the yellow mark. A newer save on the server is Disko naming the
 * game, or saying how many, with one button, "Load"; pressed, he asks once more with "Restart", and then the app closes the
 * emulator, puts the save in place and opens the emulator again, and he says the saves are loaded. Out of
 * reach is Disko and the waiting mark. He never takes the controller, leaves by himself, and a swipe towards
 * the edge sends him away at any time. He is never shown again while that emulator stays open.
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
                Engine.OpenAnswer.UpToDate -> Unit
            }
            return
        }
        when (answer) {
            Engine.OpenAnswer.UpToDate -> show(app, Mark.DONE, null, null, STAYS, found.emulator.id)
            // He is one figure that is there whenever an emulator is open, with whatever he has to say. He stays until he is
            // sent away or the emulator is left: nobody is waiting for him to appear, so he must not be gone before he is seen.
            Engine.OpenAnswer.Away -> show(app, Mark.PAUSED, null, null, STAYS, found.emulator.id)
            // Not everything is in sync: the yellow mark and nothing else. Why is in the app, which he opens when pressed.
            Engine.OpenAnswer.NotAll -> show(app, Mark.NOTE, null, null, STAYS, found.emulator.id)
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

    /** What a rehearsal shows, in turn: every answer he can give. */
    val REHEARSALS = listOf("Up to date", "Not everything is synced", "One newer save", "Many newer saves", "Server out of reach")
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
                0 -> show(app, Mark.DONE, null, null, STAYS, "retroarch")
                1 -> show(app, Mark.NOTE, null, null, STAYS, "retroarch")
                2 -> show(app, null, newer(listOf("Burnout Revenge")), "Load" to { load("ARMSX2") }, STAYS, "armsx2")
                3 -> show(app, null, newer(List(500) { "Game" }), "Load" to { load("RetroArch") }, STAYS, "retroarch")
                else -> show(app, Mark.PAUSED, null, null, STAYS, "retroarch")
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
        view?.let { old -> runCatching { (shownIn ?: app).getSystemService(WindowManager::class.java).removeViewImmediate(old) } }
        view = null; said = null; rehearsing = false
    }

    /** Puts him at the edge with a mark or words, and a button when there is something to press. There is only ever one of him. */
    private fun show(app: Context, mark: Mark?, words: String?, button: Pair<String, () -> Unit>?, millis: Long, opens: String? = null) {
        remove(app)
        val density = app.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val font = runCatching { app.resources.getFont(R.font.silkscreen_regular) }.getOrNull()
        val wrap = android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        val row = LinearLayout(app).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        if (words != null || mark != null) row.addView(
            LinearLayout(app).apply {
                // With nothing of its own to press, the whole of it opens the app, as Disko does.
                if (button == null && opens != null) setOnClickListener { remove(app); openApp(app, opens) }
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(12), dp(9), dp(12), dp(9))
                background = GradientDrawable().apply { setColor(0xFF101010.toInt()); setStroke(dp(3), if (button != null || mark == Mark.NOTE) Px.NeedFill.toArgb() else if (mark == Mark.PAUSED) 0xFF77777F.toInt() else Px.Accent.toArgb()) }
                if (mark != null) addView(Feedback.MarkView(app, mark, when (mark) { Mark.DONE -> 0xFFFFFFFF.toInt(); Mark.PAUSED -> 0xFFB4B4C0.toInt(); Mark.NOTE -> Px.NeedFill.toArgb(); else -> Px.Accent.toArgb() }))
                if (words != null) addView(
                    TextView(app).apply {
                        text = words.uppercase(); typeface = font; setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setTextColor(0xFFFFFFFF.toInt())
                        gravity = Gravity.CENTER_HORIZONTAL; maxWidth = (app.resources.displayMetrics.widthPixels * 0.45f).toInt()
                    },
                    LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = if (mark != null) dp(6) else 0 },
                )
                if (button != null) addView(
                    TextView(app).apply {
                        text = button.first.uppercase(); typeface = font; setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setTextColor(0xFF000000.toInt())
                        setPadding(dp(14), dp(8), dp(14), dp(8))
                        background = GradientDrawable().apply { setColor(Px.Accent.toArgb()); setStroke(dp(3), 0xFF000000.toInt()) }
                        contentDescription = button.first
                        setOnClickListener { button.second() }
                    },
                    LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(8) },
                )
            },
            LinearLayout.LayoutParams(wrap, wrap).apply { marginEnd = dp(6) },
        )
        // Sent away by this, or by a swipe: he is not wanted over a game by everyone, and that is theirs to say.
        row.addView(
            TextView(app).apply {
                text = "X"; typeface = font; setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setTextColor(0xFFB4B4C0.toInt()); gravity = Gravity.CENTER
                setPadding(dp(8), dp(6), dp(8), dp(6))
                background = GradientDrawable().apply { setColor(0xFF101010.toInt()); setStroke(dp(2), 0xFF77777F.toInt()) }
                contentDescription = "Dismiss"
                setOnClickListener { remove(app) }
            },
            0, LinearLayout.LayoutParams(wrap, wrap).apply { marginEnd = dp(6) },
        )
        row.addView(Face(app).apply {
            // Pressed, he opens the app at that emulator's games. Only where there is something to look at.
            if (opens != null) setOnClickListener {
                remove(app)
                openApp(app, opens)
            }
        })
        // Sent away with a swipe towards the edge he stands at: one movement, no small thing to hit.
        var from = 0f
        row.setOnTouchListener { touched, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { from = event.rawX; true }
                MotionEvent.ACTION_MOVE -> { touched.translationX = (event.rawX - from).coerceAtLeast(0f); true }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { if (event.rawX - from > dp(36)) remove(app) else touched.translationX = 0f; true }
                else -> false
            }
        }
        row.contentDescription = "PixelRelay: " + (words?.replace('\n', ' ') ?: when (mark) { Mark.DONE -> "your saves are up to date"; Mark.NOTE -> "not everything is synced"; else -> "your server cannot be reached" })
        val params = WindowManager.LayoutParams(
            wrap, wrap, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL; x = -dp(8) }
        runCatching {
            app.getSystemService(WindowManager::class.java).addView(row, params)
            row.translationX = dp(120).toFloat(); row.animate().translationX(0f).setDuration(220).start()
            view = row; shownIn = app; said = words ?: mark?.name
            if (millis > 0) leaving = Runnable { remove(app) }.also { main.postDelayed(it, millis) }
        }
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
