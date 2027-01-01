package com.devlearn.curriculum;

import com.devlearn.model.QuizAttempt;
import com.devlearn.model.UserProgress;
import com.devlearn.repository.local.JsonCourseRepository;
import org.junit.jupiter.api.Test;
import java.util.*;
import static com.devlearn.curriculum.EnglishResearch.*;
import static org.assertj.core.api.Assertions.*;

class EnglishResearchTest {
    @Test void workplaceDecisionsUseTaughtAnswersAndVerifiedSources() throws Exception {
        var registry = Curriculum.load(new JsonCourseRepository().load()).english().orElseThrow();
        assertThat(registry.business()).extracting(item -> item.decision().answer())
                .containsExactly("Two boxes", "Packed", "A quote", "If", "Suggested", "4", "Action", "May");
        var item = registry.business().getFirst();
        assertThatIllegalArgumentException().isThrownBy(() -> new PracticeCase(item.lesson(), item.title(),
                "An unrelated guide", item.decision(), item.feedback(), item.task(), item.refs()));
        var incomplete = registry.sources().stream().filter(s -> !s.id().equals("star")).toList();
        assertThatIllegalArgumentException().isThrownBy(() -> new EnglishResearch(registry.reviewed(), incomplete,
                registry.lessons(), registry.diagnostic(), registry.workshops(), registry.business(), registry.technical()));
    }

    @Test void technicalPracticeHasDistinctTaughtDecisionsAndRequiresItsOwnSources() throws Exception {
        var registry = Curriculum.load(new JsonCourseRepository().load()).english().orElseThrow();
        assertThat(registry.cases(Track.TECHNICAL)).extracting(item -> item.decision().answer())
                .containsExactly("3 files", "Save", "An error message", "MUST", "Actual",
                        "A prerequisite", "at least 3", "May");
        assertThat(registry.technical()).allSatisfy(item -> {
            assertThat(item.task().checklist()).hasSizeGreaterThanOrEqualTo(3);
            assertThat(item.refs()).anyMatch(id -> id.startsWith("tech-"));
        });
        var incomplete = registry.sources().stream().filter(s -> !s.id().equals("review-study")).toList();
        assertThatIllegalArgumentException().isThrownBy(() -> new EnglishResearch(registry.reviewed(), incomplete,
                registry.lessons(), registry.diagnostic(), registry.workshops(), registry.business(), registry.technical()))
                .withMessageContaining("Code review");
    }

    @Test void aCompletedPathDoesNotRestartTheStarterCheckOrCreditSpokenSkills() throws Exception {
        var curriculum = Curriculum.load(new JsonCourseRepository().load());
        var registry = curriculum.english().orElseThrow();
        var course = curriculum.courses().stream().filter(c -> c.id().equals("english")).findFirst().orElseThrow();
        var ids = registry.lessons().keySet();
        var attempts = ids.stream().map(id -> {
            int size = curriculum.reviews().get(id).questions().size();
            return new QuizAttempt(id, "topic:" + id, size, size, 1);
        }).toList();
        var exercises = new HashMap<String, List<String>>();
        var done = new HashSet<String>();
        curriculum.exercises().stream().filter(e -> ids.contains(e.lessonId())).forEach(e -> {
            exercises.computeIfAbsent(e.lessonId(), k -> new ArrayList<>()).add(e.id());
            done.add(e.id());
        });
        var progress = new UserProgress(ids, done, attempts, List.of());
        var path = new com.devlearn.mastery.LearningPath(List.of(course), progress, exercises, ids);
        var results = new HashMap<String, UserProgress.DiagnosticResult>();
        registry.diagnostic().forEach((id, probe) -> results.put(id, UserProgress.DiagnosticResult.MATCHED));
        assertThat(path.cleared("english-editor")).isTrue();
        assertThat(com.devlearn.mastery.EnglishDiagnostic.recommend(course, results, path)).isEmpty();
        assertThat(registry.scores(progress)).containsOnlyKeys(Skill.Grammar, Skill.Reading, Skill.Vocabulary, Skill.Writing);
        var lab = new com.devlearn.mastery.EnglishSkillLab();
        lab.refresh(course, registry, curriculum.reference(), path);
        assertThat(lab.skills()).containsExactlyInAnyOrderElementsOf(registry.scores(progress).keySet());
        var covered = new HashSet<String>();
        for (var skill : lab.skills()) {
            var first = lab.current(skill);
            for (int i = 0; i < lab.count(skill); i++) {
                var task = lab.current(skill);
                assertThat(task.skill()).isEqualTo(skill);
                assertThat(task.evidence()).contains(task.answer());
                covered.add(task.lesson());
                lab.next(skill);
            }
            assertThat(lab.current(skill)).isEqualTo(first);
        }
        assertThat(covered).isEqualTo(ids);
    }

