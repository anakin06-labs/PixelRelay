package io.github.anakin06labs.pixelrelay.app.screens

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import io.github.anakin06labs.pixelrelay.app.*
import io.github.anakin06labs.pixelrelay.core.Because
import io.github.anakin06labs.pixelrelay.core.Calm
import io.github.anakin06labs.pixelrelay.core.CardBuilder
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.HttpResponse
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.Stand
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * How a save stands is decided in one place, every place shows that, and it is shown calmly (PR-SYNC-4.1, PR-SYNC-5, PR-SAFE-2, PR-SCREEN-3).
 * The numbers are the real ones, the clock is the test's own.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CalmStatusTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)
    private val engine get() = stage.engine
    private val server get() = stage.server
    private val app get() = RuntimeEnvironment.getApplication()
    @Volatile private var now = 1_000_000L

    @After
    fun close() = stage.close()

    // ---- what is seen ----

    private val retroArch = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, "com.retroarch.aarch64", "RetroArch", null)
    private fun status() = engine.snapshot.value.statuses.single { it.title == "Game" }

    private var title = "Game"
    /** What each place says of the one save there is, in one word each: they have to be the same word. */
    private fun places(): Map<String, String> {
        val facts = engine.cardFacts(app); val light = engine.light(retroArch)!!
        val entries = engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses)
        val game = engine.homeGames(entries).single { it.title == title }
        fun of(sign: Sign?) = when (sign) { Sign.SYNCED -> "synced"; Sign.AWAY -> "away"; Sign.CHECKING, Sign.UP, Sign.DOWN -> "moving"; Sign.WAITING -> "no save yet"; null -> "none"; else -> "needs" }
        return mapOf(
            "Home" to engine.tiles().single { it.id == Engine.RETROARCH }.let { of(HomePage.sign(it)) },
            "game" to of(engine.signOf(game)), "list" to of(engine.signOf(engine.games(entries, Engine.RETROARCH).single { it.key == game.key })),
            // His mark, by the bubble's own rule.
            "Disko" to of(DiskoBubbles.sign(DiskoBubbles.stand(light, engine.snapshot.value.statuses.firstOrNull { it.title == title }?.state, false, facts.standing).first)),
            "calls" to if (light.kind == Engine.Light.Kind.NEEDS) "needs" else "",
            "card" to if (facts.standing.away || facts.failedSyncs.isNotEmpty()) "away" else if (facts.decisions.isNotEmpty()) "needs" else "",
            "counted" to if (engine.tiles().any { "decision" in it.words }) "needs" else "",
        ).filterValues { it.isNotEmpty() }
    }
    private val seen = mutableListOf<String>()
    /** Everything is looked at once: one word for all of it, and a change is one change however many places show it. */
    private fun draw(): String {
        engine.again(); val said = places(); assertEquals("two places differ: $said", 1, said.values.toSet().size)
        return said.values.first().also { if (seen.lastOrNull() != it) seen += it }
    }
    private fun pass(millis: Long) { val end = now + millis; while (now < end) { now += 1_000; draw() } }

    // ---- what happens ----

    private fun begin() {
        now = 1_000_000; seen.clear(); stage.calm = { Calm { now } }
        stage.setUp(emulators = listOf(Engine.RETROARCH to "RetroArch")); engine.store.setFlag("live:retroarch", true); look(); now += 60_000; look(); now += 60_000
        assertEquals("synced", draw())
    }
    private fun look() { engine.sync(); stage.until("the look ends") { !engine.snapshot.value.running }; Thread.sleep(150); stage.until("the states are looked at") { !engine.busy } }
    /** The game saves: the emulator is seen to write it. */
    private fun play(seed: Int) { val file = stage.saveFile("Game"); file.writeBytes(ByteArray(400) { (it * seed % 250 + 1).toByte() }); engine.found(Engine.RETROARCH, file); engine.wrote(Engine.RETROARCH) }
    /** Long enough after the write for the save to be read. */
    private fun quiet() = Thread.sleep(2_700)

    @Test
    fun `short breaks change nothing on any place, a long one changes all once, and so does its end`() {
        begin()
        for (length in 1..10) {
            server.down = true; assertFalse(engine.serverMoved()); assertTrue("asked again soon, though nothing is said", engine.inBreak); draw()
            if (length % 3 == 0) look()
            pass(length * 1_000L); server.down = false; assertTrue("a look is owed once it answers again", engine.serverMoved()); draw(); look(); pass(60_000L - length * 1_000L)
        }
        assertEquals(listOf("synced"), seen); val told = engine.activity.entries().size
        server.down = true; engine.serverMoved(); pass(29_000); look(); draw(); assertEquals(listOf("synced"), seen)
        pass(3_000); assertEquals(listOf("synced", "away"), seen); assertFalse(engine.calledSynced(status())); assertFalse(engine.inBreak)
        // However long it lasts, and however often it is looked at.
        repeat(3) { look(); engine.serverMoved(); pass(60_000) }; assertEquals(2, seen.size); assertEquals("said more than once", 1, engine.activity.entries().size - told)
        // It answers: nothing is said before the look is over.
        server.down = false; assertTrue(engine.serverMoved()); pass(5_000); assertEquals("away", seen.last()); look(); pass(5_000); assertEquals(listOf("synced", "away", "synced"), seen)
    }

    @Test
    fun `one save makes two changes at every place, and is not called synced before the server has it`() {
        begin()
        val go = CountDownLatch(1); val there = CountDownLatch(1)
        server.trouble = { if (it.startsWith("POST /api/saves") && "downloaded" !in it) { there.countDown(); go.await(20, TimeUnit.SECONDS) }; null }
        play(9); assertEquals("moving", draw()); quiet(); val work = thread { look() }; assertTrue(there.await(15, TimeUnit.SECONDS))
        pass(20_000); assertEquals(listOf("synced", "moving"), seen); go.countDown(); work.join(20_000); pass(3_000)
        assertEquals(listOf("synced", "moving", "synced"), seen); assertEquals("Uploaded.", status().detail)
        // The looks after it are not seen.
        repeat(3) { look(); pass(20_000) }; assertEquals(3, seen.size)
    }

    @Test
    fun `a save made in a break is on its way at once and says that the server is away only once the break has lasted, and with the server known to be away from the beginning`() {
        begin(); server.down = true; engine.serverMoved(); pass(8_000); assertEquals(listOf("synced"), seen)
        play(9); assertEquals("moving", draw()); quiet(); look(); pass(15_000); assertEquals(listOf("synced", "moving"), seen); pass(10_000); assertEquals(listOf("synced", "moving", "away"), seen)
        play(11); draw(); quiet(); look(); pass(20_000); assertEquals(3, seen.size)
        server.down = false; assertTrue(engine.serverMoved()); look(); pass(5_000); assertEquals("synced", seen.last()); assertTrue(server.saves.last { it.romId == 5L }.data.contentEquals(stage.saveFile("Game").readBytes()))
    }

    @Test
    fun `a transfer that breaks off is tried again before anything is said, and said after three tries`() {
        begin(); var refuse = 1; val ended = engine.ended.value
        server.trouble = { if (it.startsWith("POST /api/saves") && "downloaded" !in it && refuse-- > 0) throw IOException("connection reset") else null }
        play(9); draw(); quiet(); look(); assertEquals("moving", draw()); assertTrue("it is tried again soon", engine.snapshot.value.settling || engine.inBreak); assertEquals("said to be over", ended, engine.ended.value)
        now += 5_000; look(); pass(3_000); assertEquals(listOf("synced", "moving", "synced"), seen)
        // An answer that is an error, each time.
        server.trouble = { if (it.startsWith("POST /api/saves") && "downloaded" !in it) HttpResponse(500, "{}".toByteArray()) else null }
        play(13); draw(); quiet(); repeat(5) { look(); pass(8_000); assertNotEquals("synced", seen.last()) }
        assertEquals("away", seen.last()); assertEquals("said once", 5, seen.size); assertEquals(Because.FAILED, engine.standOf(status())!!.because)
        // One more try is not a change; the one that is through is.
        repeat(2) { look(); pass(10_000) }; assertEquals(5, seen.size); server.trouble = { null }; look(); pass(5_000); assertEquals(6, seen.size); assertEquals("synced", seen.last())
    }

    @Test
    fun `an answer that is an error counts as none, for the save files as for the list of games`() {
        for (asked in listOf("GET /api/saves", "GET /api/platforms")) {
            begin(); server.trouble = { if (it.startsWith(asked)) HttpResponse(500, "{}".toByteArray()) else null }
            server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 55 }); look(); draw(); assertEquals(listOf("synced"), seen); pass(32_000); assertEquals("$asked", listOf("synced", "away"), seen)
            assertEquals("Server not reached", BottomCards.first(engine.cardFacts(app))!!.first)
            server.trouble = { null }; look(); pass(5_000); assertEquals("synced", seen.last()); assertEquals(55, stage.saveFile("Game").readBytes()[0].toInt()); stage.close(); server.saves.clear()
        }
    }

    @Test
    fun `the player's own Sync is answered as soon as its tries are over`() {
        begin(); server.down = true; engine.pressed = true; look(); assertEquals("away", draw()); assertEquals(2, seen.size)
    }

    @Test
    fun `an app started anew while the server is away goes on saying so, and one that knew it reached does not start with a warning`() {
        begin(); server.down = true; val anew = Engine.forTest(app, Calm { now }); assertEquals(LookEnd.FINE, anew.standing); anew.sync(); assertEquals(LookEnd.FINE, anew.standing); now += 31_000; anew.again(); assertEquals(LookEnd.NO_ANSWER, anew.standing)
        assertEquals("the train without a network: no Synced first", LookEnd.NO_ANSWER, Engine.forTest(app, Calm { now }).standing)
    }

    @Test
    fun `a memory card's save the server gives no answer for is not called synced once the break has lasted`() {
        for (broken in listOf<() -> HttpResponse?>({ throw IOException("connection reset") }, { HttpResponse(500, "{}".toByteArray()) })) {
            now = 1_000_000; stage.calm = { Calm { now } }; val theirs = CardBuilder.card(mapOf("BASLUS-20001-X" to mapOf("data" to ByteArray(3000) { 5 }))); val image = disc(); var bad = false
            stage.setUp(emulators = listOf("nethersx2" to "NetherSX2")) { server.games += FakeServer.Game(8, "ps2", "Racer"); server.gameData["Racer"] = image; File(stage.games, "ps2/Racer.iso").apply { parentFile!!.mkdirs(); writeBytes(image) } }
            val old = server.trouble; server.trouble = { asked ->
                when {
                    "/api/roms?platform_ids" in asked && "with_files=true" in asked -> HttpResponse(200, "{\"items\":[{\"id\":8,\"fs_name_no_ext\":\"Racer\",\"fs_name\":\"Racer.iso\",\"fs_size_bytes\":${image.size},\"save_target\":\"BASLUS-20001\",\"files\":[{\"id\":80,\"file_name\":\"Racer.iso\",\"file_size_bytes\":${image.size}}]}],\"total\":1}".toByteArray())
                    "/api/channels" in asked && bad -> broken()
                    "/api/channels" in asked -> HttpResponse(200, "[{\"id\":\"c1\",\"rom_file_id\":80,\"label\":\"nethersx2\",\"is_own\":true,\"current_snapshot_id\":1,\"current\":{\"id\":1,\"channel_id\":\"c1\",\"save\":{\"id\":900,\"content_hash\":\"${RommClient.md5(theirs)}\",\"updated_at\":\"2026-01-01T00:00:00\"}}}]".toByteArray())
                    "/api/saves/900/content" in asked -> HttpResponse(200, theirs)
                    else -> old(asked)
                }
            }
            val file = File(stage.saves, "memcards/Mcd001.ps2").apply { parentFile!!.mkdirs(); writeBytes(theirs); setLastModified(System.currentTimeMillis() - 600_000) }
            Foreground.frontForTest = { "home" }; engine.library.refreshNow(); engine.give("nethersx2", file.parentFile!!.invariantSeparatorsPath, "NetherSX2", byHand = false); engine.store.setFlag("live:nethersx2", true)
            look(); look(); now += 60_000; engine.again(); fun tile() = engine.tiles().single { it.id == "nethersx2" }
            assertEquals(Engine.Mark.SYNCED, tile().mark); bad = true; look(); engine.again(); assertEquals(Engine.Mark.SYNCED, tile().mark); now += 31_000; engine.again()
            assertNull(tile().mark); assertEquals(Engine.TileSay.NO_ANSWER, tile().say); assertTrue(engine.snapshot.value.statuses.none(engine::calledSynced)); bad = false; look(); now += 3_000; engine.again(); assertEquals(Engine.Mark.SYNCED, tile().mark); stage.close()
        }
    }
    private fun disc(): ByteArray {
        val image = ByteArray(2048 * 20); val order = java.nio.ByteBuffer.wrap(image).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        "CD001".toByteArray().copyInto(image, 16 * 2048 + 1); order.putInt(16 * 2048 + 156 + 2, 18); order.putInt(16 * 2048 + 156 + 10, 2048)
        val name = "SYSTEM.CNF;1".toByteArray(); val at = 18 * 2048; val text = "BOOT2 = cdrom0:\\SLUS_200.01;1\r\nVER = 1.00\r\n".toByteArray()
        image[at] = (33 + name.size + 1).toByte(); order.putInt(at + 2, 19); order.putInt(at + 10, text.size); image[at + 32] = name.size.toByte(); name.copyInto(image, at + 33); text.copyInto(image, 19 * 2048); return image
    }

    // ---- one word for each trouble, at every place ----

    /** Other's saves alone are here, as [make] leaves them. */
    private fun other(make: () -> Unit) {
        now = 1_000_000; seen.clear(); title = "Other"; stage.calm = { Calm { now } }
        stage.setUp(emulators = listOf(Engine.RETROARCH to "RetroArch")) { stage.saveFile("Game").delete(); make() }; engine.store.setFlag("live:retroarch", true)
    }

    @Test
    fun `a game with several saves of which none is known to be in use is not synced, the same at every place`() {
        other { for ((at, folder) in listOf("mGBA", "VBA-M").withIndex()) File(stage.saves, "retroarch/$folder/Other.srm").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(400) { (3 + 2 * at).toByte() }); setLastModified(System.currentTimeMillis() - 900_000 + at * 100_000) } }
        look(); look(); now += 60_000; assertEquals("away", draw()); assertEquals(Because.UNTOLD, engine.standOf(Engine.RETROARCH)!!.because)
        assertEquals("This save file is not synced", engine.tiles().single { it.id == Engine.RETROARCH }.words); assertEquals(listOf("away"), seen)
    }

    @Test
    fun `a save state that cannot go is not synced, the same at every place, and never a game with no save yet`() {
        val state = File(stage.saves, "states/mGBA/Other.state")
        other { state.apply { parentFile!!.mkdirs(); writeBytes(ByteArray(900) { 5 }); setLastModified(System.currentTimeMillis() - 600_000) } }
        engine.giveStates(File(stage.saves, "states").path); stage.until("the state goes up") { look(); server.states.isNotEmpty() }; look(); now += 60_000; assertEquals("synced", draw())
        java.io.RandomAccessFile(state, "rw").use { it.setLength(129L * 1024 * 1024) }; state.setLastModified(System.currentTimeMillis() - 200_000); look(); look(); now += 60_000
        assertEquals("away", draw()); assertEquals(Because.TOO_LARGE, engine.standOf(Engine.RETROARCH)!!.because)
        // One whose transfer fails, each time.
        state.writeBytes(ByteArray(900) { 7 }); state.setLastModified(System.currentTimeMillis() - 100_000); server.trouble = { if (it.startsWith("POST /api/states")) HttpResponse(500, "{}".toByteArray()) else null }
        repeat(3) { look(); draw(); now += 40_000 }; assertEquals("away", draw()); assertEquals(Because.FAILED, engine.standOf(Engine.RETROARCH)!!.because)
        // A save that is synced beside it does not hide it.
        server.trouble = { null }; look(); now += 40_000; assertEquals("synced", draw())
        // An older file of the same slot is left where it is, and nothing is wrong with the game for that.
        val older = File(stage.saves, "states/Other core/Other.state").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(900) { 3 }); setLastModified(System.currentTimeMillis() - 900_000) }
        look(); look(); now += 40_000; assertTrue("it was not seen", engine.states.value.any { it.older }); assertEquals("synced", draw()); assertTrue(older.isFile)
    }

    // ---- a choice between two saves ----

    /** Two different saves of the game, and the question is up. */
    private fun two() {
        now = 1_000_000; seen.clear(); server.saves.clear(); server.down = false; stage.calm = { Calm { now } }
        stage.setUp(emulators = listOf(Engine.RETROARCH to "RetroArch")); engine.store.setFlag("live:retroarch", true); stage.saveFile("Game").apply { writeBytes(ByteArray(400) { 9 }); setLastModified(System.currentTimeMillis() - 300_000) }
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 55 }); look(); assertEquals(GameState.CONFLICT, status().state); now += 60_000
    }
    private fun onServer() = server.saves.last { it.romId == 5L }.data[0].toInt()
    private fun here() = stage.saveFile("Game").readBytes()[0].toInt()

    @Test
    fun `a choice made without the server is kept and carried out once it answers, and asked again when one of the two has changed`() {
        for (choice in listOf(Choice.MINE, Choice.THEIRS)) {
            two(); server.down = true; engine.choose(status(), choice); engine.again()
            assertTrue("asked again at once", engine.snapshot.value.needUser.isEmpty()); assertNotEquals("said to have failed", Because.FAILED, engine.standOf(status())!!.because); assertNotEquals(Stand.SYNCED, engine.standOf(status())!!.stand); assertEquals(9, here())
            look(); assertTrue(engine.snapshot.value.needUser.isEmpty()); server.down = false; engine.serverMoved(); look()
            assertTrue(engine.snapshot.value.needUser.isEmpty()); val want = if (choice == Choice.MINE) 9 else 55; assertEquals(want, here()); assertEquals(want, onServer()); now += 3_000; engine.again(); assertTrue(engine.calledSynced(status())); stage.close()
            // The other handheld has saved since, or this one: the question comes back, and neither save is lost.
            for (side in listOf("there", "here")) {
                two(); server.down = true; engine.choose(status(), choice); server.down = false
                if (side == "there") server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 77 }) else stage.saveFile("Game").apply { writeBytes(ByteArray(400) { 11 }); setLastModified(System.currentTimeMillis() - 200_000) }
                look(); assertEquals("$choice, changed $side", GameState.CONFLICT, status().state); assertEquals(if (side == "here") 11 else 9, here()); assertEquals(if (side == "there") 77 else 55, onServer()); stage.close()
            }
        }
    }

    @Test
    fun `the server's empty save is put in place when the player picks it, and the one here is kept in the history first`() {
        begin(); val mine = stage.saveFile("Game").readBytes(); server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400)); look(); assertEquals("nothing goes over a save by itself", GameState.CONFLICT, status().state)
        engine.choose(status(), Choice.THEIRS); look(); assertTrue(engine.snapshot.value.needUser.isEmpty()); assertTrue(stage.saveFile("Game").readBytes().all { it == 0.toByte() })
        assertTrue(engine.ledger.look(status().key)!!.versions.any { engine.ledger.readVersion(status().key, it.hash).contentEquals(mine) })
    }

    @Test
    fun `the app counts by a clock that no change of the time of day moves`() {
        val own = Engine.forTest(app, null); assertEquals(android.os.SystemClock.elapsedRealtime(), own.calm.now())
        val before = own.calm.now(); org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(7)); assertEquals(before + 7_000, own.calm.now())
    }

    @Test
    fun `a save that was gone and comes back starts anew, and its old failures do not speak for it`() {
        begin(); server.trouble = { if (it.startsWith("POST /api/saves") && "downloaded" !in it) HttpResponse(500, "{}".toByteArray()) else null }
        play(9); draw(); quiet(); repeat(4) { look(); pass(10_000) }; assertEquals("away", seen.last())
        // Its game leaves the handheld with the save, and comes back with it: the first failure after that is not said at once.
        val rom = File(stage.games, "gba/Game.gba"); val data = rom.readBytes(); val save = stage.saveFile("Game").readBytes(); rom.delete(); stage.saveFile("Game").delete(); engine.library.refreshNow(); look(); look()
        assertTrue(engine.snapshot.value.statuses.toString(), engine.snapshot.value.statuses.none { it.title == "Game" })
        rom.writeBytes(data); engine.library.refreshNow(); stage.saveFile("Game").apply { writeBytes(save); setLastModified(System.currentTimeMillis() - 300_000) }
        look(); engine.again(); assertEquals("said before it was tried again", Stand.MOVING, engine.standOf(status())!!.stand)
        server.trouble = { null }; look(); now += 5_000; engine.again(); assertEquals(Stand.SYNCED, engine.standOf(status())!!.stand)
    }

    // ---- where a save was made ----

    @Test
    fun `no device is named for a save of which it is not known where it was made`() {
        begin(); server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 55 }); look(); assertEquals(55, here()); server.down = true
        fun rows() = historyFor(engine, Engine.RETROARCH, listOf(status()), emptyList(), null).rows
        assertTrue(rows().toString(), rows().single { it.current }.device == null); assertFalse(THIS_DEVICE in GamePage.rowFrom(rows().single { it.current }))
        // One played here since is this device's, server or not.
        play(9); quiet(); look(); assertEquals(THIS_DEVICE, rows().single { it.current }.device)
    }
}
