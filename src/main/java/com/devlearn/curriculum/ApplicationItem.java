package com.devlearn.curriculum;

import com.devlearn.model.Question;
import com.devlearn.model.QuestionType;
import com.devlearn.model.Quiz;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Apply an example to a new context, without introducing unreferenced options. */
record ApplicationItem(String lesson, String prompt, List<String> choices, String answer, String explanation) {
    void attach(Map<String, Quiz> reviews, Map<String, Topic> topics) {
        var quiz = reviews.get(lesson);
        if (quiz == null || !"english".equals(quiz.courseId())
                || quiz.questions().stream().anyMatch(q -> q.id().equals(lesson + "-apply")
                        || q.answers().stream().anyMatch(answer::equalsIgnoreCase))
                || !topics.get(lesson).examples().stream().map(List::getFirst).toList().containsAll(choices)) {
            throw new IllegalArgumentException("Invalid application evidence: " + lesson);
        }
        var questions = new ArrayList<>(quiz.questions());
        var contrast = topics.get(lesson).examples().stream()
                .filter(row -> choices.contains(row.getFirst()) && !answer.equals(row.getFirst()))
                .map(row -> row.getFirst() + " — " + row.getLast())
                .collect(java.util.stream.Collectors.joining("\n"));
        questions.add(new Question(lesson + "-apply", QuestionType.MULTIPLE_CHOICE,
                prompt, choices, List.of(answer), explanation + "\n\nCompare the other examples:\n" + contrast));
        reviews.put(lesson, new Quiz(quiz.courseId(), quiz.title(), questions));
    }
}
