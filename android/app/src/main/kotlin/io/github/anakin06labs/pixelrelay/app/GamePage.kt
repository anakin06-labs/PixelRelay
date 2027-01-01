package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.Systems

/*
 * A game's page (PR-SCREEN-5, PR-SAFE-5): one game in one emulator, top down. On top the game: its cover, its name, its mark
 * with the time of its last save, its console, "Game", "Saves" and "States", and "Delete". Under it one list of its saves and save
 * states in this emulator, the newest first. The same stands on the right side of an emulator's list view. What it
 * says, and what a press does, is worked out here in plain Kotlin; the Composables in Games.kt only draw it.
 */
object GamePage {
    /** The one line in the place of the saves for a game with no save and no save state yet. */
    const val NO_SAVES = "No saves yet"
    /** The same for a game whose saves cannot be synced (PR-FIND-8.4). */
    const val STAY = "Saves stay on this device"

    /** The line where no save is listed: none before they are [known], and never "none" while the server could not be asked. */
    fun none(known: Boolean, standing: LookEnd, /** The server took this device again, and is being asked. */ checking: Boolean = false): String? = if (!known) null else if (checking) Engine.CHECKING else standing.words.ifEmpty { NO_SAVES }

    /** Where something of a game lies (PR-SCREEN-3): what it is, the storage it is on, and every folder on the way to it. No storage for what is on the server. */
    data class Way(val label: String, val storage: PxIcon?, val steps: List<String>) {
        /** The same as it is read out: what it is, the storage in words, and the folders. */
        fun spoken(): String = label + ": " + (listOfNotNull(storage?.let { if (it == PxIcon.InCard) "SD card" else "This device" }) + steps).joinToString("/")
    }

    private val appStorage = Regex("^(?:/storage/[^/]+(?:/0)?/Android/data|/data/data|/data/user/[0-9]+)/([^/]+)(?:/files)?(?=/|$)")

    /**
     * A folder in full, step by step, each folder as it is named on the disk. A folder in an emulator's own storage begins with the
     * emulator's name, in place of the way Android has to it, which no player ever walks.
     */
    fun steps(path: String): List<String> {
        val own = appStorage.find(path)
        val inside = when {
            own != null -> path.substring(own.range.last + 1)
            path.startsWith("/storage/emulated/0") -> path.removePrefix("/storage/emulated/0")
            path.startsWith("/storage/") -> path.removePrefix("/storage/").substringAfter('/', "")
            else -> path
        }
        return listOfNotNull(own?.groupValues?.get(1)?.let { app -> Emulators.known.firstOrNull { app in it.packages }?.let { Emulators.nameOf(it.id) } ?: app }) + inside.split('/').filter { it.isNotEmpty() }
    }

    /**
     * The same where there is little room for it, [room] letters: the first folder and the last ones stay, and "…" stands for those
     * between. A chevron takes the place of two letters and a half.
     */
    fun short(steps: List<String>, room: Int): List<String> {
        fun long(of: List<String>) = of.sumOf { it.length } + 2.5 * (of.size - 1)
        if (long(steps) <= room || steps.size < 3) return steps
        val last = (steps.size - 2 downTo 1).map { steps.takeLast(it) }.firstOrNull { long(listOf(steps[0], "…") + it) <= room } ?: steps.takeLast(1)
        return listOf(steps[0], "…") + last
    }

    /** One line of it. */
    fun way(label: String, folder: String): Way = Way(label, if (TilePlace.icon(folder) == PxIcon.Card) PxIcon.InCard else PxIcon.InDevice, steps(folder))

    /** The console and the size of the game, and for one in several discs how many of them are on this device. */
    fun about(system: String, bytes: Long, discsHere: Int, discs: Int): String =
        listOfNotNull(if (system == Library.OTHER_SAVES) "Other" else Systems.fullName(system), size(bytes).ifEmpty { null }, if (discs > 1) "$discsHere of $discs discs" else null).joinToString(" · ")

    /** Where the game's file is, where its saves in this emulator go, and where its save states are, for a game that has some. */
    fun ways(gameFolder: String?, savesFolder: String?, statesFolder: String? = null): List<Way> =
        listOfNotNull(gameFolder?.let { way("Game", it) }, savesFolder?.let { way("Saves", it) }, statesFolder?.let { way("States", it) })

    /**
     * The other emulators that have saved the game, the next one after [emulator] first. The one line "Also in" leads there, so
     * that with several of them each is come to by pressing on.
     */
    fun others(emulator: String, also: List<String>): List<String> = also.sorted().let { all -> all.filter { it > emulator } + all.filter { it < emulator } }

    /** What that line says: the other emulator's name, or how many there are. */
    fun alsoIn(also: List<String>): String = if (also.size == 1) Emulators.nameOf(also[0]) else "${also.size} emulators"

    /**
     * The game's one mark, under its name (PR-SCREEN-3): the arrow down while a disc of it downloads, else how its
     * saves stand; gray for a game with no save yet. None while the
     * emulator's sync is switched off (PR-FIND-6), and none for a game not played here of which the server has saves, or may
     * have: [unsaid] is true then, and its saves are listed or being read (PR-SCREEN-2.10).
     */
    fun sign(off: Boolean, played: Boolean, mark: Sign?, downloading: Boolean, /** Its emulator's saves cannot be got at now. */ unread: Boolean = false, unsaid: Boolean = false): Sign? = when {
        off -> null
        downloading -> Sign.DOWN
        !played -> if (unsaid) null else Sign.WAITING
        // How it stood at the last look says nothing any more (PR-SYNC-5.2).
        unread && mark != null -> Sign.NEEDS
        else -> mark
    }

