package com.devlearn.model;

import java.util.List;
import java.util.Set;

public record UserProgress(Set<String> lessons, Set<String> exercises,
                           List<QuizAttempt> attempts, List<String> recent, Set<String> unassisted) {
    public UserProgress(Set<String> lessons, Set<String> exercises, List<QuizAttempt> attempts, List<String> recent) {
        this(lessons, exercises, attempts, recent, Set.of());
    }
    public UserProgress {
        lessons = Set.copyOf(lessons);
        exercises = Set.copyOf(exercises);
        unassisted = Set.copyOf(unassisted);
        if (!exercises.containsAll(unassisted)) throw new IllegalArgumentException("Unknown unassisted exercise");
        attempts = List.copyOf(attempts);
        recent = List.copyOf(recent);
        if (lessons.stream().anyMatch(String::isBlank) || exercises.stream().anyMatch(String::isBlank)
                || recent.stream().anyMatch(String::isBlank) || Set.copyOf(recent).size() != recent.size()
                || attempts.stream().map(QuizAttempt::id).distinct().count() != attempts.size()) {
            throw new IllegalArgumentException("Invalid progress identifiers");
        }
    }

    public static UserProgress empty() {
        return new UserProgress(Set.of(), Set.of(), List.of(), List.of());
    }
}
