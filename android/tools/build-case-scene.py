#!/usr/bin/env python3
"""Builds the 3D room for the "to the toolbox" camera move: android/app/src/main/assets/scene/case_room.glb.

Same layout as the approved video draft (11.12): wall A (the shelves screen, texture swapped at runtime),
wall B with a table under a lamp, a closed case on the table. Units are metres-ish, Y up, camera starts at
(0, 1.2, 0) looking down -Z. Node names used by the app: WallA, LidHinge, LatchPivot.

Run from the repo root: python3 android/tools/build-case-scene.py
Needs: pip install pygltflib pillow fonttools brotli
"""
import io, math, os, struct
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter
from fontTools.ttLib import TTFont
import pygltflib as G

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SCENE = os.path.join(ROOT, 'src/assets/scene')
OUT = os.path.join(ROOT, 'android/app/src/main/assets/scene/case_room.glb')
FOV, ASP, EYE = 50.0, 390 / 844, 1.2
DA = 3.0
HA = 2 * DA * math.tan(math.radians(FOV / 2)); WA = HA * ASP
DB, TX, TOP = 3.2, 2.05, 0.78
CL = 0.56; CW = CL * 900 / 1117; CT = 0.075; LT = 0.035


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


def font(size):
    woff = os.path.join(ROOT, 'node_modules/@fontsource/marck-script/files/marck-script-cyrillic-400-normal.woff2')
    f = TTFont(woff); f.flavor = None; buf = io.BytesIO(); f.save(buf); buf.seek(0)
    return ImageFont.truetype(buf, size)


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


