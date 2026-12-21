package app.nastolki.prototype.feature.room.home3d

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeOptionalFeltShadowTest {
    @Test
    fun missingOrIncompatibleOverlayDoesNotStopSetup() {
        val failures = mutableListOf<Throwable>()
        val missing = IOException("missing asset")
        val invalid = IllegalStateException("incompatible material")
        val unsupported = UnsatisfiedLinkError("material binding unavailable")
        assertNull(optionalFeltShadow({ failures.add(it) }) { throw missing })
        assertNull(optionalFeltShadow({ failures.add(it) }) { throw invalid })
        assertNull(optionalFeltShadow({ failures.add(it) }) { throw unsupported })
        assertEquals(listOf(missing, invalid, unsupported), failures)
        assertEquals("material", optionalFeltShadow({ failures.add(it) }) { "material" })
    }

    @Test
    fun shadowMaterialOnlyBindsToTheDesignatedReceivers() {
        assertNull(homeShadowSlot("Table", 0))
        assertNull(homeShadowSlot("Table", 4))
        assertEquals(4, homeShadowSlot("Table", 5))
        assertNull(homeShadowSlot("Cubby_0", 2))
        assertEquals(2, homeShadowSlot("Cubby_0", 3))
        assertEquals(2, homeShadowSlot("Cubby_15", 3))
        assertNull(homeShadowSlot("Side_0", 3))
        assertNull(homeShadowSlot("Cards", 6))
    }
}
