package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.FileTree
import io.github.anakin06labs.pixelrelay.core.GameIds
import io.github.anakin06labs.pixelrelay.core.LibraryGame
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
    /**
     * The name a file in the folder is kept under, given every file in the folder: the same on every device.
     * As it is for most; an emulator that files saves under something of this device's own says how here.
     */
    val named: (Collection<String>) -> (String) -> String? = { { it } },
    /**
     * The name its saves go by on the server. Its own id for most. A version of an emulator installed beside
     * another has an id of its own on this device, and the emulator's name on the server: they share its saves.
     */
    val line: String = id,
    /** Where the saves are: the folder the user pointed at for the emulator named. Null until they have. */
    private val place: (Engine, String) -> SaveTree?,
) {
    /** Where the saves are: the folder the user pointed at. Null until they have. */
    fun tree(engine: Engine): SaveTree? = place(engine, emulator)

    /** The same line of saves for a version of the emulator that has a row of its own. */
    fun beside(member: Emulators.Member): SaveSource =
        SaveSource(if (id == member.family) member.id else "$id~${member.packageName}", member.id, platforms, extension, keyOf, gameKey, protected, label, named, line, place)

    /** How many games have saves in a folder, by this emulator's layout, given every file below it. */
    fun count(paths: Collection<String>): Int = io.github.anakin06labs.pixelrelay.core.SavePlaces.count(paths.mapNotNull(named(paths)), keyOf)

    /** Every app this emulator may be installed as: itself and its forks, which keep saves the same way. */
    val packages: Set<String> get() = Emulators.known.firstOrNull { it.id == emulator }?.packages.orEmpty().toSet()
    val name: String get() = Emulators.nameOf(emulator)
}

object SaveSources {
    private fun file(game: LibraryGame): File? = game.local?.path?.let(::File)

    /**
     * An emulator's saves, in the folder the user pointed at for it. Every emulator is the same here: the
     * folder is given, never looked for, and taken exactly as it is. [within] only narrows which folders
     * inside it are read, for an emulator that keeps much else beside its saves.
     */
    private fun given(engine: Engine, id: String, within: List<String> = listOf(".")): SaveTree? = engine.given(id)?.let { engine.treeAt(it, within) }

    /**
     * A whole emulator's folder inside RetroArch's saves folder, for a core that is that emulator: the first
     * of [below] that is there. The core makes it the first time it runs a game; until then there is no
     * folder to look after, and none is made by guessing which one it would be. Wherever RetroArch's
     * saves folder is: inside app storage it is looked for when its files are asked for, never while a
     * screen is being drawn.
     */
    private fun inRetroArch(engine: Engine, vararg below: String): SaveTree? {
        val saves = engine.given(Engine.RETROARCH)?.takeIf { engine.chosen(Engine.RETROARCH) } ?: return null
        if (!engine.locked(saves)) return below.map { File(saves, it) }.firstOrNull { it.isDirectory }?.let(::FileTree)
        return DeferredTree({ "$saves/${below.first()}" }) {
            below.firstNotNullOfOrNull { part -> engine.treeAt("$saves/$part")?.takeIf { it.files().isNotEmpty() } } ?: throw NoFolderYet()
        }
    }

