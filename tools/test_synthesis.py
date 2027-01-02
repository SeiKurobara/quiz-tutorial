import unittest

import synthesis as s


class SynthesisTests(unittest.TestCase):
    def test_reject_foreign_tokens_and_unbounded_expressions(self):
        for text in ["x; exit()", "x**y", "x//y", "max(x)", "x.y", "x[0]", "101", "x # ignored",
                     "x+" * 32 + "y", "min(x,y,x)", "x\n", "0x10", "y << 3"]:
            with self.subTest(text=text):
                self.assertRaises(ValueError, s.parse, text)
        self.assertRaises(ValueError, s.java, ("+", "x", "user string"))

    def test_java_semantics_and_fail_closed(self):
        self.assertEqual(s.calculate(s.parse("(x-y)/2"), 0, 3), -1)
        self.assertEqual(s.calculate(s.parse("(x-y)%2"), 0, 3), -1)
        self.assertFalse(s.score(s.parse("y/x"), [(0, 1, 0)]))
        self.assertFalse(s.score(s.parse("*".join(["100"]*10)), [(1, 1, 0)]))
        self.assertEqual(s.java(s.parse("min(x+2,y)")), "Math.min((x + 2L), y)")

    def test_public_fit_can_fail_independent_domain(self):
        candidate = s.search([(0, 1, 0), (1, 2, 1)])
        self.assertTrue(s.score(candidate, [(0, 1, 0), (1, 2, 1)]))
        self.assertFalse(s.score(candidate, list(s.cases("wrap"))))
        for name in s.TASKS:
            values = list(s.cases(name))
            self.assertEqual(len(values), 90 if name == "checkpoint" else 588)
            self.assertTrue(any(v[:2] not in s.SAMPLES for v in values))
