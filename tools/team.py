"""Lead-only Windows dispatcher. Workers produce inert text, never Git operations."""
import argparse
import contextlib
import hashlib
import io
import local_ai
from local_ai import Deferred
import concurrent.futures
import datetime
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import time
import uuid

TOOLS = Path(__file__).resolve().parent
ROLES = local_ai.strict_json((TOOLS / "workers.json").read_bytes())
if set(ROLES) != set(local_ai.CONFIG["roles"]):
    raise ValueError("Every worker needs a routing policy")
for worker, spec in ROLES.items():
    spec["capability"] = local_ai.CONFIG["roles"][worker]
    spec["model"] = local_ai.CONFIG["routes"][spec["capability"]][0]


def git(directory, *args):
    return subprocess.check_output(["git", "-C", directory, *args], text=True).strip()


COMMON = Path(git(TOOLS, "rev-parse", "--path-format=absolute", "--git-common-dir"))
STATE = COMMON / "devlearn-team"
LOCAL_MODELS = frozenset(local_ai.CONFIG["models"])
ENDPOINT = "https://opencode.ai/inference/openai/v1"
CANDIDATES = {"cloud-review": "deepseek-v4.1-flash-free",
              "cloud-validation": "hy4-flash-free", "cloud-build": "mimo-v2.6-flash-free"}
# Explicit owner exception for sanitized tasks, not an upstream privacy attestation.
# Stored outside the checkout: a clone or CI run never inherits authorization.
def reviewed_routes():
    consent = subprocess.run(["git", "-C", TOOLS, "config", "--local", "--get", "devlearn.cloudReview"],
                             capture_output=True, text=True)
    if consent.returncode or consent.stdout.strip() != "sanitized-free-2027-01":
        return {}
    return {("opencode", "https://opencode.ai/inference/openai/v1", model): datetime.date(2027, 2, 1)
            for model in ("deepseek-v4.1-flash-free", "hy4-flash-free", "mimo-v2.6-flash-free")}


APPROVALS = reviewed_routes()


def remote(job):
    # A worktree name never authorizes an external request.
    worker = job["worker"]
    route = job.get("route", "local")
    allowed = {"worker", "task", "branch", "route", "sanitized"}
    if route == "local":
        allowed.update({"caseCount", "capability", "oracle"})
    if route not in ("local", "cloud") or set(job) - allowed:
        raise ValueError("Specify a valid route and no model or endpoint overrides")
    if route == "cloud":
        if worker not in CANDIDATES:
            raise ValueError("Local-only role")
        text = job["task"]
        if job.get("sanitized") is not True or len(text) > 4000 or re.search(
                r"(?i)(?:[a-z]:[\\/]|\\\\|/home/|/users/|@|\.devlearn|devlearn|quiz-tutorial|"
                r"ses_|github_pat_|ghp_|\bsk-|bearer\s|password|api[_-]?key|private key|token\s*[:=]|"
                r"https?://|/mnt/|/var/|/tmp/|\.git\b|ssh-|```|authorization:|secret\s*[:=])", text):
            raise ValueError("Cloud input requires a short, lead-sanitized task without private identifiers")
        return True
    return False


def approved(model):
    expiry = APPROVALS.get(("opencode", ENDPOINT, model))
    return model in CANDIDATES.values() and expiry is not None and datetime.date.today() < expiry


def checkout(worker):
    path = Path(f"{COMMON.parent}-{worker}")
    if (Path(git(path, "rev-parse", "--show-toplevel")) != path or
            Path(git(path, "rev-parse", "--path-format=absolute", "--git-common-dir")) != COMMON):
        raise ValueError("Wrong worktree")
    return path, git(path, "branch", "--show-current"), git(path, "rev-parse", "HEAD")


