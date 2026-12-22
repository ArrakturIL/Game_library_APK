package app.nastolki.prototype.ui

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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.R
import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt

@Composable
internal fun RoomCloseButton(
    close: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Закрыть",
    brass: Boolean = true,
) {
    val tap = roomTap(Sfx.CLICK, .2f, .9f)
    Box(
        modifier.semantics { contentDescription = label }.paperPress { tap(); close() },
        contentAlignment = Alignment.Center,
    ) {
        if (brass) ReliefArt(Relief.MEDALLION, Modifier.matchParentSize())
        // CSS .pclose: the "×" character, 22px, in the page font.
        Text("×", style = TextStyle(fontFamily = roomSerif, fontSize = 22.sp, color = Color(0xFFF6D58E)))
    }
}

@Composable
internal fun PlayedPill(played: Boolean, unit: Float, change: () -> Unit, modifier: Modifier = Modifier,
    /** Where the lacquered plate and what is written on it go in the 3D room. */
    plate: Modifier = Modifier, lettering: Modifier = Modifier,
) {
    val tap = roomTap(Sfx.TOKEN, .32f, kind = Feel.CONFIRM)
    Box(
        modifier.toggleable(played, role = Role.Checkbox, onValueChange = { tap(); change() }),
        contentAlignment = Alignment.Center,
    ) {
        RoomArt(R.drawable.room_redbtn, Modifier.matchParentSize().then(plate), ContentScale.FillBounds)
        Row(lettering, horizontalArrangement = Arrangement.spacedBy((8 * unit).dp), verticalAlignment = Alignment.CenterVertically) {
            val shape = RoundedCornerShape((5 * unit).dp)
            Box(
                Modifier.size((24 * unit).dp).background(Color(0x40000000), shape)
                    .border((2 * unit).dp, Color(0xFFF6D58E), shape),
                contentAlignment = Alignment.Center,
            ) {
                // GameOnTable.tsx #pl2 i: the "✓" character, 16px, Kurale.
                if (played) Text("✓", style = TextStyle(fontFamily = roomKurale, fontSize = (16 * unit).sp, color = Color(0xFFFFE3A3)))
            }
            Text("Уже играли", style = roomCaption.copy(fontFamily = roomHand, color = goldText, fontSize = (14 * unit).sp))
        }
    }
}
