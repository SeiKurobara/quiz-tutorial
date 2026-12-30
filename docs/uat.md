# DevLearn 1.0.0-rc.2 acceptance walkthrough

Use a separate test profile if you intend to try resetting progress.
From the project root in PowerShell:

```powershell
$profileDir = Join-Path $env:TEMP ("devlearn-uat-" + [guid]::NewGuid())
java "-Duser.home=$profileDir" -jar target/devlearn.jar
```

Reuse the same `$profileDir` for the restart check. The first launch should
show zero lessons completed and no quiz average. Disconnect from the network
after downloading the artifact if testing offline.

| Step | Expected result |
| --- | --- |
| Start Linux, reveal the quick check, copy `pwd` and open practice. | `pwd` reports a simulated project path. No real directory is accessed. |
| Return to Courses, mark complete and open the next lesson. | The first lesson is complete; the second is the resume target. |
| In Hidden files compare `ls`, `ls -a`, `ls -A`. | Only the last meets the goal. Hint helps; Reset restores lab state. |
| Search for `git add README.md`, open practice, stage the README and try `git status`. | The simulated file is staged. Your actual Git repository is untouched. |
| Open Docker lab 4, compare `docker ps` before and after `docker start web`. | The existing container appears after starting. |
| Start Linux quiz, choose `pwd`, skip the other four questions and submit. | 1 correct, 4 incorrect, 20%. Review explains the unanswered items. Retry starts blank. |
| Switch theme and text size, resize to 960 × 640 and browse with Alt+1…8. | All controls remain reachable, long lessons scroll, focus is visible. |
| In Reference search `uniq`, open its lesson and choose Exercise 2. | `sort stock \| uniq -d` misses the goal; uppercase `-D` completes it. |
| Return to that lesson, start the project and enter `sort stock`. Try Reset and Hint twice. | Reset restores step one. The second hint shows syntax. Finish with sort, then the `-d` and `-D` pipelines in order. |
| Take the topic quiz, review and retry. | Topic history is separate from the foundation quiz used for mastery. Retry clears the answers. |
| Open Mastery, then Flashcards. Press F, 1, F, 2. | A missed card returns at the end of this session's deck. The second card counts as recalled. |
| Search for `git reflog` and `docker compose logs`. | The lessons include projects for rescuing a draft and launching a stack. |
| Close and restart with the same profile. | Theme, size, completed lessons, exercises, quiz results and recent lessons persist. |
| Cancel Reset, then confirm it on the test profile. Restart. | Cancel preserves progress; confirming clears learning history but keeps appearance. |

Record the operating system, JDK, window size, action, expected and actual
result for any issue. Acceptance and promotion to `main` are separate from
automated verification.

## Scope

Mastery requires every lesson and linked exercise including projects, and a
best foundation quiz score of at least 80%. Awards are derived from saved
progress: 10 XP per lesson, 20 per exercise and 50 per passed foundation quiz.
Retries cannot farm XP. Old completed IDs still count; expanded totals change
the percentage. The quiz average includes topic attempts. Flashcard queues
and unfinished projects are temporary.

The 228 recall challenges and 12 scripted projects match the illustrated
syntax, including case, quoting and flag order. Equivalent commands can be
rejected. Only the original twelve labs model a mutable subject environment.

The simulator recognizes a limited set of commands per subject, with a
fresh fixture per lab. No live shell, network, cloud account or database is
involved. In-progress quiz answers and terminal transcripts are session-only.
The history view displays up to 50 most recent attempts. Use one instance at
a time. Screenshots are reviewed alongside component assertions; they are
not pixel-identical across themes, fonts or operating systems.
