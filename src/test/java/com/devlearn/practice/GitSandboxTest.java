package com.devlearn.practice;

import org.junit.jupiter.api.Test;
import static com.devlearn.practice.GitSandbox.Mode.*;
import static org.assertj.core.api.Assertions.*;

class GitSandboxTest {
    @Test void workedExamplesAreIndependentAndPredictionsUseActualGraphResults() {
        int[] tips = {3,1,0,3,2,0,2,3,3,2,4,2,3,5,3,4};
        for (var mode : GitSandbox.Mode.values()) {
            var guide = new GitGuide(mode);
            var example = new GitSandbox(mode);
            for (var step : guide.steps()) {
                assertThat(step.explanation()).isNotBlank();
                assertThat(example.state()).isEqualTo(step.before());
                assertThat(example.run(step.command())).isEqualTo(step.output());
                assertThat(example.state()).isEqualTo(step.after());
            }
            assertThat(example.solved()).isEqualTo(mode!=SANDBOX);
            assertThat(guide.predict(-1)).isFalse();
            assertThat(guide.passed()).isFalse();
            assertThat(guide.predict(tips[mode.ordinal()])).as(mode.name()).isTrue();
            assertThat(guide.passed()).isTrue();
        }
    }

    @Test void requestRequiresPublishedWorkAndApprovalOfExactTips() {
        var lab = new GitSandbox(REVIEW);
        for (var invalid : new String[]{"pr open feature","pr approve","pr merge","pr open main"})
            assertThat(lab.run(invalid)).startsWith("Error:");
        REVIEW.hint.lines().limit(6).forEach(lab::run);
        assertThat(lab.run("pr merge")).startsWith("Error:");
        assertThat(lab.run("pr approve")).contains("APPROVED","Quick start");
        lab.run("edit guide.txt Changed");
        lab.run("git add .");
        lab.run("git commit -m changed");
        lab.run("git push");
        assertThat(lab.run("pr merge")).contains("tips changed");
        lab.run("pr open feature");
        lab.run("pr approve");
        lab.run("peer team.txt update");
        assertThat(lab.run("pr merge")).contains("tips changed");
        assertThat(lab.run("pr open feature")).startsWith("Error:");
        assertThat(lab.solved()).isFalse();
    }

    @Test void serverMergeNeedsLocalSyncAndSupportsDifferentValidWorkflows() {
        var lab = new GitSandbox(REVIEW);
        for (var cmd : new String[]{"git branch feature","git switch feature","edit guide.txt 'Quick start'",
                "git add .","git commit -m Different","git push","git switch main","pr open feature","pr approve","pr merge"})
            assertThat(lab.run(cmd)).as(cmd).doesNotStartWith("Error:");
        assertThat(lab.state().remote().server()).containsEntry("main",3);
        assertThat(lab.state().remote().tracking()).containsEntry("main",2);
        assertThat(lab.solved()).isFalse();
        lab.run("undo");
        assertThat(lab.state().remote().review().phase()).isEqualTo(GitRemote.Phase.APPROVED);
        lab.run("redo");
        lab.run("git fetch");
        lab.run("git merge origin/main");
        assertThat(lab.solved()).isTrue();
        var rescue = new GitSandbox(HOTFIX);
        rescue.run("git switch main");
        rescue.run("git merge C3");
        rescue.run("git push");
        assertThat(rescue.solved()).isFalse();
        rescue.run("git branch hotfix C3");
        assertThat(rescue.solved()).isTrue();
    }

    @Test void fetchChangesOnlyTrackingAndPushChecksTheActualServer() {
        var lab = new GitSandbox(FETCH);
        var start = lab.state();
        assertThat(lab.run("git show C3")).startsWith("Error:");
        assertThat(lab.run("git branch -r")).contains("origin/main → C2");
        assertThat(lab.run("git push")).contains("rejected");
        assertThat(lab.state()).isSameAs(start);
        lab.run("edit draft.txt Draft");
        assertThat(lab.run("git fetch")).contains("ahead 0 · behind 1");
        assertThat(lab.state().work()).containsEntry("draft.txt","Draft").doesNotContainKey("team.txt");
        assertThat(lab.state().head()).isEqualTo(start.head());
        assertThat(lab.run("git show origin/main")).contains("Team update");
        lab.run("undo");
        assertThat(lab.run("git show C3")).startsWith("Error:");
        lab.run("redo");
        assertThat(lab.state().refs(3)).containsExactly("origin/main");
    }

