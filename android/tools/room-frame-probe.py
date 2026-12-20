#!/usr/bin/env python3
"""Capture one verified Filament frame without screen recording or repeated logcat dumps."""
import argparse
from pathlib import Path
import struct
import subprocess
import time

PACKAGE = "app.nastolki.prototype.compose"
ACTIVITY = PACKAGE + "/app.nastolki.prototype.MainActivity"
SIZE = (412, 915)
PNG = b"\x89PNG\r\n\x1a\n"


def adb(*args, timeout=12, data=None):
    return subprocess.run(["adb", *args], input=data, capture_output=True, check=True,
                          timeout=timeout).stdout


def capture(out, log_path):
    deadline = time.monotonic() + 55
    while time.monotonic() < deadline:
        log = log_path.read_text(errors="replace")
        if "HomeFilm" in log and "fixture visible" in log and "First Filament frame shown" in log:
            time.sleep(.6)
            frame = adb("exec-out", "screencap", "-p")
            if len(frame) < 24 or not frame.startswith(PNG) or frame[12:16] != b"IHDR":
                raise RuntimeError("No PNG from Android")
            if struct.unpack_from(">II", frame, 16) != SIZE:
                raise RuntimeError("Unexpected Android screenshot resolution")
            (out / "room-neutral.png").write_bytes(frame)
            return
        time.sleep(.4)
    raise RuntimeError("No first Filament frame with the fixture; see renderer.log")


def main(out):
    out.mkdir(parents=True, exist_ok=True)
    assert adb("shell", "getprop", "ro.kernel.qemu").strip() == b"1", "Emulator only"
    apk = Path("android/app/build/outputs/apk/debug/app-debug.apk")
    fixture = Path("android/tools/room-reference-games.json")
    adb("install", "-r", str(apk), timeout=70)
    adb("shell", "wm", "size", f"{SIZE[0]}x{SIZE[1]}")
    adb("shell", "wm", "density", "160")
    adb("shell", "run-as", PACKAGE, "mkdir", "-p", "files")
    adb("shell", "run-as", PACKAGE, "tee", "files/home-film-games.json", data=fixture.read_bytes())
    adb("shell", "input", "keyevent", "82")
    log_path = out / "renderer.log"
    with log_path.open("wb") as log:
        with subprocess.Popen(["adb", "logcat", "-T", "1", "-v", "brief", "-s",
                               "HomeRenderer:I", "HomeFilm:I", "AndroidRuntime:E"],
                              stdout=log, stderr=subprocess.STDOUT) as stream:
            try:
                (out / "launch.txt").write_bytes(adb("shell", "am", "start", "-n", ACTIVITY,
                                                     "--ez", "home_film", "true", "--ei", "home_pose", "0"))
                capture(out, log_path)
            finally:
                stream.terminate()
                try:
                    stream.wait(timeout=5)
                except subprocess.TimeoutExpired:
                    stream.kill()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    main(parser.parse_args().output)
