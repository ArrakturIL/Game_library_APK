package app.nastolki.prototype.ui.relief

import android.content.Context
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** A shader that does not compile would quietly leave every sheet flat. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReliefShaderTest {
    private val resources get() = ApplicationProvider.getApplicationContext<Context>().resources

    @Test
    fun everySheetAndPlateIsLit() {
        for (relief in Relief.entries) assertNotNull("$relief stays painted", ReliefPaint.of(resources, relief, null))
        assertNotNull("plates stay painted", TokenPaint.of(null))
    }

    @Test
    fun heightsHaveTheProportionsOfTheirPainting() {
        for (relief in Relief.entries) {
            val (w, h) = sizeOf(relief.art)
            val (mw, mh) = sizeOf(relief.map)
            assertTrue("$relief: $w×$h against $mw×$mh", abs(w.toFloat() / h - mw.toFloat() / mh) < .03f)
        }
        assertEquals("one map for one thing", Relief.entries.size, Relief.entries.map { it.map }.toSet().size)
    }

    private fun sizeOf(id: Int): Pair<Int, Int> {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
        BitmapFactory.decodeResource(resources, id, size)
        return size.outWidth to size.outHeight
    }
}
