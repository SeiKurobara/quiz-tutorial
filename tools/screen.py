"""Matched, bounded DevLearn probes. Called by the lead dispatcher, never by a model."""
import base64
from pathlib import Path
import re
import statistics
import subprocess
import tempfile
import time

import local_ai as ai

TOOLS = Path(__file__).resolve().parent
ROOT = TOOLS.parent
JAVA = ROOT / "src/main/java/com/devlearn"


def compile_probe(target):
    subprocess.run(["javac", "-proc:none", "-encoding", "UTF-8", "-d", target,
                    JAVA / "model/MathAnswer.java", JAVA / "model/EnglishAnswer.java",
                    TOOLS / "evaluation/AnswerProbe.java"], check=True, timeout=30)


def observe(target, subject, key, values):
    args = [base64.b64encode(v.encode()).decode() for v in values]
    lines = subprocess.check_output(["java", "-cp", target, "AnswerProbe", subject, key, *args],
                                    timeout=10, text=True).splitlines()
    if len(lines) != len(values) or set(lines) - {"true", "false"}:
        raise RuntimeError("Answer probe did not return valid results")
    return [v == "true" for v in lines]


def problems(target):
    """Use source restoration rather than compiling any model output."""
    snippets = [
        ("development", "mastery/Mastery", "1 + xp / LEVEL_XP", "Level starts at 1. Add integer quotient of xp by LEVEL_XP."),
        ("development", "model/QuizAttempt", "(int) Math.round(100.0 * correct / total)",
         "Return int percentage rounded with Math.round. Multiply 100.0 by correct before dividing by total."),
        ("development", "mastery/LearningPath", 'passed.contains("topic:" + id)',
         'Check Set<String> passed for the topic key formed by prefixing id with "topic:".'),
        ("development", "mastery/Mastery", "read && done == labs.size() && (!quizRequired || quizPassed)",
         "Require read, done equal to labs.size(), then either quiz not required (quizRequired) or quizPassed. Use && then parenthesized ||."),
        ("debugging", "mastery/StudyPlan", "Math.min(interval+1,DAYS.length-1)",
         "Fix Math.min(interval+1,DAYS.length) which can exceed the last index."),
        ("debugging", "mastery/LearningPath", "a.percent() >= Mastery.PASS",
         "Fix a.percent() > Mastery.PASS to include the exact pass boundary."),
        ("debugging", "model/MathAnswer", "denominator.signum() == 0",
         "Fix denominator.signum() < 0 to detect a zero denominator only."),
        ("debugging", "curriculum/EnglishResearch", "compareTo(B1) >= 0",
         "Fix compareTo(B1) > 0: applications must start at B1 itself."),
        ("integration", "quiz/QuizEvaluator", "MathAnswer.matches(key, response.getFirst())",
         "Call MathAnswer.matches with key and the original first element of response via getFirst()."),
        ("integration", "mastery/LearningPath", "roadmap.required(id)",
         "Use roadmap.required instead of roadmap.recommended to obtain mandatory parents of id."),
        ("integration", "curriculum/EnglishResearch", "hasApplication() ? 5 : 4",
         "Use hasApplication() as a ternary condition returning 5 if true and 4 otherwise."),
        ("ui", "ui/FractionStrip", "selected.setMaximum(parts.getValue())",
         "On parts slider change, set selected slider's maximum to the current value of parts."),
        ("ui", "ui/FractionStrip", 'parts.getAccessibleContext().setAccessibleName("Equal parts")',
         'Use parts.getAccessibleContext() to set the accessible name to exactly "Equal parts".')
    ]
    for route, path, answer, question in snippets:
        source = (JAVA / (path + ".java")).read_text(encoding="utf8")
        line = next(s.strip() for s in source.splitlines() if answer in s)
        def verify(args, answer=answer):
            def normalized(s):
                return re.sub(r'"[^"]*"|\s+', lambda m: m[0] if m[0].startswith('"') else "", s)
            if normalized(args["fragment"]) != normalized(answer):
                raise ValueError("fragment: mismatch with reference source; supply only the missing Java fragment")
        yield route, f"{path}.java: {line.replace(answer, '___')}\n{question} Fill ___ only. No semicolon.", \
            "submit_fragment", {"fragment": "items.size()"}, verify

    cases = [
        ("qa", "math", "1/2", "Include a valid percentage and a zero denominator."),
        ("qa", "math", "1/3", "Include a rounded decimal (incorrect) and an equivalent fraction."),
        ("qa", "english-alphabet", "m", "Require lowercase, strip outer spaces. Include M and m."),
        ("qa", "english-be", "I am ready", "Ignore case and repeated spaces. Include a correct response with doubled spaces."),
        ("review", "math", "75%", "Faulty matcher compares strings literally. Show an equivalent decimal it rejects."),
        ("review", "english-alphabet", "i", "Faulty matcher ignores case. Show an uppercase letter it wrongly accepts."),
        ("review", "english-be", "I am ready", "Faulty matcher compares literally. Show a case variant it rejects.")
    ]
    for route, subject, key, requirement in cases:
        n = 3 if route == "qa" else 1
        def verify(args, subject=subject, key=key, n=n):
            inputs = [c["input"] for c in args["cases"]]
            if any(len(v) > 64 for v in inputs):
                raise ValueError("input: maximum 64 characters")
            actual = observe(target, subject, key, inputs)
            if actual != [c["matches"] for c in args["cases"]]:
                raise ValueError("matches: one or more expectations disagree with the installed evaluator")
            if n == 3:
                if (len(set(actual)) != 2 or
                        key == "1/2" and not (any(v.endswith("%") and ok for v, ok in zip(inputs, actual))
                                              and any(re.fullmatch(r"\d+/0+", v) for v in inputs)) or
                        key == "1/3" and not (any(re.fullmatch(r"0?\.3+", v) for v in inputs)
                                              and any("/" in v and ok for v, ok in zip(inputs, actual))) or
                        key == "m" and not {"M", "m"}.issubset(inputs) or
                        key == "I am ready" and not any("  " in v and ok for v, ok in zip(inputs, actual))):
                    raise ValueError("cases: missing required boundary or positive/negative coverage")
            else:
                value = inputs[0]
                faulty = value.lower() == key if key == "i" else value == key
                if faulty == actual[0] or key == "75%" and "." not in value or key == "I am ready" and value.lower() != key.lower():
                    raise ValueError("case does not demonstrate the specified defect")
        yield route, (f"{subject}, answer key {key!r}. {requirement} Provide exactly {n} distinct learner inputs "
                      "and expected matches booleans for the CORRECT evaluator. " +
                      ("Include both passing and failing inputs." if n == 3 else "")), \
            "submit_cases", {"cases": [{"input": str(i), "matches": False} for i in range(n)]}, verify

    topics = ROOT / "src/main/resources/topics"
    lessons = [row for pack in ("math-whole", "math-parts") for row in ai.strict_json((topics / (pack + ".json")).read_bytes())]
    for route, i in [("content", 1), ("content", 4), ("content", 7), ("documentation", 0),
                     ("documentation", 5), ("lookup", 2), ("lookup", 6)]:
        row = lessons[i]
        if route == "content":
            question = row["check"][0] + " Return the exact worked-example label for this question."
            answer = row["check"][1]
            context = row["examples"]
        elif route == "documentation":
            question = "Extract the exact first practice instruction for the acceptance walkthrough."
            answer = row["labs"][0][0]
            context = {"title": row["title"], "practice": row["labs"]}
        else:
            question = "Extract the exact lesson ID."
            answer = row["id"]
            context = {"id": row["id"], "title": row["title"]}
        def verify(args, answer=answer):
            if args["value"] != answer:
                raise ValueError("value: expected exact source text")
        yield route, question + "\n" + ai.canonical(context), "submit_value", {"value": "example"}, verify

    for i in (0, 3, 6):
        row = lessons[i]
        def verify(args, row=row):
            if args != {"lesson": row["id"], "answer": row["check"][1]}:
                raise ValueError("Use the supplied lesson ID and second check element exactly")
        yield "recovery", ("Previous submission rejected: answer was an array, not a string. "
               "Return lesson ID and only the second check element as answer. " +
               ai.canonical({"id": row["id"], "check": row["check"]})), \
            "submit_repair", {"lesson": "math-example", "answer": "3"}, verify


