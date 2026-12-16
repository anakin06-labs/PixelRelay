package io.github.anakin06labs.pixelrelay.core.bench

import io.github.anakin06labs.pixelrelay.core.BackupLedger
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.SavesFolderUnavailable
import java.io.File
import java.nio.file.Files
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/** What a person may do to their own folders between two syncs, with a file manager or in the app. */
private enum class Meddling(val words: String) {
    RENAME("renames a folder"), SWAP("swaps two folders"), COPY("copies a folder beside itself"), COPY_INTO("copies a folder into another"),
    DELETE("deletes a folder"), FLATTEN("moves every save to the top"), SORT("moves the top's saves into folders"), WIPE("empties the saves folder"),
    UNPLUG("the saves folder is gone for one sync"), MOVE_ROOT("moves the saves folder and points the app at it"), ROOT_UP("points the app one folder higher"),
    ROOT_DOWN("points the app at one folder inside"), ROOT_EMPTY("points the app at an empty folder"), ROOT_COPY("points the app at an old copy"),
    OTHER_CORE("plays with another emulator core from now on"), REINSTALL("reinstalls the app"),
}

/** [content] repeats itself every 251 seeds. Here no two saves may ever be alike, so each carries its own number. */
private fun unlike(seed: Int): ByteArray = content(seed).also { java.nio.ByteBuffer.wrap(it).putInt(seed) }

/**
 * The folders are the user's, and they do what they like with them. Whatever that is, a sync never
 * destroys a save, never puts one game's save in another game's file, and never stops working.
 */
class FolderChaosTest {
    private fun SimDevice.folders() = saves.listFiles().orEmpty().filter { it.isDirectory }.sortedBy { it.name }
    /** What the app does when an emulator is given another folder. */
    private fun SimDevice.give(root: File) { saves = root; ledger.forgetServer(places = true) { it.startsWith("rom:") } }

    private fun SimDevice.meddle(what: Meddling, random: Random) {
        val one = folders().randomOrNull(random)
        val two = folders().filter { it != one }.randomOrNull(random)
        // Copies of copies would fill the disk before they found anything new.
        if (what in setOf(Meddling.COPY, Meddling.COPY_INTO, Meddling.ROOT_UP) && saves.walkTopDown().count() > 40) return
        fun fresh() = Files.createTempDirectory("chaos").toFile()
        when (what) {
            Meddling.RENAME -> one?.renameTo(File(saves, one.name + " old" + random.nextInt(99)))
            Meddling.SWAP -> if (one != null && two != null) { val t = File(saves, "swap-tmp"); one.renameTo(t); two.renameTo(File(saves, one.name)); t.renameTo(File(saves, two.name)) }
            Meddling.COPY -> one?.copyRecursively(File(saves, one.name + " - Copy"), overwrite = true)
            Meddling.COPY_INTO -> if (one != null && two != null) one.copyRecursively(File(two, one.name), overwrite = true)
            Meddling.DELETE -> one?.deleteRecursively()
            Meddling.FLATTEN -> folders().forEach { d -> d.listFiles().orEmpty().filter { it.isFile }.forEach { it.copyTo(File(saves, it.name), true); it.delete() } }
            Meddling.SORT -> roms.forEach { rom -> File(saves, rom.nameNoExtension + ".srm").takeIf { it.isFile }?.let { f -> f.copyTo(File(saves, rom.platform + "/" + f.name), true); f.delete() } }
            Meddling.WIPE -> saves.listFiles().orEmpty().forEach { it.deleteRecursively() }
            Meddling.UNPLUG -> Unit
            Meddling.MOVE_ROOT -> { val to = fresh(); saves.copyRecursively(to, true); give(to) }
            Meddling.ROOT_UP -> { val top = fresh(); saves.copyRecursively(File(top, "saves"), true); give(top) }
            Meddling.ROOT_DOWN -> one?.let { give(it) }
            Meddling.ROOT_EMPTY -> give(fresh())
            Meddling.ROOT_COPY -> { val to = fresh(); saves.copyRecursively(to, true); to.walkTopDown().filter { it.isFile }.forEachIndexed { i, f -> f.writeBytes(unlike(random.nextInt(1_000_000, 2_000_000) + i)) }; give(to) }
            Meddling.OTHER_CORE -> habit = Habits.all[random.nextInt(Habits.all.size)]
            Meddling.REINSTALL -> ledger = BackupLedger(Files.createTempDirectory("chaos-ledger").toFile(), clock = { clock.now })
        }
    }

    private fun SimDevice.pass(broken: MutableList<String>): List<GameStatus> = try { syncChecked(broken) } catch (_: SavesFolderUnavailable) { emptyList() }

    private fun SimDevice.settle(status: GameStatus, random: Random, broken: MutableList<String>) {
        val before = files()
        val mine = random.nextBoolean()
        val after = if (status.state == GameState.GONE) { if (mine) runner().bringBack(status.key, saves) else return } else answer(status, mine)
        broken += brokenBy(this, before, listOf(after))
    }

