"""Matched local-only Phase 3. The lead reviews data before independent Java replay."""
from collections import Counter
import subprocess
import tempfile

import local_ai as ai
import qualification as q

BASE = "76350faba687edb4b758495487f1e0575a024303"
SOURCE = q.TOOLS.parent / "src/main/java/com/devlearn"
# Reviewed dependency slices in the pinned RC.14.0 sources, inclusive.
SLICES = {
    "level": ("mastery/Mastery", 19, 20, "offset"),
    "pass": ("mastery/Mastery", 17, 17, "first"),
    "percent": ("model/QuizAttempt", 18, 20, "bias"),
    "band": ("curriculum/EnglishResearch", 64, 67, "boundary"),
    "labs": ("mastery/Mastery", 24, 28, "first"),
    "share": ("model/MathAnswer", 31, 33, "first"),
    "ratio": ("model/MathAnswer", 15, 18, "first"),
    "length": ("model/MathAnswer", 21, 24, "first last"),
    "badge": ("model/EnglishAnswer", 8, 12, "acceptCapital"),
    "spaces": ("model/EnglishAnswer", 8, 12, "last"),
}


def route(history, i, rule):
    scores = []
    for m, model in enumerate((q.PRIMARY, q.FALLBACK)):
        row = ai.strict_json((history / f"probe-{m}-4096-{i}-0-repair.json").read_bytes())
        if (row["revision"], row["model"], row["rule"], row["context"], row["structured"]) != (
                BASE, model, rule.name, 4096, False):
            raise ai.Blocked("Wrong routing history")
        scores.append(row["passed"])
    return q.FALLBACK if scores == [False, True] else q.PRIMARY


def expand(rule, data, guided):
    if not guided:
        return data
    patch = dict(rule.broken, **data)
    if rule.name in ("share", "ratio"):
        patch["last"] = patch["first"]
    return patch


def assignment(rule, phase, guided, patch):
    task = rule.prompt()
    example = {k: False if type(v) is bool else 1 for k, v in rule.broken.items()}
    if phase != "repair":
        task = task.replace("Submit all corrected fields.", "Do not submit parameters.")
        task += "\nVerified parameters: " + ai.canonical(patch)
        task += ("\nGive one input that FAILS on the faulty version, and the correct expected output."
                 if phase == "qa" else f"\nGive input {rule.example_x} and its correct expected output.")
        example = {"input": 0, "expected": 0}
    if guided:
        source, start, end, fields = SLICES[rule.name]
        lines = (SOURCE / (source + ".java")).read_text(encoding="utf8").splitlines()
        task += f"\nReference behavior ({source}):\n" + "\n".join(lines[start-1:end])
        if phase == "repair":
            example = {k: example[k] for k in fields.split()}
            task = task.replace("Submit all corrected fields.", "Return only: " + fields + ". Other fields are fixed.")
            if rule.name in ("share", "ratio"):
                task += "\nThe host mirrors first to last for an exact match."
        elif phase == "qa":
            task += "\nCompare old and corrected boundaries. Pick a changed output, not a typical passing case."
        else:
            task += "\nUse the verified parameters only. Return integers (true=1, false=0)."
    return task, example


def check(rule, values, phase, guided, data):
    if phase != "repair":
        try:
            q.validate_example(rule, values, data, phase)
        except ValueError as exc:
            if not guided:
                raise
            x = data["input"]
            if not 0 <= x <= rule.domain:
                raise
            if phase == "qa":
                raise ValueError(f"{exc} Faulty output at {x}: {rule.apply(rule.broken, x)}. "
                                 "Use a changed boundary.") from exc
            raise ValueError(f"{exc} Evaluate the verified rule at {rule.example_x}.") from exc
        return
    try:
        rule.check(expand(rule, data, guided), values)
    except ValueError as exc:
        if not guided:
            raise
        hint = {"scale": "Offset acts after division; rounding bias acts before it. Check half a divisor.",
                "interval": "Endpoints are inclusive. Check the first and last accepted inputs.",
                "step": "The boundary is the first input using above.",
                "letter": "Check whether the opposite case must be excluded."}[rule.family]
        raise ValueError(f"{exc} {hint}") from exc


def stage(folder, live, ticket, rule, values, phase, model, seed, guided, previous, patch, worker):
    task, example = assignment(rule, phase, guided, patch)
    def validate(data):
        check(rule, values, phase, guided, data)
    return submit(folder, live, ticket, values, phase, model, seed, previous, worker, task, example, validate)


