"""Explicit Phase 2 evaluation. Only trusted rule families operate on Java reference vectors."""
import concurrent.futures
import contextlib
from dataclasses import dataclass
import functools
import hashlib
import os
from pathlib import Path
import socket
import statistics
import subprocess
import tempfile
import time

import local_ai as ai

TOOLS = Path(__file__).resolve().parent
JAR_HASH = "a20f73592f6cfd9734e98a9a3f8deac37b4747d6c7a3fb8b8a30c7b489201a06"
PRIMARY, FALLBACK = ai.CONFIG["routes"]["development"]
SMALL = "gemma4-android:e4b"
MODELS = (PRIMARY, FALLBACK, SMALL)
CONTEXTS = (4096, 8192, 16384)
STRATEGIES = ("solo", "selective", "fixed")


@dataclass(frozen=True)
class Rule:
    name: str
    domain: int
    goal: str
    broken: dict
    family: str
    example_x: int

    def apply(self, patch, x):
        if self.family == "interval":
            return int(patch["first"] <= x <= patch["last"])
        if self.family == "scale":
            if patch["divisor"] <= 0:
                raise ValueError("divisor must be positive")
            return patch["offset"] + (x * patch["factor"] + patch["bias"]) // patch["divisor"]
        if self.family == "step":
            return patch["below"] if x < patch["boundary"] else patch["above"]
        if self.family == "letter":
            return int(x == patch["code"] or (patch["acceptCapital"] and x == patch["code"] - 32))
        raise ValueError("Unknown rule family")

    def check(self, patch, expected):
        ai.validate_shape(patch, self.broken)
        if any(abs(value) > 10000 for value in patch.values()):
            raise ValueError("Parameters must be bounded by 10000")
        for x, target in enumerate(expected):
            actual = self.apply(patch, x)
            if actual != target:
                raise ValueError(f"Test failed at x={x}: expected {target}, observed {actual}. Repair this boundary.")

    def prompt(self):
        meaning = {
            "interval": "Return 1 for first <= x <= last, else 0. A single accepted value has first=last.",
            "scale": "Output offset + floor((x * factor + bias) / divisor). Use integers. divisor must be positive.",
            "step": "Output below for x < boundary, otherwise above.",
            "letter": "Accept the lowercase ASCII code and optionally its uppercase counterpart (code - 32)."
        }[self.family]
        return (f"Repair {self.name}. Integer x from 0 through {self.domain}. {self.goal} {meaning} "
                f"Faulty parameters: {ai.canonical(self.broken)}. Submit all corrected fields.")


RULES = (
    Rule("level", 1000, "Start at level one; advance every 250 XP.",
         dict(offset=0, factor=1, bias=0, divisor=250), "scale", 500),
    Rule("pass", 100, "A score passes at 80 percent or higher.", dict(first=81, last=100), "interval", 80),
    Rule("percent", 16, "Given x correct out of sixteen, return the nearest integer percentage, halves rounded up.",
         dict(offset=0, factor=100, bias=0, divisor=16), "scale", 6),
    Rule("band", 6, "Levels 0 through 2 use four questions. From B1 (index 3) use five.",
         dict(boundary=4, below=4, above=5), "step", 3),
    Rule("labs", 3, "A read lesson with a passed quiz and three required exercises completes only when all x=3 are done.",
         dict(first=2, last=3), "interval", 2),
    Rule("share", 200, "Accept x percent exactly equal to three quarters.", dict(first=3, last=4), "interval", 75),
    Rule("ratio", 32, "Accept x/16 exactly equal to one half.", dict(first=1, last=2), "interval", 8),
    Rule("length", 72, "A numeric string of x zeros must be nonempty and at most 64 characters.",
         dict(first=0, last=63), "interval", 64),
    Rule("badge", 127, "Accept only lowercase m (ASCII 109), not capital M.",
         dict(code=109, acceptCapital=True), "letter", 77),
    Rule("spaces", 12, "Match 'i' followed by x spaces followed by 'AM ready' to 'I am ready'. "
         "Ignore case and collapse runs of spaces, but require a word separator.",
         dict(first=1, last=1), "interval", 2)
)


