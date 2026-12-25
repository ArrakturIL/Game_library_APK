#!/usr/bin/env python3
"""Build the Filament unit-mesh library from the existing PWA palette and art.

Every node has a centred XY footprint of one unit with the front at Z=0.
The runtime places objects independently (width, height, depth). No scene
layout, labels or game-specific data are baked into this file.

Run: python3 android/tools/build-home-scene.py  (Pillow, numpy, opencv-python-headless, shapely, mapbox_earcut)
"""
from collections import deque
import io
import json
import math
import os
import struct
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

import case_items
import case_shapes
import home_age_mesh
import home_cards_mesh
import home_cubby_lamp
import home_die_mesh
import home_drawer_relief
import home_find_relief
import home_hourglass_mesh
import home_medal_mesh
import home_meeple_mesh
import home_round_control
import home_weight_mesh

ROOT = Path(__file__).resolve().parents[2]
ART = ROOT / 'src/assets/scene'
OUT = Path(os.environ.get('HOME_GLB', ROOT / 'android/app/src/main/assets/scene/home_room.glb'))
DATA = bytearray()
G = dict(asset={'version': '2.0'}, scene=0, scenes=[{'nodes': []}],
         extensionsUsed=['KHR_materials_unlit'], nodes=[], meshes=[],
         bufferViews=[], accessors=[], images=[], textures=[], materials=[],
         samplers=[dict(magFilter=9729, minFilter=9987, wrapS=33071, wrapT=33071)])


def add(section, **item):
    G[section].append(item)
    return len(G[section]) - 1


def view(bytes_, target=None):
    DATA.extend(b'\0' * (-len(DATA) % 4))
    i = add('bufferViews', buffer=0, byteOffset=len(DATA), byteLength=len(bytes_))
    if target:
        G['bufferViews'][i]['target'] = target
    DATA.extend(bytes_)
    return i


def image(name, cap=384, crop=None, trim=False, opaque=False):
    im = Image.open(ART / f'{name}.webp').convert('RGBA')
    if crop:
        im = im.crop(crop)
    if trim:
        alpha = im.getchannel('A')
        im = im.crop(alpha.point(lambda n: 255 if n >= 100 else 0).getbbox())
    im.thumbnail((cap, cap), Image.Resampling.LANCZOS)
    return im.convert('RGB') if opaque else im


def texture(im):
    output = io.BytesIO()
    opaque = im.mode == 'RGB'
    im.save(output, format='JPEG' if opaque else 'PNG', quality=86, optimize=True)
    i = add('images', mimeType='image/jpeg' if opaque else 'image/png',
            bufferView=view(output.getvalue()))
    return add('textures', source=i, sampler=0)


def material(name, color=(1, 1, 1, 1), tex=None, normal=None, flat=False,
             cutout=False, blend=False, metal=0, rough=.72, lit_texture=False, metal_map=None, paint_light=.53):
    pbr = dict(baseColorFactor=color, metallicFactor=metal, roughnessFactor=rough)
    if tex is not None:
        pbr['baseColorTexture'] = {'index': tex}
    if metal_map is not None:
        pbr['metallicRoughnessTexture'] = {'index': metal_map}
    kw = dict(name=name, pbrMetallicRoughness=pbr, doubleSided=True)
    if normal is not None:
        kw['normalTexture'] = {'index': normal}
    if lit_texture and tex is not None:
        kw.update(emissiveTexture={'index': tex}, emissiveFactor=[paint_light] * 3)
    if flat:
        kw['extensions'] = {'KHR_materials_unlit': {}}
    if cutout:
        kw.update(alphaMode='MASK', alphaCutoff=.4)
    if blend:
        kw.update(alphaMode='BLEND')
    return add('materials', **kw)


def stream(vals, width, limit=False):
    kw = {}
    if limit:
        kw = dict(min=[min(row[i] for row in vals) for i in range(width)],
                  max=[max(row[i] for row in vals) for i in range(width)])
    return add('accessors', bufferView=view(struct.pack(
        '<' + 'f' * (len(vals) * width), *(v for row in vals for v in row)), 34962),
        componentType=5126, count=len(vals), type=f'VEC{width}', **kw)


def patch(faces, mat):
    vertices, normals, uvs, indices = [], [], [], []
    for q, uv in faces:
        a, b = ([q[j][i] - q[0][i] for i in range(3)] for j in (1, 2))
        c = (a[1]*b[2]-a[2]*b[1], a[2]*b[0]-a[0]*b[2], a[0]*b[1]-a[1]*b[0])
        length = math.sqrt(sum(x*x for x in c))
        if length < 1e-9:
            continue
        k = len(vertices)
        indices.extend((k, k+1, k+2, k, k+2, k+3))
        vertices.extend(q)
        normals.extend([tuple(x/length for x in c)] * 4)
        uvs.extend(uv)
    return dict(attributes=dict(POSITION=stream(vertices, 3, True),
                                NORMAL=stream(normals, 3), TEXCOORD_0=stream(uvs, 2)),
                indices=add('accessors', componentType=5123,
                            bufferView=view(struct.pack('<'+'H'*len(indices), *indices), 34963),
                            count=len(indices), type='SCALAR'), material=mat)


