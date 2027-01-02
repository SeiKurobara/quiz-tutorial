"""Phase 8: bounded expression synthesis. No source text crosses the renderer."""
import ast
import contextlib
import itertools
import operator
from pathlib import Path
import re
import subprocess
import tempfile

import hybrid
import independent
import local_ai as ai
import qualification as q


TASKS = {
    "sessions": "How many sessions are needed to finish x drills at capacity y per session? Count a partial session.",
    "checkpoint": "A quiz has y questions, x already correct. How many more correct answers are needed to reach at least 80%? Never negative.",
    "lastPage": "Place x cards into pages of capacity y. Count cards on the last nonempty page, or zero when there are no cards.",
    "wrap": "A circular review queue has y cards. Start at index zero and move x steps forward. Return the zero-based index.",
    "wholeParts": "A strip has y equal pieces per whole. Given x pieces, return the number of pieces in complete wholes only.",
    "interior": "How many positive multiples of y are strictly less than x? Exclude both endpoints of the number line.",
}
SAMPLES = ((0, 5), (1, 3), (4, 5), (5, 5), (6, 5), (7, 3), (12, 4), (2, 9), (11, 12))
OPS = {ast.Add: "+", ast.Sub: "-", ast.Mult: "*", ast.Div: "/", ast.Mod: "%"}


def quotient(a, b):
    return abs(a) // abs(b) * (-1 if (a < 0) != (b < 0) else 1)


FUNCTIONS = {"+": operator.add, "-": operator.sub, "*": operator.mul, "/": quotient,
             "%": lambda a, b: a - quotient(a, b)*b, "min": min, "max": max}


def parse(text):
    if not re.fullmatch(r"[xymina0-9 +*/%(),-]{1,120}", text) or "0x" in text:
        raise ValueError("alphabet")
    try:
        tree = ast.parse(text.strip(), mode="eval").body
    except SyntaxError as exc:
        raise ValueError("syntax") from exc
    if sum(1 for _ in ast.walk(tree)) > 60:
        raise ValueError("size")

    def visit(node):
        if isinstance(node, ast.Name) and node.id in ("x", "y"):
            return "x" if node.id == "x" else "y"
        if isinstance(node, ast.Constant) and type(node.value) is int and 0 <= node.value <= 100:
            return node.value
        if isinstance(node, ast.BinOp) and type(node.op) in OPS:
            return OPS[type(node.op)], visit(node.left), visit(node.right)
        if (isinstance(node, ast.Call) and isinstance(node.func, ast.Name)
                and node.func.id in ("min", "max") and len(node.args) == 2 and not node.keywords):
            return ("min" if node.func.id == "min" else "max"), *map(visit, node.args)
        raise ValueError("operation")

    return visit(tree)


def calculate(node, x, y):
    if not isinstance(node, tuple):
        return x if node == "x" else y if node == "y" else node
    op, a, b = node
    value = FUNCTIONS[op](calculate(a, x, y), calculate(b, x, y))
    if not -(2**63) <= value < 2**63:
        raise OverflowError
    return value


def java(node):
    if not isinstance(node, tuple):
        if node in ("x", "y"):
            return node
        if type(node) is not int or not 0 <= node <= 100:
            raise ValueError("invalid leaf")
        return f"{node}L"
    op, a, b = node
    if op in ("min", "max"):
        return f"Math.{op}({java(a)}, {java(b)})"
    if op not in OPS.values():
        raise ValueError("invalid operator")
    return f"({java(a)} {op} {java(b)})"


def score(node, cases):
    if node is None:
        return False
    try:
        return all(calculate(node, x, y) == expected for x, y, expected in cases)
    except ArithmeticError:
        return False


def search(public):
    """First public fit, in increasing operation count, at most two operations."""
    atoms = ["x", "y", *range(11), 80, 100]
    pairs = list(itertools.product(FUNCTIONS, atoms, atoms))
    pool = itertools.chain(atoms, pairs, itertools.product(FUNCTIONS, atoms, pairs),
                           itertools.product(FUNCTIONS, pairs, atoms))
    return next((node for node in pool if score(node, public)), None)


def cases(name):
    # Independent finite-domain specifications by packing, counting and iteration.
    for y in range(1, 13):
        for x in range(y+1 if name == "checkpoint" else 49):
            pages = [list(range(x))[i:i+y] for i in range(0, x, y)]
            if name == "sessions":
                expected = len(pages)
            elif name == "checkpoint":
                expected = next(n for n in range(y-x+1) if 100*(x+n) >= 80*y)
            elif name == "lastPage":
                expected = len(pages[-1]) if pages else 0
            elif name == "wrap":
                expected = next(itertools.islice(itertools.cycle(range(y)), x, None))
            elif name == "wholeParts":
                expected = sum(len(page) for page in pages if len(page) == y)
            elif name == "interior":
                expected = len(range(y, x, y))
            else:
                raise ValueError(name)
            yield (x, y, expected)


