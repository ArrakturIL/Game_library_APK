package app.nastolki.prototype.feature.shelves

import androidx.activity.compose.setContent
import app.nastolki.prototype.MainActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.data.catalog.GameDocument
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class, ExperimentalLayoutApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SpineLabelTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun subtitleIsDroppedOnlyAsAFallback() {
        assertEquals(listOf("Метро 2033. 2-е издание", "Метро 2033"), spineTitles("Метро 2033.  2-е издание"))
        assertEquals(listOf("Шерлок Холмс, детектив-консультант", "Шерлок Холмс"), spineTitles("Шерлок Холмс, детектив-консультант"))
        assertEquals(listOf("Кольт Экспресс"), spineTitles("Кольт Экспресс"))
        assertEquals(listOf("Тип-топ"), spineTitles("Тип-топ"))
        assertEquals(listOf("детектив-", "консультант"), spineWords("детектив-консультант"))
    }

    /** The owner's shelf from 17.12: every title whole, on the narrowest and widest box, without a word cut in two. */
    @Test fun ownersTitlesFitWithoutBreakingWords() {
        val unit = 412f / 390f
        val results = mutableListOf<Pair<String, SpineLabel>>()
        compose.runOnUiThread { compose.activity.setContent {
            val measurer = rememberTextMeasurer(64)
            val density = LocalDensity.current
            // Two densities: S24 at its own scale and a 2× screen, where rounding differs.
            for (scale in listOf(1f, 2f / 3f)) for (title in owners + reference) for (width in listOf(21, 27)) {
                val px = unit * density.density * scale
                val w = width * px
                val h = 64 * px
                results += "$title@$width×$scale" to spineLabel(measurer, density, title, Color.White, px,
                    h * .74f - px * .8f - (h * .075f + px * .5f), w - w * .11f - 1.2f * px)
            }
            // Two boxes carry «×2», as on a shared shelf where two members own the same game.
            androidx.compose.runtime.CompositionLocalProvider(LocalShelfMarks provides ShelfMarks(mapOf("own-1" to 2, "own-7" to 3))) {
            FlowRow(Modifier.fillMaxSize().background(Color(0xFF3B2414)).padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                owners.forEachIndexed { i, title ->
                    Spine(GameDocument.manual(title, "", 1, "own-$i"),
                        Modifier.width((unit * spineWidth("own-$i")).dp).height((unit * 64).dp))
                }
            }
            }
        } }
        compose.waitForIdle()
        System.getProperty("nastolki.shots")?.takeIf(String::isNotBlank)?.let { captureScreenRoboImage("$it/30-корешки.png") }
        for ((name, label) in results) {
            val text = label.text
            assertTrue("$name does not fit", label.fits)
            assertTrue("$name below ${SPINE_LAST}", label.font >= SPINE_LAST)
            val shown = text.layoutInput.text.text
            for (line in 0 until text.lineCount - 1) {
                val end = text.getLineEnd(line)
                assertTrue("$name breaks a word: «${shown.substring(text.getLineStart(line), end)}»",
                    shown[end - 1] in " \u200B-" || shown[end] == ' ')
            }
        }
    }

    private companion object {
        val owners = listOf(
            "Караганда", "Каркасон", "Каркассон big box", "Картахена", "Кингдомино", "Кольт Экспресс", "Корова 006",
            "Корсары", "Котики", "Метро 2033. 2-е издание", "Неустрашимые: Нормандия", "Опасные слова",
            "Паладины Западного королевства", "Пэчворк", "Роскошь", "Сквозь века. Новая история цивилизации",
            "Сквер динозавров", "Сумеречная борьба", "Такеноко", "Тип-топ", "Цивилизация от начала времён",
            "Цитадель времени", "Шакал. Остров сокровищ", "Шерлок Холмс, детектив-консультант", "Эпоха мастеров",
            "Adventure Games. Квест-приключение: Туманное утро", "Ужас Аркхэма. Третья редакция", "Брюгге", "Азул",
        )
        val reference = listOf("Имаджинариум", "Гномы-вредители", "Взрывные котята", "Покорение Марса", "Соображарий",
            "Спящие королевы", "Terraforming Mars", "Gloomhaven")
    }
}
