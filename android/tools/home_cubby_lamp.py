"""Restore the cabinet's original PWA tube and spill on the 3D rear panel."""
from PIL import Image


def painted_cubby_panel(cabinet_row):
    # Coordinates refer to cab_row.webp at its original 643x256 resolution.
    # x=309 begins the middle divider; y=208 begins the wooden ledge.
    if cabinet_row.size != (643, 256):
        raise ValueError("cab_row.webp changed size; recheck the lamp crop")
    wall = cabinet_row.crop((28, 46, 288, 208)).convert("RGB")
    glow = cabinet_row.crop((5, 4, 304, 57)).convert("RGB")
    glow = glow.resize((wall.width, glow.height), Image.Resampling.LANCZOS)
    # The lit region blends back into the exact old rear-wall pixels.
    # Box lighting and shelf geometry are left alone.
    ramp = Image.new("L", (1, glow.height))
    ramp.putdata([round(255 * min(1., (glow.height - 1 - y) / 24.)) for y in range(glow.height)])
    wall.paste(glow, mask=ramp.resize(glow.size, Image.Resampling.NEAREST))
    return wall
