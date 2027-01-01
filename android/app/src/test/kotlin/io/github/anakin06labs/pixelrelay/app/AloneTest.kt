package io.github.anakin06labs.pixelrelay.app

import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** That every test stands alone is itself held to: the rule is on every test class, it finds what is left, and it puts back what can be put back. */
class AloneTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()

    private fun after(rule: Alone, test: () -> Unit) = rule.apply(object : Statement() { override fun evaluate() = test() }, Description.createTestDescription(AloneTest::class.java, "a test")).evaluate()

    @Test
    fun `every test class has the rule, as its outermost`() {
        // The tests run in the app's own folder.
        val files = File("src/test/kotlin").walkTopDown().filter { it.extension == "kt" && Regex("^[ \\t]*@Test\\b", RegexOption.MULTILINE).containsMatchIn(it.readText()) }.toList()
        assertTrue(files.size > 30, "the tests were not found from " + File("").absolutePath)
        assertEquals(emptyList(), files.filter { "@get:Rule(order = Int.MIN_VALUE) val alone = Alone()" !in it.readText() }.map { it.name })
    }

    @Test
    fun `a thread a test leaves at work fails that test, by the thread's name and where it stands`() {
        assumeTrue("nothing fails while what is left is only listed", System.getProperty("alone").isNullOrBlank())
        val over = java.util.concurrent.CountDownLatch(1)
        val left = Thread({ over.await() }, "left-at-work")
        try {
            val said = assertFailsWith<AssertionError> { after(Alone(rest = 300)) { left.start() } }.message.orEmpty()
            assertTrue("'left-at-work'" in said && "AloneTest" in said, said)
        } finally { over.countDown(); left.join() }
    }

    @Test
    fun `a thread that ends by itself is waited for, and fails nothing`() {
        var ended = false
        after(Alone()) { Thread({ Thread.sleep(300); ended = true }, "ends-by-itself").start() }
        assertTrue(ended, "the test was over before its thread")
    }

    @Test
    fun `what a test puts in the app's place is taken out again, and what the app keeps is forgotten`() {
        after(Alone()) { Engine.filesAllowed = true; Foreground.frontForTest = { "an.emulator" }; ProtectedAccess.pretendLocked = true }
        assertNull(Engine.filesAllowed); assertNull(Foreground.frontForTest); assertEquals(false, ProtectedAccess.pretendLocked)
    }

    @Test
    fun `a test that fails is told as it failed, whatever it left`() {
        assertEquals("its own", assertFailsWith<IllegalStateException> { after(Alone()) { Engine.filesAllowed = true; error("its own") } }.message)
        assertNull(Engine.filesAllowed)
    }
}
