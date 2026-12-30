package com.devlearn.mastery;

import com.devlearn.model.Course;
import com.devlearn.model.Lesson;
import com.devlearn.model.UserProgress;
import java.util.*;

/** A course starts independently. All earlier checkpoints must be clear. */
public final class LearningPath {
    private final Map<String, Lesson> blockers = new HashMap<>();
    private final Map<String, String> requirements = new HashMap<>();
    private final Set<String> passed = new HashSet<>();
    private final Set<String> foundationReady = new HashSet<>();
    private final Set<String> topicReady = new HashSet<>();
    private final Map<String, String> foundationHelp = new HashMap<>();

    public LearningPath(List<Course> courses, UserProgress progress,
                        Map<String, List<String>> labs, Set<String> reviews) {
        this(courses, progress, labs, reviews, Set.of());
    }

    public LearningPath(List<Course> courses, UserProgress progress,
                        Map<String, List<String>> labs, Set<String> reviews, Set<String> foundations) {
        progress.attempts().stream().filter(a -> a.percent() >= Mastery.PASS)
                .forEach(a -> passed.add(a.courseId()));
        for (var course : courses) {
            Lesson firstGap = null;
            for (var lesson : course.lessons()) {
                String id = lesson.id();
                if (firstGap != null) blockers.put(id, firstGap);
                var todo = new ArrayList<String>();
                if (!progress.lessons().contains(id)) todo.add("mark complete");
                long remaining = labs.getOrDefault(id, List.of()).stream()
                        .filter(lab -> !progress.exercises().contains(lab)).count();
                if (remaining > 0) todo.add("finish " + remaining + " exercise" + (remaining == 1 ? "" : "s"));
                if (firstGap == null && todo.isEmpty()) topicReady.add(id);
                if (reviews.contains(id) && !passed.contains("topic:" + id)) todo.add("pass topic quiz (80%)");
                requirements.put(id, String.join(" · ", todo));
                if (firstGap == null && !todo.isEmpty()) firstGap = lesson;
            }
            course.lessons().stream().filter(l -> foundations.contains(l.id()) && !cleared(l.id())).findFirst()
                    .ifPresentOrElse(l -> foundationHelp.put(course.id(), "Finish " + l.title() + ": " + remaining(l.id())),
                            () -> foundationReady.add(course.id()));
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