def vectors(jar):
    if hashlib.sha256(jar.read_bytes()).hexdigest() != JAR_HASH:
        raise ai.Blocked("Expected the reviewed RC.14.0 UAT jar")
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(["javac", "-proc:none", "-cp", jar, "-d", tmp, TOOLS / "evaluation/BehaviorProbe.java"],
                       check=True, timeout=45)
        lines = subprocess.check_output(["java", "-cp", tmp + os.pathsep + str(jar), "BehaviorProbe"],
                                        text=True, timeout=30).splitlines()
    data = {rule.name: [] for rule in RULES}
    for line in lines:
        name, x, value = line.split()
        if int(x) != len(data[name]):
            raise ai.Blocked("Missing reference case")
        data[name].append(int(value))
    for rule in RULES:
        if len(data[rule.name]) != rule.domain + 1:
            raise ai.Blocked("Incomplete reference vectors")
        if not any(rule.apply(rule.broken, x) != y for x, y in enumerate(data[rule.name])):
            raise ai.Blocked("Seeded fault not reproduced")
    return data


def validate_example(rule, values, args, phase):
    x = args["input"]
    if not 0 <= x <= rule.domain:
        raise ValueError(f"input outside 0..{rule.domain}")
    if args["expected"] != values[x]:
        raise ValueError(f"Incorrect expected output for x={x}; check the corrected rule")
    if phase == "qa" and rule.apply(rule.broken, x) == values[x]:
        raise ValueError("This case passes on the faulty version too. Find a failing boundary.")
    if phase == "docs" and x != rule.example_x:
        raise ValueError(f"Use the requested input {rule.example_x}")


def save(path, record):
    temp = path.with_suffix(".tmp")
    temp.write_text(ai.canonical(record), encoding="utf8")
    temp.replace(path)


def residency(transport):
    return {m["name"]: {k: m.get(k) for k in ("context_length", "size", "size_vram", "digest")}
            for m in transport("ps")["models"]}


def gpu_free():
    # Windows displays dedicated adapter use, including allocations outside Ollama.
    cmd = r"""
    $gpu=Get-ItemProperty 'HKLM:\SYSTEM\CurrentControlSet\Control\Class\{4d36e968-e325-11ce-bfc1-08002be10318}\*' -ErrorAction SilentlyContinue |
        Where-Object DriverDesc -eq 'AMD Radeon RX 9070 XT'
    $used=(Get-Counter '\GPU Adapter Memory(*)\Dedicated Usage' -ErrorAction Stop).CounterSamples |
        Measure-Object CookedValue -Sum
    if (!$gpu -or !$used.Count) { exit 1 }
    [long]($gpu.'HardwareInformation.qwMemorySize' - $used.Sum)
    """
    try:
        return round(int(subprocess.check_output(["powershell.exe", "-NoProfile", "-Command", cmd],
                                                 timeout=20, stderr=subprocess.DEVNULL)) / 2**30, 2)
    except (OSError, ValueError, subprocess.SubprocessError):
        return 0


def can_pair(models, free, ram):
    return (free >= 1 and ram >= 8 and set(models) == {PRIMARY, SMALL}
            and all(m["size"] and m["size_vram"] == m["size"] and m["context_length"] == 4096
                    and m["digest"] == ai.CONFIG["models"][name]["digest"] for name, m in models.items()))


@contextlib.contextmanager
def test_server():
    """An isolated loopback process; never reconfigure or stop the user's service."""
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        port = sock.getsockname()[1]
    env = dict(os.environ, OLLAMA_HOST=f"127.0.0.1:{port}", OLLAMA_MAX_LOADED_MODELS="2",
               OLLAMA_NUM_PARALLEL="1", OLLAMA_NO_CLOUD="1", OLLAMA_NOPRUNE="1",
               OLLAMA_CONTEXT_LENGTH="4096", OLLAMA_GPU_OVERHEAD=str(1024**3))
    with tempfile.TemporaryDirectory() as tmp:
        process = subprocess.Popen(["ollama.exe", "serve"], env=env, cwd=tmp, stdout=subprocess.DEVNULL,
                                   stderr=subprocess.DEVNULL)
        try:
            request = functools.partial(ai.loopback, port)
            for _ in range(40):
                if process.poll() is not None:
                    raise ai.Deferred("Isolated server failed to start")
                try:
                    request("ps")
                    break
                except ConnectionError:
                    time.sleep(.25)
            else:
                raise ai.Deferred("Isolated server not ready")
            yield request
        finally:
            if process.poll() is None:
                subprocess.run(["taskkill", "/PID", str(process.pid), "/T", "/F"], check=True,
                               stdout=subprocess.DEVNULL, timeout=20)
                process.wait(timeout=10)


