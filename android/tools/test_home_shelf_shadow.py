"""The cabinet has no painted shadows: the back itself takes the light of the room."""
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

    def test_every_cubby_keeps_its_texture_and_receives_the_real_shadows(self):
        scene = self.scene
        nodes = [n for n in scene['nodes'] if n['name'].startswith('Cubby_')]
        self.assertEqual(18, len(nodes))
        for node in nodes:
            with self.subTest(node=node['name']):
                parts = scene['meshes'][node['mesh']]['primitives']
                self.assertEqual(2, len(parts))
                back, _ = parts
                backdrop = scene['materials'][back['material']]
                side = int(node['name'].split('_')[1]) < 8
                self.assertEqual('Side cubby back' if side else 'Cabinet back', backdrop['name'])
                self.assertIn('baseColorTexture', backdrop['pbrMetallicRoughness'])
                self.assertNotIn('extensions', backdrop, 'an unlit back cannot show a shadow')
                self.assertIn('emissiveTexture', backdrop, 'the painted lamp strip glows itself')

    def test_nothing_on_the_shelves_or_the_table_is_left_out_of_the_light(self):
        for node in self.scene['nodes']:
            if node['name'].startswith(('Mask', 'Shade_', 'Veil', 'Print')):  # never seen
                continue
            for part in self.scene['meshes'][node['mesh']]['primitives']:
                self.assertNotIn('extensions', self.scene['materials'][part['material']], node['name'])
            self.assertFalse(node['name'].endswith('Contact'), 'painted shadow under an object')


if __name__ == '__main__':
    unittest.main()
