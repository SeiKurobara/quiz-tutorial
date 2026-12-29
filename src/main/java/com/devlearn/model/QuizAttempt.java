package com.devlearn.model;

public record QuizAttempt(String id, String courseId, int correct, int total, long timestamp) {
    public QuizAttempt {
        if (id.isBlank() || courseId.isBlank() || total <= 0 || correct < 0 || correct > total || timestamp < 0) {
            throw new IllegalArgumentException("Invalid quiz attempt");
        }
    }

    public int percent() {
        return (int) Math.round(100.0 * correct / total);
    }
}
