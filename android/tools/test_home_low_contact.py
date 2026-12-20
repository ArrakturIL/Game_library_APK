"""All table controls need localized felt contact without repainting their art."""
import json
from pathlib import Path
import struct
import unittest

from home_low_contact import each_field


class LowContactTest(unittest.TestCase):
    def test_all_low_contacts_are_transparent_separate_meshes(self):
        raw = (Path(__file__).resolve().parents[1] / 'app/src/main/assets/scene/home_room.glb').read_bytes()
        n = struct.unpack_from('<I', raw, 12)[0]
        scene = json.loads(raw[20:20+n])
        nodes = {node['name']: node for node in scene['nodes']}
        for prop in ('Age', 'Played', 'Owner', 'Die', 'Meeple', 'Hourglass', 'Weight', 'Cards'):
            with self.subTest(prop=prop):
                self.assertIn(prop + 'Contact', nodes)
                (primitive,) = scene['meshes'][nodes[prop+'Contact']['mesh']]['primitives']
                material = scene['materials'][primitive['material']]
                self.assertEqual(material['alphaMode'], 'BLEND')
                self.assertIn('KHR_materials_unlit', material['extensions'])
                self.assertNotEqual(nodes[prop]['mesh'], nodes[prop+'Contact']['mesh'])

    def test_visible_dense_center_with_clear_soft_border(self):
        for names, image in each_field():
            with self.subTest(props=names):
                mask = image.getchannel('A')
                self.assertGreaterEqual(mask.getextrema()[1], 130)
                self.assertLess(mask.getpixel((0, 0)), 10)
                self.assertGreater(len(mask.getcolors(256)), 30)


if __name__ == '__main__':
    unittest.main()
