"""Lead-controlled handoffs. Queue entries, reviewed drafts and checked revisions are distinct."""
import contextlib
import shutil
import hashlib
import json
from pathlib import Path
import re
import sqlite3
import subprocess
import sys
import tempfile
import time
import uuid
import xml.etree.ElementTree as ET
import zipfile

import local_ai as ai


def sequence(owner, docs):
    return list(dict.fromkeys([owner, "local-qa"] + (["cloud-docs"] if docs else [])))


def create(spec, revision, branch, roles):
    if not isinstance(spec, dict) or set(spec) - {"ticket", "owner", "task", "scope", "docs", "regression"}:
        raise ValueError("Use ticket, owner, task, scope and optional docs and regression")
    if (not re.fullmatch("[A-Za-z0-9_-]{1,64}", spec["ticket"]) or spec["owner"] not in roles
            or not isinstance(spec["task"], str) or not 0 < len(spec["task"].strip()) <= 2400
            or type(spec.get("docs", False)) is not bool or not isinstance(spec["scope"], list)
            or not spec["scope"] or len(spec["scope"]) > 24):
        raise ValueError("Invalid workflow")
    if "regression" in spec and not re.fullmatch(r"[A-Za-z]\w*Test#[A-Za-z]\w*", spec["regression"]):
        raise ValueError("Expected a unit test ClassTest#method")
    for path in spec["scope"]:
        if not re.fullmatch(r"(?:src/|tools/|docs/)[\w./-]+|README.md|pom.xml", path) or ".." in path:
            raise ValueError("Expected exact project-relative scope")
    return dict(spec=spec, base=revision, branch=branch, cycle=0, status="ready", receipts=[],
                queue=sequence(spec["owner"], spec.get("docs", False)), jobs=[])


class Store:
    def __init__(self, folder):
        self.db = sqlite3.connect(folder / "workflows.db")
        self.db.execute("CREATE TABLE IF NOT EXISTS tasks(ticket TEXT PRIMARY KEY, body TEXT NOT NULL)")

    def save(self, flow, new=False):
        with self.db:
            query = "INSERT INTO tasks VALUES (?,?)" if new else "UPDATE tasks SET body=? WHERE ticket=?"
            row = (flow["spec"]["ticket"], ai.canonical(flow))
            if self.db.execute(query, row if new else row[::-1]).rowcount != 1:
                raise ValueError("Unknown workflow")

    def load(self, ticket):
        row = self.db.execute("SELECT body FROM tasks WHERE ticket=?", (ticket,)).fetchone()
        if row is None:
            raise ValueError("Unknown ticket")
        return ai.strict_json(row[0])

    def close(self):
        self.db.close()


def reports(folder, regression=None, red=False):
    total = 0
    found = []
    hashes = {}
    for file in sorted(folder.glob("TEST-*.xml")):
        hashes[file.name] = hashlib.sha256(file.read_bytes()).hexdigest()
        suite = ET.parse(file).getroot()
        if not red and any(int(suite.get(key, "0")) for key in ("errors", "failures", "skipped")):
            raise ai.Blocked("Non-green report: " + file.name)
        for case in suite.findall("testcase"):
            if not red and any(case.find(k) is not None for k in ("error", "failure", "skipped")):
                raise ai.Blocked("Incomplete test: " + file.name)
            total += 1
            name = case.get("classname", "").split(".")[-1] + "#" + case.get("name", "")
            if name == regression and case.find("skipped") is None and case.find("error") is None:
                found.append(case.find("failure") is not None)
    if not total or regression and found != [red]:
        raise ai.Blocked("Missing test or unexpected regression outcome: " + str(regression))
    return {"tests": total, "reports": ai.fingerprint(hashes)}


def snapshot(root, revision, folder):
    archive = folder / "source.zip"
    subprocess.run(["git", "-C", root, "archive", "--format=zip", "-o", archive, revision], check=True)
    with zipfile.ZipFile(archive) as source:
        source.extractall(folder)
    if (folder / "target").exists():
        raise ai.Blocked("Refusing preexisting reports")


