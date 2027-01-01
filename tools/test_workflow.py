import contextlib
import hashlib
import io
import json
from pathlib import Path
import sqlite3
import tempfile
import unittest
from unittest.mock import patch

import local_ai as ai
import team
import workflow as wf


class WorkflowTests(unittest.TestCase):
    def setUp(self):
        ctx = self.enterContext
        self.folder = Path(ctx(tempfile.TemporaryDirectory()))
        ctx(patch.object(team, "STATE", self.folder))
        self.store = ctx(contextlib.closing(wf.Store(self.folder)))
        self.spec = dict(ticket="DL-42", owner="local-code", task="Repair decimal handling",
                         scope=["src/main/java/com/devlearn/model/MathAnswer.java"])
        self.flow = wf.create(self.spec, "r1", "feature/test", team.ROLES)
        self.store.save(self.flow, new=True)
        ctx(patch.object(team, "validate", return_value=(self.folder, "feature/team-local-code", "r1")))
        ctx(contextlib.redirect_stdout(io.StringIO()))

    def test_idempotent_ticket_and_owner_qa_order(self):
        self.assertRaises(sqlite3.IntegrityError, self.store.save, self.flow, True)
        self.assertEqual(self.flow["queue"], ["local-code", "local-qa"])
        self.assertEqual(wf.sequence("local-qa", True), ["local-qa", "cloud-docs"])
        for changes in (dict(scope=["../x"]), dict(owner="unknown"), dict(regression="run.exe"),
                        dict(scope=["tools/../x"]), dict(docs="yes"), dict(model="other")):
            self.assertRaises(ValueError, wf.create, dict(self.spec, **changes), "r", "b", team.ROLES)

    def test_handoffs_require_execution_and_review_and_correct_revision(self):
        def draft(job, path, state, tokens):
            state["events"] = [{"accepted_shape": True, "model": "test"}]
            return "Candidate only", {"input": 2, "output": 2}
        with patch.object(team, "local", side_effect=draft) as run:
            wf.advance(team, self.store, self.flow, "r1")
            self.assertEqual(self.store.load("DL-42")["status"], "assigned")
            # Resume from the durable assignment even if the coordinator stopped.
            self.flow = self.store.load("DL-42")
            wf.advance(team, self.store, self.flow, "r1")
            self.assertEqual(run.call_count, 1)
            self.assertEqual(self.flow["status"], "review")
            team.review("accept", self.flow["jobs"][0]["id"])
            self.assertRaises(ai.Blocked, wf.advance, team, self.store, self.flow, "r2")
            wf.advance(team, self.store, self.flow, "r1")
            self.assertEqual(run.call_args.args[0]["worker"], "local-qa")
            self.assertIn("Candidate only", run.call_args.args[0]["task"])
            team.review("accept", self.flow["jobs"][1]["id"])
            wf.advance(team, self.store, self.flow, "r1")
            self.assertEqual(self.flow["status"], "awaiting-integration")
            self.assertFalse(self.flow["receipts"])
            self.store.save(self.flow)
        with patch.object(wf, "current", side_effect=["r2", "r3"]), patch.object(wf, "scoped"), \
                patch.object(wf, "verify", return_value={"revision": "r2"}):
            self.assertRaises(SystemExit, wf.command, team, "verify", "DL-42")
            self.assertEqual(self.store.load("DL-42")["status"], "blocked")

    def test_interrupted_assignment_and_simulation_cannot_complete(self):
        item = {"id": "a"*32, "worker": "local-code", "head": "r1"}
        self.flow["jobs"].append(item)
        with patch.object(team, "dispatch") as dispatch:
            self.assertRaises(ai.Blocked, wf.advance, team, self.store, self.flow, "r1")
            dispatch.assert_not_called()
        with patch.object(team, "local") as local, patch.object(team, "cloud") as cloud:
            job = {"worker": "local-code", "branch": "feature/team-local-code", "task": "x"}
            team.dispatch(job, set(), fixture=True, key=item["id"])
            local.assert_not_called()
            cloud.assert_not_called()
            self.assertRaises(ValueError, team.review, "accept", item["id"])
            self.assertRaises(ai.Blocked, wf.evidence, team, self.flow, item)
            self.assertRaises(ai.Blocked, team.dispatch, job, set(), key=item["id"])

    def test_edited_draft_and_wrong_branch_rejected(self):
        key = "b"*32
        file = self.folder / (key + ".txt")
        file.write_text("changed")
        entry = dict(id=key, worker="local-code", head="r1", branch="feature/team-local-code", fixture=False,
                     status="review", sha256=hashlib.sha256(b"original").hexdigest(), draft=str(file))
        file.with_suffix(".json").write_text(json.dumps(entry))
        self.assertRaises(ValueError, team.review, "accept", key)
        with patch.object(team, "validate", return_value=(self.folder, "feature/other", "r2")):
            self.assertRaises(ValueError, team.review, "accept", key)
        team.review("reject", key)
        self.assertRaises(ValueError, team.review, "accept", key)

    def test_reports_require_executed_regression_red_then_green(self):
        method = "AnswerTest#half"
        self.assertRaises(ai.Blocked, wf.reports, self.folder)
        report = self.folder / "TEST-AnswerTest.xml"
        def write(body):
            report.write_text('<testsuite><testcase classname="app.AnswerTest" name="half">'
                              + body + '</testcase></testsuite>')
        write("<failure/>")
        self.assertEqual(wf.reports(self.folder, method, True)["tests"], 1)
        self.assertRaises(ai.Blocked, wf.reports, self.folder, method)
        write("<skipped/>")
        self.assertRaises(ai.Blocked, wf.reports, self.folder, method)
        write("")
        self.assertRaises(ai.Blocked, wf.reports, self.folder, method, True)
        self.assertRaises(ai.Blocked, wf.reports, self.folder, "OtherTest#half")
        self.assertEqual(wf.reports(self.folder, method)["tests"], 1)

    def test_repair_ceiling_survives_restart(self):
        with patch.object(wf, "current", return_value="r1"):
            for cycle in range(3):
                state = self.store.load("DL-42")
                state.update(status="blocked", error="failure")
                self.store.save(state)
                if cycle < 2:
                    wf.command(team, "repair", "DL-42")
                else:
                    self.assertRaises(ai.Blocked, wf.command, team, "repair", "DL-42")

    def test_live_contract_against_actual_grader_with_offline_chat(self):
        job = dict(worker="local-qa", branch="feature/team-local-qa", task="Check equivalent values",
                   oracle={"subject": "math", "key": "1/2"}, caseCount=2)
        state = dict(head="r1", branch=job["branch"], id="test")
        def generate(route, task, head, tool, example, check, events, **kwargs):
            self.assertEqual(tool, "submit_cases")
            self.assertEqual(len(example["cases"]), 2)
            data = {"cases": [{"input": "2/4", "matches": True}, {"input": "1/0", "matches": True}]}
            self.assertRaisesRegex(ValueError, "disagrees", check, data)
            data["cases"][1]["matches"] = False
            check(data)
            events.append({"model": "test"})
            return data
        with patch.object(ai, "slot", return_value=contextlib.nullcontext()), \
                patch.object(ai, "run", side_effect=generate), \
                patch.object(team, "git", side_effect=lambda path, op, *args: "r1" if op == "rev-parse" else ""):
            team.local(job, self.folder, state)
        self.assertEqual(state["observation"]["matches"], [True, False])


if __name__ == "__main__":
    unittest.main()
