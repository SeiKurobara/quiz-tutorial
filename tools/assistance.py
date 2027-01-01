"""Phase 5. Freeze candidate choices on public examples before scoring withheld inputs."""
from collections import Counter
import contextlib
from dataclasses import dataclass
import subprocess
import time

import hybrid as h
import local_ai as ai
import qualification as q
import reliability as r


@dataclass(frozen=True)
class Fixture(h.Problem):
    def apply(self, patch, x):
        if self.family == "recall":
            if not 0 <= patch["bias"] < patch["period"]:
                raise ValueError("Require 0 <= bias < period")
            return x - (x + patch["bias"]) // patch["period"]
        return super().apply(patch, x)


def fixtures():
    keys = ("MULTIPLE_CHOICE with x options and one answer",
            "MULTIPLE_SELECT with nine options and x answers",
            "MULTIPLE_SELECT with x options and five answers",
            "FILL_IN_THE_BLANK with no options and x answers",
            "COMMAND with no options and max(0,x-3) answers")
    for i in range(5):
        yield Fixture(f"key{i}", 16, f"{keys[i]}. Lists are prefixes of the same distinct strings. "
                      "Give the inclusive first and last valid x.", dict(first=0, last=15),
                      "interval", 2+i, "model/Question", (19, 20, 21, 23))
        rights = ("execute", "write and execute", "read and execute", "read and write", "all three")[i]
        owner = "student" if i < 3 else "teacher"
        yield Fixture(f"mode{i}", 511, f"Owner {owner}. Require {rights} on decimal mode x. "
                      "Read=4 write=2 execute=1. Use ((x >> shift) & mask) == mask.",
                      dict(shift=3, mask=2), "bits", 448+i, "practice/LinuxSandbox", (44, 45, 46))
        yield Fixture(f"recall{i}", 32, f"32 cards. Reveal then grade x times. Grade j (1-based) is missed "
                      f"if (j + {i}) modulo {i+3} is zero. Recalled = x - floor((x+bias)/period). "
                      "Use 0 <= bias < period.", dict(period=2, bias=0), "recall", 11+i,
                      "mastery/Flashcards", (30, 38, 39, 40, 41))
        n = (12, 18, 24, 28, 40)[i]
        formula = "Return offset + floor((x*factor+bias)/divisor) with integer parameters."
        yield Fixture(f"quiz{i}", n, f"x correct of {n}, nearest integer percent, ties up. {formula}",
                      dict(offset=0, factor=100, bias=0, divisor=n-1), "scale", n//2,
                      "model/QuizAttempt", (18, 19))
        yield Fixture(f"clamp{i}", 48, f"Completed x minus {2+i} of {7+4*i}. Clamp x-subtract to [0,total] "
                      "then round to nearest integer percent.", dict(subtract=1, total=9),
                      "progress", 6+i, "service/ProgressService", (155, 156))
        yield Fixture(f"course{i}", 12+i, f"{12+i} lessons, x read, {i} labs completed of {i+2}, "
                      f"no required topic checks, course quiz {'passed' if i%2 == 0 else 'failed'}. {formula}",
                      dict(offset=0, factor=100, bias=0, divisor=12+i), "scale", 7+i,
                      "mastery/Mastery", (38, 39, 40, 41))


RULES = tuple(fixtures())


