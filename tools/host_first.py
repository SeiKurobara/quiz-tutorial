"""Phase 10: route only unresolved assignments, never use hidden outcomes to retry."""
import contextlib
from pathlib import Path
import subprocess
import tempfile
import time

import hybrid
import independent
import local_ai as ai
import qualification as q
import selective_tasks as tasks
import synthesis as s


TARGET = 18
ATOMS = ("x", "y", *range(11), 15, 60, 100)


def rounded(a, b):
    """Nonnegative quantity divided by a positive unit, half up."""
    whole, remainder = divmod(max(0, a), b)
    return whole + int(2*remainder >= b)


def expression(op, a, b):
    if op == "round":
        # Lower into the existing checked integer grammar, with no floating point.
        return "/", ("+", ("max", 0, a), ("/", b, 2)), b
    return op, a, b


def search(examples):
    target = tuple(v for _, _, v in examples)
    levels = [{} for _ in range(4)]
    seen = set()
    for leaf in ATOMS:
        values = tuple(s.calculate(leaf, x, y) for x, y, _ in examples)
        if values == target:
            return leaf
        levels[0].setdefault(values, leaf)
        seen.add(values)
    for cost in range(1, 4):
        for left_cost in range(cost):
            right_cost = cost-1-left_cost
            for op, fn in {**s.FUNCTIONS, "round": rounded}.items():
                for left, a in levels[left_cost].items():
                    for right, b in levels[right_cost].items():
                        if op == "round" and (right_cost or b == "x" or b == 0):
                            continue
                        try:
                            if cost == 3 and fn(left[0], right[0]) != target[0]:
                                continue
                            values = tuple(map(fn, left, right))
                        except ArithmeticError:
                            continue
                        if values == target:
                            return expression(op, a, b)
                        if cost < 3 and values not in seen:
                            levels[cost][values] = expression(op, a, b)
                            seen.add(values)
    return None


def witnesses(node, boundary):
    failures = {}
    for x, y, expected in boundary:
        try:
            delta = abs(s.calculate(node, x, y)-expected)
        except ArithmeticError:
            delta = float("inf")
        if delta:
            failures[x, y, expected] = delta
    if not failures:
        return []
    selected = [max(failures, key=failures.get)]
    while len(selected) < min(3, len(failures)):
        def priority(point):
            x, y, _ = point
            distance = min(abs(x-a)+abs(y-b) for a, b, _ in selected)
            return distance, failures[point]
        selected.append(max(failures, key=priority))
    return selected


def solve(public, boundary):
    examples, trace = list(public), []
    for _ in range(3):
        node = search(examples)
        errors = witnesses(node, boundary) if node is not None else []
        trace.append((node, errors))
        if node is None or not errors:
            break
        examples.extend(errors)
    return trace


def route(trace):
    node, errors = trace[-1]
    return node is None or bool(errors)


def choose(trace, public, boundary, submit):
    if not route(trace):
        return trace[-1][0]
    examples = public + [v for _, errors in trace for v in errors]
    text = submit(examples)
    try:
        candidate = s.parse(text)
    except ValueError:
        return None
    return candidate if s.score(candidate, public+boundary) else None


def verify(accepted, domains):
    if not accepted:
        raise ai.Blocked("No reviewed Java")
    methods, lines, expected = [], [], []
    for i, (name, node) in enumerate(accepted.items()):
        methods.append(f"case {i} -> {s.java(node)};")
        for partition in domains[name]:
            for x, y, result in partition:
                lines.append(f"{i} {x} {y}")
                expected.append(result)
    source = """class Selective {
    public static void main(String[] args) throws Exception {
        var reader = new java.io.BufferedReader(new java.io.InputStreamReader(System.in));
        for (String line; (line = reader.readLine()) != null;) {
            String[] fields = line.split(" ");
            long x = Long.parseLong(fields[1]), y = Long.parseLong(fields[2]);
            long result = switch (Integer.parseInt(fields[0])) {
""" + "\n".join(methods) + """
                default -> throw new AssertionError();
            };
            System.out.println(result);
        }
    }
}
"""
    with tempfile.TemporaryDirectory() as tmp:
        Path(tmp, "Selective.java").write_text(source, encoding="ascii")
        subprocess.run(["javac", "--release", "21", "-proc:none", "Selective.java"], cwd=tmp, check=True, timeout=30)
        out = subprocess.check_output(["java", "-Xmx64m", "-cp", tmp, "Selective"], cwd=tmp,
                                      input="\n".join(lines), text=True, timeout=30)
    if list(map(int, out.splitlines())) != expected:
        raise ai.Blocked("Java comparison failed")
    return dict(comparisons=len(expected), source=ai.fingerprint(source), output=ai.fingerprint(expected))


