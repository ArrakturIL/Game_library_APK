package app.nastolki.prototype.feature.shelves

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.feature.shelves.chest.ChestCache
import app.nastolki.prototype.feature.shelves.chest.ChestFace
import app.nastolki.prototype.feature.shelves.chest.ChestLight
import app.nastolki.prototype.feature.shelves.chest.ChestPaint
import app.nastolki.prototype.feature.shelves.chest.LocalShelfEye
import app.nastolki.prototype.feature.shelves.chest.chestBody
import app.nastolki.prototype.ui.boxColors
import app.nastolki.prototype.ui.roomKurale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A game on the shelf as a real box (owner, 18.12: «живая комната», style Г): a brass-bound chest grown from its
 * title, lit by the cubby lamp and seen in perspective that follows the phone's tilt.
 * [lampDx]: the cubby lamp's x minus the box centre, in units. [openLeft]/[openRight]: no neighbour on that side.
 */
@Composable
internal fun Spine(game: GameDocument, modifier: Modifier, unit: Float = 0f, lampDx: Float = 0f,
    openLeft: Boolean = false, openRight: Boolean = false, filament: Boolean = false) {
    val shelfEye = LocalShelfEye.current
    if (filament || shelfEye == null || unit <= 0f) { FlatSpine(game, modifier); return }
    val (faceColor, _) = boxColors(game)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var px by remember { mutableStateOf(IntSize.Zero) }
    val key = ChestCache.key(game.title, faceColor.toArgb(), px.width, px.height)
    val r = unit * density.density
    var face by remember(key) {
        mutableStateOf(ChestCache.get(key) ?: if (ChestCache.inline && px.width > 0 && px.height > 0)
            ChestCache.grow(key, game.title, faceColor.toArgb(), px.width, px.height, r,
                ChestCache.titleMask(game.title, px.width, px.height, r, measurer, density)) else null)
    }
    LaunchedEffect(key) {
        if (face == null && px.width > 0 && px.height > 0) {
            // Where bitmaps cannot be made (old graphics in tests), the box simply stays flat.
            val text = runCatching { ChestCache.titleMask(game.title, px.width, px.height, r, measurer, density) }.getOrNull() ?: return@LaunchedEffect
            face = withContext(Dispatchers.Default) {
                ChestCache.grow(key, game.title, faceColor.toArgb(), px.width, px.height, r, text)
            }
        }
    }
    val ready = face
    val sized = modifier.onSizeChanged { px = it }
    if (ready == null) { FlatSpine(game, sized); return }
    ChestBox(game, ready, sized, unit, lampDx, openLeft, openRight)
}

@Composable
private fun ChestBox(game: GameDocument, face: ChestFace, modifier: Modifier, unit: Float, lampDx: Float,
    openLeft: Boolean, openRight: Boolean) {
    val shelfEye = LocalShelfEye.current ?: return
    val paint = remember(face) { ChestPaint(face) }
    val origin = remember { FloatArray(2) }
    val measurer = rememberTextMeasurer()
    val copies = LocalShelfMarks.current.copies[game.id]
    val density = LocalDensity.current
    Spacer(modifier.onGloballyPositioned { val p = it.positionInRoot(); origin[0] = p.x; origin[1] = p.y }.drawBehind {
        val u = unit * density.density
        val eye = shelfEye.eye() - Offset(origin[0], origin[1])
        chestBody(face, eye, shelfEye.distance, u, lampDx * u, openLeft, openRight)
        val sx = face.maps.w / size.width
        val lamp = ChestLight.lamp(face.maps.w, face.maps.h, (lampDx * u) * sx)
        with(paint) { front(lamp, floatArrayOf(eye.x * sx, eye.y * sx, shelfEye.distance * sx), u * sx) }
        // index.css .box .dup: the little gold tag for extra copies, at the foot of the box.
        copies?.let {
            val text = measurer.measure("×$it", TextStyle(fontFamily = roomKurale, fontSize = (8 * u).toSp(), lineHeight = (8 * u).toSp(),
                color = Color(0xFF3A1D06)))
            val tag = Size(text.size.width + 4 * u, text.size.height + 2 * u)
            val at = Offset((size.width - tag.width) / 2f, size.height - 2 * u - tag.height)
            drawRoundRect(Color.Black.copy(alpha = .5f), at + Offset(0f, u), tag, CornerRadius(3 * u))
            drawRoundRect(Color(0xE6F6D58E), at, tag, CornerRadius(3 * u))
            drawText(text, topLeft = at + Offset(2 * u, u))
        }
    })
}