    @Test void cappedEnglishExamSamplesEveryModuleAndRequiresTheWholeCourse() throws Exception {
        var curriculum = Curriculum.load(new JsonCourseRepository().load());
        var course = curriculum.courses().stream().filter(c -> c.id().equals("english")).findFirst().orElseThrow();
        var exam = Assessment.build(curriculum).stream().filter(a -> a.id().startsWith("exam:english-"))
                .findFirst().orElseThrow();
        assertThat(exam.required()).containsExactlyElementsOf(course.lessons().stream().map(l -> l.id()).toList());
        var questions = exam.quiz().questions();
        assertThat(questions).hasSize(50).doesNotHaveDuplicates();
        for (var module : course.modules()) {
            assertThat(module.lessons()).anyMatch(l -> curriculum.reviews().get(l.id()).questions()
                    .stream().anyMatch(questions::contains));
        }
        assertThat(questions.getLast()).isIn(curriculum.reviews().get(course.lessons().getLast().id()).questions());
        var registry = curriculum.english().orElseThrow();
        for (var level : Level.values()) {
            var expected = EnumSet.noneOf(Skill.class);
            var represented = EnumSet.noneOf(Skill.class);
            var applications = new ArrayList<String>();
            registry.lessons().forEach((id, alignment) -> {
                if (alignment.level() != level) return;
                expected.add(alignment.skill());
                for (var q : curriculum.reviews().get(id).questions()) {
                    if (!questions.contains(q)) continue;
                    represented.add(alignment.skill());
                    if (q.id().endsWith("-apply")) applications.add(q.id());
                }
            });
            assertThat(represented).as(level.toString()).isNotEmpty().isEqualTo(expected);
            if (level.hasApplication()) assertThat(applications).as(level.toString()).isNotEmpty();
        }
    }

    @Test void assessmentAuditRejectsMissingApplicationsRepeatedKeysAndUntaughtSubstrings() throws Exception {
        var curriculum = Curriculum.load(new JsonCourseRepository().load());
        var registry = curriculum.english().orElseThrow();
        var reviews = new HashMap<>(curriculum.reviews());
        var id = "english-unless";
        var quiz = reviews.get(id);
        var items = new ArrayList<>(quiz.questions());
        var application = items.removeLast();
        reviews.put(id, new com.devlearn.model.Quiz("english", quiz.title(), items));
        assertThatIllegalArgumentException().isThrownBy(() -> registry.validateAssessments(curriculum.reference(), reviews))
                .withMessageContaining(id);
        for (String invalid : List.of("unless", "less")) {
            var changed = new ArrayList<>(items);
            changed.add(new com.devlearn.model.Question(application.id(), application.type(), application.prompt(),
                    List.of("if", invalid), List.of(invalid), application.explanation()));
            reviews.put(id, new com.devlearn.model.Quiz("english", quiz.title(), changed));
            assertThatIllegalArgumentException().isThrownBy(() ->
                    registry.validateAssessments(curriculum.reference(), reviews)).withMessageContaining(application.id());
        }
    }

    @Test void letterCaseIsAssessedOnlyWhenTheTaskRequestsALetterForm() throws Exception {
        var curriculum = Curriculum.load(new JsonCourseRepository().load());
        var practice = new com.devlearn.practice.PracticeService(curriculum.exercises());
        var badge = practice.start("english-alphabet-lab-1");
        assertThat(badge.run("A").solved()).isFalse();
        assertThat(badge.run(" a ").solved()).isTrue();
        var quiz = curriculum.reviews().get("english-alphabet");
        var responses = Map.of("english-alphabet-check", List.of("M"),
                "english-alphabet-recall-1", List.of(" a "), "english-alphabet-recall-2", List.of("I"));
        assertThat(com.devlearn.quiz.QuizEvaluator.evaluate(quiz, responses).correct()).isOne();
        var ordinary = curriculum.reviews().get("english-be");
        assertThat(com.devlearn.quiz.QuizEvaluator.evaluate(ordinary,
                Map.of("english-be-recall-1", List.of(" i   AM ready "))).correct()).isOne();
        var task = new com.devlearn.mastery.EnglishSkillLab.Task("english-alphabet", "Badge", Skill.Reading,
                "Type the small letter.", "i", "Look at the pair.", "I → i");
        assertThat(task.matches("I")).isFalse();
        assertThat(task.matches("i")).isTrue();
    }

