package app.nastolki.prototype.feature.profile

import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.nastolki.prototype.MainActivity
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.data.catalog.CatalogCircleState
import app.nastolki.prototype.data.catalog.CatalogProfileState
import app.nastolki.prototype.data.cloud.CloudApi
import app.nastolki.prototype.data.cloud.CloudMember
import app.nastolki.prototype.data.cloud.CloudStore
import app.nastolki.prototype.data.cloud.CloudSyncEngine
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.lang.reflect.Proxy

/** Frames of the signed-in folder (both pages, two libraries) for the PWA | APK check; screens job only. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class ProfileFolderFramesTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val dir = System.getProperty("nastolki.shots").orEmpty()

    @Test
    fun captureSignedInFolder() {
        assumeTrue("Frames run only with -Pnastolki.shots", dir.isNotBlank())
        File(dir).mkdirs()
        val profile = CatalogProfileState("acc", "Артур", "arthur", signedIn = true, syncedAt = 1_765_540_800_000)
        val circles = listOf(
            CatalogCircleState("c1", "Семья", "ABCDEFGHJK", true, true, false,
                listOf(CloudMember("1", "Артур"), CloudMember("2", "Аня"), CloudMember("3", "Родители")), null),
            CatalogCircleState("c2", "Клуб по пятницам", "KLMNPQRSTU", false, true, false,
                listOf(CloudMember("1", "Артур"), CloudMember("4", "Дима")), null),
        )
        compose.runOnUiThread { compose.activity.setContent {
            ProfilePanel(idleEngine(), profile, circles, 43, sound = true, onSound = {}, onExport = {}, close = {}, onView = {})
        } }
        compose.waitForIdle()
        captureScreenRoboImage("$dir/09b-профиль-вошёл.png")
        // The sheet being turned by a finger, at a few places on its way.
        compose.onNodeWithText("Обновить", ignoreCase = true).performTouchInput { down(center) }
        for (k in 0..4) {
            compose.onNodeWithText("Обновить", ignoreCase = true).performTouchInput { moveBy(Offset(if (k == 0) -90f else -135f, 0f)) }
            compose.waitForIdle()
            captureScreenRoboImage("$dir/09f-профиль-листает-$k.png")
        }
        compose.onNodeWithText("Обновить", ignoreCase = true).performTouchInput { up() }
        compose.waitForIdle()
        compose.onNodeWithText("Общие библиотеки · 2").performClick()
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        captureScreenRoboImage("$dir/09c-профиль-библиотеки.png")
        compose.onAllNodesWithText("Выйти")[0].performClick()
        compose.waitForIdle()
        captureScreenRoboImage("$dir/09d-профиль-точно-выйти.png")
    }

    /** The folder only draws here; any cloud call would fail loudly. */
    private fun idleEngine(): CloudSyncEngine {
        fun <T> stub(type: Class<T>): T = type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, m, _ ->
            error("unexpected cloud call ${m.name}")
        })
        return CloudSyncEngine(stub(CloudApi::class.java), stub(CloudStore::class.java))
    }
}
