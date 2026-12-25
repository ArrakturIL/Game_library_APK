package app.nastolki.prototype.feature.room.home3d

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.covers.catalogCover
import app.nastolki.prototype.feature.shelves.SpineGold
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

internal const val HOME_SPINE_Z = 0f
/** Well behind the uprights (.17): their shadow crosses the box, and the cubby's walls show around it. */
internal const val HOME_SIDE_Z = -.06f

/** Everything the look of one box depends on: the same spec asked for twice is baked once. */
internal data class HomeChestSpec(val title: String, val color: Int, val cover: String, val side: Boolean,
    val width: Int, val height: Int, val unit: Float, val lampDx: Float)

internal data class ChestFinish(val front: Bitmap, val label: Bitmap?)

/** Bakes the painted fronts and lettering, and keeps about a dozen rows of them around the one on screen. */
internal class HomeChestBaker(private val context: Context, private val density: Density, private val measurer: TextMeasurer) {
    fun ready(spec: HomeChestSpec): ChestFinish? = finishes.get(spec)

    suspend fun bake(spec: HomeChestSpec): ChestFinish {
        finishes.get(spec)?.let { return it }
        withContext(Dispatchers.IO) { ChestDisk.read(context, spec) }?.let { finishes.put(spec, it); return it }
        val (w, h) = spec.width to spec.height
        val photo = if (spec.cover.isBlank()) null else withContext(Dispatchers.IO) { catalogCover(context, spec.cover) }
        // Compose and Android's glyph caches cannot be shared across worker threads.
        val mask = if (photo != null) null else if (spec.side) ChestCache.coverMask(spec.title, w, h, spec.unit, measurer, density)
        else ChestCache.titleMask(spec.title, w, h, spec.unit, measurer, density)
        return withContext(Dispatchers.Default) {
            finishes.get(spec) ?: boxFinish(spec.title, spec.color, w, h, spec.unit, spec.lampDx, photo, mask)
                .also {
                    finishes.put(spec, it)
                    if (photo != null || spec.cover.isBlank()) ChestDisk.write(context, spec, it)
                }
        }
    }

    private companion object {
        // At the S24's full resolution a row of eight boxes takes 7 MB; 36 MB lost rows while scrolling back.
        val finishes = object : LruCache<HomeChestSpec, ChestFinish>(96 * 1024) {
            override fun sizeOf(key: HomeChestSpec, value: ChestFinish) =
                (value.front.byteCount + (value.label?.byteCount ?: 0)) / 1024 + 1
        }
    }
}

@Composable
internal fun rememberHomeChestBaker(): HomeChestBaker {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    return remember(context, density, measurer) { HomeChestBaker(context, density, measurer) }
}

/** Twice the screen's resolution: the lettering is a texture, and the camera may come closer. */
internal fun homeChestSpec(game: GameDocument, color: Int, side: Boolean, width: Int, height: Int, unitPx: Float, lampDx: Float) =
    HomeChestSpec(game.title, color, if (side) game.fields().coverUrl else "", side, width * 2, height * 2, unitPx * 2f, lampDx)

private class ChestPlace { var rect: RoomRect? = null; var push: () -> Unit = {} }

/** Keep the #112 cubby finish and embossed lettering as distinct textures on the 3D chest. */
@Composable
internal fun Modifier.homeChest(game: GameDocument, slot: Int, unit: Float, visible: Boolean,
    light: Float, side: Boolean = false, lampDx: Float = 0f): Modifier {
    val room = LocalHomeRoom.current ?: return this
    val stage = LocalHomeStage.current
    val baker = rememberHomeChestBaker()
    val (body, _) = boxColors(game)
    val u = unit * LocalDensity.current.density
    val key = remember(game.id, slot, side) { Any() }
    val place = remember(key) { ChestPlace() }
    var pixels by remember(key) { mutableStateOf(0 to 0) }
    val spec = remember(game, body, side, pixels, u, lampDx) {
        homeChestSpec(game, body.toArgb(), side, pixels.first, pixels.second, u, lampDx)
    }
    var finish by remember(spec) { mutableStateOf(baker.ready(spec)) }
    LaunchedEffect(spec) {
        if (spec.width >= 8 && spec.height >= 8 && finish == null) finish = baker.bake(spec)
    }
    DisposableEffect(room, key) { onDispose { room.parts.remove(key) } }
    val f = finish
    place.push = {
        val r = place.rect
        room.put(key, if (!visible || r == null) emptyList() else chestDraws(slot, side, r, light, f, body.toArgb()))
    }
    SideEffect { place.push() }
    return onGloballyPositioned { coords ->
        val at = room.placeOf(coords, stage)
        pixels = coords.size.width to coords.size.height
        // Straight from the layout, the whole box even in a half-visible row: it must slide with the shelf under it
        // in the same frame, and the scene's masks cut what is past the crown and the plinth.
        place.rect = RoomRect(at.x, at.y, coords.size.width.toFloat(), coords.size.height.toFloat())
        place.push()
    }.drawWithContent { if (!room.shown) drawContent() }
}

