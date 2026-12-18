package app.nastolki.prototype.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

@Composable
internal fun FittedSceneText(
    text: String,
    style: TextStyle,
    start: Float,
    minimum: Float,
    unit: Float,
    modifier: Modifier = Modifier,
    wrap: Boolean = false,
    lineHeight: Float? = null,
    /** One line while it fits at this size or larger; past that, two lines (needs a bounded height). */
    twoLinesBelow: Float? = null,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        fun at(size: Float): TextStyle = (if (twoLinesBelow != null) style.copy(lineBreak = LineBreak.Heading) else style).copy(
            fontSize = with(density) { (size * unit).dp.toSp() },
            lineHeight = if (lineHeight == null) style.lineHeight else with(density) { (size * unit * lineHeight).dp.toSp() },
        )
        fun fits(size: Float, lines: Int) = measurer.measure(text, at(size), softWrap = lines > 1, maxLines = lines,
            constraints = Constraints(maxWidth = width)).let { !it.hasVisualOverflow && (lines == 1 || it.size.height <= height) }
        var lines = if (wrap) Int.MAX_VALUE else 1
        var font = fitSceneFont(start, minimum) { fits(it, lines) }
        if (twoLinesBelow != null && !wrap && (font < twoLinesBelow || !fits(font, 1))) {
            lines = 2
            font = fitSceneFont(twoLinesBelow, minimum) { fits(it, 2) }
        }
        Text(text, style = at(font), maxLines = lines, softWrap = lines > 1, overflow = TextOverflow.Ellipsis)
    }
}
