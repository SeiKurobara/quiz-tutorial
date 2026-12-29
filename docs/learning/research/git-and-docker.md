# Git and Docker lab review

## Git: What is ready to commit?

Start with a modified, tracked README and no staged changes. Predict the
section where `git status` will report it. Compare that with the status
after `git add README.md`. Inspect the staged patch with `git diff --staged`.
Explain why the second status is different even though the file contents
have not changed. Reset restores the unstaged edit.

The [Git status description](https://git-scm.com/docs/git-status#_description)
distinguishes HEAD versus index, index versus working tree, and untracked
paths. The lab uses descriptive status sections. Two-letter codes require
short format; an edited tracked file and a newly added file have different
index codes. Do not use a single code for both cases.

## Docker: Where did the web container go?

Start with a stopped `web` container. Predict whether `docker ps` will list
it. Find it using `docker ps -a`, then start it in the next lab and compare
the normal listing. Reset restores the stopped state. Explain why finding
the image alone does not tell you whether the container is running.

The [Docker container list reference](https://docs.docker.com/reference/cli/docker/container/ls/#all)
confirms `-a` and `--all` include stopped containers. Grade the presence of
`web` and its status, not exact IDs, padding or timestamps. The simulator
uses illustrative output and has no Docker installation prerequisite.
