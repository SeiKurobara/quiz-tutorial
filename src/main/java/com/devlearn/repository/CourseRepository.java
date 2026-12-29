package com.devlearn.repository;

import com.devlearn.model.Course;

import java.io.IOException;
import java.util.List;

public interface CourseRepository {
    List<Course> load() throws IOException;
}
