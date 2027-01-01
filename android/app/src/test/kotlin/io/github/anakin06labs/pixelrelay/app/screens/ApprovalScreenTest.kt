package io.github.anakin06labs.pixelrelay.app.screens

import io.github.anakin06labs.pixelrelay.app.Alone
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import io.github.anakin06labs.pixelrelay.app.LocalWeb
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The page that shows the code to approve: with a phone that scans it, or on the handheld itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ApprovalScreenTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)
    private val server = "http://192.0.2.20:8080"
    private val pending = 400 to """{"detail":"authorization_pending"}"""
    private val answer = AtomicReference(pending)

    @After fun close() { RuntimeEnvironment.setFontScale(1f); stage.close() }

    private fun approval(code: String) = "$server/pair/device?user_code=$code"

    /** The page with [code] on it, as a step of setup or opened from Settings. */
    private fun open(size: Size, light: Boolean, setup: Boolean, code: String = "WXYZ-2468") {
        stage.engine.store.setupDone = !setup
        stage.engine.store.setText("setup:code", listOf(server, "device", code, approval(code), System.currentTimeMillis() + 600_000, 5).joinToString("\n"))
        if (setup) stage.open("home", size, light) { putExtra("setupPage", 2) } else stage.open("server", size, light)
        stage.settle(1_500)
    }

    private fun onPage(act: () -> Unit) = LocalWeb { _, address, _ -> if (address.endsWith("/api/auth/device/token")) answer.get() else 404 to "" }.forEveryAddress().use {
        stage.setUp(); stage.engine.disconnect(); act()
    }

    private val qr get() = stage.things().firstOrNull { it.described == "QR code" }

    /** What a phone reads from the picture of the whole page, or null. */
    private fun read(shot: Bitmap): String? {
        val pixels = IntArray(shot.width * shot.height).also { shot.getPixels(it, 0, shot.width, 0, 0, shot.width, shot.height) }
        return runCatching { QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(shot.width, shot.height, pixels)))).text }.getOrNull()
    }

    /** White all the way round the code, but for its rounded corners. */
    private fun quiet(shot: Bitmap, at: Rect): Boolean {
        val margin = (at.width * 0.05f).toInt(); val corner = (at.width * 0.1f).toInt()
        val left = at.left.toInt() + 1; val right = at.right.toInt() - 2; val top = at.top.toInt() + 1; val bottom = at.bottom.toInt() - 2
        return (corner..(right - left - corner)).all { along -> (0 until margin).all { deep -> listOf(left + along to top + deep, left + along to bottom - deep, left + deep to top + along, right - deep to top + along).all { (x, y) -> shot.getPixel(x, y) == Color.WHITE } } }
    }

    private val words = listOf("Server", "192.0.2.20:8080", "Approve this code", "Sign in to RomM and approve", "Open here", "Scan with your phone", "Same Wi-Fi · VPN off", "Waiting for approval", "Approve this code.")

    @Test
    fun `the page of the code is whole on both screens, in both themes, in setup and from Settings, also with larger text and without the server`() = onPage {
        val wrong = mutableListOf<String>()
        for (text in listOf(1f, 1.3f)) for (size in Size.entries) for (light in listOf(false, true)) for (setup in listOf(true, false)) {
            // With larger text the widest code there is, too.
            val code = if (text > 1f) "WMWM-WMWM" else "WXYZ-2468"
            RuntimeEnvironment.setFontScale(text); answer.set(pending); open(size, light, setup, code)
            val how = "$size light=$light x$text ${if (setup) "setup" else "Settings"}"; val name = (if (setup) "approve-setup" else "approve") + if (text > 1f) "-x$text" else ""
            fun look(state: String, want: List<String>) {
                val whole = stage.words().filter { it.seen.height >= it.bounds.height - 1 && it.seen.width >= it.bounds.width - 1 }.map { it.text }
                for (one in want) if (one !in whole) wrong += "$how, $state: '$one' is not to be seen whole in $whole"
                if (stage.highlighted()?.name != "Open here") wrong += "$how, $state: the highlight is on ${stage.highlighted()?.name}"
                if (setup && stage.thing("Next").dimmed.not()) wrong += "$how, $state: Next is lit"
                wrong += LayoutChecks.all(stage).map { "$how, $state: $it" }
            }
            stage.picture(name); look("waiting", words + code + if (setup) "ROMM SERVER" else "SERVER")
            val lost = "Connection to the server lost."
            answer.set(502 to ""); var most = 30; while (most-- > 0 && stage.words().none { it.text == lost }) { stage.step(1_000); Thread.sleep(30) }
            stage.settle(400); stage.picture("$name-lost"); look("server gone", words + code + lost)
        }
        assertTrue(wrong.isEmpty(), wrong.distinct().joinToString("\n"))
    }

    @Test
    fun `the QR code read back from the page is the address Open here opens, on both screens and in both themes, large and with a white margin`() = onPage {
        val wrong = mutableListOf<String>()
        for (size in Size.entries) for (light in listOf(false, true)) for (setup in listOf(true, false)) {
            open(size, light, setup); val how = "$size light=$light ${if (setup) "setup" else "Settings"}"
            val shot = stage.drawn(); val at = qr?.bounds
            if (read(shot) != approval("WXYZ-2468")) wrong += "$how: read as ${read(shot)}"
            if (at == null) { wrong += "$how: no QR code"; continue }
            if (minOf(at.width, at.height) < 110 * stage.density) wrong += "$how: ${at.width / stage.density} dp wide"
            if (!quiet(shot, at)) wrong += "$how: no white margin round it"
            while (shadowOf(stage.activity).nextStartedActivity != null) Unit
            stage.press(Key.A); val opened = shadowOf(stage.activity).nextStartedActivity
            if (opened?.action != Intent.ACTION_VIEW || opened.dataString != approval("WXYZ-2468")) wrong += "$how: Open here opened ${opened?.dataString}"
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    @Test
    fun `a code that was refused or ran out has its own row with Try again, and no QR code`() = onPage {
        for ((detail, said) in listOf("access_denied" to "Code refused", "expired_token" to "Code expired")) for (size in Size.entries) {
            answer.set(pending); open(size, light = false, setup = true); assertTrue(qr != null, stage.describe())
            answer.set(400 to """{"detail":"$detail"}"""); var most = 30; while (most-- > 0 && stage.words().none { it.text == said }) { stage.step(1_000); Thread.sleep(30) }
            stage.settle(600); stage.picture("approve-" + said.substringAfter(' ')); val words = stage.words().map { it.text }
            assertTrue(said in words && "Try again" in words, stage.describe()); assertEquals(null, read(stage.drawn())); assertEquals(null, qr)
            for (gone in listOf("WXYZ-2468", "Open here", "Scan with your phone", "Waiting for approval")) assertTrue(gone !in words, "$said: '$gone' is still there")
            assertEquals(emptyList(), LayoutChecks.all(stage))
        }
    }
}
