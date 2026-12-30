package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** RetroArch's save states kept with the games (PR-STATE-2.4). */
class BesideStatesTest {
    private val gba = RemoteRom(1, "gba", "Game"); private val snes = RemoteRom(2, "snes", "Aladdin"); private val genesis = RemoteRom(3, "genesis", "Aladdin")
    private val gbOne = RemoteRom(4, "gb", "Tetris"); private val gbaOne = RemoteRom(5, "gba", "Tetris")
    private var now = System.currentTimeMillis()

    /** Each game was played with one core, unless a test says more: that is what tells the core of a state in no core's folder. */
    private val CORE = mapOf("gba" to "mGBA", "gb" to "Gambatte", "snes" to "Snes9x", "genesis" to "Genesis Plus GX")

    private inner class Server : StateServer {
        val held = linkedMapOf<Pair<Long, String>, Pair<RemoteState, ByteArray>>()
        private var next = 1L
        override fun states() = held.values.map { it.first }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?): RemoteState =
            RemoteState(held[rom.id to fileName]?.first?.id ?: next++, rom.id, fileName, RommClient.md5(data), now, data.size.toLong(), core).also { held[rom.id to fileName] = it to data }
        override fun download(state: RemoteState) = held.getValue(state.romId to state.fileName).second
        fun of(rom: RemoteRom) = held.values.filter { it.first.romId == rom.id }.map { (state, data) -> state.folder to data[0].toInt() }
    }

    /** A device with its games as real files. [byCore] null: its states are in a folder of their own. */
    private inner class Device(val server: Server, var byCore: Boolean?, var byContent: Boolean = false, val roots: List<File> = listOf(folder())) {
        val states = folder(); val ledger = StateLedger(File(folder(), "states.json")); val kept = folder()
        val games = mutableListOf<Pair<LocalGame, RemoteRom?>>(); var played = emptyList<Played>()
        fun game(rom: RemoteRom, root: Int = 0, at: String = rom.platform) {
            val file = File(roots[root], "$at/${rom.nameNoExtension}.rom").apply { parentFile.mkdirs(); writeText("a game") }
            games += LocalGame(Systems.canon(rom.platform), file.name, file.path, file.length()) to rom
        }
        fun file(path: String, root: Int = 0) = File(if (byCore == null) states else roots[root], path)
        fun put(path: String, fill: Int, root: Int = 0) { now += 120_000; file(path, root).apply { parentFile.mkdirs(); writeBytes(ByteArray(300) { fill.toByte() }); setLastModified(now - 60_000) } }
        fun at(path: String, root: Int = 0): Int? = file(path, root).takeIf { it.isFile }?.readBytes()?.get(0)?.toInt()
        fun sync(): List<StateOutcome> {
            val tree = BesideTree(roots); val beside = BesideStates(roots)
            val choice = RetroArchChoice(played, if (byCore != null) { game -> tree.nameOf(File(game.path))?.substringBeforeLast('/', "") } else null)
            return StateSyncRunner(ledger, listOf(gba, snes, genesis, gbOne, gbaOne), server, kept, GamesByName(games.map { it.first }, KnownTies(games.toList()), choose = { found, save -> choice(found, save) }), quietMillis = 0, clock = { now },
                places = byCore?.let { StatePlaces(beside, SaveSorting(it, byContent, besideGames = true), played) },
                cores = StateCores(played.ifEmpty { games.map { (game, _) -> File(game.path).let { Played(it.nameWithoutExtension, it.parentFile.name, CORE.getValue(game.system), it.name, null, it.path) } } }),
            ).run(if (byCore == null) PlainStateFolder(states) else beside).map { it.outcome }
        }
    }
    private fun folder() = Files.createTempDirectory("beside").toFile()

    @Test
    fun `a save state goes between a device that keeps states with the games and one that has a folder for them, both ways, however each sorts them`() {
        for (byContent in listOf(false, true)) {
            val sub = if (byContent) "gba/" else ""
            // Sorted by core on both.
            var server = Server(); var a = Device(server, true, byContent).apply { game(gba) }; var b = Device(server, null).apply { game(gba) }
            a.put("gba/${sub}mGBA/Game.state1", 1); a.sync(); assertEquals(listOf<Pair<String?, Int>>("mGBA" to 1), server.of(gba))
            b.sync(); assertEquals(1, b.at("mGBA/Game.state1"))
            b.put("mGBA/Game.state1", 2); b.sync(); a.sync(); assertEquals(2, a.at("gba/${sub}mGBA/Game.state1"))
            b.put("mGBA/Game.state.auto", 3); b.sync(); a.sync(); assertEquals(3, a.at("gba/${sub}mGBA/Game.state.auto"))
            assertEquals(setOf(StateOutcome.IN_SYNC), (a.sync() + b.sync()).toSet())
            // Not sorted by core with the games: its console's folder is nothing to the other device, and its core goes along beside it.
            server = Server(); a = Device(server, false, byContent).apply { game(gba) }; b = Device(server, null).apply { game(gba) }
            a.put("gba/${sub}Game.state", 4); a.sync(); assertEquals(listOf<Pair<String?, Int>>("/mGBA" to 4), server.of(gba))
            b.sync(); assertEquals(4, b.at("Game.state"))
            b.put("Game.state", 5); b.sync(); a.sync(); assertEquals(5, a.at("gba/${sub}Game.state"))
            b.put("mGBA/Game.state2", 6); b.sync(); a.sync(); assertEquals(6, a.at("gba/${sub}Game.state2")); assertFalse(File(a.roots[0], "gba/${sub}mGBA").exists())
            assertEquals(setOf(StateOutcome.IN_SYNC), (a.sync() + b.sync()).toSet())
        }
    }

    @Test
    fun `a state that came without its core goes to the core its game is played with here, and waits while nothing tells which`() {
        for (sent in listOf(null, "gba")) {
            val server = Server(); val a = Device(server, true).apply { game(gba) }
            server.upload(gba, "Game.state", ByteArray(300) { 7 }, sent)
            assertEquals(listOf(StateOutcome.WAITING), a.sync()); assertNull(a.at("gba/Game.state"), "RetroArch would not look there")
            a.played = listOf(Played("Game", "gba", "gpSP")); assertEquals(listOf(StateOutcome.RECEIVED), a.sync()); assertEquals(7, a.at("gba/gpSP/Game.state"))
        }
        // Another core's is never put where this one's are.
        val server = Server(); val a = Device(server, true).apply { game(gba); played = listOf(Played("Game", "gba", "gpSP")) }
        server.upload(gba, "Game.state", ByteArray(300) { 8 }, "mGBA"); a.sync()
        assertEquals(8, a.at("gba/mGBA/Game.state")); assertNull(a.at("gba/gpSP/Game.state"))
    }

    @Test
    fun `a state that came without its core goes to the core whose folder has its game's states, though another game was tried with another core since`() {
        val server = Server(); val a = Device(server, true).apply { game(gba) }; a.put("gba/mGBA/Game.state1", 1); a.played = listOf(Played("Another", "gba", "gpSP")); a.sync()
        server.upload(gba, "Game.state2", ByteArray(300) { 7 }, null); a.sync(); assertEquals(7, a.at("gba/mGBA/Game.state2")); assertNull(a.at("gba/gpSP/Game.state2"), "its game is not opened there")
    }

    @Test
    fun `of two games of one name that one core could play, a state that arrives goes to the core its own game was played with, whichever was played last`() {
        val server = Server(); val a = Device(server, true).apply { game(gbOne); game(gbaOne) }
        fun line(rom: RemoteRom, core: String) = File(a.roots[0], "${rom.platform}/Tetris.rom").let { Played("Tetris", rom.platform, core, it.name, null, it.path) }
        val lines = listOf(line(gbaOne, "mGBA"), line(gbOne, "Gambatte"))
        for ((round, order) in listOf(lines, lines.reversed()).withIndex()) {
            a.played = order; now += 600_000; server.upload(gbOne, "Tetris.state", ByteArray(300) { (10 + round).toByte() }, null); server.upload(gbaOne, "Tetris.state", ByteArray(300) { (20 + round).toByte() }, null); a.sync()
            assertEquals(10 + round, a.at("gb/Gambatte/Tetris.state")); assertEquals(20 + round, a.at("gba/mGBA/Tetris.state")); assertNull(a.at("gb/mGBA/Tetris.state"), "it went to the core of the other game")
        }
        // Each goes back up as its own game's.
        a.put("gb/Gambatte/Tetris.state", 30); a.put("gba/mGBA/Tetris.state", 40); a.sync(); assertEquals(listOf(30, 40), listOf(gbOne, gbaOne).map { server.of(it).single().second })
    }

    @Test
    fun `in two games folders each state is with its own game, and two games of one name keep theirs apart`() {
        val server = Server()
        val a = Device(server, false, roots = listOf(folder(), folder())).apply { game(snes); game(genesis, 1); game(gba, 1, at = "") }
        val b = Device(server, true, roots = listOf(folder(), folder())).apply { game(genesis); game(snes, 1); game(gba) }
        b.played = listOf(Played("Aladdin", "snes", "Snes9x"), Played("Aladdin", "genesis", "Genesis Plus GX"), Played("Game", "gba", "mGBA"))
        a.put("snes/Aladdin.state", 1); a.put("genesis/Aladdin.state", 2, 1); a.put("Game.state", 3, 1); a.sync()
        assertEquals(listOf(listOf(1), listOf(2), listOf(3)), listOf(snes, genesis, gba).map { rom -> server.of(rom).map { it.second } })
        b.sync()
        assertEquals(listOf(1, 2, 3), listOf(b.at("snes/Snes9x/Aladdin.state", 1), b.at("genesis/Genesis Plus GX/Aladdin.state"), b.at("gba/mGBA/Game.state")))
        b.put("snes/Snes9x/Aladdin.state", 4, 1); b.put("gba/mGBA/Game.state", 5); b.sync(); a.sync()
        assertEquals(listOf(4, 2, 5), listOf(a.at("snes/Aladdin.state"), a.at("genesis/Aladdin.state", 1), a.at("Game.state", 1)))
        // The game of one is gone and its state was left: it is not taken for the other game of that name.
        a.games.removeAll { it.second == snes }; a.put("snes/Aladdin.state", 9); a.sync(); a.sync()
        assertEquals(listOf(2), server.of(genesis).map { it.second }); assertEquals(listOf(4), server.of(snes).map { it.second })
    }

    @Test
    fun `while a games folder is out no state is sent, fetched, written over or taken for deleted`() {
        val server = Server(); val a = Device(server, false, roots = listOf(folder(), folder())).apply { game(snes); game(gba, 1) }
        a.put("snes/Aladdin.state", 1); a.put("gba/Game.state", 2, 1); a.sync()
        val card = a.roots[1]; val out = File(card.path + "-out"); assertTrue(card.renameTo(out))
        now += 600_000; server.upload(gba, "Game.state", ByteArray(300) { 6 }, null); server.upload(snes, "Aladdin.state", ByteArray(300) { 5 }, null)
        val before = server.held.toMap()
        assertFailsWith<java.io.IOException> { a.sync() }
        assertFailsWith<java.io.IOException> { BesideStates(a.roots).write("~2/gba/Game.state", ByteArray(9), 0) }
        assertEquals(before, server.held.toMap()); assertEquals(1, a.at("snes/Aladdin.state")); assertFalse(card.exists(), "a folder was made where the card was")
        assertTrue(out.renameTo(card)); assertEquals(2, a.at("gba/Game.state", 1))
        assertEquals(setOf(StateOutcome.RECEIVED), a.sync().toSet()); assertEquals(6, a.at("gba/Game.state", 1)); assertEquals(5, a.at("snes/Aladdin.state"))
        assertFailsWith<java.io.IOException> { BesideStates(emptyList()).files() }
    }

    @Test
    fun `beside the games only files named as RetroArch names a state are its states`() {
        val root = folder()
        fun put(path: String) = File(root, path).apply { parentFile.mkdirs(); writeText("x") }
        for (path in listOf("gba/Game.state", "gba/Game.state3", "gba/mGBA/Game.state.auto", "gba/Game.state.png", "gba/Game.srm", "gba/Game.gba", "nds/Game.ml1", "gba/Game.ss0", "gc/GAFE01.s00", "states/gba/Game.state", ".trash/Game.state")) put(path)
        assertEquals(setOf("gba/Game.state", "gba/Game.state3", "gba/mGBA/Game.state.auto"), BesideStates(listOf(root)).files().keys)
    }
}