    @Test void applicationTopicsUseAllFiveExamplesAndRejectUntaughtAlternatives() throws Exception {
        var curriculum = Curriculum.load(new JsonCourseRepository().load());
        var registry = curriculum.english().orElseThrow();
        var topics = registry.lessons().keySet().stream()
                .filter(id -> registry.lessons().get(id).level().compareTo(Level.B1) >= 0).toList();
        assertThat(topics).hasSize(48);
        for (String id : topics) {
            var questions = curriculum.reviews().get(id).questions();
            assertThat(questions).extracting(q -> q.answers().getFirst())
                    .containsExactlyInAnyOrderElementsOf(curriculum.reference().get(id).examples()
                            .stream().map(List::getFirst).toList());
            assertThat(questions.getLast().id()).isEqualTo(id + "-apply");
        }
        var reviews = new HashMap<>(curriculum.reviews());
        var quiz = reviews.get("english-reply");
        reviews.put("english-reply", new com.devlearn.model.Quiz(quiz.courseId(), quiz.title(),
                quiz.questions().subList(0, 4)));
        var invalid = new ApplicationItem("english-reply", "Earlier than Friday?",
                List.of("before", "until"), "before", "Before excludes Friday.");
        assertThatIllegalArgumentException().isThrownBy(() -> invalid.attach(reviews, curriculum.reference()))
                .withMessageContaining("english-reply");
    }

    @Test void installedLevelsReviewEveryTopicWithoutCrossingLevels() throws Exception {
        var curriculum = Curriculum.load(new JsonCourseRepository().load());
        var registry = curriculum.english().orElseThrow();
        var levels = Assessment.build(curriculum).stream().filter(a -> a.id().startsWith("level:english-")).toList();
        for (var level : levels) {
            var band = registry.lessons().get(level.required().getFirst()).level();
            var expected = registry.lessons().keySet().stream().filter(id -> registry.lessons().get(id).level() == band).toList();
            assertThat(level.required()).containsExactlyInAnyOrderElementsOf(expected);
            for (String id : expected) {
                assertThat(level.quiz().questions()).anyMatch(curriculum.reviews().get(id).questions()::contains);
            }
        }
        assertThat(levels).extracting(a -> a.id()).contains("level:english-past");
        assertThatIllegalArgumentException().isThrownBy(() -> new EnglishResearch(registry.reviewed(),
                registry.sources(), registry.lessons(), registry.diagnostic(),
                Map.of("english-past",registry.workshops().get("english-email")), registry.business(), registry.technical()));
    }

    @Test void starterCheckCannotSkipPreA1AndHandsOffToFirstA1Checkpoint() throws Exception {
        var curriculum = Curriculum.load(new JsonCourseRepository().load());
        var registry = curriculum.english().orElseThrow();
        var course = curriculum.courses().stream().filter(c -> c.id().equals("english")).findFirst().orElseThrow();
        var results = new HashMap<String, UserProgress.DiagnosticResult>();
        var attempts = new ArrayList<QuizAttempt>();
        registry.diagnostic().forEach((id,probe) -> {
            assertThat(registry.lessons().get(id).level()).isEqualTo(Level.PRE_A1);
            results.put(id,UserProgress.DiagnosticResult.MATCHED);
            attempts.add(new QuizAttempt(id,"topic:"+id,4,4,1));
        });
        var progress = new UserProgress(results.keySet(),Set.of(),attempts,List.of());
        var labs = Map.of("english-be",List.of("english-be-lab-2"));
        var blocked = new com.devlearn.mastery.LearningPath(List.of(course),progress,labs,registry.lessons().keySet());
        assertThat(blocked.unlocked("english-roles")).isFalse();
        assertThat(com.devlearn.mastery.EnglishDiagnostic.recommend(course,results,blocked)
                .orElseThrow().next().id()).isEqualTo("english-be");
        var ready = new UserProgress(results.keySet(),Set.of("english-be-lab-2"),attempts,List.of());
        var path = new com.devlearn.mastery.LearningPath(List.of(course),ready,labs,registry.lessons().keySet());
        assertThat(com.devlearn.mastery.EnglishDiagnostic.recommend(course,results,path)
                .orElseThrow().next().id()).isEqualTo("english-roles");
        assertThat(path.unlocked("english-order")).isFalse();
        var review = Assessment.build(curriculum).stream().filter(a -> a.id().equals("level:english-roles"))
                .findFirst().orElseThrow();
        assertThat(review.required()).hasSize(12).allMatch(id -> registry.lessons().get(id).level() == Level.A1);
    }

