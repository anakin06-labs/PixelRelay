package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import android.net.wifi.WifiManager
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest
import kotlin.concurrent.thread

/**
 * A tap on the shoulder between PixelRelay devices on the same network. RomM does not tell devices
 * when a save changes, so right after sending one, a device announces "something changed" and any
 * other PixelRelay that hears it checks the server at once instead of waiting for its next look.
 *
 * The message carries no save data and nothing private: a fixed word and a short fingerprint of the
 * server address, so devices paired with a different server ignore it. A device that is asleep will
 * not hear it; it catches up when it wakes.
 */
object Nudge {
    private const val PORT = 47_816
    private const val WORD = "pixelrelay-changed"

    private fun message(serverUrl: String): ByteArray {
        val mark = MessageDigest.getInstance("SHA-256").digest(serverUrl.trim().trimEnd('/').lowercase().toByteArray())
            .take(6).joinToString("") { "%02x".format(it) }
        return "$WORD:$mark".toByteArray()
    }

    /** Announces a change to the local network. Failures are ignored: the nudge is only ever a shortcut. */
    fun send(serverUrl: String) {
        thread(name = "pixelrelay-nudge") {
            runCatching {
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    val data = message(serverUrl)
                    socket.send(DatagramPacket(data, data.size, InetAddress.getByName("255.255.255.255"), PORT))
                }
            }
        }
    }

    /** Whether a message came from this device itself: a broadcast is heard by the one who sent it as well. */
    internal fun ownVoice(from: InetAddress?): Boolean =
        from != null && !from.isLoopbackAddress && runCatching { java.net.NetworkInterface.getByInetAddress(from) != null }.getOrDefault(false)

    /** Listens until [stop] is called on the result. [onNudge] runs for each announcement about this server. */
    fun listen(context: Context, serverUrl: () -> String?, onNudge: () -> Unit): Listener = Listener(context, serverUrl, onNudge)

    class Listener(context: Context, private val serverUrl: () -> String?, private val onNudge: () -> Unit) {
        @Volatile private var socket: DatagramSocket? = null
        // Without this, many phones drop broadcast packets while the screen is off.
        private val lock = context.applicationContext.getSystemService(WifiManager::class.java)
            ?.createMulticastLock("pixelrelay-nudge")?.apply { setReferenceCounted(false) }

        init {
            thread(name = "pixelrelay-nudge-listen", isDaemon = true) {
                runCatching {
                    lock?.acquire()
                    val opened = DatagramSocket(null).apply { reuseAddress = true; bind(InetSocketAddress(PORT)) }
                    socket = opened
                    val buffer = ByteArray(128)
                    while (!opened.isClosed) {
                        val packet = DatagramPacket(buffer, buffer.size)
                        opened.receive(packet)
                        val expected = serverUrl()?.let(::message) ?: continue
                        if (packet.data.copyOf(packet.length).contentEquals(expected) && !ownVoice(packet.address)) onNudge()
                    }
                }
            }
        }

        fun stop() {
            runCatching { socket?.close() }
            runCatching { lock?.release() }
        }
    }
}