def validate(job):
    worker = job["worker"]
    if worker not in ROLES or not job["task"].strip() or ROLES[worker]["model"] not in LOCAL_MODELS:
        raise ValueError("Unknown worker or empty task")
    if not re.fullmatch(r"(feature|enhancement|bugfix|docu)/[a-z0-9-]+", job["branch"]):
        raise ValueError("Expected a task branch")
    remote(job)
    if "capability" in job and (worker != "local-code" or job["capability"] not in
                                 ("development", "integration", "debugging")):
        raise ValueError("Only code workers can specialize in integration and debugging")
    if "caseCount" in job and (ROLES[worker]["capability"] != "qa" or type(job["caseCount"]) is not int
                                or not 1 <= job["caseCount"] <= 8):
        raise ValueError("Expected 1–8 cases on a QA route")
    if "oracle" in job:
        oracle = job["oracle"]
        local_ai.validate_shape(oracle, {"subject": "math", "key": "1/2"})
        if (ROLES[worker]["capability"] != "qa" or len(oracle["key"]) > 64
                or not re.fullmatch(r"math|english-[a-z0-9-]+", oracle["subject"])):
            raise ValueError("Use a known grading family on a QA worker")
    path, branch, head = checkout(worker)
    if branch != job["branch"] or git(path, "status", "--porcelain"):
        raise ValueError(f"Inspect {worker}: branch mismatch or dirty tree")
    if git(path, "rev-list", "--count", "HEAD..dev") != "0":
        raise ValueError(f"{worker} needs a fresh branch from dev")
    return path, branch, head


def cli():
    exe = shutil.which("opencode.exe")
    if not exe:
        shim = shutil.which("opencode.cmd")
        if not shim:
            raise RuntimeError("OpenCode CLI unavailable")
        exe = Path(shim).parent / "node_modules/@opencode/cli/bin/opencode.exe"
    return exe


class FreeLimit(Deferred):
    def __init__(self, delay):
        self.delay = delay
        super().__init__(f"Free limit; retry after {delay} ms")


def free_models():
    if not any(map(approved, CANDIDATES.values())):
        return set()
    data = subprocess.check_output([cli(), "api", "get", "/api/model"], timeout=45)
    return {m["modelID"] for m in json.loads(data)["data"]
            if m["providerID"] == "opencode" and approved(m["modelID"])
            and m.get("settings", {}).get("baseURL") == ENDPOINT and m["enabled"] and m["status"] == "active"
            and m["cost"] and all(c["input"] == c["output"] == 0 and
                                 c["cache"]["read"] == c["cache"]["write"] == 0 for c in m["cost"])}


def parse_cloud(output):
    parts, tokens = [], {}
    for line in output.splitlines():
        event = json.loads(line)
        if event["type"] == "error":
            error = event["error"]
            if error.get("status") == 429 or error["type"] == "provider.free-limit":
                raise FreeLimit(error.get("retryAfterMs", "unknown"))
            raise RuntimeError(error["type"])
        part = event.get("part", {})
        if event["type"] == "text":
            parts.append(part["text"])
        if event["type"] == "step_finish":
            if part.get("reason") in ("length", "tool-calls", "error"):
                raise RuntimeError("Incomplete cloud response")
            tokens = part.get("tokens", {})
    return "".join(parts).strip(), tokens


def cloud(job, models):
    if not remote(job) or not approved(CANDIDATES[job["worker"]]):
        raise Deferred("Strict privacy: no current endpoint approval")
    agent = ROLES[job["worker"]]
    model = CANDIDATES[job["worker"]]
    if model not in models:
        raise Deferred("Model unavailable or zero price unconfirmed")
    # A project subagent would inherit project instructions even with all tools denied.
    base = Path(tempfile.gettempdir()) / "opencode"
    base.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=base, ignore_cleanup_errors=True) as tmp:
        for parent in Path(tmp).parents:
            if any((parent / name).exists() for name in
                   (".git", "AGENTS.md", "CLAUDE.md", "opencode.json", "opencode.jsonc")):
                raise Deferred("Temporary directory inherits project configuration")
            config_dir = parent / ".opencode"
            if config_dir.exists() and any(child.name != "plan" for child in config_dir.iterdir()):
                raise Deferred("Temporary directory inherits OpenCode extensions")
        env = {k: os.environ[k] for k in ("SYSTEMROOT", "PATH", "COMSPEC", "PATHEXT", "TEMP", "TMP")}
        env.update(dict.fromkeys(("HOME", "USERPROFILE", "APPDATA", "LOCALAPPDATA", "XDG_CONFIG_HOME",
                                  "XDG_STATE_HOME", "XDG_CACHE_HOME", "XDG_DATA_HOME"), tmp))
        config = {"snapshots": False, "agents": {"worker": {
            "mode": "primary", "steps": 1, "system": agent["role"] + " No tools. At most 200 words.",
            "permissions": [{"action": "*", "resource": "*", "effect": "deny"}]}}}
        Path(tmp, "opencode.json").write_text(json.dumps(config), encoding="utf8")
        result = subprocess.run([cli(), "run", "--standalone", "--model", "opencode/" + model,
                                 "--agent", "worker", "--format", "json", "--title", "Independent draft"],
                                input=job["task"].encode(), cwd=tmp, env=env, capture_output=True, timeout=180)
        reply = parse_cloud(result.stdout)
        result.check_returncode()
        return reply


