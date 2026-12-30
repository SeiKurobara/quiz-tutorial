package com.devlearn.ui;

import com.devlearn.curriculum.Topic;
import com.devlearn.game.CommandMatch;
import com.devlearn.ui.learning.ReadingPage;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/** Each game receives only unlocked content and a feedback callback. */
final class GamesPanel extends JPanel {
    private interface Game {
        JComponent start(List<Topic> topics, Consumer<String> celebrate);
    }
    private record Entry(String name, Game game) {}
    private static final List<Entry> GAMES = List.of(new Entry("Command Match", Match::new));

    GamesPanel(List<Topic> topics, Consumer<String> celebrate) {
        super(new BorderLayout(0, 10));
        var menu = new JPanel(new GridLayout(0, 1));
        for (var entry : GAMES) {
            var start = new JButton("Play " + entry.name());
            start.setName("game." + entry.name());
            start.addActionListener(e -> {
                var previous = ((BorderLayout) getLayout()).getLayoutComponent(BorderLayout.CENTER);
                if (previous != null) remove(previous);
                add(entry.game().start(topics, celebrate));
                revalidate();
                repaint();
            });
            menu.add(start);
        }
        add(menu, BorderLayout.NORTH);
        add(new JLabel("Practice unlocked topics. Game scores do not affect XP.", SwingConstants.CENTER));
    }

    private static final class Match extends JScrollPane {
        private final ReadingPage page = new ReadingPage();
        private final List<CommandMatch.Round> rounds;
        private final Consumer<String> celebrate;
        private int score;
        private int index;

        Match(List<Topic> topics, Consumer<String> celebrate) {
            this.celebrate = celebrate;
            rounds = CommandMatch.rounds(topics, new Random());
            setViewportView(page);
            render();
        }

        private void render() {
            page.removeAll();
            if (rounds.isEmpty()) page.add(new JLabel("Unlock three distinct commands to play."));
            else if (index == rounds.size()) page.add(new JLabel("Final score: " + score + "/" + index + " · Play again above"));
            else {
                var round = rounds.get(index);
                page.add(new JLabel("Command Match   ·   " + (index + 1) + "/" + rounds.size() + "   ·   Score " + score));
                var clue = new JTextArea(round.clue());
                clue.setEditable(false);
                clue.setLineWrap(true);
                clue.setWrapStyleWord(true);
                clue.setOpaque(false);
                page.add(clue);
                var next = new JButton("Next");
                next.setName("game.next");
                Availability.set(next, false, "Choose an answer before moving to the next round.");
                var feedback = new JLabel("Choose the command or concept that fits.");
                feedback.setName("game.feedback");
                for (String name : round.choices()) {
                    var pick = new JButton(name);
                    pick.setName("game.pick." + round.choices().indexOf(name));
                    pick.addActionListener(e -> {
                        if (next.isEnabled()) return;
                        boolean correct = name.equals(round.answer());
                        if (correct) {
                            score++;
                            celebrate.accept("Correct match!");
                        }
                        feedback.setText(correct ? "Correct! +1" : "Answer: " + round.answer());
                        for (Component c : page.getComponents()) if (c instanceof JButton b && b != next)
                            Availability.set(b, false, "You already answered this round. Choose Next to continue.");
                        Availability.set(next, true, "");
                        next.requestFocusInWindow();
                    });
                    page.add(pick);
                }
                next.addActionListener(e -> { index++; render(); });
                page.add(feedback);
                page.add(next);
            }
            getViewport().setViewPosition(new Point());
            page.revalidate();
            page.repaint();
        }
    }
}