    @Test void starterChecksRequireTaughtAlternativesAndAnActionableResult() throws Exception {
        var curriculum = Curriculum.load(new JsonCourseRepository().load());
        var registry = curriculum.english().orElseThrow();
        var course = curriculum.courses().stream().filter(c -> c.id().equals("english")).findFirst().orElseThrow();
        var probes = new HashMap<>(registry.diagnostic());
        probes.put("english-count", new Probe("How many?", List.of("one","two","six"), "six"));
        assertThatIllegalArgumentException().isThrownBy(() ->
                new EnglishResearch(registry.reviewed(), registry.sources(), registry.lessons(), probes,
                        registry.workshops(), registry.business(), registry.technical())
                        .validate(course, curriculum.reference()));
        var results = new HashMap<String, UserProgress.DiagnosticResult>();
        registry.diagnostic().forEach((id,probe) -> results.put(id,probe.evaluate(probe.answer())));
        var p = new UserProgress(Set.of("english-count"), Set.of(),
                List.of(new QuizAttempt("a","topic:english-count",4,4,1)),List.of());
        var path = new com.devlearn.mastery.LearningPath(List.of(course),p,Map.of(),registry.lessons().keySet());
        assertThat(com.devlearn.mastery.EnglishDiagnostic.recommend(course,results,path)
                .orElseThrow().next().id()).isEqualTo("english-signs");
        results.put("english-count",UserProgress.DiagnosticResult.REVIEW);
        assertThat(com.devlearn.mastery.EnglishDiagnostic.recommend(course,results,path)
                .orElseThrow().next().id()).isEqualTo("english-count");
    }

    @Test void rejectsMissingBibliographyAndMismatchedLessonSource() throws Exception {
        var curriculum = Curriculum.load(new JsonCourseRepository().load());
        var registry = curriculum.english().orElseThrow();
        for (var id : registry.lessons().keySet()) {
            assertThat(curriculum.reviews().get(id).questions())
                    .extracting(q -> q.answers().getFirst()).doesNotHaveDuplicates();
        }
        var incomplete = registry.sources().stream().filter(s -> !s.id().equals("spacing")).toList();
        assertThatIllegalArgumentException().isThrownBy(() ->
                new EnglishResearch(registry.reviewed(), incomplete, registry.lessons(), registry.diagnostic(),
                        registry.workshops(), registry.business(), registry.technical()));
        var changed = new HashMap<>(registry.lessons());
        changed.put("english-signs", changed.get("english-count"));
        var wrong = new EnglishResearch(registry.reviewed(), registry.sources(), changed, registry.diagnostic(),
                registry.workshops(), registry.business(), registry.technical());
        var english = curriculum.courses().stream().filter(c -> c.id().equals("english")).findFirst().orElseThrow();
        assertThatIllegalArgumentException().isThrownBy(() -> wrong.validate(english, curriculum.reference()));
    }

    @Test void onlyLatestGradedTopicResultsMeasureSkills() throws Exception {
        var registry = Curriculum.load(new JsonCourseRepository().load()).english().orElseThrow();
        var attempts = List.of(new QuizAttempt("a","topic:english-signs",3,4,40),
                new QuizAttempt("b","topic:english-signs",4,4,20),
                new QuizAttempt("c","topic:english-count",4,4,10),
                new QuizAttempt("d","english",1,2,50));
        var progress = new UserProgress(Set.of(),Set.of(),attempts,List.of(),Set.of(),Set.of(),Set.of(),Set.of(),
                List.of(new QuizAttempt("e","topic:english-count",0,4,60)));
        assertThat(registry.scores(progress)).containsExactlyInAnyOrderEntriesOf(
                Map.of(Skill.Reading, new Score(3,4), Skill.Vocabulary, new Score(4,4)));
    }
}
