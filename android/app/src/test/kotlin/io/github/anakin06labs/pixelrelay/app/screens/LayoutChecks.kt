package io.github.anakin06labs.pixelrelay.app.screens

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * What has to hold for any page, whatever it shows: no words are cut or lie on other words, nothing that can be pressed
 * is covered, off the screen, in another thing's way, too small for a finger or without a name, and the highlight is on
 * one thing. Each check gives its faults in words a person can act
 * on; a page is right when all of them come back empty.
 */
object LayoutChecks {
    /** What a finger needs, in the handheld's own dp: this much one way, and this much the other. */
    const val LONG_DP = 48f
    const val SHORT_DP = 24f

    /** Less than this many pixels is rounding, not a fault. */
    private const val SLACK = 1.5f

    /**
     * Every check at once. [within] keeps them to what lies in one thing: a warning, which covers the page on purpose.
     * [highlights] is how many things the highlight is on: one, or none on a page nothing can be pressed on, or after a
     * finger touched the screen. [mayBeCut] names the words the guide says may be cut.
     */
    fun all(stage: Stage, within: Thing? = null, highlights: Int = 1, mayBeCut: (Words) -> Boolean = { false }): List<String> =
        laidOut(stage, within, highlights, mayBeCut) + tooSmall(stage, within)

    /** Every check but the size for a finger, for pages whose controls are measured by a test of their own. */
    fun laidOut(stage: Stage, within: Thing? = null, highlights: Int = 1, mayBeCut: (Words) -> Boolean = { false }): List<String> =
        cutWords(stage, within, mayBeCut) + cardWords(stage, mayBeCut) + wordsOnWords(stage, within) + offScreenOrCovered(stage, within) + overlapping(stage, within) + highlight(stage, highlights) + unnamed(stage, within)

    private fun things(stage: Stage, within: Thing?) = stage.things().filter { within == null || within.id in it.within }

    private fun called(thing: Thing, all: List<Thing>): String {
        val outer = thing.within.lastOrNull()?.let { id -> all.firstOrNull { it.id == id } }
        return "'" + thing.name.take(60) + "'" + if (outer != null) " in '" + outer.name.take(40) + "'" else ""
    }

    /**
     * No words are cut: none ends in dots, none is wider or taller than its place, none has lost its end, and none is cut
     * away by what it lies in. What scrolls up and down may be cut at the top and the bottom: that shows there is more.
     */
    fun cutWords(stage: Stage, within: Thing? = null, mayBeCut: (Words) -> Boolean = { false }): List<String> {
        val faults = mutableListOf<String>()
        val screen = stage.screen
        for (words in stage.words()) {
            if (words.text.isBlank() || mayBeCut(words)) continue
            // Scrolled away whole: nothing of it is on the screen to be cut.
            if (words.scroll != null && (words.seen.height <= 0f || words.seen.width <= 0f)) continue
            if (within != null && within.id !in words.within) continue
            val name = "'" + words.text.take(60) + "' at " + words.bounds.box()
            val layout = words.layout
            if (layout != null && layout.lineCount > 0) {
                val last = layout.lineCount - 1
                val said = layout.layoutInput.text.text
                // A word goes on the next line whole. One that is taken apart has far too little room.
                (0 until last).map { layout.getLineEnd(it) }.firstOrNull { it in 1 until said.length && said[it - 1].isLetterOrDigit() && said[it].isLetterOrDigit() }?.let { faults += "$name: a word is broken in two, in a place " + layout.size.width + " px wide" }
                if (words.dots) faults += "$name: cut with dots"
                val shown = layout.getLineEnd(last, visibleEnd = true)
                val whole = layout.layoutInput.text.text.trimEnd().length
                if (!words.dots && shown < whole) faults += "$name: only '" + layout.layoutInput.text.text.take(shown).takeLast(30) + "' is shown, the rest is dropped"
                val wider = if (!layout.layoutInput.softWrap && (words.runs || words.scroll != null)) 0f else (0..last).maxOf { layout.getLineRight(it) } - layout.size.width
                if (wider > SLACK) faults += "$name: wider than its place by " + wider.roundToInt() + " px"
                val taller = layout.getLineBottom(last) - layout.size.height
                if (taller > SLACK) faults += "$name: taller than its place by " + taller.roundToInt() + " px"
            }
            // A name that has one line may be longer than its place: it runs while its row is highlighted (UX-ALL-43).
            if (layout != null && !layout.layoutInput.softWrap && (words.runs || words.scroll != null)) continue
            val across = words.bounds.width - words.seen.width
            if (across > SLACK) faults += "$name: " + across.roundToInt() + " px of its width are cut away"
            val down = words.bounds.height - words.seen.height
            if (down > SLACK && words.scroll == null) faults += "$name: " + down.roundToInt() + " px of its height are cut away"
            if (words.bounds.left < -SLACK || words.bounds.right > screen.right + SLACK) faults += "$name: outside the screen at the side"
        }
        return faults
    }