class Experiment:
    def __init__(self, folder, revision, workers, values):
        self.folder, self.revision, self.workers, self.values = folder, revision, workers, values
        self.folder.mkdir(parents=True, exist_ok=True)

    def stage(self, key, rule, model, context, structured, seed, phase="repair", prior=None,
              transport=ai.api, parallel=False):
        path = self.folder / f"{key}-{phase}.json"
        values = self.values[rule.name]
        route = {"repair": "debugging", "qa": "qa", "docs": "documentation"}[phase]
        folder, branch, head = self.workers[route]
        task = (f"Read-only probe. {folder} on {branch} at {head}. Host records {self.folder}/*-{phase}.json. "
                "No filesystem operations.\n" + rule.prompt())
        if phase == "repair":
            example = {k: False if type(v) is bool else 1 for k, v in rule.broken.items()}
            check = lambda a: rule.check(a, values)
            if prior:
                task += "\nPrevious candidate failed: " + prior["error"][:320]
        else:
            if not prior or not prior["passed"]:
                raise ai.Blocked("No verified predecessor")
            task = task.replace("Submit all corrected fields.", "Do not return parameters.")
            task += "\nVerified repair: " + ai.canonical(prior["patch"])
            task += ("\nGive one regression input where the faulty result differs from the correct result. "
                     "Return input and the correct expected output as integers." if phase == "qa" else
                     f"\nFor the documentation give input {rule.example_x} and its correct expected output as integers.")
            example = {"input": 0, "expected": 0}
            check = lambda a: validate_example(rule, values, a, phase)
        identity = ai.fingerprint([key, phase, self.revision, ai.CONFIG, task, model, seed, context,
                                   structured, values, prior and prior["key"]])
        if path.exists():
            row = ai.strict_json(path.read_bytes())
            if row["key"] != identity:
                raise ai.Blocked("Stale phase receipt")
            if row["passed"]:
                ai.validate_shape(row["artifact"], example)
                check(row["artifact"])
            return row
        row = dict(key=identity, ticket=key, revision=self.revision, phase=phase, model=model, rule=rule.name,
                   context=context, structured=structured, seed=seed, parallel=parallel, events=[], passed=False,
                   predecessor=prior and prior["key"])
        started = time.monotonic()
        try:
            artifact = ai.run(route, task, self.revision, "submit_" + phase, example, check, row["events"],
                              trial=model, seed=seed, transport=transport, context=context, structured=structured)
            row.update(artifact=artifact, passed=True, patch=artifact if phase == "repair" else prior["patch"])
            if phase == "docs":
                row["rendered"] = f"{rule.name}: input {rule.example_x} → {values[rule.example_x]}"
        except ai.Blocked as exc:
            if not row["events"] or not row["events"][-1].get("error"):
                raise
            row["error"] = str(exc)
        row["ms"] = round(1000 * (time.monotonic() - started))
        row["resident"] = residency(transport)
        save(path, row)
        return row

    def probe(self, model, context, i, structured, transport=ai.api, parallel=False):
        key = f"probe-{MODELS.index(model)}-{context}-{i}-{int(structured)}"
        return self.stage(key, RULES[i], model, context, structured, 200+i,
                          transport=transport, parallel=parallel)

    def paired(self):
        path = self.folder / "hardware.json"
        if path.exists():
            return
        hardware = dict(initial_vram_free=gpu_free(), pairs=[])
        if hardware["initial_vram_free"] >= 13.3 and ai.available_ram() >= 16 and not residency(ai.api):
            with test_server() as request, concurrent.futures.ThreadPoolExecutor(2) as pool:
                for model in (PRIMARY, SMALL):
                    self.probe(model, 4096, 0, False, request)
                models = residency(request)
                hardware.update(models=models, free=gpu_free(), ram=ai.available_ram())
                if can_pair(models, hardware["free"], hardware["ram"]):
                    for i, fmt in [(i, fmt) for i in range(1, 9) for fmt in (False, True)]:
                        parallel = (i % 2 == 0) == fmt
                        if not can_pair(residency(request), gpu_free(), ai.available_ram()) or residency(ai.api):
                            break
                        start = time.monotonic()
                        args = [(m, 4096, i, fmt, request, parallel) for m in (PRIMARY, SMALL)]
                        if parallel:
                            futures = [pool.submit(self.probe, *a) for a in args]
                            rows = [f.result() for f in futures]
                        else:
                            rows = [self.probe(*a) for a in args]
                        hardware["pairs"].append(dict(index=i, structured=fmt, parallel=parallel, passed=sum(r["passed"] for r in rows),
                                                      ms=round(1000*(time.monotonic()-start))))
        save(path, hardware)

    def delivery(self):
        # Batch independent tickets by phase/model, preserving the dependency chain per ticket.
        jobs = [(strategy, rep, i) for strategy in STRATEGIES for rep in range(3) for i in range(len(RULES))]
        chains = {job: [] for job in jobs}
        for phase in ("repair", "qa", "docs"):
            for strategy, rep, i in jobs:
                chain = chains[strategy, rep, i]
                if chain and not chain[-1]["passed"]:
                    continue
                key = f"{strategy}-{rep}-{i}"
                model = {"repair": FALLBACK, "qa": PRIMARY, "docs": SMALL}[phase] if strategy == "fixed" else PRIMARY
                row = self.stage(key, RULES[i], model, 4096, True, 300+10*rep+i, phase, chain[-1] if chain else None)
                chain.append(row)
            if phase == "repair":
                for (strategy, rep, i), chain in chains.items():
                    if strategy == "selective" and not chain[-1]["passed"]:
                        chain.append(self.stage(f"{strategy}-{rep}-{i}-fallback", RULES[i], FALLBACK, 4096,
                                                True, 300+10*rep+i, prior=chain[-1]))
        for (strategy, rep, i), chain in chains.items():
            save(self.folder / f"delivery-{strategy}-{rep}-{i}.json",
                 dict(strategy=strategy, seed=300+10*rep+i, rule=RULES[i].name, receipts=[r["key"] for r in chain],
                      passed=chain[-1]["phase"] == "docs" and chain[-1]["passed"],
                      ms=sum(r["ms"] for r in chain), reached=chain[-1]["phase"]))


