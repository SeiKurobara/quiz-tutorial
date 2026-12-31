package com.devlearn.model;

import java.util.Set;

public record QuizAttempt(String id, String courseId, int correct, int total, long timestamp, Set<String> missed) {
    public QuizAttempt(String id, String courseId, int correct, int total, long timestamp) {
        this(id,courseId,correct,total,timestamp,Set.of());
    }
    public QuizAttempt {
        if (id.isBlank() || courseId.isBlank() || total <= 0 || correct < 0 || correct > total || timestamp < 0) {
            throw new IllegalArgumentException("Invalid quiz attempt");
        }
        missed = Set.copyOf(missed);
        if (missed.size()>total-correct || missed.stream().anyMatch(String::isBlank))
            throw new IllegalArgumentException("Invalid missed questions");
    }

    public int percent() {
        return (int) Math.round(100.0 * correct / total);
    }
}
