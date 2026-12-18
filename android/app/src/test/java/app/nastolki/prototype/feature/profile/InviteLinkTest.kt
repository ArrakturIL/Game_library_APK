package app.nastolki.prototype.feature.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class InviteLinkTest {
    @get:Rule val compose = createEmptyComposeRule()

    /** Cold start from an invitation without a profile: the folder opens on sign-in, the code waits for it. */
    @Test fun coldStartWithoutProfileOpensSignIn() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val link = Intent(Intent.ACTION_VIEW, Uri.parse("https://nastolki-6kv.pages.dev/#join=ABCDE-FGHJK"))
            .setClass(app, MainActivity::class.java)
        ActivityScenario.launch<MainActivity>(link).use {
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1_500)
            compose.waitForIdle()
            compose.onNodeWithText("Логин").assertExists()
            compose.onNodeWithText("Пароль").assertExists()
            System.getProperty("nastolki.shots")?.takeIf(String::isNotBlank)?.let { captureScreenRoboImage("$it/32-приглашение.png") }
        }
    }
}
