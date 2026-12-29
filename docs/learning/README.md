# Hands-on research for DevLearn

The project-scoped OpenCode `learning-researcher` subagent uses
`ollama/gpt-oss:20b`. It is a development tool. Learners need neither Ollama
nor a connection to complete the resulting offline exercises.

## Assign a topic

With Ollama running locally, check `ollama show gpt-oss:20b` and confirm
`ollama/gpt-oss:20b` appears in OpenCode's `/models`. Ask the lead agent:

> Use learning-researcher to compare `ls -a` with `ls -A` in the GNU
> [ls manual](https://man7.org/linux/man-pages/man1/ls.1.html).
> Fetch the source, cite the section, and make a keyboard-only exercise
> where the learner can discover the difference by experimenting.

For Git, start with [git status](https://git-scm.com/docs/git-status)
and a simulated staging area. For Docker, try
[container listings](https://docs.docker.com/reference/cli/docker/container/ls/)
with one running and one stopped container.

The model runs locally. Web searches and page requests leave the machine.
For offline assignments, explicitly request offline mode and supply reference
text or point to a file under `docs/learning/`. If the model is unavailable,
report the failure rather than silently switching providers.

## Review before publishing

1. Open each citation. Confirm the tool version, flags, environment and
   answer key. Mark unsupported claims for revision.
2. Walk through the simulated state, one correct attempt and one plausible
   mistake. Verify feedback teaches the relevant difference. Reset should
   restore the same starting state.
3. Give the learner a new task without hints. Check the result rather than
   matching a single memorized string. Document limits of the simulator.
4. The lead agent records reviewed material under `docs/learning/research/`.
   A research note is not a shipped lesson. Test its answer key and simulator
   separately before including it in course JSON.
