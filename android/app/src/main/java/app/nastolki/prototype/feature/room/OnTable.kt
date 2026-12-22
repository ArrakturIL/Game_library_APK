package app.nastolki.prototype.feature.room

import app.nastolki.prototype.ui.paperPress
import app.nastolki.prototype.feature.room.home3d.HomeMove
import app.nastolki.prototype.feature.room.home3d.HomeOpenBox
import app.nastolki.prototype.feature.room.home3d.LocalHomeRoom
import app.nastolki.prototype.feature.room.home3d.homeFallback
import app.nastolki.prototype.feature.room.home3d.homeObject
import app.nastolki.prototype.feature.room.home3d.homePlate
import app.nastolki.prototype.feature.room.home3d.SLAB_Z
import app.nastolki.prototype.feature.room.home3d.homePrint
import app.nastolki.prototype.feature.room.home3d.placed
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.ui.roomKurale
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.LocalView

import app.nastolki.prototype.ui.feel

import app.nastolki.prototype.ui.Feel

import app.nastolki.prototype.ui.rememberRoomSfx

import app.nastolki.prototype.ui.roomTap

import app.nastolki.prototype.ui.Sfx

import app.nastolki.prototype.ui.RoomIcon

import app.nastolki.prototype.ui.roomPlace
import app.nastolki.prototype.ui.RoomArt
import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomRect
import app.nastolki.prototype.ui.goldText
import app.nastolki.prototype.ui.medalInk
import app.nastolki.prototype.ui.roomCaption
import app.nastolki.prototype.ui.roomHand
import app.nastolki.prototype.ui.roomTitle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.nastolki.prototype.ui.FittedSceneText
import app.nastolki.prototype.ui.medalFontSize
import androidx.compose.ui.unit.dp
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.R
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GameFields
import app.nastolki.prototype.data.covers.catalogCover
import app.nastolki.prototype.ui.boxColors

/** How thick the box is for one length of its cover, from the spine that stands on the shelf. */
internal fun boxThickness(spine: RoomRect) = (spine.width / spine.height).coerceIn(.22f, .5f)

/**
 * The box leaving the shelf (approved film game-box-v3, now in real 3D): the spine slides out and tips, the box
 * flies over on an arc while turning, and lands on the felt cover up, tilted back so its spine shows below.
 * Cover in its own proportions, spine and sides drawn by code, a shadow that gathers as it comes down.
 */
@Composable
internal fun FlyingBox(game: GameDocument, source: RoomRect, spine: Bitmap, layout: RoomLayout, progress: () -> Float) {
    val target = layout.openBox
    val context = LocalContext.current
    val cover = game.fields().coverUrl
    val picture by produceState<Bitmap?>(null, cover) {
        value = null
        value = if (cover.isBlank()) null
        else withContext(Dispatchers.IO) { runCatching { catalogCover(context.applicationContext, cover) }.getOrNull() }
    }
    val (face, ink) = boxColors(game)
    val thick = boxThickness(source)
    // The plain skin is ready on the first frame; the one with the cover is built off the main thread, so the
    // flight never stalls when the picture arrives.
    val plain = remember(game.id, game.title, face, ink, cover, spine) {
        BoxSkin.build(context, game.title, face.toArgb(), ink.toArgb(), null, cover.isBlank(), spine)
    }
    val covered by produceState<BoxSkin?>(null, game.id, game.title, face, ink, cover, picture, spine) {
        value = picture?.let { pic -> withContext(Dispatchers.Default) {
            BoxSkin.build(context, game.title, face.toArgb(), ink.toArgb(), pic, cover.isBlank(), spine)
        } }
    }
    val skin = covered ?: plain
    val painter = remember { BoxPainter() }
    val land = remember { Animatable(1f) }
    val landed by remember { derivedStateOf { progress() >= .97f } }
    val sounds = rememberRoomSfx()
    val view = LocalView.current
    LaunchedEffect(landed) {
        if (landed) {
            // Cardboard meets felt at the touchdown itself, not when the spring finally rests.
            sounds.play(Sfx.SET_DOWN, .34f); view.feel(Feel.CONFIRM)
            land.snapTo(0f); land.animateTo(1f, tween(650, easing = LinearEasing))
        }
    }
    val home = LocalHomeRoom.current
    if (home != null) {
        val px = LocalDensity.current.density
        DisposableEffect(home, game.id) { onDispose { home.openBox = null } }
        SideEffect {
            home.openBox = HomeOpenBox(BoxFlight(skin.aspect, thick, home.placed(source, px), home.placed(target, px)),
                listOf(skin.cover, skin.spine, skin.side), progress, { land.value })
        }
    }
    val density = LocalDensity.current.density
    // The same 3D box stays on the felt with its cover glued on the lid (owner, 16.12): no swap to a flat picture.
    Canvas(Modifier.fillMaxSize().homeFallback().clearAndSetSemantics { }) {
        fun px(r: RoomRect) = RoomRect(r.left * density, r.top * density, r.width * density, r.height * density)
        painter.draw(this, BoxFlight(skin.aspect, thick, px(source), px(target)), skin, progress(), land.value)
    }
}

