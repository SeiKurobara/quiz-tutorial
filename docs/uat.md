# DevLearn 1.0.0-rc.14.7 acceptance walkthrough

Use a separate test profile if you intend to try resetting progress.
From the project root in PowerShell:

```powershell
$profileDir = Join-Path $env:TEMP ("devlearn-uat-" + [guid]::NewGuid())
java "-Duser.home=$profileDir" -jar target/devlearn-1.0.0-rc.14.7.jar
```

Reuse the same `$profileDir` for the restart check. The first launch should
show zero lessons completed and no quiz average. Disconnect from the network
after downloading the artifact if testing offline.

| Step | Expected result |
| --- | --- |
| Open Mathematics on a new profile. Complete place value, both exercises and the topic quiz. | The first lesson is available immediately. With 4/4 correct the next lesson unlocks. |
| Try the [four count activities](count-activities.md). Use Tab and arrow keys. Set both counts to 5 in Ratios, then set Pages to 5 and Minutes to 2 in Unit rates. | Red to blue is 1 and red to all is 1/2. The rates are 5/2 and 2/5. Changing counts earns no credit. |
| After Percent, complete Comparing fractions. In Ordering fractions change A to 2/4 with the arrow keys. | The result reads `2/4 = 1/2 < 3/5`. Exploration alone earns no credit. |
| After Ordering fractions, choose -5 in Signed integers. Finish its checkpoint, then set Start to 2 and Change to -5 in Adding integers. | The opposite and distance are both 5. The second lesson shows five steps left ending at -3. Neither slider grants credit. |
| After Adding integers, try `6/15` then `6/9` for 6 red to 9 blue. Complete Ratios, then enter `5/2` for 15 pages in 6 minutes. | Only `6/9` earns credit in the first exercise. Unit rates accepts `5/2` as equivalent to `2.5`. |
| After division, use the sliders in Fraction size. Compare 2/4 and 1/2, then try 1/3. | The first two points coincide at 50%. The third displays ≈. Moving sliders earns no credit. |
| In the first fraction exercise try `1/0`, `4/1`, then `25%`. Restart with the same profile. | Feedback distinguishes zero denominator and reversed parts. The final response earns credit that survives restart. |
| Open Mastery → English skills. Compare Pre-A1, A2 and B1. | The report shows 32, 48 and 60 topic questions respectively, plus the required number correct. |
| Unlock Read a name badge. Try `A`, then `a` in the first exercise. In its topic quiz, try `M` for the small form. | Only `a` solves the exercise. The quiz identifies case as significant and shows `m` in the review. |
| With B2 conditions unlocked, review the alarm question after submitting. | The correct answer is `if`. The explanation compares the lesson's `unless` example. |
| Open Courses → English → Technical English. Use the arrow keys to try `1 file`, then `3 files`. Draft `Saved: 2 files` and compare. | Feedback explains the count. The model also reports one waiting file. |
| Choose Troubleshooting on a fresh profile and close. Open Business English, then return to Technical English. | Technical practice remembers the locked choice, explains its prerequisite and offers to open it. Business keeps its own selection and draft. Returning to Status labels restores the file draft. |
| With the linked English lessons unlocked, try Requirements and Code review. Select `MUST` and `at least 3` respectively. | Both choices match the guides. The review model distinguishes accepting five from rejecting six. No technical course or live system is required. |
| Choose Courses → English → Business English. Try One box, then Two boxes. Draft a request for three boxes. | Feedback explains the quantity. Compare and self-review become available after typing. Editing clears the checks. |
| On a fresh profile select the last scenario. Return to the supply desk, close and reopen. | The locked case shows the first prerequisite instead of its contents. The original draft survives. No quiz or grade changes. |
| Open Courses → English → Listen and speak. Play both voices on one number. Enter `6`, then use Transcript and enter the displayed digit. | Same number in both voices. Retry feedback, then confirmation. Without output hardware the transcript remains available. |
| Switch to Speaking, request tickets and choose Self-check. Try Pronunciation. Return to Listening and choose Next number. | Model request and sound cue match the number. Next clears the answer. No microphone prompt, grade or checkpoint. |
| On a fresh profile, open Courses → English → Practise unlocked English skills. Enter `two` for one ticket, then `one`. | Only Vocabulary is available. Enter gives a hint, then a worked example. No progress is recorded. |
| Choose Next, type `tw`, close and reopen. Show answer, then open the lesson. | The unfinished answer survives closing. The example shows `two`. The linked lesson opens. |
| Finish B1 and open Reconstruct a missed connection. Compare the order of arrival and departure. | The coach left first. The five questions include a new context using `had gone`. |
| Write a library proposal in Recommend a limited trial. Complete all B2 checkpoints. | The draft has five self-checks. The B2 review offers 25 questions. Emphasise an exceptional event unlocks. |
| In Combine records into a recommendation, draft a museum brief. Compare it with the model and check the sources. | The model acknowledges the missed ten minutes. The checklist has five items. After C1, Resolve competing readings opens. |
| In Revise a public correction, correct the cancellation headline and compare your version with the model. | The model distinguishes three delays from cancellations. After 80 checkpoints the exam samples all 21 modules. Mastery gives no spoken skill credit. |
| After A2, complete Give a project update and its exercises. Select `have finished` for the repairs question. Pass with four of five correct. | The new context uses the unfinished week rule. Make a backup plan unlocks at 80%. |
| Open Confirm a task by email. Compare a draft with the model, then change the deadline. | The model says `by Wednesday`. All five checks reset on edit. The draft earns no credit. |
| Finish A1 and open Tell a weekend story. Complete the exercises and answer `did not`, `walked`, `went`, `go`. | The topic passes, with links to past forms. The optional A1 review is not a prerequisite. |
| In Change a plan with a friend, write an email and check four details. Switch to the A1 message, then return. | Drafts and checklists stay separate. The free email earns no credit. Confirmed reset clears both drafts. |
| Open Courses → English → Try the optional starter check. Answer `four`, `down`, then Not sure for the rest. | Submission requires all eight responses. The report gives evidence for uncertain topics. The suggested next action opens How many tickets? before the locked alphabet lesson. No grade or XP is awarded. |
| Cancel a retake and restart. Open English → Show starter results. | The previous eight outcomes remain available. Reset learning progress on the disposable profile clears them. |
| Complete Words and symbols and inspect Letters and sounds. | The foundation quiz is available. Read a name badge unlocks; Join three sounds still requires its predecessor. |
| Complete the remaining Pre-A1 checkpoints and open Mastery → English skills. | Reading, vocabulary and grammar reflect graded topic attempts. The first A1 lesson opens. The eight-sample starter check never bypasses prerequisites. |
| In A1, open What does each word do? → Show sources. Complete its exercises and answer `red`, `bag`, `carries`, `carefully` in the graded topic quiz. | Cambridge and the grammar study appear offline. Who does what? unlocks after the full checkpoint. |
| At Tell a friend you are late, type a draft, compare with the model, check details and edit the text. Switch pages and return. | Editing resets checks. Navigation preserves the draft. No XP, quiz score or completion is granted for self-review. |
| Complete all 12 A1 checkpoints and open the optional A1 assessment. | A1 review draws from all three A1 modules. The guided message quiz contributes to Writing. Pronunciation, speaking and listening remain unassessed. |
| Open Courses → English → How many tickets? → Show sources offline. | CEFR, Cambridge and the spacing study appear with their links. The second topic is locked. |
| Mark complete, practise `one` and `two`, then answer `three`, `one`, `two`, `four` on the topic quiz. | Follow the arrows unlocks. Mastery → English skills shows Vocabulary 4/4 and Reading not assessed. |
| Restart, then complete adaptive practice for Number words. | The vocabulary result persists. Practice appears in Study plan without replacing graded skill results. |
| Open Dashboard → Study plan on a fresh profile. Filter by subject. | Only unlocked topics appear. Disabled practice and quiz actions explain what remains. |
| Complete a lesson and its labs, enter a graded quiz draft, then return to Study plan and pass Adaptive practice. | The daily count increases once. The graded draft is intact; no XP or checkpoint credit is awarded. |
| Pass a full topic quiz, then miss a question during practice. | The next lesson stays unlocked. The weak topic is prioritized and the next practice round starts with missed questions. |
| Reopen the profile and inspect Mastery → Study plan. | Recent scores and review dates persist. A second same-day pass does not increase the daily count or extend the interval. |
| Open Docker Visual Lab → Port conflict. Try to launch web on 8080:80, stop old and retry. | The first launch fails without creating a container. The retry succeeds. |
| In Image layers, build site:v1 and run site. Edit the page and rebuild the tag. | Images reflects the new page, but the original container retains its earlier snapshot. |
| In Networking, try `probe web cache:6379` before and after connecting both to a custom network. | Only the connected pair succeeds. Connections lists both endpoints. |
| In Sandbox, bring up Compose, `write demo-cache-1 orders`, bring it down, then up again. | `read demo-cache-1` returns orders. Repeating with `down -v` clears the note. |
| In Recovery, restore both services and Save skill. Reopen Mastery → Docker skills. | Recovery is verified once. Existing graded progress and other lab skills remain intact. |
| Open Linux Visual Lab from Linux CLI. Run `echo welcome > hello.txt`, then `chmod 000 hello.txt`. | The selected file shows no access. `cat hello.txt` fails. Undo restores read access. |
| Reopen from Linux Practice with a draft answer. Run `cat hello.txt`. | The sandbox retains the file and the graded draft survives closing the lab. |
| In Filter logs, run `grep ERROR < app.log > errors.txt`. Inspect Streams and Files. | Two matching lines remain in order. Save skill records one optional Linux skill, without graded credit. |
| In Restore service, inspect Processes, run `systemctl start web`, then `systemctl status web > status.txt`. | A child of init appears, the journal records startup and the goal completes. |
| In Incident report use Guide to load each step and run it. Reset this scenario. | The count is 2, the service is active and the worker is gone. Reset restores the initial state only for this project. |
| In Mastery → Git skills open Merge → Guide. Step once, predict C2, then C3. | C2 gives feedback without advancing. C3 shows the merge. The learner's own fork still has three commits. |
| Return to the lab, run `git merge docs` and Save skill. Reopen Mastery after restarting. | One verified skill persists; no lesson, exercise or quiz credit changes. |
| In Pull request, publish feature and use `pr open feature`. Try `pr merge` before approval. | The diff is shown. Early merge fails. After `pr approve` and `pr merge`, local main still needs syncing. |
| In Hotfix, name the draft, merge it into main and publish main. | The graph retains both histories and server main matches local main. |
| In Resolve, run `git merge docs`, pick Incoming and Abort. | The original working files return and main stays at C3. |
| Merge docs again, type `Welcome guide`, Apply, Stage and Continue. | Continue requires staging. The merge joins C3 and C1 and completes the goal. |
| In Fetch, compare Server with the local graph. Fetch, then Undo. | C3 appears locally only after fetching. Main stays at C2. Undo restores stale tracking. |
| In Pull, run `git pull --ff-only origin main`. | Main advances to C3 without a merge commit. |
| In Reconcile, Push, Fetch, Pull and Push. | The first push is rejected. Fetch shows one ahead and one behind. Pull merges both changes. The final push updates the server and completes the challenge. |
| In Git Visual Lab, open Compare and step through all four examples. | The three reset modes differ in the index and working tree. Closing Compare returns to the original simulation. |
| In Recover, run `git show HEAD@{1}` and `git reset --hard HEAD@{1}`. | C2 is restored to main. Undo restores the lost-tip state and the earlier reflog. |
| In Rescue, run `git branch rescue` and `git switch main`. | The draft stays reachable through rescue and the goal is complete. |
| In Rebase, run `git switch docs` and `git rebase -i main`. Cancel, then repeat and accept the pick. | Cancel preserves the original fork. Accepting creates a copy above main. C1 remains available for recovery. |
| In Restore, restore README.md from the index before unstaging. Then unstage and restore it again. | First the staged typo returns, then the committed text returns. |
| Open Git Essentials → Open Git Visual Lab. Select C1, then run `git merge docs`. | C1 shows the README change. C3 joins C2 and C1. HEAD moves with main; docs stays at C1. |
| Undo, redo and switch to Stage and commit. Try `git add .` and commit, then reset and stage only README.md. | Committing the draft fails the goal. Committing only the README passes with any nonempty message. Sandbox still contains C3. |
| Try Branch using the hint. Switch to Merge and type `git status; pwd`. | The branch goal requires returning to main. The unsupported command changes nothing. |
| Open the lab from a Git exercise with a draft in its input. Close with Esc. | The lab shares the course session. The draft, score and checkpoint remain intact. |
| Open the visual lab from the first LLM lesson. Compare Attention heads and KV cache. | Head outputs start at 7 and 5. With four prompt tokens and two decode steps the cache stores 96 bytes. Checking answers in these tabs never awards a checkpoint. |
| In a trace, try Play, Pause, Back, Math and Reset. Repeat with Reduce motion. | Playback stops on leaving the tab. Reduce motion disables Play with an explanation and keeps manual controls available. |
| Finish Attention by hand. Open the roadmap. | Transformer architecture and optional Inference engineering unlock together. Each new lesson includes an Explore action. |
| At 960×640 and 18 pt, open the LLM roadmap and choose Fit width. Tab into the map, then use arrows, Home and End. | Full names and status remain visible. Branches fit horizontally, focus scrolls into view and each optional review identifies its module. |
| Open a locked module with Space. Scroll its requirements. Go back and zoom, then Reset. | Back and the next prerequisite stay available. Zoom keeps the central node in view. Reset returns to the start of the horizontal tree. |
| Press Alt+9. Choose Docker and inspect recommended study. | Linux links are advisory; the first Docker lesson is available immediately. |
| Open a locked node, then follow the prerequisite link and return. | Only the unfinished prerequisite is visited. The selected module is preserved. |
| Compare List and tree views after completing a checkpoint. | Both update, including optional module reviews; the next core lesson does not require the review. |
| Open a lesson, copy an example and enter practice. Resize from a large window to 960×640. | The reading column stays centered. Instructions move above the terminal. Resizing preserves input and history. |
| At 960×640 with 18 pt text, open the first Linux lesson and enter Practice. Type `pw`, request a hint, enlarge the window and shrink it again. | The short layout hides the artwork but keeps the lesson checkpoint and practice actions. The banner returns at full height. The hint and `pw` remain; add `d` and press Enter to submit `pwd`. |
| Browse each course in light and dark mode, then open its first lesson and practice. | Green terminal, orange branches, blue containers and purple network artwork follow the selected course. |
| Hover over a locked lesson, click its disabled row, then try F1 or the header question mark. | Help identifies the first prerequisite. No action changes progress. Escape dismisses help. |
| Follow the tracker into an exercise, solve it and return. | Task counts advance; the shortcut moves to the next unfinished activity. |
| Adjust intensity and enable animated backgrounds. Enable Reduce motion, then High contrast and restart. | Motion stops, artwork disappears, saved settings persist and disabled options explain the conflict. |
| Start Large language models, choose Visual learning lab and open it in Practice. | With no Ollama service, all six offline stages work. Play stops at the prediction. |
| With default `my pet`, choose `tea`, then `cat` and Predict & draw. | The first guess gives a hint; the second earns completion. Append returns to tokenization. |
| Reset, apply `write java`, rotate embeddings, inspect the mask, then set temperature to zero. | Future cells are masked; `code` receives all the probability mass. |
| Without starting Ollama, choose Ollama experiment → Retrieval → Rank sources. | The Git passages rank ahead of Docker. Use in Compare copies a numbered prompt. Editing sources requires ranking again. |
| Optional on an idle test machine: find local models and inspect Resources. | Discovery reports eligible models, RAM and available allocation metrics. Offline activities still work if the service is stopped. |
| With installed models, rank using an embedding candidate, copy the prompt and compare two generators. | Each column shows the selected model and response. Decode rate and total duration are distinct. No XP or checkpoint is awarded. |
| Save a run, reopen the lab and select History → View saved. Clear history and reopen. | The saved prompt, settings and outputs survive reopening until cleared. Learning progress is independent. |
| Start Linux, reveal the quick check, copy `pwd` and open practice. | `pwd` reports a simulated project path. No real directory is accessed. |
| Select Next challenge, solve `pwd -P`, use Back to Courses and mark complete. | The lesson and scroll position are retained. Next stays locked until the quiz passes. |
| Before finishing practice, check Quizzes and the lesson quiz button. | The topic is unavailable until both the lesson and all linked exercises are complete. |
| Submit a blank topic quiz. Review answers, check the `pwd -L` citation and choose Review lesson. Retry with `-L`, `pwd -P` and `pwd`. | Review returns to the source. Passing unlocks the second lesson. |
| Clear the first two Linux checkpoints. Open Quizzes and start the first module assessment. | Only material from the cleared module appears. Scores are separate from topic and foundation progress. |
| Finish all first LLM lesson exercises, including the decoder, and mark the lesson complete. | The last quiz item shows probability bars for `write java`. `code` has the highest probability. |
| In Hidden files compare `ls`, `ls -a`, `ls -A`. | Only the last meets the goal. Hint helps; Reset restores lab state. |
| Search for `git add README.md` before starting Git. | The first Git checkpoint opens with requirements. Linux progress is independent. |
| Try the Docker practice selector before starting Docker. | Only exercises for its first lesson are available for Docker. |
| Complete all four Linux foundation checkpoints. Start the foundation quiz, choose `pwd`, skip the other four questions and submit. | 1 correct, 4 incorrect, 20%. Review explains the unanswered items. Retry starts blank. |
| Switch theme and text size, resize to 960 × 640 and browse with Alt+1…8. | All controls remain reachable, long lessons scroll, focus is visible. |
| Filter Reference to Linux, Text pipelines, then `uniq`. Try opening it before unlocking. | The reference remains readable. Opening a locked lesson redirects to the earliest missing checkpoint. |
| In Reference, search for `Position-wise feed-forward network`. Use a larger font and resize the window. Press Enter in search to focus results. | The full topic name wraps within the list, stays selected and needs no horizontal scrolling. |
| After unlocking `uniq`, choose Exercise 2. | `sort stock \| uniq -d` misses the goal; uppercase `-D` completes it. |
| Return to that lesson, start the project and enter `sort stock`. Try Reset and Hint twice. | Reset restores step one. The second hint shows syntax. Finish with sort, then the `-d` and `-D` pipelines in order. |
| Take the topic quiz, review and retry. | Topic history is separate from the foundation quiz used for mastery. Retry clears the answers. |
| Open Mastery, then Flashcards. Press F, 1, F, 2. | A missed card returns at the end of this session's deck. The second card counts as recalled. |
| Open Mastery → Flashcards and grade a recalled card. | The streak advances without changing graded progress. Roadmap and Badges remain available. |
| Disable reward animations and retry a passed quiz. | Static feedback appears. A repeated perfect score earns no extra XP. |
| Close and restart with the same profile. | Theme, size, completed lessons, exercises, quiz results and recent lessons persist. |
| Cancel Reset, then confirm it on the test profile. Restart. | Cancel preserves progress; confirming clears learning history but keeps appearance. |

