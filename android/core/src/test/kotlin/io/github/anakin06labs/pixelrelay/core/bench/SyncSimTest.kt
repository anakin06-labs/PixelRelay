package io.github.anakin06labs.pixelrelay.core.bench

import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.RemoteRom
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.SavePlaces
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/** The games every simulated device may hold. Their names are the ones the catalogue's layouts use. */
val BENCH_ROMS = listOf(
    RemoteRom(1, "gba", "Game"), RemoteRom(2, "snes", "Other"), RemoteRom(3, "genesis", "Oasis"),
    RemoteRom(4, "nes", "Quest"), RemoteRom(5, "gba", "Second"), RemoteRom(6, "psx", "Disc"),
)

/**
 * What a run found that is not a broken rule but is worth a person's eye: written to
 * `core/build/bench-report.txt` so it can be read after a run.
 */
object BenchReport {
    private val lines = sortedMapOf<String, Int>()
    @Synchronized fun note(what: String) { lines[what] = (lines[what] ?: 0) + 1 }
    @Synchronized fun write(section: String) {
        val file = File("build/bench-report.txt")
        file.parentFile?.mkdirs()
        file.appendText("== $section\n" + (if (lines.isEmpty()) "  nothing to note\n" else lines.entries.joinToString("") { "  ${it.value} x ${it.key}\n" }))
        lines.clear()
    }
}

/**
 * What the rule leaves to the player, counted so it can be seen: a game whose newest progress is in a
 * folder this device's emulator does not read. Nothing is wrong with the sync; the two devices play the
 * game from different folders. Written to the report, never a failure.
 */
fun elsewhere(device: SimDevice): List<String> = device.roms.mapNotNull { rom ->
    val others = device.server.linesOf(rom.id).filter { it != device.lineFor(rom) }
    if (others.isEmpty() || device.server.current(rom.id, device.lineFor(rom)) != null) null
    else "a game has a save in a folder this device's emulator does not read (this device: ${device.habit.name})"
}

class SyncSimTest {
    /** One run: devices with their own habits, a server, and [steps] random things happening. Returns what broke. */
    private fun run(seed: Int, steps: Int): List<String> {
        val random = Random(seed)
        val clock = SimClock()
        val server = SimServer()
        val devices = List(2 + random.nextInt(2)) { SimDevice("device ${'A' + it}", server, BENCH_ROMS, Habits.all[random.nextInt(Habits.all.size)], clock) }
        val broken = mutableListOf<String>()
        val trail = mutableListOf<String>()
        var counter = seed * 1000

        fun settle(device: SimDevice, statuses: List<GameStatus>) {
            for (status in statuses.filter { it.needsUser }) {
                val mine = random.nextBoolean()
                trail += "${device.name} answers ${status.state} for ${status.title}: ${if (mine) "mine" else "theirs"}"
                val before = device.files()
                val after = runCatching { device.answer(status, mine) }.getOrElse { broken += "${device.name}: answering ${status.state} for ${status.title} threw ${it.message}"; return }
                broken += brokenBy(device, before, listOf(after))
            }
        }

        repeat(steps) {
            val device = devices[random.nextInt(devices.size)]
            when (random.nextInt(10)) {
                in 0..3 -> { val rom = BENCH_ROMS[random.nextInt(BENCH_ROMS.size)]; trail += "${device.name} plays ${rom.nameNoExtension}"; device.play(rom, content(++counter)) }
                in 4..8 -> { trail += "${device.name} syncs"; settle(device, runCatching { device.syncChecked(broken) }.getOrElse { broken += "${device.name}: sync threw ${it::class.simpleName}: ${it.message}"; emptyList() }) }
                else -> clock.pass(30)
            }
            clock.pass()
            if (broken.isNotEmpty()) return broken.map { "seed $seed: $it" } + trail.takeLast(12).map { "    $it" }
        }

        // Everything is left to settle: every device syncs until nothing moves, answering what it is asked.
        var last = emptyMap<SimDevice, List<GameStatus>>()
        repeat(6) {
            last = devices.associateWith { device ->
                clock.pass()
                val statuses = runCatching { device.syncChecked(broken) }.getOrElse { broken += "${device.name}: sync threw ${it.message}"; emptyList() }
                settle(device, statuses)
                statuses
            }
        }
        broken += mirrorBroken(devices, last)
        for (device in devices) elsewhere(device).forEach { BenchReport.note(it) }
        return if (broken.isEmpty()) emptyList() else broken.map { "seed $seed: $it" } + trail.takeLast(14).map { "    $it" }
    }

    @Test
    fun `two or three devices through random plays and syncs never lose a save, never repeat themselves, never fail`() {
        // Thirty runs every time the tests run. For a long soak, set BENCH_RUNS (say 2000) before running.
        val runs = System.getenv("BENCH_RUNS")?.toIntOrNull() ?: 30
        val broken = (1..runs).flatMap { run(it, 40) }
        BenchReport.write("random runs: $runs runs of 40 steps")
        assertTrue(broken.isEmpty(), "${broken.size} lines:\n" + broken.take(40).joinToString("\n"))
    }

    /** A named sequence, for replaying something a random run found: change the seed and the steps. */
    @Test
    fun `one run can be replayed by its seed`() {
        assertTrue(run(7, 60) == run(7, 60))
    }
}

