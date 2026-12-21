"""Map the painted die onto the visible faces of a non-flat rounded cube.

Geometry/UV study for the tabletop random filter only. It does not control the roll.
"""
import itertools
import math

from PIL import Image, ImageDraw

AXES = ((128, 77, .36), (0, -144, .30), (-128, 77, .36))
SAMPLES = (-.5, -.47, -.43, -.39, -.2, 0., .2, .39, .43, .47, .5)
RADIUS = .11
CELL, GUTTER = 128, 4


def raw(q):
    return tuple(sum(axis[i]*v for axis,v in zip(AXES,q)) for i in range(3))


def qvertex(face, u, v):
    axis, sign = face
    q = [0., 0., 0.]
    q[axis] = sign*.5
    q[(axis+1)%3] = u
    q[(axis+2)%3] = v
    return tuple(q)


FACES = tuple(itertools.product(range(3), (-1, 1)))


def soft(q):
    core = [max(-.5 + RADIUS, min(.5 - RADIUS, v)) for v in q]
    d = [v-a for v,a in zip(q,core)]
    n = math.sqrt(sum(v*v for v in d))
    return [c + RADIUS*v/n for c,v in zip(core,d)]


# Raw depth is already the depth axis of the painted reference.
def vertex(face, u, v):
    x,y,z = raw(soft(qvertex(face,u,v)))
    return (round((x+1.)/239.5,8), round((-y-3.5)/271.7,8), round(z-.51,8))


def patches():
    spans = tuple(zip(SAMPLES,SAMPLES[1:]))
    for face in FACES:
        for (u0,u1),(v0,v1) in itertools.product(spans,spans):
            corners = [(u0,v0),(u1,v0),(u1,v1),(u0,v1)]
            if face[1] < 0:
                corners.reverse()
            yield face, tuple(corners)


def surface():
    stride = CELL + 2*GUTTER
    for face, corners in patches():
        index = FACES.index(face)
        x0,y0 = index%3*stride+GUTTER, index//3*stride+GUTTER
        points = [vertex(face,u,v) for u,v in corners]
        uv = [((x0+(.5+u)*CELL)/(3*stride), (y0+(.5-v)*CELL)/(2*stride)) for u,v in corners]
        yield points, uv


# Unseen faces do not inherit PWA pips baked into a different face.
def unpainted(pips):
    im=Image.new('RGB',(CELL,CELL),(231,194,129))
    d=ImageDraw.Draw(im)
    socket=((.26,.26),(.74,.26),(.26,.74),(.74,.74),(.5,.5),(.26,.5),(.74,.5))
    for i in pips:
        x,y=(round(v*CELL) for v in socket[i])
        d.ellipse((x-6,y-6,x+6,y+6),fill=(57,34,21))
    return im


def atlas(approved):
    atlas = Image.new('RGB',(3*(CELL+2*GUTTER),2*(CELL+2*GUTTER)),(231,194,129))
    for i,(axis,sign) in enumerate(FACES):
        if sign > 0:
            quad = []
            for u,v in ((-.5,.5),(-.5,-.5),(.5,-.5),(.5,.5)):
                x,y,_ = raw(qvertex((axis,sign),u,v))
                quad.extend((201+x,206+y))
            face = approved.transform((CELL,CELL),Image.Transform.QUAD,quad,Image.Resampling.BICUBIC)
            if axis == 1:
                # The light points down onto the top, on top of the
                # painted highlight. Keep the red pip, but return the
                # cream of the original ivory rather than clipping it.
                top_gain = (.91, .86, .91)
                face = face.point([round(level * gain) for gain in top_gain for level in range(256)])
        else:
            face = unpainted(((0,3),(0,1,2,3,5,6),(0,1,2,3,4))[axis])
        stride=CELL+2*GUTTER
        x,y = i%3*stride, i//3*stride
        atlas.paste(face,(x+GUTTER,y+GUTTER))
        # Replicate edge texels for bilinear filtering near the atlas seams.
        for row in range(stride):
            for col in range(stride):
                if GUTTER <= row < GUTTER+CELL and GUTTER <= col < GUTTER+CELL:
                    continue
                atlas.putpixel((x+col,y+row), face.getpixel((
                    max(0,min(CELL-1,col-GUTTER)), max(0,min(CELL-1,row-GUTTER)))))
    return atlas


if __name__ == '__main__':
    from collections import Counter
    edges=Counter()
    points=set()
    for q, _ in surface():
        points.update(q)
        edges.update(tuple(sorted((a,b))) for a,b in zip(q,q[1:]+q[:1]))
    assert all(n==2 for n in edges.values())
    assert len(points)-len(edges)+600==2
    print(len(points),'unique vertices; 600 quads and an intact closed surface')
