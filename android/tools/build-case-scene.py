#!/usr/bin/env python3
"""Builds the 3D room for the "to the toolbox" camera move: android/app/src/main/assets/scene/case_room.glb.

Same layout as the approved video draft (11.12): wall A (the shelves screen, texture swapped at runtime),
wall B with a table under a lamp, a closed case on the table; the case and the things in it are solid (case_items.py).
Units are metres-ish, Y up, camera starts at (0, 1.2, 0) looking down -Z. Node names used by the app: WallA, LidHinge,
LatchPivot, Item_*, Plate, Back, Words, BackWords.

Run from the repo root: python3 android/tools/build-case-scene.py  (CASE_GLB=path writes elsewhere)
Needs: pip install pygltflib pillow opencv-python-headless shapely mapbox_earcut
"""
import io, math, os
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import pygltflib as G

import case_items as items
from case_shapes import Mesh, rounded, solid, world

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SCENE = os.path.join(ROOT, 'src/assets/scene')
FONTS = os.path.join(ROOT, 'android/app/src/main/res/font')
OUT = os.environ.get('CASE_GLB', os.path.join(ROOT, 'android/app/src/main/assets/scene/case_room.glb'))
FOV, ASP, EYE = 50.0, 390 / 844, 1.2
DA = 3.0
HA = 2 * DA * math.tan(math.radians(FOV / 2)); WA = HA * ASP
DB, TX, TOP = 3.2, 2.05, 0.78
CT = items.CASE_TOP
# Towards wall B and to the left of the case: things throw their shadows down and to the right.
LAMP = (TX + .75, 2.25, -.8)
# Share of the painting that shines by itself; the rest answers to the lamp.
GLOW = .16


def lin(r, g, b, a=1.):
    """glTF colour factors are linear; these are picked as sRGB from the PWA pictures."""
    return tuple((c / 255) ** 2.2 for c in (r, g, b)) + (a,)


def img(name):
    return Image.open(os.path.join(SCENE, name)).convert('RGBA')


def bleed(im):
    """Fill the colour under transparent texels with the nearest opaque colour, so filtering at a cut-out edge never
    pulls in black (owner caught dark fringes along the case outline)."""
    if im.mode != 'RGBA': return im
    a = np.asarray(im).astype(np.float32); rgb = a[..., :3].copy(); alpha = a[..., 3:4] / 255.0
    acc = rgb * alpha; w = alpha.copy(); done = alpha > .5
    for r in (2, 4, 8, 16, 32, 64):
        blur = lambda x: np.asarray(Image.fromarray(np.clip(x, 0, 255).astype(np.uint8) if x.shape[-1] == 3 else
                                                    np.clip(x[..., 0] * 255, 0, 255).astype(np.uint8)).filter(ImageFilter.BoxBlur(r))).astype(np.float32)
        ca = blur(acc); wa = blur(w)[..., None] / 255.0
        fill = np.where(wa > 1e-3, ca / np.maximum(wa, 1e-3), rgb)
        new = (~done) & (wa > 1e-3)
        rgb = np.where(new, fill, rgb); done = done | new
    out = np.concatenate([np.clip(rgb, 0, 255), a[..., 3:4]], -1).astype(np.uint8)
    return Image.fromarray(out, 'RGBA')


def flat(im):
    """The picture without its transparency, the cut-out edge spread outwards."""
    return bleed(im).convert('RGB')


def font(size):
    return ImageFont.truetype(os.path.join(FONTS, 'marck_script.ttf'), size)


