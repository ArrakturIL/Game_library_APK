package app.nastolki.prototype.feature.shelves

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.ui.boxColors

@Composable
internal fun Spine(game: GameDocument, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val (face, ink) = boxColors(game)
    Spacer(modifier.drawWithCache {
        val w = size.width
        val h = size.height
        val depth = w * .11f
        val bevel = h * .075f
        val unit = h / 64f
        // The title sits on the front face only: not on the dark side face (it pushed titles right) nor the lid bevel.
        val area = Rect(unit * .6f, bevel + unit * .5f, w - depth - unit * .6f, h * .74f - unit * .8f)
        val label = if (h >= 12.dp.toPx() && w >= 12.dp.toPx())
            spineLabel(measurer, this, game.title, ink, unit, area.height, area.width) else null
        onDrawBehind {
            drawPath(
                Path().apply { moveTo(0f, bevel); lineTo(depth, 0f); lineTo(w, 0f); lineTo(w - depth, bevel); close() },
                Color.LerpForPanel(face, Color.White, .2f),
            )
            drawRect(
                Brush.horizontalGradient(listOf(face, face, Color.LerpForPanel(face, Color.Black, .25f))),
                Offset(0f, bevel), Size(w - depth, h - bevel),
            )
            drawRect(Color.LerpForPanel(face, Color.Black, .4f), Offset(w - depth, bevel), Size(depth, h - bevel))
            drawLine(Color.Black.copy(alpha = .43f), Offset(0f, h * .74f), Offset(w, h * .74f), 1.dp.toPx())
            label?.let { drawSpineLabel(it, area, unit) }
        }
    })
}

private fun Color.Companion.LerpForPanel(from: Color, to: Color, fraction: Float) =
    androidx.compose.ui.graphics.lerp(from, to, fraction)
