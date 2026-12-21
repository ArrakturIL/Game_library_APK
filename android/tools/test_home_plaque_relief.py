"""The original room plaque art is unchanged and sits on a beveled frame."""
from pathlib import Path
from io import BytesIO
import json
import struct
import unittest

from PIL import Image

BASE = Path(__file__).resolve().parents[2]


class PlaqueReliefTest(unittest.TestCase):
    def test_relief_uses_unchanged_pwa_face(self):
        raw = (BASE / 'android/app/src/main/assets/scene/home_room.glb').read_bytes()
        size = struct.unpack_from('<I', raw, 12)[0]
        doc, data = json.loads(raw[20:20+size]), raw[28+size:]
        node = next(n for n in doc['nodes'] if n['name'] == 'Plaque')
        face = doc['meshes'][node['mesh']]['primitives'][0]

        def buffer(index):
            descriptor = doc['bufferViews'][index]
            start = descriptor.get('byteOffset', 0)
            return data[start:start + descriptor['byteLength']]

        pos = doc['accessors'][face['attributes']['POSITION']]
        vertices = list(struct.iter_unpack('<fff', buffer(pos['bufferView'])))
        center = [z for x, y, z in vertices if abs(x) <= .25 and abs(y) <= .28]
        self.assertTrue(center)
        self.assertTrue(all(abs(z) < .001 for z in center))
        self.assertGreater(max(z for _, _, z in vertices), .025, 'frame has no relief')
        self.assertLess(min(z for _, _, z in vertices), -.18, 'face edge has no bevel')
        uv = doc['accessors'][face['attributes']['TEXCOORD_0']]
        pairs = struct.iter_unpack('<ff', buffer(uv['bufferView']))
        for (x, y, _), (u, v) in zip(vertices, pairs):
            self.assertAlmostEqual(u, x + .5, places=5)
            self.assertAlmostEqual(v, .5 - y, places=5)
        mat = doc['materials'][face['material']]
        tex = doc['textures'][mat['pbrMetallicRoughness']['baseColorTexture']['index']]
        rendered = Image.open(BytesIO(buffer(doc['images'][tex['source']]['bufferView']))).convert('RGBA')
        original = Image.open(BASE / 'src/assets/scene/plaque.webp').convert('RGBA')
        original = original.crop(original.getchannel('A').point(lambda n: 255 if n >= 100 else 0).getbbox())
        original.thumbnail((640, 640), Image.Resampling.LANCZOS)
        self.assertEqual(rendered.tobytes(), original.tobytes())


if __name__ == '__main__':
    unittest.main()
