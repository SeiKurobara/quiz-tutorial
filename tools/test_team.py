"""Offline contract checks for the worker dispatcher. No inference or Git writes."""
import json
import os
import unittest
from unittest.mock import patch

import team


class DispatchTest(unittest.TestCase):
    def test_cloud_rejects_private_or_unreviewed_text_before_checkout(self):
        job = dict(worker="cloud-editor", branch="feature/demo", task="Check wording.")
        with patch.object(team, "checkout") as checkout:
            with self.assertRaises(ValueError):
                team.validate(job)
            for text in [r"C:\Users\Example", "x@example.com", "Bearer abc", "profile .devlearn"]:
                with self.assertRaises(ValueError):
                    team.validate(dict(job, sanitized=True, task=text))
            checkout.assert_not_called()

    def test_no_cloud_call_when_pricing_is_missing_or_nonzero(self):
        free = dict(providerID="opencode", enabled=True, status="active", modelID="big-pickle",
                    cost=[dict(input=0, output=0, cache=dict(read=0, write=0))])
        priced = dict(free, modelID="flint-v1.1-free", cost=[dict(input=0, output=1)])
        with patch.object(team, "cli"), patch.object(team.subprocess, "check_output",
                return_value=json.dumps({"data": [free, priced, dict(free, modelID="unknown", cost=[])]})):
            self.assertEqual(team.free_models(), {"big-pickle"})
            with self.assertRaises(team.Deferred):
                team.cloud({"worker": "cloud-docs"}, team.free_models())

    def test_quota_error_discards_partial_text(self):
        with self.assertRaises(team.Deferred):
            team.parse_cloud(b'{"type":"text","part":{"text":"partial"}}\n'
                             b'{"type":"error","error":{"type":"provider.free-limit","status":429}}')

    def test_task_is_stdin_only_in_empty_standalone_workspace(self):
        def invoke(command, **kwargs):
            self.assertIn("--standalone", command)
            self.assertEqual(kwargs["input"], b"Check a synthetic sample.")
            self.assertNotIn("OPENCODE_SESSION_ID", kwargs["env"])
            self.assertNotIn("OPENCODE_API_KEY", kwargs["env"])
            config = json.loads((team.Path(kwargs["cwd"]) / "opencode.json").read_text())
            agent = config["agents"]["worker"]
            self.assertEqual(agent["steps"], 1)
            self.assertEqual(agent["permissions"], [dict(action="*", resource="*", effect="deny")])
            return team.subprocess.CompletedProcess(command, 0, b'{"type":"text","part":{"text":"ok"}}')

        with patch.dict(os.environ, dict.fromkeys(("SYSTEMROOT", "COMSPEC", "PATHEXT", "TEMP", "TMP"), "")), \
                patch.object(team, "cli", return_value="opencode"), patch.object(team.subprocess, "run", invoke):
            result = team.cloud({"worker": "cloud-qa", "task": "Check a synthetic sample."}, {"big-pickle"})
            self.assertEqual(result[0], "ok")


if __name__ == "__main__":
    unittest.main()
