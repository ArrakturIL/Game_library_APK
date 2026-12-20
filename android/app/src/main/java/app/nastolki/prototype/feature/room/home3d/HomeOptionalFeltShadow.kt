package app.nastolki.prototype.feature.room.home3d

internal const val HOME_RENDERER_TAG = "HomeRenderer"

private const val FELT_SHADOW_SLOT = 4

/** A missing optional overlay must not prevent the existing room from drawing. */
internal fun <T> optionalFeltShadow(report: (Throwable) -> Unit, load: () -> T): T? =
    try {
        load()
    } catch (error: Exception) {
        report(error)
        null
    } catch (error: LinkageError) {
        report(error)
        null
    }

internal fun homeFeltShadowSlot(primitiveCount: Int): Int? =
    FELT_SHADOW_SLOT.takeIf { it < primitiveCount }
