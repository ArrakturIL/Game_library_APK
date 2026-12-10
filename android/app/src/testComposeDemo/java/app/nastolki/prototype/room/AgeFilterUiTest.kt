package app.nastolki.prototype.room

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class AgeFilterUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun tappingAgeOpensTheYoungestPlayerTray() {
        compose.onNodeWithText("Младшему игроку").assertDoesNotExist()
        compose.onNodeWithContentDescription("возраст", useUnmergedTree = true)
            .assertIsDisplayed()
            .performTouchInput { click() }

        compose.onNodeWithText("Младшему игроку").assertIsDisplayed()
    }
}
