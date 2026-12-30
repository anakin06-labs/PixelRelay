package io.github.anakin06labs.pixelrelay.core

/** A game file on this device, as a save is told to be its own. */
data class HereGame(
    val system: String,
    /** Its file, which every save it is asked about is shown under. */
    val path: String,
    /** The name an emulator that goes by names gives its saves. */
    val stem: String,
    /** What is in it, for the record of its save. Null when it could not be read. */
    val signature: String?,
)

/** Whose a save file is (PR-MATCH-2): the game file here that its emulator made it for, and what that is on the server. */
sealed interface Owner {
    /** A game here that the server has. */
    data class Of(val rom: RemoteRom, val game: HereGame) : Owner
    /** A game here that the server does not have. */
    data class Local(val game: HereGame) : Owner
    /** Several different games here that the emulator would open this one file for. */
    data class Several(val each: List<Owner>) : Owner
    /** Not known at this moment: the games or the server could not be read. */
    data class Unsure(
        val game: HereGame? = null, /** The game's file is still being copied in, as far as can be told. */ val arriving: Boolean = false,
        /** No game in the folders that can be read is played with this save, and one of the folders cannot be read now. */ val notSeen: Boolean = false,
    ) : Owner
    /** No game here is played with this save. */
    object Nobody : Owner

    /** No game that is seen here is played with this save, whether or not one could be in a folder that cannot be read (PR-MATCH-4.5). */
    val unseen: Boolean get() = this == Nobody || this is Unsure && notSeen
}

/** Where a game of the server's is on this device. */
sealed interface Where {
    data class Here(val game: HereGame) : Where
    object NotHere : Where
    /** Not known at this moment. Nothing is put in place, and nothing is taken for gone. */
    object Unknown : Where
}

/** The games on this device, as one emulator's saves are told to belong to them. */
interface GamesHere {
    fun owner(save: LocalSave): Owner
    fun here(rom: RemoteRom): Where
    /** Whether the emulator opens a save at this place for this game, and for no other. */
    fun opens(rom: RemoteRom, place: LocalSave): Boolean
    /** Whether a save has the name of what is inside an archive, and not of any game's file. */
    fun byInside(save: LocalSave): Boolean = false
    /** The game file here a save, or a save state, was made for: told on this device alone, with nothing compared. */
    fun fileOf(save: LocalSave): String? = null
    /** Whether a game file is still the one it was when it was compared, read again. Asked before anything of it is moved. */
    fun still(path: String): Boolean = true
    /** The signatures of the files here that carry one code between them: the save belongs to each of them (PR-MATCH-2.6). Empty for a save of one file. */
    fun sharing(save: LocalSave): Set<String> = emptySet()
}

/** What [Ties] answers, as the games here ask it. */
interface Tied {
    fun of(game: LocalGame): Tie
    fun here(rom: RemoteRom): Presence
    fun signatureOf(game: LocalGame): String?
    fun still(path: String): Boolean = true
    fun settled(game: LocalGame): Boolean = true
}

/** What both ways of telling a save's game have in common: the file here leads to the server's game by its contents. */
abstract class GamesOnDevice(private val ties: Tied) : GamesHere {
    protected fun told(game: LocalGame, stem: String = stemOf(game)) = HereGame(game.system, game.path, stem, ties.signatureOf(game))

    protected fun ownerBy(game: LocalGame): Owner = if (!ties.settled(game)) Owner.Unsure(HereGame(game.system, game.path, stemOf(game), null), arriving = true) else when (val tie = ties.of(game)) {
        is Tie.Same -> if (tie.sure) Owner.Of(tie.rom, told(game)) else Owner.Unsure(told(game))
        Tie.NotThere -> Owner.Local(told(game))
        Tie.Unknown -> Owner.Unsure(told(game))
    }

    override fun still(path: String) = ties.still(path)

    /** Whether this file is the one an emulator's save of it would be put in place for. */
    protected open fun serves(game: LocalGame): Boolean = true

    override fun here(rom: RemoteRom): Where = when (val found = ties.here(rom)) {
        is Presence.Here -> if (!serves(found.game)) Where.NotHere else if (found.sure) Where.Here(told(found.game)) else Where.Unknown
        Presence.NotHere -> Where.NotHere
        Presence.Unknown -> Where.Unknown
    }

    companion object {
        /** A game started from a playlist is saved under the playlist's name. Its first disc stands for it where the server has the discs one by one. */
        fun stemOf(game: LocalGame): String = game.playlist?.takeIf { game.firstOfPlaylist } ?: game.stem
    }
}

/**
 * For an emulator that names a save after the game's file: RetroArch, melonDS, PokeDaisy. The name leads to the file of that
 * name on this device, and never further: what the game is called on the server says nothing.
 */