UV = [(0, 1), (1, 1), (1, 0), (0, 0)]
SQUARE = [(-.5, -.5, 0), (.5, -.5, 0), (.5, .5, 0), (-.5, .5, 0)]


def quad(points, uv=UV):
    return (points, uv)


def node(name, *primitives):
    mesh = add('meshes', name=name, primitives=primitives)
    G['scenes'][0]['nodes'].append(add('nodes', name=name, mesh=mesh))


def walls(front, back):
    return [quad([front[i], back[i], back[(i+1) % len(front)], front[(i+1) % len(front)]])
            for i in range(len(front))]


def block(name, face, side, backscale=1, mesh_only=False):
    back = [(x*backscale, y*backscale, -1) for x, y, _ in SQUARE]
    parts = [patch([quad(SQUARE)], face), patch(walls(SQUARE, back)+[quad(back[::-1])], side)]
    if mesh_only:
        add('meshes', name=name, primitives=parts)
    else:
        node(name, *parts)


def edge(im):
    """Trace the painted face envelope; only the side geometry is traced."""
    alpha = im.getchannel('A').load()
    w, h = im.size
    outline = []
    for i in range(64):
        a = i * math.tau / 64
        dx, dy = math.cos(a), math.sin(a)
        r = 0
        for j in range(1, 65):
            t = j / 65
            x, y = .5+dx*t, .5-dy*t
            if not (0 <= x < 1 and 0 <= y < 1):
                break
            if alpha[int(x*w), int(y*h)] >= 104:
                r = t
        outline.append((dx*r, dy*r, 0))
    return outline


def object_(name, art, side, inset=.93):
    # The largest controls display at over 400 physical pixels on Android.
    cap = {'Nameplate': 900, 'Plaque': 640, 'Note': 560, 'FindButton': 480, 'Drawer': 640}.get(name, 240)
    im = image(art, cap=cap, trim=True)
    front = edge(im)
    if name == 'Drawer':
        # A joiner's box: the painting's uneven outline would show along the far edge of its top.
        turn = sum(a[0]*b[1] - b[0]*a[1] for a, b in zip(front, front[1:] + front[:1]))
        front = [(x, y, front[0][2]) for x, y in ((-.496, -.494), (.496, -.494), (.496, .494), (-.496, .494))][::1 if turn > 0 else -1]
    back = [(x*inset, y*inset, -1) for x, y, _ in front]
    f = material(name+'Face', tex=texture(im), cutout=True, rough=.55 if name in ('FindButton', 'RoundButton', 'Medal') else .85)
    if name in ('FindButton', 'Plaque'):
        # The flat centre retains the shared label and touch plane. Only
        # the existing picture's brass frame and outer bevel have relief.
        profile = home_find_relief.plaque_height if name == 'Plaque' else home_find_relief.height
        front = [(x, y, profile(x, y)) for x, y, _ in front]
        face = weight_mesh(home_find_relief.triangles(profile=profile), f, lambda b: (b[0]+.5, .5-b[1]))
    elif name == 'Drawer':
        pos, norm, uv, indices = home_drawer_relief.grid(im)
        face = dict(attributes=dict(POSITION=stream(pos, 3, True),
                                    NORMAL=stream(norm, 3), TEXCOORD_0=stream(uv, 2)),
                    indices=add('accessors', bufferView=view(
                        struct.pack('<'+'H'*len(indices), *indices), 34963),
                        componentType=5123, count=len(indices), type='SCALAR'), material=f)
    elif name == 'RoundButton':
        face = patch(home_round_control.bands(), f)
    else:
        face = patch([quad(SQUARE)], f)
    rim = walls(front, back)
    if name == 'Drawer':
        rim, side = [(q, [(0, 1), (0, 0), (1, 0), (1, 1)]) for q, _ in rim], boards_of('Drawer front rim', (.80, .70, .60, 1))
    node(name, face, patch(rim, side))


def cuboid(x0, x1, y0, y1, z0, z1):
    """The faces one can see from the front and from above."""
    return [quad([(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)]), quad([(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)]),
            quad([(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)]), quad([(x1, y0, z1), (x1, y0, z0), (x1, y1, z0), (x1, y1, z1)])]


