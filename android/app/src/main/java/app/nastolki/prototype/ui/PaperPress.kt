package app.nastolki.prototype.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role

/**
 * Every pressable thing on paper sinks into it while held (PWA :active{transform:translateY(1px)}), springing back
 * on release. No ripple: a brass plate does not light up like a stock Android button.
 */
internal fun Modifier.paperPress(enabled: Boolean = true, role: Role = Role.Button, label: String? = null, onClick: () -> Unit): Modifier =
    composed {
        val source = remember { MutableInteractionSource() }
        val pressed by source.collectIsPressedAsState()
        val sink by animateFloatAsState(if (pressed && enabled) 1f else 0f, spring(.55f, 1400f), label = "press")
        graphicsLayer {
            translationY = sink * 1.6f * density
            scaleX = 1f - sink * .012f
            scaleY = 1f - sink * .012f
        }.clickable(source, null, enabled = enabled, onClickLabel = label, role = role, onClick = onClick)
    }