    @Test void divergedBranchesCanMergeOrRebaseBeforePublishing() {
        for (String integrate : new String[]{"git merge origin/main","git rebase origin/main"}) {
            var lab = new GitSandbox(SYNC);
            assertThat(lab.run("git pull --ff-only")).contains("refused");
            assertThat(lab.state().status()).contains("ahead 1 · behind 1");
            assertThat(lab.run("git push origin main")).contains("rejected");
            lab.run(integrate);
            assertThat(lab.solved()).isFalse();
            lab.run("git push");
            assertThat(lab.solved()).isTrue();
            assertThat(lab.state().status()).contains("ahead 0 · behind 0");
            lab.run("undo");
            assertThat(lab.state().remote().server()).containsEntry("main",3);
        }
    }

    @Test void publishingAnotherBranchDoesNotFetchUnseenPeerUpdates() {
        var lab = new GitSandbox(SANDBOX);
        lab.run("peer team.txt \"First update\"");
        lab.run("peer team.txt \"Second update\"");
        lab.run("git push origin docs");
        assertThat(lab.state().remote().tracking()).containsEntry("docs",1).containsEntry("main",2);
        assertThat(lab.state().remote().unfetched()).containsExactlyInAnyOrder(3,4);
        lab.run("git pull");
        assertThat(lab.state().work()).containsEntry("team.txt","Second update");
        for (var bad : new String[]{"git push --force","git fetch https://example.org","git pull origin absent",
                "git branch origin/new","git push origin missing","peer ../test hi","git merge origin/unknown"})
            assertThat(lab.run(bad)).as(bad).startsWith("Error:");
    }

    @Test void conflictsBlockUnsafeActionsAndRequireExplicitStaging() {
        var lab = new GitSandbox(CONFLICT);
        lab.run("git merge docs");
        var pending = lab.state();
        assertThat(pending.work().get("README.md")).contains("<<<<<<< HEAD","Welcome","Project setup guide");
        for (var bad : new String[]{"git add .","git merge --continue","git commit -m early","git switch docs",
                "git merge docs","git push","git reset --hard","git checkout --ours missing","edit extra.txt Test"}) {
            assertThat(lab.run(bad)).as(bad).startsWith("Error:");
            assertThat(lab.state()).isSameAs(pending);
        }
        lab.run("git checkout --ours README.md");
        assertThat(lab.state().work()).containsEntry("README.md","Welcome");
        lab.run("git checkout --theirs README.md");
        lab.run("git add .");
        lab.run("git commit -m resolved");
        assertThat(lab.state().head().parents()).containsExactly(3,1);
        assertThat(lab.state().work()).containsEntry("README.md","Project setup guide");
        assertThat(lab.solved()).isFalse();
        lab.run("undo");
        assertThat(lab.state().pending().unresolved()).isEmpty();
        lab.run("git merge --abort");
        assertThat(lab.state()).isEqualTo(new GitSandbox(CONFLICT).state());
    }

    @Test void pullKeepsCleanChangesStagedWhileResolvingMultipleFiles() {
        var lab = new GitSandbox(SANDBOX);
        for (String command : new String[]{"edit app.txt local","edit README.md local","git add .","git commit -m Local",
                "peer app.txt other","peer README.md other","peer team.txt Team","git pull"}) lab.run(command);
        assertThat(lab.state().pending().unresolved()).containsExactlyInAnyOrder("app.txt","README.md");
        assertThat(lab.state().index()).containsEntry("team.txt","Team");
        lab.run("git checkout --ours app.txt");
        lab.run("git add app.txt");
        assertThat(lab.run("git merge --continue")).startsWith("Error:");
        lab.run("git checkout --theirs README.md");
        lab.run("git add README.md");
        lab.run("git merge --continue");
        assertThat(lab.state().head().parents()).containsExactly(3,6);
        assertThat(lab.state().work()).containsEntry("app.txt","local").containsEntry("README.md","other").containsEntry("team.txt","Team");
    }

