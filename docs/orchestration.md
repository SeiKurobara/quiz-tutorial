# Supervised local development

`tools/team.py` is the lead entry point. The orchestrator is separate
from the optional learner-facing experiment panel. Local requests use
`127.0.0.1:11434/api/chat`, no proxy or redirects. Model outputs are inert
data. Neither local nor cloud workers can invoke Git, a shell or a build.
See [worktree setup and cloud restrictions](worktrees.md).

For routine work start with [Phase 16: local subagents](delegation.md).
Use `delegate-check` to preview scope, `delegate` for one local draft and
`usage` for the review and context report.

## Before dispatch

Use a clean lead task branch from `dev` and current worker branches. Check
`git worktree list`, `git status -sb`, `ollama ps`, free RAM and
`python -B tools/team.py status`. Repeat status after the batch.
`check` validates job and repository scope without inference. `replay`
exercises offline staging using placeholders. `simulate` retains its
legacy behavior: live local tasks and offline cloud fixtures.

Prefer deterministic checks and one small draft. `run` expects the existing
JSON array on stdin, one job per worker. No model or endpoint overrides.
`local-code` accepts `capability` of `development`, `debugging` or
`integration`. QA defaults to one case; set `caseCount` (1–8) explicitly.
Optional `oracle` checks booleans against committed `MathAnswer` or
`EnglishAnswer` using `javac -proc:none` and a fixed Java probe. No model
output becomes executable. Matching current behavior does not prove the
expected specification. For example, pipe the following into `check`
before an authorized `run`:

```json
[{"worker":"local-qa","branch":"feature/team-local-qa","task":"Cover a correct percentage and a zero denominator.","caseCount":2,"oracle":{"subject":"math","key":"1/2"}}]
```

The host rejects incomplete replies, multiple calls, incorrect tools,
field types, counts and duplicate inputs. For general drafts it checks
shape only; lead review is mandatory. Only the approved task and reviewed
handoff excerpts are sent, not arbitrary file contents. Include relevant
source excerpts and expected behavior in the task. A byte heuristic reserves
context space; split large jobs. `--tokens` changes the output reserve
within the context budget. The Windows mutex serializes requests across
processes. No model is pulled or explicitly unloaded.

## Tracked local handoffs

Use the following shape on stdin with `python -B tools/team.py plan`.
This creates a durable assignment list without inference:

```json
{
  "ticket": "MATH-42",
  "owner": "local-code",
  "scope": ["src/main/java/com/devlearn/model/MathAnswer.java", "src/test/java/com/devlearn/curriculum/MathematicsTest.java"],
  "task": "For the supplied bug, propose the smallest fix. Include the exact failing input, expected and actual behavior in this task before dispatch.",
  "regression": "MathematicsTest#newFailingCase"
}
```

Use real test names. `regression` is optional for features; supply it
for a bug requiring red/green evidence. `docs: true` appends a documentation
draft. The queue is an ordered owner → local QA → optional docs chain,
deduplicated by worker. It cannot contain cycles. Do not create a repair
workflow for an already green task.

1. `advance --id MATH-42` issues at most one live local assignment.
   Repeat while a draft awaits review to inspect its state without
   redispatch. `inspect --id MATH-42` reads the stored task without inference.
2. Review the referenced job's draft and run `accept --id <job-id>` or
   `reject --id <job-id>`. Acceptance checks the job base and both artifact
   hashes. Keep the worker draft until reviewed. Acceptance never applies code.
3. Repeat `advance` for dependent proposals. Handoffs include the task,
   source revision, prior receipt IDs, hashes and bounded draft excerpts.
   QA here proposes regression cases. Host verification follows integration.
4. At `awaiting-integration`, the lead integrates reviewed material and
   commits on the same clean lead branch. `verify --id MATH-42` checks
   the exact changed-file allowlist, runs offline Python tests and builds a
   disposable archive of the approved commit. With `regression`, the
   nominated test must first fail against the original production sources
   with the new tests. The final Maven run must pass with both Surefire
   and Failsafe evidence and JaCoCo output. The receipt includes revision,
   report hashes, files and observed test counts. Rechecking `inspect` on
   a changed checkout shows stale evidence. This is a local verification
   gate; CI and release promotion remain lead responsibilities.
