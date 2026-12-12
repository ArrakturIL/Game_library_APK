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

    @Test
    fun diceNeverSinkIntoEachOther() {
        val world = DiceWorld().apply { xMax = 2.3f; zMin = -4f; zMax = 3.5f }
        var closest = Float.MAX_VALUE
        repeat(40) {
            world.throwDice(6)
            var t = 0f
            var result: List<Int>? = null
            while (result == null && t < 6f) {
                result = world.step(1f / 60); t += 1f / 60
                for (i in world.dice.indices) for (j in i + 1 until world.dice.size) {
                    val a = world.dice[i].pos; val b = world.dice[j].pos
                    val d = kotlin.math.sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y) + (a.z - b.z) * (a.z - b.z))
                    closest = minOf(closest, d)
                }
            }
        }
        println("closest centres ${closest / DiceWorld.SIZE} of an edge")
        assertTrue("dice overlapped: centres ${closest / DiceWorld.SIZE} of an edge apart", closest > DiceWorld.SIZE * .9f)
    }
}
