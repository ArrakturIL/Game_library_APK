package app.nastolki.prototype.feature.filters

/** Scene units from .f and #felt.many in src/index.css. A token is not an img. */
internal data class PwaTableArt(
    val slotWidth: Int,
    val imageHeight: Int,
    val medalSize: Int,
    val medalGlyphSize: Int,
) {
    val medalMargin = 2
    val dieSize = 34
}

internal fun pwaTableArt(compact: Boolean) =
    if (compact) PwaTableArt(42, 34, 32, 16) else PwaTableArt(50, 40, 36, 18)
