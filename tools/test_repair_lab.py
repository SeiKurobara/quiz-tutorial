import unittest

import repair_lab as lab


class RepairLabTests(unittest.TestCase):
    def test_only_dead_arguments_are_specialized(self):
        node = ("max", "x", ("-", "y", "x"))
        self.assertEqual(lab.bind(node, [(1, 0), (3, 0)]), ("max", "x", ("-", 0, "x")))
        self.assertEqual(lab.bind(node, [(1, 0), (3, 1)]), node)
        self.assertFalse(lab.unary(node))
        self.assertTrue(lab.unary(lab.bind(node, [(1, 0), (3, 0)])))

    def test_unrecognized_failures_cannot_propose_edits(self):
        original = {"IntegerMove": "unrelated"}
        result, history = lab.repair(original, "exception:Unknown", lambda variants: [])
        self.assertEqual(result, original)
        self.assertEqual(history[0]["count"], 0)
        self.assertRaises(lab.ai.Blocked, lab.inject, original, [("IntegerMove", "missing", "x")])

    def test_clean_model_and_swing_consumer_pass_together(self):
        root = lab.q.TOOLS.parent / "src/main/java/com/devlearn"
        files = {k: (root/v).read_text(encoding="utf8") for k, v in lab.FILES.items()}
        self.assertEqual(lab.probe([files]), [""])

    def test_compile_failure_isolated_from_sibling(self):
        root = lab.q.TOOLS.parent / "src/main/java/com/devlearn"
        files = {k: (root/v).read_text(encoding="utf8") for k, v in lab.FILES.items()}
        invalid = dict(files, IntegerLine=files["IntegerLine"].replace("int x = start", "long x = start"))
        failure, clean = lab.probe([invalid, files])
        self.assertTrue(failure.startswith("compile:"))
        self.assertEqual(clean, "")
