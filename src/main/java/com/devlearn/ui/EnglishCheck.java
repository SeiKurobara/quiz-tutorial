package com.devlearn.ui;

import com.devlearn.curriculum.EnglishResearch;
import com.devlearn.mastery.EnglishDiagnostic;
import com.devlearn.mastery.LearningPath;
import com.devlearn.model.Course;
import com.devlearn.model.UserProgress.DiagnosticResult;
import com.devlearn.service.ProgressService;
import com.devlearn.ui.learning.ReadingPage;
import javax.swing.*;
import java.awt.*;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Closing the form before submission drops only the in-memory selections. */
final class EnglishCheck extends JDialog {
    private final int size;
    private final Map<String, ButtonGroup> groups = new LinkedHashMap<>();

    EnglishCheck(Window owner, Course course, EnglishResearch registry, LearningPath path,
                 ProgressService progress, int size, Consumer<String> open) {
        super(owner, "English · Starter check", ModalityType.APPLICATION_MODAL);
        this.size = size;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        Availability.install(getRootPane());
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke("ESCAPE"),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        var page = new ReadingPage();
        page.add(text("Try one example per Pre-A1 topic. Choose Not sure if you need help. This optional check "
                + "suggests lessons only. It gives no grade, XP or level. Submit to replace your previous results."));
        var submit = new JButton("Show recommendations");
        submit.setName("english.submit");
        Availability.set(submit, false, "Choose an answer or Not sure for each topic.");
        for (var lesson : course.lessons()) {
            var probe = registry.diagnostic().get(lesson.id());
            if (probe == null) continue;
            var group = new ButtonGroup();
            groups.put(lesson.id(), group);
            var card = new JPanel(new ReadingPage.Stack(6));
            card.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
            card.add(text(groups.size() + ". " + probe.prompt()));
            var options = new JPanel(new GridLayout(2, 2, 6, 4));
            for (int i = 0; i <= probe.choices().size(); i++) {
                boolean unsure = i == probe.choices().size();
                var choice = new JRadioButton(unsure ? "Not sure" : probe.choices().get(i));
                choice.setName("english." + lesson.id() + "." + i);
                choice.setActionCommand(unsure ? "" : choice.getText());
                choice.getAccessibleContext().setAccessibleDescription(probe.prompt());
                choice.setFont(choice.getFont().deriveFont((float)size));
                choice.addItemListener(e -> Availability.set(submit,
                        groups.values().stream().allMatch(g -> g.getSelection() != null),
                        "Choose an answer or Not sure for each topic."));
                group.add(choice);
                options.add(choice);
            }
            card.add(options);
            page.add(card);
        }
        var scroll = new JScrollPane(page);
        scroll.getVerticalScrollBar().setUnitIncrement(size * 2);
        add(scroll);
        var actions = new JPanel();
        var close = new JButton("Close");
        close.addActionListener(e -> dispose());
        actions.add(close);
        actions.add(submit);
        add(actions, BorderLayout.SOUTH);
        submit.addActionListener(e -> {
            var results = new LinkedHashMap<String, DiagnosticResult>();
            groups.forEach((id, group) -> {
                String answer = group.getSelection().getActionCommand();
                results.put(id, registry.diagnostic().get(id).evaluate(answer.isEmpty() ? null : answer));
            });
            progress.recordEnglishDiagnostic(results);
            actions.remove(submit);
            var advice = EnglishDiagnostic.recommend(course, results, path);
            var report = text(advice.map(EnglishDiagnostic.Advice::reason).orElse("All samples matched and checkpoints complete.")
                    + "\n\n" + EnglishDiagnostic.report(course, registry, results));
            report.setName("english.report");
            scroll.setViewportView(report);
            advice.ifPresent(a -> {
                var next = new JButton("Open " + a.next().title());
                next.setName("english.next");
                next.addActionListener(event -> {
                    dispose();
                    open.accept(a.next().id());
                });
                actions.add(next);
            });
            actions.revalidate();
            actions.repaint();
            report.requestFocusInWindow();
        });
        setSize(Math.min(780, owner.getWidth()-30), Math.min(720, owner.getHeight()-30));
        setLocationRelativeTo(owner);
    }

    private JTextArea text(String value) {
        var text = new JTextArea(value);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setEditable(false);
        text.setMargin(new Insets(8, 10, 8, 10));
        text.setFont(UIManager.getFont("Label.font").deriveFont((float)size));
        text.setCaretPosition(0);
        return text;
    }
}
