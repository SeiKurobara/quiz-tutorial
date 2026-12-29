package com.devlearn.quiz;

import com.devlearn.model.Question;
import com.devlearn.model.QuestionType;
import com.devlearn.model.Quiz;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

public final class QuizEvaluator {
    private QuizEvaluator() {}

    public record Review(Question question, List<String> response, boolean correct) {
        public Review {
            response = List.copyOf(response);
        }
    }

    public record Result(List<Review> reviews) {
        public Result {
            reviews = List.copyOf(reviews);
        }

        public int correct() {
            return (int) reviews.stream().filter(Review::correct).count();
        }

        public int total() {
            return reviews.size();
        }

        public int percent() {
            return (int) Math.round(100.0 * correct() / total());
        }
    }

    public static Result evaluate(Quiz quiz, Map<String, List<String>> responses) {
        var unknown = new HashSet<>(responses.keySet());
        quiz.questions().forEach(question -> unknown.remove(question.id()));
        if (!unknown.isEmpty()) throw new IllegalArgumentException("Unknown question IDs: " + unknown);
        return new Result(quiz.questions().stream().map(question -> {
            var response = responses.getOrDefault(question.id(), List.of());
            return new Review(question, response, matches(question, response));
        }).toList());
    }

    private static boolean matches(Question question, List<String> response) {
        if (question.type() == QuestionType.MULTIPLE_SELECT) {
            return response.size() == question.answers().size() && response.containsAll(question.answers());
        }
        // Text keys may list equivalent commands. Preserve case and internal whitespace.
        return response.size() == 1 && question.answers().contains(response.getFirst().strip());
    }
}
