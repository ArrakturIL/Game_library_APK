"""The toolbox case and the things in it as solid objects, cut out of the painting they replace (case.webp).

Everything is in case coordinates: X to the right, Y up from the table, Z towards the viewer. Names used by the
app: Item_first, Item_score, Item_journal, Item_dice, Item_glass (each with its Tag_…).
"""
import math

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

from case_shapes import SCALE, Mesh, art_uv, ball, cube, lathe_x, lathe_y, rounded, simplify, solid, world

CASE_TOP = .075
FLOOR, LIP = .022, .050
OUTER = rounded(3, 3, 897, 1050, 60)
INNER = rounded(45, 49, 855, 1004, 42)
HINGE_Z = world(0, 3)[2]
LID_TOP, LID_HOLLOW = .036, .030
DIE_HALF = 52

TAGS = {'first': ('Кто первый', 262, 474), 'score': ('Счёт', 648, 556), 'journal': ('Журнал', 247, 968 - 26),
        'dice': ('Кубики', 647, 727), 'glass': ('Часы', 641, 944)}
TAG_HEIGHT = 58


# --- pictures -------------------------------------------------------------------------------------------------

def brass_mask(art):
    """Where the painting is brass: warm, saturated and bright."""
    rgb = np.asarray(art.convert('RGB'))
    hue, sat, val = cv2.split(cv2.cvtColor(rgb, cv2.COLOR_RGB2HSV))
    mask = ((hue >= 13) & (hue <= 32) & (sat > 90) & (val > 95) & (np.asarray(art)[..., 3] > 200)).astype(np.uint8) * 255
    for how in (cv2.MORPH_CLOSE, cv2.MORPH_OPEN):
        mask = cv2.morphologyEx(mask, how, np.ones((5, 5), np.uint8))
    return mask


def cut(mask, x0, y0, x1, y1, holes=False, smooth=2.2):
    """The largest brass shape inside a window of the painting: its outline, and its holes when asked for."""
    part = np.zeros_like(mask)
    part[y0:y1, x0:x1] = mask[y0:y1, x0:x1]
    part = (cv2.GaussianBlur(part, (0, 0), smooth) > 127).astype(np.uint8)
    found, tree = cv2.findContours(part, cv2.RETR_CCOMP, cv2.CHAIN_APPROX_NONE)
    best = max(range(len(found)), key=lambda i: cv2.contourArea(found[i]))
    line = lambda c: simplify([(p[0][0] + .5, p[0][1] + .5) for p in c], .45)
    inside = [line(c) for c, t in zip(found, tree[0]) if t[3] == best and cv2.contourArea(c) > 120] if holes else []
    return line(found[best]), inside


def wood_strip(art):
    """The painted front of the case as a strip that can be repeated along every edge."""
    strip = art.convert('RGB').crop((70, 1053, 365, 1086)).resize((590, 66), Image.LANCZOS)
    out = Image.new('RGB', (1180, 66))
    out.paste(strip, (0, 0))
    out.paste(strip.transpose(Image.FLIP_LEFT_RIGHT), (590, 0))
    return out


def dice_faces():
    """Ivory with drilled pips, six cells in a row; the ones are red as in the painting."""
    cell = 160
    pips = {1: [(1, 1)], 2: [(0, 0), (2, 2)], 3: [(0, 0), (1, 1), (2, 2)], 4: [(0, 0), (2, 0), (0, 2), (2, 2)],
            5: [(0, 0), (2, 0), (1, 1), (0, 2), (2, 2)], 6: [(0, 0), (0, 1), (0, 2), (2, 0), (2, 1), (2, 2)]}
    big = 4
    sheet = Image.new('RGB', (cell * 6 * big, cell * big), (236, 205, 150))
    d = ImageDraw.Draw(sheet)
    for i in range(6):
        for px, py in pips[i + 1]:
            x, y = (i + .27 + .23 * px) * cell * big, (.27 + .23 * py) * cell * big
            r = (.115 if i == 0 else .088) * cell * big
            dark, base, glint = ((70, 6, 4), (165, 20, 14), (230, 110, 90)) if i == 0 else ((8, 6, 5), (30, 26, 24), (110, 98, 84))
            d.ellipse((x - r * 1.1, y - r * 1.1, x + r * 1.1, y + r * 1.1), fill=(190, 152, 98))
            d.ellipse((x - r, y - r, x + r, y + r), fill=dark)
            d.ellipse((x - r * .86, y - r * .7, x + r * .86, y + r * .98), fill=base)
            d.ellipse((x - r * .35, y + r * .45, x + r * .35, y + r * .78), fill=glint)
    return sheet.resize((cell * 6, cell), Image.LANCZOS)


