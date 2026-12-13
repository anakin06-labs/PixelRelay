package io.github.anakin06labs.pixelrelay.app

import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URI
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** A RomM server found on the network. */
data class FoundServer(val url: String, val version: String)

/**
 * Looks for a RomM server so the user does not have to type an address with a gamepad. Every address
 * on the networks this device is on is asked, on the ports RomM usually uses, for RomM's own unlocked
 * "heartbeat" page; only an answer that names a RomM version counts.
 *
 * It finds a server on the same network segment. A server behind a different router still has to be
 * typed in.
 */
object Discovery {
    private val PORTS = listOf(8080, 80, 3000)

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

    /** The networks this device is on, such as `192.168.1.`. */
    fun ownNetworks(): List<String> = prefixes()

    /** The network a server address is on, such as `192.168.1.`, when it is a plain home-network address. */
    fun network(url: String): String? = runCatching {
        val host = URI(url).host ?: return null
        if (!Regex("(10|192\\.168|172\\.(1[6-9]|2\\d|3[01]))\\.[\\d.]+").matches(host)) return null
        host.substringBeforeLast('.') + "."
    }.getOrNull()

    /** Asks one address whether it is RomM. Returns the version it reports, or null. */
    fun probe(url: String, timeoutMillis: Int = 1_500): String? = runCatching {
        val connection = URI(url.trimEnd('/') + "/api/heartbeat").toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = timeoutMillis
            connection.readTimeout = timeoutMillis
            if (connection.responseCode != 200) return null
            val body = connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            if ("\"SYSTEM\"" !in body) return null
            Regex("\"VERSION\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    /** Scans the local networks. Takes a few seconds. */
    fun find(): List<FoundServer> {
        val found = ConcurrentLinkedQueue<FoundServer>()
        val pool = Executors.newFixedThreadPool(48)
        for (prefix in prefixes()) for (host in 1..254) for (port in PORTS) pool.execute {
            val url = "http://$prefix$host" + if (port == 80) "" else ":$port"
            probe(url, 700)?.let { found += FoundServer(url, it) }
        }
        pool.shutdown()
        pool.awaitTermination(25, TimeUnit.SECONDS)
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
