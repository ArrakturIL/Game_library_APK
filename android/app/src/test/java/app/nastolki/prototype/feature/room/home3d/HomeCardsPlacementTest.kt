package app.nastolki.prototype.feature.room.home3d

import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeCardsPlacementTest {
    @Test fun theBottomCardRestsOnFeltAndTheTapFollowsTheArt() {
        for ((width, height) in listOf(412f to 915f, 393f to 659f)) {
            val layout = RoomLayout(width, height)
            val p = HomeProjection(width, height)
            val table = HomeDraw("Table", layout.table, .48f, .42f)
            for (compact in listOf(false, true)) {
                val u = layout.unit
                val artHeight = (if (compact) 34f else 40f) * u
                val itemWidth = (if (compact) 42f else 50f) * u
                val hit = RoomRect(layout.felt.left + layout.felt.width * .60f,
                    layout.felt.bottom - 58f * u, itemWidth, 58f * u)
                val image = RoomRect(hit.left + 1.5f * u, hit.bottom - 17f * u - artHeight,
                    hit.width - 3f * u, artHeight)
                val cards = seatHomeCards(p, table, HomeDraw("Cards", homeArtBounds("Cards", image), .60f, .125f))
                val nearZ = table.z - .075f * table.depth
                val farZ = table.z - .951f * table.depth
                val nearY = p.unproject(table.rect.centerX, table.rect.centerY + .120f * table.rect.height, table.z).y
                val farY = p.unproject(table.rect.centerX, table.rect.centerY - .419f * table.rect.height, table.z).y
                for (sourceY in listOf(50f, 184.5f, 313f)) {
                    val fraction = (sourceY - 34f) / 324f
                    val z = cards.z + (-.97f - HOME_CARD_LIFT + .87f * fraction) * cards.depth
                    val sy = cards.rect.top + (fraction + HOME_CARD_STOCK) * cards.rect.height
                    val y = p.unproject(cards.rect.centerX, sy, cards.z).y
                    assertTrue(z in farZ..nearZ)
                    assertEquals(nearY + (farY - nearY) * (nearZ - z) / (nearZ - farZ) + .0005f, y, .0001f)
                }
                val center = p.unproject(cards.rect.centerX, cards.rect.centerY, cards.z)
                for (tilt in listOf(HomeTilt(), HomeTilt(-.9f, 0f), HomeTilt(.9f, 0f), HomeTilt(0f, -.9f))) {
                    assertTrue(p.pickable(hit, cards.z, tilt, p.project(center, tilt)))
                }
            }
        }
    }
}
