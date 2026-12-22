package app.nastolki.prototype.feature.room

import app.nastolki.prototype.feature.room.home3d.DRAWER_FACE
import app.nastolki.prototype.feature.room.home3d.DRAWER_THICK
import app.nastolki.prototype.feature.room.home3d.homeHit
import app.nastolki.prototype.feature.room.home3d.homeObject
import app.nastolki.prototype.feature.room.home3d.homePrint
import app.nastolki.prototype.feature.room.home3d.rememberHomeDrawer
import app.nastolki.prototype.ui.paperPress
import app.nastolki.prototype.ui.roomTap

import app.nastolki.prototype.ui.Sfx

import app.nastolki.prototype.ui.RoomIcon

import app.nastolki.prototype.ui.roomPlace
import app.nastolki.prototype.ui.RoomArt
import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.calmIvory
import app.nastolki.prototype.ui.medalInk
import app.nastolki.prototype.ui.roomCaption
import app.nastolki.prototype.ui.roomHand
import app.nastolki.prototype.ui.roomTitle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import app.nastolki.prototype.R
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.draw.alpha

internal fun gameWord(count: Int) = when {
    count % 100 in 11..14 -> "игр"
    count % 10 == 1 -> "игра"
    count % 10 in 2..4 -> "игры"
    else -> "игр"
}

/** Buttons and plates over the room; the camera fades them before the shelves turn away as a picture. */
internal val LocalRoomChrome = compositionLocalOf { 1f }

@Composable
private fun Modifier.chrome() = alpha(LocalRoomChrome.current)

@Composable
internal fun RoomHeader(layout: RoomLayout, count: Int, shelfName: String, enabled: Boolean, views: () -> Unit, refresh: () -> Unit) {
    val plaqueTap = roomTap(Sfx.CLICK, .22f, .85f)
    val medalTap = roomTap(Sfx.TOKEN, .28f)
    val u = layout.unit
    for ((i, x) in listOf(119f, 260f, 352f).withIndex()) Canvas(
        Modifier.roomPlace(layout.rect(x, 0f, 10f, if (i == 2) 27f else 18f)).chrome()
            .homeObject("Chain_$i", .24f, .055f, lit = true),
    ) {
        val pen = size.width * .18f
        drawRoundRect(Color(0xFFC2914C), Offset(size.width * .21f, size.height * .25f),
            androidx.compose.ui.geometry.Size(size.width * .61f, size.width * 1.03f),
            CornerRadius(size.width * .27f), style = Stroke(pen))
        drawLine(Color(0xFFE4B96A), Offset(size.width * .51f, 0f), Offset(size.width * .51f, size.height * .38f), pen, StrokeCap.Round)
    }
    Box(Modifier.roomPlace(layout.plaque).chrome().semantics { contentDescription = "Полки: $shelfName" }
        .homeHit(.27f, enabled) { plaqueTap(); views() }.paperPress(enabled) { plaqueTap(); views() }, contentAlignment = Alignment.Center) {
        RoomArt(R.drawable.room_plaque, Modifier.matchParentSize().homeObject("Plaque", .27f, .064f, lit = true), ContentScale.Fit)
        Text(shelfName, Modifier.homePrint(.27f).padding(start = (30 * u).dp, end = (40 * u).dp),
            style = roomTitle.copy(fontSize = (28 * u).sp), maxLines = 2)
        Box(Modifier.align(Alignment.CenterEnd).offset(x = (6 * u).dp).size((38 * u).dp), contentAlignment = Alignment.Center) {
            RoomArt(R.drawable.room_roundbtn, Modifier.matchParentSize().homeObject("RoundButton_0", .316f, .056f, lit = true))
            RoomGlyph("down", Modifier.homePrint(.316f).size((18 * u).dp))
        }
    }
    Box(Modifier.roomPlace(layout.medal).chrome().semantics { contentDescription = "Игр в библиотеке: $count. Нажми, чтобы обновить" }
        .homeHit(.30f, enabled) { medalTap(); refresh() }.paperPress(enabled) { medalTap(); refresh() }, contentAlignment = Alignment.Center) {
        RoomArt(R.drawable.room_medal, Modifier.matchParentSize().homeObject("Medal_0", .30f, .048f, lit = true))
        Text(count.toString(), Modifier.homePrint(.30f), style = roomCaption.copy(fontSize = (15 * u).sp, color = medalInk, shadow = null))
    }
    Box(Modifier.roomPlace(layout.medalCaption).chrome(), contentAlignment = Alignment.TopCenter) {
        Text(gameWord(count), Modifier.homePrint(.30f), style = roomCaption.copy(fontSize = (10 * u).sp, color = Color(0xFFD9B77A)))
    }
}

