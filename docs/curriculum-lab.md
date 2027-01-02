# Phase 14 · Ratios and unit rates

**Both drafts needed review.** All ten example answers and all ten blind
QA answers were numerically correct. Only two of six questions went into
RC.14.3 verbatim. Correct keys alone would have missed a context error.

## Protocol

`979ecf06aeae56c441b6ac9c0efc6bc1698caf16` fixed the two objectives,
input pairs, prompts, scoring and publication checks. The lead reviewed
[OpenStax §5.6](https://openstax.org/books/prealgebra-2e/pages/5-6-ratios-and-rate)
and [WWC recommendation 4](https://ies.ed.gov/ncee/wwc/PracticeGuide/15)
and provided original notes and numbers. See [Mathematics](mathematics.md)
for the rationale. The model did not research or verify the sources.

Local content and QA workers used separate requests to the same pinned
Gemma 12B, with no draft or expected keys supplied to QA. These are blind
checks, not independent models. Python `Fraction` was the exact reference.
The frozen draft test checks five values and the presence of the two given
numbers in each of three prompts. It does not establish that labels,
reasoning, direction or units are correct. Both drafts passed that test.

| Submission | Review |
| --- | --- |
| Ratios lesson | Accept all answers, opening sentence and questions 1 and 3. Reject question 2: it switched to pages and minutes. Expand the bare calculations into equal groups. |
| Ratios QA | Accept all five keys, including the reversed pair. |
| Rates lesson | Accept all answers and four worked explanations. Rewrite all three questions to specify pages per minute. Replace example 4 with a halving strategy so the matching clue does not print the answer. |
| Rates QA | Accept all five keys, including the fractional rates. |

The shared prompt named both settings, a possible source of confusion.
Future trials should give only the active labels. The lead wrote the
stories, instructional steps, hints, feedback, edits and resource wiring.
The app derives a fourth question from an unused worked example. Java
regressions now check topic labels, unit direction, exact grading and the
two new prerequisite edges. Those checks were added after scoring.

Four distinct local requests took 33.797 seconds in total including cold
load. The memory gate paused before request three. The lead confirmed two
server calls and two saved replies, trimmed only this trial's runner
working set and archived the unsent seed marker. Resume reused both
receipts. Minimum sampled free RAM at dispatch was 5.19 GiB. No inference
retries, fallback or network models were used.

## Offline replay

Use the shared Git directory's `devlearn-team/phase14/<trial>` receipts
and a clean RC.14.3 checkout. The review binds drafts and scores. Replay
checks the ordered answers, lesson URLs, exercise keys and evidence indices
and records the published resource fingerprint against the checkout.

```powershell
python -B tools/team.py curriculum-results --id 979ecf06aeae56c441b6ac9c0efc6bc1698caf16 --reviewed 45f2d51e1f7b616d8e5d864afccc687fbd365d2112f478f373df7d8f732ca181
```
