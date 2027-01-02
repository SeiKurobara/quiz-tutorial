"""Phase 9: paired boundary-guided repair with a sealed interior test set."""
import contextlib
from pathlib import Path
import subprocess
import tempfile
import time

import hybrid
import independent
import local_ai as ai
import qualification as q
import synthesis as s
from synthesis_depth import deeper


TASKS = {
    "padding": "Add as few blank cards as possible to x cards so every row of width y is full. Return blanks added, zero for empty or full rows.",
    "milestone": "Milestones occur every y solved drills. Return the total at the next milestone strictly beyond x drills.",
    "roundGrid": "On a number line, return the multiple of y nearest to x. Round exact ties upward.",
    "reverse": "Repeatedly read card indices y-1 down to 0, then restart. Return the index at zero-based position x.",
    "window": "A page skips the first y items of a list of x items, then displays up to y more. How many does it display?",
    "bonus": "For each complete set of y drills among x, earn two bonus points. Return x plus all bonuses.",
    "percent": "Return x as a percentage of y, rounded to the nearest integer, ties upward. Values over 100 are valid.",
    "overdue": "A review is due on day y. Count days strictly after day y through day x inclusive, capped at 7. Never negative.",
    "pairs": "In each complete group of y students form disjoint pairs, leaving one out if necessary. Ignore incomplete groups. Return total pairs from x students.",
    "spacing": "On a strip of length x place marks at 0, y, 2y and so on up to x inclusive. Return the distance from x to the second-last mark, or x if only one mark exists.",
}
PUBLIC = ((1, 2), (3, 4), (4, 4), (5, 4), (9, 3), (13, 5), (21, 8), (30, 7))


def reference(name, x, y):
    marks = list(range(0, x+1, y))
    groups = [list(range(i, i+y)) for i in marks if i+y <= x]
    if name == "padding":
        return next(n for n in range(y) if x+n in range(0, x+y, y))
    if name == "milestone":
        return next(n for n in range(0, x+y+1, y) if n > x)
    if name == "roundGrid":
        return min(range(0, x+y+1, y), key=lambda n: (abs(n-x), -n))
    if name == "reverse":
        return (list(reversed(range(y)))*(x+1))[x]
    if name == "window":
        return len(list(range(x))[y:][:y])
    if name == "bonus":
        return x + sum(2 for _ in groups)
    if name == "percent":
        from decimal import Decimal, ROUND_HALF_UP
        return int((Decimal(x*100)/y).to_integral_value(rounding=ROUND_HALF_UP))
    if name == "overdue":
        return len(range(y+1, x+1)[:7])
    if name == "pairs":
        return sum(len(list(zip(group[::2], group[1::2]))) for group in groups)
    if name == "spacing":
        return x-marks[-2] if len(marks) > 1 else x
    raise ValueError(name)


