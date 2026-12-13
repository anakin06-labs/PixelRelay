package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.FileTree
import io.github.anakin06labs.pixelrelay.core.GameIds
import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.JoinedTree
import io.github.anakin06labs.pixelrelay.core.MappedTree
import io.github.anakin06labs.pixelrelay.core.SwitchSaves
import io.github.anakin06labs.pixelrelay.core.PspDisc
import io.github.anakin06labs.pixelrelay.core.PspStaging
import io.github.anakin06labs.pixelrelay.core.SaveRules
import io.github.anakin06labs.pixelrelay.core.SaveTree
import java.io.File

/**
 * One emulator outside RetroArch, described. This is all it takes to look after an emulator's saves:
 * where they are, which game each save file belongs to, and how a game file says which game it is.
 * Everything else (bundling a game's files, syncing, versions, clashes, restores) is the same for all.
 */
class SaveSource(
    /** This line of saves' own id: its records, its bundles and its place on the server go by it. */
    val id: String,
    /**
     * The emulator it belongs to, as in [Emulators.known]: the one the user picks, pauses and sees it under.
     * A RetroArch core that is a whole emulator in itself is a line of saves of its own, under RetroArch.
     */
    val emulator: String,
    /**
     * The systems it plays, under the names [io.github.anakin06labs.pixelrelay.core.Systems] gives them.
     * Null for one that plays games of any system: a front end for one series of games, for one.
     */
    val platforms: Set<String>?,
    /** The ending its bundles have. */
    val extension: String,
    /** Which game a save file belongs to, from its path below the top of the save tree. Null for a file that is nobody's. */
    val keyOf: (String) -> String?,
    /** The same key, read from a game file. Null when it cannot be read; the save is then named by its key. */
    val gameKey: (LibraryGame) -> String?,
    /** True when the saves sit in a folder Android hides, reached only once the device has been unlocked. */
    val protected: Boolean,
    /** What the line is called where an emulator has more than one: the system, for a RetroArch core. */
    val label: String? = null,
    /** Where the saves are, when they can be found. */
    val tree: (Engine) -> SaveTree?,
) {
    /** Every app this emulator may be installed as: itself and its forks, which keep saves the same way. */
    val packages: Set<String> get() = Emulators.known.firstOrNull { it.id == emulator }?.packages.orEmpty().toSet()
    val name: String get() = Emulators.nameOf(emulator)
}

object SaveSources {
    private fun file(game: LibraryGame): File? = game.local?.path?.let(::File)

    /** The first folder among [candidates] that is there, or the one the user picked for this emulator. */
    private fun folder(engine: Engine, id: String, candidates: List<File>): File? =
        engine.store.text("src:$id")?.let(::File)?.takeIf { it.isDirectory } ?: candidates.distinctBy { it.path }.firstOrNull { it.isDirectory }

    private fun beside(engine: Engine, vararg below: String): List<File> = engine.library.romsRoots.flatMap { root -> below.map { File(root, it) } }

    /**
     * A whole emulator's folder inside RetroArch's saves folder, for a core that is that emulator: the first
     * of [below] that is there. When none is and RetroArch is what plays the system, the first is where it will be.
     */
    private fun inRetroArch(engine: Engine, system: String, vararg below: String): File? {
        val saves = engine.savesRoot ?: return null
        return below.map { File(saves, it) }.firstOrNull { it.isDirectory }
            ?: File(saves, below.first()).takeIf { engine.library.owner(system) == Engine.RETROARCH }
    }

    private val kept = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Pair<String, String>>>()

    /** Something read from an emulator's own settings, kept for a minute so a screen that looks often does not read it each time. */
    private fun remembered(key: String, read: () -> Pair<String, String>): Pair<String, String> {
        kept[key]?.takeIf { System.currentTimeMillis() - it.first < 60_000 }?.let { return it.second }
        return read().also { kept[key] = System.currentTimeMillis() to it }
    }

