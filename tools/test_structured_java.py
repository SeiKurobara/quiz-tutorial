import copy
import unittest
from graphlib import CycleError

import structured_java as s


class StructuredJavaTests(unittest.TestCase):
    def test_order_and_invalid_dependencies(self):
        self.assertEqual(s.plan(dict(reversed(list(s.INTERFACES.items())))), ("StripFraction", "compare", "ascending"))
        self.assertRaises(ValueError, s.plan, {"compare": s.INTERFACES["compare"]})
        self.assertRaises(CycleError, s.plan, {"a": ("", "", "", ("a",))})

    def test_unsafe_or_incomplete_policies_never_render(self):
        data = {name: dict(s.contract(name), policies=s.REQUIRED[name]) for name in s.INTERFACES}
        self.assertEqual(set(s.render(data)), {"StripFraction.java", "FractionOrder.java"})
        for name, field, value in (("ascending", "output", "mutable"), ("compare", "product", "int"),
                                   ("StripFraction", "terms", "reduce")):
            candidate = copy.deepcopy(data)
            candidate[name]["policies"][field] = value
            self.assertRaises(ValueError, s.render, candidate)
        data["compare"]["parameters"] = "int x) { throw new Error(); } //"
        self.assertRaises(ValueError, s.render, data)
        del data["compare"]
        self.assertRaises(ValueError, s.render, data)
