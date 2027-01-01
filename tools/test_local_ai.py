"""Offline protocol and workload tests. No model requests."""
import copy
import tempfile
import unittest
from unittest.mock import patch

import local_ai as ai
import screen


def reply(model, args, name="submit", reason="stop"):
    return dict(model=model, done=True, done_reason=reason,
                message=dict(role="assistant", tool_calls=[dict(function=dict(name=name, arguments=args))]))


class TestLocal(unittest.TestCase):
    def setUp(self):
        self.pool = [(m, {}) for m in ai.CONFIG["routes"]["development"]]
        self.first, self.second = [m for m, _ in self.pool]
        self.events = []

    def phase(self, responses, check=lambda a: None):
        answers = iter(responses)
        def transport(op, payload):
            answer = next(answers)
            if isinstance(answer, Exception):
                raise answer
            return answer
        return ai.run("development", "task", "revision", "submit", {"answer": "x"}, check, self.events,
                      pool=self.pool, transport=transport)

    def test_repeated_rejection_stops_and_switches_once(self):
        wrong = reply(self.first, {"answer": "bad"})
        seen = []
        def check(args):
            seen.append(args["answer"])
            if args["answer"] != "ok":
                raise ValueError("expected ok")
        self.phase([wrong, wrong, reply(self.second, {"answer": "ok"})], check)
        self.assertEqual(seen, ["bad", "ok"])
        self.assertEqual(self.events[-1]["attempt"], 3)
        self.assertEqual(self.events[-1]["fallback"], 1)

    def test_prose_wrong_tool_wrong_model_truncation_and_extra_fields_cannot_pass(self):
        args = {"answer": "ok"}
        self.assertRaises(ai.Blocked, self.phase, [
            dict(model=self.first, done=True, done_reason="stop", message={"role": "assistant", "content": "passed"}),
            reply(self.first, args, "shell"), reply(self.first, args, reason="length"),
            reply(self.first, args), reply(self.second, dict(args, extra=True)), reply(self.second, {})])
        self.assertEqual(len(self.events), 6)

    def test_only_one_transient_retry(self):
        self.assertRaises(ai.Deferred, self.phase, [TimeoutError(), TimeoutError()])
        self.assertEqual(len(self.events), 2)

    def test_exact_case_count_types_and_unique_inputs(self):
        sample = [{"input": "a", "matches": True}] * 3
        for data in [sample, sample[:1], sample * 2, [{"input": "a", "matches": 1}] * 3]:
            self.assertRaises(ValueError, ai.validate_shape, data, sample)
        self.assertRaises(ValueError, ai.strict_json, '{"x":1,"x":2}')

    def test_model_identity_and_remote_aliases(self):
        tag = dict(name=self.first, size=100, digest=ai.CONFIG["models"][self.first]["digest"],
                   details={"quantization_level": "Q4_0"})
        info = dict(model_info={"general.architecture": "x"}, capabilities=["tools"])
        for changed, details in [(dict(tag, digest="changed"), info), (tag, dict(info, remote_model="other")),
                                  (dict(tag, remote_host="other"), info)]:
            with patch.object(ai, "api", side_effect=lambda op, *args: {"ps": {"models": []},
                              "tags": {"models": [changed]}, "show": details}[op]):
                self.assertEqual(list(ai.candidates("development")), [])
        bad = copy.deepcopy(ai.CONFIG)
        bad["models"]["qwen3:30b"] = bad["models"][self.first]
        self.assertRaises(ValueError, ai.policy, bad)

    def test_screen_matrix_and_real_java_oracle(self):
        with tempfile.TemporaryDirectory() as tmp:
            screen.compile_probe(tmp)
            tasks = list(screen.problems(tmp))
            self.assertEqual(len(tasks), 30)
            self.assertEqual(screen.observe(tmp, "math", "1/2", ["2/4", "0/0", "50%"]), [True, False, True])
            self.assertEqual(screen.observe(tmp, "english-alphabet", "m", ["M", "m"]), [False, True])
            check = next(t[-1] for t in tasks if t[0] == "review")
            check({"cases": [{"input": "0.75", "matches": True}]})
            self.assertRaises(ValueError, check, {"cases": [{"input": "0.74", "matches": True}]})


if __name__ == "__main__":
    unittest.main()
