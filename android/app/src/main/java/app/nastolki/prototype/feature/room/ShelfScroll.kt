package app.nastolki.prototype.feature.room

internal fun shelfScrollViewport(visibleRows: Int, rowPx: Int): Int = visibleRows * rowPx

internal fun shelfScrollFraction(index: Int, offset: Int, rows: Int, visibleRows: Int, rowPx: Int): Float {
    val travel = (rows - visibleRows) * rowPx
    if (travel <= 0) return 0f
    return ((index * rowPx + offset) / travel.toFloat()).coerceIn(0f, 1f)
}
