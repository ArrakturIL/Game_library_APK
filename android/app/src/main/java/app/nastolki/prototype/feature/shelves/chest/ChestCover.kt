package app.nastolki.prototype.feature.shelves.chest

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.ui.boxColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The lid of a box standing face out (Любимые, Частые) when it has no cover photo: the same brass-bound chest as
 * on the shelves, the title across its plaque. [unit] in dp per scene unit; [fallback] until it has grown.
 */
@Composable
internal fun ChestCover(game: GameDocument, unit: Float, modifier: Modifier, fallback: @Composable () -> Unit) {
    val (faceColor, _) = boxColors(game)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var px by remember { mutableStateOf(IntSize.Zero) }
    val key = "lid|" + ChestCache.key(game.title, faceColor.toArgb(), px.width, px.height)
    val r = unit * density.density
    fun mask() = ChestCache.coverMask(game.title, px.width, px.height, r, measurer, density)
    var face by remember(key) {
        mutableStateOf(ChestCache.get(key) ?: if (ChestCache.inline && px.width > 0)
            ChestCache.grow(key, game.title, faceColor.toArgb(), px.width, px.height, r, mask()) else null)
    }
    LaunchedEffect(key) {
        if (face == null && px.width > 0 && px.height > 0) {
            // Where bitmaps cannot be made (old graphics in tests), the box simply stays flat.
            val text = runCatching { mask() }.getOrNull() ?: return@LaunchedEffect
            face = withContext(Dispatchers.Default) { ChestCache.grow(key, game.title, faceColor.toArgb(), px.width, px.height, r, text) }
        }
    }
    val ready = face
    val sized = modifier.onSizeChanged { px = it }
    if (ready == null) { Spacer(sized); fallback(); return }
    val paint = remember(ready) { ChestPaint(ready) }
    Spacer(sized.drawBehind {
        val w = ready.maps.w; val h = ready.maps.h
        with(paint) { front(ChestLight.lamp(w, h), floatArrayOf(w / 2f, h / 2f, h * 16f), r) }
    })
}
