package app.nastolki.prototype.ui.relief

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import app.nastolki.prototype.R
import app.nastolki.prototype.ui.LocalRoomLeans
import app.nastolki.prototype.ui.LocalRoomShown
import app.nastolki.prototype.ui.RoomArt
import app.nastolki.prototype.ui.rememberRoomTilt
import java.lang.ref.SoftReference

/**
 * What the sheets are made of. [depth]: dp from the lowest to the highest point; [rest]: the height its words lie at;
 * [lift]: how high the thing
 * lies over what is under it (a share of the depth); [shadow]: how dark its shadow there is.
 */
internal enum class Relief(val art: Int, val map: Int, val depth: Float, val rest: Float, val lift: Float, val shadow: Float) {
    PANEL(R.drawable.room_panel, R.drawable.relief_panel, 12f, 0f, .5f, .6f),
    FOLDER(R.drawable.room_folder, R.drawable.relief_folder, 9f, .05f, .5f, .6f),
    FOLDER_PAGE(R.drawable.room_folder_page, R.drawable.relief_folder_page, 9f, .05f, .12f, .5f),
    LEDGER(R.drawable.room_ledger, R.drawable.relief_ledger, 10f, .12f, .5f, .6f),
    RIBBON(R.drawable.room_ribbon, R.drawable.relief_ribbon, 3f, .4f, .8f, .6f),
    CARD(R.drawable.room_kc_card, R.drawable.relief_kc_card, 5.5f, .55f, .5f, .5f),
    TAB(R.drawable.room_kc_tab, R.drawable.relief_kc_tab, 5f, .55f, .5f, .55f),
    DRAWER_FRONT(R.drawable.room_drawer_front, R.drawable.relief_drawer_front, 9f, .25f, .8f, .8f),
    PLAQUE(R.drawable.room_plaque, R.drawable.relief_plaque, 5f, .3f, .5f, .55f),
    NAMEPLATE(R.drawable.room_nameplate, R.drawable.relief_nameplate, 5f, .3f, .7f, .6f),
    MEDALLION(R.drawable.room_roundbtn, R.drawable.relief_roundbtn, 4.5f, .28f, .2f, .55f),
    MEDAL(R.drawable.room_medal, R.drawable.relief_medal, 5f, .7f, .4f, .6f),
    LACQUER(R.drawable.room_redbtn, R.drawable.relief_redbtn, 6f, .7f, .4f, .55f),
    SCOREPAD(R.drawable.play_scorepad, R.drawable.relief_scorepad, 14f, .3f, .4f, .65f),
    NOTE(R.drawable.room_note, R.drawable.relief_note, 5f, .5f, 1.2f, .5f),
}

/** Corners that keep their shape while the middle stretches: [art] pixels of the painting shown as [screen] pixels. */
internal data class ReliefSlice(val art: Offset, val screen: Offset)

/** How the phone leans over the sheet; null where nobody provided the lamp, then things are lit from straight above. */
internal val LocalReliefTilt = compositionLocalOf<State<Offset>?> { null }

/** One lamp for everything on this sheet. The room behind it stands still; the sheet in front leans with the phone. */
@Composable
internal fun ReliefLight(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalRoomLeans provides true, LocalRoomShown provides true) {
        val tilt = rememberRoomTilt()
        CompositionLocalProvider(LocalReliefTilt provides tilt, content = content)
    }
}

/** A painted thing with real height; only the top [shown] of it is drawn when another covers the rest. Before Android 13 it stays the painting it was.
 *  [dye]: the same thing out of another sheet of paper. */
@Composable
internal fun ReliefArt(relief: Relief, modifier: Modifier = Modifier, shown: Dp = Dp.Infinity, dye: ColorMatrixColorFilter? = null) {
    val paint = rememberRelief(relief)?.also { it.dye(dye) }
    if (paint == null) RoomArt(relief.art, modifier, ContentScale.FillBounds)
    else Spacer(modifier.relief(paint, shown = shown))
}

/** Null where the phone cannot light it. */
@Composable
internal fun rememberRelief(relief: Relief): ReliefPaint? {
    val resources = LocalContext.current.resources
    val tilt = LocalReliefTilt.current
    return remember(relief, resources, tilt) { ReliefPaint.of(resources, relief, tilt) }
}

/** Draws [paint] behind this element, exactly as large; the shadow falls past the edges. */
internal fun Modifier.relief(paint: ReliefPaint, slice: ReliefSlice? = null, shown: Dp = Dp.Infinity): Modifier =
    onPlaced { paint.place = it }.drawBehind { with(paint) { draw(size, slice, shown.toPx()) } }

