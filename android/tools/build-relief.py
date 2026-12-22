#!/usr/bin/env python3
"""Relief maps of the painted sheets: how high every point stands, what is metal, what is polished.

The app lights the same painting with them (ui/relief/Relief.kt), so a frame, a card or a folder throws its shadow and
catches the lamp as a thing does, and the picture itself stays the owner's. One map per painting, half its size:
red = height, green = metal, blue = polish.

  pip install opencv-python-headless numpy
  python3 -B android/tools/build-relief.py            # writes res/drawable-nodpi/relief_*.webp
"""
import os
import sys
from pathlib import Path

import cv2
import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import ledger_art

ROOT = Path(__file__).resolve().parents[2]
ART = ROOT / "src/assets/scene"
OUT = Path(os.environ.get("RELIEF_OUT", ROOT / "android/app/src/main/res/drawable-nodpi"))


def painting(name):
    img = cv2.imread(str(ART / f"{name}.webp"), cv2.IMREAD_UNCHANGED)
    if img is None:
        sys.exit(f"no painting {name}")
    if img.shape[2] == 3:
        img = np.dstack([img, np.full(img.shape[:2], 255, np.uint8)])
    return img


def clean(mask, close=5, least=60):
    """Closes pinholes and drops specks."""
    m = cv2.morphologyEx(mask.astype(np.uint8), cv2.MORPH_CLOSE, np.ones((close, close), np.uint8))
    n, labels, stats, _ = cv2.connectedComponentsWithStats(m)
    keep = np.zeros(n, bool)
    keep[1:] = stats[1:, cv2.CC_STAT_AREA] >= least
    return keep[labels]


def brass(img, boxes=None, least=300):
    """Gold paint: far more red than blue, but greener than the wood and the lacquer. [boxes]: where to look."""
    b, g, r = (cv2.GaussianBlur(img[..., i], (3, 3), 0).astype(np.float32) for i in range(3))
    top = np.maximum(r, 1)
    found = (img[..., 3] > 120) & (r > 88) & (g / top > .49) & (b / top < .38)
    if boxes:
        near = np.zeros_like(found)
        for x0, y0, x1, y1 in boxes:
            near[y0:y1, x0:x1] = True
        found &= near
    return clean(found, close=7, least=least)


def rise(mask, width):
    """0 at the edge of [mask], 1 [width] pixels inside, rounded like a planed edge."""
    d = cv2.distanceTransform(np.pad(mask.astype(np.uint8), 1), cv2.DIST_L2, 5)[1:-1, 1:-1]
    t = np.clip(d / width, 0, 1)
    return np.sqrt(1 - (1 - t) ** 2)


def detail(img, size=3.0, wide=18.0):
    """The painter's own light and dark, without the large gradients: grain, ornament, stitches."""
    lum = cv2.cvtColor(img[..., :3], cv2.COLOR_BGR2GRAY).astype(np.float32) / 255
    return cv2.GaussianBlur(lum, (0, 0), size) - cv2.GaussianBlur(lum, (0, 0), wide)


def rounded(shape, box, radius):
    m = np.zeros(shape, np.uint8)
    x0, y0, x1, y1 = box
    cv2.rectangle(m, (x0 + radius, y0), (x1 - radius, y1), 1, -1)
    cv2.rectangle(m, (x0, y0 + radius), (x1, y1 - radius), 1, -1)
    for x in (x0 + radius, x1 - radius):
        for y in (y0 + radius, y1 - radius):
            cv2.circle(m, (x, y), radius, 1, -1)
    return m > 0


