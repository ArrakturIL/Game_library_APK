package app.nastolki.prototype.feature.room

import app.nastolki.prototype.feature.room.home3d.HOME_SIDE_Z
import app.nastolki.prototype.feature.room.home3d.HOME_SIDE_BOX_HEIGHT
import app.nastolki.prototype.feature.room.home3d.HOME_SIDE_BOX_WIDTH
import app.nastolki.prototype.feature.room.home3d.HOME_SIDE_WIDTH
import app.nastolki.prototype.feature.room.home3d.homeCubbyLeft
import app.nastolki.prototype.feature.room.home3d.homeRailTop
import app.nastolki.prototype.feature.room.home3d.homePrint
import app.nastolki.prototype.feature.room.home3d.homeHit
import app.nastolki.prototype.feature.room.home3d.LocalHomeRoom
import app.nastolki.prototype.feature.room.home3d.homeChest
import app.nastolki.prototype.feature.room.home3d.homeFallback
import app.nastolki.prototype.ui.roomTap

import app.nastolki.prototype.ui.Sfx

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.foundation.shape.CutCornerShape
import app.nastolki.prototype.feature.room.home3d.homeObject
import app.nastolki.prototype.ui.roomHandTitle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import app.nastolki.prototype.ui.FittedSceneText
import app.nastolki.prototype.ui.roomSerif
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.feature.card.LocalCover
import app.nastolki.prototype.ui.boxColors
import app.nastolki.prototype.ui.RoomRect
import app.nastolki.prototype.ui.goldText
import app.nastolki.prototype.ui.roomCaption
import app.nastolki.prototype.ui.roomHand
import app.nastolki.prototype.ui.roomPlace
import app.nastolki.prototype.ui.roomTitle
import app.nastolki.prototype.feature.shelves.chest.ChestCover

/** Floors of the side cubbies, from the cabinet top, in 390-wide scene units (PWA SIDE_FLOORS). */
private val sideFloors = floatArrayOf(121f, 213f, 304f, 395f)

/**
 * "Любимые" / "Частые": up to four boxes standing face out on the floors of the side cubbies, like the PWA's
 * FaceBox: a square box with its lid edge on top and its thickness on the right, cover or title on the face.
 */
@Composable
internal fun SideShelf(
    items: List<GameDocument>, right: Boolean, cabinet: RoomRect, hidden: String?,
    interactive: Boolean, matches: Set<String>?, choose: (GameDocument, Rect?) -> Unit,
) {
    val u = cabinet.width / 390f
    val useSceneLayout = LocalHomeRoom.current != null
    val column = cabinet.left + (if (useSceneLayout) homeCubbyLeft(if (right) 3 else 0) else if (right) 318.5f else 17.5f) * u
    SideSign(if (right) "Частые" else "Любимые", RoomRect(column - 1.5f * u, cabinet.top + 18.2f * u, 57 * u, 17.5f * u), right, u)
    val floors = sideFloors.filter { it * u <= cabinet.height }.mapIndexed { row, floor ->
        if (useSceneLayout) homeRailTop(row) else floor - 1f
    }
    if (items.isEmpty()) Box(Modifier.roomPlace(RoomRect(column, cabinet.top + (floors[0] - 52) * u, 54 * u, 52 * u)).homePrint(.12f),
        contentAlignment = Alignment.BottomCenter) {
        Text(if (right) "встанут сами" else "отметь ♥ на столе", Modifier.padding(bottom = (10 * u).dp),
            textAlign = TextAlign.Center,
            style = roomCaption.copy(fontFamily = roomHand, color = goldText.copy(alpha = .95f), fontSize = (12 * u).sp, lineHeight = (12.6f * u).sp))
    }
    val room = LocalHomeRoom.current
    val slots = List(items.take(floors.size).count { it.id != hidden }) { "Side_${it + if (right) 4 else 0}" }.toSet()
    SideEffect { room?.startupSides?.set(right, slots) }
    items.take(floors.size).forEachIndexed { i, game ->
        if (game.id == hidden) return@forEachIndexed
        // Nearly the cubby's width (owner, 19.12: at 42 the boxes filled less than half the shelf); 3 more for the side.
        val width = if (useSceneLayout) HOME_SIDE_BOX_WIDTH else 50f
        val height = if (useSceneLayout) HOME_SIDE_BOX_HEIGHT else 50f
        val inset = if (useSceneLayout) (HOME_SIDE_WIDTH - width) * .5f else .5f
        val at = RoomRect(column + inset * u, cabinet.top + (floors[i] - height) * u, width * u, height * u)
        FaceBox(game, at, u, interactive, right, i + if (right) 4 else 0, matches == null || game.id in matches, choose)
    }
}

