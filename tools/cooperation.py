"""Phase 13: matched single-worker and coordinated handoffs, serialized local inference."""
import contextlib
from graphlib import TopologicalSorter
import re
import time

import host_first as host
import hybrid
import independent
import local_ai as ai
import qualification as q
import synthesis as s


# Each independent specification returns (intermediate count, final result).
TASKS = {
    "packs": ("Pack x exercises in batches of y. Count batches, including a partial one.",
              "For x batches, allow 3 minutes per batch plus 2 minutes of setup. Return total minutes."),
    "folders": ("Split x files into full folders of size y. Count files left over.",
                "For x leftover files, return how many pairs can be formed, ignoring an odd file."),
    "rotation": ("A circular list has y lessons. Starting at index zero, advance x steps. Return the index.",
                 "From index x on a list of length y, move back one place with wraparound. Return the index."),
    "timed": ("Of x minutes, reserve the first 5 for setup. Return remaining minutes, at least zero.",
              "Fit complete y-minute sessions into x minutes. Return total minutes spent in complete sessions."),
    "cards": ("Divide x cards as evenly as possible among y learners. Return the size of the largest share.",
              "For a share of x cards, add one divider after each complete group of 4. Return cards plus dividers."),
    "pages": ("Print x lines at y lines per page. Count pages used, including a partial page.",
              "Print x pages double-sided. Count sheets used, including a partially used sheet."),
    "intervals": ("Return the nonnegative distance between marks x and y.",
                  "For a distance of x units, count 3-unit jumps needed to cover it. Count a final shorter jump."),
    "practice": ("Count complete sets of y tasks among x tasks.",
                 "For x complete sets award 3 points per set, capped at 10. Return points."),
    "review": ("Of x due cards, review up to y. Return how many are still due.",
               "For x remaining cards, count days needed at 5 cards per day. Include the final partial day."),
    "groups": ("Arrange x items in rows of length y. Return the number of complete rows.",
               "Pair up x full rows. Each pair contains twice y items. Return items in paired rows."),
}
PUBLIC = ((0, 4), (1, 3), (3, 2), (5, 5), (7, 4), (10, 3), (17, 8), (29, 6), (36, 5))
ARMS = ("direct", "staged", "team")
OWNERS = {"java": "local-code", "qa": "local-qa", "repair": "cloud-build"}
BRIEF = {
    "java": "Developer: implement the requested computation. ",
    "qa": "QA: provide a reference computation. Check zero, exact multiples and partial groups. ",
    "repair": "Integration: implement the downstream computation using the verified input contract. ",
}
RULES = (" Return one integer expression using only x, y, constants 0..100, binary + - * / %, "
         "min(a,b), max(a,b) and parentheses. Division truncates toward zero. No prose or Math. prefix.")


def reference(name, x, y):
    chunks = [list(range(x))[i:i+y] for i in range(0, x, y)]
    full = [chunk for chunk in chunks if len(chunk) == y]
    if name == "packs":
        return len(chunks), 2+sum(3 for _ in chunks)
    if name == "folders":
        leftover = [n for chunk in chunks if len(chunk) < y for n in chunk]
        return len(leftover), len(list(zip(leftover[::2], leftover[1::2])))
    if name == "rotation":
        queue = list(range(y))
        for _ in range(x):
            queue.append(queue.pop(0))
        return queue[0], queue[-1]
    if name == "timed":
        minutes = list(range(x))[5:]
        return len(minutes), sum(y for _ in range(y, len(minutes)+1, y))
    if name == "cards":
        shares = [0]*y
        for i in range(x):
            shares[i % y] += 1
        largest = max(shares)
        return largest, largest+len(range(4, largest+1, 4))
    if name == "pages":
        return len(chunks), len(chunks[::2])
    if name == "intervals":
        gap = len(range(min(x, y), max(x, y)))
        return gap, len(range(0, gap, 3))
    if name == "practice":
        return len(full), len([1 for _ in full for _ in range(3)][:10])
    if name == "review":
        remaining = list(range(x))[y:]
        return len(remaining), len(remaining[::5])
    if name == "groups":
        return len(full), sum(len(a)+len(b) for a, b in zip(full[::2], full[1::2]))
    raise ValueError(name)


