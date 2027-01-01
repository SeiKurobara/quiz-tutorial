# Phase 5 · deterministic repair assistance

Run `879f4ae64930a92ef701a734f5a8e2aa240a4360`. **70/90 verified live
deliveries (77.8%)** with bounded search; 20/90 without it. Qwen recovered
none of the 17 unresolved cases. Keep supervised integration. The later
81/90 offline result is exploratory and does not qualify the 90% target.

## Live protocol

Thirty new fixtures in six familiar families, three seeds each (600–689).
These are 90 paired observations, not 270 independent jobs. The host
compiled a fixed Java 21 probe against the SHA-256 pinned RC.14.0 UAT JAR.
All state was synthetic. Each task included a reviewed source excerpt,
parameter shape, behavior and seeded defect. The model proposed data only.

For each finite domain the host sorted interior inputs by the SHA-256 of
the canonical `[fixture name, input]` and reserved `floor(domain size / 4)`
of them. Endpoints stayed public. All seeds used the same split. Of 3,257
reference points, 2,450 were available for corrections and 807 withheld.
All seeded faults failed a public case. The host saved selections before
scoring. A hidden failure could not trigger another attempt. A pass required
every reference output plus a verified regression witness, boundary cases
and a documentation example generated as in [Phase 4](hybrid.md).

| Arm | Passed | Unresolved | Failed withheld checks | Model responses required |
|---|---:|---:|---:|---:|
| A · Gemma 12B with bounded corrections | 20 | 67 | 3 | 194 |
| B · A plus deterministic repair | 70 | 17 | 3 | 194 |
| C · B plus selective Qwen 9B | 70 | 17 | 3 | 231 |
| Host only, starting at seeded fault | 18 | 72 | 0 | 0 |

The host-only result repeats six successful fixtures three times. A, B
and C reused the same primary receipts. B and C shared search results.
The full run made **231** local calls, not the sum of the table. At 2.16
responses per trial for B and 2.57 for C, both exceed the ≤2 target.
No failed candidate earned a pass. The check is behavioral; it does not
measure truthfulness of natural-language claims or autonomous Java editing.

| Verified / 15 | A | B and C | Host only |
|---|---:|---:|---:|
| Question key cardinality | 12 | 12 | 0 |
| Linux permission bits | 2 | 15 | 15 |
| Flashcard recall counts | 6 | 15 | 3 |
| Quiz rounding | 0 | 13 | 0 |
| Clamped progress | 0 | 15 | 0 |
| Course completion percentage | 0 | 0 | 0 |

Search used a bounded one-field neighborhood of rejected proposals and
the seeded fault, plus joint shift/mask enumeration for permissions.
Within a ticket it skipped known candidates. It tried 11,887 candidate
sets in 107.27 ms of live search time and recovered 50/67 unresolved
primary tickets. Changed fields: bias 22, subtraction 15, both permission
fields 7, mask alone 3, shift alone 3. The three withheld failures were
all `key2`: three options cannot support five distinct correct answers.
All 15 course cases and two rounded quiz cases remained unresolved.

| Telemetry | Gemma | Qwen fallback |
|---|---:|---:|
| Sum of request times, seconds | 128.727 | 62.626 |
| Reported loading, seconds | 6.59 | 24.58 |
| Input / output tokens | 98,614 / 4,188 | 30,202 / 2,539 |
| Repeated rejected submissions stopped | 56 | 16 |
| Minimum sampled free RAM, GiB | 12.68 | 12.94 |
| Maximum sampled resident VRAM, GiB | 7.07 | 7.07 |

Calls were serialized, primary batch first, then one switch. Samples are
not peak memory measurements. The 72 repeats were detected on receipt;
they still consumed calls. No change to default model routing is implied.

## Separate retrospective experiment

After inspecting the live failures, the host added a joint arithmetic
helper for scale tasks that exhausted the original search. For each
positive divisor through 64 it intersects integer bias ranges consistent
with the public observations, keeping the original factor. This handles
coupled numerator and denominator errors. It uses no withheld feedback
to select a candidate, but its **design** was informed by these results.

| Saved proposals available | Verified | Withheld failures | Unresolved |
|---|---:|---:|---:|
| None | 42 | 6 | 42 |
| First Gemma response only | 81 | 9 | 0 |
| All Gemma responses | 81 | 9 | 0 |

The last two had identical pass/fail outcomes. All three seeds of `key2`,
`course1` and `course4` failed final validation. Matching the public
examples does not identify a unique implementation. The first-response
simulation reuses saved responses; it does not establish live latency or
one-call reliability. A fresh evaluation should pre-register the new
helper, compare one proposal against bounded retries and include unfamiliar
families. Retain independent final checks and lead review.

## Reproduction

On the originating machine, with the original JAR, source excerpts,
profiles and common Git directory `devlearn-team/phase5` records:

```powershell
python -B tools/team.py assist-results --id 879f4ae64930a92ef701a734f5a8e2aa240a4360
python -B tools/team.py assist-replay --id 879f4ae64930a92ef701a734f5a8e2aa240a4360
```

Both commands run offline. The first recomputes the selections, validates
the receipt chain and scores, and reports search time for that execution.
The second also runs the post-hoc comparisons. Neither modifies live results.
`python -B tools/team.py assist` is a live batch requiring new owner approval,
passing offline tests, matching application sources, clean worktrees and
resource checks. Completed records are reused on the same revision.