def tag_faces(font_path):
    """The captions, one under another: dark green enamel with thin gold round it, as they were drawn before."""
    big, h = 4, TAG_HEIGHT
    font = ImageFont.truetype(str(font_path), int(34 * big))
    rows, sizes = [], {}
    for key, (words, _, _) in TAGS.items():
        w = int(font.getlength(words) / big) + 50
        im = Image.new('RGB', (w * big, h * big), (18, 32, 21))
        d = ImageDraw.Draw(im)
        d.rounded_rectangle((4 * big, 4 * big, (w - 4) * big, (h - 4) * big), 20 * big, outline=(196, 160, 92), width=int(2.4 * big))
        d.text((w * big / 2, h * big / 2), words, font=font, anchor='mm', fill=(255, 227, 163))
        rows.append(im.resize((w * 2, h * 2), Image.LANCZOS))
        sizes[key] = w
    sheet = Image.new('RGB', (max(r.width for r in rows), sum(r.height for r in rows)), (18, 32, 21))
    cells, y = {}, 0
    for key, r in zip(TAGS, rows):
        sheet.paste(r, (0, y))
        cells[key] = (0, y / sheet.height, r.width / sheet.width, r.height / sheet.height)
        y += r.height
    return sheet, cells, sizes


# --- the felt ---------------------------------------------------------------------------------------------------

def nests():
    """The hollows pressed into the felt, a little wider than what lies in them."""
    dice = [box(cx - DIE_HALF, 613, cx + DIE_HALF, 717) for cx in (557, 735)]
    glass = unary_union([box(476, 778, 534, 934), box(750, 778, 804, 934), box(530, 790, 756, 922), box(800, 838, 830, 872)])
    things = [Point(262, 283).buffer(176), Polygon(rounded(488, 124, 810, 556, 18)), Point(650, 96).buffer(34),
              box(84, 522, 412, 856), box(146, 850, 198, 925), *dice, glass]
    return unary_union([t.buffer(17) for t in things])


def felt_height(factor=2):
    """Height of the lining for every [factor]th pixel of the painting."""
    w, h = 900 // factor, 1117 // factor
    mask = np.zeros((h, w), np.uint8)
    shape = nests()
    for g in getattr(shape, 'geoms', [shape]):
        cv2.fillPoly(mask, [np.round(np.array(g.exterior.coords) / factor).astype(np.int32)], 255)
        for hole in g.interiors:
            cv2.fillPoly(mask, [np.round(np.array(hole.coords) / factor).astype(np.int32)], 0)
    soft = cv2.GaussianBlur(mask.astype(np.float32) / 255, (0, 0), 5.5 / factor)
    soft = soft * soft * (3 - 2 * soft)
    return LIP - (LIP - FLOOR) * soft


