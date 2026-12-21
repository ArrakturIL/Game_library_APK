"""Three shallow physical cards from the existing 'Категории' illustration."""
from PIL import Image, ImageChops, ImageDraw

BORDERS = (
    ((21, 84), (197, 33), (267, 283), (92, 338)),
    ((112, 54), (297, 40), (317, 306), (129, 329)),
    ((207, 67), (390, 99), (336, 356), (154, 325)),
)
BOUNDS = (21, 34, 390, 358)
# Source-space thickness: three cards, not three boards. 16 px with a pale edge read as a torn white rim.
THICKNESS = 16.0
# Depth below the bottom card, down to the felt: a fanned hand lies loose, its shadow shows it.
HEIGHT_ABOVE_FELT = .42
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
        return ((x-l)/(r-l)-.5, .5-(y+drop-t)/(b-t), -.97+.87*(y-t)/(b-t)
                + i*DEPTH_STEP - HEIGHT_ABOVE_FELT*drop/THICKNESS)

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

