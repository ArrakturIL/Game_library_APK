package app.nastolki.prototype.feature.news

import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import app.nastolki.prototype.data.news.NEWS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The note lists the entry, marks itself seen once shown, and «Понятно» closes it. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class WhatsNewNoteUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun showsMarksAndCloses() {
        var closed = 0
        compose.runOnUiThread { compose.activity.setContent { WhatsNewNote(NEWS.take(1)) { closed++ } } }
        compose.waitForIdle()
        compose.onNodeWithText(NEWS.first().items.first()).assertExists()
        assertEquals(NEWS.first().id, NewsPrefs(compose.activity).seen())
        compose.onNodeWithText("Понятно").performClick()
        assertEquals(1, closed)
    }

    @Test
    fun freshInstallIsNotAnUpdate() = assertFalse(appWasUpdated(compose.activity))
}
