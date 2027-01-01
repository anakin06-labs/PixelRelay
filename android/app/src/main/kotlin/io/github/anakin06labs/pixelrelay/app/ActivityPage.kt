package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.ActivityLine
import io.github.anakin06labs.pixelrelay.core.ActivityLog

/*
 * Activity (PR-SCREEN-2, PR-SCREEN-6): the record of what the app did, as rows. One row for each thing that happened,
 * by day, the newest first. Every row has one layout: what it is about (a game, an emulator, or the server), its name,
 * one line under it, and on the right what happened in one or two words, its mark, and the time. A row holds no whole
 * sentence: those are in the logs that can be shared. What is worked out here is only what a row says; the page draws it.
 */
object ActivityRows {
    /** What a row is about: it decides what stands on its left, and what a press opens. */
    enum class Of { GAME, EMULATOR, SERVER, FOLDER }

    /** The three choices of "Filter", in their order. The record is narrowed by them and by nothing else. */
    enum class Show(val word: String) { ALL("All"), SAVES("Saves"), GAMES("Games") }

    /** How a mark of a row looks: the arrows of a move in the accent, a tick, the plain mark of an earlier save, the red one of a problem. */
    enum class Mark { UP, DOWN, RESTORED, DONE, WRONG }

    /** The kinds of row there are, each with its one or two words. Nothing else the app does makes a row. */
    enum class Kind(val word: String, val of: Of, val mark: Mark?, val show: Show?, val problem: Boolean = false) {
        UPLOADED("Uploaded", Of.GAME, Mark.UP, Show.SAVES),
        DOWNLOADED("Downloaded", Of.GAME, Mark.DOWN, Show.SAVES),
        RESTORED("Restored", Of.GAME, Mark.RESTORED, Show.SAVES),
        GAME_DOWNLOADED("Game downloaded", Of.GAME, Mark.DOWN, Show.GAMES),
        GAME_DELETED("Game deleted", Of.GAME, null, Show.GAMES),
        NOT_DOWNLOADED("Not downloaded", Of.GAME, Mark.WRONG, Show.GAMES, problem = true),
        FOLDER_CHOSEN("Folder chosen", Of.EMULATOR, null, null),
        FOLDER_FOLLOWED("Folder followed", Of.EMULATOR, null, null),
        FOLDER_ADDED("Folder added", Of.FOLDER, Mark.DONE, Show.GAMES),
        SYNC_OFF("Sync off", Of.EMULATOR, null, null),
        SYNC_ON("Sync on", Of.EMULATOR, null, null),
        CONNECTED("Connected", Of.SERVER, Mark.DONE, null),
        NOT_SYNCED("Not synced", Of.SERVER, Mark.WRONG, Show.SAVES, problem = true),
    }

    /**
     * What a row is about, by its identifiers: the server's number of the game with the server it is of, and the emulator. The
     * log keeps them with its sentence, since a name does not say for certain which game or which emulator is meant.
     */
    data class About(val rom: Long? = null, val emulator: String? = null, val server: String = "", /** The device a save that came down was made on, by its name. */ val from: String = "") {
        fun text(): String = (listOf(rom ?: "", emulator.orEmpty(), server) + listOfNotNull(from.replace('|', ' ').ifEmpty { null })).joinToString("|")

        companion object {
            fun read(text: String?): About? = text?.split('|')?.takeIf { it.size in 3..4 }?.let { About(it[0].toLongOrNull(), it[1].ifEmpty { null }, it[2], it.getOrNull(3).orEmpty()) }
        }
    }

    /**
     * One thing that happened, as the log tells it: when, which kind, and the name it is about (a game's, an emulator's,
     * or "Server"). [line] is what the log itself says for the line under the name. [state] is the save state's slot, for a
     * save state that moved. [about] says for certain
     * which game and which emulator it is.
     */
    data class Told(val at: Long, val kind: Kind, val name: String, val line: String = "", val state: String? = null, val about: About = About())

    /** A row: one thing, or the same thing several times on end, with the time of the last of them. */
    data class Row(val told: Told, val times: Int, /** When the first of them was, which stays as more are added. */ val since: Long = told.at, /** Which of several that are the same in everything, the oldest first. */ val nth: Int = 0) {
        /** What happened, with the number after the word when it stands for several: "Uploaded ×3". */
        val word: String get() = told.kind.word + if (times > 1) " ×$times" else ""
        /** What tells this row from every other, for the list and for the highlight: the same for as long as it stands there, whatever arrives. */
        val id: String get() = "act:" + since + ":" + told.kind.name + ":" + told.about.text() + ":" + told.name + (if (nth > 0) ":$nth" else "")
    }

    const val SERVER = "Server"
    private const val KEEP_DAYS = 30L

