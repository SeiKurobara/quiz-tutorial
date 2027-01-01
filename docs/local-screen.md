# DevLearn local screening · 2027-01-02

Screen revision `f9fe7e0a50dc14bd39fef5b3d598ba978bafd05e`, Java source
`48cd46f`. All 90 matched probes ran on local Ollama 0.40.26, one model
at a time. The three installed digests matched the external AgentBenchmark
snapshot. No benchmark files were changed. Use `python -B tools/team.py results
--id f9fe7e0a50dc14bd39fef5b3d598ba978bafd05e` on the originating checkout
to read the saved results. The raw artifacts remain outside Git.

| Observed | Gemma 12B | Qwen 9B | Gemma E4B |
|---|---:|---:|---:|
| Passed / 30 | 18 | 18 | 5 |
| Passed on first response | 16 | 14 | 2 |
| Responses / rejected responses | 48 / 30 | 50 / 32 | 82 / 77 |
| Median task (ms) | 929.5 | 1062.5 | 710.5 |
| First cold task (ms) | 6797 | 22875 | 6687 |
| Median warm task (ms) | 750 | 1016 | 703 |
| Sum of task times (s) | 41.562 | 56.548 | 29.684 |
| Ollama load time (s) | 5.81 | 21.67 | 6.34 |
| Decode tokens/s | 65.8 | 86.7 | 110.8 |
| Java fragment development / 4 | 1 | 1 | 0 |
| Debugging / 4 | 2 | 2 | 1 |
| Integration / 3 | 2 | 2 | 0 |
| Swing / 2 | 1 | 1 | 0 |
| QA cases / 4 | 2 | 2 | 0 |
| Counterexample / 3 | 2 | 2 | 0 |
| Lesson answer extraction / 3 | 2 | 3 | 0 |
| Documentation field extraction / 2 | 1 | 1 | 2 |
| ID lookup / 2 | 2 | 2 | 2 |
| Correction from supplied feedback / 3 | 3 | 2 | 0 |

Minimum sampled free system memory was 11.85 GiB. Largest pre-request
Ollama resident VRAM snapshot was 7.07 GiB. Neither measures peak demand.
No memory deferral occurred. These observations cover serialized short
contexts only, not concurrent inference, prolonged load or larger contexts.

## What the checks measured

The host supplied one native tool per prompt. Each model saw the same
30 problems in order, one seed per problem (100–129), no model fallback,
up to two corrections, temperature 0.2, thinking disabled, 4096 context,
512 predicted tokens. The host checked Java fragments against the installed
source ignoring whitespace outside string literals. It never ran generated
code. This is a source restoration test, not a general compiler or semantic
oracle. Both larger models returned valid alternative level calculations
on probe 0 that were scored as failures. Their six accepted Java fragments
were the same indices, so the screen provides little evidence that switching
after a semantic error will rescue a task.

QA and counterexamples ran through the installed Java answer matchers
with candidate inputs passed as data. The host also enforced boundary
requirements and compared counterexamples with deliberately faulty
matchers. A passing case need not establish broad coverage: the original
thirds probe accepted the literal key as an equivalent fraction. Content,
documentation and corrections measured constrained extraction, not
authorship, research quality or a live write outage.

Lead disposition: retain all 90 results as measurements. Accept 41 as
passing their declared probe only, reject 49 under the original protocol.
No artifact is accepted for production. E4B failed the single-call contract
71 times in 82 responses. For supervised drafts, prefer Gemma 12B; reserve
Qwen for bounded fallback and E4B for already-loaded lookups only.
No model earned autonomous merge, QA sign-off or release authority.

The external benchmark's 450 trials covered different tasks and tools.
Its 9/9 Gemma solo vs 1/9 mixed-team delivery result motivated batching;
the current screen did not measure multi-worker delivery. A future approved
trial should compare matched delivery strategies and use hidden behavioral
checks for alternative implementations after lead review. Keep the original
scores separate from any revised prompts or scoring rules.
