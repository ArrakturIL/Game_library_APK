package app.nastolki.prototype.feature.room.home3d

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.sqrt

class HomeShadesTest {
    private val model = floatArrayOf(.3f, 0f, 0f, 0f, 0f, .25f, 0f, 0f, 0f, 0f, .13f, 0f, .9f, -1.4f, .36f, 1f)
    private fun at(m: FloatArray, x: Float, y: Float, z: Float) = HomeVector(
        m[0] * x + m[4] * y + m[8] * z + m[12], m[1] * x + m[5] * y + m[9] * z + m[13], m[2] * x + m[6] * y + m[10] * z + m[14])

    @Test fun theTwinCastsTheSameOutlineFromWellAboveTheFelt() {
        for (lamp in listOf(HomeVector(-7f, .9f, 4f), HomeVector(-7f, 2.1f, 2.6f))) {
            val twin = HomeShades.towards(lamp, model)
            for ((x, y, z) in listOf(Triple(-.5f, -.5f, 0f), Triple(.5f, .5f, -1f), Triple(.2f, -.4f, -.6f))) {
                val own = at(model, x, y, z) - lamp
                val shade = at(twin, x, y, z) - lamp
                val off = own.normalized() - shade.normalized()
                assertTrue("on the lamp's ray", off.dot(off) < 1e-10f)
                val gap = sqrt(own.dot(own)) - sqrt(shade.dot(shade))
                assertEquals(HomeShades.LIFT, gap, .05f)
            }
        }
    }

    @Test fun everyFlatThingHasATwinInTheModel() {
        val scene = File("src/main/assets/scene/home_room.glb").readBytes().toString(Charsets.ISO_8859_1)
        for (node in HomeShades.SHADED) assertTrue(node, scene.contains("\"Shade_$node\""))
    }
}
