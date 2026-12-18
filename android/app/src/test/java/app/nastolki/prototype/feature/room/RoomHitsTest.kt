package app.nastolki.prototype.feature.room

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import app.nastolki.prototype.R
import app.nastolki.prototype.ui.RoomArt
import app.nastolki.prototype.ui.RoomLayout
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class RoomHitsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    /** The «сбросить» pill fits the 27px line under the table whole (on 17.12 its letters were cut in half). */
    @Test fun resetPillFitsTheLineAndResets() {
        var resets = 0
        var layout: RoomLayout? = null
        compose.runOnUiThread {
            compose.activity.setContent {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val room = RoomLayout(maxWidth.value, maxHeight.value).also { layout = it }
                    RoomArt(R.drawable.room_room, Modifier.matchParentSize(), ContentScale.FillHeight)
                    RoomHits(room, 0, canReset = true, enabled = true) { resets++ }
                }
            }
        }
        compose.onNodeWithText("Подходит 0 игр").assertExists()
        val pill = compose.onNodeWithText("сбросить").getBoundsInRoot()
        val line = layout!!.hits
        assertTrue("pill ${pill.bottom - pill.top} taller than the line ${line.height}", pill.bottom - pill.top <= (line.height).dp)
        compose.onNodeWithText("сбросить").performClick()
        compose.runOnIdle { assertEquals(1, resets) }
        System.getProperty("nastolki.shots")?.takeIf(String::isNotBlank)?.let { captureScreenRoboImage("$it/31-сбросить.png") }
    }
}
