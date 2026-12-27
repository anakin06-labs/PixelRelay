package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.PairingStart
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.resume
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The link to the server's sign-in (PR-SETUP-1): an address typed or found, the code asked for, the wait for it to be
 * approved, and how that ends: approved, refused, run out, or the server gone. The server is a stand-in on this computer
 * that is really asked over HTTP under a made-up address; the waits are not waited out, they are counted.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ServerLinkTest {
    private val server = FakeServer()
    private lateinit var engine: Engine
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val made = "http://192.0.2.7:8080"

    /** What the stand-in says to each question, by its path. */
    @Volatile private var heartbeat: Pair<Int, String> = LocalWeb.heartbeat("5.5.2")
    @Volatile private var init: () -> Pair<Int, String> = { 201 to code("FIRST") }
    @Volatile private var token: () -> Pair<Int, String> = { 400 to """{"detail":"authorization_pending"}""" }
    /** Holds the server's first answer back until a check lets it go. */
    @Volatile private var held: java.util.concurrent.CountDownLatch? = null
    /** The servers that answer on the made-up network of a check. */
    @Volatile private var onNetwork: List<FoundServer> = emptyList()
    private val web = LocalWeb { _, address, _ ->
        when (address.substringAfter("://").substringAfter('/')) {
            "api/heartbeat" -> { held?.await(20, java.util.concurrent.TimeUnit.SECONDS); heartbeat }
            "api/auth/device/init" -> init()
            "api/auth/device/token" -> token()
            else -> 404 to ""
        }
    }.forEveryAddress()

    private fun code(user: String, every: Int = 5) = """{"device_code":"secret-$user","user_code":"$user","verification_path_complete":"/pair?user_code=$user","expires_in":600,"interval":$every}"""
    private fun asked(path: String) = web.asked.count { it.endsWith(path) }

    private fun link() = ServerLink(engine, RuntimeEnvironment.getApplication(), scope)
    private fun settled(link: ServerLink) { val end = System.currentTimeMillis() + 20_000; while (link.busy) { check(System.currentTimeMillis() < end) { "never answered" }; Thread.sleep(20) } }
    private fun connected(address: String = made) = link().also { it.connect(address); settled(it); checkNotNull(it.pairing) { "no code: ${it.message}" } }

    /** Runs what waits without waiting: each wait is written down and is over at once. After [stopAfter] waits it never ends. */
    @OptIn(InternalCoroutinesApi::class)
    private class Skipping(private val stopAfter: Int = Int.MAX_VALUE) : CoroutineDispatcher(), Delay {
        val waits = java.util.concurrent.ConcurrentLinkedQueue<Long>()
        private val count = java.util.concurrent.atomic.AtomicInteger()
        val stopped = java.util.concurrent.CountDownLatch(1)
        private val thread = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "skipping").apply { isDaemon = true } }
        override fun dispatch(context: CoroutineContext, block: Runnable) { thread.execute(block) }
        override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>) {
            if (count.getAndIncrement() >= stopAfter) { stopped.countDown(); return }
            waits += timeMillis
            // A moment of its own, so that a loop that only waits does not take the whole processor.
            thread.execute { Thread.sleep(1); continuation.resume(Unit) }
        }
    }

    @Before
    fun setUp() {
        Engine.filesAllowed = true
        Engine.transport = server
        engine = Engine.forTest(RuntimeEnvironment.getApplication())
        Emulators.listForTest = { null }
        Emulators.forgetForTest(RuntimeEnvironment.getApplication())
    }

    @After
    fun tearDown() { scope.cancel(); web.close(); Discovery.neighborsForTest = null; Discovery.lookForTest = null; Engine.transport = null; Engine.filesAllowed = null }

    // ---- an address, and the code ----

    @Test
    fun `an address typed without what stands before it is asked whether it is RomM, and then for a code`() {
        val link = link()
        link.lapsed = "Code expired"; link.message = "Server not found"
        held = java.util.concurrent.CountDownLatch(1)
        link.connect("  192.0.2.7:8080/ ")
        // While the server is asked the page is busy, and what was said before is gone.
        assertTrue(link.busy); assertNull(link.message); assertNull(link.pairing)
        held!!.countDown()
        settled(link)
        assertEquals(PairingStart("secret-FIRST", "FIRST", "$made/pair?user_code=FIRST", 600, 5), link.pairing)
        assertEquals(made, link.chosen); assertNull(link.message); assertNull(link.lapsed)
        // The server was asked what it is first, and for a code once.
        assertEquals(listOf("GET $made/api/heartbeat", "POST $made/api/auth/device/init"), web.asked.toList())
        // The device says who it is and never a password: the app has none to say.
        val sent = web.bodies.last()
        assertTrue("\"client\":\"PixelRelay\"" in sent && "\"client_device_identifier\":\"" + Engine.deviceIdentifier(RuntimeEnvironment.getApplication()) + "\"" in sent, sent)
        assertFalse("password" in sent.lowercase())
        // Nothing is connected yet: the code has to be approved.
        assertFalse(engine.store.paired)
    }

    @Test
    fun `this handheld's own address is not the server's, and nothing is asked of it`() {
        for (own in listOf("localhost", "localhost:8080", "http://LOCALHOST:8080/", "127.0.0.1:8080", "http://127.0.0.1", "127.1.2.3", "http://[::1]:8080")) {
            val link = link(); link.connect(own)
            assertEquals("Enter the address of the PC, not \"localhost\"", link.message, own)
            assertFalse(link.busy); assertNull(link.pairing); assertEquals("", link.chosen)
        }
        assertTrue(web.asked.isEmpty(), "asked: ${web.asked}")
    }

    @Test
    fun `an address where no RomM answers is said to be not found, and no code is asked for`() {
        for (answer in listOf(404 to "", 200 to "<html>Router</html>", 200 to """{"VERSION":"5.5.2"}""")) {
            heartbeat = answer
            val link = link(); link.connect(made); settled(link)
            assertEquals("Server not found", link.message, "answered $answer"); assertEquals(ServerStep.NOT_FOUND, link.message)
            assertNull(link.pairing); assertEquals("", link.chosen)
        }
        assertEquals(0, asked("/api/auth/device/init"))
    }

    @Test
    fun `a server that is too old is said with its version and what is needed, and no code is asked for`() {
        heartbeat = LocalWeb.heartbeat("5.4.1")
        val link = link(); link.connect(made); settled(link)
        assertEquals("That is RomM 5.4.1. PixelRelay needs 5.5 or newer.", link.message)
        assertNull(link.pairing); assertEquals(0, asked("/api/auth/device/init"))
        // The oldest that will do is asked for a code.
        heartbeat = LocalWeb.heartbeat("5.5.0")
        link.connect(made); settled(link)
        assertNull(link.message); assertEquals("FIRST", link.pairing!!.userCode)
    }

    @Test
    fun `a server that still waits for its first account is not asked for a code`() {
        heartbeat = LocalWeb.heartbeat("5.5.2", fresh = true)
        val link = link(); link.connect(made); settled(link)
        assertEquals("Make your account on the PC", link.message); assertEquals(ServerStep.NO_ACCOUNT, link.message)
        assertNull(link.pairing); assertEquals(0, asked("/api/auth/device/init"))
    }

    @Test
    fun `a server that does not start the approval is said in the app's own words, and can be asked again`() {
        init = { 500 to """{"detail":"Internal Server Error: redis://cache.internal unreachable"}""" }
        val link = link(); link.connect(made); settled(link)
        assertEquals("The server did not start the approval. Try again.", link.message)
        assertNull(link.pairing); assertEquals("", link.chosen); assertFalse(link.busy)
        init = { 201 to code("SECOND") }
        link.connect(made); settled(link)
        assertNull(link.message); assertEquals("SECOND", link.pairing!!.userCode)
    }

    // ---- the wait ----

    @Test
    fun `the code is asked about as often as the server said, and once it is approved this device is connected`() {
        val link = connected()
        val answers = ArrayDeque(listOf(400 to """{"detail":"authorization_pending"}""", 400 to """{"detail":"authorization_pending"}""", 200 to """{"access_token":"rmm_made_up","device_id":"dev-9","scopes":["roms.read","assets.write"]}"""))
        token = { answers.removeFirst() }
        val clock = Skipping()
        assertTrue(runBlocking(clock) { link.awaitApproval(link.pairing!!) })
        assertEquals(listOf(5_000L, 5_000L, 5_000L), clock.waits.toList())
        assertEquals(3, asked("/api/auth/device/token"))
        assertTrue(web.bodies.takeLast(3).all { it == """{"device_code":"secret-FIRST"}""" })
        // Connected: to that server, as the device the server named, with what it may do there.
        assertTrue(engine.store.paired); assertEquals(made, engine.store.serverUrl); assertEquals("rmm_made_up", engine.store.token); assertEquals("dev-9", engine.store.deviceId)
        assertEquals(setOf("roms.read", "assets.write"), engine.store.scopes)
        assertNull(link.pairing); assertNull(link.message); assertNull(link.lapsed)
    }

    @Test
    fun `told to slow down, the app asks five seconds later each time from then on`() {
        init = { 201 to code("SLOW", every = 2) }
        val link = connected()
        val answers = ArrayDeque(listOf("slow_down", "authorization_pending", "slow_down", "access_denied"))
        token = { 400 to """{"detail":"${answers.removeFirst()}"}""" }
        val clock = Skipping()
        assertFalse(runBlocking(clock) { link.awaitApproval(link.pairing!!) })
        assertEquals(listOf(2_000L, 7_000L, 7_000L, 12_000L), clock.waits.toList())
    }

    @Test
    fun `a code that was refused or ran out is taken off the page and said, and no new one is asked for`() {
        for ((detail, said) in listOf("access_denied" to "Code refused", "expired_token" to "Code expired")) {
            val link = connected()
            val codes = asked("/api/auth/device/init")
            token = { 400 to """{"detail":"$detail"}""" }
            assertFalse(runBlocking(Skipping()) { link.awaitApproval(link.pairing!!) })
            assertEquals(said, link.lapsed); assertNull(link.pairing); assertNull(link.message); assertFalse(link.busy)
            assertFalse(engine.store.paired)
            assertEquals(codes, asked("/api/auth/device/init"))
            // The page it leaves is the code's own, with what was said: the one way to a new code is its button.
            assertEquals(ServerStep.Page.CODE, ServerStep.page(paired = engine.store.paired, code = link.pairing != null, lapsed = link.lapsed != null, typing = link.typing, helper = false))
        }
    }

    @Test
    fun `a new code is asked for only when it is pressed for, of the server the last one was for`() {
        val link = connected()
        token = { 400 to """{"detail":"expired_token"}""" }
        assertFalse(runBlocking(Skipping()) { link.awaitApproval(link.pairing!!) })
        init = { 201 to code("AGAIN") }
        link.again(); settled(link)
        assertEquals("AGAIN", link.pairing!!.userCode); assertEquals(made, link.chosen); assertNull(link.lapsed)
        assertEquals(2, asked("$made/api/auth/device/init"))
    }

    @Test
    fun `the server gone in the middle of the wait is said, the wait goes on, and it is no longer said once the server answers`() {
        val link = connected()
        val said = mutableListOf<String?>()
        val answers = ArrayDeque(listOf(502 to "<html>Bad Gateway</html>", 500 to "", 400 to """{"detail":"authorization_pending"}""", 200 to """{"access_token":"rmm_made_up","device_id":"dev-9","scopes":[]}"""))
        token = { said += link.message; answers.removeFirst() }
        assertTrue(runBlocking(Skipping()) { link.awaitApproval(link.pairing!!) })
        // Before each of the four questions: nothing, then that the connection was lost, twice, then nothing again.
        assertEquals(listOf(null, "Connection to the server lost.", "Connection to the server lost.", null), said)
        assertTrue(engine.store.paired); assertNull(link.message)
    }

    // ---- the search ----

    /** A made-up network of one address, on which [onNetwork] answers. Returns the count of searches through it. */
    private fun network(vararg servers: FoundServer): java.util.concurrent.atomic.AtomicInteger {
        val searches = java.util.concurrent.atomic.AtomicInteger()
        onNetwork = servers.toList()
        Discovery.neighborsForTest = { searches.incrementAndGet(); listOf("192.0.2.5", "192.0.2.6") }
        Discovery.lookForTest = { url, _ -> onNetwork.firstOrNull { it.url == url } }
        return searches
    }

    private fun until(what: String, done: () -> Boolean) { val end = System.currentTimeMillis() + 20_000; while (!done()) { check(System.currentTimeMillis() < end) { "never happened: $what" }; Thread.sleep(20) } }

    @Test
    fun `one search of the network lists every server once, and a second is not started while the first goes on`() {
        val one = FoundServer("http://192.0.2.5:8080", "5.5.2"); val two = FoundServer("http://192.0.2.6", "5.6.0", fresh = true)
        val searches = network(one, two)
        val link = link()
        assertFalse(link.looked)
        link.search(); link.search(); link.search()
        until("the search is over") { link.looked && !link.searching }
        assertEquals(listOf(two, one).sortedBy { it.url }, link.found.sortedBy { it.url }); assertEquals(2, link.found.size)
        assertEquals(1, searches.get())
        // A later search finds the same ones again and lists none of them twice.
        link.search(); until("the second search is over") { searches.get() == 2 && !link.searching }
        assertEquals(2, link.found.size)
    }

    @Test
    fun `a search that finds nothing ends, and the page knows it was looked`() {
        network()
        val link = link(); link.search()
        until("the search is over") { link.looked && !link.searching }
        assertTrue(link.found.isEmpty())
    }

    @Test
    fun `while a page is open a known server is asked again, so the one whose account was made since gets its button`() {
        val searches = network(FoundServer("http://192.0.2.5:8080", "5.5.2", fresh = true))
        val link = link(); link.search(); until("found") { link.looked && !link.searching }
        assertEquals(null, ServerStep.button(link.found.single()))
        onNetwork = listOf(FoundServer("http://192.0.2.5:8080", "5.5.2", fresh = false))
        val clock = Skipping(stopAfter = 2)
        val job = CoroutineScope(clock).launch { link.watch(searchOn = true) }
        assertTrue(clock.stopped.await(20, java.util.concurrent.TimeUnit.SECONDS)); job.cancel()
        assertEquals(listOf(FoundServer("http://192.0.2.5:8080", "5.5.2", fresh = false)), link.found)
        assertEquals(ServerStep.CONNECT, ServerStep.button(link.found.single()))
        // It is asked every three seconds, and the whole network is not gone through again for it.
        assertEquals(listOf(3_000L, 3_000L), clock.waits.toList()); assertEquals(1, searches.get())
    }

    @Test
    fun `with no server known the network is searched again only where the page waits for one to appear`() {
        val searches = network()
        // A page that only lists: nothing is searched by itself.
        val listing = link()
        Skipping(stopAfter = 3).let { clock -> val job = CoroutineScope(clock).launch { listing.watch(searchOn = false) }; assertTrue(clock.stopped.await(20, java.util.concurrent.TimeUnit.SECONDS)); job.cancel() }
        assertEquals(0, searches.get()); assertFalse(listing.looked)
        // The helper's page waits for the server it sets up: it appears there without a press.
        val waiting = link()
        val clock = Skipping()
        val job = CoroutineScope(clock).launch { waiting.watch(searchOn = true) }
        until("searched with nothing there") { searches.get() >= 2 }
        assertTrue(waiting.found.isEmpty())
        onNetwork = listOf(FoundServer("http://192.0.2.5:8080", "5.5.2", fresh = true))
        until("the new server is listed") { waiting.found.size == 1 }
        job.cancel()
        assertEquals(onNetwork, waiting.found)
    }

    @Test
    fun `while a code is shown or an address is being asked, the search stands still`() {
        val link = connected()
        val searches = network()
        for (loop in listOf<suspend () -> Unit>({ link.watch(searchOn = true) })) {
            val clock = Skipping(stopAfter = 4)
            val job = CoroutineScope(clock).launch { loop() }
            assertTrue(clock.stopped.await(20, java.util.concurrent.TimeUnit.SECONDS)); job.cancel()
        }
        assertEquals(0, searches.get())
    }
}
