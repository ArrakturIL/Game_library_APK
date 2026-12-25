#!/usr/bin/env python3
"""On a real emulator: "Кто ходит первым?" with four fingers on the 3D felt, from the first touch to the chosen one.

`adb input` has one finger only, so the touches go straight to the touch screen's device (sendevent).
"""
from pathlib import Path
import re
import subprocess
import sys
import time

out = Path(sys.argv[1])
out.mkdir(parents=True, exist_ok=True)
package = "app.nastolki.prototype.compose"
W, H = 618, 1373
FINGERS = ((.26, .60), (.70, .50), (.28, .36), (.72, .72))


def adb(*args, timeout=60):
    return subprocess.run(["adb", *args], check=True, capture_output=True, timeout=timeout).stdout


def picture(name):
    (out / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))


def dump():
    for _ in range(6):
        adb("shell", "rm", "-f", "/sdcard/ui.xml")
        subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True, timeout=60)
        if b"ui.xml" in adb("shell", "ls", "/sdcard/"):
            return adb("exec-out", "cat", "/sdcard/ui.xml").decode(errors="replace")
        time.sleep(3)
    return ""


def tap(desc):
    m = re.search(r'(?:text|content-desc)="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(desc), dump())
    if not m:
        picture("lost")
        (out / "logcat.txt").write_bytes(adb("logcat", "-d", "-v", "time", timeout=90))
        raise SystemExit(f"not on the screen: {desc}")
    x1, y1, x2, y2 = map(int, m.groups())
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def wait_log(tag, text, limit):
    start = time.time()
    while time.time() - start < limit:
        if text in adb("logcat", "-d", "-s", tag):
            return f"{tag}: {text.decode()} after {time.time() - start:.0f} s"
        time.sleep(1)
    return f"{tag}: no «{text.decode()}» in {limit} s"


def touch_screen():
    """The device of the first screen and the largest numbers it sends."""
    name, found = None, []
    for line in adb("shell", "getevent", "-pl").decode(errors="replace").splitlines():
        if m := re.search(r"add device \d+: (\S+)", line):
            name = m.group(1)
            size = {}
        if m := re.search(r"ABS_MT_POSITION_([XY]).*max (\d+)", line):
            size[m.group(1)] = int(m.group(2))
            if len(size) == 2:
                found.append((name, size["X"], size["Y"]))
    print("touch screens:", found)
    return min(found, key=lambda d: int(re.search(r"\d+$", d[0]).group()))


def send(device, events):
    adb("shell", ";".join(f"sendevent {device} {t} {c} {v}" for t, c, v in events))


adb("install", "-r", str(next(Path("android/app/build/outputs/apk/debug").glob("*.apk"))), timeout=120)
subprocess.run(["adb", "root"], capture_output=True)
time.sleep(3)
adb("wait-for-device")
adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
adb("shell", "wm", "size", f"{W}x{H}")
adb("shell", "wm", "density", "240")
time.sleep(2)
adb("shell", "am", "force-stop", package)
adb("logcat", "-c")
adb("shell", "am", "start", "-W", "-n", package + "/app.nastolki.prototype.MainActivity")
report = [wait_log("CaseScene:I", b"ready in", 300)]
tap("Инструментарий")
time.sleep(25)
tap("Кто первый")
report.append(wait_log("FirstScene:I", b"shown", 120))
time.sleep(6)
picture("0-felt")
device, mx, my = touch_screen()
SYN = (0, 0, 0)
for slot, (x, y) in enumerate(FINGERS):
    send(device, [(3, 47, slot), (3, 57, 100 + slot), (3, 53, int(x * mx)), (3, 54, int(y * my)), (3, 58, 50)] + ([(1, 330, 1)] if slot == 0 else []) + [SYN])
picture("1-waiting")
for i in range(12):
    picture(f"2-draw-{i:02d}")
send(device, [e for slot in range(4) for e in ((3, 47, slot), (3, 57, -1))] + [(1, 330, 0), SYN])
time.sleep(10)
words = dump()
report.append("the lamp has chosen: " + ("yes" if "разыграть заново" in words else "NO"))
picture("3-chosen")
log = adb("logcat", "-d", "-v", "time", timeout=90)
(out / "logcat.txt").write_bytes(log)
report.append("crash: " + ("YES" if b"FATAL EXCEPTION" in log else "no"))
report += [line.decode(errors="replace") for line in log.splitlines() if b"FirstScene" in line]
(out / "first.txt").write_text("\n".join(report) + "\n")
print("\n".join(report))
