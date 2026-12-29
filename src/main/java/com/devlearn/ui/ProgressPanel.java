package com.devlearn.ui;

import com.devlearn.service.LearningSummary;
import com.devlearn.service.ProgressService;
import com.devlearn.ui.components.CardPanel;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;

final class ProgressPanel extends JPanel {
    ProgressPanel(LearningSummary summary, int size) {
        super(new BorderLayout());
        JPanel rows = new JPanel();
        rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
        var stats = new CardPanel(new GridLayout(1, 3, 12, 0));
        stats.setBorder(new EmptyBorder(20, 18, 20, 18));
        stats.add(metric("Lessons", summary.completed() + " / " + summary.lessons().size(), size));
        stats.add(metric("Exercises", Integer.toString(summary.exercises()), size));
        stats.add(metric("Quiz average", summary.quizAverage(), size));
        rows.add(stats);
        for (var course : summary.courses()) {
            int count = summary.completed(course);
            int total = course.lessons().size();
            var card = new CardPanel(new BorderLayout(12, 12));
            card.setBorder(new EmptyBorder(16, 18, 16, 18));
            card.add(new JLabel(course.title()));
            card.add(new JLabel(count + " / " + total), BorderLayout.EAST);
            var bar = new JProgressBar();
            bar.setValue(ProgressService.percent(count, total));
            bar.setStringPainted(true);
            bar.getAccessibleContext().setAccessibleName(course.title());
            card.add(bar, BorderLayout.SOUTH);
            rows.add(Box.createVerticalStrut(12));
            rows.add(card);
        }
        var history = new CardPanel(new GridLayout(0, 1, 0, 10));
        history.setBorder(new EmptyBorder(18, 18, 18, 18));
        var attempts = summary.progress().attempts();
        history.add(new JLabel("Quiz history  ·  " + attempts.size() + " attempts"));
        if (attempts.isEmpty()) history.add(new JLabel("Submit your first quiz to see your results here."));
        var format = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm").withZone(ZoneId.systemDefault());
        attempts.stream().sorted(Comparator.comparingLong(com.devlearn.model.QuizAttempt::timestamp).reversed())
                .limit(50).forEach(a -> history.add(new JLabel(format.format(Instant.ofEpochMilli(a.timestamp()))
                        + "    ·    " + a.courseId() + "    ·    " + a.correct() + "/" + a.total()
                        + "    ·    " + a.percent() + "%")));
        rows.add(Box.createVerticalStrut(12));
        rows.add(history);
        JPanel content = new JPanel(new BorderLayout());
        content.add(rows, BorderLayout.NORTH);
        var scroll = new JScrollPane(content);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        add(scroll);
    }

    private JPanel metric(String label, String value, int size) {
        var panel = new JPanel(new GridLayout(2, 1, 0, 6));
        panel.setOpaque(false);
        var number = new JLabel(value);
        number.setName("metric." + label);
        number.setFont(number.getFont().deriveFont(Font.BOLD, size + 8f));
        panel.add(number);
        panel.add(new JLabel(label));
        return panel;
    }
}
