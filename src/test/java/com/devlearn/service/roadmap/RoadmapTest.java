package com.devlearn.service.roadmap;

import com.devlearn.mastery.LearningPath;
import com.devlearn.model.*;
import com.devlearn.service.roadmap.Roadmap.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RoadmapTest {
    private static Course course(String name, String... ids) {
        return new Course(name, name, "Demo", "Easy", 5, Arrays.stream(ids).map(id ->
                new CourseModule(id, List.of(new Lesson(id, id, "objective", "explanation",
                        List.of(new Example("one", "first")), "mistake", "tip", "practice", "check", "answer")))).toList());
    }
    private final List<Course> courses = List.of(course("future", "a","b","c","d"), course("other","e"));
    private Roadmap build(Mode mode, Rule... rules) {
        return new Roadmap(courses, List.of(new Definition("future", mode, List.of(rules))));
    }
    private Rule rule(String id, String... dependencies) {
        return new Rule(id, false, List.of(dependencies), List.of());
    }
    private LearningPath path(Roadmap map, Set<String> read, int score) {
        var progress = new UserProgress(read, Set.of("project"),
                List.of(new QuizAttempt("attempt","topic:a",score,100,1)), List.of());
        return new LearningPath(courses, progress, Map.of("a",List.of("project")), Set.of("a"), Set.of("a"), map);
    }

    @Test void parallelBranchesJoinOnlyAfterBothCheckpoints() {
        var graph = build(Mode.GRAPH, new Rule("a",false,List.of(),List.of("e")),
                rule("b","module:a"), rule("c","a"), rule("d","b","c"));
        var start = path(graph, Set.of("a"),79);
        assertTrue(start.unlocked("a"));
        assertFalse(start.unlocked("b"));
        assertEquals("a", start.blocker("d").id());
        var mid = path(graph, Set.of("a","b"),80);
        assertTrue(mid.unlocked("c"));
        assertEquals("c", mid.blocker("d").id());
        assertTrue(path(graph,Set.of("a","b","c"),80).unlocked("d"));
    }

    @Test void optionalBranchesNeedTheirOwnPrerequisiteButNeverGateCore() {
        var graph = build(Mode.HYBRID, new Rule("b",true,List.of("a"),null),
                new Rule("c",true,List.of("a"),null));
        assertFalse(path(graph,Set.of(),100).unlocked("b"));
        var mid = path(graph,Set.of("a"),80);
        for (String id : List.of("b","c","d")) {
            assertTrue(mid.unlocked(id));
            assertFalse(mid.cleared(id));
        }
        assertTrue(mid.foundationReady("future"));
    }

    @Test void invalidDependenciesAreRejectedBeforeUse() {
        for (var rule : List.of(rule("a","a"),rule("a","missing"),rule("a","e"),
                rule("module:missing"),rule("e"),new Rule("a",false,null,List.of("missing"))))
            assertThrows(IllegalArgumentException.class, () -> build(Mode.GRAPH,rule));
        assertThrows(IllegalArgumentException.class, () -> build(Mode.GRAPH,rule("a","b"),rule("b","a")));
        assertThrows(IllegalArgumentException.class, () -> build(Mode.GRAPH,rule("a"),rule("a")));
        assertThrows(IllegalArgumentException.class, () -> build(Mode.GRAPH,rule("a","b"),new Rule("b",true,null,null)));
        assertThrows(IllegalArgumentException.class, () -> build(Mode.SEQUENTIAL,new Rule("b",true,null,null)));
    }

    @Test void packagedRulesPreserveAllSequentialGatesAndRecommendationsAreAdvisory() throws Exception {
        var curriculum = com.devlearn.curriculum.Curriculum.load(new com.devlearn.repository.local.JsonCourseRepository().load());
        var graph = Roadmap.load(curriculum.courses(), getClass().getResourceAsStream("/topics/roadmap.json"));
        for (var course : curriculum.courses()) {
            String previous = null;
            for (var lesson : course.lessons()) {
                var expected = switch (lesson.id()) {
                    case "llm-cache" -> List.of("llm-values");
                    case "llm-prefill", "llm-autoregressive" -> List.of(previous, "llm-values");
                    default -> previous == null ? List.<String>of() : List.of(previous);
                };
                assertEquals(expected, graph.required(lesson.id()));
                previous = lesson.id();
            }
        }
        assertTrue(graph.recommended("docker-1").contains("linux-1"));
        assertTrue(graph.required("docker-1").isEmpty());
    }
}
