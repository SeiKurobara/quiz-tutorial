"""Exploratory offline control: keep the first expression per public output vector."""
import time

import synthesis as s


def deeper(public):
    target = tuple(v for _, _, v in public)
    levels = [{} for _ in range(4)]
    seen = set()
    for leaf in ["x", "y", *range(11), 80, 100]:
        values = tuple(s.calculate(leaf, x, y) for x, y, _ in public)
        if values == target:
            return leaf
        levels[0].setdefault(values, leaf)
        seen.add(values)
    for cost in range(1, 4):
        for left_cost in range(cost):
            right_cost = cost-1-left_cost
            for op, fn in s.FUNCTIONS.items():
                for left, a in levels[left_cost].items():
                    for right, b in levels[right_cost].items():
                        try:
                            values = tuple(map(fn, left, right))
                        except ArithmeticError:
                            continue
                        if values == target:
                            return op, a, b
                        if cost < 3 and values not in seen:
                            levels[cost][values] = op, a, b
                            seen.add(values)
    return None


if __name__ == "__main__":
    inputs = {name: list(s.cases(name)) for name in s.TASKS}
    start = time.monotonic()
    selected = {name: deeper([v for v in values if v[:2] in s.SAMPLES]) for name, values in inputs.items()}
    print("Search seconds:", time.monotonic()-start)
    for name, candidate in selected.items():
        print(name, s.java(candidate) if candidate is not None else "-", s.score(candidate, inputs[name]))
