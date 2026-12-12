package app.nastolki.prototype.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Leather buttons (owner chose variant В, 12.12): a stitched leather pad in a brass rim, pressed in when held.
 * [DARK] is the main action, [LIGHT] the secondary one, [RED] the dangerous one, [ARMED] the red one asking for
 * a second tap. Labels: gold Marck Script on dark and red leather, ink on light leather ([leatherInk]).
 */
internal enum class Leather(val top: Color, val mid: Color, val low: Color, val stitch: Color, val ink: Color) {
    DARK(Color(0xFF9A5A2C), Color(0xFF6B3716), Color(0xFF4A230B), Color(0x8CF0C882), Color(0xFFF2CF78)),
    LIGHT(Color(0xFFE9C58D), Color(0xFFC9955A), Color(0xFF9B6A35), Color(0x735A320F), Color(0xFF4A2A0C)),
    RED(Color(0xFFB2392A), Color(0xFF7A160C), Color(0xFF4E0B05), Color(0x8CF0C882), Color(0xFFFFE2B0)),
    ARMED(Color(0xFFD8553A), Color(0xFF9A2412), Color(0xFF5E0E06), Color(0xB3FFE0A0), Color(0xFFFFF1CF)),
}

internal fun leatherInk(kind: Leather) = kind.ink

/** The pad: shadow, brass rim, leather with grain, stitching; [press] 0..1 pushes it in. */
internal fun DrawScope.leatherPad(kind: Leather, radius: Dp, press: Float, glow: Boolean = false) {
    val r = radius.toPx()
    if (glow) drawRoundRect(Color(0x80FFC864), Offset(-4.dp.toPx(), -4.dp.toPx()),
        Size(size.width + 8.dp.toPx(), size.height + 8.dp.toPx()), CornerRadius(r + 4.dp.toPx()))
    // Sewn onto the page, not standing on it: a soft shadow hugging the edge, a little deeper below.
    val drop = (1f - press) * 2.dp.toPx()
    for (i in 4 downTo 1) {
        val g = i * 1.2f.dp.toPx()
        drawRoundRect(Color(0x142A1005), Offset(-g * .6f, drop + g * .4f - g * .6f), Size(size.width + g * 1.2f, size.height + g * 1.2f),
            CornerRadius(r + g))
    }
    // Brass rim: dark edge, polished band, dark inner edge.
    drawRoundRect(Color(0xFF2A1205), size = size, cornerRadius = CornerRadius(r))
    val b1 = 1.5f.dp.toPx(); val b2 = 3.5f.dp.toPx(); val b3 = 4.5f.dp.toPx()
    inset(b1) { drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE3A3), Color(0xFFC99640), Color(0xFF8A5A1C))), it, CornerRadius(r - b1)) }
    inset(b2) { drawRoundRect(Color(0xFF3A1D07), it, CornerRadius(r - b2)) }
    inset(b3) { inner ->
        val cr = CornerRadius(r - b3)
        drawRoundRect(Brush.radialGradient(listOf(kind.top, kind.mid, kind.low), Offset(size.width / 2, 0f),
            maxOf(size.width, size.height) * .9f), inner, cr)
        drawRoundRect(grainBrush, inner, cr, alpha = .22f)
        // Light from above on the upper edge, shade along the bottom; pressed in, the shade wins.
        drawRoundRect(Brush.verticalGradient(listOf(Color(0x40FFDDB0), Color.Transparent, Color(0x66000000)),
            startY = b3, endY = size.height - b3), inner, cr)
        if (press > 0f) drawRoundRect(Color.Black.copy(alpha = .28f * press), inner, cr)
        val st = 4.5f.dp.toPx()
        drawRoundRect(kind.stitch, Offset(st, st), Size(inner.width - 2 * st, inner.height - 2 * st), CornerRadius(maxOf(1f, r - b3 - st)),
            style = Stroke(1.4f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 2.6f.dp.toPx()))))
    }
}

private fun DrawScope.inset(by: Float, block: DrawScope.(Size) -> Unit) {
    translate(by, by) { block(Size(size.width - 2 * by, size.height - 2 * by)) }
}

private fun DrawScope.drawRoundRect(brush: Brush, s: Size, cr: CornerRadius) = drawRoundRect(brush, Offset.Zero, s, cr)
private fun DrawScope.drawRoundRect(color: Color, s: Size, cr: CornerRadius) = drawRoundRect(color, Offset.Zero, s, cr)
private fun DrawScope.drawRoundRect(brush: Brush, s: Size, cr: CornerRadius, alpha: Float) = drawRoundRect(brush, Offset.Zero, s, cr, alpha = alpha)

/** Leather grain: a small tile of soft speckles, painted once. */
private val grainBrush: ShaderBrush by lazy {
    val n = 96
    val rnd = java.util.Random(11)
    val px = IntArray(n * n) {
        val v = rnd.nextFloat()
        val a = if (v > .82f) ((v - .82f) / .18f * 60).toInt() else 0
        val dark = rnd.nextBoolean()
        (a shl 24) or (if (dark) 0x1A0A02 else 0xFFE6C0)
    }
    val bmp = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    ShaderBrush(ImageShader(bmp.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

/** A leather button box: draws the pad under [content], sinks while held. */
@Composable
internal fun LeatherBox(
    kind: Leather, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    radius: Dp = 12.dp, minHeight: Dp = 50.dp, glow: Boolean = false, role: Role = Role.Button,
    content: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed && enabled) 1f else 0f, spring(.6f, 1400f), label = "leather")
    Box(
        modifier.alpha(if (enabled) 1f else .5f).padding(vertical = 2.dp)
            .graphicsLayer { translationY = press * 1.5f * density; scaleX = 1f - press * .01f; scaleY = 1f - press * .01f }
            .drawBehind { leatherPad(kind, radius, press, glow) }
            .clickable(source, null, enabled = enabled, role = role, onClick = onClick)
            .heightIn(min = minHeight).padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center, content = content,
    )
}

