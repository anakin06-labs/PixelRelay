package io.github.anakin06labs.pixelrelay.core.bench

import io.github.anakin06labs.pixelrelay.core.BackupLedger
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.Played
import io.github.anakin06labs.pixelrelay.core.RemoteRom
import io.github.anakin06labs.pixelrelay.core.RemoteSave
import io.github.anakin06labs.pixelrelay.core.RetroArchPlaces
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.SaveServer
import io.github.anakin06labs.pixelrelay.core.SaveSorting
import io.github.anakin06labs.pixelrelay.core.SyncRunner
import io.github.anakin06labs.pixelrelay.core.UploadResult
import io.github.anakin06labs.pixelrelay.core.hereOf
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
 * (android/app/src/test). The third drives a real device (android/qa). docs/REQUIREMENTS.md lists every rule
 * with the checks that prove it, and android/qa/report.py prints them with a tick each.
 */

/** A stand-in server that keeps every version it is sent, and the folder name each was filed under. */
class SimServer : SaveServer {
    /** Every version ever sent, by game, oldest first. */
    val versions = mutableMapOf<Long, MutableList<Pair<RemoteSave, ByteArray>>>()
    val filed = mutableMapOf<Long, String?>()
    var uploads = 0
    private var nextId = 1L

    override fun currentSaves(): Map<Long, RemoteSave> = versions.mapValues { it.value.last().first }
    override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
        val save = RemoteSave(nextId++, rom.id, RommClient.md5(data), "t%08d".format(nextId), fileName, data.size.toLong(), null)
        versions.getOrPut(rom.id) { mutableListOf() } += save to data
        filed[save.id] = core
        uploads++
        return UploadResult.Stored(save.id)
    }
    override fun download(save: RemoteSave): ByteArray = versions.getValue(save.romId).first { it.first.id == save.id }.second
    override fun folderOf(save: RemoteSave): String? = filed[save.id]

    /** Every content the server has ever been sent, by its MD5. */
    fun everHeld(): Set<String> = versions.values.flatten().map { it.first.md5 }.toSet()

    /** The newest save of a game, or null when there is none. */
    fun current(romId: Long): ByteArray? = versions[romId]?.last()?.second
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
    /** The core that plays a system here, which RetroArch notes in its list whatever it does with folders. */
    val coreFor: (String) -> String = { folderFor(it).orEmpty() },
    val sorting: SaveSorting = SaveSorting(byCore = true, byGamesFolder = false, besideGames = false),
)

object Habits {
    private val coresA = mapOf("gba" to "mGBA", "snes" to "Snes9x", "genesis" to "Genesis Plus GX", "nes" to "Mesen", "psx" to "Beetle PSX")
    private val coresB = mapOf("gba" to "gpSP", "snes" to "bsnes", "genesis" to "PicoDrive", "nes" to "Nestopia", "psx" to "PCSX-ReARMed")
    val FLAT = Habit("flat", { null }, { coresA.getValue(it) }, SaveSorting(false, false, false))
    val BY_CORE = Habit("sorted by emulator core", { coresA.getValue(it) })
    val BY_OTHER_CORE = Habit("sorted by emulator core, other cores", { coresB.getValue(it) })
    /** Sorted by the folder each game is in: RetroArch's "sort saves by content directory". */
    val BY_GAMES_FOLDER = Habit("sorted by the games' folder", { it }, { coresA.getValue(it) }, SaveSorting(false, true, false))
    val all = listOf(FLAT, BY_CORE, BY_OTHER_CORE)
}

