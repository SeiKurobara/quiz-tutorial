package com.devlearn.model;

import java.util.List;
import java.util.Map;
import java.util.Set;

public record UserProgress(Set<String> lessons, Set<String> exercises,
                           List<QuizAttempt> attempts, List<String> recent, Set<String> unassisted,
                           Set<String> gitSkills, Set<String> linuxSkills, Set<String> dockerSkills,
                           List<QuizAttempt> studyReviews, Map<String, DiagnosticResult> englishDiagnostic) {
    public enum DiagnosticResult { MATCHED, REVIEW, UNSURE }

    public UserProgress(Set<String> lessons, Set<String> exercises, List<QuizAttempt> attempts, List<String> recent,
                        Set<String> unassisted, Set<String> gitSkills, Set<String> linuxSkills, Set<String> dockerSkills,
                        List<QuizAttempt> studyReviews) {
        this(lessons, exercises, attempts, recent, unassisted, gitSkills, linuxSkills, dockerSkills, studyReviews, Map.of());
    }
    public UserProgress(Set<String> lessons, Set<String> exercises, List<QuizAttempt> attempts, List<String> recent,
                        Set<String> unassisted, Set<String> gitSkills, Set<String> linuxSkills, Set<String> dockerSkills) {
        this(lessons,exercises,attempts,recent,unassisted,gitSkills,linuxSkills,dockerSkills,List.of());
    }
    public UserProgress(Set<String> lessons, Set<String> exercises, List<QuizAttempt> attempts, List<String> recent,
                        Set<String> unassisted, Set<String> gitSkills, Set<String> linuxSkills) {
        this(lessons,exercises,attempts,recent,unassisted,gitSkills,linuxSkills,Set.of());
    }
    public UserProgress(Set<String> lessons, Set<String> exercises, List<QuizAttempt> attempts, List<String> recent,
                        Set<String> unassisted, Set<String> gitSkills) {
        this(lessons,exercises,attempts,recent,unassisted,gitSkills,Set.of());
    }
    public UserProgress(Set<String> lessons, Set<String> exercises, List<QuizAttempt> attempts, List<String> recent,
                        Set<String> unassisted) {
        this(lessons,exercises,attempts,recent,unassisted,Set.of());
    }
    public UserProgress(Set<String> lessons, Set<String> exercises, List<QuizAttempt> attempts, List<String> recent) {
        this(lessons, exercises, attempts, recent, Set.of());
    }
    public UserProgress {
        englishDiagnostic = Map.copyOf(englishDiagnostic);
        if (englishDiagnostic.keySet().stream().anyMatch(id -> !id.matches("english-[a-z0-9-]+")))
            throw new IllegalArgumentException("Invalid English diagnostic topic");
        lessons = Set.copyOf(lessons);
        exercises = Set.copyOf(exercises);
        unassisted = Set.copyOf(unassisted);
        gitSkills = Set.copyOf(gitSkills);
        linuxSkills = Set.copyOf(linuxSkills);
        dockerSkills = Set.copyOf(dockerSkills);
        if (dockerSkills.stream().anyMatch(String::isBlank)) throw new IllegalArgumentException("Invalid Docker skill");
        if (linuxSkills.stream().anyMatch(String::isBlank)) throw new IllegalArgumentException("Invalid Linux skill");
        if (gitSkills.stream().anyMatch(String::isBlank)) throw new IllegalArgumentException("Invalid Git skill");
        if (!exercises.containsAll(unassisted)) throw new IllegalArgumentException("Unknown unassisted exercise");
        attempts = List.copyOf(attempts);
        studyReviews = List.copyOf(studyReviews);
        if (studyReviews.stream().anyMatch(a -> !a.courseId().startsWith("topic:"))
                || studyReviews.stream().map(QuizAttempt::id).distinct().count()!=studyReviews.size())
            throw new IllegalArgumentException("Invalid study reviews");
        recent = List.copyOf(recent);
        if (lessons.stream().anyMatch(String::isBlank) || exercises.stream().anyMatch(String::isBlank)
                || recent.stream().anyMatch(String::isBlank) || Set.copyOf(recent).size() != recent.size()
                || attempts.stream().map(QuizAttempt::id).distinct().count() != attempts.size()) {
            throw new IllegalArgumentException("Invalid progress identifiers");
        }
    }

    public static UserProgress empty() {
        return new UserProgress(Set.of(), Set.of(), List.of(), List.of());
    }
}
