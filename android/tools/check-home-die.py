#!/usr/bin/env python3
"""Check the atlas-mapped rounded die geometry in the packaged GLB."""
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
node = next(n for n in doc['nodes'] if n['name'] == 'Die')
parts = doc['meshes'][node['mesh']]['primitives']


def access(index, fmt):
    a = doc['accessors'][index]
    start = doc['bufferViews'][a['bufferView']].get('byteOffset', 0) + a.get('byteOffset', 0)
    unit = struct.Struct(fmt)
    return list(unit.iter_unpack(data[start:start + a['count'] * unit.size]))


assert len(parts) == 1, 'the icon needs one closed solid'
part = parts[0]
mat = doc['materials'][part['material']]
assert mat.get('alphaMode', 'OPAQUE') == 'OPAQUE'
# Adjacent UV islands must share the same positions even though the vertex indices differ.
raw_verts = access(part['attributes']['POSITION'], '<fff')
weld = {}
vert_ids = [weld.setdefault(tuple(round(v, 6) for v in xyz), len(weld)) for xyz in raw_verts]
verts = list(weld)
indices = [vert_ids[i] for i, in access(part['indices'], '<H')]
assert max(v[2] for v in verts) - min(v[2] for v in verts) > .7
edges = Counter()
volume = 0.0
for a, b, c in zip(indices[::3], indices[1::3], indices[2::3]):
    assert len({a, b, c}) == 3
    edges.update(tuple(sorted(e)) for e in ((a,b), (b,c), (c,a)))
    x,y,z = verts[a]
    u,v,w = verts[b]
    p,q,r = verts[c]
    volume += x*(v*r-w*q) + y*(w*p-u*r) + z*(u*q-v*p)
assert all(count == 2 for count in edges.values())
assert len(verts) - len(edges) + len(indices) // 3 == 2
assert volume > .2, 'closed, outward-facing and volumetric surface required'
print('Die: six rounded faces, manifold edge welds, no painted cutout')
