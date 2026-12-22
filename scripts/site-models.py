"""Модели APK → модели сайта: выбросить узлы, которых сайт не рисует, и пережать картинки в WebP.

python3 scripts/site-models.py android/app/src/main/assets/scene/home_room.glb src/assets/models/home_room.glb
"""
import io, json, re, struct, sys
from PIL import Image

DROP = re.compile(r'^(Print_|Mask|PrintPrototype|SpinePrototype|SidePrototype|LabelPrototype|SideCubbyPrototype|Cubby$|Beam$)')


def main(src, dst):
    raw = open(src, 'rb').read()
    size = struct.unpack('<I', raw[12:16])[0]
    doc = json.loads(raw[20:20 + size])
    blob = raw[28 + size:]
    keep = [i for i, n in enumerate(doc['nodes']) if not DROP.match(n.get('name', ''))]
    kids = {c for n in doc['nodes'] for c in n.get('children', [])}
    if any('children' in n for n in doc['nodes']):
        keep = list(range(len(doc['nodes'])))
    assert not kids or len(keep) == len(doc['nodes'])
    index = {old: new for new, old in enumerate(keep)}
    doc['nodes'] = [doc['nodes'][i] for i in keep]
    for scene in doc['scenes']:
        scene['nodes'] = [index[i] for i in scene['nodes'] if i in index]

    def only(items, used):
        order = sorted(used)
        return [items[i] for i in order], {old: new for new, old in enumerate(order)}

    doc['meshes'], m = only(doc['meshes'], {n['mesh'] for n in doc['nodes'] if 'mesh' in n})
    for n in doc['nodes']:
        if 'mesh' in n:
            n['mesh'] = m[n['mesh']]
    prims = [p for mesh in doc['meshes'] for p in mesh['primitives']]
    doc['accessors'], a = only(doc['accessors'], {i for p in prims for i in [*p['attributes'].values(), *([p['indices']] if 'indices' in p else [])]})
    done = set()
    for p in prims:
        if id(p) in done:
            continue
        done.add(id(p))
        p['attributes'] = {k: a[v] for k, v in p['attributes'].items()}
        if 'indices' in p:
            p['indices'] = a[p['indices']]
    views, out = [], bytearray()
    seen = {}

    def add(data, extra):
        while len(out) % 4:
            out.append(0)
        views.append({**extra, 'buffer': 0, 'byteOffset': len(out), 'byteLength': len(data)})
        out.extend(data)
        return len(views) - 1

    def cut(i):
        v = doc['bufferViews'][i]
        return blob[v.get('byteOffset', 0):v.get('byteOffset', 0) + v['byteLength']]

    for acc in doc['accessors']:
        old = acc['bufferView']
        if old not in seen:
            v = doc['bufferViews'][old]
            seen[old] = add(cut(old), {k: v[k] for k in ('byteStride', 'target') if k in v})
        acc['bufferView'] = seen[old]
    for image in doc.get('images', []):
        pic = Image.open(io.BytesIO(cut(image['bufferView'])))
        buf = io.BytesIO()
        pic.save(buf, 'WEBP', quality=90, method=6, alpha_quality=95)
        image['bufferView'], image['mimeType'] = add(buf.getvalue(), {}), 'image/webp'
    for tex in doc.get('textures', []):
        tex['extensions'] = {'EXT_texture_webp': {'source': tex.pop('source')}}
    doc['extensionsUsed'] = sorted({*doc.get('extensionsUsed', []), 'EXT_texture_webp'})
    doc['extensionsRequired'] = sorted({*doc.get('extensionsRequired', []), 'EXT_texture_webp'})
    doc['bufferViews'] = views
    while len(out) % 4:
        out.append(0)
    doc['buffers'] = [{'byteLength': len(out)}]
    head = json.dumps(doc, separators=(',', ':'), ensure_ascii=False).encode()
    head += b' ' * (-len(head) % 4)
    with open(dst, 'wb') as f:
        f.write(struct.pack('<III', 0x46546C67, 2, 28 + len(head) + len(out)))
        f.write(struct.pack('<II', len(head), 0x4E4F534A) + head + struct.pack('<II', len(out), 0x004E4942) + out)
    print(f'{len(raw) // 1024} → {(28 + len(head) + len(out)) // 1024} КБ, узлов {len(keep)}')


main(*sys.argv[1:3])
