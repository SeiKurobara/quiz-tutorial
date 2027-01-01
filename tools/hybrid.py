"""Phase 4: paired delivery, sharing the repair and changing only the downstream executor."""
from collections import Counter
import contextlib
import subprocess
from dataclasses import dataclass

import local_ai as ai
import qualification as q
import reliability as r


@dataclass(frozen=True)
class Problem(q.Rule):
    source: str
    lines: tuple

    def prompt(self):
        source = (r.SOURCE / (self.source + ".java")).read_text(encoding="utf8").splitlines()
        excerpt = "\n".join(source[i-1].strip() for i in self.lines)
        return (f"Repair {self.name}. Integer x from 0 through {self.domain}. {self.goal} "
                "For predicates output 1 for true, 0 for false. "
                f"Reference {self.source}:\n{excerpt}\nFaulty parameters: {ai.canonical(self.broken)}. "
                "Submit all corrected fields.")

    def apply(self, patch, x):
        if self.family == "stride":
            if patch["stride"] <= 0:
                raise ValueError("stride must be positive")
            return int(patch["first"] <= x <= patch["last"] and (x-patch["first"]) % patch["stride"] == 0)
        if self.family == "bits":
            if not 0 <= patch["shift"] <= 8 or not 0 <= patch["mask"] <= 7:
                raise ValueError("Use shift 0..8 and mask 0..7")
            return int(((x >> patch["shift"]) & patch["mask"]) == patch["mask"])
        if self.family == "progress":
            n = patch["total"]
            if n <= 0:
                raise ValueError("total must be positive")
            return (200*min(n, max(0, x-patch["subtract"])) + n)//(2*n)
        if self.family == "cycle":
            if patch["period"] <= 0:
                raise ValueError("period must be positive")
            return x % patch["period"]
        return super().apply(patch, x)


PROBLEMS = (
    Problem("font", 24, "Accept font sizes from first to last inclusive, spaced by stride.",
            dict(first=14, last=18, stride=1), "stride", 15, "model/AppSettings", (20, 21)),
    Problem("intensity", 110, "Intensity is x minus five. Give inclusive first and last valid x, not intensity.",
            dict(first=0, last=100), "interval", 105, "model/AppSettings", (7,)),
    Problem("rights", 511, "For decimal mode x owned by student require read AND write. "
            "Use ((x >> shift) & mask) == mask; read=4, write=2, execute=1.",
            dict(shift=0, mask=4), "bits", 384, "practice/LinuxSandbox", (44, 45, 46)),
    Problem("progress", 17, "Compute rounded progress from x minus three completed out of eleven. "
            "Clamp x-subtract between 0 and total before computing percent.",
            dict(subtract=0, total=10), "progress", 14, "service/ProgressService", (155, 156)),
    Problem("track", 6, "Six lessons, x read. No labs or topic checks. Course quiz not passed. "
            "Use offset + floor((x*factor+bias)/divisor).",
            dict(offset=0, factor=100, bias=0, divisor=6), "scale", 6, "mastery/Mastery", (38, 39, 40, 41)),
    Problem("missed", 9, "Five correct out of nine. Return inclusive first and last permitted number x "
            "of distinct nonblank missed IDs.",
            dict(first=1, last=5), "interval", 4, "model/QuizAttempt", (13, 14, 15)),
    Problem("port", 1, "x=0 selects nginx:alpine and x=1 selects redis:alpine. "
            "Return below for x < boundary, otherwise above.",
            dict(boundary=1, below=8080, above=6380), "step", 1, "practice/DockerSandbox", (27, 55)),
    Problem("running", 4, "States indexed from zero: created, running, stopped, exited, Running. "
            "Give inclusive first and last matching indices; for one match first=last.",
            dict(first=1, last=4), "interval", 4, "practice/DockerSandbox", (64,)),
    Problem("detached", 12, "Branch name has x characters. Give inclusive first and last x for detached HEAD. "
            "For one match first=last.",
            dict(first=0, last=1), "interval", 0, "practice/GitSandbox", (43,)),
    Problem("streak", 12, "From an empty streak, reveal and grade x cards. Every fourth grade is a miss, "
            "all others remembered. Streak is x modulo period.",
            dict(period=3), "cycle", 8, "mastery/Flashcards", (38, 39, 40, 41, 42)),
)


def generate(rule, values, patch):
    """Use only observed oracle outputs, never the submitted implementation, for expectations."""
    rule.check(patch, values)
    changed = [x for x, y in enumerate(values) if rule.apply(rule.broken, x) != y]
    if not changed:
        raise ai.Blocked("No regression witness")
    # Include both sides of every transition into or out of defective behavior.
    edges = {0, rule.domain, changed[0], changed[-1]}
    for x in changed:
        if x > 0 and rule.apply(rule.broken, x-1) == values[x-1]:
            edges.update((x-1, x))
        if x < rule.domain and rule.apply(rule.broken, x+1) == values[x+1]:
            edges.update((x, x+1))
    cases = [dict(input=x, expected=values[x]) for x in sorted(edges)]
    witness = dict(input=changed[0], expected=values[changed[0]])
    example = dict(input=rule.example_x, expected=values[rule.example_x])
    q.validate_example(rule, values, witness, "qa")
    q.validate_example(rule, values, example, "docs")
    for case in cases + [example]:
        if rule.apply(patch, case["input"]) != case["expected"]:
            raise ai.Blocked("Generated check failed")
    return dict(cases=cases, witness=witness, example=example,
                text=f"{rule.name}: input {example['input']} → {example['expected']}")