    private val GAME_MOVED = Regex("^(.+): game (downloaded|removed from this device)(?: \\((.*)\\))?\\.$")
    private val NOT_DOWNLOADED = Regex("^Could not download (.+?): (.+)$")
    private val FOLLOWED_SETTINGS = Regex("^(.+): (saves|save states) folder is now (.+), as its settings say \\(before: .*\\)\\.$")
    private val FOLLOWED_SAVED = Regex("^(.+): saves are now in (.+), where it saved last\\.$")
    private val FOLLOWED_ONE = Regex("^(.+): a save is now in (.+), where it was saved last\\.$")
    private val ADDED = Regex("^Games folder added: (.+)\\.$")
    private val CHOSEN = Regex("^(.+): saves folder is now (.+), as chosen\\.$")
    private val SWITCHED = Regex("^(.+) is (off|on)\\.$")
    private val CONNECTED = Regex("^(?:Connected to|This device was approved again on) (.+?)\\.$")
    private val STATE = Regex(": state (.+) (?:uploaded|downloaded)$")

    /** The sentence the log keeps of a save folder the player chose, which makes the row "Folder chosen". */
    fun chosen(label: String, folder: String): String = "$label: saves folder is now ${shortPlace(folder)}, as chosen."

    /** The sentence the log keeps of a games folder the app found by itself and took in (PR-GAME-1). */
    fun folderAdded(folder: String): String = "Games folder added: ${shortPlace(folder)}."

    /** The sentence the log keeps of a game that was downloaded or deleted: with its size and its folder, for its row. */
    fun gameMoved(title: String, deleted: Boolean, bytes: Long, folder: String): String =
        "$title: game " + (if (deleted) "removed from this device" else "downloaded") + listOf(size(bytes), shortPlace(folder)).filter { it.isNotEmpty() }.joinToString(" · ").let { if (it.isEmpty()) "" else " ($it)" } + "."

    /**
     * The row an event of the log makes, or null for one that makes none: Activity has these kinds of row and no others. One about
     * a game or an emulator that does not say which by its identifier makes none either: it could only be guessed at.
     */
    fun of(record: ActivityLog.Record): Told? {
        val about = About.read(record.about) ?: About()
        val told = said(record.at, record.said) ?: return null
        return told.copy(about = about).takeIf { when (it.kind.of) { Of.GAME -> about.rom != null; Of.EMULATOR -> about.emulator != null; Of.SERVER, Of.FOLDER -> true } }
    }

    private fun said(at: Long, said: String): Told? {
        NOT_DOWNLOADED.find(said)?.groupValues?.let { (_, game, why) -> return Told(at, Kind.NOT_DOWNLOADED, game, BottomCards.downloadReason(why, noRoom = "enough storage" in why)) }
        GAME_MOVED.find(said)?.groupValues?.let { (_, game, how, detail) -> return Told(at, if (how == "downloaded") Kind.GAME_DOWNLOADED else Kind.GAME_DELETED, game, detail) }
        ADDED.find(said)?.groupValues?.let { (_, folder) -> return Told(at, Kind.FOLDER_ADDED, folder.substringAfterLast('/'), folder) }
        CONNECTED.find(said)?.groupValues?.let { (_, server) -> return Told(at, Kind.CONNECTED, SERVER, SettingsParts.address(server)) }
        // The server out of reach is said one way, whatever found it out.
        if (said == "Offline. Will sync later." || said.startsWith("The server could not be reached")) return Told(at, Kind.NOT_SYNCED, SERVER, "It could not be reached")
        FOLLOWED_SETTINGS.find(said)?.groupValues?.let { (_, emulator, what, folder) -> return Told(at, Kind.FOLDER_FOLLOWED, emulator, what.replaceFirstChar { it.uppercase() } + " folder is now ${shortPlace(folder)}, as its settings say") }
        FOLLOWED_SAVED.find(said)?.groupValues?.let { (_, emulator, folder) -> return Told(at, Kind.FOLDER_FOLLOWED, emulator, "Saves folder is now $folder, where it saved last") }
        FOLLOWED_ONE.find(said)?.groupValues?.let { (_, emulator, folder) -> return Told(at, Kind.FOLDER_FOLLOWED, emulator, "A save is now in $folder, where it was saved last") }
        CHOSEN.find(said)?.groupValues?.let { (_, emulator, folder) -> return Told(at, Kind.FOLDER_CHOSEN, emulator, folder) }
        SWITCHED.find(said)?.groupValues?.let { (_, emulator, how) -> return Told(at, if (how == "on") Kind.SYNC_ON else Kind.SYNC_OFF, emulator) }
        // A save or a save state that moved, as the log tells every emulator's the same way.
        val line = ActivityLine.of(at, said)
        val game = line.game ?: return null
        if (said.endsWith(": a save kept on this device was uploaded")) return Told(at, Kind.UPLOADED, game)
        if (line.problem) return null
        return when (line.word) {
            "Uploaded" -> Told(at, Kind.UPLOADED, game)
            "Downloaded" -> Told(at, Kind.DOWNLOADED, game)
            "Restored" -> Told(at, Kind.RESTORED, game)
            "State uploaded" -> Told(at, Kind.UPLOADED, game, state = STATE.find(said)?.groupValues?.get(1).orEmpty())
            "State downloaded" -> Told(at, Kind.DOWNLOADED, game, state = STATE.find(said)?.groupValues?.get(1).orEmpty())
            else -> null
        }
    }

