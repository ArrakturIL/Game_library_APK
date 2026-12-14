package app.nastolki.prototype.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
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
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        fun at(size: Float): TextStyle = style.copy(
            fontSize = with(density) { (size * unit).dp.toSp() },
            lineHeight = if (lineHeight == null) style.lineHeight else with(density) { (size * unit * lineHeight).dp.toSp() },
        )
        val lines = if (wrap) Int.MAX_VALUE else 1
        val font = fitSceneFont(start, minimum) { size ->
            val result = measurer.measure(text, at(size), softWrap = wrap, maxLines = lines,
                constraints = Constraints(maxWidth = width))
            !result.hasVisualOverflow && (!wrap || result.size.height <= height)
        }
        Text(text, style = at(font), maxLines = lines, softWrap = wrap, overflow = TextOverflow.Clip)
    }
}
