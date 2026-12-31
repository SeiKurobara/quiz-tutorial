package com.devlearn.practice;

import com.devlearn.practice.GitSandbox.Mode;
import com.devlearn.practice.GitSandbox.State;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A worked path is a demonstration, never the grading script for the learner's repository. */
public final class GitGuide {
    public static final List<Mode> SKILLS = Arrays.stream(Mode.values()).filter(m -> m!=Mode.SANDBOX).toList();
    public record Step(State before, String command, String explanation, String output, State after) {}
    private final List<Step> steps;
    private final int prediction;
    private boolean passed;

    public GitGuide(Mode mode) {
        var example = new GitSandbox(mode);
        var path = new ArrayList<Step>();
        for (String command : mode.hint.lines().toList()) {
            var before = example.state();
            String output = example.run(command);
            if (output.startsWith("Error:")) throw new IllegalStateException(output);
            path.add(new Step(before,command,explain(command),output,example.state()));
        }
        steps = List.copyOf(path);
        prediction = switch (mode) {
            case SYNC, TRANSFER -> 1;
            case HOTFIX -> 2;
            default -> steps.size()-1;
        };
    }

    public List<Step> steps() { return steps; }
    public int prediction() { return prediction; }
    public boolean passed() { return passed; }
    public boolean predict(int id) {
        boolean correct = steps.get(prediction).after().head().id()==id;
        if (correct) passed = true;
        return correct;
    }

    private static String explain(String command) {
        if (command.startsWith("edit ")) return "Replace the working file. Its contents are not staged yet.";
        if (command.startsWith("git add ")) return "Copy only this file into the index. HEAD stays on the current commit.";
        if (command.startsWith("git commit ")) return "Save the index as a new child of HEAD. Only the checked-out branch advances.";
        if (command.startsWith("git switch -c ")) return "Create a branch at HEAD and attach HEAD to it. Pending edits travel with you.";
        if (command.startsWith("git switch ")) return "Attach HEAD to the named branch at its existing tip. No commit is created.";
        if (command.startsWith("git branch ")) return "Give the detached commit a permanent branch name before switching away.";
        if (command.startsWith("git merge --continue")) return "Finish with the staged resolution. The new commit has the local and incoming tips as parents.";
        if (command.startsWith("git merge ")) return "These tips diverged. A clean merge creates a two-parent commit. A conflict pauses before HEAD moves.";
        if (command.startsWith("git push ")) return "Publish the named branch to the server. A push does not move local HEAD.";
        if (command.startsWith("git pull ")) return "Fetch the server tip and advance main to it without making a new commit. A divergent branch would stop here.";
        return switch (command) {
            case "git reflog" -> "Read previous HEAD positions. Entry 1 is the position before the reset.";
            case "git reset --hard HEAD@{1}" -> "Return to the previous tip shown in the reflog, replacing tracked files and staging.";
            case "git reset --hard C0" -> "Move main back to the root and replace its tracked files. The copied change remains on docs.";
            case "git reset --soft HEAD~1" -> "Move back one first parent. Keep both the index and working files.";
            case "git cherry-pick C2" -> "Copy the welcome edit onto docs as a new commit. The original main tip stays put.";
            case "git rebase main" -> "Replay the docs edit as a new child of main. The old commit remains visible for recovery.";
            case "git restore --staged README.md" -> "Copy the committed version into the index, leaving the working typo untouched.";
            case "git restore README.md" -> "Replace the working copy with the index version. Neither restore creates a commit.";
            case "git fetch origin" -> "Refresh origin/main from the server. Local main and HEAD do not move.";
            case "pr open feature" -> "Propose the published feature tip for main. Inspect the change before approval.";
            case "pr approve" -> "Simulate a reviewer approving these exact published tips. New pushes require a fresh review.";
            case "pr merge" -> "Fast-forward server main to the reviewed tip. Local main still needs to pull.";
            default -> throw new IllegalArgumentException("Missing guide for " + command);
        };
    }
}
