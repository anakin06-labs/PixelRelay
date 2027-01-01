package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.app.EmulatorSettings as S
import io.github.anakin06labs.pixelrelay.app.FolderBrowser as B
import org.junit.Rule
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * An emulator's settings, the folder browser, and how "Not synced" reaches the player at every level (PR-FIND-1, PR-FIND-6,
 * PR-FIND-7): what the pages say is worked out in plain Kotlin, and checked here without a screen. Each test is named for
 * what it proves; see docs/REQUIREMENTS.md.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EmulatorSettingsTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    private val server = FakeServer()
    private lateinit var engine: Engine
    private val saves: File = Files.createTempDirectory("saves").toFile()

    @Before
    fun setUp() {
        Engine.filesAllowed = true
        Engine.transport = server
        engine = Engine.forTest(RuntimeEnvironment.getApplication())
        Emulators.listForTest = { null }
        Emulators.forgetForTest(RuntimeEnvironment.getApplication())
        engine.connect("http://server.test", "token", "this-device")
        engine.store.setupDone = true
        engine.unlockedForTest = true
    }

    @After
    fun tearDown() { Engine.installedForTest = null; Foreground.openingsForTest = null; Engine.transport = null; Engine.filesAllowed = null }

    private fun app(id: String, name: String) = InstalledEmulator(Emulators.known.first { it.id == id }, "app.$id", name, null)

    private val device = "/storage/emulated/0"
    private val own = "$device/Android/data/app.one/files"
    private fun row(rows: List<S.Row>, id: String) = rows.single { it.id == id }
    private fun shown(row: S.Row) = listOf(row.thing + row.tail, row.under, row.sign, row.button)

    // ---- an emulator's settings ----

    @Test
    fun `an emulator's settings have one row for each thing, in the order Sync, Saves, Save states, Access`() {
        val rows = S.rows(S.Facts("ARMSX2", states = true, folder = "$own/memcards", saves = 1, statesFolder = "$own/sstates", unlocked = true))
        assertEquals(listOf("Sync", "Saves", "Save states", "Access"), rows.map { it.name })
        assertEquals(listOf<Any?>("Saves and save states", "", null, null), shown(row(rows, "sync"))); assertEquals(true, row(rows, "sync").switch)
        assertEquals(listOf<Any?>("App storage/memcards · 1 save", "", null, "Change"), shown(row(rows, "saves")))
        // "Save states" shows the folder and no count.
        assertEquals(listOf<Any?>("App storage/sstates", "", null, "Change"), shown(row(rows, "states")))
        assertEquals(listOf<Any?>("Unlocked on this handheld", "", null, "Manage"), shown(row(rows, "access")))
        // Every row has at most one button or the switch, and a folder has the icon of the storage it is on.
        for (one in rows) assertTrue(one.button == null || one.switch == null, one.name)
        assertEquals(PxIcon.Handheld, row(rows, "saves").storage); assertEquals(PxIcon.Card, row(S.rows(S.Facts("A", folder = "/storage/1A2B-3C4D/saves")), "saves").storage)
        // A press on a row presses its button: the folder browser for that row, or the Unlock page. "Sync" flips its switch.
        assertEquals(listOf(S.Press.SWITCH, S.Press.SAVES, S.Press.STATES, S.Press.UNLOCK), rows.map { it.press })
        assertEquals(listOf(null, "browse:armsx2", "browse:armsx2/states", "unlock:armsx2"), rows.map { S.route(it.press, "armsx2") })
        // An emulator that has no save states has no row for them, and its switch says so.
        S.rows(S.Facts("melonDS", folder = "$device/melonDS", saves = 3)).let { plain -> assertEquals(listOf("Sync", "Saves"), plain.map { it.name }); assertEquals("Saves", plain.first().thing) }
        // One that has them and has no folder for them yet waits.
        assertEquals(listOf<Any?>(S.WAITING, "", null, "Choose"), shown(row(S.rows(S.Facts("PPSSPP", states = true, folder = "$device/PSP/SAVEDATA")), "states")))
    }

    @Test
    fun `a folder row is found, waiting or needs the player, and one that needs the player has Unlock or Choose`() {
        fun saves(facts: S.Facts) = row(S.rows(facts), "saves")
        val folder = "$device/PPSSPP/PSP/SAVEDATA"
        // Found: the folder and how many saves, "Change", no mark. With no saves yet, the folder alone.
        assertEquals(listOf<Any?>("PPSSPP/PSP/SAVEDATA · 12 saves", "", null, "Change"), shown(saves(S.Facts("PPSSPP", folder = folder, saves = 12))))
        assertEquals(listOf<Any?>("PPSSPP/PSP/SAVEDATA", "", null, "Change"), shown(saves(S.Facts("PPSSPP", folder = folder))))
        // Waiting: nothing is wrong and nothing is asked. A folder that is not known yet and one only pointed at are both waiting.
        for (facts in listOf(S.Facts("PPSSPP", waiting = true), S.Facts("PPSSPP", folder = folder, waiting = true), S.Facts("PPSSPP")))
            assertEquals(listOf<Any?>("Waiting for a first save", "", null, "Choose"), shown(saves(facts)))
        // Needs you: the one reason, the red mark, and one of two buttons.
        assertEquals(listOf<Any?>("Locked by Android", "", Sign.LOCKED, "Unlock"), shown(saves(S.Facts("PPSSPP", folder = folder, reason = S.Reason(S.Need.LOCKED)))))
        assertEquals(listOf<Any?>("Found in 2 folders", "", Sign.NEEDS, "Choose"), shown(saves(S.Facts("PPSSPP", waiting = true, reason = S.Reason(S.Need.SEVERAL, 2)))))
        assertEquals(listOf<Any?>("SD card/saves/psp", "Cannot be reached", Sign.NEEDS, "Choose"), shown(saves(S.Facts("PPSSPP", folder = "/storage/1A2B-3C4D/saves/psp", reason = S.Reason(S.Need.UNREACHABLE)))))
        assertEquals(listOf<Any?>("PPSSPP/PSP/SAVEDATA", "No new saves here", Sign.NEEDS, "Choose"), shown(saves(S.Facts("PPSSPP", folder = folder, saves = 12, reason = S.Reason(S.Need.NO_NEW_SAVES)))))
        for (need in S.Need.entries.filter { !it.waits }) {
            val rows = S.rows(S.Facts("PPSSPP", states = true, folder = folder, statesFolder = "$folder/../PPSSPP_STATE", reason = S.Reason(need, 2), unlocked = need != S.Need.LOCKED))
            for (one in rows) {
                // A mark appears only on a row that needs the player, and such a row has "Unlock" or "Choose" and no other button.
                if (one.sign != null) assertTrue(one.button == "Unlock" || one.button == "Choose", "${need.name}: ${one.name} has ${one.button}")
                assertTrue(one.sign == null || one.sign.tone == SignTone.NEEDS, one.name)
            }
            assertEquals(need.button, row(rows, "saves").button)
            assertEquals(if (need == S.Need.LOCKED) S.Press.UNLOCK else S.Press.SAVES, row(rows, "saves").press)
        }
        // Locked: every folder row says so, and "Access" says "Locked by Android" with the red lock and "Unlock".
        val locked = S.rows(S.Facts("PPSSPP", states = true, folder = folder, statesFolder = "x", reason = S.Reason(S.Need.LOCKED)))
        for (id in listOf("saves", "states", "access")) assertEquals(listOf<Any?>("Locked by Android", "", Sign.LOCKED, "Unlock"), shown(row(locked, id)), id)
        assertEquals(PxIcon.Lock, row(locked, "access").icon)
        // No row says when the emulator was opened or last saved, and none says that something was noticed.
        val words = S.Need.entries.flatMap { listOf(it.row, it.card) } + S.WAITING + S.SET_IN_RETROARCH
        assertTrue(words.none { Regex("(?i)opened|last save|noticed|we |saw ").containsMatchIn(it) }, words.toString())
    }

    @Test
    fun `RetroArch's folder rows have no button, and its cores that keep their own folder stand under Save states`() {
        val ra = "$device/RetroArch"
        val facts = S.Facts("RetroArch", retroArch = true, states = true, folder = "$ra/saves", saves = 91, followed = true, statesFolder = "$ra/states", statesFollowed = true,
            cores = listOf(S.Core("PPSSPP", "$ra/saves/PPSSPP", 6), S.Core("Citra", "$ra/saves/Citra", 2)), unlocked = true)
        val rows = S.rows(facts)
        assertEquals(listOf("Sync", "Saves", "Save states", "PPSSPP core", "Citra core", "Access"), rows.map { it.name })
        assertEquals(listOf<Any?>("RetroArch/saves · 91 saves", "Set in RetroArch", null, null), shown(row(rows, "saves")))
        assertEquals(listOf<Any?>("RetroArch/states", "Set in RetroArch", null, null), shown(row(rows, "states")))
        assertEquals(listOf<Any?>("RetroArch/saves/PPSSPP · 6 saves", "", null, null), shown(row(rows, "in:PPSSPP")))
        assertTrue(row(rows, "in:PPSSPP").sub && row(rows, "in:Citra").sub && !row(rows, "saves").sub)
        // A on a row that has no button does nothing; the highlight still stops on it.
        for (id in listOf("saves", "states", "in:PPSSPP")) assertEquals(S.Press.NOTHING, row(rows, id).press, id)
        // A folder that needs the player keeps its folder and shows the reason in the place of "Set in RetroArch", with the mark and no button.
        val away = S.rows(facts.copy(reason = S.Reason(S.Need.UNREACHABLE), wants = "/storage/1A2B-3C4D/RetroArch/saves"))
        assertEquals(listOf<Any?>("SD card/RetroArch/saves", "Cannot be reached", Sign.NEEDS, null), shown(row(away, "saves")))
        assertEquals(listOf<Any?>("RetroArch/states", "Set in RetroArch", null, null), shown(row(away, "states")))
        // Settings that cannot be read are said the same way, beside the folder the app has.
        assertEquals(listOf<Any?>("RetroArch/saves", "Cannot be reached", Sign.NEEDS, null), shown(row(S.rows(facts.copy(reason = S.Reason(S.Need.UNREACHABLE))), "saves")))
        // Locked: the folder rows say so and have no button; the one "Unlock" of the page's rows is on "Access".
        val locked = S.rows(facts.copy(reason = S.Reason(S.Need.LOCKED), unlocked = false))
        assertEquals(listOf<Any?>("Locked by Android", "", Sign.LOCKED, null), shown(row(locked, "saves")))
        assertEquals("Unlock", row(locked, "access").button)
    }

    @Test
    fun `with Sync off the rows keep their folders and their buttons, and no row carries a mark`() {
        val folder = "$device/PPSSPP/PSP/SAVEDATA"
        for (reason in S.Need.entries.map { S.Reason(it, 2) } + null) {
            val rows = S.rows(S.Facts("PPSSPP", on = false, states = true, folder = folder, statesFolder = "$device/PPSSPP/PSP/PPSSPP_STATE", waiting = true, reason = reason, unlocked = true))
            assertEquals(false, row(rows, "sync").switch)
            assertTrue(rows.all { it.sign == null }, "a mark while Sync is off: $reason")
            assertEquals(listOf<Any?>("PPSSPP/PSP/SAVEDATA", "", null, "Change"), shown(row(rows, "saves")))
            assertEquals(listOf<Any?>("PPSSPP/PSP/PPSSPP_STATE", "", null, "Change"), shown(row(rows, "states")))
            assertEquals("Manage", row(rows, "access").button)
        }
        // The one bottom card for this emulator says "Sync off", with "Turn on": the same card as on the emulator's page.
        val off = BottomCards.Facts(off = listOf(BottomCards.Emulator("ppsspp", "PPSSPP")))
        assertEquals("ppsspp", BottomCards.emulatorOf("link|ppsspp")); assertTrue(BottomCards.onPage("link|ppsspp"))
        assertEquals(BottomCards.first(off, BottomCards.emulatorOf("emu|ppsspp")), BottomCards.first(off, BottomCards.emulatorOf("link|ppsspp")))
        assertEquals(listOf("Sync off", "Turn on"), BottomCards.first(off, "ppsspp")!!.let { listOf(it.first, it.button) })
    }

    @Test
    fun `an emulator turned off in its settings keeps its folder and its saves, and goes on there when turned on again`() {
        File(saves, "ULUS10025SAVE000/DATA.BIN").apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { 7 }) }
        val here = app("ppsspp", "PPSSPP"); Engine.installedForTest = { listOf(here) }
        engine.give("ppsspp", saves.path, "PPSSPP")
        engine.remove("ppsspp", "PPSSPP")
        val off = engine.settingsFacts(RuntimeEnvironment.getApplication(), engine.snapshot.value, here)
        assertFalse(off.on); assertEquals(saves.path, off.folder); assertNull(off.reason)
        assertEquals("Change", S.rows(off).single { it.id == "saves" }.button)
        assertTrue(File(saves, "ULUS10025SAVE000/DATA.BIN").isFile, "its saves are left as they are")
        engine.turnOn("ppsspp", "PPSSPP")
        val on = engine.settingsFacts(RuntimeEnvironment.getApplication(), engine.snapshot.value, here)
        assertTrue(on.on); assertEquals(saves.path, on.folder)
    }

    // ---- "Not synced", at every level ----

    @Test
    fun `what an emulator needs is one reason, and Unlock comes before Choose`() {
        assertNull(S.reason(locked = false, several = 0, unreachable = false, noNewSaves = false))
        assertEquals(S.Need.LOCKED, S.reason(locked = true, several = 2, unreachable = true, noNewSaves = true)!!.need)
        assertEquals(S.Reason(S.Need.SEVERAL, 3), S.reason(locked = false, several = 3, unreachable = true, noNewSaves = true))
        assertEquals(S.Need.UNREACHABLE, S.reason(locked = false, several = 0, unreachable = true, noNewSaves = true)!!.need)
        assertEquals(S.Need.NO_NEW_SAVES, S.reason(locked = false, several = 0, unreachable = false, noNewSaves = true)!!.need)
        // One whose folder is the right one says what it waits for, in gray, and has nothing to press on any row.
        for (need in S.Need.entries.filter { it.waits }) {
            assertEquals(S.Reason(need), S.reason(locked = false, several = 0, unreachable = true, noNewSaves = true, out = need)); assertEquals("", need.button)
            val rows = S.rows(S.Facts("PPSSPP", states = true, folder = "/storage/1A2B-3C4D/PSP/SAVEDATA", statesFolder = "/storage/1A2B-3C4D/PSP/PPSSPP_STATE", reason = S.Reason(need), statesWait = need)).filter { it.id == "saves" || it.id == "states" }
            assertEquals(List(2) { listOf<Any?>(need.row, Sign.WAITING, null, S.Press.NOTHING) }, rows.map { listOf(it.under, it.sign, it.button, it.press) })
        }
        // The row and the bottom card say the same reason, and there are two buttons and no third.
        assertEquals("Found in 2 folders" to "Saves found in 2 folders", S.Reason(S.Need.SEVERAL, 2).let { it.row to it.card })
        assertEquals("Cannot be reached" to "Saves cannot be reached", S.Reason(S.Need.UNREACHABLE).let { it.row to it.card })
        assertEquals("No new saves here" to "No new saves here", S.Reason(S.Need.NO_NEW_SAVES).let { it.row to it.card })
        assertEquals("Locked by Android" to "Saves locked by Android", S.Reason(S.Need.LOCKED).let { it.row to it.card })
        assertEquals(setOf("Unlock", "Choose"), S.Need.entries.filter { !it.waits }.map { it.button }.toSet())
    }

    @Test
    fun `an emulator with no new save after five openings is Not synced with Choose at every level, until its folder is chosen`() {
        val now = System.currentTimeMillis(); fun ago(hours: Int) = now - hours * 3_600_000L
        File(saves, "ULUS10025SAVE000/DATA.BIN").apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { 7 }); setLastModified(ago(200)) }
        val here = app("ppsspp", "PPSSPP"); Engine.installedForTest = { listOf(here) }
        engine.give("ppsspp", saves.path, "PPSSPP")
        engine.store.setText("use:given:ppsspp", ago(300).toString())
        fun opened(vararg at: Long) { Foreground.openingsForTest = { io.github.anakin06labs.pixelrelay.core.Openings(mapOf("org.ppsspp.ppsspp" to at.toList()), "home") } }
        // Before the fifth opening nothing is shown, at any level.
        opened(ago(100), ago(76), ago(52), ago(28)); engine.sync()
        assertNull(engine.needOf("ppsspp")); assertTrue(engine.cardFacts(RuntimeEnvironment.getApplication()).choose.isEmpty())
        opened(ago(100), ago(76), ago(52), ago(28), ago(4)); engine.sync()
        // The one reason, read by every level from the same place.
        assertEquals(S.Reason(S.Need.NO_NEW_SAVES), engine.needOf("ppsspp"))
        val facts = engine.cardFacts(RuntimeEnvironment.getApplication())
        assertEquals(listOf(BottomCards.Emulator("ppsspp", "PPSSPP", "No new saves here")), facts.choose)
        // The bottom card, on Home, on the emulator's page and on its settings: the same card, "Not synced" with "Choose".
        for (page in listOf("home", "emu|ppsspp", "link|ppsspp")) {
            val card = BottomCards.first(facts.copy(background = true, gamesFolder = true), BottomCards.emulatorOf(page))!!
            assertEquals(listOf("PPSSPP", "No new saves here", "Not synced", "Choose its save folder", "Choose"), listOf(card.name, card.file, card.first, card.second, card.button), page)
            assertEquals(Sign.NEEDS, card.sign)
            // One press leads to the page where it is settled: the folder browser, for that emulator's save folder.
            assertEquals(BottomCards.Act.Go("browse|ppsspp"), BottomCards.act(card))
        }
        // The emulator's card on Home carries the red mark, whatever its tile says.
        assertEquals(Sign.NEEDS, HomePage.sign(tileOf("ppsspp", "PPSSPP", Engine.Mark.SYNCED, "All synced", false), facts.choose.map { it.id }.toSet()))
        // Its settings row says the same reason, with the mark and the same button.
        val row = S.rows(engine.settingsFacts(RuntimeEnvironment.getApplication(), engine.snapshot.value, here)).single { it.id == "saves" }
        assertEquals(listOf<Any?>("No new saves here", Sign.NEEDS, "Choose", S.Press.SAVES), listOf(row.under, row.sign, row.button, row.press))
        // It stays so at the next opening: it is not said once and then dropped.
        opened(ago(100), ago(76), ago(52), ago(28), ago(4), ago(1)); engine.sync()
        assertEquals(S.Need.NO_NEW_SAVES, engine.needOf("ppsspp")?.need)
        // "Select" in the folder browser settles it, for the same folder as for another: the row is found again, and the card is gone.
        engine.give("ppsspp", saves.path, "PPSSPP"); engine.useChosen("ppsspp")
        assertNull(engine.needOf("ppsspp")); engine.sync(); assertNull(engine.needOf("ppsspp"), "what was counted before the choice came back")
        assertTrue(engine.cardFacts(RuntimeEnvironment.getApplication()).choose.isEmpty())
        assertNull(S.rows(engine.settingsFacts(RuntimeEnvironment.getApplication(), engine.snapshot.value, here)).single { it.id == "saves" }.sign)
        assertTrue(File(saves, "ULUS10025SAVE000/DATA.BIN").isFile, "choosing a folder moves and deletes nothing")
    }

    @Test
    fun `a save folder that cannot be reached is Not synced with Choose on the card and on its row, and an emulator switched off asks for nothing`() {
        val here = app("ppsspp", "PPSSPP"); Engine.installedForTest = { listOf(here) }
        File(saves, "ULUS10025SAVE000/DATA.BIN").apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { 7 }) }
        engine.give("ppsspp", saves.path, "PPSSPP"); engine.store.setFlag("look:ppsspp", false)
        assertNull(engine.needOf("ppsspp"))
        val out = File(saves.path + ".out").also { assertTrue(saves.renameTo(it)) }
        assertEquals(S.Reason(S.Need.UNREACHABLE), engine.needOf("ppsspp"))
        assertEquals(listOf(BottomCards.Emulator("ppsspp", "PPSSPP", "Saves cannot be reached", unreachable = true)), engine.cardFacts(RuntimeEnvironment.getApplication()).choose)
        val row = S.rows(engine.settingsFacts(RuntimeEnvironment.getApplication(), engine.snapshot.value, here)).single { it.id == "saves" }
        assertEquals(listOf<Any?>("Cannot be reached", Sign.NEEDS, "Choose"), listOf(row.under, row.sign, row.button))
        // Switched off, nothing is asked for it at any level.
        engine.remove("ppsspp", "PPSSPP")
        assertNull(engine.needOf("ppsspp")); assertTrue(engine.cardFacts(RuntimeEnvironment.getApplication()).choose.isEmpty())
        assertTrue(out.renameTo(saves))
    }

    // ---- the folder browser ----

    private val four = B.places(device, listOf("/storage/1A2B-3C4D"), own, listOf("/storage/1A2B-3C4D/Android/data/app.one/files"), appFirst = false)

    @Test
    fun `the folder browser opens on the places to start from, the emulator's own first, and lists no SD card where there is none`() {
        assertEquals(listOf("This device", "SD card", "App storage on this device", "App storage on the SD card"), four.map { it.spot.title })
        // The place this emulator normally saves in is listed first.
        val appFirst = B.places(device, listOf("/storage/1A2B-3C4D"), own, listOf("/storage/1A2B-3C4D/Android/data/app.one/files"), appFirst = true)
        assertEquals(listOf("App storage on this device", "This device", "SD card", "App storage on the SD card"), appFirst.map { it.spot.title })
        // On a handheld that has no SD card, the two places on it are not listed.
        assertEquals(listOf("This device", "App storage on this device"), B.places(device, emptyList(), own, emptyList(), appFirst = false).map { it.spot.title })
        assertEquals(listOf("This device"), B.places(device, emptyList(), null, emptyList(), appFirst = true).map { it.spot.title })
        // The right piece names the folder that is being chosen.
        assertEquals(listOf("Saves folder", "Save states folder", "Games folder"), B.What.entries.map { it.piece })
        // What it was opened for is read from the page's own name.
        assertEquals(B.Target("ppsspp", B.What.SAVES), B.target("ppsspp")); assertEquals(B.Target("ppsspp", B.What.STATES), B.target("ppsspp/states"))
        assertEquals(B.Target(null, B.What.GAMES), B.target("@games")); assertEquals(B.Target(null, B.What.GAMES, "/storage/1A2B-3C4D/ROMs"), B.target("@games|/storage/1A2B-3C4D/ROMs"))
        assertEquals("browse|@games", B.gamesRoute()); assertEquals("browse|@games|/sd/ROMs", B.gamesRoute("/sd/ROMs"))
    }

    @Test
    fun `a folder says how many saves, save states, memory cards or games the app finds in it, else how many files, or empty`() {
        val saves = B.word(B.What.SAVES, cards = false)
        assertEquals("12 saves", B.said(12, 40, saves)); assertEquals("1 save", B.said(1, 3, saves))
        assertEquals("3 save states", B.said(3, 9, B.word(B.What.STATES, cards = false))); assertEquals("1 save state", B.said(1, 1, B.word(B.What.STATES, cards = true)))
        assertEquals("2 memory cards", B.said(2, 2, B.word(B.What.SAVES, cards = true))); assertEquals("1 memory card", B.said(1, 1, B.word(B.What.SAVES, cards = true)))
        assertEquals("2,310 games", B.said(2310, null, B.word(B.What.GAMES, cards = false)))
        // A folder in which the app finds none says how many files it holds, or "empty".
        assertEquals("9 files", B.said(0, 9, saves)); assertEquals("1 file", B.said(0, 1, saves)); assertEquals("empty", B.said(0, 0, saves))
        // One too large to count says nothing: a count of a part of it would be a wrong number.
        assertEquals("", B.said(0, null, saves))
        // Folders that hold saves come first, and among each the order is by name, A to Z.
        val listed = B.order(listOf(B.Folder("TEXTURES", 0, 0), B.Folder("system", 0, 9), B.Folder("SAVEDATA", 12, 30), B.Folder("PPSSPP_STATE", 0, 4), B.Folder("Backup", 2, 2)))
        assertEquals(listOf("Backup", "SAVEDATA", "PPSSPP_STATE", "system", "TEXTURES"), listed.map { it.name })
    }

    @Test
    fun `saves are in the folder stood in or in the folders below it, by the emulator's own way of keeping them`() {
        // A way of keeping saves that has a layout of its own: a folder for each save, with its file in it.
        val layout = { below: Collection<String> -> below.count { it.count { c -> c == '/' } == 1 && it.endsWith("/DATA.BIN") } }
        assertEquals(B.Held(2, 2), B.held(listOf("ULUS1/DATA.BIN", "ULUS2/DATA.BIN", "ULUS2/ICON0.PNG"), leads = true, count = layout))
        assertEquals(B.Held(0, 2), B.held(listOf("SAVEDATA/ULUS1/DATA.BIN", "SAVEDATA/ULUS2/DATA.BIN", "SYSTEM/ppsspp.ini"), leads = true, count = layout))
        assertEquals(B.Held(0, 0), B.held(listOf("SYSTEM/ppsspp.ini"), leads = true, count = layout))
        // Plain save files: in this folder when some lie directly in it, else in the folders below.
        val plain = { below: Collection<String> -> below.count { it.endsWith(".srm") } }
        assertEquals(B.Held(2, 2), B.held(listOf("Game.srm", "mGBA/Other.srm"), leads = false, count = plain))
        assertEquals(B.Held(0, 1), B.held(listOf("mGBA/Other.srm", "notes.txt"), leads = false, count = plain))
        assertEquals(B.Held(0, 0), B.held(emptyList(), leads = false, count = plain))
    }

    @Test
    fun `the card of the folder stood in says where the saves are, and has Select`() {
        val word = B.word(B.What.SAVES, cards = false)
        fun said(card: BottomCards.Card) = listOf<Any?>(card.name, card.file, card.sign, card.first, card.second, card.other, card.button)
        // Saves are in folders below this one: the count and "in the folders below", with the folder mark.
        assertEquals(listOf<Any?>("PSP", "This device/PSP", Sign.FOLDER, "12 saves", "in the folders below", null, "Select"), said(B.card("PSP", "This device/PSP", B.What.SAVES, word, B.Held(0, 12), select = true, remove = false)))
        // Saves are in this folder: the count and "in this folder", with the tick, and "Select" and nothing else.
        assertEquals(listOf<Any?>("SAVEDATA", "This device/PSP/SAVEDATA", Sign.FOUND, "12 saves", "in this folder", null, "Select"), said(B.card("SAVEDATA", "This device/PSP/SAVEDATA", B.What.SAVES, word, B.Held(12, 12), select = true, remove = false)))
        assertEquals(SignTone.FINE, Sign.FOUND.tone); assertEquals(PxIcon.Check, Sign.FOUND.icon); assertEquals(PxIcon.Folder, Sign.FOLDER.icon)
        // None here or below: "No saves here"; opened for save states, "No save states here". "Select" stays: it does not ask first.
        assertEquals(listOf<Any?>("TEXTURES", "This device/PSP/TEXTURES", Sign.FOLDER, "No saves here", "", null, "Select"), said(B.card("TEXTURES", "This device/PSP/TEXTURES", B.What.SAVES, word, B.Held(0, 0), select = true, remove = false)))
        assertEquals("No save states here", B.card("SAVEDATA", "This device/PSP/SAVEDATA", B.What.STATES, B.word(B.What.STATES, false), B.Held(0, 0), select = true, remove = false).first)
        // An added save states folder: the count, "in this folder", and "Remove" beside "Select".
        assertEquals(listOf<Any?>("sstates", "App storage/sstates", Sign.FOUND, "3 save states", "in this folder", "Remove", "Select"), said(B.card("sstates", "App storage/sstates", B.What.STATES, B.word(B.What.STATES, false), B.Held(3, 3), select = true, remove = true)))
        // The games folder: its name, its path and how many games.
        assertEquals(listOf<Any?>("ROMs", "SD card/ROMs", Sign.FOLDER, "4,017 games", "in the folders below", "Remove", "Select"), said(B.card("ROMs", "SD card/ROMs", B.What.GAMES, B.word(B.What.GAMES, false), B.Held(0, 4017), select = true, remove = true)))
        // It is the frame's one card: X presses "Select", and it is pressable as any card with a button.
        val card = B.card("PSP", "This device/PSP", B.What.SAVES, word, B.Held(0, 12), select = true, remove = false)
        assertEquals(BottomCards.Kind.FOLDER, card.kind); assertEquals(BottomCards.Act.Select, BottomCards.act(card)); assertTrue(card.pressable)
        // A place that cannot be opened: the place and the emulator, "Cannot be opened", "Connect to Wi-Fi once". Nothing to press.
        val shut = B.shut("PPSSPP")
        assertEquals(listOf<Any?>("App storage", "PPSSPP", Sign.NO_WIFI, "Cannot be opened", "Connect to Wi-Fi once", null, null), said(shut))
        assertFalse(shut.pressable); assertNull(BottomCards.act(shut)); assertEquals(SignTone.NEEDS, Sign.NO_WIFI.tone)
        // The card's path begins with the place, as the way walked does.
        assertEquals("This device/PSP/SAVEDATA", B.path(four, "$device/PSP/SAVEDATA")); assertEquals("SD card/ROMs", B.path(four, "/storage/1A2B-3C4D/ROMs"))
        assertEquals("App storage/sstates", B.path(four, "$own/sstates")); assertEquals("SAVEDATA", B.name(four, "$device/PSP/SAVEDATA")); assertEquals("App storage", B.name(four, own))
    }

    @Test
    fun `Remove stands beside Select only in a save states folder or a games folder that is in use, and never for saves`() {
        val states = "$device/PSP/PPSSPP_STATE"
        assertTrue(B.removable(B.target("ppsspp/states"), states, states, emptyList()))
        assertFalse(B.removable(B.target("ppsspp/states"), "$device/PSP", states, emptyList()))
        assertFalse(B.removable(B.target("ppsspp/states"), states, null, emptyList()))
        // RetroArch's folders are set in RetroArch: nothing is taken away here.
        assertFalse(B.removable(B.target("retroarch/states"), states, states, emptyList()))
        // A saves folder is never removed: an emulator is kept out of sync by its switch alone.
        assertFalse(B.removable(B.target("ppsspp"), states, states, listOf(states)))
        assertTrue(B.removable(B.target("@games"), "/sd/ROMs", null, listOf("/sd/ROMs"))); assertFalse(B.removable(B.target("@games"), "/sd/ROMs/gba", null, listOf("/sd/ROMs")))
        // "Remove" only tells the app to stop looking there: the browser has no call that deletes a file or a folder.
        val page = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/FolderBrowser.kt").readText()
        assertTrue(Regex("\\.delete\\(|deleteRecursively|renameTo|\\brm -|\\bmv ").findAll(page).none(), "the folder browser touches the player's files")
        assertTrue("engine.giveStatesOf(id, null)" in page && "engine.library.removeFolder(folder)" in page)
    }

    @Test
    fun `the way walked leads back step by step, and B from the top of a place leads to the places`() {
        val way = B.way(four, "$device/PSP/SAVEDATA")
        assertEquals(listOf("This device", "PSP", "SAVEDATA"), way.map { it.word })
        // A on a step goes to that folder.
        assertEquals(listOf(device, "$device/PSP", "$device/PSP/SAVEDATA"), way.map { it.path })
        assertEquals(listOf("App storage on this device", "memcards"), B.way(four, "$own/memcards").map { it.word })
        // B goes up one folder, and from the top of a place to the places to start from.
        assertEquals("$device/PSP", B.up(four, "$device/PSP/SAVEDATA")); assertEquals(device, B.up(four, "$device/PSP")); assertNull(B.up(four, device)); assertNull(B.up(four, own))
        // A whole storage is where to start looking: "Select" is offered from the first folder inside it. An emulator's own storage can be taken as it is.
        assertFalse(B.selectable(four, device)); assertFalse(B.selectable(four, "/storage/1A2B-3C4D")); assertTrue(B.selectable(four, "$device/PSP")); assertTrue(B.selectable(four, own))
    }

    @Test
    fun `a folder's names are there before its counts, and counting moves nothing under a player who has moved`() {
        val names = B.uncounted(listOf("Music", "alarms", "ROMs"))
        assertEquals(listOf("alarms", "Music", "ROMs"), names.map { it.name }); assertTrue(names.none { it.known })
        // Nothing is said of a folder that is not counted yet, and never "empty".
        assertTrue(names.all { B.said(it.count, it.files, B.word(B.What.GAMES, false)).isEmpty() })
        val counted = listOf(B.Folder("ROMs", 4017), B.Folder("alarms", 0, 3), B.Folder("Music", 0, 0))
        assertEquals(listOf("ROMs", "alarms", "Music"), B.settled(names, counted, moved = false).map { it.name })
        val stayed = B.settled(names, counted, moved = true)
        assertEquals(listOf("alarms", "Music", "ROMs"), stayed.map { it.name }); assertEquals(4017, stayed.last().count); assertTrue(stayed.all { it.known })
        // The card is the folder stood in from the first moment, and says that it counts, not that nothing is here.
        val word = B.word(B.What.GAMES, false)
        val soon = B.card("ROMs", "SD card/ROMs", B.What.GAMES, word, null, select = false, remove = false, counting = true)
        assertEquals("Counting", soon.first); assertNull(soon.button); assertEquals("ROMs", soon.name)
        assertEquals("Select", B.card("ROMs", "SD card/ROMs", B.What.GAMES, word, null, select = true, remove = false, counting = true).button)
        assertEquals("", B.card("ROMs", "SD card/ROMs", B.What.GAMES, word, null, select = true, remove = false).first)
    }

    @Test
    fun `inside a folder the bottom card is the folder's, and the browser does not ask again for the folder it is choosing`() {
        val folder = B.card("PSP", "This device/PSP", B.What.SAVES, B.word(B.What.SAVES, false), B.Held(0, 12), select = true, remove = false)
        val other = BottomCards.first(BottomCards.Facts(standing = LookEnd.NO_ANSWER))!!
        try {
            FolderCards.card = folder
            // Inside a folder the card of another matter does not take its place; on every other page the folder's card is not shown.
            assertEquals(folder, FolderCards.over("browse|ppsspp", other)); assertEquals(other, FolderCards.over("link|ppsspp", other)); assertEquals(other, FolderCards.over("home", other))
            FolderCards.card = null
            // On the places to start from the card of another matter comes up, as on every page.
            assertEquals(other, FolderCards.over("browse|ppsspp", other)); assertNull(FolderCards.over("browse|ppsspp", null))
        } finally { FolderCards.card = null }
        // That this emulator's save folder is to be chosen is what the browser is open for: its card is not shown there. Another emulator's is.
        val facts = BottomCards.Facts(choose = listOf(BottomCards.Emulator("ppsspp", "PPSSPP", "No new saves here"), BottomCards.Emulator("melonds", "melonDS", "Saves cannot be reached", unreachable = true)))
        assertEquals(listOf("melonds"), FolderCards.without("browse|ppsspp", facts).choose.map { it.id })
        assertEquals(listOf("melonds"), FolderCards.without("browse|ppsspp/states", facts).choose.map { it.id })
        assertEquals(facts, FolderCards.without("browse|@games", facts)); assertEquals(facts, FolderCards.without("home", facts))
        // "Games not found" leads to the folder browser for the games folder, in one press.
        assertEquals(BottomCards.Act.Go("browse|@games"), BottomCards.act(BottomCards.first(BottomCards.Facts(gamesFolder = false))!!))
    }
}
