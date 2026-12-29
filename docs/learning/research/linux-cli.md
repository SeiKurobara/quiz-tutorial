# Linux CLI pilot: Find the missing project files

**Goal:** Reveal hidden entries and decide whether to include the current
and parent directories. Prerequisite: the learner can enter `ls` in the
simulator. This exercise uses GNU `ls` with no aliases.

## Guided experiment

The simulated project contains `README.md`, `src`, `.git` and `.config`.
Reset restores this fixture and clears the transcript and hints. No host
filesystem is involved. Let the learner use the keyboard for every action.

1. Enter `ls`. You see `README.md` and `src`. A teammate says the project
   contains a `.config` directory. Predict whether `ls -l` will reveal it,
   then try it. The long format adds detail but still hides dot names.
2. Try `ls -a`. Which four new names appear? Reveal `.git`, `.config`,
   `.` (current directory) and `..` (parent directory).
3. Produce a listing for your teammate that includes the project’s hidden
   entries but omits `.` and `..`. Compare the two listings.

**Hints, one at a time:** Keep the dot-prefixed project entries. Look for
“almost all.” Try changing the case of `a`.

## Answer key for step 3

| Input | Result |
| --- | --- |
| `ls -A` or `ls --almost-all` | Correct: `README.md`, `src`, `.git`, `.config`. |
| `ls -a` or `ls --all` | Two extra entries: `.` and `..`. |
| `ls` or `ls -l` | Missing `.git` and `.config`. |

Compare sets of names, preserving case. Normalize harmless input whitespace.
Do not grade display order or columns. Treat other syntax as outside this
introductory simulation rather than claiming it is invalid GNU syntax.

## Independent challenge

Switch to a new simulated directory containing `notes.txt` and `.draft`.
Without hints, predict the listing that includes **both** directory references,
then produce it. Accept `ls -a` or `ls --all`: the set is `notes.txt`, `.draft`,
`.` and `..`. For mastery, explain which two names disappear with `-A` and why.
Later, ask: “Which option lists `.draft` but leaves out the parent reference?”

## Verification

Checked against the [GNU Coreutils ls(1) manual, DESCRIPTION](https://man7.org/linux/man-pages/man1/ls.1.html)
for `-a`, `-A`, `-l` and default alphabetical sorting. The pilot draft's
filesystem-order claim was incorrect. The exercise checks membership because
sorting and terminal layout are separate from the learning objective.
