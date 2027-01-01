package io.github.anakin06labs.pixelrelay.app

import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.io.File
import java.lang.reflect.Field
import java.lang.reflect.Modifier

/**
 * Every test stands alone. All the tests of a run share one process, and the app keeps much for as long as its process
 * lives: the engine, what the pages remember, what a test put in Android's place. This is the one place that brings
 * all of it back to what it is in a process that has just started, after every test, and that waits until no thread
 * of the app is at work any more.
 *
 * What cannot be brought back fails the test that left it, by name: a thread of the app, or of a test, that never comes
 * to rest. A test that leaves such a thing would otherwise make another one fail, somewhere else and some other day.
 * What a test put in the app's place is taken out again here, whether the test did so itself or not.
 *
 * Every test class has it as its outermost rule; [AloneTest] sees to that.
 */
class Alone(/** How long the threads are given to come to rest: far longer than anything the app does by itself in a test. */ private val rest: Long = 30_000L) : TestRule {
    // Before the test's own fields are made: one of them may already put something in the app's place.
    init { AsAtStart.first() }

    /** The threads there were before the test: one of them that stands nowhere is the computer's own, or one that rests. */
    private val before: Set<Thread> = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Thread, Boolean>()).apply { addAll(Thread.getAllStackTraces().keys) }

    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            var failed: Throwable? = null
            try { base.evaluate() } catch (error: Throwable) { failed = error }
            val left = runCatching { leftBy(rest, before) }.getOrElse { listOf("what the test left could not be looked at: $it") }
            val name = description.className.substringAfterLast('.') + " > " + description.methodName
            list?.let { file -> synchronized(Alone::class.java) { file.appendText(left.joinToString("") { "$name | $it\n" } + AsAtStart.changed().joinToString("") { "$name | put back | $it\n" }) } }
            AsAtStart.putBack()
            failed?.let { throw it }
            if (left.isNotEmpty() && list == null) throw AssertionError("This test left something behind for the tests after it:\n" + left.joinToString("\n") { "- $it" })
        }
    }

    companion object {
        private const val OURS = "io.github.anakin06labs.pixelrelay."

        /** With `-Palone=<file>` nothing fails: what each test left is written there, one line each, for a look at all of them. */
        private val list: File? = System.getProperty("alone")?.takeIf { it.isNotBlank() }?.let(::File)

        /** What a thread of the app is doing, when it is doing something: the place in the app or its tests nearest to where it stands. Null for one that rests. */
        private fun atWork(thread: Thread, stack: Array<StackTraceElement>, before: Set<Thread>): String? {
            if (thread === Thread.currentThread() || !thread.isAlive) return null
            // One that was started a moment ago has not come to what it was started for: it is about to.
            if (thread !in before && stack.all { it.className == "java.lang.Thread" }) return "the thread '" + thread.name + "' has just been started"
            val at = stack.firstOrNull { it.className.startsWith(OURS) } ?: return null
            return "the thread '" + thread.name + "' is still at work in " + at.className.removePrefix(OURS) + "." + at.methodName + " (" + at.fileName + ":" + at.lineNumber + ")"
        }

        /** Everything the test left that is the test's to see to. Waits first for what ends by itself. */
        private fun leftBy(rest: Long, before: Set<Thread>): List<String> {
            val began = System.currentTimeMillis(); val end = began + rest
            var working: List<String>; var first: List<String>? = null; var quiet = 0
            // At rest is what rests at two looks: between two pieces of work a thread stands nowhere in the app for an instant.
            while (true) {
                working = Thread.getAllStackTraces().mapNotNull { (thread, stack) -> atWork(thread, stack, before) }
                if (working.isEmpty()) { if (++quiet == 2) break } else { quiet = 0; if (first == null) first = working; if (System.currentTimeMillis() > end) break }
                Thread.sleep(10)
            }
            // Said in the test's own output, for a look at which tests end long before what they began: it costs the run that time.
            if (System.currentTimeMillis() - began >= 1_000) println("Alone: waited " + (System.currentTimeMillis() - began) / 100 / 10.0 + " s after the test for " + first.orEmpty().sorted().joinToString("; "))
            return working.sorted()
        }
    }
}

/** What the app keeps for as long as its process lives, as it is when nothing has happened yet. */
private object AsAtStart {
    private class One(val place: Field, val was: Any?, val held: Any?, val count: Int?) {
        val name: String get() = place.declaringClass.name.substringAfterLast('.') + "." + place.name
    }
    private var all: List<One>? = null