/** One device: a saves folder, a ledger, and an emulator with its own habit of where it writes. */
class SimDevice(
    val name: String, val server: SimServer, val roms: List<RemoteRom>, var habit: Habit, val clock: SimClock,
    var saves: File = Files.createTempDirectory("bench-saves").toFile(),
) {
    var ledger = BackupLedger(Files.createTempDirectory("bench-ledger").toFile(), clock = { clock.now })
    /** The app is restarted between passes on a real device, so a new runner is made for each. */
    fun runner() = SyncRunner(ledger, roms, server, playsFrom = RetroArchPlaces(saves, played.toList(), habit.sorting.takeIf { settingsReadable }, hereOf(roms)))

    /** Whether RetroArch's own settings can be read here. On some devices Android keeps them away from other apps. */
    var settingsReadable = true

    /** RetroArch's own list here: what was played, newest first. */
    val played = mutableListOf<Played>()

    /** The folder this device's emulator keeps the save of [rom] in. "" for the top of the saves folder. */
    fun folderOf(rom: RemoteRom): String = habit.folderFor(rom.platform).orEmpty()

    /** Where this device's emulator reads and writes the save of [rom]. */
    fun pathFor(rom: RemoteRom): File = File(if (folderOf(rom).isEmpty()) saves else File(saves, folderOf(rom)), rom.nameNoExtension + ".srm")

    /** The emulator saves a game: it writes its own file, wherever anything else may be. */
    fun play(rom: RemoteRom, data: ByteArray) {
        val core = habit.coreFor(rom.platform)
        val entry = Played(rom.nameNoExtension, rom.platform, core)
        played.remove(entry); played.add(0, entry)
        pathFor(rom).apply { parentFile.mkdirs(); writeBytes(data); setLastModified(clock.now - 120_000) }
    }

    fun sync(): List<GameStatus> {
        saves.walkTopDown().filter { it.isFile && it.lastModified() > clock.now - 120_000 }.forEach { it.setLastModified(clock.now - 120_000) }
        return runner().run(saves)
    }

    /** Answers one thing the app asked the user, the way [mine] says. */
    fun answer(status: GameStatus, mine: Boolean): GameStatus = when (status.state) {
        GameState.HELD -> runner().sendHeld(status.key, saves)
        GameState.CONFLICT -> runner().let { if (mine) it.keepMine(status.key, saves) else it.takeTheirs(status.key, saves) }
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
    // Where RetroArch's settings cannot be read, folders are what tells where games are played from, and a
    // first pass into a folder the app was just given can make one. The next may then add a copy where the
    // list says the game is opened. It may only add, and that is the end of it.
    if (!settingsReadable) {
        val first = files(); val sent = server.uploads
        broken += brokenBy(this, first, sync())
        val then = files()
        if (server.uploads != sent) broken += "$name: settling sent a save"
        first.filter { then[it.key] != it.value }.keys.forEach { broken += "$name: settling changed $it" }
    }
    val settled = files()
    val sent = server.uploads
    val again = sync()
    broken += brokenBy(this, settled, again)
    if (server.uploads != sent) broken += "$name: a pass with nothing changed sent ${server.uploads - sent} save(s) again"
    again.filter { it.state == GameState.SENT || it.state == GameState.RECEIVED }.forEach { second ->
        broken += "$name: a pass with nothing changed says ${second.title} was ${second.state} (${second.detail}); the pass before said: " + statuses.filter { it.key == second.key }.joinToString { "${it.state} (${it.detail})" }
    }
    files().let { now -> if (now != settled) broken += "$name: a pass with nothing changed moved files: " + (now.keys + settled.keys).filter { now[it] != settled[it] }.joinToString { "$it ${settled[it]?.take(4)} -> ${now[it]?.take(4)}" } }
    return statuses
}

/**
 * THE RULE: a game has one save, and every device holds the newest of it. A device that has played the game
 * holds it in the folder its emulator opens it from. Called once everything has settled. Returns each place
 * the rule does not hold. A save the app is asking the user about on a device is let off, on that device.
 */
fun mirrorBroken(devices: List<SimDevice>, last: Map<SimDevice, List<GameStatus>>): List<String> {
    val server = devices.first().server
    val broken = mutableListOf<String>()
    for (rom in devices.first().roms) {
        val there = server.current(rom.id)
        for (device in devices) {
            if (last.getValue(device).any { it.key == "rom:${rom.id}" && it.needsUser }) continue
            val name = rom.nameNoExtension + ".srm"
            val mine = device.pathFor(rom).takeIf { it.isFile }?.readBytes()
            val played = device.played.any { it.stem == rom.nameNoExtension }
            if (there == null) { if (mine != null) broken += "${device.name}: $name is here and not on the server" }
            else if (played && mine == null) broken += "${device.name}: $name was played here and is not where its emulator opens it"
            else if (played && !mine!!.contentEquals(there)) broken += "${device.name}: $name differs from the server's where its emulator opens it"
            else if (device.saves.walkTopDown().none { it.isFile && it.name == name && it.readBytes().contentEquals(there) }) broken += "${device.name}: the newest $name is not on this device"
        }
    }
    return broken
}

/** Content that is different for every seed, and big enough not to look like an empty save. */
fun content(seed: Int, size: Int = 8192): ByteArray = ByteArray(size) { ((seed * 131 + it * 7 + (it / 251) * seed) % 251 + 1).toByte() }
