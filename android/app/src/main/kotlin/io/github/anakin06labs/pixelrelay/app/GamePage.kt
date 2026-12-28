package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.Systems

/*
 * A game's page (PR-SCREEN-5, PR-SAFE-5): one game in one emulator, top down. On top the game: its cover, its name, its mark
 * with the time of its last save, "Console", "Game" and "Saves", and "Delete". Under it one list of its saves and save
 * states in this emulator, the newest first. The same stands on the right side of an emulator's list view. What it
 * says, and what a press does, is worked out here in plain Kotlin; the Composables in Games.kt only draw it.
 */
object GamePage {
    /** The one line in the place of the saves for a game with no save and no save state yet. */
    const val NO_SAVES = "No saves yet"

    /** The line where no save is listed: none before they are [known], and never "none" while the server could not be asked. */
    fun none(known: Boolean, reached: Boolean): String? = if (!known) null else if (reached) NO_SAVES else EmulatorPage.AWAY

    /** A folder as it is said after its storage: the storage is said already, so the words begin below it. */
    fun folder(path: String): String = shortPlace(path).removePrefix("SD card/")

    /**
     * The lines under the game's name (PR-SCREEN-3): "Console", "Game" with its folder and its size, "Discs" for a game in
     * several, and "Saves" with the saves' folder. The storage each is on is said in words. No counts.
     */
    fun details(system: String, bytes: Long, gameFolder: String?, discsHere: Int, discs: Int, savesFolder: String?): List<EmulatorPage.Detail> = listOfNotNull(
        EmulatorPage.Detail("Console", if (system == Library.OTHER_SAVES) "Other" else Systems.fullName(system)),
        EmulatorPage.Detail("Game", listOfNotNull(gameFolder?.let(::folder), size(bytes).ifEmpty { null }).joinToString(" · "), gameFolder?.let(TilePlace::words)).takeIf { it.value.isNotEmpty() },
        if (discs > 1) EmulatorPage.Detail("Discs", "$discsHere of $discs here") else null,
        savesFolder?.let { EmulatorPage.Detail("Saves", folder(it), TilePlace.words(it)) },
    )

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

    /** A row's first line: its time, then "from" and the device, such as "25 Dec, 10:40 PM from this device". */
    fun rowTime(row: HistoryRow, time: (Long) -> String): String = listOf(time(row.at), from(row.device)).filter { it.isNotEmpty() }.joinToString(" ")

    /** "from this device", "from Nova". Nothing when no device is known. */
    fun from(device: String?): String = when {
        device.isNullOrEmpty() -> ""
        device == THIS_DEVICE -> "from this device"
        else -> "from $device"
    }

    /** The one small line of a row in an emulator's list view: "from" its device, and its size. */
    fun rowFrom(row: HistoryRow): String = listOf(from(row.device).ifEmpty { row.by }, size(row.sizeBytes)).filter { it.isNotEmpty() }.joinToString(" · ")

    /** A row's second line: the file's real name, what made it, and its size, such as "Mcd001.ps2 · ARMSX2 · 8 MB". */
    fun rowFile(row: HistoryRow): String = listOf(row.name, row.by, size(row.sizeBytes)).filter { it.isNotEmpty() }.joinToString(" · ")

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

    /** What the highlight goes to first in a game's details: "Delete", else "Download", else the first save, else "Also saved in". */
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
