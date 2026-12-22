package app.nastolki.prototype.feature.shelves

import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.nastolki.prototype.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CardSwayTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun `cards lean with the pull, never too far, and stand upright again`() {
        lateinit var sway: CardSway
        compose.runOnUiThread { compose.activity.setContent { sway = rememberCardSway() } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { sway.onPostScroll(Offset(0f, -4000f), Offset.Zero, NestedScrollSource.UserInput) }
        compose.mainClock.advanceTimeByFrame()
        assertTrue("leans: ${sway.angle}", sway.angle in -11f..-3f)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(0f, sway.angle, .05f)
    }
}
