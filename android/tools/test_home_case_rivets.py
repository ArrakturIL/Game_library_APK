"""Read the generated brass fasteners, not only position constants."""
from collections import Counter
from pathlib import Path
import json
import struct
import unittest


class CaseRivetsTest(unittest.TestCase):
    def test_two_closed_caps(self):
        raw = (Path(__file__).resolve().parents[1] / 'app/src/main/assets/scene/home_room.glb').read_bytes()
        n = struct.unpack_from('<I', raw, 12)[0]
        doc = json.loads(raw[20:20+n])
        binary = raw[28+n:]

        def read(index, fmt):
            acc = doc['accessors'][index]
            view = doc['bufferViews'][acc['bufferView']]
            start = view.get('byteOffset', 0) + acc.get('byteOffset', 0)
            return list(struct.iter_unpack(fmt, binary[start:start+acc['count']*struct.calcsize(fmt)]))

        fasteners = [node for node in doc['nodes'] if node['name'].startswith('CaseRivet_')]
        self.assertEqual([n['name'] for n in fasteners], ['CaseRivet_0', 'CaseRivet_1'])
        for node in fasteners:
            (part,) = doc['meshes'][node['mesh']]['primitives']
            points = [tuple(round(k, 5) for k in v) for v in read(part['attributes']['POSITION'], '<fff')]
            indices = [v[0] for v in read(part['indices'], '<H')]
            triangles = [(points[a], points[b], points[c])
                         for a,b,c in zip(indices[::3], indices[1::3], indices[2::3])]
            self.assertTrue(all(len(set(triangle)) == 3 for triangle in triangles))
            edges = Counter(tuple(sorted((a,b))) for x,y,z in triangles for a,b in ((x,y),(y,z),(z,x)))
            self.assertTrue(all(neighbours == 2 for neighbours in edges.values()))
            self.assertIn((0, 0, .2), points)


if __name__ == '__main__':
    unittest.main()
