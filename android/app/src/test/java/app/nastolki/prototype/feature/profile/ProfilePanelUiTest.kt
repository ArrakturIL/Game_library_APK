package app.nastolki.prototype.feature.profile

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
class ProfilePanelUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun showsTwoReachablePagesAndOnlyOpensLoginOnRequest() {
        compose.onNodeWithText("Профиль").performTouchInput { click() }
        compose.onNodeWithText("Я").assertIsDisplayed()
        compose.onNodeWithText("Общие библиотеки").assertIsDisplayed()
        compose.onNodeWithText("Логин").assertDoesNotExist()

        compose.onNodeWithText("Войти").performTouchInput { click() }
        compose.onNodeWithText("Логин").assertIsDisplayed()
        compose.onNodeWithText("Общие библиотеки").performTouchInput { click() }
        compose.onNodeWithText("Сначала войди в профиль, чтобы открывать общие библиотеки.").assertIsDisplayed()

        compose.onNodeWithContentDescription("Закрыть профиль").performTouchInput { click() }
        compose.onNodeWithText("Общие библиотеки").assertDoesNotExist()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
    fun profileControlsRemainVisibleOnTheLargerPhoneLayout() {
        compose.onNodeWithText("Профиль").performTouchInput { click() }
        compose.onNodeWithText("Я").assertIsDisplayed()
        compose.onNodeWithText("Общие библиотеки").assertIsDisplayed()
        compose.onNodeWithContentDescription("Закрыть профиль").assertIsDisplayed()
    }
}
