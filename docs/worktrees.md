# Parallel worktrees

## Lead dispatcher (Windows, Python 3.11+, OpenCode v2 and Ollama)

Use the lead checkout. `tools/workers.json` defines five local and seven
free-cloud roles. Each key corresponds to a sibling suffix. The dispatcher
prints the absolute path, branch and output scope before starting a batch.
Local agents use the existing Ollama mutex. Cloud roles are standalone,
one-step OpenCode agents launched outside the repository with home/config
directories redirected, no tool permissions and only the supplied task.
The lead stages their text in separate `-cloud-*` worktrees. Never open
a cloud agent directly inside a worktree: Git history is shared.

Before dispatch, check `git worktree list`, `git status -sb`, `ollama ps`
and available RAM. Prepare clean branches containing current `dev`.
Never repurpose unmerged branches or overwrite pending drafts.

```powershell
python tools/team.py status
$batch = @'
[
  {"worker":"local-automation","branch":"feature/team-local-automation","task":"Draft a two-row fixture for counts zero and one."},
  {"worker":"cloud-qa","branch":"feature/team-cloud-qa","sanitized":true,"task":"Give two boundary tests for an inclusive 80 percent threshold."}
]
'@
$batch | python tools/team.py check
$batch | python tools/team.py simulate
```

`check` performs no inference. `simulate` runs **real local** tasks with
offline cloud fixtures. For live jobs use `$batch | python tools/team.py run`.
The lead must review cloud prompts before setting `sanitized`: synthetic
cases or public evidence only, no identifying metadata, private code, logs,
profiles or secrets. The pattern filter is a secondary check, not a redactor.
The dispatcher checks free pricing at launch and excludes paid fallback.
Rate limits defer work (exit 2). Respect the retry window. Retry a failed
assignment once with a narrower task, then reroute locally or escalate.
One batch at a time, one local inference and up to three free workers.

Run `python tools/team.py status` for branch health and the latest 24 jobs.
Each job records its base commit, status, model and available token counts
under the common Git directory's `devlearn-team/`. The lead reviews the
inert `.txt` draft there or in the worker's ignored `target/agent-drafts/`.
Use `python tools/team.py accept --id <job-id>` or `reject --id <job-id>`
to record a decision. This never applies changes. Check the current branch
and diff against the recorded base before manually integrating. If interrupted,
inspect any stale `running` entry before redispatching. End each release with
a short handoff (commit, checks, blockers, pending jobs, usage) in a fresh
session. Use `python -B tools/test_team.py` for offline routing checks.

From the primary checkout, fetch and verify `dev` first. To create a missing
worker use `git worktree add -b feature/<task> ../quiz-tutorial-local-code dev`.
Use the suffixes in `AGENTS.md` for the other roles. For an existing clean
worker with completed and integrated work use `git -C ../quiz-tutorial-local-code
switch -c feature/<next-task> dev`. Do not reuse a branch checked out elsewhere.

From the lead checkout in PowerShell:

```powershell
.\tools\local-task.ps1 -Role qa -Task 'Review boundary cases for a 10-token context' -DryRun
.\tools\local-task.ps1 -Role qa -Task 'Review boundary cases for a 10-token context'
```

The dispatcher sends only the supplied task and role instructions to the
local Ollama API. It writes an inert review draft under the assigned
worktree's ignored `target/agent-drafts`. Review before `clean` removes
drafts. It never applies patches, uploads files or invokes generated commands.

### Resumable local drafting

Queue only independent assignments on a prepared worker branch. Example:

```powershell
.\tools\local-queue.ps1 -Role content -Branch feature/llm-teaching-audit -Task 'Draft a two-vector calculation with worked answers.'
.\tools\local-queue.ps1 -Run
.\tools\local-queue.ps1
```

`-Run` processes a snapshot of pending work. Run it again after interruption
or a low-memory deferral. The queue keeps job metadata and inert draft copies
in `devlearn-drafts` under the common Git directory, outside Maven `target`.
Each job has two attempts; failures are isolated. A completed draft stops at
`review` and is never applied. Review actual text against primary sources and
recompute examples before assigning dependent work. See [the baseline
review](llm-validation.md). After integrating reviewed edits run
`.\mvnw.cmd -B -ntp clean verify`; reports are under `target`.

The Windows dispatcher checks available system RAM and loaded models
inside the inference lock. This is a conservative heuristic, not a VRAM
measurement. Check `ollama ps` and free memory before launching a batch.
Independent PowerShell processes can submit tasks; a named mutex serializes
model requests. Drafts are not commits. The lead or an explicitly scoped
worker applies verified material in its assigned tree and tests it.

Inspect `git diff dev...<branch>` and the worker status. Integrate focused
commits into the lead branch, resolve overlap there and verify the combined
build. Use fast-forward promotion where possible. Do not run parallel Git
operations on shared refs. Use `git worktree remove <path>` only after
confirming all work is integrated and the user wants the checkout retired.
Never force removal. Each checkout has its own Maven `target` but shares
the Git object store and normally the Maven dependency cache.

Roadmap: LLM is the fourth subject. Future English (CEFR A1–C2) and
Mathematics branches each need their own entry point and progression;
do not make one subject's mastery a prerequisite for another.
