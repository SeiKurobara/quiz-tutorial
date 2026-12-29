package com.devlearn.service;

import com.devlearn.model.QuizAttempt;
import com.devlearn.model.UserProgress;
import com.devlearn.repository.local.JsonProgressRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;

class ProgressServiceIT {
    @Test
    void restartPreservesQueuedChangesAndResetClearsRecoveryCopy(@TempDir Path directory) throws Exception {
        var file = directory.resolve("progress.json");
        var first = new ProgressService(new JsonProgressRepository(file));
        try (first) {
            first.visit("intro");
            first.completeLesson("intro");
            first.completeExercise("status");
            first.record(new QuizAttempt("1", "git", 1, 2, 123));
        }
        assertThat(first.awaitShutdown(5, SECONDS)).isTrue();
        var second = new ProgressService(new JsonProgressRepository(file));
        try (second) {
            assertThat(second.warning()).isEmpty();
            assertThat(second.current()).isEqualTo(first.current());
            second.visit("next");
            second.reset();
        }
        assertThat(second.awaitShutdown(5, SECONDS)).isTrue();
        assertThat(directory.resolve("progress.json.bak")).doesNotExist();
        Files.delete(file);
        try (var third = new ProgressService(new JsonProgressRepository(file))) {
            assertThat(third.current()).isEqualTo(UserProgress.empty());
        }
    }
}
