package com.devlearn.service;

import com.devlearn.app.ApplicationContext;
import com.devlearn.model.Course;
import com.devlearn.model.Lesson;
import com.devlearn.model.Quiz;
import com.devlearn.practice.PracticeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ContentIT {
    @Test
    void everyPublishedLessonHasASolvableLabAndEveryCourseHasAQuiz(@TempDir Path home) {
        var app = ApplicationContext.load(home);
        try (var progress = app.progress(); var settings = app.settings()) {
            assertThat(app.courses()).isNotEmpty();
            assertThat(app.quizzes().quizzes()).extracting(Quiz::courseId)
                    .containsExactlyInAnyOrderElementsOf(app.courses().stream().map(Course::id).toList());
            var lessons = new LearningSummary(app.courses(), progress.current()).lessons();
            assertThat(app.practice().exercises()).extracting(PracticeService.Exercise::id)
                    .containsExactlyInAnyOrderElementsOf(lessons.stream().map(Lesson::id).toList());
            var solutions = Map.ofEntries(
                    Map.entry("linux-1", "pwd"), Map.entry("linux-2", "ls -A"),
                    Map.entry("linux-3", "cd src"), Map.entry("linux-4", "mkdir docs"),
                    Map.entry("git-1", "git status"), Map.entry("git-2", "git add README.md"),
                    Map.entry("git-3", "git diff --staged"), Map.entry("git-4", "git commit -m \"Update docs\""),
                    Map.entry("docker-1", "docker version"), Map.entry("docker-2", "docker image ls"),
                    Map.entry("docker-3", "docker ps -a"), Map.entry("docker-4", "docker start web"));
            for (var lesson : lessons) {
                var session = app.practice().start(lesson.id());
                assertThat(session.run(solutions.get(lesson.id())).solved()).as(lesson.title()).isTrue();
            }
        }
    }
}