    /** "Delete" stands for a game that has a file on this device, and keeps its place at all times. */
    fun delete(discsHere: Int): Boolean = discsHere > 0

    /** "Download" stands beside "Delete" only for a game in several discs, while discs are missing and none is downloading (PR-GAME-4). */
    fun download(discs: Int, missing: Int, downloading: Boolean): Boolean = discs > 1 && missing > 0 && !downloading

    /** The time beside the game's mark: that of the save in use, as its row says it. Without one, when the game last saved. */
    fun timeOf(rows: List<HistoryRow>, used: Long?, last: Long): Long = rows.firstOrNull { !it.state && it.current && it.at > 0 }?.at ?: used ?: last

    /** A row's first line: what it is, and when, such as "Save · 25 Dec, 10:40 PM". */
    fun rowTime(row: HistoryRow, time: (Long) -> String): String = SaveWords.first(row.state, time(row.at)).let { it.bold + it.text }

    /** Its second line: the device it came from, and its size. Where no device is known none is said, and nothing else in its place (PR-SCREEN-3.8). */
    fun rowFrom(row: HistoryRow): String = SaveWords.second(row.device, size(row.sizeBytes))

    /** Its third line, on the game's page alone: the file's real name, and what made it, such as "Mcd001.ps2 · ARMSX2". */
    fun rowFile(row: HistoryRow): String = listOf(row.name, row.by).filter { it.isNotEmpty() }.joinToString(" · ")

    /** What a row is known by on the page while its game's history is read again: the copy kept here, else the server's. */
    fun rowId(row: HistoryRow): String = "save:" + (row.localHash?.let { it + ":" + row.status?.source.orEmpty() + ":" + row.status?.key.orEmpty() } ?: row.id)

    /** The right side of a save's row holds one of four things and nothing else. A save state's row holds nothing. */
    enum class Right(val word: String) { NOTHING(""), IN_USE("In use"), RESTORE("Restore"), BAR(""), RESTORED("Restored") }

    /**
     * What the right side of a row holds (PR-SAFE-5). [restoring] is the row being restored, [restored] the one that was
     * restored since the page was opened: it says "Restored" until the page is left, and "In use" when the page is opened
     * again. The two saves of a choice hold nothing: the choice is made on the bottom card. [listed] are the rows on the page.
     */
    fun right(row: HistoryRow, restoring: String?, restored: String?, listed: Set<String>, reached: Boolean): Right {
        val id = rowId(row)
        return when {
            row.state -> Right.NOTHING
            row.status?.needsUser == true -> Right.NOTHING
            restoring == id -> Right.BAR
            restored == id -> Right.RESTORED
            // The restored save is known by another name once it is in use: it is the one in use.
            row.current -> if (restored == null) Right.IN_USE else if (restored !in listed) Right.RESTORED else Right.NOTHING
            restoring == null && restorable(row, reached) -> Right.RESTORE
            else -> Right.NOTHING
        }
    }

    /** What the highlight goes to first in a game's details: "Delete", else "Download", else the first save, else "Also in". */
    fun entry(delete: Boolean, download: Boolean, rows: List<HistoryRow>, also: List<String>): String? = when {
        delete -> DELETE
        download -> DOWNLOAD
        rows.isNotEmpty() -> rowId(rows.first())
        else -> also.firstOrNull()?.let(::alsoId)
    }

    /** What the highlight stands on as the page opens: the save in use, else the first row, else the first thing of the top part. */
    fun main(delete: Boolean, download: Boolean, rows: List<HistoryRow>, also: List<String>): String? =
        (rows.firstOrNull { it.current } ?: rows.firstOrNull())?.let(::rowId) ?: entry(delete, download, emptyList(), also)

    const val DELETE = "delete"
    const val DOWNLOAD = "download"
    fun alsoId(emulator: String): String = "also:$emulator"

    /**
     * What left or right goes to from [at], one of the things that stand side by side ([row], from the left). Null at both
     * ends, and for anything that stands alone.
     */
    fun beside(at: String?, right: Boolean, row: List<String>): String? = row.indexOf(at).let { if (it < 0) null else row.getOrNull(if (right) it + 1 else it - 1) }

    /** How a save is told apart from every other of the app's saves: by its own key and the line it is on. */
    fun saveId(status: GameStatus): String = status.source.orEmpty() + "|" + status.key

    /**
     * What the bottom card is kept to on a game's page (PR-SCREEN-2): this game and its emulator. [file] is the name of
     * the game's save, shown under the game's name when the page is stopped; [discs] are its files, in their order.
     */
    fun scope(emulator: String, key: String, title: String, saves: List<GameStatus>, rows: List<HistoryRow>, discs: List<io.github.anakin06labs.pixelrelay.core.LibraryGame>): BottomCards.OneGame = BottomCards.OneGame(
        emulator, key, shortTitle(title), (rows.firstOrNull { it.current && !it.state } ?: rows.firstOrNull { !it.state })?.name.orEmpty(),
        saves.map(::saveId).toSet(), discs.map { it.key }, discs.mapNotNull { it.rom?.id }.toSet(),
    )
}
