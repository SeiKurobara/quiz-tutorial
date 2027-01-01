"""One-shot qualification. No model-authored text is compiled, executed or applied."""
from collections import Counter
import contextlib
import subprocess

import assistance as a
import hybrid as h
import local_ai as ai
import qualification as q
import reliability as r


class Problem(h.Problem):
    def apply(self, patch, x):
        if self.family == "rotate":
            if patch["length"] < 1:
                raise ValueError("Invalid deck length")
            return (x + patch["slot"]) % patch["length"]
        if self.family == "installed":
            if patch["capacity"] < 1:
                raise ValueError("Invalid capacity")
            return min(patch["capacity"], max(0, x - patch["skip"]))
        return super().apply(patch, x)


def problems():
    for i in range(5):
        size = 7 + 2*i
        yield Problem(f"topk{i}", 32, f"With {size} logits, topK=x-{i}, temperature=1 and topP=1, "
                      "give inclusive first and last valid x.", dict(first=0, last=16),
                      "interval", size, "visual/TinyDecoder", (50, 51, 52, 53))
        yield Problem(f"rotate{i}", 32, f"Original IDs 0 through {size-1}. No misses, history length x. "
                      f"Find original ID at zero-based position {i+1} after rotation. Formula (x+slot) modulo length.",
                      dict(length=6, slot=0), "rotate", size+1, "mastery/StudyPlan", (38, 39, 40, 41))
        yield Problem(f"installed{i}", 32, f"Completed IDs are 0 through x-1. Installed IDs start at {i+2} "
                      f"and end at {i+size+1} inclusive. Count overlap using min(capacity,max(0,x-skip)).",
                      dict(capacity=6, skip=0), "installed", size+3, "service/LearningSummary", (31, 32))
        yield Problem(f"glyph{i}", 511, f"Check if character at index {2*i+1} of permissions for decimal mode x "
                      "is not a dash. Index 0 is file type. Formula ((x >> shift) & mask) == mask.",
                      dict(shift=0, mask=3), "bits", 420, "practice/LinuxSandbox", (39, 40, 41, 42))
        scale = "Use offset + floor((factor*x+bias)/divisor) with integer fields."
        scores = [23 + 7*j for j in range(i+1)]
        yield Problem(f"average{i}", 100, f"Previous integer scores {scores}. Append x and round the mean "
                      f"to nearest integer, ties up. {scale}", dict(offset=0, factor=1, bias=0, divisor=1),
                      "scale", 55, "service/LearningSummary", (35, 36, 37))
        yield Problem(f"nucleus{i}", 63, f"Count nonzero probabilities for {size} equal logits, temperature 1, "
                      f"topK={size} and topP=(x+1)/64. {scale}",
                      dict(offset=0, factor=size, bias=0, divisor=60), "scale", 31,
                      "visual/TinyDecoder", (64, 65, 67, 68, 71, 72, 73, 74, 75, 76))


RULES = tuple(problems())
JAVA = {
    "Due": "static boolean ready(long due, long today). Negative due means unscheduled. "
           "Otherwise ready on or after due, including today. Avoid overflow.",
    "Rotation": "static int position(long attempts, int size). Reject negative attempts or nonpositive "
                "size with IllegalArgumentException. Return the zero-based circular offset, including Long.MAX_VALUE.",
    "Batch": "static List<Integer> select(List<Long> due, long today, long attempts, int limit). "
             "Use Due.ready(long due,long today) and Rotation.position(long attempts,int size). "
             "Return immutable original indices, in circular order starting at that position, for ready entries "
             "only. At most one traversal, stop at limit. Reject negative attempts or limit with "
             "IllegalArgumentException even on empty input. No mutation. java.util.* available.",
}


def choose(rule, proposals, examples):
    for patch in proposals:
        try:
            if not a.mismatch(rule, patch, examples):
                return patch
        except ValueError:
            continue
    return a.search(rule, proposals, examples)["patch"] or a.joint_scale(rule, examples)


