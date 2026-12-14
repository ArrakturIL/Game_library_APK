package app.nastolki.prototype.feature.room

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import app.nastolki.prototype.R
import app.nastolki.prototype.ui.RoomArt
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import app.nastolki.prototype.ui.RoomLayout
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class ProfileCaptionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun labelChangesOnSignInAndReturnsOnSignOut() {
        val name = mutableStateOf<String?>(null)
        compose.runOnUiThread {
            compose.activity.setContent {
                BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                    RoomArt(R.drawable.room_room, Modifier.matchParentSize(), ContentScale.FillHeight)
                    RoomBottom(RoomLayout(maxWidth.value, maxHeight.value), true, {}, {}, {}, {}, name.value)
                }
            }
        }
        compose.onNodeWithContentDescription("Профиль").assertIsDisplayed()
        compose.runOnIdle { name.value = "Мастер" }
        compose.onNodeWithContentDescription("Профиль: Мастер").assertIsDisplayed()
        System.getenv("GITHUB_WORKSPACE")?.let { root ->
            val file = File(root, "android/app/build/qa/profile-caption.png")
            file.parentFile?.mkdirs()
            captureScreenRoboImage(file.absolutePath)
        }
        compose.runOnIdle { name.value = null }
        compose.onNodeWithContentDescription("Профиль").assertIsDisplayed()
    }
}
