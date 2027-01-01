package com.devlearn.practice;

import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.type.LogicalType;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

public final class PracticeService {
    private static final Map<String, Function<Exercise, PracticeEngine>> ENGINES = Map.of(
            "linux", LinuxEngine::new, "git", GitEngine::new,
            "docker", DockerEngine::new, "challenge", ChallengeEngine::new, "project", ProjectEngine::new,
            "decoder", ChallengeEngine::new, "math", MathEngine::new);
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9]*(?:-[a-z0-9]+)*");
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .withCoercionConfig(LogicalType.Textual, config -> config
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
            .build();

    public record Exercise(String id, String lessonId, String title, String goal, String hint,
                           String engine, List<String> answers, String output) {
        public Exercise {
            if (id == null || !ID.matcher(id).matches() || lessonId == null || !ID.matcher(lessonId).matches()
                    || title == null || title.isBlank() || goal == null || goal.isBlank() || hint == null || hint.isBlank()
                    || engine == null || !ENGINES.containsKey(engine) || answers == null || answers.isEmpty() || output == null) {
                throw new IllegalArgumentException("Invalid exercise: " + id);
            }
            var seen = new HashSet<String>();
            for (String answer : answers) {
                if (answer == null || answer.isBlank() || answer.contains("\n") || answer.contains("\r")
                        || !seen.add(ChallengeEngine.normalize(answer))) {
                    throw new IllegalArgumentException("Invalid or duplicate answer: " + id);
                }
            }
            answers = List.copyOf(answers);
            if (engine.equals("decoder")) {
                if (!answers.equals(List.of("predicted")) || output.isBlank()) {
                    throw new IllegalArgumentException("Invalid decoder checkpoint: " + id);
                }
            } else if (engine.equals("project")) {
                var steps = output.split("\n", -1);
                if (steps.length != answers.size() || steps.length < 2 ||
                        java.util.Arrays.stream(steps).anyMatch(String::isBlank)) {
                    throw new IllegalArgumentException("Each project step needs feedback: " + id);
                }
            } else if (engine.equals("math")) {
                if (!lessonId.startsWith("math-") || answers.size() != 1 || output.isBlank())
                    throw new IllegalArgumentException("Invalid math exercise: " + id);
            } else if (engine.equals("challenge") ? output.isBlank() : !output.isEmpty() || answers.size() != 1) {
                throw new IllegalArgumentException("Invalid engine configuration: " + id);
            }
        }

        @Override public String toString() {
            return title;
        }
    }

    private final Map<String, Exercise> byId = new LinkedHashMap<>();

    public PracticeService() throws IOException {
        this(List.of());
    }

    public PracticeService(List<Exercise> additional) throws IOException {
        this(PracticeService.class.getClassLoader(), additional);
    }

    PracticeService(ClassLoader resources, List<Exercise> additional) throws IOException {
        load(resources, "exercises/labs.json", false);
        try (var stream = resources.getResourceAsStream("courses/index.json")) {
            if (stream == null) throw new IOException("Missing course index");
            var courses = JSON.readValue(stream, String[].class);
            if (courses == null || courses.length == 0) throw new IOException("Empty course index");
            var seen = new HashSet<String>();
            for (String course : courses) {
                if (course == null || !ID.matcher(course).matches() || !seen.add(course)) {
                    throw new IOException("Invalid or duplicate course: " + course);
                }
                load(resources, "exercises/" + course + ".json", true);
            }
        }
        if (additional == null) throw new IOException("Missing additional exercises");
        for (Exercise lab : additional) register(lab);
    }

    private void load(ClassLoader resources, String path, boolean optional) throws IOException {
        try (var stream = resources.getResourceAsStream(path)) {
            if (stream == null && optional) return;
            if (stream == null) throw new IOException("Missing practice labs");
            var labs = JSON.readValue(stream, Exercise[].class);
            if (labs == null || labs.length == 0) throw new IOException("Empty practice catalog");
            for (Exercise lab : labs) register(lab);
        } catch (IOException e) {
            throw new IOException("Could not load " + path, e);
        }
    }

    private void register(Exercise lab) throws IOException {
        if (lab == null || byId.putIfAbsent(lab.id(), lab) != null) {
            throw new IOException("Invalid or duplicate exercise: " + (lab == null ? null : lab.id()));
        }
        // Verify the canonical goal against a disposable simulation, never a live session.
        if (!lab.engine().equals("challenge") && !lab.engine().equals("project")
                && !start(lab.id()).run(lab.answers().getFirst()).solved()) {
            throw new IOException("Unsupported simulator goal: " + lab.id());
        }
    }

    public List<Exercise> exercises() {
        return List.copyOf(byId.values());
    }

    public PracticeSession start(String exerciseId) {
        var lab = byId.get(exerciseId);
        if (lab == null) throw new IllegalArgumentException("Unknown lab: " + exerciseId);
        return new PracticeSession(() -> ENGINES.get(lab.engine()).apply(lab));
    }
}
