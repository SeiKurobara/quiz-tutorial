# Phase 6 · independent repair and Java integration

## 6A: one proposal per assignment

**87/90 (96.7%)** passed the frozen hybrid protocol. This meets the 90%
point target on these bounded tasks. It does not qualify autonomous Java
authorship, deployment or merging. Keep lead review.

Trial `542ac038d4f8d965fd61842be5b47e588fa51d6c` fixed the tasks, Java
reference, prompts and one-call limit before inference. The local
Gemma 12B build used native calls at 4K. No retry, correction call,
model switch or cloud request was permitted. The 30 fixtures used three
seeds each (700–789); the same domain split was reused for each seed.
They are 30 related problems in six families, not 90 independent problems.
Rotating a quiz bank and intersecting installed exercise IDs added two
new parameter families. The others exercise previously seen formula
families on different application behavior.

The trusted RC.14.0 JAR returned 3,880 input/output pairs. The unchanged
[Phase 5 split and repair rules](repair-assistance.md) made 2,915
available to the host for fitting and withheld 965 for scoring. Prompts
included relevant Java source excerpts, a behavioral goal, a formula
and faulty parameters. The host tried the proposal, then bounded search,
then joint scale repair. All choices were saved before final scoring.
Every pass required agreement over the complete domain and host-generated
regression and example evidence. Neither the model nor the search received
withheld failures for correction.

| Verified out of 15 | Proposal only | Host only | Assisted |
|---|---:|---:|---:|
| Sampling top-K validation | 12 | 3 | 12 |
| Practice bank rotation | 12 | 0 | 15 |
| Installed exercise count | 2 | 0 | 15 |
| Linux permission glyphs | 0 | 15 | 15 |
| Learning summary average | 0 | 15 | 15 |
| Equal-logit nucleus sampling | 0 | 15 | 15 |
| Total | 26 | 48 | 87 |

The host-only control repeats its deterministic result across seeds.
Of 87 assisted successes, 16 were cases where neither control passed
alone. All three failures occurred on `topk1`. The fitted inclusive
range started at 1 instead of 2. At withheld input 1, `topK=x-1`
is zero and must be rejected. Accept 87 for this protocol and reject
three; do not fit a new rule on the withheld input.

The 90 calls took 63.297 s summed request time including 6.24 s reported
loading, 44,217 input and 1,822 output tokens. Minimum sampled free RAM
was 12.92 GiB and largest sampled resident VRAM was 7.07 GiB. These are
snapshots, not peaks. There were no additional primary or fallback calls.

## 6B: lead-reviewed Java workflow

The same batch requested three additional local drafts (800–802). These
are separate from the 90 numerical trials. Six JUnit 5 tests and defective
baseline files were committed before drafting. Lead disposition:

- `Due`: accept the inclusive, nonnegative due-day rule. Reject the source
  as submitted because it contains literal backslash-n separators.
- `Rotation`: accept validation and remainder-before-narrowing reasoning.
  Reject the same source-format defect.
- `Batch`: reject. It throws for an empty list with valid arguments and
  its index addition can overflow before modulo reduction.

No draft was executed. The lead implemented the methods independently
under `tools/evaluation/study/green`. The three classes cooperate to select
an immutable bounded study batch without modifying the input. The offline
runner used a disposable Git archive, replaced the archived application
sources with only the named lead files and the frozen test, and ran a
clean offline Maven test for each step. It checked every named Surefire
outcome and rejected skipped tests, errors or missing reports.

At `75bf3b922a8995a8f8617577a107729b7a5cd3a2`: all six assertions failed
on the baseline, all six passed after implementation, then all six failed
again after restoring the baseline. The temporary project was removed.
Rollback here means restoring the defective fixture, not reverting a
release. This verifies the integration gate, not generated code correctness.
The fixtures are outside the application source tree.

## Offline reproduction

Use the original checkout, local receipts, matching profiles, pinned UAT
JAR, Java 21 and a populated Maven cache. From the clean lead checkout:

```powershell
python -B tools/team.py independent-results --id 542ac038d4f8d965fd61842be5b47e588fa51d6c
python -B tools/team.py study-check --id 542ac038d4f8d965fd61842be5b47e588fa51d6c --reviewed 9a50613520aa42835f7e3b260970e561a4544fd0a5fc2b84e08b37f69c871b6f
```

The review fingerprint binds the inert draft set; it is not authentication.
The second command verifies the frozen test/baseline and records the result
against the current clean lead revision. Records stay under the common
Git directory's `devlearn-team/phase6` and `phase6-java` directories.

`python -B tools/team.py independent` is a **live** batch of 90 proposals
plus three drafts. It requires separate owner authorization, a passing
offline suite, synchronized clean workers and resource checks. It reuses
completed records on the same revision. An unresolved `.pending` marker
blocks another call after interruption; reconcile before any new run.
