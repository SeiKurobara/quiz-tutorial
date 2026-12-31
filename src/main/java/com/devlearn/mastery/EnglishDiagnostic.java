package com.devlearn.mastery;

import com.devlearn.curriculum.EnglishResearch;
import com.devlearn.model.Course;
import com.devlearn.model.Lesson;
import com.devlearn.model.UserProgress.DiagnosticResult;
import java.util.*;

/** Diagnostic observations are independent of grading, XP and checkpoint eligibility. */
public final class EnglishDiagnostic {
    private EnglishDiagnostic() {}

    public record Advice(Lesson target, Lesson next, String reason) {}

    public static Optional<Advice> recommend(Course course, Map<String, DiagnosticResult> results, LearningPath path) {
        if (results.isEmpty()) return Optional.empty();
        var topics = course.lessons().stream().filter(l -> results.containsKey(l.id())).toList();
        var needsWork = topics.stream().filter(l -> results.get(l.id()) != DiagnosticResult.MATCHED).toList();
        var target = needsWork.stream().filter(l -> !path.cleared(l.id())).findFirst()
                .or(() -> needsWork.stream().findFirst())
                .or(() -> course.lessons().stream().filter(l -> !path.cleared(l.id())).findFirst());
        return target.map(lesson -> {
            var next = path.unlocked(lesson.id()) ? lesson : path.blocker(lesson.id());
            String reason = switch (results.getOrDefault(lesson.id(), DiagnosticResult.MATCHED)) {
                case MATCHED -> "You matched every sample. Continue with the next checkpoint.";
                case REVIEW -> "Review the example in “" + lesson.title() + "”.";
                case UNSURE -> "You marked “" + lesson.title() + "” as unsure.";
            };
            if (!next.id().equals(lesson.id())) reason += " First complete “" + next.title() + "”.";
            return new Advice(lesson, next, reason);
        });
    }

    public static String report(Course course, EnglishResearch registry, Map<String, DiagnosticResult> results) {
        var text = new StringBuilder("Starter check · One sample per Pre-A1 topic, not a CEFR level.\n");
        for (var lesson : course.lessons()) {
            var result = results.get(lesson.id());
            var probe = registry.diagnostic().get(lesson.id());
            if (result == null || probe == null) continue;
            text.append("\n").append(lesson.title()).append(" · ").append(switch (result) {
                case MATCHED -> "Matched";
                case REVIEW -> "Review";
                case UNSURE -> "Unsure";
            });
            if (result != DiagnosticResult.MATCHED) {
                var evidence = lesson.examples().stream().filter(e -> e.command().equals(probe.answer()))
                        .findFirst().orElseThrow();
                text.append("\n").append(probe.prompt()).append("\n")
                        .append(evidence.command()).append(" — ").append(evidence.explanation()).append("\n");
            }
        }
        return text.toString();
    }
}