def split(name):
    public = [(x, y, reference(name, x, y)) for x, y in PUBLIC]
    boundary, hidden = [], []
    for y in range(1, 13):
        edges = {0, 1, 35, 36}
        for pivot in (y//2, y, 2*y, 3*y):
            edges.update((pivot-1, pivot, pivot+1))
        for x in range(37):
            if (x, y) not in PUBLIC:
                (boundary if x in edges else hidden).append((x, y, reference(name, x, y)))
    return public, boundary, hidden


def witness(node, examples):
    for x, y, expected in examples:
        try:
            actual = s.calculate(node, x, y)
        except ArithmeticError:
            actual = "undefined"
        if actual != expected:
            return (x, y, expected, actual)
    return None


def host(public, boundary):
    examples, trace = list(public), []
    for _ in range(3):
        node = deeper(examples)
        error = witness(node, boundary) if node is not None else None
        trace.append((node, error))
        if not error:
            break
        examples.append(error[:3])
    return trace


def propose(goal, public, boundary, submit):
    prompt = (goal + " Inputs: 0 <= x <= 36, 1 <= y <= 12. Submit only an integer expression. "
              "Use x, y, constants 0..100, parentheses, binary + - * / %, min(a,b), max(a,b). "
              "Division truncates toward zero. No casts, decimals, Math. prefix, conditionals or prose. "
              "Examples [x,y,expected]: " + ai.canonical(public))
    seen, trace = set(), []
    for attempt in range(3):
        text = submit(attempt, prompt)
        try:
            node = s.parse(text)
            error = witness(node, public+boundary)
            feedback = ("Counterexample [x,y,expected,observed]: " + ai.canonical(error)) if error else ""
            identity = s.java(node).replace("Math.", "").replace("L", "")
        except ValueError:
            node = None
            feedback = "Invalid grammar. Use only the listed integer operations. For a call use min or max."
            identity = text
        duplicate = identity in seen
        trace.append((node, feedback, duplicate))
        if not feedback or duplicate:
            break
        seen.add(identity)
        # Only canonical host output, never free-form response text, enters the next prompt.
        prompt += f" Rejected attempt {attempt+1}: " + (identity if node is not None else "invalid") + \
                  ". " + feedback + " Return a different corrected expression."
    return trace


def select(host_trace, model_trace):
    h, m = host_trace[-1], model_trace[-1]
    return h[0] if h[0] is not None and not h[1] else m[0] if not m[1] else None


def verify(accepted):
    if not accepted:
        raise ai.Blocked("No accepted implementations")
    methods, expected = [], []
    for i, (name, node) in enumerate(accepted):
        methods.append(f"case {i} -> {s.java(node)};")
        expected.extend(reference(name, x, y) for y in range(1, 13) for x in range(37))
    source = """class Grid {
    public static void main(String[] args) {
        for (int task = 0; task < COUNT; task++)
            for (long y = 1; y <= 12; y++)
                for (long x = 0; x <= 36; x++) {
                    long value = switch (task) {
""".replace("COUNT", str(len(methods))) + "\n".join(methods) + """
                        default -> throw new AssertionError();
                    };
                    System.out.println(value);
                }
    }
}
"""
    with tempfile.TemporaryDirectory() as tmp:
        Path(tmp, "Grid.java").write_text(source, encoding="ascii")
        subprocess.run(["javac", "--release", "21", "-proc:none", "Grid.java"], cwd=tmp, check=True, timeout=30)
        output = subprocess.check_output(["java", "-Xmx64m", "-cp", tmp, "Grid"], cwd=tmp, text=True, timeout=30)
    if list(map(int, output.splitlines())) != expected:
        raise ai.Blocked("Java mismatch")
    return dict(comparisons=len(expected), source=ai.fingerprint(source), output=ai.fingerprint(expected))


def evaluate(state, revision, workers, live, review, git):
    folder = state / "phase9" / revision
    if git(q.TOOLS.parent, "diff", "--name-only", revision, "--", "tools"):
        raise ai.Blocked("Changed trial code")
    domains = {name: split(name) for name in TASKS}
    print("Public/boundary/hidden per task:", *map(len, next(iter(domains.values()))))
    start = time.monotonic()
    hosts = {name: host(public, boundary) for name, (public, boundary, _) in domains.items()}
    elapsed = time.monotonic()-start
    events, rows, frozen = [], {}, {}
    with ai.slot() if live else contextlib.nullcontext():
        if live:
            folder.mkdir(parents=True, exist_ok=True)
            hybrid.record(folder, "worker", list(map(str, workers["development"])), True)
            if not (folder / "timing.json").exists():
                q.save(folder / "timing.json", dict(host_seconds=elapsed))
        worker = ai.strict_json((folder / "worker.json").read_bytes())
        for i, (name, goal) in enumerate(TASKS.items()):
            public, boundary, _ = domains[name]

            def submit(attempt, prompt):
                ticket = f"{name}-{attempt}"
                row = independent.once(folder, live, ticket, "java", public, 1200+3*i+attempt,
                                       worker, prompt, {"expression": "expression"}, lambda data: None)
                rows[ticket] = ai.fingerprint(row)
                events.extend(row["events"])
                text = row.get("data", {}).get("expression", "")
                print(ticket, ai.canonical(text))
                return text

            model = propose(goal, public, boundary, submit)
            frozen[name] = hosts[name], model, select(hosts[name], model)
    if {p.name for p in folder.glob("*-java.json")} != {ticket+"-java.json" for ticket in rows}:
        raise ai.Blocked("Unexpected stage receipts")
    hybrid.record(folder, "selection", dict(rows=rows, frozen=frozen), live)
    scores, accepted = {}, []
    for name, (h, m, chosen) in frozen.items():
        public, boundary, hidden = domains[name]
        candidates = (h[0][0], h[-1][0], m[0][0], m[-1][0], chosen)
        scores[name] = [s.score(node, public+boundary+hidden) for node in candidates]
        print(name, *map(int, scores[name]), "host attempts", len(h), "selected",
              s.java(chosen) if chosen is not None else "-")
        if scores[name][-1]:
            accepted.append((name, chosen))
    timing = ai.strict_json((folder / "timing.json").read_bytes())
    key = ai.fingerprint([revision, rows, frozen, domains, scores, timing])
    hybrid.record(folder, "results", dict(scores=scores, review=key), live)
    print("Host initial/final, model initial/final, combined:", *map(sum, zip(*scores.values())))
    print(timing, "calls:", len(events), "ms:", sum(e["elapsed_ms"] for e in events),
          "load ns:", sum(e.get("load_duration", 0) for e in events),
          "min free GiB:", min(e["free_gib"] for e in events), "max VRAM:", max(e["resident_vram"] for e in events))
    print("Review:", key)
    if review:
        if live or review != key or git(q.TOOLS.parent, "status", "--porcelain"):
            raise ai.Blocked("Stale review or dirty lead")
        receipt = dict(revision=revision, review=key, **verify(accepted))
        hybrid.record(folder, "verification", receipt, True)
        print(ai.canonical(receipt))
