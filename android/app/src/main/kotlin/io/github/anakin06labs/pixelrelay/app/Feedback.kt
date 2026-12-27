package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast

/** What the app says in a line of Android's own. Nothing is put over other apps (PR-DISKO-2). */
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
}
