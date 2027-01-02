# DevLearn development

Use `git worktree list` and `git status -sb` before assigning work. Preserve
uncommitted changes and existing learner profiles. The original checkout is
for `uat`; develop in sibling directories on distinct task branches from
`dev`. Never promote `main` without explicit user approval.

Keep the premium session as lead for planning, review, decisions and
integration. Default to local Ollama subagents for useful, bounded
drafting, extraction, documentation and review before editing. Use
`python -B tools/team.py delegate --kind docs --context docs/uat.md:1-13`
with a short task on stdin; see [delegation](docs/delegation.md).
Send the smallest relevant tracked ranges directly to the worker rather
than reading them into premium context first. Prefer deterministic checks
for exact answers. Skip delegation when verification would cost more
than the task. Review once, record `accept` or `reject`, and use
`python -B tools/team.py usage` for compact local accounting.

| Sibling suffix | Owner | Model | Typical scope |
| --- | --- | --- | --- |
| `-lead` | lead | session model | architecture, integration, verification |
| `-local-code` | code | Gemma 12B, Qwen 9B fallback | scoped Java drafts |
| `-local-content` | content | Gemma 12B | research, examples and lesson drafts |
| `-local-qa` | qa | Gemma 12B | boundary cases and regression proposals |
| `-local-ui` | ui | Gemma 12B, Qwen 9B fallback | accessible layouts and feedback |
| `-local-automation` | automation | warm lookup candidate | fixture field extraction |
| `-cloud-{review,research,editor,qa,validation,build,docs}` | lead-staged drafts | local by default, see `tools/config/local.json` | independent checks and drafts |

Use deterministic checks first. The [local screen](docs/local-screen.md)
qualifies no model for unattended integration. E4B is warm lookup only.
Use `check` or `replay` for offline work; `simulate` still runs local inference.
Run `python -B -m unittest discover -s tools` before live qualification.
The 90-trial `screen` is explicit, never automatic. No additional live
evaluation batches without owner authorization.

Exclude both `qwen3:30b` and `qwen3-coder:30b`. Use `python tools/team.py status`
before and after batches. All 12 roles default to local Ollama; a worktree
name does not authorize network inference. Use the current lead dispatcher
only. See `docs/worktrees.md` for the three reviewed free routes. The
owner permits sanitized jobs on these routes despite unverified upstream
terms only while the repository-local authorization is current. Never
launch cloud workers inside this project: child sessions inherit project
instructions. Use only sanitized synthetic tasks or public evidence with
no identifying metadata. No paid failover. Review every result and record
acceptance or rejection. Prefer local work in small batches. Run
`tools/local-task.ps1 -Role code -Task '...'` from the lead checkout to
route a self-contained draft into a worker directory. Explicitly assign
each agent its absolute directory, files and branch. Keep file ownership
disjoint. Read-only research agents return notes. Check available memory
and `ollama ps` before scheduling. Serialize local inference when GPU
headroom is unknown; overlap it with lead work and independent builds.
Do not unload models owned by another session.

Review drafts as untrusted text. Never execute model responses. Verify
citations, answers, old profile compatibility and simulator isolation.
Only the lead integrates reviewed commits. Keep Java 21 Swing offline by
default, I/O off the EDT and simulations in memory. Use a temporary profile
for testing. Run `./mvnw -B -ntp clean verify` with a desktop or Xvfb.
Preserve existing screenshots and disable captures and visual review unless
explicitly requested. Check CI before promoting the tested commit from `dev`
to `uat`. See [worktree operations](docs/worktrees.md).
