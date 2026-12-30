package com.devlearn.practice;

import org.junit.jupiter.api.Test;
import static com.devlearn.practice.GitSandbox.Mode.*;
import static org.assertj.core.api.Assertions.*;

class GitSandboxTest {
    @Test void indexIsASeparateSnapshotAndOnlyTheRequestedFileIsCommitted() {
        var lab = new GitSandbox(SNAPSHOT);
        assertThat(lab.run("git status")).contains("Untracked: notes.txt","Not staged: README.md");
        assertThat(lab.run("git diff")).contains("+ Project setup guide").doesNotContain("Draft");
        lab.run("git add README.md");
        lab.run("edit README.md \"Later edit\"");
        assertThat(lab.run("git diff --staged")).contains("+ Project setup guide").doesNotContain("Later");
        assertThat(lab.run("git diff")).contains("− Project setup guide", "+ Later edit");
        lab.run("git commit -m \"docs: clarify setup (v2)!\"");
        assertThat(lab.state().head().files()).containsOnlyKeys("README.md");
        assertThat(lab.run("git show HEAD")).contains("docs: clarify setup (v2)!","Parents: C0");
        assertThat(lab.state().work()).containsEntry("README.md","Later edit");
        assertThat(lab.solved()).isFalse();
        lab.run("undo");
        lab.run("undo");
        lab.run("git commit -m 'My own message'");
        assertThat(lab.solved()).isTrue();
        assertThat(lab.canRedo()).isFalse();
        lab.run("reset");
        lab.run("git add .");
        lab.run("git commit -m all");
        assertThat(lab.solved()).isFalse();
    }

    @Test void branchChallengeChecksStateRatherThanTheCommandSequence() {
        var lab = new GitSandbox(BRANCH);
        lab.run("git branch feature");
        assertThat(lab.run("git branch")).contains("* main → C0","feature → C0");
        lab.run("git switch feature");
        lab.run("git add .");
        lab.run("git commit -m 'Write instructions'");
        assertThat(lab.solved()).isFalse();
        lab.run("git switch main");
        assertThat(lab.solved()).isTrue();
        assertThat(lab.run("git log")).doesNotContain("Write instructions");
        assertThat(lab.run("git merge feature")).contains("Fast-forward");
        assertThat(lab.state().commits()).hasSize(2);
        assertThat(lab.state().refs(1)).containsExactly("feature","HEAD → main");
        assertThat(lab.run("git merge feature")).contains("Already up to date");
        assertThat(lab.solved()).isFalse();
        lab.run("undo");
        assertThat(lab.solved()).isTrue();
        lab.run("git status");
        lab.run("redo");
        assertThat(lab.state().head().id()).isOne();
    }

    @Test void mergeHasOrderedParentsAndCombinesIndependentFiles() {
        var lab = new GitSandbox(MERGE);
        var initial = lab.state();
        assertThat(lab.run("git log --oneline")).doesNotContain("C1");
        assertThat(lab.run("git show C0")).contains("Parents: none");
        lab.run("git merge docs");
        assertThat(lab.solved()).isTrue();
        assertThat(lab.state().head().parents()).containsExactly(2,1);
        assertThat(lab.run("git log")).containsSubsequence("C3","C2","C1","C0");
        assertThat(lab.run("git show")).contains("Parents: C2, C1","README.md").doesNotContain("app.txt");
        lab.run("undo");
        assertThat(lab.state()).isEqualTo(initial);
        lab.run("redo");
        assertThat(lab.solved()).isTrue();
        lab.run("reset");
        assertThat(lab.canUndo()).isFalse();
        assertThat(lab.canRedo()).isFalse();
    }

    @Test void conflictsAndUnsupportedCommandsLeaveTheRepositoryIntact() {
        var lab = new GitSandbox(SANDBOX);
        assertThat(lab.run("help")).contains("git switch");
        assertThat(lab.run("undo")).contains("Nothing");
        assertThat(lab.solved()).isFalse();
        lab.run("git switch -c topic/example");
        lab.run("edit README.md \"New content\"");
        assertThat(lab.run("git switch docs")).startsWith("Error:");
        lab.run("git add .");
        lab.run("git commit -m change");
        var before = lab.state();
        for (String cmd : new String[]{"git merge docs","git branch topic","git branch -bad","git show C98",
                "git switch missing","git add absent","git commit -m empty","git commit -m \"\"","git init",
                "git status; pwd","edit ../x data","git log | cat","git reset --hard","pwd","a".repeat(301)}) {
            assertThat(lab.run(cmd)).as(cmd).startsWith("Error:");
            assertThat(lab.state()).isSameAs(before);
        }
        assertThat(lab.run("git merge docs")).contains("Conflict in README.md");
        assertThatThrownBy(() -> before.head().files().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test void hintsAreExecutableInIsolationAndResetRestoresEachScenario() {
        for (var mode : GitSandbox.Mode.values()) {
            var lab = new GitSandbox(mode);
            var start = lab.state();
            mode.hint.lines().forEach(cmd -> assertThat(lab.run(cmd)).doesNotStartWith("Error:"));
            assertThat(lab.solved()).isEqualTo(mode != SANDBOX);
            lab.run("reset");
            assertThat(lab.state()).isEqualTo(start);
        }
    }
}
