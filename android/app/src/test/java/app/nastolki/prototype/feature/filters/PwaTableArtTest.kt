package app.nastolki.prototype.feature.filters

import org.junit.Assert.assertEquals
import org.junit.Test

class PwaTableArtTest {
    @Test fun matchesThePwaArtworkBoxesWithAndWithoutOwners() {
        val regular = pwaTableArt(compact = false)
        assertEquals(PwaTableArt(50, 40, 36, 18), regular)
        val compact = pwaTableArt(compact = true)
        assertEquals(PwaTableArt(42, 34, 32, 16), compact)
        assertEquals(2, regular.medalMargin)
        assertEquals(2, compact.medalMargin)
        assertEquals(34, compact.dieSize)
        assertEquals(34, regular.dieSize)
    }
}
