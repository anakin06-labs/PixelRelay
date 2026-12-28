package io.github.anakin06labs.pixelrelay.core.bench

import io.github.anakin06labs.pixelrelay.core.PspStaging
import io.github.anakin06labs.pixelrelay.core.SavePlaces
import io.github.anakin06labs.pixelrelay.core.SaveRules
import io.github.anakin06labs.pixelrelay.core.SaveScanner
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Every layout in the catalog. The app never looks for a saves folder and never checks one: the user
 * points at it and it is taken as it is. What the app does do is count the saves in a folder by the
 * emulator's own layout, so the user can see what they are pointing at. So these check the count: the
 * right folder shows its saves, and counting touches nothing.
 *
 * To add an emulator: its entries in [LayoutCatalog], and its rule in [rules].
 */
class LayoutCatalogTest {
    /** How each emulator in the catalog says which game a file belongs to. */
    private val rules: Map<String, (String) -> String?> = mapOf(
        "retroarch" to { path -> path.takeIf { it.substringAfterLast('.').lowercase() in SaveScanner.SAVE_EXTENSIONS.map { end -> end.removePrefix(".") } }?.substringBeforeLast('.') },
        "ppsspp" to PspStaging::keyOf,
        "azahar" to SaveRules::n3ds,
    )

    private fun below(storage: File, folder: String): List<String> = File(storage, folder).let { top ->
        if (!top.isDirectory) emptyList() else top.walkTopDown().filter { it.isFile }.map { it.relativeTo(top).invariantSeparatorsPath }.toList()
    }

    @Test
    fun `the saves folder shows the saves that are in it`() {
        val wrong = LayoutCatalog.all.mapNotNull { layout ->
            val saves = layout.saves ?: return@mapNotNull null
            val rule = rules[layout.emulator] ?: return@mapNotNull "${layout.emulator} has no rule here"
            val storage = LayoutCatalog.build(layout)
            val has = layout.files.any { !it.endsWith("/") && it.startsWith("$saves/") }
            val count = SavePlaces.count(below(storage, saves), rule)
            if (has == (count > 0)) null else "${layout.emulator}, ${layout.name}: $saves ${if (has) "holds saves" else "holds none"}, and the count is $count"
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }
}
