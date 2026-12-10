package app.nastolki.prototype.room

import kotlin.math.sin

internal data class RoomRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right get() = left + width
    val bottom get() = top + height
    val centerX get() = left + width * .5f
    val centerY get() = top + height * .5f

    fun to(other: RoomRect, progress: Float) = RoomRect(
        left + (other.left - left) * progress,
        top + (other.top - top) * progress,
        width + (other.width - width) * progress,
        height + (other.height - height) * progress,
    )
}

/** Stage geometry from src/index.css and src/useStageScale.ts. System insets are already applied. */
internal class RoomLayout(private val width: Float, private val height: Float) {
    private val rowHeight = 91.93f
    val cutRows = if (height / 750f >= width / 390f) 0 else 1
    private val cut = cutRows * rowHeight
    val unit = minOf(width / 390f, height / (750f - cut))
    private val h = height / unit
    private val inset = (width - 390f * unit) / 2f
    private val mid = ((h - 750f + cut).coerceAtLeast(0f) * .35f).coerceAtMost(24f)
    val worldOriginY = (580f + mid) * unit
    val selectionShift get() = (-140f + 2f * cut + selectedMid - mid) * unit
    val selectedMid = minOf(mid, h - 690f)
    fun rect(x: Float, y: Float, w: Float, h: Float) = RoomRect(inset + x * unit, y * unit, w * unit, h * unit)

    val header = rect(0f, 0f, 390f, 84f)
    val plaque = rect(75f, 6f, 240f, 77f)
    val medal = rect(332f, 18f, 50f, 48f)
    val medalCaption = rect(328f, 66f, 58f, 17f)
    val search = rect(20f, 14f, 300f, 57f)
    val cabinet = rect(0f, 84f + mid, 390f, 416.6f - cut)
    val shelfRowsVisible = 4 - cutRows
    val window = rect(79.7f, 125.65f + mid, 230.9f, 353.4f - cut)
    val tools = rect(8f, h - 100f, 374f, 86f)
    val table = rect(-85f, 512f + mid - cut, 560f, 191.2f)
    val felt = rect(8f, 536f + mid - cut, 374f, 80f)
    val hits = rect(0f, 642f + mid - cut, 390f, 27f)
    val caseEdge = RoomRect(width - 22f * unit, height / 2f - 34f * unit, 22f * unit, 68f * unit)
    val focusedTable = rect(-365f, 304f + selectedMid, 1120f, 382.4f)
    val detailTitle = rect(20f, 228f + selectedMid, 350f, 64f)
    val openBox = rect(125f, 360f + selectedMid, 140f, 140f)
    val blankBox = rect(95f, 338f + selectedMid, 200f, 186f)
    val stats = rect(10f, 333f + selectedMid, 370f, 211f)
    val note = rect(11f, 134f + selectedMid, 103f, 77f)
    val fallbackSpine = rect(184f, 260f + mid, 22f, 64f)

    fun boxAt(source: RoomRect, progress: Float, target: RoomRect = openBox): RoomRect {
        val t = progress.coerceIn(0f, 1f)
        if (t == 0f) return source
        if (t == 1f) return target
        val linear = source.to(target, t)
        return linear.copy(top = linear.top - sin(Math.PI * t).toFloat() * 64f * unit)
    }
}

internal fun <T> roomSource(own: List<T>, sample: List<T>, demo: Boolean): List<T> =
    if (demo && own.isEmpty()) sample else own