    @Test void interactiveRebaseCanCancelReorderAndDropIndependentChanges() {
        var lab = new GitSandbox(REBASE);
        lab.run("git switch docs");
        lab.run("edit notes.txt Notes");
        lab.run("git add .");
        lab.run("git commit -m Notes");
        var before = lab.state();
        assertThat(lab.run("git rebase -i main", plan -> null)).contains("cancelled");
        assertThat(lab.state()).isSameAs(before);
        assertThat(lab.run("git rebase -i main", plan -> java.util.List.of(plan.getFirst(),plan.getFirst())))
                .contains("Invalid replay plan");
        assertThat(lab.state()).isSameAs(before);
        lab.run("git rebase -i main", java.util.List::reversed);
        assertThat(lab.state().commits().get(4).message()).isEqualTo("Notes");
        assertThat(lab.state().head().message()).isEqualTo("Document setup");
        assertThat(lab.state().work()).containsKeys("README.md","notes.txt","app.txt");
        lab.run("undo");
        lab.run("git rebase -i main", plan -> java.util.List.of(plan.getFirst()));
        assertThat(lab.state().work()).doesNotContainKey("notes.txt");
        assertThat(lab.solved()).isTrue();
    }

    @Test void resetModesSeparateHeadIndexAndWorkingFilesAndKeepUntrackedFiles() {
        for (String flag : new String[]{"--soft","--mixed","--hard"}) {
            var lab = new GitSandbox(SANDBOX);
            lab.run("edit README.md Draft");
            lab.run("edit extra.txt Personal");
            lab.run("git reset " + flag + " HEAD~");
            var s = lab.state();
            assertThat(s.head().id()).isZero();
            assertThat(s.index().containsKey("app.txt")).isEqualTo(flag.equals("--soft"));
            assertThat(s.work().containsKey("app.txt")).isEqualTo(!flag.equals("--hard"));
            assertThat(s.work()).containsEntry("README.md",flag.equals("--hard") ? "Project" : "Draft")
                    .containsEntry("extra.txt","Personal");
            assertThat(s.reflog()).containsExactly(0,2);
            assertThat(lab.run("git show HEAD@{1}")).contains("Add welcome screen");
            lab.run("undo");
            assertThat(lab.state().reflog()).containsExactly(2);
            lab.run("redo");
            assertThat(lab.state()).isEqualTo(s);
        }
    }

    @Test void restoreWorksInBothDirectionsAndUnstagesANewFile() {
        var lab = new GitSandbox(RESTORE);
        lab.run("git restore README.md");
        assertThat(lab.state().work()).containsEntry("README.md","Staged typo");
        lab.run("git restore --staged README.md");
        assertThat(lab.solved()).isFalse();
        lab.run("git restore README.md");
        assertThat(lab.solved()).isTrue();
        lab.run("edit new.txt new");
        lab.run("git add .");
        lab.run("git restore --staged new.txt");
        assertThat(lab.run("git status")).contains("Untracked: new.txt");
        assertThat(lab.run("git restore new.txt")).startsWith("Error:");
    }

    @Test void detachedCommitsAreRecoverableWithoutMovingExistingBranches() {
        var lab = new GitSandbox(SANDBOX);
        var refs = lab.state().branches();
        lab.run("git switch --detach docs");
        lab.run("edit notes.txt saved");
        lab.run("git add .");
        lab.run("git commit -m 'Draft notes'");
        assertThat(lab.state().branches()).isEqualTo(refs);
        assertThat(lab.state().refs(3)).containsExactly("HEAD detached");
        assertThat(lab.run("git branch")).contains("detached at C3");
        lab.run("git switch main");
        assertThat(lab.state().reachable()).doesNotContain(3);
        assertThat(lab.run("git reflog")).contains("HEAD@{1}  C3");
        lab.run("git branch saved HEAD@{1}");
        assertThat(lab.state().reachable()).contains(3);
        lab.run("git switch saved");
        assertThat(lab.state().work()).containsEntry("notes.txt","saved");
        assertThat(lab.state().detached()).isFalse();
    }

