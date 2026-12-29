package com.devlearn.repository.local;

import com.devlearn.model.Quiz;
import com.devlearn.repository.QuizRepository;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.type.LogicalType;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

public final class JsonQuizRepository implements QuizRepository {
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS,
                    DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS,
                    DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES,
                    DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .withCoercionConfig(LogicalType.Textual, config -> config
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
            .build();

    @Override
    public List<Quiz> load() throws IOException {
        try (var input = JsonQuizRepository.class.getResourceAsStream("/quizzes/quizzes.json")) {
            return read(input);
        }
    }

    static List<Quiz> read(InputStream input) throws IOException {
        if (input == null) throw new IOException("Missing bundled quizzes");
        List<Quiz> quizzes = JSON.readValue(input, new TypeReference<>() {});
        if (quizzes == null || quizzes.contains(null)) throw new IOException("Invalid quiz list");
        return List.copyOf(quizzes);
    }
}
