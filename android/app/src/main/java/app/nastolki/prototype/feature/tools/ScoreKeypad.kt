package app.nastolki.prototype.feature.tools

import app.nastolki.prototype.ui.relief.Token
import app.nastolki.prototype.ui.relief.token
import app.nastolki.prototype.ui.relief.ReliefLight
import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt
import app.nastolki.prototype.ui.paperPress
import app.nastolki.prototype.ui.Feel
import app.nastolki.prototype.ui.feel
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.window.Dialog
import app.nastolki.prototype.ui.rememberSheetPassage
import androidx.compose.ui.window.DialogProperties
import app.nastolki.prototype.R

/** PWA .keypad: dark leather sheet from the bottom, round brass-rimmed keys, «Готово» and «Дальше →». */
@Composable
internal fun ScoreKeypad(label: String, initial: String, close: (String) -> Unit, next: (String) -> Unit) {
    val view = androidx.compose.ui.platform.LocalView.current
    var value by remember(label) { mutableStateOf(initial) }
    Dialog(onDismissRequest = { close(value) }, properties = DialogProperties(usePlatformDefaultWidth = false)) { ReliefLight {
        Box(Modifier.fillMaxSize().clickable(role = Role.Button, onClickLabel = "Готово") { close(value) },
            contentAlignment = Alignment.BottomCenter) {
            val passage = rememberSheetPassage()
            Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().graphicsLayer { translationY = (1f - passage.eased) * size.height }
                .shadow(18.dp, RoundedCornerShape(18.dp, 18.dp, 0.dp, 0.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF3B1D0B), Color(0xFF24110A))), RoundedCornerShape(18.dp, 18.dp, 0.dp, 0.dp))
                .border(2.dp, Color(0xCCE8BE6E), RoundedCornerShape(18.dp, 18.dp, 0.dp, 0.dp))
                .clickable(enabled = false) {}
                .padding(16.dp, 12.dp, 16.dp, 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    PartyText(label, 15, color = Color(0xFFE9CF98))
                    PartyText(value.ifBlank { "0" }, 30, face = "kurale_regular")
                }
                listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "±", "0", "⌫").chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { key ->
                            Box(Modifier.weight(1f).height(52.dp)
                                .token(Token.KEY, painted = Modifier.shadow(4.dp, CircleShape)
                                    .background(Brush.radialGradient(listOf(Color(0xFF6A3A18), Color(0xFF3A1C08))), CircleShape)
                                    .border(2.dp, Color(0xFFC9963F), CircleShape))
                                .paperPress {
                                    view.feel(Feel.KEY)
                                    value = when (key) {
                                        "⌫" -> value.dropLast(1)
                                        "±" -> if (value.startsWith("-")) value.drop(1) else "-$value"
                                        else -> if (value.length < 9) (if (value == "0") key else value + key) else value
                                    }
                                }, contentAlignment = Alignment.Center) { PartyText(key, 24, face = "kurale_regular") }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).heightIn(min = 44.dp).border(1.dp, Color(0xB3E8BE6E), RoundedCornerShape(8.dp))
                        .paperPress { close(value) }, contentAlignment = Alignment.Center) {
                        PartyText("Готово", 15, color = Color(0xFFF6D58E), face = "pt_serif_bold")
                    }
                    Box(Modifier.weight(1f).heightIn(min = 44.dp).background(Color(0xFF7A4A22), RoundedCornerShape(8.dp))
                        .paperPress { view.feel(Feel.TICK); next(value) }, contentAlignment = Alignment.Center) {
                        PartyText("Дальше →", 15, color = Color(0xFFFFE9BC), face = "pt_serif_bold")
                    }
                }
            }
        }
    } }
}

/** PWA .pad .who: a dashed circle with «+» over «Кто играет?». */
@Composable
internal fun WhoPlays(open: () -> Unit) {
    Column(Modifier.padding(top = 18.dp).paperPress(onClick = open),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                drawCircle(Color(0x998C3A1E), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))))
            }
            PartyText("+", 30, color = Color(0xFF8C3A1E), face = "kurale_regular")
        }
        PartyText("Кто играет?", 20, color = Color(0xFF5A3414))
    }
}

/** PWA .tbar .rb: round brass button with a sign and a hand-written caption under it. */
@Composable
internal fun PartyRoundButton(sign: String, caption: String, click: () -> Unit) {
    Column(Modifier.paperPress(onClick = click), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            ReliefArt(Relief.MEDALLION, Modifier.matchParentSize())
            PartyText(sign, 24, color = Color(0xFFF6D58E))
        }
        PartyText(caption, 13, color = Color(0xFFF6D58E))
    }
}

@Suppress("unused") private val keypadOrigin = Offset.Zero
