package io.github.anakin06labs.pixelrelay.app

import org.junit.runner.RunWith
import org.junit.runner.manipulation.Ordering
import org.junit.runners.Suite
import java.io.File

/**
 * The app's tests in another order than the usual one, in one process: the classes and the tests in each are shuffled by a number, so
 * that the same number gives the same order again. What one test leaves for another shows when the order changes.
 *
 *     gradlew :app:testDebugUnitTest -Porder=7                      all of them
 *     gradlew :app:testDebugUnitTest -Porder=7 -PtestGroup=others   one of the groups the checks run
 *
 * It is not part of a usual run, which would run every test twice.
 */
@RunWith(OtherOrder.Shuffled::class)
class OtherOrder {
    class Shuffled(suite: Class<*>) : Suite(suite, classes()) {
        init { Ordering.shuffledBy(java.util.Random(System.getProperty("order").orEmpty().toLongOrNull() ?: 0L)).apply(this) }
    }

    companion object {
        /** Every test class, or those named in `orderOf`, or all but those named in `orderNot`. */
        private fun classes(): Array<Class<*>> {
            val only = System.getProperty("orderOf").orEmpty().split(',').filter { it.isNotEmpty() }
            val not = System.getProperty("orderNot").orEmpty().split(',').filter { it.isNotEmpty() }
            val own = OtherOrder::class.java
            val top = generateSequence(File(own.getResource(own.simpleName + ".class")!!.toURI()).parentFile) { it.parentFile }.drop(own.packageName.count { it == '.' } + 1).first()
            return top.walkTopDown().filter { it.name.endsWith("Test.class") && '$' !in it.name }
                .filter { (only.isEmpty() || it.nameWithoutExtension in only) && it.nameWithoutExtension !in not }
                .map { Class.forName(it.relativeTo(top).invariantSeparatorsPath.removeSuffix(".class").replace('/', '.'), false, own.classLoader) }.sortedBy { it.name }.toList().toTypedArray()
        }
    }
}
