package com.devlearn.model;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;

class UserProgressTest {
    @Test
    void freezesHistoryAndRejectsDuplicateIds() {
        var attempt = new QuizAttempt("a", "git", 2, 3, 0);
        var history = new ArrayList<>(List.of(attempt));
        var snapshot = new UserProgress(Set.of(), Set.of(), history, List.of());
        history.clear();
        assertThat(snapshot.attempts()).containsExactly(attempt);
        assertThatThrownBy(snapshot.attempts()::clear).isInstanceOf(UnsupportedOperationException.class);
        assertThatIllegalArgumentException().isThrownBy(() ->
                new UserProgress(Set.of(), Set.of(), List.of(attempt, attempt), List.of()));
        assertThatIllegalArgumentException().isThrownBy(() ->
                new UserProgress(Set.of(), Set.of(), List.of(), List.of("x", "x")));
    }

    @Test
    void roundsScoresAndRejectsImpossibleAttempts() {
        assertThat(new QuizAttempt("a", "git", 2, 3, 0).percent()).isEqualTo(67);
        assertThatIllegalArgumentException().isThrownBy(() -> new QuizAttempt("", "git", 1, 2, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new QuizAttempt("a", " ", 1, 2, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new QuizAttempt("a", "git", 0, 0, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new QuizAttempt("a", "git", -1, 2, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new QuizAttempt("a", "git", 3, 2, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new QuizAttempt("a", "git", 1, 2, -1));
    }
}
