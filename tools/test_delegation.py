import hashlib
from pathlib import Path
import tempfile
import unittest
from unittest.mock import Mock, patch

import delegation as d


class DelegationTests(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.folder = Path(directory.name)

    def record(self, status, events, key="a"*32):
        meta = dict(identity="same", kind="qa", source_chars=400, brief_chars=40)
        row = dict(id=key, route="local", worker="local-qa", delegation=meta, status=status,
                   events=events, elapsed_ms=10)
        if status in ("review", "accepted", "rejected"):
            text = b"a"*80
            (self.folder/(key+".txt")).write_bytes(text)
            row["sha256"] = hashlib.sha256(text).hexdigest()
        (self.folder/(key+".json")).write_text(d.ai.canonical(row), encoding="utf8")

    def test_never_reissues_uncertain_or_sent_requests(self):
        self.record("deferred", [])
        self.assertIsNone(d.lookup(self.folder, "same"))
        for status, events in (("running", []), ("deferred", [{}]), ("failed", []),
                               ("blocked", [{}]), ("rejected", [{}]), ("review", [{}])):
            self.record(status, events, "b"*32)
            self.assertEqual(d.lookup(self.folder, "same")["status"], status)
            self.assertIsNone(d.lookup(self.folder, "different"))

    def test_missing_events_is_not_proof_of_pre_send_deferral(self):
        self.record("deferred", [])
        path = next(self.folder.glob("*.json"))
        row = d.ai.strict_json(path.read_bytes())
        del row["events"]
        path.write_text(d.ai.canonical(row), encoding="utf8")
        self.assertEqual(d.lookup(self.folder, "same"), row)

    def test_reused_accepted_draft_is_not_sent_back_into_context(self):
        self.record("accepted", [{}])
        host = Mock(STATE=self.folder)
        args = Mock(action="delegate", tokens=256)
        with patch.object(d.sys, "stdin") as stdin, patch.object(d, "prepare",
                return_value=({}, {"identity": "same"})), patch("builtins.print") as output:
            stdin.buffer.read.return_value = b"Summarize"
            d.command(host, args)
        host.dispatch.assert_not_called()
        result = d.ai.strict_json(output.call_args.args[0])
        self.assertTrue(result["reused"])
        self.assertNotIn("untrusted_draft", result)

    def test_only_reviewed_work_earns_context_credit(self):
        self.record("accepted", [dict(prompt_eval_count=512, eval_count=31)])
        self.record("rejected", [{}], "b"*32)
        metrics = d.report(self.folder)["qa"]
        self.assertEqual(metrics["estimated_context_delta"], 40)
        self.assertEqual(metrics["local_input"], 512)
        self.assertEqual(metrics["calls"], 2)
        (self.folder/("a"*32+".txt")).write_bytes(b"changed")
        self.assertRaises(d.ai.Blocked, d.report, self.folder)

    def test_bounded_local_context_and_policy_identity(self):
        host = Mock(TOOLS=self.folder, ROLES={"cloud-docs": {"role": "docs"}})
        host.git.side_effect = lambda root, action, *_: "lead" if action == "rev-parse" else ""
        host.validate.return_value = (self.folder, "feature/team-cloud-docs", "worker")
        with patch.object(d.subprocess, "check_output", return_value=b"omit\nchosen\nomit") as read:
            for bad in ("../file:1-2", "src/../profile.json:1-1", "docs/a.md:0-4", "tools/a.py:1-81"):
                self.assertRaises(ValueError, d.excerpt, self.folder, "lead", bad)
            read.assert_not_called()
            job, first = d.prepare(host, "docs", "Summarize", ["docs/a.md:2-2"], 256)
            self.assertEqual(job["route"], "local")
            self.assertIn("chosen", job["task"])
            self.assertNotIn("omit", job["task"])
            _, changed = d.prepare(host, "docs", "Summarize", ["docs/a.md:2-2"], 128)
            self.assertNotEqual(first["identity"], changed["identity"])
            self.assertRaises(ValueError, d.prepare, host, "docs", "Summarize", ["docs/a.md:2-4"], 256)

    def test_production_single_call_never_retries_or_switches(self):
        events = []
        transport = Mock(side_effect=OSError("interrupted"))
        with self.assertRaises(d.ai.Deferred):
            d.ai.run("development", "task", "head", "submit", {"draft": "text"}, lambda data: None,
                     events, single=True, transport=transport,
                     pool=[(model, {}) for model in d.ai.CONFIG["routes"]["development"]])
        transport.assert_called_once()
