package com.devlearn.repository.local;

import com.devlearn.model.AppSettings;
import com.devlearn.repository.SettingsRepository;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Objects;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

public final class JsonSettingsRepository implements SettingsRepository {
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .build();

    private final Path file;

    public JsonSettingsRepository(Path file) {
        this.file = file.toAbsolutePath();
    }

    @Override
    public AppSettings load() throws IOException {
        try (var input = Files.newInputStream(file)) {
            var tree = JSON.readTree(input);
            if (!(tree instanceof com.fasterxml.jackson.databind.node.ObjectNode object)) {
                throw new IOException("Expected a settings object in " + file);
            }
            if (!object.has("animate") && !object.has("sound")) {
                object.put("animate", true).put("sound", false);
            }
            if (!object.has("appearance")) object.set("appearance", JSON.valueToTree(AppSettings.Appearance.defaults()));
            return JSON.treeToValue(object, AppSettings.class);
        } catch (NoSuchFileException missing) {
            return AppSettings.defaults();
        }
    }

    @Override
    public void save(AppSettings settings) throws IOException {
        Objects.requireNonNull(settings, "settings");
        var directory = Files.createDirectories(file.getParent());
        var temporary = Files.createTempFile(directory, "settings-", ".tmp");
        try {
            Files.write(temporary, JSON.writeValueAsBytes(settings));
            Files.move(temporary, file, ATOMIC_MOVE, REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
