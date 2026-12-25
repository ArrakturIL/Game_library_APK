package app.nastolki.prototype.feature.tools.first3d

import app.nastolki.prototype.feature.room.case3d.Vec3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * The one camera of "Кто ходит первым?": it looks at the middle of the felt from the player's chair. A unit of the
 * room is 100 dp in the middle of the screen, so things keep the size they had when they were drawn.
 *
 * [width], [height]: the view in pixels; [density]: pixels in a dp.
 */
internal data class FirstLens(val width: Float, val height: Float, val density: Float) {
    private val unit = 100f * density
    private val away = height / unit / 2f / tan(FOV * PI.toFloat() / 360f)
    val eye = Vec3(0f, away * sin(SLOPE), away * cos(SLOPE))
    private val ahead = Vec3(0f, -sin(SLOPE), -cos(SLOPE))
    private val up = Vec3(0f, cos(SLOPE), -sin(SLOPE))

    /** The spot of the felt seen at the pixel [x], [y]. */
    fun felt(x: Float, y: Float): Vec3 {
        val ray = Vec3((x - width / 2) / unit / away, 0f, 0f) + ahead + up * ((height / 2 - y) / unit / away)
        return eye + ray * (-eye.y / ray.y)
    }

    /** Where a point of the room is seen, in pixels: x to y. */
    fun seen(p: Vec3): Pair<Float, Float> {
        val d = p - eye
        val k = away * unit / d.dot(ahead)
        return width / 2 + d.x * k to height / 2 - d.dot(up) * k
    }

    companion object {
        /** Vertical, degrees. Narrow: meeples at the far end stay almost as large as the near ones. */
        const val FOV = 20f
        /** How steeply the camera looks down. */
        private const val SLOPE = 36f * PI.toFloat() / 180f
    }
}
