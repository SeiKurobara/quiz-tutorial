# Phase 3 · guided local repairs, 2027-01-02

At `27c715de04e66c6f77e42d42a263d49592266238`, both strategies delivered
14/30 (46.7%). Neither met the 90% target. Retain supervised drafting.

| Cumulative gate | Baseline | Guided |
|---|---:|---:|
| Repair passed all reference inputs | 18 | 17 |
| Regression example distinguished the fault | 17 | 14 |
| Requested documentation example correct | 14 | 14 |
| Model calls | 107 | 103 |
| Duplicate rejections | 16 | 13 |
| Reported input / output tokens | 45,822 / 2,069 | 53,257 / 1,810 |
| Sum of call times, including model loading | 67.17 s | 77.92 s |
| Reported load time | 5.99 s | 21.84 s |

## What changed

Ten Phase 2 rules were reused with three matched seeds per rule
(400–429). Both arms used native calls at 4K with the same correction
budget. The host stopped each workflow at the first failed stage. The
baseline gave Gemma 12B the entire parameter set. Guided work restricted
edits to predefined fields, mirrored endpoints for singleton intervals,
included reviewed Java dependency excerpts and supplied targeted feedback.
Only the exercise-completion rule went to Qwen 9B: it alone passed that
rule among the two eligible models in the Phase 2 native 4K comparison.
The host kept the chosen model through QA and documentation.

Eight matched pairs passed both ways, six only with guidance, six only
with the baseline and ten neither way. Guidance gained level (3), exercise
completion (2) and one extra percentage-equivalence case. It lost all
three fraction-equivalence and three space-normalization cases. Neither
arm delivered rounding, numeric length or case-sensitive badge workflows.
All six badge repairs passed; the failures were in QA or documentation.
The 29 duplicate rejections show why open-ended retrying is costly.

These are repeated familiar problems, not held-out tasks. The bundled
changes cannot isolate the effect of a prompt, source excerpt or model.
Calls were grouped by model; loading costs depend on execution order.
The task-specific routing sample is too small for a production policy.
For future experiments, compare deterministic example generation against
model-written examples and use held-out tasks before changing defaults.

## Evidence and review

Across 60 workflows, 126 stage receipts recorded 210 calls. The lead
reviewed 35 successful parameter sets (eight distinct repairs). In a
temporary directory the host compiled only `tools/evaluation/RepairCheck.java`
with annotation processing disabled. The JVM received bounded integers
on stdin, never model-authored source. All 11,542 outputs agreed: 5,771
seeded-fault outputs against the host formula and 5,771 repaired outputs
against the RC.14.0 vectors. This is isolated fixed-template replay, not
an arbitrary-code sandbox or evidence of autonomous Java authorship.
Accept 28 completed workflows for these criteria only; reject 32.

On the original machine, with the pinned UAT JAR and both sets of local
receipts, inspect data without inference:

```powershell
python -B tools/team.py reliability-results --id 27c715de04e66c6f77e42d42a263d49592266238
```

After inspecting the parameters and template, repeat with `--reviewed`
and the printed fingerprint. The original reviewed fingerprint was
`97274d0ccd5f8ee6af4edfcdb370cf2432c3aebd402b9358212a52dbbeacfd1f`.
The audit reconstructs prompts and dependencies and checks submission
hashes. Paths, sources, model profiles and template must still match.
The fingerprint binds the review to data; it does not authenticate a user.
Receipts remain under the common Git directory's `devlearn-team/phase3`.

`python -B tools/team.py reliability` is a **live** batch. It requires
separate owner authorization, the audited Phase 2 history, clean synchronized
workers, the original JAR, free memory and a passing offline suite. It
resumes saved stages at the same revision. Never delete records to rerun.
