package com.devlearn.repository.local;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.StandardCopyOption.*;

/** Only explicit saves enter the profile. Keep the newest 20 snapshots. */
public final class ExperimentHistory {
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    private final Path file, backup;

    public ExperimentHistory(Path directory) {
        file = directory.resolve("experiments.json");
        backup = directory.resolve("experiments.json.bak");
    }

    public synchronized List<String> load() throws IOException {
        try {
            return read(file);
        } catch (IOException primary) {
            try {
                return read(backup);
            } catch (IOException secondary) {
                if (primary instanceof NoSuchFileException && secondary instanceof NoSuchFileException) return List.of();
                throw new IOException("Cannot recover experiment history. Check experiments.json and its backup.", primary);
            }
        }
    }

    private static List<String> read(Path path) throws IOException {
        try (var stream = Files.newInputStream(path)) {
            var entries = JSON.readTree(stream);
            if (!entries.isArray() || entries.size() > 20) throw new IOException("Invalid history.");
            var result = new ArrayList<String>();
            for (var entry : entries) {
                if (!entry.isTextual()) throw new IOException("Invalid history entry.");
                result.add(entry.textValue());
            }
            return List.copyOf(result);
        }
    }

    public synchronized void save(String snapshot) throws IOException {
        var entries = new ArrayList<>(load());
        entries.addFirst(Objects.requireNonNull(snapshot));
        var bytes = JSON.writeValueAsBytes(entries.subList(0, Math.min(20, entries.size())));
        for (var target : List.of(file, backup)) {
            var tmp = Files.createTempFile(Files.createDirectories(target.getParent()), "experiment-", ".tmp");
            try {
                Files.write(tmp, bytes);
                Files.move(tmp, target, ATOMIC_MOVE, REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(tmp);
            }
        }
    }

    public synchronized void clear() throws IOException {
        Files.deleteIfExists(backup);
        Files.deleteIfExists(file);
    }
}