def traced(img, outlines, band=4):
    """The metal inside hand-drawn [outlines], its edge found by the colours within [band] pixels of the line."""
    shape = img.shape[:2]
    inside = np.zeros(shape, np.uint8)
    for line in outlines:
        cv2.fillPoly(inside, [np.round(line).astype(np.int32)], 1)
    kernel = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * band + 1, 2 * band + 1))
    sure, wide = cv2.erode(inside, kernel), cv2.dilate(inside, kernel)
    marks = np.full(shape, cv2.GC_BGD, np.uint8)
    marks[wide > 0] = cv2.GC_PR_BGD
    marks[inside > 0] = cv2.GC_PR_FGD
    marks[sure > 0] = cv2.GC_FGD
    cv2.grabCut(np.ascontiguousarray(img[..., :3]), marks, None, np.zeros((1, 65)), np.zeros((1, 65)), 4, cv2.GC_INIT_WITH_MASK)
    found = (marks == cv2.GC_FGD) | (marks == cv2.GC_PR_FGD)
    return clean(found, close=5, least=200)


def mirrored(line, w, h):
    """The same corner in all four corners of a [w] x [h] painting; [h] may be a pair: where the top and bottom edges are."""
    top, bottom = h if isinstance(h, tuple) else (0, h)
    line = np.asarray(line, np.float32) + (0, top)
    flip = lambda p, fx, fy: np.dstack([w - p[:, 0] if fx else p[:, 0], bottom + top - p[:, 1] if fy else p[:, 1]])[0]
    return [flip(line, fx, fy) for fx in (0, 1) for fy in (0, 1)]


# Traced over the paintings enlarged three times.
SCROLL = np.array([(100, 188), (165, 210), (250, 195), (330, 182), (400, 190), (445, 220), (460, 250), (448, 282), (420, 295),
                   (395, 290), (385, 268), (400, 250), (385, 238), (345, 245), (290, 285), (255, 330), (243, 370), (252, 415),
                   (200, 412), (150, 435), (115, 480), (100, 510), (102, 535), (122, 570), (110, 578), (85, 565), (60, 530),
                   (50, 470), (60, 410), (85, 360), (105, 310), (110, 250)]) / 3.
CAP = np.array([(0, 0), (243, 0), (243, 75), (185, 95), (130, 140), (95, 180), (75, 240), (0, 248)]) / 3.1
JAWS = np.array([(105, 188), (512, 188), (512, 165), (500, 147), (440, 130), (385, 112), (375, 75), (352, 68), (340, 25), (310, 4),
                 (278, 25), (266, 68), (245, 75), (236, 112), (180, 130), (118, 147), (106, 165)], np.float32)
CLIP = np.array([(398, 378), (398, 628), (350, 625), (305, 595), (282, 545), (277, 500), (282, 455), (305, 410), (350, 380)]) / 2.727 + (680, 0)


def panel():
    """The paper lies lowest, the wooden frame stands round it, the brass corners on the frame."""
    img = painting("panel")
    solid, fine = img[..., 3] > 120, detail(img)
    gold = traced(img, mirrored(SCROLL, 800, (0, 1121)))
    frame = solid & ~rounded(solid.shape, (47, 84, 753, 1037), 36)
    h = np.where(frame, .55 * rise(frame, 13) + fine * .15, 0)
    h = np.where(gold, .42 + .5 * rise(gold, 11) + fine * .5, h)
    return img, h, gold, np.where(gold, .85, .35 * frame)


def plaque(name="plaque"):
    img = painting(name)
    solid, gold, fine = img[..., 3] > 120, brass(img), detail(img)
    gold |= rim(solid, 11)
    h = np.where(solid, .30 + fine * .15, 0)
    h = np.where(gold, .30 + .6 * rise(gold, 7) + fine * .45, h)
    return img, h, gold, np.where(gold, .85, .3)


