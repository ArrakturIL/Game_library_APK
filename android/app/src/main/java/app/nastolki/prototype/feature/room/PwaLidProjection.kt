package app.nastolki.prototype.feature.room

/**
 * Corners of the static web #cube .tp in scene units, relative to #cube before CSS transform.
 * Measured with the same cover at 412×915 and 360×800: parent perspective 520px,
 * rotateX(50deg) rotateZ(-8deg), top plane translated 24px in depth.
 */
internal fun pwaLidCorners() = floatArrayOf(
    -2.682f, 22.853f, 123.362f, 9.043f, 156.667f, 126.219f, 2.570f, 147.028f,
)