def partitions(name):
    buckets = [[], [], []]
    for y in range(1, 13):
        for x in range(37):
            edge = x in (0, 1, 35, 36) or any(abs(x-k*y) <= 1 for k in (1, 2, 3))
            index = 0 if (x, y) in PUBLIC else 1 if edge else 2
            buckets[index].append((x, y, *reference(name, x, y)))
    return buckets


def vectors(rows, stage):
    if stage == "first":
        return [(x, y, mid) for x, y, mid, _ in rows]
    if stage == "last":
        return list(dict.fromkeys((mid, y, end) for _, y, mid, end in rows))
    return [(x, y, end) for x, y, _, end in rows]


def compose(first, last):
    if isinstance(last, tuple):
        op, a, b = last
        return op, compose(first, a), compose(first, b)
    return first if last == "x" else last


class Ledger:
    def __init__(self, folder, live, owners):
        self.folder, self.live, self.owners = folder, live, owners
        self.rows, self.events = {}, {}

    def request(self, ticket, role, seed, goal, examples, parents):
        if any(parent not in self.rows for parent in parents):
            raise ai.Blocked("Missing dependency")
        deps = {key: self.rows[key]["receipt"] for key in parents}
        assignment = [*self.owners[role], str(self.folder / f"{ticket}-{role}.json")]
        identity = ai.fingerprint([self.folder.name, ticket, role, seed, assignment, goal, examples, deps])
        if ticket in self.rows:
            if identity != self.rows[ticket]["identity"]:
                raise ai.Blocked("Conflicting duplicate")
            return self.rows[ticket]["node"]
        prompt = BRIEF[role]+goal+RULES+" Examples [x,y,result]: "+ai.canonical(examples)
        row = independent.once(self.folder, self.live, ticket, role, [examples, deps], seed, assignment,
                               prompt, {"expression": "expression"}, lambda data: None)
        text = row.get("data", {}).get("expression", "")
        try:
            node = s.parse(text)
        except ValueError:
            node = None
        self.rows[ticket] = dict(identity=identity, receipt=ai.fingerprint([identity, row]), node=node, deps=deps)
        self.events[ticket] = row["events"][0]
        print(ticket, role, ai.canonical(text), flush=True)
        return node


def workflow(ledger, name, arm, seed, public, visible):
    first, last = TASKS[name]
    direct = arm == "direct"
    stages = ("whole", "retry") if direct else ("first", "last")
    plan = {stages[0]: (), stages[1]: (stages[0],)}
    nodes = {}
    for index, stage in enumerate(TopologicalSorter(plan).static_order()):
        if direct:
            goal = first+" Then use that count as x in this step, keeping y unchanged: "+last
            goal += " Submit the final result in terms of the ORIGINAL x and y."
            if index:
                rejected = nodes["whole"]
                if s.score(rejected, vectors(visible, "whole")):
                    return rejected
                errors = host.witnesses(rejected, vectors(visible, "whole")) if rejected is not None else []
                previous = s.java(rejected).replace("Math.", "").replace("L", "") if rejected is not None else "invalid"
                goal += " Correct the failed attempt: "+previous+". Additional checks: "+ai.canonical(errors)
        else:
            goal = first if not index else last
            if index:
                if not s.score(nodes["first"], vectors(visible, "first")):
                    return None
                goal += " x is the verified intermediate count. Use it directly, not the original input."
        role = ("qa", "repair")[index] if arm == "team" else "java"
        ticket = f"{name}-{arm}-{stage}"
        parents = [f"{name}-{arm}-{p}" for p in plan[stage]]
        nodes[stage] = ledger.request(ticket, role, seed+index, goal, vectors(public, stage), parents)
    if direct:
        candidate = nodes["retry"]
    else:
        if not s.score(nodes["last"], vectors(visible, "last")):
            return None
        candidate = compose(nodes["first"], nodes["last"])
    return candidate if s.score(candidate, vectors(visible, "whole")) else None


