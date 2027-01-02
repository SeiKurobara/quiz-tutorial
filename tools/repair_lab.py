"""Phase 12. Offline, isolated Java token repair with no reference-source access in search."""
import difflib
from pathlib import Path
import re
import subprocess
import tempfile
import time

import hybrid
import local_ai as ai
import qualification as q
import signed_delivery as signed


MODEL = ("IntegerPoint", "IntegerMove", "StripFraction", "FractionOrder")
FILES = {name: "model/"+name+".java" for name in MODEL}
FILES.update(IntegerLine="ui/IntegerLine.java", ReadingPage="ui/learning/ReadingPage.java")
REGIONS = {
    "pointBounds": ("IntegerPoint", "public IntegerPoint {"),
    "moveBounds": ("IntegerMove", "public IntegerMove {"),
    "fractionBounds": ("StripFraction", "public StripFraction {"),
    "opposite": ("IntegerPoint", "public IntegerPoint opposite()"),
    "magnitude": ("IntegerPoint", "public int magnitude()"),
    "end": ("IntegerMove", "public IntegerPoint end()"),
    "steps": ("IntegerMove", "public int steps()"),
    "compare": ("FractionOrder", "public static int compare("),
    "ascending": ("FractionOrder", "public static List<StripFraction> ascending("),
    "reflection": ("IntegerLine", "private void refresh()"),
    "motion": ("IntegerLine", "private void refresh()"),
}
GROUPS = (("+", "-", "*"), ("<", ">", "<=", ">=", "==", "!="), ("||", "&&"),
          ("min", "max"), ("start", "change"), ("left", "right"),
          ("numerator", "denominator"), ("long", "int"))
TOKEN = re.compile(r'"(?:\\.|[^"\\])*"|[A-Za-z_]\w*|\d+|<=|>=|==|!=|&&|\|\||[+*<>-]')
LIMIT = 96


def edits(files, failure):
    """Rank single-site edits by the first failing layer. No access to injection metadata."""
    if failure not in REGIONS:
        return
    name, signature = REGIONS[failure]
    text = files[name]
    start = text.index("{", text.index(signature))+1
    end = text.index("\n    }", start)
    for token in TOKEN.finditer(text, start, end):
        old = token.group()
        alternatives = next((group for group in GROUPS if old in group), ())
        if old.isdigit():
            alternatives = (str(int(old)-1), str(int(old)+1), "0", "1")
        if old == "-" and (text[token.start()-1] != " " or text[token.end()].isdigit()):
            continue
        if name == "IntegerLine" and old in ("+", "-", "*"):
            continue  # String concatenations are not arithmetic edit sites.
        if old in ("start", "change") and name == "IntegerLine" and not text.startswith(".getValue()", token.end()):
            continue
        for new in dict.fromkeys(alternatives):
            if new == old or (old.isdigit() and new.startswith("-")):
                continue
            changed = text[:token.start()]+new+text[token.end():]
            yield dict(files, **{name: changed})


def probe(variants, hidden=False):
    """One javac invocation and one headless EDT per batch; unique packages prevent class reuse."""
    if not variants:
        return []
    with tempfile.TemporaryDirectory() as temp:
        folder = Path(temp)
        paths = []
        calls = []
        harness = (q.TOOLS/"evaluation/RepairProbe.java").read_text(encoding="utf8")
        for i, files in enumerate(variants):
            prefix = f"v{i}"
            (folder/prefix).mkdir()
            for name, text in {**files, "RepairProbe": harness}.items():
                target = f"{prefix}/{name}.java"
                paths.append(target)
                (folder/target).write_text(text.replace("com.devlearn.", prefix+"."), encoding="utf8")
            calls.append(f'System.out.println("{i}:" + {prefix}.ui.RepairProbe.run({str(hidden).lower()}));')
        runner = """class Batch {
            public static void main(String[] args) throws Exception {
                javax.swing.SwingUtilities.invokeAndWait(() -> {
        """ + "\n".join(calls) + "\n}); } }\n"
        (folder/"Batch.java").write_text(runner, encoding="ascii")
        (folder/"sources").write_text("\n".join(paths), encoding="ascii")
        compiler = subprocess.run(["javac", "-XDrawDiagnostics", "-encoding", "UTF-8", "--release", "21",
                                   "-proc:none", "-d", ".", "Batch.java", "@sources"], cwd=folder,
                                  capture_output=True, timeout=120)
        if compiler.returncode:
            diagnostics = compiler.stderr.decode(errors="replace")
            if compiler.returncode != 1 or "compiler.err." not in diagnostics:
                raise ai.Blocked("Compiler infrastructure failure: "+diagnostics[-500:])
            # Attribute a type error to one variant, never to the rest of its batch.
            if len(variants) == 1:
                return ["compile:"+ai.fingerprint(diagnostics)]
            mid = len(variants)//2
            return probe(variants[:mid], hidden)+probe(variants[mid:], hidden)
        lines = subprocess.check_output(["java", "-Djava.awt.headless=true", "-Xmx256m", "-cp", ".", "Batch"],
                                        cwd=folder, timeout=90, text=True).splitlines()
    if len(lines) != len(variants) or any(not line.startswith(f"{i}:") for i, line in enumerate(lines)):
        raise ai.Blocked("Incomplete Java evidence")
    return [line.partition(":")[2] for line in lines]


