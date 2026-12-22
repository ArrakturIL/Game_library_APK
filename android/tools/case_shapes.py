"""Shapes for the toolbox case: outlines taken from the painted case.webp become solid, bevelled things.

Outlines are in pixels of the painting (x right, y down), heights in room units. A mesh is a plain
(positions, normals, uvs, indices) tuple of numpy arrays, Y up, Z towards the viewer.
"""
import math

import mapbox_earcut
import numpy as np
from shapely.geometry import Polygon

PX_W, PX_H = 900, 1117
SCALE = 0.56 / PX_H
MID_X, MID_Y = 450, 558.5


def world(x, y, h=0.):
    """A point of the painting at the height [h] over the table."""
    return np.array([(x - MID_X) * SCALE, h, (y - MID_Y) * SCALE])


def art_uv(x, y):
    return x / PX_W, y / PX_H


class Mesh:
    def __init__(self):
        self.pos, self.nrm, self.uv, self.idx = [], [], [], []

    def add(self, pos, nrm, uv, idx):
        base = len(self.pos)
        self.pos += [tuple(p) for p in pos]
        self.nrm += [tuple(np.asarray(n) / max(1e-9, np.linalg.norm(n))) for n in nrm]
        self.uv += [tuple(u) for u in uv]
        self.idx += [base + i for i in idx]
        return self

    def quad(self, points, uv, normal=None):
        p = [np.asarray(v, float) for v in points]
        n = np.cross(p[1] - p[0], p[2] - p[0]) if normal is None else normal
        return self.add(p, [n] * 4, uv, (0, 1, 2, 0, 2, 3))

    def grid(self, rows, normals, uvs, closed=False):
        n = len(rows[0])
        idx = []
        for r in range(len(rows) - 1):
            for i in range(n if closed else n - 1):
                j = (i + 1) % n
                a, b, c, d = r * n + i, r * n + j, (r + 1) * n + j, (r + 1) * n + i
                idx += [a, b, c, a, c, d]
        return self.add(sum(rows, []), sum(normals, []), sum(uvs, []), idx)

    def moved(self, offset):
        self.pos = [tuple(np.asarray(p) + offset) for p in self.pos]
        return self

    def arrays(self):
        """Every triangle is turned so that its front is the side its normals look to."""
        pos, nrm = np.array(self.pos, np.float32), np.array(self.nrm, np.float32)
        tri = np.array(self.idx, np.uint32).reshape(-1, 3)
        a, b, c = (pos[tri[:, i]] for i in range(3))
        face = np.cross(b - a, c - a)
        solid_ = np.linalg.norm(face, axis=1) > 1e-12
        tri, face = tri[solid_], face[solid_]
        wrong = (face * nrm[tri].sum(1)).sum(1) < 0
        tri[wrong] = tri[wrong][:, ::-1]
        return pos, nrm, np.array(self.uv, np.float32), tri.ravel()


def rounded(x0, y0, x1, y1, r, steps=8):
    """A rounded rectangle, clockwise on the page."""
    out = []
    for cx, cy, start in ((x1 - r, y0 + r, -90), (x1 - r, y1 - r, 0), (x0 + r, y1 - r, 90), (x0 + r, y0 + r, 180)):
        for i in range(steps + 1):
            a = math.radians(start + 90 * i / steps)
            out.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return out


def _clean(ring, clockwise):
    """No repeated points; the page's y runs down, so a positive shoelace sum is clockwise on the page."""
    ring = [tuple(map(float, p)) for p in ring]
    if math.dist(ring[0], ring[-1]) < 1e-6:
        ring.pop()
    ring = [p for i, p in enumerate(ring) if math.dist(p, ring[i - 1]) > .05]
    area = sum(ring[i - 1][0] * p[1] - p[0] * ring[i - 1][1] for i, p in enumerate(ring))
    return ring if (area > 0) == clockwise else ring[::-1]


