# Expanded UAT review notes

Local GPT-OSS generated subject outlines and project briefs. Treat model
output as drafts. Corrections applied during pack authoring and review:

- GNU [uniq](https://man7.org/linux/man-pages/man1/uniq.1.html) compares
  adjacent rows. Sorting changes order. In the stock fixture only `apple 2`
  repeats. `-d` shows one copy and `-D` both. An empty result is not an error.
- [Bash](https://man7.org/linux/man-pages/man1/bash.1.html) uses the
  rightmost nonzero pipeline status with pipefail. A failing final stage
  alone does not distinguish the settings. Use `false | true`.
- [find](https://man7.org/linux/man-pages/man1/find.1.html) counts completed
  24-hour periods for `-mtime`; exactly seven days fails `-7`.
- [Git reflog](https://git-scm.com/docs/git-reflog) defaults to HEAD;
  fetching does not necessarily move HEAD. Recover by branching at the
  observed commit rather than assuming a previous entry is safe to reset to.
- [Compose up](https://docs.docker.com/reference/cli/docker/compose/up/)
  runs detached with `-d`. Read output separately via logs. A running
  process is not evidence of a passing health check.
- Docker network `Containers` is a map of attached endpoints in the
  [engine types](https://github.com/moby/moby/blob/v26.1.0/api/types/types.go).

The catalog test checks that each published practice key is illustrated
and accepted, and that projects reject out-of-order completion. It cannot
prove real command semantics. GNU web pages were intermittently unavailable
during review; Linux manual mirrors were used for cross-checks. This release
does not claim exhaustive execution of all examples on real systems.