    private val described: List<SaveSource> = listOf(
        // PPSSPP: folders named after the game's nine-character code.
        SaveSource(
            "ppsspp", "ppsspp", setOf("psp"), PspStaging.EXTENSION, PspStaging::keyOf,
            gameKey = { game -> file(game)?.let(PspDisc::idOf)?.uppercase() }, protected = false,
        ) { engine, emulator -> given(engine, emulator) },
        // Azahar and Citra: on the emulator's memory card, Nintendo 3DS/.../title/00040000/<number>/data.
        SaveSource(
            "azahar", "azahar", setOf("3ds"), SaveRules.EXTENSION, SaveRules::n3ds,
            gameKey = { game -> file(game)?.let(GameIds::n3ds) }, protected = false,
        ) { engine, emulator -> given(engine, emulator) },
        // Dolphin: GameCube saves as files carrying the game's code, Wii saves as a folder per title.
        SaveSource(
            "dolphin", "dolphin", setOf("ngc", "wii"), SaveRules.EXTENSION, SaveRules::dolphin,
            gameKey = { game -> file(game)?.let(GameIds::dolphin) }, protected = true,
        ) { engine, emulator -> given(engine, emulator, listOf("GC", "Wii/title")) },
        // PokeDaisy: a front end for Pokémon games of any system. One save file per game, named after the game;
        // its games may be for any system, so its saves are matched by name alone.
        SaveSource(
            "pokedaisy", "pokedaisy", null, SaveRules.EXTENSION, SaveRules::namedForGame,
            gameKey = { null }, protected = true,
        ) { engine, emulator -> given(engine, emulator) },
        // Eden and the other Switch emulators of its family: a folder per game under its title's number, inside a
        // profile whose own number differs on every device. Saves are kept under names every device agrees on.
        SaveSource(
            "eden", "eden", setOf("switch"), SaveRules.EXTENSION, SwitchSaves::keyOf,
            gameKey = { game -> file(game)?.let(GameIds::switch) }, protected = true,
            named = { paths -> SwitchSaves.profileIn(paths).let { profile -> { path: String -> SwitchSaves.shared(path, profile) } } },
        ) { engine, emulator ->
            engine.given(emulator)?.let { folder ->
                // The profile is found when the saves are first asked for, never while a screen is being drawn:
                // from the emulator's own list beside its saves, else from where its saves already are.
                DeferredTree({ folder }) {
                    val inner = engine.treeAt(folder) ?: return@DeferredTree null
                    val profile by lazy {
                        folder.takeIf { it.endsWith("/" + SwitchSaves.ROOT) }?.removeSuffix("/" + SwitchSaves.ROOT)
                            ?.let { nand -> runCatching { SwitchSaves.profileOf(engine.treeAt(nand)!!.read(SwitchSaves.PROFILES)) }.getOrNull() }
                            ?: SwitchSaves.profileIn(inner.files().keys)
                    }
                    MappedTree(inner, { SwitchSaves.shared(it, profile) }, { SwitchSaves.local(it, profile) })
                }
            }
        },
        // melonDS: one `.sav` named after the game.
        SaveSource(
            "melonds", "melonds", setOf("nds"), SaveRules.EXTENSION, SaveRules::melonDs,
            gameKey = { game -> file(game)?.nameWithoutExtension }, protected = false,
            // Its saves are files at the top of the folder given. They keep the name they have always been sent under.
            named = { { path: String -> path.takeIf { '/' !in it }?.let { "roms/$it" } } },
        ) { engine, emulator ->
            given(engine, emulator)?.let { inner -> MappedTree(inner, { path -> path.takeIf { '/' !in it }?.let { "roms/$it" } }, { it.substringAfter('/') }) }
        },
        // Flycast: a memory card of its own for each game, named by the game's code.
        SaveSource(
            "flycast", "flycast", setOf("dc"), SaveRules.EXTENSION, SaveRules::flycast,
            gameKey = { game -> file(game)?.let(GameIds::dreamcast) }, protected = true,
        ) { engine, emulator -> given(engine, emulator) },
        // Gopher64: save files that end with the game's fingerprint.
        SaveSource(
            "gopher64", "gopher64", setOf("n64"), SaveRules.EXTENSION, SaveRules::gopher64,
            gameKey = { game -> file(game)?.let(GameIds::n64) }, protected = true,
        ) { engine, emulator -> given(engine, emulator) },
        // RetroArch's PPSSPP core is PPSSPP itself: it keeps PPSSPP's own folders, inside RetroArch's saves folder.
        SaveSource(
            "ppsspp-core", Engine.RETROARCH, setOf("psp"), PspStaging.EXTENSION, PspStaging::keyOf,
            gameKey = { game -> file(game)?.let(PspDisc::idOf)?.uppercase() }, protected = false, label = "PSP",
        ) { engine, _ -> inRetroArch(engine, "PPSSPP/PSP/SAVEDATA", "PSP/SAVEDATA") },
        // RetroArch's Dolphin core, likewise: Dolphin's own folders, inside RetroArch's saves folder.
        SaveSource(
            "dolphin-core", Engine.RETROARCH, setOf("ngc", "wii"), SaveRules.EXTENSION, SaveRules::dolphin,
            gameKey = { game -> file(game)?.let(GameIds::dolphin) }, protected = false, label = "GameCube",
        ) { engine, _ -> inRetroArch(engine, "dolphin-emu/User", "User") },
    )

    @Volatile private var made: Pair<List<Emulators.Member>, List<SaveSource>> = emptyList<Emulators.Member>() to described

    /** Every line of saves the app looks after: the ones described above, and each again for a version that has a row of its own. */
    val all: List<SaveSource>
        get() {
            val versions = Emulators.members
            val kept = made
            if (kept.first === versions) return kept.second
            return (described + versions.flatMap { member -> described.filter { it.emulator == member.family }.map { it.beside(member) } }).also { made = versions to it }
        }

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

/** The folder a line of saves is kept in has not been made by its emulator yet: there is nothing to look after, and nothing is wrong. */
class NoFolderYet : Exception("the emulator has not made this folder yet")
