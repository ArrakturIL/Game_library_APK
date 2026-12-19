package app.nastolki.prototype.feature.room.home3d

import android.graphics.Bitmap
import android.util.LruCache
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.covers.catalogCover
import app.nastolki.prototype.feature.shelves.chest.ChestCache
import app.nastolki.prototype.feature.shelves.chest.ChestLight
import app.nastolki.prototype.feature.shelves.chest.Plane
import app.nastolki.prototype.feature.shelves.chest.chestMaps
import app.nastolki.prototype.ui.RoomRect
import app.nastolki.prototype.ui.boxColors
import app.nastolki.prototype.ui.pwaHash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal const val HOME_SPINE_Z = .075f
internal const val HOME_SIDE_Z = .085f

private data class ChestFinish(val front: Bitmap, val label: Bitmap?)
private val finishes = object : LruCache<String, ChestFinish>(36 * 1024) {
    override fun sizeOf(key: String, value: ChestFinish) =
        (value.front.byteCount + (value.label?.byteCount ?: 0)) / 1024 + 1
}

/** Keep the #112 cubby finish and embossed lettering as distinct textures on the 3D chest. */
@Composable
internal fun Modifier.homeChest(game: GameDocument, slot: Int, unit: Float, visible: Boolean,
    light: Float, side: Boolean = false, lampDx: Float = 0f): Modifier {
    val room = LocalHomeRoom.current ?: return this
    val context = LocalContext.current.applicationContext
    val (body, _) = boxColors(game)
    val color = body.toArgb()
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val key = remember(game.id, slot, side) { Any() }
    val cover = if (side) game.fields().coverUrl else ""
    var rect by remember(key) { mutableStateOf<RoomRect?>(null) }
    var pixels by remember(key) { mutableStateOf(0 to 0) }
    val labelHeight = pixels.second * 2
    val labelWidth = pixels.first * 2
    val id = "${game.title}|${color}|${cover}|${side}|${labelWidth}×${labelHeight}|$lampDx"
    var finish by remember(id) { mutableStateOf(finishes.get(id)) }
    LaunchedEffect(id) {
        if (labelWidth < 8 || labelHeight < 8 || finish != null) return@LaunchedEffect
        val u = unit * density.density
        val photo = if (cover.isBlank()) null else withContext(Dispatchers.IO) { catalogCover(context, cover) }
        // Compose and Android's glyph caches cannot be shared across worker threads.
        val mask = if (photo != null) null else if (side) ChestCache.coverMask(game.title, labelWidth, labelHeight, u * 2f, measurer, density)
        else ChestCache.titleMask(game.title, labelWidth, labelHeight, u * 2f, measurer, density)
        finish = withContext(Dispatchers.Default) {
            finishes.get(id) ?: boxFinish(game.title, color, labelWidth, labelHeight, u * 2f, lampDx, photo, mask).also {
                finishes.put(id, it)
            }
        }
    }
    DisposableEffect(room, key) { onDispose { room.parts.remove(key) } }
    val r = rect
    val f = finish
    val z = if (side) HOME_SIDE_Z else HOME_SPINE_Z
    val draws = if (!visible || r == null || f == null) emptyList() else buildList {
        add(HomeDraw(if (side) "Side_$slot" else "Spine_$slot", r, z, if (side) .102f else .142f,
            light, image = f.front, lit = true))
        if (f.label != null) add(HomeDraw("Label_${if (side) 52 + slot else slot}", r, z + .0018f, .01f,
            light, image = f.label))
    }
    SideEffect { room.put(key, draws) }
    return onGloballyPositioned { coords ->
        val at = coords.positionInRoot() - room.origin
        pixels = coords.size.width to coords.size.height
        // A box can move to a partially visible row. Never let its mesh stick out of the cabinet mask.
        val clip = coords.boundsInRoot()
        rect = if (clip.height + 1f < pixels.second || clip.width + 1f < pixels.first) null else
            RoomRect(at.x, at.y, pixels.first.toFloat(), pixels.second.toFloat())
    }.drawWithContent { if (!room.shown || finish == null) drawContent() }
}

private fun boxFinish(title: String, color: Int, w: Int, h: Int, unit: Float, lampDx: Float,
    photo: Bitmap?, mask: Plane?): ChestFinish {
    if (photo != null) {
        val edge = minOf(photo.width, photo.height)
        val crop = Bitmap.createBitmap(photo, (photo.width - edge) / 2, (photo.height - edge) / 2, edge, edge)
        return ChestFinish(Bitmap.createScaledBitmap(crop, w, h, true), null)
    }
    val seed = pwaHash(title)
    val lamp = ChestLight.lamp(w, h, lampDx * unit)
    val eye = floatArrayOf(w / 2f, h / 2f, h * 16f)
    fun lit(text: Plane) = ChestLight.bake(chestMaps(seed, color, w, h, unit, text), lamp, eye, unit)
    val plain = lit(Plane(w, h))
    val label = mask?.let { raisedDecal(plain, lit(it), it, (unit * 3f).roundToInt()) }
    return ChestFinish(bitmap(plain, w, h), label?.let { bitmap(it, w, h) })
}

private fun bitmap(pixels: IntArray, w: Int, h: Int) =
    Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)

/** Limits the extra texture to the letters and their #112 relief halo, not the whole plaque. */
private fun raisedDecal(plain: IntArray, raised: IntArray, mask: Plane, halo: Int): IntArray {
    var left = mask.w
    var right = -1
    var top = mask.h
    var bottom = -1
    for (i in mask.v.indices) {
        if (mask.v[i] <= 0f) continue
        val x = i % mask.w
        val y = i / mask.w
        left = minOf(left, x); right = maxOf(right, x)
        top = minOf(top, y); bottom = maxOf(bottom, y)
    }
    val overlay = IntArray(plain.size)
    if (right < left) return overlay
    for (y in maxOf(0, top - halo)..minOf(mask.h - 1, bottom + halo)) {
        for (x in maxOf(0, left - halo)..minOf(mask.w - 1, right + halo)) {
            val i = y * mask.w + x
            if (raised[i] != plain[i]) overlay[i] = raised[i]
        }
    }
    return overlay
}
