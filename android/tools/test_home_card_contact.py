"""Keep the local contact patch separate from the painted card faces."""
import io
import json
from pathlib import Path
import struct
import unittest

from PIL import Image

import home_cards_mesh as cards

ROOT = Path(__file__).resolve().parents[1]


class CardContactTest(unittest.TestCase):
    def test_card_stock_matches_the_seating_and_stacks_without_air(self):
        kotlin = (ROOT / 'app/src/main/java/app/nastolki/prototype/feature/room/home3d/HomeWeightPlacement.kt').read_text()
        self.assertIn(f"HOME_CARD_STOCK = {cards.THICKNESS:g}f / 324f", kotlin)
        self.assertGreaterEqual(cards.THICKNESS / 324 * 32, 1.0)
        self.assertAlmostEqual(cards.DEPTH_STEP / .87, cards.THICKNESS / 324)
        for i in range(3):
            fronts, sides = cards.surface(i)
            self.assertTrue(fronts and sides)
            # Paint stays on the same X/Y outline; only stock and layered Z may change.
            x, y = cards.outline(cards.BORDERS[i])[0]
            (xx, yy, z), *rest = fronts[0][0][2:]
            self.assertAlmostEqual(xx, (x - 21) / 369 - .5)
            self.assertAlmostEqual(yy, .5 - (y - 34) / 324)
            self.assertAlmostEqual(z, -.97 + .87 * (y - 34) / 324 + i * cards.DEPTH_STEP)

    def test_card_patch_contains_only_soft_occlusion(self):
        glb = (ROOT / 'app/src/main/assets/scene/home_room.glb').read_bytes()
        n = struct.unpack_from('<I', glb, 12)[0]
        scene, buf = json.loads(glb[20:20+n]), glb[28+n:]
        patch = next((n for n in scene['nodes'] if n['name'] == 'CardsContact'), None)
        self.assertIsNotNone(patch, 'missing felt contact mesh')
        (primitive,) = scene['meshes'][patch['mesh']]['primitives']
        material = scene['materials'][primitive['material']]
        self.assertEqual(material['alphaMode'], 'BLEND')
        self.assertIn('KHR_materials_unlit', material['extensions'])
        tex = scene['textures'][material['pbrMetallicRoughness']['baseColorTexture']['index']]
        view = scene['bufferViews'][scene['images'][tex['source']]['bufferView']]
        start = view.get('byteOffset', 0)
        image = Image.open(io.BytesIO(buf[start:start+view['byteLength']])).convert('RGBA')
        self.assertEqual(image.convert('RGB').getbbox(), None)
        alpha = image.getchannel('A')
        self.assertEqual(alpha.getextrema()[0], 0)
        self.assertGreaterEqual(alpha.getextrema()[1], 42)
        self.assertLessEqual(alpha.getextrema()[1], 166)
        self.assertGreater(alpha.getpixel((image.width//2,image.height//2)), 40)
        self.assertGreater(sum(1 for count in alpha.histogram() if count), 12, 'contact should feather into the felt')
        self.assertEqual([alpha.getpixel(pt) for pt in ((0,0),(0,image.height-1),(image.width-1,0),(image.width-1,image.height-1))], [0]*4)


if __name__ == '__main__':
    unittest.main()
