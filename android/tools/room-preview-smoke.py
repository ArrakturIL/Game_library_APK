#!/usr/bin/env python3
"""Actual Android launcher and UI checks. Only use on a throwaway emulator."""
from pathlib import Path
import json
import re
import shlex
import sqlite3
import struct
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
    last = None
    for attempt in range(6):
        try:
            shell("uiautomator", "dump", "--compressed", remote)
            data = adb("exec-out", "cat", remote)
            (out / "last-window.xml").write_bytes(data)
            result = ET.fromstring(data)
            if result.tag == "hierarchy":
                return result.iter("node")
            last = ValueError(f"Unexpected window root {result.tag!r}")
        except (subprocess.CalledProcessError, subprocess.TimeoutExpired, ET.ParseError) as exc:
            last = exc
            detail = getattr(exc, "stderr", b"") or getattr(exc, "output", b"") or b""
            (out / "uiautomator-retries.log").open("a").write(str(exc) + " " + detail.decode(errors="replace")[:200] + "\n")
        time.sleep(.8)
    raise RuntimeError("The Android accessibility tree remained unavailable") from last

def node(text, exactly=True, timeout=42):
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

def open_table_tray(control, title):
    # A cut animation on a software emulator can swallow the first physical tap.
    # Save the failed first result before one retry, rather than silently masking it.
    for attempt in range(2):
        _, bounds = node(control)
        print(f"Tap {control} at {bounds} (attempt {attempt + 1})", flush=True)
        tap(control)
        try:
            node(title, timeout=9)
            return
        except AssertionError:
            shot(f"tray-diagnostic-{control}-{attempt + 1}")
    raise AssertionError(f"Tap on {control!r} did not open {title!r}")

def type_slowly(text):
    # Let Android finish resizing for the keyboard before sending hardware key events.
    # Send one character at a time so the software graphics runner cannot overrun Compose.
    time.sleep(2)
    for char in text:
        shell("input", "text", shlex.quote(char))
        time.sleep(.16)

def shot(name):
    time.sleep(.85)  # Let the frame catch up with the accessibility tree.
    data = adb("exec-out", "screencap", "-p")
    (out / (name + ".png")).write_bytes(data)
    expected = tuple(map(int, size.split("x")))
    pixels = struct.unpack(">II", data[16:24])
    assert pixels == expected, f"Screen is {pixels}, expected {expected}; refusing misleading screenshots"

def back():
    shell("input", "keyevent", "4")

def launch():
    result = shell("am", "start", "-W", "-n", activity)
    if "Error" in result:
        raise AssertionError(result)
    print(result, flush=True)
    time.sleep(2)
    if not (out / "launcher-first-frame.png").exists():
        shot("launcher-first-frame")
    node("Мои игры")

def seed_games(games):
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
            for game in games:
                key = game["id"]
                name = game["title"]
                raw = json.dumps(game, ensure_ascii=False)
                conn.execute("INSERT INTO games (id,libraryId,titleNorm,updatedAt,deletedAt,raw,dirty) VALUES (?, 'mine', ?, 1000, NULL, ?, 1)",
                    (key, name.lower(), raw))
            conn.commit()
            conn.execute("PRAGMA wal_checkpoint(TRUNCATE)")
        shell("run-as", pkg, "rm", "-f", "databases/nastolki-catalog.db-wal", "databases/nastolki-catalog.db-shm")
        adb("shell", "-T", "run-as", pkg, "sh", "-c", "'cat > databases/nastolki-catalog.db'", data=db.read_bytes())

