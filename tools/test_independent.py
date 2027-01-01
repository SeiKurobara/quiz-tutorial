from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import independent as p
import local_ai as ai
import study_check


class IndependentTests(unittest.TestCase):
    def test_red_requires_each_named_assertion_not_merely_a_nonzero_exit(self):
        with tempfile.TemporaryDirectory() as tmp:
            report = Path(tmp) / "TEST-StudyBatchTest.xml"
            cases = ['<testcase classname="StudyBatchTest" name="' + name +
                     '"><failure type="org.opentest4j.AssertionFailedError"/></testcase>'
                     for name in study_check.TESTS]
            def write(rows):
                report.write_text("<testsuite>" + "".join(rows) + "</testsuite>")
            write(cases)
            self.assertEqual(study_check.confirm(report, 1, False)["failures"], 6)
            self.assertRaises(ai.Blocked, study_check.confirm, report, 0, True)
            write(cases[:-1])
            self.assertRaises(ai.Blocked, study_check.confirm, report, 1, False)
            write([cases[0].replace("failure", "error"), *cases[1:]])
            self.assertRaises(ai.Blocked, study_check.confirm, report, 1, False)

    def test_single_is_strict_even_for_malformed_or_transient_responses(self):
        for response in ({"done": False}, OSError("interrupted")):
            events = []
            def transport(op, body):
                if isinstance(response, Exception):
                    raise response
                return response
            with self.assertRaises((ai.Blocked, ai.Deferred)):
                ai.run("development", "proposal", "head", "submit", {"value": 1}, lambda data: None,
                       events, trial=p.q.PRIMARY, single=True, transport=transport,
                       pool=[(p.q.PRIMARY, {}), (p.q.FALLBACK, {})])
            self.assertEqual(len(events), 1)
            self.assertEqual(events[0]["model"], p.q.PRIMARY)

    def test_interrupted_request_cannot_be_issued_again(self):
        with tempfile.TemporaryDirectory() as tmp, patch.object(p.r, "submit", side_effect=ai.Deferred()) as send:
            args = (Path(tmp), True, "a", "java", [], 1, [], "task", {}, lambda data: None)
            self.assertRaises(ai.Deferred, p.once, *args)
            self.assertRaises(FileExistsError, p.once, *args)
            send.assert_called_once()

    def test_ambiguous_public_cases_are_not_a_final_pass(self):
        rule = next(r for r in p.RULES if r.name == "rotate0")
        data = [(x + 1) % 7 for x in range(33)]
        proposal = dict(slot=1, length=8)
        chosen = p.choose(rule, [proposal], list(enumerate(data[:5])))
        self.assertEqual(p.a.deliver(rule, data, chosen)["status"], "withheld-failure")

    def test_new_domains_and_invalid_shapes(self):
        rule = next(r for r in p.RULES if r.name == "installed0")
        examples = [(x, len(set(range(x)) & set(range(2, 9)))) for x in range(33)]
        self.assertIsNone(p.choose(rule, [], examples))
        fixed = p.choose(rule, [dict(skip=2, capacity=6)], examples)
        self.assertEqual(fixed, dict(skip=2, capacity=7))
        self.assertRaises(ValueError, p.a.mismatch, rule, dict(skip=2, capacity=True), examples)
