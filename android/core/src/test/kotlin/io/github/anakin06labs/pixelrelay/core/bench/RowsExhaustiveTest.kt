package io.github.anakin06labs.pixelrelay.core.bench

import io.github.anakin06labs.pixelrelay.core.RowFacts
import io.github.anakin06labs.pixelrelay.core.RowGroup
import io.github.anakin06labs.pixelrelay.core.RowKind
import io.github.anakin06labs.pixelrelay.core.SaveLink
import io.github.anakin06labs.pixelrelay.core.SaveRows
import kotlin.test.Test
import kotlin.test.assertEquals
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

    private fun each(check: (RowFacts, RowKind, SaveLink) -> String?) {
        val wrong = everything().mapNotNull { f -> check(f, SaveRows.row(f), SaveRows.link(f))?.let { "$it\n    $f -> ${SaveRows.row(f)}" } }
        assertTrue(wrong.isEmpty(), "${wrong.size} of ${everything().size} combinations:\n" + wrong.take(8).joinToString("\n"))
    }

    @Test
    fun `every combination is covered`() = assertEquals(1 shl 7, everything().size)

    @Test
    fun `an emulator the app cannot look after is only ever Soon, in the quiet line`() = each { f, row, _ ->
        when {
            f.supported == (row == RowKind.SOON) -> "Soon is for exactly the emulators that are not supported"
            f.supported == (SaveRows.group(f) == RowGroup.QUIET) -> "the quiet line is for exactly the emulators that are not supported"
            else -> null
        }
    }

    @Test
    fun `a row is placed by where the emulator keeps its saves, and by nothing else`() = each { f, _, _ ->
        if (!f.supported) null
        else when (SaveRows.group(f)) {
            RowGroup.FOLDERS -> if (f.appStorage) "an app-storage emulator among the user's folders" else null
            RowGroup.APP_STORAGE, RowGroup.GATE -> if (!f.appStorage) "a user-folder emulator behind the gate" else null
            RowGroup.QUIET -> "supported, yet in the quiet line"
        }
    }

    @Test
    fun `the gate holds exactly the app-storage emulators that are not added, while the device is locked`() = each { f, row, _ ->
        if (!f.supported) null
        else {
            val gated = f.appStorage && !f.unlocked && !f.added
            when {
                gated != (SaveRows.group(f) == RowGroup.GATE) -> "gated=$gated, shown in ${SaveRows.group(f)}"
                gated != (row == RowKind.LOCKED) -> "gated=$gated, shown as $row"
                else -> null
            }
        }
    }

    @Test
    fun `an emulator not added is offered and never asks for the user`() = each { f, row, _ ->
        if (!f.supported || f.added) null
        else when {
            row.needsUser -> "not added, yet it asks for the user as $row"
            row != RowKind.PICK && row != RowKind.LOCKED -> "not added, yet shown as $row"
            else -> null
        }
    }

    @Test
    fun `whether an emulator is set up is never part of a row`() {
        // Nothing in the facts says it, so no row can depend on it: the list of facts is the proof.
        val facts = RowFacts::class.java.declaredFields.map { it.name }.filterNot { it.startsWith("$") }
        assertEquals(listOf("supported", "appStorage", "unlocked", "added", "located", "needsServer", "serverPaired"), facts)
    }

    @Test
    fun `Ready means it can sync right now`() = each { f, row, _ ->
        if (row != RowKind.READY) null
        else when {
            !f.added -> "Ready without being added"
            !f.located -> "Ready with no place for its saves"
            f.appStorage && !f.unlocked -> "Ready while its saves are locked away"
            f.needsServer && !f.serverPaired -> "Ready with no server"
            else -> null
        }
    }

    @Test
    fun `Unlock is asked of an added emulator exactly when its saves are locked away`() = each { f, row, _ ->
        if (!f.supported || !f.added) null
        else if ((row == RowKind.NEEDS_UNLOCK) == (f.appStorage && !f.unlocked)) null else "shown as $row"
    }

    @Test
    fun `the quiet line and the gate have no button and ask nothing`() = each { f, row, _ ->
        if (SaveRows.group(f) in setOf(RowGroup.QUIET, RowGroup.GATE) && (row.button != null || row.needsUser)) "$row has something to press" else null
    }

    @Test
    fun `the Saves page and the home screen agree about an added emulator`() = each { f, row, link ->
        if (!f.added || !f.supported) null
        else {
            val want = SaveRows.want(link)
            when {
                (row == RowKind.READY) != (link == SaveLink.READY) -> "Ready on one and not on the other"
                row.needsUser != (want != null) -> "one asks for the user and the other does not"
                row.needsUser && row.button != want -> "the two ask for different things: ${row.button} and $want"
                else -> null
            }
        }
    }

    @Test
    fun `every button is one word`() {
        for (kind in RowKind.entries) assertTrue(kind.button == null || kind.button.matches(Regex("[A-Z][a-z]+")), "$kind: ${kind.button}")
    }

    @Test
    fun `unlocking opens the gate for every emulator behind it at once`() = each { f, row, _ ->
        if (row != RowKind.LOCKED) null
        else SaveRows.row(f.copy(unlocked = true)).let { after -> if (after == RowKind.PICK) null else "after the unlock it is $after" }
    }

    @Test
    fun `giving a folder makes it Ready, and removing it offers it again`() = each { f, row, _ ->
        if (row != RowKind.PICK || (f.needsServer && !f.serverPaired)) null
        else {
            val after = SaveRows.row(f.copy(added = true, located = true))
            val back = SaveRows.row(f.copy(added = false))
            if (after != RowKind.READY) "after Pick it is $after" else if (back != row) "after Remove it is $back" else null
        }
    }
}
