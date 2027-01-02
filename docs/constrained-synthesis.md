# Phase 8 · Constrained Java synthesis

**Result:** Gemma contributed a correct three-operation expression beyond
the frozen two-operation search. An exploratory three-operation search
later matched the combined result without inference. We have no evidence
here for preferring inference over that stronger baseline.

## Frozen comparison

Commit `fcd59d0bdeea30584218f0940782536f61e3fdf2` fixed the contracts,
examples, domains, grammar, search order, selection policy and verifier.
These are six synthetic DevLearn tasks, not production methods. The host
stores independent specifications (packing lists, iterating or counting)
but no target expression templates. The expression search sees only public
examples. The model sees the contract and those examples.

All tasks have 1 ≤ y ≤ 12. The checkpoint uses 0 ≤ x ≤ y; the rest use
0 ≤ x ≤ 48. Of 3,030 distinct task/input combinations, 51 are public and
2,979 withheld. Each method must pass its entire domain. No inference sees
withheld feedback. Selections are recorded before complete scoring.

The host tries literals 0–10, 80 and 100, variables and up to two binary
operations, keeping the first public fit. The combined policy takes the
model proposal if it parses and fits the examples; otherwise it takes the
host candidate. There is no correction or reselection after scoring.

| Task | Model | Host | Combined | Review across three seeds |
| --- | ---: | ---: | ---: | --- |
| Drill sessions | 3 | 0 | 3 | Accept `(x + y - 1) / y`; counts a partial group. |
| Checkpoint deficit | 0 | 0 | 0 | Reject cast, decimal and `Math.ceil` outside grammar. |
| Last page size | 0 | 0 | 0 | Reject conditional outside grammar; also counts pages rather than cards. |
| Circular queue | 3 | 3 | 3 | Accept `x % y`. |
| Pieces in complete wholes | 0 | 3 | 3 | Reject `x / y`, which counts wholes. Accept host `x - x % y`. |
| Interior multiples | 0 | 0 | 0 | Both selected `(x - 1) / y`; at `(0,1)` it returns −1 instead of 0. |
| Total | 6/18 | 6/18 | 9/18 | 2, 2 and 3 distinct tasks respectively. |

Gemma 12B, seeds 1000–1017, 18 calls, one attempt each, zero retries or
fallbacks. Request time 17.095 s including 6.002 s reported loading.
Minimum sampled free memory 14.09 GiB; maximum sampled resident VRAM
7.07 GiB. Every task produced identical text on all three seeds. These
are repeated observations, not 18 independent problems. The deterministic
baseline was computed once per task.

Only reviewed successful selections reach Java. A bounded parser accepts
integer leaves and approved binary operations; the host reconstructs each
expression from trusted tokens with long arithmetic. It rejects division
by zero and overflow during full-domain evaluation. The disposable Java 21
check passed **5,292 comparisons** (1,764 distinct task/input pairs across
three repetitions). This verifies bounded expressions, not arbitrary Java,
generalization beyond the stated domains, or autonomous integration.

## Exploratory depth control

After the live run, `tools/synthesis_depth.py` increased the search budget
to three operations, retaining one representative per public output vector.
The first measured search took 2.672 s across six tasks on this machine,
excluding scoring. It found `((x + (y - 1)) / y)` for sessions, matching
the combined 3/6 tasks. Public fits failed on 52 checkpoint inputs and one
input each for last page and interior multiples. Public equivalence can
hide better expressions; this is not a proof of impossibility. This control
is post hoc, not a replacement for the frozen result.

For a future independent trial, freeze an equal-depth search baseline,
include boundary combinations in public examples and use new tasks.
Repeated identical responses provide little justification for three seeds
as a production recovery policy.

## Reproduce offline

From a clean checkout with the original local receipts, Python and JDK 21:

```powershell
python -B tools/team.py synthesis-results --id fcd59d0bdeea30584218f0940782536f61e3fdf2 --reviewed 02b875d67b782ca88e166c8f4f88c5cae4d7d61e5ba0c23467182de625a1d7c3
python -B tools/synthesis_depth.py
```

Omit `--reviewed` for scoring without compilation. Receipts remain in the
shared Git directory under `devlearn-team/phase8/<trial>`. The depth
control requires no receipts. Neither command runs inference.
