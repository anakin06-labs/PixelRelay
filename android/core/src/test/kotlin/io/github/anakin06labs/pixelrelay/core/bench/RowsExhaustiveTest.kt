package io.github.anakin06labs.pixelrelay.core.bench

import io.github.anakin06labs.pixelrelay.core.RowFacts
import io.github.anakin06labs.pixelrelay.core.SaveLink
import io.github.anakin06labs.pixelrelay.core.SaveRows
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Every combination of facts about an emulator there is, against what must hold whatever the
 * combination. A new fact in [RowFacts] is added to [everything] and is then tried with all the rest.
 */
class RowsExhaustiveTest {
    private val yesNo = listOf(true, false)

    private fun everything(): List<RowFacts> = buildList {
        for (supported in yesNo) for (appStorage in yesNo) for (unlocked in yesNo)
            for (added in yesNo) for (located in yesNo) for (needsServer in yesNo) for (paired in yesNo)
                add(RowFacts(supported, appStorage, unlocked, added, located, needsServer, paired))
    }

    @Test
    fun `an emulator is ready exactly when its saves can sync, and otherwise asks for the one thing in the way`() {
        val wrong = everything().filter { it.supported }.mapNotNull { f ->
            val link = SaveRows.link(f); val want = SaveRows.want(link)
            val locked = f.appStorage && !f.unlocked; val noServer = f.needsServer && !f.serverPaired
            when {
                (link == SaveLink.READY) != (f.located && !locked && !noServer) -> "ready, or not, against the facts"
                (want == null) != (link == SaveLink.READY) -> "not ready and nothing to press, or ready and asking"
                want == "Unlock" && !locked || want == "Connect" && !noServer || want == "Choose" && f.located -> "asks for what is not in the way"
                else -> null
            }?.let { "$it\n    $f -> $link, $want" }
        }
        assertTrue(wrong.isEmpty(), "${wrong.size} combinations:\n" + wrong.take(8).joinToString("\n"))
    }
}
