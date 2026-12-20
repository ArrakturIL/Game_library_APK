#!/usr/bin/env python3
"""Check closed brass, sand and glass geometry in the packaged GLB."""
from collections import Counter
import json
from pathlib import Path
import struct

path = Path(__file__).resolve().parents[1] / 'app/src/main/assets/scene/home_room.glb'
raw = path.read_bytes()
size, kind = struct.unpack_from('<I4s', raw, 12)
assert kind == b'JSON'
doc = json.loads(raw[20:20 + size])
data = raw[28 + size:]
node = next(n for n in doc['nodes'] if n['name'] == 'Hourglass')
parts = doc['meshes'][node['mesh']]['primitives']


def access(index, fmt):
    a = doc['accessors'][index]
    start = doc['bufferViews'][a['bufferView']].get('byteOffset', 0) + a.get('byteOffset', 0)
    unit = struct.Struct(fmt)
    return list(unit.iter_unpack(data[start:start + a['count'] * unit.size]))


assert len(parts) == 3, 'expected separate brass, sand and glass'
for part, opacity, expected in zip(parts, ['OPAQUE', 'OPAQUE', 'BLEND'], [20, 6, 2]):
    assert doc['materials'][part['material']].get('alphaMode', 'OPAQUE') == opacity
    verts = access(part['attributes']['POSITION'], '<fff')
    indices = [i for i, in access(part['indices'], '<H')]
    assert max(v[2] for v in verts) - min(v[2] for v in verts) > .30
    edges = Counter()
    for a, b, c in zip(indices[::3], indices[1::3], indices[2::3]):
        assert len({a, b, c}) == 3
        edges.update(tuple(sorted(e)) for e in ((a, b), (b, c), (c, a)))
    assert all(count == 2 for count in edges.values())
    assert len(verts) - len(edges) + len(indices) // 3 == expected
print('Hourglass: closed brass supports, two sand volumes and a transparent vessel')