def scorepad():
    """A board, a pad of paper on it, the brass clip over both."""
    img = painting("scorepad")
    k = img.shape[1] / 620.
    solid, fine = img[..., 3] > 120, detail(img, 1.3, 10)
    box = lambda x0, y0, x1, y1: tuple(int(round(v * k)) for v in (x0, y0, x1, y1))
    sheet = rounded(solid.shape, box(45, 166, 575, 887), 9)
    gold = traced(img, [JAWS * k]) | brass(img, [box(180, 90, 440, 140)], least=60)
    gold[box(0, 192, 0, 0)[1]:] = False
    h = np.where(solid, .16 * rise(solid, 9) + fine * .3, 0)
    h = np.where(sheet, .16 + .14 * rise(sheet, 6), h)
    h = np.where(gold, .4 + .55 * rise(gold, 16) + fine * .3, h)
    return img, h, gold, np.where(gold, .85, np.where(sheet, .08, .4))


def note():
    img = painting("note")
    solid, fine = img[..., 3] > 120, detail(img, 1.4, 12)
    return img, np.where(solid, .5 * rise(solid, 5) + fine * .8, 0), np.zeros_like(solid), np.full(solid.shape, .08)


def medal():
    img = painting("medal")
    solid, fine = img[..., 3] > 120, detail(img, 1.0, 6)
    return img, np.where(solid, .35 + .35 * rise(solid, 9) + fine * 1.4, 0), solid, np.full(solid.shape, .8)


def rim(solid, width):
    """The outer [width] pixels of a thing that has a metal edge all the way round."""
    d = cv2.distanceTransform(np.pad(solid.astype(np.uint8), 1), cv2.DIST_L2, 5)[1:-1, 1:-1]
    return solid & (d < width)


def button(name, inner, dome):
    """A brass ring with a wooden or lacquered middle; [dome]: how far the middle swells."""
    img = painting(name)
    solid, gold, fine = img[..., 3] > 120, brass(img, least=150), detail(img)
    gold |= rim(solid, 11)
    middle = solid & ~gold
    h = np.where(solid, inner + dome * rise(middle, 34) + fine * .05, 0)
    h = np.where(gold, .45 + .5 * rise(gold, 7) + fine * .4, h)
    return img, h, gold, np.where(gold, .85, .95 if dome > .2 else .3)


def card(name):
    img = painting(name)
    solid, fine = img[..., 3] > 120, detail(img, 1.2, 9)
    tab = np.zeros_like(solid)
    if name == "kc_div":
        tab[:54, 110:240] = solid[:54, 110:240]
    h = np.where(solid, .55 * rise(solid, 5) + fine * .5, 0)
    h = np.where(tab, .55 + .45 * rise(tab, 9) + fine * .3, h)
    return img, h, tab, np.where(tab, .85, .12)


def folder():
    """Leather boards, a page on each, three pockets with brass clips, a brass plate for the name."""
    img = painting("folder")
    shape, fine = img.shape[:2], detail(img, 1.3, 10)
    pages = rounded(shape, (47, 46, 688, 886), 24) | rounded(shape, (772, 46, 1409, 886), 24)
    pockets = np.zeros(shape, bool)
    for y0, y1 in ((80, 306), (337, 563), (595, 826)):
        pockets |= rounded(shape, (812, y0, 1389, y1), 26)
    gold = traced(img, mirrored(CAP, 1457, 940) + [CLIP + (0, y) for y in (0, 257, 516)]) | brass(img, [(216, 76, 520, 146)])
    leather = ~pages
    h = np.where(leather, .5 * rise(leather, 12) + fine * .7, .04 + .12 * rise(pockets, 5) * pockets + fine * .35)
    h = np.where(gold, np.where(leather, .5, .2) + .4 * rise(gold, 9) + fine * .4, h)
    return img, h, gold, np.where(gold, .85, np.where(leather, .4, .1))


