package app.nastolki.prototype.feature.tools

import app.nastolki.prototype.ui.roomSerif
import app.nastolki.prototype.R
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class PartySystemBarsUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun searchPlaceholderUsesTheBundledReadableType() {
        compose.onNodeWithText("Найти").performClick()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("Название игры…", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(roomSerif, layouts.single().layoutInput.style.fontFamily)
    }

    @Test
    fun toolChromeAndFooterStayOutOfSystemBars() {
        compose.onNodeWithContentDescription("Инструментарий").performClick()
        compose.onNodeWithContentDescription("Кубики").performClick()
        val density = compose.activity.resources.displayMetrics.density
        val top = (40 * density).roundToInt()
        val bottom = (32 * density).roundToInt()
        compose.runOnIdle {
            val content = compose.activity.findViewById<ViewGroup>(android.R.id.content)
            ViewCompat.dispatchApplyWindowInsets(
                content,
                WindowInsetsCompat.Builder()
                    .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, top, 0, 0))
                    .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottom))
                    .setVisible(WindowInsetsCompat.Type.systemBars(), true)
                    .build(),
            )
        }
        val close = compose.onNodeWithContentDescription("Закрыть инструментарий").fetchSemanticsNode().boundsInRoot
        val footer = compose.onNodeWithContentDescription("Больше кубиков").fetchSemanticsNode().boundsInRoot
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("Close button starts at ${close.top} inside status bar", close.top >= root.top + top)
        assertTrue("Footer ends at ${footer.bottom} inside navigation bar", footer.bottom <= root.bottom - bottom)
    }
}
