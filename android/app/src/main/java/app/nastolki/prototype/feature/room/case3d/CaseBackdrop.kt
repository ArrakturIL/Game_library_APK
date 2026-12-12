package app.nastolki.prototype.feature.room.case3d

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap

/**
 * The last frame of the 3D move (open case on the table, lamp light), kept as the toolbox background so the
 * screen the move lands on is the same picture (owner, 12.12: the painted screen looked different). Null when
 * the toolbox opens without the move: then the painted background stays.
 */
internal val LocalCaseBackdrop = compositionLocalOf<ImageBitmap?> { null }
