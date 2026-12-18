package app.nastolki.prototype.feature.room

import app.nastolki.prototype.ui.paperPress
import app.nastolki.prototype.ui.paperInk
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
import app.nastolki.prototype.ui.roomKurale
import app.nastolki.prototype.ui.roomTitle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.nastolki.prototype.ui.FittedSceneText
import app.nastolki.prototype.ui.medalFontSize
import app.nastolki.prototype.ui.placeholderFontSize
import androidx.compose.ui.unit.dp
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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

/**
 * The box leaving the shelf (approved film game-box-v3, now in real 3D): the spine slides out and tips, the box
 * flies over on an arc while turning, and lands on the felt cover up, tilted back so its spine shows below.
 * Cover in its own proportions, spine and sides drawn by code, a shadow that gathers as it comes down.
 */
@Composable
internal fun FlyingBox(game: GameDocument, source: RoomRect, layout: RoomLayout, progress: () -> Float) {
    val target = layout.openBox
    val context = LocalContext.current
    val cover = game.fields().coverUrl
    val picture by produceState<Bitmap?>(null, cover) {
        value = null
        value = if (cover.isBlank()) null
        else withContext(Dispatchers.IO) { runCatching { catalogCover(context.applicationContext, cover) }.getOrNull() }
    }
    val (face, ink) = boxColors(game)
    val thick = (source.width / source.height).coerceIn(.22f, .5f)
    // The plain skin is ready on the first frame; the one with the cover is built off the main thread, so the
    // flight never stalls when the picture arrives.
    val plain = remember(game.id, game.title, face, ink, cover, thick) {
        BoxSkin.build(context, game.title, face.toArgb(), ink.toArgb(), null, cover.isBlank(), thick)
    }
    val covered by produceState<BoxSkin?>(null, game.id, game.title, face, ink, cover, picture, thick) {
        value = picture?.let { pic -> withContext(Dispatchers.Default) {
            BoxSkin.build(context, game.title, face.toArgb(), ink.toArgb(), pic, cover.isBlank(), thick)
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
    val density = LocalDensity.current.density
    val drawn = cover.isBlank()
    val readyPicture = picture
    val lidPainter = remember { PwaLidPainter() }
    fun artAlpha() = if (drawn || readyPicture != null) ((progress() - .94f) / .06f).coerceIn(0f, 1f) else 0f
    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - artAlpha() }.clearAndSetSemantics { }) {
        fun px(r: RoomRect) = RoomRect(r.left * density, r.top * density, r.width * density, r.height * density)
        painter.draw(this, BoxFlight(skin.aspect, thick, px(source), px(target)), skin, progress(), land.value)
    }
    if (drawn) PaintedBlankBox(game.title, face, layout, ::artAlpha)
    else if (readyPicture != null) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = artAlpha() }.clearAndSetSemantics { }) {
            lidPainter.draw(this, readyPicture, RoomRect(
                target.left * density, target.top * density, target.width * density, target.height * density,
            ))
        }
    }
}

/** Use the same painted lid as the web frame after the dimensional flight lands. */
@Composable
private fun PaintedBlankBox(title: String, face: Color, layout: RoomLayout, opacity: () -> Float) {
    val u = layout.unit
    Box(Modifier.roomPlace(layout.blankBox).graphicsLayer { alpha = opacity() }) {
        Image(
            painterResource(R.drawable.room_box_blank), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds,
            colorFilter = ColorFilter.tint(lerp(Color.White, face, .4f), BlendMode.Modulate),
        )
        Box(Modifier.offset((50f * u).dp, (52f * u).dp).size((110f * u).dp, (42f * u).dp)
            .graphicsLayer { rotationZ = -5f }, contentAlignment = Alignment.Center) {
            FittedSceneText(title, androidx.compose.ui.text.TextStyle(fontFamily = roomKurale, color = Color(0xFF5A2C0C), textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                placeholderFontSize(title), 9f, u, wrap = true, lineHeight = 1.05f)
        }
    }
}

/** The table details appear with a short fade instead of popping in when the box lands. */
@Composable
internal fun FadeIn(content: @Composable () -> Unit) {
    val k = remember { Animatable(0f) }
    LaunchedEffect(Unit) { k.animateTo(1f, tween(320)) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = k.value; translationY = (1f - k.value) * 6f * density }) { content() }
}

private fun rangeValue(a: String, b: String): String? = when {
    a == b -> a.ifBlank { null }
    a.isBlank() -> "до $b"
    b.isBlank() -> "от $a"
    else -> "$a–$b"
}

