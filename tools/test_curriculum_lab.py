import unittest

import curriculum_lab as lab


class CurriculumTests(unittest.TestCase):
    def test_exact_equivalents_and_misconceptions(self):
        self.assertTrue(lab.correct("2.50", (15, 6)))
        self.assertTrue(lab.correct("6/9", (6, 9)))
        for wrong in ("6/15", "9/6", "0.667", "2/0", "6 / 9", "2/3 pages", "2+3"):
            self.assertFalse(lab.correct(wrong, (6, 9)))

    def test_anchoring_does_not_match_partial_digits(self):
        draft = dict(examples=[dict(answer=k) for k in ("2/3", "3/2", "2/5", "5/4", "1/4")],
                     questions=["16 and 9", "9 and 6", "8 and 20"])
        self.assertFalse(lab.score("ratios", "lesson", draft)["passed"])
        draft["questions"][0] = "6 and 9"
        self.assertTrue(lab.score("ratios", "lesson", draft)["passed"])
        self.assertFalse(lab.score("ratios", "qa", {})["passed"])
