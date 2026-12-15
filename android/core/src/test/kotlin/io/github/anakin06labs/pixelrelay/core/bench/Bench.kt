package io.github.anakin06labs.pixelrelay.core.bench

import io.github.anakin06labs.pixelrelay.core.BackupLedger
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.LineServer
import io.github.anakin06labs.pixelrelay.core.LineSync
import io.github.anakin06labs.pixelrelay.core.RemoteRom
import io.github.anakin06labs.pixelrelay.core.RemoteSave
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.SaveServer
import io.github.anakin06labs.pixelrelay.core.SyncRunner
import io.github.anakin06labs.pixelrelay.core.UploadResult
import java.io.File
import java.nio.file.Files

/*
 * THE TEST BENCH
 *
 * What it is for: finding out, on a PC and in seconds, whether the rules of sync hold for devices that
 * are not the developer's own. It is made to be added to. When an emulator is added, or how one keeps
 * its saves changes:
 *
 *   1. Add its layouts to LayoutCatalogue.kt: each is a line or two saying which folder its user gave
 *      it and where it keeps its saves there.
 *   2. If it has a new kind of fact that decides its line on the Saves page, add the fact to RowFacts
 *      and say in RowsExhaustiveTest what must always hold. Every combination is tried by itself.
 *   3. Run it:  gradlew :core:test --tests "*bench*"      (BENCH_RUNS=2000 for a long run)
 *
 * The parts:
 *   RowsExhaustiveTest    every combination of facts about an emulator, against what must always hold.
 *   LayoutCatalogueTest   each layout in the catalogue: the folder given, and the saves found in it.
 *   SyncSimTest           two or three devices and a server through random plays and syncs, and each
 *                         layout set up and synced against a device that was there first.
 *
 * Where it sits: this is the first of three tiers. The second runs the app's own engine on a PC
 * (android/app/src/test). The third drives a real device (android/qa). docs/RULES.md lists every rule
 * with the checks that prove it, and android/qa/report.py prints them with a tick each.
 */

/**
 * A stand-in server that keeps every version it is sent. As the real one does, it keeps a separate
 * history for each line of saves: one line for each folder a save sits in.
 */
class SimServer : LineServer {
    /** Every version ever sent, by line and then by game, oldest first. */
    val versions = mutableMapOf<String, MutableMap<Long, MutableList<Pair<RemoteSave, ByteArray>>>>()
    var uploads = 0
    private var nextId = 1L

    override fun lines(): Set<String> = versions.filterValues { it.isNotEmpty() }.keys

    override fun server(line: String): SaveServer = object : SaveServer {
        private val mine get() = versions.getOrPut(line) { mutableMapOf() }
        override fun currentSaves(): Map<Long, RemoteSave> = mine.mapValues { it.value.last().first }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
            val save = RemoteSave(nextId++, rom.id, RommClient.md5(data), "t%08d".format(nextId), fileName, data.size.toLong(), null)
            mine.getOrPut(rom.id) { mutableListOf() } += save to data
            uploads++
            return UploadResult.Stored(save.id)
        }
        override fun download(save: RemoteSave): ByteArray = mine.getValue(save.romId).first { it.first.id == save.id }.second
        override fun deleteAll(romId: Long) { mine.remove(romId) }
    }

    /** Every content the server has ever been sent, by its MD5. */
    fun everHeld(): Set<String> = versions.values.flatMap { it.values.flatten() }.map { it.first.md5 }.toSet()

    /** The newest save of a game in one line, or null when that line has none. */
    fun current(romId: Long, line: String): ByteArray? = versions[line]?.get(romId)?.last()?.second

    /** Every line that holds a save of this game. */
    fun linesOf(romId: Long): List<String> = versions.filterValues { romId in it }.keys.sorted()
}

/** A clock every device and ledger in one test shares. */
class SimClock(var now: Long = 100_000_000L) { fun pass(minutes: Int = 5) { now += minutes * 60_000L } }

