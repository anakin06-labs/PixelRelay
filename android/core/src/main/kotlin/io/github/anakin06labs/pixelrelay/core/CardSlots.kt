package io.github.anakin06labs.pixelrelay.core

/**
 * Which memory card files a PS2 emulator has in its slots, worked out from the files in its folder and,
 * when it can be read, the emulator's own settings file. Slot 1 comes first.
 */
object CardSlots {
    /**
     * @param files every path found in the emulator's folder: card files and settings files alike.
     * @param settings the text of the emulator's settings file (`PCSX2.ini` and its variants), or null.
     */
    fun pick(files: List<String>, settings: String?): List<String> {
        val cards = files.filter { it.endsWith(".ps2", ignoreCase = true) }.distinct().sorted()
        if (cards.isEmpty()) return emptyList()
        if (settings != null) {
            val folder = value(settings, "Folders", "MemoryCards")?.trimEnd('/')?.substringAfterLast('/') ?: "memcards"
            val named = (1..2).mapNotNull { slot ->
                if (value(settings, "MemoryCards", "Slot${slot}_Enable")?.lowercase() == "false") return@mapNotNull null
                val name = value(settings, "MemoryCards", "Slot${slot}_Filename")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                cards.firstOrNull { it.endsWith("/$folder/$name", ignoreCase = true) }
                    ?: cards.singleOrNull { it.substringAfterLast('/').equals(name, ignoreCase = true) }
            }.distinct()
            if (named.isNotEmpty()) return named
        }
        // No settings to go by: the usual names, in the usual folder, and never a folder of backups.
        val usual = cards.filterNot { it.substringBeforeLast('/').substringAfterLast('/').contains("backup", ignoreCase = true) }.ifEmpty { cards }
        val home = usual.firstOrNull { it.substringAfterLast('/').lowercase().startsWith("mcd001") }?.substringBeforeLast('/')
            ?: return listOf(usual.first())
        return listOf("mcd001", "mcd002").mapNotNull { start -> usual.firstOrNull { it.substringBeforeLast('/') == home && it.substringAfterLast('/').lowercase().startsWith(start) } }
    }

    /** One `key = value` from one `[section]` of an ini file. */
    fun value(ini: String, section: String, key: String): String? {
        var inside = false
        for (raw in ini.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("[")) { inside = line.equals("[$section]", ignoreCase = true); continue }
            if (!inside || '=' !in line) continue
            if (line.substringBefore('=').trim().equals(key, ignoreCase = true)) return line.substringAfter('=').trim()
        }
        return null
    }
}