def local(job, path, state, tokens=None):
    role = ROLES[job["worker"]]
    route = job.get("capability", role["capability"])
    state["capability"] = route
    tool, example = {
        "qa": ("submit_cases", {"cases": [{"input": f"case {i+1}", "expected": "expected result"}
                                          for i in range(job.get("caseCount", 1))]}),
        "review": ("submit_finding", {"input": "example", "expected": "expected", "hypothesis": "suspected defect"}),
        "documentation": ("submit_documentation", {"summary": "behavior", "steps": "action", "expected": "result"}),
    }.get(route, ("submit_draft", {"draft": "requested artifact"}))
    target = path / "target/agent-drafts" / (state["id"] + ".txt")
    task = (f"{role['role']} Capability: {route}. Directory: {path}. Branch: {state['branch']}. Revision: {state['head']}. "
            f"Host saves inert draft only to {target}. No file access.\n{job['task']}")
    events = state["events"] = []
    with contextlib.ExitStack() as stack:
        def check(args):
            if "draft" in args and args["draft"].strip().lower().rstrip(".!") in {
                    "done", "passed", "complete", "completed", "tests passed", "all tests passed"}:
                raise ValueError("Missing actual draft; a completion assertion is not an artifact")
        if "oracle" in job:
            import screen
            source = git(TOOLS, "rev-parse", "HEAD")
            if git(TOOLS, "status", "--porcelain") or git(TOOLS, "diff", "--name-only", state["head"], source,
                                                          "--", "src/main/java/com/devlearn/model"):
                raise local_ai.Blocked("Grading sources changed")
            target_dir = stack.enter_context(tempfile.TemporaryDirectory())
            screen.compile_probe(target_dir)
            oracle = job["oracle"]
            subject, key = oracle["subject"], oracle["key"]
            if not screen.observe(target_dir, subject, key, [key])[0]:
                raise local_ai.Blocked("Invalid canonical answer")
            example = {"cases": [{"input": f"input {i+1}", "matches": False}
                                 for i in range(job.get("caseCount", 1))]}
            task = (f"Give exactly {len(example['cases'])} distinct learner inputs for {subject}, key {key!r}. "
                    f"matches is a JSON boolean. Directory: {path}. Branch: {state['branch']}. Revision: {source}. "
                    f"Inert artifact: {target}.\n{job['task']}")
            def check(args):
                inputs = [case["input"] for case in args["cases"]]
                if any(len(value) > 64 for value in inputs):
                    raise ValueError("input: limit to 64 characters")
                actual = screen.observe(target_dir, subject, key, inputs)
                for i, case in enumerate(args["cases"]):
                    if actual[i] != case["matches"]:
                        raise ValueError(f"cases[{i}].matches disagrees with the installed grader")
                if git(TOOLS, "rev-parse", "HEAD") != source or git(TOOLS, "status", "--porcelain"):
                    raise local_ai.Blocked("Stale grading result")
                state["observation"] = {"revision": source, "oracle": oracle, "matches": actual}
        stack.enter_context(local_ai.slot())
        result = local_ai.run(route, task, state["head"], tool, example, check, events, tokens=tokens,
                              single="delegation" in state)
    state["model"] = events[-1]["model"]
    return result.get("draft", local_ai.canonical(result)), {
        "input": sum(e.get("prompt_eval_count") or 0 for e in events),
        "output": sum(e.get("eval_count") or 0 for e in events)}


