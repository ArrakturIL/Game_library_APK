/**
 * Шейдеры рельефа из APK (android/…/ui/relief/ReliefShader.kt, TokenShader.kt, feature/tools/SandShader.kt), те же формулы.
 * Здесь это GLSL: координаты в пикселях от левого верхнего угла, цвет — с умноженной прозрачностью.
 */
export const RELIEF = /* glsl */ `
uniform sampler2D art;
uniform sampler2D heights;
uniform vec2 size;     // on the screen, px
uniform vec2 artSize;  // px of the painting; the height map is half of it
uniform vec4 slice;    // corner of the painting (xy) kept at this size on the screen (zw); 0 = plain stretch
uniform float depth;     // px of height 1
uniform float rest;      // the height that does not move when the eye does
uniform vec2 lean;     // how far the eye leans, px sideways per px of height
uniform vec3 lamp;     // px from the top left corner
uniform vec2 drop;     // how high the thing itself lies over what is under it, 0..1, and how dark its shadow is
uniform float calm;      // 1 = less honey, more walnut: paler brass, a cool glaze over the wood
uniform vec3 dye;        // paper of another year: saturation and brightness off 1, share of sepia

float side(float p, float whole, float source, float a, float b) {
    if (a <= 0.0) return p * source / whole;
    if (p < b) return p * a / b;
    if (p > whole - b) return source - (whole - p) * a / b;
    return a + (p - b) * (source - 2.0 * a) / (whole - 2.0 * b);
}
vec2 place(vec2 p) {
    return vec2(side(p.x, size.x, artSize.x, slice.x, slice.z), side(p.y, size.y, artSize.y, slice.y, slice.w));
}
vec4 only(sampler2D map, vec2 at) { // past the picture there is nothing
    vec2 uv = at / artSize;
    return texture(map, uv) * step(0.0, uv.x) * step(0.0, uv.y) * step(uv.x, 1.0) * step(uv.y, 1.0);
}
vec4 info(vec2 p) { return only(heights, place(p)); }
float height(vec2 p) { return info(p).r; }

vec4 paint_(vec2 xy) {
    // The eye's ray, from the top of the relief down to the first thing in its way.
    vec2 along = lean * depth;
    vec2 origin = xy + along * rest;
    vec2 q = origin - along;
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
    vec4 m = info(q);
    float h = m.r;

    // From there to the lamp: how much of it is covered.
    vec3 to = lamp - vec3(q, h * depth);
    vec3 l = normalize(to);
    vec2 step = l.xy / max(l.z, 0.45) * depth;
    float cover = 0.0;
    float around = 0.0;
    vec4 paint = only(art, place(q));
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
    if (paint.a < 0.02) return vec4(0.0, 0.0, 0.0, float(cover * drop.y));

    vec2 e = vec2(max(size.x / artSize.x, 0.4) * 2.0, 0.0);
    vec2 slope = vec2(height(q + e.xy) - height(q - e.xy), height(q + e.yx) - height(q - e.yx)) * depth / (2.0 * e.x);
    vec3 n = normalize(vec3(-slope * 0.8, 1.0));
    // A hollow by a wall is darker whatever the lamp does.
    float wide = e.x * 5.0;
    around = (height(q + vec2(wide, 0.0)) + height(q - vec2(wide, 0.0)) + height(q + vec2(0.0, wide)) + height(q - vec2(0.0, wide))) * 0.25;
    float hollow = 1.0 - clamp((around - h) * 1.1, 0.0, 0.45);

    float lit = max(dot(n, l), 0.0) * (1.0 - 0.48 * cover);
    float reach = lamp.z * 2.2;
    float pool = 1.16 / (1.0 + dot(to, to) / (reach * reach) * 0.28);
    float light = (0.42 * hollow + 0.62 * lit / mix(l.z, 1.0, 0.35)) * pool;

    vec3 eye = normalize(vec3(-lean, 1.0));
    vec3 half_ = normalize(l + eye);
    float metal = m.g;
    vec3 color = vec3(paint.rgb) / max(float(paint.a), 0.01);
    color = mix(color, vec3(dot(color, vec3(0.213, 0.715, 0.072))), 0.28 * calm);
    color = mix(color, vec3(0.055, 0.078, 0.094), 0.30 * calm * (1.0 - metal)) * light;
    float polish = m.b;
    float shine = pow(max(dot(n, half_), 0.0), mix(18.0, 46.0, polish)) * polish * (1.0 - cover);
    // Metal mirrors a warm room: bright towards the lamp and over the rim of the table, dark between.
    vec3 back = reflect(-eye, n);
    float room = smoothstep(0.15, 0.75, -back.y) * 0.55 + smoothstep(0.35, 0.9, back.x * 0.7 + back.y * 0.5) * 0.18;
    color += metal * (shine * vec3(1.0, 0.80, 0.46) * 0.55 + room * color * 0.9 * (1.0 - 0.6 * cover));
    color += (1.0 - metal) * shine * vec3(1.0, 0.86, 0.66) * 0.16;
    float grey = dot(color, vec3(0.213, 0.715, 0.072));
    color = mix(vec3(grey), color, 1.0 + dye.x);
    color = mix(color, vec3(dot(color, vec3(0.393, 0.769, 0.189)), dot(color, vec3(0.349, 0.686, 0.168)), dot(color, vec3(0.272, 0.534, 0.131))), dye.z) * (1.0 + dye.y);
    float a = float(paint.a);
    float under = cover * drop.y * (1.0 - a);
    return vec4(vec3(clamp(color, 0.0, 1.0) * a), float(a + under));
}
`

