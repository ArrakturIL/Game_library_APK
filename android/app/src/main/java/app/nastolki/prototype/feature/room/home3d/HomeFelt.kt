package app.nastolki.prototype.feature.room.home3d

import kotlin.math.sqrt

/** The playing field of the table as a plane in the room. */
internal class FeltPlane(p: HomeProjection, table: HomeDraw) {
    private val rect = table.rect
    // Actual inner felt edge from build-home-scene.py, not the art rectangle.
    private val nearY = p.unproject(rect.centerX, rect.centerY + FELT_NEAR * rect.height, table.z).y
    private val nearZ = table.z - FELT_FRONT * table.depth
    val farZ = table.z - FELT_BACK * table.depth
    val rise = (p.unproject(rect.centerX, rect.centerY - FELT_FAR * rect.height, table.z).y - nearY) / (nearZ - farZ)
    /** Straight up from the cloth, towards the player and the lamp. */
    val normal = HomeVector(0f, 1f, rise).normalized()

    fun yAt(z: Float) = nearY + rise * (nearZ - z)

    /** How high [v] is over the cloth. */
    fun above(v: HomeVector) = (v.y - yAt(v.z)) / sqrt(1f + rise * rise)

    /** The point [height] over the cloth that the resting camera sees at ([x], [y]) of the screen. */
    fun under(p: HomeProjection, x: Float, y: Float, height: Float = 0f): HomeVector {
        val a = above(p.unproject(x, y, 0f)) - height
        val b = above(p.unproject(x, y, 1f)) - height
        return p.unproject(x, y, a / (a - b))
    }
}

internal const val FELT_NEAR = .120f
internal const val FELT_FAR = .419f
internal const val FELT_FRONT = .075f
internal const val FELT_BACK = .951f
