"""Phase 11: synthesize and regression-check the signed line model as one unit."""
import contextlib
from graphlib import TopologicalSorter
from pathlib import Path
import subprocess
import tempfile
import time

import host_first as host
import hybrid
import independent
import local_ai as ai
import qualification as q
import synthesis as s


METHODS = {
    "opposite": "Reflect coordinate x across zero. Ignore y.",
    "magnitude": "Count unit steps from x to zero. Ignore y.",
    "end": "Start at x and take y signed steps. Return the final coordinate.",
    "steps": "Start at x and take y signed steps. Return the count of unit steps walked.",
}
FAULTS = dict(opposite="x", magnitude="x", end=("-", "x", "y"), steps="y")
GRAPH = {"IntegerMove": ("IntegerPoint",), "IntegerPoint": ()}
SAMPLES = ((0, 0), (2, 0), (3, 2), (0, 4), (5, 1))
FIRST_TRIAL = "69df4f7b9f57db81fe9aa443bdd5709411b1a006"


def walk(x, y):
    path = [x]
    while y:
        direction = 1 if y > 0 else -1
        path.append(path[-1]+direction)
        y -= direction
    return path


def oracle(name, x, y):
    if name == "opposite":
        line = list(range(-12, 13))
        return line[::-1][line.index(x)]
    if name == "magnitude":
        return len(range(min(0, x), max(0, x)))
    if name == "end":
        return walk(x, y)[-1]
    if name == "steps":
        return len(walk(x, y))-1
    raise ValueError(name)


def split(name):
    point = name in ("opposite", "magnitude")
    limit = 12 if point else 6
    public, edges, hidden = [], [], []
    for x in range(-limit, limit+1):
        for y in ([0] if point else range(-6, 7)):
            sample = (x, y) in SAMPLES or (point and x in (3, 5))
            edge = abs(x) in (1, limit) or (not point and (abs(y) in (1, limit) or x == -y))
            (public if sample else edges if edge else hidden).append((x, y, oracle(name, x, y)))
    return public, edges, hidden


def int_bound(node):
    if not isinstance(node, tuple):
        return node if type(node) is int else 12
    op, a, b = node
    left, right = int_bound(a), int_bound(b)
    bound = left*right if op == "*" else left+right
    if bound > 2147483647:
        raise ValueError("Possible int overflow")
    return bound


def body(node, point):
    if isinstance(node, tuple):
        op, a, b = node
        left, right = body(a, point), body(b, point)
        if op in ("max", "min"):
            return f"Math.{op}({left}, {right})"
        if op in ("+", "-", "*"):
            return f"({left} {op} {right})"
    elif node == "x":
        return "value" if point else "start"
    elif node == "y":
        # The binary solver receives a constant zero for the absent second coordinate.
        return "0" if point else "change"
    elif type(node) is int and 0 <= node <= 100:
        return str(node)
    raise ValueError("Unsupported signed operation")


def render(nodes):
    if set(nodes) != set(METHODS):
        raise ValueError("Missing dependency")
    code = {name: body(node, name in ("opposite", "magnitude")) for name, node in nodes.items()}
    for node in nodes.values():
        int_bound(node)
    sources = {
        "IntegerPoint": """package com.devlearn.model;

/** A position on the lesson's signed number line. */
public record IntegerPoint(int value) {
    public IntegerPoint {
        if (value < -12 || value > 12) throw new IllegalArgumentException("Position outside -12..12");
    }

    public IntegerPoint opposite() {
        return new IntegerPoint(%s);
    }

    public int magnitude() {
        return %s;
    }
}
""" % (code["opposite"], code["magnitude"]),
        "IntegerMove": """package com.devlearn.model;

/** Both controls span -6..6 so every endpoint fits the line. */
public record IntegerMove(int start, int change) {
    public IntegerMove {
        if (start < -6 || start > 6 || change < -6 || change > 6)
            throw new IllegalArgumentException("Start and change must be within -6..6");
    }

    public IntegerPoint end() {
        return new IntegerPoint(%s);
    }

    public int steps() {
        return %s;
    }
}
""" % (code["end"], code["steps"]),
    }
    return {name+".java": sources[name] for name in TopologicalSorter(GRAPH).static_order()}


def regression():
    # Expected values come from the path oracle, independent of candidate expressions.
    checks = []
    for name in METHODS:
        public, edges, hidden = split(name)
        for x, y, value in public+edges+hidden:
            receiver = f"new IntegerPoint({x})" if name in ("opposite", "magnitude") else f"new IntegerMove({x}, {y})"
            suffix = ".value()" if name in ("opposite", "end") else ""
            checks.append(f'        if ({receiver}.{name}(){suffix} != {value}) failures.add("{name}");')
    return """package com.devlearn.model;
class SignedChecks {
    public static void main(String[] args) {
        var failures = new java.util.TreeSet<String>();
""" + "\n".join(checks) + """
        System.out.println(String.join(",", failures));
    }
}
"""


