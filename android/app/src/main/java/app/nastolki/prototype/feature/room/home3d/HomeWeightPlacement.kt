package app.nastolki.prototype.feature.room.home3d

// The lower profiles of home_weight_mesh.py. Each has two extremes along the depth axis.
private val weightFoot = arrayOf(
    floatArrayOf(347f, 19f, .39f), floatArrayOf(343f, 26f, .42f),
    floatArrayOf(329f, 31f, .44f), floatArrayOf(318f, 29f, .43f),
    floatArrayOf(310f, 25f, .41f),
)
private val polarities = floatArrayOf(-1f, 1f)

private class FeltPlane(p: HomeProjection, table: HomeDraw) {
    private val rect = table.rect
    // Actual inner felt edge from build-home-scene.py, not the art rectangle.
    val nearY = p.unproject(rect.centerX, rect.centerY + .120f * rect.height, table.z).y
    val nearZ = table.z - .075f * table.depth
    val farZ = table.z - .951f * table.depth
    val rise = (p.unproject(rect.centerX, rect.centerY - .419f * rect.height, table.z).y - nearY) / (nearZ - farZ)
    fun yAt(z: Float) = nearY + rise * (nearZ - z)
}

private inline fun forWeightFoot(weight: HomeDraw, vertex: (screenY: Float, localDepth: Float) -> Unit) {
    for ((y, ry, rz) in weightFoot) {
        for (sign in polarities) {
            val sy = weight.rect.top + ((y + ry * sign - 27f) / 346f) * weight.rect.height
            vertex(sy, (-.51f + rz * sign) * weight.depth)
        }
    }
}

internal fun homeWeightClearance(p: HomeProjection, table: HomeDraw, weight: HomeDraw): Float {
    val felt = FeltPlane(p, table)
    var gap = Float.POSITIVE_INFINITY
    forWeightFoot(weight) { sy, dz ->
        gap = minOf(gap, p.unproject(weight.rect.centerX, sy, weight.z).y - felt.yAt(weight.z + dz))
    }
    return gap
}

/** Slide along the neutral camera rays; maximum intersection depth keeps the full foot above the felt. */
internal fun seatHomeWeight(p: HomeProjection, table: HomeDraw, weight: HomeDraw): HomeDraw {
    return seatHomeProp(p, table, weight) { visit -> forWeightFoot(weight, visit) }
}

internal fun seatHomeHourglass(p: HomeProjection, table: HomeDraw, hourglass: HomeDraw): HomeDraw {
    return seatHomeProp(p, table, hourglass) { visit ->
        // The lower brass rings and feet of home_hourglass_mesh.py.
        for ((y, rise, radius, center) in hourglassFoot) {
            for (sign in polarities) {
                val screenY = hourglass.rect.top + (y + rise * sign - 4f) / 367f * hourglass.rect.height
                visit(screenY, (center + radius / 181f * sign) * hourglass.depth)
            }
        }
    }
}

private val hourglassFoot = arrayOf(
    floatArrayOf(329f, 22f, 73f, -.51f), floatArrayOf(325f, 30f, 88f, -.51f),
    floatArrayOf(314f, 31f, 90f, -.51f), floatArrayOf(351f, 4f, 8f, -.26f),
    floatArrayOf(347f, 4f, 10f, -.26f), floatArrayOf(340f, 4f, 12f, -.26f),
)

private val meepleFeet = listOf(349f, 334f, 324f)
private val meepleRings = listOf(.975f to 0f, 1f to .065f, 1f to .935f, .975f to 1f)

internal fun seatHomeMeeple(p: HomeProjection, table: HomeDraw, meeple: HomeDraw): HomeDraw {
    return seatHomeProp(p, table, meeple) { visit ->
        // Heel and toe heights across the four bevel rings, from home_meeple_mesh.py.
        for ((inset, t) in meepleRings) {
            for (y in meepleFeet) {
                val sy = meeple.rect.top + (195f + (y - 195f) * inset - 39f * t - 47f) / 306f * meeple.rect.height
                visit(sy, -.83f * t * meeple.depth)
            }
        }
    }
}

// The bottom hull in depth/height from home_die_mesh.py. These are the
// only vertices that can touch felt; testing the whole rounded mesh is redundant.
private val dieFoot = listOf(
    -.972695f to .014016f, -.972579f to .003810f, -.970957f to -.007559f,
    -.962759f to -.030211f, -.940800f to -.056827f, -.379200f to -.498933f,
    -.349935f to -.512641f, -.329051f to -.512883f, -.319526f to -.510289f,
    -.311489f to -.506501f, -.300179f to -.497849f, -.290197f to -.484720f,
    -.056197f to -.071323f, -.049744f to -.055416f, -.047305f to -.039780f,
)

internal fun seatHomeDie(p: HomeProjection, table: HomeDraw, die: HomeDraw): HomeDraw {
    return seatHomeProp(p, table, die) { visit ->
        for ((z, y) in dieFoot) visit(die.rect.centerY - y * die.rect.height, z * die.depth)
    }
}

