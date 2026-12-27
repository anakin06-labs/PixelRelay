package io.github.anakin06labs.pixelrelay.core

import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress

/** One request as the stand-in server received it. */
internal class StandInAsked(val method: String, val path: String, val headers: Map<String, String>, val body: ByteArray) {
    val text: String get() = body.toString(Charsets.ISO_8859_1)
    val line: String get() = "$method $path"
}

internal class StandInAnswer(val code: Int, val body: ByteArray = ByteArray(0), val headers: Map<String, String> = emptyMap())

internal fun says(code: Int, text: String = "") = StandInAnswer(code, text.toByteArray())

/**
 * A stand-in for the server that is really asked over HTTP, on this computer alone (127.0.0.1, a port of its own): the
 * client's own connection code runs, as it does against a real server. It answers what a check tells it to and keeps
 * every request it was sent.
 */
internal class StandInServer(private val answer: (StandInAsked) -> StandInAnswer) : AutoCloseable {
    val asked = java.util.concurrent.CopyOnWriteArrayList<StandInAsked>()
    private val http = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/") { exchange ->
            val one = StandInAsked(
                exchange.requestMethod, exchange.requestURI.toString(),
                exchange.requestHeaders.entries.associate { it.key.lowercase() to it.value.joinToString(",") }, exchange.requestBody.readBytes(),
            )
            asked += one
            val reply = try { answer(one) } catch (error: Throwable) { StandInAnswer(599, error.toString().toByteArray()) }
            reply.headers.forEach { (name, value) -> exchange.responseHeaders.add(name, value) }
            exchange.sendResponseHeaders(reply.code, if (reply.body.isEmpty()) -1 else reply.body.size.toLong())
            if (reply.body.isNotEmpty()) exchange.responseBody.use { it.write(reply.body) }
            exchange.close()
        }
        start()
    }
    val url = "http://127.0.0.1:${http.address.port}"
    val lines: List<String> get() = asked.map { it.line }

    fun client(token: String? = TOKEN) = RommClient(url, token)

    /** The same answers with no HTTP between: for the one method this computer's own connection cannot send (PATCH). */
    fun direct(token: String? = TOKEN) = RommClient(url, token, HttpTransport { method, address, headers, body ->
        val one = StandInAsked(method, address.removePrefix(url), headers.mapKeys { it.key.lowercase() }, body ?: ByteArray(0))
        asked += one
        answer(one).let { HttpResponse(it.code, it.body) }
    })

    override fun close() { http.stop(0); Reach.forget() }

    companion object {
        const val TOKEN = "rmm_stand_in_token"
    }
}

/**
 * A server that takes the call, sends the start of a file and is gone: a connection lost in the middle. With [reset] the
 * connection is cut as a network that went away cuts it; without, it is closed as a server that stopped closes it.
 */
internal class DroppingServer(private val promised: Int, private val sent: ByteArray, private val reset: Boolean = true) : AutoCloseable {
    private val socket = java.net.ServerSocket(0, 5, InetAddress.getLoopbackAddress())
    val url = "http://127.0.0.1:${socket.localPort}"
    private val thread = Thread {
        runCatching {
            while (true) socket.accept().let { call ->
                val input = call.getInputStream()
                val head = StringBuilder()
                while (!head.endsWith("\r\n\r\n")) { val byte = input.read(); if (byte < 0) break; head.append(byte.toChar()) }
                call.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: $promised\r\n\r\n".toByteArray()); write(sent); flush() }
                // What was sent is given the time to arrive before the connection is cut.
                if (reset) { Thread.sleep(400); call.setSoLinger(true, 0) }
                call.close()
            }
        }
    }.apply { isDaemon = true; start() }

    override fun close() { socket.close(); thread.join(2_000); Reach.forget() }
}
