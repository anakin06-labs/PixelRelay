package io.github.anakin06labs.pixelrelay.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState

/*
 * The controller map (PR-SCREEN-7): one for the whole app. D-pad or left stick moves the highlight, A presses what it
 * is on and B goes back; those three are Android's own. The others are named here, and each does the same thing on
 * every page: a page says what, for the buttons it has a control for, and the control shows the button's letter.
 */

/** The controller's buttons that have a control of their own, with the letter the control shows. */
enum class PadKey(val letter: String, /** Round on the controller, and so on the screen: the four face buttons. */ val round: Boolean) {
    /** The tab to the left. */
    LB("LB", false),
    /** The tab to the right. */
    RB("RB", false),
    /** The other order of the games. */
    L2("L2", false),
    /** The bottom card's button, from anywhere on the page. */
    X("X", true),
    /** Search. */
    Y("Y", true),
    /** Switches the view. */
    SELECT("SEL", false),
    /** Inside an emulator: its settings. */
    START("ST", false),
    /** Back one level. Android's own Back: named for the letter on the Back piece. */
    B("B", true),
}

object Pad {
    /** The button a key of the controller is, or null for one the app leaves to Android (the D-pad, A and B). */
    fun of(keyCode: Int): PadKey? = when (keyCode) {
        android.view.KeyEvent.KEYCODE_BUTTON_L1 -> PadKey.LB
        android.view.KeyEvent.KEYCODE_BUTTON_R1 -> PadKey.RB
        android.view.KeyEvent.KEYCODE_BUTTON_L2 -> PadKey.L2
        android.view.KeyEvent.KEYCODE_BUTTON_X -> PadKey.X
        android.view.KeyEvent.KEYCODE_BUTTON_Y -> PadKey.Y
        android.view.KeyEvent.KEYCODE_BUTTON_SELECT -> PadKey.SELECT
        android.view.KeyEvent.KEYCODE_BUTTON_START -> PadKey.START
        else -> null
    }

    /** True inside the app's own frame. Setup has none, and there Android's own meaning of a button stands. */
    val framed: Boolean get() = says.lastOrNull()?.second ?: false
    private val says = mutableListOf<Pair<Any, Boolean>>()

    /**
     * [who] says whether it is the app's frame; the newest word stands. Each takes back its own word alone: when the app is
     * opened again over itself, the screen that goes is put away after the new one has said its word, and must not take it along.
     */
    fun frame(who: Any, framed: Boolean) { unframe(who); says += who to framed }
    fun unframe(who: Any) { says.removeAll { it.first === who } }

    /** What each button does on the page that is shown: the newest said last. A page that goes takes its own away. */
    private val does = mutableMapOf<PadKey, MutableList<() -> Unit>>()

    fun give(key: PadKey, act: () -> Unit) { does.getOrPut(key) { mutableListOf() }.add(act) }
    fun take(key: PadKey, act: () -> Unit) { does[key]?.remove(act) }

    /** Presses [key]. A button with nothing to do on this page does nothing: it never does another button's work. */
    fun press(key: PadKey): Boolean = does[key]?.lastOrNull()?.let { it(); true } ?: false

    /** For checks only. */
    internal fun clear() { does.clear(); says.clear() }
}

/** What [key] does on this page, while the page is the one shown and [enabled]. */
@Composable
fun OnPad(key: PadKey, enabled: Boolean = true, act: () -> Unit) {
    val now = rememberUpdatedState(act)
    val shown = LocalShown.current
    DisposableEffect(key, shown && enabled) {
        val mine: () -> Unit = { now.value() }
        if (shown && enabled) Pad.give(key, mine)
        onDispose { Pad.take(key, mine) }
    }
}
