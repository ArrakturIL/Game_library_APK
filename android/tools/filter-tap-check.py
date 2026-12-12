#!/usr/bin/env python3
"""On a real emulator: tap every table filter like a finger (adb input) and check the tray stays open."""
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


def bounds(xml, desc):
    m = re.search(r'content-desc="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(desc), xml)
    if not m:
        return None
    x1, y1, x2, y2 = map(int, m.groups())
    return (x1 + x2) // 2, y1 + (y2 - y1) * 2 // 5


def wait_for_case_scene(limit=90):
    """The 3D room warms up hidden after start; on the software GPU that hogs the app for a while."""
    start = time.time()
    while time.time() - start < limit:
        if b"CaseScene" in adb("logcat", "-d", "-s", "CaseScene:I"):
            return f"case scene warm after {time.time() - start:.0f} s"
        time.sleep(2)
    return "case scene: not ready in time"


# The owner's phone runs with animations on; the emulator job turns them off.
for key in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    adb("shell", "settings", "put", "global", key, "1")
package = "app.nastolki.prototype.compose"
adb("shell", "am", "force-stop", package)
adb("logcat", "-c")
adb("shell", "am", "start", "-W", "-n", package + "/app.nastolki.prototype.MainActivity")
report = [wait_for_case_scene()]
adb("logcat", "-c")
for label, title in [("игроки", "Сколько игроков"), ("время", "Сколько есть времени"), ("сложность", "Сложность"),
                     ("возраст", "Младшему игроку"), ("категории", "Категории"), ("играли", "Играли?")]:
    xml = dump()
    at = bounds(xml, label)
    if at is None:
        report.append(f"{label}: no target")
        (out / f"{label}-missing.xml").write_text(xml)
        continue
    adb("shell", "input", "tap", str(at[0]), str(at[1]))
    (out / f"{label}-0.png").write_bytes(adb("exec-out", "screencap", "-p"))
    states = []
    for wait in (0.3, 1.5):
        time.sleep(wait)
        states.append("open" if f'text="{title}"' in dump() else "CLOSED")
    (out / f"{label}.png").write_bytes(adb("exec-out", "screencap", "-p"))
    report.append(f"{label}: tap {at} -> {' / '.join(states)}")
    if states[-1] == "open":
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(0.8)
# Owner (12.12): several filters in a row. With a tray open, a tap on another object switches the tray, a tap on
# the same object closes it, a tap above the table closes it too.
def tray(title):
    return f'text="{title}"' in dump()


xml = dump()
p, m = bounds(xml, "игроки"), bounds(xml, "время")
if p and m:
    adb("shell", "input", "tap", str(p[0]), str(p[1])); time.sleep(1)
    adb("shell", "input", "tap", str(m[0]), str(m[1])); time.sleep(1)
    switched = tray("Сколько есть времени") and not tray("Сколько игроков")
    adb("shell", "input", "tap", str(m[0]), str(m[1])); time.sleep(1)
    same_closes = not tray("Сколько есть времени")
    adb("shell", "input", "tap", str(p[0]), str(p[1])); time.sleep(1)
    adb("shell", "input", "tap", str(p[0]), "60"); time.sleep(1)
    outside_closes = not tray("Сколько игроков")
    report.append(f"switch: {'yes' if switched else 'NO'} / same closes: {'yes' if same_closes else 'NO'}"
                  f" / outside closes: {'yes' if outside_closes else 'NO'}")
(out / "logcat-filter.txt").write_bytes(adb("logcat", "-d", "-v", "time", "-s", "NastolkiFilter:D", "AndroidRuntime:E"))
(out / "logcat-all.txt").write_bytes(adb("logcat", "-d", "-v", "time", timeout=60))
text = "\n".join(report)
(out / "filters.txt").write_text(text + "\n")
print(text)
