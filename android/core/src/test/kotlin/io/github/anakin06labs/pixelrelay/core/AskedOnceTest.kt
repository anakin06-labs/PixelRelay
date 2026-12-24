package io.github.anakin06labs.pixelrelay.core

import kotlin.test.Test
import kotlin.test.assertEquals

class AskedOnceTest {
    @Test fun `memory card saves of many games are asked for in one question, and a game that is gone takes none with it`() {
        val asked = mutableListOf<String>(); var gone = -1L
        fun line(id: Long) = "{\"id\":\"c$id\",\"rom_file_id\":$id,\"label\":\"armsx2\",\"is_own\":true,\"current_snapshot_id\":$id,\"current\":{\"id\":$id,\"channel_id\":\"c$id\",\"save\":{\"id\":${id + 500},\"content_hash\":\"AB\"}}}"
        val romm = RommClient("http://x", "t", HttpTransport { _, url, _, _ ->
            asked += url
            val ids = Regex("rom_file_id=(\\d+)").findAll(url).map { it.groupValues[1].toLong() }.toList()
            if (gone in ids) HttpResponse(404, "{}".toByteArray()) else HttpResponse(200, ids.joinToString(",", "[", "]", transform = ::line).toByteArray())
        }).forCards("armsx2")
        val games = (1L..40L).map { CardGame(RemoteRom(it, "ps2", "Game $it"), "BASLUS-$it", it) }
        assertEquals(40, romm.channelSaves(games).size); assertEquals(1, asked.size)
        assertEquals(503, romm.channelSaves(games).getValue(3).saveId)
        val before = romm.cardsMark(games); assertEquals(before, romm.cardsMark(games))
        gone = 7; assertEquals((1L..40L).toSet() - 7, romm.channelSaves(games).keys)
        kotlin.test.assertNotEquals(before, romm.cardsMark(games))
    }

    @Test fun `a list is asked for again once something was sent`() {
        val asked = mutableListOf<String>()
        var code = 200; var page = false
        val look = AskedOnce { method, url, _, _ -> asked += "$method $url"; HttpResponse(code, (if (page) "<html>" else "[${asked.size}]").toByteArray()) }
        fun get(url: String) = look.send("GET", url, emptyMap(), null).text
        assertEquals(get("/api/saves"), get("/api/saves")); assertEquals(1, asked.size)
        look.send("POST", "/api/saves", emptyMap(), ByteArray(1))
        assertEquals("[3]", get("/api/saves"))
        // What a save holds is never kept, nor an answer that was a refusal.
        get("/api/saves/1/content"); get("/api/saves/1/content"); assertEquals(5, asked.size)
        code = 503; get("/api/states"); code = 200; assertEquals("[7]", get("/api/states"))
        page = true; get("/api/platforms"); look.forget(); page = false; assertEquals("[9]", get("/api/platforms"))
    }
}
