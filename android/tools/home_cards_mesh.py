"""Three shallow physical cards from the existing 'Категории' illustration."""
from PIL import Image, ImageChops, ImageDraw, ImageFilter

BORDERS = (
    ((21, 84), (197, 33), (267, 283), (92, 338)),
    ((112, 54), (297, 40), (317, 306), (129, 329)),
    ((207, 67), (390, 99), (336, 356), (154, 325)),
)
BOUNDS = (21, 34, 390, 358)
# Source-space thickness: three cards, not three boards. 16 px with a pale edge read as a torn white rim.
THICKNESS = 11.0
DEPTH_STEP = .87 * THICKNESS / (BOUNDS[3] - BOUNDS[1])


def outline(corners):
    pts = []
    for i, q in enumerate(corners):
        p, r = corners[i-1], corners[(i+1) % 4]
        a = tuple(q[j] + (p[j]-q[j])*.063 for j in range(2))
        b = tuple(q[j] + (r[j]-q[j])*.063 for j in range(2))
        for k in range(7):
            t = k/6
            pts.append(tuple(round((1-t)**2*a[j] + 2*t*(1-t)*q[j] + t*t*b[j], 4) for j in range(2)))
    return pts


def paint_layers(im):
    masks = []
    for p in BORDERS:
        layer = Image.new('L', im.size)
        ImageDraw.Draw(layer).polygon(outline(p), fill=255)
        masks.append(layer)
    alpha = im.getchannel('A')
    for i, card in enumerate(masks):
        paint = im.copy()
        visible = card
        for cover in masks[i+1:]:
            visible = ImageChops.subtract(visible, cover)
        paint.putalpha(ImageChops.multiply(alpha, visible))
        yield paint.crop(BOUNDS)


def surface(i):
    points = outline(BORDERS[i])
    center = tuple(sum(v[j] for v in BORDERS[i])*.25 for j in range(2))
    l,t,r,b = BOUNDS

    def v(x, y, unit, drop):
        x = center[0] + (x - center[0]) * unit
        y = center[1] + (y - center[1]) * unit
        return ((x-l)/(r-l)-.5, .5-(y+drop-t)/(b-t), -.97+.87*(y-t)/(b-t)+i*DEPTH_STEP)

    def q(*vertices):
        return (vertices, tuple((x+.5,.5-y) for x,y,_ in vertices))

    top = [v(x,y,1,0) for x,y in points]
    base = [v(x,y,.996,THICKNESS) for x,y in points]
    ct, cb = v(*center,1,0), v(*center,1,THICKNESS)
    faces, sides = [], []
    for a in range(len(top)):
        b = (a+1)%len(top)
        faces.append(q(ct, top[b], top[a], ct))
        sides.extend((q(top[a], top[b], base[b], base[a]), q(cb, base[a], base[b], cb)))
    return faces, sides


# Bounds in the solid's local X/Z, imported by the felt projection in Kotlin.
CONTACT_X = (-.66, .66)
CONTACT_Z = (-1.13, .08)


def footprints(size):
    alpha = Image.new('L', (size, size))
    pen = ImageDraw.Draw(alpha)
    left, top, right, bottom = BOUNDS
    for i, corners in enumerate(BORDERS):
        projected = []
        for x, y in outline(corners):
            u = (x-left)/(right-left)-.5
            v = -.97+.87*(y-top)/(bottom-top)+i*DEPTH_STEP
            projected.append(tuple((value-lo)/(hi-lo)*(size-1)
                               for value, (lo, hi) in zip((u, v), (CONTACT_X, CONTACT_Z))))
        pen.polygon(projected, fill=255)
    return alpha


def contact_field():
    """Tight contact plus a soft tail away from the key light in felt X/Z."""
    footprint = footprints(96)
    tight = footprint.filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.GaussianBlur(2))
    trailing = Image.new('L', footprint.size)
    # HomeScene light travels along +X, -Y, -Z. Felt atlas Y follows +Z.
    trailing.paste(footprint,(6,-7))
    trailing = trailing.filter(ImageFilter.GaussianBlur(4))
    tight = tight.point(lambda v: round(v*105/255))
    trailing = trailing.point(lambda v: round(v*102/255))
    result = Image.new('RGBA', footprint.size)
    result.putalpha(ImageChops.screen(tight,trailing))
    return result
