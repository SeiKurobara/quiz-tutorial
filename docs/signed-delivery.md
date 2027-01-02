# Phase 11 · Signed number line

**One assisted delivery, zero unattended deliveries.** RC.14.2 uses the
two reviewed model records in its lesson explorer. The deterministic host
found all four expressions in 46 ms of search. No assignments reached
Ollama. This trial gives no estimate of model performance.

## Frozen experiment

`69df4f7b9f57db81fe9aa443bdd5709411b1a006` fixed the interfaces, dependency
graph, solver, reference walk, generated Java checks and fault controls.
The graph orders `IntegerPoint` before `IntegerMove`, whose endpoint returns
an `IntegerPoint`. A complete delivery requires all methods, both files,
and agreement with the independent checks. Phase 10 search and visible
counterexamples come first. Only unresolved methods can use one local call.

| Method | Examples | Boundary | Withheld | Searches |
| --- | ---: | ---: | ---: | ---: |
| opposite | 4 | 4 | 17 | 1 |
| magnitude | 4 | 4 | 17 | 2 |
| end | 5 | 95 | 69 | 1 |
| steps | 5 | 95 | 69 | 2 |

The host corrected both magnitude and step count after seeing negative
inputs. All 388 values, including 172 withheld, agreed with reflection,
interval counting and a unit-step walk. The first file delivery still
failed: the binary solver used its zero-padded second input in both unary
methods, and the renderer rejected that variable. One lead repair in
`cf342a9` bound the absent coordinate to zero. The offline replay used
the saved routes and expressions with no changes to the reference cases.
Both installed files match the corrected renderer.

The generated checks compile both files together under Java 21 in temporary
directories. A seeded defective version returns the original point, signed
distances and a reversed change. All four method groups failed, all passed
with reviewed sources, then all failed again after rollback. This is a
controlled regression check; the seeded defects were not production bugs.

The lead supplied contracts, dependencies, reference logic, Java scaffolding,
review and integration. The lead also authored the lesson text, Swing
controls and separate JUnit and integration checks. The measured automation
covers expression selection, dependency ordering, source rendering and
oracle-based regression generation. It does not measure independent feature
design, learner outcomes or end-to-end development without supervision.

## Offline verification

Use a clean RC.14.2 checkout, JDK 21 and the shared Git directory's original
`devlearn-team/phase11/<trial>` receipts:

```powershell
python -B tools/team.py signed-results --id 69df4f7b9f57db81fe9aa443bdd5709411b1a006 --reviewed 4e546c7a6fdc9329c94e6c3e28bf4602ff31930dc5161b82f297983488a39ecf
```

The review fingerprint includes the corrected renderer, decisions, tests
and fault definitions. Verification compares installed sources and records
the three outcomes against the current commit.
