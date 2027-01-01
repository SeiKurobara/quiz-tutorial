package com.devlearn.quiz;

import com.devlearn.curriculum.Curriculum;
import com.devlearn.model.*;
import com.devlearn.visual.DecoderQuestion;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.util.*;

/** Resolve references against the actual lesson viewer data, never against an answer reveal. */
public final class QuizGuide {
    public record Source(String lessonId, String title, String section, String excerpt) {}
    private final Map<String, Lesson> lessons = new HashMap<>();
    private final Map<String, String> owners = new HashMap<>();
    private final Map<String, List<Source>> sources = new HashMap<>();
    private final Curriculum curriculum;

    public QuizGuide(Curriculum curriculum, List<Quiz> foundations) throws IOException {
        this.curriculum = curriculum;
        var checks = read("check-sources");
        var references = read("foundation-sources");
        for (var course : curriculum.courses()) {
            for (var lesson : course.lessons()) {
                lessons.put(lesson.id(), lesson);
                owners.put(lesson.id(), course.id());
            }
        }
        for (var entry : curriculum.reviews().entrySet()) {
            String id = entry.getKey();
            var quiz = entry.getValue();
            var check = checks.remove(id);
            for (var question : quiz.questions()) {
                if (question.id().equals(id + "-check")) {
                    if (check == null || check.size() != 2 || !question.answers().equals(List.of(check.getFirst()))) {
                        throw new IOException("Unreviewed check: " + id);
                    }
                    var source = resolve(quiz, id, check.getLast(), false);
                    String key = check.getFirst();
                    if ((quiz.courseId().equals("english") || quiz.courseId().equals("math")) && (!source.section().startsWith("Example ")
                            || !source.excerpt().startsWith(key + " — "))) {
                        throw new IOException("Untaught " + quiz.courseId() + " answer: " + id);
                    }
                    if (key.startsWith("-") && !source.excerpt().contains(key)) {
                        throw new IOException("Flag absent from lesson: " + id);
                    }
                    register(question, List.of(source));
                } else if (question.id().equals(DecoderQuestion.ID)) {
                    var activity = curriculum.exercises().stream().filter(e -> e.lessonId().equals(id)
                            && e.engine().equals("decoder")).findFirst().orElseThrow(() -> new IOException("Missing decoder"));
                    register(question, List.of(new Source(id, lessons.get(id).title(), activity.title(), DecoderQuestion.evidence())));
                } else {
                    example(quiz, question, id, false);
                }
            }
        }
        for (var quiz : foundations) {
            for (var question : quiz.questions()) {
                if (question.id().endsWith("-foundation")) {
                    example(quiz, question, question.id().substring(0, question.id().length() - "-foundation".length()), true);
                    continue;
                }
                var refs = references.remove(question.id());
                if (refs == null || refs.isEmpty()) throw new IOException("Missing source: " + question.id());
                var evidence = new ArrayList<Source>();
                for (String ref : refs) {
                    var parts = ref.split(":");
                    if (parts.length != 2) throw new IOException("Invalid source: " + ref);
                    evidence.add(resolve(quiz, parts[0], parts[1], true));
                }
                String material = evidence.stream().map(Source::excerpt).collect(java.util.stream.Collectors.joining("\n"));
                if (question.type() != QuestionType.TRUE_FALSE
                        && !java.util.stream.Stream.concat(question.options().stream(), question.answers().stream())
                        .allMatch(material::contains)) {
                    throw new IOException("Untaught foundation option: " + question.id());
                }
                register(question, List.copyOf(evidence));
            }
        }
        if (!checks.isEmpty() || !references.isEmpty()) throw new IOException("Unused quiz references");
        for (var project : curriculum.exercises()) {
            if (!project.engine().equals("project")) continue;
            var lesson = lessons.get(project.lessonId());
            String sequence = String.join("\n→ ", project.answers());
            for (int i = 1; i <= project.answers().size(); i++) {
                sources.put(project.id() + "-step-" + i, List.of(new Source(lesson.id(), lesson.title(),
                        project.title(), sequence)));
            }
        }
    }

    public List<Source> sources(Question question) {
        return sources.getOrDefault(question.id(), List.of());
    }

    private void register(Question question, List<Source> evidence) throws IOException {
        if (sources.putIfAbsent(question.id(), evidence) != null) throw new IOException("Reused item: " + question.id());
    }

    private void example(Quiz quiz, Question question, String id, boolean foundation) throws IOException {
        var lesson = lessons.get(id);
        if (lesson == null) throw new IOException("Missing lesson: " + id);
        var commands = lesson.examples().stream().map(Example::command).toList();
        int index = commands.indexOf(question.answers().getFirst());
        if (index < 0 || !commands.containsAll(question.options())) throw new IOException("Untaught example: " + question.id());
        register(question, List.of(resolve(quiz, id, Integer.toString(index + 1), foundation)));
    }

    private Source resolve(Quiz quiz, String id, String section, boolean foundation) throws IOException {
        var lesson = lessons.get(id);
        if (!quiz.courseId().equals(owners.get(id)) || (foundation && !curriculum.foundations().contains(id))) {
            throw new IOException("Out-of-scope quiz source: " + id);
        }
        String text = switch (section) {
            case "objective" -> lesson.objective();
            case "intro" -> lesson.explanation();
            case "tip" -> lesson.tip();
            case "mistake" -> lesson.mistake();
            case "story" -> curriculum.reference().get(id).story();
            default -> {
                int n = Integer.parseInt(section);
                if (n < 1 || n > lesson.examples().size()) throw new IOException("Missing example: " + id);
                var sample = lesson.examples().get(n - 1);
                section = "Example " + n;
                yield sample.command() + " — " + sample.explanation();
            }
        };
        return new Source(id, lesson.title(), section, text);
    }

    private static Map<String, List<String>> read(String name) throws IOException {
        try (var in = QuizGuide.class.getResourceAsStream("/quizzes/" + name + ".json")) {
            if (in == null) throw new IOException("Missing quiz sources: " + name);
            return JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build()
                    .readValue(in, new TypeReference<>() {});
        }
    }
}