def run(team, live, saved, review):
    root = team.TOOLS.parent
    head = team.git(root, "rev-parse", "HEAD")
    revision = saved or head
    if (not re.fullmatch("[a-f0-9]{40}", revision) or live and saved or
            team.git(root, "status", "--porcelain") or team.git(root, "diff", "--name-only", revision, "--", "tools")):
        raise ai.Blocked("Require a clean matching protocol")
    folder = team.STATE / "phase13" / revision
    if live:
        owners = {}
        for role, worker in OWNERS.items():
            job = dict(worker=worker, branch="feature/team-"+worker, task="Read-only arithmetic handoff")
            owners[role] = list(map(str, team.validate(job)))
            if team.git(root, "diff", "--name-only", owners[role][2], revision, "--", "src"):
                raise ai.Blocked("Stale worker")
        folder.mkdir(parents=True, exist_ok=True)
        hybrid.record(folder, "owners", owners, True)
    owners = ai.strict_json((folder/"owners.json").read_bytes())
    domains = {name: partitions(name) for name in TASKS}
    start = time.monotonic()
    traces = {name: host.solve(vectors(p, "whole"), vectors(b, "whole")) for name, (p, b, _) in domains.items()}
    elapsed = time.monotonic()-start
    hybrid.record(folder, "routes", traces, live)
    if live and not (folder/"timing.json").exists():
        q.save(folder/"timing.json", dict(host_seconds=elapsed))
    timing = ai.strict_json((folder/"timing.json").read_bytes())
    ledger = Ledger(folder, live, owners)
    choices = {}
    with ai.slot() if live and any(map(host.route, traces.values())) else contextlib.nullcontext():
        for i, (name, (public, boundary, _)) in enumerate(domains.items()):
            choices[name] = {}
            for arm in ARMS[i%3:]+ARMS[:i%3]:
                if host.route(traces[name]):
                    node = workflow(ledger, name, arm, 1800+2*i, public, public+boundary)
                else:
                    node = traces[name][-1][0]
                choices[name][arm] = node
    files = {p.name for p in folder.glob("*.json")} - {"owners.json", "timing.json", "routes.json",
                                                        "selection.json", "results.json", "verification.json"}
    if len(files) != len(ledger.rows) or list(folder.glob("*.pending")):
        raise ai.Blocked("Unexpected or uncertain receipt")
    if live:
        for role, worker in OWNERS.items():
            if list(map(str, team.validate(dict(worker=worker, branch="feature/team-"+worker,
                                                task="Verify handoff")))) != owners[role]:
                raise ai.Blocked("Worker changed mid-batch")
    if team.git(root, "rev-parse", "HEAD") != head or team.git(root, "status", "--porcelain"):
        raise ai.Blocked("Lead changed mid-batch")
    hybrid.record(folder, "selection", dict(rows=ledger.rows, choices=choices), live)
    scores, accepted, grids = {}, {}, {}
    for name, parts in domains.items():
        grid = [vectors(rows, "whole") for rows in parts]
        scores[name] = {}
        for arm in ARMS:
            node = choices[name][arm]
            passed = all(s.score(node, partition) for partition in grid)
            scores[name][arm] = passed
            if passed:
                accepted[name+"-"+arm] = node
                grids[name+"-"+arm] = grid
        print(name, "routed" if host.route(traces[name]) else "host", scores[name])
    for arm in ARMS:
        events = [event for key, event in ledger.events.items() if "-"+arm+"-" in key]
        print(arm, sum(row[arm] for row in scores.values()), "calls", len(events),
              "ms", sum(e["elapsed_ms"] for e in events))
    key = ai.fingerprint([revision, owners, domains, traces, ledger.rows, choices, scores, timing])
    hybrid.record(folder, "results", dict(review=key, scores=scores), live)
    print(timing, "review:", key)
    if review:
        if live or review != key:
            raise ai.Blocked("Stale or missing review")
        receipt = dict(trial=revision, review=key, **host.verify(accepted, grids))
        hybrid.record(folder, "verification", receipt, True)
        print(ai.canonical(receipt))