class GamesByName(
    /** The games this emulator can play. Null while the games here cannot be read. */
    private val games: List<LocalGame>?,
    private val ties: Tied,
    private val corePlatforms: Map<String, Set<String>> = Matcher.DEFAULT_CORE_PLATFORMS,
    /** The names of the games inside an archive: opened from there, a save is named after what is in it. */
    private val inside: (LocalGame) -> List<String> = { emptyList() },
    /** Of several games of this name, the one the emulator last made this save for, when that is known. */
    private val choose: (List<LocalGame>, LocalSave) -> LocalGame? = { _, _ -> null },
) : GamesOnDevice(ties) {
    private fun named(name: String) = name.lowercase()

    private val byStem: Map<String, List<LocalGame>> by lazy {
        val all = mutableMapOf<String, MutableList<LocalGame>>()
        for (game in games.orEmpty()) for (name in (listOf(game.stem, stemOf(game)) + game.discs.map { it.stem }).map(::named).distinct()) all.getOrPut(name) { mutableListOf() } += game
        all
    }
    private val byInside: Map<String, List<LocalGame>> by lazy {
        games.orEmpty().flatMap { game -> inside(game).map { named(it) to game } }.groupBy({ it.first }, { it.second })
    }

    private fun candidates(save: LocalSave): List<LocalGame> {
        // The core is known when one of the save's folders is a core this app knows: a game of a system it cannot run is another.
        val able = save.folders.lastOrNull { Matcher.platformsOf(it, corePlatforms) != null }?.let { Matcher.platformsOf(it, corePlatforms) }?.map(Systems::canon)?.toSet()
        fun of(found: List<LocalGame>?) = found.orEmpty().filter { able == null || it.system in able }.distinctBy { it.path }
        return of(byStem[named(save.stem)]).ifEmpty { of(byInside[named(save.stem)]) }
    }

    override fun byInside(save: LocalSave): Boolean = named(save.stem).let { it !in byStem && it in byInside }

    override fun fileOf(save: LocalSave): String? = candidates(save).let { found -> (found.singleOrNull() ?: choose(found, save))?.path }

    override fun owner(save: LocalSave): Owner {
        if (games == null) return Owner.Unsure()
        val found = candidates(save)
        if (found.isEmpty()) return Owner.Nobody
        val one = found.singleOrNull() ?: choose(found, save)
        if (one != null) return whole(one, save)
        val each = found.map { whole(it, save) }.distinctBy { (it as? Owner.Of)?.rom?.id ?: it }
        return each.singleOrNull() ?: Owner.Several(each)
    }

    /** A game of several discs is one game on the server, or each disc is one there: then the save is of the disc it is named after. */
    private fun whole(game: LocalGame, save: LocalSave): Owner {
        val owner = ownerBy(game)
        if (owner !is Owner.Local || game.discs.isEmpty()) return owner
        val disc = game.discs.firstOrNull { named(it.stem) == named(save.stem) } ?: game.discs.first()
        return ownerBy(disc).takeIf { it !is Owner.Local } ?: owner
    }

    override fun opens(rom: RemoteRom, place: LocalSave): Boolean = (owner(place) as? Owner.Of)?.rom?.id == rom.id
}

/** For an emulator whose saves say their game by a code of it: PPSSPP, Dolphin, Azahar, Gopher64, Peanuts Native, and the PS2 cards. */
class GamesByCode(
    private val ties: Tied,
    /** The game file here a save is of, by the code it carries. Null when no game here has that code. */
    private val gameOf: (LocalSave) -> LocalGame?,
    /** False while the games here cannot be read. */
    private val readable: Boolean = true,
    /** Whether this file is the one its code stands for: of two files with one code, one is (PR-MATCH-2). */
    private val stands: (LocalGame) -> Boolean = { true },
    /** Every file here with the code a save carries. */
    private val allOf: (LocalSave) -> List<LocalGame> = { emptyList() },
) : GamesOnDevice(ties) {
    override fun sharing(save: LocalSave): Set<String> = allOf(save).takeIf { it.size > 1 }.orEmpty().mapNotNull(ties::signatureOf).toSet()
    override fun serves(game: LocalGame) = stands(game)
    override fun fileOf(save: LocalSave): String? = gameOf(save)?.path
    override fun owner(save: LocalSave): Owner = if (!readable) Owner.Unsure() else gameOf(save)?.let(::ownerBy) ?: Owner.Nobody
    // Its name says nothing. What is in it does, and that is looked at as it is put in place.
    override fun opens(rom: RemoteRom, place: LocalSave): Boolean = true

    companion object {
        /**
         * Of several files with one code, the one their save is filed under on the server (PR-MATCH-2.6). The one it was last
         * recorded for ([recorded], the newest first) stays, so that it never goes up a second time. Else one the server has comes
         * before one it lacks: a patched copy beside its game does not keep the game's save from the server.
         */
        fun standing(files: List<LocalGame>, recorded: List<String>, ties: Tied): LocalGame {
            files.singleOrNull()?.let { return it }
            val was = recorded.firstNotNullOfOrNull { signature -> files.firstOrNull { ties.signatureOf(it) == signature } }
            val each = files.sortedBy { it.path }.associateWith(ties::of)
            if (was != null && each[was] != Tie.NotThere) return was
            return each.entries.firstOrNull { it.value is Tie.Same }?.key ?: was ?: each.entries.firstOrNull { it.value == Tie.Unknown }?.key ?: each.keys.first()
        }
    }
}

/**
 * The same, while one of the games folders cannot be read, such as one on a card that is out. What is seen is known. That a
 * game is not seen says nothing then: its save is neither nobody's nor gone.
 */
class GamesInPart(private val seen: GamesHere) : GamesHere {
    override fun owner(save: LocalSave): Owner = seen.owner(save).let { if (it == Owner.Nobody) Owner.Unsure(notSeen = true) else it }
    override fun fileOf(save: LocalSave): String? = seen.fileOf(save)
    override fun byInside(save: LocalSave) = seen.byInside(save)
    override fun still(path: String) = seen.still(path)
    override fun sharing(save: LocalSave) = seen.sharing(save)
    override fun here(rom: RemoteRom): Where = seen.here(rom).let { if (it == Where.NotHere) Where.Unknown else it }
    override fun opens(rom: RemoteRom, place: LocalSave): Boolean = seen.opens(rom, place)
}
