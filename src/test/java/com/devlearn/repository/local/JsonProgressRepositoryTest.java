package com.devlearn.repository.local;

import com.devlearn.model.QuizAttempt;
import com.devlearn.model.UserProgress;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;

class JsonProgressRepositoryTest {
    @Test void upgradesLegacyProgressWithoutInventingHintHistory(@TempDir Path directory) throws Exception {
        var file = Files.writeString(directory.resolve("progress.json"), """
                {"lessons":["linux-1"],"exercises":["linux-1"],"attempts":[],"recent":["linux-1"]}
                """);
        var saved = new JsonProgressRepository(file).load();
        assertThat(saved.unassisted()).isEmpty();
        assertThat(saved.exercises()).containsExactly("linux-1");
        assertThat(saved.lessons()).containsExactly("linux-1");
    }

    @Test
    void latestBackupSurvivesCorruptionAndMissingPrimaryUntilReset(@TempDir Path directory) throws Exception {
        var file = directory.resolve("nested/progress.json");
        var repository = new JsonProgressRepository(file);
        var progress = new UserProgress(Set.of("a"), Set.of("b"),
                List.of(new QuizAttempt("1", "git", 2, 3, 42)), List.of("c", "a"));
        assertThat(repository.load()).isEqualTo(UserProgress.empty());
        repository.save(UserProgress.empty());
        repository.save(progress);
        assertThat(repository.load()).isEqualTo(progress);
        Files.writeString(file, "{");
        assertThat(repository.load()).isEqualTo(progress);
        assertThat(repository.recoveredFromBackup()).isTrue();
        Files.delete(file);
        assertThat(repository.load()).isEqualTo(progress);
        repository.reset();
        assertThat(repository.load()).isEqualTo(UserProgress.empty());
        assertThat(repository.recoveredFromBackup()).isFalse();
        assertThat(file.getParent()).isDirectoryContaining("glob:**progress.json").isDirectoryNotContaining("glob:**.tmp");
        assertThat(file.resolveSibling("progress.json.bak")).doesNotExist();
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "{}", "{", "[]", """
            {"lessons":[1],"exercises":[],"attempts":[],"recent":[]}
            """, """
            {"lessons":[],"exercises":[],"attempts":[],"recent":[]} {}
            """, """
            {"lessons":[],"exercises":[],"attempts":[{"id":"x","courseId":"git","correct":4,"total":3,"timestamp":1}],"recent":[]}
            """})
    void rejectsCorruptDataWithoutOverwritingIt(String json, @TempDir Path directory) throws Exception {
        var file = Files.writeString(directory.resolve("progress.json"), json);
        assertThatThrownBy(() -> new JsonProgressRepository(file).load()).isInstanceOf(IOException.class);
        assertThat(Files.readString(file)).isEqualTo(json);
    }
}
