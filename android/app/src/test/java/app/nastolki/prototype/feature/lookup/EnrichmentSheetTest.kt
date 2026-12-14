package app.nastolki.prototype.feature.lookup

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import app.nastolki.prototype.data.catalog.GameFields
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import app.nastolki.prototype.data.lookup.EnrichmentOffer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class EnrichmentSheetTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun openingDoesNotApplyAndButtonsDoNotSwitchRoles() {
        val offer = EnrichmentOffer("g", "Каркасон", "Каркассон", GameFields(minAge = "8", minMinutes = "35", categories = "Семейные"))
        val accepted = mutableListOf<EnrichmentOffer>()
        val dismissed = mutableListOf<EnrichmentOffer>()
        compose.runOnUiThread {
            compose.activity.setContent {
                EnrichmentSheet(listOf(offer), false, null, {}, { accepted.addAll(it) }, { dismissed += it })
            }
        }
        compose.onNodeWithText("Каркассон").assertIsDisplayed()
        System.getProperty("nastolki.shots")?.takeIf(String::isNotBlank)?.let { dir ->
            File(dir).mkdirs()
            captureScreenRoboImage("$dir/16-подсказки.png")
        }
        compose.runOnIdle { assertEquals(emptyList<EnrichmentOffer>(), accepted) }
        compose.onNodeWithText("Нет").performClick()
        compose.runOnIdle {
            assertEquals(listOf(offer), dismissed)
            assertEquals(emptyList<EnrichmentOffer>(), accepted)
        }
        compose.onNodeWithText("Применить").performClick()
        compose.runOnIdle { assertEquals(listOf(offer), accepted) }
    }
}