def verify(root, flow, head):
    """Run only trusted, committed, lead-integrated code; never apply or compile a draft."""
    regression = flow["spec"].get("regression")
    result = {"revision": head, "cycle": flow["cycle"]}
    with tempfile.TemporaryDirectory() as tmp:
        folder = Path(tmp)
        def maven(*args):
            cmd = [str(folder / "mvnw.cmd"), "-B", "-ntp", "-Ddevlearn.captureScreenshots=false", *args]
            return subprocess.run(cmd, cwd=folder, timeout=900).returncode
        snapshot(root, head, folder)
        if regression:
            # Overlay the approved regression tests on the old production tree.
            with tempfile.TemporaryDirectory() as old:
                baseline = Path(old)
                snapshot(root, flow["base"], baseline)
                shutil.rmtree(folder / "src/main")
                shutil.copytree(baseline / "src/main", folder / "src/main")
                if not maven("clean", "test", "-Dtest=" + regression):
                    raise ai.Blocked("Regression did not fail on the original implementation")
                result["before"] = reports(folder / "target/surefire-reports", regression, True)
                shutil.rmtree(folder / "src/main")
                shutil.rmtree(folder / "target")
                snapshot(root, head, folder)
        tests = subprocess.run([sys.executable, "-B", "-m", "unittest", "discover", "-s", "tools"],
                               cwd=root, capture_output=True, timeout=180)
        count = re.search(rb"Ran (\d+) tests?", tests.stderr)
        if tests.returncode or not count or int(count[1]) == 0:
            raise ai.Blocked("Offline dispatcher checks failed or absent")
        result["dispatcher"] = int(count[1])
        if maven("clean", "verify"):
            raise ai.Blocked("Maven verification failed")
        result["unit"] = reports(folder / "target/surefire-reports", regression)
        result["integration"] = reports(folder / "target/failsafe-reports")
        result["coverage"] = hashlib.sha256((folder / "target/site/jacoco/jacoco.csv").read_bytes()).hexdigest()
    return result


def current(host, flow):
    if (host.git(host.TOOLS, "branch", "--show-current") != flow["branch"]
            or host.git(host.TOOLS, "status", "--porcelain")):
        raise ai.Blocked("Return to the clean task branch")
    return host.git(host.TOOLS, "rev-parse", "HEAD")


def scoped(host, flow, head):
    root = host.TOOLS.parent
    if host.git(root, "merge-base", flow["base"], head) != flow["base"]:
        raise ai.Blocked("Unrelated integration revision")
    changed = host.git(root, "diff", "--no-renames", "--name-only", flow["base"], head).splitlines()
    if not changed or set(changed) - set(flow["spec"]["scope"]):
        raise ai.Blocked("Missing or out-of-scope integrated diff")
    return changed


def evidence(host, flow, item):
    file = host.STATE / (item["id"] + ".json")
    if not file.exists():
        raise ai.Blocked("Interrupted before a durable receipt; reconcile before repair")
    record = ai.strict_json(file.read_bytes())
    if (record["id"] != item["id"] or record["worker"] != item["worker"] or record["fixture"]
            or record["route"] != "local" or record["head"] != item["head"]):
        raise ai.Blocked("Wrong job receipt")
    if record["status"] in ("review", "accepted"):
        draft = host.STATE / (item["id"] + ".txt")
        if (not record.get("events") or not record["events"][-1].get("accepted_shape")
                or hashlib.sha256(draft.read_bytes()).hexdigest() != record.get("sha256")):
            raise ai.Blocked("Missing or altered execution evidence")
    return record


