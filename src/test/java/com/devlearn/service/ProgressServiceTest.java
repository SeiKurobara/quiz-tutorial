package com.devlearn.service;

import com.devlearn.model.QuizAttempt;
import com.devlearn.model.UserProgress;
import com.devlearn.repository.local.JsonProgressRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.LinkedBlockingQueue;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.*;

class ProgressServiceTest {
    @Test
    void ordersVisitsAndCountsEachAttemptIdOnce(@TempDir Path directory) throws Exception {
        var service = new ProgressService(new JsonProgressRepository(directory.resolve("progress.json")));
        var attempt = new QuizAttempt("a", "git", 2, 3, 100);
        try (service) {
            assertThat(service.warning()).isEmpty();
            service.visit("one");
            var snapshot = service.current();
            service.visit("two");
            service.visit("one");
            service.completeLesson("one");
            service.completeLesson("one");
            service.completeExercise("x");
            service.record(attempt);
            service.record(new QuizAttempt("a", "git", 3, 3, 200));
            assertThat(snapshot.recent()).containsExactly("one");
            assertThat(service.current().recent()).containsExactly("one", "two");
            assertThat(service.current().attempts()).containsExactly(attempt);
            assertThat(service.current().lessons()).containsExactly("one");
            assertThat(service.current().exercises()).containsExactly("x");
            assertThatThrownBy(() -> service.visit(" ")).isInstanceOf(IllegalArgumentException.class);
            service.reset();
            assertThat(service.current()).isEqualTo(UserProgress.empty());
        }
        assertThat(service.awaitShutdown(5, SECONDS)).isTrue();
        assertThatThrownBy(() -> service.visit("three")).isInstanceOf(IllegalStateException.class);
        assertThat(service.current()).isEqualTo(UserProgress.empty());
    }

    @Test
    void reportsFailedWriteAndClearsWarningOnRetry(@TempDir Path directory) throws Exception {
        var file = directory.resolve("progress.json");
        var service = new ProgressService(new JsonProgressRepository(file));
        var warnings = new LinkedBlockingQueue<String>();
        try (service) {
            service.setWarningListener(warnings::add);
            Files.createDirectory(file);
            Files.createFile(file.resolve("block"));
            service.completeExercise("x");
            assertThat(warnings.poll(5, SECONDS)).isNotBlank().isEqualTo(service.warning());
            assertThat(service.current().exercises()).containsExactly("x");
            Files.delete(file.resolve("block"));
            Files.delete(file);
            service.completeExercise("x");
            assertThat(warnings.poll(5, SECONDS)).isEmpty();
        }
        assertThat(service.awaitShutdown(5, SECONDS)).isTrue();
        assertThat(new JsonProgressRepository(file).load()).isEqualTo(service.current());
    }

    @Test
    void distinguishesRecoveryFromUnreadableHistory(@TempDir Path directory) throws Exception {
        var file = directory.resolve("progress.json");
        var repository = new JsonProgressRepository(file);
        repository.save(UserProgress.empty());
        Files.writeString(file, "{");
        try (var service = new ProgressService(repository)) {
            assertThat(service.warning()).contains("backup");
        }
        Files.writeString(directory.resolve("progress.json.bak"), "{");
        try (var service = new ProgressService(repository)) {
            assertThat(service.warning()).contains("load");
            assertThat(service.current()).isEqualTo(UserProgress.empty());
        }
    }

    @Test
    void percentagesRoundAndStayWithinBounds() {
        assertThat(ProgressService.percent(2, 3)).isEqualTo(67);
        assertThat(ProgressService.percent(1, 0)).isZero();
        assertThat(ProgressService.percent(-1, 5)).isZero();
        assertThat(ProgressService.percent(Integer.MAX_VALUE, 5)).isEqualTo(100);
    }
}
