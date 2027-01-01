# Phase 4 · paired hybrid delivery

Run `871655ca03ca6ce39dbf809e9f1fb0b66fe5a282` used Gemma 12B, native
calls and a 4K context. Ten problems new to this evaluation were fixed
before inference. Each had three seeds (500–529). Both arms shared each
repair proposal, its reference excerpt and correction history. This is
30 paired observations, **not 60 independent repairs**. The problems
use familiar formula families and show the model relevant source lines.

| Cumulative gate | Model-written downstream | Host-generated downstream |
|---|---:|---:|
| Verified parameter repair | 19/30 | 19/30 |
| Regression example exposes original fault | 12/30 | 19/30 |
| Documentation example also correct | 11/30 | 19/30 |
| Calls needed for those gates, including shared repairs | 117 | 56 |

The host recovered eight deliveries (+26.7 percentage points) and avoided
61 model calls on the measured path. The comparison actually ran both paths,
plus ten advisory calls, for **127 calls total**. The model-only downstream
steps consumed 34.576 seconds of summed request time; this is not a measured
end-to-end speedup. Thirteen repairs passed on the first response, six after
correction. The host emitted 101 boundary cases (35 distinct problem/input
pairs across repetitions). Every hybrid delivery depends on a passing repair.

| Problem | Model deliveries | Hybrid deliveries |
|---|---:|---:|
| Font size choices | 3 | 3 |
| Offset background intensity | 2 | 3 |
| Linux owner read and write bits | 0 | 0 |
| Clamped progress | 0 | 3 |
| Track percentage with outstanding course quiz | 0 | 0 |
| Missed-question count | 0 | 0 |
| Docker image port | 0 | 1 |
| Case-sensitive running status | 3 | 3 |
| Detached Git state | 0 | 3 |
| Flashcard streak after periodic misses | 3 | 3 |

Disposition: accept 19 paired repairs for these fixtures, reject 11.
The four advisory diagnoses just repeated the supplied failures and were
rejected. Post-run replay flags these echoes. Of six explanations, font,
intensity, progress, running and detached were consistent with the fixture.
Reject the streak wording: it should refer to the total grades modulo four
under this specific miss pattern. Advisory prose never determines a pass.

The pinned RC.14.0 JAR supplies 716 reference outputs via `HybridProbe`.
Only the host interprets bounded integer parameters. The host compares
every candidate against the entire domain, detects the first changed output,
includes endpoints and both sides of defect transitions, then formats the
requested example. It checks the generated artifacts against that same
oracle. This measures conformance to known behavior, not discovery of bugs
in the reference, independent QA, or unrestricted Java development.
63.3% is below the 90% target. Keep lead review. Prioritize repair quality
on bit masks, counting and denominators before adding more inference stages.

## Offline commands

Use Java 21 and the checksum-pinned UAT `target/devlearn-1.0.0-rc.14.0.jar`.
To check one independently supplied candidate without Ollama or a saved run:

```powershell
'{"problem":"rights","parameters":{"shift":6,"mask":6}}' | python -B tools/team.py hybrid-check
```

The JSON result includes a candidate fingerprint, checked domain size,
regression witness, boundary cases and example. An incorrect parameter set
fails before generation. Use only the names and fields in `tools/hybrid.py`
`PROBLEMS`. This command cannot approve a merge or modify a learner profile.
The example was verified separately after the trial and does not change scores.

On the original checkout, replay the saved paired records without inference:

```powershell
python -B tools/team.py hybrid-results --id 871655ca03ca6ce39dbf809e9f1fb0b66fe5a282
```

The replay requires matching excerpts, profiles, paths and the local records
under the common Git directory's `devlearn-team/phase4`. It recomputes the
oracle, successful submissions, dependent receipts and generated results.
`python -B tools/team.py hybrid` is a live evaluation requiring separate
owner approval, a clean matching application revision, synchronized workers,
resource checks and a passing offline suite. Completed stages are reused on
the same revision. A new commit gives a fresh evaluation directory.
