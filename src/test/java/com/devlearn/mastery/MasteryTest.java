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
        assertEquals(110, result.xp());
        assertTrue(result.tracks().getFirst().mastered());
        assertTrue(result.badges().stream().allMatch(Mastery.Badge::earned));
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

    @Test void emptyCatalogDoesNotAwardCompletion() {
        var empty = Mastery.from(List.of(), UserProgress.empty(), LABS);
        assertTrue(empty.badges().stream().noneMatch(Mastery.Badge::earned));
        assertTrue(empty.review().isEmpty());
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
            assertEquals(B.check(), ((JTextArea) find(panel, "question")).getText());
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
