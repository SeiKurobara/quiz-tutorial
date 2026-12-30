# Parallel worktrees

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