/**
 * How RetroArch on one device lays its saves out: this is what the emulator itself does when a game is
 * played, and it is not something the app chooses.
 */
class Habit(
    val name: String,
    /** The folder a system's saves go in on this device, or null for the top of the saves folder. */
    val folderFor: (String) -> String?,
) 

object Habits {
    private val coresA = mapOf("gba" to "mGBA", "snes" to "Snes9x", "genesis" to "Genesis Plus GX", "nes" to "Mesen", "psx" to "Beetle PSX")
    private val coresB = mapOf("gba" to "gpSP", "snes" to "bsnes", "genesis" to "PicoDrive", "nes" to "Nestopia", "psx" to "PCSX-ReARMed")
    val FLAT = Habit("flat") { null }
    val BY_CORE = Habit("sorted by emulator core") { coresA.getValue(it) }
    val BY_OTHER_CORE = Habit("sorted by emulator core, other cores") { coresB.getValue(it) }
    /** Sorted by the folder each game is in: RetroArch's "sort saves by content directory". */
    val BY_GAMES_FOLDER = Habit("sorted by the games' folder") { it }
    val all = listOf(FLAT, BY_CORE, BY_OTHER_CORE)
}

/** One device: a saves folder, a ledger, and an emulator with its own habit of where it writes. */
class SimDevice(
    val name: String, val server: SimServer, val roms: List<RemoteRom>, val habit: Habit, val clock: SimClock,
    val saves: File = Files.createTempDirectory("bench-saves").toFile(),
) {
    val ledger = BackupLedger(Files.createTempDirectory("bench-ledger").toFile(), clock = { clock.now })
    /** The app is restarted between passes on a real device, so a new runner is made for each. */
    private fun runner() = LineSync(ledger, server) { line, lineServer -> SyncRunner(ledger, roms, lineServer, line = line) }

    /** The folder this device's emulator keeps the save of [rom] in: its line. "" for the top of the saves folder. */
    fun lineFor(rom: RemoteRom): String = habit.folderFor(rom.platform).orEmpty()

    /** Where this device's emulator reads and writes the save of [rom]. */
    fun pathFor(rom: RemoteRom): File = File(if (lineFor(rom).isEmpty()) saves else File(saves, lineFor(rom)), rom.nameNoExtension + ".srm")

    /** The emulator saves a game: it writes its own file, wherever anything else may be. */
    fun play(rom: RemoteRom, data: ByteArray) {
        pathFor(rom).apply { parentFile.mkdirs(); writeBytes(data); setLastModified(clock.now - 120_000) }
    }

    fun sync(): List<GameStatus> {
        saves.walkTopDown().filter { it.isFile && it.lastModified() > clock.now - 120_000 }.forEach { it.setLastModified(clock.now - 120_000) }
        return runner().run(saves)
    }

    /** Answers one thing the app asked the user, the way [mine] says. */
    fun answer(status: GameStatus, mine: Boolean): GameStatus = when (status.state) {
        GameState.HELD -> runner().runnerFor(status.key).sendHeld(status.key, saves)
        GameState.CONFLICT -> runner().runnerFor(status.key).let { if (mine) it.keepMine(status.key, saves) else it.takeTheirs(status.key, saves) }
        else -> status
    }

    /** Every save file here, by its path below the saves folder, with the MD5 of what is in it. */
    fun files(): Map<String, String> = saves.walkTopDown().filter { it.isFile }.associate { it.relativeTo(saves).invariantSeparatorsPath to RommClient.md5(it.readBytes()) }

    /** Every earlier content this device has kept in its own history, by MD5. */
    fun kept(): Set<String> = ledger.records().flatMap { (key, record) -> record.versions.map { version -> runCatching { RommClient.md5(ledger.readVersion(key, version.hash)) }.getOrNull() } }.filterNotNull().toSet()

    /** Whether this device's emulator would find a save for [rom] when the game is started. */
    fun emulatorSees(rom: RemoteRom): Boolean = pathFor(rom).isFile
}

