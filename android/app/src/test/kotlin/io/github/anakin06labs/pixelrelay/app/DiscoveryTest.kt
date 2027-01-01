package io.github.anakin06labs.pixelrelay.app

import org.junit.Rule
import org.junit.After
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Finding the server on the network (PR-SETUP-1, PR-SETUP-4): what counts as an answer from RomM, which addresses are asked
 * and on which ports, and which version is too old. One address is asked for real, of a stand-in on this computer; the
 * search of a whole network is given made-up addresses and a made-up answer for each, so that nothing leaves the computer.
 */
class DiscoveryTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    @After
    fun tearDown() { Discovery.neighborsForTest = null; Discovery.lookForTest = null }

    // ---- one address ----

    @Test
    fun `an address is a server only when it answers as RomM does and names its version`() {
        var answer = LocalWeb.heartbeat("5.5.2")
        LocalWeb { _, _, _ -> answer }.use { web ->
            assertEquals(FoundServer(web.url, "5.5.2", fresh = false), Discovery.look(web.url + "/"))
            assertEquals(listOf("GET /api/heartbeat"), web.asked.toList())
            assertEquals("5.5.2", Discovery.probe(web.url))
            // Written with room around the colon, as some versions of the server write it.
            answer = 200 to "{\"SYSTEM\" : {\"VERSION\" :  \"6.0.0-beta.1\"}}"
            assertEquals("6.0.0-beta.1", Discovery.look(web.url)!!.version)
            for (other in listOf(
                200 to """{"VERSION":"5.5.2"}""",                       // something else that has a version
                200 to """{"SYSTEM":{"NAME":"RomM"}}""",                // no version
                200 to """{"SYSTEM":{"VERSION":""}}""",
                200 to "<html><body>Router</body></html>",
                200 to "",
                404 to """{"SYSTEM":{"VERSION":"5.5.2"}}""",
                401 to """{"SYSTEM":{"VERSION":"5.5.2"}}""",
                500 to "",
            )) { answer = other; assertNull(Discovery.look(web.url), "answered $other"); assertNull(Discovery.probe(web.url)) }
        }
    }

    @Test
    fun `a server newly set up, with no account yet, is told from one that has one`() {
        var answer = LocalWeb.heartbeat("5.5.2", fresh = true)
        LocalWeb { _, _, _ -> answer }.use { web ->
            assertTrue(Discovery.look(web.url)!!.fresh)
            answer = LocalWeb.heartbeat("5.5.2", fresh = false); assertFalse(Discovery.look(web.url)!!.fresh)
            answer = 200 to """{"SYSTEM":{"VERSION":"5.5.2","SHOW_SETUP_WIZARD" :  true}}"""; assertTrue(Discovery.look(web.url)!!.fresh)
            // A server that does not say is not waiting for its first account.
            answer = 200 to """{"SYSTEM":{"VERSION":"5.5.2"}}"""; assertFalse(Discovery.look(web.url)!!.fresh)
        }
    }

    @Test
    fun `an address where nothing answers, or nothing answers in time, is no server and is given up on`() {
        // Nothing listens there.
        val closed = java.net.ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress()).use { it.localPort }
        assertNull(Discovery.look("http://127.0.0.1:$closed", 500))
        // Something takes the call and says nothing.
        java.net.ServerSocket(0, 5, java.net.InetAddress.getLoopbackAddress()).use { silent ->
            val from = System.nanoTime()
            assertNull(Discovery.look("http://127.0.0.1:${silent.localPort}", 300))
            val took = (System.nanoTime() - from) / 1_000_000
            assertTrue(took in 250..3_000, "it was waited for $took ms")
        }
        // What is no address at all.
        assertNull(Discovery.look("not an address")); assertNull(Discovery.look(""))
    }

    // ---- the version ----

    @Test
    fun `RomM before 5_5 is too old, by its numbers and not by how they are written`() {
        for (old in listOf("5.4.9", "5.4", "5.0.0", "4.9.1", "3.10.2", "5", "5.4.0-beta.2")) assertTrue(Discovery.tooOld(old), old)
        // 5.10 comes after 5.5, though it would not as text.
        for (fine in listOf("5.5", "5.5.0", "5.5.2", "5.10.0", "5.12", "6.0.0", "10.1", "5.5.0-rc.1")) assertFalse(Discovery.tooOld(fine), fine)
        // A build that names no number is not turned away for it.
        for (unknown in listOf("", "development", "latest")) assertFalse(Discovery.tooOld(unknown), unknown)
    }

    @Test
    fun `of the servers found the newest is first, by its numbers, in the same order whichever answered first`() {
        val servers = listOf(
            FoundServer("http://192.0.2.9:8080", "5.10.0"), FoundServer("http://192.0.2.5:8080", "5.5.2"), FoundServer("http://192.0.2.6:8080", "5.5.2"),
            FoundServer("http://192.0.2.7:8080", "5.5"), FoundServer("http://192.0.2.8:8080", "5.4.9"), FoundServer("http://192.0.2.4:8080", "development"),
        )
        val random = java.util.Random(7)
        repeat(50) { assertEquals(servers, ServerStep.ordered(servers.shuffled(random))) }
        // What a row says of each, and which may be connected to.
        assertEquals("192.0.2.9:8080 \u00b7 RomM\u00a05.10.0", ServerStep.line(servers[0]))
        assertEquals(ServerStep.CONNECT, ServerStep.button(servers[0])); assertNull(ServerStep.button(servers[0].copy(fresh = true)))
    }

    // ---- the whole network ----

    private class Ask(val url: String, val timeout: Int)

    /** Searches a made-up network: [hosts] are the addresses on it, [servers] what answers, by address. */
    private fun search(hosts: List<String>, servers: Map<String, FoundServer>, seen: ((FoundServer) -> Unit)? = null): Pair<List<FoundServer>, List<Ask>> {
        val asks = java.util.concurrent.ConcurrentLinkedQueue<Ask>()
        Discovery.neighborsForTest = { hosts }
        Discovery.lookForTest = { url, timeout -> asks += Ask(url, timeout); servers[url] }
        return Discovery.find(seen) to asks.toList()
    }

    private val made = listOf("192.0.2.5", "192.0.2.6", "192.0.2.7")

    @Test
    fun `every address on the network is asked on each of RomM's ports, the usual one twice when nothing was found`() {
        val (found, asks) = search(made, emptyMap())
        assertTrue(found.isEmpty())
        for (host in made) {
            val mine = asks.filter { it.url.substringAfter("http://").substringBefore(':') == host }
            // Port 80 is not written: it is the address by itself.
            assertEquals(listOf("http://$host", "http://$host:3000", "http://$host:8080", "http://$host:8080", "http://$host:8081", "http://$host:8082"), mine.map { it.url }.sorted())
            // The second time it is given longer: a server on Wi-Fi, or one waking, can take over a second.
            assertEquals(listOf(900, 2_500), mine.filter { it.url.endsWith(":8080") }.map { it.timeout }.sorted())
            assertTrue(mine.filter { !it.url.endsWith(":8080") }.all { it.timeout == 900 })
        }
    }

    @Test
    fun `the two usual home ranges are asked as well, on the usual ports only, for a server on the router behind a mesh`() {
        val (_, asks) = search(made + "192.168.1.20", emptyMap())
        fun host(ask: Ask) = ask.url.substringAfter("http://").substringBefore(':')
        val beyond = asks.filter { host(it).startsWith("192.168.") && host(it) != "192.168.1.20" }
        val hosts = beyond.map(::host).toSet()
        assertEquals(((1..254).map { "192.168.1.$it" } + (1..254).map { "192.168.0.$it" }).toSet() - "192.168.1.20", hosts)
        // Each on 8080 and on 80, once, and with the short wait.
        assertEquals(hosts.size * 2, beyond.size)
        assertEquals(hosts.flatMap { listOf("http://$it", "http://$it:8080") }.toSet(), beyond.map { it.url }.toSet())
        assertTrue(beyond.all { it.timeout == 900 })
        // An address of this device's own network that lies in one of those ranges is asked as its own, on every port, and not a second time for the range.
        assertEquals(6, asks.count { host(it) == "192.168.1.20" })
    }

    @Test
    fun `with no network to be on, nothing is asked and nothing is found`() {
        val (found, asks) = search(emptyList(), mapOf("http://192.168.1.20:8080" to FoundServer("http://192.168.1.20:8080", "5.5.2")))
        assertTrue(found.isEmpty()); assertTrue(asks.isEmpty(), "asked: ${asks.map { it.url }}")
    }

    @Test
    fun `every server that answers is found once, told the moment it answers, and listed in one order`() {
        val servers = listOf(
            FoundServer("http://192.0.2.7:8081", "5.5.2"), FoundServer("http://192.0.2.5", "5.6.0", fresh = true),
            FoundServer("http://192.168.1.20:8080", "5.5.0"), FoundServer("http://192.0.2.7:8080", "5.4.1"),
        ).associateBy { it.url }
        val told = java.util.concurrent.ConcurrentLinkedQueue<FoundServer>()
        val (found, asks) = search(made, servers) { told += it }
        // Two servers on one computer are two servers; each is there once, however often its address was asked.
        assertEquals(servers.values.sortedBy { it.url }, found)
        assertEquals(found.toSet(), told.toSet()); assertEquals(found.size, told.size)
        assertTrue(asks.count { it.url == "http://192.0.2.7:8080" } >= 1)
        // Without anyone to tell, they are found the same.
        assertEquals(found, search(made, servers).first)
    }
}
