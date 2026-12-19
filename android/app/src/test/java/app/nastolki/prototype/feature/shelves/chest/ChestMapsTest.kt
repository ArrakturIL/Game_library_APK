package app.nastolki.prototype.feature.shelves.chest

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChestMapsTest {
    private val w = 72; private val h = 192; private val r = 3f
    private fun grow(seed: Long, text: Plane = Plane(w, h)) = chestMaps(seed, 0xFF7A4A30.toInt(), w, h, r, text)

    @Test
    fun sameTitleGrowsTheSameBox() {
        assertArrayEquals(grow(42).albedo, grow(42).albedo)
        assertArrayEquals(grow(42).relief, grow(42).relief)
        assertNotEquals(grow(42).albedo.toList(), grow(43).albedo.toList())
    }

    @Test
    fun brassCornersAreMetalAndTheBoardIsNot() {
        val maps = grow(7)
        fun metal(x: Int, y: Int) = maps.relief[y * w + x] and 255
        assertTrue("corner cap", metal(2, 2) > 200)
        assertTrue("board between bands", metal(4, (h * .80f).toInt() - 4) < 40)
    }

    @Test
    fun titleIsGoldMetal() {
        val text = Plane(w, h).fill { x, y -> if (x in 30..40 && y in 80..110) 1f else 0f }
        val maps = grow(7, text)
        val i = 95 * w + 35
        assertEquals(255, maps.relief[i] and 255)
        val red = maps.albedo[i] shr 16 and 255
        val blue = maps.albedo[i] and 255
        assertTrue("gold is warm", red > blue + 60)
    }

    @Test
    fun bakedLightMatchesFaceSize() {
        val maps = grow(1)
        assertEquals(w * h, ChestLight.bake(maps, ChestLight.lamp(w, h), floatArrayOf(w / 2f, h / 2f, h * 16f), r).size)
    }
}
