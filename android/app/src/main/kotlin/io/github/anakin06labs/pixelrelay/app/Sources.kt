package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.FileTree
import io.github.anakin06labs.pixelrelay.core.GameIds
import io.github.anakin06labs.pixelrelay.core.MappedTree
import io.github.anakin06labs.pixelrelay.core.NamedSaves
import io.github.anakin06labs.pixelrelay.core.PspDisc
import io.github.anakin06labs.pixelrelay.core.PspStaging
import io.github.anakin06labs.pixelrelay.core.SaveRules
import io.github.anakin06labs.pixelrelay.core.SaveTree
import io.github.anakin06labs.pixelrelay.core.StateRules
import io.github.anakin06labs.pixelrelay.core.StateScanner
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
    /** Every key a game's saves may go by, read from its file: from the disc itself, where that is a playlist or a disc sheet. */
    val gameKeys: (File) -> List<String>,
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
    /**
     * The game files it is checked with (PR-FIND-4): the kinds a save can be tied to its game from. "Any" where a save is
     * named after its game and the game file is never opened; else the kinds the game's code can be read out of.
     */
    val gameFiles: String = ANY_FILE,
    /** How it keeps its save states (PR-STATE-2). Null for one whose states are not synced. */
    val states: StateKind? = null,
    /** How its saves are told from other files when a folder is looked for. As they are synced by, for most. */
    val finder: (String) -> String? = keyOf,
    /**
     * A file the emulator keeps beside a save and beside nothing else, from the save's path: how a folder of saves is told
     * from others it names the same way (PR-FIND-1). Null for one that names nothing else so.
     */
    val marker: ((String) -> String?)? = null,
    /**
     * What the emulator keeps beside the folder of a game's save, whatever that folder is called: the ending of that file's
     * name after the folder's own. For one that lets a folder be picked for each game (PR-FIND-2). Null for one that does not.
     */
    val beside: String? = null,
    /** The saves in one folder of the emulator's. */
    private val place: (Engine, String) -> SaveTree?,
) {
    /**
     * Where the saves are: every folder the emulator was seen to save in, as one (PR-FIND-2). Null when one of them cannot be
     * reached: what is in it is then not known, and must not be taken for gone. RetroArch's is the one it names itself (PR-FIND-2).
     */
    fun tree(engine: Engine): SaveTree? {
        if (emulator == Engine.RETROARCH) return place(engine, "")
        val folders = engine.homesOf(emulator).ifEmpty { return null }
        val games by lazy { engine.keysOf(this).keys }
        // A folder picked for one game holds that game's save under no name of its own: it is shown under the game's (PR-FIND-2).
        val picked = engine.gameHomes(emulator).map { (key, folder) -> folder to io.github.anakin06labs.pixelrelay.core.OneGameTree(key, place(engine, folder) ?: return null) }
        val followed = engine.followedByAnother(emulator)
        // Where its files go by names of the app's own, the one a name stands for is looked up in the folder.
        val real = java.util.concurrent.ConcurrentHashMap<String, Map<String, String>>()
        fun inFolder(home: String) = real.getOrPut(home) { runCatching { engine.treeAt(home)?.files()?.keys }.getOrNull().orEmpty().let { all -> val name = named(all); all.mapNotNull { file -> name(file)?.let { it to file } }.toMap() } }
        val anothers = { home: String, path: String -> followed("$home/${inFolder(home)[path] ?: path}") }
        return io.github.anakin06labs.pixelrelay.core.HomesTree(folders.map { it to (place(engine, it) ?: return null) } + picked, wholeKeyOf(engine), engine.homeBook(id), anothers) { it in games }
    }

    /**
     * The game a file is a save of, by its path. One game file can hold several titles, each with saves under its own number:
     * they are one game's, and go by the first of them (PR-GAME-1).
     */
    fun wholeKeyOf(engine: Engine): (String) -> String? {
        val first by lazy { engine.firstTitles(this) }
        return { path -> keyOf(path)?.let { first[it] ?: it } }
    }

    /** The saves in one folder, whether or not it is one of the emulator's. */
    fun treeIn(engine: Engine, folder: String): SaveTree? = place(engine, folder)

    /** The same line of saves for a version of the emulator that has a row of its own. */
    fun beside(member: Emulators.Member): SaveSource =
        SaveSource(if (id == member.family) member.id else "$id~${member.packageName}", member.id, platforms, extension, keyOf, gameKeys, protected, label, named, line, gameFiles, states, finder, marker, beside, place)

    /** How many games have saves in a folder, by this emulator's layout, given every file below it. */
    fun count(paths: Collection<String>): Int = io.github.anakin06labs.pixelrelay.core.SavePlaces.count(paths.mapNotNull(named(paths)), finder)

    /** Every app this emulator may be installed as: itself and its forks, which keep saves the same way. */
    val packages: Set<String> get() = Emulators.known.firstOrNull { it.id == emulator }?.packages.orEmpty().toSet()
    val name: String get() = Emulators.nameOf(emulator)
}

