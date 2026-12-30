package com.devlearn.mastery;

import com.devlearn.model.Course;
import com.devlearn.model.Lesson;
import com.devlearn.model.QuizAttempt;
import com.devlearn.model.UserProgress;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/** A snapshot derived solely from the installed catalog and saved results. */
public record Mastery(List<Track> tracks, int xp, List<Badge> badges) {
    public static final int PASS = 80;
    public static final int LESSON_XP = 10, LAB_XP = 20, QUIZ_XP = 50;

    public record Badge(String title, String goal, boolean earned) {}
    public record Review(Lesson lesson, String reason) {}
    public record Step(Lesson lesson, boolean read, List<String> labs, int done) {
        public boolean complete() {
            return read && done == labs.size();
        }
    }

    public record Track(Course course, List<Step> steps, int lessonsDone, int labsDone,
                        int labsTotal, OptionalInt best) {
        public boolean passed() {
            return best.orElse(0) >= PASS;
        }

        public int percent() {
            int completed = lessonsDone + labsDone + (passed() ? 1 : 0);
            return 100 * completed / (steps.size() + labsTotal + 1);
        }

        public boolean mastered() {
            return percent() == 100;
        }

        private Review next() {
            for (var step : steps) {
                if (!step.read()) return new Review(step.lesson(), "Continue the lesson path");
                if (!step.complete()) return new Review(step.lesson(), "Practice the remaining labs");
            }
            return new Review(steps.getFirst().lesson(), "Refresh before your first quiz");
        }
    }

    public static Mastery from(List<Course> courses, UserProgress progress, Map<String, List<String>> ids) {
        var tracks = courses.stream().map(course -> {
            var steps = course.lessons().stream().map(lesson -> {
                var labs = ids.getOrDefault(lesson.id(), List.of()).stream().distinct().toList();
                int done = (int) labs.stream().filter(progress.exercises()::contains).count();
                return new Step(lesson, progress.lessons().contains(lesson.id()), labs, done);
            }).toList();
            var labs = steps.stream().flatMap(s -> s.labs().stream()).distinct().toList();
            var best = progress.attempts().stream().filter(a -> a.courseId().equals(course.id()))
                    .mapToInt(QuizAttempt::percent).max();
            return new Track(course, steps, (int) steps.stream().filter(Step::read).count(),
                    (int) labs.stream().filter(progress.exercises()::contains).count(), labs.size(), best);
        }).toList();

        int lessons = tracks.stream().mapToInt(Track::lessonsDone).sum();
        int labs = (int) tracks.stream().flatMap(t -> t.steps().stream()).flatMap(s -> s.labs().stream())
                .distinct().filter(progress.exercises()::contains).count();
        int passed = (int) tracks.stream().filter(Track::passed).count();
        int mastered = (int) tracks.stream().filter(Track::mastered).count();
        return new Mastery(tracks, lessons * LESSON_XP + labs * LAB_XP + passed * QUIZ_XP, List.of(
                new Badge("First steps", "Finish a lesson", lessons > 0),
                new Badge("Hands on", "Solve a lab", labs > 0),
                new Badge("Quiz ace", "Score at least " + PASS + "%", passed > 0),
                new Badge("Specialist", "Master one course", mastered > 0),
                new Badge("All-rounder", "Master every course", mastered > 0 && mastered == tracks.size())));
    }

    public Optional<Review> review() {
        // Quiz results are course-level; don't infer which questions were missed.
        return tracks.stream().filter(t -> t.best().isPresent() && !t.passed())
                .min(Comparator.comparingInt(t -> t.best().getAsInt()))
                .map(t -> new Review(t.steps().stream().filter(s -> !s.complete()).findFirst()
                        .orElse(t.steps().getFirst()).lesson(),
                        "Best quiz: " + t.best().getAsInt() + "% · Review before retrying"))
                .or(() -> tracks.stream().filter(t -> !t.mastered()).findFirst().map(Track::next));
    }
}
