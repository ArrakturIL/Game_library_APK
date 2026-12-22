package app.nastolki.prototype.feature.room.home3d

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import app.nastolki.prototype.ui.RoomRect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The front of the card drawer: how thick the board is and how far its face stands out into the room. */
internal const val DRAWER_THICK = .15f
internal const val DRAWER_FACE = .47f
/** How far the drawer comes out, in room units: a little less than twice its width. */
private const val DRAWER_WAY = 1.0f
/** The sheet with the cards opens over a drawer that is already on its way out. */
private const val SHEET_AFTER_MS = 210L

/** The card drawer pulled out by [pull] of its way: the front comes to the player, the box with the cards follows it. */
internal fun homeDrawer(lens: HomeProjection, front: HomeDraw, pull: Float, surface: RoomRect): List<HomeDraw> {
    if (pull <= .002f) return listOf(front)
    val z = front.z + DRAWER_WAY * pull
    val board = nearer(lens, front.rect, front.z, z, surface)
    val back = front.z - front.depth
    val inside = z - front.depth * .9f
    val box = front.rect.let { it.copy(left = it.left + it.width * .035f, top = it.top + it.height * .05f, width = it.width * .93f, height = it.height * .92f) }
    return listOf(front.copy(rect = board, z = z),
        HomeDraw("DrawerBox", nearer(lens, box, front.z, inside, surface), inside, inside - back, lit = true))
}

/** The same thing in the room at another depth: closer, so larger and further from the middle of the screen. */
private fun nearer(lens: HomeProjection, r: RoomRect, from: Float, to: Float, surface: RoomRect): RoomRect {
    val k = lens.shrink(from, to)
    val x = surface.width / 2f
    val y = surface.height / 2f
    return RoomRect(x + (r.left - x) * k, y + (r.top - y) * k, r.width * k, r.height * k)
}

/** Opens the drawer with the cards, then [show]s them; it slides back once [open] is over. Flat rooms just show them. */
@Composable
internal fun rememberHomeDrawer(open: Boolean, show: () -> Unit): () -> Unit {
    val room = LocalHomeRoom.current ?: return show
    val scope = rememberCoroutineScope()
    val way = remember(room) { Animatable(0f) }
    LaunchedEffect(room, open) {
        // A little bounce when it is shut: wood against wood.
        if (!open && way.value > 0f) { delay(120); way.animateTo(0f, spring(.75f, 170f)) { room.drawer = value.coerceAtLeast(0f) } }
    }
    return {
        if (!room.shown) show() else scope.launch {
            launch { way.animateTo(1f, spring(.72f, 210f)) { room.drawer = value } }
            delay(SHEET_AFTER_MS)
            show()
        }
    }
}
