package com.devlearn.model;

import java.util.List;

public record Course(String id, String title, String description, String difficulty, int minutes,
                     List<CourseModule> modules) {
    public Course {
        requireId(id);
        requireText(title, description, difficulty);
        if (minutes <= 0) {
            throw new IllegalArgumentException("Course duration must be positive");
        }
        modules = requiredList(modules, "modules");
    }

    public List<Lesson> lessons() {
        return modules.stream().flatMap(module -> module.lessons().stream()).toList();
    }

    static void requireId(String id) {
        if (id == null || !id.matches("[a-z][a-z0-9]*(?:-[a-z0-9]+)*")) {
            throw new IllegalArgumentException("Invalid catalog ID: " + id);
        }
    }

    static void requireText(String... values) {
        for (String value : values) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("Catalog text must not be blank");
            }
        }
    }

    static <T> List<T> requiredList(List<T> values, String name) {
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("Missing " + name);
        }
        return List.copyOf(values);
    }
}
