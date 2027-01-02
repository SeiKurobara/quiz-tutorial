import unittest
from unittest.mock import Mock

import host_first as h


class HostFirstTests(unittest.TestCase):
    def test_partition_is_disjoint_and_complete(self):
        self.assertEqual(len(h.tasks.TASKS), 20)
        for name in h.tasks.TASKS:
            public, boundary, hidden = h.tasks.partition(name)
            inputs = [(x, y) for x, y, _ in public+boundary+hidden]
            self.assertEqual(len(inputs), 656)
            self.assertEqual(len(set(inputs)), 656)
            self.assertGreater(len(hidden), 300)

    def test_exact_rounding_lowering(self):
        node = h.expression("round", "x", "y")
        for y in range(1, 17):
            for x in range(641):
                expected = h.tasks.nearest(x, y)
                self.assertEqual(h.rounded(x, y), expected)
                self.assertEqual(h.s.calculate(node, x, y), expected)

    def test_selects_distinct_distant_failures(self):
        cases = [(0, 1, 5), (1, 1, 3), (2, 1, 3), (40, 16, 1), (20, 8, 1)]
        self.assertEqual(h.witnesses(0, cases), [cases[0], cases[3], cases[4]])
        self.assertEqual(h.witnesses(("/", "x", 0), cases[:1]), cases[:1])

    def test_zero_is_valid_and_failed_proposal_never_retries(self):
        submit = Mock(return_value="x / y")
        self.assertEqual(h.choose([(0, [])], [(0, 1, 0)], [], submit), 0)
        submit.assert_not_called()
        public, boundary = [(1, 1, 1)], [(2, 2, 2), (3, 2, 3)]
        self.assertIsNone(h.choose([("y", boundary[1:]), (None, [])], public, boundary, submit))
        submit.assert_called_once_with(public+boundary[1:])

    def test_no_reselection_on_unseen_failure(self):
        submit = Mock(return_value="x")
        node = h.choose([("y", [])], [(1, 1, 1)], [], submit)
        self.assertFalse(h.s.score(node, [(2, 1, 2)]))
        submit.assert_not_called()
