# Phase 12 · Offline Java repair

**15 of 16 seeded scenarios repaired (93.75%) after a runner correction.**
The probes detected all 16, including the unrepaired case. All 16 original
failure signatures returned on rollback. No production file was patched
by the experiment, and no inference was needed. These were controlled
faults in copies of RC.14.2 classes, not newly discovered application bugs.

## Protocol and interventions

`d2f639e` froze the diagnostic groups, Java probes, edit vocabulary,
search order and two-step budget before the fixture commit `4179752`.
An ambiguous reflection anchor matched twice, so injection stopped before
scoring. `e79cd90` narrowed the anchor to the intended return statement.
The first full run then stopped during D01: an edit changed a local
`int` to `long`, so a failed compilation blocked its entire batch.
`d010233` added compiler-error isolation by bisection and a regression
test. This required lead intervention. The same 16 fixtures were rerun
with the same edit choices and behavioral tests. No candidate was fixed
by hand. The completed run took 159.656 seconds and evaluated 291 candidate
variants, excluding clean, final and rollback checks. Offline replay took
149.531 seconds and reproduced the result fingerprint.

The runner creates independent namespaced copies in temporary directories.
The host sees the broken sources and failing test group, not the injection
instructions or clean source during search. A lead-defined group map
localizes the relevant constructor or method. The host tries up to 96
distinct token edits per step, first preferring a passing result and
otherwise a change exposing a different recognized failure. It takes at
most two steps and records choices before checking the additional inputs.
It never uses a withheld failure for another repair.

Probes run on the Swing event dispatch thread without screenshots. They
check range rejection, signed movement by unit steps, exact fraction
comparisons on a common grid, overflow, collection behavior and text
updates driven by actual sliders. Signed points and moves, and small
fraction pairs, are split into visible and withheld input partitions.
The ordering probe repeats the same tie pattern with a different positive
denominator for the zero-valued fraction.
The additional inputs share oracle code with the search checks; these
are not independent real-world defects or an estimate for arbitrary Java.

## Review of candidates

| Cases | Pass | Review |
| --- | ---: | --- |
| A01–A04 | 4/4 | Correct displacement, opposite, step count and magnitude. A01 adds the operands in reverse order, equivalent within the control bounds. |
| B01–B03 | 3/3 | Restore valid endpoint and constructor limits. B02 rejects `change <= -7`, equivalent to `< -6` for integers. |
| C01–C03 | 2/3 | Restore the denominator operand and widen before multiplication. C03 detected reversed ascending output; the vocabulary cannot remove a method call. Reject C03. |
| D01–D03 | 3/3 | Restore the change slider and direction. D03 uses `< 2` for singular wording after excluding zero, equivalent for positive counts. |
| E01–E03 | 3/3 | Two edits across two files each. E02 uses `< 1` for zero steps, equivalent for nonnegative counts. |

Eleven solutions matched the original source, four were equivalent
alternatives and one remained unresolved. The search made no model calls
and had no paid or cloud fallback. The lead supplied the probes, mutation
fixtures, localization map, runner fixes and review. Do not use this score
to authorize unattended merges.

## Phase 11 control (excluded from the score)

The control reconstructs the unary binding failure condition, not the
archived Python process. The binary solver uses a padded `y` in opposite
and magnitude. The host specializes only arguments constant across the
declared input domain, using coordinates without expected results. Both
unary expressions become independent of `y`; the two Java records then
pass the original 388 generated checks.

## Reproduction

With JDK 21.0.2, Python 3.12.6 and a clean matching checkout, use the original local
receipts from the shared Git directory under `devlearn-team/phase12/`:

```powershell
python -B tools/team.py repair-lab-results --id d010233f6c0e0c104b6162aee0527aaa478e5bc3
```

`repair-lab` runs a fresh offline experiment for the checked-out revision.
`repair-lab-results` recomputes and compares the recorded choices,
candidate-outcome hashes, patches, final scores and rollback signatures.
Compiler diagnostics are included in hashes; use the original toolchain
for exact replay. The completed result fingerprint is
`01d0cb127a8dd61e2a610642e3dc31c865b291b3cd16f0aee030202f2bda26f4`.