def record(folder, name, data, live):
    path = folder / (name + ".json")
    if not path.exists() and live:
        q.save(path, data)
    if not path.exists() or ai.fingerprint(ai.strict_json(path.read_bytes())) != ai.fingerprint(data):
        raise ai.Blocked("Missing or changed " + name)


def note_status(row, repair):
    if not row["passed"]:
        return "missing"
    def normalize(text):
        return "".join(c for c in text.casefold() if c.isalnum())
    note = normalize(row["data"]["note"])
    if not note or any(note == normalize(e["error"]) for e in repair["events"] if e.get("error")):
        return "rejected_echo"
    return "needs_review"


def commentary(folder, live, rule, values, repair, seed, workers):
    # One advisory draft per distinct problem, outside the measured delivery path.
    if repair["passed"]:
        phase, role = "explanation", "documentation"
        prompt = "Explain the verified behavior to a learner in one sentence: " + ai.canonical(repair["data"])
    else:
        phase, role = "diagnosis", "development"
        error = next(e["error"] for e in repair["events"] if "error" in e)
        prompt = "Suggest a one-sentence hypothesis for this rejected repair: " + error
    task = rule.prompt().replace("Submit all corrected fields.", "") + "\n" + prompt
    def concise(data):
        if len(data["note"]) > 320:
            raise ValueError("Limit note to 320 characters")
    return r.submit(folder, live, rule.name, values, phase, q.PRIMARY, seed, ai.fingerprint(repair),
                    workers[role], task, {"note": "one sentence"}, concise)


def matrix(folder, live, workers, vectors):
    stats, notes, passed = Counter(), [], []
    for rep in range(3):
        for i, rule in enumerate(PROBLEMS):
            ticket, seed = f"{rep}-{rule.name}", 500+10*rep+i
            values = vectors[rule.name]
            def stage(phase, role, previous=None, patch=None):
                row = r.stage(folder, live, ticket, rule, values, phase, q.PRIMARY, seed,
                              False, previous, patch, workers[role])
                stats[phase + "_calls"] += len(row["events"])
                stats[phase] += int(row["passed"])
                return row
            repair = stage("repair", "development")
            if rep == 0:
                notes.append((rule, values, repair, seed))
            chain = [ai.fingerprint(repair)]
            hybrid = None
            baseline = False
            if repair["passed"]:
                patch = repair["data"]
                hybrid = generate(rule, values, patch)
                stats["hybrid"] += 1
                stats["boundary_cases"] += len(hybrid["cases"])
                qa = stage("qa", "qa", chain[-1], patch)
                chain.append(ai.fingerprint(qa))
                if qa["passed"]:
                    docs = stage("docs", "documentation", chain[-1], patch)
                    chain.append(ai.fingerprint(docs))
                    baseline = docs["passed"]
                passed.append((rule.name, ai.canonical(patch)))
            record(folder, ticket + "-result", dict(ticket=ticket, revision=folder.name, seed=seed,
                   chain=chain, baseline=baseline, hybrid=hybrid), live)
    for rule, values, repair, seed in notes:
        row = commentary(folder, live, rule, values, repair, seed, workers)
        stats["advisory_calls"] += len(row["events"])
        status = note_status(row, repair)
        stats[status] += 1
        print(rule.name, status, ai.canonical(row.get("data", "no draft")))
    expected = 1 + 7*len(PROBLEMS) + stats["repair"] + stats["qa"]
    if len(list(folder.glob("*.json"))) != expected:
        raise ai.Blocked("Unexpected records in paired evaluation")
    print("Verified repairs:", Counter(passed))
    print("Paired outcomes:", stats)
    return stats


def reference(state):
    return q.vectors(state.parent.parent / "target/devlearn-1.0.0-rc.14.0.jar", PROBLEMS, "HybridProbe")


def check_candidate(state, job):
    """Offline, exact fixture allowlist. A verified example is not an integration receipt."""
    if not isinstance(job, dict) or set(job) != {"problem", "parameters"}:
        raise ValueError("Supply only problem and parameters")
    rule = next((p for p in PROBLEMS if p.name == job["problem"]), None)
    if rule is None:
        raise ValueError("Unknown problem")
    ai.validate_shape(job["parameters"], rule.broken)
    result = generate(rule, reference(state)[rule.name], job["parameters"])
    return dict(problem=rule.name, jar=q.JAR_HASH, candidate=ai.fingerprint(job),
                checked=rule.domain+1, **result)


def evaluate(state, revision, workers, live):
    folder = state / "phase4" / revision
    if live:
        subprocess.run(["git", "diff", "--quiet", "48cd46f0834f456f050eb55dc0419d56b92779a9",
                        revision, "--", "src/main", "pom.xml"], cwd=q.TOOLS.parent, check=True)
    vectors = reference(state)
    print("Oracle inputs:", sum(map(len, vectors.values())))
    with ai.slot() if live else contextlib.nullcontext():
        if live:
            folder.mkdir(parents=True, exist_ok=True)
            roles = {k: list(map(str, workers[k])) for k in ("development", "qa", "documentation")}
            record(folder, "workers", roles, True)
        else:
            roles = ai.strict_json((folder / "workers.json").read_bytes())
        matrix(folder, live, roles, vectors)
