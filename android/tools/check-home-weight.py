#!/usr/bin/env python3
"""Verify the shipped mesh rather than relying on the generator's source."""
from collections import Counter
from pathlib import Path
import json
import struct

path = Path(__file__).resolve().parents[1] / 'app/src/main/assets/scene/home_room.glb'
raw = path.read_bytes()
json_size, kind = struct.unpack_from('<I4s', raw, 12)
assert kind == b'JSON'
doc = json.loads(raw[20:20 + json_size])
binary = raw[28 + json_size:]
weight = next(node for node in doc['nodes'] if node['name'] == 'Weight')
parts = doc['meshes'][weight['mesh']]['primitives']


def read_accessor(idx, fmt):
    item = doc['accessors'][idx]
    view = doc['bufferViews'][item['bufferView']]
    start = view.get('byteOffset', 0) + item.get('byteOffset', 0)
    return list(struct.iter_unpack(fmt, binary[start:start + item['count'] * struct.calcsize(fmt)]))


def euler(part):
    verts = [tuple(round(x, 5) for x in v)
             for v in read_accessor(part['attributes']['POSITION'], '<fff')]
    indices = [v[0] for v in read_accessor(part['indices'], '<H')]
    triangles = [(verts[a], verts[b], verts[c])
                 for a, b, c in zip(indices[::3], indices[1::3], indices[2::3])]
    assert all(len(set(triangle)) == 3 for triangle in triangles), 'degenerate triangle'
    edges = Counter(tuple(sorted((a, b))) for x, y, z in triangles for a, b in ((x, y), (y, z), (z, x)))
    assert all(n == 2 for n in edges.values()), 'mesh surface is not closed'
    assert max(z for _, _, z in verts) - min(z for _, _, z in verts) > .18, 'flat primitive'
    return len(set(verts)) - len(edges) + len(triangles)


assert len(parts) == 2, 'expected separate cast body and brass handle'
for part in parts:
    mat = doc['materials'][part['material']]
    assert mat.get('alphaMode', 'OPAQUE') == 'OPAQUE', 'the opening must not be painted in alpha'
assert euler(parts[0]) == 2, 'weight body must be closed'
assert euler(parts[1]) == 0, 'handle must be a closed tube with a true opening'
print('Weight: closed body, solid ring with actual opening; no cutout planes')
