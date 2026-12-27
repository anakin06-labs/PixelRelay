package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.Systems

/*
 * A game's page (PR-SCREEN-5, PR-SAFE-5): one game in one emulator. On the left the game: its cover, its name with its
 * mark, "Console", "Last played", "Game" and "Saves", and under them "Delete". On the right one list of its saves and
 * save states in this emulator, the newest first. The same details stand on the right side of an emulator's list view.
 * What they say, and what a press does, is worked out here in plain Kotlin; the Composables in Games.kt only draw it.
 */
object GamePage {
    /** The one line of the right side for a game with no save and no save state yet. */
    const val NO_SAVES = "No saves yet"

    /** A folder as it is said beside its storage icon: the icon says which storage, so the words begin below it. */
    fun folder(path: String): String = shortPlace(path).removePrefix("SD card/")

    /**
     * The lines of the left side under the game's name (PR-SCREEN-3): "Console", "Last played", "Game" with its storage
     * icon, its size and its folder, "Discs" for a game in several, and "Saves" with its storage icon and the saves'
     * folder. "Last played" is left out for a game that was never played. No counts.
     */
    fun details(system: String, lastPlayed: String, bytes: Long, gameFolder: String?, discsHere: Int, discs: Int, savesFolder: String?): List<EmulatorPage.Detail> = listOfNotNull(
        EmulatorPage.Detail("Console", if (system == Library.OTHER_SAVES) "Other" else Systems.fullName(system)),
        lastPlayed.takeIf { it.isNotEmpty() }?.let { EmulatorPage.Detail("Last played", it) },
        EmulatorPage.Detail("Game", listOfNotNull(size(bytes).ifEmpty { null }, gameFolder?.let(::folder)).joinToString(" · "), gameFolder?.let(TilePlace::icon)).takeIf { it.value.isNotEmpty() },
        if (discs > 1) EmulatorPage.Detail("Discs", "$discsHere of $discs here") else null,
        savesFolder?.let { EmulatorPage.Detail("Saves", folder(it), TilePlace.icon(it)) },
    )

    /**
     * The game's one mark, beside its name (PR-SCREEN-3): the arrow down while a disc of it downloads, else how its
     * saves stand; gray for a game with no save yet. None while the emulator's sync is switched off (PR-FIND-6).
     */
    fun sign(off: Boolean, played: Boolean, mark: Engine.Mark?, downloading: Boolean): Sign? = when {
        off -> null
        downloading -> Sign.DOWN
        !played -> Sign.WAITING
        else -> mark?.let(Sign::of)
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

    /** What the highlight stands on as the page opens: the save in use, else the first row, else the first thing of the left side. */
    fun main(delete: Boolean, download: Boolean, rows: List<HistoryRow>, also: List<String>): String? =
        (rows.firstOrNull { it.current } ?: rows.firstOrNull())?.let(::rowId) ?: entry(delete, download, emptyList(), also)

    /** The first thing of the left side: where left from the saves goes. Null when nothing there can be pressed. */
    fun left(delete: Boolean, download: Boolean, also: List<String>): String? = entry(delete, download, emptyList(), also)

    const val DELETE = "delete"
    const val DOWNLOAD = "download"
    fun alsoId(emulator: String): String = "also:$emulator"

    /** Where left or right leads from a thing of the details: to the button beside it, or out of the piece it is in. */
    enum class Sideways { INSIDE, OUT }

    /** "Download" stands to the right of "Delete": only between those two does left or right stay inside (PR-SCREEN-7). */
    fun sideways(at: String?, right: Boolean, delete: Boolean, download: Boolean): Sideways =
        if (delete && download && (at == DELETE && right || at == DOWNLOAD && !right)) Sideways.INSIDE else Sideways.OUT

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