/**
 * Every RetroArch layout in the catalogue is set up the way the app would, then meets a device that
 * already has saves on the server. Each pairing is run with each habit the emulator may have.
 */
class OnboardingWalkTest {
    @Test
    fun `each layout, set up and synced against a device that was there first`() {
        val broken = mutableListOf<String>()
        for (layout in LayoutCatalogue.all.filter { it.emulator == "retroarch" }) for (first in Habits.all + Habits.BY_GAMES_FOLDER)
            // The emulator's habit is what its files show; where there are none yet, each habit is tried.
            for (habit in layout.habit?.let(::listOf) ?: (Habits.all + Habits.BY_GAMES_FOLDER)) for (mine in listOf(true, false)) {
            val what = "${layout.name} / first device ${first.name} / this device ${habit.name} / answers ${if (mine) "mine" else "theirs"}"
            val bad = mutableListOf<String>()
            val clock = SimClock()
            val server = SimServer()
            val a = SimDevice("first device", server, BENCH_ROMS, first, clock)
            BENCH_ROMS.forEachIndexed { index, rom -> a.play(rom, content(index + 1)) }
            a.syncChecked(bad)
            clock.pass()

            // Setup on the new device: the folder its user gave RetroArch, taken as it is.
            val storage = LayoutCatalogue.build(layout)
            val before = storage.walkTopDown().count()
            val root = layout.saves?.let { File(storage, it) }
            if (root == null) {
                // Never set up, so there is no folder to give: the emulator is not added, and nothing may have been made.
                if (storage.walkTopDown().count() != before) bad += "$what: something was made on a storage whose emulator was never added"
                continue
            }
            val b = SimDevice("new device", server, BENCH_ROMS, habit, clock, root)
            val untouched = storage.walkTopDown().filter { it.isFile && !it.canonicalPath.startsWith(root.canonicalPath + File.separator) }.associate { it.path to RommClient.md5(it.readBytes()) }
            var statuses = b.syncChecked(bad)
            statuses.filter { it.needsUser }.forEach { status -> val files = b.files(); bad += brokenBy(b, files, listOf(b.answer(status, mine))) }
            clock.pass()
            b.play(BENCH_ROMS[2], content(900))
            clock.pass()
            statuses = b.syncChecked(bad)
            statuses.filter { it.needsUser }.forEach { status -> val files = b.files(); bad += brokenBy(b, files, listOf(b.answer(status, mine))) }
            clock.pass()
            a.syncChecked(bad)
            clock.pass()
            statuses = b.syncChecked(bad)
            // Nothing outside the folder the user confirmed is ever touched.
            val now = storage.walkTopDown().filter { it.isFile && !it.canonicalPath.startsWith(root.canonicalPath + File.separator) }.associate { it.path to RommClient.md5(it.readBytes()) }
            if (now != untouched) bad += "$what: a file outside the confirmed saves folder changed"
            val asked = statuses.filter { it.needsUser }
            asked.forEach { b.answer(it, mine) }
            clock.pass(); a.syncChecked(bad); clock.pass()
            val last = mapOf(a to a.syncChecked(bad), b to b.syncChecked(bad))
            bad += mirrorBroken(listOf(a, b), last)
            elsewhere(b).forEach { BenchReport.note("$it; first device ${first.name}") }
            broken += bad.distinct().map { "$what: $it" }
        }
        BenchReport.write("onboarding walk: every RetroArch layout x habits")
        assertTrue(broken.isEmpty(), "${broken.size} lines:\n" + broken.take(14).joinToString("\n"))
    }

    /**
     * Two devices that play one game from different folders: each folder is its own save, both are on
     * both devices and on the server, and neither is ever put over the other.
     */
    @Test
    fun `a game played from two folders is two saves, and both are kept everywhere`() {
        val clock = SimClock()
        val server = SimServer()
        val broken = mutableListOf<String>()
        val game = BENCH_ROMS[0]
        val a = SimDevice("first device", server, BENCH_ROMS, Habits.BY_CORE, clock)
        val b = SimDevice("new device", server, BENCH_ROMS, Habits.BY_OTHER_CORE, clock)
        a.play(game, content(1)); a.syncChecked(broken); clock.pass()
        b.syncChecked(broken); clock.pass()
        assertTrue(File(b.saves, "mGBA/Game.srm").readBytes().contentEquals(content(1)), "the first device's save is on the new one, in its own folder")
        // The emulator on the new device reads another folder: the player starts over there.
        b.play(game, content(2)); clock.pass()
        val statuses = b.syncChecked(broken); clock.pass()
        assertTrue(statuses.none { it.needsUser }, "nothing is asked: they are two saves, not two versions of one")
        val last = mapOf(a to a.syncChecked(broken), b to b.syncChecked(broken))
        broken += mirrorBroken(listOf(a, b), last)
        assertTrue(File(a.saves, "gpSP/Game.srm").readBytes().contentEquals(content(2)), "the new device's save is on the first one, in its own folder")
        assertTrue(a.pathFor(game).readBytes().contentEquals(content(1)), "the first device's own progress is untouched")
        assertTrue(broken.isEmpty(), broken.joinToString("\n"))
    }
}