def check(nodes, expected):
    with tempfile.TemporaryDirectory() as tmp:
        files = dict(render(nodes), **{"SignedChecks.java": regression()})
        for filename, source in files.items():
            Path(tmp, filename).write_text(source, encoding="ascii")
        subprocess.run(["javac", "--release", "21", "-proc:none", "-d", tmp, *files],
                       cwd=tmp, check=True, timeout=30)
        failures = subprocess.check_output(["java", "-Xmx64m", "-cp", tmp, "com.devlearn.model.SignedChecks"],
                                            cwd=tmp, text=True, timeout=30).strip()
    if failures != ",".join(sorted(expected)):
        raise ai.Blocked("Unexpected regression failures: "+failures)
    return dict(files=ai.fingerprint(files), failures=sorted(expected))


def evaluate(state, revision, workers, live, review, git):
    root = q.TOOLS.parent
    changed = git(root, "diff", "--name-only", revision, "--", "tools").splitlines()
    if changed and (live or revision != FIRST_TRIAL or
                    set(changed) - {"tools/signed_delivery.py", "tools/test_signed_delivery.py"}):
        raise ai.Blocked("Changed delivery protocol")
    folder = state / "phase11" / revision
    domains = {name: split(name) for name in METHODS}
    start = time.monotonic()
    traces = {name: host.solve(public, edges) for name, (public, edges, _) in domains.items()}
    elapsed = time.monotonic()-start
    routes = [name for name in METHODS if host.route(traces[name])]
    if live:
        folder.mkdir(parents=True, exist_ok=True)
        hybrid.record(folder, "worker", list(map(str, workers["development"])), True)
        if not (folder / "timing.json").exists():
            q.save(folder / "timing.json", dict(host_seconds=elapsed))
    hybrid.record(folder, "plan", dict(graph=GRAPH, traces=traces, routes=routes), live)
    worker = ai.strict_json((folder / "worker.json").read_bytes())
    timing = ai.strict_json((folder / "timing.json").read_bytes())
    nodes, receipts = {}, {}
    with ai.slot() if live and routes else contextlib.nullcontext():
        for i, (name, goal) in enumerate(METHODS.items()):
            public, edges, _ = domains[name]

            def submit(examples):
                prompt = goal+" Use x,y, decimal integer constants, binary + - *, min and max only. Examples: "+ai.canonical(examples)
                row = independent.once(folder, live, name, "java", examples, 1600+i, worker, prompt,
                                       {"expression": "expression"}, lambda data: None)
                receipts[name] = ai.fingerprint(row)
                return row.get("data", {}).get("expression", "")

            nodes[name] = host.choose(traces[name], public, edges, submit)
    if list(receipts) != routes or len(list(folder.glob("*-java.json"))) != len(routes):
        raise ai.Blocked("Unexpected model receipts")
    hybrid.record(folder, "selection", dict(nodes=nodes, receipts=receipts), live)
    for name, node in nodes.items():
        public, edges, hidden = domains[name]
        print(name, "attempts", len(traces[name]), "partition", len(public), len(edges), len(hidden), node)
        if not s.score(node, public+edges+hidden):
            raise ai.Blocked("Incomplete signed delivery: "+name)
    sources = render(nodes)
    bridge = git(root, "hash-object", "tools/signed_delivery.py")
    key = ai.fingerprint([revision, bridge, timing, traces, receipts, sources, regression(), FAULTS])
    hybrid.record(folder, "result", dict(review=key, sources=sources), live or revision == FIRST_TRIAL)
    print(timing, "calls:", len(routes), "review:", key)
    if review:
        if live or review != key or git(root, "status", "--porcelain"):
            raise ai.Blocked("Stale review or dirty checkout")
        head = git(root, "rev-parse", "HEAD")
        for filename, source in sources.items():
            installed = root / "src/main/java/com/devlearn/model" / filename
            if installed.read_text(encoding="utf8") != source:
                raise ai.Blocked("Installed source mismatch: "+filename)
        evidence = dict(revision=head, review=key, red=check(FAULTS, METHODS), green=check(nodes, ()),
                        rollback=check(FAULTS, METHODS))
        hybrid.record(folder, head, evidence, True)
        print(ai.canonical(evidence))
