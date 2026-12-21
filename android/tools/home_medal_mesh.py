"""Struck brass medallion with separate rims, sloping field and solid back."""
from math import cos, pi, sin

SEGMENTS = 64
# Radius from the art, depth from the face. The depth reserved by the
# caller is broad enough for props standing on the table, but the disc
# occupies just under a third of it, including front and back bevels.
PROFILE = (
    (.08, -.095), (.34, -.091), (.379, -.073), (.405, -.029),
    (.434, 0), (.478, -.043), (.50, -.104), (.5, -.187),
    (.483, -.246), (.436, -.276), (.13, -.284),
)


def surface():
    rings = [[(radius*cos(i*2*pi/SEGMENTS), radius*sin(i*2*pi/SEGMENTS), z)
              for i in range(SEGMENTS)] for radius,z in PROFILE]
    center = (0,0,PROFILE[0][1])
    back = (0,0,PROFILE[-1][1])
    painted, metal = [], []
    for i in range(SEGMENTS):
        j = (i+1)%SEGMENTS
        painted.append((center,rings[0][i],rings[0][j]))
        for n, (a,b) in enumerate(zip(rings,rings[1:])):
            part = painted if n < 6 else metal
            part.extend(((a[i],b[i],b[j]),(a[i],b[j],a[j])))
        metal.append((back,rings[-1][j],rings[-1][i]))
    return painted,metal
