package app.nastolki.prototype.feature.room.home3d

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomRect

/** The façade, dividers and the free space in each recess are separate solids. */
@Composable
internal fun HomeCabinet(layout: RoomLayout) {
    val world = LocalHomeRoom.current ?: return
    val key = remember { Any() }
    val px = LocalDensity.current.density
    DisposableEffect(world, key) { onDispose { world.parts.remove(key) } }
    Spacer(Modifier.fillMaxSize().onGloballyPositioned {
        val offset = it.positionInRoot() - world.origin
        val at = layout.cabinet
        val u = at.width / 390f
        fun rect(x: Float, y: Float, w: Float, h: Float) = RoomRect(
            (at.left + x * u) * px + offset.x, (at.top + y * u) * px + offset.y, w * u * px, h * u * px,
        )
        val columns = listOf(18f to 54f, 80f to 112f, 199f to 112f, 318f to 54f)
        val count = layout.shelfRowsVisible
        val last = 24f + count * 91.93f
        world.put(key, buildList {
            for (row in 0 until count) {
                val y = 24f + row * 91.93f
                columns.forEachIndexed { col, (x, w) ->
                    add(HomeDraw("Cubby_${row * 4 + col}", rect(x, y, w, 91.93f), .12f, .26f, lit = true))
                }
                add(HomeDraw("Beam_${row + 8}", rect(16f, y + 86.93f, 360f, 7f), .150f, .072f, lit = true))
            }
            val uprights = listOf(8f to 10f, 72f to 8f, 192f to 8f, 311f to 8f, 372f to 10f)
            uprights.forEachIndexed { i, (x, w) ->
                add(HomeDraw("Beam_$i", rect(x, 18f, w, last - 12f), .17f, .12f, lit = true))
            }
            add(HomeDraw("Beam_5", rect(4f, 0f, 382f, 24f), .19f, .16f, lit = true))
            add(HomeDraw("Beam_6", rect(6f, last - 7f, 378f, 17f), .19f, .16f, lit = true))
        })
    })
}
