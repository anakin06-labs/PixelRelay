package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.app.DiskoBubbles.Emulator
import io.github.anakin06labs.pixelrelay.app.DiskoBubbles.Facts
import io.github.anakin06labs.pixelrelay.app.DiskoBubbles.GameFacts
import io.github.anakin06labs.pixelrelay.app.DiskoBubbles.Look
import io.github.anakin06labs.pixelrelay.app.DiskoBubbles.Matter
import io.github.anakin06labs.pixelrelay.app.DiskoBubbles.Stand
import io.github.anakin06labs.pixelrelay.app.DiskoBubbles.Synced
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What Disko shows over an emulator, and what the app shows in notifications (PR-DISKO-1, PR-DISKO-2): which bubble, what
 * stands in it and in which order, in the words of the UXR guide. Nothing here is drawn; what is drawn is made of this.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiskoBubblesTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    private val retroArch = Emulator("retroarch", "RetroArch")
    private val time: (Long) -> String = { "Today, 10:40 PM" }
    private val clock: (Long) -> String = { "10:40 PM" }
    private fun game(stand: Stand, name: String = "The Minish Cap", file: String = "The Minish Cap (USA).srm", tiles: List<BottomCards.SaveTile> = emptyList(), matter: String = "", restart: Boolean = true, why: String = "") =
        GameFacts("gba/$name.gba", name, file, stand, 1L, matter, tiles, restart, why, GameStatus("rom:1", name, "gba", file, GameState.IN_SYNC, ""))
    private fun synced(name: String, at: Long, device: String? = "Nova", state: Boolean = false, file: String = "$name (USA)" + if (state) ".state1" else ".srm") = Synced("gba/$name.gba", name, at, device, state, file = file)
    private val here = BottomCards.SaveTile("Today, 11:10 AM", THIS_DEVICE, "8 KB", Choice.MINE)
    private val there = BottomCards.SaveTile("Today, 11:02 AM", "Nova", "8 KB", Choice.THEIRS)
    private val last = BottomCards.SaveTile("25 Dec, 9:30 PM", "Last synced", "8 KB", Choice.PUT_BACK)
    private fun bubble(facts: Facts, opened: String? = null) = DiskoBubbles.bubble(facts, opened, time, clock)
    private fun lines(card: DiskoBubbles.Card) = card.lines.map { it.bold + it.text }

    // ---- PR-DISKO-1 ----

    @Test
    fun `the status form shows the game, one line and one mark, and Sync for that game`() {
        fun of(stand: Stand, why: String = "") = bubble(Facts(retroArch, game(stand, why = why)))
        val synced = of(Stand.SYNCED)
        assertEquals(listOf("Synced · 10:40 PM"), lines(synced.cards.single())); assertEquals("The Minish Cap", synced.cards.single().name)
        assertEquals(Sign.SYNCED, synced.cards.single().sign); assertFalse(synced.action); assertFalse(synced.bar)
        assertEquals("gba/The Minish Cap.gba", synced.foot!!.game)
        assertEquals("Synced", DiskoBubbles.syncedLine(null, clock))
        // Not reached, failed, switched off, no save yet: one line each, the same foot, and nothing red, since nothing is asked of the player.
        for (stand in listOf(Stand.AWAY, Stand.FAILED, Stand.NOT_SYNCED, Stand.NO_SAVE)) of(stand).let {
            assertEquals(1, lines(it.cards.single()).size, stand.name); assertTrue(it.cards.single().sign != Sign.SYNCED, stand.name)
            assertEquals(synced.foot, it.foot, stand.name); assertTrue(it.cards.single().sign.tone != SignTone.NEEDS, stand.name); assertNull(it.say); assertTrue(it.tiles.isEmpty())
        }
    }

    @Test
    fun `while he is at work the line says at what, and a moving bar stands in the place of Sync`() {
        for ((stand, line) in listOf(Stand.CHECKING to "Checking", Stand.FOUND to "Save found", Stand.UP to "Uploading", Stand.DOWN to "Downloading")) bubble(Facts(retroArch, game(stand))).let {
            assertEquals(listOf(line), lines(it.cards.single())); assertTrue(it.bar, line)
            assertNull(it.foot, "Sync is shown while he is at work: $line"); assertFalse(it.action)
        }
        // With no game known the list has the bar as well while a save of the emulator moves or was found.
        for (facts in listOf(Facts(retroArch, synced = listOf(synced("Game", 5)), moving = true), Facts(retroArch, synced = listOf(synced("Game", 5)), found = true))) bubble(facts).let { assertNull(it.foot); assertTrue(it.bar); assertEquals(1, it.cards.size) }
    }

    @Test
    fun `the bubble of a game that is not supported has its cover, its console and the gray mark, and nothing to press`() {
        val game = game(Stand.UNSUPPORTED, file = "").copy(console = "Dreamcast"); val said = bubble(Facts(retroArch, game, needs = listOf(game(Stand.TWO, "Other")), synced = listOf(synced("Third", 5))))
        assertEquals("The Minish Cap" to listOf("Dreamcast"), said.cards.single().let { it.name to lines(it) }); assertEquals(Sign.UNSUPPORTED to SignTone.QUIET, said.cards.single().sign.let { it to it!!.tone })
        assertEquals(bubble(Facts(retroArch, game(Stand.SYNCED))).cards.single().picture, said.cards.single().picture, "its cover is not shown")
        assertEquals("Not supported. Saves won't sync.", said.note); assertNull(said.foot); assertFalse(said.bar); assertNull(said.button); assertTrue(said.tiles.isEmpty()); assertFalse(said.action)
        assertEquals(Look.MISSING, DiskoBubbles.look(Facts(retroArch, game, moving = true, found = true), moving = true, arrived = true))
    }

    @Test
    fun `the bubble of a game that is missing on the server has that game alone, and nothing of a save`() {
        val missing = game(Stand.MISSING, file = "").copy(console = "PlayStation 2", disc = true)
        // Another game of the emulator needs the player, and others are synced: neither is said here.
        val said = bubble(Facts(retroArch, missing, needs = listOf(game(Stand.TWO, "Other")), synced = listOf(synced("Third", 5))))
        assertEquals("The Minish Cap" to listOf("PlayStation 2"), said.cards.single().let { it.name to lines(it) }); assertTrue(said.cards.single().sign.let { it != Sign.SYNCED && it.tone != SignTone.NEEDS })
        assertEquals("Not on your server. Saves won't sync.", said.note)
        assertNull(said.foot); assertFalse(said.bar); assertNull(said.header); assertNull(said.button); assertTrue(said.tiles.isEmpty()); assertFalse(said.action)
        assertTrue(said.cards.single().picture != bubble(Facts(retroArch, missing.copy(disc = false))).cards.single().picture, "a disc and a cartridge look the same")
        // Nothing covers it while the game runs: a save of another game that moves is not this game's. Only the emulator's own matter goes before it.
        assertEquals(Look.MISSING, DiskoBubbles.look(Facts(retroArch, missing, moving = true, found = true), moving = true, arrived = true))
        assertEquals(Look.NEEDS, DiskoBubbles.look(Facts(retroArch.copy(matter = Matter.LOCKED), missing)))
    }

    @Test
    fun `a newer save, two different saves and a save held back are the action form, where the choice is the only thing to press`() {
        // A newer save: his line, and one tile with the save's time, its device, its size, and Restart. The tile is not pressed.
        val newer = bubble(Facts(retroArch, game(Stand.NEWER, tiles = listOf(there))))
        assertEquals(listOf("The Minish Cap (USA).srm", "Newer save found"), lines(newer.cards.single())); assertEquals(Sign.NEWER, newer.cards.single().sign)
        assertEquals("Found a newer save. Restart closes RetroArch to load it.", newer.say)
        assertEquals(listOf(DiskoBubbles.Tile("Today, 11:02 AM", "Nova · 8 KB", "Restart", null, "The Minish Cap (USA).srm")), newer.tiles)
        // Two saves: his line, and two tiles with no button. A tap on a tile picks that save.
        val two = bubble(Facts(retroArch, game(Stand.TWO, tiles = listOf(here, there))))
        assertEquals(listOf("The Minish Cap (USA).srm", "Two different saves"), lines(two.cards.single())); assertEquals(Sign.NEEDS, two.cards.single().sign)
        assertEquals("Pick the one to play. Both are kept. This closes RetroArch.", two.say)
        assertEquals(listOf(DiskoBubbles.Tile("Today, 11:10 AM", "This device · 8 KB", null, Choice.MINE, "The Minish Cap (USA).srm"), DiskoBubbles.Tile("Today, 11:02 AM", "Nova · 8 KB", null, Choice.THEIRS, "The Minish Cap (USA).srm")), two.tiles)
        // A save held back: the same bubble and tiles. The top line names what looks wrong, and the second tile is the save last synced.
        for (matter in listOf("Blank save", "Smaller save", "Missing files", "Major change", "Different format", "Older save")) {
            val held = bubble(Facts(retroArch, game(Stand.HELD, tiles = listOf(here.copy(choice = Choice.SEND), last), matter = matter)))
            assertEquals(listOf("The Minish Cap (USA).srm", matter), lines(held.cards.single())); assertTrue(held.tiles.all { it.file == "The Minish Cap (USA).srm" }); assertEquals("Pick the one to play. Both are kept. This closes RetroArch.", held.say)
            assertEquals(listOf("This device · 8 KB", "Last synced · 8 KB"), held.tiles.map { it.second }); assertEquals(listOf(Choice.SEND, Choice.PUT_BACK), held.tiles.map { it.choice })
        }
        // Where the app cannot restart the emulator there is no Restart, and he does not speak of one.
        bubble(Facts(retroArch, game(Stand.NEWER, tiles = listOf(there)).copy(restart = false))).let { closed -> assertEquals("Found a newer save. Close RetroArch to load it.", closed.say); assertTrue(closed.tiles.none { it.button != null }) }
        // Where the app does not close the emulator for it, he does not say so.
        for ((stand, line) in listOf(Stand.TWO to "Pick the one to play. Both are kept.", Stand.HELD to "Pick the one to play. Both are kept.")) assertEquals(line, bubble(Facts(retroArch, game(stand, tiles = listOf(here, there)).copy(restart = false))).say)
        // In none of them is Sync there, and nothing deletes a save or leads to a game's earlier saves.
        for (one in listOf(newer, two)) { assertNull(one.foot); assertNull(one.button); assertTrue(one.action); assertNull(one.header) }
        // Where the file is not known its name is left out, and nothing stands in its place.
        bubble(Facts(retroArch, game(Stand.TWO, file = "", tiles = listOf(here, there)))).let { bare -> assertEquals(listOf("Two different saves"), lines(bare.cards.single())); assertTrue(bare.tiles.all { it.file.isEmpty() }) }
        // A save of today is said with its day, as one of another day is.
        assertEquals("Today, 11:10 AM", DiskoBubbles.day("11:10 AM")); assertEquals("25 Dec, 9:30 PM", DiskoBubbles.day("25 Dec, 9:30 PM")); assertEquals("Yesterday", DiskoBubbles.day("Yesterday")); assertEquals("", DiskoBubbles.day(""))
        // Where the app cannot restart the emulator itself, the newer save is shown without the button.
        assertNull(bubble(Facts(retroArch, game(Stand.NEWER, tiles = listOf(there), restart = false))).tiles.single().button)
    }

    @Test
    fun `with no game the bubble holds three cards, what needs the player first and then the newest synced saves`() {
        val saves = listOf(synced("The Minish Cap", 9), synced("LeafGreen", 8, THIS_DEVICE, state = true), synced("Metroid Fusion", 7), synced("Advance Wars", 6))
        val all = bubble(Facts(retroArch, synced = saves))
        assertEquals("RetroArch", all.header); assertFalse(all.back)
        assertEquals(listOf("The Minish Cap", "LeafGreen", "Metroid Fusion"), all.cards.map { it.name })
        // A synced card: "Save" or "Save state" and when, the device it came from, the name of its file, and the tick. It cannot be pressed.
        assertEquals(listOf("Save · Today, 10:40 PM", "Nova", "The Minish Cap (USA).srm"), lines(all.cards[0])); assertEquals("Save", all.cards[0].lines[0].bold)
        assertEquals(listOf("Save state · Today, 10:40 PM", "This device", "LeafGreen (USA).state1"), lines(all.cards[1]))
        assertEquals(listOf("Save · Today, 10:40 PM", "Nova"), lines(bubble(Facts(retroArch, synced = listOf(synced("The Minish Cap", 9, file = "")))).cards.single()))
        assertTrue(all.cards.all { it.sign == Sign.SYNCED && it.opens == null && !it.needs }); assertFalse(all.rule)
        assertEquals(DiskoBubbles.Foot(null, "Sync"), all.foot)
        // One that needs the player stands apart on top, highlighted, and is the only card that can be pressed. Two synced cards follow.
        val two = game(Stand.TWO, "Metroid Fusion", tiles = listOf(here, there)); val held = game(Stand.HELD, "LeafGreen", tiles = listOf(here, last), matter = "Blank save")
        val one = bubble(Facts(retroArch, needs = listOf(two), synced = saves))
        assertEquals(listOf("Metroid Fusion", "The Minish Cap", "LeafGreen"), one.cards.map { it.name }); assertTrue(one.rule)
        assertEquals(listOf("The Minish Cap (USA).srm", "Two different saves"), lines(one.cards[0])); assertTrue(one.cards[0].needs); assertEquals(two.key, one.cards[0].opens)
        assertTrue(one.cards.drop(1).all { it.opens == null }); assertEquals(all.foot, one.foot)
        // Two games need the player: both on top, each naming its own matter, and one synced card. With three, no synced card.
        val both = bubble(Facts(retroArch, needs = listOf(two, held), synced = saves))
        assertEquals(listOf("Metroid Fusion" to "Two different saves", "LeafGreen" to "Blank save", "The Minish Cap" to "Save · Today, 10:40 PM"), both.cards.map { it.name to lines(it).first { line -> ".srm" !in line } })
        assertEquals(listOf(true, true, false), both.cards.map { it.opens != null })
        assertEquals(listOf(true, true, true), bubble(Facts(retroArch, needs = listOf(two, held, game(Stand.NEWER, "Advance Wars")), synced = saves)).cards.map { it.needs })
        // Fewer than three saves: as many cards as there are. None: "No saves yet", with the same header and foot.
        assertEquals(1, bubble(Facts(retroArch, synced = saves.take(1))).cards.size)
        val none = bubble(Facts(retroArch))
        // Where it is not known that there are none, that is said in its place.
        assertEquals("Not synced · Server not reached", bubble(Facts(retroArch, unsure = "Not synced · Server not reached")).note); assertNull(bubble(Facts(retroArch, synced = saves.take(1), unsure = "Not synced")).note)
        assertTrue(none.cards.isEmpty()); assertEquals("No saves yet", none.note); assertEquals("RetroArch", none.header); assertEquals(all.foot, none.foot); assertNull(none.button)
    }

    @Test
    fun `a tap on the card that needs the player opens that game's choice under it, and the header's icon is Back`() {
        val two = game(Stand.TWO, "Metroid Fusion", tiles = listOf(here, there)); val held = game(Stand.HELD, "LeafGreen", tiles = listOf(here, last), matter = "Blank save")
        val facts = Facts(retroArch, needs = listOf(two, held), synced = listOf(synced("The Minish Cap", 9)))
        val choice = bubble(facts, opened = two.key)
        assertEquals("RetroArch", choice.header); assertTrue(choice.back)
        // The card stays, alone; his line and the two saves stand under it. Sync is not there.
        assertEquals(listOf("Metroid Fusion"), choice.cards.map { it.name }); assertEquals(listOf("The Minish Cap (USA).srm", "Two different saves"), lines(choice.cards.single()))
        assertEquals("Pick the one to play. Both are kept. This closes RetroArch.", choice.say); assertEquals(listOf(Choice.MINE, Choice.THEIRS), choice.tiles.map { it.choice }); assertNull(choice.foot)
        val other = bubble(facts, opened = held.key)
        assertEquals(listOf("The Minish Cap (USA).srm", "Blank save"), lines(other.cards.single())); assertEquals("Pick the one to play. Both are kept. This closes RetroArch.", other.say); assertEquals("Last synced · 8 KB", other.tiles.last().second); assertTrue(other.back)
        // A newer save opened from the list is his line and the save with Restart.
        val newer = game(Stand.NEWER, "Advance Wars", tiles = listOf(there))
        bubble(Facts(retroArch, needs = listOf(newer)), opened = newer.key).let { assertEquals("Found a newer save. Restart closes RetroArch to load it.", it.say); assertEquals("Restart", it.tiles.single().button) }
        // A game that needs nothing any more has no choice to open: the list is shown.
        assertFalse(bubble(facts, opened = "gba/Gone.gba").back)
    }

    @Test
    fun `an emulator that needs the player has its own bubble, alone, with Unlock or Choose and never Sync`() {
        val game = game(Stand.SYNCED); val saves = listOf(synced("The Minish Cap", 9))
        fun of(matter: Matter, folder: String = "", folders: Int = 0) = bubble(Facts(Emulator("ppsspp", "PPSSPP", matter, folder, folders), game, listOf(game(Stand.TWO)), saves))
        val locked = of(Matter.LOCKED)
        assertEquals(listOf("Saves locked by Android", "Not synced"), lines(locked.cards.single())); assertEquals("PPSSPP", locked.cards.single().name)
        assertEquals(Sign.LOCKED, locked.cards.single().sign); assertEquals(DiskoBubbles.Picture.EMULATOR, locked.cards.single().picture)
        assertEquals("I can't reach its saves.", locked.say); assertEquals(DiskoBubbles.Button("Unlock", "pairing|ppsspp"), locked.button)
        // No new saves: the save folder under the name. "Not synced", and never that the app noticed something.
        val quiet = of(Matter.NO_NEW_SAVES, "PPSSPP/PSP/SAVEDATA")
        assertEquals(listOf("PPSSPP/PSP/SAVEDATA", "Not synced"), lines(quiet.cards.single())); assertEquals("No new saves are coming from this folder.", quiet.say)
        val several = of(Matter.SEVERAL, folders = 2)
        assertEquals(listOf("Found in 2 folders", "Not synced"), lines(several.cards.single())); assertEquals("Its saves are in more than one folder.", several.say)
        val away = of(Matter.UNREACHABLE)
        assertEquals(listOf("Cannot be reached", "Not synced"), lines(away.cards.single())); assertEquals("I can't reach this folder.", away.say)
        // "Not synced", the red mark and "Choose" are the same in all three; Choose opens the emulator's save folder page.
        for (one in listOf(quiet, several, away)) { assertEquals(DiskoBubbles.Button("Choose", "browse|ppsspp"), one.button); assertEquals(Sign.NEEDS, one.cards.single().sign) }
        // While it stands it is the only bubble, also with a game running: no games are listed, and Sync is not shown.
        for (one in listOf(locked, quiet, several, away)) {
            assertEquals(1, one.cards.size); assertNull(one.foot); assertNull(one.header); assertTrue(one.tiles.isEmpty())
            assertTrue(one.button!!.word.split(' ').size <= 2); assertFalse("notice" in (one.say + lines(one.cards.single())).lowercase())
        }
    }

    @Test
    fun `Disko rests, shows a save that is found, an arrow, a tick, or red, and red stays while a save moves`() {
        val resting = Facts(retroArch, game(Stand.SYNCED))
        assertEquals(Look.RESTING, DiskoBubbles.look(resting))
        assertEquals(Look.UP, DiskoBubbles.look(resting, moving = true)); assertEquals(Look.DOWN, DiskoBubbles.look(resting, moving = false))
        assertEquals(Look.DONE, DiskoBubbles.look(resting, arrived = true)); assertEquals(Look.FOUND, DiskoBubbles.look(resting.copy(found = true))); assertEquals(Look.UP, DiskoBubbles.look(resting.copy(found = true), moving = true))
        // The server out of reach, a sync that failed, a look that runs: nothing the player can do. He rests.
        for (stand in listOf(Stand.AWAY, Stand.FAILED, Stand.CHECKING, Stand.NO_SAVE, Stand.NOT_SYNCED)) assertEquals(Look.RESTING, DiskoBubbles.look(Facts(retroArch, game(stand))), stand.name)
        // But the save just made is still on this device alone: that is seen without a press, by the gray mark, and what needs the player goes before it.
        for (stand in listOf(Stand.AWAY, Stand.FAILED)) { assertEquals(Look.MISSING, DiskoBubbles.look(Facts(retroArch, game(stand).copy(waits = true))), stand.name); assertEquals(Look.UP, DiskoBubbles.look(Facts(retroArch, game(stand).copy(waits = true)), moving = true)); assertEquals(Look.NEEDS, DiskoBubbles.look(Facts(retroArch.copy(matter = Matter.LOCKED), game(stand).copy(waits = true)))) }
        // What needs the player is red: a choice, a newer save, the emulator itself. He carries one badge at most, so it stays red while a save moves.
        for (stand in listOf(Stand.NEWER, Stand.TWO, Stand.HELD)) { assertEquals(Look.NEEDS, DiskoBubbles.look(Facts(retroArch, game(stand)))); assertEquals(Look.NEEDS, DiskoBubbles.look(Facts(retroArch, game(stand)), moving = true, arrived = true)) }
        assertEquals(Look.NEEDS, DiskoBubbles.look(Facts(retroArch, needs = listOf(game(Stand.TWO)))))
        for (matter in Matter.entries) assertEquals(Look.NEEDS, DiskoBubbles.look(Facts(retroArch.copy(matter = matter), game(Stand.SYNCED))))
        // Red only where the bubble he opens has the button: with a game in hand, another game's matter is not said over it.
        assertEquals(Look.RESTING, DiskoBubbles.look(Facts(retroArch, game(Stand.SYNCED), needs = listOf(game(Stand.TWO, "Other")))))
        assertFalse(bubble(Facts(retroArch, game(Stand.SYNCED), needs = listOf(game(Stand.TWO, "Other")))).action)
        // The tick is shown for three seconds, and he stays five seconds once the emulator is left.
        assertEquals(3_000L, DiskoBubbles.DONE_MILLIS); assertEquals(5_000L, DiskoBubbles.STAYS_MILLIS)
    }

    @Test
    fun `at the edge Disko stands clear of the menu a handheld pulls in from the middle, on every screen`() {
        // The two handhelds, with where their own menu takes the touch: from, to, and the height of the screen. Both have two pixels to a dp or a little more.
        for ((screen, menu) in listOf(960 to 360..600, 1080 to 402..678)) for (area in listOf(200, 240)) for (at in -screen..screen step 7) {
            val middle = screen / 2 + DiskoEdge.place(at, screen, area); val his = middle - area / 2..middle + area / 2
            assertTrue(his.last <= menu.first || his.first >= menu.last, "$screen, put at $at: $his lies on $menu"); assertTrue(his.first >= 0 && his.last <= screen, "$screen, put at $at: $his")
        }
        // Put in the middle he stands just above it, below the middle just below, and anywhere else where he was put.
        assertTrue(DiskoEdge.place(0, 960, 200) in -240..-220); assertEquals(-DiskoEdge.place(0, 960, 200), DiskoEdge.place(5, 960, 200)); assertEquals(-300, DiskoEdge.place(-300, 960, 200))
        // On a very low screen he still stands whole on it.
        assertEquals(-60, DiskoEdge.place(0, 320, 200))
        assertTrue(DiskoEdge.moves(0f, 60f, 2f)); assertFalse(DiskoEdge.moves(0f, 40f, 2f)); assertFalse(DiskoEdge.moves(40f, 60f, 2f)); assertTrue(DiskoEdge.moves(-20f, -60f, 2f))
    }

    @Test
    fun `how the engine says a save stands is one of the bubble's states`() {
        fun light(kind: Engine.Light.Kind, line: String, press: Engine.Light.Press? = null) = Engine.Light(kind, "Game", line, sayOf(line), press = press, game = "gba/Game.gba")
        fun stand(light: Engine.Light, state: GameState? = null, conflict: Boolean = false, away: Boolean = false) = DiskoBubbles.stand(light, state, conflict, awayIf(away)).first
        assertEquals(Stand.SYNCED, stand(light(Engine.Light.Kind.SAFE, "Synced"), GameState.IN_SYNC)); assertEquals(Stand.NO_SAVE, stand(light(Engine.Light.Kind.SAFE, "No saves")))
        assertEquals(Stand.UP, stand(light(Engine.Light.Kind.UP, "Uploading"))); assertEquals(Stand.DOWN, stand(light(Engine.Light.Kind.DOWN, "Downloading")))
        assertEquals(Stand.TWO, stand(light(Engine.Light.Kind.NEEDS, "Save conflict", Engine.Light.Press.REVIEW), GameState.CONFLICT))
        assertEquals(Stand.HELD, stand(light(Engine.Light.Kind.NEEDS, "Unexpected save change", Engine.Light.Press.REVIEW), GameState.HELD))
        // Written again while a decision on it is open: the decision stands.
        assertEquals(Stand.TWO, stand(light(Engine.Light.Kind.NEEDS, "Save conflict", Engine.Light.Press.REVIEW), GameState.WRITING, conflict = true))
        assertEquals(Stand.HELD, stand(light(Engine.Light.Kind.NEEDS, "Unexpected save change", Engine.Light.Press.REVIEW), GameState.WRITING))
        assertEquals(Stand.NEWER, stand(light(Engine.Light.Kind.NEEDS, "Newer save on the server", Engine.Light.Press.LOAD), GameState.WAITING_FOR_EMULATOR))
        assertEquals(Stand.NEWER, stand(light(Engine.Light.Kind.NEEDS, "Newer save state on the server. Close RetroArch to load"), GameState.IN_SYNC))
        // A sync that failed is not asked of the player: it is tried again by itself.
        assertEquals(Stand.FAILED, stand(light(Engine.Light.Kind.WAITING, "Sync failed", Engine.Light.Press.OPEN), GameState.FAILED))
        assertEquals(Stand.FOUND, stand(light(Engine.Light.Kind.WAITING, Engine.Light.FOUND), GameState.WRITING)); assertEquals(Stand.CHECKING, stand(light(Engine.Light.Kind.WAITING, "Checking"))); assertEquals(Stand.CHECKING, stand(light(Engine.Light.Kind.WAITING, "Checking the server")))
        assertEquals(Stand.AWAY, stand(light(Engine.Light.Kind.WAITING, "Server cannot be reached"), GameState.WAITING_FOR_SERVER, away = true))
        assertEquals(Stand.NOT_SYNCED to "Paused", DiskoBubbles.stand(light(Engine.Light.Kind.WAITING, "Sync is paused", Engine.Light.Press.RESUME), null, false, LookEnd.FINE))
        assertEquals(Stand.NOT_SYNCED to "Sync off", DiskoBubbles.stand(light(Engine.Light.Kind.WAITING, Engine.Light.OFF), GameState.PAUSED, false, LookEnd.FINE))
        assertEquals(Stand.NOT_SYNCED to "", DiskoBubbles.stand(light(Engine.Light.Kind.WAITING, "This save file is not synced", Engine.Light.Press.OPEN), null, false, LookEnd.FINE))
    }

    // ---- PR-DISKO-2 ----

    @Test
    fun `every notification is a title and a text in the words of its kind`() {
        // The last save that moved: the game's name and what happened, with Pause. Before any save has moved it says so.
        assertEquals(Notes.Note("PixelRelay", "No saves synced yet", "Pause"), Notes.last(false, null))
        assertEquals(Notes.Note("The Minish Cap", "Save uploaded", "Pause"), Notes.last(false, Moved("The Minish Cap", 1, false, 5)))
        assertEquals(Notes.Note("The Minish Cap", "Newer save downloaded, from Nova", "Pause"), Notes.last(false, Moved("The Minish Cap", 1, true, 5, "Nova")))
        assertEquals("Newer save downloaded", Notes.last(false, Moved("The Minish Cap", 1, true, 5)).text)
        // While everything is paused: the app's name, "Paused", and Resume.
        assertEquals(Notes.Note("PixelRelay", "Paused", "Resume"), Notes.last(true, Moved("The Minish Cap", 1, false, 5)))
        // A save that needs a decision: the game's name and what the matter is; for one held back, what looks wrong. No button; a press opens the game's page.
        val two = GameStatus("rom:1", "Armored Core 3 (USA)", "ps2", "x", GameState.CONFLICT, "")
        assertEquals(Notes.Note("Armored Core 3", "Two different saves", null, gamePage("ps2/Armored Core 3.iso", "pcsx2")), Notes.decision(two, "pcsx2", "ps2/Armored Core 3.iso"))
        assertEquals("Blank save", Notes.decision(two.copy(state = GameState.HELD, detail = "The save is blank."), "pcsx2", null, io.github.anakin06labs.pixelrelay.core.Doubt.BLANK).text)
        assertEquals("emu|pcsx2", Notes.decision(two, "pcsx2", null).route)
        // An emulator that now syncs: its name, and a press opens its page. No button.
        assertEquals(Notes.Note("melonDS", "Saves sync from now on", null, "emu|melonds"), Notes.syncsNow("melonds", "melonDS"))
        // An emulator that needs the player, where Disko cannot show it.
        assertEquals(Notes.Note("PPSSPP", "Saves locked by Android", null, "emu|ppsspp"), Notes.needs(Emulator("ppsspp", "PPSSPP", Matter.LOCKED)))
        assertEquals("Found in 2 folders", Notes.needs(Emulator("ppsspp", "PPSSPP", Matter.SEVERAL, folders = 2))!!.text); assertEquals("Cannot be reached", Notes.needs(Emulator("ppsspp", "PPSSPP", Matter.UNREACHABLE))!!.text)
        assertEquals("Not synced", Notes.needs(Emulator("ppsspp", "PPSSPP", Matter.NO_NEW_SAVES, "PPSSPP/PSP/SAVEDATA"))!!.text)
        assertNull(Notes.needs(Emulator("ppsspp", "PPSSPP")))
        // Every button is one word.
        assertTrue(listOf(Notes.last(false, null), Notes.last(true, null)).all { it.button!!.matches(Regex("[A-Z][a-z]+")) })
    }

    @Test
    fun `a decision Disko shows over its emulator is not a notification as well`() {
        val waiting = listOf("Game" to "retroarch", "Fourth" to "melonds", "Card" to "pcsx2")
        // No emulator open, or Disko not shown: every decision is a notification.
        assertEquals(waiting, Notes.decisions(waiting, null) { it.second })
        // Disko is over RetroArch: he has its decision, and the others stay notifications.
        assertEquals(listOf("Fourth" to "melonds", "Card" to "pcsx2"), Notes.decisions(waiting, "retroarch") { it.second })
    }
}
