package app.nastolki.prototype.feature.room.home3d

import android.graphics.Bitmap
import app.nastolki.prototype.feature.room.BoxFlight
import app.nastolki.prototype.feature.room.BoxPose
import app.nastolki.prototype.feature.room.P3
import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomRect
import kotlin.math.PI
import kotlin.math.sin

/** A position that no upright rectangle describes: a column-major matrix from a unit mesh to the room. */
internal class HomeModel(val m: FloatArray)

/** Where the box of the opened game is; [paint] are its lid, spine and sides. */
internal class HomeOpenBox(val flight: BoxFlight, val paint: List<Bitmap?>, val progress: () -> Float, val land: () -> Float)

/** The filter objects that serve the opened game as well, and the place of each on the stage. */
internal val OPENED_ICONS = listOf("Meeple" to (11f to 365f), "Hourglass" to (11f to 460f), "Weight" to (337f to 365f), "Age" to (337f to 460f))
internal val OPENED_MEDALS = listOf(54f to 365f, 54f to 460f, 289f to 365f, 289f to 460f)
private val SWEPT = listOf("Cards", "Played", "Owner", "Die")
private const val MEDAL_DEPTH = .22f

private fun part(t: Float, from: Float, to: Float) = BoxFlight.ease(((t - from) / (to - from)).coerceIn(0f, 1f))

/**
 * The table of an opened game (stage 2 of the 3D room). Everything is a function of the progress of the opening, so the
 * way back is the same film in reverse: the filter objects walk to their places by the box, the others are swept off
 * towards the player, the medals slide in from the sides, and the box comes over from its shelf.
 */
internal class HomeOpened(private val layout: RoomLayout, private val px: Float, private val origin: HomePoint) {
    private fun place(r: RoomRect) = RoomRect(origin.x + r.left * px, origin.y + r.top * px, r.width * px, r.height * px)

    fun icon(node: String): RoomRect {
        val (x, y) = OPENED_ICONS.first { it.first == node }.second
        return homeArtBounds(node, place(layout.rect(x, y + layout.selectedMid, 39f, 45f)), line = false)
    }

    fun medal(i: Int): RoomRect {
        val (x, y) = OPENED_MEDALS[i]
        return homeArtBounds("Played", place(layout.rect(x, y + layout.selectedMid, 44f, 44f)))
    }

    /** [from]: how the objects stood on the table when the game was picked. [table] is where the table is now. */
    fun props(p: HomeProjection, t: Float, table: HomeDraw, from: Map<String, HomeDraw>, seat: (HomeDraw) -> HomeDraw): List<HomeDraw> = buildList {
        val unit = layout.unit * px
        for ((node, _) in OPENED_ICONS) {
            val e = part(t, .04f, .90f)
            val end = seat(HomeDraw(node, icon(node), .60f, .125f, lit = true))
            val start = from[node] ?: continue
            add(end.copy(rect = start.rect.to(end.rect, e).lifted(.10f * hop(e)), z = start.z + (end.z - start.z) * e + .45f * hop(e),
                depth = start.depth + (end.depth - start.depth) * e, light = start.light + (1f - start.light) * e))
        }
        for (node in SWEPT) {
            val start = from[node] ?: continue
            val e = part(t, 0f, .62f)
            if (e < 1f) add(start.copy(rect = start.rect.copy(top = start.rect.top + e * 330f * unit), z = start.z + .4f * (e * 5f).coerceAtMost(1f)))
        }
        for (i in OPENED_MEDALS.indices) {
            val e = part(t, .42f + .06f * (i % 2), .94f + .06f * (i % 2))
            if (e <= 0f) continue
            val side = if (i < 2) -1f else 1f
            val rect = medal(i)
            add(coin(p, table, "Stat_$i", rect.copy(left = rect.left + side * 130f * unit * (1f - e)), .5f * hop(e)))
        }
    }

    /** Lies flat on the slope of the felt, yet drawn as the full circle of the artwork when the phone is still. */
    private fun coin(p: HomeProjection, table: HomeDraw, node: String, rect: RoomRect, lift: Float): HomeDraw {
        val felt = FeltPlane(p, table)
        val n = felt.normal
        // The mesh of the medal takes .284 of its depth.
        val at = felt.under(p, rect.centerX, rect.centerY, MEDAL_DEPTH * .284f + lift)
        val side = p.perPixel(at.z)
        val h = rect.height * side
        return HomeDraw(node, rect, at.z, MEDAL_DEPTH, lit = true, model = HomeModel(floatArrayOf(rect.width * side, 0f, 0f, 0f,
            0f, h, -h / felt.rise, 0f, 0f, n.y * MEDAL_DEPTH, n.z * MEDAL_DEPTH, 0f, at.x, at.y, at.z, 1f)))
    }

