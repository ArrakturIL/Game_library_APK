"""The four low props need localized felt contact, not a change to their artwork."""
import json
from pathlib import Path
import struct
import unittest


class LowContactTest(unittest.TestCase):
    def test_all_low_contacts_are_transparent_separate_meshes(self):
        raw = (Path(__file__).resolve().parents[1] / 'app/src/main/assets/scene/home_room.glb').read_bytes()
        n = struct.unpack_from('<I', raw, 12)[0]
        scene = json.loads(raw[20:20+n])
        nodes = {node['name']: node for node in scene['nodes']}
        for prop in ('Age', 'Played', 'Owner', 'Die'):
            with self.subTest(prop=prop):
                self.assertIn(prop + 'Contact', nodes)
                (primitive,) = scene['meshes'][nodes[prop+'Contact']['mesh']]['primitives']
                material = scene['materials'][primitive['material']]
                self.assertEqual(material['alphaMode'], 'BLEND')
                self.assertIn('KHR_materials_unlit', material['extensions'])
                self.assertNotEqual(nodes[prop]['mesh'], nodes[prop+'Contact']['mesh'])


if __name__ == '__main__':
    unittest.main()
