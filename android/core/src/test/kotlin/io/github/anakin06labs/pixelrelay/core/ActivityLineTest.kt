package io.github.anakin06labs.pixelrelay.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a line of the log is shown as (PR-SCREEN-5). The lines are ones the app writes, with other names and numbers in them. */
class ActivityLineTest {
    private fun of(said: String) = ActivityLine.of(1, said)

    @Test
    fun `a line about a save is its game and one or two words`() {
        val name = "Legend of Zelda, The - The Minish Cap (USA)"
        for ((said, word) in mapOf(
            "uploaded" to "Uploaded", "newer save downloaded" to "Downloaded", "newer save downloaded to the memory card" to "Downloaded",
            "an earlier save was restored at your request" to "Restored", "earlier save restored" to "Restored", "state 1 uploaded" to "State uploaded",
            "state auto downloaded" to "State downloaded", "save deleted from the server at your request" to "Deleted",
            "kept on this device. Its game is not on the server, so it cannot sync." to "Not on server",
        )) assertEquals(ActivityLine(1, About.SAVE, false, name, word), of("$name: $said"), said)
    }

    @Test
    fun `what went wrong with a save is a problem, and says why without sizes or times`() {
        val clash = of("Game (USA): The save here and the one on your server both changed since they last matched. Here: 131072 bytes. On the server: 131072 bytes, sent 2026-12-22 06:51 UTC.")
        assertEquals(ActivityLine(1, About.SAVE, true, "Game (USA)", "Both changed"), clash)
        assertEquals(ActivityLine(1, About.SAVE, true, "Game", "Not uploaded", "The save went back to an earlier version that was already backed up"), of("Game: not uploaded, the save went back to an earlier version that was already backed up"))
        assertEquals(ActivityLine(1, About.SAVE, true, "Game", "Save missing"), of("Game: the save is no longer on this device"))
        assertEquals(ActivityLine(1, About.SAVE, true, "Game", "Not synced", "Timeout"), of("Game: state 1 not synced, timeout"))
        // A reason nobody foresaw is still a problem with that game.
        assertEquals(ActivityLine(1, About.SAVE, true, "Game", "Not synced", "Broken pipe"), of("Game: Broken pipe"))
        assertEquals(ActivityLine(1, About.SAVE, true, "Game", "Not synced", "It is too large"), of("melonDS: one save is not synced (Game): it is too large."))
    }

    @Test
    fun `games that move are told apart from saves`() {
        assertEquals(ActivityLine(1, About.GAME, false, null, "1 game uploaded"), of("1 game uploaded."))
        assertEquals(ActivityLine(1, About.GAME, false, null, "3 games downloaded"), of("3 games downloaded."))
        assertEquals(ActivityLine(1, About.GAME, false, "Mine", "Upload scheduled"), of("Mine goes to your server later, while this device charges on Wi-Fi."))
        assertEquals(ActivityLine(1, About.GAME, false, "Mine", "Upload queued"), of("Mine: game going to your server, its save after it."))
        assertEquals(ActivityLine(1, About.GAME, false, "Mine", "Upload scheduled"), of("Mine: game scheduled to upload while charging on Wi-Fi."))
        assertEquals(ActivityLine(1, About.GAME, false, "Mine", "Upload queued"), of("Mine: game queued for upload."))
        assertEquals(ActivityLine(1, About.GAME, false, "Mine: Two", "Game uploaded"), of("Mine: Two: game uploaded."))
        assertEquals(ActivityLine(1, About.GAME, false, "Mine", "Game downloaded"), of("Mine: game downloaded."))
        assertEquals(ActivityLine(1, About.GAME, false, "Mine", "Game deleted"), of("Mine: game removed from this device."))
        // With its size and its folder, as the log keeps a game that arrived or went.
        assertEquals(ActivityLine(1, About.GAME, false, "Mine (USA)", "Game downloaded"), of("Mine (USA): game downloaded (1.9 GB · ROMs/ps2)."))
        assertEquals(ActivityLine(1, About.GAME, false, "Mine", "Game deleted"), of("Mine: game removed from this device (8 MB · ROMs/gba)."))
        assertEquals(ActivityLine(1, About.GAME, true, "Mine", "Not uploaded", "Timeout"), of("Could not upload Mine: timeout"))
    }

    @Test
    fun `a line about an emulator or the server is no game, and only a failure is a problem`() {
        for (said in listOf("RetroArch: saves found in SD card/saves, as its own settings say. Its saves are synced from now on.", "melonDS: 3 saves found in ROMs/nds.", "PPSSPP is off.", "Connected to http://server.", "Setup finished.", "Save states: 1 uploaded.")) {
            assertEquals(null, of(said).game, said); assertFalse(of(said).problem, said)
        }
        for (said in listOf("Offline. Will sync later.", "The server could not be reached: timeout", "RetroArch saves could not be synced: no space", "Server error: 500", "Memory card sync failed: closed", "Save states: 1 uploaded, 2 failed.")) {
            assertEquals(null, of(said).game, said); assertTrue(of(said).problem, said)
        }
    }
}
