package com.devlearn.service;

import com.devlearn.model.Lesson;
import com.devlearn.model.UserProgress;
import com.devlearn.repository.local.JsonCourseRepository;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class LearningSummaryTest {
    @Test
    void resumesCurrentCourseAndIgnoresRetiredContent() throws IOException {
        var courses = new CourseService(new JsonCourseRepository()).courses();
        var progress = new UserProgress(Set.of("retired", "git-1"), Set.of("git-2", "retired"),
                List.of(), List.of("retired", "git-1", "linux-1"));
        var summary = new LearningSummary(courses, progress);
        assertThat(summary.completed()).isOne();
        assertThat(summary.exercises()).isOne();
        assertThat(summary.recent()).extracting(Lesson::id).containsExactly("git-1", "linux-1");
        assertThat(summary.next().orElseThrow().id()).isEqualTo("git-2");
        var done = summary.lessons().stream().map(Lesson::id).collect(Collectors.toSet());
        assertThat(new LearningSummary(courses, new UserProgress(done, Set.of(), List.of(), List.of()))
                .next()).isEmpty();
    }
}
