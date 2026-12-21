package app.nastolki.prototype.feature.room

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.ui.roomCaption

/** The note over a shelf without games. */
@Composable
internal fun EmptyShelves(unit: Float) {
    val radius = RoundedCornerShape((10 * unit).dp)
    val text = roomCaption.copy(color = Color(0xFFF2E3C2), fontSize = (14 * unit).sp,
        lineHeight = (18.2f * unit).sp, textAlign = TextAlign.Center)
    Column(
        Modifier.widthIn(max = (195 * unit).dp)
            .shadow((6 * unit).dp, radius)
            .background(Color(0xBF140A04), radius)
            .border(unit.dp, Color(0x73E8BE6E), radius)
            .padding(horizontal = (14 * unit).dp, vertical = (13 * unit).dp),
        verticalArrangement = Arrangement.spacedBy((3 * unit).dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Полки пока пусты.", style = text)
        Text("Нажми «Добавить», чтобы поставить первую игру.", style = text)
    }
}
