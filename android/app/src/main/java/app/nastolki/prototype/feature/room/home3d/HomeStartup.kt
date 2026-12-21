package app.nastolki.prototype.feature.room.home3d

/** null means the Compose viewport has not been measured; an empty set is a valid empty shelf. */
internal fun homeFrameReady(required: Set<String>?, rendered: Set<String>): Boolean =
    required != null && rendered.containsAll(required) &&
        "Table" in rendered && "Plaque" in rendered && "Wall" in rendered
