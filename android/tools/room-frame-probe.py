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
POSES = {"neutral": 0, "left": 1, "right": 2, "down": 3}
PNG = b"\x89PNG\r\n\x1a\n"


def adb(*args, timeout=12, data=None):
    return subprocess.run(["adb", *args], input=data, capture_output=True, check=True,
                          timeout=timeout).stdout


def capture(out, log_path, pose="neutral", contact=None):
    deadline = time.monotonic() + 65
    while time.monotonic() < deadline:
        log = log_path.read_text(errors="replace")
        if frame_ready(log, pose, contact):
            time.sleep(.6)
            frame = adb("exec-out", "screencap", "-p")
            if len(frame) < 24 or not frame.startswith(PNG) or frame[12:16] != b"IHDR":
                raise RuntimeError("No PNG from Android")
            if struct.unpack_from(">II", frame, 16) != SIZE:
                raise RuntimeError("Unexpected Android screenshot resolution")
            (out / f"room-{pose}.png").write_bytes(frame)
            return
        time.sleep(.4)
    raise RuntimeError(f"No verified Filament {pose} frame; see renderer.log")


def frame_ready(log, pose, contact=None):
    if not all(mark in log for mark in ("HomeFilm", "fixture visible", "First Filament frame shown")):
        return False
    if contact is not None:
        markers = [line.rsplit("=", 1)[-1].strip() for line in log.splitlines()
                   if "HomeFilm" in line and "cards-contact=" in line]
        if not markers or set(markers) != {contact}:
            return False
    return (pose == "neutral" and contact is None) or any("HomeFilm" in line and line.rstrip().endswith(": done")
                                    for line in log.splitlines())


def setup():
    assert adb("shell", "getprop", "ro.kernel.qemu").strip() == b"1", "Emulator only"
    apk = Path("android/app/build/outputs/apk/debug/app-debug.apk")
    fixture = Path("android/tools/room-reference-games.json")
    adb("install", "-r", str(apk), timeout=70)
    adb("shell", "wm", "size", f"{SIZE[0]}x{SIZE[1]}")
    adb("shell", "wm", "density", "160")
    adb("shell", "run-as", PACKAGE, "mkdir", "-p", "files")
    adb("shell", "run-as", PACKAGE, "tee", "files/home-film-games.json", data=fixture.read_bytes())
    adb("shell", "input", "keyevent", "82")


def launch(out, pose, contact=None):
    out.mkdir(parents=True, exist_ok=True)
    adb("shell", "am", "force-stop", PACKAGE)
    adb("logcat", "-b", "main", "-c")
    log_path = out / "renderer.log"
    with log_path.open("wb") as log:
        with subprocess.Popen(["adb", "logcat", "-T", "1", "-v", "brief", "-s",
                               "HomeRenderer:I", "HomeFilm:I", "AndroidRuntime:E"],
                              stdout=log, stderr=subprocess.STDOUT) as stream:
            try:
                options = ["--ez", "home_film", "true", "--ei", "home_pose", str(POSES[pose])]
                if contact is not None:
                    options.extend(("--ez", "home_cards_contact", "true" if contact == "on" else "false"))
                (out / "launch.txt").write_bytes(adb("shell", "am", "start", "-n", ACTIVITY, *options))
                capture(out, log_path, pose, contact)
            finally:
                stream.terminate()
                try:
                    stream.wait(timeout=5)
                except subprocess.TimeoutExpired:
                    stream.kill()


def main(out, pose, cards_ab=False):
    setup()
    if not cards_ab:
        launch(out, pose)
        return
    for contact in ("on", "off"):
        launch(out / f"cards-{contact}", pose, contact)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("--pose", choices=POSES, default="neutral")
    parser.add_argument("--cards-ab", choices=("true", "false"), default="false")
    args = parser.parse_args()
    main(args.output, args.pose, cards_ab=args.cards_ab == "true")