def compile_check(accepted):
    if not accepted:
        raise ai.Blocked("No accepted candidates")
    methods, lines, expected = [], [], []
    for i, (name, node) in enumerate(accepted):
        methods.append(f"case {i} -> {java(node)};")
        for x, y, result in cases(name):
            lines.append(f"{i} {x} {y}")
            expected.append(result)
    source = """class Review {
    public static void main(String[] args) throws Exception {
        var reader = new java.io.BufferedReader(new java.io.InputStreamReader(System.in));
        for (String line; (line = reader.readLine()) != null;) {
            var fields = line.split(" ");
            long x = Long.parseLong(fields[1]), y = Long.parseLong(fields[2]);
            long result = switch (Integer.parseInt(fields[0])) {
""" + "\n".join(methods) + """
                default -> throw new IllegalArgumentException();
            };
            System.out.println(result);
        }
    }
}
"""
    with tempfile.TemporaryDirectory() as tmp:
        Path(tmp, "Review.java").write_text(source, encoding="ascii")
        subprocess.run(["javac", "--release", "21", "-proc:none", "Review.java"], cwd=tmp, check=True, timeout=30)
        actual = subprocess.check_output(["java", "-Xmx64m", "-cp", tmp, "Review"], cwd=tmp,
                                         input="\n".join(lines), text=True, timeout=30)
    if list(map(int, actual.splitlines())) != expected:
        raise ai.Blocked("Java mismatch")
    return dict(comparisons=len(expected), source=ai.fingerprint(source), output=ai.fingerprint(expected))


def evaluate(state, revision, workers, live, review, git):
    folder = state / "phase8" / revision
    root = q.TOOLS.parent
    if git(root, "diff", "--name-only", revision, "--", "tools/synthesis.py"):
        raise ai.Blocked("Changed synthesis protocol")
    inputs = {name: list(cases(name)) for name in TASKS}
    public = {name: [v for v in values if v[:2] in SAMPLES] for name, values in inputs.items()}
    baseline = {name: search(values) for name, values in public.items()}
    rows, events, frozen = {}, [], {}
    with ai.slot() if live else contextlib.nullcontext():
        if live:
            folder.mkdir(parents=True, exist_ok=True)
            worker = list(map(str, workers["development"]))
            hybrid.record(folder, "worker", worker, True)
        else:
            worker = ai.strict_json((folder / "worker.json").read_bytes())
        for rep in range(3):
            for i, (name, goal) in enumerate(TASKS.items()):
                ticket = f"{name}-{rep}"
                domain = "0 <= x <= y" if name == "checkpoint" else "0 <= x <= 48"
                task = (f"{goal} Inputs: {domain}, 1 <= y <= 12. Submit one expression only. "
                        "Allowed: x, y, integers 0 through 100, parentheses, binary + - * / %, min(a,b), max(a,b). "
                        "Java integer division truncates toward zero. No statements, Math. prefix or prose. "
                        "Examples [x,y,result]: " + ai.canonical(public[name]))
                row = independent.once(folder, live, ticket, "java", public[name], 1000+rep*len(TASKS)+i,
                                       worker, task, {"expression": "expression"}, lambda data: None)
                rows[ticket] = ai.fingerprint(row)
                events.extend(row["events"])
                text = row.get("data", {}).get("expression", "")
                try:
                    node = parse(text)
                except ValueError:
                    node = None
                chosen = node if score(node, public[name]) else baseline[name]
                frozen[ticket] = (name, node, baseline[name], chosen)
                print(ticket, ai.canonical(text), "selected:", java(chosen) if chosen is not None else "-")
    hybrid.record(folder, "selection", dict(rows=rows, frozen=frozen), live)
    results, accepted = {}, []
    for ticket, (name, raw, host, chosen) in frozen.items():
        flags = [score(candidate, inputs[name]) for candidate in (raw, host, chosen)]
        results[ticket] = flags
        if flags[2]:
            accepted.append((name, chosen))
        print(ticket, "model/host/combined", *map(int, flags))
    key = ai.fingerprint([revision, rows, frozen, inputs, results])
    hybrid.record(folder, "results", dict(scores=results, review=key), live)
    print("Totals:", *map(sum, zip(*results.values())), "calls:", len(events),
          "ms:", sum(e["elapsed_ms"] for e in events), "load ns:", sum(e.get("load_duration", 0) for e in events),
          "min free GiB:", min(e["free_gib"] for e in events), "max VRAM:", max(e["resident_vram"] for e in events))
    print("Review:", key)
    if review:
        if live or review != key or git(root, "status", "--porcelain"):
            raise ai.Blocked("Stale review or uncommitted changes")
        receipt = dict(revision=revision, review=key, **compile_check(accepted))
        hybrid.record(folder, "verification", receipt, True)
        print(ai.canonical(receipt))
