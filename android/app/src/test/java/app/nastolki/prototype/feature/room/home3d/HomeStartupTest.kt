package app.nastolki.prototype.feature.room.home3d

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeStartupTest {
    @Test fun roomStaysInFallbackUntilTheMeasuredShelfIsComplete() {
        val fixture = setOf("Spine_0", "Spine_2", "Spine_16", "Spine_24", "Spine_31")
        val furniture = setOf("Table", "Plaque", "Wall")
        assertFalse(homeFrameReady(null, furniture + fixture))
        assertFalse(homeFrameReady(fixture, furniture + fixture.minus("Spine_31")))
        assertFalse(homeFrameReady(fixture, fixture))
        assertTrue(homeFrameReady(fixture, furniture + fixture))
    }

    @Test fun measuredEmptyShelfDoesNotWaitForBooks() {
        assertTrue(homeFrameReady(emptySet(), setOf("Table", "Plaque", "Wall")))
    }
}