    private fun run(seed: Int, steps: Int): List<String> {
        val random = Random(seed)
        val clock = SimClock(); val server = SimServer()
        val devices = List(2) { SimDevice("device ${'A' + it}", server, BENCH_ROMS, Habits.all[random.nextInt(3)], clock).apply { settingsReadable = seed % 2 == 0 } }
        val owner = mutableMapOf<String, Long>()
        val broken = mutableListOf<String>(); val trail = mutableListOf<String>(); var counter = seed * 1000
        repeat(steps) {
            val device = devices.random(random)
            when (random.nextInt(10)) {
                in 0..2 -> { val rom = BENCH_ROMS.random(random); val data = unlike(++counter); owner[RommClient.md5(data)] = rom.id; trail += "${device.name} plays ${rom.nameNoExtension}"; device.play(rom, data) }
                in 3..4 -> { val what = Meddling.entries.random(random); trail += "${device.name} ${what.words}"; val was = device.saves
                    if (what == Meddling.UNPLUG) { device.saves = File(was, "not-there"); device.pass(broken); device.saves = was } else device.meddle(what, random) }
                else -> { trail += "${device.name} syncs"
                    runCatching { device.pass(broken).filter { it.needsUser || it.state == GameState.GONE }.forEach { device.settle(it, random, broken) } }.onFailure { broken += "threw ${it::class.simpleName}: ${it.message}" } }
            }
            // A copy the person made is theirs: no sync may write to it.
            for (d in devices) { val mine = d.files().filterKeys { " - Copy/" in it }; runCatching { d.pass(broken) }; val after = d.files(); for ((path, md5) in mine) if (after[path] != md5 && d.played.none { path.startsWith(it.core) }) broken += "${d.name}: $path, a copy the person made, was written" }
            clock.pass()
            for (d in devices) for ((path, md5) in d.files()) owner[md5]?.let { id -> if (BENCH_ROMS.first { it.id == id }.nameNoExtension != path.substringAfterLast('/').substringBeforeLast('.')) broken += "${d.name}: $path holds another game's save" }
            if (broken.isNotEmpty()) return broken.distinct().map { "seed $seed: $it" } + trail.takeLast(14).map { "    $it" }
        }
        return emptyList()
    }

    @Test
    fun `whatever is done to the folders, a sync never destroys a save, mixes two games or stops working`() {
        val runs = System.getenv("BENCH_RUNS")?.toIntOrNull() ?: 30
        val bad = (1..runs).map { run(it, 30) }.filter { it.isNotEmpty() }
        File("build/chaos.txt").writeText("$runs runs, ${bad.size} bad\n" + bad.flatten().filter { it.startsWith("seed") }.groupingBy { it.substringAfter(": ").replace(Regex("[\\w /-]*\\.srm"), " X.srm") }.eachCount().entries.joinToString("\n") + "\n\n" + bad.take(12).joinToString("\n\n") { it.joinToString("\n") })
        assertTrue(bad.isEmpty(), "${bad.size} of $runs runs:\n" + bad.take(3).joinToString("\n\n") { it.joinToString("\n") })
    }

    /** Not a pass or fail: one thing done once, and what the person then sees. Read it in build/chaos-seen.txt. */
    @Test
    fun `what a person is shown after each thing they may do to a folder`() {
        val out = StringBuilder()
        for (habit in listOf(Habits.BY_CORE, Habits.FLAT)) for (what in Meddling.entries) {
            val clock = SimClock(); val server = SimServer(); val bad = mutableListOf<String>()
            val a = SimDevice("A", server, BENCH_ROMS, habit, clock); val b = SimDevice("B", server, BENCH_ROMS, habit, clock)
            BENCH_ROMS.forEachIndexed { i, rom -> a.play(rom, unlike(i + 1)) }
            a.pass(bad); clock.pass(); b.pass(bad); clock.pass()
            val was = a.saves
            if (what == Meddling.UNPLUG) a.saves = File(was, "not-there") else a.meddle(what, Random(3))
            if (what == Meddling.OTHER_CORE) a.habit = Habits.BY_OTHER_CORE
            fun shown(d: SimDevice) = try { d.syncChecked(bad).groupingBy { it.state }.eachCount().toString() } catch (e: SavesFolderUnavailable) { "STOPPED: " + e.message?.substringBefore(':') }
            val first = shown(a); clock.pass(); val other = shown(b); clock.pass()
            if (what == Meddling.UNPLUG) a.saves = was
            out.append("${habit.name} | ${what.words} | A: $first | B then: $other | A's emulator finds ${BENCH_ROMS.count(a::emulatorSees)}/6, B's ${BENCH_ROMS.count(b::emulatorSees)}/6 | broken: ${bad.distinct()}\n")
        }
        for (one in Habits.all) for (two in Habits.all) {
            val clock = SimClock(); val server = SimServer(); val bad = mutableListOf<String>()
            val a = SimDevice("A", server, BENCH_ROMS, one, clock); val b = SimDevice("B", server, BENCH_ROMS, two, clock)
            BENCH_ROMS.forEachIndexed { i, rom -> a.play(rom, unlike(i + 1)) }
            a.pass(bad); clock.pass(); val s = b.pass(bad)
            out.append("layouts ${one.name} -> ${two.name}: B says ${s.groupingBy { it.state }.eachCount()}, its emulator finds ${BENCH_ROMS.count(b::emulatorSees)}/6\n")
        }
        File("build/chaos-seen.txt").writeText(out.toString())
    }
}
