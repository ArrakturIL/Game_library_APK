package app.nastolki.prototype.feature.room.home3d

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.ui.RoomRect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.roundToInt

/** Nodes Print_0… in home_room.glb. */
internal const val HOME_PRINTS = 40
/** Room around the words for their outline, their shadow and the tails that hang out of the line. */
private val MARGIN = 8.dp
/** Larger pieces of text are taken at the screen's own resolution, the rest at twice that. */
private const val LARGE = 260_000f

/** One word or glyph on its thing: where it stands and the picture of it. */
private class HomePrint(val slot: Int?) {
    var at: Offset? = null
    var margin = 0f
    var scale = 1f
    var picture by mutableStateOf<Bitmap?>(null)
    var failed by mutableStateOf(false)
    var push: () -> Unit = {}

    fun rect(image: Bitmap, scale: Float): RoomRect? = at?.let {
        RoomRect(it.x - margin, it.y - margin, image.width / scale, image.height / scale)
    }

    /** [scale] of the picture that is shown now: the next one may be taken at another. */
    var shownScale = 1f

    suspend fun take(layer: GraphicsLayer) {
        val by = scale
        try {
            val next = layer.toImageBitmap().asAndroidBitmap().let { withContext(Dispatchers.Default) { printed(it) } }
            if (picture?.sameAs(next) == true) return
            shownScale = by
            picture = next
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
        push()
    }
}

/**
 * Words and glyphs as pictures on the models themselves. Drawn by Compose over the 3D view they came a frame or two
 * out of step with it and jumped by whole pixels, so ticks and captions twitched whenever the phone leaned (owner, 22.12).
 * [tabletop]: the object on the table they belong to; [alpha]: how faint they are, a layer above does not count here.
 */
@Composable
internal fun Modifier.homePrint(z: Float, tabletop: String? = null, alpha: Float = 1f, arrives: Boolean = false): Modifier {
    val room = LocalHomeRoom.current ?: return this
    val stage = LocalHomeStage.current
    val print = remember(room) { HomePrint(room.takePrint()) }
    val layer = rememberGraphicsLayer()
    val drawn = remember { Channel<Unit>(Channel.CONFLATED) }
    LaunchedEffect(print, layer) { for (again in drawn) print.take(layer) }
    DisposableEffect(room, print) {
        onDispose { room.parts.remove(print); print.slot?.let(room::freePrint) }
    }
    print.push = {
        val image = print.picture
        val at = print.at
        val slot = print.slot
        room.put(print, if (slot == null || at == null || print.failed) emptyList() else listOf(HomeDraw("Print_$slot",
            image?.let { print.rect(it, print.shownScale) } ?: RoomRect(at.x, at.y, 1f, 1f), z + if (stage != null) .006f else 0f, .01f, alpha,
            image = image, arrives = arrives, bare = image == null, staged = stage != null, on = tabletop.orEmpty())))
    }
    SideEffect { print.push() }
    return onGloballyPositioned { coords ->
        print.at = room.placeOf(coords, stage)
        print.push()
    }.graphicsLayer().drawWithContent {
        val margin = MARGIN.toPx()
        val width = size.width + 2f * margin
        val height = size.height + 2f * margin
        val by = if (width * height > LARGE) 1f else 2f
        print.margin = margin
        print.scale = by
        if (print.slot != null && size.width >= 1f && size.height >= 1f) {
            layer.record(IntSize(ceil(width * by).toInt(), ceil(height * by).toInt())) {
                scale(by, by, Offset.Zero) { translate(margin, margin) { this@drawWithContent.drawContent() } }
            }
            drawn.trySend(Unit)
        }
        // Over the 3D room nothing is drawn, not even for the moment before the picture is ready: it would hang beside its plate.
        if (!room.shown || print.slot == null || print.failed) drawContent()
    }
}

/** The picture as the scene needs it, see [printPixels]. */
internal fun printed(shot: Bitmap): Bitmap {
    val soft = shot.copy(Bitmap.Config.ARGB_8888, false)
    val px = IntArray(soft.width * soft.height)
    soft.getPixels(px, 0, soft.width, 0, 0, soft.width, soft.height)
    return Bitmap.createBitmap(soft.width, soft.height, Bitmap.Config.ARGB_8888).apply {
        // The material multiplies by the coverage itself.
        isPremultiplied = false
        setPixels(printPixels(px, soft.width, soft.height), 0, width, 0, 0, width, height)
    }
}

/**
 * The scene blends in linear light and the screen in its own: light words would come out bolder and their shadows
 * thinner. The coverage is bent so that both look as Compose drew them. Clear pixels take the colour of a neighbour,
 * otherwise the edges turn dark when the picture is sampled between pixels.
 */
internal fun printPixels(px: IntArray, w: Int, h: Int): IntArray {
    val light = FloatArray(256) { (it / 255f).pow(2.2f) }
    val dark = FloatArray(256) { 1f - (1f - it / 255f).pow(2.2f) }
    return IntArray(px.size) { i ->
        val c = px[i]
        val a = c ushr 24
        if (a == 0) {
            val x = i % w
            val near = when {
                x > 0 && px[i - 1] ushr 24 != 0 -> px[i - 1]
                x < w - 1 && px[i + 1] ushr 24 != 0 -> px[i + 1]
                i >= w && px[i - w] ushr 24 != 0 -> px[i - w]
                i < w * (h - 1) && px[i + w] ushr 24 != 0 -> px[i + w]
                else -> 0
            }
            near and 0xFFFFFF
        } else {
            val luma = (.299f * (c shr 16 and 255) + .587f * (c shr 8 and 255) + .114f * (c and 255)) / 255f
            ((luma * light[a] + (1f - luma) * dark[a]) * 255f).roundToInt().coerceIn(0, 255) shl 24 or (c and 0xFFFFFF)
        }
    }
}
