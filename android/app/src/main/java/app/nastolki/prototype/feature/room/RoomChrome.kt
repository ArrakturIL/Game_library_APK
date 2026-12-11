package app.nastolki.prototype.feature.room

import app.nastolki.prototype.ui.roomPlace
import app.nastolki.prototype.ui.RoomArt
import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.calmIvory
import app.nastolki.prototype.ui.medalInk
import app.nastolki.prototype.ui.roomCaption
import app.nastolki.prototype.ui.roomHand
import app.nastolki.prototype.ui.roomTitle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.R

internal fun gameWord(count: Int) = when {
    count % 100 in 11..14 -> "игр"
    count % 10 == 1 -> "игра"
    count % 10 in 2..4 -> "игры"
    else -> "игр"
}

@Composable
internal fun RoomHeader(layout: RoomLayout, count: Int, shelfName: String, enabled: Boolean, views: () -> Unit, refresh: () -> Unit) {
    val u = layout.unit
    for (x in listOf(119f, 260f, 352f)) Canvas(Modifier.roomPlace(layout.rect(x, 0f, 10f, if (x == 352f) 27f else 18f))) {
        val pen = size.width * .18f
        drawRoundRect(Color(0xFFC2914C), Offset(size.width * .21f, size.height * .25f),
            androidx.compose.ui.geometry.Size(size.width * .61f, size.width * 1.03f),
            CornerRadius(size.width * .27f), style = Stroke(pen))
        drawLine(Color(0xFFE4B96A), Offset(size.width * .51f, 0f), Offset(size.width * .51f, size.height * .38f), pen, StrokeCap.Round)
    }
    Box(Modifier.roomPlace(layout.plaque).semantics { contentDescription = "Полки: $shelfName" }
        .clickable(role = Role.Button, enabled = enabled, onClick = views), contentAlignment = Alignment.Center) {
        RoomArt(R.drawable.room_plaque, Modifier.matchParentSize(), ContentScale.Fit)
        Text(shelfName, Modifier.padding(start = (30 * u).dp, end = (40 * u).dp),
            style = roomTitle.copy(fontSize = (28 * u).sp), maxLines = 2)
        Box(Modifier.align(Alignment.CenterEnd).offset(x = (6 * u).dp).size((38 * u).dp), contentAlignment = Alignment.Center) {
            RoomArt(R.drawable.room_roundbtn, Modifier.matchParentSize())
            RoomGlyph("down", Modifier.size((18 * u).dp))
        }
    }
    Box(Modifier.roomPlace(layout.medal).semantics { contentDescription = "Игр в библиотеке: $count. Нажми, чтобы обновить" }
        .clickable(role = Role.Button, enabled = enabled, onClick = refresh), contentAlignment = Alignment.Center) {
        RoomArt(R.drawable.room_medal, Modifier.matchParentSize())
        Text(count.toString(), style = roomCaption.copy(fontSize = (15 * u).sp, color = medalInk, shadow = null))
    }
    Box(Modifier.roomPlace(layout.medalCaption), contentAlignment = Alignment.TopCenter) {
        Text(gameWord(count), style = roomCaption.copy(fontSize = (10 * u).sp, color = Color(0xFFD9B77A)))
    }
}

@Composable
internal fun RoomBottom(layout: RoomLayout, enabled: Boolean, index: () -> Unit, add: () -> Unit, search: () -> Unit, profile: () -> Unit) {
    val u = layout.unit
    Row(Modifier.roomPlace(layout.tools), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom) {
        RoomNavControl("Картотека", "drawer", u, enabled, index)
        RoomNavControl("Добавить", "add", u, enabled, add)
        Box(Modifier.padding(bottom = (14 * u).dp).width((176 * u).dp).height((59 * u).dp)
            .clickable(role = Role.Button, enabled = enabled, onClick = search), contentAlignment = Alignment.Center) {
            RoomArt(R.drawable.room_redbtn, Modifier.matchParentSize(), ContentScale.FillBounds)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((8 * u).dp)) {
                RoomGlyph("search", Modifier.size((20 * u).dp), calmIvory)
                Text("Найти", style = roomCaption.copy(fontSize = (21 * u).sp, fontFamily = roomHand))
            }
        }
        RoomNavControl("Профиль", "profile", u, enabled, profile)
    }
}

