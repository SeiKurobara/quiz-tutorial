package com.devlearn.practice;

import com.devlearn.practice.PracticeService.Exercise;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class PracticeCatalogTest {
    private static final String LABS = """
            [{"id":"custom-lab","lessonId":"intro","title":"Location","goal":"Find path",
              "hint":"Print it","engine":"linux","answers":["pwd"],"output":""}]
            """;
    private static final String COURSE = """
            [{"id":"git-pipeline","lessonId":"filters","title":"Search","goal":"Find lines",
              "hint":"Filter","engine":"challenge","answers":["cat x | grep '^A  B$'","other"],"output":"A  B"}]
            """;

    private PracticeService load(Map<String, String> files) throws IOException {
        var resources = new ClassLoader(null) {
            @Override public InputStream getResourceAsStream(String name) {
                String text = files.get(name);
                return text == null ? null : new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
            }
        };
        return new PracticeService(resources, List.of());
    }

    @Test void followsIndexAndUsesEngineRatherThanIdOrLesson() throws IOException {
        var service = load(Map.of("exercises/labs.json", LABS,
                "courses/index.json", "[\"missing\",\"custom-course-42\"]",
                "exercises/custom-course-42.json", COURSE, "exercises/ignored.json", "bad"));
        assertThat(service.exercises()).extracting(Exercise::id).containsExactly("custom-lab", "git-pipeline");
        assertThat(service.start("custom-lab").run("pwd").solved()).isTrue();
        assertThatThrownBy(() -> service.start("filters")).isInstanceOf(IllegalArgumentException.class);
        var session = service.start("git-pipeline");
        assertThat(session.prompt()).isNotBlank();
        assertThat(session.run("  cat\t x  | grep   '^A  B$' \t"))
                .isEqualTo(new PracticeSession.Result("A  B", false, true));
        session.reset();
        for (String bad : List.of("git status", "cat x | grep '^A B$'", "cat x | grep '^a  B$'",
                "cat x | grep \"^A  B$\"", "other; echo hi", "other\n", "OTHER", " ", "cat x | grep A  B")) {
            var result = session.run(bad);
            assertThat(result.error()).as(bad).isTrue();
            assertThat(result.solved()).isFalse();
            assertThat(result.output()).doesNotContain("A  B");
        }
        assertThat(session.run(null).error()).isTrue();
        assertThat(session.run("other").solved()).isTrue();
    }

    @Test void additionalContentIsImmutableAndScopedToOneCatalog() throws IOException {
        String code = "print(\"say \\\"hi\\\"  now\")";
        var answers = new ArrayList<>(List.of(code, "test `a  b`", "match \\d+"));
        var extra = new Exercise("example-code", "intro", "Code", "Print", "Try", "challenge", answers, "ok");
        answers.clear();
        var service = new PracticeService(List.of(extra));
        var base = new PracticeService();
        var expected = new ArrayList<>(base.exercises());
        expected.add(extra);
        assertThat(service.exercises()).containsExactlyElementsOf(expected);
        assertThatThrownBy(() -> base.start(extra.id())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> extra.answers().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> service.exercises().clear()).isInstanceOf(UnsupportedOperationException.class);
        var session = service.start(extra.id());
        for (String answer : extra.answers()) assertThat(session.run(answer).solved()).isTrue();
        assertThat(session.run(code.replace("  ", " ")).solved()).isFalse();
        assertThat(session.run("test `a b`").solved()).isFalse();
        assertThat(session.run("match 123").solved()).isFalse();
        assertThatIOException().isThrownBy(() -> new PracticeService(List.of(extra, extra)));
        assertThatIOException().isThrownBy(() -> new PracticeService(List.of(base.exercises().getFirst())));
        assertThatIOException().isThrownBy(() -> new PracticeService(null));
    }

    @Test void requiredResourcesAndValidSimulatorGoalsAreEnforced() {
        assertThatIOException().isThrownBy(() -> load(Map.of()));
        assertThatIOException().isThrownBy(() -> load(Map.of("exercises/labs.json", LABS)));
        assertThatIOException().isThrownBy(() -> load(Map.of("exercises/labs.json", LABS.replace("pwd", "git status"))))
                .withMessageContaining("labs.json");
    }

    @ParameterizedTest
    @ValueSource(strings = {"[]", "null", "[null]", "[true]", "[\"../escape\"]", "[\"a\",\"a\"]", "[\"a\"] []"})
    void rejectsInvalidCourseIndex(String index) {
        assertThatIOException().isThrownBy(() -> load(Map.of("exercises/labs.json", LABS, "courses/index.json", index)));
    }

    @Test void malformedPresentCoursesFailWithResourceName() {
        for (String malformed : List.of("null", "[]", "[null]", "{}", COURSE + " []",
                COURSE.replace("git-pipeline", "custom-lab"), COURSE.replace("filters", "../bad"),
                COURSE.replace("challenge", "unknown"), COURSE.replace("Search", " "),
                COURSE.replace("\"Search\"", "false"), COURSE.replace("\"other\"", "1"),
                COURSE.replace("\"other\"", "null"), COURSE.replace("\"other\"", "\" \""),
                COURSE.replace("\"other\"", "\"a\\nb\""), COURSE.replace("\"other\"", "\"cat  x | grep '^A  B$'\""),
                COURSE.replace("\"output\":\"A  B\"", "\"output\":\"\""),
                COURSE.replace("\"output\"", "\"unexpected\""), COURSE.replace("\"goal\"", "\"goal\":\"x\",\"goal\""))) {
            assertThatIOException().as(malformed).isThrownBy(() -> load(Map.of(
                    "courses/index.json", "[\"test\"]", "exercises/labs.json", LABS,
                    "exercises/test.json", malformed))).withMessageContaining("exercises/test.json");
        }
    }
}
