package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.FileTree
import io.github.anakin06labs.pixelrelay.core.GameIds
import io.github.anakin06labs.pixelrelay.core.LibraryGame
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
    /** The emulator's id, as in [Emulators.known]. */
    val id: String,
    val packages: Set<String>,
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
    /** Where the saves are, when they can be found. */
    val tree: (Engine) -> SaveTree?,
)

object SaveSources {
    private fun file(game: LibraryGame): File? = game.local?.path?.let(::File)

    /** The first folder among [candidates] that is there, or the one the user picked for this emulator. */
    private fun folder(engine: Engine, id: String, candidates: List<File>): File? =
        engine.store.text("src:$id")?.let(::File)?.takeIf { it.isDirectory } ?: candidates.distinctBy { it.path }.firstOrNull { it.isDirectory }

    private fun beside(engine: Engine, vararg below: String): List<File> = engine.library.romsRoots.flatMap { root -> below.map { File(root, it) } }

    val all: List<SaveSource> = listOf(
        // PPSSPP: folders named after the game's nine-character code, in PSP/SAVEDATA.
        SaveSource(
            "ppsspp", setOf("org.ppsspp.ppsspp", "org.ppsspp.ppssppgold"), setOf("psp"), PspStaging.EXTENSION, PspStaging::keyOf,
            gameKey = { game -> file(game)?.let(PspDisc::idOf)?.uppercase() }, protected = false,
        ) { engine ->
            val retroArch = engine.store.savesFolder
            val found = (Storage.roots().flatMap { listOf(File(it, "PSP/SAVEDATA"), File(it, "PPSSPP/PSP/SAVEDATA")) } + beside(engine, "psp/PSP/SAVEDATA", "PSP/SAVEDATA"))
                .filter { retroArch == null || !it.path.startsWith(retroArch) }
            folder(engine, "ppsspp", found.sortedByDescending { it.listFiles().orEmpty().size })?.let(::FileTree)
        },
        // Azahar and Citra: below the folder the user gave the emulator, sdmc/Nintendo 3DS/.../title/00040000/<number>/data.
        SaveSource(
            "azahar", setOf("org.azahar_emu.azahar", "io.github.lime3ds.android", "org.citra.emu"), setOf("3ds"), SaveRules.EXTENSION, SaveRules::n3ds,
            gameKey = { game -> file(game)?.let(GameIds::n3ds) }, protected = false,
        ) { engine ->
            folder(engine, "azahar", beside(engine, "n3ds/sdmc", "3ds/sdmc", "sdmc") + Storage.roots().flatMap { listOf(File(it, "Azahar/sdmc"), File(it, "azahar-emu/sdmc"), File(it, "citra-emu/sdmc")) })
                ?.takeIf { File(it, "Nintendo 3DS").isDirectory }?.let(::FileTree)
        },
        // Dolphin: GameCube saves as files carrying the game's code, Wii saves as a folder per title, in its own protected folder.
        SaveSource(
            "dolphin", setOf("org.dolphinemu.dolphinemu"), setOf("ngc", "wii"), SaveRules.EXTENSION, SaveRules::dolphin,
            gameKey = { game -> file(game)?.let(GameIds::dolphin) }, protected = true,
        ) { engine -> engine.protectedTree("org.dolphinemu.dolphinemu", "files", listOf("GC", "Wii/title")) },
        // PokeDaisy: a front end for Pokémon games of any system. One save file per game, named after the game,
        // in its own protected folder; its games may be for any system, so its saves are matched by name alone.
        SaveSource(
            "pokedaisy", setOf("com.pokedaisy.app"), null, SaveRules.EXTENSION, SaveRules::namedForGame,
            gameKey = { null }, protected = true,
        ) { engine -> engine.protectedTree("com.pokedaisy.app", "files/saves", listOf(".")) },
    )

    fun of(id: String?): SaveSource? = all.firstOrNull { it.id == id }
}
