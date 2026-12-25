package app.nastolki.prototype.feature.room.home3d

import app.nastolki.prototype.feature.room.BoxFlight
import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeOpenedTest {
    private val layout = RoomLayout(412f, 915f)
    private val screen = RoomRect(0f, 0f, 412f, 915f)
    private val lens = HomeProjection(412f, 915f)
    private val opened = HomeOpened(layout, 1f, HomePoint(0f, 0f))
    private val move = HomeMove({ 1f }, 206f, layout.worldOriginY, layout.selectionShift, layout.focusedTable, layout.cabinet, opened)
    private val spine = RoomRect(244f, 163f, 27f, 80f)
    private fun table(p: Float) = move.at(HomeDraw("Table", layout.table, .48f, TABLE_DEPTH, lit = true), p, screen)
    private fun box(p: Float, aspect: Float = 1f) = homeOpenBox(lens,
        HomeOpenBox(BoxFlight(aspect, .34f, spine, layout.openBox), listOf(null, null, null), { p }, { 1f }), table(p), 412f, 915f)

    private fun at(m: FloatArray, x: Float, y: Float, z: Float) = HomeVector(m[0] * x + m[4] * y + m[8] * z + m[12],
        m[1] * x + m[5] * y + m[9] * z + m[13], m[2] * x + m[6] * y + m[10] * z + m[14])
    private fun corners(d: HomeDraw) = listOf(-.5f, .5f).flatMap { x -> listOf(-.5f, .5f).flatMap { y -> listOf(0f, -1f).map { z -> at(d.model!!.m, x, y, z) } } }

    @Test fun theBoxLiesFlatOnTheFeltInItsPlace() {
        for (aspect in listOf(.7f, 1f, 1.5f)) {
            val lying = box(1f, aspect).first()
            val felt = FeltPlane(lens, table(1f))
            val foot = listOf(-.5f, .5f).flatMap { x -> listOf(-.5f, .5f).map { y -> felt.above(at(lying.model!!.m, x, y, -1f)) } }
            foot.forEach { assertEquals(0f, it, .03f) }
            val seen = corners(lying).map { lens.project(it, HomeTilt()) }
            assertEquals(layout.openBox.centerX, (seen.minOf { it.x } + seen.maxOf { it.x }) / 2f, 1.5f)
            assertEquals(layout.openBox.centerY, (seen.minOf { it.y } + seen.maxOf { it.y }) / 2f, 1.5f)
        }
    }

    @Test fun theBoxLeavesTheShelfFromItsOwnPlace() {
        // Only the spine faces the player there: the lower side of the lying box.
        val model = box(0f).first().model!!.m
        val seen = listOf(-.5f, .5f).flatMap { x -> listOf(0f, -1f).map { z -> at(model, x, -.5f, z) } }.map { lens.project(it, HomeTilt()) }
        assertEquals(spine.left, seen.minOf { it.x }, 2f)
        assertEquals(spine.bottom, seen.maxOf { it.y }, 2f)
    }

    @Test fun theFilterObjectsSetOffFromWhereTheyStood() {
        val from = (OPENED_ICONS.map { it.first } + listOf("Cards", "Played", "Owner", "Die"))
            .associateWith { HomeDraw(it, RoomRect(100f, 600f, 30f, 30f), .4f, .125f, lit = true) }
        val start = opened.props(lens, 0f, table(0f), from) { it }.associateBy { it.node }
        assertEquals(from.keys, start.keys)
        for ((node, draw) in from) {
            assertEquals(draw.rect, start.getValue(node).rect)
            assertEquals(draw.z, start.getValue(node).z, 0f)
        }
        val end = opened.props(lens, 1f, table(1f), from) { it }.map { it.node }.toSet()
        assertEquals(OPENED_ICONS.map { it.first }.toSet() + (0..3).map { "Stat_$it" }, end)
    }

    @Test fun aMedalLiesOnTheFeltYetLooksRound() {
        val medal = opened.props(lens, 1f, table(1f), emptyMap()) { it }.first { it.node == "Stat_1" }
        val m = medal.model!!.m
        val felt = FeltPlane(lens, table(1f))
        assertEquals(0f, felt.above(at(m, 0f, .5f, -.284f)), .01f)
        assertEquals(0f, felt.above(at(m, 0f, -.5f, -.284f)), .01f)
        val top = lens.project(at(m, 0f, .5f, 0f), HomeTilt())
        val bottom = lens.project(at(m, 0f, -.5f, 0f), HomeTilt())
        assertEquals(medal.rect.height, bottom.y - top.y, 2.5f)
    }

    @Test fun plateAndButtonsComeFromBeyondTheScreen() {
        val plate = HomeDraw("Nameplate", layout.detailTitle, .3f, .07f, arrives = true)
        assertTrue(move.at(plate, HomeMove.ARRIVES_AT, screen).rect.bottom < layout.detailTitle.top)
        assertEquals(plate, move.at(plate, 1f, screen))
    }

    @Test fun aPlateOfAnyWidthIsWholeAndKeepsItsCorners() {
        for (width in listOf(20f, 90f, 330f)) {
            val r = RoomRect(10f, 500f, width, 40f)
            val (left, middle, right) = homeSlab(0, r, 12f)
            assertEquals(r.left, left.rect.left, 0f)
            assertEquals(left.rect.right, middle.rect.left, .01f)
            assertEquals(middle.rect.right, right.rect.left, .01f)
            assertEquals(r.right, right.rect.right, .01f)
            assertEquals(left.rect.width, right.rect.width, 0f)
        }
    }
}
