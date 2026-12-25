package app.nastolki.prototype.feature.room.home3d

import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeAgePlacementTest {
    @Test fun ageTileRestsOnFeltAndKeepsItsTapOnThreeAndFourRows() {
        for ((width, height) in listOf(412f to 915f, 393f to 659f)) {
            val layout = RoomLayout(width, height)
            val p = HomeProjection(width, height)
            val table = HomeDraw("Table", layout.table, .48f, .42f)
            for (compact in listOf(false, true)) {
                val u = layout.unit
                val artHeight = (if (compact) 34f else 40f) * u
                val itemWidth = (if (compact) 42f else 50f) * u
                val hit = RoomRect(layout.felt.centerX - itemWidth / 2, layout.felt.bottom - 58f * u,
                    itemWidth, 58f * u)
                val image = hit.copy(left = hit.left + 1.5f * u, top = hit.bottom - 17f * u - artHeight,
                    width = hit.width - 3f * u, height = artHeight)
                val tile = seatHomeAge(p, table, HomeDraw("Age", homeArtBounds("Age", image), .60f, .125f))
                val nearZ = table.z - .075f * table.depth
                val farZ = table.z - .951f * table.depth
                val nearY = p.unproject(table.rect.centerX, table.rect.centerY + .120f * table.rect.height, table.z).y
                val farY = p.unproject(table.rect.centerX, table.rect.centerY - .419f * table.rect.height, table.z).y
                val center = tile.rect.centerX
                for (sourceY in listOf(10f, 240f)) {
                    val fraction = (sourceY - 1f) / 310f
                    val z = tile.z + (-.995f - HOME_TILE_LIFT + .96f * fraction) * tile.depth
                    val y = p.unproject(center, tile.rect.top + (fraction + 53f / 310f) * tile.rect.height, tile.z).y
                    assertTrue(z in farZ..nearZ)
                    val expected = nearY + (farY - nearY) * (nearZ - z) / (nearZ - farZ)
                    assertEquals(expected + .0005f, y, .0001f)
                }
                val centerOfArt = p.unproject(center, tile.rect.centerY, tile.z)
                for (tilt in listOf(HomeTilt(), HomeTilt(-.9f, 0f), HomeTilt(.9f, 0f), HomeTilt(0f, -.9f))) {
                    assertTrue(p.pickable(hit, tile.z, tilt, p.project(centerOfArt, tilt)))
                }
            }
        }
    }
}
