package app.nastolki.prototype.feature.tools.first3d

import app.nastolki.prototype.feature.room.case3d.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** «Кто ходит первым?»: a meeple stands in its ring exactly under the finger, whatever it is doing. */
class FirstLensTest {
    private val s24 = FirstLens(1440f, 3120f, 3.5f)

    private fun FloatArray.at(x: Float, y: Float, z: Float) = Vec3(
        this[0] * x + this[4] * y + this[8] * z + this[12], this[1] * x + this[5] * y + this[9] * z + this[13],
        this[2] * x + this[6] * y + this[10] * z + this[14])

    private fun pose(x: Float, y: Float, lean: Float = 0f, high: Float = 0f) =
        MeeplePose(x, y, -.4f, lean, high, 1f, 1f, 0, 1f, 1f, 1f)

    @Test
    fun feltIsSeenWhereItWasTouched() {
        for (x in listOf(0f, 400f, 1440f)) for (y in listOf(300f, 1500f, 3120f)) {
            val p = s24.felt(x, y)
            assertEquals(0f, p.y, 1e-3f)
            val (u, v) = s24.seen(p)
            assertEquals(x, u, .5f)
            assertEquals(y, v, .5f)
        }
    }

    @Test
    fun standsOnTheFinger() {
        val feet = pose(500f, 1200f).matrix(s24.felt(500f, 1200f)).at(0f, 0f, 0f)
        val (u, v) = s24.seen(feet)
        assertEquals(500f, u, .5f)
        assertEquals(1200f, v, .5f)
        // The head is above the feet on the screen and about as far as it was when drawn: 70 to 95 dp.
        val head = s24.seen(pose(720f, 1560f).matrix(s24.felt(720f, 1560f)).at(0f, .98f, 0f))
        assertTrue((1560f - head.second) / 3.5f in 70f..95f)
    }

    @Test
    fun rocksOnTheFeltAndNeverSinks() {
        for (lean in listOf(-20f, -5f, 0f, 9f, 18f)) {
            val m = pose(700f, 1500f, lean).matrix(s24.felt(700f, 1500f))
            for (foot in listOf(-.38f, .38f)) assertTrue("lean $lean", m.at(foot, 0f, 0f).y > -.01f)
        }
    }

    @Test
    fun tokenComesToLieFlat() {
        val at = s24.felt(700f, 1700f)
        assertTrue(TokenPose(700f, 1700f, .1f).matrix(at).at(0f, 0f, 0f).y > 1f)
        val rest = TokenPose(700f, 1700f, 1f).matrix(at)
        assertEquals(0f, rest.at(.4f, 0f, .4f).y, 1e-4f)
        for (way in listOf(.2f, .6f, .95f, 1.08f)) for (z in listOf(-.4f, .4f))
            assertTrue("way $way", TokenPose(700f, 1700f, way).matrix(at).at(0f, 0f, z).y > -.01f)
    }
}