    val all: List<SaveSource> = listOf(
        // PPSSPP: folders named after the game's nine-character code, in PSP/SAVEDATA.
        SaveSource(
            "ppsspp", "ppsspp", setOf("psp"), PspStaging.EXTENSION, PspStaging::keyOf,
            gameKey = { game -> file(game)?.let(PspDisc::idOf)?.uppercase() }, protected = false,
        ) { engine ->
            val retroArch = engine.store.savesFolder
            val found = (Storage.roots().flatMap { listOf(File(it, "PSP/SAVEDATA"), File(it, "PPSSPP/PSP/SAVEDATA")) } + beside(engine, "psp/PSP/SAVEDATA", "PSP/SAVEDATA"))
                .filter { retroArch == null || !it.path.startsWith(retroArch) }
            folder(engine, "ppsspp", found.sortedByDescending { it.listFiles().orEmpty().size })?.let(::FileTree)
        },
        // Azahar and Citra: below the folder the user gave the emulator, sdmc/Nintendo 3DS/.../title/00040000/<number>/data.
        SaveSource(
            "azahar", "azahar", setOf("3ds"), SaveRules.EXTENSION, SaveRules::n3ds,
            gameKey = { game -> file(game)?.let(GameIds::n3ds) }, protected = false,
        ) { engine ->
            folder(engine, "azahar", beside(engine, "n3ds/sdmc", "3ds/sdmc", "sdmc") + Storage.roots().flatMap { listOf(File(it, "Azahar/sdmc"), File(it, "azahar-emu/sdmc"), File(it, "citra-emu/sdmc")) })
                ?.takeIf { File(it, "Nintendo 3DS").isDirectory }?.let(::FileTree)
        },
        // Dolphin: GameCube saves as files carrying the game's code, Wii saves as a folder per title, in its own protected folder.
        SaveSource(
            "dolphin", "dolphin", setOf("ngc", "wii"), SaveRules.EXTENSION, SaveRules::dolphin,
            gameKey = { game -> file(game)?.let(GameIds::dolphin) }, protected = true,
        ) { engine -> engine.protectedTree("org.dolphinemu.dolphinemu", "files", listOf("GC", "Wii/title")) },
        // PokeDaisy: a front end for Pokémon games of any system. One save file per game, named after the game,
        // in its own protected folder; its games may be for any system, so its saves are matched by name alone.
        SaveSource(
            "pokedaisy", "pokedaisy", null, SaveRules.EXTENSION, SaveRules::namedForGame,
            gameKey = { null }, protected = true,
        ) { engine -> engine.protectedTree("com.pokedaisy.app", "files/saves", listOf(".")) },
        // Eden and the other Switch emulators of its family: a folder per game under its title's number, inside a
        // profile whose own number differs on every device. Saves are kept under names every device agrees on.
        SaveSource(
            "eden", "eden", setOf("switch"), SaveRules.EXTENSION, SwitchSaves::keyOf,
            gameKey = { game -> file(game)?.let(GameIds::switch) }, protected = true,
        ) { engine ->
            engine.protectedTree("dev.eden.eden_emulator", "files", listOf("."))?.let { home ->
                // Where the saves are is the emulator's to say: its settings file names the NAND folder, and
                // the saves folder when the user moved that somewhere else. Reading it means reaching into
                // the emulator's folder, so it is only done when the saves themselves are asked for.
                DeferredTree({ (kept["eden:" + home.path]?.second?.second ?: (home.path + "/nand")) + "/" + SwitchSaves.ROOT }) {
                    val (nand, saves) = remembered("eden:" + home.path) {
                        val settings = runCatching { home.read(SwitchSaves.SETTINGS).decodeToString() }.getOrDefault("")
                        val nand = SwitchSaves.setting(settings, "nand_directory") ?: (home.path + "/nand")
                        nand to (SwitchSaves.movedTo(settings) ?: nand)
                    }
                    val inner = engine.treeAt(saves + "/" + SwitchSaves.ROOT) ?: return@DeferredTree null
                    // The profile comes from the emulator's own list, else from where its saves already are.
                    val profile by lazy {
                        runCatching { SwitchSaves.profileOf(engine.treeAt(nand)!!.read(SwitchSaves.PROFILES)) }.getOrNull() ?: SwitchSaves.profileIn(inner.files().keys)
                    }
                    MappedTree(inner, { SwitchSaves.shared(it, profile) }, { SwitchSaves.local(it, profile) })
                }
            }
        },
        // melonDS: one `.sav` named after the game, beside the game or in melonDS's own folder.
        SaveSource(
            "melonds", "melonds", setOf("nds"), SaveRules.EXTENSION, SaveRules::melonDs,
            gameKey = { game -> file(game)?.nameWithoutExtension }, protected = false,
        ) { engine ->
            val places = linkedMapOf<String, SaveTree>()
            folder(engine, "melonds", beside(engine, "nds"))?.let { places["roms"] = FileTree(it) }
            engine.protectedTree("me.magnum.melonds", "files/saves", listOf("."))?.let { places["app"] = it }
            if (places.isEmpty()) null else JoinedTree(places)
        },
        // Flycast: a memory card of its own for each game, named by the game's code, in Flycast's own folder.
        SaveSource(
            "flycast", "flycast", setOf("dc"), SaveRules.EXTENSION, SaveRules::flycast,
            gameKey = { game -> file(game)?.let(GameIds::dreamcast) }, protected = true,
        ) { engine -> engine.protectedTree("com.flycast.emulator", "files/data", listOf(".")) },
        // Gopher64: save files that end with the game's fingerprint, in Gopher64's own folder.
        SaveSource(
            "gopher64", "gopher64", setOf("n64"), SaveRules.EXTENSION, SaveRules::gopher64,
            gameKey = { game -> file(game)?.let(GameIds::n64) }, protected = true,
        ) { engine -> engine.protectedTree("io.github.gopher64.gopher64", "files/data/saves", listOf(".")) },
        // RetroArch's PPSSPP core is PPSSPP itself: it keeps PPSSPP's own folders, inside RetroArch's saves folder.
        SaveSource(
            "ppsspp-core", Engine.RETROARCH, setOf("psp"), PspStaging.EXTENSION, PspStaging::keyOf,
            gameKey = { game -> file(game)?.let(PspDisc::idOf)?.uppercase() }, protected = false, label = "PSP",
        ) { engine -> inRetroArch(engine, "psp", "PPSSPP/PSP/SAVEDATA", "PSP/SAVEDATA")?.let(::FileTree) },
        // RetroArch's Dolphin core, likewise: Dolphin's own folders, inside RetroArch's saves folder.
        SaveSource(
            "dolphin-core", Engine.RETROARCH, setOf("ngc", "wii"), SaveRules.EXTENSION, SaveRules::dolphin,
            gameKey = { game -> file(game)?.let(GameIds::dolphin) }, protected = false, label = "GameCube",
        ) { engine -> inRetroArch(engine, "ngc", "dolphin-emu/User", "User")?.takeIf { it.isDirectory || engine.library.owner("ngc") == Engine.RETROARCH }?.let(::FileTree) },
    )

    fun of(id: String?): SaveSource? = all.firstOrNull { it.id == id }

    /** The lines of saves an emulator has: one for most, and RetroArch's cores that are whole emulators. */
    fun under(emulator: String): List<SaveSource> = all.filter { it.emulator == emulator }

    /** The emulator a save's line belongs to. */
    fun emulatorOf(sourceId: String?): String? = of(sourceId)?.emulator
}

/**
 * A tree whose place has to be looked up first, in a way that must not be done while drawing a screen.
 * It is found when its files are first asked for, and found afresh each time they are listed, so a
 * folder the user moves is followed. Until then it shows the place it was last found.
 */
class DeferredTree(private val lastKnown: () -> String, private val find: () -> SaveTree?) : SaveTree {
    @Volatile private var found: SaveTree? = null
    override val path: String get() = found?.path ?: lastKnown()
    private fun tree(): SaveTree = find()?.also { found = it } ?: error("the emulator's folder cannot be reached right now")
    override fun files(): Map<String, Long> = tree().files()
    override fun read(path: String): ByteArray = (found ?: tree()).read(path)
    override fun write(path: String, data: ByteArray) = (found ?: tree()).write(path, data)
    override fun delete(path: String) = (found ?: tree()).delete(path)
}