/** How far in front of the shelves the plate, the note and the buttons of an opened game stand. */
// They are far above the table, and their shadows would lie across it as bands: hence no lit = true for the plates.
internal const val OPENED_Z = .30f

/**
 * The table details appear with a short fade instead of popping in when the box lands. In the 3D room their plates
 * slide in with [progress] instead, and the lettering shows once they are nearly there.
 */
@Composable
internal fun FadeIn(progress: () -> Float, content: @Composable () -> Unit) {
    val k = remember { Animatable(0f) }
    LaunchedEffect(Unit) { k.animateTo(1f, tween(320)) }
    val home = LocalHomeRoom.current
    Box(Modifier.fillMaxSize().graphicsLayer {
        val solid = home?.shown == true
        alpha = if (solid) ((HomeMove.arrived(progress()) - .85f) / .15f).coerceIn(0f, 1f) else k.value
        translationY = if (solid) 0f else (1f - k.value) * 6f * density
    }) { content() }
}

private fun rangeValue(a: String, b: String): String? = when {
    a == b -> a.ifBlank { null }
    a.isBlank() -> "до $b"
    b.isBlank() -> "от $a"
    else -> "$a–$b"
}

@Composable
internal fun TableTitle(title: String, year: String, layout: RoomLayout, owner: String? = null) {
    val u = layout.unit
    Box(Modifier.roomPlace(layout.detailTitle), contentAlignment = Alignment.Center) {
        RoomArt(R.drawable.room_nameplate, Modifier.matchParentSize().homeObject("Nameplate", OPENED_Z, .07f, arrives = true), ContentScale.FillBounds)
        // Lifted off the lower rim: with the owner added the small line sat on the brass edge (owner, 18.12).
        Column(Modifier.homePrint(OPENED_Z, arrives = true).padding(start = (34 * u).dp, end = (34 * u).dp, top = (10 * u).dp, bottom = (8 * u).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // A long title goes to two lines instead of being cut (owner, 18.12: «…Туманно»), clear of the crest on the rim.
            FittedSceneText(title, roomTitle, 24f, 10f, u, Modifier.heightIn(max = ((if (year.isBlank() && owner == null) 44f else 25f) * u).dp),
                lineHeight = 1f, twoLinesBelow = 13f)
            // GameOnTable.tsx <small>: «2015 г. · владелец: Аня» — on a shared shelf the owner is always shown.
            val small = listOfNotNull(year.takeIf(String::isNotBlank)?.let { "$it г." }, owner).joinToString(" · ")
            if (small.isNotEmpty()) Text(small, style = roomCaption.copy(fontSize = (14 * u).sp, color = Color(0xFFF0D49A)))
        }
    }
}

@Composable
internal fun TableStats(game: GameDocument, layout: RoomLayout) {
    val f = game.fields()
    val u = layout.unit
    val mid = layout.selectedMid
    val complexity = f.complexity.toDoubleOrNull()
    val level = when { complexity == null -> "сложность"; complexity < 2.2 -> "лёгкая\nсложность"; complexity < 3.4 -> "средняя\nсложность"; else -> "сложная\nсложность" }
    val stats = listOf(
        Triple(R.drawable.room_meeple, rangeValue(f.minPlayers, f.maxPlayers) ?: "–", "игроков"),
        Triple(R.drawable.room_hourglass, rangeValue(f.minMinutes, f.maxMinutes) ?: "–", "минут"),
        Triple(R.drawable.room_weight, complexity?.let { String.format(java.util.Locale.ROOT, "%.1f", it).replace('.', ',') } ?: "–", level),
        Triple(R.drawable.room_tile, f.minAge.takeIf { it.isNotBlank() }?.let { "$it+" } ?: "–", "возраст"),
    )
    stats.forEachIndexed { i, (art, number, label) ->
        val right = i >= 2
        val y = (if (i % 2 == 0) 365f else 460f) + mid
        // 65 cut the second line of «средняя / сложность» (owner, 18.12): medal 44 + two lines of 14.5.
        Row(Modifier.roomPlace(layout.rect(if (right) 289f else 11f, y, 91f, 80f)),
            horizontalArrangement = Arrangement.spacedBy((4 * u).dp), verticalAlignment = Alignment.Top) {
            // In the 3D room both pictures are solids that [HomeOpened] puts in these same places.
            val icon = Modifier.size((39 * u).dp, (45 * u).dp).homeFallback()
            val coin = "Stat_$i"
            if (!right) RoomArt(art, icon)
            Column(Modifier.width((44 * u).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size((44 * u).dp), contentAlignment = Alignment.Center) {
                    RoomArt(R.drawable.room_medal, Modifier.matchParentSize().homeFallback())
                    val narrow = number.length >= 5
                    FittedSceneText(number, roomCaption.copy(color = medalInk, shadow = null, letterSpacing = (-.2f * u).sp),
                        medalFontSize(number), 8f, u,
                        Modifier.homePrint(.48f, coin, arrives = true).widthIn(max = ((if (narrow) 34f else 31f) * u).dp)
                            .graphicsLayer { scaleX = if (narrow) .84f else 1f })
                }
                Text(label, Modifier.wrapContentWidth(unbounded = true).homePrint(.48f, coin, arrives = true), style = roomCaption.copy(fontFamily = roomHand, color = goldText, fontSize = (15f * u).sp, lineHeight = (14.5f * u).sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center))
            }
            if (right) RoomArt(art, icon)
        }
    }
    if (f.categories.isNotBlank()) Box(Modifier.roomPlace(layout.rect(30f, 548f + mid, 330f, 42f)), contentAlignment = Alignment.Center) {
        Row(Modifier.homePlate(0).padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RoomArt(R.drawable.room_cards, Modifier.size((32 * u).dp, (36 * u).dp).homeObject("Cards", SLAB_Z + .12f, .10f, lit = true, arrives = true))
            // Shrinks before it cuts (owner, 18.12: «Детективы · К…»).
            FittedSceneText(f.categories.split(',').joinToString(" · ") { it.trim() },
                roomCaption.copy(fontFamily = roomHand, color = goldText), 18f, 12f, u, Modifier.homePrint(SLAB_Z, arrives = true))
        }
    }
}

/** Дополнения на столе (PWA .st.dlcs): плашка под категориями; тап по названию кладёт на стол эту игру. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TableDlc(dlc: List<GameDocument>, base: GameDocument?, layout: RoomLayout, onOpen: (GameDocument) -> Unit) {
    val targets = if (base != null) listOf(base) else dlc
    if (targets.isEmpty()) return
    val u = layout.unit
    val label = when { base != null -> "дополнение к"; dlc.size > 1 -> "дополнения:"; else -> "дополнение:" }
    Box(Modifier.roomPlace(layout.rect(30f, 596f + layout.selectedMid, 330f, 76f)), contentAlignment = Alignment.TopCenter) {
        FlowRow(Modifier.homePlate(1).homePrint(SLAB_Z, arrives = true).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Text(label, style = roomCaption.copy(fontFamily = roomHand, fontSize = (16 * u).sp, color = goldText))
            for (g in targets) Text(g.title, Modifier.paperPress(label = "Положить на стол «${g.title}»") { onOpen(g) },
                style = roomCaption.copy(fontFamily = roomKurale, fontSize = (16 * u).sp, color = Color(0xFFFFE3A3),
                    textDecoration = TextDecoration.Underline))
        }
    }
}

/** Записка с заметкой на столе: тап открывает её целиком. */
@Composable
internal fun TableNote(note: String, layout: RoomLayout, onOpen: () -> Unit) {
    val u = layout.unit
    Box(Modifier.roomPlace(layout.rect(30f, 84f + layout.selectedMid, 262f, 128f)).paperPress(label = "Открыть заметку", onClick = onOpen)) {
        RoomArt(R.drawable.room_note, Modifier.matchParentSize().homeObject("Note", OPENED_Z, .025f, arrives = true), ContentScale.FillBounds)
        RoomArt(R.drawable.room_pin, Modifier.align(Alignment.TopCenter).size((22 * u).dp, (25 * u).dp)
            .homeObject("Pin", OPENED_Z + .06f, .058f, lit = true, arrives = true))
        Column(Modifier.homePrint(OPENED_Z, arrives = true).padding(start = (20 * u).dp, top = (29 * u).dp, end = (20 * u).dp, bottom = (15 * u).dp)) {
            Text(note, style = paperInk.copy(fontSize = (15 * u).sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text("читать", Modifier.align(Alignment.End), style = paperInk.copy(fontSize = (14 * u).sp))
        }
    }
}

@Composable
internal fun TableAction(label: String, icon: String, modifier: Modifier, onClick: () -> Unit, active: Boolean = false) {
    val tap = roomTap(Sfx.TOKEN, .26f, if (active) .9f else 1.1f)
    Box(modifier.semantics { contentDescription = label }.paperPress { tap(); onClick() },
        contentAlignment = Alignment.Center) {
        RoomArt(R.drawable.room_roundbtn, Modifier.matchParentSize()
            .homeObject(if (icon == "heart") "RoundButton_0" else "RoundButton_1", OPENED_Z, .056f, arrives = true))
        // GameOnTable.tsx: pencil 20, heart 22; a favourite heart is filled red with a light rim.
        if (icon == "heart") RoomIcon(RoomIcon.HEART, if (active) Color(0xFFFFD9A0) else Color(0xFFF6D58E), Modifier.homePrint(OPENED_Z, arrives = true).size(22.dp),
            fill = if (active) Color(0xFFD8402C) else null)
        else RoomGlyph(icon, Modifier.homePrint(OPENED_Z, arrives = true).size(20.dp))
    }
}

internal fun GameFields.playedLabel() = if (played == "yes") "Уже играли" else "Отметить сыгранной"
/** The box is lifted gently, travels, and settles: slow start, long soft finish. */
internal val boxEase = androidx.compose.animation.core.CubicBezierEasing(.42f, 0f, .2f, 1f)
