package app.nastolki.prototype.feature.room.home3d

import app.nastolki.prototype.feature.shelves.chest.Plane
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeFoilTest {
    @Test fun foilKeepsGlyphCoverageAndAnOffsetEdgeWithoutSpreadingAcrossThePlaque() {
        val mask = Plane(4, 4)
        mask.v[5] = 1f
        mask.v[6] = .5f
        val foil = crispFoil(mask, edge = 1)
        assertEquals(255, foil[5] ushr 24)
        assertEquals(128, foil[6] ushr 24)
        assertEquals(184, foil[10] ushr 24)
        assertEquals(0, foil[9] ushr 24)
        assertEquals(0, foil[15] ushr 24)
    }
}