/** How one emulator keeps its save states (PR-STATE-2). */
class StateKind(
    /** The game's code and the slot a state stands for, from the name it goes by on the server. */
    val parse: (String) -> Pair<String, String>?,
    /**
     * Where its states are, from where its saves are: the two folders stand side by side in the emulator's own
     * layout, so the second is never asked for. Null when the saves are somewhere that says nothing about it.
     */
    val beside: (String) -> String?,
    /** The file name a slot has on this device: from the name of the game's file here (null when it is not here), the slot, and the name it was sent under. */
    val named: (String?, String, String) -> String? = { _, _, sent -> sent },
    /** The name a state goes by on the server, from its path in the folder. */
    val sentAs: (String) -> String = StateScanner::lastPart,
    /** True when its states are named after the game's file, whatever its saves go by. */
    val byFileName: Boolean = false,
    /** The code its states carry, read from a game file, where that is not the one its saves go by. Null where it is. */
    val gameKey: ((File) -> String?)? = null,
    /** The systems it makes states of, where its saves are not tied to any. */
    val systems: Set<String>? = null,
)

/** One emulator's save states, as they are looked after: the same for every emulator but RetroArch, whose states are named after their games. */
class StateLine(
    /** Its own id: its records and its place on the server go by it. */
    val id: String,
    /** The emulator it belongs to, which is where the user sees it. */
    val emulator: String,
    val platforms: Set<String>?,
    val kind: StateKind,
    /** The name its states are filed under on the server: one for every version of an emulator. */
    val filedAs: String,
) {
    val packages: Set<String> get() = Emulators.known.firstOrNull { it.id == emulator }?.packages.orEmpty().toSet()
    val name: String get() = Emulators.nameOf(emulator)
}

object StateLines {
    /** A folder beside the one the saves are in: `…/PSP/SAVEDATA` to `…/PSP/PPSSPP_STATE`. Null when the saves folder is not called [saves]. */
    fun sibling(saves: String, states: String): (String) -> String? = { folder ->
        folder.trimEnd('/').takeIf { it.substringAfterLast('/').equals(saves, ignoreCase = true) }?.let { it.substringBeforeLast('/') + "/" + states }
    }

    /** A folder inside the one the saves are in. */
    fun inside(states: String): (String) -> String? = { it.trimEnd('/') + "/" + states }

    /** Where an emulator names its states as another does: on the server they carry its own name. */
    fun marked(id: String): (String) -> String = { path -> StateRules.marked(StateScanner.lastPart(path), id) }

    // ARMSX2, NetherSX2 and AetherSX2 keep games on a shared memory card, and their states in a folder beside the cards.
    private fun cards(id: String) = StateKind(
        parse = StateRules::pcsx2, beside = sibling("memcards", "sstates"),
        named = { _, _, sent -> StateRules.plain(sent, id) },
        sentAs = marked(id),
    )

