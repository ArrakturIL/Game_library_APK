package app.nastolki.prototype.room

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.R
import app.nastolki.prototype.catalog.GameDocument
import app.nastolki.prototype.catalog.GameFields
import app.nastolki.prototype.catalog.LocalCover
import app.nastolki.prototype.catalog.Spine
import app.nastolki.prototype.catalog.boxInk

@Composable
internal fun FlyingBox(game: GameDocument, position: RoomRect, progress: Float) {
    val p = progress.coerceIn(0f, 1f)
    val lid = ((p - .12f) / .40f).coerceIn(0f, 1f)
    val (face, ink) = boxInk(game.id)
    val frame = RoundedCornerShape(3.dp)
    val cover = game.fields().coverUrl
    val sampleCover = demoCover(game.id)
    Box(Modifier.roomPlace(position).graphicsLayer {
        rotationZ = -6f * p
        rotationX = 23f * p
        cameraDistance = 24 * density
    }) {
        if (lid < 1f) Spine(game, Modifier.matchParentSize().alpha(1f - lid))
        if (lid > 0f) {
            Box(
                Modifier.matchParentSize().alpha(lid).shadow((10f * p).dp, frame)
                    .clip(frame)
                    .background(Brush.verticalGradient(listOf(face, androidx.compose.ui.graphics.lerp(face, Color.Black, .47f)))),
            ) {
                Box(
                    Modifier.fillMaxWidth().fillMaxHeight(.93f).clip(frame).background(face)
                        .border(1.dp, Color(0xAA150D07), frame),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        sampleCover != null -> Image(painterResource(sampleCover), "Обложка игры", Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop)
                        cover.startsWith("data:image/") -> LocalCover(cover, Modifier.matchParentSize())
                        else -> Box(Modifier.fillMaxSize().padding(8.dp).border(1.dp, ink.copy(alpha = .7f), frame).padding(9.dp),
                            contentAlignment = Alignment.Center) {
                            Text(game.title, color = ink, style = roomTitle.copy(fontSize = 17.sp, shadow = null),
                                maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color(0x20FFEAC2), Color.Transparent, Color(0x220B0604)))))
                }
            }
        }
    }
}

private fun rangeValue(a: String, b: String): String? = when {
    a == b -> a.ifBlank { null }
    a.isBlank() -> "до $b"
    b.isBlank() -> "от $a"
    else -> "$a–$b"
}

@Composable
internal fun TableStats(game: GameDocument, modifier: Modifier = Modifier) {
    val f = game.fields()
    Row(modifier, horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        rangeValue(f.minPlayers, f.maxPlayers)?.let { Stat(R.drawable.room_meeple, it, "Игроки", Modifier.weight(1f)) }
        rangeValue(f.minMinutes, f.maxMinutes)?.let { Stat(R.drawable.room_hourglass, it, "Минуты", Modifier.weight(1f)) }
        f.minAge.takeIf(String::isNotBlank)?.let { Stat(R.drawable.room_meeple_blank, "$it+", "Возраст", Modifier.weight(1f), ageMark = true) }
        f.complexity.takeIf(String::isNotBlank)?.let { Stat(R.drawable.room_weight, it.replace('.', ','), "Сложность", Modifier.weight(1f)) }
    }
}

@Composable
private fun Stat(art: Int, value: String, label: String, modifier: Modifier, ageMark: Boolean = false) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (ageMark) AgeArt(Modifier.size(26.dp)) else RoomArt(art, Modifier.size(26.dp))
            Text(value, style = roomCaption.copy(color = goldText, fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(label, style = roomCaption.copy(fontSize = 12.sp), maxLines = 1)
    }
}

internal fun GameFields.playedLabel() = if (played == "yes") "Уже играли" else "Отметить сыгранной"
