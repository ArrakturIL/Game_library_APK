package app.nastolki.prototype.feature.room.home3d

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import app.nastolki.prototype.ui.RoomRect

internal data class HomeHit(
    val rect: RoomRect, val z: Float, val tabletop: String?, val enabled: () -> Boolean, val action: () -> Unit,
)

internal fun Modifier.homePicking(room: HomeRoomState) = pointerInput(room) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!room.shown || room.surface.width < 1f || room.surface.height < 1f) return@awaitEachGesture
        val project = HomeProjection(room.surface.width, room.surface.height)
        val start = HomePoint(down.position.x, down.position.y)
        val hit = room.hits.values.asSequence().filter { it.enabled() && project.pickable(it.rect, room.depth(it.z, it.tabletop), room.tilt, start) }
            .maxByOrNull { room.depth(it.z, it.tabletop) } ?: return@awaitEachGesture
        // Don't consume the down or movement: the LazyColumn, edge swipe and Android accessibility stay native.
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (event.changes.count { it.pressed } > 1 ||
                (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
            if (change.changedToUpIgnoreConsumed()) {
                val end = HomePoint(change.position.x, change.position.y)
                if (room.shown && hit.enabled() && hit in room.hits.values && project.pickable(hit.rect, room.depth(hit.z, hit.tabletop), room.tilt, end)) {
                    change.consume()
                    hit.action()
                }
                break
            }
            if (!change.pressed) break
        }
    }
}

@Composable
internal fun Modifier.homeHit(z: Float, enabled: Boolean, tabletop: String? = null, action: () -> Unit): Modifier {
    val room = LocalHomeRoom.current ?: return this
    val key = remember { Any() }
    val latestAction = rememberUpdatedState(action)
    val latestEnabled = rememberUpdatedState(enabled)
    val hitEnabled = remember { { latestEnabled.value } }
    val hitAction = remember { { latestAction.value() } }
    DisposableEffect(room, key) { onDispose { room.hits.remove(key) } }
    return onGloballyPositioned { coords ->
        val origin = coords.positionInRoot() - room.origin
        room.hits[key] = HomeHit(RoomRect(origin.x, origin.y, coords.size.width.toFloat(), coords.size.height.toFloat()),
            z, tabletop, hitEnabled, hitAction)
    }
}