try:
    assert shell("getprop", "ro.kernel.qemu").strip() == "1", "This destructive test is emulator only."
    # The emulator skin sets the framebuffer size, but the guest may boot at mdpi.
    # Set the logical density before installation, leaving the framebuffer alone.
    shell("wm", "density", density)
    display_size = shell("wm", "size")
    display_density = shell("wm", "density")
    display = display_size + display_density
    (out / "display.txt").write_text(display)
    effective_size = display_size.strip().splitlines()[-1].split(": ")[-1]
    effective_density = display_density.strip().splitlines()[-1].split(": ")[-1]
    assert (effective_size, effective_density) == (size, density), (
        f"AVD configuration is not the intended viewport: {display}"
    )
    shell("input", "keyevent", "82")
    # Let the launcher settle before first use rather than resizing the framebuffer mid-boot.
    time.sleep(7)
    apk = next(Path("android/app/build/outputs/apk/composeDemo/debug").glob("*.apk"))
    adb("install", "-r", str(apk), timeout=90)
    shell("pm", "clear", pkg)
    launch()
    shell("cmd", "connectivity", "airplane-mode", "enable")
    node("Полки пока пусты.")
    shot("00-empty")
    reference = json.loads(Path("android/tools/room-reference-games.json").read_text())
    seed_games(reference)
    launch()
    node("Агрикола")
    shot("01-room")
    # Reproduce owner's non-interactive-shelf symptom with more rows than the window can show.
    w, h = map(int, size.split("x"))
    shell("input", "swipe", str(w//2), str(h*51//100), str(w//2), str(h*23//100), "520")
    time.sleep(2.5)  # Let the snap animation settle before selecting a box.
    end = time.monotonic() + 18
    tail = {g["title"] for g in reference[24:34]}
    while time.monotonic() < end:
        candidates = []
        for el in tree():
            label = el.get("content-desc")
            if label not in tail or el.get("clickable") != "true":
                continue
            x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", el.get("bounds", "")))
            if (y2 - y1) >= h * .065 and y1 > h * .20 and y2 < h * .62:
                candidates.append((abs((y1 + y2) / 2 - h * .42), label, (x1, y1, x2, y2)))
        if candidates:
            _, below, hit = min(candidates)
            break
    else:
        raise AssertionError("The cabinet could not scroll to a fully visible lower game.")
    shot("01-scrolled")
    _, stable = node(below)
    assert stable == list(hit), f"Cabinet was still moving: {hit} → {stable}"
    x1, y1, x2, y2 = stable
    print(f"Opening lower shelf game {below} at {stable}", flush=True)
    shell("input", "tap", str((x1+x2)//2), str((y1+y2)//2))
    node("На полку")
    node(below)
    shot("05-on-table")
    back()
    node("Найти")

    baseline_controls = {name: node(name)[1] for name in ("игроки", "возраст", "категории", "случайно")}
    node("+")
    for age in ("8+", "10+", "12+"):
        open_table_tray("возраст", "Младшему игроку")
        tap(age)
        # Tray is gone and the number is painted inside the same interactive age token.
        el, badge = node(age)
        token = baseline_controls["возраст"]
        assert el.get("text") == age and token[0] <= badge[0] < badge[2] <= token[2]
        assert token[1] <= badge[1] < badge[3] <= token[3], "Number is not on the age token"
        if age == "10+":
            shot("04-age-selected")
    tap("сбросить")
    node("+")
    assert baseline_controls == {name: node(name)[1] for name in baseline_controls}
    open_table_tray("игроки", "Сколько игроков")
    shot("03-filter-tray")
    back()
    open_table_tray("категории", "Категории")
    tap("стратегия")
    node("готово")  # Categories are multi-select; the tray must stay open.
    shot("04-category-tray")
    tap("любые")

    shell("am", "force-stop", pkg)
    shell("pm", "clear", pkg)
    launch()
    node("Полки пока пусты.")
    tap("Добавить")
    w, h = map(int, size.split("x"))
    shell("input", "swipe", str(w//2), str(h*68//100), str(w//2), str(h*39//100), "380")
    tap("Вручную")
    shot("08b-editor")
    tap("Поле: Название")
    type_slowly("RoomSmoke42")
    node("RoomSmoke42")
    shot("08b-editor-keyboard")
    tap("Поставить на полку")
    node("RoomSmoke42")
    shell("am", "force-stop", pkg)
    launch()
    tap("RoomSmoke42")
    node("На полку")
    tap("Править игру")
    node("Правка игры")
    w, h = map(int, size.split("x"))
    for _ in range(8):
        try:
            node("Удалить игру", timeout=1)
            break
        except AssertionError:
            shell("input", "swipe", str(w*73//100), str(h*78//100), str(w*73//100), str(h*36//100), "450")
    shot("08b-editor-delete")
    tap("Удалить игру")
    node("Удалить игру?")
    tap("Удалить")
    node("Полки пока пусты.")

    seed_games(reference)
    launch()
    node("Агрикола")

    tap("Найти")
    tap("Поиск по названию")
    type_slowly("zzzzzzz")
    node("Подходит 0", exactly=False)
    shot("02-search-empty")
    tap("×")

    _, (dx1, dy1, dx2, dy2) = node("случайно")
    roll_movie = "/sdcard/room-random.mp4"
    capture = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", "7", "--size", "720x1600", roll_movie],
                               stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(.45)
    shell("input", "tap", str((dx1 + dx2) // 2), str((dy1 + dy2) // 2))
    node("На полку")
    known = {g["title"] for g in reference}
    def roll_title():
        return next((el.get("text") for el in tree() if el.get("text") in known), None)
    first = roll_title()
    assert first
    shot("05-random-result")
    tap("Ещё раз")
    end = time.monotonic() + 20
    while time.monotonic() < end:
        current = roll_title()
        if current and current != first:
            break
    else:
        raise AssertionError("A second roll did not open a different game")
    tap("На полку")
    if capture.wait(15) == 0:
        adb("pull", roll_movie, str(out / "room-random.mp4"))

    tap("Картотека")
    node("Агрикола", exactly=False)
    shot("06-index")
    back()
    tap("Добавить")
    node("Через ИИ по фото полок")
    shot("07-add")
    tap("Через ИИ по фото полок")
    node("Скопировать промпт")
    shot("08-import")
    tap("Вставить текст")
    tap("Ответ ИИ или JSON")
    raw = '{"games":[{"title":"RoomImported"}]}'
    type_slowly(raw)
    node("RoomImported", exactly=False)
    back()  # Hide the soft keyboard before confirming the preview.
    tap("Проверить список")
    node("Новые: 1", exactly=False)
    tap("Поставить на полку")
    node("Игр в библиотеке: 44", exactly=False)
    tap("Профиль")
    node("Логин")
    shot("09-profile")
    back()
    tap("Полки: Мои игры")
    node("Общие библиотеки")
    shot("10-shelves")
    back()
    tap("Инструментарий")
    node("Кубики")
    shot("11-tools")
    tap("Кубики")
    tap("Бросить", exactly=False)
    back()
    node("Часы")
    back()
    node("Найти")

    games = [{"id": f"qa-collection-{n}", "title": f"Настольная игра {n:03d}: длинное русское название", "year": 2025,
              "source": "manual", "createdAt": 1000, "updatedAt": 1000, "categories": [], "barcodes": []}
             for n in range(1, 401)]
    seed_games(games)
    launch()
    node("Игр в библиотеке: 444", exactly=False)
    shot("12-400-games")
    tap("Картотека")
    node("Картотека")
    print("Verified actual cabinet swipe and tap, two rolls, age, controls, forms, persistence, import and 444 games offline.")

finally:
    try:
        (out / "device.log").write_bytes(adb("logcat", "-d", "-t", "1500", timeout=15))
    except (subprocess.CalledProcessError, subprocess.TimeoutExpired) as exc:
        (out / "device.log").write_text(f"Could not read device log: {exc}\n")
