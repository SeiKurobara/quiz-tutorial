package com.devlearn.model;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;

public record Question(String id, QuestionType type, String prompt, List<String> options,
                       List<String> answers, String explanation) {
    public Question {
        if (id == null || !id.matches("[a-z0-9]+(?:-[a-z0-9]+)*")
                || prompt == null || prompt.isBlank() || explanation == null || explanation.isBlank()) {
            throw new IllegalArgumentException("Missing or invalid question details: " + id);
        }
        Objects.requireNonNull(type, "Question type");
        options = distinct(options);
        answers = distinct(answers);
        boolean valid = switch (type) {
            case TRUE_FALSE -> options.equals(List.of("True", "False")) && answers.size() == 1;
            case MULTIPLE_CHOICE -> options.size() >= 2 && answers.size() == 1;
            case MULTIPLE_SELECT -> answers.size() >= 2 && options.size() >= answers.size();
            case FILL_IN_THE_BLANK, COMMAND -> options.isEmpty() && !answers.isEmpty();
        };
        if (!valid || (!options.isEmpty() && !options.containsAll(answers))) {
            throw new IllegalArgumentException("Invalid answer key or options: " + id);
        }
    }

    private static List<String> distinct(List<String> values) {
        var copy = List.copyOf(values);
        if (copy.stream().anyMatch(s -> s.isBlank() || !s.equals(s.strip()))
                || new HashSet<>(copy).size() != copy.size()) {
            throw new IllegalArgumentException("Expected distinct, trimmed, nonempty values");
        }
        return copy;
    }
}
