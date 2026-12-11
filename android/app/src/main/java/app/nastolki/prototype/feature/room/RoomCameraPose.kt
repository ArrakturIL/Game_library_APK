package app.nastolki.prototype.feature.room

internal data class CameraPose(val yaw: Float, val shift: Float, val zoom: Float, val opacity: Float)

internal fun roomCameraPose(turn: Float, tools: Boolean): CameraPose {
    val p = turn.coerceIn(0f, 1f)
    val away = if (tools) 1f - p else p
    if (away == 0f) return CameraPose(0f, 0f, 1f, 1f)
    val direction = if (tools) 1f else -1f
    val opacity = if (tools) ((p - .14f) / .72f).coerceIn(0f, 1f)
        else if (p >= 1f) 0f else 1f
    return CameraPose(-direction * 17f * away, direction * .09f * away, 1f + .24f * away, opacity)
}
