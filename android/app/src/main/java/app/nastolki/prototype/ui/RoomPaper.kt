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
import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt
import app.nastolki.prototype.ui.relief.ReliefLight

internal val paperBrown = Color(0xFF3B2410)
internal val paperInk = roomCaption.copy(color = paperBrown, fontFamily = roomSerif, shadow = null, textAlign = TextAlign.Start)

@Composable
internal fun RoomPaper(
    title: String, close: () -> Unit, compact: Boolean = false, content: @Composable BoxScope.() -> Unit,
) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { ReliefLight {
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
                ReliefArt(Relief.PANEL, Modifier.matchParentSize())
                RoomCloseButton(close, Modifier.align(Alignment.TopEnd)
                    .offset(x = (2 * u).dp, y = (-4 * u).dp).size((44 * u).dp))
                Column(Modifier.fillMaxSize().padding(horizontal = (38 * u).dp, vertical = paddingY),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    // Kept clear of the carved corners (owner, 16.12: «Импорт через ИИ» ran under them): shrinks to fit one line.
                    // A fixed band, so a shrunk title stays centred and the text below starts under the corners' curls.
                    Box(Modifier.fillMaxWidth().height((48 * u).dp).padding(horizontal = (44 * u).dp), contentAlignment = Alignment.Center) {
                        FittedSceneText(title, roomTitle.copy(color = Color(0xFF26140A), textAlign = TextAlign.Center,
                            shadow = Shadow(Color(0xCC26140A), Offset.Zero, 1f)), 30f, 20f, u)
                    }
                    Spacer(Modifier.height((8 * u).dp))
                    Box(Modifier.fillMaxSize(), content = content)
                }
            }
        }
    } }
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
 * Button on paper: an ink stamp (owner, 16.12, variant Б); leather only where [LocalLeatherButtons] is set (journal). Was leather (variant В, 12.12): the main action is dark leather with gold letters,
 * [link] is the light leather secondary button, [red] the dangerous one, [sure] the red one waiting for the second
 * tap; [ghost] a quieter light pad. [small] and [compact] only change the size.
 */
@Composable
internal fun PaperButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    link: Boolean = false, red: Boolean = false, ghost: Boolean = false, sure: Boolean = false, small: Boolean = false, compact: Boolean = false) {
    val tap = roomTap(Sfx.CLICK, .16f, 1.05f)
    val kind = when { sure -> Leather.ARMED; red -> Leather.RED; link || ghost -> Leather.LIGHT; else -> Leather.DARK }
    if (!LocalLeatherButtons.current) return StampButton(label, stampOf(kind), { tap(); onClick() }, modifier, enabled,
        if (small) 14f else if (compact) 16f else 17f, if (small) 36.dp else if (link || compact) 46.dp else 52.dp)
    LeatherBox(kind, { tap(); onClick() }, modifier, enabled, radius = if (small) 9.dp else 12.dp,
        minHeight = if (small) 34.dp else if (link || compact) 44.dp else 52.dp, glow = sure) {
        LeatherLabel(label, kind, if (small) 16f else if (compact) 18f else if (link) 20f else 22f)
    }
}

@Composable
internal fun LeatherLabel(label: String, kind: Leather, size: Float) {
    val light = kind == Leather.LIGHT
    Text(label, textAlign = TextAlign.Center, style = paperInk.copy(fontFamily = roomHandTitle, fontSize = size.sp, lineHeight = (size * 1.2f).sp,
        color = leatherInk(kind), textAlign = TextAlign.Center,
        shadow = if (light) Shadow(Color(0x99FFF0C8), Offset(0f, 1.2f), 0f) else Shadow(Color(0xFF1D0A02), Offset(0f, -1.2f), 0f)))
}

/** PWA .btn on sheets: an ink stamp on paper, dark leather in the journal; [ghost] (.btn.ghost) is the light leather one. */
@Composable
internal fun PaperBrownButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    ghost: Boolean = false) {
    val tap = roomTap(Sfx.CLICK, .16f, .95f)
    val kind = if (ghost) Leather.LIGHT else Leather.DARK
    if (!LocalLeatherButtons.current) return StampButton(label, stampOf(kind), { tap(); onClick() }, modifier.padding(top = 2.dp), enabled, 17f, 50.dp)
    LeatherBox(kind, { tap(); onClick() }, modifier.padding(top = 2.dp), enabled, minHeight = 48.dp) { LeatherLabel(label, kind, 19f) }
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
        ReliefArt(Relief.LACQUER, Modifier.matchParentSize())
        Text(label, style = TextStyle(fontFamily = roomKurale, fontSize = 18.sp, color = Color(0xFFFFF1CF),
            shadow = Shadow(Color(0xFF4A0E04), Offset(0f, 4f), 0f)))
    }
}
