package app.nastolki.prototype.ui.relief

/**
 * A rounded plate with a brass rim, or a well sunk into the paper: the same lamp as [RELIEF_SHADER], but the shape is
 * a formula, so it takes any size. The plate's face stays where the layout put it; its sides and shadow move.
 */
internal const val TOKEN_SHADER = """
uniform float2 size;
uniform float radius;
uniform float high;       // px it stands over what is under it; below zero = sunk
uniform float rim;        // px of brass round the face
uniform float2 lean;
uniform float3 lamp;
uniform float dark;       // of the shadow
uniform float metal;      // 1 = the whole face is brass
uniform float grain;      // of the wood
uniform float4 above;
uniform float4 below;
uniform float4 brass;

float edge(float2 p) {
    float2 d = abs(p - size * 0.5) - size * 0.5 + radius;
    return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - radius;
}
float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float4 k = fract(sin(float4(dot(i, float2(12.9, 78.2)), dot(i + float2(1.0, 0.0), float2(12.9, 78.2)),
        dot(i + float2(0.0, 1.0), float2(12.9, 78.2)), dot(i + float2(1.0, 1.0), float2(12.9, 78.2)))) * 437.58);
    return mix(mix(k.x, k.y, f.x), mix(k.z, k.w, f.x), f.y);
}

half4 main(float2 xy) {
    float d = edge(xy);
    float3 l = normalize(lamp - float3(xy, 0.0));
    float2 fall = l.xy / max(l.z, 0.45);
    float face = clamp(0.5 - d, 0.0, 1.0);

    if (high < 0.0) {
        // A well: the wall on the lamp's side shades the bottom, the far one catches the light.
        float deep = -high;
        float shut = smoothstep(-deep * 0.9, deep * 0.7, edge(xy + fall * deep) );
        float glint = smoothstep(-1.6 * deep, 0.0, d) * smoothstep(0.0, 1.0, dot(normalize(xy - size * 0.5), -l.xy) * 1.2);
        float a = float(above.a);
        float3 c = float3(above.rgb) + glint * 0.05;
        c = mix(c, float3(brass.rgb) * 0.35, shut * dark);
        float line = smoothstep(-rim - 0.5, -rim + 0.5, d);
        c = mix(c, float3(brass.rgb), line * float(brass.a));
        return half4(half3(c * a * face), half(a * face));
    }

    float shadow = 0.0;
    float2 thrown = -fall * high;
    shadow = 1.0 - smoothstep(-high * 0.5, high * 0.95, edge(xy - thrown));
    shadow = max(shadow, (1.0 - smoothstep(0.0, high * 0.6, d)) * 0.8);
    // The side turned to the eye.
    float body = 0.0;
    for (int i = 1; i < 7; i++) {
        body = max(body, clamp(0.5 - edge(xy + lean * high * float(i) / 6.0), 0.0, 1.0));
    }

    float2 out_ = float2(edge(xy + float2(1.0, 0.0)) - edge(xy - float2(1.0, 0.0)), edge(xy + float2(0.0, 1.0)) - edge(xy - float2(0.0, 1.0)));
    out_ = out_ / max(length(out_), 0.001);
    float ring = smoothstep(-rim - 0.6, -rim + 0.6, d);
    // The rim is a half-round moulding, the face swells a little towards the middle.
    float across = clamp((d + rim) / max(rim, 0.01), 0.0, 1.0) * 2.0 - 1.0;
    float swell = smoothstep(-high * 2.2 - rim, -rim, d);
    float3 n = normalize(float3(mix(out_ * swell * 0.55, out_ * across * 1.1, ring), 1.0));
    float3 eye = normalize(float3(-lean, 1.0));
    float shiny = max(ring, metal);
    float lit = max(dot(n, l), 0.0);
    float3 back = reflect(-eye, n);
    float room = smoothstep(0.05, 0.8, -back.y) * 0.6 + smoothstep(0.3, 0.9, back.x * 0.7 + back.y * 0.5) * 0.18;
    float shine = pow(max(dot(n, normalize(l + eye)), 0.0), mix(20.0, 34.0, shiny));

    float down = clamp(xy.y / size.y, 0.0, 1.0);
    float3 c = float3(mix(above, below, half(down)).rgb);
    float wood = noise(float2(xy.x * 0.012 + noise(xy * float2(0.006, 0.02)) * 3.0, xy.y * 0.16)) - 0.5;
    c *= 1.0 + grain * wood;
    c = mix(c, float3(brass.rgb), ring);
    c *= 0.45 + 0.66 * lit / mix(l.z, 1.0, 0.35);
    // Just inside the rim it is a little darker.
    c *= 1.0 - (1.0 - ring) * (1.0 - metal) * 0.4 * smoothstep(-rim - high * 0.9, -rim, d);
    c += shiny * (room * c * 0.9 + shine * float3(1.0, 0.8, 0.46) * 0.4);
    c += (1.0 - shiny) * shine * float3(1.0, 0.86, 0.66) * 0.06;

    float3 wall = mix(float3(brass.rgb), float3(below.rgb), 0.35) * 0.42;
    float3 color = mix(wall * body, min(c, float3(1.0)), face);
    float a = max(face, body);
    return half4(half3(color), half(a + (1.0 - a) * clamp(shadow, 0.0, 1.0) * dark));
}
"""
