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
}
