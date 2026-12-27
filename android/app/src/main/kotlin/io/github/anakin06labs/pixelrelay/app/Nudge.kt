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
 * The message carries no save data and nothing private: a fixed word, a short fingerprint of the
 * server address, so devices paired with a different server ignore it, and which emulators' saves
 * went, so that the others look at those alone and have the save in seconds (PR-SYNC-2). A device that is asleep will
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

    /** What is sent: the word and the server's mark, and after them the emulators whose saves went, if they are known. */
    internal fun told(serverUrl: String, emulators: Set<String>): ByteArray =
        message(serverUrl) + (if (emulators.isEmpty()) "" else ":" + emulators.sorted().joinToString(",")).toByteArray()

    /** What a message heard says: null when it is not about this server, else the emulators it names (none: everything is looked at). */
    internal fun heard(data: ByteArray, serverUrl: String): Set<String>? {
        val text = String(data); val mine = String(message(serverUrl))
        if (text == mine) return emptySet()
        if (!text.startsWith("$mine:")) return null
        return text.removePrefix("$mine:").split(',').filter { ID.matches(it) }.toSet()
    }
    private val ID = Regex("[a-z0-9~-]{1,40}")

    /** Announces a change to the local network. Failures are ignored: the nudge is only ever a shortcut. */
    fun send(serverUrl: String, emulators: Set<String> = emptySet()) {
        thread(name = "pixelrelay-nudge") {
            runCatching {
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    val data = told(serverUrl, emulators)
                    // Said three times within half a second: a message of this kind can be lost on the way, and one that is heard twice counts once.
                    for (pause in REPEATS) { if (pause > 0) Thread.sleep(pause); socket.send(DatagramPacket(data, data.size, InetAddress.getByName("255.255.255.255"), PORT)) }
                }
            }
        }
    }

    private val REPEATS = longArrayOf(0, 150, 350)

    /** Whether a message is one heard a moment ago, said again: it counts once. */
    internal class Heard(private val within: Long = 2_000) {
        private var last: Pair<String, Long>? = null
        @Synchronized fun again(message: ByteArray, from: String, now: Long = System.currentTimeMillis()): Boolean {
            val key = from + "|" + String(message)
            val same = last?.let { it.first == key && now - it.second in 0 until within } == true
            last = key to now
            return same
        }
    }

    /** Whether a message came from this device itself: a broadcast is heard by the one who sent it as well. */
    internal fun ownVoice(from: InetAddress?): Boolean =
        from != null && !from.isLoopbackAddress && runCatching { java.net.NetworkInterface.getByInetAddress(from) != null }.getOrDefault(false)

    /** Listens until [stop] is called on the result. [onNudge] runs for each announcement about this server. */
    fun listen(context: Context, serverUrl: () -> String?, onNudge: (Set<String>) -> Unit): Listener = Listener(context, serverUrl, onNudge)

    class Listener(context: Context, private val serverUrl: () -> String?, private val onNudge: (Set<String>) -> Unit) {
        @Volatile private var socket: DatagramSocket? = null
        private val repeats = Heard()
        // Without this, many phones drop broadcast packets while the screen is off.
        private val lock = context.applicationContext.getSystemService(WifiManager::class.java)
            ?.createMulticastLock("pixelrelay-nudge")?.apply { setReferenceCounted(false) }

        init {
            thread(name = "pixelrelay-nudge-listen", isDaemon = true) {
                runCatching {
                    lock?.acquire()
                    val opened = DatagramSocket(null).apply { reuseAddress = true; bind(InetSocketAddress(PORT)) }
                    socket = opened
                    val buffer = ByteArray(512)
                    while (!opened.isClosed) {
                        val packet = DatagramPacket(buffer, buffer.size)
                        opened.receive(packet)
                        val said = packet.data.copyOf(packet.length)
                        val named = serverUrl()?.let { heard(said, it) } ?: continue
                        if (!ownVoice(packet.address) && !repeats.again(said, packet.address?.hostAddress.orEmpty())) onNudge(named)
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
