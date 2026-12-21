import unittest
import home_cards_mesh as cards

class ContactDirection(unittest.TestCase):
    def test_soft_tail_bias_points_right_and_away_like_filament_light(self):
        # Outside the card footprints, the halo must extend farther along (+x,-z).
        core = cards.footprints(96)
        width, height = core.size
        alpha = cards.contact_field().getchannel('A')
        hands=[(x,y) for y in range(height) for x in range(width) if core.getpixel((x,y))]
        cx,cy=(sum(v[i] for v in hands)/len(hands) for i in range(2))
        points=[(x,y,alpha.getpixel((x,y))) for y in range(height) for x in range(width)
                if not core.getpixel((x,y)) and alpha.getpixel((x,y))>6]
        forward=sum(a for x,y,a in points if (x-cx)-(y-cy)>0)
        backward=sum(a for x,y,a in points if (x-cx)-(y-cy)<0)
        self.assertGreater(forward/backward,1.4)
        self.assertLessEqual(alpha.getextrema()[1],166)
        for pos in [(0,0),(95,0),(0,95),(95,95)]:
            self.assertEqual(alpha.getpixel(pos),0)