    /** Whether a row stands under a choice. What went wrong stands with what it is about: saves that could
     * not be synced under "Saves", a game that was not downloaded under "Games". The other rows about an emulator or the server stand under "All". */
    fun takes(show: Show, kind: Kind): Boolean = when (show) { Show.ALL -> true; else -> kind.show == show }

    /**
     * The rows of each day, the newest day first, and inside a day the newest row first. The same thing several times on end
     * is one row, with the time of the last of them. The record goes back thirty days: older rows leave it without a word.
     * [entries] is the log, newest first.
     */
    fun days(entries: List<ActivityLog.Record>, show: Show, now: Long = System.currentTimeMillis(), zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): List<Pair<java.time.LocalDate, List<Row>>> {
        val since = now - KEEP_DAYS * 86_400_000L
        val told = entries.filter { it.at >= since }.mapNotNull(::of).filter { takes(show, it.kind) }.sortedByDescending { it.at }
        return told.groupBy { java.time.Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }.map { (day, things) ->
            val rows = mutableListOf<Row>()
            for (thing in things) {
                val last = rows.lastOrNull()
                if (last != null && last.told.copy(at = 0) == thing.copy(at = 0)) rows[rows.size - 1] = Row(last.told, last.times + 1, thing.at) else rows += Row(thing, 1)
            }
            val same = HashMap<String, Int>()
            day to rows.asReversed().map { row -> row.copy(nth = same.merge(row.id, 1, Int::plus)!! - 1) }.asReversed().toList()
        }
    }

    /** A day's heading: "Today", "Yesterday", and before that the weekday and the day, as in "Monday, December 21". */
    fun heading(day: java.time.LocalDate, today: java.time.LocalDate = java.time.LocalDate.now()): String = when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> day.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, MMMM d", java.util.Locale.US))
    }

    /**
     * The line under a row's name. A save that moved or was put back: "Save" or "Save state", the device it came from and the name of
     * its [file]; each is left out where it is not known. Its time stands at the right of the row. Every other row says what the log kept for it; an
     * emulator turned off or on has no second line.
     */
    fun line(told: Told, file: String = ""): String = when (told.kind) {
        Kind.UPLOADED, Kind.DOWNLOADED, Kind.RESTORED -> SaveWords.second(SaveWords.second(SaveWords.kind(told.state != null), if (told.kind == Kind.UPLOADED) THIS_DEVICE else told.about.from), file)
        else -> told.line
    }

    /** The time of a row, as the device writes a time of day: "10:40 PM". */
    fun time(at: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault(), locale: java.util.Locale = java.util.Locale.getDefault()): String =
        java.time.Instant.ofEpochMilli(at).atZone(zone).format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT).withLocale(locale)).replace('\u202f', ' ').replace('\u00a0', ' ')

    /**
     * The page a press of a row opens. A row about a game opens that game's page in the emulator it was played in, and for a game
     * that is not on the handheld that emulator ([game] gives either); a row about an emulator opens that emulator while it is
     * found here; a row about the server opens the part "Server" of Settings, and one about a games
     * folder the part "Games". Null, for a row that cannot be pressed, only
     * when nothing of what it is about is left here.
     */
    fun route(told: Told, game: (Long, String?) -> String?, found: (String) -> Boolean): String? = when (told.kind.of) {
        Of.GAME -> told.about.rom?.let { game(it, told.about.emulator) }
        Of.EMULATOR -> told.about.emulator?.takeIf(found)?.let { HomePage.route(it) }
        Of.SERVER, Of.FOLDER -> Section.SETTINGS.page
    }

    /** The id of the thing the highlight stands on first: the first row, or nothing when there is none. */
    fun first(days: List<Pair<java.time.LocalDate, List<Row>>>): String? = days.firstOrNull()?.second?.firstOrNull()?.id

    /** What a choice of the menu "Filter" is known by. */
    fun choiceId(show: Show): String = "show:" + show.word

    /** What the button in the bar says: "Filter", or the choice while it leaves some rows out. */
    fun filterWord(show: Show): String = if (show == Show.ALL) "Filter" else show.word

    /** The choice up or down from [at] in the menu; it stops at both ends. */
    fun beside(at: Show, down: Boolean): Show = Show.entries[(at.ordinal + if (down) 1 else -1).coerceIn(0, Show.entries.lastIndex)]
}
