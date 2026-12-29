package com.devlearn.service;

import com.devlearn.model.AppSettings;
import com.devlearn.repository.SettingsRepository;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class SettingsService implements AutoCloseable {
    private final SettingsRepository repository;
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private final AppSettings initial;
    private final boolean loadFailed;

    public SettingsService(SettingsRepository repository) {
        this.repository = repository;
        AppSettings loaded;
        boolean failed = false;
        try {
            loaded = repository.load();
        } catch (IOException error) {
            loaded = AppSettings.defaults();
            failed = true;
        }
        initial = loaded;
        loadFailed = failed;
    }

    public AppSettings initial() {
        return initial;
    }

    public boolean loadFailed() {
        return loadFailed;
    }

    public CompletableFuture<Void> save(AppSettings settings) {
        // Serialize changes so a slow write cannot overwrite a later selection.
        return CompletableFuture.runAsync(() -> {
            try {
                repository.save(settings);
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }, writer);
    }

    @Override
    public void close() {
        writer.shutdown();
    }

    public boolean awaitShutdown(long timeout, TimeUnit unit) throws InterruptedException {
        return writer.awaitTermination(timeout, unit);
    }
}
