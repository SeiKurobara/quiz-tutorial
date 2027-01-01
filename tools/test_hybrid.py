import contextlib
import io
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import hybrid as h
import local_ai as ai


class HybridTests(unittest.TestCase):
    def test_diagnosis_cannot_just_echo_failure(self):
        repair = dict(events=[dict(error="Test failed at x=1: expected 14, observed 16.")])
        row = dict(passed=True, data=dict(note="TEST failed at x=1, expected 14 observed 16!"))
        self.assertEqual(h.note_status(row, repair), "rejected_echo")
        row["data"]["note"] = "The denominator may be missing the final quiz."
        self.assertEqual(h.note_status(row, repair), "needs_review")

    def test_offline_check_only_accepts_known_data(self):
        with patch.object(h, "reference", return_value={"streak": [x % 4 for x in range(13)]}) as ref:
            self.assertRaises(ValueError, h.check_candidate, None, dict(problem="../unknown", parameters={}))
            self.assertRaises(ValueError, h.check_candidate, None, dict(problem="streak", parameters={"period": True}))
            ref.assert_not_called()
            result = h.check_candidate(None, dict(problem="streak", parameters={"period": 4}))
            self.assertEqual(result["checked"], 13)
            self.assertEqual(result["witness"], {"input": 3, "expected": 3})

    def test_boundaries_cover_disconnected_faults_and_reject_incorrect_patch(self):
        font = h.PROBLEMS[0]
        values = [int(x in (14, 16, 18)) for x in range(25)]
        result = h.generate(font, values, dict(first=14, last=18, stride=2))
        self.assertEqual([c["input"] for c in result["cases"]], [0, 14, 15, 16, 17, 18, 24])
        self.assertEqual(result["example"], dict(input=15, expected=0))
        self.assertRaises(ValueError, h.generate, font, values, font.broken)
        self.assertRaises(ValueError, h.generate, font, values, dict(first=14, last=18, stride=0))
        self.assertRaises(ai.Blocked, h.generate, font, [int(14 <= x <= 18) for x in range(25)], font.broken)

    def test_permissions_require_both_bits_not_just_one(self):
        rule = h.PROBLEMS[2]
        values = [int(384 <= x <= 511) for x in range(512)]
        h.generate(rule, values, dict(shift=6, mask=6))
        for shift, mask in [(6, 4), (0, 6), (1000, 6), (6, 8)]:
            self.assertRaises(ValueError, h.generate, rule, values, dict(shift=shift, mask=mask))

    def test_paired_run_shares_repairs_and_cannot_claim_failed_work(self):
        rule = h.PROBLEMS[-1]
        vectors = {"streak": [x % 4 for x in range(13)]}
        roles = dict(development="dev", qa="qa", documentation="docs")
        with tempfile.TemporaryDirectory() as tmp, patch.object(h, "PROBLEMS", (rule,)), \
                contextlib.redirect_stdout(io.StringIO()):
            folder = Path(tmp)
            h.record(folder, "workers", roles, True)
            def generate(route, task, rev, tool, example, check, events, **options):
                seed = options["seed"]
                if tool == "submit_repair":
                    data = dict(period=3 if seed == 500 else 4)
                elif tool == "submit_qa":
                    data = dict(input=3, expected=0 if seed == 510 else 3)
                elif tool == "submit_docs":
                    data = dict(input=8, expected=0)
                else:
                    data = dict(note="Hypothesis only")
                event = dict(model=h.q.PRIMARY, digest=ai.CONFIG["models"][h.q.PRIMARY]["digest"],
                             submission=ai.fingerprint([rev, tool, data]))
                events.append(event)
                try:
                    check(data)
                except ValueError as exc:
                    event["error"] = str(exc)
                    raise ai.Blocked() from exc
                event["accepted_shape"] = True
                return data
            with patch.object(ai, "run", side_effect=generate) as run:
                stats = h.matrix(folder, True, roles, vectors)
                self.assertEqual((stats["repair_calls"], stats["hybrid"], stats["docs"]), (3, 2, 1))
                self.assertEqual(run.call_count, 7)
            with patch.object(ai, "run", side_effect=AssertionError("live call")):
                self.assertEqual(h.matrix(folder, False, roles, vectors), stats)
                path = folder / "0-streak-result.json"
                row = ai.strict_json(path.read_bytes())
                self.assertIsNone(row["hybrid"])
                h.q.save(path, dict(row, baseline=True))
                self.assertRaises(ai.Blocked, h.matrix, folder, False, roles, vectors)
