"""Solid profiles measured against the original brass tabletop hourglass."""
import math

from home_weight_mesh import ANGLES, strips

LEFT, TOP, WIDTH, HEIGHT = 111, 4, 181, 367


def point(x, y, z):
    return (round((x - LEFT) / WIDTH - .5, 8),
            round(.5 - (y - TOP) / HEIGHT, 8), round(z, 8))


def lathe(cx, depth, profile):
    rings = [[point(cx + r * math.cos(a), y + rise * math.sin(a),
                    depth + r / WIDTH * math.sin(a)) for a in ANGLES]
             for y, r, rise in profile]
    for pair in strips(rings):
        for a, b, c in pair:
            yield a, c, b
    for i in (0, -1):
        ring = rings[i]
        center = point(cx, profile[i][0], depth)
        for j, v in enumerate(ring):
            nxt = ring[(j + 1) % len(ring)]
            yield (center, v, nxt) if i == 0 else (center, nxt, v)


def brass():
    yield from lathe(201, -.51, [(72,81,29), (62,87,32), (52,86,33),
                                (44,79,34), (37,68,29), (31,52,23), (29,19,9)])
    yield from lathe(201, -.51, [(329,73,22), (325,88,30), (314,90,31),
                                (304,86,30), (296,80,29), (286,67,23), (282,54,20)])
    for x, z, dy in ((140,-.23,0), (261,-.23,0), (215,-.87,-26)):
        yield from lathe(x, z, [(y + dy, r, max(1, r * .27)) for y, r in [
            (308,11), (303,12), (295,11), (291,7), (246,6), (240,11),
            (231,10), (225,14), (218,14), (209,9), (200,10), (193,6), (104,7), (98,12), (90,11)]])
    for x, y, z in ((145,49,-.26), (258,49,-.26), (201,12,-.85)):
        yield from lathe(x, z, [(y+3,9,3), (y,10,4), (y-3,8,4)])
    for x in (134,267):
        yield from lathe(x, -.26, [(351,8,4), (347,10,4), (340,12,4)])


def glass():
    yield from lathe(201, -.51, [(296,12,4), (290,32,10), (275,47,15), (254,48,14),
                                (237,38,12), (220,20,6), (210,8,3), (199,3,1),
                                (187,8,3), (176,19,6), (158,39,12), (139,49,16),
                                (120,52,16), (105,46,13), (95,29,9)])


def sand():
    yield from lathe(201, -.51, [(190,3,1), (178,9,3), (165,23,8), (147,36,10),
                                (137,43,13), (132,27,8), (130,8,3)])
    yield from lathe(201, -.51, [(289,12,4), (281,29,9), (270,39,12),
                                (263,40,12), (251,20,7), (238,2,1)])
    yield from lathe(201, -.51, [(241,.8,.24), (189,.65,.20)])
