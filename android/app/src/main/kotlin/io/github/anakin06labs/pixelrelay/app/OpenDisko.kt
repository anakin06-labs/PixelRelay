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
 * Disko's answer when an emulator opens (R45): at the screen's edge, over the emulator, once. Up to date is
 * Disko and a check mark with no words, gone in two seconds. A newer save on the server is Disko naming the
 * game with one button, "Load it"; pressed, he asks once more with "Restart", and then the app closes the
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

    private const val UP_TO_DATE_MILLIS = 2_000L
    private const val AWAY_MILLIS = 3_000L
    private const val ASKING_MILLIS = 12_000L
    /** More newer saves than this are loaded from the app's own pages, not from the edge of the screen. */
    const val MANY = 5

    /** An emulator has come to the front. Asked off the main thread: it looks at the server. */
    fun opened(context: Context, engine: Engine, found: InstalledEmulator) {
        if (found.packageName == quietFor && System.currentTimeMillis() < quietUntil) return
        val answer = engine.atOpen(found) ?: return
        val app = context.applicationContext
        main.post { say(app, engine, found, answer) }
    }

    /** The emulator was left: he has nothing more to say about it. */
    fun left(context: Context) { val app = context.applicationContext; main.post { if (said != LOADING) remove(app) } }

    private const val LOADING = "Loading your save"

    private fun say(app: Context, engine: Engine, found: InstalledEmulator, answer: Engine.OpenAnswer) {
        if (!Feedback.canShowPill(app)) {
            // Where the app may not appear over others, the same answer is Android's own message (R77). Up to date is not worth one.
            when (answer) {
                is Engine.OpenAnswer.Newer -> android.widget.Toast.makeText(app, "Newer save for ${named(answer.games)}. Close ${found.label} to load it.", android.widget.Toast.LENGTH_LONG).show()
                Engine.OpenAnswer.Away -> android.widget.Toast.makeText(app, "Your server cannot be reached. Your saves may not be the latest.", android.widget.Toast.LENGTH_LONG).show()
                Engine.OpenAnswer.UpToDate -> Unit
            }
            return
        }
        when (answer) {
            Engine.OpenAnswer.UpToDate -> show(app, Mark.DONE, null, null, UP_TO_DATE_MILLIS)
            Engine.OpenAnswer.Away -> show(app, Mark.PAUSED, null, null, AWAY_MILLIS)
            is Engine.OpenAnswer.Newer ->
                // However many games it is, he never lists them: he says how many, and one press deals with them all.
                // Pressing Disko himself opens the app at that emulator, where a list belongs.
                // Many at once (a device being set up, for one) take minutes, and may hold some that need a decision: that
                // belongs on the app's own pages, not in a bubble over an emulator. So the one button opens the app there.
                if (answer.games.size > MANY) show(app, null, newer(answer.games), "Open PixelRelay" to { remove(app); openApp(app, found.emulator.id) }, ASKING_MILLIS, found.emulator.id)
                else if (engine.canRestart()) show(app, null, newer(answer.games), (if (answer.games.size == 1) "Load it" else "Load them") to { confirm(app, engine, found) }, ASKING_MILLIS, found.emulator.id)
                else show(app, Mark.NOTE, newer(answer.games) + "\nClose ${found.label} to load " + (if (answer.games.size == 1) "it" else "them"), null, ASKING_MILLIS, found.emulator.id)
        }
    }

    private fun newer(games: List<String>) = if (games.size == 1) "Newer save\n" + shortTitle(games.single()) else "Newer saves\n${games.size} games"
    private fun named(games: List<String>) = if (games.size == 1) shortTitle(games.single()) else "${games.size} games"

    private fun confirm(app: Context, engine: Engine, found: InstalledEmulator) =
        show(app, null, "Restart ${found.label}?", "Restart" to { restart(app, engine, found) }, ASKING_MILLIS)

    private fun restart(app: Context, engine: Engine, found: InstalledEmulator) {
        show(app, Mark.DOWN, LOADING, null, 90_000)
        quietFor = found.packageName; quietUntil = System.currentTimeMillis() + 120_000
        kotlin.concurrent.thread(name = "pixelrelay-restart") {
            val loaded = runCatching { engine.restartToLoad(found) }.getOrDefault(false)
            quietUntil = System.currentTimeMillis() + 20_000
            main.post {
                if (loaded) show(app, Mark.DONE, "Saves loaded", null, 2_500)
                else show(app, Mark.NOTE, "Not loaded\nClose ${found.label} and it will load", null, 6_000)
            }
        }
    }

    /** What a rehearsal shows, in turn: every answer he can give. */
    val REHEARSALS = listOf("Up to date", "One newer save", "A few newer saves", "Many newer saves", "Server out of reach")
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
            main.postDelayed({ show(app, Mark.DONE, "Saves loaded", null, 2_500) }, 2_500)
        }, ASKING_MILLIS)
        main.post {
            when (rehearsed) {
                0 -> show(app, Mark.DONE, null, null, UP_TO_DATE_MILLIS)
                1 -> show(app, null, newer(listOf("Burnout Revenge")), "Load it" to { load("ARMSX2") }, ASKING_MILLIS)
                2 -> show(app, null, newer(List(4) { "Game" }), "Load them" to { load("RetroArch") }, ASKING_MILLIS)
                3 -> show(app, null, newer(List(500) { "Game" }), "Open PixelRelay" to { remove(app) }, ASKING_MILLIS)
                else -> show(app, Mark.PAUSED, null, null, AWAY_MILLIS)
            }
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
        view = null; said = null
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
        row.contentDescription = "PixelRelay: " + (words?.replace('\n', ' ') ?: if (mark == Mark.DONE) "your saves are up to date" else "your server cannot be reached")
        val params = WindowManager.LayoutParams(
            wrap, wrap, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL; x = -dp(8) }
        runCatching {
            app.getSystemService(WindowManager::class.java).addView(row, params)
            row.translationX = dp(120).toFloat(); row.animate().translationX(0f).setDuration(220).start()
            view = row; shownIn = app; said = words ?: mark?.name
            leaving = Runnable { remove(app) }.also { main.postDelayed(it, millis) }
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
