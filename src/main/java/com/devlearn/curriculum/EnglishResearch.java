package com.devlearn.curriculum;

import com.devlearn.model.Course;
import com.devlearn.model.Quiz;
import com.devlearn.model.UserProgress;
import java.net.URI;
import java.time.LocalDate;
import java.util.*;

/** Bundled evidence. A skill is credited only for a task explicitly assessing it. */
public record EnglishResearch(String reviewed, List<Source> sources, Map<String, Alignment> lessons,
                              Map<String, Probe> diagnostic, Map<String, Workshop> workshops,
                              List<PracticeCase> business, List<PracticeCase> technical) {
    public enum Track {
        BUSINESS("business", "Business English"), TECHNICAL("technical", "Technical English");

        public final String id;
        public final String title;

        Track(String id, String title) {
            this.id = id;
            this.title = title;
        }
    }

    public List<PracticeCase> cases(Track track) {
        return switch (track) {
            case BUSINESS -> business;
            case TECHNICAL -> technical;
        };
    }

    public record PracticeCase(String lesson, String title, String guide, Probe decision,
                               String feedback, Workshop task, List<String> refs) {
        public PracticeCase {
            refs = List.copyOf(refs);
            if (title.isBlank() || guide.isBlank() || feedback.isBlank() || decision == null || task == null
                    || !guide.contains(decision.answer()) || Set.copyOf(refs).size() != refs.size())
                throw new IllegalArgumentException("Invalid practice case: " + title);
        }
    }
    public record Workshop(String prompt, List<String> checklist, String model) {
        public Workshop {
            checklist = List.copyOf(checklist);
            if (prompt.isBlank() || model.isBlank() || checklist.size() < 2
                    || checklist.stream().anyMatch(String::isBlank) || Set.copyOf(checklist).size() != checklist.size())
                throw new IllegalArgumentException("Invalid writing workshop");
        }
    }
    public record Probe(String prompt, List<String> choices, String answer) {
        public Probe {
            choices = List.copyOf(choices);
            if (prompt.isBlank() || choices.size() != 3 || Set.copyOf(choices).size() != 3 || !choices.contains(answer))
                throw new IllegalArgumentException("Invalid diagnostic question");
        }

        public UserProgress.DiagnosticResult evaluate(String choice) {
            if (choice == null) return UserProgress.DiagnosticResult.UNSURE;
            if (!choices.contains(choice)) throw new IllegalArgumentException("Unknown diagnostic choice");
            return answer.equals(choice) ? UserProgress.DiagnosticResult.MATCHED : UserProgress.DiagnosticResult.REVIEW;
        }
    }
    public enum Level {
        PRE_A1, A1, A2, B1, B2, C1, C2;
        @Override public String toString() { return this == PRE_A1 ? "Pre-A1" : name(); }
        public boolean hasApplication() { return compareTo(B1) >= 0; }
        public int topicSize() { return hasApplication() ? 5 : 4; }
    }
    public enum Skill { Vocabulary, Reading, Grammar, Writing, Listening, Speaking, Pronunciation }
    public enum Kind { Framework, Language, Research }

    public record Source(String id, Kind kind, String citation, String url, String finding) {
        public Source {
            var uri = URI.create(url);
            if (!id.matches("[a-z][a-z0-9-]*") || citation.isBlank() || finding.isBlank()
                    || !"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null)
                throw new IllegalArgumentException("Invalid English source: " + id);
        }
    }

    public record Alignment(Level level, Skill skill, String descriptor, List<String> refs) {
        public Alignment {
            refs = List.copyOf(refs);
            if (descriptor.isBlank() || Set.copyOf(refs).size() != refs.size())
                throw new IllegalArgumentException("Invalid English lesson references");
        }
    }

    public EnglishResearch {
        LocalDate.parse(reviewed);
        sources = List.copyOf(sources);
        lessons = Map.copyOf(lessons);
        diagnostic = Map.copyOf(diagnostic);
        workshops = Map.copyOf(workshops);
        business = List.copyOf(business);
        technical = List.copyOf(technical);
        if (business.isEmpty() || technical.isEmpty()) throw new IllegalArgumentException("Missing English practice track");
        for (String id : workshops.keySet()) {
            if (!lessons.containsKey(id) || lessons.get(id).skill() != Skill.Writing)
                throw new IllegalArgumentException("Unlinked writing workshop: " + id);
        }
        if (diagnostic.isEmpty() || !lessons.keySet().containsAll(diagnostic.keySet()))
            throw new IllegalArgumentException("Invalid diagnostic topics");
        var index = new HashMap<String, Kind>();
        for (var source : sources) {
            if (index.put(source.id(), source.kind()) != null)
                throw new IllegalArgumentException("Duplicate English source: " + source.id());
        }
        var titles = new HashSet<String>();
        for (var track : List.of(business, technical)) for (var item : track) {
            if (!titles.add(item.title()) || !lessons.containsKey(item.lesson())
                    || !index.keySet().containsAll(item.refs())
                    || !item.refs().stream().map(index::get).toList().containsAll(List.of(Kind.Language, Kind.Research)))
                throw new IllegalArgumentException("Unverified practice case: " + item.title());
        }
        for (var lesson : lessons.values()) {
            if (!index.keySet().containsAll(lesson.refs()) ||
                    !lesson.refs().stream().map(index::get).toList().containsAll(List.of(Kind.values())))
                throw new IllegalArgumentException("Missing English evidence: " + lesson.descriptor());
        }
    }

    void validate(Course course, Map<String, Topic> topics) {
        var installed = new HashSet<String>();
        Level previous = Level.PRE_A1;
        for (var module : course.modules()) for (var lesson : module.lessons()) {
            String id = lesson.id();
            var alignment = lessons.get(id);
            var probe = diagnostic.get(id);
            if (probe != null && !lesson.examples().stream().map(com.devlearn.model.Example::command)
                    .toList().containsAll(probe.choices()))
                throw new IllegalArgumentException("Untaught diagnostic option: " + id);
            if (alignment == null || !id.startsWith("english-") || alignment.level().compareTo(previous) < 0
                    || !module.title().startsWith(alignment.level() + " · ")
                    || references(id).stream().noneMatch(s -> s.kind() == Kind.Language
                            && s.url().equals(topics.get(id).source())))
                throw new IllegalArgumentException("Unverified English lesson: " + id);
            installed.add(id);
            previous = alignment.level();
        }
        if (!installed.equals(lessons.keySet())) throw new IllegalArgumentException("Unused English alignment");
    }

    public List<Source> references(String id) {
        var alignment = lessons.get(id);
        return alignment == null ? List.of() : sources.stream().filter(s -> alignment.refs().contains(s.id())).toList();
    }

    /** Run after attaching applications so a missing item cannot silently lower the quiz length. */
    void validateAssessments(Map<String, Topic> topics, Map<String, Quiz> reviews) {
        var prompts = new HashSet<String>();
        for (var entry : lessons.entrySet()) {
            String id = entry.getKey();
            var level = entry.getValue().level();
            var topic = topics.get(id);
            var quiz = reviews.get(id);
            if (quiz == null || !"english".equals(quiz.courseId()) || topic.labs().size() != 2
                    || topic.examples().size() != 5 || quiz.questions().size() != level.topicSize()
                    || diagnostic.containsKey(id) != (level == Level.PRE_A1))
                throw new IllegalArgumentException("Incomplete English assessment: " + id);

            var taught = new HashSet<String>();
            var forms = new HashSet<String>();
            var clues = new HashSet<String>();
            for (var example : topic.examples()) {
                taught.add(example.getFirst());
                if (!forms.add(canonical(example.getFirst())) || !clues.add(canonical(example.getLast())))
                    throw new IllegalArgumentException("Ambiguous English examples: " + id);
            }
            var keys = new HashSet<String>();
            for (var question : quiz.questions()) {
                String key = question.answers().getFirst();
                if (!question.id().startsWith(id + "-") || question.answers().size() != 1
                        || !keys.add(key) || !taught.contains(key) || !taught.containsAll(question.options())
                        || !prompts.add(canonical(question.prompt())))
                    throw new IllegalArgumentException("Invalid English evidence: " + question.id());
            }
            if (level.hasApplication() != quiz.questions().getLast().id().equals(id + "-apply"))
                throw new IllegalArgumentException("Wrong application level: " + id);
        }
    }

    private static String canonical(String text) {
        return text.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    public record Score(int correct, int total) {}

    /** Latest graded result per topic. Repeated practice cannot inflate a skill's sample size. */
    public Map<Skill, Score> scores(UserProgress progress) {
        var latest = new HashMap<String, com.devlearn.model.QuizAttempt>();
        for (var attempt : progress.attempts()) {
            if (!attempt.courseId().startsWith("topic:")) continue;
            String id = attempt.courseId().substring("topic:".length());
            if (lessons.containsKey(id))
                latest.merge(id, attempt, (a,b) -> a.timestamp() > b.timestamp() ? a : b);
        }
        var scores = new EnumMap<Skill, Score>(Skill.class);
        latest.forEach((id,a) -> scores.merge(lessons.get(id).skill(), new Score(a.correct(), a.total()),
                (x,y) -> new Score(x.correct()+y.correct(), x.total()+y.total())));
        return Map.copyOf(scores);
    }
}
