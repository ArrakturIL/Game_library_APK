package app.nastolki.prototype.ui.relief

/**
 * A painting with a height map (android/tools/build-relief.py) seen and lit as a carved thing: the eye's ray is
 * marched down to the surface, a second one from there to the lamp, so edges have sides, tall parts cover low ones
 * and everything throws a soft shadow, inside the picture and on whatever lies under it.
 *
 * What stands at the height [rest] stays exactly where the layout put it: that is where the words lie.
 */
internal const val RELIEF_SHADER = """
uniform shader art;
uniform shader heights;
uniform float2 size;     // on the screen, px
uniform float2 artSize;  // px of the painting; the height map is half of it
uniform float4 slice;    // corner of the painting (xy) kept at this size on the screen (zw); 0 = plain stretch
uniform float depth;     // px of height 1
uniform float rest;      // the height that does not move when the eye does
uniform float2 lean;     // how far the eye leans, px sideways per px of height
uniform float3 lamp;     // px from the top left corner
uniform float2 drop;     // how high the thing itself lies over what is under it, 0..1, and how dark its shadow is
uniform float calm;      // 1 = less honey, more walnut: paler brass, a cool glaze over the wood

float side(float p, float whole, float source, float a, float b) {
    if (a <= 0.0) return p * source / whole;
    if (p < b) return p * a / b;
    if (p > whole - b) return source - (whole - p) * a / b;
    return a + (p - b) * (source - 2.0 * a) / (whole - 2.0 * b);
}
float2 place(float2 p) {
    return float2(side(p.x, size.x, artSize.x, slice.x, slice.z), side(p.y, size.y, artSize.y, slice.y, slice.w));
}
float4 info(float2 p) { return float4(heights.eval(place(p) * 0.5)); }
float height(float2 p) { return info(p).r; }

half4 main(float2 xy) {
    // The eye's ray, from the top of the relief down to the first thing in its way.
    float2 along = lean * depth;
    float2 origin = xy + along * rest;
    float2 q = origin - along;
    float top = 1.0;
    float before = 1.0;
    float gap = 0.0;
    float reached = 0.0;
    for (int i = 0; i < 9; i++) {
        float h = height(origin - along * top);
        if (h >= top) {
            float over = h - top;
            float t = over / max(over + gap, 0.0001);
            reached = mix(top, before, t);
            break;
        }
        before = top; gap = top - h; top -= 0.125;
    }
    q = origin - along * max(reached, 0.0);
    float4 m = info(q);
    float h = m.r;

    // From there to the lamp: how much of it is covered.
    float3 to = lamp - float3(q, h * depth);
    float3 l = normalize(to);
    float2 step = l.xy / max(l.z, 0.45) * depth;
    float cover = 0.0;
    float around = 0.0;
    half4 paint = art.eval(place(q));
    float base = paint.a > 0.5 ? h : -drop.x;
    for (int i = 1; i < 10; i++) {
        float t = float(i) / 9.0;
        t *= t;
        float rise = t * (1.0 - base);
        float s = height(q + step * rise);
        // Past the edge there is nothing to throw a shadow.
        if (base < 0.0) s = mix(-1.0, s, smoothstep(0.10, 0.45, s));
        cover = max(cover, clamp((s - base - rise) * 4.2 / (1.0 + 4.0 * t), 0.0, 1.0) * (base < 0.0 ? 1.0 - 0.75 * t : 1.0));
    }
    if (paint.a < 0.02) return half4(0.0, 0.0, 0.0, half(cover * drop.y));

    float2 e = float2(max(size.x / artSize.x, 0.4) * 2.0, 0.0);
    float2 slope = float2(height(q + e.xy) - height(q - e.xy), height(q + e.yx) - height(q - e.yx)) * depth / (2.0 * e.x);
    float3 n = normalize(float3(-slope * 0.8, 1.0));
    // A hollow by a wall is darker whatever the lamp does.
    float wide = e.x * 5.0;
    around = (height(q + float2(wide, 0.0)) + height(q - float2(wide, 0.0)) + height(q + float2(0.0, wide)) + height(q - float2(0.0, wide))) * 0.25;
    float hollow = 1.0 - clamp((around - h) * 1.1, 0.0, 0.45);

    float lit = max(dot(n, l), 0.0) * (1.0 - 0.48 * cover);
    float reach = lamp.z * 2.2;
    float pool = 1.16 / (1.0 + dot(to, to) / (reach * reach) * 0.28);
    float light = (0.42 * hollow + 0.62 * lit / mix(l.z, 1.0, 0.35)) * pool;

    float3 eye = normalize(float3(-lean, 1.0));
    float3 half_ = normalize(l + eye);
    float metal = m.g;
    float3 color = float3(paint.rgb) / max(float(paint.a), 0.01);
    color = mix(color, float3(dot(color, float3(0.213, 0.715, 0.072))), 0.28 * calm);
    color = mix(color, float3(0.055, 0.078, 0.094), 0.30 * calm * (1.0 - metal)) * light;
    float polish = m.b;
    float shine = pow(max(dot(n, half_), 0.0), mix(18.0, 46.0, polish)) * polish * (1.0 - cover);
    // Metal mirrors a warm room: bright towards the lamp and over the rim of the table, dark between.
    float3 back = reflect(-eye, n);
    float room = smoothstep(0.15, 0.75, -back.y) * 0.55 + smoothstep(0.35, 0.9, back.x * 0.7 + back.y * 0.5) * 0.18;
    color += metal * (shine * float3(1.0, 0.80, 0.46) * 0.55 + room * color * 0.9 * (1.0 - 0.6 * cover));
    color += (1.0 - metal) * shine * float3(1.0, 0.86, 0.66) * 0.16;
    float a = float(paint.a);
    float under = cover * drop.y * (1.0 - a);
    return half4(half3(min(color, float3(1.0)) * a), half(a + under));
}
"""
