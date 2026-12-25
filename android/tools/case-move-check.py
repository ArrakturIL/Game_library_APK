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
    """The software GPU rarely leaves the window idle: try again rather than read the picture of the screen before."""
    for _ in range(6):
        adb("shell", "rm", "-f", "/sdcard/ui.xml")
        subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True, timeout=60)
        xml = adb("exec-out", "cat", "/sdcard/ui.xml").decode(errors="replace") if b"ui.xml" in adb(
            "shell", "ls", "/sdcard/") else ""
        if "<node" in xml:
            return xml
        time.sleep(3)
    return ""


def center(xml, desc):
    m = re.search(r'(?:text|content-desc)="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(desc), xml)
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


def wait_for_case_scene(limit=300):
    """The 3D room warms up hidden after start; on the software GPU that hogs the app for a while."""
    start = time.time()
    while time.time() - start < limit:
        if b"ready in" in adb("logcat", "-d", "-s", "CaseScene:I"):
            return f"case scene warm after {time.time() - start:.0f} s"
        time.sleep(2)
    return "case scene: not ready in time"


package = "app.nastolki.prototype.compose"
# The proportions of the owner's phone, small: at half the S24's density the software GPU took up to ten seconds for a
# frame of the case, and Android twice closed the app for a "stuck fence" before the way back was checked.
adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
adb("shell", "wm", "size", "618x1373")
adb("shell", "wm", "density", "240")
time.sleep(2)
adb("shell", "am", "force-stop", package)
adb("logcat", "-c")
adb("shell", "am", "start", "-W", "-n", package + "/app.nastolki.prototype.MainActivity")
report = [wait_for_case_scene()]
start_page = dump()
at = center(start_page, "Инструментарий")
if at is None:
    report.append("case edge: not found")
else:
    record("to-tools", 7, lambda: adb("shell", "input", "tap", str(at[0]), str(at[1])))
    report.append("toolbox open: " + ("yes" if 'content-desc="Кто первый"' in dump() else "NO"))
    # The software GPU draws the case about once a second: let it finish before the picture for review.
    time.sleep(12)
    (out / "case-open.png").write_bytes(adb("exec-out", "screencap", "-p"))
    tool = center(dump(), "Кубики")
    if tool:
        adb("shell", "input", "tap", str(tool[0]), str(tool[1]))
        time.sleep(4)
        report.append("tool opens from the case: " + ("yes" if "Тап по сукну" in dump() else "NO"))
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(6)
        (out / "case-again.png").write_bytes(adb("exec-out", "screencap", "-p"))
    record("to-shelves", 5, lambda: adb("shell", "input", "keyevent", "KEYCODE_BACK"))
    # The camera is still on its way after the film on the software GPU.
    time.sleep(25)
    report.append("back on shelves: " + ("yes" if 'content-desc="Инструментарий"' in dump() else "NO"))
    (out / "room-after.png").write_bytes(adb("exec-out", "screencap", "-p"))
(out / "logcat.txt").write_bytes(adb("logcat", "-d", "-v", "time", timeout=60))

log = (out / "logcat.txt").read_bytes()
crash = b"FATAL EXCEPTION" in log
report.extend(line.decode(errors="replace").strip() for line in log.splitlines() if b"CaseScene" in line or b"W/Relief" in line)
report.append("crash: " + ("YES" if crash else "no"))
text = "\n".join(report)
(out / "case.txt").write_text(text + "\n")
print(text)

# The lit sheets need a real Android: their shaders fall back to the flat painting quietly. A review picture, not a gate:
# a sheet over the 3D room is the heaviest thing here and has taken the whole software-GPU system down.
if at is not None:
    try:
        for name, desc in (("sheet-index", "Картотека"), ("sheet-add", "Добавить"), ("sheet-profile", "Профиль")):
            spot = center(start_page, desc)
            if spot is None:
                print(f"{name}: button not found")
                continue
            adb("shell", "input", "tap", str(spot[0]), str(spot[1]))
            time.sleep(20)
            (out / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))
            adb("shell", "input", "keyevent", "KEYCODE_BACK")
            time.sleep(12)
    except (subprocess.CalledProcessError, subprocess.TimeoutExpired) as lost:
        print(f"sheets: the emulator was lost: {lost}")
        for _ in range(40):
            up = subprocess.run(["adb", "shell", "getprop", "sys.boot_completed"], capture_output=True).stdout
            if up.strip() == b"1":
                break
            time.sleep(5)
    try:
        (out / "logcat-sheets.txt").write_bytes(adb("logcat", "-b", "all", "-d", "-v", "time", timeout=90))
    except (subprocess.CalledProcessError, subprocess.TimeoutExpired) as lost:
        print(f"sheets: no log: {lost}")
