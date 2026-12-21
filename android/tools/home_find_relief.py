"""Relief under the reference lacquer button without repainting its face."""


def _smooth(a, b, x):
    t = min(1, max(0, (x-a)/(b-a)))
    return t*t*(3-2*t)


def height(x, y):
    # A rounded rectangle rather than a circular dome on a rectangular button.
    r = 2*(abs(x)**8 + abs(y)**8)**.125
    brass = .085*_smooth(.60, .83, r)
    bevel = .405*_smooth(.84, 1.005, r)
    return brass-bevel


def plaque_height(x, y):
    # Keep the central wood on the title plane. Only the existing gold
    # molding and silhouette edge bend out of the former painted plane.
    r = 2*(abs(x)**10 + abs(y)**10)**.10
    lip = .055*_smooth(.66, .85, r)
    bevel = .31*_smooth(.86, 1.002, r)
    return lip-bevel


def triangles(nx=40, ny=28, profile=height):
    points = []
    for j in range(ny+1):
        y = j/ny-.5
        row = []
        for i in range(nx+1):
            x = i/nx-.5
            row.append((x, y, profile(x, y)))
        points.append(row)
    for j in range(ny):
        for i in range(nx):
            a,b = points[j][i:i+2]
            d,c = points[j+1][i:i+2]
            yield a,b,c
            yield a,c,d