    val all: List<StateLine>
        get() = SaveSources.all.mapNotNull { source -> source.states?.let { StateLine(source.id, source.emulator, it.systems ?: source.platforms, it, source.line) } } +
            Emulators.known.map { it.id }.filter { Emulators.familyOf(it) in Engine.CARD_EMULATORS }.map { StateLine(it, it, Engine.CARD_PLATFORMS, cards(it), it) }

    /** An emulator's line of states, or null when its states are not synced. RetroArch's are its own (PR-STATE-1). */
    fun of(emulator: String): StateLine? = all.firstOrNull { it.emulator == emulator }
}

/** What is said of an emulator whose saves are named after their games: any game file will do. */
const val ANY_FILE = "Any"

/** The kinds of disc image a PSP or PS2 game's own code is read from. */
const val DISC_FILES = ".iso, .chd, .cso"

object SaveSources {
    /**
     * What the app knows it cannot sync (PR-FIND-8): a line for each emulator, with the console, and where it depends on them the
     * cores the game was played with or the kinds of its file. No other place names one of these, and nothing about them is kept. To
     * support one, its line goes and what reads its saves comes: its games then go through the same first look as any other's.
     */
    class Limit(val emulator: String, val systems: Set<String>, val cores: Set<String> = emptySet(), val kinds: Set<String> = emptySet())

    private val LIMITS = listOf(
        // One memory card for all games, whose entries carry no game's number.
        Limit(Engine.RETROARCH, setOf("dc")),
        // This core keeps one memory for all games; the others keep one for each.
        Limit(Engine.RETROARCH, setOf("segacd"), cores = setOf("Genesis Plus GX", "Genesis Plus GX Wide")),
        // Settings, scores and progress in kinds of file that are not read.
        Limit(Engine.RETROARCH, setOf("arcade")),
        // A folder in the console's own storage, which is not read.
        Limit(Engine.RETROARCH, setOf("wii")),
        Limit("dolphin", setOf("wii")),
        // How it keeps them is not established.
        Limit("pokedaisy", setOf("3ds")),
        // Kinds of file the game's code cannot be read out of.
        Limit(Engine.RETROARCH, setOf("ngc"), kinds = setOf("gcz", "ciso")),
        Limit("dolphin", setOf("ngc"), kinds = setOf("gcz", "ciso")),
        Limit("azahar", setOf("3ds"), kinds = setOf("cia", "cxi", "zcci", "zcxi", "zcia")),
    )
    /** For tests: the table without one of its lines, as it is once that console is supported. */
    @Volatile internal var limitsForTest: List<Limit>? = null
    val limits: List<Limit> get() = limitsForTest ?: LIMITS

    /** Systems whose saves a RetroArch core that is a whole emulator keeps its own way: none of them is a file of RetroArch's usual kind. */
    val keptByTheirCore: Set<String> get() = under(Engine.RETROARCH).flatMap { it.platforms.orEmpty() }.toSet() + "wii"

    /** Whether a line of that table is about this game: its emulator, its console, the ending of its file, and the [core] it was played with last, null where that is not known. */
    fun limited(emulator: String, system: String, kind: String, core: () -> String?): Boolean = limits.any { line ->
        line.emulator == Emulators.familyOf(emulator) && system in line.systems && (line.kinds.isEmpty() || kind.lowercase() in line.kinds) &&
            (line.cores.isEmpty() || core().let { played -> line.cores.any { it.equals(played, ignoreCase = true) } })
    }

    /**
     * The game files an emulator is checked with, as the README says them (PR-FIND-4). RetroArch names
     * a save after its game, so any file will do; a PS2 game's code is read by the app, from the kinds of disc image
     * that have been through it.
     */
    fun gameFiles(emulator: String): String = when {
        emulator == Engine.RETROARCH -> ANY_FILE
        // What it opens itself is less: NetherSX2 v2.1-4248 closed on a .cso that ARMSX2 plays.
        Emulators.familyOf(emulator) == "nethersx2" -> ".iso, .chd"
        Emulators.familyOf(emulator) in Engine.CARD_EMULATORS -> DISC_FILES
        else -> under(emulator).firstOrNull()?.gameFiles ?: ANY_FILE
    }

