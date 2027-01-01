package com.devlearn.curriculum;

import com.devlearn.model.Example;
import com.devlearn.model.Lesson;
import com.devlearn.model.MathAnswer;
import com.devlearn.model.Question;
import com.devlearn.model.QuestionType;
import com.devlearn.practice.PracticeService.Exercise;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** A single source for the reference entry, worked examples, drills and assessment. */
public record Topic(String id, String name, String title, String meaning, String story, String source,
                    String intro, List<List<String>> examples, String mistake, String tip,
                    List<List<String>> labs, List<String> check) {
    public Topic {
        if (!id.matches("[a-z][a-z0-9-]*") || Stream.of(name, title, meaning, story, intro, mistake, tip)
                .anyMatch(String::isBlank) || !source.startsWith("https://") || URI.create(source).getHost() == null) {
            throw new IllegalArgumentException("Invalid topic " + id);
        }
        examples = rows(examples, 2);
        labs = rows(labs, 4);
        check = rows(List.of(check), 3).getFirst();
        if (id.startsWith("math-")) {
            var values = new ArrayList<String>();
            for (var example : examples) {
                String value = example.getFirst();
                if (!MathAnswer.matches(value, value) || values.stream().anyMatch(other -> MathAnswer.matches(other, value)))
                    throw new IllegalArgumentException("Invalid or equivalent math options: " + id);
                values.add(value);
            }
            var keys = Stream.concat(labs.stream(), Stream.of(check)).map(row -> row.get(1)).toList();
            if (!values.containsAll(keys) || keys.stream().distinct().count() != keys.size())
                throw new IllegalArgumentException("Missing or repeated math evidence: " + id);
        }
    }

    private static List<List<String>> rows(List<List<String>> values, int width) {
        if (values.isEmpty() || values.stream().anyMatch(row ->
                row.size() != width || row.stream().anyMatch(String::isBlank))) {
            throw new IllegalArgumentException("Expected nonempty topic rows of width " + width);
        }
        return values.stream().map(List::copyOf).toList();
    }

    Lesson lesson() {
        var samples = examples.stream().map(row -> new Example(row.get(0), row.get(1))).toList();
        return new Lesson(id, title, meaning, intro, samples, mistake, tip, labs.getFirst().getFirst(),
                check.get(0), check.get(1) + " — " + check.get(2));
    }

    List<Exercise> exercises(String subject, boolean foundation) {
        var result = new ArrayList<Exercise>();
        for (int i = 0; i < labs.size(); i++) {
            var row = labs.get(i);
            int number = i + (foundation ? 2 : 1);
            result.add(new Exercise(id + "-lab-" + number, id, subject + " · " + name + " · " + number,
                    row.get(0), row.get(3), id.startsWith("math-") ? "math" : "challenge", List.of(row.get(1)), row.get(2)));
        }
        return result;
    }

    List<Question> questions(Lesson lesson) {
        var result = new ArrayList<Question>();
        boolean binary = List.of("yes", "no").contains(check.get(1));
        result.add(new Question(id + "-check", binary ? QuestionType.MULTIPLE_CHOICE : QuestionType.FILL_IN_THE_BLANK,
                check.get(0), binary ? List.of("yes", "no") : List.of(), List.of(check.get(1)), check.get(2)));
        for (var lab : labs) {
            result.add(new Question(id + "-recall-" + result.size(),
                    id.startsWith("llm-") || id.startsWith("english-") || id.startsWith("math-")
                            ? QuestionType.FILL_IN_THE_BLANK : QuestionType.COMMAND,
                    lab.get(0), List.of(), List.of(lab.get(1)), lab.get(2) + " " + lab.get(3)));
        }
        result.add(match(lesson, false));
        return result;
    }

    /** The clue and every alternative come from examples visible in the lesson viewer. */
    Question match(Lesson lesson, boolean foundation) {
        var samples = lesson.examples();
        var unused = samples.stream()
                .filter(e -> !(id.startsWith("english-") || id.startsWith("math-")) || !check.get(1).equals(e.command()))
                .filter(e -> labs.stream().noneMatch(l -> l.get(1).equals(e.command()))).toList();
        if (unused.size() < (foundation ? 2 : 1)) throw new IllegalArgumentException("Missing distinct example: " + id);
        var target = foundation ? unused.getLast() : unused.getFirst();
        var choices = new ArrayList<>(samples.stream().filter(e -> !e.equals(target))
                .sorted(java.util.Comparator.comparing(e -> !unused.contains(e))).limit(2).toList());
        choices.add(Math.floorMod(id.hashCode() + (foundation ? 1 : 0), choices.size() + 1), target);
        var contrast = choices.stream().filter(e -> !e.equals(target))
                .map(e -> e.command() + " — " + e.explanation()).collect(java.util.stream.Collectors.joining("\n"));
        return new Question(id + (foundation ? "-foundation" : "-match"), QuestionType.MULTIPLE_CHOICE,
                (id.startsWith("math-") ? "Which value matches this example?\n" :
                        "Which example was paired with this explanation?\n") + target.explanation(),
                choices.stream().map(Example::command).toList(), List.of(target.command()),
                "Compare the other examples:\n" + contrast);
    }
}