def ledger():
    """The journal open on the table: leather boards, a block of paper that swells towards the spine, brass corners."""
    img = ledger_art.page(painting("ledger_open"))
    shape, fine = img.shape[:2], detail(img, 1.3, 10)
    solid = img[..., 3] > 120
    x = np.arange(shape[1], dtype=np.float32)[None] - (622 - ledger_art.SPINE)
    paper = rounded(shape, (40, 27, 565, shape[0] - 26), 22)
    paper[:, :40] = False
    spine = np.zeros(shape, bool)
    spine[:, :40] = solid[:, :40]
    low = shape[0]
    gold = brass(img, [(520, 0, 622, 56), (582, 0, 622, 90), (520, low - 58, 622, low), (582, low - 92, 622, low)], least=60) & ~paper
    swell = .10 * np.exp(-np.clip(x, 0, None) / 40.) + .12 * np.clip((565 - 40 - x) / 34., 0, 1)
    h = np.where(solid, .22 * rise(solid, 8) + fine * .5, 0)
    # No grain: on such an even height every step of it would show as a scratch.
    h = np.where(paper, .24 + swell, h)
    h = np.where(spine, .30 + .22 * np.sqrt(np.clip(1 - ((x + 22) / 22.) ** 2, 0, 1)) + fine * .5, h)
    h = np.where(gold, .34 + .3 * rise(gold, 7) + fine * .4, h)
    return img, h, gold, np.where(gold, .85, np.where(paper, .08, .4))


def ribbon():
    """A bookmark: thin cloth with a hem, its weave and stitches out of the painting."""
    img = ledger_art.ribbon(cv2.resize(painting("ledger_open"), None, fx=4, fy=4, interpolation=cv2.INTER_CUBIC), 4)
    solid, fine = img[..., 3] > 120, detail(img, 1.6, 14)
    return img, np.where(solid, .45 * rise(solid, 16) + fine * 1.6, 0), np.zeros_like(solid), np.full(solid.shape, .3)


def sharp(size, thing, box=None):
    """As large as the sharper picture the app shows; with a box only that piece of it."""
    x0, y0, x1, y1 = box or (0, 0, None, None)
    return lambda: [cv2.resize(np.asarray(a, np.float32)[y0:y1, x0:x1], size, interpolation=cv2.INTER_CUBIC) for a in thing()]


RELIEFS = {
    "panel": panel, "plaque": plaque, "nameplate": lambda: plaque("nameplate"),
    "scorepad": scorepad, "note": note, "medal": medal, 
    # The app shows one folder with its spine on the left; the page with the name plate is a sheet lying in it.
    "folder": sharp((1414, 1762), folder, (703, 0, 1457, 940)), "folder_page": sharp((1202, 1575), folder, (47, 46, 688, 886)),
    "ledger": sharp((1000, 1666), ledger), "ribbon": sharp((260, 260), ribbon),
    "kc_card": sharp((1200, 630), lambda: card("kc_card")), "kc_div": sharp((1200, 720), lambda: card("kc_div")),
    "roundbtn": lambda: button("roundbtn", .2, .08), "redbtn": lambda: button("redbtn", .3, .45),
}


def build(name):
    img, height, metal, polish = RELIEFS[name]()
    h = cv2.GaussianBlur(np.clip(height, 0, 1).astype(np.float32), (0, 0), 1.2)
    m = cv2.GaussianBlur(np.asarray(metal, np.float32), (0, 0), 1.0)
    p = cv2.GaussianBlur(np.asarray(polish, np.float32), (0, 0), 1.0)
    out = np.dstack([p, m, h])  # OpenCV writes blue first: height ends up red
    size = (img.shape[1] // 2, img.shape[0] // 2)
    out = cv2.resize(out, size, interpolation=cv2.INTER_AREA)
    return (np.clip(out, 0, 1) * 255 + .5).astype(np.uint8)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name in sys.argv[1:] or RELIEFS:
        path = OUT / f"relief_{name}.webp"
        cv2.imwrite(str(path), build(name), [cv2.IMWRITE_WEBP_QUALITY, 101 if name in ("ledger", "ribbon") else 92])
        print(f"{path.name}: {path.stat().st_size // 1024} KB")


if __name__ == "__main__":
    main()
