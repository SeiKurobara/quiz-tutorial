from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import local_ai as ai
import qualification as q
import reliability as r


class ReliabilityTests(unittest.TestCase):
    def test_java_matches_all_formula_families_and_rejects_text(self):
        candidates = [(q.RULES[0], dict(offset=1, factor=1, bias=0, divisor=250)),
                      (q.RULES[1], dict(first=80, last=100)),
                      (q.RULES[3], dict(boundary=3, below=4, above=5)),
                      (q.RULES[8], dict(code=109, acceptCapital=False))]
        vectors = dict(level=[1+x//250 for x in range(1001)], pass_=[int(x >= 80) for x in range(101)],
                       band=[4, 4, 4, 5, 5, 5, 5], badge=[int(x == 109) for x in range(128)])
        vectors["pass"] = vectors.pop("pass_")
        self.assertEqual(r.java_check(candidates, vectors), 2474)
        with patch.object(r.subprocess, "run") as run:
            candidates[0][1]["bias"] = "exec"
            self.assertRaises(ValueError, r.java_check, candidates, vectors)
            run.assert_not_called()

    def test_guided_assignment_preserves_fixed_fields_and_rejects_wrong_rounding(self):
        rule = q.RULES[2]
        values = [(100*x + 8)//16 for x in range(17)]
        task, example = r.assignment(rule, "repair", True, None)
        self.assertIn("Math.round", task)
        self.assertNotIn("LEVEL_XP", task)
        self.assertEqual(set(example), {"bias"})
        with self.assertRaisesRegex(ValueError, "half a divisor"):
            r.check(rule, values, "repair", True, {"bias": 0})
        r.check(rule, values, "repair", True, {"bias": 8})

    def test_stage_replay_requires_same_predecessor_and_matching_submission(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp)
            args = ("test", q.RULES[1], [int(x >= 80) for x in range(101)], "qa", q.PRIMARY,
                    400, True, "prior", {"first": 80, "last": 100}, ["dir", "branch", "head"])
            def generate(route, task, revision, tool, example, validate, events, **kwargs):
                data = {"input": 80, "expected": 1}
                events.append(dict(model=q.PRIMARY, digest=ai.CONFIG["models"][q.PRIMARY]["digest"],
                                   accepted_shape=True, submission=ai.fingerprint([revision, tool, data])))
                return data
            with patch.object(ai, "run", side_effect=generate) as run:
                row = r.stage(path, True, *args)
                self.assertEqual(r.stage(path, False, *args), row)
                self.assertRaises(ai.Blocked, r.stage, path, False, *args[:7], "other", *args[8:])
                row["events"][0]["submission"] = "altered"
                q.save(path / "test-qa.json", row)
                self.assertRaises(ai.Blocked, r.stage, path, False, *args)
                run.assert_called_once()
