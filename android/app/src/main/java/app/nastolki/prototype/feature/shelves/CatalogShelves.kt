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
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import app.nastolki.prototype.ui.roomKurale
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.ui.boxColors

/** Before its chest has grown (a few frames on first sight), and in tests without a shelf eye: the flat box. */
@Composable
internal fun FlatSpine(game: GameDocument, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val (face, ink) = boxColors(game)
    val copies = LocalShelfMarks.current.copies[game.id]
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
        val dup = copies?.let {
            measurer.measure("×$it", TextStyle(fontFamily = roomKurale, fontSize = (8 * unit).toSp(), lineHeight = (8 * unit).toSp(),
                color = Color(0xFF3A1D06)))
        }
        // The whole spine is painted once into a bitmap: the room redraws on every tilt of the phone, and
        // re-stamping 40 stroked titles each frame made the labels stutter (owner, 18.12).
        val picture = ImageBitmap(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
        CanvasDrawScope().draw(this, layoutDirection, Canvas(picture), size) {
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
            // index.css .box .dup: a little gold tag at the foot of the spine.
            dup?.let { text ->
                val tag = Size(text.size.width + 4 * unit, text.size.height + 2 * unit)
                val at = Offset((w - depth - tag.width) / 2f, h - 2 * unit - tag.height)
                drawRoundRect(Color.Black.copy(alpha = .5f), at + Offset(0f, unit), tag, CornerRadius(3 * unit))
                drawRoundRect(Color(0xE6F6D58E), at, tag, CornerRadius(3 * unit))
                drawText(text, topLeft = at + Offset(2 * unit, unit))
            }
        }
        onDrawBehind { drawImage(picture) }
    })
}

private fun Color.Companion.LerpForPanel(from: Color, to: Color, fraction: Float) =
    androidx.compose.ui.graphics.lerp(from, to, fraction)
