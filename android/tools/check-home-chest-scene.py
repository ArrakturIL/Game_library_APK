#!/usr/bin/env python3
"""Check that the #112 finish is not lit a second time in the room."""
import json
from pathlib import Path
import struct

glb = (Path(__file__).resolve().parent.parent / "app/src/main/assets/scene/home_room.glb").read_bytes()
size, kind = struct.unpack_from("<I4s", glb, 12)
assert kind == b"JSON"
scene = json.loads(glb[20:20 + size])
meshes = {node["name"]: scene["meshes"][node["mesh"]] for node in scene["nodes"]}


def material(node, primitive=0):
    return scene["materials"][meshes[node]["primitives"][primitive]["material"]]


def unlit(mat):
    return "KHR_materials_unlit" in mat.get("extensions", {})


for group, count in (("Spine", 52), ("Side", 8)):
    for slot in range(count):
        name = f"{group}_{slot}"
        assert unlit(material(name)), f"{name}: reference face receives a second light pass"
        assert not unlit(material(name, 1)), f"{name}: the actual sides should still receive room light"
for slot in range(60):
    assert material(f"Label_{slot}")["alphaMode"] == "BLEND"
print("60 chests retain independently lit geometry and a separate lettering layer")

for slot in range(8):
    name = f"Side_{slot}"
    parts = meshes[name]["primitives"]
    assert len(parts) == 3, f"{name}: must show face, cardboard and a lid seam"
    assert not unlit(material(name, 2)), f"{name}: the lid seam receives room light"
    rear = scene["accessors"][parts[1]["attributes"]["POSITION"]]["min"][2]
    assert rear == -1.0, f"{name}: cardboard side has no depth"
print("8 side boxes have a physical lid seam")
