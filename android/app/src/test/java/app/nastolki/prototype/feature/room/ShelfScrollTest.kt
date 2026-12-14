package app.nastolki.prototype.feature.room

import org.junit.Assert.assertEquals
import org.junit.Test

class ShelfScrollTest {
    @Test fun lastGroupStopsAtAnAlignedRowOnBothWindowSizes() {
        assertEquals(4 * 92, 8 * 92 - shelfScrollViewport(4, 92))
        assertEquals(5 * 92, 8 * 92 - shelfScrollViewport(3, 92))
    }

    @Test fun railFollowsMovementWithinTheRow() {
        assertEquals(.125f, shelfScrollFraction(0, 46, 8, 4, 92), .001f)
        assertEquals(1f, shelfScrollFraction(4, 0, 8, 4, 92), .001f)
    }
}