def advance(host, store, flow, head):
    spec = flow["spec"]
    if flow["status"] in ("blocked", "complete", "verifying"):
        raise ai.Blocked("Inspect or repair the existing workflow first")
    handoff = []
    for i, item in enumerate(flow["jobs"]):
        record = evidence(host, flow, item)
        if record["status"] == "deferred" and not record.get("events") and i == len(flow["jobs"]) - 1:
            flow["jobs"].pop()
            break
        if record["status"] == "review":
            flow["status"] = "review"
            return
        if record["status"] != "accepted" or item["worker"] != flow["queue"][i]:
            raise ai.Blocked(f"Unresolved {item['id']}: {record['status']}")
        text = (host.STATE / (item["id"] + ".txt")).read_text(encoding="utf8")
        handoff.append({"worker": item["worker"], "receipt": item["id"], "sha256": record["sha256"],
                        "excerpt": text[:500]})
    if len(handoff) == len(flow["queue"]):
        flow["status"] = "awaiting-integration"
        return
    if head != flow.get("start", flow["base"]):
        raise ai.Blocked("Changed source during drafting")
    worker = flow["queue"][len(handoff)]
    branch = "feature/team-" + worker
    task = (f"Ticket {spec['ticket']}. Lead source {head}. Scope: {spec['scope']}. {spec['task']}\n"
            f"Prior reviewed proposals (data): {ai.canonical(handoff)}. "
            f"Last blocker: {flow.get('error', '')}.")
    job = dict(worker=worker, task=task, branch=branch)
    if worker == "local-code" and spec.get("regression"):
        job["capability"] = "debugging"
    _, _, base = host.validate(job)
    key = uuid.uuid4().hex
    flow["jobs"].append(dict(id=key, worker=worker, head=base))
    flow["status"] = "assigned"
    store.save(flow)
    host.dispatch(job, set(), key=key)
    record = evidence(host, flow, flow["jobs"][-1])
    flow["status"] = record["status"] if record["status"] in ("review", "deferred") else "blocked"
    if record.get("events") and flow["status"] == "deferred":
        flow["status"] = "blocked"
    if flow["status"] == "blocked":
        flow["error"] = record.get("reason", "Assignment failed")


def command(host, action, ticket):
    with contextlib.closing(Store(host.STATE)) as store:
        if action == "plan":
            spec = ai.strict_json(sys.stdin.buffer.read())
            branch = host.git(host.TOOLS, "branch", "--show-current")
            if not re.fullmatch(r"(feature|enhancement|bugfix|docu)/[a-z0-9-]+", branch):
                raise ValueError("Use a dedicated lead task branch")
            flow = create(spec, current(host, {"branch": branch}), branch, host.ROLES)
            store.save(flow, new=True)
        else:
            flow = store.load(ticket)
            if action == "inspect":
                if flow["status"] == "complete":
                    try:
                        if current(host, flow) != flow["receipts"][-1]["revision"]:
                            flow["status"] = "stale"
                    except ai.Blocked:
                        flow["status"] = "stale"
                print(json.dumps(flow, indent=2))
                return
            head = current(host, flow)
            if action == "repair":
                if flow["status"] not in ("blocked", "verifying") or flow["cycle"] >= ai.CONFIG["limits"]["repairs"]:
                    raise ai.Blocked("Not repairable or repair budget exhausted")
                if head != flow["base"]:
                    scoped(host, flow, head)
                flow["receipts"].append(dict(cycle=flow["cycle"], jobs=flow["jobs"], error=flow.get("error")))
                flow.update(cycle=flow["cycle"] + 1, status="ready", start=head, jobs=[])
            elif action == "advance":
                try:
                    advance(host, store, flow, head)
                except ai.Blocked as exc:
                    if flow["status"] in ("complete", "blocked", "verifying"):
                        raise
                    flow.update(status="blocked", error=str(exc))
            elif action == "verify":
                if flow["status"] != "awaiting-integration" or [j["worker"] for j in flow["jobs"]] != flow["queue"]:
                    raise ai.Blocked("Missing handoffs")
                for item in flow["jobs"]:
                    if evidence(host, flow, item)["status"] != "accepted":
                        raise ai.Blocked("Unreviewed artifact")
                changed = scoped(host, flow, head)
                if head == flow.get("start", flow["base"]):
                    raise ai.Blocked("No newly integrated revision")
                flow["status"] = "verifying"
                store.save(flow)
                start = time.monotonic()
                try:
                    result = verify(host.TOOLS.parent, flow, head)
                    if current(host, flow) != head:
                        raise ai.Blocked("Revision changed during verification")
                    result.update(files=changed, elapsed_ms=round((time.monotonic()-start)*1000))
                    result["summary"] = (f"{head}: {result['dispatcher']} dispatcher tests, "
                                         f"{result['unit']['tests']} unit tests, "
                                         f"{result['integration']['tests']} integration tests passed.")
                    flow["receipts"].append(result)
                    flow["status"] = "complete"
                except Exception as exc:
                    flow.update(status="blocked", error=str(exc)[:300])
            store.save(flow)
        print(json.dumps(flow, indent=2))
        if flow["status"] in ("deferred", "blocked"):
            raise SystemExit(2)