def repair(broken, symptom, execute=probe):
    current, history = broken, []
    seen = {ai.fingerprint(broken)}
    for _ in range(2):
        if not symptom:
            break
        group = symptom.split(",")[0]
        candidates = []
        for variant in edits(current, group):
            key = ai.fingerprint(variant)
            if key not in seen:
                seen.add(key)
                candidates.append(variant)
            if len(candidates) == LIMIT:
                break
        outcomes = execute(candidates)
        history.append(dict(symptom=symptom, count=len(candidates), outcomes=ai.fingerprint(outcomes)))
        selected = next((i for i, result in enumerate(outcomes) if not result), None)
        if selected is None:
            selected = next((i for i, result in enumerate(outcomes)
                             if group not in result.split(",") and result.split(",")[0] in REGIONS), None)
        if selected is None:
            break
        current, symptom = candidates[selected], outcomes[selected]
    return current, history


def bind(node, examples):
    """Specialize an unused argument only if it is constant throughout its declared domain."""
    if isinstance(node, tuple):
        op, a, b = node
        return op, bind(a, examples), bind(b, examples)
    if node in ("x", "y"):
        values = {row[0 if node == "x" else 1] for row in examples}
        if len(values) == 1:
            return next(iter(values))
    return node


def unary(node):
    if isinstance(node, tuple):
        return unary(node[1]) and unary(node[2])
    return node != "y"


def renderer_control():
    """Reproduce the old unary renderer's missing-input rejection without running archived code."""
    import host_first
    nodes = {}
    rejected = []
    for name in signed.METHODS:
        public, edges, hidden = signed.split(name)
        node = host_first.solve(public, edges)[-1][0]
        if name in ("opposite", "magnitude") and not unary(node):
            rejected.append(name)
        # Input coordinates only; never infer a binding from expected return values.
        nodes[name] = bind(node, [row[:2] for row in public+edges+hidden])
        if name in ("opposite", "magnitude") and not unary(nodes[name]):
            raise ai.Blocked("Unbound input")
    if rejected != ["opposite", "magnitude"]:
        raise ai.Blocked("Known regression did not reproduce")
    return dict(rejected=rejected, repaired=signed.check(nodes, ()))


def inject(files, mutations):
    result = files.copy()
    for name, before, after in mutations:
        if name not in FILES or result[name].count(before) != 1 or before == after:
            raise ai.Blocked("Invalid fixture")
        result[name] = result[name].replace(before, after)
    return result


def diff(before, after):
    return {name: list(difflib.unified_diff(before[name].splitlines(), after[name].splitlines(),
                                             lineterm="", n=0)) for name in before if before[name] != after[name]}


def run(team, live, saved):
    root = team.TOOLS.parent
    head = team.git(root, "rev-parse", "HEAD")
    revision = saved or head
    if (not re.fullmatch("[a-f0-9]{40}", revision) or live and saved or
            team.git(root, "status", "--porcelain") or
            team.git(root, "diff", "--name-only", revision, "--", "tools", "src/main/java")):
        raise ai.Blocked("Use a clean matching revision")
    fixture = team.git(root, "log", "-1", "--format=%H", revision, "--", "tools/evaluation/repair-cases.json")
    if not fixture or team.git(root, "diff", "--name-only", fixture+"^", fixture) != "tools/evaluation/repair-cases.json":
        raise ai.Blocked("Use the isolated fixture commit; freeze the engine first")
    folder = team.STATE / "phase12" / revision
    if live:
        folder.mkdir(parents=True, exist_ok=True)
    cases = ai.strict_json((q.TOOLS/"evaluation/repair-cases.json").read_bytes())
    clean = {k: (root/"src/main/java/com/devlearn"/v).read_text(encoding="utf8") for k, v in FILES.items()}
    started = time.monotonic()
    control = renderer_control()
    broken = [inject(clean, mutations) for mutations in cases.values()]
    red = probe([clean]+broken)
    if red[0] or not all(red[1:]) or any(r.startswith("compile:") for r in red):
        raise ai.Blocked("Clean control failed or undetected fixture: "+str(red))
    choices, records = [], {}
    for name, source, failure in zip(cases, broken, red[1:]):
        chosen, trace = repair(source, failure)
        choices.append(chosen)
        records[name] = dict(red=failure, before=ai.fingerprint(source), after=ai.fingerprint(chosen),
                             trace=trace, patch=diff(source, chosen))
        print(name, failure, [step["count"] for step in trace], records[name]["patch"], flush=True)
    hybrid.record(folder, "selection", dict(revision=revision, control=control, records=records), live)
    visible = probe(choices)
    hidden = probe([clean]+choices, True)
    rollback = probe(broken)
    if hidden[0] or rollback != red[1:]:
        raise ai.Blocked("Hidden control or rollback failed")
    results = {name: dict(visible=a, hidden=b, passed=not a and not b)
               for name, a, b in zip(cases, visible, hidden[1:])}
    if team.git(root, "status", "--porcelain") or team.git(root, "rev-parse", "HEAD") != head:
        raise ai.Blocked("Lead changed during verification")
    evidence = dict(revision=revision, control=control, selection=ai.fingerprint(records), results=results, rollback=rollback)
    hybrid.record(folder, "results", evidence, live)
    print(ai.canonical(results))
    print("Passed", sum(r["passed"] for r in results.values()), "/", len(results),
          "seconds", round(time.monotonic()-started, 3), "receipt", ai.fingerprint(evidence))