    private fun hop(e: Float) = sin(PI.toFloat() * e)
    private fun RoomRect.lifted(k: Float) = copy(top = top - k * 100f * layout.unit * px)
}

/** On the table the lid faces the lamp and the spine turns away from it: this keeps the colours of their pictures. */
private val LYING_LIGHT = floatArrayOf(.66f, 2.3f, 1.4f)

/** The three parts of the box, flying as [BoxFlight] says and lying on the felt of [table] at the end. */
internal fun homeOpenBox(p: HomeProjection, box: HomeOpenBox, table: HomeDraw, width: Float, height: Float): List<HomeDraw> {
    val t = box.progress().coerceIn(0f, 1f)
    val flight = box.flight
    val rest = flight.pose(1f, 1f)
    // The plane whose pixels the flight is counted in: the shelf at first, at the end one that puts the box on the cloth.
    val felt = FeltPlane(p, table)
    fun clear(z: Float) = felt.above(HomeVector(0f, (height / 2f - rest.y) * p.perPixel(z), z)) - flight.t * rest.scale * p.perPixel(z) / 2f
    val onFelt = clear(0f) / (clear(0f) - clear(1f))
    val start = flight.pose(0f, 1f)
    val inShelf = HOME_SPINE_Z - flight.h * start.scale * p.perPixel(HOME_SPINE_Z) / 2f
    val e = part(t, .22f, 1f)
    val plane = inShelf + (onFelt - inShelf) * e

    // Centre the resting box on its place by what it really covers on the screen: the lid and the spine below it.
    val seen = flight.corners(rest).map { room(p, it, onFelt, width, height).let { v -> p.project(v, HomeTilt()) } }
    val settle = rest.x - (seen.minOf(HomePoint::x) + seen.maxOf(HomePoint::x)) / 2f to rest.y - (seen.minOf(HomePoint::y) + seen.maxOf(HomePoint::y)) / 2f
    // The flight places the middle of the box; on the shelf it is the spine in front of it that has to match.
    val near = p.perPixel(HOME_SPINE_Z) / p.perPixel(inShelf)
    val k = near + (1f - near) * e
    val pose = flight.pose(t, box.land(), settle).let {
        BoxPose(width / 2f + (it.x - width / 2f) * k, height / 2f + (it.y - height / 2f) * k, it.z, it.scale * k, it.q)
    }
    val model = HomeModel(boxMatrix(p, flight, pose, plane, width, height))
    val rect = RoomRect(pose.x, pose.y, 1f, 1f)
    return listOf("Open_Cover", "Open_Spine", "Open_Body").mapIndexed { i, node ->
        HomeDraw(node, rect, plane, 1f, light = 1f + (LYING_LIGHT[i] - 1f) * e, lit = true, image = box.paint[i], model = model)
    }
}

/** The flight counts pixels right, down and towards the viewer; the room has up instead of down. */
private fun room(p: HomeProjection, v: P3, plane: Float, width: Float, height: Float): HomeVector {
    val k = p.perPixel(plane)
    return HomeVector((v.x - width / 2f) * k, (height / 2f - v.y) * k, plane + v.z * k)
}

private fun boxMatrix(p: HomeProjection, flight: BoxFlight, pose: BoxPose, plane: Float, width: Float, height: Float): FloatArray {
    val k = p.perPixel(plane) * pose.scale
    fun axis(v: P3) = pose.q.rotate(v).let { floatArrayOf(it.x * k, -it.y * k, it.z * k) }
    val x = axis(P3(flight.w, 0f, 0f))
    val y = axis(P3(0f, -flight.h, 0f))
    val z = axis(P3(0f, 0f, flight.t))
    val at = room(p, P3(pose.x, pose.y, pose.z), plane, width, height)
    // The mesh has its lid at zero and its foot at -1, the flight turns the box about its middle.
    return floatArrayOf(x[0], x[1], x[2], 0f, y[0], y[1], y[2], 0f, z[0], z[1], z[2], 0f,
        at.x + z[0] / 2f, at.y + z[1] / 2f, at.z + z[2] / 2f, 1f)
}
