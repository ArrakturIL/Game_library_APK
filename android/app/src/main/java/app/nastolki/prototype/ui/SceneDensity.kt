package app.nastolki.prototype.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * Words drawn on things (captions on the felt, plaques, the case) live in places of a fixed size: with the phone's font
 * at 130% they were cut («сложнос», «категори»). The scene is already sized to be read, so there the phone's setting is
 * held at [most]; sheets of paper scroll and may grow further.
 */
@Composable
internal fun FontScaleAtMost(most: Float, content: @Composable () -> Unit) {
    val now = LocalDensity.current
    if (now.fontScale <= most) content()
    else CompositionLocalProvider(LocalDensity provides Density(now.density, most), content = content)
}
