package app.nastolki.prototype.feature.room.home3d

// Expose the side and top of each box towards the inside of its cubby.
// z=0 (the original printed face and tap rectangle) never moves.
internal fun homeSideReveal(name: String, width: Float, height: Float): Pair<Float, Float> {
    if (!name.startsWith("Side_")) return 0f to 0f
    val slot = name.substringAfter('_').toIntOrNull() ?: return 0f to 0f
    if (slot !in 0..7) return 0f to 0f
    return (if (slot < 4) width * .048f else -width * .048f) to height * .072f
}