    /**
     * A whole emulator's folder inside RetroArch's saves folder, for a core that is that emulator: the first
     * of [below] that is there. The core makes it the first time it runs a game; until then there is no
     * folder to look after, and none is made by guessing which one it would be. Wherever RetroArch's
     * saves folder is: inside app storage it is looked for when its files are asked for, never while a
     * screen is being drawn.
     */
    private fun inRetroArch(engine: Engine, systems: Set<String>, core: String, vararg places: String): SaveTree? {
        val saves = engine.given(Engine.RETROARCH)?.takeIf { engine.chosen(Engine.RETROARCH) } ?: return null
        // Under the core's own name the folder is the core's. The older place has no such name: it is the core's only when RetroArch's own
        // record shows that the core was played, for another emulator's folder may sit there just as well (PR-FIND-1).
        val below = if (engine.besideGames || engine.retroArchRan(core)) places.toList() else places.take(1)
        // With the games, the core is given the folder its game is in, sorted further as any save is. An emulator of its own may keep
        // its saves right there too: that folder is not the core's.
        if (engine.besideGames) {
            val sorting = engine.retroArchSorting()
            val core = below.first().substringBefore('/')
            val ways = below.filter { (it.substringBefore('/') == core) == (sorting?.byCore ?: return@filter true) }
            return engine.library.flow.value.games.filter { it.here && it.system in systems }.mapNotNull { File(it.local!!.path).parentFile }.distinct()
                .map { if (sorting?.byGamesFolder == true) File(it, it.name) else it }
                .flatMap { folder -> ways.map { File(folder, it) } }.firstOrNull { it.isDirectory && !engine.anothers(it) }?.let(::FileTree)
        }
        if (!engine.locked(saves)) return below.map { File(saves, it) }.firstOrNull { it.isDirectory }?.let(::FileTree)
        return DeferredTree({ "$saves/${below.first()}" }) {
            below.firstNotNullOfOrNull { part -> engine.treeAt("$saves/$part")?.takeIf { it.files().isNotEmpty() } } ?: throw NoFolderYet()
        }
    }

