"""Phase 7. Closed operations: only host tokens can reach rendered Java."""
import contextlib
from graphlib import TopologicalSorter

import hybrid
import independent
import local_ai as ai
import qualification as q


INTERFACES = {
    "StripFraction": ("record", "int numerator, int denominator", "StripFraction", ()),
    "compare": ("static", "StripFraction left, StripFraction right", "int", ("StripFraction",)),
    "ascending": ("static", "List<StripFraction> values", "List<StripFraction>", ("compare",)),
}
TASKS = {
    "StripFraction": ("Represent positions from zero through one inclusive. Preserve entered terms. "
                      "Reject invalid counts with IllegalArgumentException.",
                      {"denominator": ("nonzero", "positive"), "numerator": ("unit_interval", "positive"),
                       "terms": ("reduce", "preserve")}),
    "compare": ("Return a negative, zero or positive int for increasing numerical order. Exact even for "
                "near-equal fractions with maximum int terms. Do not break ties by representation.",
                {"method": ("decimal", "cross_products"), "product": ("long", "int"),
                 "direction": ("right_first", "left_first")}),
    "ascending": ("Return an immutable ascending snapshot without changing the input. Keep equivalent "
                  "fractions in encounter order. An empty list is valid.",
                  {"empty": ("empty_list", "throw"), "ties": ("deduplicate", "stable"),
                   "output": ("mutable", "immutable")}),
}
REQUIRED = {
    "StripFraction": dict(denominator="positive", numerator="unit_interval", terms="preserve"),
    "compare": dict(method="cross_products", product="long", direction="left_first"),
    "ascending": dict(empty="empty_list", ties="stable", output="immutable"),
}


def plan(interfaces):
    graph = {k: spec[3] for k, spec in interfaces.items()}
    if any(parent not in graph for deps in graph.values() for parent in deps):
        raise ValueError("Missing Java dependency")
    return tuple(TopologicalSorter(graph).static_order())


def contract(name):
    kind, params, returns, deps = INTERFACES[name]
    return dict(name=name, kind=kind, parameters=params, returns=returns,
                dependency=deps[0] if deps else "none")


def validate(name, data):
    expected = dict(contract(name), policies=REQUIRED[name])
    ai.validate_shape(data, expected)
    if data != expected:
        raise ValueError("Interface or policy mismatch for " + name)


def render(proposals):
    if set(proposals) != set(INTERFACES):
        raise ValueError("Incomplete plan")
    for name in plan(INTERFACES):
        validate(name, proposals[name])
    # Resolve trusted declarations after validation; never interpolate a submitted string.
    package = "package com.devlearn.model;\n\n"
    fraction = contract("StripFraction")
    def signature(name):
        spec = contract(name)
        return f"    public {spec['kind']} {spec['returns']} {spec['name']}({spec['parameters']})"
    return {
        "StripFraction.java": package + "/** A point on the unit strip, preserving the learner's partition. */\n"
            + f"public record {fraction['name']}({fraction['parameters']})" + """ {
    public StripFraction {
        if (denominator <= 0 || numerator < 0 || numerator > denominator)
            throw new IllegalArgumentException("Expected 0 <= numerator <= positive denominator");
    }

    @Override public String toString() {
        return numerator + "/" + denominator;
    }
}
""",
        "FractionOrder.java": package + """import java.util.List;

/** Exact order by value; keep distinct representations of equal amounts. */
public final class FractionOrder {
    private FractionOrder() {}

""" + signature("compare") + """ {
        return Long.compare((long) left.numerator() * right.denominator(),
                (long) right.numerator() * left.denominator());
    }

""" + signature("ascending") + """ {
        return values.stream().sorted(FractionOrder::compare).toList();
    }
}
""",
    }


def evaluate(state, revision, workers, live, review):
    folder = state / "phase7" / revision
    rows, accepted = {}, {}
    with ai.slot() if live else contextlib.nullcontext():
        if live:
            folder.mkdir(parents=True, exist_ok=True)
            worker = list(map(str, workers["development"]))
            hybrid.record(folder, "worker", worker, True)
        else:
            worker = ai.strict_json((folder / "worker.json").read_bytes())
        for i, name in enumerate(plan(INTERFACES)):
            goal, choices = TASKS[name]
            spec = contract(name)
            task = ("Submit metadata only, no Java code. Copy this interface exactly: " + ai.canonical(spec)
                    + ". Add policies with one string per field from " + ai.canonical(choices) + ". " + goal)
            shape = dict(spec, policies={key: "choice" for key in choices})
            row = independent.once(folder, live, name, "java", [], 900+i, worker, task, shape,
                                   lambda data: None)
            rows[name] = ai.fingerprint(row)
            try:
                validate(name, row.get("data", {}))
                accepted[name] = row["data"]
            except ValueError:
                pass
            print(name, "valid" if name in accepted else "rejected", ai.canonical(row.get("data")))
    # A failed field set is replaced as a unit by the reviewed host contract.
    resolved = {name: accepted.get(name, dict(contract(name), policies=REQUIRED[name])) for name in INTERFACES}
    sources = render(resolved)
    key = ai.fingerprint([revision, rows, resolved, sources])
    print("Review:", key, "valid:", len(accepted), "of", len(rows))
    if review:
        if live or review != key:
            raise ai.Blocked("Stale review")
        output = folder / key
        output.mkdir(exist_ok=True)
        for filename, source in sources.items():
            (output / filename).write_text(source, encoding="utf8", newline="\n")
            installed = q.TOOLS.parent / "src/main/java/com/devlearn/model" / filename
            print(filename, "matches" if installed.exists() and installed.read_text(encoding="utf8") == source
                  else "staged only")
        hybrid.record(output, "review", dict(review=key, proposals=rows, valid=list(accepted),
                                            rendered=ai.fingerprint(sources)), True)
