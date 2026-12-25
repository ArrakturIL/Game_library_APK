package app.nastolki.prototype.feature.shelves

import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Shader
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.nastolki.prototype.R
import app.nastolki.prototype.ui.FittedSceneText
import app.nastolki.prototype.ui.RoomCloseButton
import app.nastolki.prototype.ui.laid
import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt
import app.nastolki.prototype.ui.relief.ReliefLight
import app.nastolki.prototype.ui.rememberSheetPassage
import app.nastolki.prototype.ui.roomTitle

/**
 * The pulled-out drawer seen from above its front (owner, 25.12): the walls run away from the player, so everything in it
 * is [FAR] of its width at the back. Places are shares of the box, [box] wide and [left] from the edge; [lip] is where the front begins.
 */
internal class DrawerShape(val width: Dp, height: Dp) {
    val u: Dp = width / 384f
    val front: Dp = min(width * (546f / 1280f), height * .24f)
    val lip: Dp = height - front
    val left: Dp = u * 10f
    val box: Dp = u * 364f
    /** The cards at the front of the drawer. */
    val cards: Dp = box * (HOLE_RIGHT - HOLE_LEFT) - u * 4f
    val cardsLeft: Dp = left + box * HOLE_LEFT + u * 2f
    /** The wall with the letters, and how far its middle moves in at the back. */
    val wall: Dp = box * (1f - HOLE_RIGHT)
    val wallLeft: Dp = left + box * HOLE_RIGHT
    val wallShift: Dp = box * TAPER

    companion object {
        const val TAPER = .035f
        const val HOLE_LEFT = .035f
        const val HOLE_RIGHT = .885f
        const val FAR = 1f - 2f * TAPER / (HOLE_RIGHT - HOLE_LEFT)
        /** How wide a thing looks [way] of the way from the back (0) to the front (1). */
        fun shrink(way: Float): Float = FAR + (1f - FAR) * way.coerceIn(0f, 1f)
    }
}

/** The window the drawer comes out in: the room goes dark behind it. */
@Composable
internal fun CardDrawerWindow(close: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { ReliefLight {
        val passage = rememberSheetPassage()
        BoxWithConstraints(Modifier.fillMaxSize().drawBehind { drawRect(Color(0xFF0B0502), alpha = .82f * passage.eased) }
            .safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
            val u = maxWidth / 392f
            Box(Modifier.fillMaxSize().laid(passage, turn = 0f)) {
                Box(Modifier.fillMaxSize().padding(start = u * 4f, end = u * 4f, top = u * 26f, bottom = u * 3f), content = content)
                RoomCloseButton(close, Modifier.align(Alignment.TopEnd).offset(x = u * -13f).size(u * 44f))
            }
        }
    } }
}

/** The box itself: wooden walls with the lamp on their edges and the dark between them. */
@Composable
internal fun Modifier.drawerBox(shape: DrawerShape): Modifier {
    val wood = ImageBitmap.imageResource(R.drawable.room_drawer_wood)
    return drawWithCache {
        val left = shape.left.toPx()
        val w = shape.box.toPx()
        // The foot of the box hides behind the front.
        val foot = shape.lip.toPx() + shape.front.toPx() * .3f
        val lip = shape.lip.toPx()
        val taper = DrawerShape.TAPER
        fun x(near: Float, far: Float, y: Float) = left + w * (far + (near - far) * y / lip)
        val rim = shape.u.toPx() * 13f
        val outer = Path().apply {
            moveTo(x(0f, taper, 0f), 0f); lineTo(x(1f, 1f - taper, 0f), 0f)
            lineTo(x(1f, 1f - taper, foot), foot); lineTo(x(0f, taper, foot), foot); close()
        }
        val inner = Path().apply {
            val l = DrawerShape.HOLE_LEFT
            val r = DrawerShape.HOLE_RIGHT
            moveTo(x(l, l + taper, rim), rim); lineTo(x(r, r - taper, rim), rim)
            lineTo(x(r, r - taper, foot), foot); lineTo(x(l, l + taper, foot), foot); close()
        }
        val grain = ShaderBrush(BitmapShader(wood.asAndroidBitmap(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
            setLocalMatrix(Matrix().apply { val k = w * .62f / wood.width; setScale(k, k); postTranslate(left, 0f) })
        })
        val hair = shape.u.toPx()
        val lamp = Brush.verticalGradient(listOf(Color(0x52FFB35C), Color(0x14FFB35C), Color(0x00FFB35C)), 0f, lip * .5f)
        val hollow = Brush.verticalGradient(listOf(Color(0xF2090301), Color(0xDB0C0401)), 0f, lip)
        onDrawBehind {
            drawPath(outer, grain)
            drawPath(outer, lamp)
            drawPath(outer, Color(0x66FFC27A), style = Stroke(hair))
            drawPath(inner, hollow)
            // The edge of the boards: lit on the outside, dark where they go down.
            drawPath(inner, Color(0xB3000000), style = Stroke(hair * 3.5f))
            drawPath(inner, Color(0x40FFBE78), style = Stroke(hair * .8f))
        }
    }
}

/** The front of the drawer with its name in the brass frame. Cards behind it cannot be tapped through the wood. */
@Composable
internal fun BoxScope.DrawerFront(shape: DrawerShape, title: String) {
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(shape.front).pointerInput(Unit) { detectTapGestures { } }) {
        ReliefArt(Relief.DRAWER_FRONT, Modifier.fillMaxSize().drawBehind {
            val up = 16.dp.toPx()
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xA6140500)), -up, 0f),
                Offset(shape.left.toPx(), -up), androidx.compose.ui.geometry.Size(shape.box.toPx(), up * 1.3f))
        })
        // drawer_art.py WINDOW
        Box(Modifier.offset(x = shape.width * .306f, y = shape.front * .411f).size(shape.width * .412f, shape.front * .262f), Alignment.Center) {
            FittedSceneText(title, roomTitle.copy(color = Color(0xFF3A1C08), textAlign = TextAlign.Center,
                shadow = Shadow(Color(0x993A1C08), Offset.Zero, 1f)), 27f, 16f, shape.u.value, Modifier.width(shape.width * .38f))
        }
    }
}

/** A slip of the same card in front of the others: the questions and buttons of the drawer are written on it. */
@Composable
internal fun DrawerNote(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        ReliefArt(Relief.CARD, Modifier.matchParentSize())
        Box(Modifier.padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 5.dp)) { content() }
    }
}

@Composable
internal fun rememberDrawerShape(width: Dp, height: Dp): DrawerShape = remember(width, height) { DrawerShape(width, height) }
