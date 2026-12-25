package app.nastolki.prototype.ui

// Port of Cabinet.tsx, GameOnTable.tsx and fit.ts; sizes are in 390px scene units.
internal fun spineFontSize(title: String): Float {
    val longest = title.split(Regex("\\s+|(?<=-)")).maxOf { it.length }.coerceAtLeast(1)
    return (47f / (longest * .56f)).coerceIn(6f, 12.5f)
}

internal fun placeholderFontSize(title: String): Float = when (title.length) {
    in 0..10 -> 17f
    in 11..18 -> 15f
    in 19..26 -> 13f
    else -> 11.5f
}

internal fun medalFontSize(value: String): Float = when (value.length) {
    in 0..3 -> 16f
    4 -> 14f
    5 -> 12.5f
    else -> 11f
}

internal inline fun fitSceneFont(start: Float, min: Float, fits: (Float) -> Boolean): Float {
    var size = start
    while (size > min && !fits(size)) size = (size - .5f).coerceAtLeast(min)
    return size
}
