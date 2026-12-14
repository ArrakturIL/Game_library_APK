package app.nastolki.prototype.feature.room

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Projection of the web #cube lid at rest, relative to the untransformed 140px square. */
internal fun pwaLidCorners(): FloatArray {
    val xRotation = 50 * PI / 180
    val zRotation = -8 * PI / 180
    val cx = cos(xRotation)
    val sx = sin(xRotation)
    val cz = cos(zRotation)
    val sz = sin(zRotation)
    val points = intArrayOf(0, 0, 140, 0, 140, 140, 0, 140)
    return FloatArray(8).also { projected ->
        for (i in 0 until 8 step 2) {
            val x = points[i] - 70
            val y = points[i + 1] - 70
            val rx = x * cz - y * sz
            val ry = x * sz + y * cz
            val top = 70 + cx * ry - sx * 24
            val depth = sx * ry + cx * 24
            val perspective = 520 / (520 - depth)
            projected[i] = (70 + rx * perspective).toFloat()
            projected[i + 1] = (-78 + (top + 78) * perspective).toFloat()
        }
    }
}
