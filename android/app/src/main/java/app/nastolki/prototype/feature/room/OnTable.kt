package app.nastolki.prototype.feature.room

import app.nastolki.prototype.ui.RoomIcon

import app.nastolki.prototype.ui.roomPlace
import app.nastolki.prototype.ui.RoomArt
import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomRect
import app.nastolki.prototype.ui.goldText
import app.nastolki.prototype.ui.medalInk
import app.nastolki.prototype.ui.roomCaption
import app.nastolki.prototype.ui.roomHand
import app.nastolki.prototype.ui.roomKurale
import app.nastolki.prototype.ui.roomTitle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.FastOutSlowInEasing
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.R
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GameFields
import app.nastolki.prototype.feature.card.LocalCover
import app.nastolki.prototype.feature.shelves.Spine
import app.nastolki.prototype.feature.shelves.boxInk

/**
 * The box leaving the shelf (the approved film, game-box-v3): first the spine is pulled out and tips toward
 * the viewer, keeping its own proportions; then, mid-flight, the lying box takes over and drops onto the felt
 * from a turned, smaller pose (PWA @keyframes drop). Neither picture is ever stretched into the other's frame.
 */
@Composable
internal fun FlyingBox(game: GameDocument, source: RoomRect, target: RoomRect, progress: Float) {
    val p = progress.coerceIn(0f, 1f)
    val pull = (p / .30f).coerceIn(0f, 1f)
    val swap = ((p - .26f) / .22f).coerceIn(0f, 1f)
    val fly = ((p - .22f) / .78f).coerceIn(0f, 1f)
    val blank = game.fields().coverUrl.isBlank()
    val arc = sin(PI * fly).toFloat()
    // Where the box is along its path: from just in front of the shelf to the felt, rising over the arc.
    val sx = source.centerX
    val sy = source.centerY - pull * source.height * .18f
    val cx = sx + (target.centerX - sx) * fly
    val cy = sy + (target.centerY - sy) * fly - arc * target.height * .55f
    if (swap < 1f) {
        val grow = 1f + pull * .14f + fly * .5f
        Box(Modifier.roomPlace(source.copy(left = cx - source.width / 2, top = cy - source.height / 2)).graphicsLayer {
            alpha = 1f - swap
            scaleX = grow; scaleY = grow
            rotationX = -22f * pull
            rotationZ = -10f * fly
            cameraDistance = 18 * density
        }) { Spine(game, Modifier.matchParentSize()) }
    }
    if (swap > 0f) {
        val settle = FastOutSlowInEasing.transform(fly)
        val size = .55f + .45f * settle
        Box(Modifier.roomPlace(target.copy(left = cx - target.width / 2, top = cy - target.height / 2)).graphicsLayer {
            alpha = swap
            scaleX = size; scaleY = size
            rotationZ = if (blank) -9f * (1f - settle) else -30f + 22f * settle
            rotationX = if (blank) 0f else 43f * settle
            cameraDistance = 24 * density
        }) { LyingBox(game, blank) }
    }
}

