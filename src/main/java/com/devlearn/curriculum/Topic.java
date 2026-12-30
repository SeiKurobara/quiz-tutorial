package com.devlearn.curriculum;

import com.devlearn.model.Example;
import com.devlearn.model.Lesson;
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
                    row.get(0), row.get(3), "challenge", List.of(row.get(1)), row.get(2)));
        }
        return result;
    }

    List<Question> questions() {
        var result = new ArrayList<Question>();
        result.add(new Question(id + "-check", QuestionType.FILL_IN_THE_BLANK, check.get(0),
                List.of(), List.of(check.get(1)), check.get(2)));
        for (var lab : labs) {
            result.add(new Question(id + "-recall-" + result.size(), QuestionType.COMMAND,
                    lab.get(0), List.of(), List.of(lab.get(1)), lab.get(2) + " " + lab.get(3)));
        }
        return result;
    }
}