def _outward(ring):
    """Outward directions at the corners, lengthened so that a shifted edge stays parallel."""
    out = []
    n = len(ring)
    for i in range(n):
        a, b, c = (np.array(ring[k % n]) for k in (i - 1, i, i + 1))
        e, f = (b - a) / np.linalg.norm(b - a), (c - b) / np.linalg.norm(c - b)
        # Clockwise on the page: outside is to the left of the way we go, (dy, -dx).
        m = np.array([e[1] + f[1], -e[0] - f[0]])
        m /= max(1e-6, np.linalg.norm(m))
        out.append(m / max(.45, m @ np.array([e[1], -e[0]])))
    return out


def solid(outline, low, high, bevel=0., holes=(), swell=0., steps=3, top_uv=art_uv, side_uv=None, cap=True):
    """Stands [outline] up from [low] to [high] with a rounded upper edge [bevel] pixels wide.

    [swell]: how far the rounding rises, by default as much as it is wide. Returns (top, side): the top with its
    rounding carries the painting, the side [side_uv](length along the edge, height), or the colour of the edge.
    """
    top, side = Mesh(), Mesh()
    rise = swell or bevel * SCALE
    caps = []
    for ring, clockwise in [(_clean(outline, True), True)] + [(_clean(h, False), False) for h in holes]:
        away = _outward(ring)
        run = np.cumsum([0.] + [math.dist(ring[i], ring[(i + 1) % len(ring)]) for i in range(len(ring))])
        n = len(ring)
        order = list(range(n)) + [0]
        flat = [(a[0], 0., a[1]) for a in away]
        # Going round clockwise on the page (seen from above) the outside is on the left.
        lower = [world(*ring[i], low) for i in order]
        upper = [world(*ring[i], high - rise) for i in order]
        inner = [np.array(ring[i]) - away[i] * min(4., max(1., bevel)) for i in order]
        if side_uv:
            uv_low = [side_uv(run[k], low) for k in range(n + 1)]
            uv_high = [side_uv(run[k], high - rise) for k in range(n + 1)]
        else:
            uv_low = uv_high = [top_uv(*p) for p in inner]
        side.grid([upper, lower], [[flat[i] for i in order]] * 2, [uv_high, uv_low])
        rows, normals, uvs = [], [], []
        for s in range(steps + 1 if bevel else 1):
            a = math.pi / 2 * s / steps
            inset = bevel * (1 - math.cos(a))
            pts = [np.array(p) - w * inset for p, w in zip(ring, away)]
            h = high - rise + rise * math.sin(a)
            if bevel:
                rows.append([world(*p, h) for p in pts])
                normals.append([np.array(f) * math.cos(a) + np.array([0, math.sin(a), 0]) for f in flat])
                uvs.append([top_uv(*(np.array(p) - w * max(inset, 1.5))) for p, w in zip(ring, away)])
        if bevel:
            top.grid(rows[::-1], normals[::-1], uvs[::-1], closed=True)
        caps.append(pts if bevel else [np.array(p) for p in ring])
    if cap:
        verts = np.concatenate([np.array(c) for c in caps])
        ends = np.cumsum([len(c) for c in caps]).astype(np.uint32)
        tri = mapbox_earcut.triangulate_float64(verts, ends).reshape(-1, 3)
        top.add([world(*p, high) for p in verts], [(0, 1, 0)] * len(verts), [top_uv(*p) for p in verts], tri.ravel())
    return top, side


def lathe_y(cx, cy, profile, uv=art_uv, seg=72):
    """Turned round a vertical axis at the page point: [profile] is (radius, height) from the outside in."""
    mesh = Mesh()
    rows, normals, uvs = _turned(profile, seg, lambda r, h, a: world(cx + r * math.cos(a), cy + r * math.sin(a), h),
                                 lambda nr, nh, a: (nr * math.cos(a), nh, nr * math.sin(a)),
                                 lambda r, h, a: uv(cx + r * math.cos(a), cy + r * math.sin(a)))
    return mesh.grid(rows, normals, uvs)