Record the operating system, JDK, window size, action, expected and actual
result for any issue. Acceptance and promotion to `main` are separate from
automated verification.

## Scope

Mastery requires every lesson and linked exercise including projects, and a
best score of at least 80% on every topic and foundation quiz. Awards are
derived from saved progress: 10 XP per lesson, 20 per regular exercise,
100 per project, 50 per passed foundation quiz, 50 per perfect quiz,
150 per completed module and 500 per mastered course. Levels start at 1
and advance every 250 XP. Hint-free solves count per distinct exercise
and Sharpshooter requires ten answers across consecutive perfect quizzes.
Retries cannot farm XP. Old completed IDs still count; expanded totals change
the percentage. The quiz average includes topic attempts. Flashcard queues
and unfinished projects are temporary.

The 260 short-answer challenges and 18 scripted projects match the illustrated
syntax, including case, quoting and flag order. Equivalent commands can be
rejected. Only the original twelve labs model a mutable subject environment.

The simulator recognizes a limited set of commands per subject, with a
fresh fixture per lab. No live shell, network, cloud account or database is
involved. In-progress quiz answers and terminal transcripts are session-only.
The history view displays up to 50 most recent attempts. Use one instance at
a time. Screenshots are reviewed alongside component assertions; they are
not pixel-identical across themes, fonts or operating systems.
