"""Paint and paper should stay distinct even at phone scale."""
import json
from pathlib import Path
import struct
import re
import unittest

GLB = Path(__file__).resolve().parents[1] / 'app/src/main/assets/scene/home_room.glb'


class CardStockMaterialTest(unittest.TestCase):
    def test_edges_use_matte_neutral_paper_not_gold_ink(self):
        glb = GLB.read_bytes()
        size = struct.unpack_from('<I', glb, 12)[0]
        scene = json.loads(glb[20:20+size])
        node = next(n for n in scene['nodes'] if n['name'] == 'Cards')
        primitives = scene['meshes'][node['mesh']]['primitives']
        self.assertEqual(len(primitives), 6)
        paint, paper = ([scene['materials'][p['material']]['pbrMetallicRoughness']
                         for p in primitives[offset::2]] for offset in (0, 1))
        self.assertEqual(paper, [paper[0]] * 3)
        self.assertEqual(len({p['baseColorTexture']['index'] for p in paint}), 3)
        material = paper[0]
        self.assertNotIn('baseColorTexture', material)
        self.assertEqual(material['metallicFactor'], 0)
        r, g, b, a = material['baseColorFactor']
        self.assertEqual(a, 1)
        self.assertGreaterEqual(b / r, .60, 'gold-like saturation makes cut edges look printed')
        self.assertGreaterEqual(material['roughnessFactor'], .85)

        runtime = (GLB.parents[2] / 'java/app/nastolki/prototype/feature/room/home3d/HomeMeshes.kt').read_text()
        cards = runtime.split('if (d.node == "Cards") {', 1)[1].split('if (d.node == "Weight") {', 1)[0]
        factors = re.search(r'baseColorFactor",\s*(\.[0-9]+)f \* d.light,\s*'
                            r'(\.[0-9]+)f \* d.light,\s*(\.[0-9]+)f \* d.light', cards)
        self.assertIsNotNone(factors, 'the visible cut edge must still follow filter dimming')
        self.assertEqual([float(c) for c in factors.groups()], [r, g, b],
                         'Filament runtime must not overwrite the GLB paper with old ink')
