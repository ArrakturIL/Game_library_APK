"""Mesh profiles measured against the approved painted tabletop weight."""
import math

STEPS = 32
ANGLES = [i * math.tau / STEPS for i in range(STEPS)]
LEFT, TOP, W, H = 86, 27, 229, 346


def point(x, y, z):
    return ((x - LEFT) / W - .5, .5 - (y - TOP) / H, z)


def strips(rows, closed=False):
    pairs = zip(rows, rows[1:] + (rows[:1] if closed else []))
    for low, high in pairs:
        for i in range(len(low)):
            j = (i + 1) % len(low)
            yield (low[i], low[j], high[j]), (low[i], high[j], high[i])


def body():
    # (axial screen y, radius, apparent ellipse height, half depth).
    # From the sole upward; the copper highlight is in the approved reference.
    profile = [
        (347, 103, 19, .39), (343, 109, 26, .42), (329, 114, 31, .44),
        (318, 110, 29, .43), (310, 106, 25, .41), (230, 88, 22, .36),
        (208, 82, 21, .34), (196, 93, 20, .38), (181, 94, 25, .39),
        (166, 85, 23, .36), (154, 47, 14, .20), (151, 43, 13, .18),
        (152, 43, 13, .18), (146, 34, 12, .14), (128, 34, 11, .14),
        (118, 25, 8, .10),
    ]
    rows = [[point(200 + r * math.cos(a), y + ry * math.sin(a), -.51 + depth * math.sin(a))
             for a in ANGLES] for y, r, ry, depth in profile]
    for pair in strips(rows):
        for a, b, c in pair:
            yield a, c, b
    for row, y, reverse in [(rows[0], profile[0][0], True), (rows[-1], profile[-1][0], False)]:
        center = point(200, y, -.51)
        for i, v in enumerate(row):
            next_ = row[(i + 1) % STEPS]
            yield (center, v, next_) if reverse else (center, next_, v)


def handle():
    # Tilted elliptical centerline; elliptical tube, not the alpha of the artwork.
    rows = []
    for a in ANGLES:
        dx, dy = math.cos(a), math.sin(a)
        row = []
        for j in range(12):
            t = j * math.tau / 12
            u = (76 + 14 * math.cos(t)) * dx
            v = (39 + 13 * math.cos(t)) * dy
            x, y = 202 + .916 * u + .401 * v, 86 - .401 * u + .916 * v
            row.append(point(x, y, -.46 + .14 * math.sin(t) + .07 * dy))
        rows.append(row)
    for pair in strips(rows, closed=True):
        for a, b, c in pair:
            yield a, c, b
