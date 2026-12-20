"""Geometry constraints for the existing painted button and its raised ring."""
import unittest
from math import hypot

from home_round_control import bands


class RoundControlTest(unittest.TestCase):
    def test_uv_keeps_the_same_round_pwa_design_and_center(self):
        mesh=list(bands())
        self.assertEqual(96*7,len(mesh))
        for points, tex in mesh:
            for (x,y,z),(u,v) in zip(points,tex):
                r=hypot(x,y)
                self.assertAlmostEqual(u,x+.5)
                self.assertAlmostEqual(v,.5-y)
                self.assertLessEqual(r,.500001)
                if r<=.36:
                    self.assertEqual(z,0.)
        self.assertAlmostEqual(max(z for points,_ in mesh for x,y,z in points),.091)

    def test_angular_boundary_is_closed(self):
        mesh=list(bands())
        for a in range(0,len(mesh),96):
            self.assertEqual(mesh[a][0][0],mesh[a+95][0][3])
            self.assertEqual(mesh[a][0][1],mesh[a+95][0][2])


if __name__=='__main__':
    unittest.main()
