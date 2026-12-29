package com.devlearn.service;

import com.devlearn.model.Question;
import com.devlearn.model.QuestionType;
import com.devlearn.model.Quiz;
import com.devlearn.repository.local.JsonQuizRepository;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class QuizServiceTest {
    @Test
    void bundledQuizzesHaveReviewedKeysAndExplanations() throws IOException {
        var service = new QuizService(new JsonQuizRepository());
        assertThat(service.quizzes()).extracting(Quiz::courseId).containsExactly("linux", "git", "docker");
        var keys = Map.of(
                "linux", Map.of("linux-pwd", List.of("pwd"), "linux-hidden", List.of("True"),
                        "linux-cd", List.of("cd"), "linux-mkdir", List.of("mkdir docs"),
                        "linux-list", List.of("src", ".env")),
                "git", Map.of("git-status", List.of("git status"), "git-add", List.of("False"),
                        "git-diff", List.of("--staged"), "git-commit", List.of("git commit -m \"Update docs\""),
                        "git-inspect", List.of("git diff --staged", "git status")),
                "docker", Map.of("docker-version", List.of("docker version"), "docker-images", List.of("False"),
                        "docker-all", List.of("-a"), "docker-start", List.of("docker start web"),
                        "docker-list", List.of("docker ps -a", "docker ps --all")));
        keys.forEach((course, answers) -> {
            var quiz = service.quiz(course);
            assertThat(quiz.questions()).extracting(Question::type).containsExactlyInAnyOrder(QuestionType.values());
            assertThat(quiz.questions()).allSatisfy(q -> assertThat(q.explanation()).isNotBlank());
            assertThat(service.evaluate(course, answers).percent()).isEqualTo(100);
            assertThat(service.evaluate(course, Map.of()).percent()).isZero();
        });
        assertThat(service.evaluate("git", Map.of("git-diff", List.of("--cached"),
                "git-commit", List.of("git commit -m 'Update docs'"))).correct()).isEqualTo(2);
        assertThatThrownBy(() -> service.quiz("missing")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsEmptyAndDuplicateCourseData() throws IOException {
        Quiz quiz = new JsonQuizRepository().load().getFirst();
        assertThatThrownBy(() -> new QuizService(List::of)).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> new QuizService(() -> List.of(quiz, quiz))).isInstanceOf(IOException.class);
    }
}
