package com.devlearn.service.roadmap;

import com.devlearn.model.Course;
import com.devlearn.model.CourseModule;
import com.devlearn.model.Lesson;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/** Compile module and lesson rules to a validated lesson DAG. Never stores learner state. */
public final class Roadmap {
    public enum Mode { SEQUENTIAL, HYBRID, GRAPH }
    public record Definition(String subjectId, Mode mode, List<Rule> nodes) {}
    public record Rule(String id, boolean optional, List<String> required, List<String> recommended) {
        public Rule {
            required = required == null ? List.of() : List.copyOf(required);
            recommended = recommended == null ? List.of() : List.copyOf(recommended);
        }
    }
    private final Map<String, Lesson> lessons = new LinkedHashMap<>();
    private final Map<String, List<String>> required = new LinkedHashMap<>();
    private final Map<String, List<String>> recommendations = new HashMap<>();
    private final Set<String> optional = new HashSet<>();
    private final List<String> order = new ArrayList<>();

    public static String moduleId(CourseModule module) { return "module:" + module.lessons().getFirst().id(); }
    public List<String> required(String id) { return required.getOrDefault(id, List.of()); }
    public List<String> recommended(String id) { return recommendations.getOrDefault(id, List.of()); }
    public boolean optional(String id) { return optional.contains(id); }
    public Lesson lesson(String id) { return lessons.get(id); }
    public List<String> order() { return Collections.unmodifiableList(order); }

    public static Roadmap load(List<Course> courses, InputStream stream) throws IOException {
        if (stream == null) throw new IOException("Missing roadmap definitions");
        try (stream) {
            var json = JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                    .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
            return new Roadmap(courses, List.of(json.readValue(stream, Definition[].class)));
        } catch (NullPointerException bad) {
            throw new IOException("Incomplete roadmap definition", bad);
        }
    }

    public Roadmap(List<Course> courses, List<Definition> definitions) {
        Map<String, String> owner = new HashMap<>();
        Map<String, List<String>> groups = new HashMap<>();
        Set<String> subjects = new HashSet<>();
        for (var course : courses) {
            check(subjects.add(course.id()), course.id());
            for (var module : course.modules()) {
                owner.put(moduleId(module), course.id());
                groups.put(moduleId(module), module.lessons().stream().map(Lesson::id).toList());
                for (var lesson : module.lessons()) {
                    check(lessons.putIfAbsent(lesson.id(), lesson) == null, lesson.id());
                    owner.put(lesson.id(), course.id());
                    groups.put(lesson.id(), List.of(lesson.id()));
                }
            }
        }
        Map<String, Rule> rules = new HashMap<>();
        Map<String, Mode> modes = new HashMap<>();
        for (var definition : definitions) {
            String subject = definition.subjectId();
            check(subjects.contains(subject) && definition.mode() != null && definition.nodes() != null
                    && modes.putIfAbsent(subject, definition.mode()) == null, subject);
            for (var rule : definition.nodes()) {
                check(subject.equals(owner.get(rule.id())) && rules.putIfAbsent(rule.id(), rule) == null, rule.id());
                if (rule.optional()) {
                    check(definition.mode() != Mode.SEQUENTIAL, rule.id());
                    optional.add(rule.id());
                    optional.addAll(groups.get(rule.id()));
                }
            }
        }
        for (var course : courses) {
            var mode = modes.getOrDefault(course.id(), Mode.SEQUENTIAL);
            String previous = null;
            for (var module : course.modules()) {
                String lastOptional = null;
                for (var lesson : module.lessons()) {
                    String id = lesson.id();
                    var parents = new LinkedHashSet<String>();
                    var advice = new LinkedHashSet<String>();
                    if (mode != Mode.GRAPH && !optional(id) && previous != null) parents.add(previous);
                    if (mode == Mode.HYBRID && optional(moduleId(module)) && lastOptional != null) parents.add(lastOptional);
                    for (var key : List.of(moduleId(module), id)) {
                        var rule = rules.get(key);
                        if (rule == null) continue;
                        for (String ref : rule.required()) {
                            check(course.id().equals(owner.get(ref)), ref);
                            for (String parent : groups.get(ref)) {
                                if (ref.startsWith("module:") && optional(parent) && !optional.containsAll(groups.get(ref))) continue;
                                check(optional(id) || !optional(parent), id);
                                parents.add(parent);
                            }
                        }
                        for (String ref : rule.recommended()) {
                            check(owner.containsKey(ref), ref);
                            advice.add(groups.get(ref).getFirst());
                        }
                    }
                    if (optional(id)) lastOptional = id;
                    else previous = id;
                    required.put(id, List.copyOf(parents));
                    recommendations.put(id, List.copyOf(advice));
                }
            }
            check(previous != null, course.id());
        }
        var seen = new HashSet<String>();
        for (String id : lessons.keySet()) visit(id, seen, new HashSet<>());
    }

    private void visit(String id, Set<String> seen, Set<String> visiting) {
        if (seen.contains(id)) return;
        check(visiting.add(id), "mandatory cycle at " + id);
        for (String parent : required(id)) visit(parent, seen, visiting);
        visiting.remove(id);
        seen.add(id);
        order.add(id);
    }

    private static void check(boolean valid, String id) {
        if (!valid) throw new IllegalArgumentException("Invalid roadmap: " + id);
    }
}
