package com.devlearn.repository.local;

import com.devlearn.model.AppSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIOException;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class JsonSettingsRepositoryTest {
    @TempDir
    Path directory;

    @Test
    void migratesRewardPreferencesAndPersistsAccessibleCourseDesigns() throws IOException {
        var file = Files.writeString(directory.resolve("settings.json"),
                "{\"dark\":true,\"fontSize\":16,\"animate\":false,\"sound\":true}");
        var repo = new JsonSettingsRepository(file);
        assertThat(repo.load()).isEqualTo(new AppSettings(true, 16, false, true));
        var settings = new AppSettings(false, 18, false, true,
                new AppSettings.Appearance(true, false, 62, true, true, true));
        repo.save(settings);
        assertThat(repo.load()).isEqualTo(settings);
        assertThatIllegalArgumentException().isThrownBy(() -> new AppSettings.Appearance(true, true, 101, false, false, false));
    }

    @Test
    void legacySettingsKeepThemeAndSizeWithQuietRewards() throws IOException {
        var file = Files.writeString(directory.resolve("settings.json"), "{\"dark\":false,\"fontSize\":18}");
        var repository = new JsonSettingsRepository(file);
        assertThat(repository.load()).isEqualTo(new AppSettings(false, 18, true, false));
        var custom = new AppSettings(false, 18, false, true);
        repository.save(custom);
        assertThat(repository.load()).isEqualTo(custom);
    }

    @Test
    void missingFileReturnsDefaultsWithoutCreatingIt() throws IOException {
        var file = directory.resolve("settings.json");
        assertThat(new JsonSettingsRepository(file).load()).isEqualTo(new AppSettings(true, 14));
        assertThat(file).doesNotExist();
    }

    @Test
    void createsParentDirectoriesAndReplacesSavedSettings() throws IOException {
        var file = directory.resolve("config/settings.json");
        var repository = new JsonSettingsRepository(file);
        repository.save(new AppSettings(false, 16));
        assertThat(new JsonSettingsRepository(file).load()).isEqualTo(new AppSettings(false, 16));
        repository.save(new AppSettings(true, 18));
        assertThat(new JsonSettingsRepository(file).load()).isEqualTo(new AppSettings(true, 18));
    }

    @Test
    void rejectsUnsupportedFontSize() {
        assertThatIllegalArgumentException().isThrownBy(() -> new AppSettings(true, 15));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "{", "null", "[]", "{\"fontSize\":14}", "{\"dark\":true}",
            "{\"dark\":null,\"fontSize\":14}",
            "{\"dark\":\"true\",\"fontSize\":14}",
            "{\"dark\":1,\"fontSize\":14}",
            "{\"dark\":true,\"fontSize\":\"14\"}",
            "{\"dark\":true,\"fontSize\":14.0}",
            "{\"dark\":true,\"fontSize\":15}",
            "{\"dark\":true,\"fontSize\":14,\"extra\":0}",
            "{\"dark\":true,\"dark\":false,\"fontSize\":14}",
            "{\"dark\":true,\"fontSize\":14} {}"
    })
    void rejectsInvalidSettingsWithoutOverwritingThem(String json) throws IOException {
        var file = Files.writeString(directory.resolve("settings.json"), json);
        var repository = new JsonSettingsRepository(file);
        assertThatIOException().isThrownBy(repository::load);
        assertThat(Files.readString(file)).isEqualTo(json);
    }

    @Test
    void failedReplacementCleansUpTemporaryFile() throws IOException {
        var target = Files.createDirectory(directory.resolve("settings.json"));
        var repository = new JsonSettingsRepository(target);
        assertThatIOException().isThrownBy(() -> repository.save(AppSettings.defaults()));
        assertThat(target).isDirectory();
        try (var entries = Files.list(directory)) {
            assertThat(entries).containsExactly(target);
        }
    }
}
