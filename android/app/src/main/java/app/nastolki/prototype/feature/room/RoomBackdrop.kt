package app.nastolki.prototype.feature.room

import app.nastolki.prototype.feature.room.home3d.HomeRoomSurface
import app.nastolki.prototype.feature.room.home3d.LocalHomeRoom
import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.R
import app.nastolki.prototype.ui.RoomArt

@Composable
internal fun RoomBackdrop(
    contentPadding: PaddingValues,
    flight: State<Float>,
    tilt: State<Offset>,
    stageModifier: Modifier,
    homeEnabled: Boolean,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize().clipToBounds().background(Color(0xFF1B1009))) {
        RoomArt(
            R.drawable.room_room,
            Modifier.matchParentSize().graphicsLayer {
                scaleX = 1f + flight.value.coerceIn(0f, 1f) * .08f; scaleY = scaleX
                // Depth by layers: the far wall drifts most, the cabinet less, the table toward you the other way.
                translationX = tilt.value.x * 11.dp.toPx(); translationY = tilt.value.y * 6.dp.toPx()
            },
            ContentScale.FillHeight,
        )
        HomeRoomSurface(tilt, homeEnabled) {
            // Only the flat cabinet must be cut at the stage; over the 3D one the same dimming goes under the status bar.
            val room = LocalHomeRoom.current
            BoxWithConstraints(Modifier.padding(contentPadding).consumeWindowInsets(contentPadding)
                .graphicsLayer { clip = room?.shown != true }.then(stageModifier), content = content)
        }
    }
}

internal class RoomEffects(context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(1)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val slide = pool.load(context, R.raw.case_slide, 1)
    fun close() { pool.play(slide, .27f, .27f, 1, 0, 1f) }
    fun release() = pool.release()
}

internal class RoomSideShelves(context: Context) {
    private val data = context.getSharedPreferences("room_side_shelves", Context.MODE_PRIVATE)
    fun favoriteIds() = data.getString("favorites", "").orEmpty().split('|').filter(String::isNotBlank)
    fun toggleFavorite(id: String) {
        val list = favoriteIds()
        val next = if (id in list) list - id else (listOf(id) + list).take(4)
        data.edit().putString("favorites", next.joinToString("|")).apply()
    }
    fun opened(id: String) {
        val count = data.getInt("seen:$id", 0)
        data.edit().putInt("seen:$id", (count + 1).coerceAtMost(100_000)).apply()
    }
    fun frequentIds(ids: Set<String>) = ids.map { it to data.getInt("seen:$it", 0) }.filter { it.second > 0 }
        .sortedWith(compareByDescending<Pair<String,Int>> { it.second }.thenBy { it.first }).take(4).map { it.first }
}
