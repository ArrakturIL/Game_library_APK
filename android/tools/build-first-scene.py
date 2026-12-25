#!/usr/bin/env python3
"""Builds the table of "Кто ходит первым?": android/app/src/main/assets/scene/first_room.glb.

A felt, ten wooden meeples with the glowing rings under them and the first player's token. One unit is a hundredth of
the design's dp ×100: a meeple is .98 high, the ring 1.01 across, the token .80, as in the drawn screen it replaces.
Y up, the felt at y = 0. Nodes used by the app: Felt, Meeple_0…9, Ring_0…9, Token.

Run from the repo root: python3 android/tools/build-first-scene.py  (FIRST_GLB=path writes elsewhere)
"""
import importlib.util
import os
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter
from shapely.geometry import Point, Polygon
from shapely.ops import unary_union

import case_items as items
from case_shapes import SCALE, solid, world

HERE = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location('case_scene', HERE / 'build-case-scene.py')
case = importlib.util.module_from_spec(spec)
spec.loader.exec_module(case)
OUT = os.environ.get('FIRST_GLB', str(HERE.parent / 'app/src/main/assets/scene/first_room.glb'))
COUNT = 10
MEEPLE_HIGH, MEEPLE_THICK = .98, .31
TOKEN = (88, 107, 436, 455)


def meeple_line():
    """The classic figure, both halves alike, its feet on y = 0; pixels, 476 high."""
    half = [(0, -330), (52, -345), (112, -334), (166, -306), (200, -268), (206, -236), (190, -212), (150, -204), (98, -196),
            (188, -26), (186, 0), (74, 0), (0, -128)]
    body = Polygon(half + [(-x, y) for x, y in half[::-1]]).buffer(0)
    shape = unary_union([body, Point(0, -400).buffer(76, 32)])
    # Turned corners outside, small fillets inside, as a milled piece of wood has them.
    shape = shape.buffer(-9, 12).buffer(9, 12).buffer(11, 12).buffer(-11, 12).simplify(.5)
    return list(shape.exterior.coords)[:-1]


def meeple():
    line = [(x + 450, y + 558.5) for x, y in meeple_line()]
    thick = MEEPLE_THICK / MEEPLE_HIGH * 476 * SCALE
    uv = lambda x, y: ((x - 450) / 480 + .5, (y - 558.5) / 480 + 1)
    parts = []
    for back in (False, True):
        top, side = solid(line, 0, thick / 2, 15, steps=4, top_uv=uv, side_uv=lambda run, h: (run / 480, .5 + h / SCALE / 480))
        for mesh in (top, side):
            # Lying on its back → standing: the page's up becomes Y, the height becomes the way to the viewer.
            turn = -1 if back else 1
            k = MEEPLE_HIGH / (476 * SCALE)
            mesh.pos = [(x * k, -z * k, y * k * turn) for x, y, z in mesh.pos]
            mesh.nrm = [(x, -z, y * turn) for x, y, z in mesh.nrm]
            parts.append((mesh, 'wood'))
    return parts


def maple():
    """Pale maple with wavy growth lines, as on the painted meeple; the player's colour is laid over it."""
    n = 512
    rng = np.random.default_rng(7)

    def cloud(cells, x=1, y=1):
        small = Image.fromarray((rng.random((cells * y, cells * x)) * 255).astype(np.uint8))
        return np.asarray(small.resize((n, n), Image.BICUBIC)).astype(float) / 255
    yy, xx = np.mgrid[0:n, 0:n] / n
    way = yy * 9 + 1.5 * cloud(3) + .55 * cloud(7) + .1 * cloud(30) + .7 * np.sin(xx * 3.1 + 1)
    edge = way % 1
    line = np.exp(-((1 - edge) / .07) ** 2) + .45 * np.clip(edge - .55, 0, 1)
    fibre = cloud(8, 1, 40) * .5 + cloud(60, 1, 6) * .5
    tone = 1 - .15 * line - .10 * (fibre - .5) - .07 * (cloud(5) - .5)
    rgb = np.stack([tone * 250, tone ** 1.25 * 238, tone ** 1.5 * 222], -1)
    return Image.fromarray(np.clip(rgb, 0, 255).astype(np.uint8))


def ring_glow():
    """A thin line of light with its glow on the felt round it."""
    n = 256
    yy, xx = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
    off = np.abs(np.hypot(xx, yy) - .78)
    a = np.clip(1.15 - off / .022, 0, 1) + .34 * np.exp(-(off / .075) ** 2) * (off < .22)
    out = np.full((n, n, 4), 255, np.uint8)
    out[..., 3] = np.clip(a * 255, 0, 255)
    return Image.fromarray(out, 'RGBA')


def token(mask):
    parts = items.token(mask)
    x0, y0, x1, y1 = TOKEN
    k = .80 / (348 * SCALE)
    mid = world(262, 281)
    for mesh, _ in parts:
        mesh.pos = [tuple((np.array(p) - mid - (0, items.FLOOR, 0)) * k) for p in mesh.pos]
        mesh.uv = [((u * 900 - x0) / (x1 - x0), (v * 1117 - y0) / (y1 - y0)) for u, v in mesh.uv]
    return parts


def main():
    b = case.B()
    b.g.samplers.append(case.G.Sampler(magFilter=9729, minFilter=9987, wrapS=33071, wrapT=33071))
    art = case.img('case.webp')
    face = case.flat(art).crop(TOKEN).resize((512, 512), Image.LANCZOS).filter(ImageFilter.UnsharpMask(1.5, 60, 2))
    t_wood, t_token = b.texture(maple(), 'JPEG'), b.texture(face, 'JPEG')
    t_felt = b.texture(case.img('felt.webp').convert('RGB'), 'JPEG')
    glow = ring_glow()
    b.g.textures.append(case.G.Texture(source=b.g.textures[b.texture(glow)].source, sampler=1))
    t_ring = len(b.g.textures) - 1

    felt = b.material(color=(.62, .95, .74, 1), tex=t_felt, rough=1., name='Felt')
    p, n, uv, idx = case.plane(40, 40, 40 / 9.2, 40 / 9.2)
    b.node('Felt', b.mesh(np.stack([p[:, 0], p[:, 2], -p[:, 1]], 1), np.tile([0, 1, 0], (4, 1)), uv, idx, felt))
    shape = case.merged(meeple())['wood']
    lying = np.stack([p[:, 0], p[:, 2], -p[:, 1]], 1) / 40
    for i in range(COUNT):
        wood = b.material(tex=t_wood, rough=.42, name=f'Wood_{i}')
        b.node(f'Meeple_{i}', b.mesh(*shape, wood))
        light = b.material(tex=t_ring, unlit=True, blend=True, name=f'Ring_{i}')
        b.node(f'Ring_{i}', b.mesh(lying * 1.3, np.tile([0, 1, 0], (4, 1)), uv / uv.max(), idx, light))
    kinds = dict(art=b.material(tex=t_token, rough=.4, name='Token wood'), brass=b.material(tex=t_token, rough=.32, metal=.6, name='Token brass'))
    case.thing(b, kinds, 'Token', token(items.brass_mask(art)), None)
    b.save(OUT)
    print('wrote', OUT, os.path.getsize(OUT) // 1024, 'KB')


if __name__ == '__main__':
    main()
