package com.devlearn.model;

import java.util.List;

public record CourseModule(String title, List<Lesson> lessons) {
    public CourseModule {
        Course.requireText(title);
        lessons = Course.requiredList(lessons, "lessons");
    }
}
