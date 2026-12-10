package app.nastolki.prototype

internal object CaseMotion {
    fun drag(start: Float, delta: Float, travel: Float): Float =
        if (travel > 0f) (start - delta / travel).coerceIn(0f, 1f) else start

    fun target(progress: Float, velocityPxPerSecond: Float, travel: Float): Float {
        val projected = if (travel > 0f) progress - velocityPxPerSecond / travel * 0.12f else progress
        return if (projected >= 0.5f) 1f else 0f
    }
}
