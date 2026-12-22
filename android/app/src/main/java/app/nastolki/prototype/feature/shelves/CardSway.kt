package app.nastolki.prototype.feature.shelves

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The cards stand in the drawer on their lower edge: pulled past, they lean back against the pull and swing upright again. */
internal class CardSway(private val scope: CoroutineScope) : NestedScrollConnection {
    private val lean = Animatable(0f)
    val angle: Float get() = lean.value

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (consumed.y != 0f) push(consumed.y)
        return Offset.Zero
    }

    /** The spring starts anew from where the cards are, so it runs only while there is something to settle. */
    private fun push(way: Float) {
        val to = (lean.value + way * GIVE).coerceIn(-MOST, MOST)
        scope.launch {
            lean.snapTo(to)
            lean.animateTo(0f, spring(dampingRatio = .45f, stiffness = 210f, visibilityThreshold = .02f))
        }
    }

    private companion object {
        /** Degrees for a pixel of scrolling in one frame. */
        const val GIVE = .035f
        const val MOST = 11f
    }
}

@Composable
internal fun rememberCardSway(): CardSway {
    val scope = rememberCoroutineScope()
    return remember { CardSway(scope) }
}

internal fun Modifier.tipped(sway: CardSway): Modifier = graphicsLayer {
    transformOrigin = TransformOrigin(.5f, 1f)
    cameraDistance = 14f
    rotationX = sway.angle
}
