"""QA branch only: install the exact locally rebuilt CardsContact image without fetching Pillow."""
import base64
import hashlib
import json
from pathlib import Path
import struct

PATH = Path(__file__).resolve().parents[1] / 'app/src/main/assets/scene/home_room.glb'
BEFORE = '7890e2848d66f675db10caf9753c681044566363668c3610bbc3e77f9d9a4486'
AFTER = '27ca1cdda0493376ceb6ca96bd149830a5340443e090040ea7ddd7374f0db772'
MASK = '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'

def main():
    data = PATH.read_bytes()
    assert hashlib.sha256(data).hexdigest() == BEFORE, 'unexpected baseline room asset'
    n = struct.unpack_from('<I', data, 12)[0]
    doc = json.loads(data[20:20+n])
    binbuf = data[28+n:]
    node = next(n for n in doc['nodes'] if n['name'] == 'CardsContact')
    primitive, = doc['meshes'][node['mesh']]['primitives']
    mip = doc['materials'][primitive['material']]['pbrMetallicRoughness']['baseColorTexture']['index']
    index = doc['images'][doc['textures'][mip]['source']]['bufferView']
    previous = doc['bufferViews']
    new = bytearray()
    for i, view in enumerate(previous):
        start = view['byteOffset']
        fragment = base64.b64decode(MASK) if i == index else binbuf[start:start+view['byteLength']]
        new.extend(b'\0' * (-len(new) % 4))
        view['byteOffset'] = len(new)
        view['byteLength'] = len(fragment)
        new.extend(fragment)
    doc['buffers'][0]['byteLength'] = len(new)
    line = json.dumps(doc, separators=(',', ':')).encode()
    line += b' ' * (-len(line) % 4)
    new.extend(b'\0' * (-len(new) % 4))
    out = (struct.pack('<III', 0x46546c67, 2, 28+len(line)+len(new)) +
           struct.pack('<I4s',len(line),b'JSON') + line + struct.pack('<I4s',len(new),b'BIN\0') + new)
    assert hashlib.sha256(out).hexdigest() == AFTER, 'diagnostic asset differs from locally rebuilt asset'
    PATH.write_bytes(out)
    print('Verified CardsContact-only asset', AFTER)

if __name__ == '__main__':
    main()