internal fun seatHomeMedal(p: HomeProjection, table: HomeDraw, medal: HomeDraw): HomeDraw {
    return seatHomeProp(p, table, medal) { visit ->
        // Lowest point for each section of the brass edge and bevel.
        // The ring widths are from home_medal_mesh.PROFILE.
        for ((radius, z) in listOf(.478f to -.043f, .5f to -.104f, .5f to -.187f, .483f to -.246f)) {
            visit(medal.rect.centerY + radius * medal.rect.height, z * medal.depth)
        }
    }
}

// The two painted solids lie flat: pivot their foot at the felt, then
// align the model depth with the same table plane used as its shadow receiver.
internal fun seatHomeAge(p: HomeProjection, table: HomeDraw, tile: HomeDraw): HomeDraw =
    seatHomeSheet(p, table, tile, (125.75f - 1f) / 310f, 53f / 310f, -.995f, .96f)

// Source-space thickness from home_cards_mesh.py. Seat the bottom card, not the graphic silhouette.
internal const val HOME_CARD_STOCK = 11f / 324f

internal fun seatHomeCards(p: HomeProjection, table: HomeDraw, cards: HomeDraw): HomeDraw =
    seatHomeSheet(p, table, cards, (184.5f - 34f) / 324f, HOME_CARD_STOCK, -.97f, .87f)

// Keep pads distinctly above the felt and its separate VSM receiver.
internal const val HOME_CONTACT_LIFT = .0022f

private data class ContactFootprint(val width: Float, val span: Float, val centerZ: Float)

private val lowContacts = mapOf(
    "Meeple" to ContactFootprint(1.10f, 1.01f, -.46f),
    "Hourglass" to ContactFootprint(1.22f, 1.13f, -.56f),
    "Weight" to ContactFootprint(1.10f, 1.14f, -.54f),
    "Cards" to ContactFootprint(1.34f, 1.29f, -.545f),
    "Age" to ContactFootprint(1.20f, 1f, -.60f),
    "Played" to ContactFootprint(.84f, .32f, -.24f),
    "Owner" to ContactFootprint(.84f, .32f, -.24f),
    "Die" to ContactFootprint(1.06f, 1.03f, -.835f),
)

/** The mesh sits on the felt and does not modify the object's paint or its touch geometry. */
internal fun homeContactMatrix(p: HomeProjection, table: HomeDraw, prop: HomeDraw): FloatArray? {
    val footprint = lowContacts[prop.node] ?: return null
    // During a throw use the real dynamic shadow; the short footprint is only for the resting die.
    if (prop.node == "Die" && kotlin.math.cos(prop.angle) < .997f) return null
    val felt = FeltPlane(p, table)
    val left = p.unproject(prop.rect.left, prop.rect.top, prop.z).x
    val right = p.unproject(prop.rect.right, prop.rect.top, prop.z).x
    val width = (right - left) * footprint.width
    val span = prop.depth * footprint.span
    val centerZ = prop.z + prop.depth * footprint.centerZ
    val centerY = felt.yAt(centerZ) + HOME_CONTACT_LIFT
    return floatArrayOf(width, 0f, 0f, 0f, 0f, felt.rise * span, -span, 0f,
        0f, 1f, 0f, 0f, (left + right) * .5f, centerY, centerZ, 1f)
}

private fun seatHomeSheet(
    p: HomeProjection, table: HomeDraw, sheet: HomeDraw, pivotY: Float, thickness: Float, backZ: Float, slopeZ: Float,
): HomeDraw {
    val felt = FeltPlane(p, table)
    val rect = sheet.rect
    val yFoot = rect.top + (pivotY + thickness) * rect.height
    val zUnit = backZ + slopeZ * pivotY
    fun depthAt(z: Float): Float {
        val top = p.unproject(rect.centerX, rect.top, z).y
        val bottom = p.unproject(rect.centerX, rect.top + rect.height, z).y
        return (top - bottom) / (slopeZ * felt.rise)
    }
    fun gapAt(z: Float): Float {
        val foot = p.unproject(rect.centerX, yFoot, z).y
        return foot - felt.yAt(z + zUnit * depthAt(z))
    }
    val gap = gapAt(0f)
    val slope = gapAt(1f) - gap
    if (!slope.isFinite() || slope <= .001f) return sheet
    val z = (.0005f - gap) / slope
    return sheet.copy(z = z, depth = depthAt(z))
}

private fun seatHomeProp(
    p: HomeProjection,
    table: HomeDraw,
    prop: HomeDraw,
    forFoot: ((Float, Float) -> Unit) -> Unit,
): HomeDraw {
    val felt = FeltPlane(p, table)
    var depth = felt.farZ
    forFoot { sy, dz ->
        val y0 = p.unproject(prop.rect.centerX, sy, 0f).y
        val y1 = p.unproject(prop.rect.centerX, sy, 1f).y
        val slope = y1 - y0 + felt.rise
        if (slope > .001f) depth = maxOf(depth, (felt.yAt(dz) - y0) / slope)
    }
    return prop.copy(z = minOf(depth, prop.z))
}