def main():
    b = B()
    t_wall = b.texture(wall_texture(), 'JPEG'); t_floor = b.texture(floor_texture(), 'JPEG')
    t_felt = b.texture(img('felt.webp').convert('RGB'), 'JPEG'); t_case = b.texture(img('case.webp').resize((720, 894), Image.LANCZOS))
    t_lid = b.texture(lid_texture().resize((720, 894), Image.LANCZOS)); t_blank = b.texture(Image.new('RGB', (4, 4), (40, 24, 12)), 'JPEG')
    m_wallA = b.material(tex=t_blank, unlit=True, name='WallA')
    m_wall = b.material(color=(.53, .53, .53, 1), tex=t_wall, rough=.8, emissive=(.75, .7, .65))
    m_wall_dim = b.material(color=(.53, .53, .53, 1), tex=t_wall, rough=.8, emissive=(.41, .38, .35))
    m_floor = b.material(color=(.6, .5, .44, 1), tex=t_floor, rough=.55, emissive=(.29, .23, .19))
    m_felt = b.material(color=(.29, .66, .47, 1), tex=t_felt, rough=.95)
    m_wood = b.material(color=lin(150, 92, 60), tex=t_floor, rough=.45, metal=.05)
    m_dark = b.material(color=lin(110, 70, 48), tex=t_floor, rough=.5)
    # The painted case already carries its own light and shadow: unlit keeps the picture's exact colours and contrast
    # (owner, 12.12: the lit version looked washed out next to case.webp).
    # BLEND, not MASK: the picture's soft painted edge stays soft (owner, 12.12: MASK left a ragged black outline).
    m_inside = b.material(tex=t_case, unlit=True, blend=True)
    m_lid = b.material(tex=t_lid, unlit=True, blend=True)
    t_lining = b.texture(lining_texture().transpose(Image.FLIP_TOP_BOTTOM).resize((720, 894), Image.LANCZOS))
    m_lid_in = b.material(tex=t_lining, unlit=True, blend=True)
    m_body = b.material(color=lin(92, 46, 22), rough=.5, metal=.05)
    m_brass = b.material(color=lin(215, 170, 90), rough=.4, metal=.7)
    m_shade = b.material(color=lin(40, 85, 60), rough=.6, metal=.2, double=True)
    m_bulb = b.material(color=lin(255, 240, 200), unlit=True)

    b.node('WallA', b.mesh(*plane(WA, HA), m_wallA), t=(0, EYE, -DA))
    # Wall A goes on behind the shelves picture too, so a phone wider than the picture never shows a hole.
    b.node('WallAExt', b.mesh(*plane(DB + WA, HA, 2.8, 1), m_wall_dim), t=((DB - WA) / 2, EYE, -DA - .002))
    b.node('WallB', b.mesh(*plane(6.2, 3.4, 3.2, 1), m_wall), t=(DB, 1.5, 0), r=quat_y(-math.pi / 2))
    b.node('Floor', b.mesh(*plane(8, 8, 4, 6), m_floor), t=(1.5, -.26, 0), r=quat_x(-math.pi / 2))

    table = b.node('Table', t=(TX, 0, 0))
    def part(w, h, d, m, x, y, z): b.node(None, b.mesh(*box(w, h, d), m), t=(x, y, z), parent=table)
    # The table reaches far towards wall B: from above the open case its far rim stays out of sight (owner, 12.12).
    FX = .2
    fp, fn, fu, fi = box(1.0 + 2 * FX, .02, 1.3); fu = fu * np.array([3.6, 2.2])
    b.node('Felt', b.mesh(fp, fn, fu, fi, m_felt), t=(FX, TOP - .01, 0), parent=table)
    part(1.12 + 2 * FX, .05, .06, m_wood, FX, TOP + .005, .68); part(1.12 + 2 * FX, .05, .06, m_wood, FX, TOP + .005, -.68)
    part(.06, .05, 1.42, m_wood, .56 + 2 * FX, TOP + .005, 0); part(.06, .05, 1.42, m_wood, -.56, TOP + .005, 0)
    part(1.12 + 2 * FX, .1, 1.42, m_dark, FX, TOP - .07, 0)
    for x, z in ((.5 + 2 * FX, .62), (-.5, .62), (.5 + 2 * FX, -.62), (-.5, -.62)):
        part(.07, TOP - .1 + .26, .07, m_dark, x, (TOP - .12 - .26) / 2, z)

    # The case: local -Z = top of the case picture (hinge), +X = its right side; turned so its top faces wall B.
    case = b.node('Case', t=(TX, TOP + .001, 0), r=quat_y(-math.pi / 2))
    # Bodies sit inside the picture's rounded corners, so no square corner shows behind them.
    b.node(None, b.mesh(*box(CW * .88, CT, CL * .88), m_body), t=(0, CT / 2, 0), parent=case)
    ip, inn, iu, ii = plane(CW, CL)
    b.node('Inside', b.mesh(ip, inn, iu, ii, m_inside), t=(0, CT + .0005, 0), r=quat_x(-math.pi / 2), parent=case)
    hinge = b.node('LidHinge', t=(0, CT, -CL / 2), parent=case)
    b.node(None, b.mesh(*box(CW * .88, LT, CL * .88), m_body), t=(0, LT / 2, CL / 2), parent=hinge)
    b.node('LidTop', b.mesh(*plane(CW, CL), m_lid), t=(0, LT + .0005, CL / 2), r=quat_x(-math.pi / 2), parent=hinge)
    # The lining is the full size of the lid, its hinge edge on the hinge: no gap when the lid lies open.
    b.node('LidLining', b.mesh(*plane(CW, CL), m_lid_in), t=(0, -.0005, CL / 2), r=quat_x(math.pi / 2), parent=hinge)
    b.node('LatchPivot', t=(0, CT + LT * .5, CL / 2 + .006), parent=case)
    # The painted case has its own latch; the pivot stays as an empty node for the timeline.

    b.node('Shade', b.mesh(*cylinder(.09, .26, .2), m_shade), t=(TX - .05, 2.65, .08))
    sp, sn, su, si = box(.08, .08, .08)
    b.node('Bulb', b.mesh(sp, sn, su, si, m_bulb), t=(TX - .05, 2.6, .08))
    b.node('Cord', b.mesh(*cylinder(.006, .006, 1.2, 8), m_brass), t=(TX - .05, 3.3, .08))
    b.save(OUT)
    print('wrote', OUT, os.path.getsize(OUT) // 1024, 'KB')


if __name__ == '__main__':
    main()
