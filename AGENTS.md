# DevLearn development

Use `git worktree list` and `git status -sb` before assigning work. Preserve
uncommitted changes and existing learner profiles. The original checkout is
for `uat`; develop in sibling directories on distinct task branches from
`dev`. Never promote `main` without explicit user approval.

| Sibling suffix | Owner | Model | Typical scope |
| --- | --- | --- | --- |
| `-lead` | lead | session model | architecture, integration, verification |
| `-local-code` | code | `qwen2.5-coder:14b` | isolated Java components |
| `-local-content` | content | `gpt-oss:20b` | research, examples and lesson drafts |
| `-local-qa` | qa | `qwen2.5-coder:7b` | boundary cases and regression tests |
| `-local-ui` | ui | `qwen3:8b` | accessible layouts and feedback |

Never use `qwen3-coder:30b`. Prefer local work in small batches. Run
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
Check screenshots and CI before promoting the tested commit from `dev`
to `uat`. See [worktree operations](docs/worktrees.md).