private val unpaintedBoxes = mutableMapOf<Int, Bitmap>()

/** A box whose finish is still being baked is already a solid one of its colour, not the flat drawing of 2D times. */
private fun unpainted(color: Int): Bitmap = unpaintedBoxes.getOrPut(color) {
    // As dark as the leather is going to be, otherwise the row flashes when its finish arrives.
    fun worn(shift: Int) = ((color shr shift and 255) * .42f + 12f).roundToInt() shl shift
    Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor((255 shl 24) or worn(16) or worn(8) or worn(0)) }
}

private fun chestDraws(slot: Int, side: Boolean, rect: RoomRect, light: Float, finish: ChestFinish?, color: Int) = buildList {
    val z = if (side) HOME_SIDE_Z else HOME_SPINE_Z
    add(HomeDraw(if (side) "Side_$slot" else "Spine_$slot", rect, z, if (side) .24f else .20f,
        light, image = finish?.front ?: unpainted(color), lit = true, bare = finish == null))
    if (finish?.label != null) add(HomeDraw("Label_${if (side) 52 + slot else slot}", rect, z + .002f, .01f,
        light, image = finish.label))
}

/**
 * The spine of a box as it stands on the shelf, laid on its side for the edge of the same box on the table
 * (owner, 22.12: they must match): [long] px along the title. Call it on the main
 * thread, where text may be drawn; the slow part of the baking goes elsewhere.
 */
internal suspend fun homeSpineStrip(title: String, color: Int, long: Int, thickness: Float, measurer: TextMeasurer, density: Density): Bitmap {
    val w = (long * thickness).roundToInt()
    val unit = long / HOME_SPINE_HEIGHT
    val mask = ChestCache.titleMask(title, w, long, unit, measurer, density)
    return withContext(Dispatchers.Default) { laid(boxFinish(title, color, w, long, unit, 0f, null, mask), w, long) }
}

private fun laid(finish: ChestFinish, w: Int, long: Int): Bitmap {
    val strip = Bitmap.createBitmap(long, w, Bitmap.Config.ARGB_8888)
    // The title climbs the standing spine; a quarter turn to the right makes it read along the table.
    Canvas(strip).apply {
        translate(long.toFloat(), 0f)
        rotate(90f)
        drawBitmap(finish.front, 0f, 0f, null)
        finish.label?.let { drawBitmap(it, 0f, 0f, null) }
    }
    return strip
}

private fun boxFinish(title: String, color: Int, w: Int, h: Int, unit: Float, lampDx: Float,
    photo: Bitmap?, mask: Plane?): ChestFinish {
    if (photo != null) {
        return ChestFinish(sideCoverFinish(photo, color, w, h), null)
    }
    val seed = pwaHash(title)
    val lamp = ChestLight.lamp(w, h, lampDx * unit)
    val eye = floatArrayOf(w / 2f, h / 2f, h * 16f)
    val plain = ChestLight.bake(chestMaps(seed, color, w, h, unit, Plane(w, h)), lamp, eye, unit)
    val label = mask?.let { crispFoil(it, (unit * .26f).roundToInt().coerceAtLeast(1)) }
    return ChestFinish(bitmap(plain, w, h), label?.let { bitmap(it, w, h) })
}

private fun bitmap(pixels: IntArray, w: Int, h: Int) =
    Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)

/** Separate foil color and coverage: the lamp can shade the box, not blur its letters. */
internal fun crispFoil(mask: Plane, edge: Int): IntArray {
    val gold = SpineGold.toArgb()
    return IntArray(mask.w * mask.h) { i ->
        val fill = mask.v[i]
        if (fill > 0f) ((fill * 255f).roundToInt() shl 24) or (gold and 0xFFFFFF)
        else if (i % mask.w >= edge && i / mask.w >= edge) {
            val shadow = mask.v[i - edge * (mask.w + 1)]
            ((shadow * 184f).roundToInt() shl 24) or 0x1A0D05
        } else 0
    }
}
