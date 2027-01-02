"""Phase 6B: compile only committed lead fixtures in a disposable offline project."""
import hashlib
from pathlib import Path
import shutil
import subprocess
import tempfile
import xml.etree.ElementTree as ET

import independent
import local_ai as ai
import qualification as q
import workflow


TESTS = {"dueBoundary", "largeRotation", "invalidRotation", "wrapAndFilter", "validateBeforeEmpty",
         "singleTraversal"}


def confirm(report, status, green, tests=TESTS, classname="StudyBatchTest",
            assertion_types=("org.opentest4j.AssertionFailedError",)):
    cases = ET.parse(report).getroot().findall("testcase")
    if len(cases) != len(tests) or {c.get("name") for c in cases} != tests:
        raise ai.Blocked("Missing or unexpected regression")
    if (status == 0) != green:
        raise ai.Blocked("Unexpected Maven exit")
    for case in cases:
        failure = case.find("failure")
        if (case.get("classname") != classname or case.find("skipped") is not None
                or case.find("error") is not None or (failure is None) != green
                or failure is not None and failure.get("type") not in assertion_types):
            raise ai.Blocked("Wrong regression outcome: " + case.get("name", "unknown"))
    return dict(tests=len(cases), failures=0 if green else len(cases),
                report=hashlib.sha256(report.read_bytes()).hexdigest())


def run(folder):
    fixtures = folder / "tools/evaluation/study"
    main = folder / "src/main/java"
    tests = folder / "src/test/java"
    main.mkdir(parents=True)
    tests.mkdir(parents=True)
    shutil.copyfile(fixtures / "StudyBatchTest.java", tests / "StudyBatchTest.java")
    outcomes = {}
    for label in ("red", "green", "rollback"):
        for name in independent.JAVA:
            source = fixtures / ("green" if label == "green" else "red") / (name + ".java")
            shutil.copyfile(source, main / source.name)
        report = folder / "target/surefire-reports/TEST-StudyBatchTest.xml"
        report.unlink(missing_ok=True)
        proc = subprocess.run([str(folder / "mvnw.cmd"), "-B", "-ntp", "-o", "clean", "test",
                               "-Dtest=StudyBatchTest", "-Ddevlearn.captureScreenshots=false"],
                              cwd=folder, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=180)
        if not report.exists():
            raise ai.Blocked("No test evidence: " + proc.stdout[-900:].decode(errors="replace"))
        outcomes[label] = confirm(report, proc.returncode, label == "green")
    return outcomes


def verify(host, trial, reviewed):
    root = host.TOOLS.parent
    head = host.git(root, "rev-parse", "HEAD")
    def clean():
        if host.git(root, "status", "--porcelain") or host.git(root, "rev-parse", "HEAD") != head:
            raise ai.Blocked("Changed lead revision")
    clean()
    if (host.git(root, "merge-base", trial, head) != trial or
            host.git(root, "diff", "--name-only", trial, head, "--", "tools/evaluation/study/red",
                     "tools/evaluation/study/StudyBatchTest.java", "pom.xml", ".mvn", "mvnw.cmd")):
        raise ai.Blocked("Changed regression baseline")
    records = host.STATE / "phase6" / trial
    worker = ai.strict_json((records / "worker.json").read_bytes())
    if independent.drafts(records, False, worker) != reviewed:
        raise ai.Blocked("Draft set differs from review")
    with tempfile.TemporaryDirectory() as temp:
        folder = Path(temp)
        workflow.snapshot(root, head, folder)
        # Discard the archived application sources. Only three fixed lead files and one test enter Maven.
        shutil.rmtree(folder / "src")
        outcomes = run(folder)
    clean()
    receipt = dict(trial=trial, revision=head, reviewed=reviewed, outcomes=outcomes)
    directory = host.STATE / "phase6-java" / trial
    directory.mkdir(parents=True, exist_ok=True)
    q.save(directory / (head + ".json"), receipt)
    print(ai.canonical(receipt))
