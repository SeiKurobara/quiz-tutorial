package com.devlearn.mastery;

import com.devlearn.curriculum.EnglishResearch;
import com.devlearn.curriculum.EnglishResearch.Skill;
import com.devlearn.curriculum.Topic;
import com.devlearn.model.Course;
import com.devlearn.model.EnglishAnswer;
import java.util.*;

/** Window-local practice. No learner record or graded session is held here. */
public final class EnglishSkillLab {
    public record Task(String lesson, String title, Skill skill, String prompt, String answer,
                       String hint, String evidence) {
        public boolean matches(String input) { return EnglishAnswer.matches(lesson, answer, input); }
    }

    private final Map<Skill, List<Task>> decks = new EnumMap<>(Skill.class);
    private final Map<Skill, Task> active = new EnumMap<>(Skill.class);
    private final Map<Task, String> drafts = new HashMap<>();

    public void refresh(Course course, EnglishResearch registry, Map<String, Topic> topics, LearningPath path) {
        decks.clear();
        // Alternate lessons before returning to a second exercise on the same topic.
        var unlocked = course.lessons().stream().filter(l -> path.unlocked(l.id())).toList();
        int rounds = unlocked.stream().mapToInt(l -> topics.get(l.id()).labs().size()).max().orElse(0);
        for (int round = 0; round <= rounds; round++) {
            for (var lesson : unlocked) {
                var topic = topics.get(lesson.id());
                var alignment = registry.lessons().get(lesson.id());
                if (round > topic.labs().size()) continue;
                boolean check = round == topic.labs().size();
                var row = check ? topic.check() : topic.labs().get(round);
                var example = topic.examples().stream().filter(e -> e.getFirst().equalsIgnoreCase(row.get(1)))
                        .findFirst().orElseThrow();
                var task = new Task(lesson.id(), alignment.level() + " · " + lesson.title(), alignment.skill(),
                        row.getFirst(), row.get(1), check ? topic.tip() : row.get(3),
                        row.get(2) + "\nExample: " + example.getFirst() + " — " + example.get(1));
                decks.computeIfAbsent(task.skill(), k -> new ArrayList<>()).add(task);
            }
        }
    }

    public Set<Skill> skills() { return Collections.unmodifiableSet(decks.keySet()); }
    public int count(Skill skill) { return decks.getOrDefault(skill, List.of()).size(); }
    public int position(Skill skill) { return Math.max(0, decks.get(skill).indexOf(active.get(skill))); }
    public Task current(Skill skill) { return decks.get(skill).get(position(skill)); }
    public String draft(Skill skill) { return drafts.getOrDefault(current(skill), ""); }
    public void save(Skill skill, String input) {
        var task = current(skill);
        active.put(skill, task);
        drafts.put(task, input);
    }
    public void next(Skill skill) {
        drafts.remove(current(skill));
        active.put(skill, decks.get(skill).get((position(skill) + 1) % count(skill)));
    }
}
