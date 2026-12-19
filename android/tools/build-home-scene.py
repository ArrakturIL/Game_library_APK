#!/usr/bin/env python3
"""Build the Filament unit-mesh library from the existing PWA palette and art.

Every node has a centred XY footprint of one unit with the front at Z=0.
The runtime places objects independently (width, height, depth). No scene
layout, labels or game-specific data are baked into this file.

Run: python3 android/tools/build-home-scene.py  (Pillow)
"""
import io
import json
import math
import struct
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
ART = ROOT / 'src/assets/scene'
OUT = ROOT / 'android/app/src/main/assets/scene/home_room.glb'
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
             cutout=False, blend=False, metal=0, rough=.72, lit_texture=False, metal_map=None):
    pbr = dict(baseColorFactor=color, metallicFactor=metal, roughnessFactor=rough)
    if tex is not None:
        pbr['baseColorTexture'] = {'index': tex}
    if metal_map is not None:
        pbr['metallicRoughnessTexture'] = {'index': metal_map}
    kw = dict(name=name, pbrMetallicRoughness=pbr, doubleSided=True)
    if normal is not None:
        kw['normalTexture'] = {'index': normal}
    if lit_texture and tex is not None:
        kw.update(emissiveTexture={'index': tex}, emissiveFactor=[.53, .53, .53])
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


def block(name, face, side, backscale=1):
    back = [(x*backscale, y*backscale, -1) for x, y, _ in SQUARE]
    node(name, patch([quad(SQUARE)], face),
         patch(walls(SQUARE, back)+[quad(back[::-1])], side))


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
    im = image(art, cap=200, trim=True)
    front = edge(im)
    back = [(x*inset, y*inset, -1) for x, y, _ in front]
    f = material(name+'Face', tex=texture(im), flat=True, cutout=True)
    node(name, patch([quad(SQUARE)], f), patch(walls(front, back), side))


def main():
    wood = material('Walnut', (.17, .062, .029, 1))
    gold = material('Brass', (.64, .31, .09, 1), metal=.65, rough=.31)
    red = material('Red wood', (.45, .029, .013, 1), rough=.39)
    cream = material('Ivory', (.81, .63, .41, 1), rough=.42)
    pad = material('Green felt', (.04, .13, .077, 1), rough=1)
    wall = material('Painted wall', tex=texture(image('room', 896, opaque=True)), flat=True)
    node('Wall', patch([quad(SQUARE)], wall))

    row = Image.open(ART / 'cab_row.webp').convert('RGBA')
    w, h = row.size
    source = row.crop((round(.08*w), round(.18*h), round(.44*w), round(.75*h))).convert('RGB')
    panel = material('Cabinet back', tex=texture(source), flat=True)
    rail = material('Carved beam', tex=texture(image('cab_row', 300,
                    crop=(35, 221, 610, 240), opaque=True)), flat=True)
    back = [(x*.94, y*.90, -1) for x, y, _ in SQUARE]
    node('Cubby', patch([quad(back)], panel), patch(walls(SQUARE, back), wood))
    block('Beam', rail, wood)

    # Working surface slopes towards the viewer, with a separate wooden apron.
    front = [(-.5, -.5, 0), (.5, -.5, 0), (.5, -.25, 0), (-.5, -.25, 0)]
    top = [front[3], front[2], (.44, .5, -1), (-.44, .5, -1)]
    ta = material('Felt face', (.38, .38, .38, 1), tex=texture(image('felt', 384, opaque=True)), rough=.94, lit_texture=True)
    node('Table', patch([quad(top)], ta), patch([quad(front)], rail),
         patch([quad([front[0], front[3], top[3], (-.44, .26, -1)]),
                quad([front[2], front[1], (.44, .26, -1), top[2]])], wood))

    for name, art, side in [
        ('Plaque','plaque',wood), ('Medal','medal',gold),
        ('Drawer','drawer',wood),
        ('RoundButton','roundbtn',gold), ('FindButton','redbtn',red),
        ('Meeple','meeple',red), ('Hourglass','hourglass',gold),
        ('Weight','weight',wood), ('Age','tile',wood), ('Cards','cards',gold),
        ('Played','medal',gold), ('Owner','medal',gold), ('Die','die',cream),
    ]:
        object_(name, art, side)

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
    case_face = material('Brass case edge', tex=texture(face), flat=True, cutout=True)
    node('CaseEdge', patch([quad(SQUARE)], case_face), patch(walls(outline, edge_back), gold))

    base = texture(Image.new('RGB',(4,4),(103,62,29)))
    normal = texture(Image.new('RGB',(4,4),(128,128,255)))
    metal_mask = texture(Image.new('RGB', (4, 4), (255, 205, 0)))
    for name in ('SpinePrototype', 'SidePrototype'):
        front = material(name+'Front', tex=base, normal=normal, metal=1, rough=1, metal_map=metal_mask)
        block(name, front, wood, .99)
    label = material('Crisp text decal', tex=texture(Image.new('RGBA',(4,4),(0,0,0,0))),
                     flat=True, blend=True)
    node('LabelPrototype', patch([quad(SQUARE)], label))

    for prototype, prefix, count, unique in [
        ('Cubby', 'Cubby', 16, False), ('Beam', 'Beam', 16, False),
        ('Medal', 'Medal', 3, False), ('RoundButton', 'RoundButton', 3, False),
        ('SpinePrototype', 'Spine', 52, True), ('SidePrototype', 'Side', 8, True),
        ('LabelPrototype', 'Label', 60, True),
    ]:
        proto = next(n for n in G['nodes'] if n['name'] == prototype)
        for i in range(count):
            name = f'{prefix}_{i}'
            mid = proto['mesh']
            if unique:
                source = G['meshes'][mid]['primitives']
                mat = dict(G['materials'][source[0]['material']])
                mat['name'] = name+'Front'
                unique_id = add('materials', **mat)
                mid = add('meshes', name=name,
                          primitives=[dict(source[0], material=unique_id), *source[1:]])
            G['scenes'][0]['nodes'].append(add('nodes', name=name, mesh=mid))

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