def evaluate(state, revision, workers, live, review, git):
    folder = state / "phase10" / revision
    files = ["tools/"+name+".py" for name in ("host_first", "selective_tasks", "synthesis", "independent",
                                             "reliability", "local_ai", "hybrid")]
    if git(q.TOOLS.parent, "diff", "--name-only", revision, "--", *files):
        raise ai.Blocked("Changed protocol")
    domains = {name: tasks.partition(name) for name in tasks.TASKS}
    print("Public/boundary/hidden:", *map(len, next(iter(domains.values()))))
    started = time.monotonic()
    hosts = {name: solve(public, boundary) for name, (public, boundary, _) in domains.items()}
    seconds = time.monotonic()-started
    routed = [name for name in hosts if route(hosts[name])]
    if live:
        folder.mkdir(parents=True, exist_ok=True)
        if not (folder / "timing.json").exists():
            q.save(folder / "timing.json", dict(host_seconds=seconds))
        hybrid.record(folder, "worker", list(map(str, workers["development"])), True)
    hybrid.record(folder, "routes", dict(hosts=hosts, routed=routed), live)
    timing = ai.strict_json((folder / "timing.json").read_bytes())
    worker = ai.strict_json((folder / "worker.json").read_bytes())
    print("Routed:", routed)
    rows, events, choices = {}, [], {}
    with ai.slot() if live and routed else contextlib.nullcontext():
        for i, (name, goal) in enumerate(tasks.TASKS.items()):
            public, boundary, _ = domains[name]

            def submit(examples):
                prompt = (goal + " Inputs 0 <= x <= 40, 1 <= y <= 16. Round ties upward. "
                          "Submit one integer expression using x,y, integers 0..100, parentheses, "
                          "binary + - * / %, min(a,b), max(a,b). Division truncates toward zero. "
                          "No decimals, casts, Math. prefix, conditionals or prose. Examples [x,y,result]: "
                          + ai.canonical(examples))
                row = independent.once(folder, live, name, "java", examples, 1400+i, worker, prompt,
                                       {"expression": "expression"}, lambda data: None)
                rows[name] = ai.fingerprint(row)
                events.extend(row["events"])
                text = row.get("data", {}).get("expression", "")
                print(name, ai.canonical(text))
                return text

            choices[name] = choose(hosts[name], public, boundary, submit)
    if (list(rows) != routed or len(events) != len(routed) or
            {p.name for p in folder.glob("*-java.json")} != {name+"-java.json" for name in routed}):
        raise ai.Blocked("Unexpected inference receipts")
    hybrid.record(folder, "selection", dict(rows=rows, choices=choices), live)
    scores, accepted = {}, {}
    for name, node in choices.items():
        public, boundary, hidden = domains[name]
        trace = hosts[name]
        scores[name] = [s.score(n, public+boundary+hidden) for n in (trace[0][0], trace[-1][0], node)]
        print(name, *map(int, scores[name]), "attempts", len(trace), s.java(node) if node is not None else "-")
        if scores[name][-1]:
            accepted[name] = node
    key = ai.fingerprint([revision, hosts, rows, choices, domains, scores, timing, TARGET])
    hybrid.record(folder, "results", dict(scores=scores, review=key, target_met=len(accepted) >= TARGET), live)
    print("Initial/host/combined:", *map(sum, zip(*scores.values())), "target:", TARGET)
    print(timing, "calls:", len(events), "ms:", sum(e["elapsed_ms"] for e in events),
          "load ns:", sum(e.get("load_duration") or 0 for e in events),
          "min free GiB:", min((e["free_gib"] for e in events), default=None),
          "max VRAM:", max((e["resident_vram"] for e in events), default=None))
    print("Review:", key)
    if review:
        if live or review != key or git(q.TOOLS.parent, "status", "--porcelain"):
            raise ai.Blocked("Stale review or dirty lead")
        receipt = dict(revision=revision, review=key, **verify(accepted, domains))
        hybrid.record(folder, "verification", receipt, True)
        print(ai.canonical(receipt))
