package app.nastolki.prototype.feature.room.home3d

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import app.nastolki.prototype.ui.RoomRect

/** The part of the room that a Compose layer enlarges when a game is opened. */
internal class HomeStage {
    internal var inner: LayoutCoordinates? = null
    internal var origin = Offset.Zero

    /** Where [coords] would stand on the screen with the layer at rest. */
    fun atRest(coords: LayoutCoordinates): Offset {
        val from = inner?.takeIf { it.isAttached } ?: return coords.positionInRoot()
        return origin + from.localPositionOf(coords, Offset.Zero)
    }
}

internal val LocalHomeStage = compositionLocalOf<HomeStage?> { null }

/**
 * A full-size box moved by [layer]. The 3D scene moves the cabinet by itself ([HomeMove]), so whatever registers
 * artwork inside must measure it without this layer; otherwise the move is applied twice and the shelves fly away.
 */
@Composable
internal fun HomeStageBox(layer: GraphicsLayerScope.() -> Unit, content: @Composable BoxScope.() -> Unit) {
    val stage = remember { HomeStage() }
    CompositionLocalProvider(LocalHomeStage provides stage) {
        Box(Modifier.fillMaxSize().onPlaced { stage.origin = it.positionInRoot() }.graphicsLayer(layer)
            .onPlaced { stage.inner = it }, content = content)
    }
}

/** Artwork's place on the 3D surface, whatever layer it is drawn in. */
internal fun HomeRoomState.placeOf(coords: LayoutCoordinates, stage: HomeStage?): Offset =
    (stage?.atRest(coords) ?: coords.positionInRoot()) - origin

/** Fill the whole 3D surface from inside the padded stage: also what lies under the system bars. */
internal fun Modifier.homeWholeSurface(room: HomeRoomState?, stageOrigin: Offset): Modifier {
    if (room?.shown != true) return this
    return layout { measurable, constraints ->
        val top = (stageOrigin.y - room.origin.y).toInt().coerceAtLeast(0)
        val height = maxOf(room.surface.height.toInt(), constraints.maxHeight)
        val placed = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
        layout(constraints.maxWidth, constraints.maxHeight) { placed.place(0, -top) }
    }
}

/** A rectangle of the room's stage in dp as pixels of the 3D surface. */
internal fun HomeRoomState.placed(r: RoomRect, px: Float): RoomRect {
    val at = move?.origin ?: HomePoint(0f, 0f)
    return RoomRect(at.x + r.left * px, at.y + r.top * px, r.width * px, r.height * px)
}