    /** What a place holds, where it is a holder of something that can change: what is in it, and how much. */
    private fun holds(value: Any?): Pair<Any?, Int?> = when (value) {
        is kotlinx.coroutines.flow.MutableStateFlow<*> -> value.value to null
        is androidx.compose.runtime.MutableState<*> -> value.value to null
        is java.util.concurrent.atomic.AtomicReference<*> -> value.get() to null
        is java.util.concurrent.atomic.AtomicBoolean -> value.get() to null
        is java.util.concurrent.atomic.AtomicInteger -> value.get() to null
        is java.util.concurrent.atomic.AtomicLong -> value.get() to null
        is Map<*, *> -> null to value.size
        is Collection<*> -> null to value.size
        else -> null to null
    }

    private fun holder(value: Any?) = value is kotlinx.coroutines.flow.MutableStateFlow<*> || value is androidx.compose.runtime.MutableState<*> || value is java.util.concurrent.atomic.AtomicReference<*> || value is java.util.concurrent.atomic.AtomicBoolean ||
        value is java.util.concurrent.atomic.AtomicInteger || value is java.util.concurrent.atomic.AtomicLong || value is MutableMap<*, *> || value is MutableCollection<*>

    /** Every class of the app and of its rules, by the files they are built into. */
    private fun classes(): List<Class<*>> {
        val loader = AsAtStart::class.java.classLoader!!
        return listOf("io/github/anakin06labs/pixelrelay/app/Engine.class", "io/github/anakin06labs/pixelrelay/core/Ties.class").flatMap { known ->
            val url = loader.getResource(known) ?: return@flatMap emptyList()
            val folder = known.substringBeforeLast('/')
            val names = if (url.protocol == "jar") {
                java.util.zip.ZipFile(File(java.net.URI(url.path.substringBefore("!"))).path).use { jar -> jar.entries().asSequence().map { it.name }.filter { it.startsWith("$folder/") && it.endsWith(".class") }.toList() }
            } else File(url.toURI()).parentFile.walkTopDown().filter { it.extension == "class" }.map { folder + "/" + it.relativeTo(File(url.toURI()).parentFile).invariantSeparatorsPath }.toList()
            // What Compose makes of a page's pieces is made once and is the same for every test.
            names.filter { "ComposableSingletons" !in it }.mapNotNull { name -> runCatching { Class.forName(name.removeSuffix(".class").replace('/', '.'), true, loader) }.getOrNull() }
        }
    }

    /** Taken once, before the first test of the process: every place that is not a constant, with what it holds then. */
    @Synchronized fun first() {
        if (all != null) return
        val found = classes()
        all = found.flatMap { one ->
            runCatching { one.declaredFields.toList() }.getOrDefault(emptyList()).filter { Modifier.isStatic(it.modifiers) && !it.isSynthetic && it.name !in setOf("INSTANCE", "Companion", "\$stable") && !it.name.startsWith("\$") }.mapNotNull { field ->
                runCatching {
                    field.isAccessible = true
                    val value = field.get(null)
                    if (Modifier.isFinal(field.modifiers) && !holder(value)) return@mapNotNull null
                    val (held, count) = holds(value)
                    One(field, value, held, count)
                }.getOrNull()
            }
        }
    }

    private fun changed(one: One): Boolean {
        val now = runCatching { one.place.get(null) }.getOrNull()
        if (now !== one.was && now != one.was) return true
        val (held, count) = holds(now)
        return held != one.held || count != one.count
    }

    /** What is not as it was at the start of the process, by name. */
    fun changed(): List<String> = all.orEmpty().filter(::changed).map { it.name }.sorted()

    /** Everything is as it was when the process started. */
    @Suppress("UNCHECKED_CAST")
    fun putBack() {
        for (one in all.orEmpty()) if (changed(one)) runCatching {
            if (!Modifier.isFinal(one.place.modifiers)) one.place.set(null, one.was)
            when (val holder = one.was) {
                is kotlinx.coroutines.flow.MutableStateFlow<*> -> (holder as kotlinx.coroutines.flow.MutableStateFlow<Any?>).value = one.held
                is androidx.compose.runtime.MutableState<*> -> (holder as androidx.compose.runtime.MutableState<Any?>).value = one.held
                is java.util.concurrent.atomic.AtomicReference<*> -> (holder as java.util.concurrent.atomic.AtomicReference<Any?>).set(one.held)
                is java.util.concurrent.atomic.AtomicBoolean -> holder.set(one.held as Boolean)
                is java.util.concurrent.atomic.AtomicInteger -> holder.set(one.held as Int)
                is java.util.concurrent.atomic.AtomicLong -> holder.set(one.held as Long)
                // What was empty is emptied. What held something from the start holds the app's own tables, which nothing takes from.
                is MutableMap<*, *> -> if (one.count == 0) holder.clear()
                is MutableCollection<*> -> if (one.count == 0) holder.clear()
            }
        }
    }
}