@Composable
private fun LyingBox(game: GameDocument, blank: Boolean) {
    val (face, ink) = boxInk(game.id)
    val frame = RoundedCornerShape(3.dp)
    val cover = game.fields().coverUrl
    Box(Modifier.fillMaxSize()) {
        if (blank) {
            BoxWithConstraints(Modifier.matchParentSize()) {
                RoomArt(R.drawable.room_box_blank, Modifier.matchParentSize(), ContentScale.FillBounds)
                Box(Modifier.offset(maxWidth * .25f, maxHeight * (55f/186f))
                    .size(maxWidth * .55f, maxHeight * (36f/186f)).graphicsLayer { rotationZ = -5f },
                    contentAlignment = Alignment.Center) {
                    Text(game.title, Modifier.fillMaxWidth(.88f),
                        style = roomCaption.copy(fontFamily = roomKurale, color = Color(0xFF5A2C0C), fontSize = 17.sp, shadow = null),
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            Box(
                Modifier.matchParentSize().shadow(10.dp, frame)
                    .clip(frame)
                    .background(Brush.verticalGradient(listOf(face, androidx.compose.ui.graphics.lerp(face, Color.Black, .47f)))),
            ) {
                Box(
                    Modifier.fillMaxWidth().fillMaxHeight(.93f).clip(frame).background(face)
                        .border(1.dp, Color(0xAA150D07), frame),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        cover.isNotBlank() -> LocalCover(cover, Modifier.matchParentSize())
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
internal fun TableStats(game: GameDocument, layout: RoomLayout) {
    val f = game.fields()
    val u = layout.unit
    val mid = layout.selectedMid
    val complexity = f.complexity.toDoubleOrNull()
    val level = when { complexity == null -> "сложность"; complexity < 2.2 -> "лёгкая\nсложность"; complexity < 3.4 -> "средняя\nсложность"; else -> "сложная\nсложность" }
    val stats = listOf(
        Triple(R.drawable.room_meeple, rangeValue(f.minPlayers, f.maxPlayers) ?: "–", "игроков"),
        Triple(R.drawable.room_hourglass, rangeValue(f.minMinutes, f.maxMinutes) ?: "–", "минут"),
        Triple(R.drawable.room_weight, complexity?.let { String.format(java.util.Locale.ROOT, "%.1f", it).replace('.', ',') } ?: "–", level),
        Triple(R.drawable.room_tile, f.minAge.takeIf { it.isNotBlank() }?.let { "$it+" } ?: "–", "возраст"),
    )
    stats.forEachIndexed { i, (art, number, label) ->
        val right = i >= 2
        val y = (if (i % 2 == 0) 365f else 460f) + mid
        Row(Modifier.roomPlace(layout.rect(if (right) 289f else 11f, y, 91f, 65f)),
            horizontalArrangement = Arrangement.spacedBy((4 * u).dp), verticalAlignment = Alignment.Top) {
            if (!right) RoomArt(art, Modifier.size((39 * u).dp, (45 * u).dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size((44 * u).dp), contentAlignment = Alignment.Center) {
                    RoomArt(R.drawable.room_medal, Modifier.matchParentSize())
                    Text(number, style = roomCaption.copy(color = medalInk, fontSize = ((if (number.length > 5) 10f else 14f) * u).sp, shadow = null))
                }
                Text(label, style = roomCaption.copy(fontFamily = roomHand, color = goldText, fontSize = (11.5f * u).sp, lineHeight = (12f * u).sp))
            }
            if (right) RoomArt(art, Modifier.size((39 * u).dp, (45 * u).dp))
        }
    }
    if (f.categories.isNotBlank()) Box(Modifier.roomPlace(layout.rect(30f, 548f + mid, 330f, 42f)), contentAlignment = Alignment.Center) {
        Row(Modifier.background(Color(0xCE251406), RoundedCornerShape(12.dp))
            .border(.6.dp, Color(0xAAA88747), RoundedCornerShape(12.dp)).padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RoomArt(R.drawable.room_cards, Modifier.size((32 * u).dp, (36 * u).dp))
            Text(f.categories.split(',').joinToString(" · ") { it.trim() },
                style = roomCaption.copy(fontFamily = roomHand, fontSize = (17 * u).sp, color = goldText),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun TableAction(label: String, icon: String, modifier: Modifier, onClick: () -> Unit, active: Boolean = false) {
    Box(modifier.semantics { contentDescription = label }.clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        RoomArt(R.drawable.room_roundbtn, Modifier.matchParentSize())
        // GameOnTable.tsx: pencil 20, heart 22; a favourite heart is filled red with a light rim.
        if (icon == "heart") RoomIcon(RoomIcon.HEART, if (active) Color(0xFFFFD9A0) else Color(0xFFF6D58E), Modifier.size(22.dp),
            fill = if (active) Color(0xFFD8402C) else null)
        else RoomGlyph(icon, Modifier.size(20.dp))
    }
}

internal fun GameFields.playedLabel() = if (played == "yes") "Уже играли" else "Отметить сыгранной"
