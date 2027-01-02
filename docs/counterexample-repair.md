# Phase 9 · Counterexample-guided repair

**Eight of ten synthetic tasks passed.** Boundary feedback recovered one
host solution. Gemma supplied a different solution on its first response.
Model corrections added no successes to the combined delivery. This small
trial does not qualify unattended integration or meet a 90% target.

## Frozen protocol

Trial `72edfe2832bdcb70cc9367bcc71bb6acef91e2e7` fixed ten new contracts,
independent specifications and the repair policy. For each task the domain
is 0 ≤ x ≤ 36 and 1 ≤ y ≤ 12. Eight examples are public. The 163 additional
boundary inputs cover the ends of the range and neighborhoods of half,
one, two and three times y. The remaining 273 inputs are withheld. Across
tasks that is 4,440 cases, including 2,730 withheld. Selection precedes
hidden scoring; any mismatch rejects the entire implementation.

The host searches the Phase 8 three-operation grammar, keeping the first
expression per public output vector. After a boundary failure it adds the
first witness and searches again, at most twice. No public fit ends search.
Gemma 12B gets the contract and examples, then at most two corrections:
the previous canonical expression and first public or boundary mismatch,
or a grammar reminder for an invalid or missing expression. A repeated
canonical candidate stops repair. Missing expressions share an empty
identity; repeated missing submissions are not evidence of duplicate text.
One response per stage; no transport retries, model switching or fallback.

Both arms run independently for comparison. The combined policy prefers
the final host candidate if it passes visible checks, otherwise the final
model candidate if it passes them. A hidden miss cannot trigger reselection.

## Results and review

| Task | Host first → final | Gemma first → final | Calls | Selected and reviewed |
| --- | --- | --- | ---: | --- |
| Padding | pass → pass | fail → pass | 3 | Host: `(y - x % y) % y`. Model recovered on second correction. |
| Next milestone | pass → pass | pass → pass | 1 | Host: `x + (y - x % y)` advances even at an exact milestone. |
| Nearest grid point | fail → fail | fail → fail | 2 | Reject. No host fit; repeated upward rounding gives 8 instead of 4 at (5,4). |
| Reverse queue | pass → pass | fail → fail | 3 | Host: `y - (1 + x % y)`. Model missed (1,2), then hit two length limits. |
| Display window | fail → fail | pass → pass | 1 | Model: `max(0,min(y,x-y))`. Host used both repairs and still failed (1,1). |
| Drill bonus | pass → pass | pass → pass | 1 | Host: `x + 2 * (x / y)`. |
| Rounded percentage | fail → fail | fail → fail | 3 | Reject. No host fit; model missed a tie, then rounded 1/3 to 34%. |
| Overdue days | pass → pass | pass → pass | 1 | Host: `min(7,x-min(x,y))`. |
| Complete-group pairs | pass → pass | fail → fail | 2 | Host: `(x / y) * (y / 2)`. Both model responses hit length limits. |
| Mark spacing | fail → pass | fail → fail | 3 | Host: `min(x,y + x % y)` after (0,1). Model missed (4,4), hit a length limit, then used an unsupported conditional. |
| **Total** | **6 → 7** | **4 → 5** | **20** | **8/10** |

All eight selected expressions passed every hidden input. The reviewed
Java 21 replay reconstructed only these expressions from approved tokens
and passed 3,552 comparisons. The model's unique contribution was within
the host grammar: the host selected spurious public fits before exhausting
its two repairs. This is a result about search order and budget, not about
what a deterministic implementation could express.

## Cost and routing

Host search took 13.187 s. Local calls took 58.451 s including 5.963 s
reported loading. The first ten responses across tasks took 20.500 s;
ten corrections took 37.951 s. Five of twenty responses ended at the
length limit. Minimum sampled free RAM was 11.10 GiB; maximum sampled
resident VRAM was 7.07 GiB. No cloud calls. Seeds were 1200 + 3 × task
index + attempt (both zero-based, in the table order).

**Exploratory routing replay:** the host left only nearest grid, display
window and rounded percentage unresolved on visible checks. Reusing just
their initial responses yields the same 8/10 with 3 instead of 20 calls.
Those three recorded requests were warm (2.078 s total); this is not a
measured cold-start run or a guarantee of future savings. A future trial
should test host-first routing prospectively, with stronger selection of
counterexamples and new tasks.

## Offline reproduction

Use the trial checkout or its documentation-only successor, with the
original local receipts and JDK 21. Omit `--reviewed` to skip compilation.

```powershell
python -B tools/team.py counterexample-results --id 72edfe2832bdcb70cc9367bcc71bb6acef91e2e7 --reviewed 2e3d8d4813b59e17c335858fe8dee4a81926f7e25cb4746ad41ee9f8b86003ed
```

The shared Git directory holds `devlearn-team/phase9/<trial>/` with
per-call receipts, timing, frozen selection, results and verification.
To audit the routing replay, read the host's last `(candidate, error)`
in `selection.json`. Only where the candidate is absent or the error is
present, count one request and use the initial model score (third flag
in `results.json`); elsewhere use the final host score (second flag).
No hidden outcome decides which arm runs.
