package com.devlearn.quiz;

import com.devlearn.model.Question;
import com.devlearn.model.QuestionType;
import com.devlearn.model.Quiz;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.*;

class QuizEvaluatorTest {
    @Test
    void acceptsOrdinaryWordCaseAndSimpleSpacingButPreservesFlagsAndQuotedText() {
        var quiz = new Quiz("sample", "Recall", List.of(
                new Question("word", QuestionType.FILL_IN_THE_BLANK, "Role", List.of(), List.of("host"), "Application"),
                new Question("flag", QuestionType.FILL_IN_THE_BLANK, "Flag", List.of(), List.of("-D"), "All copies"),
                new Question("simple", QuestionType.COMMAND, "Physical path", List.of(), List.of("pwd -P"), "Physical"),
                new Question("quoted", QuestionType.COMMAND, "Directory", List.of(), List.of("cd 'a b'"), "One space")));
        var result = QuizEvaluator.evaluate(quiz, Map.of("word", List.of("Host"), "flag", List.of("-d"),
                "simple", List.of("pwd   -P"), "quoted", List.of("cd 'a  b'")));
        assertThat(result.reviews()).extracting(QuizEvaluator.Review::correct).containsExactly(true, false, true, false);
    }

    @Test
    void scoresSevenOutOfTenByIdAndSnapshotsAnswersInQuestionOrder() {
        var questions = IntStream.rangeClosed(1, 10).mapToObj(i ->
                new Question("q" + i, QuestionType.COMMAND, "Command " + i, List.of(),
                        List.of("cmd " + i), "Explanation " + i)).toList();
        var responses = new HashMap<String, List<String>>();
        for (int i = 7; i > 0; i--) responses.put("q" + i, new ArrayList<>(List.of(" cmd " + i + " ")));
        responses.put("q8", List.of("cmd 9"));
        responses.put("q9", List.of("CMD 9"));
        var result = QuizEvaluator.evaluate(new Quiz("test", "Commands", questions), responses);
        responses.get("q1").clear();
        assertThat(result.correct()).isEqualTo(7);
        assertThat(result.total()).isEqualTo(10);
        assertThat(result.percent()).isEqualTo(70);
        assertThat(result.reviews()).extracting(QuizEvaluator.Review::question).containsExactlyElementsOf(questions);
        assertThat(result.reviews().getFirst().response()).containsExactly(" cmd 1 ");
        assertThat(result.reviews().getLast().response()).isEmpty();
        assertThat(result.reviews().getLast().correct()).isFalse();
    }

    @Test
    void requiresExactSetWithoutDuplicatesAndRejectsStrayQuestionIds() {
        var question = new Question("q", QuestionType.MULTIPLE_SELECT, "Select", List.of("a", "b", "c"),
                List.of("b", "a"), "Why");
        var quiz = new Quiz("test", "Quiz", List.of(question));
        assertThat(QuizEvaluator.evaluate(quiz, Map.of("q", List.of("a", "b"))).percent()).isEqualTo(100);
        for (var wrong : List.of(List.of("a"), List.of("b", "b"), List.of("a", "b", "b"), List.of("a", "b", "c"))) {
            assertThat(QuizEvaluator.evaluate(quiz, Map.of("q", wrong)).correct()).isZero();
        }
        assertThatThrownBy(() -> QuizEvaluator.evaluate(quiz, Map.of("other", List.of("a"))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
