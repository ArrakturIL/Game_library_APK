"""Check that the painted drawer is a complete, UV-mapped relief mesh."""
import json
from pathlib import Path
import struct
import unittest

from home_drawer_relief import section

ASSET = Path(__file__).resolve().parents[1] / 'app/src/main/assets/scene/home_room.glb'


class DrawerReliefTest(unittest.TestCase):
    def test_brass_contour_is_raised_and_inside_stays_neutral(self):
        metal = (246, 185, 55)
        walnut = (63, 28, 14)
        self.assertGreater(section(.551, .783, metal), .1)
        self.assertGreater(section(.035, .5, walnut), .12)
        self.assertEqual(section(.5, .34, walnut), 0.)
        self.assertEqual(section(0., .5, walnut), 0.)

    def test_glb_facade_has_texture_normals_and_complete_index_buffer(self):
        raw = ASSET.read_bytes()
        n = struct.unpack_from('<I', raw, 12)[0]
        scene = json.loads(raw[20:20+n])
        mesh = next(n['mesh'] for n in scene['nodes'] if n.get('name') == 'Drawer')
        front, sides = scene['meshes'][mesh]['primitives']
        self.assertNotEqual(front['material'], sides['material'])
        mat = scene['materials'][front['material']]
        self.assertIn('baseColorTexture', mat['pbrMetallicRoughness'])
        self.assertEqual(mat['alphaMode'], 'MASK')
        attrs = front['attributes']
        self.assertEqual(set(attrs), {'POSITION', 'NORMAL', 'TEXCOORD_0'})
        p = scene['accessors'][attrs['POSITION']]
        self.assertEqual(p['count'], 113*85)
        self.assertGreater(p['max'][2], .12)
        self.assertEqual(p['min'][:2], [-.5, -.5])
        self.assertEqual(p['max'][:2], [.5, .5])
        self.assertEqual(scene['accessors'][front['indices']]['count'], 112*84*6)


if __name__ == '__main__':
    unittest.main()
