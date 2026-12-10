#!/usr/bin/env python3
"""Start the debug APK and capture its main screen on a throwaway emulator."""
from pathlib import Path
import subprocess
import sys
import time


def adb(*args, timeout=20):
    return subprocess.run(["adb", *args], check=True, capture_output=True, timeout=timeout).stdout


out = Path(sys.argv[1])
out.mkdir(parents=True, exist_ok=True)
package = "app.nastolki.prototype.compose"
activity = package + "/app.nastolki.prototype.MainActivity"

assert adb("shell", "getprop", "ro.kernel.qemu").strip() == b"1", "Emulator only"
apk = next(Path("android/app/build/outputs/apk/composeDemo/debug").glob("*.apk"))
adb("install", "-r", str(apk), timeout=60)
launch = adb("shell", "am", "start", "-W", "-n", activity)
(out / "launch.txt").write_bytes(launch)
assert b"Status: ok" in launch, launch.decode(errors="replace")
time.sleep(2)
foreground = adb("shell", "dumpsys", "activity", "activities").decode(errors="replace")
resumed = [line for line in foreground.splitlines() if "ResumedActivity" in line]
assert any(activity in line for line in resumed), "The catalog activity is not in the foreground"
frame = adb("exec-out", "screencap", "-p")
assert frame.startswith(b"\x89PNG\r\n\x1a\n"), "No PNG frame from the launcher"
(out / "main-screen.png").write_bytes(frame)