def lid_texture():
    case = img('case.webp'); room = img('room.webp'); plate = img('nameplate.webp')
    c = case.copy()
    ix, iy, iw, ih = 34, 34, 900 - 68, 1117 - 118
    panel = room.crop((330, 140, 630, 700)).resize((iw, ih))
    tint = Image.new('RGBA', (iw, ih), (70, 30, 8, 90)); panel = Image.alpha_composite(panel, tint)
    mask = Image.new('L', (iw, ih), 0); ImageDraw.Draw(mask).rounded_rectangle((0, 0, iw - 1, ih - 1), 26, fill=255)
    c.paste(panel, (ix, iy), mask)
    d = ImageDraw.Draw(c)
    d.rounded_rectangle((ix, iy, ix + iw, iy + ih), 26, outline=(0, 0, 0, 140), width=10)
    d.rounded_rectangle((ix + 8, iy + 8, ix + iw - 8, iy + ih - 8), 20, outline=(255, 214, 150, 46), width=3)
    pw = 640; ph = int(pw * 146 / 900); px, py = 450 - pw // 2, 470
    c.alpha_composite(plate.resize((pw, ph)), (px, py))
    f = font(64)
    d.text((450, py + ph // 2 + 4), 'Инструментарий', font=f, anchor='mm', fill=(26, 11, 3, 255))
    d.text((450, py + ph // 2), 'Инструментарий', font=f, anchor='mm', fill=(255, 227, 163, 255))
    return c


def hinge(d, cx, y, w=96, h=34):
    """A small brass hinge leaf with two screws, its knuckle on the edge at [y]."""
    for i in range(h):
        k = i / (h - 1); c = (int(150 + 90 * (1 - k)), int(108 + 70 * (1 - k)), int(44 + 40 * (1 - k)), 255)
        d.line((cx - w // 2, y + i, cx + w // 2, y + i), fill=c)
    d.rectangle((cx - w // 2, y, cx + w // 2, y + h), outline=(70, 42, 12, 255), width=2)
    d.rectangle((cx - w // 2 - 4, y - 8, cx + w // 2 + 4, y + 6), fill=(196, 150, 70, 255), outline=(80, 50, 14, 255), width=2)
    d.line((cx - w // 2, y - 3, cx + w // 2, y - 3), fill=(250, 220, 150, 255), width=2)
    for sx in (cx - w // 3, cx + w // 3):
        d.ellipse((sx - 6, y + h // 2 - 4, sx + 6, y + h // 2 + 8), fill=(120, 82, 26, 255), outline=(60, 36, 8, 255))
        d.line((sx - 4, y + h // 2 + 2, sx + 4, y + h // 2 + 2), fill=(60, 36, 8, 255), width=2)


def lining_texture():
    """Inside of the lid: the same wooden frame and brass corners as the case, an empty felt lining and the hinges."""
    case = img('case.webp'); c = case.copy()
    x0, y0, x1, y1 = 44, 44, 856, 1006
    felt = img('felt.webp').convert('RGB').resize((x1 - x0, y1 - y0))
    felt = Image.blend(felt, Image.new('RGB', felt.size, (6, 20, 9)), .62)
    sh = Image.new('L', felt.size, 0); ImageDraw.Draw(sh).rounded_rectangle((0, 0, felt.width - 1, felt.height - 1), 34, outline=255, width=40)
    sh = sh.filter(ImageFilter.GaussianBlur(22))
    felt = Image.composite(Image.new('RGB', felt.size, (4, 12, 6)), felt, sh.point(lambda v: int(v * .75)))
    mask = Image.new('L', felt.size, 0); ImageDraw.Draw(mask).rounded_rectangle((0, 0, felt.width - 1, felt.height - 1), 34, fill=255)
    c.paste(felt, (x0, y0), mask)
    # Brass corners come back on top, only their own (non-felt) pixels.
    a = np.asarray(case).astype(int)
    keep = (a[..., 0] > a[..., 1] + 12) & (a[..., 0] + a[..., 1] > 150)
    zone = np.zeros(keep.shape, bool); zone[:100, :100] = zone[:100, -100:] = zone[-160:, :100] = zone[-160:, -100:] = True
    over = Image.fromarray(((keep & zone) * 255).astype(np.uint8)).filter(ImageFilter.MaxFilter(3)).filter(ImageFilter.GaussianBlur(.8))
    c.paste(case, (0, 0), over)
    d = ImageDraw.Draw(c)
    for cx in (250, 650): hinge(d, cx, 12)
    return c


def floor_texture():
    r = img('room.webp'); return r.crop((0, 1672 - 260, 941, 1672)).convert('RGB')


def wall_texture():
    r = img('room.webp'); return r.crop((0, int(1672 * .0), 941, int(1672 * .82))).convert('RGB')


class B:
    def __init__(self):
        self.g = G.GLTF2(); self.g.scene = 0; self.g.scenes = [G.Scene(nodes=[])]
        self.blob = bytearray(); self.g.samplers = [G.Sampler(magFilter=9729, minFilter=9987, wrapS=10497, wrapT=10497)]
        self.g.extensionsUsed = ['KHR_materials_unlit']

    def view(self, data, target=None):
        while len(self.blob) % 4: self.blob.append(0)
        off = len(self.blob); self.blob += data
        self.g.bufferViews.append(G.BufferView(buffer=0, byteOffset=off, byteLength=len(data), target=target))
        return len(self.g.bufferViews) - 1

    def acc(self, arr, kind, target):
        arr = np.ascontiguousarray(arr)
        ctype = 5126 if arr.dtype == np.float32 else 5125
        v = self.view(arr.tobytes(), target)
        a = G.Accessor(bufferView=v, componentType=ctype, count=len(arr), type=kind)
        if kind == 'VEC3' and ctype == 5126: a.min = arr.min(0).tolist(); a.max = arr.max(0).tolist()
        self.g.accessors.append(a); return len(self.g.accessors) - 1

    def texture(self, im, fmt='PNG'):
        buf = io.BytesIO()
        if fmt == 'JPEG': im.convert('RGB').save(buf, 'JPEG', quality=88); mime = 'image/jpeg'
        else: bleed(im).save(buf, 'PNG', optimize=True); mime = 'image/png'
        v = self.view(buf.getvalue())
        self.g.images.append(G.Image(bufferView=v, mimeType=mime))
        self.g.textures.append(G.Texture(source=len(self.g.images) - 1, sampler=0))
        return len(self.g.textures) - 1

    def material(self, color=(1, 1, 1, 1), tex=None, rough=.7, metal=0., unlit=False, emissive=None, mask=None, double=False, name=None, blend=False):
        pbr = G.PbrMetallicRoughness(baseColorFactor=list(color), metallicFactor=metal, roughnessFactor=rough)
        if tex is not None: pbr.baseColorTexture = G.TextureInfo(index=tex)
        m = G.Material(name=name, pbrMetallicRoughness=pbr, doubleSided=double)
        if unlit: m.extensions = {'KHR_materials_unlit': {}}
        if emissive is not None:
            m.emissiveFactor = list(emissive)
            if tex is not None: m.emissiveTexture = G.TextureInfo(index=tex)
        if mask is not None: m.alphaMode = 'MASK'; m.alphaCutoff = mask
        if blend: m.alphaMode = 'BLEND'
        self.g.materials.append(m); return len(self.g.materials) - 1

    def mesh(self, pos, nrm, uv, idx, mat):
        p = G.Primitive(attributes=G.Attributes(POSITION=self.acc(pos.astype(np.float32), 'VEC3', 34962),
                                                NORMAL=self.acc(nrm.astype(np.float32), 'VEC3', 34962),
                                                TEXCOORD_0=self.acc(uv.astype(np.float32), 'VEC2', 34962)),
                        indices=self.acc(idx.astype(np.uint32), 'SCALAR', 34963), material=mat)
        self.g.meshes.append(G.Mesh(primitives=[p])); return len(self.g.meshes) - 1

    def node(self, name=None, mesh=None, t=(0, 0, 0), r=(0, 0, 0, 1), children=None, parent=None):
        n = G.Node(name=name, mesh=mesh, translation=list(t), rotation=list(r), children=children or [])
        self.g.nodes.append(n); i = len(self.g.nodes) - 1
        if parent is None: self.g.scenes[0].nodes.append(i)
        else: self.g.nodes[parent].children.append(i)
        return i

    def save(self, path):
        self.g.buffers = [G.Buffer(byteLength=len(self.blob))]
        self.g.set_binary_blob(bytes(self.blob))
        os.makedirs(os.path.dirname(path), exist_ok=True); self.g.save_binary(path)


def plane(w, h, u=1., v=1.):
    """XY plane facing +Z."""
    pos = np.array([[-w / 2, -h / 2, 0], [w / 2, -h / 2, 0], [w / 2, h / 2, 0], [-w / 2, h / 2, 0]])
    nrm = np.tile([0, 0, 1], (4, 1)); uv = np.array([[0, v], [u, v], [u, 0], [0, 0]])
    return pos, nrm, uv, np.array([0, 1, 2, 0, 2, 3])


def box(w, h, d):
    faces = [((1, 0, 0), (0, 0, -1), (0, 1, 0)), ((-1, 0, 0), (0, 0, 1), (0, 1, 0)), ((0, 1, 0), (1, 0, 0), (0, 0, -1)),
             ((0, -1, 0), (1, 0, 0), (0, 0, 1)), ((0, 0, 1), (1, 0, 0), (0, 1, 0)), ((0, 0, -1), (-1, 0, 0), (0, 1, 0))]
    s = np.array([w / 2, h / 2, d / 2]); pos, nrm, uv, idx = [], [], [], []
    for n, a, b in faces:
        n, a, b = map(np.array, (n, a, b)); k = len(pos)
        for du, dv in ((-1, -1), (1, -1), (1, 1), (-1, 1)):
            pos.append((n + du * a + dv * b) * s); nrm.append(n); uv.append(((du + 1) / 2, (1 - dv) / 2))
        idx += [k, k + 1, k + 2, k, k + 2, k + 3]
    return np.array(pos), np.array(nrm), np.array(uv), np.array(idx)


def cylinder(r0, r1, h, seg=40):
    pos, nrm, uv, idx = [], [], [], []
    for i in range(seg + 1):
        a = 2 * math.pi * i / seg; c, s = math.cos(a), math.sin(a)
        pos += [(r1 * c, -h / 2, r1 * s), (r0 * c, h / 2, r0 * s)]; nrm += [(c, .4, s), (c, .4, s)]; uv += [(i / seg, 1), (i / seg, 0)]
        if i < seg: k = 2 * i; idx += [k, k + 1, k + 3, k, k + 3, k + 2]
    return np.array(pos), np.array(nrm), np.array(uv), np.array(idx)


def quat_x(a): return (math.sin(a / 2), 0, 0, math.cos(a / 2))
def quat_y(a): return (0, math.sin(a / 2), 0, math.cos(a / 2))


def merged(parts):
    """One mesh per material: fewer things to draw."""
    out = {}
    for mesh, kind in parts:
        p, n, uv, idx = mesh.arrays()
        old = out.get(kind)
        out[kind] = (p, n, uv, idx) if old is None else (
            np.concatenate([old[0], p]), np.concatenate([old[1], n]), np.concatenate([old[2], uv]), np.concatenate([old[3], idx + len(old[0])]))
    return out


def thing(b, mats, name, parts, parent, pivot=(0, 0, 0)):
    """A node that turns and lifts about [pivot] with one mesh per material under it."""
    root = b.node(name, t=pivot, parent=parent)
    for kind, (p, n, uv, idx) in merged(parts).items():
        b.node(f'{name}.{kind}', b.mesh(p - np.array(pivot, np.float32), n, uv, idx, mats[kind]), parent=root)
    return root


def name_plate(b, mats, parent):
    """Things the screen puts in place by itself, one unit wide, lying at the origin: the name plate, the round
    button and the two pictures of words."""
    im = img('nameplate.webp'); w, h = im.size
    d = ImageDraw.Draw(im); f = font(78)
    d.text((w / 2, h / 2 + 5), 'Инструментарий', font=f, anchor='mm', fill=(26, 11, 3, 255))
    d.text((w / 2, h / 2), 'Инструментарий', font=f, anchor='mm', fill=(255, 227, 163, 255))
    button = img('roundbtn.webp')
    d = ImageDraw.Draw(button); k = button.width / 54
    d.line([(30.5 * k, 19.5 * k), (22.5 * k, 27 * k), (30.5 * k, 34.5 * k)], fill=(246, 213, 142, 255), width=int(2.6 * k), joint='curve')
    return im, button


def slab(im, depth, tolerance=1.2):
    """A cut-out picture as a plate [depth] of its width thick, one unit wide, lying face up around the origin."""
    import cv2
    a = np.pad((np.asarray(im)[..., 3] > 120).astype(np.uint8), 2)
    lines, _ = cv2.findContours(a, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_NONE)
    ring = items.simplify([(p[0][0] - 1.5, p[0][1] - 1.5) for p in max(lines, key=cv2.contourArea)], tolerance)
    w, h = im.size; unit = 1 / w; scale = items.SCALE
    top, side = solid(ring, 0, depth * w * scale, 5, swell=2.5 * scale, top_uv=lambda x, y: (x / w, y / h))
    mid = world(w / 2, h / 2)
    for mesh in (top, side):
        mesh.pos = [tuple((np.array(p) - mid) * unit / scale) for p in mesh.pos]
    return [(top, 'face'), (side, 'face')]


def main():
    b = B()
    b.g.samplers.append(G.Sampler(magFilter=9729, minFilter=9987, wrapS=33071, wrapT=33071))
    art = img('case.webp'); mask = items.brass_mask(art)
    t_wall = b.texture(wall_texture(), 'JPEG'); t_floor = b.texture(floor_texture(), 'JPEG')
    t_felt = b.texture(img('felt.webp').convert('RGB'), 'JPEG'); t_blank = b.texture(Image.new('RGB', (4, 4), (40, 24, 12)), 'JPEG')
    t_art = b.texture(flat(art), 'JPEG')
    t_lid = b.texture(flat(lid_texture()).resize((720, 894), Image.LANCZOS), 'JPEG')
    t_lining = b.texture(flat(lining_texture()).resize((720, 894), Image.LANCZOS), 'JPEG')
    t_wood = b.texture(items.wood_strip(art), 'JPEG')
    t_ivory = b.texture(items.dice_faces(), 'JPEG')
    height = items.felt_height()
    t_nest = b.texture(items.felt_picture(img('felt.webp'), height), 'JPEG')
    sheet, cells, widths = items.tag_faces(os.path.join(FONTS, 'bad_script.ttf'))
    t_tag = b.texture(sheet, 'JPEG')
    m_wallA = b.material(tex=t_blank, unlit=True, name='WallA')
    m_wall = b.material(color=(.53, .53, .53, 1), tex=t_wall, rough=.8, emissive=(.75, .7, .65))
    m_wall_dim = b.material(color=(.53, .53, .53, 1), tex=t_wall, rough=.8, emissive=(.41, .38, .35))
    m_floor = b.material(color=(.6, .5, .44, 1), tex=t_floor, rough=.55, emissive=(.29, .23, .19))
    m_felt = b.material(color=(.29, .66, .47, 1), tex=t_felt, rough=.95)
    m_wood = b.material(color=lin(150, 92, 60), tex=t_floor, rough=.45, metal=.05)
    m_dark = b.material(color=lin(110, 70, 48), tex=t_floor, rough=.5)
    m_brass = b.material(color=lin(215, 170, 90), rough=.4, metal=.7)
    m_shade = b.material(color=lin(40, 85, 60), rough=.6, metal=.2, double=True)
    m_bulb = b.material(color=lin(255, 240, 200), unlit=True)
    def paint(tex, rough, glow, **kw): return b.material(tex=tex, rough=rough, emissive=(glow,) * 3, **kw)
    mats = dict(art=paint(t_art, .72, GLOW), pages=paint(t_art, .95, .5), brass=paint(t_art, .34, GLOW * .8, metal=.55), wood=paint(t_wood, .45, GLOW * .6),
                paper=b.material(color=lin(205, 172, 118), rough=.9), sheet=b.material(color=lin(222, 214, 208), tex=t_art, rough=1.), lid=paint(t_lid, .45, GLOW), lining=paint(t_lining, .8, GLOW),
                nest=paint(t_nest, .97, GLOW * .8), ivory=b.material(color=lin(228, 220, 214), tex=t_ivory, rough=.3, emissive=(.1,) * 3), tag=paint(t_tag, .85, .45),
                ribbon=b.material(tex=t_art, rough=.6, emissive=(.3,) * 3, double=True),
                brass_plain=b.material(color=lin(196, 150, 78), rough=.35, metal=.7),
                glass=b.material(color=(.62, .68, .62, .30), rough=.06, blend=True, name='Glass'))

    b.node('WallA', b.mesh(*plane(WA, HA), m_wallA), t=(0, EYE, -DA))
    # Wall A goes on behind the shelves picture too, so a phone wider than the picture never shows a hole.
    b.node('WallAExt', b.mesh(*plane(DB + WA, HA, 2.8, 1), m_wall_dim), t=((DB - WA) / 2, EYE, -DA - .002))
    b.node('WallB', b.mesh(*plane(6.2, 3.4, 3.2, 1), m_wall), t=(DB, 1.5, 0), r=quat_y(-math.pi / 2))
    b.node('Floor', b.mesh(*plane(8, 8, 4, 6), m_floor), t=(1.5, -.26, 0), r=quat_x(-math.pi / 2))

    table = b.node('Table', t=(TX, 0, 0))
    def part(w, h, d, m, x, y, z): b.node(None, b.mesh(*box(w, h, d), m), t=(x, y, z), parent=table)
    # The table reaches far towards wall B: from above the open case its far rim stays out of sight (owner, 12.12).
    # And towards the viewer: the camera leans over the case from the front and the table goes on under the button.
    FX, NEAR = .2, .22
    long, mid = 1.12 + 2 * FX + NEAR, FX - NEAR / 2
    fp, fn, fu, fi = box(long - .12, .02, 1.3); fu = fu * np.array([4.1, 2.2])
    b.node('Felt', b.mesh(fp, fn, fu, fi, m_felt), t=(mid, TOP - .01, 0), parent=table)
    part(long, .05, .06, m_wood, mid, TOP + .005, .68); part(long, .05, .06, m_wood, mid, TOP + .005, -.68)
    part(.06, .05, 1.42, m_wood, .56 + 2 * FX, TOP + .005, 0); part(.06, .05, 1.42, m_wood, -.56 - NEAR, TOP + .005, 0)
    part(long, .1, 1.42, m_dark, mid, TOP - .07, 0)
    for x, z in ((.5 + 2 * FX, .62), (-.5 - NEAR, .62), (.5 + 2 * FX, -.62), (-.5 - NEAR, -.62)):
        part(.07, TOP - .1 + .26, .07, m_dark, x, (TOP - .12 - .26) / 2, z)

    # The case: local -Z = its hinge, +X = its right side; turned so its top faces wall B.
    case = b.node('Case', t=(TX, TOP + .001, 0), r=quat_y(-math.pi / 2))
    plate, hasp = items.latch(mask)
    thing(b, mats, 'Box', items.frame() + items.corners(mask, CT, .022) + plate, case)
    thing(b, mats, 'Nest', [(items.felt_mesh(height), 'nest')], case)
    tags = items.tags(cells, widths)
    for key, parts in dict(first=items.token(mask), score=items.clipboard(mask), journal=items.journal(mask),
                           dice=items.dice(), glass=items.hourglass()).items():
        # Things tip about the edge nearest to the viewer when a finger presses them.
        words, x, y = items.TAGS[key]
        thing(b, mats, f'Item_{key}', parts + tags[key], case, tuple(world(x, y, items.FLOOR)))
    thing(b, mats, 'LidHinge', items.lid(mask), case, (0, 0, 0))
    b.g.nodes[[n.name for n in b.g.nodes].index('LidHinge')].translation = [0, CT, items.HINGE_Z]
    thing(b, mats, 'LatchPivot', hasp, case, (0, CT, float(world(0, 1050)[2]) + .004))

    plate_art, button_art = name_plate(b, mats, None)
    for name, im, depth in (('Plate', plate_art, .022), ('Back', button_art, .10)):
        kinds = dict(face=paint(b.texture(flat(im), 'JPEG'), .5, .42, metal=.15))
        thing(b, kinds, name, slab(im, depth), None)
    for name in ('Words', 'BackWords'):
        p, n, uv, idx = plane(1, 1)
        m = b.material(tex=t_blank, unlit=True, blend=True, name=name)
        b.node(name, b.mesh(np.stack([p[:, 0], p[:, 2], -p[:, 1]], 1), np.tile([0, 1, 0], (4, 1)), uv, idx, m))

    b.node('Shade', b.mesh(*cylinder(.09, .26, .2), m_shade), t=LAMP)
    sp, sn, su, si = box(.08, .08, .08)
    b.node('Bulb', b.mesh(sp, sn, su, si, m_bulb), t=(LAMP[0], LAMP[1] - .05, LAMP[2]))
    b.node('Cord', b.mesh(*cylinder(.006, .006, 1.2, 8), m_brass), t=(LAMP[0], LAMP[1] + .65, LAMP[2]))
    b.save(OUT)
    print('wrote', OUT, os.path.getsize(OUT) // 1024, 'KB')


if __name__ == '__main__':
    main()
