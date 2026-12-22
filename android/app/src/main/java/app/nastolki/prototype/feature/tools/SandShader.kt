package app.nastolki.prototype.feature.tools

/**
 * The sand as a body in a round glass. The automaton (PartySand.kt) says which cells hold grains; here every cell
 * becomes nine smaller grains that travel with it, the mass turns with the glass walls and gets a top one looks onto.
 */
internal const val SAND_SHADER = """
uniform shader cells;   // one pixel per cell: r = which grain it is, g = how full the neighbourhood is, b = taken
uniform shader soft;    // the same, smoothed
uniform shader walls;   // r = 0..1 across the glass, g = its half width / 72, b = inside
uniform shader glints;  // the glass's own light over it
uniform float2 origin;  // cell (0,0) in units of the picture
uniform float scale;    // px in a unit
uniform float2 down;    // gravity in the glass's own frame
uniform shader tops;    // for each column, upper and lower bulb: r = slope of the surface, g = how deep it sinks in the middle
uniform float4 rims[2]; // where the surface meets the glass: middle, half width, height on the left and on the right
uniform float4 thread; // the falling thread: middle, where it begins and ends (rows), how far it has run
uniform float neck;     // the row where the bulbs meet

float hash(float2 p) {
    float3 q = fract(float3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}
float full(float2 c) { return smoothstep(0.42, 0.62, float(soft.eval(c).g)); }

half4 main(float2 p) {
    float2 c = p / scale - origin;
    float4 wall = float4(walls.eval(c));
    float wide = wall.g * 72.0;
    float across = (wall.r * 2.0 - 1.0) * 74.0;
    float inside = smoothstep(0.2, 1.0, wide - abs(across));
    if (inside <= 0.0) return half4(0.0);
    float u = clamp(across / max(wide, 1.0), -1.0, 1.0);
    float deep = sqrt(max(1.0 - u * u, 0.0));

    // One looks slightly down at it: the surface is a disc, its far half stands above the line, its near half below.
    float2 oval = down * (wide * 0.19 * deep * abs(down.y));
    float here = full(c);
    float body = max(here, full(c + oval));
    float disc = body * (1.0 - full(c - oval));
    // Standing upright the heap is a cone and the hollow a funnel; both meet the glass in one ring.
    float upright = smoothstep(0.90, 0.995, abs(down.y));
    float4 rim = c.y < neck ? rims[0] : rims[1];
    float4 lie = float4(tops.eval(float2(c.x, c.y < neck ? 0.5 : 1.5)));
    float ring = (c.x - rim.x) / max(rim.y, 1.0);
    float half_ = rim.y * 0.19 * sqrt(max(1.0 - ring * ring, 0.0));
    float below = sign(down.y) * (c.y - mix(rim.z, rim.w, clamp(ring * 0.5 + 0.5, 0.0, 1.0)));
    float held = step(2.0, rim.y);
    float front = smoothstep(-0.5, 0.5, below - half_) * held;
    float cone = max(max(smoothstep(-0.5, 0.5, half_ - abs(below)) * held * step(abs(ring), 1.0), front), here);
    body = mix(body, cone, upright);
    disc = mix(disc, cone * (1.0 - front), upright);

    float2 at = here > 0.5 ? c : c + oval;
    at.x -= sign(u) * 2.0 * step(0.96, abs(u));
    float4 cell = float4(cells.eval(floor(at) + 0.5));
    float loose = float(cells.eval(floor(c) + 0.5).b) * (1.0 - body) * (1.0 - upright);
    if (loose > 0.5) cell = float4(cells.eval(floor(c) + 0.5));
    // Upright, what falls is one thread that frays a little on its way down.
    float s = sign(down.y);
    float gone = s * (c.y - neck);
    float run = gone / 150.0;
    float2 speck = floor(float2(c.x * 2.5, (gone - thread.w) * 0.9));
    float stray = abs(c.x - thread.x - (hash(float2(speck.y, 1.0)) - 0.5) * run * 1.6);
    float thick = 1.5 + 1.1 * run;
    float falls = (1.0 - smoothstep(thick * 0.55, thick, stray)) * step(thread.y, gone) * (1.0 - step(thread.z, gone)) * upright * (1.0 - body);
    falls *= mix(1.0, step(0.30, hash(speck)), clamp(run * 1.5, 0.0, 1.0));
    if (max(max(body, loose), falls) < 0.02) return half4(0.0);

    // Nine grains in a cell, each of its own colour and turned its own way.
    float2 fine = floor(fract(at) * 3.0);
    float id = cell.b > 0.5 ? floor(cell.r * 255.0 + 0.5) : floor(hash(floor(c)) * 126.0) + 1.0;
    float tone = hash(float2(id, 3.0));
    float grain = hash(float2(id * 7.0 + fine.x, id * 3.0 + fine.y * 5.0));
    float3 color = mix(float3(0.70, 0.47, 0.22), float3(0.95, 0.78, 0.50), 0.30 * tone + 0.70 * grain);
    if (grain < 0.07) color = float3(0.45, 0.28, 0.13);

    // The mass is as round as the glass that holds it.
    float narrowing = (float(walls.eval(c + float2(0.0, 9.0)).g) - float(walls.eval(c - float2(0.0, 9.0)).g)) * 4.0;
    float3 n = normalize(float3(u, -narrowing * 0.7, deep + 0.08));
    float3 l = normalize(float3(-0.50, -0.50, 0.75));
    float side = (0.06 + 0.90 * max(dot(n, l), 0.0)) * mix(0.60, 1.0, deep);
    // Its top faces the lamp: one flank of the heap is bright, the other in half shadow, the hollow is dim.
    float slope = (lie.r * 2.0 - 1.0) * 1.5 * upright * clamp(abs(ring) * 1.8, 0.0, 1.0);
    float3 m = normalize(float3(-slope * 0.9, -1.0, 0.45));
    float top = (0.34 + 0.92 * max(dot(m, l), 0.0)) * (1.0 - 0.45 * lie.g * upright);
    float far = smoothstep(0.0, 1.0, clamp(-below / max(half_, 1.0), 0.0, 1.0)) * upright;
    top *= 1.0 - 0.22 * far * (1.0 - here);
    float light = mix(side, top, disc);
    light *= 0.84 + 0.32 * hash(float2(grain * 91.0, id));
    // Shadows between grains are warm, not black.
    color *= mix(float3(0.50, 0.33, 0.19), float3(1.10, 1.06, 1.0), clamp(light, 0.0, 1.15));
    float glitter = step(0.982, hash(float2(id + fine.x * 11.0, fine.y * 17.0 + 5.0)));
    color += glitter * float3(1.0, 0.88, 0.62) * 0.42 * light;
    if (loose > 0.5) color = float3(0.95, 0.78, 0.48) * (0.80 + 0.35 * grain);

    if (falls > max(body, loose)) color = float3(0.93, 0.74, 0.44) * (0.72 + 0.5 * hash(speck + 7.0));

    float glint = float(glints.eval(p).a);
    color = mix(color, float3(1.0), glint * 0.85);
    float a = max(max(body, loose), falls * 0.95) * inside;
    return half4(half3(min(color, float3(1.0)) * a), half(a));
}
"""
