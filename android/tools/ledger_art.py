"""The journal's own pictures out of the owner's paintings: the open book as a phone shows it, and its cover.

A phone held upright sees one page: the right one with the spine at its left. The painted book is wider than it is high,
so both pictures are made longer by mirrored pieces of the same painting, nothing is stretched or drawn anew.

  python3 -B android/tools/ledger_art.py SHARP_DIR   # ledger_open.png and case.png there, four times the size of
                                                     # src/assets/scene; writes res/drawable-nodpi/room_ledger*.webp
"""
import sys
from pathlib import Path

import cv2
import numpy as np

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "android/app/src/main/res/drawable-nodpi"
# The painting: 1200 x 746, spine 578..622, paper from 652 (right of the shadow of the spine) to 1112.
SPINE = 578
LONGER = 290
# The cover in the painted case, its corners from the top left clockwise.
COVER = ((131.5, 525), (410.5, 521), (415.5, 852), (133, 851))
COVER_SIZE = (584, 690)


def longer(img, at, more):
    """[more] rows longer: the piece of half that height from row [at] once back and once forth again."""
    half = more // 2
    piece = img[at:at + half]
    return np.concatenate([img[:at + half], piece[::-1], piece, img[at + half:]])


def unruled(img, k):
    """The journal rules its own lines under its entries: the printed ones would run through them."""
    x0, x1, y0, y1 = (int(v * k) for v in (640, 1090, 85, 660))
    paper = img[y0:y1, x0:x1, :3]
    tall = cv2.getStructuringElement(cv2.MORPH_RECT, (1, int(7 * k) | 1))
    closed = cv2.GaussianBlur(cv2.morphologyEx(paper, cv2.MORPH_CLOSE, tall), (0, 0), .8 * k)
    dark = (closed.astype(np.float32) - cv2.GaussianBlur(paper, (0, 0), .5 * k)).max(axis=2)
    # Only what is dark along the whole line, not the grain of the paper.
    line = cv2.blur(dark, (int(60 * k), 1))
    mask = np.clip((line - 3) / 5, 0, 1)
    mask = cv2.dilate(mask, np.ones((int(3 * k) | 1, 1)))
    mask = cv2.GaussianBlur(mask, (0, 0), .6 * k)[..., None]
    out = img.copy()
    out[y0:y1, x0:x1, :3] = (paper * (1 - mask) + closed * mask).astype(np.uint8)
    return out


def page(painting, k=1):
    """Spine and right page. The left half has no ribbon across the paper, so it is the one that is used, mirrored."""
    book = unruled(painting[:, ::-1], k)[:, int(SPINE * k):]
    return longer(np.ascontiguousarray(book), int(300 * k), int(LONGER * k))


def cover(case, k=1):
    w, h = (int(v * k) for v in COVER_SIZE)
    flat = cv2.getPerspectiveTransform(np.float32(COVER) * k, np.float32([(0, 0), (w, 0), (w, h), (0, h)]))
    lid = cv2.warpPerspective(case[..., :3], flat, (w, h), flags=cv2.INTER_CUBIC)
    lid = longer(lid, int(345 * k), int((746 + LONGER - 690) * k))
    return lid


def main(source):
    read = lambda n: cv2.imread(str(Path(source) / f"{n}.png"), cv2.IMREAD_UNCHANGED)
    for name, img in (("room_ledger", page(read("ledger_open"), 4)), ("room_ledger_cover", cover(read("case"), 4))):
        size = (1000, round(1000 * img.shape[0] / img.shape[1]))
        img = cv2.resize(img, size, interpolation=cv2.INTER_AREA)
        path = RES / f"{name}.webp"
        cv2.imwrite(str(path), img, [cv2.IMWRITE_WEBP_QUALITY, 82])
        print(path.name, size, path.stat().st_size // 1024, "KB")


if __name__ == "__main__":
    main(sys.argv[1])
