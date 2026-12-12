package app.nastolki.prototype.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Things you take from the room answer the finger: while pressed they come up toward you by [lift] and grow a
 * little, on a soft spring, and settle back when let go. For spines, filter objects and catalogue cards; buttons
 * stay still (owner: no nodding buttons).
 */
internal fun Modifier.liftOnPress(source: MutableInteractionSource, lift: Dp = 3.dp, grow: Float = .04f): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val k by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = .55f, stiffness = 700f), label = "lift")
    graphicsLayer {
        translationY = -lift.toPx() * k
        scaleX = 1f + grow * k; scaleY = scaleX
        shadowElevation = 6.dp.toPx() * k
    }
}
