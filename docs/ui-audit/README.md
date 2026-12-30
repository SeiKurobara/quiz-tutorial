# DevLearn RC.9 UI audit

91 Windows Swing captures from `be9aff4`, using temporary new and completed profiles.
These are baseline images, including Games before removal. Completion and scores
are test fixtures. The optional Ollama tab was opened without querying models.

**RC.10 follow-up:** [Retrieval](rc10/lab-retrieval.png) →
[Compare](rc10/lab-comparison.png) → [History](rc10/lab-history.png).
These three additional screenshots use offline ranking and simulated model replies.

**RC.11.1 Git Visual Lab:** [Practice entry](rc11-1/lesson.practice.png) ·
[Fork](rc11-1/git-fork.png) · [Merge](rc11-1/git-merge.png) ·
[Branch challenge](rc11-1/git-challenge.png) · [Files](rc11-1/git-files.png) ·
[Command guide](rc11-1/git-commands.png). Captured at 18 pt from a 960 × 640
application window. The compact graph fits the initial four-commit merge.

## Start here

| Page | 1366 × 768, dark, 16 pt | Other states |
| --- | --- | --- |
| Dashboard | [First visit](01-dashboard/overview.png) | [All lessons complete](01-dashboard/completed.png) |
| Courses | [Library](02-courses/overview.png) | [Linux](02-courses/linux.png), [Git](02-courses/git.png), [Docker](02-courses/docker.png), [LLM](02-courses/llm.png), [reader](02-courses/lesson.png), [examples](02-courses/examples.png), [self-check](02-courses/self-check.png) |
| Roadmap | [Modules](03-roadmap/overview.png) | [Lessons](03-roadmap/docker-lessons.png), [list](03-roadmap/list.png), [fit](03-roadmap/llm-fit.png), [completed](03-roadmap/completed.png) |
| Practice | [Terminal](04-practice/overview.png) | [Error](04-practice/error.png), [hint](04-practice/hint.png), [reward](04-practice/solved.png), [project](04-practice/project.png) |
| Quizzes | [Locked](05-quizzes/overview.png) | [Available](05-quizzes/unlocked.png), [chart](05-quizzes/chart.png), [result](05-quizzes/result.png), [review](05-quizzes/review.png), [evidence](05-quizzes/evidence.png) |
| Progress | [Empty](06-progress/overview.png) | [Complete](06-progress/completed.png) |
| Reference | [Browse](07-reference/overview.png) | [Filtered](07-reference/filtered.png), [no results](07-reference/no-results.png) |
| Mastery | [Overview](08-mastery/overview.png) | [Flashcards](08-mastery/flashcards.png), [badges](08-mastery/earned.png), [Command Match](08-mastery/command-match.png) |
| Settings | [Appearance](09-settings/overview.png) | [High contrast](09-settings/high-contrast.png) |

Browse [the decoder stages, experiment tabs and ten traces](10-visual-labs/),
[dialogs](11-dialogs-and-feedback/), and the nine pages at
[960 × 640, light, 18 pt](12-responsive-layouts/light-960x640-18/) and
[1920 × 1080, dark, 14 pt](12-responsive-layouts/dark-1920x1080-14/).
The sizes are representative combinations, not a full theme × size matrix.

## Findings in priority order

1. **Reference labels are cut off.** [At 18 pt](12-responsive-layouts/light-960x640-18/reference.png),
   long names such as Autoregressive generation require horizontal scrolling.
   Wrap entries and let the learner resize the divider.
2. **Fit hides module identity.** [Two nodes read “16”](03-roadmap/llm-fit.png)
   and the diagram gives no names. Show the focused module's title and status
   in the unused space below the graph, with a legend for review nodes.
3. **Small windows leave little room for the task.** In the [lesson](12-responsive-layouts/light-960x640-18/lesson.png)
   the explanation starts at the bottom edge. In [Practice](12-responsive-layouts/light-960x640-18/terminal.png)
   both instructions and terminal scroll. Collapse the decorative banner at short heights.
4. **Dialog actions drop below the fold.** In the [locked preview](11-dialogs-and-feedback/locked-lesson.png),
   pin Back and the primary prerequisite action outside the scrolling list.
5. **Some labels describe the wrong state.** The [dashboard](01-dashboard/completed.png)
   shortcut hint ends at Alt+8 despite Roadmap at Alt+9. The
   [Ollama tab](10-visual-labs/tab-1.png) inherits “Prediction correct!” from
   the decoder. Keep prediction feedback inside the decoder.
