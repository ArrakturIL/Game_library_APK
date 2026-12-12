package app.nastolki.prototype.ui

import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.runtime.LaunchedEffect

import androidx.compose.runtime.remember

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.nastolki.prototype.R

internal val paperBrown = Color(0xFF3B2410)
internal val paperInk = roomCaption.copy(color = paperBrown, fontFamily = roomSerif, shadow = null, textAlign = TextAlign.Start)

@Composable
internal fun RoomPaper(
    title: String, close: () -> Unit, compact: Boolean = false, content: @Composable BoxScope.() -> Unit,
) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.Center) {
            val u = maxWidth.value / 390f
            val paddingY = minOf(54 * u, maxHeight.value * .075f).dp
            // The sheet is laid on the table: it slides up from the edge and settles from a slight turn.
            val laid = remember { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(Unit) { laid.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .78f, stiffness = 260f)) }
            Box(
                Modifier.padding(horizontal = (16 * u).dp, vertical = if (compact) 16.dp else (27 * u).dp)
                    .fillMaxWidth().fillMaxHeight(if (compact) .70f else 1f)
                    .graphicsLayer {
                        val k = laid.value
                        translationY = (1f - k) * size.height * .35f
                        rotationZ = (1f - k) * -3.5f
                        alpha = k.coerceIn(0f, 1f)
                    },
            ) {
                RoomArt(R.drawable.room_panel, Modifier.matchParentSize(), ContentScale.FillBounds)
                RoomCloseButton(close, Modifier.align(Alignment.TopEnd)
                    .offset(x = (2 * u).dp, y = (-4 * u).dp).size((44 * u).dp))
                Column(Modifier.fillMaxSize().padding(horizontal = (38 * u).dp, vertical = paddingY),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, Modifier.padding(bottom = (10 * u).dp), style = roomTitle.copy(
                        color = Color(0xFF26140A), fontSize = (30 * u).sp, shadow = Shadow(Color(0xCC26140A), Offset.Zero, 1f)), maxLines = 2)
                    Box(Modifier.fillMaxSize(), content = content)
                }
            }
        }
    }
}

/**
 * A choice in a sheet (PWA .choice) dressed as a game plate: parchment card in a thin brass rim with a lip
 * under it, a brass knob «›» on the right, and it sinks when pressed. The chosen one glows gold.
 */
@Composable
internal fun ArtChoice(title: String, hint: String, selected: Boolean = false, onClick: () -> Unit) {
    val tap = roomTap(Sfx.CARD, .3f)
    val shape = RoundedCornerShape(10.dp)
    val rim = if (selected) listOf(Color(0xFFFFE19A), Color(0xFFB07A2A)) else listOf(Color(0xFFE8C27A), Color(0xFF8A5A1E))
    Row(
        Modifier.fillMaxWidth().padding(bottom = 3.dp)
            .drawBehind {
                val r = CornerRadius(10.dp.toPx())
                if (selected) drawRoundRect(Color(0x66FFC864), Offset(-3.dp.toPx(), -3.dp.toPx()),
                    androidx.compose.ui.geometry.Size(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()), CornerRadius(13.dp.toPx()))
                drawRoundRect(Color(0x8C3A1C08), Offset(0f, 3.dp.toPx()), size, r)
            }
            .paperPress { tap(); onClick() }
            .background(Brush.verticalGradient(if (selected) listOf(Color(0xFFFFF1CC), Color(0xFFF1D79C))
                else listOf(Color(0xFFFFF6E0), Color(0xFFEFD9A8))), shape)
            .border(1.5.dp, Brush.verticalGradient(rim), shape)
            .drawBehind {
                // light catching the top inner edge, a thin dark line along the bottom: the plate has thickness
                drawLine(Color(0xCCFFFFFF), Offset(10.dp.toPx(), 2.5f.dp.toPx()), Offset(size.width - 10.dp.toPx(), 2.5f.dp.toPx()), 1.dp.toPx())
                drawLine(Color(0x337A4A22), Offset(10.dp.toPx(), size.height - 2.5f.dp.toPx()), Offset(size.width - 10.dp.toPx(), size.height - 2.5f.dp.toPx()), 1.dp.toPx())
            }
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = paperInk.copy(fontFamily = roomHandTitle, fontSize = 21.sp, lineHeight = 25.sp, color = Color(0xFF26140A),
                shadow = Shadow(Color(0x9926140A), blurRadius = .5f)))
            if (hint.isNotEmpty()) Text(hint, style = paperInk.copy(fontSize = 12.5.sp, lineHeight = 16.sp, color = Color(0xFF6A4020)))
        }
        BrassKnob(Modifier.padding(start = 8.dp))
    }
}

/** Small round brass knob with an engraved chevron: the «open» mark on choice plates. */
@Composable
private fun BrassKnob(modifier: Modifier) {
    Box(modifier.size(28.dp).drawBehind {
        drawCircle(Color(0x664A2A10), radius = size.minDimension / 2, center = center.copy(y = center.y + 1.5f.dp.toPx()))
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE6A8), Color(0xFFD9A54E), Color(0xFF8A5A1E)),
            center = Offset(size.width * .38f, size.height * .32f), radius = size.minDimension * .75f), radius = size.minDimension / 2)
        drawCircle(Color(0xFF6E4414), radius = size.minDimension / 2, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
    }, contentAlignment = Alignment.Center) {
        Text("›", style = paperInk.copy(fontFamily = roomKurale, fontSize = 20.sp, lineHeight = 20.sp, color = Color(0xFF3B1E06),
            textAlign = TextAlign.Center, shadow = Shadow(Color(0xE6FFF3CD), Offset(0f, 1.2f), 0f)), modifier = Modifier.offset(x = 1.dp, y = (-1).dp))
    }
}

