# Phase 15 · Count activity qualification

Freeze the shared two-slider view, closed operation set, generation,
selection and scoring before supplying the four assignments. Each
assignment targets an existing lesson and supplies the labels, instruction,
starting point and a separate reference table. No network or inference.

Compare the first expression matching three exact-division examples
with the same search given up to two boundary counterexamples per output.
This deliberately probes ambiguity when examples omit remainders. It is
not a representative sample of arbitrary development work. Freeze both
selections before checking the remaining input pairs. No hidden retries.

A behavior pass requires the two text outputs to agree with the reference
on every pair through actual Swing controls on the EDT. Require all four
activities, generated tests and walkthrough to match reviewed artifacts,
lesson integration and no progress from exploration, Maven verification,
coverage gates and CI for release. Track manual changes separately from
generated artifacts. The same lead supplies the infrastructure and later
assignments; the experiment is prospective for the generator, not blinded
for its author. There is no subscription usage meter or matched premium
baseline, so neither model calls nor file counts establish quota savings.

## Results

Engine `a97fc96` preceded the assignment commit `d6c68a8`. Each activity
used counts 1–24 and 1–12: 3 examples, 97 boundary pairs and 188 withheld
pairs. A pair fails if either displayed line differs from the reference.

| Activity | Example-only errors | Of which withheld | After boundary repair |
| --- | ---: | ---: | ---: |
| Add a seat row | 0 | 0 | 0 |
| Deal whole cards | 216 | 160 | 0 |
| Compare tile counts | 216 | 160 | 0 |
| Reverse a reading rate | 216 | 160 | 0 |

Example-only passed 1/4 activities. Boundary repair passed 4/4, or
1,152/1,152 pairs including 752 withheld. The three examples always
divided evenly. One witness each replaced a constant zero with remainder
and two truncating divisions with exact ratios. The remaining five
expressions needed no repairs. Rendering, compilation and Swing probes
took 2.953 s for baseline and 2.579 s for repaired in a single run,
excluding search, full build and integration. No inference was requested.

The lead reviewed and accepted the generated registry, 16 JUnit assertions
and [walkthrough](count-activities.md) without manual edits. The lead
authored the shared controls, templates, assignments, labels, reference
calculations, lesson wiring, independent integration test and release
changes. Review also found that reciprocal feedback assumed every
denominator was a whole; the lead made it applicable to part-to-part
ratios. The first release candidate failed the integration gate: the test
tried to select another lesson from inside a lesson. One lead correction
returned to the module list between selections. The generated artifacts
and assessment criteria did not change. This is assisted delivery of four related configurations, not
four autonomous releases. The result does not qualify general unattended
delivery or demonstrate the proposed premium savings target.

## Reproduction

With JDK 21 and Python, use a clean matching checkout and the original
shared Git directory's `devlearn-team/phase15/<trial>` receipts:

```powershell
python -B tools/team.py delivery-results --id d6c68a8f6954f149d8db6620e979e70a72f3490f
```

`delivery` starts an offline trial for the current commit, staging files
only in the receipt directory. Replay regenerates both arms, compares
the selections and results, checks the three installed artifacts and
records the checkout revision. The reviewed artifact fingerprint is
`eea95da8e3d123ea02cf44f392fd02adc528b93692b477fb53a1e444ac59d99b`.
