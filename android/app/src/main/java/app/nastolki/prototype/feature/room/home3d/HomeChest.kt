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
import app.nastolki.prototype.feature.shelves.chest.Plane
import app.nastolki.prototype.feature.shelves.chest.chestMaps
import app.nastolki.prototype.ui.RoomRect
import app.nastolki.prototype.ui.boxColors
import app.nastolki.prototype.ui.pwaHash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal const val HOME_SPINE_Z = .075f
internal const val HOME_SIDE_Z = .085f

private data class ChestFinish(val front: Bitmap, val normal: Bitmap, val metal: Bitmap, val label: Bitmap?)
private val finishes = object : LruCache<String, ChestFinish>(36 * 1024) {
    override fun sizeOf(key: String, value: ChestFinish) =
        (value.front.byteCount + value.normal.byteCount + value.metal.byteCount + (value.label?.byteCount ?: 0)) / 1024 + 1
}

/** Same chest generator as #112, without its old stamped-in text: letters use a separate unlit 2× decal. */
@Composable
internal fun Modifier.homeChest(game: GameDocument, slot: Int, unit: Float, visible: Boolean,
    light: Float, side: Boolean = false): Modifier {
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
    val id = "${game.title}|${color}|${cover}|${side}|${labelWidth}×${labelHeight}"
    var finish by remember(id) { mutableStateOf(finishes.get(id)) }
    LaunchedEffect(id) {
        if (labelWidth < 8 || labelHeight < 8 || finish != null) return@LaunchedEffect
        val u = unit * density.density
        val photo = if (cover.isBlank()) null else withContext(Dispatchers.IO) { catalogCover(context, cover) }
        // Compose and Android's glyph caches cannot be shared across worker threads.
        val mask = if (photo != null) null else if (side) ChestCache.coverMask(game.title, labelWidth, labelHeight, u * 2f, measurer, density)
        else ChestCache.titleMask(game.title, labelWidth, labelHeight, u * 2f, measurer, density)
        finish = withContext(Dispatchers.Default) {
            finishes.get(id) ?: boxFinish(game.title, color, pixels.first, pixels.second, u, photo, mask).also {
                finishes.put(id, it)
            }
        }
    }
    DisposableEffect(room, key) { onDispose { room.parts.remove(key) } }
    SideEffect {
        val r = rect
        val f = finish
        val z = if (side) HOME_SIDE_Z else HOME_SPINE_Z
        room.put(key, if (!visible || r == null || f == null) emptyList() else buildList {
            add(HomeDraw(if (side) "Side_$slot" else "Spine_$slot", r, z, if (side) .102f else .142f,
                light, image = f.front, normal = f.normal, metal = f.metal, lit = true))
            if (f.label != null) add(HomeDraw("Label_${if (side) 52 + slot else slot}", r, z + .0018f, .01f,
                light, image = f.label))
        })
    }
    return onGloballyPositioned { coords ->
        val at = coords.positionInRoot() - room.origin
        pixels = coords.size.width to coords.size.height
        // A box can move to a partially visible row. Never let its mesh stick out of the cabinet mask.
        val clip = coords.boundsInRoot()
        rect = if (clip.height + 1f < pixels.second || clip.width + 1f < pixels.first) null else
            RoomRect(at.x, at.y, pixels.first.toFloat(), pixels.second.toFloat())
    }.drawWithContent { if (!room.shown || finish == null) drawContent() }
}

private fun boxFinish(title: String, color: Int, width: Int, height: Int, scale: Float, photo: Bitmap?, mask: Plane?): ChestFinish {
    val w = width.coerceAtLeast(4)
    val h = height.coerceAtLeast(4)
    val maps = chestMaps(pwaHash(title), color, w, h, scale, Plane(w, h))
    val base = if (photo == null) Bitmap.createBitmap(maps.albedo, w, h, Bitmap.Config.ARGB_8888) else {
        val side = minOf(photo.width, photo.height)
        val crop = Bitmap.createBitmap(photo, (photo.width - side) / 2, (photo.height - side) / 2, side, side)
        Bitmap.createScaledBitmap(crop, w, h, true)
    }
    val normals = IntArray(w * h) { i ->
        if (photo != null) 0xff8080ff.toInt() else {
            val rel = maps.relief[i]
            val nx = ((rel shr 16 and 255) / 127.5f) - 1f
            val ny = ((rel shr 8 and 255) / 127.5f) - 1f
            val nz = (127.5f * (1f + sqrt(max(0f, 1f - nx * nx - ny * ny)))).roundToInt()
            (rel and 0xffffff00.toInt()) or nz.coerceIn(0, 255)
        }
    }
    val text = mask?.let { m -> Bitmap.createBitmap(IntArray(m.w * m.h) { i ->
        ((m.v[i].coerceIn(0f, 1f) * 255).roundToInt() shl 24) or 0xF5CF84
    }, m.w, m.h, Bitmap.Config.ARGB_8888) }
    val metallic = IntArray(w * h) { i ->
        val level = if (photo == null) maps.relief[i] and 255 else 0
        0xffff0000.toInt() or ((209 - level / 2) shl 8) or level
    }
    return ChestFinish(base, Bitmap.createBitmap(normals, w, h, Bitmap.Config.ARGB_8888),
        Bitmap.createBitmap(metallic, w, h, Bitmap.Config.ARGB_8888), text)
}
