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
    @Test void englishItemsHaveOneVerifiableKeyAndCumulativeReviewsStayWithinTheirGates(@TempDir Path home) {
        var app = ApplicationContext.load(home);
        try (var progress = app.progress(); var settings = app.settings()) {
            var service = app.quizzes();
            var course = app.courses().stream().filter(c -> c.id().equals("english")).findFirst().orElseThrow();
            var registry = app.curriculum().english().orElseThrow();
            int total = 0;
            var previous = java.util.List.<String>of();
            for (var lesson : course.lessons()) {
                assertThat(app.roadmap().required(lesson.id())).as(lesson.id()).isEqualTo(previous);
                assertThat(app.roadmap().optional(lesson.id())).isFalse();
                previous = java.util.List.of(lesson.id());
                var quiz = app.curriculum().reviews().get(lesson.id());
                var examples = lesson.examples().stream().map(com.devlearn.model.Example::command).toList();
                for (var q : quiz.questions()) {
                    total++;
                    var source = service.sources(q).getFirst();
                    assertThat(source.lessonId()).isEqualTo(lesson.id());
                    assertThat(source.excerpt()).startsWith(q.answers().getFirst() + " — ");
                    var candidates = q.options().isEmpty() ? examples : q.options();
                    var accepted = candidates.stream().filter(answer -> service.evaluate(quiz,
                            Map.of(q.id(), java.util.List.of(answer))).correct() == 1).toList();
                    assertThat(accepted).as(q.id()).containsExactlyElementsOf(q.answers());
                    if (q.id().endsWith("-apply")) {
                        q.options().stream().filter(option -> !accepted.contains(option))
                                .forEach(option -> assertThat(q.explanation()).contains(option + " — "));
                    }
                }
            }
            assertThat(total).isEqualTo(368);
            var assessments = service.assessments().stream().filter(a -> a.quiz().courseId().equals("english")).toList();
            assertThat(assessments).hasSize(course.modules().size() + 7 + 1);
            for (var module : course.modules()) {
                var ids = module.lessons().stream().map(Lesson::id).toList();
                var review = assessments.stream().filter(a -> a.id().equals("module:" + ids.getFirst()))
                        .findFirst().orElseThrow();
                assertThat(review.required()).containsExactlyElementsOf(ids);
            }
            for (var assessment : assessments) {
                var required = assessment.required();
                assertThat(required).doesNotHaveDuplicates().allMatch(registry.lessons()::containsKey);
                var assessed = assessment.quiz().questions().stream()
                        .map(q -> service.sources(q).getFirst().lessonId()).distinct().toList();
                if (assessment.id().startsWith("exam:")) assertThat(assessed).hasSize(50);
                else assertThat(assessed).containsExactlyInAnyOrderElementsOf(required);
            }
        }
    }

    @Test
    void everyAssessmentUsesEvidenceFromItsOwnPrerequisites(@TempDir Path home) {
        var app = ApplicationContext.load(home);
        try (var progress = app.progress(); var settings = app.settings()) {
            var quizzes = app.quizzes();
            var prompts = new java.util.HashSet<String>();
            app.curriculum().reviews().forEach((id, quiz) -> {
                assertThat(quiz.questions()).hasSizeBetween(3, 5);
                for (var q : quiz.questions()) {
                    assertThat(prompts.add(q.prompt())).as(q.id()).isTrue();
                    assertThat(quizzes.sources(q)).isNotEmpty().allMatch(s -> s.lessonId().equals(id)
                            && !s.excerpt().isBlank());
                }
            });
            for (var quiz : quizzes.quizzes()) {
                for (var q : quiz.questions()) {
                    assertThat(prompts.add(q.prompt())).as(q.id()).isTrue();
                    assertThat(quizzes.sources(q)).isNotEmpty()
                            .allMatch(s -> app.curriculum().foundations().contains(s.lessonId()));
                }
            }
            assertThat(prompts).hasSize(1033);
            assertThat(app.roadmap().required("math-ratios")).containsExactly("math-add-integers");
            assertThat(app.roadmap().required("math-rates")).containsExactly("math-ratios");
            assertThat(quizzes.assessments()).extracting(a -> a.id()).doesNotHaveDuplicates();
            for (var assessment : quizzes.assessments()) {
                for (var q : assessment.quiz().questions()) {
                    assertThat(quizzes.sources(q)).as(q.id()).isNotEmpty()
                            .allMatch(s -> assessment.required().contains(s.lessonId()));
                }
            }
        }
    }

    @Test
    void refusesNewUntaughtFoundationOptionsAndChangedKeys(@TempDir Path home) {
        var app = ApplicationContext.load(home);
        try (var progress = app.progress(); var settings = app.settings()) {
            var catalog = app.curriculum();
            var bad = new com.devlearn.model.Question("linux-pwd", com.devlearn.model.QuestionType.MULTIPLE_CHOICE,
                    "Print a path", java.util.List.of("pwd", "chmod"), java.util.List.of("pwd"), "Explain");
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> new com.devlearn.quiz.QuizGuide(catalog,
                    java.util.List.of(new Quiz("linux", "Linux", java.util.List.of(bad)))))
                    .isInstanceOf(java.io.IOException.class).hasMessageContaining("Untaught foundation option");
            var reviews = new java.util.LinkedHashMap<>(catalog.reviews());
            var wrong = new com.devlearn.model.Question("linux-1-check", com.devlearn.model.QuestionType.FILL_IN_THE_BLANK,
                    "Logical path", java.util.List.of(), java.util.List.of("-P"), "Wrong case");
            reviews.put("linux-1", new Quiz("linux", "Path", java.util.List.of(wrong)));
            var altered = new com.devlearn.curriculum.Curriculum(catalog.courses(), catalog.reference(), catalog.exercises(),
                    reviews, catalog.foundations(), catalog.subjectQuizzes());
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> new com.devlearn.quiz.QuizGuide(altered, app.quizzes().quizzes()))
                    .isInstanceOf(java.io.IOException.class).hasMessageContaining("Unreviewed check");
        }
    }

    @Test
    void everyPublishedLessonHasASolvableLabAndEveryCourseHasAQuiz(@TempDir Path home) {
        var app = ApplicationContext.load(home);
        try (var progress = app.progress(); var settings = app.settings()) {
            assertThat(app.courses()).isNotEmpty();
            assertThat(app.quizzes().quizzes()).extracting(Quiz::courseId)
                    .containsExactlyInAnyOrderElementsOf(app.courses().stream().map(Course::id).toList());
            var lessons = new LearningSummary(app.courses(), progress.current()).lessons();
            assertThat(app.curriculum().reference()).hasSizeGreaterThanOrEqualTo(120);
            assertThat(app.curriculum().reviews().keySet()).containsExactlyInAnyOrderElementsOf(
                    lessons.stream().map(Lesson::id).toList());
            assertThat(app.practice().exercises()).extracting(PracticeService.Exercise::lessonId)
                    .containsOnlyElementsOf(lessons.stream().map(Lesson::id).toList());
            var solutions = Map.ofEntries(
                    Map.entry("linux-1", "pwd"), Map.entry("linux-2", "ls -A"),
                    Map.entry("linux-3", "cd src"), Map.entry("linux-4", "mkdir docs"),
                    Map.entry("git-1", "git status"), Map.entry("git-2", "git add README.md"),
                    Map.entry("git-3", "git diff --staged"), Map.entry("git-4", "git commit -m \"Update docs\""),
                    Map.entry("docker-1", "docker version"), Map.entry("docker-2", "docker image ls"),
                    Map.entry("docker-3", "docker ps -a"), Map.entry("docker-4", "docker start web"));
            for (var lesson : lessons) {
                var labs = app.practice().exercises().stream().filter(e -> e.lessonId().equals(lesson.id())).toList();
                assertThat(labs).as(lesson.id()).hasSizeGreaterThanOrEqualTo(2);
                var examples = lesson.examples().stream().map(com.devlearn.model.Example::command).toList();
                assertThat(examples).as(lesson.id()).hasSizeGreaterThanOrEqualTo(5).doesNotHaveDuplicates();
                for (var lab : labs) {
                    var session = app.practice().start(lab.id());
                    if (lab.engine().equals("project")) {
                        assertThat(session.run(lab.answers().getLast()).error()).isTrue();
                        for (int i = 0; i < lab.answers().size(); i++) {
                            var result = session.run(lab.answers().get(i));
                            assertThat(result.error()).as(lab.id()).isFalse();
                            assertThat(result.solved()).isEqualTo(i == lab.answers().size() - 1);
                        }
                        assertThat(session.run("again").error()).isTrue();
                        session.reset();
                        assertThat(session.run(lab.answers().getLast()).solved()).isFalse();
                        continue;
                    }
                    String answer = solutions.getOrDefault(lab.id(), lab.answers().getFirst());
                    if (!lab.engine().equals("decoder")) assertThat(examples).as(lab.id()).contains(answer);
                    assertThat(session.run(answer).solved()).as(lab.id()).isTrue();
                }
            }
        }
    }
}