def once(folder, live, ticket, phase, examples, seed, worker, task, shape, validate):
    receipt = folder / f"{ticket}-{phase}.json"
    marker = receipt.with_suffix(".pending")
    if live and not receipt.exists():
        # Do not spend another response after an uncertain interruption.
        with marker.open("x", encoding="ascii") as stream:
            stream.write(str(seed))
    row = r.submit(folder, live, ticket, examples, phase, q.PRIMARY, seed, None, worker, task,
                   shape, validate, retain=True, single=True)
    if live:
        marker.unlink(missing_ok=True)
    return row


def matrix(folder, live, worker, vectors):
    frozen, events = [], []
    for rep in range(3):
        for i, rule in enumerate(RULES):
            seed, ticket = 700 + rep*len(RULES)+i, f"{rep}-{rule.name}"
            public = a.split(rule, vectors[rule.name])
            task, shape = r.assignment(rule, "repair", False, None)
            row = once(folder, live, ticket, "repair", public, seed, worker, task, shape, lambda data: None)
            events.extend(row["events"])
            proposals = row.get("proposals", [])
            if bool(proposals) != row["passed"]:
                raise ai.Blocked("Inconsistent single proposal")
            raw = None
            if proposals:
                try:
                    if not a.mismatch(rule, proposals[0], public):
                        raw = proposals[0]
                except ValueError:
                    pass
            choices = dict(raw=raw, assisted=choose(rule, proposals, public), host=choose(rule, [], public))
            decision = dict(seed=seed, receipt=ai.fingerprint(row), choices=choices)
            h.record(folder, ticket+"-choice", decision, live)
            frozen.append((rule, ticket, decision))
    counts, families = Counter(), {}
    for rule, ticket, decision in frozen:
        scores = {arm: a.deliver(rule, vectors[rule.name], patch) for arm, patch in decision["choices"].items()}
        h.record(folder, ticket+"-result", dict(decision=ai.fingerprint(decision), scores=scores), live)
        for arm, result in scores.items():
            counts[arm, result["status"]] += 1
            families.setdefault(rule.name[:-1], Counter())[arm] += int(result["status"] == "passed")
    print(counts, families)
    print("Primary calls", len(events), "ms", sum(e["elapsed_ms"] for e in events),
          "load s", round(sum(e.get("load_duration") or 0 for e in events)/1e9, 2),
          "min sampled free GiB", min(e["free_gib"] for e in events))
    return counts


def drafts(folder, live, worker):
    rows = {}
    for i, (name, spec) in enumerate(JAVA.items()):
        task = "Draft only this Java 21 method for " + name + ". No code fences, imports or classes. " + spec
        row = once(folder, live, name, "java", [], 800+i, worker, task, {"method": "Java method"}, lambda data: None)
        print(name, ai.canonical(row.get("data", "No submission")))
        rows[name] = ai.fingerprint(row)
    return ai.fingerprint([folder.name, rows])


def evaluate(state, revision, workers, live):
    if live:
        subprocess.run(["git", "diff", "--quiet", "48cd46f0834f456f050eb55dc0419d56b92779a9",
                        revision, "--", "src/main", "pom.xml"], cwd=q.TOOLS.parent, check=True)
    folder = state / "phase6" / revision
    vectors = q.vectors(state.parent.parent / "target/devlearn-1.0.0-rc.14.0.jar", RULES, "IndependentProbe")
    print("Reference inputs:", sum(map(len, vectors.values())), "public:",
          sum(len(a.split(rule, vectors[rule.name])) for rule in RULES))
    with ai.slot() if live else contextlib.nullcontext():
        if live:
            folder.mkdir(parents=True, exist_ok=True)
            worker = list(map(str, workers["development"]))
            h.record(folder, "worker", worker, True)
        else:
            worker = ai.strict_json((folder / "worker.json").read_bytes())
        matrix(folder, live, worker, vectors)
        key = drafts(folder, live, worker)
        if len(list(folder.glob("*.json"))) != 1+9*len(RULES)+len(JAVA):
            raise ai.Blocked("Unexpected receipts")
        print("Draft set:", key)
