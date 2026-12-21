"""Recess the PWA control's walnut center behind a raised brass rim."""
from math import cos, sin, tau

# Radius in units of the normalized image radius, with relative height.
PROFILE = ((0., .0), (.72, .0), (.81, .008), (.865, .032),
           (.904, .072), (.947, .091), (.978, .058), (1., 0.))


def bands(sides=96):
    if sides < 12:
        raise ValueError("not enough segments for a round control")
    rings = [[(radius*.5*cos(i*tau/sides), radius*.5*sin(i*tau/sides), height)
              for i in range(sides)] for radius,height in PROFILE]
    for inner, outer in zip(rings,rings[1:]):
        for i in range(sides):
            j=(i+1)%sides
            points=[inner[i],outer[i],outer[j],inner[j]]
            yield points, [(x+.5,.5-y) for x,y,_ in points]
