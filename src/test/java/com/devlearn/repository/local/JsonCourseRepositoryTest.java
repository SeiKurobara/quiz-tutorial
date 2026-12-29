package com.devlearn.repository.local;

import com.devlearn.model.Course;
import com.devlearn.service.CourseService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class JsonCourseRepositoryTest {
    @Test
    void bundledCatalogMatchesPracticeSequence() throws IOException {
        var courses = new CourseService(new JsonCourseRepository()).courses();
        assertEquals(List.of("linux", "git", "docker"), courses.stream().map(Course::id).toList());
        for (var course : courses) {
            assertEquals(2, course.modules().size());
            course.modules().forEach(module -> assertEquals(2, module.lessons().size()));
            var lessons = course.lessons();
            for (int i = 0; i < lessons.size(); i++) {
                assertEquals(course.id() + "-" + (i + 1), lessons.get(i).id());
            }
        }
        assertEquals(List.of("pwd", "ls -A", "cd src", "mkdir docs",
                        "git status", "git add README.md", "git diff --staged", "git commit -m \"Update docs\"",
                        "docker version", "docker image ls", "docker ps -a", "docker start web"),
                courses.stream().flatMap(course -> course.lessons().stream())
                        .map(lesson -> lesson.examples().getFirst().command()).toList());
    }

    private JsonCourseRepository repository(String index, String linux) {
        return new JsonCourseRepository(new ClassLoader() {
            @Override
            public InputStream getResourceAsStream(String path) {
                String data = switch (path) {
                    case "courses/index.json" -> index;
                    case "courses/linux.json" -> linux;
                    default -> null;
                };
                return data == null ? null : new ByteArrayInputStream(data.getBytes(UTF_8));
            }
        });
    }

    private String validCourse() throws IOException {
        try (var input = getClass().getResourceAsStream("/courses/linux.json")) {
            assertNotNull(input);
            return new String(input.readAllBytes(), UTF_8);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "[]", "[null]", "[\"../linux\"]", "[\"linux\",\"linux\"]",
            "[\"missing\"]", "[\"linux\"] {}", "{"})
    void rejectsBrokenIndexes(String index) throws IOException {
        var repository = repository(index, validCourse());
        assertThrows(IOException.class, repository::load);
    }

    @Test
    void reportsMissingResources() {
        var failure = assertThrows(IOException.class, repository(null, null)::load);
        assertTrue(failure.getMessage().contains("courses/index.json"));
        assertNotNull(failure.getCause());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"minutes\":0", "\"minutes\":1.5", "\"minutes\":\"5\"", "\"minutes\":null",
            "\"minutes\":5,\"minutes\":6", "\"minutes\":5,\"extra\":1", "\"duration\":5"})
    void rejectsInvalidDurationAndSchema(String replacement) throws IOException {
        var json = validCourse().replaceFirst("\"minutes\"\\s*:\\s*\\d+", replacement);
        assertThrows(IOException.class, repository("[\"linux\"]", json)::load);
    }

    @Test
    void rejectsMismatchedIdsAndMalformedNestedContent() throws IOException {
        var json = validCourse();
        for (var invalid : List.of(json.replace("\"linux\"", "\"other\""), json.replace("linux-1", "../bad"),
                json.replace("\"pwd\"", "\" \""), json.replace("\"pwd\"", "12"),
                json.replace("\"pwd\"", "null"), json.replace("\"examples\"", "\"missing\""),
                json.replaceFirst("\"modules\"\\s*:\\s*\\[", "\"modules\":[],\"ignored\":["),
                json + "{}", "null", "{")) {
            var failure = assertThrows(IOException.class, repository("[\"linux\"]", invalid)::load);
            assertTrue(failure.getMessage().contains("linux.json"));
        }
    }
}
