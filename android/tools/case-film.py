#!/usr/bin/env python3
"""Films the toolbox move for the owner on the emulator, frame by frame (debug build, CaseFilm).

The software GPU draws a frame in seconds, so the app advances the move one 1/30 s step per drawn frame and the
recording is retimed afterwards (ffmpeg mpdecimate + setpts). The screen is switched to a phone-like 720x1560.
"""
from pathlib import Path
import re
import subprocess
import sys
import time

out = Path(sys.argv[1])
out.mkdir(parents=True, exist_ok=True)
package = "app.nastolki.prototype.compose"


def adb(*args, timeout=30):
    return subprocess.run(["adb", *args], check=True, capture_output=True, timeout=timeout).stdout


def logcat(tag):
    return adb("logcat", "-d", "-s", tag + ":I").decode(errors="replace")


def center(desc):
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("exec-out", "cat", "/sdcard/ui.xml").decode(errors="replace")
    m = re.search(r'content-desc="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(desc), xml)
    if not m:
        return None
    x1, y1, x2, y2 = map(int, m.groups())
    return (x1 + x2) // 2, (y1 + y2) // 2


report = []
apk = Path("android/app/build/outputs/apk/debug/app-debug.apk")
adb("install", "-r", str(apk), timeout=120)
adb("shell", "wm", "size", "720x1560")
adb("shell", "wm", "density", "320")
time.sleep(2)
adb("shell", "am", "force-stop", package)
adb("logcat", "-c")
adb("shell", "am", "start", "-W", "-n", package + "/app.nastolki.prototype.MainActivity", "--ez", "case_film", "true")
start = time.time()
while "ready" not in logcat("CaseScene") and time.time() - start < 180:
    time.sleep(3)
report.append(f"scene ready after {time.time() - start:.0f} s")
time.sleep(3)
at = center("Инструментарий")
if at is None:
    report.append("case edge: not found")
else:
    for part in range(8):
        rec = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", "170", "--size", "720x1560",
                                f"/sdcard/film-{part}.mp4"])
        time.sleep(1)
        if part == 0:
            adb("shell", "input", "tap", str(at[0]), str(at[1]))
        rec.wait(timeout=240)
        time.sleep(2)
        (out / f"film-{part}.mp4").write_bytes(adb("exec-out", "cat", f"/sdcard/film-{part}.mp4", timeout=180))
        done = "done" in logcat("CaseFilm")
        report.append(f"part {part}: {'finished' if done else 'still filming'}")
        if done:
            break
(out / "logcat.txt").write_bytes(adb("logcat", "-d", "-v", "time", timeout=60))
adb("shell", "wm", "size", "reset")
adb("shell", "wm", "density", "reset")
text = "\n".join(report)
(out / "film.txt").write_text(text + "\n")
print(text)
