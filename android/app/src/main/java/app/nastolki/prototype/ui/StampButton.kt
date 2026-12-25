package app.nastolki.prototype.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

/**
 * Buttons follow the surface they sit on (owner, 16.12): on paper they are ink stamps (variant Б),
 * leather stays only in the party journal. A screen in leather provides `true` here.
 */
internal val LocalLeatherButtons = compositionLocalOf { false }

/** Low stamps for a place that has no room for usual ones: the library cards in the profile's pockets. */
internal val LocalTightStamps = compositionLocalOf { false }

/** Stamp inks: [RED] main action, [BLUE] secondary, [DANGER] destructive, [ARMED] destructive asking again. */
internal enum class Stamp(val ink: Color, val heavy: Boolean = false, val tint: Float = 0f) {
    RED(Color(0xFF9A1F14)), BLUE(Color(0xFF2C3D6E)), DANGER(Color(0xFF7A0E0A), heavy = true), ARMED(Color(0xFFB0170C), heavy = true, tint = .14f),
    /** A chosen chip: red ink, the field faintly inked. */
    PICKED(Color(0xFF9A1F14), tint = .12f), FAINT(Color(0xB32C3D6E)),
}

internal fun stampOf(kind: Leather) = when (kind) {
    Leather.DARK -> Stamp.RED
    Leather.RED -> Stamp.DANGER
    Leather.ARMED -> Stamp.ARMED
    else -> Stamp.BLUE
}

/**
 * An ink stamp pressed into paper: a frame with an inner rule, uppercase Kurale letters, a slight tilt and worn ink
 * (paper shows through in specks). Pressing pushes the stamp down and darkens the ink.
 */
@Composable
internal fun StampButton(
    label: String, kind: Stamp, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    textSize: Float = 18f, minHeight: Dp = 50.dp, role: Role = Role.Button, caps: Boolean = true, selected: Boolean? = null,
) {
    val tight = LocalTightStamps.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed && enabled) 1f else 0f, spring(.6f, 1400f), label = "stamp")
    // Stable tilt and wear per label, so a button does not change between frames.
    val seed = label.hashCode()
    val tilt = remember(seed) { ((seed and 0xFF) / 255f - .5f) * 3.2f }
    val specks = remember(seed) {
        val r = Random(seed)
        List(90) { Triple(r.nextFloat(), r.nextFloat(), .5f + r.nextFloat() * 1.4f) }
    }
    val ink = kind.ink
    Box(
        modifier.alpha(if (enabled) 1f else .45f).padding(vertical = if (tight) 0.dp else 3.dp)
            .graphicsLayer {
                rotationZ = tilt
                translationY = press * 1.5f * density
                scaleX = 1f - press * .02f; scaleY = scaleX
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                val w = (if (tight) 1.8.dp else 2.4.dp).toPx() * if (kind.heavy) 1.35f else 1f
                val r = 4.dp.toPx()
                if (kind.tint > 0f) drawRoundRect(ink.copy(alpha = kind.tint), cornerRadius = CornerRadius(r))
                drawRoundRect(ink, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(r), Stroke(w))
                val gap = 4.5.dp.toPx()
                val thin = 1.1.dp.toPx()
                drawRoundRect(ink, Offset(gap, gap), Size(size.width - 2 * gap, size.height - 2 * gap), CornerRadius(r * .6f), Stroke(thin))
                drawContent()
                // Worn ink: paper shows through in small specks; a firmer press leaves fewer.
                // Small chips get finer, fewer specks, or the letters wear away.
                val dot = 1.dp.toPx() * (1f - press * .5f) * (textSize / 18f).coerceAtMost(1f) * if (caps && !tight) 1f else .55f
                (if (caps && label.length > 2 && !tight) specks else specks.take(35)).forEach { (x, y, s) -> drawCircle(Color.Black, dot * s, Offset(x * this.size.width, y * this.size.height), blendMode = BlendMode.DstOut) }
            }
            .then(if (selected == null) Modifier.clickable(source, null, enabled = enabled, role = role, onClick = onClick)
                else Modifier.toggleable(selected, source, null, enabled, Role.Checkbox) { onClick() })
            .heightIn(min = if (tight) 28.dp else minHeight).padding(horizontal = if (label.length <= 2) 6.dp else if (tight) 7.dp else if (caps) 16.dp else 11.dp,
                vertical = if (tight) 5.dp else if (caps) 9.dp else 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Read aloud and found by tests as written, shown in stamp capitals.
        // Two stamps stand side by side: at a larger phone font «ЗАГРУЗИТЬ» broke in the middle of the word.
        FontScaleAtMost(1.1f) {
            Text(if (caps) label.uppercase() else label, Modifier.clearAndSetSemantics { text = AnnotatedString(label) }, textAlign = TextAlign.Center, style = paperInk.copy(
                fontFamily = roomKurale, fontSize = (textSize * if (label.length <= 2) 1.9f else if (tight) .8f else 1f).sp, lineHeight = (textSize * 1.2f).sp, letterSpacing = (textSize * .09f).sp,
                color = if (press > .5f) ink.copy(red = ink.red * .8f, green = ink.green * .8f, blue = ink.blue * .8f) else ink,
                textAlign = TextAlign.Center,
            ))
        }
    }
}

/** Buttons in the room itself (wood and felt) keep leather. */
@Composable
internal fun RoomLeather(content: @Composable () -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(LocalLeatherButtons provides true, content = content)
