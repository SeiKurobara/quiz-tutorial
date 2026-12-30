# RC.5 quiz audit

RC.4 had 414 slots: 136 lesson checks, 260 practice recalls, 15 authored
foundation questions and three LLM foundation repeats. The audit used
the material shown in Courses, the completed Practice activities and the
offline decoder. External references are not prerequisites.

| Group | Evidence and changes |
| --- | --- |
| 136 checks | Recorded a reviewed key and section for each in `quizzes/check-sources.json`. Examples, explanations, tips and topic notes qualify; the reveal itself does not. |
| 260 recalls | Require an exact worked example in the displayed lesson, including the original twelve lessons where the Reference data is separate. Require the learner to complete the linked exercises first. |
| 15 authored foundation questions | Linked each to its foundation lessons. Added missing aliases, used commands already shown as distractors and explained the alternatives. |
| 3 repeated LLM questions | Replaced with different worked-example matches from the first module. |
| New material | 136 lesson matches and one chart drawn from the same toy decoder as the lab. The resulting 551 prompts are distinct across the topic and foundation quizzes. |

Instruction changes include `??` in short Git status, the `-n` sort order
in `git shortlog`, the current-branch asterisk, Docker `--entrypoint`,
`docker ps --all`, health-check exit codes, and how to interpret Bash
variable names and pipeline statuses. The token lesson explains why an
ID is not an importance score; attention explains how to divide equal weights.

Optional module (80%), level (85%) and exam (85%) sets reuse reviewed items.
Project mastery (90%) uses the ordered inputs and outcomes of completed
projects. Counts are limited by material, so short modules can have fewer
than ten questions. These sets have separate attempt IDs. Existing saved
scores and the 80% topic threshold are retained.

`ContentIT` checks lesson scope, uniqueness, reference coverage, and rejection
of an untaught distractor and a changed key. `MainFrameIT` checks gating,
review navigation, the chart, and persistence. These checks cannot establish
the meaning of arbitrary new prose; follow the review rule in
[the authoring guide](../topic-format.md) before publishing changes.
