package app.nastolki.prototype.room

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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

@Composable
internal fun RoomCloseButton(
    close: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Закрыть",
    brass: Boolean = true,
) {
    Box(
        modifier.semantics { contentDescription = label }.clickable(role = Role.Button, onClick = close),
        contentAlignment = Alignment.Center,
    ) {
        if (brass) RoomArt(R.drawable.room_roundbtn, Modifier.matchParentSize(), ContentScale.FillBounds)
        Canvas(Modifier.size(12.dp)) {
            val color = Color(0xFFF6D58E)
            val pen = 1.8.dp.toPx()
            val start = pen * .5f
            val end = size.minDimension - start
            drawLine(color, Offset(start, start), Offset(end, end), pen, StrokeCap.Round)
            drawLine(color, Offset(end, start), Offset(start, end), pen, StrokeCap.Round)
        }
    }
}

@Composable
internal fun PlayedPill(played: Boolean, unit: Float, change: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.toggleable(played, role = Role.Checkbox, onValueChange = { change() }),
        contentAlignment = Alignment.Center,
    ) {
        RoomArt(R.drawable.room_redbtn, Modifier.matchParentSize(), ContentScale.FillBounds)
        Row(horizontalArrangement = Arrangement.spacedBy((8 * unit).dp), verticalAlignment = Alignment.CenterVertically) {
            val shape = RoundedCornerShape((5 * unit).dp)
            Box(
                Modifier.size((24 * unit).dp).background(Color(0x40000000), shape)
                    .border((2 * unit).dp, Color(0xFFF6D58E), shape),
                contentAlignment = Alignment.Center,
            ) {
                if (played) Canvas(Modifier.size((13 * unit).dp)) {
                    val tick = Path().apply {
                        moveTo(size.width * .12f, size.height * .54f)
                        lineTo(size.width * .38f, size.height * .80f)
                        lineTo(size.width * .88f, size.height * .20f)
                    }
                    drawPath(tick, Color(0xFFFFE3A3), style = Stroke((2 * unit).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            Text("Уже играли", style = roomCaption.copy(fontFamily = roomHand, color = goldText, fontSize = (14 * unit).sp))
        }
    }
}
