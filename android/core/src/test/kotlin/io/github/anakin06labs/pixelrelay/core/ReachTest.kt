package io.github.anakin06labs.pixelrelay.core

import java.net.ServerSocket
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** PR-SYNC-4: away from the server, the app says so in seconds. */
class ReachTest {
    @AfterTest fun reset() { Reach.clock = System::currentTimeMillis; Reach.forget() }

    @Test fun `a server found away is not tried again for a moment, then is`() {
        var now = 1_000L
        Reach.clock = { now }
        // A port nothing listens on: taken, then let go of.
        val port = ServerSocket(0).use { it.localPort }
        val url = "http://127.0.0.1:$port/api/heartbeat"
        val transport = UrlConnectionTransport()
        assertFailsWith<java.io.IOException> { transport.send("GET", url, emptyMap(), null) }

        // The server comes back, and for a moment it is still not tried: the answer is at once, and it is no.
        ServerSocket(port).use { server ->
            val answering = kotlin.concurrent.thread {
                runCatching {
                    server.accept().use { socket ->
                        socket.getInputStream().read(ByteArray(2048))
                        socket.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".toByteArray()); flush() }
                    }
                }
            }
            val started = System.nanoTime()
            val refused = assertFailsWith<java.io.IOException> { transport.send("GET", url, emptyMap(), null) }
            assertTrue((System.nanoTime() - started) / 1_000_000 < 500, "the second question waited")
            assertEquals("The server cannot be reached right now.", refused.message)

            // A moment later it is tried again, and found.
            now += Reach.AWAY_MILLIS + 1
            assertEquals(200, transport.send("GET", url, emptyMap(), null).code)
            answering.join(2_000)
        }
    }
}
