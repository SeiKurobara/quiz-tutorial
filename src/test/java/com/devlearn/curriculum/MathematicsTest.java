package com.devlearn.curriculum;

import com.devlearn.model.MathAnswer;
import com.devlearn.practice.PracticeService;
import com.devlearn.quiz.QuizEvaluator;
import com.devlearn.repository.local.JsonCourseRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class MathematicsTest {
    @Test void exactEquivalenceDoesNotRoundOrEvaluateExpressions() {
        for (String value : List.of(" 2 / 4 ", "+.50", "50.0%", "00005/10"))
            assertThat(MathAnswer.matches("1/2", value)).as(value).isTrue();
        assertThat(MathAnswer.matches("-1/8", "-12.5%")).isTrue();
        assertThat(MathAnswer.matches("1/3", "0.3333333333333333333333333")).isFalse();
        for (String value : List.of("", "0/0", "1/00", "1e9", "1+1", "50%%", "1/2%", "0".repeat(65)))
            assertThat(MathAnswer.matches("0", value)).as(value).isFalse();
    }

    @Test void feedbackDistinguishesNotationFromValueErrors() {
        assertThat(MathAnswer.feedback("75%", "75", "")).contains("% sign");
        assertThat(MathAnswer.feedback("0.08", ".8", "")).contains("factor of ten");
        assertThat(MathAnswer.feedback("1/2", "3/0", "")).contains("zero");
        assertThat(MathAnswer.feedback("1/2", "0.4", "Compare")).isEqualTo("Compare");
    }

    @Test void arithmeticHasIndependentFoundationsAndConsistentPracticeAndGrading() throws Exception {
        var catalog = Curriculum.load(new JsonCourseRepository().load());
        var math = catalog.courses().stream().filter(c -> c.id().equals("math")).findFirst().orElseThrow();
        assertThat(math.lessons()).hasSize(14);
        assertThat(catalog.foundations().stream().filter(id -> id.startsWith("math-")))
                .containsExactlyInAnyOrder("math-place", "math-change", "math-groups", "math-share");
        var practice = new PracticeService(catalog.exercises());
        var labs = practice.exercises().stream().filter(e -> e.engine().equals("math")).toList();
        assertThat(labs).hasSize(28);
        for (var lab : labs) {
            var quiz = catalog.reviews().get(lab.lessonId());
            var item = quiz.questions().stream().filter(q -> q.prompt().equals(lab.goal())).findFirst().orElseThrow();
            var session = practice.start(lab.id());
            assertThat(session.run("0/0").solved()).isFalse();
            assertThat(session.run(item.answers().getFirst()).solved()).isTrue();
        }
        var quiz = catalog.reviews().get("math-percent");
        var answers = Map.of("math-percent-check", List.of("6/8"), "math-percent-recall-1", List.of(".5"),
                "math-percent-recall-2", List.of("20"), "math-percent-match", List.of("0.05"));
        assertThat(QuizEvaluator.evaluate(quiz, answers).correct()).isEqualTo(2);
    }

    @Test void comparisonsPreserveLabelsAndRejectReversedOrPartToWholeAnswers() throws Exception {
        var catalog = Curriculum.load(new JsonCourseRepository().load());
        var ratios = catalog.reviews().get("math-ratios");
        var rates = catalog.reviews().get("math-rates");
        for (var q : ratios.questions()) {
            assertThat(q.prompt()).contains("red", "blue").doesNotContain("pages", "minutes");
        }
        for (var q : rates.questions()) {
            assertThat(q.prompt()).contains("pages", "minute");
            if (!q.id().endsWith("-match")) assertThat(q.prompt()).contains("pages per minute");
        }
        assertThat(QuizEvaluator.evaluate(ratios, Map.of("math-ratios-recall-1", List.of("6/15"),
                "math-ratios-recall-2", List.of("6/9"), "math-ratios-check", List.of("40%"),
                "math-ratios-match", List.of("5/4"))).correct()).isEqualTo(2);
        assertThat(QuizEvaluator.evaluate(rates, Map.of("math-rates-recall-1", List.of("1/4"),
                "math-rates-recall-2", List.of("5/2"), "math-rates-check", List.of("7"),
                "math-rates-match", List.of("4.5"))).correct()).isEqualTo(3);
    }

    @Test void equivalentDistractorsCannotBePublished() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Topic("math-bad", "Test", "Title", "Meaning",
                "Story", "https://example.org", "Intro", List.of(List.of("2/4", "First"), List.of("50%", "Second")),
                "Mistake", "Tip", List.of(List.of("Prompt", "2/4", "Explain", "Hint")), List.of("Check", "50%", "Why")))
                .withMessageContaining("equivalent");
    }
}
