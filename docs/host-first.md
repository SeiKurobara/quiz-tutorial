# Phase 10 · Host-first selective inference

**18/20 new bounded arithmetic tasks passed, meeting the preset 90% target.**
The host solved 16; four local calls added two. No selected solution failed
on withheld inputs. This small synthetic benchmark does not establish a
90% success rate for general Java work or qualify unattended integration.

## Protocol

Trial `eee043232ca9bdfa67c68ddd2bc2732d784c3c11` froze the target, 20
contracts, independent oracles, partitions, search, routing and scoring.
Each task has 656 inputs (x from 0 to 40, y from 1 to 16): 9 examples,
217 boundary probes and 430 withheld cases. That is 13,120 cases across
tasks, including 8,600 withheld. A single mismatch fails the entire task.

The host tries up to three operations with one representative per example
output vector. The rounded-division operation applies to a nonnegative
quantity (negative input clamped to zero) and a positive literal or y.
It uses quotient and remainder for half-up rounding. The renderer expands
it to checked integer operations; the rounding oracle uses decimal arithmetic.
The host keeps the first visible fit, then tests the boundary. Each of at
most two repairs adds up to three failing examples: largest absolute error
(undefined first), then points farthest from the selected set by Manhattan
distance. A search without a fit ends that arm.

The dispatcher records all host traces and routes before inference. Only
unresolved tasks receive a single Gemma 12B response, with the original
examples and any added witnesses. The model uses the existing Phase 8
integer grammar, without a rounding helper. No retries, fallback or cloud
calls. Selections are recorded before scoring the withheld partition.
Only reviewed successful expressions are rebuilt with host Java tokens.

## Outcomes

| Stage | Passed | Evidence |
| --- | ---: | --- |
| Initial host | 15/20 | Mean, tenths, remaining, centres, quarter, trim, gap, shift, bookend, streak, overflow, duos, split, stride and refund |
| Host after repairs | 16/20 | Thirds recovered on the third search |
| Host plus selective inference | 18/20 | Distance and sheets recovered |

All 16 host solutions were accepted after checking their contracts and
full-domain results. For thirds, the host rounds the nonnegative count
of full shares before the final item, divided by three. This counts the
complete triples in the largest share, including the empty-input case.

| Routed task | Seed | Request | Review |
| --- | ---: | ---: | --- |
| Distance to nearest multiple | 1413 | 734 ms | Accept `min(x % y, y - (x % y))`. |
| Break minutes | 1414 | 8,453 ms | Reject: response hit the length limit. Initial host candidate gave −2 instead of 0 at (0,1). |
| Bouncing cursor | 1416 | 1,719 ms | Reject: comparisons outside the integer expression grammar. |
| Label sheets | 1417 | 844 ms | Accept `(x + 2*y - 1) / (2*y)` including zero labels. |

Host search took 20.500 s. The four warm requests took 11.750 s including
0.012 s reported loading. Minimum sampled free RAM was 9.66 GiB; maximum
sampled resident VRAM was 7.07 GiB. These component times exclude independent
verification. Routing skipped 16 of 20 possible first calls. There was no
all-model run on these tasks, so no model-only accuracy or speedup estimate.
Reviewed Java 21 replay passed **11,808 comparisons**, 656 per selection.

### Exploratory offline control

After qualification, running Phase 9's `counterexamples.host` against the
same examples and boundaries solved 10/20, before and after its repairs.
Phase 10's host added tenths, remaining, centres, quarter, thirds and refund.
The comparison changes multiple factors (rounding, constants, search order
and witness selection); it does not isolate their individual effects.

## Replay

With the original receipts, JDK 21 and a clean checkout of the trial or
its documentation successor, run:

```powershell
python -B tools/team.py host-first-results --id eee043232ca9bdfa67c68ddd2bc2732d784c3c11 --reviewed bc593ae86bce06075b47b828a4be955e404d73888ed67eca3a170966e21bbab8
```

Omit `--reviewed` to replay without compilation. Receipts reside in the
shared Git directory under `devlearn-team/phase10/<trial>/`. The offline
control can be repeated from `tools` without receipts or inference:

```python
import counterexamples as old
import selective_tasks as tasks

domains = {name: tasks.partition(name) for name in tasks.TASKS}
traces = {name: old.host(p, b) for name, (p, b, _) in domains.items()}
for stage in (0, -1):
    print(sum(old.s.score(traces[name][stage][0], p+b+h)
              for name, (p, b, h) in domains.items()))
```
