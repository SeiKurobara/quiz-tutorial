import contextlib
import io
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import assistance as a
import local_ai as ai


class AssistanceTests(unittest.TestCase):
    def test_joint_scale_handles_two_wrong_fields_and_inconsistent_evidence(self):
        rule = a.RULES[5]
        values = [(x, (100*x+300)//21) for x in range(33)]
        self.assertIsNone(a.search(rule, [], values)["patch"])
        patch_data = a.joint_scale(rule, values[::2])
        self.assertIsNone(a.mismatch(rule, patch_data, values))
        self.assertIsNone(a.joint_scale(rule, [(1, 2), (1, 3)]))
        self.assertIsNone(a.joint_scale(a.RULES[0], values))

    def test_hidden_outputs_cannot_change_search_or_trigger_repair(self):
        rule = a.RULES[0]
        values = [int(x >= 2) for x in range(17)]
        public = a.split(rule, values)
        hidden = next(x for x in range(17) if x not in dict(public))
        edited = values.copy()
        edited[hidden] ^= 1
        self.assertEqual(a.split(rule, edited), public)
        chosen = a.search(rule, [dict(first=2, last=15)], public)["patch"]
        self.assertEqual(a.deliver(rule, values, chosen)["status"], "passed")
        self.assertEqual(a.deliver(rule, edited, chosen)["status"], "withheld-failure")

    def test_bounded_repair_and_bitmask_helper(self):
        rule = a.RULES[1]
        values = [(x, int(x//64 % 2 == 1)) for x in range(512)]
        result = a.search(rule, [], values)
        # A different shift/mask pair may select the same permission bit.
        self.assertEqual(result["patch"]["mask"] << result["patch"]["shift"], 64)
        self.assertIsNone(a.mismatch(rule, result["patch"], values))
        self.assertLessEqual(result["checked"], 72)
        self.assertIsNone(a.search(rule, [], [(0, 0), (0, 1)])["patch"])
        self.assertRaises(ValueError, a.mismatch, rule, dict(shift=True, mask=1), values)
        self.assertRaises(ValueError, a.mismatch, rule, dict(shift=1000000, mask=1), values)

    def test_arithmetic_helper_and_failure_memory(self):
        rule = a.RULES[3]
        observed = [(x, (100*x+6)//12) for x in range(13)]
        before = dict(offset=0, factor=100, bias=0, divisor=12)
        result = a.search(rule, [before], observed)
        self.assertEqual(result["fields"], ["bias"])
        self.assertIsNone(a.mismatch(rule, result["patch"], observed))
        self.assertNotEqual(a.search(rule, [before, result["patch"]], observed)["patch"], result["patch"])

    def test_shared_primary_and_selective_fallback_replay(self):
        rule = a.RULES[4]
        values = {rule.name: [(200*min(7, max(0, x-2))+7)//14 for x in range(49)]}
        with tempfile.TemporaryDirectory() as tmp, patch.object(a, "RULES", (rule,)), \
                contextlib.redirect_stdout(io.StringIO()):
            root = Path(tmp)
            a.h.record(root, "worker", [], True)
            def run(route, task, revision, tool, example, check, events, trial, seed):
                data = dict(subtract=2, total=7)
                if trial == a.q.PRIMARY and seed != 600:
                    data["total"] = 9
                    if seed == 602:
                        data["subtract"] = 1
                event = dict(model=trial, digest=ai.CONFIG["models"][trial]["digest"],
                             submission=ai.fingerprint([revision, tool, data]), elapsed_ms=2,
                             free_gib=12, resident_vram=0)
                events.append(event)
                try:
                    check(data)
                except ValueError as exc:
                    event["error"] = str(exc)
                    raise ai.Blocked() from exc
                event["accepted_shape"] = True
                return data
            with patch.object(ai, "run", side_effect=run) as model:
                stats = a.matrix(root, True, [], values)
                self.assertEqual(model.call_count, 4)
                self.assertEqual([stats[k, "passed"] for k in "ABC"], [1, 2, 3])
            with patch.object(ai, "run", side_effect=AssertionError("inference")):
                self.assertEqual(a.matrix(root, False, [], values), stats)
                file = root / "2-clamp0-choice.json"
                file.write_text("{}")
                self.assertRaises(ai.Blocked, a.matrix, root, False, [], values)
