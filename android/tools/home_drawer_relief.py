"""Drawer relief sampling the same painted fascia used in PWA.

Coordinates are measured on the trimmed original, not a new drawing.
Outputs a regular indexed mesh with normals, so the wood rim and the brass
hardware move by different amounts when viewed sideways.
"""
from math import sqrt


def distance_to_path(x, y, path):
    nearest = 1.
    for (ax, ay), (bx, by) in zip(path, path[1:]):
        vx, vy = bx - ax, by - ay
        t = max(0., min(1., ((x - ax) * vx + (y - ay) * vy) / (vx * vx + vy * vy)))
        nearest = min(nearest, ((x - ax - t * vx)**2 + (y - ay - t * vy)**2)**.5)
    return nearest


LABEL_RIM = ((.27, .23), (.35, .196), (.46, .192), (.50, .166), (.54, .192),
             (.65, .196), (.73, .23), (.73, .37), (.68, .411), (.55, .413),
             (.50, .442), (.45, .413), (.32, .411), (.27, .37), (.27, .23))
DRAWER_PULL = ((.364, .654), (.367, .723), (.392, .764), (.449, .783),
               (.551, .783), (.608, .764), (.633, .723), (.636, .654))


# The plate the pull hangs on: a rounded box, centre and half sizes.
PLATE = (.50, .625, .185, .088)


def section(x, y, rgb):
    """Height over the board, in thicknesses of the board: a raised frame, the label holder, the plate and the pull."""
    def rise(d, width):
        t = max(0., min(1., d / width))
        return t * t * (3. - 2. * t)

    span = min(x, 1 - x, (y) * .77, (1 - y) * .77)
    frame = .22 * rise(span, .012) * (1. - rise(span - .052, .020))
    label = .20 * (1. - rise(distance_to_path(x, y, LABEL_RIM) - .010, .014))
    cx, cy, w, h = PLATE
    plate = .14 * rise(min(w - abs(x - cx), (h - abs(y - cy)) * .9), .014)
    d = distance_to_path(x, y, DRAWER_PULL) / .030
    pull = .62 * (1. - d * d) ** .5 if d < 1. else 0.
    return max(frame, label, plate, pull)


def grid(paint, columns=112, rows=84):
    paint = paint.convert('RGBA')
    image = paint.resize((columns + 1, rows + 1), resample=2)
    relief = [[section(x / columns, y / rows, image.getpixel((x, y))[:3])
               for x in range(columns + 1)] for y in range(rows + 1)]
    positions, normals, uv, faces = [], [], [], []
    for y in range(rows + 1):
        for x in range(columns + 1):
            u, v = x / columns, y / rows
            dx = (relief[y][min(columns, x+1)] - relief[y][max(0, x-1)]) * columns * .5
            dy = (relief[min(rows, y+1)][x] - relief[max(0, y-1)][x]) * rows * .5
            scale = sqrt(dx * dx + dy * dy + 1.)
            positions.append((u - .5, .5 - v, relief[y][x]))
            normals.append((-dx / scale, dy / scale, 1. / scale))
            uv.append((u, v))
            if x < columns and y < rows:
                a = y * (columns + 1) + x
                b, c, d = a + 1, a + columns + 2, a + columns + 1
                faces.extend((a, d, c, a, c, b))
    return positions, normals, uv, faces
