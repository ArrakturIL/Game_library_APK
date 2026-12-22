package app.nastolki.prototype.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.R
import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt
import app.nastolki.prototype.ui.relief.ReliefSlice
import app.nastolki.prototype.ui.relief.relief
import app.nastolki.prototype.ui.relief.rememberRelief

/**
 * A choice in a sheet as a wooden plaque with brass corners (owner chose variant А for «Добавить», 12.12): the
 * painted plaque stretched by its middle so the corners stay crisp, a round brass-rimmed medallion with an
 * engraved [icon] on the left, gold title and a pale hint. It sinks and darkens while held; the chosen one glows.
 */
@Composable
internal fun ArtChoice(title: String, hint: String, selected: Boolean = false, icon: String? = null, onClick: () -> Unit) {
    val tap = roomTap(Sfx.CARD, .3f)
    val plaque = ImageBitmap.imageResource(R.drawable.room_plaque)
    val carved = rememberRelief(Relief.PLAQUE)
    val corner = with(LocalDensity.current) { ReliefSlice(Offset(120f, 70f), Offset(30.dp.toPx(), 18.dp.toPx())) }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 1f else 0f, spring(.6f, 1400f), label = "plaque")
    Row(
        Modifier.fillMaxWidth().heightIn(min = 76.dp)
            .graphicsLayer { translationY = press * 2.5f * density; scaleX = 1f - press * .012f; scaleY = 1f - press * .012f }
            .then(if (carved != null) Modifier.glow(selected).relief(carved, corner).held { press } else Modifier.drawBehind {
                if (selected) drawRoundRect(Color(0x80FFC864), Offset(-3.dp.toPx(), 0f), Size(size.width + 6.dp.toPx(), size.height),
                    CornerRadius(14.dp.toPx()))
                drawRoundRect(Color(0x4D000000), Offset(5.dp.toPx(), (4f - 2.5f * press).dp.toPx()),
                    Size(size.width - 10.dp.toPx(), size.height - 5.dp.toPx()), CornerRadius(10.dp.toPx()))
                nineSlice(plaque, 120, 70, 30.dp.toPx(), 18.dp.toPx())
                // Less honey, more walnut: a cool dark glaze over the wood keeps the brass as the only warm accent.
                drawRoundRect(Color(0x4D0E1418), Offset(9.dp.toPx(), 9.dp.toPx()), Size(size.width - 18.dp.toPx(), size.height - 18.dp.toPx()),
                    CornerRadius(6.dp.toPx()))
                if (press > 0f) drawRoundRect(Color.Black.copy(alpha = .22f * press), Offset(6.dp.toPx(), 5.dp.toPx()),
                    Size(size.width - 12.dp.toPx(), size.height - 10.dp.toPx()), CornerRadius(8.dp.toPx()))
            })
            .clickable(source, null, role = Role.Button) { tap(); onClick() }
            .padding(start = 18.dp, end = 28.dp, top = 21.dp, bottom = 25.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Box(Modifier.padding(end = 12.dp).size(50.dp), contentAlignment = Alignment.Center) {
            ReliefArt(Relief.MEDALLION, Modifier.matchParentSize())
            Canvas(Modifier.matchParentSize()) {
                choiceIcon(icon)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = paperInk.copy(fontFamily = roomHandTitle, fontSize = 21.sp, lineHeight = 23.sp, color = Color(0xFFF1E8D2),
                shadow = Shadow(Color(0xFF1D0D03), Offset(0f, -1.5f), 0f)))
            if (hint.isNotEmpty()) Text(hint, style = paperInk.copy(fontSize = 12.5.sp, lineHeight = 15.sp, color = Color(0xFFBDB6A8)))
        }
    }
}

/** The chosen plaque stands in a warm light. */
private fun Modifier.glow(on: Boolean) = if (!on) this else drawBehind {
    drawRoundRect(Color(0x80FFC864), Offset(-3.dp.toPx(), 0f), Size(size.width + 6.dp.toPx(), size.height), CornerRadius(14.dp.toPx()))
}

/** Darker while a finger holds it, as the painted one. */
private fun Modifier.held(press: () -> Float) = drawBehind {
    val k = press()
    if (k > 0f) drawRoundRect(Color.Black.copy(alpha = .22f * k), Offset(6.dp.toPx(), 5.dp.toPx()),
        Size(size.width - 12.dp.toPx(), size.height - 10.dp.toPx()), CornerRadius(8.dp.toPx()))
}

/** The painted plaque a little less saturated, so the sheet is not all honey (owner, 12.12). */
private val calmer = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(.72f) })

/** Draws [img] over the whole area, keeping [sx]×[sy] source pixels of each corner at [dx]×[dy]. */
private fun DrawScope.nineSlice(img: ImageBitmap, sx: Int, sy: Int, dx: Float, dy: Float) {
    val w = img.width; val h = img.height
    val xs = intArrayOf(0, sx, w - sx, w); val ys = intArrayOf(0, sy, h - sy, h)
    val tx = floatArrayOf(0f, dx, size.width - dx, size.width); val ty = floatArrayOf(0f, dy, size.height - dy, size.height)
    for (j in 0..2) for (i in 0..2) {
        drawImage(img, IntOffset(xs[i], ys[j]), IntSize(xs[i + 1] - xs[i], ys[j + 1] - ys[j]),
            IntOffset(tx[i].toInt(), ty[j].toInt()), IntSize((tx[i + 1] - tx[i]).toInt().coerceAtLeast(1), (ty[j + 1] - ty[j]).toInt().coerceAtLeast(1)),
            colorFilter = calmer)
    }
}

/** Engraved gold glyph in the medallion: dark cut, then the gold line a hair higher. */
private fun DrawScope.choiceIcon(key: String) {
    val d = ICONS[key] ?: return
    val path = PathParser().parsePathString(d).toPath()
    val k = size.minDimension * .56f / 24f
    val off = size.minDimension * .22f
    translate(off, off) {
        scale(k, k, Offset.Zero) {
            drawPath(path, Color(0xCC1A0C04), style = Stroke(1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            translate(0f, -.5f) { drawPath(path, Color(0xFFEFE2C2), style = Stroke(1.05f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        }
    }
}

private val ICONS = mapOf(
    "import" to "M12 3l1.8 4.6L18.5 9l-4.7 1.6L12 15l-1.8-4.4L5.5 9l4.7-1.4z M18 15l.8 2 2 .8-2 .8-.8 2-.8-2-2-.8 2-.8z",
    "collection" to "M4 6h16v13H4z M4 10h16 M9 6v13",
    "file" to "M6 3h8l4 4v14H6z M14 3v4h4 M9 12h6 M9 16h6",
    "scan" to "M4 7V4h3 M17 4h3v3 M20 17v3h-3 M7 20H4v-3 M8 8v8 M11 8v8 M13 8v8 M16 8v8",
    "bgg" to "M16.5 10.5a6 6 0 1 1-12 0a6 6 0 1 1 12 0z M15 15l5 5",
    "manual" to "M4 20l1-4L16 5l3 3L8 19z M14 7l3 3",
    "library" to "M5 4h4v16H5z M10 4h4v16h-4z M15 5l3.6-.8 3 15.4-3.6.8z",
    "circle" to "M9 11a3 3 0 1 0 0-6a3 3 0 1 0 0 6z M3 20c0-3.3 2.7-6 6-6s6 2.7 6 6 M17 11a2.5 2.5 0 1 0 0-5 M21 20c0-2.6-1.6-4.8-4-5.6",
    "yes" to "M5 12.5l4.5 4.5L19 7",
    "no" to "M6 6l12 12 M18 6L6 18",
)
