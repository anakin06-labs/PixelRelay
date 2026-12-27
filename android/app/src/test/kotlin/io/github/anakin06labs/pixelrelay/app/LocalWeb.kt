package io.github.anakin06labs.pixelrelay.app

import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress

/**
 * A stand-in for a server that is really asked over HTTP, on this computer alone (127.0.0.1, a port of its own). It
 * answers what a check tells it to, and keeps every request as "GET /api/heartbeat".
 *
 * With [forEveryAddress], every plain HTTP request this program makes to an address that is not this computer is sent
 * here instead, as through a proxy: a check can then name a made-up server (192.0.2.x) and nothing leaves the computer.
 * The request is kept with the address it was meant for, as "GET http://192.0.2.7:8080/api/heartbeat".
 */
internal class LocalWeb(private val answer: (method: String, address: String, body: String) -> Pair<Int, String>) : AutoCloseable {
    val asked = java.util.concurrent.CopyOnWriteArrayList<String>()
    val bodies = java.util.concurrent.CopyOnWriteArrayList<String>()
    private var proxied = false
    private val http = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/") { exchange ->
            val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
            asked += exchange.requestMethod + " " + exchange.requestURI; bodies += body
            val (code, text) = try { answer(exchange.requestMethod, exchange.requestURI.toString(), body) } catch (error: Throwable) { 599 to error.toString() }
            val bytes = text.toByteArray()
            exchange.sendResponseHeaders(code, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) exchange.responseBody.use { it.write(bytes) }
            exchange.close()
        }
        start()
    }
    val port: Int = http.address.port
    val url = "http://127.0.0.1:$port"

    fun forEveryAddress() = apply {
        proxied = true
        System.setProperty("http.proxyHost", "127.0.0.1"); System.setProperty("http.proxyPort", port.toString())
    }

    override fun close() {
        if (proxied) { System.clearProperty("http.proxyHost"); System.clearProperty("http.proxyPort") }
        http.stop(0)
        io.github.anakin06labs.pixelrelay.core.Reach.forget()
    }

    companion object {
        /** What RomM's unlocked page says of itself. */
        fun heartbeat(version: String, fresh: Boolean = false) = 200 to """{"SYSTEM":{"VERSION":"$version","SHOW_SETUP_WIZARD":$fresh},"METADATA_SOURCES":{}}"""
    }
}
