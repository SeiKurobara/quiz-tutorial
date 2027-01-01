package com.devlearn.quiz;

import com.devlearn.model.Question;
import com.devlearn.model.EnglishAnswer;
import com.devlearn.model.MathAnswer;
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
        if (response.size() != 1) return false;
        String value = response.getFirst().strip();
        if (question.type() == QuestionType.FILL_IN_THE_BLANK && question.id().startsWith("math-"))
            return question.answers().stream().anyMatch(key -> MathAnswer.matches(key, response.getFirst()));
        if (question.answers().contains(value)) return true;
        if (question.type() == QuestionType.COMMAND) {
            // Never collapse quoted spaces, escapes or tabs that could change an argument.
            return question.answers().stream().anyMatch(key -> simple(key) && simple(value)
                    && key.replaceAll(" +", " ").equals(value.replaceAll(" +", " ")));
        }
        if (question.type() != QuestionType.FILL_IN_THE_BLANK) return false;
        if (question.id().startsWith("english-")) return question.answers().stream()
                .anyMatch(key -> EnglishAnswer.matches(question.id(), key, value));
        return question.answers().stream().anyMatch(key -> switch (key) {
            case "host", "token", "top-k", "tab", "tcp", "first", "last", "network", "base", "Server" ->
                    key.equalsIgnoreCase(value);
            default -> false;
        });
    }

    private static boolean simple(String value) {
        return value.matches("[a-zA-Z0-9 ./_:=@-]+");
    }
}
