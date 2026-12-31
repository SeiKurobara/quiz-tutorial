package com.devlearn.curriculum;

import com.devlearn.model.Course;
import com.devlearn.model.UserProgress;
import java.net.URI;
import java.time.LocalDate;
import java.util.*;

/** Bundled evidence. A skill is credited only for a task explicitly assessing it. */
public record EnglishResearch(String reviewed, List<Source> sources, Map<String, Alignment> lessons) {
    public enum Level {
        PRE_A1, A1, A2, B1, B2, C1, C2;
        @Override public String toString() { return this == PRE_A1 ? "Pre-A1" : name(); }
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
        var index = new HashMap<String, Kind>();
        for (var source : sources) {
            if (index.put(source.id(), source.kind()) != null)
                throw new IllegalArgumentException("Duplicate English source: " + source.id());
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