def submit(folder, live, ticket, values, phase, model, seed, previous, worker, task, example, validate,
           *, retain=False, single=False):
    path = folder / f"{ticket}-{phase}.json"
    tool = "submit_" + phase
    task = f"Read-only assignment: {worker}. Host stores {folder}/*-{phase}.json.\n" + task
    identity = ai.fingerprint([folder.name, ticket, phase, task, example, model, seed, previous, values, ai.CONFIG])
    if not path.exists():
        if not live:
            raise ai.Blocked("Missing receipt " + path.name)
        row = dict(identity=identity, events=[], passed=False)
        def checked(data):
            if retain:
                row.setdefault("proposals", []).append(data)
            validate(data)
        try:
            route_name = {"repair": "debugging", "qa": "qa", "docs": "documentation", "lesson": "content",
                           "explanation": "documentation", "diagnosis": "debugging", "java": "development"}[phase]
            data = ai.run(route_name, task, folder.name, tool, example,
                          checked, row["events"], trial=model, seed=seed, **({"single": True} if single else {}))
            row.update(passed=True, data=data)
        except ai.Blocked:
            if not row["events"] or not row["events"][-1].get("error"):
                raise
        q.save(path, row)
    row = ai.strict_json(path.read_bytes())
    events = row["events"]
    if single and (len(events) != 1 or events[0]["fallback"] != 0):
        raise ai.Blocked("Expected one response without fallback")
    if retain:
        proposals = row.get("proposals", [])
        observed = [e.get("submission") for e in events]
        for proposal in proposals:
            ai.validate_shape(proposal, example)
            fingerprint = ai.fingerprint([folder.name, tool, proposal])
            if fingerprint not in observed:
                raise ai.Blocked("Unrecorded candidate")
            observed = observed[observed.index(fingerprint)+1:]
        if row["passed"] and (not proposals or proposals[-1] != row["data"]):
            raise ai.Blocked("Missing final proposal")
    if (row["identity"] != identity or not events or any(
            e["model"] != model or e["digest"] != ai.CONFIG["models"][model]["digest"] for e in events)
            or row["passed"] is not bool(events[-1].get("accepted_shape"))
            or any(e.get("accepted_shape") for e in events[:-1])):
        raise ai.Blocked("Invalid stage receipt " + path.name)
    if row["passed"]:
        ai.validate_shape(row["data"], example)
        validate(row["data"])
        if events[-1]["submission"] != ai.fingerprint([folder.name, tool, row["data"]]):
            raise ai.Blocked("Changed submission")
    elif not events[-1].get("error"):
        raise ai.Blocked("Missing failure evidence")
    return row


def java_check(candidates, vectors):
    inputs, expected = [], []
    for rule, patch in candidates:
        rule.check(patch, vectors[rule.name])
        family = ("interval", "scale", "step", "letter").index(rule.family)
        for params in (rule.broken, patch):
            args = [int(params[k]) for k in rule.broken]
            inputs.append(" ".join(map(str, [family, rule.domain, *args, *([0]*(4-len(args)))])))
        expected.extend(rule.apply(rule.broken, x) for x in range(rule.domain+1))
        expected.extend(vectors[rule.name])
    if not inputs:
        raise ai.Blocked("No reviewed implementations")
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(["javac", "-proc:none", "-d", tmp, q.TOOLS / "evaluation/RepairCheck.java"],
                       cwd=tmp, timeout=30, check=True)
        output = subprocess.check_output(["java", "-Xmx64m", "-cp", tmp, "RepairCheck"], cwd=tmp,
                                         input="\n".join(inputs), text=True, timeout=30)
    if list(map(int, output.splitlines())) != expected:
        raise ai.Blocked("Java replay disagrees with reference")
    return len(expected)


def matrix(folder, history, workers, vectors, live):
    stats, candidates, receipts = Counter(), [], []
    jobs = [(mode, rep, i, rule, route(history, i, rule) if mode == "guided" else q.PRIMARY)
            for rep in range(3) for i, rule in enumerate(q.RULES) for mode in ("baseline", "guided")]
    for mode, rep, i, rule, model in sorted(jobs, key=lambda job: job[-1]):
        ticket = f"{mode}-{rep}-{rule.name}"
        previous = patch = None
        for phase, role in (("repair", "development"), ("qa", "qa"), ("docs", "documentation")):
            row = stage(folder, live, ticket, rule, vectors[rule.name], phase, model, 400+10*rep+i,
                        mode == "guided", previous, patch, workers[role])
            previous = ai.fingerprint(row)
            receipts.append(previous)
            stats[mode, "calls"] += len(row["events"])
            if not row["passed"]:
                stats[mode, "failed", rule.name, phase] += 1
                break
            stats[mode, phase] += 1
            if phase == "repair":
                patch = expand(rule, row["data"], mode == "guided")
                candidates.append((rule, patch))
    if len(list(folder.glob("*-*.json"))) != len(receipts):
        raise ai.Blocked("Unexpected receipts")
    template = (q.TOOLS / "evaluation/RepairCheck.java").read_text(encoding="utf8")
    return stats, candidates, ai.fingerprint([folder.name, receipts, template])


def evaluate(state, revision, workers, live, review):
    folder = state / "phase3" / revision
    history = state / "phase2" / BASE
    vectors = q.vectors(state.parent.parent / "target/devlearn-1.0.0-rc.14.0.jar")
    q.audit(history, vectors)
    manifest = folder / "workers.json"
    if live:
        with ai.slot():
            folder.mkdir(parents=True, exist_ok=True)
            roles = {role: list(map(str, workers[role])) for role in ("development", "qa", "documentation")}
            if manifest.exists() and ai.strict_json(manifest.read_bytes()) != roles:
                raise ai.Blocked("Changed workers")
            q.save(manifest, roles)
            result = matrix(folder, history, roles, vectors, True)
    else:
        result = matrix(folder, history, ai.strict_json(manifest.read_bytes()), vectors, False)
    stats, candidates, key = result
    print(stats)
    print(Counter((r.name, ai.canonical(data)) for r, data in candidates))
    print("Review fingerprint:", key)
    if review:
        if live or key != review:
            raise ai.Blocked("Review does not match")
        count = java_check(candidates, vectors)
        q.save(folder / "review.json", dict(revision=revision, reviewed=key, comparisons=count))
        print("Verified Java comparisons:", count)
