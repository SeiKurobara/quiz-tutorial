# DevLearn 1.0.0-rc.1 acceptance walkthrough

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
| Switch theme and text size, resize to 960 × 640 and browse with Alt+1…6. | All controls remain reachable, long lessons scroll, focus is visible. |
| Close and restart with the same profile. | Theme, size, completed lessons, exercises, quiz results and recent lessons persist. |
| Cancel Reset, then confirm it on the test profile. Restart. | Cancel preserves progress; confirming clears learning history but keeps appearance. |

Record the operating system, JDK, window size, action, expected and actual
result for any issue. Acceptance and promotion to `main` are separate from
automated verification.

## Scope

The simulator recognizes a limited set of commands per subject, with a
fresh fixture per lab. No live shell, network, cloud account or database is
involved. In-progress quiz answers and terminal transcripts are session-only.
The history view displays up to 50 most recent attempts. Use one instance at
a time. Screenshots are reviewed alongside component assertions; they are
not pixel-identical across themes, fonts or operating systems.
