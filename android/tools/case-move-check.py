#!/usr/bin/env python3
"""On a real emulator: open the toolbox (3D camera move) and come back; records video and stills for review."""
from pathlib import Path
import re
import subprocess
import sys
import time

out = Path(sys.argv[1])
out.mkdir(parents=True, exist_ok=True)


def adb(*args, timeout=30):
    return subprocess.run(["adb", *args], check=True, capture_output=True, timeout=timeout).stdout


def dump():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    return adb("exec-out", "cat", "/sdcard/ui.xml").decode(errors="replace")


def center(xml, desc):
    m = re.search(r'content-desc="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(desc), xml)
    if not m:
        return None
    x1, y1, x2, y2 = map(int, m.groups())
    return (x1 + x2) // 2, (y1 + y2) // 2


def record(name, seconds, action):
    rec = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", str(seconds), f"/sdcard/{name}.mp4"])
    time.sleep(0.6)
    action()
    stills = []
    start = time.time()
    while time.time() - start < seconds - 1:
        stills.append(adb("exec-out", "screencap", "-p"))
    rec.wait(timeout=seconds + 20)
    time.sleep(1)
    (out / f"{name}.mp4").write_bytes(adb("exec-out", "cat", f"/sdcard/{name}.mp4", timeout=60))
    for i, png in enumerate(stills):
        (out / f"{name}-{i:02d}.png").write_bytes(png)


def wait_for_case_scene(limit=90):
    """The 3D room warms up hidden after start; on the software GPU that hogs the app for a while."""
    start = time.time()
    while time.time() - start < limit:
        if b"CaseScene" in adb("logcat", "-d", "-s", "CaseScene:I"):
            return f"case scene warm after {time.time() - start:.0f} s"
        time.sleep(2)
    return "case scene: not ready in time"


package = "app.nastolki.prototype.compose"
adb("shell", "am", "force-stop", package)
adb("logcat", "-c")
adb("shell", "am", "start", "-W", "-n", package + "/app.nastolki.prototype.MainActivity")
report = [wait_for_case_scene()]
at = center(dump(), "Инструментарий")
if at is None:
    report.append("case edge: not found")
else:
    record("to-tools", 7, lambda: adb("shell", "input", "tap", str(at[0]), str(at[1])))
    report.append("toolbox open: " + ("yes" if 'content-desc="Кто первый"' in dump() else "NO"))
    record("to-shelves", 5, lambda: adb("shell", "input", "keyevent", "KEYCODE_BACK"))
    report.append("back on shelves: " + ("yes" if 'content-desc="Инструментарий"' in dump() else "NO"))
(out / "logcat.txt").write_bytes(adb("logcat", "-d", "-v", "time", timeout=60))

# Film for the owner: the same move, one step per drawn frame (see CaseFilm), recorded raw and retimed later.
adb("shell", "am", "force-stop", package)
adb("logcat", "-c")
adb("shell", "am", "start", "-W", "-n", package + "/app.nastolki.prototype.MainActivity", "--ez", "case_film", "true")
report.append("film: " + wait_for_case_scene())
at = center(dump(), "Инструментарий")
if at is not None:
    rec = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", "175", "/sdcard/film.mp4"])
    time.sleep(1)
    adb("shell", "input", "tap", str(at[0]), str(at[1]))
    rec.wait(timeout=240)
    time.sleep(2)
    (out / "film.mp4").write_bytes(adb("exec-out", "cat", "/sdcard/film.mp4", timeout=120))
    report.append("film toolbox open: " + ("yes" if 'content-desc="Кто первый"' in dump() else "NO"))
log = (out / "logcat.txt").read_bytes()
crash = b"FATAL EXCEPTION" in log
report.extend(line.decode(errors="replace").strip() for line in log.splitlines() if b"CaseScene" in line)
report.append("crash: " + ("YES" if crash else "no"))
text = "\n".join(report)
(out / "case.txt").write_text(text + "\n")
print(text)
