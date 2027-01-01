package io.github.anakin06labs.pixelrelay.core

/** What a line of the activity log is about. */
enum class About { SAVE, GAME, APP }

/**
 * One line of the activity log as the page shows it (PR-SCREEN-5): the game it is about, one or two words for what
 * happened, and, only when something is wrong, why. The log itself keeps the whole sentence, with its sizes and
 * file names, for the logs that can be shared.
 */
data class ActivityLine(val at: Long, val about: About, val problem: Boolean, val game: String?, val word: String, val why: String = "") {
    companion object {
        /** What the log says of one game's save, and the words for it. The first that fits is the one. */
        private val SAID = listOf(
            Regex("^state .+ uploaded$") to "State uploaded",
            Regex("^state .+ downloaded$") to "State downloaded",
            Regex("^uploaded$") to "Uploaded",
            Regex("^newer save downloaded") to "Downloaded",
            Regex("^(an )?earlier save (was )?restored") to "Restored",
            Regex("^save deleted from the server") to "Deleted",
            Regex("^the save on your server was kept in history") to "Earlier save kept",
            Regex("^kept on this device\\. Its game is not on the server") to "Not on server",
        )
        private val WRONG = listOf(
            Regex("both changed|has now saved over it") to "Both changed",
            Regex("no longer on (this device|the memory card)") to "Save missing",
            Regex("^not uploaded, ") to "Not uploaded",
            Regex("^state .+ not synced, ") to "Not synced",
            Regex("^not updated, ") to "Not updated",
        )
        /** Lines that name an emulator and not a game: "melonDS: 3 saves found in ...". */
        private val OF_EMULATOR = Regex("found in |folder is now |saves are now in |put in place\\.$|^\\d+ (uploaded|downloaded|failed)")
        private val FAILED = Regex("could not|cannot|failed|error|did not|damaged|not synced|out of reach|offline", RegexOption.IGNORE_CASE)

        fun of(at: Long, said: String): ActivityLine {
            Regex("^Could not (upload|download|remove) (.+?): (.+)$").find(said)?.groupValues?.let { (_, way, game, why) ->
                return ActivityLine(at, About.GAME, true, game, when (way) { "upload" -> "Not uploaded"; "download" -> "Not downloaded"; else -> "Not deleted" }, sentence(why))
            }
            Regex("^(.+): game (going to your server, its save after it|queued for upload|scheduled to upload while charging on Wi-Fi|uploaded|downloaded|removed from this device)(?: \\(.*\\))?\\.$").find(said)?.groupValues?.let { (_, game, what) ->
                return ActivityLine(at, About.GAME, false, game, when (what.substringBefore(' ')) { "removed" -> "Game deleted"; "uploaded" -> "Game uploaded"; "downloaded" -> "Game downloaded"; "scheduled" -> "Upload scheduled"; else -> "Upload queued" })
            }
            Regex("^(.+) goes to your server later").find(said)?.groupValues?.let { (_, game) -> return ActivityLine(at, About.GAME, false, game, "Upload scheduled") }
            if (Regex("^\\d+ games? (uploaded|downloaded|queued|scheduled|going|goes|go|removed)\\b").containsMatchIn(said)) return ActivityLine(at, About.GAME, false, null, said.removeSuffix("."))
            Regex("^(.+): one save is not synced \\((.+)\\): (.+)$").find(said)?.groupValues?.let { (_, _, game, why) -> return ActivityLine(at, About.SAVE, true, game, "Not synced", sentence(why)) }
            if (said.startsWith("Save states: ")) return ActivityLine(at, About.SAVE, " failed" in said, null, said.removeSuffix("."))
            val game = said.substringBefore(": ", "")
            val what = said.substringAfter(": ")
            if (game.isNotEmpty() && !OF_EMULATOR.containsMatchIn(what) && !game.startsWith("Could not") && !game.startsWith("The server") && !game.startsWith("Server error") && !game.startsWith("Your server") && !game.endsWith("failed") && !game.endsWith("could not be synced")) {
                SAID.firstOrNull { it.first.containsMatchIn(what) }?.let { return ActivityLine(at, About.SAVE, false, game, it.second) }
                WRONG.firstOrNull { it.first.containsMatchIn(what) }?.let { (how, word) -> return ActivityLine(at, About.SAVE, true, game, word, if (word.startsWith("Not ")) sentence(what.replace(how, "")) else "") }
                // Whatever else is said of one game is the reason something did not work.
                return ActivityLine(at, About.SAVE, true, game, "Not synced", sentence(what))
            }
            return ActivityLine(at, if (Regex("\\bsaves?\\b", RegexOption.IGNORE_CASE).containsMatchIn(said)) About.SAVE else About.APP, FAILED.containsMatchIn(said), null, said.removeSuffix("."))
        }

        private fun sentence(text: String) = text.trim().replaceFirstChar { it.uppercase() }.removeSuffix(".")
    }
}
