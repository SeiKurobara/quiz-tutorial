package com.devlearn.repository.local;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class JsonQuizRepositoryTest {
    private static final String QUESTION = """
            {"id":"q","type":"MULTIPLE_CHOICE","prompt":"Where?",
             "options":["pwd","ls"],"answers":["pwd"],"explanation":"Print working directory"}
            """;

    @Test
    void rejectsMalformedResourcesAndDuplicateKeys() {
        assertThatThrownBy(() -> JsonQuizRepository.read(null)).isInstanceOf(IOException.class);
        for (String invalid : List.of("null", "[null]", "[", "[] []", "[{}]", "[{\"courseId\":\"x\",\"courseId\":\"y\"}]")) {
            reject(invalid);
        }
    }

    @Test
    void rejectsInvalidQuestionsBeforeTheyReachTheUi() {
        for (String invalid : List.of(
                QUESTION + "," + QUESTION.replace("Where?", "How?"),
                QUESTION + "," + QUESTION.replace("\"q\"", "\"q2\""),
                QUESTION.replace("\"ls\"", "\"pwd\""),
                QUESTION.replace("[\"pwd\"]", "[\"no\"]"),
                QUESTION.replace("[\"pwd\"]", "[\"pwd\",\"ls\"]"),
                QUESTION.replace("[\"pwd\"]", "[]"),
                QUESTION.replace("\"q\"", "42"),
                QUESTION.replace("\"MULTIPLE_CHOICE\"", "0"),
                QUESTION.replace("MULTIPLE_CHOICE", "TRUE_FALSE"),
                QUESTION.replace("MULTIPLE_CHOICE", "OTHER"),
                QUESTION.replace("Where?", " "),
                QUESTION.replace("Print working directory", ""))) {
            reject("[{\"courseId\":\"linux\",\"title\":\"CLI\",\"questions\":[" + invalid + "]}]");
        }
    }

    private static void reject(String json) {
        var input = new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> JsonQuizRepository.read(input)).as(json).isInstanceOf(IOException.class);
    }
}
