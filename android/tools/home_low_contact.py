"""Local felt occlusion for props too close to show a broad directional shadow."""
from PIL import Image, ImageDraw, ImageFilter

import home_age_mesh


def _field(outline, x_span, z_span, strength):
    size = 96
    mask = Image.new('L', (size, size))
    points = [((x-x_span[0])/(x_span[1]-x_span[0])*(size-1),
               (z-z_span[0])/(z_span[1]-z_span[0])*(size-1)) for x,z in outline]
    ImageDraw.Draw(mask).polygon(points, fill=255)
    alpha = mask.filter(ImageFilter.MaxFilter(9)).filter(ImageFilter.GaussianBlur(4))
    shade = Image.new('RGBA', mask.size)
    shade.putalpha(alpha.point(lambda v: round(v*strength/255)))
    return shade


def each_field():
    from math import cos, sin, tau
    # Actual foot projections in the solid's local X/Z. Match the bounds
    # in HomeWeightPlacement.kt. The mesh is laid on the same felt plane.
    age = []
    for x, y in home_age_mesh.CORNERS:
        u, _, z = home_age_mesh._point(x, y, .972, home_age_mesh.THICKNESS)
        age.append((u, z))
    yield ('Age',), _field(age, (-.60,.60), (-1.10,-.10), 85)

    def oval(rx, cz, rz):
        return [(rx*cos(i*tau/40), cz+rz*sin(i*tau/40)) for i in range(40)]

    yield ('Played','Owner'), _field(oval(.24,-.235,.067), (-.42,.42), (-.40,-.08), 90)
    yield ('Die',), _field(oval(.335,-.835,.342), (-.53,.53), (-1.35,-.32), 92)
