package app.nastolki.prototype.feature.room

import androidx.activity.compose.setContent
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

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class ProfileCaptionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun labelChangesOnSignInAndReturnsOnSignOut() {
        val name = mutableStateOf<String?>(null)
        compose.runOnUiThread {
            compose.activity.setContent {
                RoomBottom(RoomLayout(412f, 800f), true, {}, {}, {}, {}, name.value)
            }
        }
        compose.onNodeWithContentDescription("Профиль").assertIsDisplayed()
        compose.runOnIdle { name.value = "Мастер" }
        compose.onNodeWithContentDescription("Профиль: Мастер").assertIsDisplayed()
        compose.runOnIdle { name.value = null }
        compose.onNodeWithContentDescription("Профиль").assertIsDisplayed()
    }
}
