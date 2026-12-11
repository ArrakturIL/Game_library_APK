package app.nastolki.prototype.data.lookup

import org.junit.Assert.*
import org.junit.Test

class ScanRulesTest {
    @Test fun permissionNeverStartsCameraBeforeExplicitOptInAndGrant() {
        val initial = CameraLaunchGuard()
        assertFalse(initial.mayBind)
        assertFalse(initial.request(available = false, alreadyGranted = true).mayBind)
        assertFalse(initial.permission(true).mayBind)
        val pending = initial.request(available = true, alreadyGranted = false)
        assertTrue(pending.awaitingPermission)
        assertFalse(pending.mayBind)
        val denied = pending.permission(false)
        assertTrue(denied.denied)
        assertFalse(denied.mayBind)
        assertTrue(denied.request(available = true, alreadyGranted = false).permission(true).mayBind)
        assertTrue(initial.request(available = true, alreadyGranted = true).mayBind)
    }

    @Test fun cameraChecksumRejectsBlurredEanAndExpandsUpcE() {
        assertEquals("4006381333931", cameraLookupBarcode("4006381333931", RetailCodeFormat.EAN_13))
        assertNull(cameraLookupBarcode("4006381333932", RetailCodeFormat.EAN_13))
        assertEquals("55123457", cameraLookupBarcode("55123457", RetailCodeFormat.EAN_8))
        assertEquals("0036000291452", cameraLookupBarcode("036000291452", RetailCodeFormat.UPC_A))
        assertEquals("0042100005264", cameraLookupBarcode("04252614", RetailCodeFormat.UPC_E))
        assertNull(cameraLookupBarcode("04252615", RetailCodeFormat.UPC_E))
    }

    @Test fun oneModeRejectsFramesWhileBusyAndThrottlesSameBox() {
        val gate = ScanAdmission(cooldownMs = 3000L)
        assertEquals("0036000291452", gate.admit("036000291452", 1000, batch = false))
        assertNull(gate.admit("55123457", 1200, batch = false))
        gate.completeSingle()
        assertNull(gate.admit("0036000291452", 1500, batch = false))
        assertEquals("55123457", gate.admit("55123457", 1501, batch = false))
        gate.completeSingle()
        assertEquals("0036000291452", gate.admit("0036000291452", 4001, batch = false))
    }

    @Test fun batchAdmitsDistinctCodesOnceAndCapsPendingBurst() {
        val gate = ScanAdmission(maxBatchPending = 2)
        assertEquals("0036000291452", gate.admit("036000291452", 1, batch = true))
        assertEquals("55123457", gate.admit("55123457", 2, batch = true))
        assertNull(gate.admit("4006381333931", 3, batch = true))
        gate.completeBatch()
        assertNull(gate.admit("0036000291452", 9000, batch = true))
        assertEquals("4006381333931", gate.admit("4006381333931", 9001, batch = true))
    }
}
