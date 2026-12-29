package com.devlearn.service;

import com.devlearn.model.Course;
import com.devlearn.repository.CourseRepository;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

public final class CourseService {
    private final CourseRepository repository;

    public CourseService(CourseRepository repository) {
        this.repository = Objects.requireNonNull(repository);
    }

    public List<Course> courses() throws IOException {
        var courses = repository.load();
        if (courses == null || courses.isEmpty()) {
            throw new IOException("Course catalog is empty");
        }
        var courseIds = new HashSet<String>();
        var lessonIds = new HashSet<String>();
        for (var course : courses) {
            if (course == null) {
                throw new IOException("Missing course in catalog");
            }
            if (!courseIds.add(course.id())) {
                throw new IOException("Duplicate course ID: " + course.id());
            }
            for (var lesson : course.lessons()) {
                if (!lessonIds.add(lesson.id())) {
                    throw new IOException("Duplicate lesson ID: " + lesson.id());
                }
            }
        }
        return List.copyOf(courses);
    }
}
