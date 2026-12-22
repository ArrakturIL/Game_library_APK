"""The hourglass of the tools with two equal ends (owner, 22.12: «часы так не выглядят… форма»).

The painting has a lid with a knob on top and an upper bulb cut off by it: such a glass cannot be turned over. Its lower
half, from the neck down, is right: a whole bulb standing in a ring on a turned base. The upper half is its reflection.

    python3 android/tools/hourglass_art.py DIR   # DIR/play_hourglass_empty.png: hourglass_empty.webp enlarged four times
"""
import os
import sys

import cv2
import numpy as np

OUT = os.path.join(os.path.dirname(__file__), "../app/src/main/res/drawable-nodpi/play_hourglass_empty.webp")
# In units of the 246 × 500 painting; the same numbers stand in SandShape.kt.
NECK, FOOT = 269, 496.5
WIDTH = 738


def both_ends(painting):
    k = painting.shape[1] / 246
    lower = painting[round(NECK * k):round(FOOT * k)]
    return np.concatenate([lower[::-1], lower])


def main(source):
    img = both_ends(cv2.imread(os.path.join(source, "play_hourglass_empty.png"), cv2.IMREAD_UNCHANGED))
    img = cv2.resize(img, (WIDTH, round(WIDTH * img.shape[0] / img.shape[1])), interpolation=cv2.INTER_AREA)
    cv2.imwrite(OUT, img, [cv2.IMWRITE_WEBP_QUALITY, 90])
    print(img.shape, os.path.getsize(OUT) // 1024, "KB")


if __name__ == "__main__":
    main(sys.argv[1])
