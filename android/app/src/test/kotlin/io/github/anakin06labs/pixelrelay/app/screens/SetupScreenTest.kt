package io.github.anakin06labs.pixelrelay.app.screens

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The pages of setup and the Unlock page, in both shapes and both themes: everything on them can be read and pressed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SetupScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)

    @After fun close() = stage.close()

    private val looks = listOf(Size.NOVA to true, Size.NOVA to false, Size.DUO to true, Size.DUO to false)

    private fun unlock(name: String) {
        stage.engine.store.setupDone = true
        val found = mutableListOf<String>()
        for ((size, light) in looks) {
            stage.open("pairing", size, light); stage.settle(1_500); stage.picture(name)
            assertTrue(stage.has("Unlock is used for"), stage.describe())
            // Nothing on the page has to be scrolled to: the highlight never stands on what is at its foot.
            val foot = stage.words().first { it.text == "Keeping PixelRelay running once closed" }
            if (foot.seen.height < foot.bounds.height - 1) found += "$size light=$light: the last use of Unlock is cut away"
            found += LayoutChecks.all(stage).map { "$size light=$light $it" }
        }
        assertEquals(emptyList(), found.distinct())
    }

    @Test
    fun `before it is unlocked the Unlock page shows every step in full words and everything Unlock is used for`() { stage.fresh(); unlock("todo") }

    @Test
    fun `once unlocked the Unlock page shows every step ticked and everything Unlock is used for`() { stage.setUp(); unlock("done") }

    @Test
    fun `the six steps of setup can be read and pressed in both shapes`() {
        stage.library()
        val found = mutableListOf<String>()
        for ((size, light) in looks) for (page in 0..5) {
            stage.open("home", size, light) { putExtra("setupPage", page) }; stage.settle(1_500); stage.picture("step" + (page + 1))
            found += LayoutChecks.all(stage).map { "step ${page + 1} $size light=$light $it" }
        }
        assertEquals(emptyList(), found.distinct())
    }

    private fun code(size: Size, light: Boolean) {
        stage.library(); stage.engine.disconnect(); Thread.sleep(500)
        stage.engine.store.setText("setup:code", listOf("http://server.test", "device", "WXYZ-2468", "http://server.test/pair", System.currentTimeMillis() + 600_000, 5).joinToString("\n"))
        stage.open("home", size, light) { putExtra("setupPage", 2) }; stage.settle(1_500); stage.picture("code")
        assertTrue(stage.words().any { it.text == "WXYZ-2468" }, stage.describe())
        assertEquals(emptyList(), LayoutChecks.all(stage))
    }

    @Test
    fun `the code to approve is shown whole on the nearly square screen`() = code(Size.NOVA, light = true)

    @Test
    fun `the code to approve is shown whole on the wide screen`() = code(Size.DUO, light = false)
}