def felt_picture(felt, height):
    """The green pile, darker where the hollows are: light from the room hardly gets there."""
    size = (720, 894)
    tone = np.asarray(felt.convert('RGB').resize((size[0] // 2, size[1] // 2), Image.LANCZOS)).astype(np.float32)
    tone = np.tile(tone, (2, 2, 1))[:size[1], :size[0]]
    tone = tone / tone.mean((0, 1)) * np.array([30, 74, 42], np.float32)
    h = cv2.resize(height, size)
    around = cv2.GaussianBlur(h, (0, 0), 14)
    shade = np.clip(1 - (around - h) * 30, .30, 1.06)
    rim = Image.new('L', size, 0)
    ImageDraw.Draw(rim).rounded_rectangle([v * .8 for v in (45, 49, 855, 1004)], 34, outline=255, width=26)
    dark = np.asarray(rim.filter(ImageFilter.GaussianBlur(13))).astype(np.float32) / 255
    shade *= 1 - .62 * dark
    grain = np.random.default_rng(3).normal(0, 1, size[::-1]).astype(np.float32)
    grain = cv2.GaussianBlur(grain, (0, 0), .9) * 9
    return Image.fromarray(np.clip(tone * shade[..., None] + grain[..., None] * shade[..., None], 0, 255).astype(np.uint8))


def felt_mesh(height, factor=2, step=8):
    xs, ys = np.arange(40, 860 + 1, step), np.arange(44, 1010 + 1, step)
    soft = cv2.GaussianBlur(height, (0, 0), 1.2)
    at = lambda x, y: float(soft[min(int(y / factor), soft.shape[0] - 1), min(int(x / factor), soft.shape[1] - 1)])
    rows, normals, uvs = [], [], []
    for y in ys:
        rows.append([world(x, y, at(x, y)) for x in xs])
        normals.append([np.array([-(at(x + 4, y) - at(x - 4, y)) / (8 * SCALE), 1, -(at(x, y + 4) - at(x, y - 4)) / (8 * SCALE)]) for x in xs])
        uvs.append([art_uv(x, y) for x in xs])
    return Mesh().grid(rows, normals, uvs)


# --- things -----------------------------------------------------------------------------------------------------

def edge(run, h):
    return run / 620, 1 - h / CASE_TOP


def frame():
    top, side = solid(OUTER, 0, CASE_TOP, 5, [INNER], side_uv=edge)
    return [(top, 'art'), (side, 'wood')]


def corners(mask, high, wrap):
    """Brass corners: they lie on the frame and go down its side by [wrap]."""
    out = []
    for window, bolt in (((0, 0, 100, 90), (43, 33)), ((800, 0, 900, 90), (857, 33)),
                         ((0, 950, 100, 1048), (44, 1008)), ((800, 950, 900, 1048), (856, 1008))):
        line, _ = cut(mask, *window)
        shape = Polygon(line).buffer(2.5, join_style=2).simplify(.5)
        top, side = solid(list(shape.exterior.coords), high - wrap, high + .0022, 2.5)
        out += [(top, 'brass'), (side, 'brass'), (ball(*bolt, 8, high + .002, .7), 'brass')]
    return out


def token(mask):
    cx, cy = 262, 281
    body = lathe_y(cx, cy, [(171, FLOOR), (171, .049)], lambda x, y: art_uv(cx + (x - cx) * .8, cy + (y - cy) * .8))
    rim = lathe_y(cx, cy, [(174, .046), (174, .057), (172.5, .0595), (169, .061), (157, .061), (153.5, .0595), (152, .057), (152, .054)],
                  lambda x, y: art_uv(cx + (x - cx) * .975, cy + (y - cy) * .975))
    face = lathe_y(cx, cy, [(153, .0555), (0, .0555)])
    crown, _ = cut(mask, 125, 175, 400, 346)
    top, side = solid(crown, .0555, .0625, 5, swell=.0045)
    out = [(body, 'art'), (rim, 'brass'), (face, 'art'), (top, 'brass'), (side, 'brass')]
    for x, y, r in ((147, 257, 12), (192, 230, 15), (263, 201, 18), (334, 230, 15), (380, 257, 12)):
        out.append((ball(x, y, r, .0585, .8), 'brass'))
    return out


def clipboard(mask):
    top, side = solid(rounded(488, 124, 810, 556, 18), .030, .046, 4)
    out = [(top, 'art'), (side, 'art')]
    for i, (dx, dy) in enumerate(((3, 4), (-2, 2), (0, 0))):
        sheet, rim = solid(rounded(508 + dx, 163 + dy, 789 + dx, 526 + dy, 5), .046 + i * .0018, .0474 + i * .0018, 1,
                           top_uv=lambda x, y: art_uv(min(782, max(514, x)), min(519, max(170, y))))
        out += [(sheet, 'sheet'), (rim, 'paper')]
    clip, holes = cut(mask, 534, 68, 764, 184, holes=True)
    holes = [h for h in holes if Polygon(h).area > 250]
    top, side = solid(clip, .0508, .0655, 7, holes, swell=.009)
    out += [(top, 'brass'), (side, 'brass')]
    return out + [(ball(x, 137, 12, .046, .8), 'brass') for x in (592, 706)]


def journal(mask):
    """Leather boards round a block of pages, a ribbed spine on the left, the ribbon hanging out below."""
    high, low = .072, FLOOR
    cover, rim = solid(rounded(126, 524, 411, 851, 9), high - .0045, high, 3)
    back, back_rim = solid(rounded(126, 524, 411, 853, 9), low, low + .0045, 1)
    out = [(cover, 'art'), (rim, 'art'), (back, 'art'), (back_rim, 'art')]
    # Pages: the painted fore-edge on every side that shows.
    pages = lambda x, h: (np.clip(x, 122, 396) / 900, (897 - (h - low - .0045) / (high - low - .009) * 34) / 1117)
    x0, x1, y0, y1, h0, h1 = 108, 401, 533, 842, low + .0045, high - .0045
    block = Mesh()
    block.quad([world(x0, y1, h0), world(x1, y1, h0), world(x1, y1, h1), world(x0, y1, h1)],
               [pages(200, h0), pages(396, h0), pages(396, h1), pages(200, h1)], (0, 0, 1))
    block.quad([world(x1, y1, h0), world(x1, y0, h0), world(x1, y0, h1), world(x1, y1, h1)],
               [pages(200, h0), pages(396, h0), pages(396, h1), pages(200, h1)], (1, 0, 0))
    out.append((block, 'pages'))
    # The spine: half an oval from board to board, thicker over the cords.
    turn = [math.pi * i / 16 for i in range(17)]
    mid, tall = (high + low) / 2, (high - low) / 2
    stops = [(524, 0)]
    for y in (582, 665, 748, 826):
        stops += [(y - 15, 0), (y - 10, 2.6), (y - 4, 4.2), (y + 4, 4.2), (y + 10, 2.6), (y + 15, 0)] if y < 800 else []
    stops += [(853, 0)]
    rows, normals, uvs = [], [], []
    for y, out_by in stops:
        rows.append([world(130 - (45 + out_by) * math.sin(a), y, mid + (tall + out_by * SCALE) * math.cos(a)) for a in turn])
        lean = {-15: -.5, -10: -.8, -4: -.3, 4: .3, 10: .8, 15: .5}.get(min((y - c for c in (582, 665, 748)), key=abs), 0)
        normals.append([np.array([-math.sin(a), math.cos(a), lean]) for a in turn])
        uvs.append([art_uv(130 - 43 * math.sin(min(a, math.pi / 2)), y) for a in turn])
    out.append((Mesh().grid(rows, normals, uvs), 'art'))
    for y, facing in ((524, -1), (853, 1)):
        ends = [world(130 - 45 * math.sin(a), y, mid + tall * math.cos(a)) for a in turn]
        fan = Mesh().add([world(130, y, mid)] + ends, [(0, 0, facing)] * 18, [art_uv(112, 700)] * 18,
                         sum(([0, i, i + 1] for i in range(1, 17)), []))
        out.append((fan, 'art'))
    for window, bolt in (((350, 518, 414, 570), (395, 534)), ((362, 790, 418, 851), (399, 829))):
        line, _ = cut(mask, *window)
        top, side = solid(line, high - .003, high + .0022, 2)
        out += [(top, 'brass'), (side, 'brass'), (ball(*bolt, 6, high + .002, .7), 'brass')]
    line, _ = cut(mask, 185, 598, 345, 668)
    top, side = solid(line, high, high + .0024, 2.5)
    out += [(top, 'brass'), (side, 'brass')] + [(ball(x, 635, 6, high + .0022, .7), 'brass') for x in (204, 327)]
    return out + [(ribbon(), 'ribbon')]


def ribbon():
    path = [(838, .0480), (846, .0478), (853, .0455), (860, .0390), (867, .0315), (876, .0262), (890, .0245), (906, .0250), (922, .0245)]
    rows, normals, uvs = [], [], []
    for i, (y, h) in enumerate(path):
        a, b = path[max(0, i - 1)], path[min(len(path) - 1, i + 1)]
        n = np.array([0, (b[0] - a[0]) * SCALE, a[1] - b[1]])
        v = (872 + (y - 838) * 1.02) / 1117
        notch = -14 if i == len(path) - 1 else 0
        rows.append([world(x, y + (notch if x == 172 else 0), h) for x in (152, 172, 192)])
        normals.append([n] * 3)
        uvs.append([(x / 900, v) for x in (154, 171, 189)])
    return Mesh().grid(rows, normals, uvs)


def dice():
    """The painted throw: a red one and a five."""
    out = []
    # Right, left, top, bottom, front, back: opposite faces add up to seven.
    for cx, faces, turn in ((557, (4, 3, 1, 6, 2, 5), .05), (735, (3, 4, 5, 2, 1, 6), -.04)):
        uv = lambda f, u, v, faces=faces: ((faces[f] - 1 + min(.985, max(.015, u))) / 6, v)
        half = DIE_HALF * SCALE
        mesh = cube(np.zeros(3), half, half * .3, uv)
        c, s = math.cos(turn), math.sin(turn)
        spin = np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
        mesh.pos = [tuple(spin @ np.array(p)) for p in mesh.pos]
        mesh.nrm = [tuple(spin @ np.array(n)) for n in mesh.nrm]
        out.append((mesh.moved(world(cx, 665, FLOOR + half)), 'ivory'))
    return out


def hourglass():
    """Brass turned on a lathe, lying on its side between three posts."""
    y, h = 856, FLOOR + 78 * SCALE
    metal = lambda x, yy: art_uv(x, np.clip(yy, 784, 928))
    left = [(478, 0), (478, 66), (480, 72), (484, 76), (490, 78), (508, 78), (513, 76), (516, 70), (520, 68), (527, 66), (531, 60), (531, 0)]
    right = [(751, 0), (751, 60), (755, 66), (762, 68), (766, 70), (769, 76), (774, 78), (792, 78), (797, 76), (800, 70), (802, 60), (802, 14),
             (804, 8), (808, 8), (811, 13), (817, 15), (823, 13), (827, 7), (828, 0)]
    # The finial is painted beyond the posts: its colour comes from the painted finial.
    out = [(lathe_x(y, h, left, metal), 'brass'), (lathe_x(y, h, right, lambda x, yy: art_uv(x, np.clip(yy, 846, 862) if x > 803 else np.clip(yy, 784, 928))), 'brass')]
    post = [(526, 6), (531, 11), (538, 9), (542, 6), (622, 5.5), (628, 9), (632, 8), (636, 13), (641, 14.5), (646, 13), (650, 8), (654, 9), (660, 5.5),
            (740, 6), (744, 9), (751, 11), (756, 6)]
    for angle in (-90, 30, 150):
        # Two posts are seen from above beside the glass, the third is under it.
        a = math.radians(angle)
        py, ph = y + 59 * math.cos(a), h + 59 * SCALE * math.sin(a)
        out.append((lathe_x(py, ph, post, lambda x, yy, py=py: art_uv(x, 797 + np.clip(yy - py, -9, 9)), 14), 'brass'))
    bulb = [(529, 26), (533, 36), (542, 43), (556, 46), (572, 45), (590, 38), (608, 26), (624, 13), (634, 7), (641, 5),
            (648, 7), (658, 13), (674, 26), (692, 38), (710, 45), (726, 46), (740, 43), (749, 36), (753, 26)]
    return out + [(lathe_x(y, h, bulb, art_uv, 32), 'glass')]


def latch(mask):
    """The clasp on the front of the case; the hasp is separate so that it can snap open."""
    def upright(outline, thick, base):
        # Drawn lying down, then stood up against the front: the page's y becomes the height.
        top, side = solid(outline, 0, thick, 3)
        for mesh in (top, side):
            pts, nrm = np.array(mesh.pos), np.array(mesh.nrm)
            mesh.pos = [(p[0], CASE_TOP - (p[2] - world(0, 1040)[2]) * .92, base + p[1]) for p in pts]
            mesh.nrm = [(n[0], -n[2], n[1]) for n in nrm]
        return [(top, 'brass'), (side, 'brass')]
    front = world(0, 1050)[2]
    plate, _ = cut(mask, 370, 1036, 530, 1080)
    hasp = rounded(419, 1049, 481, 1112, 13)
    return upright(plate, .004, front - .0005), upright(hasp, .0065, front + .002)


def tags(cells, widths):
    """Small enamelled plates leaning on the things they name."""
    out = {}
    rest = {'first': .0625, 'score': .0525, 'journal': .0515, 'dice': .0765, 'glass': .0935}
    for key, (_, cx, cy) in TAGS.items():
        w, h = widths[key], TAG_HEIGHT
        x0, y0, high = cx - w / 2, cy - h / 2, rest[key]
        cell = cells[key]
        face = lambda x, y, x0=x0, y0=y0, w=w, h=h, c=cell: (c[0] + (x - x0) / w * c[2], c[1] + (y - y0) / h * c[3])
        top, side = solid(rounded(x0, y0, x0 + w, y0 + h, 21), high, high + .005, 2, top_uv=face)
        out[key] = [(top, 'tag'), (side, 'brass_plain')]
    return out


def lid(mask):
    """The lid is hollow: its frame, the top with the name plate and the felt inside. Origin on the hinge, closed."""
    top, side = solid(OUTER, 0, LID_TOP, 6, side_uv=edge)
    _, wall = solid(OUTER, 0, LID_HOLLOW, 0, [INNER], side_uv=edge)
    under = Mesh()
    rim, _ = solid(OUTER, 0, .0004, 0, [INNER])
    p, n, uv, idx = rim.arrays()
    under.add([(a[0], 0, a[2]) for a in p], [(0, -1, 0)] * len(p), uv, idx)
    lining, _ = solid(INNER, 0, LID_HOLLOW, 0)
    felt = Mesh()
    p, n, uv, idx = lining.arrays()
    felt.add(p, [(0, -1, 0)] * len(p), uv, idx)
    brass = [(m, k) for m, k in corners(mask, LID_TOP, .02)]
    shift = np.array([0, 0, -HINGE_Z])
    return [(m.moved(shift), k) for m, k in [(top, 'lid'), (side, 'wood'), (wall, 'wood'), (under, 'lining'), (felt, 'lining')] + brass]