5. If interrupted, inspect existing records before retrying. An ambiguous
   execution stops. Resolve any uncertain state before `repair --id MATH-42`.
   This explicit action starts a new cycle with the last error and scope;
   two cycles maximum. A memory deferral before inference may be advanced
   again when capacity is available. Existing tickets are never overwritten.

All commands above use `python -B tools/team.py` as their prefix. The common
Git directory holds `devlearn-team/workflows.db`, JSON receipts, drafts and
evaluation data. Old standalone job files remain readable. `local-queue.ps1`
is for independent legacy drafts only. On interruption it stops rather
than silently issuing duplicate work.

## Policy and evaluation

`tools/config/local.json` records pinned digests, quantization, conservative
RAM floors, benchmark totals, role mapping, candidate order and prompts.
`tools/workers.json` supplies narrow instructions. The initial RAM floors
are operating policy, not measured peak memory. A changed build is ineligible
until reviewed and pinned. Add future approved models by profile and route,
review the allowlist, run offline tests, then qualify on a fresh commit.
Never grant inference rights by importing a benchmark snapshot. The
pre-upgrade configuration and dispatcher are retained in Git at `48cd46f`;
roll back the tools together on a reviewed branch, preserving job records.

The default budget is 8 responses per phase, 2 corrections per candidate,
one transient retry and one local fallback. A repeated rejected submission
is suppressed. There is no automatic network escalation. Job events record
model digest, request fingerprint, token counts, loading and generation
durations in nanoseconds, errors, elapsed milliseconds and fallback index.

`python -B -m unittest discover -s tools` uses no live inference. Only with
explicit authorization, `screen` runs the full matched evaluation on a
clean commit, grouped by model. It persists each result atomically; a rerun
on the same revision reuses recorded tasks. `results --id <full-commit>`
reads them offline. See [screen findings and limitations](local-screen.md).

The separate [Phase 2 behavioral evaluation](local-qualification.md) uses
`qualification-results --id <full-commit>` for offline audit. `qualify`
is a live 270-trial batch requiring separate owner authorization.
See [Phase 3](local-reliability.md) for the separate 60-workflow comparison,
offline audit and lead-reviewed Java replay.
The [Phase 4 comparison](hybrid.md) adds an offline `hybrid-check`
command for generating regression cases and documentation from a verified
candidate. `hybrid` is a live comparison requiring new owner authorization.
The [Phase 5 report](repair-assistance.md) compares bounded repair search,
selective fallback and a no-model control on withheld Java inputs. `assist`
requires separate owner authorization; `assist-results` and `assist-replay`
are offline.

[Phase 6](independent-qualification.md) tests one-response repair on new
fixtures and lead-written Java integration in a disposable Maven project.
`independent` is a live batch requiring separate owner authorization.
`independent-results` and `study-check` run without inference.

[Phase 7](structured-java.md) compares three structured proposals with
fixed Java policies. `structured` requires separate live authorization.
`structured-results` replays local records offline.

[Phase 8](constrained-synthesis.md) tests expression synthesis against an
independent finite-domain specification. `synthesis` is a separately
authorized live batch. `synthesis-results` and `synthesis_depth.py` are offline.

[Phase 9](counterexample-repair.md) compares boundary-guided repairs on
ten new tasks. `counterexamples` requires separate live authorization.
`counterexample-results` replays the saved experiment without inference.

[Phase 10](host-first.md) tests selective inference prospectively.
`host-first` is a live batch requiring separate authorization.
`host-first-results` replays the frozen routes and decisions offline.

[Phase 11](signed-delivery.md) applies that policy to the two signed-line
model files. `signed` requires live authorization; `signed-results` is offline.

[Phase 12](repair-lab.md) checks bounded repairs against seeded faults in
disposable copies of the Java models and Swing controls. `repair-lab` and
`repair-lab-results` both run offline.

[Phase 13](cooperation.md) compares a direct developer with a staged
developer and a specialist pair. `cooperate` requires live authorization;
`cooperate-results` checks the saved handoffs offline.

[Phase 14](curriculum-lab.md) compares original lesson drafts with blind
answer checks and the published topics. `curriculum` requires separate
live authorization; `curriculum-results` replays offline.

[Phase 15](delivery.md) evaluates four count activities through the
actual Swing controls. `delivery` and `delivery-results` are offline.
