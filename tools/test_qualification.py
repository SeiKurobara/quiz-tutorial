import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import local_ai as ai
import qualification as q


class QualificationTests(unittest.TestCase):
    def test_distinct_implementations_can_pass_the_same_behavioral_gate(self):
        rule = q.RULES[0]
        expected = [1 + x // 250 for x in range(1001)]
        for n in [1, 2, 3]:
            rule.check(dict(offset=1, factor=n, bias=0, divisor=250*n), expected)
        with self.assertRaisesRegex(ValueError, "x=250"):
            rule.check(dict(offset=1, factor=1, bias=0, divisor=251), expected)
        with self.assertRaisesRegex(ValueError, "divisor"):
            rule.check(dict(offset=1, factor=1, bias=0, divisor=0), expected)

    def test_counterexample_must_fail_before_fix_and_documentation_must_be_verified(self):
        rule = q.RULES[1]
        values = [int(x >= 80) for x in range(101)]
        q.validate_example(rule, values, dict(input=80, expected=1), "qa")
        self.assertRaises(ValueError, q.validate_example, rule, values, dict(input=81, expected=1), "qa")
        self.assertRaises(ValueError, q.validate_example, rule, values, dict(input=81, expected=1), "docs")
        self.assertRaises(ValueError, q.validate_example, rule, values, dict(input=80, expected=0), "docs")

    def test_only_two_fully_resident_pinned_models_can_overlap(self):
        models = {m: dict(size=100, size_vram=100, context_length=4096, digest=ai.CONFIG["models"][m]["digest"])
                  for m in (q.PRIMARY, q.SMALL)}
        self.assertTrue(q.can_pair(models, 2, 12))
        self.assertFalse(q.can_pair(models, .95, 12))
        self.assertFalse(q.can_pair(models, 2, 7))
        models[q.SMALL]["size_vram"] = 80
        self.assertFalse(q.can_pair(models, 2, 12))

    def test_schema_transport_rejects_calls_then_corrects_on_failed_behavior(self):
        events = []
        rule = q.RULES[1]
        values = [int(x >= 80) for x in range(101)]
        responses = iter([dict(content="{}", tool_calls=[{"name": "exec"}]),
                          dict(content=json.dumps(rule.broken)), dict(content='{"first":80,"last":100}')])
        def transport(op, body):
            self.assertNotIn("tools", body)
            self.assertEqual(body["options"]["num_ctx"], 8192)
            self.assertEqual(body["format"]["type"], "object")
            return dict(model=q.PRIMARY, done=True, done_reason="stop",
                        message=dict(role="assistant", **next(responses)))
        ai.run("debugging", "repair", "head", "submit_repair", rule.broken, lambda x: rule.check(x, values),
               events, trial=q.PRIMARY, seed=1, transport=transport, pool=[(q.PRIMARY, {})],
               structured=True, context=8192)
        self.assertIn("without calls", events[0]["error"])
        self.assertIn("x=80", events[1]["error"])
        self.assertTrue(events[2]["accepted_shape"])

    def test_interrupted_delivery_reuses_receipt_but_rechecks_artifact(self):
        with tempfile.TemporaryDirectory() as tmp:
            workers = dict(debugging=("dir", "branch", "head"), qa=("dir", "branch", "head"))
            exp = q.Experiment(Path(tmp), "rev", workers, {"pass": [int(x >= 80) for x in range(101)]})
            args = ("solo-0-1", q.RULES[1], q.PRIMARY, 4096, True, 301)
            with patch.object(ai, "run", return_value=dict(first=80, last=100)) as model, \
                    patch.object(q, "residency", return_value={}):
                receipt = exp.stage(*args)
                exp.stage(*args)
                model.assert_called_once()
                receipt["artifact"]["first"] = 81
                q.save(Path(tmp) / "solo-0-1-repair.json", receipt)
                self.assertRaises(ValueError, exp.stage, *args)
                self.assertRaises(ai.Blocked, exp.stage, *args, phase="qa")

    def test_delivery_chain_stops_on_failure_and_selective_only_falls_back_once(self):
        with tempfile.TemporaryDirectory() as tmp:
            exp = q.Experiment(Path(tmp), "rev", {}, {})
            def stage(key, rule, model, ctx, fmt, seed, phase="repair", prior=None):
                if phase == "repair":
                    return dict(phase=phase, key=key, ms=10, passed=model != q.PRIMARY)
                self.assertTrue(prior["passed"])
                return dict(phase=phase, key=key, ms=2, passed=phase != "qa" or key.startswith("selective"))
            with patch.object(exp, "stage", side_effect=stage):
                exp.delivery()
            rows = [json.loads(f.read_text()) for f in Path(tmp).glob("delivery*.json")]
            self.assertEqual(len(rows), 90)
            for r in rows:
                self.assertEqual(r["passed"], r["strategy"] == "selective")
                self.assertEqual(len(r["receipts"]), {"solo": 1, "fixed": 2, "selective": 4}[r["strategy"]])

    def test_audit_rejects_a_modified_submission_even_if_behavior_is_equivalent(self):
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp)
            original = dict(offset=1, factor=1, bias=0, divisor=250)
            altered = dict(offset=1, factor=2, bias=0, divisor=500)
            event = dict(model=q.PRIMARY, digest=ai.CONFIG["models"][q.PRIMARY]["digest"],
                         accepted_shape=True, submission=ai.fingerprint([folder.name, "submit_repair", original]))
            row = dict(ticket="probe-0-4096-0-0", key="a", revision=folder.name, events=[event],
                       model=q.PRIMARY, phase="repair", rule="level", passed=True, artifact=altered,
                       patch=altered, seed=200, predecessor=None, context=4096, structured=False,
                       resident={q.PRIMARY: dict(context_length=4096)})
            q.save(folder / "probe-0-4096-0-0-repair.json", row)
            with self.assertRaisesRegex(ai.Blocked, "fingerprint"):
                q.audit(folder, {"level": [1 + x // 250 for x in range(1001)]})
