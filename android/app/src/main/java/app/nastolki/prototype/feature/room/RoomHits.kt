package app.nastolki.prototype.feature.room

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.Sfx
import app.nastolki.prototype.ui.paperPress
import app.nastolki.prototype.ui.roomCaption
import app.nastolki.prototype.ui.roomPlace
import app.nastolki.prototype.ui.roomTap

/** App.tsx #hits: «Подходит <b>N</b> игр» under the table, with the brass «сбросить» when filters are on. */
@Composable
internal fun RoomHits(layout: RoomLayout, count: Int, canReset: Boolean, enabled: Boolean, onReset: () -> Unit) {
    val u = layout.unit
    Row(Modifier.roomPlace(layout.hits), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text(buildAnnotatedString {
            append("Подходит ")
            withStyle(SpanStyle(color = Color(0xFFFFD47A))) { append("$count") }
            append(" ${gameWord(count)}")
        }, style = roomCaption.copy(fontSize = (13.5f * u).sp))
        if (canReset) BrassReset(u, enabled, onReset, Modifier.padding(start = (8 * u).dp))
    }
}

/**
 * index.css #hits .reset: a small brass pill, gradient #F2D08A→#C9973F, 1px #8A5A1E rim, light inner edge on top,
 * a 2px dark drop under it, dark bold letters 12px. It used to be a 34dp leather button squeezed into the 27px
 * line, and its letters were cut in half (owner, 17.12).
 */
@Composable
private fun BrassReset(u: Float, enabled: Boolean, onReset: () -> Unit, modifier: Modifier) {
    val tap = roomTap(Sfx.CLICK, .16f, 1.05f)
    val shape = RoundedCornerShape((14 * u).dp)
    Box(
        modifier
            .paperPress(enabled, label = "Сбросить фильтры") { tap(); onReset() }
            .drawBehind {
                val r = CornerRadius(14 * u * density)
                drawRoundRect(Color(0x7346230A), Offset(0f, 2 * u * density), size, r)
            }
            .background(Brush.verticalGradient(listOf(Color(0xFFF2D08A), Color(0xFFC9973F))), shape)
            .drawBehind {
                drawLine(Color(0xCCFFF5D2), Offset(6 * u * density, 1.2f * density), Offset(size.width - 6 * u * density, 1.2f * density), density)
            }
            .border(1.dp, Color(0xFF8A5A1E), shape)
            .padding(horizontal = (10 * u).dp, vertical = (2 * u).dp),
    ) {
        Text("сбросить", style = roomCaption.copy(color = Color(0xFF3A1D06), fontSize = (12 * u).sp,
            fontWeight = FontWeight.Bold, shadow = null))
    }
}
