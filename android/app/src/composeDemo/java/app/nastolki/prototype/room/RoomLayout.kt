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

internal class RoomLayout(private val width: Float, private val height: Float) {
    private val u = minOf(width / 390f, height / 725f)
    val header = RoomRect(0f, 0f, width, 63f * u)
    private val cabinetW = 378f * u
    val cabinet = RoomRect((width - cabinetW) / 2f, header.bottom + 6f * u, cabinetW, cabinetW * 1160f / 1086f)
    val window = RoomRect(
        cabinet.left + cabinet.width * (79.7f / 390f),
        cabinet.top + cabinet.height * (41.65f / 416.6f),
        cabinet.width * (230.9f / 390f),
        cabinet.height * (353.4f / 416.6f),
    )
    val toolsHeight = 63f * u
    val tools = RoomRect(8f * u, height - toolsHeight - 8f * u, width - 16f * u, toolsHeight)
    val table = RoomRect(-34f * u, cabinet.bottom - 1f * u, width + 68f * u, minOf(185f * u, tools.top - cabinet.bottom))
    val focusedTable = RoomRect(-width * .36f, height * .355f, width * 1.72f, height * .53f)
    val detailTitle = RoomRect(width * .048f, height * .083f, width * .904f, 79f * u)
    private val box = minOf(width * .46f, height * .263f)
    val openBox = RoomRect((width - box) / 2f, height * .345f, box, box)
    val stats = RoomRect(width * .025f, openBox.bottom + 13f * u, width * .95f, 74f * u)
    val note = RoomRect(width * .09f, stats.bottom + 4f * u, width * .82f, (tools.top - stats.bottom - 10f * u).coerceAtLeast(0f))
    val fallbackSpine = RoomRect(window.centerX - 11f * u, window.centerY - 29f * u, 22f * u, 58f * u)

    fun boxAt(source: RoomRect, progress: Float): RoomRect {
        val t = progress.coerceIn(0f, 1f)
        if (t == 0f) return source
        if (t == 1f) return openBox
        val linear = source.to(openBox, t)
        return linear.copy(top = linear.top - sin(Math.PI * t).toFloat() * 64f * u)
    }
}

internal fun <T> roomSource(own: List<T>, sample: List<T>, demo: Boolean): List<T> =
    if (demo && own.isEmpty()) sample else own
