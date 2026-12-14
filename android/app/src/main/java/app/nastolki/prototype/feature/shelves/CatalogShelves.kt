package app.nastolki.prototype.feature.shelves

import app.nastolki.prototype.ui.boxColors
import app.nastolki.prototype.data.catalog.GameDocument
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.style.TextAlign
import app.nastolki.prototype.ui.fitSceneFont
import app.nastolki.prototype.ui.spineFontSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.ui.roomSerif

@Composable
internal fun Spine(game: GameDocument, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val start = remember(game.title) { spineFontSize(game.title) }
    val (face, ink) = boxColors(game)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val depth = w * .11f
        val bevel = h * .075f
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
        if (h >= 12.dp.toPx() && w >= 12.dp.toPx()) {
            val unit = h / 64f
            val lineWidth = ((64f - 3f - 17f) * unit).toInt().coerceAtLeast(1)
            val columnWidth = (w - 2 * unit).coerceAtLeast(1f)
            fun measure(font: Float) = measurer.measure(
                AnnotatedString(game.title),
                TextStyle(color = ink, fontFamily = roomSerif, fontWeight = FontWeight.Bold,
                    fontSize = (font * unit).toSp(), lineHeight = (font * unit * 1.05f).toSp(),
                    textAlign = TextAlign.Center),
                constraints = Constraints(maxWidth = lineWidth),
            )
            val text = measure(fitSceneFont(start, 5.5f) { font ->
                val trial = measure(font)
                !trial.hasVisualOverflow && trial.size.height <= columnWidth
            })
            val middle = Offset(w / 2f, (3f + (64f - 3f - 17f) / 2f) * unit)
            rotate(-90f, middle) {
                clipRect(middle.x - lineWidth / 2f, middle.y - columnWidth / 2f,
                    middle.x + lineWidth / 2f, middle.y + columnWidth / 2f) {
                    drawText(text, topLeft = Offset(middle.x - text.size.width / 2f, middle.y - text.size.height / 2f))
                }
            }
        }
    }
}

private fun Color.Companion.LerpForPanel(from: Color, to: Color, fraction: Float) =
    androidx.compose.ui.graphics.lerp(from, to, fraction)