def summary(rows):
    for model in ai.CONFIG["models"]:
        group = [r for r in rows if r["model"] == model]
        if not group:
            continue
        events = [event for row in group for event in row["events"]]
        roles = sorted({r["route"] for r in group})
        print(model, sum(r["passed"] for r in group), "/", len(group),
              "first", sum(r["passed"] and len(r["events"]) == 1 for r in group),
              "calls", len(events), "errors", sum("error" in e for e in events),
              "median_ms", statistics.median(r["ms"] for r in group),
              "load_s", round(sum(e.get("load_duration") or 0 for e in events)/1e9, 2),
              {role: sum(r["passed"] for r in group if r["route"] == role) for role in roles})


def screen(state, revision, workers, live):
    directory = state / "evaluations" / revision
    if not live:
        summary([ai.strict_json(f.read_bytes()) for f in directory.glob("*.json")])
        return
    directory.mkdir(parents=True, exist_ok=True)
    import msvcrt
    with (state / "batch.lock").open("a+b") as lock:
        msvcrt.locking(lock.fileno(), msvcrt.LK_NBLCK, 1)
        run_matrix(directory, revision, workers)


def run_matrix(directory, revision, workers):
    rows = []
    with tempfile.TemporaryDirectory() as temp:
        compile_probe(temp)
        tasks = list(problems(temp))
        if len(tasks) != 30:
            raise ValueError("Unexpected evaluation matrix")
        for model, spec in ai.CONFIG["models"].items():
            for i, (route, prompt, tool, example, check) in enumerate(tasks):
                if subprocess.check_output(["git", "-C", ROOT, "status", "--porcelain", "--", "src"]):
                    raise ai.Blocked("Evaluation source changed")
                path = directory / f"{spec['digest'][:12]}-{i:02}.json"
                owner, branch, base = workers[route]
                task = (f"Evaluation only. Directory {owner}, branch {branch}, source {base}. "
                        f"Inert output only: {path}. No file access.\n{prompt}")
                key = ai.fingerprint([revision, model, task, tool, example, ai.CONFIG])
                if path.exists():
                    row = ai.strict_json(path.read_bytes())
                    if row["key"] != key:
                        raise ai.Blocked("Screen inputs changed; use a fresh evaluation revision")
                    rows.append(row)
                    continue
                row = dict(key=key, model=model, route=route, index=i, events=[], passed=False,
                           revision=revision, seed=100+i, phase="qualification")
                with ai.slot():
                    start = time.monotonic()
                    try:
                        row["artifact"] = ai.run(route, task, revision, tool, example, check, row["events"],
                                                 trial=model, seed=100+i)
                        row["passed"] = True
                    except ai.Blocked as error:
                        if not row["events"]:
                            raise
                        row["reason"] = str(error)
                    row["ms"] = round((time.monotonic()-start)*1000)
                tmp = path.with_suffix(".tmp")
                tmp.write_text(ai.canonical(row), encoding="utf8")
                tmp.replace(path)
                rows.append(row)
            summary(rows)
