package com.devlearn.practice;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.List;

public final class PracticeService {
    public record Exercise(String id, String title, String goal, String hint) {
        @Override public String toString() {
            return title;
        }
    }

    private final List<Exercise> exercises;

    public PracticeService() throws IOException {
        try (var stream = PracticeService.class.getResourceAsStream("/exercises/labs.json")) {
            if (stream == null) throw new IOException("Missing practice labs");
            var labs = new ObjectMapper().readValue(stream, Exercise[].class);
            if (labs == null || labs.length == 0) throw new IOException("Empty practice catalog");
            var ids = new java.util.HashSet<String>();
            for (var lab : labs) {
                if (lab == null || lab.id() == null || !lab.id().matches("(linux|git|docker)-[1-4]")
                        || !ids.add(lab.id()) || lab.title() == null || lab.title().isBlank()
                        || lab.goal() == null || lab.goal().isBlank() || lab.hint() == null || lab.hint().isBlank()) {
                    throw new IOException("Invalid or duplicate exercise");
                }
            }
            exercises = List.of(labs);
        }
    }

    public List<Exercise> exercises() {
        return exercises;
    }

    public PracticeSession start(String lessonId) {
        return exercises.stream().filter(e -> e.id().equals(lessonId)).findFirst()
                .map(PracticeSession::new)
                .orElseThrow(() -> new IllegalArgumentException("Unknown lab: " + lessonId));
    }
}
