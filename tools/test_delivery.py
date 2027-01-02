import unittest

import delivery as d


class DeliveryTests(unittest.TestCase):
    def test_partition_and_counterexample(self):
        points = [*d.SAMPLES, *d.EDGES, *d.HIDDEN]
        self.assertCountEqual(points, d.GRID)
        self.assertEqual(d.fit([(2, 2, "1")], [(1, 2, "1/2")])[-1], "CountExplorer.fraction(x, y)")
        self.assertRaises(d.ai.Blocked, d.fit, [(1, 1, "999")], [])

    def test_rejects_invalid_oracle_and_untrusted_operation(self):
        spec = dict(id="math-test", title="Compare", instruction="Change counts.", controls=["A", "B"],
                    labels=["First", "Second"], start=[1, 2], answers={p: ("1", "2") for p in d.GRID})
        self.assertRaises(d.ai.Blocked, d.render, [spec], {"math-test": ("x", "x);")})
        spec["answers"][1, 2] = ("1", "2\"")
        self.assertRaises(d.ai.Blocked, d.check_spec, spec)
