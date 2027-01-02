import unittest
from unittest.mock import patch

import counterexamples as c


class CounterexampleTests(unittest.TestCase):
    def test_split_and_grid(self):
        for name in c.TASKS:
            public, edge, hidden = c.split(name)
            points = [v[:2] for v in public+edge+hidden]
            self.assertEqual(len(points), 444)
            self.assertEqual(len(set(points)), 444)
            self.assertIn((0, 1), [v[:2] for v in edge])
            self.assertGreater(len(hidden), 200)
        self.assertEqual(c.reference("percent", 1, 8), 13)
        self.assertEqual(c.reference("roundGrid", 6, 4), 8)
        self.assertEqual(c.reference("spacing", 8, 4), 4)

    def test_one_witness_per_repair_and_duplicate_stop(self):
        prompts = []
        def submit(i, prompt):
            prompts.append(prompt)
            return ["x / y", "(x/y)", "x"][i]
        trace = c.propose("test", [(4, 2, 2)], [(0, 1, 1), (9, 4, 9)], submit)
        self.assertEqual(len(trace), 2)
        self.assertTrue(trace[-1][2])
        self.assertIn("[0,1,1,0]", prompts[1])
        self.assertNotIn("[9,4", prompts[1])
        self.assertIsNone(c.select([(None, None)], trace))

    def test_rejected_text_is_not_replayed_and_budget_is_bounded(self):
        prompts = []
        def submit(i, prompt):
            prompts.append(prompt)
            return ["bad();", "x/y", "x+y", "x"][i]
        trace = c.propose("test", [(1, 2, 1)], [], submit)
        self.assertEqual(len(trace), 3)
        self.assertNotIn("bad", prompts[1])
        self.assertEqual(c.select([("x", None)], trace), "x")

    def test_host_relearns_from_boundary(self):
        with patch.object(c, "deeper", side_effect=["x", "y"]) as search:
            trace = c.host([(2, 2, 2)], [(1, 3, 3)])
        self.assertEqual(trace[-1], ("y", None))
        self.assertEqual(search.call_args.args[0], [(2, 2, 2), (1, 3, 3)])
