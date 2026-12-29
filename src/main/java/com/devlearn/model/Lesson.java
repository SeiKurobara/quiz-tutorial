package com.devlearn.model;

import java.util.List;

public record Lesson(String id, String title, String objective, String explanation,
                     List<Example> examples, String mistake, String tip, String practice,
                     String check, String answer) {
    public Lesson {
        Course.requireId(id);
        Course.requireText(title, objective, explanation, mistake, tip, practice, check, answer);
        examples = Course.requiredList(examples, "examples");
    }
}
