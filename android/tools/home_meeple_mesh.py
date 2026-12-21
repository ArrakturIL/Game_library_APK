"""Measured profiles for the original red painted wooden meeple."""
FRONT = [
    (174,150), (179,119), (192,98), (214,88), (236,86), (252,92), (260,108),
    (262,127), (256,142), (285,145), (312,152), (326,164), (331,180),
    (324,192), (309,199), (277,208), (314,288), (316,299), (311,307),
    (248,324), (225,277), (220,270), (187,334), (128,349), (118,346),
    (117,338), (163,231), (129,242), (114,239), (107,231), (109,218),
    (121,203), (174,167),
]
# The source perspective is already in the projection; back axis measured
# between the cap's front and rear highlight at the same point of the curve.
BACK_AXIS = (-38, -39, -.83)


def cross(a, b, c):
    return (b[0]-a[0])*(c[1]-a[1]) - (b[1]-a[1])*(c[0]-a[0])


def triangulate(loop):
    order = list(range(len(loop)))
    signed = sum(x0*y1-y0*x1 for (x0,y0),(x1,y1) in zip(loop,loop[1:]+loop[:1]))
    if signed < 0:
        order.reverse()
    while len(order)>3:
        for i,b in enumerate(order):
            a,c=order[i-1],order[(i+1)%len(order)]
            if cross(loop[a],loop[b],loop[c]) <= 0:
                continue
            if any(min(cross(loop[v],loop[w],loop[k]) for v,w in ((a,b),(b,c),(c,a)))>=0
                   for k in order if k not in (a,b,c)):
                continue
            yield (a,b,c)
            order.pop(i)
            break
        else:
            raise ValueError("self-intersecting or degenerate outline")
    yield tuple(order)


def solid():
    """Four rings and two concave caps, with a shallow eased edge."""
    outer = FRONT if sum(a[0]*b[1]-a[1]*b[0] for a,b in zip(FRONT,FRONT[1:]+FRONT[:1])) > 0 else FRONT[::-1]
    dx, dy, depth = BACK_AXIS

    def ring(inset, t):
        return [((212 + (x-212)*inset + dx*t - 67)/264 - .5,
                 .5 - (195 + (y-195)*inset + dy*t - 47)/306,
                 depth*t) for x,y in outer]

    rings = [ring(.975, 0), ring(1, .065), ring(1, .935), ring(.975, 1)]
    for a,b,c in triangulate(outer):
        yield rings[0][a], rings[0][c], rings[0][b]
        yield rings[-1][a], rings[-1][b], rings[-1][c]
    for front,back in zip(rings, rings[1:]):
        for i in range(len(outer)):
            j = (i+1)%len(outer)
            yield front[i], front[j], back[j]
            yield front[i], back[j], back[i]