/** The lamp in the element's own pixels, and how far the eye leans over it. */
internal class ReliefLamp(val x: Float, val y: Float, val z: Float, val lean: Offset)

/** How much of the painted darkness a shadow really has: a moving one looks heavier than a still one. */
private const val SOFT = .7f

/** A phone is held at about forty degrees: that is the resting place. */
private const val HELD = .82f

/** The lamp hangs over the top of the window and swings with the phone's [tilt]; [size] stands in before layout. */
internal fun lampOver(place: LayoutCoordinates?, size: Size, tilt: Offset): ReliefLamp {
    val at = place?.takeIf { it.isAttached }
    val root = at?.findRootCoordinates()?.size
    val from = at?.positionInRoot() ?: Offset.Zero
    val w = root?.width?.toFloat() ?: size.width
    val h = root?.height?.toFloat() ?: size.height
    val y = (tilt.y + HELD).coerceIn(-.4f, HELD)
    return ReliefLamp(w * (.5f + tilt.x * .24f) - from.x, h * (-.05f + y * .1f) - from.y, w * .9f, Offset(tilt.x * .36f, y * .25f))
}

internal class ReliefPaint private constructor(
    private val relief: Relief, private val shader: RuntimeShader, private val paint: Paint, private val art: Bitmap,
    private val tilt: State<Offset>?,
) {
    var place: LayoutCoordinates? = null

    fun dye(filter: ColorMatrixColorFilter?) { paint.colorFilter = filter }

    /** [whole]: the size of the thing; only its top [shown] pixels are drawn when another one covers the rest. */
    @RequiresApi(33)
    private fun uniforms(whole: Size, slice: ReliefSlice?, density: Float) {
        val lamp = lampOver(place, whole, tilt?.value ?: Offset.Zero)
        shader.setFloatUniform("size", whole.width, whole.height)
        shader.setFloatUniform("artSize", art.width.toFloat(), art.height.toFloat())
        shader.setFloatUniform("slice", slice?.art?.x ?: 0f, slice?.art?.y ?: 0f, slice?.screen?.x ?: 0f, slice?.screen?.y ?: 0f)
        shader.setFloatUniform("depth", relief.depth * density)
        shader.setFloatUniform("rest", relief.rest)
        shader.setFloatUniform("lean", lamp.lean.x, lamp.lean.y)
        shader.setFloatUniform("lamp", lamp.x, lamp.y, lamp.z)
        shader.setFloatUniform("drop", relief.lift, relief.shadow * SOFT)
        shader.setFloatUniform("calm", if (relief == Relief.PLAQUE) 1f else 0f)
    }

    fun DrawScope.draw(whole: Size, slice: ReliefSlice?, shown: Float) {
        if (Build.VERSION.SDK_INT < 33 || whole.width < 1f || whole.height < 1f) return
        uniforms(whole, slice, density)
        val margin = relief.depth * density * (1.4f + relief.lift)
        val bottom = minOf(whole.height + margin, shown)
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            // A picture taken of the window is drawn without the graphics chip, and that one refuses shaders with an exception.
            if (canvas.isHardwareAccelerated) canvas.drawRect(-margin, -margin, whole.width + margin, bottom, paint)
            else canvas.drawBitmap(art, null, RectF(0f, 0f, whole.width, whole.height), null)
        }
    }

    companion object {
        private val pictures = HashMap<Int, SoftReference<Bitmap>>()

        fun of(resources: Resources, relief: Relief, tilt: State<Offset>?): ReliefPaint? {
            if (Build.VERSION.SDK_INT < 33) return null
            return runCatching {
                val art = picture(resources, relief.art)
                val shader = RuntimeShader(RELIEF_SHADER)
                shader.setInputShader("art", smooth(art))
                shader.setInputShader("heights", smooth(picture(resources, relief.map)))
                ReliefPaint(relief, shader, Paint(Paint.FILTER_BITMAP_FLAG).also { it.shader = shader }, art, tilt)
            }.onFailure { Log.w("Relief", "$relief stays painted", it) }.getOrNull()
        }

        /** Inside another shader the paint's own filtering does not count: without this every edge is a staircase. */
        @RequiresApi(33)
        private fun smooth(picture: Bitmap) = BitmapShader(picture, Shader.TileMode.DECAL, Shader.TileMode.DECAL)
            .apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }

        /** Each painting is decoded once, however many cards show it. */
        private fun picture(resources: Resources, id: Int): Bitmap = synchronized(pictures) {
            pictures[id]?.get() ?: checkNotNull(BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inScaled = false }))
                .also { pictures[id] = SoftReference(it) }
        }
    }
}