    /** What the bottom card says is whole. Its name, the name of a save's file, and the saves on their tiles, have one line and may run; nothing else on it may. */
    fun cardWords(stage: Stage, mayBeCut: (Words) -> Boolean = { false }): List<String> {
        val card = stage.card() ?: return emptyList()
        val on = stage.wordsIn(card); val title = on.firstOrNull { card.name.startsWith(it.text) }
        val tiles = stage.things(merged = false).filter { card.id in it.within && (it.described.contains(", ") || it.pressable) }.map { it.bounds }
        // A file's name that is too long is in two parts, the last of which is always whole.
        val file = on.firstOrNull { it.runs && Regex(".*\\.(srm|sav|state\\d*)").matches(it.text) }
        fun ofFile(words: Words) = file != null && words !== file && words.text + file.text in card.name
        return on.filter { it !== title && !ofFile(it) && it.runs && it.layout != null && !mayBeCut(it) && tiles.none { tile -> tile.contains(it.bounds.center) } }.mapNotNull { words ->
            val wider = words.layout!!.size.width - words.seen.width
            if (wider > SLACK) "'" + words.text.take(60) + "' on the bottom card: " + wider.roundToInt() + " px of it are cut" else null
        }
    }

    /** No words lie on other words. What scrolls may pass under a piece that stays in place: that is not looked at here. */
    fun wordsOnWords(stage: Stage, within: Thing? = null): List<String> {
        val faults = mutableListOf<String>()
        val all = stage.words().filter { it.text.isNotBlank() && it.seen.width > 0f && it.seen.height > 0f && (within == null || within.id in it.within) }
        for ((at, one) in all.withIndex()) for (other in all.drop(at + 1)) {
            if ((one.scroll == null) != (other.scroll == null)) continue
            val wide = min(one.seen.right, other.seen.right) - max(one.seen.left, other.seen.left)
            val high = min(one.seen.bottom, other.seen.bottom) - max(one.seen.top, other.seen.top)
            if (wide > SLACK && high > SLACK) faults += "'" + one.text.take(40) + "' and '" + other.text.take(40) + "': their words lie on each other by " + wide.roundToInt() + " x " + high.roundToInt() + " px"
        }
        return faults
    }