def split(rule, values):
    # Split by input identity only. All seeds share the same untouched quarter.
    indices = sorted(range(1, rule.domain), key=lambda x: ai.fingerprint([rule.name, x]))
    hidden = set(indices[:len(values)//4])
    return [(x, y) for x, y in enumerate(values) if x not in hidden]


def mismatch(rule, patch, examples):
    ai.validate_shape(patch, rule.broken)
    if any(abs(v) > 10000 for v in patch.values()):
        raise ValueError("Parameter outside ±10000")
    for x, y in examples:
        actual = rule.apply(patch, x)
        if actual != y:
            return f"x={x}: expected {y}, got {actual}"
    return None


def neighbors(rule, patch):
    """One-field corrections plus the small joint permission domain."""
    if rule.family == "bits":
        for shift in range(9):
            for mask in range(8):
                yield dict(shift=shift, mask=mask)
        return
    for field in patch:
        low = 1 if field in ("divisor", "total", "period") else 0
        high = rule.domain if field in ("first", "last") else 64
        options = set(range(low, high+1))
        if rule.family == "scale":
            # Include percentage scaling, nearest-integer rounding and whole completed units.
            options.add(100)
            if field == "bias":
                options.add(patch["divisor"]//2)
                options.update(k*patch["factor"] for k in range(1, 17))
        for value in sorted(options, key=lambda v: (abs(v-patch[field]), v)):
            if value != patch[field]:
                yield dict(patch, **{field: value})


def search(rule, proposals, examples):
    seen = {ai.fingerprint(p) for p in [rule.broken, *proposals]}
    failures, checked = [], 0
    for base in [*reversed(proposals), rule.broken]:
        for patch in neighbors(rule, base):
            key = ai.fingerprint(patch)
            if key in seen:
                continue
            seen.add(key)
            checked += 1
            try:
                error = mismatch(rule, patch, examples)
            except ValueError as exc:
                error = str(exc)
            if not error:
                return dict(patch=patch, checked=checked, fields=sorted(k for k in base if base[k] != patch[k]))
            if len(failures) < 2:
                failures.append(error)
    return dict(patch=None, checked=checked, errors=failures)


def propose(folder, live, ticket, rule, examples, seed, worker, previous=None):
    task, example = r.assignment(rule, "repair", False, None)
    model = q.PRIMARY
    rejected = set()
    if previous is not None:
        model = q.FALLBACK
        ticket += "-fallback"
        rejected = {ai.fingerprint(p) for p in previous.get("proposals", [])}
        errors = [e["error"] for e in previous["events"] if e.get("error")]
        task += "\nPrior failure: " + errors[0] + ". Check the arithmetic and submit a different candidate."
    def validate(patch):
        if ai.fingerprint(patch) in rejected:
            raise ValueError("Already rejected on this ticket; change the incorrect parameters")
        error = mismatch(rule, patch, examples)
        if error:
            raise ValueError("Counterexample " + error)
    result = r.submit(folder, live, ticket, examples, "repair", model, seed,
                      ai.fingerprint(previous) if previous else None, worker, task, example, validate, retain=True)
    proposals = result.get("proposals", [])
    for patch in proposals[:-1] if result["passed"] else proposals:
        try:
            validate(patch)
        except ValueError:
            continue
        raise ai.Blocked("Rejected proposal actually passes")
    return result


def deliver(rule, values, patch):
    if patch is None:
        return dict(status="unresolved")
    error = mismatch(rule, patch, enumerate(values))
    if error:
        return dict(status="withheld-failure", error=error)
    return dict(status="passed", patch=patch, artifacts=h.generate(rule, values, patch))


def matrix(folder, live, worker, vectors):
    jobs, stats, timings = [], Counter(), []
    costs = {"primary": [], "fallback": []}
    outcomes = {rule.name: Counter() for rule in RULES}
    # Complete all primary calls before switching models. No training or routing on final scores.
    for rep in range(3):
        for i, rule in enumerate(RULES):
            ticket, seed = f"{rep}-{rule.name}", 600+len(RULES)*rep+i
            examples = split(rule, vectors[rule.name])
            primary = propose(folder, live, ticket, rule, examples, seed, worker)
            costs["primary"].extend(primary["events"])
            start = time.perf_counter_ns()
            repair = None if primary["passed"] else search(rule, primary.get("proposals", []), examples)
            timings.append(time.perf_counter_ns()-start)
            jobs.append((rule, ticket, seed, examples, primary, repair))
    frozen = []
    for rule, ticket, seed, examples, primary, repair in jobs:
        fallback = None
        if repair and repair["patch"] is None:
            fallback = propose(folder, live, ticket, rule, examples, seed, worker, primary)
            costs["fallback"].extend(fallback["events"])
        choice = dict(ticket=ticket, seed=seed, primary=ai.fingerprint(primary), repair=repair,
                      fallback=ai.fingerprint(fallback) if fallback else None)
        h.record(folder, ticket+"-choice", choice, live)
        frozen.append((rule, choice, primary.get("data"), fallback and fallback.get("data"), examples))
    for rule, choice, baseline, alternative, examples in frozen:
        assisted = baseline or choice["repair"]["patch"]
        control = search(rule, [], examples)
        variants = dict(A=baseline, B=assisted, C=assisted or alternative, host=control["patch"])
        scores = {arm: deliver(rule, vectors[rule.name], patch) for arm, patch in variants.items()}
        h.record(folder, choice["ticket"]+"-result", dict(choice=ai.fingerprint(choice), scores=scores), live)
        for arm, row in scores.items():
            stats[arm, row["status"]] += 1
            outcomes[rule.name][arm] += int(row["status"] == "passed")
        if choice["fallback"]:
            stats["fallback"] += 1
    if len(list(folder.glob("*.json"))) != 1+len(jobs)*3+stats["fallback"]:
        raise ai.Blocked("Unexpected phase records")
    print(stats)
    for label, events in costs.items():
        if events:
            print(label, "responses", len(events), "ms", sum(e["elapsed_ms"] for e in events),
                  "load seconds", round(sum(e.get("load_duration") or 0 for e in events)/1e9, 2),
                  "min free GiB", min(e["free_gib"] for e in events),
                  "max resident GiB", round(max(e["resident_vram"] for e in events)/2**30, 2),
                  "duplicates", sum(e.get("error", "").startswith("duplicate") for e in events))
    print("Verified per problem (A/B/C/host):", {k: list(v.values()) for k, v in outcomes.items()})
    print("Assistance search ms (this execution):", round(sum(timings)/1e6, 2))
    return stats


def joint_scale(rule, examples):
    """Intersect bounds on bias for each possible positive denominator, keeping the original scale."""
    if rule.family != "scale":
        return None
    factor = rule.broken["factor"]
    for divisor in range(1, 65):
        # y = floor((factor*x + bias)/divisor), with offset folded into bias.
        low, high = -10000, 10000
        for x, y in examples:
            low = max(low, y*divisor - factor*x)
            high = min(high, (y+1)*divisor - factor*x - 1)
            if low > high:
                break
        if low <= high:
            for preferred in (0, divisor//2, low):
                if low <= preferred <= high:
                    return dict(offset=0, factor=factor, divisor=divisor, bias=preferred)
    return None


def retrospective(folder, vectors):
    """Post-run analysis. No inference, changes to the recorded arms or withheld feedback."""
    frozen = []
    for rep in range(3):
        for rule in RULES:
            ticket = f"{rep}-{rule.name}"
            row = ai.strict_json((folder / f"{ticket}-repair.json").read_bytes())
            examples = split(rule, vectors[rule.name])
            proposals = row.get("proposals", [])
            first = []
            if proposals and row["events"][0].get("submission") == ai.fingerprint(
                    [folder.name, "submit_repair", proposals[0]]):
                first = proposals[:1]
            def choose(inputs):
                for patch in inputs:
                    try:
                        if not mismatch(rule, patch, examples):
                            return patch
                    except ValueError:
                        continue
                return search(rule, inputs, examples)["patch"] or joint_scale(rule, examples)
            frozen.append((rule, dict(host=choose([]), first=choose(first), all=choose(proposals))))
    counts = Counter()
    for rule, choices in frozen:
        for strategy, patch in choices.items():
            result = deliver(rule, vectors[rule.name], patch)
            counts[strategy, result["status"]] += 1
    print("Exploratory offline replay only:", counts)
    return counts


def evaluate(state, revision, workers, live, replay=False):
    if live and replay:
        raise ai.Blocked("Retrospective analysis is offline only")
    if live:
        subprocess.run(["git", "diff", "--quiet", "48cd46f0834f456f050eb55dc0419d56b92779a9",
                        revision, "--", "src/main", "pom.xml"], cwd=q.TOOLS.parent, check=True)
    folder = state / "phase5" / revision
    vectors = q.vectors(state.parent.parent / "target/devlearn-1.0.0-rc.14.0.jar", RULES, "AssistanceProbe")
    print("Reference inputs:", sum(map(len, vectors.values())), "public:",
          sum(len(split(rule, vectors[rule.name])) for rule in RULES))
    with ai.slot() if live else contextlib.nullcontext():
        if live:
            folder.mkdir(parents=True, exist_ok=True)
            worker = list(map(str, workers["development"]))
            h.record(folder, "worker", worker, True)
        else:
            worker = ai.strict_json((folder / "worker.json").read_bytes())
        matrix(folder, live, worker, vectors)
        if replay:
            retrospective(folder, vectors)
