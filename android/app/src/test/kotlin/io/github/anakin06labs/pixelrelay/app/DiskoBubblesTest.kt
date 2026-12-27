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
    private val retroArch = Emulator("retroarch", "RetroArch")
    private val time: (Long) -> String = { "Today, 10:40 PM" }
    private val clock: (Long) -> String = { "10:40 PM" }
    private fun game(stand: Stand, name: String = "The Minish Cap", file: String = "The Minish Cap (USA).srm", tiles: List<BottomCards.SaveTile> = emptyList(), matter: String = "", restart: Boolean = true, why: String = "") =
        GameFacts("gba/$name.gba", name, file, stand, "Nova", 1L, matter, tiles, restart, why, GameStatus("rom:1", name, "gba", file, GameState.IN_SYNC, ""))
    private fun synced(name: String, at: Long, device: String? = "Nova", state: Boolean = false) = Synced("gba/$name.gba", name, at, device, "$name (USA)." + if (state) "state1" else "srm", state)
    private val here = BottomCards.SaveTile("Today, 11:10 AM", "from this device", "8 KB", Choice.MINE)
    private val there = BottomCards.SaveTile("Today, 11:02 AM", "from Nova", "8 KB", Choice.THEIRS)
    private val last = BottomCards.SaveTile("25 Dec, 9:30 PM", "last synced", "8 KB", Choice.PUT_BACK)
    private fun bubble(facts: Facts, opened: String? = null) = DiskoBubbles.bubble(facts, opened, time, clock)
    private fun lines(card: DiskoBubbles.Card) = card.lines.map { it.bold + it.text }

    // ---- PR-DISKO-1 ----

    @Test
    fun `the status form shows the game, its save's file name, one line and one mark, and Sync for this game only`() {
        fun of(stand: Stand, why: String = "") = bubble(Facts(retroArch, game(stand, why = why)))
        val synced = of(Stand.SYNCED)
        assertEquals(listOf("The Minish Cap (USA).srm", "Synced · Nova · 10:40 PM"), lines(synced.cards.single())); assertEquals("The Minish Cap", synced.cards.single().name)
        assertEquals(Sign.SYNCED, synced.cards.single().sign); assertFalse(synced.action)
        assertEquals(DiskoBubbles.Foot("This game only", "gba/The Minish Cap.gba", "Sync"), synced.foot)
        // The line is the state, the device and the time, as far as they are known.
        assertEquals("Synced · 10:40 PM", DiskoBubbles.syncedLine(null, 5, clock)); assertEquals("Synced", DiskoBubbles.syncedLine(null, null, clock))
        // Checked, not reached, failed: one line each, the same foot, and nothing red, since nothing is asked of the player.
        val words = mapOf(Stand.CHECKING to "Checking", Stand.AWAY to "Not synced · Server not reached", Stand.FAILED to "Not synced · Sync failed")
        for ((stand, line) in words) of(stand).let {
            assertEquals(listOf("The Minish Cap (USA).srm", line), lines(it.cards.single()), stand.name)
            assertEquals(synced.foot, it.foot, stand.name); assertTrue(it.cards.single().sign.tone != SignTone.NEEDS, stand.name); assertNull(it.say); assertTrue(it.tiles.isEmpty())
        }
        assertEquals(Sign.CHECKING, of(Stand.CHECKING).cards.single().sign); assertEquals(Sign.AWAY, of(Stand.AWAY).cards.single().sign); assertEquals(Sign.AWAY, of(Stand.FAILED).cards.single().sign)
        // The same bubble for a sync that failed as when the server is not reached: only the line differs.
        assertEquals(of(Stand.AWAY).copy(cards = emptyList()), of(Stand.FAILED).copy(cards = emptyList()))
        assertEquals("Not synced · Sync off", lines(of(Stand.NOT_SYNCED, "Sync off").cards.single()).last()); assertEquals("Not synced", lines(of(Stand.NOT_SYNCED).cards.single()).last())
        // A game with no save yet: no file name, the gray mark, and Sync at the foot.
        val none = bubble(Facts(retroArch, game(Stand.NO_SAVE, file = "")))
        assertEquals(listOf("No save yet"), lines(none.cards.single())); assertEquals(Sign.WAITING, none.cards.single().sign); assertEquals(synced.foot, none.foot)
    }

    @Test
    fun `while a save moves the bar stands in the place of the line, with no word, and Sync is not shown`() {
        for ((stand, sign) in listOf(Stand.UP to Sign.UP, Stand.DOWN to Sign.DOWN)) bubble(Facts(retroArch, game(stand))).let {
            val card = it.cards.single()
            assertTrue(card.bar); assertEquals(listOf("The Minish Cap (USA).srm"), lines(card)); assertEquals(sign, card.sign)
            assertNull(it.foot, "Sync is shown while a save is moving"); assertFalse(it.action)
        }
        // With no game known the list has no Sync either while a save of the emulator moves.
        assertNull(bubble(Facts(retroArch, synced = listOf(synced("Game", 5)), moving = true)).foot)
    }

    @Test
    fun `a newer save, two different saves and a save held back are the action form, where the choice is the only thing to press`() {
        // A newer save: his line, and one tile with the save's time, "from" and its device, its size, and Restart. The tile is not pressed.
        val newer = bubble(Facts(retroArch, game(Stand.NEWER, tiles = listOf(there))))
        assertEquals(listOf("The Minish Cap (USA).srm", "Newer save found"), lines(newer.cards.single())); assertEquals(Sign.NEWER, newer.cards.single().sign)
        assertEquals("Found a newer save. Restart to load it.", newer.say)
        assertEquals(listOf(DiskoBubbles.Tile("Today, 11:02 AM", "from Nova · 8 KB", "Restart", null)), newer.tiles)
        // Two saves: his line, and two tiles with no button. A tap on a tile picks that save.
        val two = bubble(Facts(retroArch, game(Stand.TWO, tiles = listOf(here, there))))
        assertEquals(listOf("The Minish Cap (USA).srm", "Two different saves"), lines(two.cards.single())); assertEquals(Sign.NEEDS, two.cards.single().sign)
        assertEquals("Saved on two devices. Pick one to keep.", two.say)
        assertEquals(listOf(DiskoBubbles.Tile("Today, 11:10 AM", "from this device · 8 KB", null, Choice.MINE), DiskoBubbles.Tile("Today, 11:02 AM", "from Nova · 8 KB", null, Choice.THEIRS)), two.tiles)
        // A save held back: the same bubble and tiles. The top line names what looks wrong, and the second tile is the save last synced.
        for (matter in listOf("Blank save", "Smaller save", "Missing files", "Major change", "Different format", "Older save")) {
            val held = bubble(Facts(retroArch, game(Stand.HELD, tiles = listOf(here.copy(choice = Choice.SEND), last), matter = matter)))
            assertEquals(listOf("The Minish Cap (USA).srm", matter), lines(held.cards.single())); assertEquals("Pick one to keep.", held.say)
            assertEquals(listOf("from this device · 8 KB", "last synced · 8 KB"), held.tiles.map { it.second }); assertEquals(listOf(Choice.SEND, Choice.PUT_BACK), held.tiles.map { it.choice })
        }
        // In none of them is Sync there, and nothing deletes a save or leads to a game's earlier saves.
        for (one in listOf(newer, two)) { assertNull(one.foot); assertNull(one.button); assertTrue(one.action); assertNull(one.header) }
        // The file name stands once, on the game's card, and not on a tile.
        assertTrue(two.tiles.none { "srm" in it.time + it.second })
        // A save of today is said with its day, as one of another day is.
        assertEquals("Today, 11:10 AM", DiskoBubbles.day("11:10 AM")); assertEquals("25 Dec, 9:30 PM", DiskoBubbles.day("25 Dec, 9:30 PM")); assertEquals("Yesterday", DiskoBubbles.day("Yesterday")); assertEquals("", DiskoBubbles.day(""))
        // Where the app cannot restart the emulator itself, the newer save is shown without the button.
        assertNull(bubble(Facts(retroArch, game(Stand.NEWER, tiles = listOf(there), restart = false))).tiles.single().button)
    }

    @Test
    fun `with no game the bubble holds three cards, what needs the player first and then the newest synced saves`() {
        val saves = listOf(synced("The Minish Cap", 9), synced("LeafGreen", 8, "this device", state = true), synced("Metroid Fusion", 7), synced("Advance Wars", 6))
        val all = bubble(Facts(retroArch, synced = saves))
        assertEquals("RetroArch", all.header); assertFalse(all.back)
        assertEquals(listOf("The Minish Cap", "LeafGreen", "Metroid Fusion"), all.cards.map { it.name })
        // A synced card: when and from which device, the file's name with "Save" or "Save state", and the tick. It cannot be pressed.
        assertEquals(listOf("Today, 10:40 PM from Nova", "The Minish Cap (USA).srm · Save"), lines(all.cards[0])); assertEquals("Today, 10:40 PM", all.cards[0].lines[0].bold)
        assertEquals(listOf("Today, 10:40 PM from this device", "LeafGreen (USA).state1 · Save state"), lines(all.cards[1]))
        assertTrue(all.cards.all { it.sign == Sign.SYNCED && it.opens == null && !it.needs }); assertFalse(all.rule)
        assertEquals(DiskoBubbles.Foot("All of RetroArch", null, "Sync"), all.foot)
        // One that needs the player stands apart on top, highlighted, and is the only card that can be pressed. Two synced cards follow.
        val two = game(Stand.TWO, "Metroid Fusion", tiles = listOf(here, there)); val held = game(Stand.HELD, "LeafGreen", tiles = listOf(here, last), matter = "Blank save")
        val one = bubble(Facts(retroArch, needs = listOf(two), synced = saves))
        assertEquals(listOf("Metroid Fusion", "The Minish Cap", "LeafGreen"), one.cards.map { it.name }); assertTrue(one.rule)
        assertEquals(listOf("Two different saves"), lines(one.cards[0])); assertTrue(one.cards[0].needs); assertEquals(two.key, one.cards[0].opens)
        assertTrue(one.cards.drop(1).all { it.opens == null }); assertEquals(all.foot, one.foot)
        // Two games need the player: both on top, each naming its own matter, and one synced card. With three, no synced card.
        val both = bubble(Facts(retroArch, needs = listOf(two, held), synced = saves))
        assertEquals(listOf("Metroid Fusion" to "Two different saves", "LeafGreen" to "Blank save", "The Minish Cap" to "Today, 10:40 PM from Nova"), both.cards.map { it.name to lines(it).first() })
        assertEquals(listOf(true, true, false), both.cards.map { it.opens != null })
        assertEquals(listOf(true, true, true), bubble(Facts(retroArch, needs = listOf(two, held, game(Stand.NEWER, "Advance Wars")), synced = saves)).cards.map { it.needs })
        // Fewer than three saves: as many cards as there are. None: "No saves yet", with the same header and foot.
        assertEquals(1, bubble(Facts(retroArch, synced = saves.take(1))).cards.size)
        val none = bubble(Facts(retroArch))
        assertTrue(none.cards.isEmpty()); assertEquals("No saves yet", none.note); assertEquals("RetroArch", none.header); assertEquals(all.foot, none.foot); assertNull(none.button)
    }

    @Test
    fun `a tap on the card that needs the player opens that game's choice under it, and the header's icon is Back`() {
        val two = game(Stand.TWO, "Metroid Fusion", tiles = listOf(here, there)); val held = game(Stand.HELD, "LeafGreen", tiles = listOf(here, last), matter = "Blank save")
        val facts = Facts(retroArch, needs = listOf(two, held), synced = listOf(synced("The Minish Cap", 9)))
        val choice = bubble(facts, opened = two.key)
        assertEquals("RetroArch", choice.header); assertTrue(choice.back)
        // The card stays, alone; his line and the two saves stand under it. Sync is not there.
        assertEquals(listOf("Metroid Fusion"), choice.cards.map { it.name }); assertEquals(listOf("Two different saves"), lines(choice.cards.single()))
        assertEquals("Saved on two devices. Pick one to keep.", choice.say); assertEquals(listOf(Choice.MINE, Choice.THEIRS), choice.tiles.map { it.choice }); assertNull(choice.foot)
        val other = bubble(facts, opened = held.key)
        assertEquals(listOf("Blank save"), lines(other.cards.single())); assertEquals("Pick one to keep.", other.say); assertEquals("last synced · 8 KB", other.tiles.last().second); assertTrue(other.back)
        // A newer save opened from the list is his line and the save with Restart.
        val newer = game(Stand.NEWER, "Advance Wars", tiles = listOf(there))
        bubble(Facts(retroArch, needs = listOf(newer)), opened = newer.key).let { assertEquals("Found a newer save. Restart to load it.", it.say); assertEquals("Restart", it.tiles.single().button) }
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
    fun `one bubble width and one card for every bubble, with the file name once and the mark in the same place`() {
        assertEquals(320, OpenDisko.BUBBLE_WIDE)
        // Every card is the one kind of card: a picture, a name, lines or the bar, and a mark.
        val cards = listOf(Facts(retroArch, game(Stand.SYNCED)), Facts(retroArch, game(Stand.TWO, tiles = listOf(here, there))), Facts(retroArch, needs = listOf(game(Stand.HELD, matter = "Older save")), synced = listOf(synced("Game", 3))), Facts(retroArch.copy(matter = Matter.LOCKED)))
            .flatMap { bubble(it).cards }
        assertTrue(cards.all { it.name.isNotEmpty() && it.lines.size in 1..2 }, cards.toString())
        // His words are his own; every button is at most two words, and none carries a letter of the controller.
        val buttons = listOf("Sync", "Restart", "Unlock", "Choose")
        assertTrue(buttons.all { it.split(' ').size <= 2 })
        val source = java.io.File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/OpenDisko.kt").readText()
        assertFalse("KeyCap(" in source || "PadKey" in source, "a letter of the controller in his bubble")
        assertTrue("FLAG_NOT_FOCUSABLE" in source, "he takes the controller")
        val words = source.lines().flatMap { line -> Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(line).map { it.groupValues[1] }.toList() }
        assertTrue(words.none { Regex("(?i)delete|remove|history|earlier save").containsMatchIn(it) }, "a way to delete a save or to a game's earlier saves")
    }

    @Test
    fun `Disko rests, shows an arrow, a tick, or red, and red stays while a save moves`() {
        val resting = Facts(retroArch, game(Stand.SYNCED))
        assertEquals(Look.RESTING, DiskoBubbles.look(resting))
        assertEquals(Look.UP, DiskoBubbles.look(resting, moving = true)); assertEquals(Look.DOWN, DiskoBubbles.look(resting, moving = false))
        assertEquals(Look.DONE, DiskoBubbles.look(resting, arrived = true))
        // The server out of reach, a sync that failed, a look that runs: nothing the player can do. He rests.
        for (stand in listOf(Stand.AWAY, Stand.FAILED, Stand.CHECKING, Stand.NO_SAVE, Stand.NOT_SYNCED)) assertEquals(Look.RESTING, DiskoBubbles.look(Facts(retroArch, game(stand))), stand.name)
        // What needs the player is red: a choice, a newer save, the emulator itself. He carries one badge at most, so it stays red while a save moves.
        for (stand in listOf(Stand.NEWER, Stand.TWO, Stand.HELD)) { assertEquals(Look.NEEDS, DiskoBubbles.look(Facts(retroArch, game(stand)))); assertEquals(Look.NEEDS, DiskoBubbles.look(Facts(retroArch, game(stand)), moving = true, arrived = true)) }
        assertEquals(Look.NEEDS, DiskoBubbles.look(Facts(retroArch, needs = listOf(game(Stand.TWO)))))
        for (matter in Matter.entries) assertEquals(Look.NEEDS, DiskoBubbles.look(Facts(retroArch.copy(matter = matter), game(Stand.SYNCED))))
        // Red only where the bubble he opens has the button: with a game in hand, another game's matter is not said over it.
        assertEquals(Look.RESTING, DiskoBubbles.look(Facts(retroArch, game(Stand.SYNCED), needs = listOf(game(Stand.TWO, "Other")))))
        assertFalse(bubble(Facts(retroArch, game(Stand.SYNCED), needs = listOf(game(Stand.TWO, "Other")))).action)
        // The tick is shown for three seconds, and he stays three seconds once the emulator is left.
        assertEquals(3_000L, DiskoBubbles.DONE_MILLIS); assertEquals(3_000L, DiskoBubbles.STAYS_MILLIS)
    }

    @Test
    fun `how the engine says a save stands is one of the bubble's states`() {
        fun light(kind: Engine.Light.Kind, line: String, press: Engine.Light.Press? = null) = Engine.Light(kind, "Game", line, press = press, game = "gba/Game.gba")
        fun stand(light: Engine.Light, state: GameState? = null, conflict: Boolean = false, away: Boolean = false) = DiskoBubbles.stand(light, state, conflict, away).first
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
        assertEquals(Stand.FAILED, stand(light(Engine.Light.Kind.NEEDS, "Sync failed", Engine.Light.Press.REVIEW), GameState.FAILED))
        assertEquals(Stand.CHECKING, stand(light(Engine.Light.Kind.WAITING, "Checking"), GameState.WRITING)); assertEquals(Stand.CHECKING, stand(light(Engine.Light.Kind.WAITING, "Checking the server")))
        assertEquals(Stand.AWAY, stand(light(Engine.Light.Kind.WAITING, "Server cannot be reached"), GameState.WAITING_FOR_SERVER, away = true))
        assertEquals(Stand.NOT_SYNCED to "Paused", DiskoBubbles.stand(light(Engine.Light.Kind.WAITING, "Sync is paused", Engine.Light.Press.RESUME), null, false, false))
        assertEquals(Stand.NOT_SYNCED to "Sync off", DiskoBubbles.stand(light(Engine.Light.Kind.WAITING, Engine.Light.OFF), GameState.PAUSED, false, false))
        assertEquals(Stand.NOT_SYNCED to "", DiskoBubbles.stand(light(Engine.Light.Kind.WAITING, "File type not supported", Engine.Light.Press.OPEN), null, false, false))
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
        assertEquals("Blank save", Notes.decision(two.copy(state = GameState.HELD, detail = "The save is blank."), "pcsx2", null).text)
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
    @Test
    fun `the mark of a save that is being checked turns in Disko's bubble as on the app's pages, and no other mark moves`() {
        assertEquals(listOf(Sign.CHECKING), Sign.entries.filter { it.turns })
        assertEquals(Sign.CHECKING, DiskoBubbles.sign(Stand.CHECKING)); assertTrue(Stand.entries.filter { it != Stand.CHECKING }.none { DiskoBubbles.sign(it).turns })
        fun text(name: String) = java.io.File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/$name.kt").readText().replace("\r\n", "\n")
        // Over an emulator the mark is drawn by Android's own views: it turns from the moment it is shown until it is taken away, one turn as long as on a page.
        val view = text("OpenDisko").substringAfter("private class SignView(").substringBefore("\n    }\n")
        assertTrue("turn = if (sign.turns) android.animation.ObjectAnimator.ofFloat(icon, View.ROTATION, 0f, -360f)" in view && "duration = Sign.TURN_MILLIS.toLong(); repeatCount = android.animation.ValueAnimator.INFINITE" in view)
        assertTrue("override fun onAttachedToWindow() { super.onAttachedToWindow(); turn?.start() }" in view && "override fun onDetachedFromWindow() { turn?.cancel(); super.onDetachedFromWindow() }" in view)
        assertTrue("if (sign.turns && LocalMoving.current)" in text("Icons") && "tween(Sign.TURN_MILLIS, easing = LinearEasing)" in text("Icons"))
    }

}