/** What must hold across any one sync pass on a device. Returns what was broken, in plain words. */
fun brokenBy(device: SimDevice, before: Map<String, String>, statuses: List<GameStatus>): List<String> {
    val after = device.files()
    val broken = mutableListOf<String>()
    val safe by lazy { device.kept() + device.server.everHeld() }
    for ((path, was) in before) {
        val now = after[path]
        if (now == null) broken += "${device.name}: $path was deleted by a sync"
        else if (now != was && was !in safe) broken += "${device.name}: $path was replaced and what it held is kept nowhere"
    }
    for (path in after.keys - before.keys) {
        val file = File(device.saves, path)
        if (!file.canonicalPath.startsWith(device.saves.canonicalPath + File.separator)) broken += "${device.name}: $path was written outside the saves folder"
    }
    statuses.filter { it.state == GameState.FAILED }.forEach { broken += "${device.name}: ${it.title} failed: ${it.detail}" }
    return broken
}

/**
 * Syncs, and checks the pass against [brokenBy] and against being repeatable: a pass straight after,
 * with nothing changed, must move nothing at all.
 */
fun SimDevice.syncChecked(broken: MutableList<String>): List<GameStatus> {
    val before = files()
    val statuses = sync()
    broken += brokenBy(this, before, statuses)
    val settled = files()
    val sent = server.uploads
    val again = sync()
    broken += brokenBy(this, settled, again)
    if (server.uploads != sent) broken += "$name: a pass with nothing changed sent ${server.uploads - sent} save(s) again"
    again.filter { it.state == GameState.SENT || it.state == GameState.RECEIVED }.forEach { second ->
        broken += "$name: a pass with nothing changed says ${second.title} was ${second.state} (${second.detail}); the pass before said: " + statuses.filter { it.key == second.key }.joinToString { "${it.state} (${it.detail})" }
    }
    if (files() != settled) broken += "$name: a pass with nothing changed moved files"
    return statuses
}

/**
 * THE RULE: a save is a game and the folder it sits in, and every device holds it in that same folder
 * with the same bytes. Called once everything has settled. Returns each place the rule does not hold.
 * A save the app is asking the user about on a device is the one thing let off, on that device.
 */
fun mirrorBroken(devices: List<SimDevice>, last: Map<SimDevice, List<GameStatus>>): List<String> {
    val server = devices.first().server
    val broken = mutableListOf<String>()
    for (rom in devices.first().roms) for (line in server.linesOf(rom.id)) {
        val there = server.current(rom.id, line) ?: continue
        val where = (if (line.isEmpty()) "" else "$line/") + rom.nameNoExtension + ".srm"
        for (device in devices) {
            val asked = last.getValue(device).any { it.key == LineSync.keyOf(rom.id, line) && (it.needsUser || it.state == GameState.LEFT_OFF) }
            if (asked) continue
            val mine = File(device.saves, where).takeIf { it.isFile }?.readBytes()
            if (mine == null) broken += "${device.name}: $where is on the server and not on this device"
            else if (!mine.contentEquals(there)) broken += "${device.name}: $where differs from the server's"
        }
    }
    // And the other way: every save file on a device is on the server, in the line of the folder it sits in.
    for (device in devices) for ((path, md5) in device.files()) {
        val line = path.substringBeforeLast('/', "")
        val rom = device.roms.firstOrNull { it.nameNoExtension + ".srm" == path.substringAfterLast('/') } ?: continue
        val asked = last.getValue(device).any { it.key == LineSync.keyOf(rom.id, line) && it.needsUser }
        if (!asked && server.current(rom.id, line)?.let(RommClient::md5) != md5) broken += "${device.name}: $path is not what the server holds for that folder"
    }
    return broken
}

/** Content that is different for every seed, and big enough not to look like an empty save. */
fun content(seed: Int, size: Int = 8192): ByteArray = ByteArray(size) { ((seed * 131 + it * 7 + (it / 251) * seed) % 251 + 1).toByte() }