    private val described: List<SaveSource> = listOf(
        // PPSSPP: folders named after the game's nine-character code.
        SaveSource(
            "ppsspp", "ppsspp", setOf("psp"), PspStaging.EXTENSION, PspStaging::keyOf,
            gameKeys = { file -> listOfNotNull(PspDisc.idOf(file)?.uppercase()) }, protected = false, gameFiles = DISC_FILES,
            states = StateKind(StateRules::ppsspp, beside = StateLines.sibling("SAVEDATA", "PPSSPP_STATE")),
        ) { engine, folder -> engine.treeAt(folder) },
        // Azahar and Citra: on the emulator's memory card, Nintendo 3DS/.../title/00040000/<number>/data.
        SaveSource(
            "azahar", "azahar", setOf("3ds"), SaveRules.EXTENSION, SaveRules::n3ds,
            gameKeys = { file -> listOfNotNull(GameIds.n3ds(file)) }, protected = false, gameFiles = ".3ds, .cci",
            states = StateKind(StateRules::azahar, beside = StateLines.sibling("sdmc", "states")),
        ) { engine, folder -> engine.treeAt(folder) },
        // Dolphin: GameCube saves as files carrying the game's code. What it keeps besides is in [LIMITS].
        SaveSource(
            "dolphin", "dolphin", setOf("ngc"), SaveRules.EXTENSION, SaveRules::dolphin,
            gameKeys = { file -> listOfNotNull(GameIds.dolphin(file)) }, protected = true, gameFiles = ".iso, .gcm, .rvz, .wia",
            states = StateKind(StateRules::dolphin, beside = StateLines.inside("StateSaves")),
        ) { engine, folder -> engine.treeAt(folder, listOf("GC")) },
        // PokeDaisy: a front end for Pokémon games of any system. One save file per game, named after the game;
        // its games may be for any system, so its saves are matched by name alone.
        SaveSource(
            "pokedaisy", "pokedaisy", null, SaveRules.EXTENSION, SaveRules::namedForGame,
            gameKeys = { emptyList() }, protected = true, finder = NamedSaves::keyOf,
            states = StateKind(
                StateRules::pokeDaisy, beside = StateLines.sibling("saves", "states"), gameKey = GameIds::checksum, systems = setOf("gb", "gbc", "gba", "nds"),
                // Its folder says which game: sent as one name, and put back in the folder it came from.
                sentAs = { path -> path.split('/').takeLast(2).joinToString(".") }, named = { _, slot, _ -> "ss$slot" },
            ),
        ) { engine, folder -> engine.treeAt(folder)?.let(::NamedSaves) },
        // Switch emulators (Eden and its family) are not here: PR-FIND-4. Peanuts Native is, below. How their saves are laid out is in SwitchSaves.
        // melonDS: one `.sav` named after the game.
        SaveSource(
            "melonds", "melonds", setOf("nds"), SaveRules.EXTENSION, SaveRules::melonDs,
            gameKeys = { file -> listOf(file.nameWithoutExtension) }, protected = false,
            // Its states are beside its saves, in the same folder.
            states = StateKind(StateRules::melonDs, beside = { it }, named = { file, slot, _ -> file?.let { "$it.ml$slot" } }, byFileName = true),
            // Its saves are files at the top of the folder given. They keep the name they have always been sent under.
            named = { { path: String -> path.takeIf { '/' !in it }?.let { "roms/$it" } } },
        ) { engine, folder ->
            engine.treeAt(folder)?.let { inner -> MappedTree(inner, { path -> path.takeIf { '/' !in it }?.let { "roms/$it" } }, { it.substringAfter('/') }) }
        },
        // Gopher64: save files that end with the game's fingerprint.
        SaveSource(
            "gopher64", "gopher64", setOf("n64"), SaveRules.EXTENSION, SaveRules::gopher64,
            gameKeys = { file -> listOfNotNull(GameIds.n64(file)) }, protected = true, gameFiles = ".z64, .n64, .v64",
            states = StateKind(StateRules::gopher64, beside = StateLines.sibling("saves", "states")),
        ) { engine, folder -> engine.treeAt(folder) },
        // Peanuts Native: a folder for each game, named by its number. It has no save states.
        SaveSource(
            "peanuts", "peanuts", setOf("switch"), SaveRules.EXTENSION, SaveRules::peanuts,
            gameKeys = GameIds::nup, protected = true, gameFiles = ".nup", marker = SaveRules::peanutsLock, beside = ".lock",
        ) { engine, folder -> engine.treeAt(folder) },
        // RetroArch's PPSSPP core is PPSSPP itself: it keeps PPSSPP's own folders, inside RetroArch's saves folder.
        SaveSource(
            "ppsspp-core", Engine.RETROARCH, setOf("psp"), PspStaging.EXTENSION, PspStaging::keyOf,
            gameKeys = { file -> listOfNotNull(PspDisc.idOf(file)?.uppercase()) }, protected = false, gameFiles = DISC_FILES, label = "PSP",
        ) { engine, _ -> inRetroArch(engine, setOf("psp"), "PPSSPP", "PPSSPP/PSP/SAVEDATA", "PSP/SAVEDATA") },
        // RetroArch's Dolphin core, likewise: Dolphin's own folders, inside RetroArch's saves folder.
        SaveSource(
            "dolphin-core", Engine.RETROARCH, setOf("ngc"), SaveRules.EXTENSION, SaveRules::dolphin,
            gameKeys = { file -> listOfNotNull(GameIds.dolphin(file)) }, protected = false, gameFiles = ".iso, .gcm, .rvz, .wia", label = "GameCube",
        ) { engine, _ -> inRetroArch(engine, setOf("ngc"), "dolphin-emu", "dolphin-emu/User", "User") },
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

/**
 * What an emulator makes the first time it is opened, before there is any save (PR-FIND-1): that says where it will save, so a
 * new device can be given its saves before the first game is played.
 */
class FirstRun(
    /** The folder it makes, below its own app storage. */
    val own: String,
    /** Where its saves go, below that folder. Empty for the folder itself. */
    val saves: String,
    /** What is in that folder once the emulator has made it. */
    val signs: List<String>,
    /** True for one whose folder the user picks: it may be anywhere, and is known by [signs]. */
    val anywhere: Boolean = false,
    /** The folder it makes in the one that is picked, and makes its folders in; empty for one that makes them right there. */
    val inside: String = "",
    /** The memory card it makes as its first game starts, for one that keeps its saves on cards. */
    val card: String? = null,
    /**
     * The file it writes in the folder it uses and in no other, for one whose folder the user picks: of several that were picked, the one
     * where this is the newest is in use (PR-FIND-2.2). Read in each emulator's source, and seen on a handheld.
     */
    val tells: String? = null,
) {
    fun savesIn(base: String) = if (saves.isEmpty()) base else "$base/$saves"
    /** Where it makes its folders when the user picks this one: right in it, or in one of its own called [inside], unless the picked one is called so. */
    fun homeIn(picked: String): String = picked.trimEnd('/').let { if (inside.isEmpty() || java.io.File(it).name.equals(inside, ignoreCase = true)) it else "$it/$inside" }

    /**
     * Where the emulator lives when it saves in [folder]: the folder that has its own folders in it, around the saves (PR-FIND-2.2). Null where
     * they are not there, and for one that makes nothing but its saves folder: that alone may be one game's own (PR-FIND-2.6).
     */
    fun around(folder: String): String? {
        if (signs.none { it != saves }) return null
        val base = if (saves.isEmpty()) folder.trimEnd('/') else java.io.File(folder).takeIf { it.name.equals(saves, ignoreCase = true) }?.parent ?: return null
        return base.takeIf { signs.all { java.io.File(base, it).isDirectory } }
    }

    /** The one place where a folder that was picked is judged: where its own folders are, once the emulator has made them. Null before. */
    fun madeIn(picked: String): String? = homeIn(picked).takeIf { base -> signs.all { java.io.File(base, it).isDirectory } }


    companion object {
        private val byFamily = mapOf(
            "dolphin" to FirstRun("files", "", listOf("GC")),
            "armsx2" to FirstRun("files", "memcards", listOf("memcards"), card = "mcd001.ps2"),
            "nethersx2" to FirstRun("files", "memcards", listOf("memcards"), card = "Mcd001.ps2"),
            "gopher64" to FirstRun("files/data", "saves", emptyList()),
            "pokedaisy" to FirstRun("files", "saves", listOf("saves")),
            "peanuts" to FirstRun("files", "saves", listOf("saves")),
            "ppsspp" to FirstRun("files/PSP", "SAVEDATA", listOf("SAVEDATA", "SYSTEM"), anywhere = true, inside = "PSP",
                // Its settings: written as the folder is changed, a game is ended, its settings are left. Not as it is opened.
                tells = "SYSTEM/ppsspp.ini"),
            "azahar" to FirstRun("files", "sdmc", listOf("sdmc", "nand", "config"), anywhere = true,
                // Its log: made anew at every start in the folder it uses then. Its settings are not written before one is changed.
                tells = "log/azahar_log.txt"),
        )

        /** Null for RetroArch, whose own settings say where it saves (PR-FIND-2), and for one that saves beside its games. */
        fun of(emulatorId: String): FirstRun? = byFamily[Emulators.familyOf(emulatorId)]

        /** Emulators that save beside the game: the folder their games are in is where their saves go. */
        val BESIDE_GAMES = setOf("melonds")
    }
}

/** The folder a line of saves is kept in has not been made by its emulator yet: there is nothing to look after, and nothing is wrong. */
class NoFolderYet : Exception("the emulator has not created this folder")
