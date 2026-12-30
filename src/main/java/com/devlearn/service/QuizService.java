package com.devlearn.service;

import com.devlearn.model.Quiz;
import com.devlearn.quiz.QuizEvaluator;
import com.devlearn.repository.QuizRepository;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class QuizService {
    private final Map<String, Quiz> byCourse = new LinkedHashMap<>();

    public QuizService(QuizRepository repository) throws IOException {
        List<Quiz> quizzes = repository.load();
        if (quizzes == null || quizzes.isEmpty()) throw new IOException("No quizzes available");
        for (Quiz quiz : quizzes) {
            if (quiz == null || byCourse.putIfAbsent(quiz.courseId(), quiz) != null) {
                throw new IOException("Missing or duplicate course quiz");
            }
        }
    }

    public List<Quiz> quizzes() {
        return List.copyOf(byCourse.values());
    }

    public Quiz quiz(String courseId) {
        Quiz quiz = byCourse.get(courseId);
        if (quiz == null) throw new IllegalArgumentException("Unknown quiz: " + courseId);
        return quiz;
    }

    public QuizEvaluator.Result evaluate(String courseId, Map<String, List<String>> responses) {
        return evaluate(quiz(courseId), responses);
    }

    public QuizEvaluator.Result evaluate(Quiz quiz, Map<String, List<String>> responses) {
        return QuizEvaluator.evaluate(quiz, responses);
    }
}
