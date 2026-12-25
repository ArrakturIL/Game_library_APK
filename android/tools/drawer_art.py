"""The card drawer pulled out (owner, 25.12: «Да, как на склейке»), out of the owner's own drawer, card and divider.

The front keeps the rim, the field and the brass frame of the drawer and gets a slip of paper into the frame; the handle
would take a quarter of the screen and is left out. The card loses the two curls the numbers were written over. The brass
tab is cut from the divider, so it can stand on any place of a card. Each has its height map for the lamp.

    python3 -B android/tools/drawer_art.py DIR   # DIR: room_drawer.png, room_kc_card.png, room_kc_div.png, enlarged four times
"""
import importlib.util
import os
import sys
from pathlib import Path

import cv2
import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
spec = importlib.util.spec_from_file_location("build_relief", Path(__file__).with_name("build-relief.py"))
relief = importlib.util.module_from_spec(spec)
spec.loader.exec_module(relief)

OUT = Path(__file__).resolve().parents[1] / "app/src/main/res/drawable-nodpi"
# The window of the brass frame, in shares of the front: CardDrawer.kt writes the title there.
WINDOW = (.294, .411, .706, .680)


def filled(mask, close=15):
    """The largest piece with its scratches and holes closed."""
    mask = cv2.morphologyEx(mask.astype(np.uint8), cv2.MORPH_CLOSE, np.ones((close, close), np.uint8))
    lines, _ = cv2.findContours(mask, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_NONE)
    return cv2.drawContours(np.zeros_like(mask), [max(lines, key=cv2.contourArea)], -1, 1, -1) > 0


def front(drawer):
    """Rim, brass frame, rim; the field below the frame, with the handle, is cut out."""
    art = drawer[27:1218]
    h, cut = art.shape[0], 600
    top, foot, seam = art[:cut - 32].astype(np.float32), art[h - 150:], 36
    k = np.linspace(0, 1, seam)[:, None, None]
    top[-seam:] = top[-seam:] * (1 - k) + art[h - 150 - seam:h - 150] * k
    img = np.concatenate([top.astype(np.uint8), foot])
    ys, xs = (np.where((img[..., 3] > 120).mean(axis) > .5)[0] for axis in (1, 0))
    img = img[ys[0]:ys[-1] + 1, xs[0]:xs[-1] + 1].copy()
    H, W = img.shape[:2]
    x0, y0, x1, y1 = (round(v) for v in (WINDOW[0] * W, WINDOW[1] * H, WINDOW[2] * W, WINDOW[3] * H))
    zone = np.s_[y0:y1, x0:x1]
    # The paper lies behind the brass: only the dark wood of the window becomes paper.
    hsv = img[zone][..., 2].astype(np.float32)
    seen = np.zeros(img.shape[:2], np.float32)
    seen[zone] = cv2.GaussianBlur(filled(cv2.GaussianBlur(hsv, (0, 0), 2) < 118).astype(np.float32), (0, 0), 1.2)
    y, x = np.mgrid[0:H, 0:W].astype(np.float32)
    t = np.clip((y - y0) / (y1 - y0), 0, 1)[..., None]
    paper = np.array([164, 226, 255], np.float32) * (1 - t) + np.array([124, 198, 244], np.float32) * t
    inside = np.minimum.reduce([x - x0, x1 - x, (y - y0) * .8, (y1 - y) * 1.6])
    paper *= (1 - .55 * np.exp(-np.clip(inside, 0, None) / 13))[..., None]
    img[..., :3] = (img[..., :3] * (1 - seen[..., None]) + paper * seen[..., None]).astype(np.uint8)
    img = cv2.resize(img, (1280, round(1280 * H / W)), interpolation=cv2.INTER_AREA)
    H, W = img.shape[:2]
    solid, fine = img[..., 3] > 120, relief.detail(img, 1.2, 9)
    field = relief.rounded((H, W), (round(.072 * W), round(.158 * H), round(.928 * W), round(.836 * H)), 4)
    gold = relief.brass(img, [(round(.22 * W), round(.23 * H), round(.78 * W), round(.83 * H))])
    slip = relief.rounded((H, W), tuple(round(v) for v in (WINDOW[0] * W, WINDOW[1] * H, WINDOW[2] * W, WINDOW[3] * H)), 3)
    slip &= cv2.cvtColor(img[..., :3], cv2.COLOR_BGR2HSV)[..., 1] < 160
    slip = filled(slip)
    gold = cv2.morphologyEx(filled(gold | slip, 9).astype(np.uint8), cv2.MORPH_OPEN, np.ones((7, 7), np.uint8)) > 0
    gold &= ~slip
    height = np.where(solid, .25 + .45 * relief.rise(solid & ~field, 12) + fine * .35, 0)
    height = np.where(field, .12 + fine * .35, height)
    height = np.where(gold, .26 + .36 * relief.rise(gold, 9) + fine * .5, height)
    height = np.where(slip, .25, height)
    return img, height, gold, np.where(gold, .85, np.where(slip, .05, .45))


