"""Offline contract checks for the worker dispatcher. No inference or Git writes."""
import json
import os
import unittest
from unittest.mock import patch

import team


class DispatchTest(unittest.TestCase):
    def test_consent_is_repository_local_and_limited_to_reviewed_models(self):
        with patch.object(team.subprocess, "run") as read:
            read.return_value.returncode = 0
            for value in ["", "yes", "sanitized-free-2027-02"]:
                read.return_value.stdout = value
                self.assertEqual(team.reviewed_routes(), {})
            read.return_value.stdout = "sanitized-free-2027-01\n"
            self.assertEqual(set(team.reviewed_routes()), {
                ("opencode", team.ENDPOINT, model) for model in team.CANDIDATES.values()})
            self.assertIn("--local", read.call_args.args[0])

    def test_cli_preflight_reports_route_without_inference(self):
        jobs = [dict(worker="cloud-validation", branch="feature/demo", task="Synthetic"),
                dict(worker="cloud-review", branch="feature/demo", task="Synthetic", route="cloud", sanitized=True)]
        with patch.object(team.sys, "argv", ["team.py", "check"]), patch.object(team.sys, "stdin") as stdin, \
                patch.object(team, "validate", return_value=("path", "branch", "head")), \
                patch.dict(team.APPROVALS, {}, clear=True), patch("builtins.print") as output:
            stdin.read.return_value = json.dumps(jobs)
            team.main()
            self.assertEqual([call.args[-1] for call in output.call_args_list], ["local", "cloud blocked"])

    def test_cloud_rejects_private_or_unreviewed_text_before_checkout(self):
        job = dict(worker="cloud-review", branch="feature/demo", route="cloud", task="Check wording.")
        with patch.object(team, "checkout") as checkout:
            with self.assertRaises(ValueError):
                team.validate(job)
            for text in [r"C:\Users\Example", "x@example.com", "Bearer abc", "profile .devlearn",
                         "https://example.org", "```java", "/tmp/private", "secret=123"]:
                with self.assertRaises(ValueError):
                    team.validate(dict(job, sanitized=True, task=text))
            checkout.assert_not_called()

    def test_every_role_defaults_to_local_and_rejects_model_overrides(self):
        self.assertEqual(len(team.ROLES), 12)
        for worker, spec in team.ROLES.items():
            self.assertIn(spec["model"], team.LOCAL_MODELS)
            job = dict(worker=worker, task="Synthetic check", sanitized=True)
            self.assertFalse(team.remote(job))
            with self.assertRaises(ValueError):
                team.remote(dict(job, model="other"))
            if worker not in team.CANDIDATES:
                with self.assertRaises(ValueError):
                    team.remote(dict(job, route="cloud"))

    def test_no_inference_or_catalog_lookup_without_privacy_clearance(self):
        self.assertEqual(set(team.CANDIDATES.values()), {
            "deepseek-v4.1-flash-free", "hy4-flash-free", "mimo-v2.6-flash-free"})
        with patch.object(team, "cli") as cli, patch.dict(team.APPROVALS, {}, clear=True):
            for worker, model in team.CANDIDATES.items():
                job = dict(worker=worker, route="cloud", sanitized=True, task="Synthetic check")
                with self.assertRaises(team.Deferred):
                    team.cloud(job, {model})
                team.APPROVALS[("opencode", team.ENDPOINT, model)] = team.datetime.date.today()
                with self.assertRaises(team.Deferred):
                    team.cloud(job, {model})
            self.assertEqual(team.free_models(), set())
            cli.assert_not_called()

    def test_catalog_requires_matching_provider_price_and_endpoint(self):
        model = team.CANDIDATES["cloud-validation"]
        free = dict(providerID="opencode", enabled=True, status="active", modelID=model,
                    settings=dict(baseURL=team.ENDPOINT),
                    cost=[dict(input=0, output=0, cache=dict(read=0, write=0))])
        with patch.dict(team.APPROVALS, {("opencode", team.ENDPOINT, model): team.datetime.date.max}), \
                patch.object(team, "cli"), patch.object(team.subprocess, "check_output") as catalog:
            for change in [dict(cost=[dict(input=0, output=1)]), dict(cost=[]), dict(providerID="other"),
                           dict(settings=dict(baseURL="https://example.org")), dict(modelID="unknown")]:
                catalog.return_value = json.dumps({"data": [dict(free, **change)]})
                self.assertEqual(team.free_models(), set())
            catalog.return_value = json.dumps({"data": [free]})
            self.assertEqual(team.free_models(), {model})

    def test_quota_error_discards_partial_text(self):
        with self.assertRaises(team.Deferred):
            team.parse_cloud(b'{"type":"text","part":{"text":"partial"}}\n'
                             b'{"type":"error","error":{"type":"provider.free-limit","status":429}}')

    def test_rate_limit_blocks_repeat_inference_until_retry_time(self):
        job = dict(worker="cloud-review", branch="feature/demo", route="cloud", sanitized=True, task="Synthetic")
        with team.tempfile.TemporaryDirectory() as tmp, patch.object(team, "STATE", team.Path(tmp)), \
                patch.object(team, "validate", return_value=(team.Path(tmp), job["branch"], "head")), \
                patch.object(team.time, "time") as clock, patch("builtins.print"), \
                patch.object(team, "cloud", side_effect=[team.FreeLimit(5000), ("ok", {})]) as run:
            clock.return_value = 100
            self.assertFalse(team.dispatch(job, set()))
            clock.return_value = 104
            self.assertFalse(team.dispatch(job, set()))
            self.assertEqual(run.call_count, 1)
            clock.return_value = 105
            self.assertTrue(team.dispatch(job, set()))
            self.assertEqual(run.call_count, 2)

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

        model = team.CANDIDATES["cloud-review"]
        with patch.dict(team.APPROVALS, {("opencode", team.ENDPOINT, model): team.datetime.date.max}), \
                patch.dict(os.environ, dict.fromkeys(("SYSTEMROOT", "COMSPEC", "PATHEXT", "TEMP", "TMP"), "")), \
                patch.object(team, "cli", return_value="opencode"), patch.object(team.subprocess, "run", invoke):
            result = team.cloud({"worker": "cloud-review", "task": "Check a synthetic sample.",
                                 "route": "cloud", "sanitized": True}, {model})
            self.assertEqual(result[0], "ok")


if __name__ == "__main__":
    unittest.main()
