package com.devlearn.service;

import com.devlearn.model.Course;
import com.devlearn.model.Lesson;
import com.devlearn.model.QuizAttempt;
import com.devlearn.model.UserProgress;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Only count progress for lessons still included in the installed catalog. */
public record LearningSummary(List<Course> courses, UserProgress progress, java.util.Set<String> exerciseIds,
                              com.devlearn.mastery.LearningPath path) {
    public LearningSummary(List<Course> courses, UserProgress progress) {
        this(courses, progress, courses.stream().flatMap(c -> c.lessons().stream())
                .map(Lesson::id).collect(java.util.stream.Collectors.toSet()), null);
    }
    public List<Lesson> lessons() {
        return courses.stream().flatMap(course -> course.lessons().stream()).toList();
    }

    public int completed(Course course) {
        return (int) course.lessons().stream().filter(l -> progress.lessons().contains(l.id())).count();
    }

    public int completed() {
        return courses.stream().mapToInt(this::completed).sum();
    }

    public int exercises() {
        return (int) exerciseIds.stream().filter(progress.exercises()::contains).count();
    }

    public String quizAverage() {
        var average = progress.attempts().stream().mapToInt(QuizAttempt::percent).average();
        return average.isEmpty() ? "—" : Math.round(average.getAsDouble()) + "%";
    }

    public List<Lesson> recent() {
        var installed = lessons();
        return progress.recent().stream().distinct()
                .flatMap(id -> installed.stream().filter(l -> l.id().equals(id))).limit(3).toList();
    }

    public Optional<Lesson> next() {
        var last = recent().stream().findFirst();
        Stream<Lesson> currentCourse = courses.stream()
                .filter(c -> last.filter(c.lessons()::contains).isPresent())
                .flatMap(c -> c.lessons().stream());
        return Stream.concat(last.stream(), Stream.concat(currentCourse, lessons().stream()))
                .filter(l -> path == null ? !progress.lessons().contains(l.id())
                        : path.unlocked(l.id()) && !path.cleared(l.id())).findFirst();
    }
}
