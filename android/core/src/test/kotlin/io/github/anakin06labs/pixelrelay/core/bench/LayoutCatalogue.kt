package io.github.anakin06labs.pixelrelay.core.bench

import java.io.File

/**
 * One way an emulator can be set up on a device, as that emulator's own code allows: the folder its
 * user gave it, the files it has made there, and where its saves therefore are.
 *
 * The app never looks for a saves folder and never works one out. The user points at it, and it is
 * taken as it is. So an entry says where the saves are, and that is the folder the user points at.
 *
 * To add a layout: one entry in [LayoutCatalogue.all]. To add an emulator: its entries, and its rule
 * in LayoutCatalogueTest.
 */
class Layout(
    /** The emulator's id, as the app knows it. */
    val emulator: String,
    /** What this layout is, in a few words: shown when a check fails. */
    val name: String,
    /** The files on the storage, below its top. A path ending in "/" is an empty folder. */
    val files: List<String>,
    /** The folder the user gave the emulator, below the top of the storage. Null when it was never set up: there is nothing to give. */
    val given: String?,
    /** Where the emulator keeps its saves, below the top of the storage: the folder the user points the app at. */
    val saves: String? = given,
    /**
     * For an emulator whose saves are synced file by file: how it lays saves out, when the files already
     * there show it. Null when nothing there shows it (a folder with no saves yet): every habit is tried.
     */
    val habit: Habit? = null,
)

object LayoutCatalogue {
    private const val N3DS = "Nintendo 3DS/00000000000000000000000000000000/00000000000000000000000000000000/title/00040000/00055d00/data/00000001/main"

    val all: List<Layout> = listOf(
        // ---- RetroArch. The folder asked for is its Saves directory. What is below it follows its own
        // "sort saves" settings, and is looked after as it is.
        Layout("retroarch", "default folder, sorted by emulator core", listOf("RetroArch/saves/mGBA/Game.srm", "RetroArch/saves/Snes9x/Other.srm"), "RetroArch/saves", habit = Habits.BY_CORE),
        Layout("retroarch", "default folder, all at the top", listOf("RetroArch/saves/Game.srm"), "RetroArch/saves", habit = Habits.FLAT),
        Layout("retroarch", "default folder, sorted by the games' folder", listOf("RetroArch/saves/gba/Game.srm"), "RetroArch/saves", habit = Habits.BY_GAMES_FOLDER),
        Layout("retroarch", "set up, never saved a game", listOf("RetroArch/saves/"), "RetroArch/saves"),
        Layout("retroarch", "Play Store build, which keeps saves in its media folder", listOf("Android/media/com.retroarch/RetroArch/saves/Snes9x/Other.srm"), "Android/media/com.retroarch/RetroArch/saves", habit = Habits.BY_CORE),
        Layout("retroarch", "a folder of the user's own", listOf("Emulation/saves/mGBA/Game.srm"), "Emulation/saves", habit = Habits.BY_CORE),
        Layout(
            "retroarch", "its default folder is still there, but it was told to use another",
            listOf("RetroArch/saves/mGBA/Old.srm", "Card/saves/mGBA/Game.srm", "Card/saves/Snes9x/Other.srm"), "Card/saves", habit = Habits.BY_CORE,
        ),
        Layout("retroarch", "saves kept beside the games", listOf("ROMs/gba/Game.gba", "ROMs/gba/Game.srm"), "ROMs", habit = Habits.BY_GAMES_FOLDER),
        Layout("retroarch", "never opened", emptyList(), null),

        // ---- PPSSPP. The folder asked for is its memory stick folder; saves are in PSP/SAVEDATA there.
        Layout("ppsspp", "an older install: the top of storage", listOf("PSP/SAVEDATA/ULUS10000/DATA.BIN"), "", "PSP/SAVEDATA"),
        Layout("ppsspp", "a folder the user chose on its first run", listOf("Games/Handheld/PSP/SAVEDATA/ULUS10000/DATA.BIN", "Games/Handheld/PSP/SYSTEM/ppsspp.ini"), "Games/Handheld", "Games/Handheld/PSP/SAVEDATA"),
        Layout("ppsspp", "a chosen folder that is itself called psp: no second PSP is added", listOf("roms/psp/SAVEDATA/ULUS10000/DATA.BIN"), "roms/psp", "roms/psp/SAVEDATA"),
        Layout("ppsspp", "a chosen folder called PSP in capitals", listOf("Card/PSP/SAVEDATA/"), "Card/PSP", "Card/PSP/SAVEDATA"),
        Layout("ppsspp", "set up, never saved a game", listOf("Portable/PSP/SAVEDATA/", "Portable/PSP/SYSTEM/ppsspp.ini"), "Portable", "Portable/PSP/SAVEDATA"),
        Layout("ppsspp", "its own app storage", listOf("Android/data/org.ppsspp.ppsspp/files/PSP/SAVEDATA/ULUS10000/DATA.BIN"), "Android/data/org.ppsspp.ppsspp/files", "Android/data/org.ppsspp.ppsspp/files/PSP/SAVEDATA"),
        Layout("ppsspp", "never opened", emptyList(), null),

        // ---- Azahar. The folder asked for is its user folder; saves are on the memory card in it, sdmc.
        Layout("azahar", "a user folder with saves", listOf("Emu/3ds/sdmc/$N3DS", "Emu/3ds/config/config.ini", "Emu/3ds/log/azahar_log.txt"), "Emu/3ds", "Emu/3ds/sdmc"),
        // Its first run makes only config, log and gpu_drivers: the memory card comes with the first game started.
        Layout("azahar", "set up, no game started yet", listOf("Emu/3ds/config/config.ini", "Emu/3ds/log/azahar_log.txt", "Emu/3ds/gpu_drivers/"), "Emu/3ds", "Emu/3ds/sdmc"),
        Layout("azahar", "a game started, nothing saved yet", listOf("Emu/3ds/config/config.ini", "Emu/3ds/sdmc/"), "Emu/3ds", "Emu/3ds/sdmc"),
        Layout("azahar", "an old user folder beside the one in use", listOf("ROMs/sdmc/$N3DS", "ROMs/config/config.ini", "ROMs/n3ds/sdmc/$N3DS", "ROMs/n3ds/config/config.ini"), "ROMs/n3ds", "ROMs/n3ds/sdmc"),
        Layout("azahar", "never opened", emptyList(), null),
    )

    /** Builds a layout's files on a new, empty storage and returns its top. */
    fun build(layout: Layout): File {
        val storage = java.nio.file.Files.createTempDirectory("bench-storage").toFile()
        for (path in layout.files) {
            val file = File(storage, path)
            if (path.endsWith("/")) file.mkdirs() else { file.parentFile.mkdirs(); file.writeBytes(content(path.hashCode() and 0xFFFF, 2048)) }
        }
        return storage
    }
}