@Composable
internal fun TableTitle(title: String, year: String, layout: RoomLayout) {
    val u = layout.unit
    Box(Modifier.roomPlace(layout.detailTitle), contentAlignment = Alignment.Center) {
        RoomArt(R.drawable.room_nameplate, Modifier.matchParentSize(), ContentScale.FillBounds)
        Column(Modifier.padding(horizontal = (34 * u).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            FittedSceneText(title, roomTitle, 24f, 14f, u)
            if (year.isNotBlank()) Text("$year г.", style = roomCaption.copy(fontSize = (11 * u).sp, color = goldText))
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
        Row(Modifier.roomPlace(layout.rect(if (right) 289f else 11f, y, 91f, 65f)),
            horizontalArrangement = Arrangement.spacedBy((4 * u).dp), verticalAlignment = Alignment.Top) {
            if (!right) RoomArt(art, Modifier.size((39 * u).dp, (45 * u).dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size((44 * u).dp), contentAlignment = Alignment.Center) {
                    RoomArt(R.drawable.room_medal, Modifier.matchParentSize())
                    val narrow = number.length >= 5
                    FittedSceneText(number, roomCaption.copy(color = medalInk, shadow = null, letterSpacing = (-.2f * u).sp),
                        medalFontSize(number), 8f, u,
                        Modifier.widthIn(max = ((if (narrow) 34f else 31f) * u).dp)
                            .graphicsLayer { scaleX = if (narrow) .84f else 1f })
                }
                Text(label, style = roomCaption.copy(fontFamily = roomHand, color = goldText, fontSize = (11.5f * u).sp, lineHeight = (12f * u).sp))
            }
            if (right) RoomArt(art, Modifier.size((39 * u).dp, (45 * u).dp))
        }
    }
    if (f.categories.isNotBlank()) Box(Modifier.roomPlace(layout.rect(30f, 548f + mid, 330f, 42f)), contentAlignment = Alignment.Center) {
        Row(Modifier.background(Color(0xCE251406), RoundedCornerShape(12.dp))
            .border(.6.dp, Color(0xAAA88747), RoundedCornerShape(12.dp)).padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RoomArt(R.drawable.room_cards, Modifier.size((32 * u).dp, (36 * u).dp))
            Text(f.categories.split(',').joinToString(" · ") { it.trim() },
                style = roomCaption.copy(fontFamily = roomHand, fontSize = (17 * u).sp, color = goldText),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        FlowRow(Modifier.background(Color(0xCE251406), RoundedCornerShape(12.dp)).border(.6.dp, Color(0xAAA88747), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Text(label, style = roomCaption.copy(fontFamily = roomHand, fontSize = (14 * u).sp, color = goldText))
            for (g in targets) Text(g.title, Modifier.paperPress(label = "Положить на стол «${g.title}»") { onOpen(g) },
                style = roomCaption.copy(fontFamily = roomKurale, fontSize = (14.5f * u).sp, color = Color(0xFFFFE3A3),
                    textDecoration = TextDecoration.Underline))
        }
    }
}

/** Записка с заметкой на столе: тап открывает её целиком. */
@Composable
internal fun TableNote(note: String, layout: RoomLayout, onOpen: () -> Unit) {
    val u = layout.unit
    Box(Modifier.roomPlace(layout.rect(30f, 84f + layout.selectedMid, 262f, 128f)).paperPress(label = "Открыть заметку", onClick = onOpen)) {
        RoomArt(R.drawable.room_note, Modifier.matchParentSize(), ContentScale.FillBounds)
        RoomArt(R.drawable.room_pin, Modifier.align(Alignment.TopCenter).size((22 * u).dp, (25 * u).dp))
        Column(Modifier.padding(start = (20 * u).dp, top = (29 * u).dp, end = (20 * u).dp, bottom = (15 * u).dp)) {
            Text(note, style = paperInk.copy(fontSize = (13 * u).sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text("читать", Modifier.align(Alignment.End), style = paperInk.copy(fontSize = (11 * u).sp))
        }
    }
}

@Composable
internal fun TableAction(label: String, icon: String, modifier: Modifier, onClick: () -> Unit, active: Boolean = false) {
    val tap = roomTap(Sfx.TOKEN, .26f, if (active) .9f else 1.1f)
    Box(modifier.semantics { contentDescription = label }.paperPress { tap(); onClick() },
        contentAlignment = Alignment.Center) {
        RoomArt(R.drawable.room_roundbtn, Modifier.matchParentSize())
        // GameOnTable.tsx: pencil 20, heart 22; a favourite heart is filled red with a light rim.
        if (icon == "heart") RoomIcon(RoomIcon.HEART, if (active) Color(0xFFFFD9A0) else Color(0xFFF6D58E), Modifier.size(22.dp),
            fill = if (active) Color(0xFFD8402C) else null)
        else RoomGlyph(icon, Modifier.size(20.dp))
    }
}

internal fun GameFields.playedLabel() = if (played == "yes") "Уже играли" else "Отметить сыгранной"
/** The box is lifted gently, travels, and settles: slow start, long soft finish. */
internal val boxEase = androidx.compose.animation.core.CubicBezierEasing(.42f, 0f, .2f, 1f)