@Composable
internal fun ArtChoices(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)

/** PWA .group: small caps heading above a group of choices. */
@Composable
internal fun PaperGroup(label: String, modifier: Modifier = Modifier) {
    Text(label.uppercase(), modifier.padding(top = 6.dp, bottom = 0.dp), style = paperInk.copy(
        fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = .72.sp, color = Color(0xFF7A4A22)))
}

/**
 * Brass button on paper (PWA .pf-btn, .pf-link): gold gradient, engraved hand-written label (dark letter with a
 * light edge below), a 2 px lip under it. [link] is the rounder, smaller .pf-link; [red] its red lacquer variant.
 */
@Composable
internal fun PaperButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    link: Boolean = false, red: Boolean = false, ghost: Boolean = false, sure: Boolean = false, small: Boolean = false, compact: Boolean = false) {
    val tap = roomTap(Sfx.CLICK, .16f, 1.15f)
    val radius = if (link) 14.dp else 8.dp
    val shape = RoundedCornerShape(radius)
    val fill = when {
        sure -> listOf(Color(0xFFD0502F), Color(0xFF8A2412))
        red -> listOf(Color(0xFFB0412A), Color(0xFF7A1E10))
        ghost -> listOf(Color(0x99FFF8E6), Color(0x99FFF8E6))
        link -> listOf(Color(0xFFF2D08A), Color(0xFFC9973F))
        else -> listOf(Color(0xFFE8C27A), Color(0xFFB98A3E))
    }
    val ink = when { sure -> Color(0xFFFFF1CF); red -> Color(0xFFFFE3A3); ghost -> Color(0xFF6A4020); else -> Color(0xFF3B1E06) }
    val dark = red || sure
    Box(
        modifier.alpha(if (enabled) 1f else .45f).padding(bottom = 2.dp)
            .drawBehind {
                // .pf-link.sure: a soft warm ring around the armed (second-tap) button.
                if (sure) drawRoundRect(Color(0x80FFAA78), Offset(-2.dp.toPx(), -2.dp.toPx()),
                    androidx.compose.ui.geometry.Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()), CornerRadius(radius.toPx() + 2.dp.toPx()))
                drawRoundRect(if (dark) Color(0x80280A05) else Color(0x80462310), Offset(0f, 2.dp.toPx()), size, CornerRadius(radius.toPx()))
            }
            .paperPress(enabled) { tap(); onClick() }
            .background(Brush.verticalGradient(fill), shape)
            .border(1.dp, if (dark) Color(0xFF4A0E06) else if (link) Color(0xFF8A5A1E) else Color(0xFF7A4A22), shape)
            .drawBehind { if (!ghost && !sure) drawLine(Color(if (red) 0x80FFBE96 else 0xB3FFF5D2), Offset(radius.toPx() * .6f, 1.5f), Offset(size.width - radius.toPx() * .6f, 1.5f), 1.2f) }
            .heightIn(min = if (small) 28.dp else if (link || compact) 36.dp else 44.dp)
            .padding(horizontal = if (small) 10.dp else if (link) 12.dp else 8.dp, vertical = if (small) 2.dp else if (link) 5.dp else 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, textAlign = TextAlign.Center, style = paperInk.copy(fontFamily = roomHand, fontSize = if (small) 13.sp else if (link) 14.5.sp else 15.5.sp,
            fontWeight = FontWeight.Bold,
            color = ink, textAlign = TextAlign.Center,
            shadow = if (dark || ghost) null else Shadow(Color(0xE6FFF3CD), Offset(0f, 1.5f), 0f)))
    }
}

/** PWA .btn on sheets: brown leather button with ivory bold label; [ghost] = outlined (.btn.ghost). */
@Composable
internal fun PaperBrownButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    ghost: Boolean = false) {
    val tap = roomTap(Sfx.CLICK, .16f, .95f)
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier.alpha(if (enabled) 1f else .5f).padding(vertical = 4.dp)
            .drawBehind { if (!ghost) drawRoundRect(Color(0xFF3E220C), Offset(0f, 2.5f.dp.toPx()), size, CornerRadius(8.dp.toPx())) }
            .paperPress(enabled) { tap(); onClick() }
            .then(if (ghost) Modifier.background(Color(0x66FFF8E6), shape).border(1.dp, Color(0x997A4A22), shape)
                else Modifier.background(Brush.verticalGradient(listOf(Color(0xFF8E5A2A), Color(0xFF6E401A))), shape)
                    .border(1.dp, Color(0xFF4A2A10), shape)
                    .drawBehind { drawLine(Color(0x66FFD9A0), Offset(8.dp.toPx(), 1.5f), Offset(size.width - 8.dp.toPx(), 1.5f), 1.2f) })
            .heightIn(min = 44.dp).padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = paperInk.copy(fontFamily = roomHand, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            color = if (ghost) Color(0xFF7A4A22) else Color(0xFFFFE9BC), textAlign = TextAlign.Center))
    }
}

/** PWA .save: the red lacquered plate, 230×52, Kurale 18 with a dark drop under the letters. */
@Composable
internal fun PaperSave(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val tap = roomTap(Sfx.TOKEN, .3f, kind = Feel.CONFIRM)
    Box(
        modifier.padding(top = 10.dp).size(230.dp, 52.dp).alpha(if (enabled) 1f else .7f)
            .paperPress(enabled) { tap(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        RoomArt(R.drawable.room_redbtn, Modifier.matchParentSize(), ContentScale.FillBounds)
        Text(label, style = TextStyle(fontFamily = roomKurale, fontSize = 18.sp, color = Color(0xFFFFF1CF),
            shadow = Shadow(Color(0xFF4A0E04), Offset(0f, 4f), 0f)))
    }
}
