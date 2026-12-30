package com.devlearn.mastery;

import com.devlearn.model.Course;
import com.devlearn.model.Lesson;
import com.devlearn.model.UserProgress;
import com.devlearn.service.roadmap.Roadmap;
import java.util.*;

/** Checkpoint facts are independent of the prerequisite graph. */
public final class LearningPath {
    private final Map<String, Lesson> blockers = new HashMap<>();
    private final Map<String, String> requirements = new HashMap<>();
    private final Set<String> passed = new HashSet<>();
    private final Set<String> foundationReady = new HashSet<>();
    private final Set<String> topicReady = new HashSet<>();
    private final Map<String, String> foundationHelp = new HashMap<>();
    public record Checkpoint(int done, int total, boolean started) {}
    private final Map<String, Checkpoint> checkpoints = new HashMap<>();
    private final Roadmap roadmap;
    public Roadmap roadmap() { return roadmap; }
    public Checkpoint checkpoint(String id) { return checkpoints.get(id); }

    public LearningPath(List<Course> courses, UserProgress progress,
                        Map<String, List<String>> labs, Set<String> reviews) {
        this(courses, progress, labs, reviews, Set.of());
    }

    public LearningPath(List<Course> courses, UserProgress progress,
                         Map<String, List<String>> labs, Set<String> reviews, Set<String> foundations) {
        this(courses, progress, labs, reviews, foundations, new Roadmap(courses, List.of()));
    }

    public LearningPath(List<Course> courses, UserProgress progress, Map<String, List<String>> labs,
                        Set<String> reviews, Set<String> foundations, Roadmap roadmap) {
        this.roadmap = roadmap;
        progress.attempts().stream().filter(a -> a.percent() >= Mastery.PASS)
                .forEach(a -> passed.add(a.courseId()));
        for (var course : courses) {
            for (var lesson : course.lessons()) {
                String id = lesson.id();
                var todo = new ArrayList<String>();
                if (!progress.lessons().contains(id)) todo.add("mark complete");
                long remaining = labs.getOrDefault(id, List.of()).stream()
                        .filter(lab -> !progress.exercises().contains(lab)).count();
                if (remaining > 0) todo.add("finish " + remaining + " exercise" + (remaining == 1 ? "" : "s"));
                if (todo.isEmpty()) topicReady.add(id);
                int total = 1 + labs.getOrDefault(id, List.of()).size() + (reviews.contains(id) ? 1 : 0);
                int done = total - (int) remaining - (progress.lessons().contains(id) ? 0 : 1)
                        - (reviews.contains(id) && !passed(id) ? 1 : 0);
                checkpoints.put(id, new Checkpoint(done, total, done > 0 || progress.recent().contains(id)));
                if (reviews.contains(id) && !passed.contains("topic:" + id)) todo.add("pass topic quiz (80%)");
                requirements.put(id, String.join(" · ", todo));
            }
            course.lessons().stream().filter(l -> foundations.contains(l.id()) && !roadmap.optional(l.id()) && !cleared(l.id())).findFirst()
                    .ifPresentOrElse(l -> foundationHelp.put(course.id(), "Finish " + l.title() + ": " + remaining(l.id())),
                            () -> foundationReady.add(course.id()));
        }
        Map<String, Lesson> gaps = new HashMap<>();
        for (String id : roadmap.order()) {
            for (String parent : roadmap.required(id)) {
                Lesson gap = gaps.get(parent);
                if (gap != null) {
                    gaps.put(id, gap);
                    if (!cleared(id)) {
                        blockers.put(id, gap);
                        topicReady.remove(id);
                    }
                    break;
                }
            }
            if (!cleared(id)) gaps.putIfAbsent(id, roadmap.lesson(id));
        }
    }

    public boolean unlocked(String id) { return requirements.containsKey(id) && !blockers.containsKey(id); }
    public Lesson blocker(String id) { return blockers.get(id); }
    public String remaining(String id) { return requirements.get(id); }
    public boolean cleared(String id) { return "".equals(remaining(id)); }
    public boolean passed(String id) { return passed.contains("topic:" + id); }
    public boolean topicReady(String id) { return topicReady.contains(id); }
    public boolean foundationReady(String courseId) { return foundationReady.contains(courseId); }
    public String foundationHelp(String courseId) { return foundationHelp.getOrDefault(courseId, ""); }
}
