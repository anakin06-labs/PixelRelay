package io.github.anakin06labs.pixelrelay.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The folders of a real SD card, on which the browser once said "Movies: 1 save" for a PSP emulator. */
class SavePlacesTest {
    private val card = listOf(
        "Movies/Some.Film.2020/file.mkv", "BIOS/pcsx2-shaders/a.fx", "ROMs/switch/Mina the Hollower [0100DCD01F306000]/game.nsp",
        "ROMs/psp/Burnout.iso", "ROMs/psp/PSP/SAVEDATA/.nomedia", "ROMs/psp/PSP/SAVEDATA/ULUS10025SAVE000/DATA.BIN",
        "ROMs/psp/PSP/SAVEDATA/ULUS10025SAVE000/PARAM.SFO", "ROMs/psp/PSP/SAVEDATA/ULUS102340000/DATA.BIN",
    )
    private fun at(folder: String) = card.filter { it.startsWith("$folder/") }.map { it.removePrefix("$folder/") }
    private fun shown(folder: String) = SavePlaces.within(at(folder)) { SavePlaces.count(it, PspStaging::keyOf) }
    private fun stoodIn(folder: String) = SavePlaces.count(at(folder), PspStaging::keyOf)

    @Test
    fun `the number on a folder leads to the saves below it, and nothing else is counted`() {
        assertEquals(listOf(0, 0, 0), listOf("Movies", "BIOS", "ROMs/switch").map(::shown))
        assertEquals(listOf(2, 2, 2, 2), listOf("ROMs", "ROMs/psp", "ROMs/psp/PSP", "ROMs/psp/PSP/SAVEDATA").map(::shown))
        val n3ds = "ROMs/n3ds/sdmc/Nintendo 3DS/${"0".repeat(32)}/${"0".repeat(32)}/title/00040000/0011c500/data/00000001/save_data/main"
        assertEquals(1, SavePlaces.within(listOf(n3ds)) { SavePlaces.count(it, SaveRules::n3ds) }, "the deepest there is")
        assertTrue(n3ds.split('/').size < SavePlaces.DEEPEST)
        assertEquals(listOf(0, 0, 0, 2), listOf("ROMs", "ROMs/psp", "ROMs/psp/PSP", "ROMs/psp/PSP/SAVEDATA").map(::stoodIn))
    }
}
