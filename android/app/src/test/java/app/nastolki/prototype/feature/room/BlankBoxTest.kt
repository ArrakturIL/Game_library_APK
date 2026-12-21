package app.nastolki.prototype.feature.room

import android.content.Context
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class BlankBoxTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun light(color: Int) = Color.red(color) + Color.green(color) + Color.blue(color)

    @Test fun theLidIsCutOutWithoutTheSidesOrTheBackground() {
        val lid = BlankBox(context, Color.WHITE).lid(512)
        val middle = light(lid.getPixel(256, 430))
        for (x in listOf(5, 506)) for (y in listOf(5, 506)) {
            val corner = lid.getPixel(x, y)
            assertEquals(255, Color.alpha(corner))
            assertTrue("corner $x,$y", light(corner) > middle * .85f)
        }
    }

    @Test fun theGameColourTintsTheCardboard() {
        val white = BlankBox(context, Color.WHITE).lid(256).getPixel(128, 215)
        val red = BlankBox(context, Color.RED).lid(256).getPixel(128, 215)
        assertEquals(Color.red(white).toFloat(), Color.red(red).toFloat(), 2f)
        assertEquals(Color.green(white) * .6f, Color.green(red).toFloat(), 3f)
    }

    @Test fun aBoxWithoutACoverKeepsItsEdgeFreeOfTheTitle() {
        fun box(title: String) = BoxSkin.build(context, title, Color.RED, Color.WHITE, null, true, .3f)
        val short = box("Уно"); val long = box("Ужас Аркхэма. Карточная игра")
        assertTrue(short.spine.sameAs(long.spine))
        assertTrue(!short.cover.sameAs(long.cover))
    }
}
