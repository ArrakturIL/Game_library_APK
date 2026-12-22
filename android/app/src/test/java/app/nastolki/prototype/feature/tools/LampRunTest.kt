package app.nastolki.prototype.feature.tools

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** «Кто первый» must end on the drawn meeple however the lamp swings, and never move in jerks. */
class LampRunTest {
    private fun runs() = sequence {
        for (n in 2..10) for (winner in 0 until n) for (miss in listOf(-.44f, -.2f, .2f, .44f)) yield(Triple(n, winner, LampRun(n, winner, maxOf(2, 11 / n), miss)))
    }

    @Test
    fun endsOnTheChosenOne() = runs().forEach { (n, winner, run) ->
        assertEquals("$n meeples", winner, run.nearest(run.length))
        assertEquals(winner.toFloat(), run.at(run.length).mod(n.toFloat()), .001f)
        assertTrue("${run.length} s", run.length in 3f..6f)
    }

    @Test
    fun swingsBackWithoutLeavingTheChosenOne() = runs().forEach { (n, winner, run) ->
        for (k in 0..60) assertEquals("$n meeples", winner, run.nearest(run.length - 1.35f * k / 60))
    }

    @Test
    fun slowsDownWithoutJerks() = runs().forEach { (_, _, run) ->
        var before = run.speed(0f)
        var t = 0f
        while (t < run.length - .03f) {
            t += 1f / 60
            val now = run.speed(t)
            assertTrue("a jerk at $t s: $before → $now", abs(now - before) < 1.6f)
            before = now
        }
    }

    @Test
    fun theWayGoesThroughEveryMeeple() {
        for (n in 2..6) {
            val stops = List(n) { Offset(100f * it, 70f * (it % 3)) }
            for (i in 0 until 2 * n) assertTrue((lampWay(stops, i.toFloat()) - stops[i % n]).getDistance() < .01f)
            // No corner: just before and just after a meeple it is in nearly the same place.
            for (i in 1 until n) assertTrue((lampWay(stops, i - .001f) - lampWay(stops, i + .001f)).getDistance() < 1.5f)
        }
    }
}