def report(folder):
    def read(pattern):
        return [ai.strict_json(p.read_bytes()) for p in folder.glob(pattern)]
    probes, deliveries = read("probe-*.json"), read("delivery-*.json")
    print("Behavior trials:", len(probes), "Delivery workflows:", len(deliveries))
    for model in MODELS:
        for ctx in CONTEXTS:
            for fmt in (False, True):
                group = [r for r in probes if (r["model"], r["context"], r["structured"]) == (model, ctx, fmt)]
                if group:
                    print(model, ctx, "schema" if fmt else "native", sum(r["passed"] for r in group),
                          "/", len(group), "median ms", statistics.median(r["ms"] for r in group))
    for strategy in STRATEGIES:
        group = [r for r in deliveries if r["strategy"] == strategy]
        if group:
            print(strategy, sum(r["passed"] for r in group), "/", len(group),
                  "median service ms", statistics.median(r["ms"] for r in group))
    print("Hardware:", read("hardware.json"))


def qualify(state, revision, workers, live):
    folder = state / "phase2" / revision
    if live:
        import msvcrt
        with (state / "batch.lock").open("a+b") as lock, ai.slot():
            msvcrt.locking(lock.fileno(), msvcrt.LK_NBLCK, 1)
            exp = Experiment(folder, revision, workers, vectors(state.parent.parent / "target/devlearn-1.0.0-rc.14.0.jar"))
            exp.paired()
            for model in MODELS:
                for ctx in CONTEXTS:
                    for i in range(len(RULES)):
                        for fmt in (False, True):
                            exp.probe(model, ctx, i, fmt)
            exp.delivery()
    report(folder)
