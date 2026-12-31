package com.devlearn.mastery;

import com.devlearn.model.*;
import com.devlearn.ui.MasteryPanel;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MasteryTest {
    private static Lesson lesson(String id) {
        return new Lesson(id, id, "objective", "explanation", List.of(new Example("ls", "list")),
                "mistake", "tip", "practice", "Question " + id, "Answer " + id);
    }

    private static final Lesson A = lesson("a"), B = lesson("b");
    private static final Course COURSE = new Course("tools", "Tools", "Tools course", "Easy", 10,
            List.of(new CourseModule("Basics", List.of(A, B))));
    private static final Map<String, List<String>> LABS = Map.of("a", List.of("one", "two", "two"));

    private Mastery snapshot(Set<String> read, Set<String> done, QuizAttempt... attempts) {
        return Mastery.from(List.of(COURSE), new UserProgress(read, done, List.of(attempts), List.of()), LABS);
    }

    @Test void bestPassingScoreCountsOnceAndOnlyInstalledContentEarnsPoints() {
        var result = snapshot(Set.of("a", "b", "old"), Set.of("one", "two", "gone"),
                new QuizAttempt("pass", "tools", 4, 5, 1), new QuizAttempt("retry", "tools", 1, 5, 2),
                new QuizAttempt("old", "removed", 5, 5, 3));
        assertEquals(760, result.xp());
        assertEquals(4, result.level());
        assertTrue(result.tracks().getFirst().mastered());
        assertTrue(result.badges().stream().anyMatch(b -> b.title().equals("Tools specialist") && b.earned()));
        assertFalse(result.badges().stream().anyMatch(b -> b.title().equals("Flawless") && b.earned()));
        assertTrue(result.review().isEmpty());
    }

    @Test void masteryRequiresEveryLessonEveryLabAndAPassingQuiz() {
        var pass = new QuizAttempt("pass", "tools", 4, 5, 1);
        var missingLab = snapshot(Set.of("a", "b"), Set.of("one"), pass);
        assertEquals(80, missingLab.tracks().getFirst().percent());
        assertEquals(A, missingLab.review().orElseThrow().lesson());
        var missingLesson = snapshot(Set.of("a"), Set.of("one", "two"), pass);
        assertFalse(missingLesson.tracks().getFirst().mastered());
        assertEquals(B, missingLesson.review().orElseThrow().lesson());
        var failed = snapshot(Set.of("a", "b"), Set.of("one", "two"),
                new QuizAttempt("fail", "tools", 79, 100, 1));
        assertFalse(failed.tracks().getFirst().mastered());
        assertTrue(failed.review().orElseThrow().reason().contains("79%"));
        assertFalse(snapshot(Set.of("a", "b"), Set.of("one", "two")).tracks().getFirst().mastered());
    }

    @Test void addingEnglishUnitsPreservesStarterRewardButTracksRemainingWork() {
        var first = new CourseModule("Words and symbols", List.of(A));
        var starter = new Course("english","English","Course","Easy",10,List.of(first));
        var expanded = new Course("english","English","Course","Easy",20,List.of(first,new CourseModule("More",List.of(B))));
        var p = new UserProgress(Set.of("a"),Set.of("one","two"),List.of(new QuizAttempt("pass","english",2,2,1),
                new QuizAttempt("a","topic:a",4,4,2)),List.of());
        var initial = Mastery.from(List.of(starter),p,LABS,Set.of("a"));
        var later = Mastery.from(List.of(expanded),p,LABS,Set.of("a","b"));
        assertEquals(initial.xp(),later.xp());
        assertTrue(later.badges().stream().anyMatch(b -> b.title().equals("English specialist") && b.earned()));
        assertFalse(later.tracks().getFirst().mastered());
    }

    @Test void emptyCatalogDoesNotAwardCompletion() {
        var empty = Mastery.from(List.of(), UserProgress.empty(), LABS);
        assertTrue(empty.badges().stream().noneMatch(Mastery.Badge::earned));
        assertTrue(empty.review().isEmpty());
    }

    @Test void bestTopicScoreUnlocksOnlyAfterAllOtherRequirementsAndRetriesCannotFarmXp() {
        var courses = List.of(COURSE);
        var quizzes = Set.of("a", "b");
        var fail = new QuizAttempt("first", "topic:a", 79, 100, 1);
        var pass = new QuizAttempt("second", "topic:a", 4, 5, 2);
        var perfect = new QuizAttempt("third", "topic:a", 5, 5, 3);
        var repeat = new QuizAttempt("fourth", "topic:a", 5, 5, 4);
        var done = Set.of("one", "two");
        var legacy = new UserProgress(Set.of("a", "b"), done, List.of(fail), List.of("b"));
        var path = new LearningPath(courses, legacy, LABS, quizzes);
        assertFalse(path.unlocked("b"));
        assertEquals(A, path.blocker("b"));
        assertTrue(path.remaining("a").contains("80%"));
        var incomplete = new UserProgress(Set.of("a"), Set.of("one"), List.of(pass), List.of());
        assertFalse(new LearningPath(courses, incomplete, LABS, quizzes).unlocked("b"));
        var passed = new UserProgress(Set.of("a"), done, List.of(pass, fail), List.of());
        assertTrue(new LearningPath(courses, passed, LABS, quizzes).unlocked("b"));
        var retry = new UserProgress(Set.of("a"), done, List.of(perfect, repeat), List.of());
        assertEquals(100, Mastery.from(courses, retry, LABS, quizzes).xp());
        assertEquals(2, new Mastery(List.of(), 250, List.of()).level());
    }

    @Test void onlyRevealedCardsCanBeGradedAndMissesCycleUntilRecalled() {
        var deck = new Flashcards(COURSE.lessons());
        deck.grade(true);
        assertEquals(0, deck.recalled());
        deck.reveal();
        deck.grade(false);
        assertEquals(B, deck.current().orElseThrow());
        assertFalse(deck.revealed());
        deck.reveal();
        deck.grade(true);
        assertEquals(A, deck.current().orElseThrow());
        deck.reveal();
        deck.grade(false);
        assertEquals(0, deck.streak());
        assertEquals(1, deck.recalled());
        deck.reveal();
        deck.grade(true);
        assertTrue(deck.current().isEmpty());
        deck.restart();
        assertEquals(0, deck.recalled());
        assertEquals(A, deck.current().orElseThrow());
    }

    @Test void panelOpensRecommendedLessonAndConcealsAnswersBetweenCards() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var opened = new ArrayList<String>();
            var panel = new MasteryPanel(List.of(COURSE), UserProgress.empty(), LABS, opened::add, 18);
            ((JButton) find(panel, "openLesson")).doClick(0);
            assertEquals(List.of("a"), opened);
            ((JTabbedPane) find(panel, "tabs")).setSelectedIndex(1);
            var answer = (JTextArea) find(panel, "answer");
            assertFalse(answer.isVisible());
            ((JButton) find(panel, "reveal")).doClick(0);
            assertEquals(A.answer(), answer.getText());
            ((JButton) find(panel, "again")).doClick(0);
            assertFalse(answer.isVisible());
            assertEquals(A.check(), ((JTextArea) find(panel, "question")).getText(), "B is still locked");
        });
    }

    private static Component find(Container parent, String name) {
        for (var child : parent.getComponents()) {
            if (("mastery." + name).equals(child.getName())) return child;
            if (child instanceof Container container) {
                var found = find(container, name);
                if (found != null) return found;
            }
        }
        return null;
    }
}
