package app.nastolki.prototype

import org.junit.Assert.assertEquals
import org.junit.Test

class CaseMotionTest {
    @Test fun followsFingerBothWaysAndStopsAtEdges() {
        assertEquals(.5f, CaseMotion.drag(0f, -150f, 300f), 0f)
        assertEquals(.5f, CaseMotion.drag(1f, 150f, 300f), 0f)
        assertEquals(1f, CaseMotion.drag(0f, -999f, 300f), 0f)
        assertEquals(0f, CaseMotion.drag(1f, 999f, 300f), 0f)
    }

    @Test fun releaseUsesDistanceAndDirection() {
        assertEquals(0f, CaseMotion.target(.45f, 0f, 300f), 0f)
        assertEquals(1f, CaseMotion.target(.55f, 0f, 300f), 0f)
        assertEquals(1f, CaseMotion.target(.45f, -400f, 300f), 0f)
        assertEquals(0f, CaseMotion.target(.55f, 400f, 300f), 0f)
    }
}
