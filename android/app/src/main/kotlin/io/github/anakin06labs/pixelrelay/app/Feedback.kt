package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast

/** What Disko carries on his corner, as a nine by nine picture. */
enum class Mark(vararg val rows: String) {
    UP("....#....", "...###...", "..#####..", ".#######.", "...###...", "...###...", "...###...", "...###...", "........."),
    DOWN("...###...", "...###...", "...###...", "...###...", ".#######.", "..#####..", "...###...", "....#....", "........."),
    DONE(".........", ".......##", "......###", ".##..###.", ".######..", "..####...", "...##....", ".........", "........."),
    PAUSED(".........", ".##...##.", ".##...##.", ".##...##.", ".##...##.", ".##...##.", ".##...##.", ".........", "........."),
    WAIT(".........", ".........", ".........", "##.###.##", "##.###.##", "##.###.##", ".........", ".........", "........."),
    NOTE("...###...", "...###...", "...###...", "...###...", "...###...", ".........", "...###...", "...###...", "........."),
}

/** What the app says in a line of Android's own, and the marks Disko carries. Nothing is put over other apps (DISKO-2). */
object Feedback {
    private val main = Handler(Looper.getMainLooper())

    /** True while the app's own screens are showing. */
    @Volatile var appOnScreen = false

    /** Whether the app may appear over others: Disko over an open emulator needs it. */
    fun canShowPill(context: Context): Boolean = Settings.canDrawOverlays(context)

    /** What came of something the user has just asked for, when it could not be done. */
    fun show(context: Context, text: String) {
        val app = context.applicationContext
        // Android names the app beside the message by itself from version 12.
        val named = if (android.os.Build.VERSION.SDK_INT >= 31) text else "PixelRelay: $text"
        main.post { runCatching { Toast.makeText(app, named, Toast.LENGTH_LONG).show() } }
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
}
