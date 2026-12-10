#!/usr/bin/env python3
"""Actual Android launcher and UI checks. Only use on a throwaway emulator."""
from pathlib import Path
import json
import re
import sqlite3
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET

pkg = "app.nastolki.prototype.compose"
activity = pkg + "/app.nastolki.prototype.MainActivity"
remote = "/sdcard/room-preview-window.xml"
size, density, dest = sys.argv[1:]
out = Path(dest)
out.mkdir(parents=True, exist_ok=True)

def adb(*args, data=None, timeout=35):
    return subprocess.run(["adb", *args], input=data, check=True, timeout=timeout,
                          stdout=subprocess.PIPE, stderr=subprocess.PIPE).stdout

def shell(*args):
    return adb("shell", *args).decode(errors="replace")

def tree():
    shell("uiautomator", "dump", "--compressed", remote)
    data = adb("exec-out", "cat", remote)
    (out / "last-window.xml").write_bytes(data)
    return ET.fromstring(data).iter("node")

def node(text, exactly=True, timeout=27):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        for el in tree():
            words = [el.get("text", ""), el.get("content-desc", "")]
            if any(w == text if exactly else text in w for w in words):
                bounds = list(map(int, re.findall(r"-?\d+", el.get("bounds", ""))))
                if len(bounds) == 4 and bounds[2] > bounds[0] and bounds[3] > bounds[1]:
                    return el, bounds
        time.sleep(.35)
    raise AssertionError(f"Didn't see {text!r} on screen")

def tap(text, exactly=True):
    _, (x1, y1, x2, y2) = node(text, exactly)
    shell("input", "tap", str((x1+x2)//2), str((y1+y2)//2))

def shot(name):
    (out / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))

def back():
    shell("input", "keyevent", "4")

def launch():
    result = shell("am", "start", "-W", "-n", activity)
    if "Error" in result:
        raise AssertionError(result)
    node("Мои игры")

def seed_many():
    # This script has verified that it is on the runner's emulator before it writes any data.
    shell("am", "force-stop", pkg)
    with tempfile.TemporaryDirectory() as tmp:
        folder = Path(tmp)
        db = folder / "nastolki-catalog.db"
        for tail in ("", "-wal", "-shm"):
            try:
                content = adb("exec-out", "run-as", pkg, "cat", "databases/nastolki-catalog.db" + tail)
            except subprocess.CalledProcessError:
                if tail:
                    continue
                raise
            (folder / (db.name + tail)).write_bytes(content)
        with sqlite3.connect(db) as conn:
            for n in range(1, 401):
                name = f"Настольная игра {n:03d}: длинное русское название"
                key = f"qa-collection-{n}"
                raw = json.dumps({"id": key, "title": name, "year": 2025, "source": "manual",
                    "createdAt": 1000, "updatedAt": 1000, "categories": [], "barcodes": []}, ensure_ascii=False)
                conn.execute("INSERT INTO games (id,libraryId,titleNorm,updatedAt,deletedAt,raw,dirty) VALUES (?, 'mine', ?, 1000, NULL, ?, 1)",
                    (key, name.lower(), raw))
            conn.commit()
            conn.execute("PRAGMA wal_checkpoint(TRUNCATE)")
        shell("run-as", pkg, "rm", "-f", "databases/nastolki-catalog.db-wal", "databases/nastolki-catalog.db-shm")
        adb("shell", "-T", "run-as", pkg, "sh", "-c", "'cat > databases/nastolki-catalog.db'", data=db.read_bytes())

try:
    assert shell("getprop", "ro.kernel.qemu").strip() == "1", "This destructive test is emulator only."
    shell("wm", "size", size)
    shell("wm", "density", density)
    shell("input", "keyevent", "82")
    shell("cmd", "connectivity", "airplane-mode", "enable")
    apk = next(Path("android/app/build/outputs/apk/composeDemo/debug").glob("*.apk"))
    adb("install", "-r", str(apk), timeout=90)
    shell("pm", "clear", pkg)
    launch()
    node("Демо · игры не записаны в коллекцию")
    shot("01-room")
    # Capture the real native animation once, without the time spent finding the accessibility node.
    _, (x1, y1, x2, y2) = node("Архипелаг семи ветров")
    movie = "/sdcard/room-transition.mp4"
    capture = subprocess.Popen(["adb","shell","screenrecord","--time-limit","5","--size","720x1600",movie],
                               stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(.55)
    shell("input", "tap", str((x1+x2)//2), str((y1+y2)//2))
    node("На полку")
    node("Архипелаг семи ветров", exactly=False)
    shot("02-on-table")
    back()
    node("Найти")
    if capture.wait(15) == 0:
        adb("pull", movie, str(out / "room-transition.mp4"))
    # Verify the names and affordances on the original table.
    tap("Играли?")
    node("Ещё не играли")
    back()
    tap("Возраст")
    node("Возраст игрока")
    back()
    _, (dx1, dy1, dx2, dy2) = node("Кубик")
    roll_movie = "/sdcard/room-random.mp4"
    roll_capture = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", "7", "--size", "720x1600", roll_movie],
                                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(.55)
    shell("input", "tap", str((dx1 + dx2) // 2), str((dy1 + dy2) // 2))
    node("Карточка")
    # The selection spotlight must precede the exact same flight used for manual open; save the native footage.
    shot("02-random-result")
    def roll_title():
        return next(el.get("text") for el in tree() if "  ·  20" in el.get("text", ""))
    first_title = roll_title()
    tap("Ещё раз")
    deadline = time.monotonic() + 20
    while time.monotonic() < deadline:
        current = next((el.get("text") for el in tree() if "  ·  20" in el.get("text", "")), None)
        if current and current != first_title:
            break
    else:
        raise AssertionError("A second roll did not open a different game")
    tap("На полку")
    if roll_capture.wait(15) == 0:
        adb("pull", roll_movie, str(out / "room-random.mp4"))
    tap("Картотека")
    node("Башня на закате", exactly=False)
    shot("03-index")
    tap("Башня на закате", exactly=False)
    node("На полку")
    tap("На полку")
    tap("Игроки")
    tap("5 и больше")
    node("Подходит 10")
    shot("04-filters")
    tap("Сбросить")
    tap("Найти")
    tap("Поиск по названию")
    shell("input", "text", "zzzzzzz")
    node("Подходит 0")
    tap("×")
    tap("Демо · игры не записаны в коллекцию")
    node("Твоя полка пока пуста")
    shot("05-empty")
    tap("Добавить")
    shot("06-editor")
    # Use the position of the accessible label to focus the text field.
    tap("Название")
    shell("input", "text", "RoomSmoke42")
    node("RoomSmoke42")
    shot("06-editor-keyboard")
    tap("Сохранить")
    node("RoomSmoke42")
    shell("am", "force-stop", pkg)
    launch()
    node("RoomSmoke42")
    tap("RoomSmoke42")
    node("На полку")
    tap("Карточка")
    tap("Удалить игру")
    node("Удалить игру?")
    tap("Удалить")
    node("Твоя полка пока пуста")
    seed_many()
    launch()
    node("400 в коллекции")
    shot("07-400-games")
    tap("Картотека")
    node("Картотека")
    print("Android launcher, filters, search, catalog transitions, persistence, deletion and 400 games verified offline.")
finally:
    (out / "device.log").write_bytes(adb("logcat", "-d", "-t", "1500", timeout=20))