@Composable
internal fun RoomNavControl(label: String, glyph: String, unit: Float, enabled: Boolean = true, action: () -> Unit) {
    Column(Modifier.width((62 * unit).dp).clickable(role = Role.Button, enabled = enabled, onClick = action),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size((if (glyph == "drawer") 62 * unit else 54 * unit).dp, (if (glyph == "drawer") 49 * unit else 54 * unit).dp),
            contentAlignment = Alignment.Center) {
            RoomArt(if (glyph == "drawer") R.drawable.room_drawer else R.drawable.room_roundbtn, Modifier.matchParentSize())
            if (glyph == "die") RoomArt(R.drawable.room_die, Modifier.size((30 * unit).dp))
            else if (glyph != "drawer") RoomGlyph(glyph, Modifier.size((22 * unit).dp))
        }
        Text(label, Modifier.padding(top = (2 * unit).dp), style = roomCaption.copy(
            color = Color(0xFFF6D58E), fontFamily = roomHand, fontSize = (12 * unit).sp), maxLines = 1)
    }
}

@Composable
internal fun RoomGlyph(glyph: String, modifier: Modifier = Modifier, ink: Color = Color(0xFFF6D58E)) {
    Canvas(modifier) {
        val u = size.width / 24f
        val pen = (if (glyph == "down") 3f else if (glyph == "profile") 2.2f else if (glyph == "search") 2.6f else 2.4f) * u
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(ink, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), pen, StrokeCap.Round)
        fun path(block: Path.() -> Unit) = drawPath(Path().apply(block), ink, style = Stroke(pen, cap = StrokeCap.Round, join = StrokeJoin.Round))
        when (glyph) {
            "add" -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
            "down" -> path { moveTo(6*u,9*u); lineTo(12*u,15*u); lineTo(18*u,9*u) }
            "search" -> { drawCircle(ink, 6.5f*u, Offset(11*u,11*u), style = Stroke(pen)); line(20f,20f,16f,16f) }
            "profile" -> {
                drawCircle(ink, 4*u, Offset(12*u,8*u), style = Stroke(pen))
                path { moveTo(4.5f*u,20*u); cubicTo(6*u,16*u,9.5f*u,15*u,12*u,15*u); cubicTo(14.5f*u,15*u,18*u,16*u,19.5f*u,20*u) }
            }
            "back" -> path { moveTo(9*u,14*u); lineTo(4*u,9*u); lineTo(9*u,4*u); moveTo(4*u,9*u); lineTo(14*u,9*u); cubicTo(22*u,9*u,22*u,21*u,14*u,21*u); lineTo(11*u,21*u) }
            "edit" -> path { moveTo(4*u,20*u); lineTo(8*u,20*u); lineTo(19*u,9*u); lineTo(15*u,5*u); lineTo(4*u,16*u); close(); moveTo(13.5f*u,6.5f*u); lineTo(17.5f*u,10.5f*u) }
            "heart" -> path { moveTo(12*u,20*u); cubicTo(8*u,17*u,4.5f*u,14*u,4.5f*u,10*u); cubicTo(4.5f*u,6*u,9*u,4*u,12*u,7.6f*u); cubicTo(15*u,4*u,19.5f*u,6*u,19.5f*u,10*u); cubicTo(19.5f*u,14*u,16*u,17*u,12*u,20*u); close() }
            "die" -> Unit
            "case" -> path { moveTo(10*u,7*u); lineTo(5*u,12*u); lineTo(10*u,17*u); moveTo(17*u,7*u); lineTo(12*u,12*u); lineTo(17*u,17*u) }
        }
    }
}

@Composable
internal fun RoomCaseEdge(layout: RoomLayout, enabled: Boolean, open: () -> Unit) {
    val shape = RoundedCornerShape(topStart = 11.dp, bottomStart = 11.dp)
    Box(Modifier.roomPlace(layout.caseEdge).clip(shape).background(Brush.horizontalGradient(
        .0f to Color(0xFF6E4414), .18f to Color(0xFFB9852F), .42f to Color(0xFFF3D58A),
        .62f to Color(0xFFD7A646), 1f to Color(0xFF8E5E1C)))
        .semantics { contentDescription = "Инструментарий" }.clickable(role = Role.Button, enabled = enabled, onClick = open),
        contentAlignment = Alignment.Center) {
        for (edge in listOf(Alignment.TopCenter, Alignment.BottomCenter)) Canvas(Modifier.align(edge).padding(6.dp).size(5.dp)) {
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF1C4), Color(0xFFB8863A), Color(0xFF5C3A10))))
        }
        RoomGlyph("case", Modifier.size(16.dp), ink = Color(0xFF42250F))
    }
}
