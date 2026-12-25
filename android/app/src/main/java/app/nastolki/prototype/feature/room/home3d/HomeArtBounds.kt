package app.nastolki.prototype.feature.room.home3d

import app.nastolki.prototype.ui.RoomRect

/** GLB faces are trimmed; keep the neutral footprint of the original fitted artwork. */
internal fun homeArtBounds(name: String, box: RoomRect, line: Boolean = true): RoomRect {
    val source = when (name) {
        "Plaque" -> floatArrayOf(800f, 258f, 2f, 1f, 792f, 236f)
        "Medal_0", "Played", "Owner" -> floatArrayOf(200f, 191f, 7f, 1f, 194f, 189f)
        "Meeple" -> floatArrayOf(400f, 396f, 67f, 47f, 331f, 352f)
        "Hourglass" -> floatArrayOf(400f, 394f, 111f, 4f, 292f, 371f)
        "Weight" -> floatArrayOf(400f, 395f, 86f, 27f, 315f, 373f)
        "Age" -> floatArrayOf(400f, 363f, 44f, 1f, 365f, 311f)
        "Cards" -> floatArrayOf(400f, 403f, 21f, 34f, 390f, 358f)
        "Die" -> floatArrayOf(400f, 408f, 73f, 62f, 332f, 356f)
        "Drawer" -> floatArrayOf(400f, 307f, 3f, 10f, 397f, 296f)
        "RoundButton_0", "RoundButton_1", "RoundButton_2", "RoundButton_3", "RoundButton_4" -> floatArrayOf(220f, 221f, 12f, 9f, 209f, 210f)
        "Pin" -> floatArrayOf(47f, 53f, 2f, 2f, 45f, 52f)
        "Quill" -> floatArrayOf(189f, 300f, 6f, 2f, 187f, 293f)
        // These two are stretched over their whole place, as their pictures are.
        "Nameplate" -> return trimmed(box, 900f, 146f, 4f, 4f, 895f, 143f)
        "Note" -> return trimmed(box, 600f, 780f, 2f, 2f, 598f, 778f)
        else -> return box
    }
    val scale = minOf(box.width / source[0], box.height / source[1])
    val x = box.centerX - source[0] * scale / 2f
    val y = box.centerY - source[1] * scale / 2f
    // The tile stands on a corner: with its tip on the line of the others all of its body hangs above them. It goes
    // down until its middle is where the weight's is (owner, 22.12).
    val seat = if (line && name == "Age") box.height * .165f else 0f
    return RoomRect(x + source[2] * scale, y + source[3] * scale + seat,
        (source[4] - source[2]) * scale, (source[5] - source[3]) * scale)
}

private fun trimmed(b: RoomRect, w: Float, h: Float, left: Float, top: Float, right: Float, bottom: Float) = RoomRect(
    b.left + b.width * left / w, b.top + b.height * top / h, b.width * (right - left) / w, b.height * (bottom - top) / h)
