package com.devlearn.curriculum;

import com.devlearn.model.Course;
import com.devlearn.model.CourseModule;
import com.devlearn.model.Lesson;
import com.devlearn.model.Quiz;
import com.devlearn.practice.PracticeService.Exercise;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.*;

public record Curriculum(List<Course> courses, Map<String, Topic> reference,
                         List<Exercise> exercises, Map<String, Quiz> reviews, Set<String> foundations,
                         List<Quiz> subjectQuizzes, Optional<EnglishResearch> english) {
    public Curriculum(List<Course> courses, Map<String, Topic> reference, List<Exercise> exercises,
                      Map<String, Quiz> reviews, Set<String> foundations, List<Quiz> subjectQuizzes) {
        this(courses, reference, exercises, reviews, foundations, subjectQuizzes, Optional.empty());
    }
    private record Pack(String course, String file, String level, String title) {}
    private record Subject(String id, String title, String description, List<Unit> modules, List<Exercise> activities) {}
    private record Unit(String title, String level, String file) {}
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS,
                    DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES,
                    DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES).build();

    public Curriculum {
        courses = List.copyOf(courses);
        reference = Map.copyOf(reference);
        exercises = List.copyOf(exercises);
        reviews = Collections.unmodifiableMap(new LinkedHashMap<>(reviews));
        foundations = Set.copyOf(foundations);
        subjectQuizzes = List.copyOf(subjectQuizzes);
    }

    public static Curriculum load(List<Course> base) throws IOException {
        return load(base, Curriculum.class.getClassLoader());
    }

    static Curriculum load(List<Course> base, ClassLoader loader) throws IOException {
        var courses = new LinkedHashMap<String, Course>();
        var owners = new HashMap<String, String>();
        for (var course : base) {
            courses.put(course.id(), course);
            course.lessons().forEach(l -> owners.put(l.id(), course.id()));
        }
        var reference = new LinkedHashMap<String, Topic>();
        var labs = new ArrayList<Exercise>();
        var reviews = new LinkedHashMap<String, Quiz>();
        for (var topic : read(loader, "foundations", Topic[].class)) {
            var owner = owners.get(topic.id());
            if (owner == null || reference.putIfAbsent(topic.id(), topic) != null) {
                throw new IOException("Unknown or duplicate foundation " + topic.id());
            }
            labs.addAll(topic.exercises(courses.get(owner).title(), true));
            var lesson = courses.get(owner).lessons().stream().filter(l -> l.id().equals(topic.id())).findFirst().orElseThrow();
            reviews.put(topic.id(), new Quiz(owner, topic.name(), topic.questions(lesson)));
        }
        var foundations = new HashSet<>(reference.keySet());
        for (var pack : read(loader, "index", Pack[].class)) {
            Course course = courses.get(pack.course());
            if (course == null || pack.title().isBlank() || pack.level().isBlank()) {
                throw new IOException("Invalid topic pack " + pack.file());
            }
            var lessons = new ArrayList<Lesson>();
            for (var topic : read(loader, pack.file(), Topic[].class)) {
                if (owners.putIfAbsent(topic.id(), course.id()) != null) {
                    throw new IOException("Duplicate lesson " + topic.id());
                }
                lessons.add(topic.lesson());
                reference.put(topic.id(), topic);
                labs.addAll(topic.exercises(course.title(), false));
                reviews.put(topic.id(), new Quiz(course.id(), topic.name(), topic.questions(lessons.getLast())));
            }
            var modules = new ArrayList<>(course.modules());
            modules.add(new CourseModule(pack.level() + " · " + pack.title(), lessons));
            courses.put(course.id(), new Course(course.id(), course.title(), course.description(),
                    "Mixed levels", course.minutes() + lessons.size() * 8, modules));
        }
        var subjectQuizzes = new ArrayList<Quiz>();
        for (var subject : read(loader, "subjects", Subject[].class)) {
            var modules = new ArrayList<CourseModule>();
            var checks = new ArrayList<com.devlearn.model.Question>();
            var ids = new HashSet<String>();
            for (var unit : subject.modules()) {
                var lessons = new ArrayList<Lesson>();
                for (var topic : read(loader, unit.file(), Topic[].class)) {
                    if (owners.putIfAbsent(topic.id(), subject.id()) != null) {
                        throw new IOException("Duplicate lesson " + topic.id());
                    }
                    ids.add(topic.id());
                    lessons.add(topic.lesson());
                    reference.put(topic.id(), topic);
                    labs.addAll(topic.exercises(subject.title(), false));
                    var questions = topic.questions(lessons.getLast());
                    reviews.put(topic.id(), new Quiz(subject.id(), topic.name(), questions));
                    if (modules.isEmpty()) {
                        foundations.add(topic.id());
                        checks.add(topic.match(lessons.getLast(), true));
                    }
                }
                modules.add(new CourseModule(unit.level() + " · " + unit.title(), lessons));
            }
            for (var lab : subject.activities()) {
                if (!ids.contains(lab.lessonId())) throw new IOException("Unlinked activity " + lab.id());
                if (lab.engine().equals("decoder")) {
                    var review = reviews.get(lab.lessonId());
                    var items = new ArrayList<>(review.questions());
                    items.add(com.devlearn.visual.DecoderQuestion.create());
                    reviews.put(lab.lessonId(), new Quiz(review.courseId(), review.title(), items));
                }
                labs.add(lab);
            }
            var course = new Course(subject.id(), subject.title(), subject.description(), "Mixed levels", ids.size() * 8, modules);
            if (courses.putIfAbsent(course.id(), course) != null) throw new IOException("Duplicate subject " + course.id());
            subjectQuizzes.add(new Quiz(course.id(), course.title(), checks));
        }
        for (var project : read(loader, "projects", Exercise[].class)) {
            if (!owners.containsKey(project.lessonId()) || !project.engine().equals("project")) {
                throw new IOException("Invalid project " + project.id());
            }
            labs.add(project);
        }
        var english = Optional.<EnglishResearch>empty();
        if (courses.containsKey("english")) {
            try (var in = loader.getResourceAsStream("topics/english-research.json")) {
                if (in == null) throw new IOException("Missing English research registry");
                var registry = JSON.readValue(in, EnglishResearch.class);
                if (registry == null) throw new IOException("Empty English research registry");
                registry.validate(courses.get("english"), reference);
                for (var application : read(loader, "english-applications", ApplicationItem[].class))
                    application.attach(reviews, reference);
                registry.validateAssessments(reference, reviews);
                english = Optional.of(registry);
            }
        }
        return new Curriculum(List.copyOf(courses.values()), reference, labs, reviews, foundations, subjectQuizzes, english);
    }

    private static <T> T[] read(ClassLoader loader, String name, Class<T[]> type) throws IOException {
        if (!name.matches("[a-z0-9-]+")) throw new IOException("Invalid topic filename");
        try (var in = loader.getResourceAsStream("topics/" + name + ".json")) {
            if (in == null) throw new IOException("Missing topic pack " + name);
            T[] value = JSON.readValue(in, type);
            if (value == null || Arrays.asList(value).contains(null)) {
                throw new IOException("Invalid topic pack " + name);
            }
            return value;
        }
    }
}
