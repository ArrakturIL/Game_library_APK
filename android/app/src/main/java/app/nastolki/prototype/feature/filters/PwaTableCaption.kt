package app.nastolki.prototype.feature.filters

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.ui.roomCaption
import app.nastolki.prototype.ui.roomHand

/** Match the gold Bad Script labels in PWA. Selection pills keep their separate ink treatment. */
@Composable
internal fun PwaTableCaption(text: String, compact: Boolean, unit: Float, modifier: Modifier) {
    val density = LocalDensity.current
    val outline = with(density) { (.5f * unit).dp.toPx() }
    val up = with(density) { unit.dp.toPx() }
    val ink = Color(0xFFFFE0A0)
    val type = roomCaption.copy(
        fontFamily = roomHand,
        fontSize = ((if (compact) 12.5f else 13.5f) * unit).sp,
        color = ink,
        letterSpacing = 0.sp,
        shadow = Shadow(Color.Black.copy(alpha = .85f), Offset(0f, -up)),
    )
    // «сложность» is a hair wider than its slot: unbounded, or it loses its last letter.
    // The slot is a hair lower than the line: without Visible the tails of "у", "р" and "з" are cut off.
    Box(Modifier.wrapContentWidth(unbounded = true).then(modifier)) {
        Text(text, Modifier.clearAndSetSemantics { },
            style = type.copy(shadow = null, drawStyle = Stroke(width = outline)), maxLines = 1, overflow = TextOverflow.Visible)
        Text(text, style = type, maxLines = 1, overflow = TextOverflow.Visible)
    }
}
