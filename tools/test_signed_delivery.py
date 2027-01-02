import unittest
import signed_delivery as d


class SignedDeliveryTests(unittest.TestCase):
    def test_complete_partition_and_faults(self):
        for name in d.METHODS:
            public, edges, hidden = d.split(name)
            points = [v[:2] for v in public+edges+hidden]
            self.assertEqual(len(set(points)), len(points))
            self.assertEqual(len(points), 25 if name in ("opposite", "magnitude") else 169)
            self.assertFalse(d.s.score(d.FAULTS[name], public+edges))
            self.assertTrue(hidden)

    def test_signed_path_crossing_and_renderer_boundaries(self):
        self.assertEqual(d.walk(2, -4), [2, 1, 0, -1, -2])
        self.assertEqual(d.walk(-3, 0), [-3])
        self.assertEqual(d.body(("-", "y", "x"), True), "(0 - value)")
        self.assertEqual(d.body(("-", "y", "x"), False), "(change - start)")
        self.assertRaises(ValueError, d.body, ("+", "x", "x);"), False)
        self.assertRaises(ValueError, d.render, {"end": "x"})