def dispatch(job, models, fixture=False, *, key=None, tokens=None, delegation=None):
    worker = job["worker"]
    target = validate(job)
    path, branch, head = target
    key = key or uuid.uuid4().hex
    if (STATE / (key + ".json")).exists():
        raise local_ai.Blocked("Existing job; reconcile the recorded outcome first")
    is_cloud = remote(job)
    state = {"id": key, "worker": worker, "branch": branch, "head": head,
             "route": "cloud" if is_cloud else "local",
             "model": CANDIDATES[worker] if is_cloud else ROLES[worker]["model"], "fixture": fixture}

    if delegation is not None:
        if is_cloud or fixture or delegation["worker_head"] != head:
            raise local_ai.Blocked("Delegation requires the selected local revision")
        state["delegation"] = delegation
    start = time.monotonic()

    def report(status):
        state["elapsed_ms"] = round((time.monotonic() - start) * 1000)
        state.update(status=status, updated=datetime.datetime.now(datetime.timezone.utc).isoformat())
        if state.get("events"):
            state["model"] = state["events"][-1]["model"]
            state["retries"] = len(state["events"]) - 1
            state["tool_errors"] = sum("error" in e for e in state["events"])
        tmp = STATE / (key + ".tmp")
        tmp.write_text(json.dumps(state), encoding="utf8")
        tmp.replace(STATE / (key + ".json"))
        if delegation is None:
            print(worker, key, status, state.get("reason", ""), flush=True)

    report("running")
    try:
        if fixture:
            text, tokens = "OFFLINE FIXTURE ONLY", {}
        elif not is_cloud:
            text, tokens = local(job, path, state, tokens)
        else:
            cooldown = STATE / (state["model"] + ".retry")
            if cooldown.exists() and time.time() < float(cooldown.read_text(encoding="ascii")):
                raise Deferred("Free provider retry window is still active")
            text, tokens = cloud(job, models)
        if not text or validate(job) != target:
            raise RuntimeError("Empty draft or changed checkout")
        if delegation and (git(TOOLS, "rev-parse", "HEAD") != delegation["lead"]
                           or git(TOOLS, "status", "--porcelain")):
            raise local_ai.Blocked("Lead changed during delegation")
        draft = path / "target/agent-drafts" / (key + ".txt")
        draft.parent.mkdir(parents=True, exist_ok=True)
        for destination in (STATE / draft.name, draft):
            with destination.open("xb") as handle:
                handle.write(text.encode("utf8"))
        state.update(tokens=tokens, draft=str(draft), sha256=hashlib.sha256(draft.read_bytes()).hexdigest())
        report("fixture" if fixture else "review")
        if not is_cloud and not fixture and delegation is None:
            print("Usage:", tokens["input"], tokens["output"])
            print(draft, flush=True)
        return True
    except local_ai.Blocked as exc:
        state["reason"] = str(exc)
        report("blocked")
    except Deferred as exc:
        if isinstance(exc, FreeLimit) and isinstance(exc.delay, int) and exc.delay > 0:
            cooldown.write_text(str(time.time() + exc.delay / 1000), encoding="ascii")
        state["reason"] = str(exc)
        report("deferred")
    except Exception as exc:
        state["reason"] = type(exc).__name__
        report("failed")
        raise
    return False


def evaluate(live, saved=None, phase2=False, phase3=False, review=None, hybrid=False, assist=None, independent=False,
             structured=False, synthesis=False, repair_trial=False, selective=False, delivery=False):
    import screen
    revision = git(TOOLS, "rev-parse", "HEAD")
    if saved:
        if live or not re.fullmatch("[a-f0-9]{40}", saved):
            raise ValueError("Only results accepts a full saved revision")
        revision = saved
    workers = {}
    if live:
        if git(TOOLS, "status", "--porcelain"):
            raise ValueError("Commit the screen and source before evaluation")
        for route, worker in dict(development="local-code", debugging="cloud-build", integration="local-code",
                                  ui="local-ui", qa="local-qa", review="cloud-review", content="local-content",
                                  documentation="cloud-docs", lookup="local-automation", recovery="local-code").items():
            branch = "feature/team-" + worker
            workers[route] = validate(dict(worker=worker, branch=branch, task="Qualification"))
            if git(TOOLS, "diff", "--name-only", workers[route][2], revision, "--", "src"):
                raise ValueError("Stale evaluation sources")
    if delivery:
        import signed_delivery
        signed_delivery.evaluate(STATE, revision, workers, live, review, git)
    elif selective:
        import host_first
        host_first.evaluate(STATE, revision, workers, live, review, git)
    elif repair_trial:
        import counterexamples
        counterexamples.evaluate(STATE, revision, workers, live, review, git)
    elif synthesis:
        import synthesis as experiment
        experiment.evaluate(STATE, revision, workers, live, review, git)
    elif structured:
        import structured_java
        sources = structured_java.evaluate(STATE, revision, workers, live, review)
        if review:
            structured_java.verify(STATE, git, revision, review, sources)
    elif independent:
        import independent as experiment
        experiment.evaluate(STATE, revision, workers, live)
    elif assist:
        import assistance
        assistance.evaluate(STATE, revision, workers, live, replay=assist == "assist-replay")
    elif hybrid:
        import hybrid as experiment
        experiment.evaluate(STATE, revision, workers, live)
    elif phase3:
        import reliability
        reliability.evaluate(STATE, revision, workers, live, review)
    elif phase2:
        import qualification
        qualification.qualify(STATE, revision, workers, live)
    else:
        screen.screen(STATE, revision, workers, live)


