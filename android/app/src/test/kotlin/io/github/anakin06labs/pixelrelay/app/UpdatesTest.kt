package io.github.anakin06labs.pixelrelay.app

import com.sun.net.httpserver.HttpServer
import org.junit.Rule
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** PR-PROJECT-4: the app keeps itself up to date. A page on this PC stands in for the project's, and [Android] for Android. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdatesTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    private val content = ByteArray(300_000) { (it * 7).toByte() }
    private fun sum(of: ByteArray) = MessageDigest.getInstance("SHA-256").digest(of).joinToString("") { "%02x".format(it) }
    private var version = "0.2.2"; private var served = content; private var sha = "sha256:" + sum(content); private var size = content.size.toLong(); private var code = 200; private var more = ""
    private var hold: (() -> Unit)? = null
    private val asked = java.util.concurrent.CopyOnWriteArrayList<Pair<String, String>>()
    private val web: HttpServer = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        executor = java.util.concurrent.Executors.newCachedThreadPool()
        createContext("/") { exchange ->
            asked += exchange.requestURI.toString() to exchange.requestHeaders.entries.joinToString { it.key + "=" + it.value }
            val answer = if (exchange.requestURI.path.endsWith(".apk")) served else page().toByteArray()
            exchange.sendResponseHeaders(code, answer.size.toLong())
            runCatching { exchange.responseBody.use { to -> val half = answer.size / 2; to.write(answer, 0, half); to.flush(); if (exchange.requestURI.path.endsWith(".apk")) hold?.invoke(); to.write(answer, half, answer.size - half) } }
            exchange.close()
        }
        start()
    }
    private val home = "http://127.0.0.1:${web.address.port}"
    private fun page(url: String = "$home/PixelRelay-$version.apk") = """{"tag_name":"v$version","draft":false,"prerelease":false$more,"assets":[{"name":"PixelRelay-Helper.exe","size":5,"digest":"sha256:${"0".repeat(64)}","browser_download_url":"$home/x.exe"},{"name":"PixelRelay-$version.apk","size":$size,"digest":"$sha","browser_download_url":"$url"}]}"""

    private inner class Android : Installer {
        var inside: Apk? = Apk("the.app", 3, setOf("signer")); var end: Installer.End? = null; var asks = false; var late: ((Installer.End) -> Unit)? = null; val given = mutableListOf<ByteArray>()
        override val running = Apk("the.app", 2, setOf("signer"))
        override fun inspect(file: File): Apk? = inside
        override fun install(file: File, asked: () -> Unit, ended: (Installer.End) -> Unit) { given += file.readBytes(); late = ended; if (asks) asked(); end?.let(ended) }
    }
    private val android = Android(); private val folder = File(Files.createTempDirectory("update").toFile(), "update")
    private var kept: String? = null; private var at = 0L; private var clock = 1_800_000_000_000L; private var playing = false; private var idle = true
    private fun updater(running: String = "0.2.1") = Updater(folder, running, android, { kept }, { kept = it }, { at }, { at = it }, { playing }, { idle }, { "$home/latest.json" }, { clock }, answer = 200)
    private fun until(what: String, done: () -> Boolean) { repeat(500) { if (done()) return; Thread.sleep(20) }; error("never happened: $what") }
    private fun over(one: Updater): UpdateState { until("the update ends") { one.state.value !is UpdateState.Downloading }; return one.state.value }

    @After fun close() { hold = null; web.stop(0) }

    @Test
    fun `a version is newer by its numbers, and one still being tried, without a checksum or from elsewhere is not offered`() {
        for ((one, than) in listOf("0.2.2" to "0.2.1", "v0.2.10" to "0.2.9", "0.3" to "0.2.99", "1.0.0" to "0.9.9", "0.2.1.1" to "0.2.1")) { assertTrue(Release.newer(one, than), "$one, $than"); assertFalse(Release.newer(than, one), "$than, $one") }
        for ((one, than) in listOf("0.2.1" to "0.2.1", "0.2" to "0.2.0", "0.2.2-rc1" to "0.2.1", "newest" to "0.2.1", "" to "0.2.1")) assertFalse(Release.newer(one, than), "'$one', $than")
        val trial = "$home/latest.json"
        assertEquals(Release("0.2.2", size, sum(content), "$home/PixelRelay-0.2.2.apk"), Release.read(page(), "0.2.1", trial))
        assertNull(Release.read(page(), "0.2.2", trial), "the version that runs is offered")
        for (wrong in listOf(page().replace("\"prerelease\":false", "\"prerelease\":true"), page().replace("\"draft\":false", "\"draft\":true"), page().replace(sha, "md5:1"), page().replace(".apk", ".zip"), page().replace("\"size\":$size", "\"size\":0"), "{}", "not a page"))
            assertNull(Release.read(wrong, "0.2.1", trial), wrong.take(300))
        // For the app users get, only a file of the project's own.
        assertNull(Release.read(page(), "0.2.1")); assertNull(Release.read(page("https://example.org/PixelRelay.apk"), "0.2.1"))
        assertEquals("0.2.2", Release.read(page("https://github.com/anakin06-labs/PixelRelay/releases/download/v0.2.2/PixelRelay-0.2.2.apk"), "0.2.1")?.version)
    }

    @Test
    fun `the page is asked once a day and as About is opened, never while an emulator is open, and says nothing of the device`() {
        val one = updater(); playing = true; one.look(); one.look(opened = true); assertEquals(0, asked.size, "asked while an emulator is open")
        playing = false; one.look(); assertEquals("0.2.2", one.state.value.of?.version); assertEquals(1, asked.size)
        repeat(3) { one.look() }; assertEquals(1, asked.size, "asked again the same day"); one.look(opened = true); assertEquals(2, asked.size)
        clock += 25 * 3_600_000L; one.look(); assertEquals(3, asked.size)
        for ((_, headers) in asked) { assertTrue("[PixelRelay]" in headers, headers); assertFalse(Regex("Android|Dalvik|Build", RegexOption.IGNORE_CASE).containsMatchIn(headers), headers) }
        // Known again after the app was started anew, without asking; and gone once that version runs.
        assertEquals("0.2.2", updater().state.value.of?.version); assertEquals(UpdateState.None, updater("0.2.2").state.value); assertEquals(3, asked.size)
        // No answer, or none that helps: everything stays as it was, and nothing is said.
        code = 404; clock += 25 * 3_600_000L; one.look(); assertTrue(one.state.value is UpdateState.Ready); web.stop(0); one.look(opened = true); assertTrue(one.state.value is UpdateState.Ready)
        kept = null; updater().let { it.look(opened = true); assertEquals(UpdateState.None, it.state.value) }
    }

    @Test
    fun `nothing is fetched before Update is pressed, what is fetched is handed over whole once no save is on its way, and Cancel throws it away`() {
        val one = updater(); one.look(); Thread.sleep(100); assertTrue(asked.none { ".apk" in it.first }); assertTrue(android.given.isEmpty())
        // Canceled in the middle: offered as before, and nothing of it is left.
        val gate = java.util.concurrent.CountDownLatch(1); hold = { gate.await() }; one.update(); until("half of it has come") { (one.state.value as? UpdateState.Downloading)?.fraction?.let { it > 0.3f } == true }
        one.cancel(); gate.countDown(); hold = null; assertTrue(over(one) is UpdateState.Ready); assertTrue(folder.walkTopDown().none { it.isFile }); assertTrue(android.given.isEmpty())
        // A save is on its way: the file waits for it.
        idle = false; one.update(); until("it is whole") { one.state.value is UpdateState.Installing }; Thread.sleep(500); assertTrue(android.given.isEmpty(), "handed over while a save was on its way")
        idle = true; until("Android has it") { android.given.isNotEmpty() }; assertTrue(android.given.single().contentEquals(content))
    }

    @Test
    fun `a file that is not what the page names, not this app, not newer or signed by another is deleted, never installed, and not tried again`() {
        fun refused(what: String, change: () -> Unit) {
            served = content; size = content.size.toLong(); sha = "sha256:" + sum(content); android.inside = Apk("the.app", 3, setOf("signer")); kept = null; change()
            val one = updater(); one.look(opened = true); one.update()
            assertEquals(UpdateState.Failed(one.state.value.of ?: error(what), "The file is not genuine", again = false).let { it.why to it.again }, (over(one) as? UpdateState.Failed)?.let { it.why to it.again }, what)
            assertTrue(folder.walkTopDown().none { it.isFile }, "$what: the file is still there"); assertTrue(android.given.isEmpty(), "$what: it was installed")
            one.update(); Thread.sleep(100); assertTrue(one.state.value is UpdateState.Failed, "$what: tried again"); one.passed(); assertEquals(UpdateState.None, one.state.value)
        }
        refused("other contents of the same size") { served = content.copyOf().also { it[299_999] = 1 } }
        refused("more than the page names") { served = content + ByteArray(5) }
        refused("no app") { android.inside = null }
        refused("another app") { android.inside = Apk("other.app", 3, setOf("signer")) }
        refused("the same version") { android.inside = Apk("the.app", 2, setOf("signer")) }
        refused("signed by another") { android.inside = Apk("the.app", 3, setOf("someone")) }
        refused("signed by another as well") { android.inside = Apk("the.app", 3, setOf("signer", "someone")) }
        refused("not signed") { android.inside = Apk("the.app", 3, emptySet()) }
    }

    @Test
    fun `an update that failed says its one reason and is tried again, and a no to Android's question leaves it as before`() {
        val one = updater(); one.look(); code = 500; one.update(); assertEquals("Download failed" to true, (over(one) as UpdateState.Failed).let { it.why to it.again })
        code = 200; size = content.size + 9L; kept = null; updater().let { short -> short.look(opened = true); short.update(); assertEquals("Download failed" to true, (over(short) as UpdateState.Failed).let { it.why to it.again }, "cut off on the way") }
        size = 4_000_000_000_000_000L; kept = null; updater().let { large -> large.look(opened = true); large.update(); assertEquals("Not enough storage" to true, (over(large) as UpdateState.Failed).let { it.why to it.again }) }
        size = content.size.toLong()
        for ((end, why) in listOf(Installer.End.DECLINED to null, Installer.End.NO_ROOM to "Not enough storage", Installer.End.REFUSED to "Android refused it")) {
            android.end = end; one.update(); until("Android's answer") { one.state.value.let { it is UpdateState.Ready || it is UpdateState.Failed && it.why == why } }
            assertEquals(why, (one.state.value as? UpdateState.Failed)?.why); assertTrue(folder.walkTopDown().none { it.isFile })
        }
    }

    @Test
    fun `the file is handed over only when no emulator is open and no save moves, however long that takes, and when the emulator is closed it goes on by itself`() {
        val one = updater(); one.look(); playing = true; one.update(); until("it is whole") { one.state.value is UpdateState.Installing }
        clock += 3 * 3_600_000L; Thread.sleep(700); assertTrue(android.given.isEmpty(), "the app was ended in the middle of a game"); assertTrue(one.state.value is UpdateState.Installing)
        // Closed: its save goes first, for as long as it moves.
        idle = false; playing = false; clock += 3 * 3_600_000L; Thread.sleep(700); assertTrue(android.given.isEmpty(), "the app was ended while a save was on its way")
        idle = true; until("Android has it") { android.given.isNotEmpty() }; assertEquals(1, android.given.size)
    }

    @Test
    fun `when Android's question is left open the version is offered as before once the app is looked at again, and a late answer does no harm`() {
        android.asks = true; val one = updater(); one.look(); one.update(); until("Android asks") { android.given.size == 1 }
        // For as long as the player is with Android's question nothing changes.
        Thread.sleep(500); assertTrue(one.state.value is UpdateState.Installing)
        one.look(); until("it is offered again") { one.state.value is UpdateState.Ready }
        val first = android.late!!; first(Installer.End.DECLINED); assertTrue(one.state.value is UpdateState.Ready)
        // Pressed again: the answer to the first question is not taken for one to the second, and the second file stays.
        val gate = java.util.concurrent.CountDownLatch(1); hold = { gate.await() }; one.update(); until("half of it has come") { (one.state.value as? UpdateState.Downloading)?.fraction?.let { it > 0.3f } == true }
        first(Installer.End.REFUSED); assertTrue(one.state.value is UpdateState.Downloading, "a late answer stopped the next try"); gate.countDown(); hold = null
        until("Android asks again") { android.given.size == 2 }; assertTrue(android.given.last().contentEquals(content)); android.late!!(Installer.End.REFUSED); assertEquals("Android refused it", (one.state.value as UpdateState.Failed).why)
        // Without a question the player is not waited for: looked at meanwhile, it goes on.
        android.asks = false; one.update(); until("Android has it") { android.given.size == 3 }; one.look(); Thread.sleep(600); assertTrue(one.state.value is UpdateState.Installing)
    }

    @Test
    fun `the card of an update comes after every other, that of one that failed after a failed download, and each has its one button`() {
        val new = Release("0.2.2", 24L shl 20, "", ""); fun card(state: UpdateState, facts: BottomCards.Facts = BottomCards.Facts()) = BottomCards.all(facts.copy(update = state))
        val busy = BottomCards.Facts(server = false, standing = LookEnd.NO_ANSWER, failedDownloads = listOf(BottomCards.GameFile("gba/A.gba", "A", "gba", 5)), moving = Engine.MovingSave(true, "Game", "Game.srm", "retroarch", 5))
        assertEquals(BottomCards.Kind.UPDATE, card(UpdateState.Ready(new), busy).last().kind); assertEquals(1, card(UpdateState.Ready(new), busy).count { it.kind == BottomCards.Kind.UPDATE })
        assertEquals(listOf(BottomCards.Kind.DOWNLOAD_FAILED, BottomCards.Kind.UPDATE_FAILED, BottomCards.Kind.SERVER_AWAY), card(UpdateState.Failed(new, "Download failed", true), busy).map { it.kind }.drop(1).take(3))
        fun said(state: UpdateState) = card(state).single().let { listOf(it.name, it.file, it.first, it.second, it.button) to BottomCards.act(it) }
        assertEquals(listOf("PixelRelay", "Version 0.2.2", "Update ready", "24 MB", "Update") to BottomCards.Act.Update, said(UpdateState.Ready(new)))
        assertEquals(listOf("PixelRelay", "Version 0.2.2", "Downloading", "", "Cancel") to BottomCards.Act.CancelUpdate, said(UpdateState.Downloading(new, 0.4f)))
        assertEquals(listOf("PixelRelay", "Version 0.2.2", "Not updated", "Not enough storage", "Retry") to BottomCards.Act.Update, said(UpdateState.Failed(new, "Not enough storage", true)))
        assertEquals(listOf("PixelRelay", "Version 0.2.2", "Not updated", "The file is not genuine", null) to null, said(UpdateState.Failed(new, "The file is not genuine", false)))
        assertTrue(card(UpdateState.None).isEmpty())
    }

    @Test
    fun `a newer version of the app is asked for somewhere else only by a debug build, and only on this handheld itself`() {
        val own = "http://127.0.0.1:8793/latest.json"
        assertEquals(own, Updates.trial(own, debuggable = true))
        assertNull(Updates.trial(own, debuggable = false), "a build that is published takes no other address")
        for (other in listOf("http://192.0.2.10:8793/latest.json", "https://example.com/latest.json", "http://127.0.0.1.example.com:80/x", "http://127.0.0.1:8793/a/../b", "", null))
            assertNull(Updates.trial(other, debuggable = true), "$other")
    }
}