    /**
     * Nothing that can be pressed lies outside the screen or under the bottom card. A row of a list that scrolls may pass
     * under the card, as long as the list can still be scrolled far enough to bring it clear; the row the highlight is on
     * is never under it.
     */
    fun offScreenOrCovered(stage: Stage, within: Thing? = null): List<String> {
        val faults = mutableListOf<String>()
        val screen = stage.screen
        val all = stage.things()
        val card = stage.card()
        for (thing in things(stage, within).filter { it.pressable }) {
            val name = called(thing, all)
            if (thing.bounds.left < -SLACK) faults += "$name: outside the screen by " + (-thing.bounds.left).roundToInt() + " px on the left"
            if (thing.bounds.right > screen.right + SLACK) faults += "$name: outside the screen by " + (thing.bounds.right - screen.right).roundToInt() + " px on the right"
            if (thing.scroll == null && thing.bounds.top < -SLACK) faults += "$name: outside the screen by " + (-thing.bounds.top).roundToInt() + " px at the top"
            if (thing.scroll == null && thing.bounds.bottom > screen.bottom + SLACK) faults += "$name: outside the screen by " + (thing.bounds.bottom - screen.bottom).roundToInt() + " px at the bottom"
            if (thing.seen.width <= 0f || thing.seen.height <= 0f) { if (thing.scroll == null) faults += "$name: nothing of it is on the screen"; continue }
            if (card == null || thing.id == card.id || card.id in thing.within) continue
            val under = min(thing.seen.bottom, card.bounds.bottom) - max(thing.seen.top, card.bounds.top)
            val beside = min(thing.seen.right, card.bounds.right) - max(thing.seen.left, card.bounds.left)
            if (under <= SLACK || beside <= SLACK) continue
            val clear = thing.scroll != null && thing.scroll.down(thing.bounds.bottom - card.bounds.top - SLACK)
            if (thing.highlighted) faults += "$name: has the highlight and is under the bottom card by " + under.roundToInt() + " px"
            else if (!clear) faults += "$name: under the bottom card by " + under.roundToInt() + " px, and cannot be scrolled clear of it"
        }
        return faults
    }

    /**
     * No two things that can be pressed lie on each other, unless one lies in the other. A row that scrolls may pass under
     * a piece that stays in place, as long as it can be scrolled clear and does not have the highlight.
     */
    fun overlapping(stage: Stage, within: Thing? = null): List<String> {
        val faults = mutableListOf<String>()
        val all = stage.things()
        val pressed = things(stage, within).filter { it.pressable && it.seen.width > 0f && it.seen.height > 0f }
        for ((at, one) in pressed.withIndex()) for (other in pressed.drop(at + 1)) {
            if (one.id in other.within || other.id in one.within) continue
            val wide = min(one.seen.right, other.seen.right) - max(one.seen.left, other.seen.left)
            val high = min(one.seen.bottom, other.seen.bottom) - max(one.seen.top, other.seen.top)
            if (wide <= SLACK || high <= SLACK) continue
            if ((one.scroll == null) != (other.scroll == null)) {
                val moves = if (one.scroll != null) one else other
                val stays = if (one.scroll != null) other else one
                val scroll = moves.scroll!!
                val clear = if (stays.bounds.center.y < stage.screen.center.y) scroll.up(stays.bounds.bottom - moves.bounds.top - SLACK) else scroll.down(moves.bounds.bottom - stays.bounds.top - SLACK)
                if (clear && !moves.highlighted) continue
            }
            faults += called(one, all) + " and " + called(other, all) + ": overlap by " + wide.roundToInt() + " x " + high.roundToInt() + " px"
        }
        return faults
    }

    /** Everything that can be pressed is large enough for a finger: [LONG_DP] one way and [SHORT_DP] the other, in the handheld's dp. */
    fun tooSmall(stage: Stage, within: Thing? = null): List<String> {
        val all = stage.things()
        return things(stage, within).filter { it.pressable }.mapNotNull { thing ->
            val wide = thing.bounds.width / stage.density
            val high = thing.bounds.height / stage.density
            if (max(wide, high) >= LONG_DP - 1.5f && min(wide, high) >= SHORT_DP - 0.5f) null
            else called(thing, all) + ": " + wide.roundToInt() + " x " + high.roundToInt() + " dp, too small to touch (" + LONG_DP.toInt() + " dp one way and " + SHORT_DP.toInt() + " dp the other are the least)"
        }
    }

    /** The highlight is on exactly as many things as it should be: one. */
    fun highlight(stage: Stage, highlights: Int = 1): List<String> {
        val on = stage.things().filter { it.highlighted }
        return if (on.size == highlights) emptyList() else listOf("the highlight is on " + on.size + " things, not on " + highlights + (if (on.isEmpty()) "" else ": " + on.joinToString { "'" + it.name.take(40) + "'" }))
    }

    /** Nothing that can be pressed is without words: neither shown nor described. */
    fun unnamed(stage: Stage, within: Thing? = null): List<String> =
        things(stage, within).filter { it.pressable && it.words.isBlank() && it.described.isBlank() }.map { "something that can be pressed at " + it.bounds.box() + " says nothing" }
}
