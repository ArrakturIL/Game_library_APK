"""Assert that the arm64 Android build passes its bundled pack to Godot as a resource."""
import sys
from pathlib import Path
from zipfile import ZipFile, ZIP_STORED

with ZipFile(Path(sys.argv[1])) as apk:
    dex_files = [apk.read(name) for name in apk.namelist() if name.endswith(".dex")]
    if not any(b"--main-pack\x00" in dex and b"res://case.pck\x00" in dex for dex in dex_files):
        sys.exit("Godot launch must pass --main-pack res://case.pck (not an Android filesystem path)")
    pack = apk.getinfo("assets/case.pck")
    if pack.compress_type != ZIP_STORED or apk.read(pack)[:4] != b"GDPC":
        sys.exit("Missing uncompressed Godot project archive in Android assets")
    if "lib/arm64-v8a/libgodot_android.so" not in apk.namelist():
        sys.exit("Missing Godot Android engine for arm64")
print("Android launch arguments and bundled Godot project verified")