export const TOKEN = /* glsl */ `
uniform vec2 size;
uniform float radius;
uniform float high;       // px it stands over what is under it; below zero = sunk
uniform float rim;        // px of brass round the face
uniform vec2 lean;
uniform vec3 lamp;
uniform float dark;       // of the shadow
uniform float metal;      // 1 = the whole face is brass
uniform float grain;      // of the wood
uniform vec4 above;
uniform vec4 below;
uniform vec4 brass;

float edge(vec2 p) {
    vec2 d = abs(p - size * 0.5) - size * 0.5 + radius;
    return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - radius;
}
float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec4 k = fract(sin(vec4(dot(i, vec2(12.9, 78.2)), dot(i + vec2(1.0, 0.0), vec2(12.9, 78.2)),
        dot(i + vec2(0.0, 1.0), vec2(12.9, 78.2)), dot(i + vec2(1.0, 1.0), vec2(12.9, 78.2)))) * 437.58);
    return mix(mix(k.x, k.y, f.x), mix(k.z, k.w, f.x), f.y);
}

vec4 paint_(vec2 xy) {
    float d = edge(xy);
    vec3 l = normalize(lamp - vec3(xy, 0.0));
    vec2 fall = l.xy / max(l.z, 0.45);
    float face = clamp(0.5 - d, 0.0, 1.0);

    if (high < 0.0) {
        // A well: the wall on the lamp's side shades the bottom, the far one catches the light.
        float deep = -high;
        float shut = smoothstep(-deep * 0.9, deep * 0.7, edge(xy + fall * deep) );
        float glint = smoothstep(-1.6 * deep, 0.0, d) * smoothstep(0.0, 1.0, dot(normalize(xy - size * 0.5), -l.xy) * 1.2);
        float a = float(above.a);
        vec3 c = vec3(above.rgb) + glint * 0.05;
        c = mix(c, vec3(brass.rgb) * 0.35, shut * dark);
        float line = smoothstep(-rim - 0.5, -rim + 0.5, d);
        c = mix(c, vec3(brass.rgb), line * float(brass.a));
        return vec4(vec3(c * a * face), float(a * face));
    }

    float shadow = 0.0;
    vec2 thrown = -fall * high;
    shadow = 1.0 - smoothstep(-high * 0.9, high * 1.7, edge(xy - thrown));
    shadow = max(shadow, (1.0 - smoothstep(0.0, high * 0.8, d)) * 0.6);
    // The side turned to the eye.
    float body = 0.0;
    for (int i = 1; i < 7; i++) {
        body = max(body, clamp(0.5 - edge(xy + lean * high * float(i) / 6.0), 0.0, 1.0));
    }

    vec2 out_ = vec2(edge(xy + vec2(1.0, 0.0)) - edge(xy - vec2(1.0, 0.0)), edge(xy + vec2(0.0, 1.0)) - edge(xy - vec2(0.0, 1.0)));
    out_ = out_ / max(length(out_), 0.001);
    float ring = smoothstep(-rim - 0.6, -rim + 0.6, d);
    // The rim is a half-round moulding, the face swells a little towards the middle.
    float across = clamp((d + rim) / max(rim, 0.01), 0.0, 1.0) * 2.0 - 1.0;
    float swell = smoothstep(-high * 2.2 - rim, -rim, d);
    vec3 n = normalize(vec3(mix(out_ * swell * 0.55, out_ * across * 1.1, ring), 1.0));
    vec3 eye = normalize(vec3(-lean, 1.0));
    float shiny = max(ring, metal);
    float lit = max(dot(n, l), 0.0);
    vec3 back = reflect(-eye, n);
    float room = smoothstep(0.05, 0.8, -back.y) * 0.6 + smoothstep(0.3, 0.9, back.x * 0.7 + back.y * 0.5) * 0.18;
    float shine = pow(max(dot(n, normalize(l + eye)), 0.0), mix(20.0, 34.0, shiny));

    float down = clamp(xy.y / size.y, 0.0, 1.0);
    vec3 c = vec3(mix(above, below, float(down)).rgb);
    float wood = noise(vec2(xy.x * 0.012 + noise(xy * vec2(0.006, 0.02)) * 3.0, xy.y * 0.16)) - 0.5;
    c *= 1.0 + grain * wood;
    c = mix(c, vec3(brass.rgb), ring);
    c *= 0.45 + 0.66 * lit / mix(l.z, 1.0, 0.35);
    // Just inside the rim it is a little darker.
    c *= 1.0 - (1.0 - ring) * (1.0 - metal) * 0.4 * smoothstep(-rim - high * 0.9, -rim, d);
    c += shiny * (room * c * 0.9 + shine * vec3(1.0, 0.8, 0.46) * 0.4);
    c += (1.0 - shiny) * shine * vec3(1.0, 0.86, 0.66) * 0.06;

    vec3 wall = mix(vec3(brass.rgb), vec3(below.rgb), 0.35) * 0.42;
    vec3 color = mix(wall * body, min(c, vec3(1.0)), face);
    float a = max(face, body);
    return vec4(vec3(color), float(a + (1.0 - a) * clamp(shadow, 0.0, 1.0) * dark));
}
`

