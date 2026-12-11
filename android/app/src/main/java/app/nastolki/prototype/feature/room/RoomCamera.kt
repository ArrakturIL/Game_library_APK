package app.nastolki.prototype.feature.room

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics

@Composable
internal fun RoomCamera(
    showTools: Boolean,
    library: @Composable BoxScope.() -> Unit,
    tools: @Composable BoxScope.() -> Unit,
) {
    val turn by animateFloatAsState(if (showTools) 1f else 0f,
        tween(570, easing = CubicBezierEasing(.37f, 0f, .24f, 1f)), label = "Поворот между столами")
    val moving = turn > .001f && turn < .999f
    Box(Modifier.fillMaxSize().clipToBounds().background(Color(0xFF1B1009))) {
        Box(Modifier.matchParentSize().then(if (showTools) Modifier.clearAndSetSemantics {} else Modifier)
            .graphicsLayer {
                val pose = roomCameraPose(turn, tools = false)
                rotationY = pose.yaw
                translationX = pose.shift * size.width
                scaleX = pose.zoom; scaleY = pose.zoom
                alpha = pose.opacity
                cameraDistance = size.width * 2.8f
            }, content = library)
        if (showTools || turn > .001f) Box(
            Modifier.matchParentSize().then(if (!showTools) Modifier.clearAndSetSemantics {} else Modifier)
                .graphicsLayer {
                    val pose = roomCameraPose(turn, tools = true)
                    rotationY = pose.yaw
                    translationX = pose.shift * size.width
                    scaleX = pose.zoom; scaleY = pose.zoom
                    alpha = pose.opacity
                    cameraDistance = size.width * 2.8f
                }
                // Gives the second room the whole plane for hit testing, including empty felt.
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
            content = tools,
        )
        if (moving) Box(Modifier.matchParentSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        })
    }
}
