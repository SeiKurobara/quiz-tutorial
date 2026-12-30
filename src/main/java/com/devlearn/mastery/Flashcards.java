package com.devlearn.mastery;

import com.devlearn.model.Lesson;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;

/** Session-only recall practice. A miss moves the card behind all outstanding cards. */
public final class Flashcards {
    private final List<Lesson> deck;
    private final ArrayDeque<Lesson> pending = new ArrayDeque<>();
    private boolean revealed;
    private int streak;

    public Flashcards(List<Lesson> lessons) {
        deck = List.copyOf(lessons);
        restart();
    }

    public void restart() {
        pending.clear();
        pending.addAll(deck);
        revealed = false;
        streak = 0;
    }

    public Optional<Lesson> current() { return Optional.ofNullable(pending.peek()); }
    public int total() { return deck.size(); }
    public int recalled() { return total() - pending.size(); }
    public int streak() { return streak; }
    public boolean revealed() { return revealed; }

    public void reveal() {
        revealed = !pending.isEmpty();
    }

    public void grade(boolean remembered) {
        if (!revealed) return;
        var card = pending.remove();
        if (!remembered) pending.addLast(card);
        streak = remembered ? streak + 1 : 0;
        revealed = false;
    }
}