export const SAND = /* glsl */ `
uniform sampler2D soft;    // one pixel per cell: r = which grain it is, g = how full the neighbourhood is, b = taken
uniform sampler2D walls;   // r = 0..1 across the glass, g = its half width / 72, b = inside
uniform vec2 grid;         // cells across and down
uniform vec2 size;         // px of the whole picture
uniform sampler2D glints;  // the glass's own light over it
uniform vec2 origin;  // cell (0,0) in units of the picture
uniform float scale;    // px in a unit
uniform vec2 down;    // gravity in the glass's own frame
uniform sampler2D tops;    // for each column, upper and lower bulb: r = slope of the surface, g = how deep it sinks in the middle
uniform vec4 rims[2]; // where the surface meets the glass: middle, half width, height on the left and on the right
uniform vec4 thread; // the falling thread: middle, where it begins and ends (rows), how far it has run
uniform float neck;     // the row where the bulbs meet

vec4 at_(sampler2D map, vec2 c) { return texture(map, c / grid); }
float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}
float full(vec2 c) { return smoothstep(0.42, 0.62, float(at_(soft, c).g)); }

vec4 paint_(vec2 p) {
    vec2 c = p / scale - origin;
    if (c.x < 0.0 || c.y < 0.0 || c.x > grid.x || c.y > grid.y) return vec4(0.0);
    vec4 wall = vec4(at_(walls, c));
    float wide = wall.g * 72.0;
    float across = (wall.r * 2.0 - 1.0) * 74.0;
    float inside = smoothstep(0.2, 1.0, wide - abs(across));
    if (inside <= 0.0) return vec4(0.0);
    float u = clamp(across / max(wide, 1.0), -1.0, 1.0);
    float deep = sqrt(max(1.0 - u * u, 0.0));

    // One looks slightly down at it: the surface is a disc, its far half stands above the line, its near half below.
    vec2 oval = down * (wide * 0.19 * deep * abs(down.y));
    float here = full(c);
    float body = max(here, full(c + oval));
    float disc = body * (1.0 - full(c - oval));
    // Standing upright the heap is a cone and the hollow a funnel; both meet the glass in one ring.
    float upright = smoothstep(0.90, 0.995, abs(down.y));
    vec4 rim = c.y < neck ? rims[0] : rims[1];
    vec4 lie = vec4(texture(tops, vec2(c.x / grid.x, c.y < neck ? 0.25 : 0.75)));
    float ring = (c.x - rim.x) / max(rim.y, 1.0);
    float half_ = rim.y * 0.19 * sqrt(max(1.0 - ring * ring, 0.0));
    float below = sign(down.y) * (c.y - mix(rim.z, rim.w, clamp(ring * 0.5 + 0.5, 0.0, 1.0)));
    float held = step(2.0, rim.y);
    float front = smoothstep(-0.5, 0.5, below - half_) * held;
    float cone = max(max(smoothstep(-0.5, 0.5, half_ - abs(below)) * held * step(abs(ring), 1.0), front), here);
    body = mix(body, cone, upright);
    disc = mix(disc, cone * (1.0 - front), upright);

    vec2 at = here > 0.5 ? c : c + oval;
    at.x -= sign(u) * 2.0 * step(0.96, abs(u));
    vec4 cell = vec4(texelFetch(soft, ivec2(floor(at)), 0));
    float loose = float(texelFetch(soft, ivec2(floor(c)), 0).b) * (1.0 - body) * (1.0 - upright);
    if (loose > 0.5) cell = vec4(texelFetch(soft, ivec2(floor(c)), 0));
    // Upright, what falls is one thread that frays a little on its way down.
    float s = sign(down.y);
    float gone = s * (c.y - neck);
    float run = gone / 150.0;
    vec2 speck = floor(vec2(c.x * 2.5, (gone - thread.w) * 0.9));
    float stray = abs(c.x - thread.x - (hash(vec2(speck.y, 1.0)) - 0.5) * run * 1.6);
    float thick = 1.5 + 1.1 * run;
    float falls = (1.0 - smoothstep(thick * 0.55, thick, stray)) * step(thread.y, gone) * (1.0 - step(thread.z, gone)) * upright * (1.0 - body);
    falls *= mix(1.0, step(0.30, hash(speck)), clamp(run * 1.5, 0.0, 1.0));
    if (max(max(body, loose), falls) < 0.02) return vec4(0.0);

    // Nine grains in a cell, each of its own colour and turned its own way.
    vec2 fine = floor(fract(at) * 3.0);
    float id = cell.b > 0.5 ? floor(cell.r * 255.0 + 0.5) : floor(hash(floor(c)) * 126.0) + 1.0;
    float tone = hash(vec2(id, 3.0));
    float grain = hash(vec2(id * 7.0 + fine.x, id * 3.0 + fine.y * 5.0));
    vec3 color = mix(vec3(0.70, 0.47, 0.22), vec3(0.95, 0.78, 0.50), 0.30 * tone + 0.70 * grain);
    if (grain < 0.07) color = vec3(0.45, 0.28, 0.13);

    // The mass is as round as the glass that holds it.
    float narrowing = (float(at_(walls, c + vec2(0.0, 9.0)).g) - float(at_(walls, c - vec2(0.0, 9.0)).g)) * 4.0;
    vec3 n = normalize(vec3(u, -narrowing * 0.7, deep + 0.08));
    vec3 l = normalize(vec3(-0.50, -0.50, 0.75));
    float side = (0.06 + 0.90 * max(dot(n, l), 0.0)) * mix(0.60, 1.0, deep);
    // Its top faces the lamp: one flank of the heap is bright, the other in half shadow, the hollow is dim.
    float slope = (lie.r * 2.0 - 1.0) * 1.5 * upright * clamp(abs(ring) * 1.8, 0.0, 1.0);
    vec3 m = normalize(vec3(-slope * 0.9, -1.0, 0.45));
    float top = (0.34 + 0.92 * max(dot(m, l), 0.0)) * (1.0 - 0.45 * lie.g * upright);
    float far = smoothstep(0.0, 1.0, clamp(-below / max(half_, 1.0), 0.0, 1.0)) * upright;
    top *= 1.0 - 0.22 * far * (1.0 - here);
    float light = mix(side, top, disc);
    light *= 0.84 + 0.32 * hash(vec2(grain * 91.0, id));
    // Shadows between grains are warm, not black.
    color *= mix(vec3(0.50, 0.33, 0.19), vec3(1.10, 1.06, 1.0), clamp(light, 0.0, 1.15));
    float glitter = step(0.982, hash(vec2(id + fine.x * 11.0, fine.y * 17.0 + 5.0)));
    color += glitter * vec3(1.0, 0.88, 0.62) * 0.42 * light;
    if (loose > 0.5) color = vec3(0.95, 0.78, 0.48) * (0.80 + 0.35 * grain);

    if (falls > max(body, loose)) color = vec3(0.93, 0.74, 0.44) * (0.72 + 0.5 * hash(speck + 7.0));

    float glint = float(texture(glints, p / size).a);
    color = mix(color, vec3(1.0), glint * 0.85);
    float a = max(max(body, loose), falls * 0.95) * inside;
    return vec4(vec3(min(color, vec3(1.0)) * a), float(a));
}
`
