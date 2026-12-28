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
 *
 * It is said to the whole network, and also to each device that was heard from before, by its address: Wi-Fi does not make sure
 * that what is said to all arrives, and does for what is said to one. So that they know each other before the first save, a
 * device greets the others when it begins to listen or is back on the network, and they answer. A greeting says nothing else.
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
        say(told(serverUrl, emulators), ::to)
    }

    private val REPEATS = longArrayOf(0, 150, 350)

    // ---- the devices heard from ----

    private const val GREETING = "pixelrelay-here"
    private const val MOST = 8
    private val known = LinkedHashMap<String, InetAddress>()

    /** What a device greets the others with; with [asks] it wants an answer. */
    internal fun greeting(serverUrl: String, asks: Boolean): ByteArray = (String(message(serverUrl)).replace(WORD, GREETING) + if (asks) "?" else "").toByteArray()

    /** Whether a message is a greeting about this server, and whether it wants an answer. Null for any other. */
    internal fun greeted(data: ByteArray, serverUrl: String): Boolean? = String(data).let { text ->
        when (text) { String(greeting(serverUrl, true)) -> true; String(greeting(serverUrl, false)) -> false; else -> null }
    }

    /** Notes a device that was heard from. True when it was not known. */
    internal fun meet(from: InetAddress): Boolean = synchronized(known) {
        val name = from.hostAddress ?: return false
        val new = known.remove(name) == null
        known[name] = from
        while (known.size > MOST) known.remove(known.keys.first())
        new
    }

    /** Where a message goes: to all, and to each device that is known. */
    internal fun to(): List<InetAddress> = listOf(InetAddress.getByName("255.255.255.255")) + synchronized(known) { known.values.toList() }

    private fun say(data: ByteArray, whom: () -> List<InetAddress>) {
        thread(name = "pixelrelay-nudge") {
            runCatching {
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    // Said three times within half a second: a message of this kind can be lost on the way, and one that is heard twice counts once.
                    for (pause in REPEATS) { if (pause > 0) Thread.sleep(pause); for (one in whom()) runCatching { socket.send(DatagramPacket(data, data.size, one, PORT)) } }
                }
            }
        }
    }

    /** Greets the other devices, who answer. */
    fun greet(serverUrl: String) = say(greeting(serverUrl, true), ::to)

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
                    serverUrl()?.let(::greet)
                    val buffer = ByteArray(512)
                    while (!opened.isClosed) {
                        val packet = DatagramPacket(buffer, buffer.size)
                        opened.receive(packet)
                        val said = packet.data.copyOf(packet.length)
                        val url = serverUrl() ?: continue; val from = packet.address ?: continue
                        val asks = greeted(said, url); val named = heard(said, url)
                        if (asks == null && named == null || ownVoice(from)) continue
                        val new = meet(from)
                        if (repeats.again(said, from.hostAddress.orEmpty())) continue
                        if (asks == true || new && named != null) say(greeting(url, false)) { listOf(from) }
                        if (named != null) onNudge(named)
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
