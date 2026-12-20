#!/usr/bin/env python3
"""Record stage-one Filament poses on one debug emulator. No release or signing."""
from pathlib import Path
import re
import subprocess
import sys
import time

PACKAGE = "app.nastolki.prototype.compose"
ACTIVITY = PACKAGE + "/app.nastolki.prototype.MainActivity"
DIR = Path(sys.argv[1])
STILLS_ONLY = "--stills-only" in sys.argv[2:]
DIR.mkdir(parents=True, exist_ok=True)


def adb(*args, timeout=40):
    return subprocess.run(["adb", *args], check=True, capture_output=True, timeout=timeout).stdout


def marks():
    return adb("logcat", "-d", "-s", "HomeFilm:I", "*:S").decode(errors="replace")


def await_done(seconds):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        if re.search(r"HomeFilm\s*:\s*done\s*$", marks(), re.MULTILINE):
            return
        time.sleep(2)
    raise RuntimeError("Filament did not complete the requested pose; see motion-film-log.txt or home-film-log.txt")


def launch(pose):
    adb("shell", "am", "force-stop", PACKAGE)
    adb("logcat", "-c")
    adb("shell", "am", "start", "-W", "-n", ACTIVITY, "--ez", "home_film", "true",
        "--ei", "home_pose", str(pose), timeout=65)


def capture_still(name):
    image = adb("exec-out", "screencap", "-p")
    if not image.startswith(b"\x89PNG\r\n\x1a\n"):
        raise RuntimeError("screencap did not return a PNG")
    (DIR / f"{name}.png").write_bytes(image)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(DIR / f"{name}.png"),
                    "-vf", "crop=512:510:104:285", str(DIR / f"{name}-labels.png")], check=True)


def capture_motion():
    # Four stills remain full resolution. Avoid competing with Filament for
    # the same software-rendering resources at full resolution during motion.
    launch_args = ["adb", "shell", "screenrecord", "--time-limit", "170",
                   "--size", "432x936", "--bit-rate", "1500000", "/sdcard/home-film.mp4"]
    record = subprocess.Popen(launch_args)
    try:
        time.sleep(1)
        launch(-1)
        await_done(155)
    finally:
        if record.poll() is None:
            adb("shell", "pkill", "-INT", "screenrecord")
            record.wait(timeout=20)
    raw = DIR / "motion-raw.mp4"
    raw.write_bytes(adb("exec-out", "cat", "/sdcard/home-film.mp4", timeout=120))
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(raw), "-vf",
                    "mpdecimate,setpts=N/(16*TB),fps=24", "-an", "-c:v", "libx264",
                    "-pix_fmt", "yuv420p", "-movflags", "+faststart", str(DIR / "home-motion.mp4")], check=True)


def main():
    adb("install", "-r", "android/app/build/outputs/apk/debug/app-debug.apk", timeout=120)
    fixture = Path("android/tools/room-reference-games.json")
    adb("shell", "run-as", PACKAGE, "mkdir", "-p", "files")
    subprocess.run(["adb", "shell", "run-as", PACKAGE, "tee", "files/home-film-games.json"],
                   input=fixture.read_bytes(), stdout=subprocess.DEVNULL, check=True, timeout=40)
    adb("shell", "wm", "size", "720x1560")
    adb("shell", "wm", "density", "320")
    try:
        # Record on a freshly booted emulator before four extra scene startups
        # and PNG captures. Always save the end markers for the motion run.
        motion_error = None
        if not STILLS_ONLY:
            try:
                capture_motion()
            except (RuntimeError, subprocess.SubprocessError) as exc:
                motion_error = exc
            finally:
                (DIR / "motion-film-log.txt").write_text(marks(), encoding="utf-8")
        for number, name in enumerate(("neutral", "left", "right", "down")):
            launch(number)
            await_done(110)
            time.sleep(.6)
            capture_still(name)
            if number == 0:
                (DIR / "neutral-first-log.txt").write_text(marks(), encoding="utf-8")
                time.sleep(3)
                capture_still("neutral-settled")
                (DIR / "neutral-settled-log.txt").write_text(marks(), encoding="utf-8")
        ref = Path("design/reference/pwa/412x915/01-главный-экран.webp")
        if ref.is_file():
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(ref), "-i", str(DIR / "neutral.png"),
                            "-filter_complex", "[0:v]scale=-2:1560[left];[left][1:v]hstack",
                            str(DIR / "pwa-apk-neutral.png")], check=True)
        if motion_error is not None:
            raise motion_error
    finally:
        (DIR / "home-film-log.txt").write_text(marks(), encoding="utf-8")
        adb("shell", "wm", "size", "reset")
        adb("shell", "wm", "density", "reset")


if __name__ == "__main__":
    main()