def planks(faces):
    """The same faces with the painted grain running along each board, from the front to the back."""
    out = []
    for q, _ in faces:
        a, b = ([q[j][i] - q[0][i] for i in range(3)] for j in (1, 2))
        n = [abs(a[1]*b[2]-a[2]*b[1]), abs(a[2]*b[0]-a[0]*b[2]), abs(a[0]*b[1]-a[1]*b[0])]
        side = n.index(max(n))
        # A rim is as thin as the board: its strip of the paint is stretched, or it would be one flat colour.
        out.append((q, [(-z, .5-y) if side == 0 else (-z, (x*7) % 1) if side == 1 else (x+.5, .5-y) for x, y, z in q]))
    return out


def boards_of(name, color):
    """The table's painted apron without its shade: plain walnut with the grain along the board."""
    grain = image('table_cut', 640, crop=(103, 400, 1569, 500), opaque=True)
    # Keep the grain, drop the pools of light painted along the table.
    low = grain.filter(ImageFilter.GaussianBlur(14))
    grain = Image.merge('RGB', [ImageChops.add(ImageChops.subtract(a, b, .5, 128), Image.new('L', a.size, tone), 1, -128)
                                for a, b, tone in zip(grain.split(), low.split(), (122, 74, 46))])
    return material(name, color=color, tex=texture(grain), rough=1)


