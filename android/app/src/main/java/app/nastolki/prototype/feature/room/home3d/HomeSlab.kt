package app.nastolki.prototype.feature.room.home3d

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.ui.RoomRect

/** In front of the table's edge, where the plates with the categories and the expansions hang. */
internal const val SLAB_Z = .56f
private val CORNER = 12.dp

/** The three pieces of a plate as wide as [r]; its ends keep their [corner]. It casts no shadow: along the board that would be a comb. */
internal fun homeSlab(index: Int, r: RoomRect, corner: Float): List<HomeDraw> {
    val end = minOf(corner, r.width / 2f)
    fun piece(name: String, left: Float, width: Float) =
        HomeDraw("Slab_${index}_$name", RoomRect(left, r.top, width, r.height), SLAB_Z, .07f, arrives = true)
    return listOf(piece("Left", r.left, end), piece("Middle", r.left + end, r.width - 2f * end), piece("Right", r.right - end, end))
}

/** The dark plate behind a line of words: a solid one in the 3D room, the drawn one otherwise. */
@Composable
internal fun Modifier.homePlate(index: Int): Modifier {
    val shape = RoundedCornerShape(CORNER)
    val room = LocalHomeRoom.current
    if (room?.shown != true) return background(Color(0xCE251406), shape).border(.6.dp, Color(0xAAA88747), shape)
    val stage = LocalHomeStage.current
    val corner = CORNER.value * LocalDensity.current.density
    val key = remember(index) { Any() }
    DisposableEffect(room, key) { onDispose { room.parts.remove(key) } }
    return onGloballyPositioned {
        val at = room.placeOf(it, stage)
        room.put(key, homeSlab(index, RoomRect(at.x, at.y, it.size.width.toFloat(), it.size.height.toFloat()), corner))
    }
}
