package com.devlearn.service;

import com.devlearn.model.Course;
import com.devlearn.model.CourseModule;
import com.devlearn.model.Example;
import com.devlearn.model.Lesson;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CourseServiceTest {
    private Course course(String id, String lessonId) {
        var lesson = new Lesson(lessonId, "Location", "Find a path", "Print the path",
                List.of(new Example("pwd", "Show location")), "Wrong folder", "Check first",
                "Print the path", "Which command?", "pwd");
        return new Course(id, "Shell", "Intro", "Beginner", 5,
                List.of(new CourseModule("Paths", List.of(lesson))));
    }

    @Test
    void returnsAnImmutableOrderedSnapshot() throws IOException {
        var source = new ArrayList<>(List.of(course("b", "b-1"), course("a", "a-1")));
        var result = new CourseService(() -> source).courses();
        source.clear();
        assertEquals(List.of("b", "a"), result.stream().map(Course::id).toList());
        assertThrows(UnsupportedOperationException.class, result::clear);
    }

    @Test
    void rejectsDuplicateCourseOrLessonIdentities() {
        var first = course("a", "a-1");
        assertThrows(IOException.class, new CourseService(() -> List.of(first, first))::courses);
        assertThrows(IOException.class, new CourseService(() -> List.of(first, course("b", "a-1")))::courses);
    }

    @Test
    void rejectsIncompleteCatalogsAndPreservesReadFailures() {
        assertThrows(IOException.class, new CourseService(List::of)::courses);
        assertThrows(IOException.class, new CourseService(() -> null)::courses);
        assertThrows(IOException.class, new CourseService(() -> Collections.singletonList(null))::courses);
        var error = new IOException("Unavailable");
        var service = new CourseService(() -> { throw error; });
        assertSame(error, assertThrows(IOException.class, service::courses));
    }
}