@Composable
internal fun RoomBottom(layout: RoomLayout, enabled: Boolean, index: () -> Unit, add: () -> Unit,
    search: () -> Unit, profile: () -> Unit, profileName: String? = null, indexOpen: Boolean = false,
) {
    val searchTap = roomTap(Sfx.CLICK, .26f, .8f)
    val u = layout.unit
    Row(Modifier.roomPlace(layout.tools).chrome(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom) {
        RoomNavControl("Картотека", "drawer", u, enabled, rememberHomeDrawer(indexOpen, index), Sfx.SLIDE)
        RoomNavControl("Добавить", "add", u, enabled, add)
        Box(Modifier.padding(bottom = (14 * u).dp).width((176 * u).dp).height((59 * u).dp)
            .homeHit(.40f, enabled) { searchTap(); search() }.paperPress(enabled) { searchTap(); search() }, contentAlignment = Alignment.Center) {
            RoomArt(R.drawable.room_redbtn, Modifier.matchParentSize().homeObject("FindButton", .40f, .080f, lit = true), ContentScale.FillBounds)
            Row(Modifier.homePrint(.40f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((8 * u).dp)) {
                RoomGlyph("search", Modifier.size((20 * u).dp), calmIvory)
                Text("Найти", style = roomCaption.copy(fontSize = (21 * u).sp, fontFamily = roomHand))
            }
        }
        val name = profileName?.takeIf(String::isNotBlank)
        RoomNavControl(name ?: "Профиль", "profile", u, enabled, profile, Sfx.FOLDER,
            accessibility = name?.let { "Профиль: $it" } ?: "Профиль", smallLabel = (name?.length ?: 0) > 9)
    }
}

@Composable
internal fun RoomNavControl(label: String, glyph: String, unit: Float, enabled: Boolean = true,
    action: () -> Unit, sound: Sfx = Sfx.CLICK, accessibility: String? = null, smallLabel: Boolean = false,
) {
    val tap = roomTap(sound, if (sound == Sfx.CLICK) .22f else .32f)
    val description = if (accessibility == null) Modifier else Modifier.semantics { contentDescription = accessibility }
    // These two belong to an opened game.
    val arrives = glyph == "back" || glyph == "die"
    Column(Modifier.width((62 * unit).dp).then(description).homeHit(.39f, enabled) { tap(); action() }.paperPress(enabled) { tap(); action() },
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size((if (glyph == "drawer") 62 * unit else 54 * unit).dp, (if (glyph == "drawer") 49 * unit else 54 * unit).dp),
            contentAlignment = Alignment.Center) {
            val mesh = when (glyph) {
                "drawer" -> "Drawer"
                "add" -> "RoundButton_1"
                "profile" -> "RoundButton_2"
                "back" -> "RoundButton_3"
                "die" -> "RoundButton_4"
                else -> null
            }
            val art = Modifier.matchParentSize()
            RoomArt(if (glyph == "drawer") R.drawable.room_drawer else R.drawable.room_roundbtn,
                if (mesh == "Drawer") art.homeObject(mesh, DRAWER_FACE, DRAWER_THICK, lit = true)
                else if (mesh != null) art.homeObject(mesh, .39f, .063f, lit = true, arrives = arrives) else art)
            if (glyph == "die") RoomArt(R.drawable.room_die, Modifier.size((30 * unit).dp).homeObject("Die", .55f, .14f, lit = true, arrives = true))
            else if (glyph != "drawer") RoomGlyph(glyph, Modifier.homePrint(.39f, arrives = arrives).size((22 * unit).dp))
        }
        Text(label, Modifier.homePrint(.39f, arrives = arrives).padding(top = (2 * unit).dp), style = roomCaption.copy(
            color = Color(0xFFF6D58E), fontFamily = roomHand, fontSize = ((if (smallLabel) 10.5f else 12f) * unit).sp),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun RoomGlyph(glyph: String, modifier: Modifier = Modifier, ink: Color = Color(0xFFF6D58E)) {
    val icon = when (glyph) {
        "add" -> RoomIcon.ADD
        "down" -> RoomIcon.DOWN
        "search" -> RoomIcon.SEARCH
        "profile" -> RoomIcon.PROFILE
        "back" -> RoomIcon.RETURN
        "edit" -> RoomIcon.EDIT
        "heart" -> RoomIcon.HEART
        else -> return
    }
    RoomIcon(icon, ink, modifier)
}

@Composable
internal fun RoomCaseEdge(layout: RoomLayout, enabled: Boolean, open: () -> Unit) {
    val shape = RoundedCornerShape(topStart = 11.dp, bottomStart = 11.dp)
    Box(Modifier.roomPlace(layout.caseEdge).chrome().clip(shape)
        .semantics { contentDescription = "Инструментарий" }.homeHit(.35f, enabled, action = open).paperPress(enabled, onClick = open),
        contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().homeObject("CaseEdge", .35f, .065f, lit = true)
            .background(Brush.horizontalGradient(
                .0f to Color(0xFF6E4414), .18f to Color(0xFFB9852F), .42f to Color(0xFFF3D58A),
                .62f to Color(0xFFD7A646), 1f to Color(0xFF8E5E1C))))
        listOf(Alignment.TopCenter, Alignment.BottomCenter).forEachIndexed { index, edge ->
            Canvas(Modifier.align(edge).padding(6.dp).size(5.dp)
                .homeObject("CaseRivet_$index", .352f, .035f, lit = true)) {
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF1C4), Color(0xFFB8863A), Color(0xFF5C3A10))))
            }
        }
        // App.tsx #casedge svg: 12x16, nudged left by 5% of its width, with a light stroke under the dark one.
        RoomIcon(RoomIcon.CASE, Color(0xFF4A2C0A), Modifier.homePrint(.35f).offset(x = (-0.6).dp).size(12.dp, 16.dp),
            highlight = Color(0xBFFFECB4) to (.5f to 1f))
    }
}
