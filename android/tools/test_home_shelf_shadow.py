"""The cabinet has a separate directional shadow catcher, not a repainted back."""
import json
from pathlib import Path
import struct
import unittest

GLB = Path(__file__).resolve().parents[1] / 'app/src/main/assets/scene/home_room.glb'


class ShelfShadowTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        raw = GLB.read_bytes()
        size = struct.unpack_from('<I', raw, 12)[0]
        cls.scene = json.loads(raw[20:20+size])

    def test_every_cubby_keeps_its_texture_and_has_a_transparent_inset_receiver(self):
        scene = self.scene
        nodes = [n for n in scene['nodes'] if n['name'].startswith('Cubby_')]
        self.assertEqual(18, len(nodes))
        for node in nodes:
            with self.subTest(node=node['name']):
                parts = scene['meshes'][node['mesh']]['primitives']
                self.assertEqual(3, len(parts))
                back, _, shadow = parts
                backdrop = scene['materials'][back['material']]
                side = int(node['name'].split('_')[1]) < 8
                self.assertEqual('Side cubby back' if side else 'Cabinet back', backdrop['name'])
                self.assertIn('baseColorTexture', backdrop['pbrMetallicRoughness'])
                self.assertIn('KHR_materials_unlit', backdrop['extensions'])
                placeholder = scene['materials'][shadow['material']]
                self.assertEqual('BLEND', placeholder['alphaMode'])
                self.assertEqual([0, 0, 0, 0], placeholder['pbrMetallicRoughness']['baseColorFactor'])
                old = scene['accessors'][back['attributes']['POSITION']]
                new = scene['accessors'][shadow['attributes']['POSITION']]
                self.assertEqual(4, new['count'])
                for axis in range(2):
                    self.assertLess(old['min'][axis], new['min'][axis])
                    self.assertGreater(old['max'][axis], new['max'][axis])
                self.assertAlmostEqual(new['min'][2], new['max'][2])
                self.assertGreater(new['min'][2], old['max'][2])
                self.assertLess(new['max'][2] - old['max'][2], .01)


if __name__ == '__main__':
    unittest.main()
