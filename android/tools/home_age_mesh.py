"""The original wood-and-brass age tile as a closed, rounded solid.

Coordinates are projected from the existing 400×363 source, not new art.
Depth increases from back to front; the base is parallel to the upper face.
"""
CORNERS = ((175, 2), (362, 89), (237, 257), (46, 155))
LEFT, TOP, WIDTH, HEIGHT = 44, 1, 321, 310
CENTER = tuple(sum(pt[i] for pt in CORNERS) / 4 for i in range(2))
THICKNESS = 53
# The felt faces the camera, so the slab also needs depth towards it. Without it the tile has no height to cast a shadow.
HEIGHT_ABOVE_FELT = .55


def _point(x, y, inset, drop):
    x = CENTER[0] + (x - CENTER[0]) * inset
    y = CENTER[1] + (y - CENTER[1]) * inset
    return ((x - LEFT)/WIDTH - .5, .5 - (y + drop - TOP)/HEIGHT,
            -.995 + .96 * (y - TOP)/HEIGHT - HEIGHT_ABOVE_FELT * drop/THICKNESS)


def _corner(p, q, r, t):
    a = tuple(q[i] + (p[i] - q[i])*.046 for i in range(2))
    b = tuple(q[i] + (r[i] - q[i])*.046 for i in range(2))
    return tuple((1-t)**2*a[i] + 2*t*(1-t)*q[i] + t*t*b[i] for i in range(2))


def _uv(v):
    return (v[0]+.5, .5-v[1])


def surface():
    outline = [
        _corner(CORNERS[i-1], CORNERS[i], CORNERS[(i+1)%4], k/5)
        for i in range(4) for k in range(6)
    ]
    loops = [
        [_point(x, y, inset, drop) for x, y in outline]
        for inset, drop in ((.948, 0), (.975, 0), (1, 4), (1, THICKNESS-5), (.972, THICKNESS))
    ]
    cap = _point(*CENTER, 1, 0)
    foot = _point(*CENTER, 1, THICKNESS)
    paint, hidden, rim = [], [], []

    def quad(dest, vertices):
        dest.append((vertices, tuple(_uv(v) for v in vertices)))

    for i in range(len(outline)):
        j = (i+1)%len(outline)
        quad(paint, (cap, loops[0][j], loops[0][i], cap))
        quad(hidden, (foot, loops[-1][i], loops[-1][j], foot))
        # The far sides are not in the photo; use walnut rather than
        # stretching the gold top motif down an unseen side.
        dest = hidden if (i <= 8 or i >= 21) else paint
        for level, (a, b) in enumerate(zip(loops, loops[1:])):
            quad(rim if level <= 1 and dest is hidden else dest, (a[i], a[j], b[j], b[i]))
    return paint, hidden, rim