/** A brass plate screwed to the cabinet, the words cut into it (owner, 22.12: plain words on the wood made no sense). */
@Composable
private fun SideSign(words: String, at: RoomRect, right: Boolean, u: Float) {
    val brass = Brush.verticalGradient(listOf(Color(0xFFE9C77A), Color(0xFFB98438), Color(0xFF8E5F20)))
    Box(Modifier.roomPlace(at)) {
        Box(Modifier.fillMaxSize().homeObject("Sign_${if (right) 1 else 0}", z = .222f, depth = .03f, lit = true)
            .background(brass, CutCornerShape((3 * u).dp)))
        Box(Modifier.fillMaxSize().homePrint(.224f), contentAlignment = Alignment.Center) {
            // The lower lip of the cut catches the light, the cut itself is dark and wider than the thin pen: brass shines around it.
            val cut = roomCaption.copy(fontFamily = roomHandTitle, fontSize = (13 * u).sp)
            Text(words, Modifier.offset(y = (.7f * u).dp).clearAndSetSemantics {}, maxLines = 1, softWrap = false,
                style = cut.copy(color = Color(0xCCFFE9B0), shadow = null))
            Text(words, maxLines = 1, softWrap = false,
                style = cut.copy(color = Color(0xFF2A1203), shadow = Shadow(Color(0xFF2A1203), blurRadius = 1.6f * u)))
        }
    }
}

@Composable
private fun FaceBox(game: GameDocument, at: RoomRect, u: Float, interactive: Boolean, right: Boolean, slot: Int, matched: Boolean, choose: (GameDocument, Rect?) -> Unit) {
    val tap = roomTap(Sfx.SPINE, .36f, .9f)
    var origin by remember(game.id) { mutableStateOf<Rect?>(null) }
    val (face, ink) = boxColors(game)
    val cover = game.fields().coverUrl
    val depth = 3f * u
    val light = if (matched) 1f else .32f
    // Lid edge above and the side to the right, drawn around the face.
    Canvas(Modifier.roomPlace(RoomRect(at.left, at.top - depth, at.width + depth, at.height + depth)).alpha(light).homeFallback()) {
        val d = depth.dp.toPx()
        val top = if (cover.isBlank()) lerp(face, Color.White, .2f) else Color(0xFF2A1A0E)
        drawPath(Path().apply {
            moveTo(0f, d); lineTo(d, 0f); lineTo(size.width, 0f); lineTo(size.width - d, d)
        }.also { it.close() }, top)
        drawPath(Path().apply {
            moveTo(size.width - d, d); lineTo(size.width, 0f); lineTo(size.width, size.height - d); lineTo(size.width - d, size.height)
        }.also { it.close() }, lerp(face, Color.Black, .4f))
    }
    val shape = RoundedCornerShape(1.5.dp)
    Box(
        Modifier.roomPlace(at).homeHit(HOME_SIDE_Z, interactive) { tap(); choose(game, origin) }
            .homeChest(game, slot, u, visible = true, light = light, side = true).alpha(light)
            .shadow(3.dp, shape).clip(shape).background(face)
            .onGloballyPositioned { origin = it.boundsInRoot() }
            .then(if (interactive) Modifier.semantics { contentDescription = game.title }
                .clickable(role = Role.Button, onClickLabel = if (right) "Открыть часто играемую" else "Открыть любимую") { tap(); choose(game, origin) }
                else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (LocalHomeRoom.current?.shown != true) LocalCover(cover, Modifier.matchParentSize(), scale = ContentScale.Crop) {
            // No photo: the lid of the same brass-bound chest as the boxes on the shelves (owner, 19.12).
            ChestCover(game, u, Modifier.matchParentSize()) {
                FittedSceneText(game.title,
                    roomTitle.copy(color = ink, fontFamily = roomSerif, fontWeight = FontWeight.Bold, shadow = null),
                    7.5f, 5.5f, u, Modifier.padding((3 * u).dp), wrap = true, lineHeight = 1.05f)
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(
            listOf(Color(0x2EFFF0D2), Color.Transparent, Color(0x40000000)), Offset.Zero, Offset.Infinite)))
    }
}
