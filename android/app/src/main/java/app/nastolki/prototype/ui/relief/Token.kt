package app.nastolki.prototype.ui.relief

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A plate [high] over what is under it (below zero: a well in it), [above] and [below] are the colours of its face. */
internal data class Token(
    val radius: Dp, val high: Dp, val rim: Dp, val above: Color, val below: Color, val brass: Color,
    val dark: Float = .55f, val metal: Boolean = false, val grain: Float = 0f,
) {
    companion object {
        /** The filter tray: the painted one's browns and gold, now a board with a brass edge. */
        val TRAY = Token(16.dp, 9.dp, 2.dp, Color(0xFF4A2512), Color(0xFF2C150A), Color(0xFFC99A45), grain = .3f)
        val CHOICE = Token(22.dp, 4.dp, 1.4.dp, Color(0xFF38200F), Color(0xFF24110A), Color(0xFFD9AC58))
        val CHOSEN = CHOICE.copy(above = Color(0xFFE6C27A), below = Color(0xFFC08F3A), metal = true)
        /** Buttons on the felt and the keys of the score pad: walnut in a brass ring, the chosen one brass. */
        val KEY = Token(28.dp, 5.dp, 1.8.dp, Color(0xFF6A3A18), Color(0xFF3A1C08), Color(0xFFC9963F))
        val KEY_ON = KEY.copy(above = Color(0xFFE6C27A), below = Color(0xFFC08F3A), metal = true)
        val BOARD = Token(14.dp, 6.dp, 1.8.dp, Color(0xFF6E3F1C), Color(0xFF3E1F0A), Color(0xFFD9AC58), grain = .3f)
        val GROOVE = Token(22.dp, (-3).dp, 1.dp, Color(0x8C140A04), Color(0xFF140A04), Color(0x99D9A443), dark = .6f)
        val FIELD = Token(8.dp, (-3).dp, 1.dp, Color(0xEBFFFAEC), Color(0xFFFFFAEC), Color(0x997A4A22), dark = .42f)
        val TYPING = FIELD.copy(rim = 1.4.dp, brass = Color(0xFF8A3416))
    }
}

/** [token] behind this element in place of [painted], which stays for phones that cannot light it. */
@Composable
internal fun Modifier.token(token: Token, painted: Modifier): Modifier {
    val tilt = LocalReliefTilt.current
    val paint = remember(tilt) { TokenPaint.of(tilt) } ?: return this.then(painted)
    return onPlaced { paint.place = it }.drawBehind { with(paint) { draw(token) } }
}

internal class TokenPaint private constructor(
    private val shader: RuntimeShader, private val paint: Paint, private val tilt: State<Offset>?,
) {
    var place: LayoutCoordinates? = null

    fun DrawScope.draw(token: Token) {
        if (Build.VERSION.SDK_INT < 33 || size.width < 1f || size.height < 1f) return
        dress(token, density)
        val lamp = lampOver(place, size, tilt?.value ?: Offset.Zero)
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("radius", minOf(token.radius.toPx(), size.minDimension / 2f))
        shader.setFloatUniform("lean", lamp.lean.x, lamp.lean.y)
        shader.setFloatUniform("lamp", lamp.x, lamp.y, lamp.z)
        val margin = token.high.toPx().coerceAtLeast(0f) * 2.4f + 1f
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            // A picture taken of the window is drawn without the graphics chip, and that one refuses shaders with an exception.
            if (canvas.isHardwareAccelerated) canvas.drawRect(-margin, -margin, size.width + margin, size.height + margin, paint)
            else drawRoundRect(token.below, cornerRadius = CornerRadius(minOf(token.radius.toPx(), size.minDimension / 2f)))
        }
    }

    @RequiresApi(33)
    private fun dress(token: Token, density: Float) {
        shader.setFloatUniform("high", token.high.value * density)
        shader.setFloatUniform("rim", token.rim.value * density)
        shader.setFloatUniform("dark", token.dark)
        shader.setFloatUniform("metal", if (token.metal) 1f else 0f)
        shader.setFloatUniform("grain", token.grain)
        paintColor("above", token.above)
        paintColor("below", token.below)
        paintColor("brass", token.brass)
    }

    @RequiresApi(33)
    private fun paintColor(name: String, c: Color) = shader.setFloatUniform(name, c.red, c.green, c.blue, c.alpha)

    companion object {
        fun of(tilt: State<Offset>?): TokenPaint? {
            if (Build.VERSION.SDK_INT < 33) return null
            return runCatching {
                val shader = RuntimeShader(TOKEN_SHADER)
                TokenPaint(shader, Paint().also { it.shader = shader }, tilt)
            }
                .onFailure { Log.w("Relief", "a plate stays painted", it) }.getOrNull()
        }
    }
}
