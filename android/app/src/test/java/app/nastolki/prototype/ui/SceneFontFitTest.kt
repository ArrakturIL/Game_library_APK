package app.nastolki.prototype.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneFontFitTest {
    @Test fun longTitlesUseThePwaStartingSizes() {
        val arkham = "Ужас Аркхэма. Третья редакция"
        val throughTheAges = "Сквозь века: Новая история цивилизации"
        assertEquals(10.4911f, spineFontSize(arkham), .0001f)
        assertEquals(7.6299f, spineFontSize(throughTheAges), .0001f)
        assertEquals(11.5f, placeholderFontSize(arkham), .0001f)
        assertEquals(11.5f, placeholderFontSize(throughTheAges), .0001f)
    }

    @Test fun fitUsesHalfPixelStepsAndNeverGoesBelowMinimum() {
        val checked = mutableListOf<Float>()
        assertEquals(14.5f, fitSceneFont(16f, 14f) { checked.add(it); it <= 14.5f }, .0001f)
        assertEquals(listOf(16f, 15.5f, 15f, 14.5f), checked)
        assertEquals(5.5f, fitSceneFont(6.2f, 5.5f) { false }, .0001f)
        assertTrue(medalFontSize("30–45") < medalFontSize("2–4"))
    }
}
