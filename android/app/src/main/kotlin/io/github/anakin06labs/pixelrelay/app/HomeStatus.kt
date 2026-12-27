package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** What Activity says of the saves that moved, for Disko over an emulator (PR-DISKO-1). Home has no status line and no such list: how things stand is on the cards' marks and in the bottom card (PR-SCREEN-2). */
object HomeStatus {
    /** The lines of Activity that say a save or a save state moved: the newest first. */
    private val MOVED = Regex(": (uploaded|newer save downloaded|downloaded|state \\S+ (uploaded|downloaded))$")
    fun moves(entries: List<Pair<Long, String>>, most: Int = 3): List<Pair<Long, String>> = entries.filter { MOVED.containsMatchIn(it.second) }.take(most)
}
