package app.nastolki.prototype.feature.tools

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import app.nastolki.prototype.data.party.PartyDraft
import app.nastolki.prototype.data.party.PartyJournal
import app.nastolki.prototype.data.party.PartyPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ScoreNewSheetUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun newSheetClearsTheGameAndPersistsAnEmptyScoreSheetWithoutOpeningThePicker() {
        val journal = PartyJournal(compose.activity)
        val player = PartyPlayer("p1", "Тестовый игрок", "#aa3300", 1L)
        journal.saveDraft(PartyDraft("cow", "Корова 006", true, 2, 1L,
            listOf(player), mapOf((0 to player.id) to 17.0)))
        try {
            compose.onNodeWithContentDescription("Инструментарий").performClick()
            compose.onNodeWithContentDescription("Счёт").performClick()
            compose.onNodeWithText("Корова 006").assertExists()
            compose.onNodeWithText("Новый лист").performClick()
            compose.onNodeWithText("Во что играем?").assertExists()
            compose.onNodeWithText("Кто играет?").assertExists()
            compose.onNodeWithText("Корова 006").assertDoesNotExist()
            compose.onNodeWithText(player.name).assertDoesNotExist()
            compose.onNodeWithText("Во что играем").assertDoesNotExist()
            compose.onNodeWithText("Кто играет").assertDoesNotExist()
            compose.waitUntil { journal.draft()?.title == "" }
            compose.runOnIdle {
                val saved = checkNotNull(journal.draft())
                assertTrue(saved.startedAt > 1L)
                assertEquals(PartyDraft(null, "", false, 1, saved.startedAt, emptyList(), emptyMap()), saved)
            }
        } finally {
            journal.clearDraft()
        }
    }
}
