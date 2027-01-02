import tempfile
import unittest
from pathlib import Path
from unittest.mock import Mock, patch

import cooperation as c


class CooperationTests(unittest.TestCase):
    def test_partitions_and_factorization(self):
        for name in c.TASKS:
            public, boundary, hidden = c.partitions(name)
            all_rows = public+boundary+hidden
            self.assertEqual(len(all_rows), 444)
            self.assertEqual(len({row[:2] for row in all_rows}), 444)
            self.assertEqual(len(public), 9)
            self.assertGreater(len(hidden), 200)
            outputs = {}
            for _, y, mid, result in all_rows:
                self.assertEqual(outputs.setdefault((mid, y), result), result)

    def test_rejected_handoff_blocks_consumer_and_hidden_is_not_a_retry(self):
        p, b, h = c.partitions("packs")
        ledger = Mock()
        ledger.request.return_value = 0
        self.assertIsNone(c.workflow(ledger, "packs", "team", 123, p, p+b))
        self.assertEqual(ledger.request.call_count, 1)
        ledger.reset_mock()
        ledger.request.side_effect = [c.s.parse("(x+y-1)/y"), c.s.parse("x*3+2")]
        chosen = c.workflow(ledger, "packs", "team", 123, p, p+b)
        self.assertTrue(c.s.score(chosen, c.vectors(h, "whole")))
        self.assertEqual(ledger.request.call_args.args[-1], ["packs-team-first"])

    def test_duplicate_conflict_and_missing_parent(self):
        ledger = c.Ledger(Path("trial"), False, {"java": ["owner"]})
        with patch.object(c.independent, "once", return_value={"events": [{}], "data": {"expression": "x"}}) as once:
            self.assertRaises(c.ai.Blocked, ledger.request, "b", "java", 2, "goal", [], ["a"])
            for _ in range(2):
                self.assertEqual(ledger.request("a", "java", 1, "goal", [], []), "x")
            self.assertEqual(once.call_count, 1)
            self.assertRaises(c.ai.Blocked, ledger.request, "a", "java", 1, "changed", [], [])
            ledger.request("b", "java", 2, "goal", [], ["a"])
            ledger.rows["a"]["receipt"] = "replaced"
            self.assertRaises(c.ai.Blocked, ledger.request, "b", "java", 2, "goal", [], ["a"])

    def test_resume_and_uncertain_request_do_not_spend_another_call(self):
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp)
            def deliver(route, task, revision, tool, shape, validate, events, **options):
                data = {"expression": "x"}
                validate(data)
                model = options["trial"]
                events.append(dict(model=model, digest=c.ai.CONFIG["models"][model]["digest"],
                                   submission=c.ai.fingerprint([revision, tool, data]), fallback=0,
                                   accepted_shape=True))
                return data
            with patch.object(c.ai, "run", side_effect=deliver) as run:
                for _ in range(2):
                    ledger = c.Ledger(folder, True, {"java": ["owner"]})
                    self.assertEqual(ledger.request("a", "java", 1, "goal", [], []), "x")
                self.assertEqual(run.call_count, 1)
                (folder/"b-java.pending").touch()
                self.assertRaises(FileExistsError, ledger.request, "b", "java", 2, "goal", [], ["a"])
                self.assertEqual(run.call_count, 1)
