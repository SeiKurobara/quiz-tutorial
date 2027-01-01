package com.devlearn.curriculum;

import com.devlearn.model.*;
import java.util.*;

/** Optional cumulative reviews reuse sourced questions without changing path prerequisites. */
public record Assessment(String id, Quiz quiz, List<String> required, int pass) {
    @Override public String toString() {
        return quiz.courseId() + " · " + quiz.title() + " · " + quiz.questions().size() + " questions · " + pass + "%";
    }

    public static List<Assessment> build(Curriculum curriculum) {
        var result = new ArrayList<Assessment>();
        for (var course : curriculum.courses()) {
            var levels = new LinkedHashMap<String, List<Lesson>>();
            for (var module : course.modules()) {
                var parts = module.title().split(" · ", 2);
                if (parts.length == 2) levels.computeIfAbsent(parts[0], key -> new ArrayList<>()).addAll(module.lessons());
                add(result, curriculum, course, module.lessons(), "Module", module.title(), 15, 80);
            }
            levels.forEach((level, lessons) -> {
                if (lessons.size() > 1) add(result, curriculum, course, lessons, "Level", level, 25, 85);
            });
            add(result, curriculum, course, course.lessons(), "Exam", course.title(), 50, 85);
            var projects = curriculum.exercises().stream().filter(e -> e.engine().equals("project")
                    && course.lessons().stream().anyMatch(l -> l.id().equals(e.lessonId()))).toList();
            if (!projects.isEmpty()) {
                var questions = new ArrayList<Question>();
                for (var project : projects) {
                    var feedback = project.output().split("\n");
                    for (int i = 0; i < project.answers().size(); i++) {
                        String prompt = project.title() + " · Step " + (i + 1) + "\n"
                                + (i == 0 ? project.goal() : feedback[i - 1]);
                        var options = new ArrayList<>(project.answers());
                        Collections.rotate(options, Math.floorMod(prompt.hashCode(), options.size()));
                        questions.add(new Question(project.id() + "-step-" + (i + 1), QuestionType.MULTIPLE_CHOICE,
                                prompt, options, List.of(project.answers().get(i)), feedback[i]));
                    }
                }
                result.add(new Assessment("mastery:" + course.id(), new Quiz(course.id(), "Project mastery · " + course.title(),
                        questions), projects.stream().map(p -> p.lessonId()).distinct().toList(), 90));
            }
        }
        return List.copyOf(result);
    }

    private static void add(List<Assessment> result, Curriculum curriculum, Course course, List<Lesson> lessons,
                            String kind, String title, int limit, int pass) {
        var ids = lessons.stream().map(Lesson::id).toList();
        var pool = ids.stream().map(curriculum.reviews()::get).filter(Objects::nonNull).map(Quiz::questions).toList();
        if (pool.size() != ids.size()) return;
        // When a course outgrows the exam, sample across the full path, including both ends.
        if (pool.size() > limit) {
            var sample = new ArrayList<List<Question>>();
            // Preserve each English band's closing task (often its only writing topic)
            // in the last slot sampled from that band, without changing its weight.
            var bands = new EnumMap<EnglishResearch.Level, Integer>(EnglishResearch.Level.class);
            var english = curriculum.english().filter(registry -> course.id().equals("english")).orElse(null);
            if (english != null) {
                for (int i = 0; i < ids.size(); i++) bands.put(english.lessons().get(ids.get(i)).level(), i);
            }
            for (int i = 0; i < limit; i++) {
                int index = (int) Math.round(i * (pool.size() - 1.0) / (limit - 1));
                if (english != null) {
                    int end = bands.get(english.lessons().get(ids.get(index)).level());
                    int next = (int) Math.round((i + 1) * (pool.size() - 1.0) / (limit - 1));
                    if (next > end) index = end;
                }
                sample.add(pool.get(index));
            }
            pool = sample;
        }
        // Take one item per lesson before revisiting a topic. Vary the skill across lessons.
        var questions = new ArrayList<Question>();
        var prompts = new HashSet<String>();
        int rounds = pool.stream().mapToInt(List::size).max().orElse(0);
        for (int round = 0; round < rounds; round++) {
            for (int i = 0; i < pool.size() && questions.size() < limit; i++) {
                var row = pool.get(i);
                if (round >= row.size()) continue;
                var question = row.get((round + i + (kind.equals("Level") ? 1 : 0)) % row.size());
                if (prompts.add(question.prompt().strip())) questions.add(question);
            }
        }
        result.add(new Assessment(kind.toLowerCase(Locale.ROOT) + ":" + ids.getFirst(),
                new Quiz(course.id(), kind + " · " + title, questions), ids, pass));
    }
}
