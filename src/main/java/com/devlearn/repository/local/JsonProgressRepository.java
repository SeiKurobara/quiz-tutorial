package com.devlearn.repository.local;

import com.devlearn.model.UserProgress;
import com.devlearn.repository.ProgressRepository;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.type.LogicalType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Objects;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

public final class JsonProgressRepository implements ProgressRepository {
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .withCoercionConfig(LogicalType.Textual, config -> config
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
            .build();

    private final Path file;
    private final Path backup;
    private boolean recovered;

    public JsonProgressRepository(Path file) {
        this.file = file.toAbsolutePath();
        backup = this.file.resolveSibling(file.getFileName() + ".bak");
    }

    @Override
    public UserProgress load() throws IOException {
        recovered = false;
        try {
            return read(file);
        } catch (IOException primaryFailure) {
            try {
                var progress = read(backup);
                recovered = true;
                return progress;
            } catch (IOException backupFailure) {
                if (primaryFailure instanceof NoSuchFileException && backupFailure instanceof NoSuchFileException) {
                    return UserProgress.empty();
                }
                primaryFailure.addSuppressed(backupFailure);
                throw primaryFailure;
            }
        }
    }

    @Override
    public boolean recoveredFromBackup() {
        return recovered;
    }

    private static UserProgress read(Path source) throws IOException {
        try (var input = Files.newInputStream(source)) {
            var tree = JSON.readTree(input);
            if (!(tree instanceof com.fasterxml.jackson.databind.node.ObjectNode object)) {
                throw new IOException("Expected progress in " + source);
            }
            if (!object.has("unassisted")) object.putArray("unassisted");
            if (!object.has("gitSkills")) object.putArray("gitSkills");
            if (!object.has("linuxSkills")) object.putArray("linuxSkills");
            if (!object.has("dockerSkills")) object.putArray("dockerSkills");
            if (!object.has("studyReviews")) object.putArray("studyReviews");
            if (!object.has("englishDiagnostic")) object.putObject("englishDiagnostic");
            for (var attempt : object.path("attempts")) {
                if (attempt instanceof com.fasterxml.jackson.databind.node.ObjectNode row && !row.has("missed"))
                    row.putArray("missed");
            }
            return JSON.treeToValue(object, UserProgress.class);
        }
    }

    @Override
    public void save(UserProgress progress) throws IOException {
        var bytes = JSON.writeValueAsBytes(Objects.requireNonNull(progress));
        // Mirror only committed snapshots, never bytes from a potentially corrupt primary.
        replace(file, bytes);
        replace(backup, bytes);
    }

    @Override
    public void reset() throws IOException {
        Files.deleteIfExists(backup);
        replace(file, JSON.writeValueAsBytes(UserProgress.empty()));
    }

    private static void replace(Path target, byte[] bytes) throws IOException {
        var directory = Files.createDirectories(target.getParent());
        var temporary = Files.createTempFile(directory, "progress-", ".tmp");
        try {
            Files.write(temporary, bytes);
            Files.move(temporary, target, ATOMIC_MOVE, REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
