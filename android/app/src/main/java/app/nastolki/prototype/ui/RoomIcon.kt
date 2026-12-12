package app.nastolki.prototype.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser

/**
 * The PWA's inline SVG icons, path for path (src/App.tsx and the scene components). Only these may be drawn;
 * a new icon needs the owner's "yes" (AGENTS.md §9). Circles are written as two arcs.
 */
internal enum class RoomIcon(
    val paths: List<String>,
    val stroke: Float,
    val round: Boolean = true,
    val viewWidth: Float = 24f,
    val viewHeight: Float = 24f,
) {
    /** App.tsx, arrow on the "Мои игры" plaque. */
    DOWN(listOf("M6 9l6 6 6-6"), 3f),
    /** App.tsx, "Добавить". Cap round, join miter as in the PWA. */
    ADD(listOf("M12 5v14M5 12h14"), 2.4f, round = false),
    /** App.tsx, magnifier on "Найти". */
    SEARCH(listOf("M4.5 11a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0", "M20 20l-4-4"), 2.6f, round = false),
    /** App.tsx, "Профиль". */
    PROFILE(listOf("M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0", "M4.5 20c1.5-4 4.5-5 7.5-5s6 1 7.5 5"), 2.2f, round = false),
    /** GameOnTable.tsx, pencil. */
    EDIT(listOf("M4 20h4L19 9l-4-4L4 16z", "M13.5 6.5l4 4"), 2.2f),
    // Arc flags are spelled out ("0 0 1 12", not "0 0112"): Compose's PathParser reads the short form as one
    // number and draws a scribble (owner, 12.12: the heart was broken).
    /** GameOnTable.tsx, heart (filled red when the game is a favourite). */
    HEART(listOf("M12 20s-7.5-4.6-7.5-10A4.3 4.3 0 0 1 12 7.6 4.3 4.3 0 0 1 19.5 10c0 5.4-7.5 10-7.5 10z"), 2f),
    /** GameOnTable.tsx, "На полку". */
    RETURN(listOf("M9 14L4 9l5-5", "M4 9h10a6 6 0 0 1 0 12h-3"), 2.4f),
    /** PlayRoom.tsx, "К полкам". */
    LEFT(listOf("M15 5l-7 7 7 7"), 2.6f),
    /** ProfileSheet.tsx, page arrows. */
    PAGE_NEXT(listOf("M9 5l7 7-7 7"), 2.8f),
    PAGE_BACK(listOf("M15 5l-7 7 7 7"), 2.8f),
    /** App.tsx #casedge, double chevron on the brass pull. */
    CASE(listOf("M6.5 2.5 1.8 8l4.7 5.5M10.6 2.5 5.9 8l4.7 5.5"), 1.6f, viewWidth = 12f, viewHeight = 16f),
}

@Composable
internal fun RoomIcon(
    icon: RoomIcon,
    ink: Color,
    modifier: Modifier = Modifier,
    fill: Color? = null,
    /** Second stroke under the first, shifted by (dx, dy) in SVG units: the PWA's engraved highlight. */
    highlight: Pair<Color, Pair<Float, Float>>? = null,
) {
    val paths = remember(icon) { icon.paths.map { PathParser().parsePathString(it).toPath() } }
    Canvas(modifier) {
        val unit = minOf(size.width / icon.viewWidth, size.height / icon.viewHeight)
        val left = (size.width - icon.viewWidth * unit) / 2f
        val top = (size.height - icon.viewHeight * unit) / 2f
        val pen = Stroke(
            width = icon.stroke,
            cap = StrokeCap.Round,
            join = if (icon.round) StrokeJoin.Round else StrokeJoin.Miter,
        )
        translate(left, top) {
            scale(unit, unit, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                highlight?.let { (color, shift) ->
                    translate(shift.first, shift.second) { paths.forEach { drawPath(it, color, style = pen) } }
                }
                if (fill != null) paths.forEach { drawPath(it, fill, style = Fill) }
                paths.forEach { drawPath(it, ink, style = pen) }
            }
        }
    }
}
