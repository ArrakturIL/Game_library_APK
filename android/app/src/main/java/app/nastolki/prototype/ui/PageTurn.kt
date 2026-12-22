package app.nastolki.prototype.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A sheet bound at its left edge being turned: it rolls off the page under it from the free corner, shows its back
 * and lies down past the spine. The layer is as wide as the book; the sheet stands in it between [hinge] and [edge]
 * (shares of the width). [turn]: 0 = lies in place, 1 = turned over.
 */
@Composable
internal fun Modifier.pageTurn(hinge: Float, edge: Float, turn: () -> Float): Modifier {
    val curl = remember {
        if (Build.VERSION.SDK_INT < 33) null
        else runCatching { RuntimeShader(PAGE_TURN) }.onFailure { Log.w("PageTurn", "the sheet turns flat", it) }.getOrNull()
    }
    return graphicsLayer {
        val t = turn().coerceIn(0f, 1f)
        when {
            t <= 0f -> renderEffect = null
            curl != null && Build.VERSION.SDK_INT >= 33 -> curled(curl, t, hinge, edge)
            else -> {
                // Before Android 13: a stiff sheet that swings on the spine and is gone once it stands on edge.
                transformOrigin = TransformOrigin(hinge, .5f)
                rotationY = -t * 180f
                cameraDistance = 16f * density
                alpha = if (t < .5f) 1f else 0f
            }
        }
    }
}

@RequiresApi(33)
private fun GraphicsLayerScope.curled(shader: RuntimeShader, turn: Float, hinge: Float, edge: Float) {
    if (size.width < 1f) return
    val wide = size.width * (edge - hinge)
    val roll = wide * .13f * minOf(1f, turn * 5f, (1f - turn) * 4f).coerceAtLeast(.02f)
    val tilt = .2f * sin(PI.toFloat() * turn)
    shader.setFloatUniform("origin", size.width * hinge, size.height / 2)
    shader.setFloatUniform("dir", cos(tilt), sin(tilt))
    shader.setFloatUniform("fold", wide - (wide + roll) * turn)
    shader.setFloatUniform("roll", roll)
    shader.setFloatUniform("dp", density)
    renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
}

/** The sheet as paper round a lying cylinder: what is left of the fold is flat, the rest goes over it and back. */
internal const val PAGE_TURN = """
uniform shader content;
uniform float2 origin;  // the middle of the spine, px
uniform float2 dir;     // across the fold, towards the free edge
uniform float fold;     // how far from the spine the sheet leaves the page
uniform float roll;     // radius of the bend
uniform float dp;

float sheet(float a) { return smoothstep(0.45, 0.75, a); }

half4 main(float2 p) {
    float s = dot(p - origin, dir);
    float d = s - fold;
    float bend = clamp(d / roll, 0.0, 1.0);
    float angle = asin(bend);

    // The back of the sheet, lying on top.
    float over = d < 0.0 ? 3.14159 * roll - d : roll * (3.14159 - angle);
    float2 q = p + dir * (over - d);
    half4 b = d > roll ? half4(0.0) : content.eval(q);
    float back = d > roll ? 0.0 : sheet(float(b.a));
    float up = d < 0.0 ? 1.0 : sqrt(max(1.0 - bend * bend, 0.0));
    float3 seen = float3(b.rgb) / max(float(b.a), 0.01);
    // Paper lets a little of the other side through.
    float3 paper = mix(float3(0.93, 0.79, 0.53), seen, 0.14);
    float sheen = d < 0.0 ? 0.97 + 0.10 * exp(d / (roll * 0.8)) : mix(0.42, 1.07, up);
    paper *= sheen;

    // Its face: flat on the page, or going up into the bend.
    half4 f = d > roll ? half4(0.0) : content.eval(p + dir * (d > 0.0 ? roll * angle - d : 0.0));
    float3 face = float3(f.rgb);
    float hang = 0.0;
    // Each point starts its steps a little apart from its neighbour, or the soft edge would be a staircase.
    float shift = fract(sin(dot(floor(p), float2(12.99, 78.23))) * 43758.5);
    if (d < 0.0) for (int i = 0; i < 9; i++) {
        float away = (float(i) + shift) * 3.0 * dp;
        hang += sheet(float(content.eval(q - dir * away).a)) * (9.0 - float(i)) / 45.0;
    }
    face *= d > 0.0 ? mix(1.0, 0.55, bend) : 1.0 - 0.46 * hang;

    // The page under it lies in the shadow of the bend.
    float under = 0.0;
    if (d > 0.0) {
        float page = float(content.eval(p).a);
        under = 0.55 * exp(-max(d - roll * 0.7, 0.0) / (roll * 0.9 + 3.0 * dp)) * mix(0.25, 1.0, page) * min(roll / (12.0 * dp), 1.0);
    }
    float4 low = mix(float4(0.0, 0.0, 0.0, under), float4(face, float(f.a)), d > roll ? 0.0 : sheet(float(f.a)));
    if (d <= 0.0) low = float4(face, float(f.a));
    return half4(half4(mix(low, float4(min(paper, float3(1.0)), 1.0), back)));
}
"""
