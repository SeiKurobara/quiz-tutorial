"""Phase 14. Blind parallel specifications, serialized local drafts, reviewed publication."""
import contextlib
from fractions import Fraction
import re

import hybrid
import independent
import local_ai as ai


SOURCE = "https://openstax.org/books/prealgebra-2e/pages/5-6-ratios-and-rate"
NOTES = {
    "ratios": "Compare red tiles to blue tiles in that order. Put red over blue, not over the total. "
              "Dividing both counts by the same positive factor preserves the ratio.",
    "rates": "Find average pages per minute. Divide pages by minutes to get the amount for one minute. "
             "Multiply the rate by elapsed minutes to check the total.",
}
PAIRS = {"ratios": [(6, 9), (9, 6), (8, 20), (10, 8), (3, 12)],
         "rates": [(24, 6), (15, 6), (21, 3), (18, 4), (12, 8)]}
ROLES = {"lesson": "local-content", "qa": "local-qa"}
SHAPES = {"lesson": dict(intro="short explanation", mistake="common mistake",
                         examples=[dict(answer="number", work="one sentence")] * 5,
                         questions=["question"] * 3),
          "qa": dict(keys=["number"] * 5)}


def prompt(name, role):
    common = (NOTES[name]+" Ordered pairs [red,blue] or [pages,minutes] respectively: "
              +ai.canonical(PAIRS[name])+". Give five exact answers in order as strings: integer, "
              "decimal or simplified a/b. No units in answer fields. ")
    if role == "qa":
        return common+"Independently calculate all five keys."
    return (common+"Write a concise original lesson for beginners. Give a method, a misconception, "
            "and five worked examples with calculations. Write three standalone questions, one each "
            "for pairs 1, 2 and 3 in order, including both numbers and labels but no answer. "
            "Use at most 18 words per field.")


def correct(text, pair):
    return bool(re.fullmatch(r"[0-9]{1,8}(?:/[1-9][0-9]{0,7}|\.[0-9]{1,8})?", text)
                and Fraction(text) == Fraction(*pair))


def score(name, role, data):
    pairs = PAIRS[name]
    values = data.get("keys", []) if role == "qa" else [e["answer"] for e in data.get("examples", [])]
    hits = [correct(v, pair) for v, pair in zip(values, pairs)]
    anchored = [all(str(n) in re.findall(r"\d+", question) for n in pair)
                for question, pair in zip(data.get("questions", []), pairs[:3])]
    return dict(keys=sum(hits), anchored=sum(anchored),
                passed=sum(hits) == 5 and (role == "qa" or sum(anchored) == 3))


def publication(topics, evidence):
    if [t["id"] for t in topics] != ["math-"+name for name in NOTES]:
        raise ai.Blocked("Unexpected curriculum order")
    for name, topic in zip(NOTES, topics):
        keys = [row[0] for row in topic["examples"]]
        assessed = [row[1] for row in topic["labs"]]+[topic["check"][1]]
        if (topic["source"] != SOURCE or len(keys) != 5 or
                not all(correct(v, pair) for v, pair in zip(keys, PAIRS[name])) or
                assessed != keys[:3] or evidence[topic["id"]] != [keys[2], "3"]):
            raise ai.Blocked("Invalid published evidence: "+name)


def run(team, live, saved, review):
    root = team.TOOLS.parent
    head = team.git(root, "rev-parse", "HEAD")
    rev = saved or head
    if (not re.fullmatch("[a-f0-9]{40}", rev) or live and saved or team.git(root, "status", "--porcelain")
            or team.git(root, "diff", "--name-only", rev, "--", "tools")):
        raise ai.Blocked("Require clean matching protocol")
    folder = team.STATE / "phase14" / rev
    def workers():
        return {role: list(map(str, team.validate(dict(worker=w, branch="feature/team-"+w,
                                                      task="Read-only curriculum draft"))))
                for role, w in ROLES.items()}
    if live:
        folder.mkdir(parents=True, exist_ok=True)
        owners = workers()
        if any(team.git(root, "diff", "--name-only", o[2], rev, "--", "src") for o in owners.values()):
            raise ai.Blocked("Stale curriculum")
        hybrid.record(folder, "owners", owners, True)
    owners = ai.strict_json((folder/"owners.json").read_bytes())
    rows = {}
    with ai.slot() if live else contextlib.nullcontext():
        for i, name in enumerate(NOTES):
            for j, role in enumerate(ROLES):
                ticket = name+"-"+role
                assignment = owners[role]+[str(folder/(ticket+".json"))]
                row = independent.once(folder, live, name, role, [SOURCE, PAIRS[name]], 1900+i*2+j,
                                       assignment, prompt(name, role), SHAPES[role], lambda data: None)
                rows[ticket] = row
                print(ticket, row["events"][0]["elapsed_ms"], ai.canonical(row.get("data", {})), flush=True)
    if (live and workers() != owners or list(folder.glob("*.pending")) or
            team.git(root, "rev-parse", "HEAD") != head or team.git(root, "status", "--porcelain")):
        raise ai.Blocked("Uncertain completion")
    scores = {k: score(*k.split("-"), r.get("data", {})) for k, r in rows.items()}
    key = ai.fingerprint([rev, owners, rows, scores])
    hybrid.record(folder, "results", dict(review=key, scores=scores), live)
    print(ai.canonical(scores), key)
    if review:
        if live or review != key:
            raise ai.Blocked("Stale review")
        resources = root/"src/main/resources"
        topics = ai.strict_json((resources/"topics/math-ratios.json").read_bytes())
        evidence = ai.strict_json((resources/"quizzes/check-sources.json").read_bytes())
        publication(topics, evidence)
        receipt = dict(head=head, review=key, published=ai.fingerprint([topics, evidence]))
        hybrid.record(folder, head, receipt, True)
        print(ai.canonical(receipt))
