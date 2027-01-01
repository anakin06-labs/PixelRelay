package io.github.anakin06labs.pixelrelay.app

import android.app.Notification
import android.app.NotificationManager
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import org.junit.Rule
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The pairing code of Unlock, typed in the app's notification, when it is not the right one (PR-SETUP-2). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PairingAgainTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    private val app = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val service = Robolectric.buildService(PairingService::class.java).create()

    /** Android's own side: where its code is open, and what a pairing comes to. */
    private class Way : DeviceWay {
        @Volatile var open: Int? = 38_000
        @Volatile var comesTo: () -> Unit = { throw java.io.IOException("Could not exchange peer info.") }
        override fun port(context: Context): Int? = null
        override fun pairingPort(context: Context) = open
        override fun shell(port: Int, command: String, connectMillis: Int, answerMillis: Int) = ""
        override fun pair(port: Int, code: String) = comesTo()
        override fun pause(millis: Long) = Unit
        override fun onWifi(context: Context) = true
    }
    private val way = Way().also { ProtectedAccess.wayForTest = it }

    @After fun over() { PairingService::class.java.let { service.get().onStartCommand(Intent().setAction("io.github.anakin06labs.pixelrelay.PAIR_CANCEL"), 0, 9) }; ProtectedAccess.wayForTest = null }

    private fun until(what: String, so: () -> Boolean) { val end = System.currentTimeMillis() + 10_000; while (!so()) { check(System.currentTimeMillis() < end) { "$what: " + said() }; Thread.sleep(20) } }
    /** The one notification. A new one comes up before the one it takes the place of is taken away: while there are two, the second of them is waited for to go. */
    private fun note(): android.service.notification.StatusBarNotification {
        val end = System.currentTimeMillis() + 10_000
        while (true) { val up = manager.activeNotifications; if (up.size == 1) return up[0]; check(System.currentTimeMillis() < end) { "there is not one notification, but ${up.size}: " + said() }; Thread.sleep(20) }
    }
    private fun said() = manager.activeNotifications.map { it.notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString() }
    private fun fields() = note().notification.actions.orEmpty().count { !it.remoteInputs.isNullOrEmpty() }
    private fun type(code: String) {
        val intent = Intent(app, PairingService::class.java).setAction("io.github.anakin06labs.pixelrelay.PAIR_CODE")
        RemoteInput.addResultsToIntent(arrayOf(RemoteInput.Builder("code").build()), intent, Bundle().apply { putCharSequence("code", code) })
        service.get().onStartCommand(intent, 0, 2)
    }

    @Test
    fun `a wrong code is told where it was typed, and the field is offered again by itself, now and with Android's next code`() {
        service.get().onStartCommand(null, 0, 1); val first = note().id
        type("111111"); until("the wrong code is told") { said() == listOf("Wrong code \u00b7 Try again") }
        // A new notification comes up by itself; an update of the one that is there stays in the shade.
        val second = note().id; assertTrue(second != first, "only the old one was changed"); assertEquals(1, fields())
        // Android closes its code after a wrong one, and opens another at another place.
        way.open = null; Thread.sleep(600); assertEquals(second, note().id)
        way.open = 38_111; until("it comes up with the next code") { note().id != second }; assertEquals(1, fields())
        // Typed while none is open: it is asked for, and the field stays.
        way.open = null; type("222222"); until("the next code is asked for") { said() == listOf("Open the pairing code, then try again") }; assertEquals(1, fields())
        // Five digits cannot be the code.
        type("12345"); until("a code that is too short is told") { said() == listOf("Wrong code \u00b7 Try again") }
    }

    @Test
    fun `nothing but an answer that cannot be read is called a wrong code`() {
        service.get().onStartCommand(null, 0, 1); val first = note().id
        for (other in listOf(java.net.ConnectException("Connection refused"), java.net.SocketTimeoutException("timeout"), java.io.EOFException(), java.io.IOException("Exchanging message wasn't successful."), javax.net.ssl.SSLException("closed"))) {
            var tried = false; way.comesTo = { tried = true; throw other }
            type("111111"); until("$other") { tried && said() == listOf("Type the 6-digit code") }; assertEquals(first, note().id)
        }
        // The library still says it in these words: with others a wrong code would not be told any more.
        val library = ClassLoader.getSystemResourceAsStream("com/flyfishxu/kadb/pair/PairingConnectionCtx.class")!!.readBytes().toString(Charsets.ISO_8859_1)
        assertTrue("Could not exchange peer info." in library)
        assertFalse("Wrong code" in said().single())
    }
}