def lathe_x(cy, height, profile, uv, seg=28):
    """Turned round an axis lying along the page's x: [profile] is (x, radius) from left to right."""
    mesh = Mesh()
    swapped = [(r, x) for x, r in profile]
    rows, normals, uvs = _turned(swapped, seg,
                                 lambda r, x, a: world(x, cy + r * math.cos(a), height + r * SCALE * math.sin(a)),
                                 lambda nr, nx, a: (nx, nr * math.sin(a), nr * math.cos(a)),
                                 lambda r, x, a: uv(x, cy + r * math.cos(a)), length=1 / SCALE)
    return mesh.grid(rows[::-1], normals[::-1], uvs[::-1])


def _turned(profile, seg, point, normal, uv, length=1.):
    """[length]: how many units of the axis make one unit of the radius."""
    unit = SCALE if length == 1. else 1.
    slopes = []
    for a, b in zip(profile, profile[1:]):
        dr, dh = (b[0] - a[0]) * unit, b[1] - a[1]
        size = math.hypot(dr, dh) or 1.
        slopes.append((dh / size, -dr / size))
    rows, normals, uvs = [], [], []
    turn = [2 * math.pi * i / seg for i in range(seg + 1)]
    for i, (r, h) in enumerate(profile):
        near = slopes[max(0, i - 1):i + 1]
        # A sharp edge is two rings, a gentle one shares its light.
        sharp = len(near) == 2 and near[0][0] * near[1][0] + near[0][1] * near[1][1] < .5
        for nr, nh in (near if sharp else [tuple(np.sum(near, 0))]):
            rows.append([point(r, h, a) for a in turn])
            normals.append([normal(nr, nh, a) for a in turn])
            uvs.append([uv(r, h, a) for a in turn])
    return rows, normals, uvs


def ball(cx, cy, radius, base, squash=1., uv=art_uv, seg=20, rings=5):
    """A round head of a rivet or a crown's pearl: the upper half of a ball."""
    profile = [(radius * math.cos(math.pi / 2 * i / rings), base + radius * SCALE * squash * math.sin(math.pi / 2 * i / rings))
               for i in range(rings + 1)]
    return lathe_y(cx, cy, profile, uv, seg)


def cube(center, half, radius, cell_uv, steps=4):
    """A die: [cell_uv](face, u, v) for faces 0..5 = right, left, top, bottom, front, back, u to the right, v down."""
    mesh = Mesh()
    faces = [((1, 0, 0), (0, 0, -1), (0, 1, 0)), ((-1, 0, 0), (0, 0, 1), (0, 1, 0)), ((0, 1, 0), (1, 0, 0), (0, 0, -1)),
             ((0, -1, 0), (1, 0, 0), (0, 0, 1)), ((0, 0, 1), (1, 0, 0), (0, 1, 0)), ((0, 0, -1), (-1, 0, 0), (0, 1, 0))]
    core = half - radius
    ticks = [-half + radius * i / steps for i in range(steps + 1)] + [half - radius + radius * i / steps for i in range(steps + 1)]
    for f, (n, right, up) in enumerate(faces):
        n, right, up = (np.array(v, float) for v in (n, right, up))
        rows, normals, uvs = [], [], []
        for v in ticks:
            row, nrow, urow = [], [], []
            for u in ticks:
                p = n * half + right * u + up * v
                c = np.clip(p, -core, core)
                d = (p - c) / np.linalg.norm(p - c)
                row.append(center + c + d * radius)
                nrow.append(d)
                urow.append(cell_uv(f, .5 + u / half / 2, .5 - v / half / 2))
            rows.append(row); normals.append(nrow); uvs.append(urow)
        mesh.grid(rows, normals, uvs)
    return mesh


def simplify(ring, tolerance=.6):
    return list(Polygon(ring).simplify(tolerance).exterior.coords)[:-1]
