package app.nastolki.prototype.room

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
            Box(
                Modifier.padding(horizontal = (16 * u).dp, vertical = if (compact) 16.dp else (27 * u).dp)
                    .fillMaxWidth().fillMaxHeight(if (compact) .70f else 1f),
            ) {
                RoomArt(R.drawable.room_panel, Modifier.matchParentSize(), ContentScale.FillBounds)
                Box(Modifier.align(Alignment.TopEnd).offset(x = (2 * u).dp, y = (-4 * u).dp).size((44 * u).dp)
                    .semantics { contentDescription = "Закрыть" }.clickable(role = Role.Button, onClick = close),
                    contentAlignment = Alignment.Center) {
                    RoomArt(R.drawable.room_roundbtn, Modifier.matchParentSize(), ContentScale.FillBounds)
                    Text("×", style = roomTitle.copy(color = Color(0xFFF6D58E), fontSize = (22 * u).sp))
                }
                Column(Modifier.fillMaxSize().padding(horizontal = (38 * u).dp, vertical = paddingY),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, Modifier.padding(bottom = (10 * u).dp), style = roomTitle.copy(
                        color = Color(0xFF4A1E08), fontSize = (29 * u).sp, shadow = null), maxLines = 2)
                    Box(Modifier.fillMaxSize(), content = content)
                }
            }
        }
    }
}

@Composable
internal fun ArtChoice(title: String, hint: String, selected: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier.fillMaxWidth().background(Color(0xA0FFFAEC), shape)
            .border(1.dp, if (selected) Color(0xFF9E661E) else Color(0x887A4A22), shape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 11.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, style = paperInk.copy(fontFamily = roomHand, fontSize = 16.sp, lineHeight = 20.sp, color = Color(0xFF4A1E08)))
        if (hint.isNotEmpty()) Text(hint, style = paperInk.copy(fontSize = 12.sp, lineHeight = 15.sp, color = Color(0xFF6A4020)))
    }
}

@Composable
internal fun ArtChoices(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
