package com.devlearn.service;

import com.devlearn.model.QuizAttempt;
import com.devlearn.model.UserProgress;
import com.devlearn.repository.ProgressRepository;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class ProgressService implements AutoCloseable {
    private final ProgressRepository repository;
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private volatile UserProgress progress;
    private volatile String warning = "";
    private volatile Consumer<String> listener = message -> {};

    public ProgressService(ProgressRepository repository) {
        this.repository = Objects.requireNonNull(repository);
        try {
            progress = repository.load();
            if (repository.recoveredFromBackup()) {
                warning = "Progress recovered from backup.";
            }
        } catch (IOException | SecurityException failure) {
            progress = UserProgress.empty();
            warning = "Could not load saved progress.";
        }
    }

    public UserProgress current() {
        return progress;
    }

    public String warning() {
        return warning;
    }

    public void setWarningListener(Consumer<String> listener) {
        this.listener = Objects.requireNonNull(listener);
    }

    public synchronized void visit(String lessonId) {
        var recent = new ArrayList<>(progress.recent());
        recent.remove(lessonId);
        recent.addFirst(lessonId);
        updateLearning(progress.lessons(),progress.exercises(),progress.attempts(),recent,progress.unassisted());
    }

    public synchronized void completeLesson(String lessonId) {
        var lessons = new HashSet<>(progress.lessons());
        lessons.add(lessonId);
        updateLearning(lessons,progress.exercises(),progress.attempts(),progress.recent(),progress.unassisted());
    }

    public synchronized void completeExercise(String exerciseId) {
        completeExercise(exerciseId, false);
    }

    public synchronized void completeExercise(String exerciseId, boolean withoutHints) {
        var exercises = new HashSet<>(progress.exercises());
        exercises.add(exerciseId);
        var solo = new HashSet<>(progress.unassisted());
        if (withoutHints) solo.add(exerciseId);
        updateLearning(progress.lessons(),exercises,progress.attempts(),progress.recent(),solo);
    }

    public synchronized void record(QuizAttempt attempt) {
        Objects.requireNonNull(attempt);
        var attempts = new ArrayList<>(progress.attempts());
        if (attempts.stream().noneMatch(existing -> existing.id().equals(attempt.id()))) {
            attempts.add(attempt);
        }
        updateLearning(progress.lessons(),progress.exercises(),attempts,progress.recent(),progress.unassisted());
    }

    private void updateLearning(java.util.Set<String> lessons,java.util.Set<String> exercises,
                                java.util.List<QuizAttempt> attempts,java.util.List<String> recent,java.util.Set<String> solo) {
        update(new UserProgress(lessons,exercises,attempts,recent,solo,progress.gitSkills(),progress.linuxSkills(),
                progress.dockerSkills(),progress.studyReviews(),progress.englishDiagnostic()));
    }

    public synchronized void recordEnglishDiagnostic(java.util.Map<String, UserProgress.DiagnosticResult> results) {
        update(new UserProgress(progress.lessons(),progress.exercises(),progress.attempts(),progress.recent(),
                progress.unassisted(),progress.gitSkills(),progress.linuxSkills(),progress.dockerSkills(),
                progress.studyReviews(),results));
    }

    public synchronized void recordStudyReview(QuizAttempt attempt) {
        var reviews = new ArrayList<>(progress.studyReviews());
        if (reviews.stream().noneMatch(a -> a.id().equals(attempt.id()))) reviews.add(attempt);
        update(new UserProgress(progress.lessons(),progress.exercises(),progress.attempts(),progress.recent(),
                progress.unassisted(),progress.gitSkills(),progress.linuxSkills(),progress.dockerSkills(),reviews,progress.englishDiagnostic()));
    }

    public synchronized void recordGitSkill(String id) {
        var skills = new HashSet<>(progress.gitSkills());
        skills.add(id);
        update(new UserProgress(progress.lessons(),progress.exercises(),progress.attempts(),progress.recent(),
                progress.unassisted(),skills,progress.linuxSkills(),progress.dockerSkills(),progress.studyReviews(),progress.englishDiagnostic()));
    }

    public synchronized void recordLinuxSkill(String id) {
        var skills = new HashSet<>(progress.linuxSkills());
        skills.add(id);
        update(new UserProgress(progress.lessons(),progress.exercises(),progress.attempts(),progress.recent(),
                progress.unassisted(),progress.gitSkills(),skills,progress.dockerSkills(),progress.studyReviews(),progress.englishDiagnostic()));
    }

    public synchronized void recordDockerSkill(String id) {
        var skills = new HashSet<>(progress.dockerSkills());
        skills.add(id);
        update(new UserProgress(progress.lessons(),progress.exercises(),progress.attempts(),progress.recent(),
                progress.unassisted(),progress.gitSkills(),progress.linuxSkills(),skills,progress.studyReviews(),progress.englishDiagnostic()));
    }

    private void update(UserProgress next) {
        if (!next.equals(progress) || !warning.isEmpty()) {
            enqueue(next, false);
        }
    }

    public synchronized void reset() {
        enqueue(UserProgress.empty(), true);
    }

    private void enqueue(UserProgress next, boolean reset) {
        if (writer.isShutdown()) {
            throw new IllegalStateException("Progress service closed");
        }
        progress = next;
        writer.execute(() -> {
            String message = "";
            try {
                if (reset) {
                    repository.reset();
                } else {
                    repository.save(next);
                }
            } catch (IOException | SecurityException failure) {
                message = "Could not save progress. Changes may be lost on exit.";
            }
            if (!warning.equals(message)) {
                warning = message;
                listener.accept(message);
            }
        });
    }

    public static int percent(int completed, int total) {
        return total <= 0 ? 0 : (int) Math.round(100.0 * Math.clamp(completed, 0, total) / total);
    }

    @Override
    public synchronized void close() {
        writer.shutdown();
    }

    public boolean awaitShutdown(long timeout, TimeUnit unit) throws InterruptedException {
        return writer.awaitTermination(timeout, unit);
    }
}
