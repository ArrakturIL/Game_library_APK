package app.nastolki.prototype.data.cloud

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogCloudPushTest {
    @Test fun oneShotRetriesOnlyTemporaryFailuresAndNeverKeepsRetrying() = runBlocking {
        var calls = 0
        suspend fun failure(status: Int, attempt: Int) = runCatalogCloudPush(attempt) {
            calls++
            throw CloudError(status, "fake response")
        }
        assertEquals(CloudPushOutcome.RETRY, failure(0, 0))
        assertEquals(CloudPushOutcome.RETRY, failure(503, 2))
        assertEquals(CloudPushOutcome.STOP, failure(0, 3))
        assertEquals(CloudPushOutcome.STOP, failure(401, 0))
        assertEquals(CloudPushOutcome.STOP, failure(429, 0))
        assertEquals(CloudPushOutcome.STOP, failure(400, 0))
        assertEquals(CloudPushOutcome.SENT, runCatalogCloudPush(0) { calls++; CloudSyncCount() })
        assertEquals(7, calls)
    }
}
