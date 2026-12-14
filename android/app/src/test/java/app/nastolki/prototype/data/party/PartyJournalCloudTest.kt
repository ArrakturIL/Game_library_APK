package app.nastolki.prototype.data.party

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.nastolki.prototype.data.catalog.CatalogDatabase
import app.nastolki.prototype.data.catalog.CatalogCloudRoom
import app.nastolki.prototype.data.catalog.CatalogProfileRow
import app.nastolki.prototype.data.cloud.CloudLocalProfile
import app.nastolki.prototype.data.cloud.CloudSecretCodec
import app.nastolki.prototype.data.cloud.CloudSyncEngine
import app.nastolki.prototype.data.cloud.JsonCloudApi
import javax.crypto.spec.SecretKeySpec
import app.nastolki.prototype.data.cloud.CloudResponse
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import java.io.IOException
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PartyJournalCloudTest {
    @Test fun legacyPartySurvivesOfflineAndRemoteDeletion() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("nastolki-party-journal-v1", Context.MODE_PRIVATE).edit()
            .clear().putString("plays", """[{"id":"legacy","gameTitle":"Азул","createdAt":2,"updatedAt":2,"at":1,"seats":[]}]""")
            .commit()
        val db = Room.inMemoryDatabaseBuilder(context, CatalogDatabase::class.java).build()
        try {
            val codec = CloudSecretCodec { SecretKeySpec(ByteArray(32), "AES") }
            db.catalogCloudDao().putProfile(CatalogProfileRow.of(CloudLocalProfile("mine", "me", "Я", "tester", "token"), codec, null))
            val room = JournalRoom(db, context)
            var offline = true
            var delete = false
            var calls = 0
            val api = JsonCloudApi { path, body ->
                assertEquals("/api/sync", path)
                calls++
                val request = JSONObject(body).getJSONObject("journal")
                val rows = request.getJSONArray("plays")
                if (offline) throw IOException("offline")
                val play = if (!delete) {
                    assertEquals(1, rows.length())
                    rows.getJSONObject(0).also { assertEquals("legacy", it.getString("id")) }
                } else {
                    assertEquals(0, rows.length())
                    assertEquals(1L, request.getJSONObject("cursors").getLong("plays"))
                    JSONObject("""{"id":"legacy","gameTitle":"Азул","createdAt":2,"updatedAt":3,"deletedAt":3,"at":1,"seats":[]}""")
                }
                CloudResponse(200, """{"name":"Я","seq":0,"more":false,"games":[],"circles":[],"journal":{"cursors":{"players":0,"plays":${if (delete) 2 else 1}},"more":false,"players":[],"plays":[$play]}}""")
            }
            val engine = CloudSyncEngine(api, CatalogCloudRoom(db, codec, room))
            try { engine.syncAll(); fail("Ожидался сбой сети") } catch (_: app.nastolki.prototype.data.cloud.CloudError) {}
            assertEquals("legacy", room.visible(null).first().plays.single().id)
            offline = false
            engine.syncPendingOwned()
            delete = true
            engine.syncAll()
            assertTrue(room.visible(null).first().plays.isEmpty())
            assertEquals(3, calls)
            Unit
        } finally {
            db.close()
        }
    }
}
