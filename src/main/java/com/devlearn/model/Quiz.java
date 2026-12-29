package com.devlearn.model;

import java.util.HashSet;
import java.util.List;

public record Quiz(String courseId, String title, List<Question> questions) {
    public Quiz {
        if (courseId == null || !courseId.matches("[a-z0-9]+(?:-[a-z0-9]+)*")
                || title == null || title.isBlank() || questions == null || questions.isEmpty()) {
            throw new IllegalArgumentException("Invalid quiz: " + courseId);
        }
        questions = List.copyOf(questions);
        var ids = new HashSet<String>();
        var prompts = new HashSet<String>();
        for (Question question : questions) {
            if (!ids.add(question.id()) || !prompts.add(question.prompt().strip())) {
                throw new IllegalArgumentException("Duplicate question: " + question.id());
            }
        }
    }
}