def plain_card(card):
    """The corners without a curl, mirrored over the ones that have it."""
    h, w = card.shape[0] // 2, card.shape[1] // 2
    x = np.where(card[..., 3].max(0) > 120)[0]
    img = card[:h * 2, x[0]:x[0] + (x[-1] + 1 - x[0]) // 2 * 2].copy()
    w = img.shape[1] // 2
    y = np.where(img[..., 3].max(1) > 120)[0]
    img = img[y[0]:y[0] + (y[-1] + 1 - y[0]) // 2 * 2]
    h = img.shape[0] // 2
    img[:h, w:] = img[:h, :w][:, ::-1]
    img[h:, :w] = img[h:, w:][:, ::-1]
    img = cv2.resize(img, (1200, 630), interpolation=cv2.INTER_AREA)
    solid, fine = img[..., 3] > 120, relief.detail(img, 1.2, 9)
    # Paper is flat: the fibres stay in the paint, else they show as scratches under the lamp.
    return img, np.where(solid, .55 * relief.rise(solid, 9) + fine * .12, 0), np.zeros_like(solid), np.full(solid.shape, .06)


def tab(divider):
    img = divider[52:226, 478:926].copy()
    H, W = img.shape[:2]
    gold = filled(relief.brass(img))
    # The divider's own rim goes on past the foot of the tab.
    x = np.mgrid[0:H, 0:W][1]
    gold &= (x > 14) & (x < W - 6)
    alpha = cv2.GaussianBlur(gold.astype(np.float32), (0, 0), 1.5)
    img[..., 3] = np.minimum(img[..., 3], (alpha * 255).astype(np.uint8))
    fine = relief.detail(img, 1.2, 9)
    return img, np.where(gold, .25 + .6 * relief.rise(gold, 22) + fine * .3, 0), gold, np.full(gold.shape, .85)


def wood(drawer):
    """A quiet piece of the field, mirrored into a tile without seams."""
    piece = drawer[897:1067, 170:470, :3]
    row = np.concatenate([piece, piece[:, ::-1]], 1)
    return np.concatenate([row, row[::-1]])


def main(source):
    load = lambda name: cv2.imread(os.path.join(source, f"{name}.png"), cv2.IMREAD_UNCHANGED)
    drawer = load("room_drawer")
    made = {"drawer_front": front(drawer), "kc_card": plain_card(load("room_kc_card")), "kc_tab": tab(load("room_kc_div"))}
    for name, thing in made.items():
        cv2.imwrite(str(OUT / f"room_{name}.webp"), thing[0], [cv2.IMWRITE_WEBP_QUALITY, 90])
        relief.RELIEFS[name] = lambda thing=thing: thing
        cv2.imwrite(str(OUT / f"relief_{name}.webp"), relief.build(name), [cv2.IMWRITE_WEBP_QUALITY, 92])
    cv2.imwrite(str(OUT / "room_drawer_wood.webp"), wood(drawer), [cv2.IMWRITE_WEBP_QUALITY, 88])
    for path in sorted(OUT.glob("*drawer_*")) + sorted(OUT.glob("*kc_*")):
        print(path.name, path.stat().st_size // 1024, "KB", cv2.imread(str(path), cv2.IMREAD_UNCHANGED).shape)


if __name__ == "__main__":
    main(sys.argv[1])
