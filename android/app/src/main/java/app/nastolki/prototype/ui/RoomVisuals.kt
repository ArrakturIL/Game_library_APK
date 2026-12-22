package app.nastolki.prototype.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.R
import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt

internal val roomKurale = FontFamily(Font(R.font.kurale_regular))
internal val roomHand = FontFamily(Font(R.font.bad_script))
internal val roomHandTitle = FontFamily(Font(R.font.marck_script))
internal val roomSerif = FontFamily(Font(R.font.pt_serif), Font(R.font.pt_serif_bold, FontWeight.Bold))

// Material controls (text fields, dialog buttons, snackbars) share the book typeface.
internal val roomTypography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.copy(fontFamily = roomKurale),
        displayMedium = t.displayMedium.copy(fontFamily = roomKurale),
        displaySmall = t.displaySmall.copy(fontFamily = roomKurale),
        headlineLarge = t.headlineLarge.copy(fontFamily = roomKurale),
        headlineMedium = t.headlineMedium.copy(fontFamily = roomKurale),
        headlineSmall = t.headlineSmall.copy(fontFamily = roomKurale),
        titleLarge = t.titleLarge.copy(fontFamily = roomKurale),
        titleMedium = t.titleMedium.copy(fontFamily = roomSerif),
        titleSmall = t.titleSmall.copy(fontFamily = roomSerif),
        bodyLarge = t.bodyLarge.copy(fontFamily = roomSerif),
        bodyMedium = t.bodyMedium.copy(fontFamily = roomSerif),
        bodySmall = t.bodySmall.copy(fontFamily = roomSerif),
        labelLarge = t.labelLarge.copy(fontFamily = roomSerif),
        labelMedium = t.labelMedium.copy(fontFamily = roomSerif),
        labelSmall = t.labelSmall.copy(fontFamily = roomSerif),
    )
}

internal val medalInk = Color(0xFF3A1D06)

internal val goldText = Color(0xFFFFE5A9)
internal val calmIvory = Color(0xFFF3E9D7)
internal val roomTitle = TextStyle(
    color = goldText, fontSize = 24.sp, fontFamily = roomHandTitle, fontWeight = FontWeight.Normal,
    textAlign = TextAlign.Center, shadow = Shadow(Color(0xEE231306), Offset(0f, 2f), 4f),
)
internal val roomCaption = roomTitle.copy(color = calmIvory, fontSize = 13.sp, fontFamily = roomKurale)

internal fun Modifier.roomPlace(rect: RoomRect): Modifier =
    absoluteOffset { IntOffset(rect.left.dp.roundToPx(), rect.top.dp.roundToPx()) }
        .wrapContentSize(AbsoluteAlignment.TopLeft, unbounded = true)
        .size(rect.width.coerceAtLeast(0f).dp, rect.height.coerceAtLeast(0f).dp)

@Composable
internal fun RoomArt(resource: Int, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Fit) =
    Image(painterResource(resource), null, modifier, contentScale = scale)

@Composable
internal fun RoomPlaque(title: String, modifier: Modifier = Modifier, brass: Boolean = false) {
    Box(modifier, contentAlignment = Alignment.Center) {
        RoomArt(if (brass) R.drawable.room_nameplate else R.drawable.room_plaque, Modifier.matchParentSize(), ContentScale.FillBounds)
        FittedSceneText(title, roomTitle, 24f, 14f, 1f, Modifier.padding(horizontal = 24.dp))
    }
}

@Composable
internal fun RoomTool(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: Int? = null, red: Boolean = false,
    enabled: Boolean = true, mark: String? = null, searchMark: Boolean = false,
    ageBadge: String? = null, ageMark: Boolean = false, selected: Boolean = false, dock: Boolean = false, iconModifier: Modifier = Modifier,
) {
    val tap = roomTap(if (red) Sfx.TOKEN else Sfx.CLICK, .2f)
    val touch = modifier.defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
        .paperPress(enabled) { tap(); onClick() }
    if (icon == null) Box(touch, contentAlignment = Alignment.Center) {
        ReliefArt(if (red) Relief.LACQUER else Relief.PLAQUE, Modifier.matchParentSize())
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (searchMark) RoomIcon(RoomIcon.SEARCH, calmIvory, Modifier.size(17.dp))
            Text(label, style = roomCaption.copy(color = goldText, fontWeight = FontWeight.SemiBold))
        }
    } else Column(touch.padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.height(if (mark == null && !dock) 34.dp else 43.dp).width(44.dp), contentAlignment = Alignment.Center) {
            if (ageBadge != null) {
                RoomArt(R.drawable.room_age_token, Modifier.matchParentSize())
                Text(ageBadge, Modifier.offset(y = (-1).dp), style = roomCaption.copy(
                    fontFamily = roomKurale, fontWeight = FontWeight.Normal, fontSize = 15.sp,
                    color = medalInk, shadow = null,
                ), maxLines = 1)
            } else if (dock) {
                RoomArt(R.drawable.room_roundbtn, Modifier.matchParentSize())
                if (icon != R.drawable.room_roundbtn) RoomArt(icon, Modifier.size(23.dp).then(iconModifier))
            } else if (ageMark) AgeArt(Modifier.matchParentSize()) else RoomArt(icon, Modifier.matchParentSize().then(iconModifier))
            mark?.let { Text(it, style = roomTitle.copy(fontSize = 26.sp)) }
        }
        if (selected && ageBadge == null) {
            Box(Modifier.fillMaxWidth().height(19.dp), contentAlignment = Alignment.Center) {
                RoomArt(R.drawable.room_nameplate, Modifier.matchParentSize(), ContentScale.FillBounds)
                Text(label, Modifier.padding(horizontal = 3.dp), style = roomCaption.copy(fontSize = 10.sp, color = goldText),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Text(label, style = roomCaption.copy(fontSize = 11.sp, color = if (selected) goldText else calmIvory), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun AgeArt(modifier: Modifier = Modifier) {
    // Two sizes cut from the original painted meeple, not a number that looks like a filter value.
    BoxWithConstraints(modifier) {
        val unit = minOf(maxWidth, maxHeight)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            RoomArt(R.drawable.room_meeple_blank, Modifier.offset(x = -unit * .16f).size(unit * .72f))
            RoomArt(R.drawable.room_meeple, Modifier.offset(x = unit * .22f, y = -unit * .01f).size(unit * .46f))
        }
    }
}
