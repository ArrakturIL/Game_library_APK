"""Structural checks for the 3D tabletop's directional shadow overlay."""
import json
from pathlib import Path
import struct
import unittest

GLB = Path(__file__).resolve().parents[1] / 'app/src/main/assets/scene/home_room.glb'


class FeltShadowTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        raw = GLB.read_bytes()
        n = struct.unpack_from('<I', raw, 12)[0]
        cls.scene = json.loads(raw[20:20+n])
        cls.buff = raw[28+n:]
        table = next(n for n in cls.scene['nodes'] if n['name'] == 'Table')
        cls.parts = cls.scene['meshes'][table['mesh']]['primitives']

    def positions(self, index):
        acc = self.scene['accessors'][self.parts[index]['attributes']['POSITION']]
        view = self.scene['bufferViews'][acc['bufferView']]
        return list(struct.iter_unpack('<3f', self.buff[
            view.get('byteOffset', 0):view.get('byteOffset', 0) + view['byteLength']
        ]))

    def test_felt_stays_original_and_shadow_is_inset(self):
        self.assertEqual(5, len(self.parts))
        felt = self.scene['materials'][self.parts[0]['material']]
        self.assertEqual('PWA table felt', felt['name'])
        self.assertIn('baseColorTexture', felt['pbrMetallicRoughness'])
        surface, receiver = self.positions(0), self.positions(4)
        self.assertEqual(4, len(receiver))
        for vertex, shadow_vertex in zip(surface, receiver):
            self.assertLess(abs(shadow_vertex[0]), abs(vertex[0]))
            self.assertLess(abs(shadow_vertex[1] - vertex[1]), .009)
            self.assertLess(abs(shadow_vertex[2] - vertex[2]), .009)

    def test_glb_fallback_has_no_visible_receiver_color(self):
        placeholder = self.scene['materials'][self.parts[4]['material']]
        self.assertEqual('BLEND', placeholder['alphaMode'])
        self.assertEqual([0, 0, 0, 0], placeholder['pbrMetallicRoughness']['baseColorFactor'])


if __name__ == '__main__':
    unittest.main()
