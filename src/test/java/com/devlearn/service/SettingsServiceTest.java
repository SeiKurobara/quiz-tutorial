package com.devlearn.service;

import com.devlearn.model.AppSettings;
import com.devlearn.repository.SettingsRepository;
import com.devlearn.repository.local.JsonSettingsRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SettingsServiceTest {
    @Test
    void lastChangeWinsAcrossRestart(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("settings.json");
        var service = new SettingsService(new JsonSettingsRepository(file));
        try (service) {
            service.save(new AppSettings(true, 16));
            service.save(new AppSettings(false, 18));
        }
        assertThat(service.awaitShutdown(5, TimeUnit.SECONDS)).isTrue();
        try (var restarted = new SettingsService(new JsonSettingsRepository(file))) {
            assertThat(restarted.loadFailed()).isFalse();
            assertThat(restarted.initial()).isEqualTo(new AppSettings(false, 18));
        }
    }

    @Test
    void reportsErrorsAndAllowsRetry() throws Exception {
        var repository = mock(SettingsRepository.class);
        when(repository.load()).thenThrow(new IOException("Unreadable"));
        doThrow(new IOException("Disk full")).doNothing().when(repository).save(any());
        try (var service = new SettingsService(repository)) {
            assertThat(service.loadFailed()).isTrue();
            assertThat(service.initial()).isEqualTo(AppSettings.defaults());
            org.assertj.core.api.Assertions.assertThatThrownBy(
                    () -> service.save(service.initial()).get(5, TimeUnit.SECONDS))
                    .hasRootCauseMessage("Disk full");
            service.save(service.initial()).get(5, TimeUnit.SECONDS);
        }
    }
}
