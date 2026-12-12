package app.nastolki.prototype.feature.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DiceWorldTest {
    @Test
    fun thrownDiceComeToRestFlatOnTheFeltInsideTheEdges() {
        val world = DiceWorld().apply { xMax = 2.3f; zMin = -4f; zMax = 3.5f }
        val seen = IntArray(7)
        var longest = 0f
        var timeouts = 0
        var sum = 0f
        repeat(60) { n ->
            val count = 1 + n % 6
            world.throwDice(count)
            var t = 0f
            var result: List<Int>? = null
            while (result == null && t < 7f) { result = world.step(1f / 60); t += 1f / 60 }
            assertNotNull("throw $n never settled", result)
            longest = maxOf(longest, t); sum += t; if (t >= 4.99f) { timeouts++ }
            assertEquals(count, result!!.size)
            result.forEach { seen[it]++ }
            world.dice.forEach { d ->
                assertTrue("die left the table: ${d.pos.x} ${d.pos.z}", abs(d.pos.x) < 2.3f + .2f && d.pos.z > -4.2f && d.pos.z < 3.7f)
                assertTrue("die not on the felt: ${d.pos.y}", d.pos.y < 1.6f)
            }
        }
        println("dice faces ${seen.drop(1)}, longest throw $longest s, mean ${sum / 60}, timeouts $timeouts")
        assertTrue(seen.drop(1).all { it > 0 })
        assertTrue("dice keep rolling: $timeouts of 60 throws hit the limit", timeouts <= 6)
    }
}
