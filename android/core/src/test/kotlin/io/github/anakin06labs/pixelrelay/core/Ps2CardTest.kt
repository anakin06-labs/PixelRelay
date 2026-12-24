package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue


class Ps2CardTest {
    private val burnout = mapOf("BASLUS-21242-BR" to mapOf("icon.sys" to ByteArray(964) { 3 }, "save.dat" to ByteArray(3000) { (it % 200).toByte() }))
    private val gta = mapOf("BASLUS-20552GTA40000" to mapOf("icon.sys" to ByteArray(964) { 5 }, "empty" to ByteArray(0)))

    @Test
    fun `every game's saves are found, with their files`() {
        val card = Ps2Card(CardBuilder.card(burnout + gta))
        assertTrue(card.formatted)
        assertEquals(listOf("BASLUS-21242-BR", "BASLUS-20552GTA40000"), card.folders().map { it.name })
        val save = card.foldersOf("BASLUS-21242").single()
        assertEquals(listOf("icon.sys", "save.dat"), save.files.map { it.first })
        assertContentEquals(ByteArray(3000) { (it % 200).toByte() }, save.files[1].second)
        assertEquals("2026-12-12 16:18:39", save.modified)
        assertEquals(0, card.foldersOf("BASLUS-20552").single().files.single { it.first == "empty" }.second.size)
    }

    @Test
    fun `card files with spare bytes after each page read the same`() {
        val plain = Ps2Card(CardBuilder.card(burnout + gta))
        val spare = Ps2Card(CardBuilder.card(burnout + gta, spare = true))
        assertEquals(Ps2Card.fingerprint(plain.foldersOf("BASLUS-21242")), Ps2Card.fingerprint(spare.foldersOf("BASLUS-21242")))
    }

    @Test
    fun `a game's fingerprint changes only when that game's saves do`() {
        val before = Ps2Card(CardBuilder.card(burnout + gta))
        val played = mapOf("BASLUS-21242-BR" to mapOf("icon.sys" to ByteArray(964) { 3 }, "save.dat" to ByteArray(3000) { (it % 199).toByte() }))
        val after = Ps2Card(CardBuilder.card(played + gta))
        assertNotEquals(Ps2Card.fingerprint(before.foldersOf("BASLUS-21242")), Ps2Card.fingerprint(after.foldersOf("BASLUS-21242")))
        assertEquals(Ps2Card.fingerprint(before.foldersOf("BASLUS-20552")), Ps2Card.fingerprint(after.foldersOf("BASLUS-20552")))
    }

    @Test
    fun `a game with no save on the card has no fingerprint, and a blank card has no games`() {
        assertEquals(null, Ps2Card.fingerprint(Ps2Card(CardBuilder.card(gta)).foldersOf("BASLUS-21242")))
        val blank = Ps2Card(ByteArray(8_650_752) { 0xFF.toByte() })
        assertFalse(blank.formatted)
        assertEquals(emptyList(), blank.folders())
    }

    @Test
    fun `a real card, when one is available on this machine, lists its games`() {
        // Runs only when a developer points PIXELRELAY_TEST_CARD at a card file of their own.
        val real = System.getenv("PIXELRELAY_TEST_CARD")?.let(::File)?.takeIf { it.isFile } ?: return
        val card = Ps2Card(real.readBytes())
        assertTrue(card.formatted)
        assertTrue(card.folders().isNotEmpty())
        assertTrue(card.folders().all { it.files.isNotEmpty() })
    }
}