def drawer_box():
    """What comes out of the wall behind the drawer's front: its sides and the cards standing in it."""
    board = boards_of('Drawer boards', (.80, .70, .60, 1))
    paper = material('Card edge', (.50, .33, .15, 1), rough=1)
    face = material('Card in the drawer', color=(.95, .75, .54, 1), tex=texture(image('kc_card', cap=512, trim=True, opaque=True)), rough=1)
    brass = material('Painted brass tab', tex=texture(image('kc_div', crop=(125, 17, 232, 58))), cutout=True, rough=.5)
    boards = cuboid(-.5, -.455, -.5, .46, -1, 0) + cuboid(.455, .5, -.5, .46, -1, 0) + cuboid(-.455, .455, -.5, .44, -1, -.965)
    cards, edges, tabs = [], [], []
    for k in range(13):
        z = -.055 - .068 * k
        lead = k % 4 == 1
        top = (.36 if lead else .30) + .018 * ((k * 7) % 3 - 1)
        front, *rest = cuboid(-.43, .43, -.45, top, z - .022, z)
        cards.append(front)
        edges += rest
        if lead:
            x = (-.27, 0, .25)[k // 4 % 3]
            tabs += cuboid(x - .115, x + .115, top - .02, top + .095, z - .004, z + .004)[:1]
    node('DrawerBox', patch(planks(boards), board), patch(cards, face), patch(edges, paper), patch(tabs, brass))


def signs():
    """The brass plates over "Любимые" and "Частые": the one on the painted journal, cut out with its two screws."""
    art = Image.open(ART / 'case.webp').convert('RGBA')
    line, _ = case_items.cut(case_items.brass_mask(art), 185, 598, 345, 668)
    xs, ys = [p[0] for p in line], [p[1] for p in line]
    x0, y0, w, h = min(xs), min(ys), max(xs) - min(xs), max(ys) - min(ys)
    face = art.convert('RGB').crop((round(x0), round(y0), round(x0 + w), round(y0 + h)))
    mat = material('Engraved brass', tex=texture(face.resize((face.width * 2, face.height * 2), Image.Resampling.LANCZOS)), rough=.42, metal=.35)
    top, side = case_shapes.solid(line, 0, .006, 3, swell=.002)
    parts = [top, side] + [case_shapes.ball(x, 635, 6.5, .0058, .7) for x in (204, 327)]
    pos, normal, uv, idx = [], [], [], []
    for mesh in parts:
        p, n, _, i = mesh.arrays()
        idx += [int(k) + len(pos) for k in i]
        for a, b in zip(p.tolist(), n.tolist()):
            x, y = a[0] / case_shapes.SCALE + case_shapes.MID_X, a[2] / case_shapes.SCALE + case_shapes.MID_Y
            u, v = (x - x0) / w, (y - y0) / h
            # Lying plate to standing one: up from the page becomes out of the wall.
            pos.append((u - .5, .5 - v, a[1] / .006 - 1))
            normal.append((b[0], -b[2], b[1]))
            uv.append((min(.99, max(.01, u)), min(.98, max(.02, v))))
    plate = dict(attributes=dict(POSITION=stream(pos, 3, True), NORMAL=stream(normal, 3), TEXCOORD_0=stream(uv, 2)),
                 indices=add('accessors', componentType=5123, bufferView=view(struct.pack('<'+'H'*len(idx), *idx), 34963),
                             count=len(idx), type='SCALAR'), material=mat)
    for i in range(2):
        node(f'Sign_{i}', plate)


def weight_mesh(triangles, mat, uv):
    """Weld vertices and average adjacent normals for the round profiles."""
    verts, indices, normals, lookup = [], [], [], {}
    for tri in triangles:
        a, b, c = tri
        ab, ac = [[other[i] - a[i] for i in range(3)] for other in (b, c)]
        n = (ab[1]*ac[2]-ab[2]*ac[1], ab[2]*ac[0]-ab[0]*ac[2], ab[0]*ac[1]-ab[1]*ac[0])
        for v in tri:
            if v not in lookup:
                lookup[v] = len(verts)
                verts.append(v)
                normals.append([0., 0., 0.])
            i = lookup[v]
            indices.append(i)
            for axis in range(3):
                normals[i][axis] += n[axis]
    unit = [tuple(x / math.sqrt(sum(y*y for y in n)) for x in n) for n in normals]
    return dict(attributes=dict(POSITION=stream(verts, 3, True),
                                NORMAL=stream(unit, 3), TEXCOORD_0=stream([uv(v) for v in verts], 2)),
                indices=add('accessors', componentType=5123,
                            bufferView=view(struct.pack('<'+'H'*len(indices), *indices), 34963),
                            count=len(indices), type='SCALAR'), material=mat)


def opaque_paint(im):
    """Extend the nearest painted edge underneath the opaque 3D silhouette."""
    rgb = im.convert('RGB')
    w, h = im.size
    pixels = rgb.load()
    alpha = im.getchannel('A').load()
    known = {(x, y) for y in range(h) for x in range(w) if alpha[x, y] >= 150}
    queue = deque(sorted(known))
    while queue:
        x, y = queue.popleft()
        for nx, ny in ((x+1, y), (x-1, y), (x, y+1), (x, y-1)):
            if 0 <= nx < w and 0 <= ny < h and (nx, ny) not in known:
                pixels[nx, ny] = pixels[x, y]
                known.add((nx, ny))
                queue.append((nx, ny))
    return rgb


def weight():
    # Keep the source paint; actual iron and brass surfaces catch room light.
    paint = texture(opaque_paint(image('weight', cap=256, trim=True)))
    iron = material('Painted weight iron', tex=paint, metal=.12, rough=.76)
    brass = material('Painted weight brass', tex=paint, metal=.32, rough=.38)

    def project(v):
        x, y, _ = v
        return (x + .5, .5 - y)

    node('Weight', weight_mesh(home_weight_mesh.body(), iron, project),
         weight_mesh(home_weight_mesh.handle(), brass, project))


def hourglass():
    paint = texture(opaque_paint(image('hourglass', cap=256, trim=True)))
    brass = material('Painted hourglass brass', color=(.70, .70, .70, 1),
                     tex=paint, metal=.35, rough=.4)
    glass = material('Hourglass clear glass', color=(.74, .80, .75, .19), blend=True, rough=.22)
    sand = material('Painted hourglass sand', color=(.62, .62, .62, 1),
                    tex=paint, rough=.88)

    def project(v):
        x, y, _ = v
        return (x + .5, .5 - y)

    node('Hourglass', weight_mesh(home_hourglass_mesh.brass(), brass, project),
         weight_mesh(home_hourglass_mesh.sand(), sand, project),
         weight_mesh(home_hourglass_mesh.glass(), glass, project))


def meeple():
    paint = texture(opaque_paint(image('meeple', cap=256, trim=True)))
    maple = material('Painted red meeple wood', tex=paint, rough=.64)

    def project(v):
        x, y, _ = v
        return (x + .5, .5 - y)

    node('Meeple', weight_mesh(home_meeple_mesh.solid(), maple, project))


def die():
    # Retain the three visible painted faces, including red one on top.
    paint = home_die_mesh.atlas(opaque_paint(image('die', cap=400)))
    ivory = material('Painted ivory die', color=(.78, .78, .78, 1),
                    tex=texture(paint), rough=.66)
    node('Die', patch(home_die_mesh.surface(), ivory))


def age(wood):
    paint = opaque_paint(image('tile', cap=400, crop=(44, 1, 365, 311)))
    walnut = material('Painted age tile', color=(.55, .55, .55, 1),
                      tex=texture(paint), rough=.68)
    visible, hidden, rim = home_age_mesh.surface()
    brass = material('Age tile brass inset', (.72, .40, .098, 1), metal=.18, rough=.54)
    node('Age', patch(visible, walnut), patch(hidden, wood), patch(rim, brass))


def cards():
    source = Image.open(ART / 'cards.webp').convert('RGBA')
    # The cut edge is matte paper; the gold is printed only on the faces.
    edge_ink = material('Card stock', (.34, .29, .22, 1), rough=.90)
    primitives = []
    for i, layer in enumerate(home_cards_mesh.paint_layers(source)):
        # Outside the visible print, repeat adjacent color from this same
        # card, never the gold face from the card covering it.
        paint = texture(opaque_paint(layer))
        face_ink = material(f'Painted card {i}', color=(.53, .53, .53, 1),
                            tex=paint, rough=.72)
        faces, sides = home_cards_mesh.surface(i)
        primitives.extend((patch(faces, face_ink), patch(sides, edge_ink)))
    node('Cards', *primitives)


def medals():
    paint = texture(opaque_paint(image('medal', cap=256, trim=True)))
    brass = material('Painted medal front', color=(.55, .55, .55, 1),
                     tex=paint, metal=.24, rough=.48)
    back = material('Brass medal back and edge', (.45, .23, .063, 1), metal=.44, rough=.49)
    face, rim = home_medal_mesh.surface()
    def project(v):
        x, y, _ = v
        return (x + .5, .5 - y)
    parts = [weight_mesh(face, brass, project), weight_mesh(rim, back, project)]
    for name in ('Played', 'Owner') + STATS:
        node(name, *parts)


def open_box():
    """The box of the opened game. The app paints each part: the lid, the spine that stood on the shelf, the rest."""
    rim, drop = .492, -.03
    top = [(x * rim * 2, y * rim * 2, 0) for x, y, _ in SQUARE]
    shoulder = [(x, y, drop) for x, y, _ in SQUARE]
    foot = [(x, y, -1) for x, y, _ in SQUARE]
    blank = texture(Image.new('RGB', (4, 4), (255, 255, 255)))
    lid = material('Open box lid', tex=blank, rough=.8)
    spine = material('Open box spine', tex=blank, rough=.8)
    body = material('Open box body', tex=blank, rough=.85)
    node('Open_Cover', patch([quad(top)], lid))
    # Its picture starts at the lid and runs down to the felt.
    node('Open_Spine', patch([quad([foot[0], foot[1], shoulder[1], shoulder[0]])], spine))
    node('Open_Body', patch(walls(top, shoulder) + walls(shoulder, foot)[1:] + [quad(foot[::-1])], body))


def slab(gold, lacquer, wood):
    """The dark plate with a brass rim under the categories: two ends and a middle, so any width keeps its corners."""
    corner, rim = .27, .026
    arc = [i * math.pi / 2 / 8 for i in range(9)]

    def end(inset):
        rx, ry = 1 - inset / corner, corner - inset
        top = [(.5 - rx * math.sin(a), .5 - corner + ry * math.cos(a)) for a in arc]
        return top + [(x, -y) for x, y in reversed(top)]

    def middle(inset):
        return [(.5, .5 - inset), (-.5, .5 - inset), (-.5, -.5 + inset), (.5, -.5 + inset)]

    for part, line in (('Left', end), ('Middle', middle), ('Right', end)):
        flip = -1 if part == 'Right' else 1
        outer, edge_, inner = ([(x * flip, y, z) for x, y in line(i)] for i, z in ((0, -.35), (rim * .5, 0), (rim, -.2)))
        back = [(x, y, -1) for x, y, _ in outer]
        n = len(outer)
        # The open side of an end, and both sides of the middle, touch the next piece and need no rim.
        joints = {n - 1} if part != 'Middle' else {1, 3}

        def band(a, b):
            return [quad([a[i], b[i], b[(i+1) % n], a[(i+1) % n]]) for i in range(n) if i not in joints]

        face = [quad([inner[i], inner[n-1-i], inner[n-2-i], inner[i+1]]) for i in range(n // 2 - 1)] if part != 'Middle' else [quad(inner)]
        for i in range(2):
            node(f'Slab_{i}_{part}', patch(face, lacquer), patch(band(outer, edge_) + band(edge_, inner), gold), patch(band(back, outer), wood))


def chain(name, material_id, ratio):
    # Match the previous Canvas outline; use an actual brass tube and hanger.
    angles = [i * math.tau / 24 for i in range(24)]
    center = .25 - .515 / ratio
    rings = []
    for a in angles:
        cx, cy = .01 + .275 * math.cos(a), center + .47 / ratio * math.sin(a)
        rings.append([(cx + .075 * math.cos(a) * math.cos(t), cy + .075 / ratio * math.sin(a) * math.cos(t),
                       -.33 + .28 * math.sin(t)) for t in [i * math.tau / 8 for i in range(8)]])
    faces = []
    for i in range(len(rings)):
        nums = rings[i], rings[(i + 1) % len(rings)]
        faces.extend(quad([nums[0][j], nums[1][j], nums[1][(j + 1) % 8], nums[0][(j + 1) % 8]]) for j in range(8))
    hanger = [(-.045, .14, 0), (.065, .14, 0), (.065, .49, 0), (-.045, .49, 0)]
    back = [(x, y, -.64) for x, y, _ in hanger]
    node(name, patch(faces + [quad(hanger)] + walls(hanger, back), material_id))


def lamp_panel(name, art):
    """The back of a cubby: the painted wood takes the room's light and shadows, the painted lamp strip glows itself."""
    glow = art.convert('RGB')
    px = glow.load()
    for y in range(glow.height):
        for x in range(glow.width):
            r, g, b = px[x, y]
            k = max(0., min(1., (r - 150) / 90))
            px[x, y] = tuple(round(v * k) for v in (r, g, b))
    i = material(name, tex=texture(art.convert('RGB')), rough=1)
    G['materials'][i].update(emissiveTexture={'index': texture(glow)}, emissiveFactor=[1, 1, 1])
    return i


# They lie so close to the felt that a shadow map cannot reliably tell the two apart.
STATS = tuple(f'Stat_{i}' for i in range(4))
SHADED = ('Age', 'Cards', 'Played', 'Owner', 'Die') + STATS


def main():
    wood = material('Walnut', (.17, .062, .029, 1))
    gold = material('Brass', (.64, .31, .09, 1), metal=.65, rough=.31)
    red = material('Red wood', (.45, .029, .013, 1), rough=.39)
    paper = material('Parchment edge', (.42, .27, .12, 1), rough=.9)
    feather = material('Feather edge', (.30, .20, .11, 1), rough=.9)
    pad = material('Green felt', (.04, .13, .077, 1), rough=1)
    wall = material('Painted wall', tex=texture(image('room', 896, opaque=True)), rough=1, lit_texture=True, paint_light=.45)
    # Extend only the edge UVs beyond 0..1 (clamp), without shifting the
    # neutral room texture. An angled camera otherwise exposes a bare strip.
    wall_quad = [(-.5, -.60, 0), (.5, -.60, 0), (.5, .60, 0), (-.5, .60, 0)]
    wall_uv = [(0, 1.10), (1, 1.10), (1, -.10), (0, -.10)]
    node('Wall', patch([quad(wall_quad, wall_uv)], wall))
    for i, ratio in enumerate((1.8, 1.8, 2.7)):
        chain(f'Chain_{i}', gold, ratio)

    # Use the actual cabinet fascia in the same direction the wood runs.
    # A cab_row shelf crop included the middle upright and the lamp spill.
    # The paint already holds its own light: a second lamp on top bleached it, and a gloss laid a grey veil over it.
    def cabinet_face(name, crop, cap=704, tone=1):
        return material(name, tex=texture(image('cab_frame', cap, crop=crop, opaque=True)), color=(.60*tone, .48*tone, .38*tone, 1), rough=1)

    post = cabinet_face('Cabinet upright — walnut', (202, 114, 218, 1101))
    cornice = cabinet_face('Cabinet crown — walnut', (26, 40, 1064, 99), tone=.8)
    plinth = cabinet_face('Cabinet plinth — walnut', (23, 1117, 1062, 1157))
    rail = cabinet_face('Cabinet shelf front — walnut', (240, 352, 522, 369), 320)
    with Image.open(ART / 'cab_row.webp') as source:
        panel = lamp_panel('Cabinet back', home_cubby_lamp.painted_cubby_panel(source))
    # The narrow side cubbies have their own painting: the middle panel squeezed to half its width turned the
    # thin lamp into an orange slab over "Любимые" and "Частые".
    side_panel = lamp_panel('Side cubby back', image('cab_frame', 384, crop=(80, 100, 199, 330), opaque=True))
    niche = material('Cubby walls — walnut', (.105, .034, .014, 1), rough=1)
    back = [(x*.94, y*.90, -1) for x, y, _ in SQUARE]
    node('Cubby', patch([quad(back)], panel), patch(walls(SQUARE, back), niche))
    node('SideCubbyPrototype', patch([quad(back)], side_panel), patch(walls(SQUARE, back), niche))
    block('Beam', rail, wood)
    # Depth only (HomeMeshes turns its colour off): rows sliding past the crown or the plinth end there.
    node('Mask', patch([quad(SQUARE)], material('Shelf window mask', (0, 0, 0, 1), flat=True)))
    block('PostPrototype', post, wood, mesh_only=True)
    block('CornicePrototype', cornice, wood, mesh_only=True)
    block('PlinthPrototype', plinth, wood, mesh_only=True)

    # Rectify the source trapezoid so the board's perspective is provided
    # by the mesh, not doubled by a baked perspective on the felt.
    source = Image.open(ART / 'table_cut.webp').convert('RGB')

    def table_crop(name, crop, cap=600):
        return material(name, tex=texture(image('table_cut', cap, crop=crop, opaque=True)), rough=.5)

    felt = source.transform((576, 180), Image.Transform.QUAD,
                           (284,40, 69,348, 1602,348, 1391,40), Image.Resampling.BICUBIC)
    # Preserve the warm pool from the supplied PWA felt. The geometry still
    # receives live light in the trim and sides; avoid neutralizing baked art.
    felt_mat = material('PWA table felt', tex=texture(felt), rough=1)
    edge_mat = table_crop('PWA table edge', (103, 352, 1569, 393), 640)
    apron_mat = table_crop('PWA table apron', (103, 393, 1569, 521), 640)

    # y=-.22 at the player-facing edge, +.5 at the rear. Four independent
    # modeled edge strips keep their depth and do not cover the playing area.
    near_y, far_y, apron_y = -.175, .455, -.42
    outer = [(-.50, near_y, 0), (.50, near_y, 0), (.365, far_y, -1), (-.365, far_y, -1)]
    inner = [(-.469, near_y+.055, -.075), (.469, near_y+.055, -.075),
             (.345, far_y-.036, -.951), (-.345, far_y-.036, -.951)]
    border = [quad([outer[i], outer[(i+1)%4], inner[(i+1)%4], inner[i]])
              for i in range(4)]
    front = [(-.50, apron_y, 0), (.50, apron_y, 0), outer[1], outer[0]]
    node('Table', patch([quad(inner)], felt_mat), patch(border, edge_mat),
         patch([quad(front)], apron_mat),
         patch([quad([front[0], outer[0], outer[3], (-.365, far_y-.15, -1)]),
                quad([outer[1], front[1], (.365, far_y-.15, -1), outer[2]])], wood))

    for name, art, side in [
        ('Plaque','plaque',wood), ('Medal','medal',gold),
        ('Drawer','drawer',wood),
        ('RoundButton','roundbtn',gold), ('FindButton','redbtn',red),
        ('Nameplate','nameplate',wood), ('Note','note',paper), ('Pin','pin',gold), ('Quill','quill',feather),
    ]:
        object_(name, art, side)
    signs()
    drawer_box()
    open_box()
    slab(gold, material('Dark lacquer', (.030, .011, .0036, 1), rough=.45), wood)
    # Darkens the shelves behind an opened game; the app sets how much.
    node('Veil', patch([quad(SQUARE)], material('Dusk over the shelves', (.003, .0015, .0006, 1), flat=True, blend=True)))
    age(wood)
    cards()
    medals()
    weight()
    hourglass()
    die()
    meeple()

    # The visible handle is the existing PWA rounded brass edge, not a new button or nameplate.
    mask = Image.new('L', (64, 192))
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, 86, 191), radius=24, fill=255)
    face = Image.new('RGBA', mask.size)
    colors = [(0,(110,68,20)), (.18,(185,133,47)), (.42,(243,213,138)), (.62,(215,164,70)), (1,(142,94,28))]
    pix = face.load()
    for x in range(64):
        t = x / 63
        lo, hi = next((a,b) for a,b in zip(colors,colors[1:]) if t <= b[0])
        u = (t-lo[0]) / (hi[0]-lo[0])
        rgb = [round(a+(b-a)*u) for a,b in zip(lo[1],hi[1])]
        for y in range(192):
            pix[x,y] = (*rgb, mask.getpixel((x,y)))
    outline = edge(face)
    edge_back = [(x*.95, y*.99, -1) for x, y, _ in outline]
    case_face = material('Brass case edge', tex=texture(face), cutout=True, rough=.45)
    node('CaseEdge', patch([quad(SQUARE)], case_face), patch(walls(outline, edge_back), gold))

    # Retain both original positions from RoomChrome. These two heads are
    # meshes instead of stationary Compose gradients when Filament is visible.
    rivet = Image.new('RGB', (48, 48))
    shades = [(255,241,196), (184,134,58), (92,58,16)]
    for y in range(48):
        for x in range(48):
            t = min(1, math.hypot(x - 23.5, y - 23.5) / 23.5) * 2
            j = min(1, int(t))
            f = t - j
            rivet.putpixel((x, y), tuple(round(a + (b - a)*f) for a,b in zip(shades[j],shades[j+1])))
    rivet_face = material('Painted brass rivet', tex=texture(rivet), rough=.45)
    segments = 24
    rings = [[(.5*r*math.cos(i*math.tau/segments), .5*r*math.sin(i*math.tau/segments), z)
              for i in range(segments)] for r, z in ((.4,.185),(.70,.13),(1,0))]
    triangles = []
    for i in range(segments):
        j = (i+1) % segments
        triangles.append(((0,0,.2), rings[0][i], rings[0][j]))
        for inner, outer in zip(rings, rings[1:]):
            triangles.extend(((inner[i], outer[i], outer[j]), (inner[i], outer[j], inner[j])))
        triangles.append(((0,0,0), rings[-1][j], rings[-1][i]))
    rivet_mesh = weight_mesh(triangles, rivet_face, lambda v: (v[0]+.5, .5-v[1]))
    for i in range(2):
        node(f'CaseRivet_{i}', rivet_mesh)

    base = texture(Image.new('RGB',(4,4),(103,62,29)))
    # The front carries the finish from #112 and takes the room's light and shadows on top of it.
    spine = material('SpinePrototypeFront', tex=base, rough=.95)
    block('SpinePrototype', spine, wood, .99)
    side_front = material('SidePrototypeFront', tex=base, rough=.85)
    card_side = material('Matte cardboard sides', (.23, .125, .061, 1), rough=.82)
    seam = material('Shadow between lid and box', (.044, .022, .011, 1), rough=.9)

    def side_ring(scale, depth):
        return [(x * scale, y * scale, depth) for x, y, _ in SQUARE]

    rim = side_ring(1, -.29)
    mouth = side_ring(.982, -.305)
    body = side_ring(.982, -.35)
    back = side_ring(.977, -1)
    node('SidePrototype', patch([quad(SQUARE)], side_front),
         patch(walls(SQUARE, rim) + walls(rim, mouth) + walls(body, back) + [quad(back[::-1])], card_side),
         patch(walls(mouth, body), seam))
    label = material('Crisp text decal', tex=texture(Image.new('RGBA',(4,4),(0,0,0,0))),
                     blend=True, rough=.6)
    node('LabelPrototype', patch([quad(SQUARE)], label))
    # Words and glyphs written on the things (HomePrint.kt): exactly the colours they were drawn in.
    node('PrintPrototype', patch([quad(SQUARE)], material('Lettering', tex=texture(Image.new('RGBA', (4, 4), (0, 0, 0, 0))),
                                                          flat=True, blend=True)))

    for prototype, prefix, count, unique in [
        ('Cubby', 'Cubby', 18, False), ('Beam', 'Beam', 20, False), ('Mask', 'Mask', 2, False),
        ('Medal', 'Medal', 3, False), ('RoundButton', 'RoundButton', 5, False),
        ('SpinePrototype', 'Spine', 52, True), ('SidePrototype', 'Side', 8, True),
        ('LabelPrototype', 'Label', 60, True), ('PrintPrototype', 'Print', 40, True),
    ]:
        proto = next(n for n in G['nodes'] if n['name'] == prototype)
        for i in range(count):
            name = f'{prefix}_{i}'
            mid = proto['mesh']
            if prefix == 'Beam':
                variant = ('PostPrototype' if i < 5 else 'CornicePrototype' if i == 5
                           else 'PlinthPrototype' if i == 6 else 'Beam')
                mid = next(index for index, mesh in enumerate(G['meshes']) if mesh['name'] == variant)
            if prefix == 'Cubby' and i < 8:
                mid = next(index for index, mesh in enumerate(G['meshes']) if mesh['name'] == 'SideCubbyPrototype')
            if unique:
                source = G['meshes'][mid]['primitives']
                mat = dict(G['materials'][source[0]['material']])
                mat['name'] = name+'Front'
                unique_id = add('materials', **mat)
                mid = add('meshes', name=name,
                          primitives=[dict(source[0], material=unique_id), *source[1:]])
            G['scenes'][0]['nodes'].append(add('nodes', name=name, mesh=mid))

    # Shadow-only twins (HomeShades moves them towards the lamp): the same geometry in a material of their own,
    # because the app turns its colour and depth off.
    shade = material('Shadow only', (0, 0, 0, 1), flat=True)
    for name in SHADED:
        solid = next(n for n in G['nodes'] if n['name'] == name)
        parts = [dict(part, material=shade) for part in G['meshes'][solid['mesh']]['primitives']]
        node('Shade_' + name, *parts)

    G['buffers'] = [{'byteLength': len(DATA)}]
    doc = json.dumps(G, separators=(',', ':')).encode()
    doc += b' ' * (-len(doc) % 4)
    DATA.extend(b'\0' * (-len(DATA) % 4))
    OUT.write_bytes(struct.pack('<III', 0x46546c67, 2, 28 + len(doc) + len(DATA)) +
                    struct.pack('<I4s',len(doc),b'JSON') + doc +
                    struct.pack('<I4s',len(DATA),b'BIN\0') + DATA)
    print(f'{len(G["nodes"])} unit meshes, {OUT.stat().st_size:,} bytes')


if __name__ == '__main__':
    main()
