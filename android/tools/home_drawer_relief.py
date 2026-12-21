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


def section(x, y, rgb):
    span = min(x, 1 - x, y, 1 - y)
    rim = max(0., 1. - abs(span - .035) / .035) * .145
    r, g, b = rgb
    tint = max(0., min(1., (g - .52 * r + 3.) / 32.))
    def rounded_rise(path, width):
        t = max(0., 1. - distance_to_path(x, y, path) / width)
        return t*t*(3. - 2.*t)
    frame = rounded_rise(LABEL_RIM, .033) * (.055 + .024 * tint)
    pull = rounded_rise(DRAWER_PULL, .039) * (.088 + .037 * tint)
    return rim + max(frame, pull)


def grid(paint, columns=64, rows=48):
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
