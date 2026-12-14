package app.nastolki.prototype.data.covers

import org.junit.Assert.*
import org.junit.Test

class CoverRulesTest {
    @Test fun saturatedRedOutweighsWhiteAndGrey() {
        val color = requireNotNull(pickCoverColor(intArrayOf(
            0xfffafafa.toInt(), 0xfffafafa.toInt(), 0xff808080.toInt(),
            0xffc81e1e.toInt(), 0xffbe1923.toInt(),
        )))
        assertTrue((color shr 16 and 255) > 150)
        assertTrue((color shr 8 and 255) < 80)
    }

    @Test fun whiteBlackAndTransparentDoNotSetBoxColor() {
        assertNull(pickCoverColor(intArrayOf(-1, 0xff000000.toInt())))
        assertNull(pickCoverColor(intArrayOf(0x7fff0000)))
    }

    @Test fun inkMatchesWeb() {
        assertEquals(0xff2a1a0a.toInt(), coverInk(0xfff0c232.toInt()))
        assertEquals(0xfff7e8c8.toInt(), coverInk(0xff173a5e.toInt()))
    }

    @Test fun thumbnailResizesShortSideWithoutUpscaling() {
        assertEquals(720 to 480, coverThumbnailSize(3000, 2000))
        assertEquals(480 to 720, coverThumbnailSize(1200, 1800))
        assertEquals(300 to 200, coverThumbnailSize(300, 200))
    }

    @Test fun onlyAllowedHostsUseServerProxy() {
        val bgg = "https://cf.geekdo-images.com/example.jpg"
        val other = "https://publisher.example/cover.jpg"
        assertEquals(CoverRoute.Proxy, coverRoute(bgg))
        assertEquals(CoverRoute.Direct, coverRoute(other))
        assertEquals(CoverRoute.Direct, coverRoute("https://geekdo-images.com.publisher.example/cover.jpg"))
        assertNull(coverRoute("http://publisher.example/cover.jpg"))
        assertNull(coverRoute("https://user@publisher.example/cover.jpg"))
        assertNull(coverRoute("https://127.0.0.1/cover.jpg"))
    }
}
