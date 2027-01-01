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
import java.util.Set;

/** A snapshot derived solely from the installed catalog and saved results. */
public record Mastery(List<Track> tracks, int xp, List<Badge> badges) {
    public static final int PASS = 80;
    public static final int LESSON_XP = 10, LAB_XP = 20, QUIZ_XP = 50;
    public static final int LEVEL_XP = 250;
    public int level() { return 1 + xp / LEVEL_XP; }

    public record Badge(String title, String goal, boolean earned) {}
    public record Review(Lesson lesson, String reason) {}
    public record Step(Lesson lesson, boolean read, List<String> labs, int done, boolean quizRequired,
                       boolean quizPassed, boolean unlocked) {
        public boolean complete() {
            return read && done == labs.size() && (!quizRequired || quizPassed);
        }
    }

    public record Track(Course course, List<Step> steps, int lessonsDone, int labsDone,
                        int labsTotal, OptionalInt best) {
        public boolean passed() {
            return best.orElse(0) >= PASS;
        }

        public int percent() {
            int completed = lessonsDone + labsDone + (passed() ? 1 : 0);
            int checks = (int) steps.stream().filter(Step::quizRequired).count();
            int passedChecks = (int) steps.stream().filter(s -> s.quizRequired() && s.quizPassed()).count();
            return 100 * (completed + passedChecks) / (steps.size() + labsTotal + checks + 1);
        }

        public boolean mastered() {
            return percent() == 100;
        }

        private Review next() {
            for (var step : steps) {
                if (!step.read()) return new Review(step.lesson(), "Continue the lesson path");
                if (!step.complete()) return new Review(step.lesson(), step.done() < step.labs().size()
                        ? "Practice the remaining labs" : "Pass the topic quiz to continue");
            }
            return new Review(steps.getFirst().lesson(), "Refresh before your first quiz");
        }
    }

    public static Mastery from(List<Course> courses, UserProgress progress, Map<String, List<String>> ids) {
        return from(courses, progress, ids, java.util.Set.of());
    }

    public static Mastery from(List<Course> courses, UserProgress progress, Map<String, List<String>> ids,
                               java.util.Set<String> reviews) {
        return from(courses, progress, ids, reviews, new LearningPath(courses, progress, ids, reviews));
    }

    public static Mastery from(List<Course> courses, UserProgress progress, Map<String, List<String>> ids,
                               java.util.Set<String> reviews, LearningPath path) {
        var tracks = courses.stream().map(course -> {
            var steps = course.lessons().stream().map(lesson -> {
                var labs = ids.getOrDefault(lesson.id(), List.of()).stream().distinct().toList();
                int done = (int) labs.stream().filter(progress.exercises()::contains).count();
                return new Step(lesson, progress.lessons().contains(lesson.id()), labs, done,
                        reviews.contains(lesson.id()), path.passed(lesson.id()), path.unlocked(lesson.id()));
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
        // Preserve the original badge when an independent subject is installed.
        var technical = tracks.stream().filter(t -> !Set.of("english", "math").contains(t.course().id())).toList();
        var badges = new java.util.ArrayList<>(List.of(
                new Badge("First steps", "Finish a lesson", lessons > 0),
                new Badge("Hands on", "Solve a lab", labs > 0),
                new Badge("Quiz ace", "Score at least " + PASS + "%", passed > 0),
                new Badge("Specialist", "Master one course", mastered > 0),
                new Badge("All-rounder", "Master every original technical course",
                        !technical.isEmpty() && technical.stream().allMatch(Track::mastered))));
        int xp = lessons * LESSON_XP + labs * LAB_XP + passed * QUIZ_XP;
        long projects = tracks.stream().flatMap(t -> t.steps().stream()).flatMap(s -> s.labs().stream())
                .distinct().filter(id -> id.startsWith("project-") && progress.exercises().contains(id)).count();
        xp += Math.toIntExact(projects * (100 - LAB_XP));
        long perfect = progress.attempts().stream().filter(a -> a.correct() == a.total())
                .map(QuizAttempt::courseId).distinct().filter(id -> id.startsWith("topic:")
                        ? reviews.contains(id.substring(6)) : courses.stream().anyMatch(c -> c.id().equals(id))).count();
        xp += Math.toIntExact(perfect * 50);
        for (var track : tracks) {
            for (var module : track.course().modules()) {
                if (module.lessons().stream().allMatch(l -> path.cleared(l.id()))) xp += 150;
            }
            // Keep the RC.13.0 reward tied to its original foundation, even as new units arrive.
            boolean english = track.course().id().equals("english");
            boolean foundation = english && track.passed() && track.course().modules().getFirst().lessons()
                    .stream().allMatch(lesson -> path.cleared(lesson.id()));
            boolean earned = track.mastered() || foundation;
            if (earned) xp += 500;
            badges.add(new Badge(track.course().title() + " specialist",
                    english ? "Complete Words and symbols and pass the English foundation quiz" : "Master " + track.course().title(), earned));
        }
        badges.add(new Badge("Flawless", "Get a perfect quiz score", perfect > 0));
        badges.add(new Badge("Project builder", "Finish a three-step project", projects > 0));
        badges.add(new Badge("On a roll", "Perfect ten different quizzes", perfect >= 10));
        long solo = tracks.stream().flatMap(t -> t.steps().stream()).flatMap(s -> s.labs().stream())
                .distinct().filter(progress.unassisted()::contains).count();
        badges.add(new Badge("No hints needed", "Solve ten exercises without hints", solo >= 10));
        int streak = 0, best = 0;
        for (var attempt : progress.attempts()) {
            streak = attempt.correct() == attempt.total() ? streak + attempt.correct() : 0;
            best = Math.max(best, streak);
        }
        badges.add(new Badge("Sharpshooter", "Ten answers across consecutive perfect quizzes", best >= 10));
        return new Mastery(tracks, xp, List.copyOf(badges));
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
