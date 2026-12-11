package app.nastolki.prototype.feature.room

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-xhdpi")
class RoomCameraUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun turnPresentsTheCaseAndReturnsToTheSameLibrary() {
        compose.onNodeWithText("Мои игры").assertIsDisplayed()
        compose.onNodeWithContentDescription("Инструментарий").performClick()
        compose.onNodeWithText("Инструментарий").assertIsDisplayed()
        compose.onNodeWithText("Мои игры").assertDoesNotExist()

        compose.onNodeWithContentDescription("Кубики").performClick()
        compose.onNodeWithText("Кубики").assertIsDisplayed()
        compose.onNodeWithContentDescription("Закрыть инструментарий").performClick()
        compose.onNodeWithText("Инструментарий").assertIsDisplayed()
        compose.onNodeWithText("К полкам").performClick()

        compose.onNodeWithText("Мои игры").assertIsDisplayed()
        compose.onNodeWithText("Инструментарий").assertDoesNotExist()
    }
}
