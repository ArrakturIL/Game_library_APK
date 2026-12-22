#!/usr/bin/env python3
"""Capture one verified Filament frame without screen recording or repeated logcat dumps."""
import argparse
from pathlib import Path
import struct
import subprocess
import time

PACKAGE = "app.nastolki.prototype.compose"
ACTIVITY = PACKAGE + "/app.nastolki.prototype.MainActivity"
# Half the S24's real density: enough to judge lettering and edges, still bearable for a software GPU.
SIZE = (824, 1830)
DENSITY = 320
POSES = {"neutral": 0, "left": 1, "right": 2, "held": 3, "tremor": 4, "scroll": 5, "open": 6}
PNG = b"\x89PNG\r\n\x1a\n"


def adb(*args, timeout=40, data=None):
    return subprocess.run(["adb", *args], input=data, capture_output=True, check=True,
                          timeout=timeout).stdout


def capture(out, log_path, pose="neutral"):
    deadline = time.monotonic() + 150
    looks = 0
    while time.monotonic() < deadline:
        log = log_path.read_text(errors="replace")
        if frame_ready(log, pose):
            time.sleep(.6)
            frame = adb("exec-out", "screencap", "-p")
            if len(frame) < 24 or not frame.startswith(PNG) or frame[12:16] != b"IHDR":
                raise RuntimeError("No PNG from Android")
            if struct.unpack_from(">II", frame, 16) != SIZE:
                raise RuntimeError("Unexpected Android screenshot resolution")
            (out / f"room-{pose}.png").write_bytes(frame)
            return
        # What the player looks at while the room is being put together.
        if pose == "neutral" and looks < 5:
            (out / f"launch-{looks}.png").write_bytes(adb("exec-out", "screencap", "-p"))
            looks += 1
        time.sleep(.4)
    raise RuntimeError(f"No verified Filament {pose} frame; see renderer.log")


def frame_ready(log, pose):
    if not all(mark in log for mark in ("HomeFilm", "fixture visible", "First Filament frame shown")):
        return False
    return pose == "neutral" or any("HomeFilm" in line and line.rstrip().endswith(": done")
                                    for line in log.splitlines())


def install():
    assert adb("shell", "getprop", "ro.kernel.qemu").strip() == b"1", "Emulator only"
    apk = Path("android/app/build/outputs/apk/debug/app-debug.apk")
    fixture = Path("android/tools/room-reference-games.json")
    adb("install", "-r", str(apk), timeout=70)
    # A slow emulator hangs by itself, and its own "isn't responding" window covered every frame (22.12).
    adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
    adb("shell", "wm", "size", f"{SIZE[0]}x{SIZE[1]}")
    adb("shell", "wm", "density", str(DENSITY))
    adb("shell", "run-as", PACKAGE, "mkdir", "-p", "files")
    adb("shell", "run-as", PACKAGE, "tee", "files/home-film-games.json", data=fixture.read_bytes())


def shoot(out, pose):
    out.mkdir(parents=True, exist_ok=True)
    adb("shell", "input", "keyevent", "82")
    adb("shell", "am", "force-stop", PACKAGE)
    adb("logcat", "-b", "main", "-c")
    log_path = out / "renderer.log"
    with log_path.open("wb") as log:
        with subprocess.Popen(["adb", "logcat", "-T", "1", "-v", "brief", "-s",
                               "HomeRenderer:I", "HomeFilm:I", "AndroidRuntime:E"],
                              stdout=log, stderr=subprocess.STDOUT) as stream:
            try:
                (out / "launch.txt").write_bytes(adb("shell", "am", "start", "-n", ACTIVITY,
                                                     "--ez", "home_film", "true", "--ei", "home_pose", str(POSES[pose])))
                capture(out, log_path, pose)
            finally:
                stream.terminate()
                try:
                    stream.wait(timeout=5)
                except subprocess.TimeoutExpired:
                    stream.kill()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("--pose", choices=[*POSES, "all"], default="neutral")
    args = parser.parse_args()
    install()
    failed = []
    for pose in POSES if args.pose == "all" else [args.pose]:
        try:
            shoot(args.output / pose, pose)
        except (RuntimeError, subprocess.SubprocessError) as error:
            failed.append(f"{pose}: {error}")
    if failed:
        raise SystemExit("\n".join(failed))

