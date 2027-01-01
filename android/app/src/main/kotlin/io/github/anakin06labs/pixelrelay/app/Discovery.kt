package io.github.anakin06labs.pixelrelay.app

import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URI
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** A RomM server found on the network. */
data class FoundServer(val url: String, val version: String, /** Newly set up: nobody has made its first account yet. */ val fresh: Boolean = false)

/**
 * Looks for a RomM server so the user does not have to type an address with a gamepad. Every address
 * on the networks this device is on is asked, on the ports RomM usually uses, for RomM's own unlocked
 * "heartbeat" page; only an answer that names a RomM version counts.
 *
 * It finds a server on the same network segment, and one on the router behind a mesh Wi-Fi when that
 * router uses one of the two usual home ranges. Any other has to be typed in.
 */
object Discovery {
    // The last two are what PixelRelay's own setup helper falls back to when the usual ones are taken.
    private val PORTS = listOf(8080, 80, 3000, 8081, 8082)

    /** For tests: the addresses to ask, in place of the networks this device is on. Null in the app itself. */
    @Volatile internal var neighborsForTest: (() -> List<String>)? = null

    /** For tests: what asks one address, in place of the network. Null in the app itself. */
    @Volatile internal var lookForTest: ((String, Int) -> FoundServer?)? = null

    /** This device's addresses with the last number removed, such as `192.168.1.`. */
    private fun prefixes(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .filter { it.isSiteLocalAddress }
            .map { it.hostAddress!!.substringBeforeLast('.') + "." }
            .distinct()
    }.getOrDefault(emptyList())

    /** Asks one address whether it is RomM. Returns the version it reports, or null. */
    fun probe(url: String, timeoutMillis: Int = 1_500): String? = look(url, timeoutMillis)?.version

    /** Asks one address whether it is RomM, and whether it still waits for its first account. */
    fun look(url: String, timeoutMillis: Int = 1_500): FoundServer? = lookForTest?.let { it(url, timeoutMillis) } ?: asked(url, timeoutMillis)

    private fun asked(url: String, timeoutMillis: Int): FoundServer? = if (lookForTest != null) null else runCatching {
        val connection = URI(url.trimEnd('/') + "/api/heartbeat").toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = timeoutMillis
            connection.readTimeout = timeoutMillis
            if (connection.responseCode != 200) return null
            val body = connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            if ("\"SYSTEM\"" !in body) return null
            val version = Regex("\"VERSION\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1) ?: return null
            FoundServer(url.trimEnd('/'), version, Regex("\"SHOW_SETUP_WIZARD\"\\s*:\\s*true").containsMatchIn(body))
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    /**
     * Every address on the networks this device is on, by the size each network really has: a home
     * network is usually 254 addresses, but some routers hand out a wider one, and a server on the other
     * half of it would never be asked if only this device's own 254 were tried. Nearest addresses first.
     */
    private fun neighbors(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .flatMap { it.interfaceAddresses }
            .filter { (it.address as? Inet4Address)?.isSiteLocalAddress == true }
            .flatMap { own ->
                val bytes = own.address.address
                val mine = ((bytes[0].toInt() and 255) shl 24) or ((bytes[1].toInt() and 255) shl 16) or ((bytes[2].toInt() and 255) shl 8) or (bytes[3].toInt() and 255)
                // Never more than about a thousand addresses, however wide the network says it is.
                val bits = own.networkPrefixLength.toInt().coerceIn(22, 30)
                val mask = -1 shl (32 - bits)
                val first = (mine and mask) + 1
                val last = (mine or mask.inv()) - 1
                (first..last).filter { it != mine }.sortedBy { kotlin.math.abs(it - mine) }
                    .map { "${(it ushr 24) and 255}.${(it ushr 16) and 255}.${(it ushr 8) and 255}.${it and 255}" }
            }.distinct()
    }.getOrDefault(emptyList())

    /**
     * Scans the local networks. Takes up to half a minute. RomM's usual port is asked of every address
     * first, so a server on it is found early; an address that is slow to answer is given a second,
     * longer chance, because a server on Wi-Fi or one waking from sleep can take over a second.
     */
    fun find(seen: ((FoundServer) -> Unit)? = null): List<FoundServer> {
        val found = ConcurrentLinkedQueue<FoundServer>()
        val hosts = neighborsForTest?.invoke() ?: neighbors()
        val pool = Executors.newFixedThreadPool(96)
        fun ask(host: String, port: Int, timeout: Int) {
            val url = "http://$host" + if (port == 80) "" else ":$port"
            look(url, timeout)?.let { server -> if (found.none { it.url == url }) { found += server; seen?.invoke(server) } }
        }
        // A mesh Wi-Fi often hands out its own range of addresses while the computer with the server sits on the
        // router behind it, in one of the two ranges nearly every home router uses. Those are asked too, on the
        // usual ports only, so a server one step up the network is still found without typing.
        val beyond = if (hosts.isEmpty()) emptyList() else listOf("192.168.1.", "192.168.0.").flatMap { range -> (1..254).map { range + it } }.filter { it !in hosts }
        for (host in hosts) pool.execute { ask(host, PORTS.first(), 900) }
        for (host in beyond) pool.execute { ask(host, PORTS.first(), 900) }
        for (port in PORTS.drop(1)) for (host in hosts) pool.execute { ask(host, port, 900) }
        for (host in beyond) pool.execute { ask(host, 80, 900) }
        for (host in hosts) pool.execute { if (found.isEmpty()) ask(host, PORTS.first(), 2_500) }
        pool.shutdown()
        pool.awaitTermination(30, TimeUnit.SECONDS)
        pool.shutdownNow()
        return found.sortedBy { it.url }
    }

    /** True when RomM is too old for this app: device pairing and save sync need RomM 5.5 or newer. */
    fun tooOld(version: String): Boolean {
        val parts = version.split('.').mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
        val major = parts.getOrNull(0) ?: return false
        val minor = parts.getOrNull(1) ?: 0
        return major < 5 || (major == 5 && minor < 5)
    }
}
