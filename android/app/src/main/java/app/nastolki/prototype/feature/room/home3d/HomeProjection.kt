package app.nastolki.prototype.feature.room.home3d

import app.nastolki.prototype.ui.RoomRect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan

internal data class HomePoint(val x: Float, val y: Float)
internal data class HomeTilt(val x: Float = 0f, val y: Float = 0f) {
    fun significantFrom(previous: HomeTilt) = max(abs(x - previous.x), abs(y - previous.y)) >= .002f
}
internal data class HomeVector(val x: Float, val y: Float, val z: Float) {
    operator fun minus(b: HomeVector) = HomeVector(x - b.x, y - b.y, z - b.z)
    fun dot(b: HomeVector) = x * b.x + y * b.y + z * b.z
    fun cross(b: HomeVector) = HomeVector(y * b.z - z * b.y, z * b.x - x * b.z, x * b.y - y * b.x)
    fun normalized(): HomeVector {
        val len = sqrt(dot(this))
        return HomeVector(x / len, y / len, z / len)
    }
}

/** The same camera drives the render, the 2D accessibility bounds and the physical touch projection. */
internal class HomeProjection(private val width: Float, private val height: Float) {
    companion object {
        const val FOV = 40.0
    }
    private val scale = width / 3.90f
    private val focal = height / (2f * tan(Math.toRadians(FOV * .5)).toFloat())
    private val distance = focal / scale
    private val origin = HomeVector(0f, 0f, 0f)

    fun eye(tilt: HomeTilt) = HomeVector(
        distance * .079f * tilt.x.coerceIn(-1f, 1f),
        distance * .060f * tilt.y.coerceIn(-1f, 1f),
        distance,
    )

    fun unproject(x: Float, y: Float, z: Float): HomeVector {
        val plane = (distance - z) / focal
        return HomeVector((x - width / 2f) * plane, (height / 2f - y) * plane, z)
    }

    /** The size of one screen pixel in the room at the depth [z]. */
    fun perPixel(z: Float) = (distance - z) / focal

    /** How far a thing at [z] shrinks when it is moved back to [to]. */
    fun shrink(z: Float, to: Float) = (distance - z) / (distance - to)

    fun project(v: HomeVector, tilt: HomeTilt): HomePoint {
        val eye = eye(tilt)
        val forward = (origin - eye).normalized()
        val right = forward.cross(HomeVector(0f, 1f, 0f)).normalized()
        val up = right.cross(forward)
        val ray = v - eye
        val k = focal / ray.dot(forward)
        return HomePoint(width / 2f + ray.dot(right) * k, height / 2f - ray.dot(up) * k)
    }

    fun projected(box: RoomRect, z: Float, tilt: HomeTilt): RoomRect {
        val points = corners(box, z, tilt)
        val left = points.minOf(HomePoint::x)
        val right = points.maxOf(HomePoint::x)
        val top = points.minOf(HomePoint::y)
        val bottom = points.maxOf(HomePoint::y)
        return RoomRect(left, top, right - left, bottom - top)
    }

    fun pickable(box: RoomRect, z: Float, tilt: HomeTilt, tap: HomePoint): Boolean {
        val points = corners(box, z, tilt)
        var low = 0f
        var high = 0f
        points.indices.forEach { i ->
            val from = points[i]
            val to = points[(i + 1) % points.size]
            val cross = (to.x - from.x) * (tap.y - from.y) - (to.y - from.y) * (tap.x - from.x)
            low = min(low, cross)
            high = max(high, cross)
        }
        return low >= -.01f || high <= .01f
    }

    private fun corners(b: RoomRect, z: Float, tilt: HomeTilt) = listOf(
        unproject(b.left, b.top, z), unproject(b.right, b.top, z),
        unproject(b.right, b.bottom, z), unproject(b.left, b.bottom, z),
    ).map { project(it, tilt) }
}
