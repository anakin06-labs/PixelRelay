package io.github.anakin06labs.pixelrelay.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** Finding an emulator's saves below a place (PR-FIND-1). The layouts here are the ones the app syncs by, not made for the test. */
class SaveFinderTest {
    /** A memory card emulator: card files directly in the folder. */
    private val cards = { below: List<String> -> below.count { '/' !in it && it.endsWith(".ps2", ignoreCase = true) } }
    /** PPSSPP: a folder per save, named by the game's code. */
    private val psp = { below: List<String> -> SavePlaces.count(below, PspStaging::keyOf) }

    @Test
    fun `saves are found below a place by the emulator's own layout, however deep`() {
        val storage = listOf("files/PCSX2-Android.ini", "files/bios/scph.bin", "files/memcards/mcd001.ps2", "files/memcards/mcd002.ps2", "files/sstates/x.p2s", "cache/a/b/c.tmp")
        assertEquals(listOf(SaveFinder.Found("files/memcards", 2)), SaveFinder.find(storage, cards))
        // Pointed at any level above, the answer is the same folder.
        assertEquals(listOf(SaveFinder.Found("memcards", 2)), SaveFinder.find(storage.filter { it.startsWith("files/") }.map { it.removePrefix("files/") }, cards))
        // Pointed at the folder itself, it is taken as it stands.
        assertEquals(listOf(SaveFinder.Found("", 2)), SaveFinder.find(listOf("mcd001.ps2", "mcd002.ps2"), cards))
        val card = listOf("ROMs/psp/Game.iso", "ROMs/psp/PSP/SAVEDATA/ULUS10025SAVE000/DATA.BIN", "ROMs/psp/PSP/SAVEDATA/ULUS10025SAVE000/PARAM.SFO", "ROMs/psp/PSP/SAVEDATA/UCUS98737DATA/DATA.BIN", "ROMs/psp/PSP/PPSSPP_STATE/UCUS98737_2.00_0.ppst", "Music/song.mp3")
        assertEquals(listOf(SaveFinder.Found("ROMs/psp/PSP/SAVEDATA", 2)), SaveFinder.find(card, psp))
    }

    @Test
    fun `saves in two folders are two answers, and none is chosen`() {
        val both = listOf("Android/data/app/files/memcards/mcd001.ps2", "backup/old/memcards/mcd001.ps2", "backup/old/memcards/mcd002.ps2", "Pictures/a.png")
        assertEquals(listOf(SaveFinder.Found("Android/data/app/files/memcards", 1), SaveFinder.Found("backup/old/memcards", 2)), SaveFinder.find(both, cards))
    }

    @Test
    fun `where there is no save yet there is no answer`() {
        assertEquals(emptyList(), SaveFinder.find(listOf("files/PCSX2-Android.ini", "files/memcards/readme.txt", "files/bios/scph.bin"), cards))
        assertEquals(emptyList(), SaveFinder.find(emptyList(), psp))
    }
}