def review(action, key):
    if not re.fullmatch("[a-f0-9]{32}", key or ""):
        raise ValueError("Supply a review job ID")
    file = STATE / (key + ".json")
    record = local_ai.strict_json(file.read_bytes())
    if record["status"] != "review" or record["fixture"] or record["id"] != key:
        raise ValueError("Only live drafts awaiting review can be marked")
    if action == "accept":
        if "delegation" in record and (git(TOOLS, "rev-parse", "HEAD") != record["delegation"]["lead"]
                                       or git(TOOLS, "status", "--porcelain")):
            raise ValueError("Review against the clean lead revision used for delegation")
        target = validate(dict(worker=record["worker"], branch=record["branch"], task="Review"))
        if target[2] != record["head"]:
            raise ValueError("Stale draft")
        if "sha256" in record:
            for draft in [STATE / (key + ".txt"), Path(record["draft"])]:
                if hashlib.sha256(draft.read_bytes()).hexdigest() != record["sha256"]:
                    raise ValueError("Changed draft")
    record.update(status=action + "ed", updated=datetime.datetime.now(datetime.timezone.utc).isoformat())
    tmp = file.with_suffix(".tmp")
    tmp.write_text(json.dumps(record), encoding="utf8")
    tmp.replace(file)


def main():
    workflows = ["plan", "inspect", "advance", "verify", "repair"]
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=["status", "check", "run", "simulate", "replay", "accept", "reject",
                                           "screen", "results", "qualify", "qualification-results",
                                           "reliability", "reliability-results", "hybrid", "hybrid-results",
                                           "hybrid-check", "assist", "assist-results", "assist-replay",
                                           "independent", "independent-results", "study-check",
                                           "structured", "structured-results", "synthesis", "synthesis-results",
                                           "counterexamples", "counterexample-results",
                                           "host-first", "host-first-results", "signed", "signed-results",
                                           "repair-lab", "repair-lab-results", "cooperate", "cooperate-results",
                                           "curriculum", "curriculum-results", "delivery", "delivery-results",
                                           "delegate", "delegate-check", "usage", *workflows])
    parser.add_argument("--reviewed")
    parser.add_argument("--id")
    parser.add_argument("--tokens", type=int)
    parser.add_argument("--kind")
    parser.add_argument("--context", action="append", default=[])
    args = parser.parse_args()
    if args.reviewed and args.action not in ("reliability-results", "study-check", "structured-results",
                                               "synthesis-results", "counterexample-results", "host-first-results",
                                               "signed-results", "cooperate-results", "curriculum-results"):
        parser.error("Only offline review commands accept a review fingerprint")
    if args.action in ("delivery", "delivery-results"):
        import delivery
        delivery.run(sys.modules[__name__], args.id, args.action == "delivery-results")
        return
    if args.action in ("curriculum", "curriculum-results"):
        import curriculum_lab
        curriculum_lab.run(sys.modules[__name__], args.action == "curriculum", args.id, args.reviewed)
        return
    if args.action in ("cooperate", "cooperate-results"):
        import cooperation
        cooperation.run(sys.modules[__name__], args.action == "cooperate", args.id, args.reviewed)
        return
    if args.action in ("repair-lab", "repair-lab-results"):
        import repair_lab
        repair_lab.run(sys.modules[__name__], args.action == "repair-lab", args.id)
        return
    if args.action in ("signed", "signed-results"):
        evaluate(args.action == "signed", args.id, delivery=True, review=args.reviewed)
        return
    if args.action in ("host-first", "host-first-results"):
        evaluate(args.action == "host-first", args.id, selective=True, review=args.reviewed)
        return
    if args.action in ("counterexamples", "counterexample-results"):
        evaluate(args.action == "counterexamples", args.id, repair_trial=True, review=args.reviewed)
        return
    if args.action in ("synthesis", "synthesis-results"):
        evaluate(args.action == "synthesis", args.id, synthesis=True, review=args.reviewed)
        return
    if args.action in ("structured", "structured-results"):
        evaluate(args.action == "structured", args.id, structured=True, review=args.reviewed)
        return
    if args.action == "study-check":
        if not re.fullmatch("[a-f0-9]{40}", args.id or "") or not re.fullmatch("[a-f0-9]{64}", args.reviewed or ""):
            parser.error("study-check requires --id <trial commit> and --reviewed <draft fingerprint>")
        import study_check
        study_check.verify(sys.modules[__name__], args.id, args.reviewed)
        return
    if args.action in ("independent", "independent-results"):
        evaluate(args.action == "independent", args.id, independent=True)
        return
    if args.action in ("assist", "assist-results", "assist-replay"):
        evaluate(args.action == "assist", args.id, assist=args.action)
        return
    if args.action == "hybrid-check":
        import hybrid
        if args.id or args.tokens is not None:
            parser.error("hybrid-check accepts a JSON candidate on stdin only")
        job = local_ai.strict_json(sys.stdin.buffer.read())
        print(json.dumps(hybrid.check_candidate(STATE, job)))
        return
    if args.action in ("hybrid", "hybrid-results"):
        evaluate(args.action == "hybrid", args.id, hybrid=True)
        return
    if args.action in ("reliability", "reliability-results"):
        evaluate(args.action == "reliability", args.id, phase3=True, review=args.reviewed)
        return
    if args.tokens is not None and not 128 <= args.tokens <= 4096:
        parser.error("Expected 128 to 4096 tokens")
    if args.action in ("screen", "results", "qualify", "qualification-results"):
        evaluate(args.action in ("screen", "qualify"), args.id, args.action in ("qualify", "qualification-results"))
        return
    if args.action == "status":
        for worker in ROLES:
            path, branch, head = checkout(worker)
            print(worker, branch, head[:8], "dirty" if git(path, "status", "--porcelain") else "clean",
                  ROLES[worker]["capability"], ROLES[worker]["model"], "cloud eligible: " + CANDIDATES[worker]
                  if approved(CANDIDATES.get(worker)) else "local only")
        for file in sorted(STATE.glob("*.json"), key=lambda p: p.stat().st_mtime)[-24:]:
            record = local_ai.strict_json(file.read_bytes())
            record.pop("events", None)
            record.pop("observation", None)
            print(json.dumps(record))
        return
    if args.action in (*workflows, "accept", "reject", "delegate", "delegate-check", "usage"):
        import workflow
        import msvcrt
        STATE.mkdir(exist_ok=True)
        with (STATE / "batch.lock").open("a+b") as lock:
            msvcrt.locking(lock.fileno(), msvcrt.LK_NBLCK, 1)
            if args.action in ("delegate", "delegate-check", "usage"):
                import delegation
                delegation.command(sys.modules[__name__], args)
            elif args.action in workflows:
                workflow.command(sys.modules[__name__], args.action, args.id)
            else:
                review(args.action, args.id)
        return
    jobs = local_ai.strict_json(sys.stdin.buffer.read() if isinstance(sys.stdin, io.TextIOWrapper)
                                else sys.stdin.read())
    if (not isinstance(jobs, list) or not jobs or not all(isinstance(j, dict) and isinstance(j.get("worker"), str)
            and isinstance(j.get("task"), str) and isinstance(j.get("branch"), str) for j in jobs)
            or len({j["worker"] for j in jobs}) != len(jobs)):
        raise ValueError("Supply one task per participating worker")
    for job in jobs:
        print(job["worker"], *validate(job)[:2], "target/agent-drafts only",
              ("cloud" if approved(CANDIDATES[job["worker"]]) else "cloud blocked") if remote(job) else "local")
    if args.action == "check":
        return
    STATE.mkdir(exist_ok=True)
    import msvcrt
    with (STATE / "batch.lock").open("a+b") as lock:
        msvcrt.locking(lock.fileno(), msvcrt.LK_NBLCK, 1)
        online = args.action == "run" and any(map(remote, jobs))
        try:
            models = free_models() if online else set()
        except (OSError, subprocess.SubprocessError, ValueError, KeyError):
            print("Catalog lookup failed; cloud work deferred.", file=sys.stderr)
            models = set()
        with concurrent.futures.ThreadPoolExecutor(1) as device, concurrent.futures.ThreadPoolExecutor(3) as cloud_pool:
            futures = []
            for job in sorted(jobs, key=lambda j: ROLES[j["worker"]]["model"]):
                is_cloud = remote(job)
                pool = cloud_pool if is_cloud else device
                futures.append(pool.submit(dispatch, job, models, args.action == "replay" or is_cloud and not online,
                                           tokens=args.tokens))
            if not all(f.result() for f in futures):
                raise SystemExit(2)


if __name__ == "__main__":
    main()