    @Test void revertAppliesOnlyTheInverseAndDeletionIsVisibleInDiff() {
        var lab = new GitSandbox(SANDBOX);
        lab.run("git cherry-pick docs");
        assertThat(lab.state().head().parents()).containsExactly(2);
        assertThat(lab.state().head().message()).isEqualTo("Document setup");
        lab.run("git revert C2");
        assertThat(lab.state().head().parents()).containsExactly(3);
        assertThat(lab.state().work()).containsOnlyKeys("README.md").containsEntry("README.md","Project setup guide");
        assertThat(lab.run("git show HEAD")).contains("− Welcome","Revert").doesNotContain("+ null");
        lab.run("git reset --soft HEAD~1");
        assertThat(lab.run("git diff --staged")).contains("− Welcome");
        assertThat(lab.run("git status")).contains("Staged: app.txt");
        lab.run("git reset --mixed HEAD");
        assertThat(lab.run("git diff")).contains("− Welcome");
        lab.run("git restore app.txt");
        assertThat(lab.state().work()).containsEntry("app.txt","Welcome");
    }

    @Test void linearRebaseReplaysOldestFirstAndUndoRestoresOriginalIds() {
        var lab = new GitSandbox(REBASE);
        lab.run("git switch docs");
        lab.run("edit notes.txt More");
        lab.run("git add .");
        lab.run("git commit -m More");
        var fork = lab.state();
        assertThat(lab.run("git rebase main")).containsSubsequence("C1 →","C4","C3 →","C5");
        assertThat(lab.state().head().parents()).containsExactly(4);
        assertThat(lab.state().commits().get(4).parents()).containsExactly(2);
        assertThat(lab.state().work()).containsKeys("notes.txt","README.md","app.txt");
        assertThat(lab.state().reachable()).doesNotContain(1,3);
        assertThat(lab.run("git rebase main")).contains("up to date");
        lab.run("undo");
        assertThat(lab.state()).isEqualTo(fork);
    }

    @Test void aLateConflictRollsBackEveryReplayedCommitAndReflogEntry() {
        var lab = new GitSandbox(SANDBOX);
        lab.run("git switch docs");
        lab.run("edit app.txt Different");
        lab.run("git add .");
        lab.run("git commit -m Conflict");
        var fork = lab.state();
        assertThat(lab.run("git rebase main")).contains("Conflict in app.txt");
        assertThat(lab.state()).isSameAs(fork);
        lab.run("undo");
        assertThat(lab.state().head().id()).isOne();
        assertThat(lab.state().index()).containsEntry("app.txt","Different");
    }

    @Test void invalidReferencesAndAmbiguousReplaysFailWithoutMovingHead() {
        var lab = new GitSandbox(SANDBOX);
        lab.run("git merge docs");
        var before = lab.state();
        for (var command : new String[]{"git show HEAD~4","git reset --soft HEAD@{99}","git reset --bad C0",
                "git switch --detach C999","git cherry-pick C3","git revert HEAD","git branch C4",
                "git cherry-pick docs","git reset --hard HEAD~1; pwd"}) {
            assertThat(lab.run(command)).as(command).startsWith("Error:");
            assertThat(lab.state()).isSameAs(before);
        }
        lab.run("git reset --hard");
        lab.run("git reset C0");
        assertThat(lab.state().head().id()).isZero();
        assertThat(lab.state().work()).containsKey("app.txt");
    }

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
        for (String cmd : new String[]{"git merge missing","git branch topic","git branch -bad","git show C98",
                "git switch missing","git add absent","git commit -m empty","git commit -m \"\"","git init",
                "git status; pwd","edit ../x data","git log | cat","git reset --invalid","pwd","a".repeat(301)}) {
            assertThat(lab.run(cmd)).as(cmd).startsWith("Error:");
            assertThat(lab.state()).isSameAs(before);
        }
        assertThat(lab.run("git merge docs")).contains("Conflict in README.md");
        lab.run("git merge --abort");
        assertThat(lab.state()).isEqualTo(before);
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
