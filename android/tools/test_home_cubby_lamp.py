"""Checks for the original painted cabinet tube and the unchanged wood below it."""
from pathlib import Path
import unittest

from PIL import Image, ImageChops

from home_cubby_lamp import painted_cubby_panel


class CubbyLampTest(unittest.TestCase):
    def test_original_tube_with_no_seam_in_lower_wall(self):
        source = Path(__file__).resolve().parents[2] / 'src/assets/scene/cab_row.webp'
        with Image.open(source) as row:
            old_wall = row.crop((28, 46, 288, 208)).convert('RGB')
            panel = painted_cubby_panel(row)
        self.assertEqual((260, 162), panel.size)
        self.assertIsNone(ImageChops.difference(
            old_wall.crop((0, 53, 260, 162)), panel.crop((0, 53, 260, 162)),
        ).getbbox())
        spans = []
        for y in range(24):
            spans.append(sum(
                r >= 245 and g >= 175 and b >= 105
                for r, g, b in (panel.getpixel((x, y)) for x in range(panel.width))
            ))
        self.assertIn(max(spans), range(180, 251))

    def test_rejects_changed_source_dimensions(self):
        with self.assertRaisesRegex(ValueError, 'changed size'):
            painted_cubby_panel(Image.new('RGB', (100, 100)))


if __name__ == '__main__':
    unittest.main()
